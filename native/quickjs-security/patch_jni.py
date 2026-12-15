#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Enforce the diagnostic source-only policy at the native JNI boundary."""
from pathlib import Path
import sys

root = Path(sys.argv[1])

def insert(source, anchor, guard):
    if source.count(anchor) != 1:
        raise SystemExit("JNI source anchor changed; review required")
    return source.replace(anchor, anchor + "\n" + guard, 1)

jni = root / "jni/quickjs_jni.c"
module = root / "jni/module_loader.c"
s = jni.read_text(encoding="utf-8")
m = module.read_text(encoding="utf-8")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_resolveModuleGraphBytecode(JNIEnv *env,
                                                         jobject this,
                                                         jlong runtime_ptr,
                                                         jlong globals_ptr,
                                                         jbyteArray jbuffer) {""", """#ifdef CAPSULE_SOURCE_ONLY
    jni_throw_qjs_exception(env, "binary object loading disabled");
    return NULL;
#endif""")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_evaluateBytecode(JNIEnv *env, jobject this, jlong context_ptr,
                                                jlong globals_ptr,
                                                jbyteArray jbuffer) {""", """#ifdef CAPSULE_SOURCE_ONLY
    jni_throw_qjs_exception(env, "binary object loading disabled");
    return -1;
#endif""")
m = insert(m, """static JSValue read_module_bytecode(JNIEnv *env,
                                    JSContext *context,
                                    jbyteArray java_bytecode,
                                    const char *module_name) {""", """#ifdef CAPSULE_SOURCE_ONLY
    return JS_ThrowTypeError(context, "binary object loading disabled");
#endif""")
# No Java host callbacks or module entrypoints are required by the closed
# diagnostic worker. Deny them before touching caller arrays or JS state.
s = insert(s, """Java_com_dokar_quickjs_QuickJs_initGlobals(JNIEnv *env,
                                                                   jobject this,
                                                                   jlong runtime_ptr,
                                                                   jlong interrupt_state_ptr,
                                                                   jobjectArray classes,
                                                                   jboolean enable_module_loader) {""", """#ifdef CAPSULE_SOURCE_ONLY
    /* No cached wrapper classes exist yet: use a standard Java exception. */
    if (enable_module_loader == JNI_TRUE) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (exception != NULL) {
            (*env)->ThrowNew(env, exception, "module loading disabled");
            (*env)->DeleteLocalRef(env, exception);
        }
        return 0;
    }
#endif""")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_defineObject(JNIEnv *env, jobject this,
                                            jlong globals_ptr,
                                            jlong context_ptr,
                                            jlong parent,
                                            jstring name,
                                            jobjectArray properties,
                                            jobjectArray function_names) {""", """#ifdef CAPSULE_SOURCE_ONLY
    jni_throw_qjs_exception(env, "host bindings disabled");
    return -1;
#endif""")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_defineFunction(JNIEnv *env, jobject this,
                                              jlong globals_ptr,
                                              jlong context_ptr,
                                              jstring name,
                                              jboolean is_async) {""", """#ifdef CAPSULE_SOURCE_ONLY
    jni_throw_qjs_exception(env, "host bindings disabled");
    return;
#endif""")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_compile(JNIEnv *env, jobject this, jlong context_ptr,
                                       jlong globals_ptr,
                                       jstring jfilename,
                                       jstring jcode,
                                       jboolean as_module) {""", """#ifdef CAPSULE_SOURCE_ONLY
    if (as_module == JNI_TRUE) {
        jni_throw_qjs_exception(env, "module evaluation disabled");
        return NULL;
    }
#endif""")
s = insert(s, """Java_com_dokar_quickjs_QuickJs_evaluate(JNIEnv *env,
                                        jobject this,
                                        jlong context_ptr,
                                        jlong globals_ptr,
                                        jstring jfilename,
                                        jstring jcode,
                                        jboolean as_module) {""", """#ifdef CAPSULE_SOURCE_ONLY
    if (as_module == JNI_TRUE) {
        jni_throw_qjs_exception(env, "module evaluation disabled");
        return -1;
    }
#endif""")
# The runtime is bounded before JS_NewContext, not only after Kotlin create().
# A failed or invalid setter cannot weaken the native policy.
def replace(source, anchor, replacement):
    if source.count(anchor) != 1:
        raise SystemExit("Reviewed source anchor changed")
    return source.replace(anchor, replacement, 1)

s = replace(s, '#include "jni_string_util.h"', """#include "jni_string_util.h"

#ifdef CAPSULE_SOURCE_ONLY
#define CAPSULE_MEMORY_MAX (8L * 1024 * 1024)
#define CAPSULE_STACK_MAX (256L * 1024)
#endif""")
s = replace(s, """    JSRuntime *runtime = JS_NewRuntime();
    return (jlong) runtime;""", """    JSRuntime *runtime = JS_NewRuntime();
#ifdef CAPSULE_SOURCE_ONLY
    if (runtime != NULL) {
        JS_SetMemoryLimit(runtime, CAPSULE_MEMORY_MAX);
        JS_SetMaxStackSize(runtime, CAPSULE_STACK_MAX);
    }
#endif
    return (jlong) runtime;""")
s = replace(s, """Java_com_dokar_quickjs_QuickJs_gc(JNIEnv *env, jobject this, jlong runtime_ptr, jlong globals_ptr) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);""", """Java_com_dokar_quickjs_QuickJs_gc(JNIEnv *env, jobject this, jlong runtime_ptr, jlong globals_ptr) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    if (runtime == NULL) {
        return;
    }
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (globals == NULL) {
        return;
    }""")
s = replace(s, """Java_com_dokar_quickjs_QuickJs_setMemoryLimit(JNIEnv *env, jobject this, jlong runtime_ptr,
                                              jlong globals_ptr,
                                              jlong byte_count) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);""", """Java_com_dokar_quickjs_QuickJs_setMemoryLimit(JNIEnv *env, jobject this, jlong runtime_ptr,
                                              jlong globals_ptr,
                                              jlong byte_count) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    if (runtime == NULL) {
        return;
    }
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (globals == NULL) {
        return;
    }
#ifdef CAPSULE_SOURCE_ONLY
    if (byte_count <= 0 || byte_count > CAPSULE_MEMORY_MAX) {
        jni_throw_qjs_exception(env, "memory limit outside diagnostic policy");
        return;
    }
#endif""")
s = replace(s, """Java_com_dokar_quickjs_QuickJs_setMaxStackSize(JNIEnv *env, jobject this, jlong runtime_ptr,
                                               jlong globals_ptr,
                                               jlong byte_count) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);""", """Java_com_dokar_quickjs_QuickJs_setMaxStackSize(JNIEnv *env, jobject this, jlong runtime_ptr,
                                               jlong globals_ptr,
                                               jlong byte_count) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    if (runtime == NULL) {
        return;
    }
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (globals == NULL) {
        return;
    }
#ifdef CAPSULE_SOURCE_ONLY
    if (byte_count <= 0 || byte_count > CAPSULE_STACK_MAX) {
        jni_throw_qjs_exception(env, "stack limit outside diagnostic policy");
        return;
    }
#endif""")
s = replace(s, """Java_com_dokar_quickjs_QuickJs_getMemoryUsage(JNIEnv *env, jobject this,
                                              jlong runtime_ptr,
                                              jlong globals_ptr) {
    JSMemoryUsage memory_usage;
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);""", """Java_com_dokar_quickjs_QuickJs_getMemoryUsage(JNIEnv *env, jobject this,
                                              jlong runtime_ptr,
                                              jlong globals_ptr) {
    JSMemoryUsage memory_usage;
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    if (runtime == NULL) {
        return NULL;
    }
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (globals == NULL) {
        return NULL;
    }""")
s = replace(s, """Java_com_dokar_quickjs_QuickJs_clearPendingJobs(JNIEnv *env,
                                                jobject this,
                                                jlong runtime_ptr,
                                                jlong globals_ptr,
                                                jlong max_stack_size) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (runtime == NULL || globals == NULL) {
        return;
    }
""", """Java_com_dokar_quickjs_QuickJs_clearPendingJobs(JNIEnv *env,
                                                jobject this,
                                                jlong runtime_ptr,
                                                jlong globals_ptr,
                                                jlong max_stack_size) {
    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);
    Globals *globals = globals_from_ptr(env, globals_ptr);
    if (runtime == NULL || globals == NULL) {
        return;
    }
#ifdef CAPSULE_SOURCE_ONLY
    if (max_stack_size <= 0 || max_stack_size > CAPSULE_STACK_MAX) {
        jni_throw_qjs_exception(env, "stack limit outside diagnostic policy");
        return;
    }
#endif
""")

# Keep the compiled Kotlin wrapper in sync with its stricter native defaults.
wrapper = root.parent / "src/jniMain/kotlin/com/dokar/quickjs/QuickJs.jni.kt"
k = wrapper.read_text(encoding="utf-8")
k = replace(k, """    actual var memoryLimit: Long = -1L""", """    actual var memoryLimit: Long = 8L * 1024 * 1024""")
k = replace(k, """                field = value
                setMemoryLimit(runtime, globals, value)""", """                setMemoryLimit(runtime, globals, value)
                field = value""")
k = replace(k, """                field = value
                setMaxStackSize(runtime, globals, value)""", """                setMaxStackSize(runtime, globals, value)
                field = value""")
k = replace(k, """            runtime = newRuntime()
            interruptState = installInterrupt(runtime)
            context = newContext(runtime)""", """            runtime = newRuntime()
            if (runtime == 0L) throw QuickJsException("Cannot allocate QuickJS runtime.")
            interruptState = installInterrupt(runtime)
            if (interruptState == 0L) throw QuickJsException("Cannot install QuickJS interrupt.")
            context = newContext(runtime)
            if (context == 0L) throw QuickJsException("Cannot allocate QuickJS context.")""")
k = replace(k, """                moduleLoader != null,
            )
        } catch (error: Throwable) {""", """                moduleLoader != null,
            )
            if (globals == 0L) throw QuickJsException("Cannot initialize QuickJS globals.")
        } catch (error: Throwable) {""")

# Interruption state is shared between Kotlin cancellation and native evaluation.
interrupt = root / "common/quickjs_interrupt.c"
interrupt_header = root / "common/quickjs_interrupt.h"
i = interrupt.read_text(encoding="utf-8")
h = interrupt_header.read_text(encoding="utf-8")
i = replace(i, "#include <stdlib.h>", "#include <stdlib.h>\n#include <stdatomic.h>")
i = replace(i, "    volatile int requested;\n    volatile int fired;\n    // Monotonic millis, 0 = no deadline\n    volatile int64_t deadline_ms;", "    atomic_int requested;\n    atomic_int fired;\n    // Monotonic millis, 0 = no active deadline.\n    _Atomic int64_t deadline_ms;")
i = replace(i, "    clock_gettime(CLOCK_MONOTONIC, &ts);\n    return (int64_t) ts.tv_sec * 1000 + ts.tv_nsec / 1000000;", "    if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0 ||\n        ts.tv_sec < 0 || (uint64_t) ts.tv_sec > (uint64_t) (INT64_MAX / 1000 - 1)) {\n        return -1;\n    }\n    return (int64_t) ts.tv_sec * 1000 + ts.tv_nsec / 1000000;")
i = replace(i, "    int fire = state->fired || state->requested;\n    if (!fire) {\n        int64_t deadline = state->deadline_ms;\n        fire = deadline > 0 && qjs_now_ms() >= deadline;\n    }", "    int fire = atomic_load(&state->fired) || atomic_load(&state->requested);\n    if (!fire) {\n        int64_t deadline = atomic_load(&state->deadline_ms);\n        if (deadline > 0) {\n            int64_t now = qjs_now_ms();\n            fire = now < 0 || now >= deadline;\n        }\n    }")
i = replace(i, "    state->fired = 1;", "    atomic_store(&state->fired, 1);")
i = replace(i, "    JS_SetInterruptHandler(rt, qjs_interrupt_handler, state);", "    atomic_init(&state->requested, 0);\n    atomic_init(&state->fired, 0);\n    atomic_init(&state->deadline_ms, 0);\n    JS_SetInterruptHandler(rt, qjs_interrupt_handler, state);")
i = replace(i, "        ((QjsInterruptState *) state)->requested = 1;", "        atomic_store(&((QjsInterruptState *) state)->requested, 1);")
i = replace(i, "        s->requested = 0;\n        s->fired = 0;\n        s->deadline_ms = timeout_ms > 0 ? qjs_now_ms() + timeout_ms : 0;", "        int64_t deadline = 0;\n        int clock_failed = 0;\n#ifdef CAPSULE_SOURCE_ONLY\n        if (timeout_ms > 500) timeout_ms = 500;\n#endif\n        if (timeout_ms > 0) {\n            int64_t now = qjs_now_ms();\n            if (now < 0) {\n                clock_failed = 1;\n            } else {\n                deadline = timeout_ms > INT64_MAX - now ? INT64_MAX : now + timeout_ms;\n            }\n        }\n        // Reset is owned by the serialized evaluation lifecycle. Request and\n        // poll can use atomic fields from another thread while it is active.\n        atomic_store(&s->deadline_ms, deadline);\n        atomic_store(&s->requested, 0);\n        atomic_store(&s->fired, clock_failed);")
i = replace(i, "    return state != NULL && ((QjsInterruptState *) state)->fired;", "    return state != NULL && atomic_load(&((QjsInterruptState *) state)->fired);")
h = replace(h, " * The handler only reads a few volatile fields, so it's cheap to call on\n * every check and safe to flag from other threads without locks.", " * Interrupt flags and deadlines are atomic. The owner must serialize reset\n * with evaluation lifecycle and ensure no caller uses state after free.")
s = replace(s, "    Globals *globals = globals_from_ptr(env, globals_ptr);\n\n    cvector_vector_type(JSValue)created_js_functions", "    Globals *globals = globals_from_ptr(env, globals_ptr);\n    if (globals == NULL) {\n        return;\n    }\n#ifdef CAPSULE_SOURCE_ONLY\n    // Do not let promise rejection callbacks retain the released globals.\n    JS_SetHostPromiseRejectionTracker(JS_GetRuntime(context), NULL, NULL);\n#endif\n\n    cvector_vector_type(JSValue)created_js_functions")
k = replace(k, "    actual var evaluationTimeoutMillis: Long = -1L", "    actual var evaluationTimeoutMillis: Long = 500L\n        set(value) {\n            require(value in 1L..500L) { \"evaluation timeout outside diagnostic policy\" }\n            field = value\n        }")
k = replace(k, "            if (interruptState != 0L) resetInterrupt(interruptState, timeoutMillis)", "            if (interruptState != 0L && !isClosed) resetInterrupt(interruptState, timeoutMillis)")

# Limit the Java/native string boundary before allocating conversion buffers.
s = replace(s, "Java_com_dokar_quickjs_QuickJs_compile(JNIEnv *env, jobject this, jlong context_ptr,\n                                       jlong globals_ptr,\n                                       jstring jfilename,\n                                       jstring jcode,\n                                       jboolean as_module) {\n#ifdef CAPSULE_SOURCE_ONLY\n    if (as_module == JNI_TRUE) {\n        jni_throw_qjs_exception(env, \"module evaluation disabled\");\n        return NULL;\n    }\n#endif", "Java_com_dokar_quickjs_QuickJs_compile(JNIEnv *env, jobject this, jlong context_ptr,\n                                       jlong globals_ptr,\n                                       jstring jfilename,\n                                       jstring jcode,\n                                       jboolean as_module) {\n#ifdef CAPSULE_SOURCE_ONLY\n    if (as_module == JNI_TRUE) {\n        jni_throw_qjs_exception(env, \"module evaluation disabled\");\n        return NULL;\n    }\n    if (jcode == NULL || jfilename == NULL ||\n        (*env)->GetStringLength(env, jcode) > 65536 ||\n        (*env)->GetStringLength(env, jfilename) > 256) {\n        jni_throw_qjs_exception(env, \"source string outside diagnostic policy\");\n        return NULL;\n    }\n#endif")
s = replace(s, "Java_com_dokar_quickjs_QuickJs_evaluate(JNIEnv *env,\n                                        jobject this,\n                                        jlong context_ptr,\n                                        jlong globals_ptr,\n                                        jstring jfilename,\n                                        jstring jcode,\n                                        jboolean as_module) {\n#ifdef CAPSULE_SOURCE_ONLY\n    if (as_module == JNI_TRUE) {\n        jni_throw_qjs_exception(env, \"module evaluation disabled\");\n        return -1;\n    }\n#endif", "Java_com_dokar_quickjs_QuickJs_evaluate(JNIEnv *env,\n                                        jobject this,\n                                        jlong context_ptr,\n                                        jlong globals_ptr,\n                                        jstring jfilename,\n                                        jstring jcode,\n                                        jboolean as_module) {\n#ifdef CAPSULE_SOURCE_ONLY\n    if (as_module == JNI_TRUE) {\n        jni_throw_qjs_exception(env, \"module evaluation disabled\");\n        return -1;\n    }\n    if (jcode == NULL || jfilename == NULL ||\n        (*env)->GetStringLength(env, jcode) > 65536 ||\n        (*env)->GetStringLength(env, jfilename) > 256) {\n        jni_throw_qjs_exception(env, \"source string outside diagnostic policy\");\n        return -1;\n    }\n#endif")
s = insert(s, "Java_com_dokar_quickjs_QuickJs_invokeJsFunction(JNIEnv *env,\n                                                jobject this,\n                                                jlong context_ptr,\n                                                jlong globals_ptr,\n                                                jlong handle,\n                                                jobjectArray args) {", "#ifdef CAPSULE_SOURCE_ONLY\n    /* No exported JS function handles are used by local diagnostics. */\n    jni_throw_qjs_exception(env, \"function handle invocation disabled\");\n    return;\n#endif")

strings = root / "jni/jni_string_util.c"
u = strings.read_text(encoding="utf-8")
u = replace(u, "    jsize utf16_length = (*env)->GetStringLength(env, value);\n    const jchar *utf16 = (*env)->GetStringChars(env, value, NULL);", "    jsize utf16_length = (*env)->GetStringLength(env, value);\n#ifdef CAPSULE_SOURCE_ONLY\n    /* Bound temporary native buffers before copying Java strings. */\n    if (utf16_length > 65536) {\n        throw_out_of_memory(env);\n        return 0;\n    }\n#endif\n    const jchar *utf16 = (*env)->GetStringChars(env, value, NULL);")
u = replace(u, "    if (length > INT_MAX) {", "#ifdef CAPSULE_SOURCE_ONLY\n    /* JNI allocations are separate from QuickJS's heap accounting. */\n    if (length > 256 * 1024) {\n        throw_out_of_memory(env);\n        return NULL;\n    }\n#endif\n    if (length > INT_MAX) {")


# Fail before using partially initialized native synchronization resources.
s = replace(s, "/**\n * Initialize global resources.\n */", "/* Initialization may fail before the wrapper exception class is cached. */\nstatic void capsule_init_error(JNIEnv *env, const char *message) {\n    if ((*env)->ExceptionCheck(env)) return;\n    jclass cls = (*env)->FindClass(env, \"java/lang/IllegalStateException\");\n    if (cls != NULL) {\n        (*env)->ThrowNew(env, cls, message);\n        (*env)->DeleteLocalRef(env, cls);\n    }\n}\n\n/**\n * Initialize global resources.\n */")
s = replace(s, "    // Suppress lint: We will free it in releaseGlobals()", "    if (runtime_ptr == 0 || interrupt_state_ptr == 0 || classes == NULL ||\n        (*env)->GetArrayLength(env, classes) != 2) {\n        capsule_init_error(env, \"Invalid QuickJS initialization arguments.\");\n        return 0;\n    }\n    // Suppress lint: We will free it in releaseGlobals()")
s = replace(s, "        jni_throw_qjs_exception(env, \"Cannot allocate global resources.\");\n        return 0;", "        capsule_init_error(env, \"Cannot allocate global resources.\");\n        return 0;")
s = replace(s, "    pthread_mutexattr_t mutex_attributes;\n    pthread_mutexattr_init(&mutex_attributes);\n    pthread_mutexattr_settype(&mutex_attributes, PTHREAD_MUTEX_RECURSIVE);\n    pthread_mutex_init(&globals->js_mutex, &mutex_attributes);\n    pthread_mutexattr_destroy(&mutex_attributes);", "    pthread_mutexattr_t mutex_attributes;\n    if (pthread_mutexattr_init(&mutex_attributes) != 0) {\n        free(globals);\n        capsule_init_error(env, \"Cannot initialize mutex attributes.\");\n        return 0;\n    }\n    int mutex_result = pthread_mutexattr_settype(&mutex_attributes, PTHREAD_MUTEX_RECURSIVE);\n    if (mutex_result == 0) {\n        mutex_result = pthread_mutex_init(&globals->js_mutex, &mutex_attributes);\n    }\n    pthread_mutexattr_destroy(&mutex_attributes);\n    if (mutex_result != 0) {\n        free(globals);\n        capsule_init_error(env, \"Cannot initialize QuickJS mutex.\");\n        return 0;\n    }")
s = replace(s, "    jclass cls_unit = (*env)->GetObjectArrayElement(env, classes, 0);\n    set_cls_unit(env, cls_unit);\n    jclass cls_ubyte_array = (*env)->GetObjectArrayElement(env, classes, 1);\n    set_cls_ubyte_array(env, cls_ubyte_array);\n\n    jthrowable class_exception = try_catch_java_exceptions(env);", "    jclass cls_unit = (*env)->GetObjectArrayElement(env, classes, 0);\n    if (cls_unit != NULL && !(*env)->ExceptionCheck(env)) {\n        set_cls_unit(env, cls_unit);\n        (*env)->DeleteLocalRef(env, cls_unit);\n    } else {\n        capsule_init_error(env, \"Missing Kotlin Unit class.\");\n    }\n    if (!(*env)->ExceptionCheck(env)) {\n        jclass cls_ubyte_array = (*env)->GetObjectArrayElement(env, classes, 1);\n        if (cls_ubyte_array != NULL && !(*env)->ExceptionCheck(env)) {\n            set_cls_ubyte_array(env, cls_ubyte_array);\n            (*env)->DeleteLocalRef(env, cls_ubyte_array);\n        } else {\n            capsule_init_error(env, \"Missing Kotlin UByteArray class.\");\n        }\n    }\n\n    jthrowable class_exception = try_catch_java_exceptions(env);")
s = replace(s, "    jclass cls = cls_memory_usage(env);\n    jobject usage = (*env)->NewObject(env, cls, method_memory_usage_init(env),", "    jclass cls = cls_memory_usage(env);\n    if (cls == NULL || (*env)->ExceptionCheck(env)) {\n        pthread_mutex_unlock(&globals->js_mutex);\n        capsule_init_error(env, \"Missing QuickJS MemoryUsage class.\");\n        return NULL;\n    }\n    jmethodID constructor = method_memory_usage_init(env);\n    if (constructor == NULL || (*env)->ExceptionCheck(env)) {\n        pthread_mutex_unlock(&globals->js_mutex);\n        capsule_init_error(env, \"Missing QuickJS MemoryUsage constructor.\");\n        return NULL;\n    }\n    jobject usage = (*env)->NewObject(env, cls, constructor,")

# Only the two explicit class setters and MemoryUsage lookup are changed.
# Other generated JNI call sites still require independent review.
generated = root / "jni/jni_globals_generated.c"
j = generated.read_text(encoding="utf-8")
j = replace(j, "    if (_cls_unit != NULL) {\n        (*env)->DeleteGlobalRef(env, _cls_unit);\n    }\n    _cls_unit = (*env)->NewGlobalRef(env, cls);", "    jclass replacement = (*env)->NewGlobalRef(env, cls);\n    if (replacement == NULL) {\n        if (!(*env)->ExceptionCheck(env)) {\n            jclass error = (*env)->FindClass(env, \"java/lang/OutOfMemoryError\");\n            if (error != NULL) {\n                (*env)->ThrowNew(env, error, \"Cannot retain QuickJS class reference.\");\n                (*env)->DeleteLocalRef(env, error);\n            }\n        }\n        return;\n    }\n    if (_cls_unit != NULL) {\n        (*env)->DeleteGlobalRef(env, _cls_unit);\n    }\n    _cls_unit = replacement;")
j = replace(j, "    if (_cls_ubyte_array != NULL) {\n        (*env)->DeleteGlobalRef(env, _cls_ubyte_array);\n    }\n    _cls_ubyte_array = (*env)->NewGlobalRef(env, cls);", "    jclass replacement = (*env)->NewGlobalRef(env, cls);\n    if (replacement == NULL) {\n        if (!(*env)->ExceptionCheck(env)) {\n            jclass error = (*env)->FindClass(env, \"java/lang/OutOfMemoryError\");\n            if (error != NULL) {\n                (*env)->ThrowNew(env, error, \"Cannot retain QuickJS class reference.\");\n                (*env)->DeleteLocalRef(env, error);\n            }\n        }\n        return;\n    }\n    if (_cls_ubyte_array != NULL) {\n        (*env)->DeleteGlobalRef(env, _cls_ubyte_array);\n    }\n    _cls_ubyte_array = replacement;")
j = replace(j, "        jclass cls = (*env)->FindClass(env, \"com/dokar/quickjs/MemoryUsage\");\n        _cls_memory_usage = (*env)->NewGlobalRef(env, cls);", "        jclass cls = (*env)->FindClass(env, \"com/dokar/quickjs/MemoryUsage\");\n        if (cls == NULL || (*env)->ExceptionCheck(env)) return NULL;\n        _cls_memory_usage = (*env)->NewGlobalRef(env, cls);\n        (*env)->DeleteLocalRef(env, cls);")

# The one-runtime policy protects the process-global JNI cache from
# overlapping initialization and teardown. It is not a general JNI sandbox.
s = replace(s, "#ifdef CAPSULE_SOURCE_ONLY\n#define CAPSULE_MEMORY_MAX (8L * 1024 * 1024)\n#define CAPSULE_STACK_MAX (256L * 1024)\n#endif", "#ifdef CAPSULE_SOURCE_ONLY\n#include <stdatomic.h>\n#define CAPSULE_MEMORY_MAX (8L * 1024 * 1024)\n#define CAPSULE_STACK_MAX (256L * 1024)\n/* Generated JNI class/method caches and VM state are process-global.\n * Restrict ownership to one live runtime until the cache is redesigned.\n * Keep ownership through context/globals destruction and runtime free. */\nstatic atomic_int capsule_runtime_active = 0;\n#endif")
s = replace(s, "    JSRuntime *runtime = JS_NewRuntime();\n#ifdef CAPSULE_SOURCE_ONLY\n    if (runtime != NULL) {\n        JS_SetMemoryLimit(runtime, CAPSULE_MEMORY_MAX);\n        JS_SetMaxStackSize(runtime, CAPSULE_STACK_MAX);\n    }\n#endif\n    return (jlong) runtime;", "#ifdef CAPSULE_SOURCE_ONLY\n    if (atomic_exchange(&capsule_runtime_active, 1) != 0) {\n        capsule_init_error(env, \"QuickJS runtime already active\");\n        return 0;\n    }\n#endif\n    JSRuntime *runtime = JS_NewRuntime();\n#ifdef CAPSULE_SOURCE_ONLY\n    if (runtime != NULL) {\n        JS_SetMemoryLimit(runtime, CAPSULE_MEMORY_MAX);\n        JS_SetMaxStackSize(runtime, CAPSULE_STACK_MAX);\n    } else {\n        atomic_store(&capsule_runtime_active, 0);\n    }\n#endif\n    return (jlong) runtime;")
s = replace(s, "    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);\n    JS_FreeRuntime(runtime);\n}", "    JSRuntime *runtime = runtime_from_ptr(env, runtime_ptr);\n    if (runtime == NULL) return;\n    JS_FreeRuntime(runtime);\n#ifdef CAPSULE_SOURCE_ONLY\n    atomic_store(&capsule_runtime_active, 0);\n#endif\n}")
j = replace(j, "        jclass cls = (*env)->FindClass(env, \"com/dokar/quickjs/QuickJsException\");\n        _cls_quick_js_exception = (*env)->NewGlobalRef(env, cls);", "        jclass cls = (*env)->FindClass(env, \"com/dokar/quickjs/QuickJsException\");\n        if (cls == NULL || (*env)->ExceptionCheck(env)) return NULL;\n        _cls_quick_js_exception = (*env)->NewGlobalRef(env, cls);\n        (*env)->DeleteLocalRef(env, cls);")

# Do not invoke a JNI constructor after a failed lookup or overwrite an
# existing VM exception while attempting to report a JavaScript error.
exceptions = root / "jni/exception_util.c"
x = exceptions.read_text(encoding="utf-8")
x = replace(x, "    jthrowable exception = (*env)->NewObject(env, cls_quick_js_exception(env),\n                                             method_quick_js_exception_init(env),\n                                             java_message);", "    jclass cls = cls_quick_js_exception(env);\n    if (cls == NULL || (*env)->ExceptionCheck(env)) {\n        (*env)->DeleteLocalRef(env, java_message);\n        return NULL;\n    }\n    jmethodID constructor = method_quick_js_exception_init(env);\n    if (constructor == NULL || (*env)->ExceptionCheck(env)) {\n        (*env)->DeleteLocalRef(env, java_message);\n        return NULL;\n    }\n    jthrowable exception = (*env)->NewObject(env, cls, constructor, java_message);")
x = replace(x, "    jthrowable exception = (*env)->NewObject(env, cls_quick_js_exception(env),\n                                             method_quick_js_exception_init_with_stack(env),\n                                             j_message, j_stack);", "    jclass cls = cls_quick_js_exception(env);\n    if (cls == NULL || (*env)->ExceptionCheck(env)) {\n        delete_local_ref(env, j_message);\n        delete_local_ref(env, j_stack);\n        return NULL;\n    }\n    jmethodID constructor = method_quick_js_exception_init_with_stack(env);\n    if (constructor == NULL || (*env)->ExceptionCheck(env)) {\n        delete_local_ref(env, j_message);\n        delete_local_ref(env, j_stack);\n        return NULL;\n    }\n    jthrowable exception = (*env)->NewObject(env, cls, constructor, j_message, j_stack);")
x = replace(x, "    jstring java_message = jni_string_from_utf8(env, message, message_length);", "    if ((*env)->ExceptionCheck(env)) return NULL;\n    jstring java_message = jni_string_from_utf8(env, message, message_length);")
x = replace(x, "        if (exception_class != NULL) {\n            (*env)->ThrowNew(env, exception_class, formatting_failure_message);\n        }", "        if (exception_class != NULL && !(*env)->ExceptionCheck(env)) {\n            (*env)->ThrowNew(env, exception_class, formatting_failure_message);\n        } else if (!(*env)->ExceptionCheck(env)) {\n            jclass fallback = (*env)->FindClass(env, \"java/lang/IllegalStateException\");\n            if (fallback != NULL) {\n                (*env)->ThrowNew(env, fallback, formatting_failure_message);\n                (*env)->DeleteLocalRef(env, fallback);\n            }\n        }")
x = replace(x, "    char *read_stack = NULL;\n    if (stack == NULL) {", "    if ((*env)->ExceptionCheck(env)) return NULL;\n    char *read_stack = NULL;\n    if (stack == NULL) {")
exceptions.write_text(x, encoding="utf-8")
generated.write_text(j, encoding="utf-8")
k = replace(k, "        } catch (error: QuickJsException) {\n            close()\n            throw error\n        }\n        try {\n            // Module-loader installation", "        } catch (error: Throwable) {\n            try {\n                close()\n            } catch (cleanupError: Throwable) {\n                if (cleanupError !== error) error.addSuppressed(cleanupError)\n            }\n            throw error\n        }\n        try {\n            // Module-loader installation")
k = replace(k, "        } catch (error: Throwable) {\n            close()\n            throw error\n        }\n    }\n\n    actual fun addTypeConverters", "        } catch (error: Throwable) {\n            try {\n                close()\n            } catch (cleanupError: Throwable) {\n                if (cleanupError !== error) error.addSuppressed(cleanupError)\n            }\n            throw error\n        }\n    }\n\n    actual fun addTypeConverters")

strings.write_text(u, encoding="utf-8")
interrupt.write_text(i, encoding="utf-8")
interrupt_header.write_text(h, encoding="utf-8")
wrapper.write_text(k, encoding="utf-8")
# Keep the pinned wrapper ABI and its license intact.
jni.write_text(s, encoding="utf-8")
module.write_text(m, encoding="utf-8")
