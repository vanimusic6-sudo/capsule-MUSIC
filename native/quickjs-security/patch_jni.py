#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Reject binary objects at the JNI boundary as well as in the engine."""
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
# Keep the pinned wrapper ABI and its license intact.
jni.write_text(s, encoding="utf-8")
module.write_text(m, encoding="utf-8")
