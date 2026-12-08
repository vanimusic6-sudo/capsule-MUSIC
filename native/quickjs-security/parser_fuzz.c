// SPDX-License-Identifier: GPL-3.0-only
// Defensive, compile-only parser testing. No execution, host functions, modules,
// external corpus, bytecode input or network. Each input gets a fresh runtime.
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include "quickjs.h"

int LLVMFuzzerTestOneInput(const uint8_t *data, size_t size) {
    if (size > 1024) return 0;
    char source[1025];
    if (size != 0) memcpy(source, data, size);
    source[size] = '\0';

    JSRuntime *rt = JS_NewRuntime();
    if (!rt) return 0;
    JS_SetMemoryLimit(rt, 8 * 1024 * 1024);
    JS_SetMaxStackSize(rt, 256 * 1024);
    JSContext *ctx = JS_NewContext(rt);
    if (ctx) {
        JSValue compiled = JS_Eval(ctx, source, size, "local-generated.js",
                                  JS_EVAL_TYPE_GLOBAL | JS_EVAL_FLAG_COMPILE_ONLY);
        if (JS_IsException(compiled)) {
            JSValue error = JS_GetException(ctx);
            JS_FreeValue(ctx, error);
        }
        JS_FreeValue(ctx, compiled);
        JS_FreeContext(ctx);
    }
    JS_FreeRuntime(rt);
    return 0;
}
