// SPDX-License-Identifier: GPL-3.0-only
// Fixed synthetic source and locally generated benign serialized objects only.
#include <stdio.h>
#include <string.h>
#include <pthread.h>
#include <time.h>
#include "quickjs.h"
#include "quickjs_interrupt.h"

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

// Cross-thread request/poll and deadline recovery, with only local fixtures.
// The owner joins the requester before resetting or freeing state.
static void *request_interrupt(void *state) {
    for (int i = 0; i < 1000; ++i) qjs_interrupt_request(state);
    return NULL;
}

static int check_interrupt_lifecycle(void) {
    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return 0;
    JS_SetMemoryLimit(rt, 8 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 256 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return 0; }
    void *state = qjs_interrupt_install(rt);
    int ok = state != NULL;
    for (int cycle = 0; ok && cycle < 16; ++cycle) {
        qjs_interrupt_reset(state, 0);
        ok = !qjs_interrupt_poll(state) && !qjs_interrupt_fired(state);
        pthread_t thread;
        if (!ok || pthread_create(&thread, NULL, request_interrupt, state) != 0) {
            ok = 0;
            break;
        }
        for (int i = 0; i < 1000; ++i) {
            if (qjs_interrupt_poll(state)) break;
        }
        if (pthread_join(thread, NULL) != 0) {
            // Cannot safely release shared state without a successful join.
            return 0;
        }
        ok = qjs_interrupt_poll(state) && qjs_interrupt_fired(state);
        if (!ok) break;
        qjs_interrupt_reset(state, 10);
        const char *source = "while (true) {}";
        JSValue result = JS_Eval(ctx, source, strlen(source),
                                 "local-interrupt.js", JS_EVAL_TYPE_GLOBAL);
        ok = JS_IsException(result) && qjs_interrupt_fired(state);
        if (JS_IsException(result)) {
            JSValue error = JS_GetException(ctx);
            JS_FreeValue(ctx, error);
        }
        JS_FreeValue(ctx, result);
        qjs_interrupt_clear_pending_jobs(rt, 256 * 1024);
        qjs_interrupt_reset(state, 0);
        if (ok) ok = !qjs_interrupt_poll(state) && expect_bool(ctx, "6 * 7 === 42");
    }
    if (state) qjs_interrupt_free(rt, state);
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    if (ok) puts("native interruption and recovery: 16/16 PASS");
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
    if (ok) ok = check_interrupt_lifecycle();
    puts(ok ? "synthetic source / binary-object policy: PASS" : "synthetic source / binary-object policy: FAIL");
    return ok ? 0 : 3;
}
