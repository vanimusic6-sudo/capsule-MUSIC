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
# Keep the pinned wrapper ABI and its license intact.
jni.write_text(s, encoding="utf-8")
module.write_text(m, encoding="utf-8")
