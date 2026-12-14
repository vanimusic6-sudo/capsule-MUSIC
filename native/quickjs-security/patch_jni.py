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

s = replace(s, """#include "jni_string_util.h"""", """#include "jni_string_util.h"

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

wrapper.write_text(k, encoding="utf-8")
# Keep the pinned wrapper ABI and its license intact.
jni.write_text(s, encoding="utf-8")
module.write_text(m, encoding="utf-8")
