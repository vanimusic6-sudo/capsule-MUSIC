// SPDX-License-Identifier: GPL-3.0-only
// Fixed synthetic source and locally generated benign serialized objects only.
#include <stdio.h>
#include <string.h>
#include "quickjs.h"

static int check_source(JSContext *ctx) {
    for (int i = 0; i < 128; ++i) {
        char script[256];
        int n = snprintf(script, sizeof(script),
            "(()=>{let s=0;[1,2,3].forEach(x=>s+=x);return s+%d})()", i);
        if (n < 0 || (size_t)n >= sizeof(script)) return 0;
        JSValue result = JS_Eval(ctx, script, (size_t)n, "local-fixture.js", JS_EVAL_TYPE_GLOBAL);
        int32_t value = 0;
        int ok = !JS_IsException(result) && JS_ToInt32(ctx, &value, result) == 0 && value == 6 + i;
        JS_FreeValue(ctx, result);
        if (!ok) return 0;
    }
    // Exercise the second allocator callback site, Unicode normalization,
    // plus common source-only operations on fixed, harmless fixtures.
    const char *fixtures[] = {
        "'e\\u0301'.normalize('NFC') === '\\u00e9'",
        "JSON.parse(JSON.stringify({a:[1,2,3]})).a[2] === 3",
        "new Uint8Array([1,2,3]).reduce((a,b)=>a+b,0) === 6",
        "/^abc$/.test('abc')"
    };
    for (size_t i = 0; i < sizeof(fixtures) / sizeof(fixtures[0]); ++i) {
        JSValue result = JS_Eval(ctx, fixtures[i], strlen(fixtures[i]),
                                "local-fixture.js", JS_EVAL_TYPE_GLOBAL);
        int ok = !JS_IsException(result) && JS_IsBool(result) && JS_ToBool(ctx, result) == 1;
        JS_FreeValue(ctx, result);
        if (!ok) return 0;
    }
    return 1;
}

// Run the native lifecycle under ASan/UBSan/LSan, independently of Kotlin.
static int expect_bool(JSContext *ctx, const char *source) {
    JSValue result = JS_Eval(ctx, source, strlen(source),
                             "local-lifecycle.js", JS_EVAL_TYPE_GLOBAL);
    int ok = !JS_IsException(result) && JS_IsBool(result) &&
             JS_ToBool(ctx, result) == 1;
    if (JS_IsException(result)) {
        JSValue error = JS_GetException(ctx);
        JS_FreeValue(ctx, error);
    }
    JS_FreeValue(ctx, result);
    return ok;
}

static int check_lifecycle(void) {
    for (int i = 0; i < 32; ++i) {
        JSRuntime *rt = JS_NewRuntime();
        if (!rt) return 0;
        JS_SetMemoryLimit(rt, 8 * 1024 * 1024);
        JS_SetMaxStackSize(rt, 256 * 1024);
        JSContext *ctx = JS_NewContext(rt);
        if (!ctx) { JS_FreeRuntime(rt); return 0; }

        int ok = expect_bool(ctx, "typeof globalThis.capsuleLocalMarker === 'undefined'") &&
                 expect_bool(ctx, "globalThis.capsuleLocalMarker = 42; true");
        if (ok) {
            const char *source = "throw new Error('local-lifecycle')";
            JSValue result = JS_Eval(ctx, source, strlen(source),
                                     "local-lifecycle.js", JS_EVAL_TYPE_GLOBAL);
            ok = JS_IsException(result);
            if (ok) {
                JSValue error = JS_GetException(ctx);
                ok = JS_IsError(ctx, error);
                JS_FreeValue(ctx, error);
            }
            JS_FreeValue(ctx, result);
        }
        if (ok) ok = expect_bool(ctx, "globalThis.capsuleLocalMarker + 1 === 43");
        JS_FreeContext(ctx);
        JS_FreeRuntime(rt);
        if (!ok) {
            fprintf(stderr, "native lifecycle failed at cycle %d\n", i + 1);
            return 0;
        }
    }
    puts("native lifecycle: 32/32 PASS");
    return 1;
}

int main(void) {
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return 1;
    JS_SetMemoryLimit(rt, 8 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 256 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return 2; }
    int ok = check_source(ctx);
    const char *code = "1+2";
    JSValue compiled = JS_Eval(ctx, code, strlen(code), "local-fixture.js",
                              JS_EVAL_TYPE_GLOBAL | JS_EVAL_FLAG_COMPILE_ONLY);
    size_t len = 0;
    uint8_t *bytes = NULL;
    if (!JS_IsException(compiled)) bytes = JS_WriteObject(ctx, &len, compiled, JS_WRITE_OBJ_BYTECODE);
    JS_FreeValue(ctx, compiled);
    if (!bytes || len == 0) {
        ok = 0;
    } else {
        JSValue decoded = JS_ReadObject(ctx, bytes, len, JS_READ_OBJ_BYTECODE);
#ifdef CAPSULE_SOURCE_ONLY
        if (!JS_IsException(decoded)) ok = 0;
        else { JSValue error = JS_GetException(ctx); JS_FreeValue(ctx, error); }
        JS_FreeValue(ctx, decoded);
#else
        if (JS_IsException(decoded)) {
            ok = 0;
            JS_FreeValue(ctx, decoded);
        } else {
            JSValue value = JS_EvalFunction(ctx, decoded);
            int32_t result = 0;
            if (JS_IsException(value) || JS_ToInt32(ctx, &result, value) != 0 || result != 3) ok = 0;
            JS_FreeValue(ctx, value);
        }
#endif
        js_free(ctx, bytes);
    }
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    if (ok) ok = check_lifecycle();
    puts(ok ? "synthetic source / binary-object policy: PASS" : "synthetic source / binary-object policy: FAIL");
    return ok ? 0 : 3;
}
