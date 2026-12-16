#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a local ARM64-only diagnostic AAR; verify exact JNI bytes in the APK."""
import hashlib
import io
import json
import re
import stat
import struct
import subprocess
import tempfile
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path, PurePosixPath

GROUP = "io.github.dokar3"
MODULE = "quickjs-kt-android"
VERSION = "1.0.18"
# Trust-on-first-observation pin: identical AAR digest independently recorded
# by DEV and TEST CI of ccb741d. Not an upstream signature or source audit.
WRAPPER_SHA256 = "bc0481d4a4d7d72369f78ae1bcee73845d08d3b492b3a2e419c4e3dc2645c356"
LOCAL = VERSION + "-capsule-source-only"
BASE = "https://repo.maven.apache.org/maven2/io/github/dokar3/" + MODULE + "/" + VERSION + "/"
STEM = MODULE + "-" + VERSION
JNI = "jni/arm64-v8a/libquickjs.so"
APK_JNI = "lib/arm64-v8a/libquickjs.so"
LIMIT = 64 * 1024 * 1024
NS = "{http://maven.apache.org/POM/4.0.0}"

def require(condition, message):
    if not condition:
        raise SystemExit(message)

def sha(data):
    return hashlib.sha256(data).hexdigest()

class RejectMavenRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        # Refuse before the standard handler can contact the redirect target.
        raise SystemExit("Unexpected Maven redirect")

def download(name, base=BASE):
    opener = urllib.request.build_opener(RejectMavenRedirect())
    with opener.open(base + name, timeout=60) as response:
        require(response.geturl() == base + name, "Unexpected Maven redirect")
        data = response.read(LIMIT + 1)
    require(0 < len(data) <= LIMIT, "Invalid Maven response size")
    return data

# Independently reviewed pins; keep in sync with build.sh only after review.
EXPECTED_SOURCE_REVISIONS = (
    b"wrapper=673a6df92081f53adfb45567d8f38de310ca097a\n"
    b"engine=04be246001599f5995fa2f2d8c91a0f198d3f34c\n"
    b"c-vector=774773d4cb1e66dd736e90e7f482d4f22af464c6\n"
)

# Exact output contract of build.sh. The checksum list detects corruption
# and missing evidence, not a malicious builder that can rewrite every hash.
CANDIDATE_FILES = frozenset({
    "engine.patch", "jni.patch", "libquickjs.so", "source-revisions.txt",
    "ndk-source.properties", "quickjs-kt-APACHE-2.0.txt", "quickjs-MIT.txt",
    "c-vector-MIT.txt", "sanitizer-reader.txt", "sanitizer-source-only.txt",
    "elf-header.txt", "jni-symbols.txt", "elf-program-headers.txt",
    "parser-fuzz.txt",
})

def bounded_file(path, limit):
    require(not path.is_symlink() and path.is_file(), "Missing or invalid candidate file: " + path.name)
    with path.open("rb") as stream:
        data = stream.read(limit + 1)
    require(0 < len(data) <= limit, "Invalid candidate file size: " + path.name)
    return data

def verify_elf(lib):
    """Check actual ELF64 program headers, not only a saved readelf report.

    This is a bounded packaging policy, not a general ELF loader or a signature.
    """
    require(len(lib) >= 64 and lib[:7] == b"\x7fELF\x02\x01\x01",
            "Not little-endian ELF64")
    (kind, machine, version, _, phoff, _, _, ehsize, phentsize, phnum,
     _, _, _) = struct.unpack_from("<HHIQQQIHHHHHH", lib, 16)
    require(kind == 3 and machine == 183 and version == 1 and ehsize == 64,
            "Not ARM64 shared ELF")
    require(phentsize == 56 and 1 <= phnum <= 128 and
            64 <= phoff <= len(lib) and phnum * phentsize <= len(lib) - phoff,
            "Invalid ELF program header table")
    stack_count = relro_count = 0
    dynamic = None
    executable_load = writable_load = False
    for i in range(phnum):
        tag, flags, offset, _, _, filesz, memsz, _ = struct.unpack_from(
            "<IIQQQQQQ", lib, phoff + i * phentsize)
        require(offset <= len(lib) and filesz <= len(lib) - offset,
                "ELF segment exceeds file")
        if tag == 1:  # PT_LOAD
            require(filesz <= memsz, "Invalid ELF load segment size")
            require(flags & 3 != 3, "Writable executable ELF load segment")
            executable_load |= bool(flags & 1 and memsz)
            writable_load |= bool(flags & 2 and memsz)
        elif tag == 0x6474E551:  # PT_GNU_STACK
            stack_count += 1
            require(flags & 1 == 0, "Executable ELF stack")
        elif tag == 0x6474E552:  # PT_GNU_RELRO
            relro_count += 1
            require(memsz > 0, "Empty ELF RELRO")
        elif tag == 2:  # PT_DYNAMIC
            require(dynamic is None and 16 <= filesz <= 1024 * 1024 and filesz % 16 == 0,
                    "Invalid ELF dynamic table")
            dynamic = (offset, filesz)
        elif tag == 3:  # PT_INTERP is not needed by this shared JNI library
            raise SystemExit("Unexpected ELF interpreter")
    require(stack_count == 1 and relro_count == 1 and executable_load and writable_load,
            "Missing required ELF segment protection")
    require(dynamic is not None, "Missing ELF dynamic table")
    offset, size = dynamic
    now = terminated = False
    for position in range(offset, offset + size, 16):
        tag, value = struct.unpack_from("<qQ", lib, position)
        if tag == 0:  # DT_NULL
            terminated = True
            break
        require(tag != 22 and not (tag == 30 and value & 4),
                "ELF text relocations")
        # DT_BIND_NOW, DF_BIND_NOW, or DF_1_NOW.
        now |= tag == 24 or (tag == 30 and bool(value & 8)) or (
            tag == 0x6FFFFFFB and bool(value & 1))
    require(terminated and now, "ELF dynamic table lacks immediate binding")


def candidate(directory):
    directory = Path(directory)
    records = bounded_file(directory / "SHA256SUMS", 16384).decode("ascii").splitlines()
    digests = {}
    for record in records:
        match = re.fullmatch(r"([0-9a-f]{64})  ([a-zA-Z0-9_.-]+)", record)
        require(match is not None, "Invalid candidate checksum record")
        digest, name = match.groups()
        require(name in CANDIDATE_FILES and name not in digests, "Unexpected or duplicate candidate checksum record")
        digests[name] = digest
    require(digests.keys() == CANDIDATE_FILES, "Incomplete candidate evidence")
    lib = b""
    for name in sorted(CANDIDATE_FILES):
        data = bounded_file(directory / name, LIMIT)
        require(sha(data) == digests[name], "Candidate checksum mismatch: " + name)
        if name == "source-revisions.txt":
            require(data == EXPECTED_SOURCE_REVISIONS,
                    "Candidate source revisions differ from reviewed pins")
        if name == "libquickjs.so":
            lib = data
        if name == "jni-symbols.txt":
            verify_jni_symbols(data.decode("ascii").splitlines())
    verify_elf(lib)
    return lib

def checked_entries(archive):
    entries = archive.infolist()
    names = [x.filename for x in entries]
    require(len(names) == len(set(names)), "Duplicate ZIP entries")
    require(sum(x.file_size for x in entries) <= 4 * LIMIT, "ZIP exceeds expanded size limit")
    for entry in entries:
        name = entry.filename
        require(not name.startswith("/") and "\\" not in name
                and ".." not in PurePosixPath(name).parts
                and not stat.S_ISLNK(entry.external_attr >> 16)
                and not entry.flag_bits & 1, "Unsafe ZIP entry")
    return entries

def rewrite_aar(raw, lib):
    output = io.BytesIO()
    with zipfile.ZipFile(io.BytesIO(raw)) as source:
        entries = checked_entries(source)
        require("classes.jar" in source.namelist(), "Missing Android wrapper classes")
        old = [e.filename for e in entries if e.filename.endswith(".so")]
        require(JNI in old and all(re.fullmatch(r"jni/(arm64-v8a|armeabi-v7a|x86|x86_64)/libquickjs\.so", n) for n in old),
                "Unexpected upstream native payload")
        with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED) as target:
            for entry in entries:
                if not entry.filename.startswith("jni/"):
                    target.writestr(entry, source.read(entry))
            # Keep the replacement entry deterministic across repeated packaging.
            info = zipfile.ZipInfo(JNI, date_time=(1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = (stat.S_IFREG | 0o644) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            target.writestr(info, lib)
    result = output.getvalue()
    with zipfile.ZipFile(io.BytesIO(result)) as check:
        entries = checked_entries(check)
        require([e.filename for e in entries if e.filename.endswith(".so")] == [JNI]
                and check.read(JNI) == lib and check.testzip() is None, "Rewritten AAR verification failed")
    return result

def local_pom():
    # Fixed dependency manifest reviewed against the published 1.0.18 POM.
    # Never let downloaded XML add repositories, profiles or dependencies.
    ET.register_namespace("", NS[1:-1])
    root = ET.Element(NS + "project")
    def add(parent, tag, value=None):
        node = ET.SubElement(parent, NS + tag)
        node.text = value
        return node
    for tag, value in (("modelVersion", "4.0.0"), ("groupId", GROUP),
                       ("artifactId", MODULE), ("version", LOCAL),
                       ("packaging", "aar")):
        add(root, tag, value)
    licenses = add(root, "licenses")
    license_node = add(licenses, "license")
    add(license_node, "name", "Apache License, Version 2.0")
    add(license_node, "url", "https://www.apache.org/licenses/LICENSE-2.0.txt")
    dependencies = add(root, "dependencies")
    for group, artifact, version, scope in (
        ("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.21", "compile"),
        ("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.11.0", "runtime"),
    ):
        dep = add(dependencies, "dependency")
        for tag, value in (("groupId", group), ("artifactId", artifact),
                           ("version", version), ("scope", scope)):
            add(dep, tag, value)
        if artifact == "kotlinx-coroutines-core-jvm":
            exclusions = add(dep, "exclusions")
            for excluded in ("kotlin-stdlib-common", "kotlin-test-common",
                             "kotlin-test-annotations-common"):
                exclusion = add(exclusions, "exclusion")
                add(exclusion, "groupId", "org.jetbrains.kotlin")
                add(exclusion, "artifactId", excluded)
    return ET.tostring(root, encoding="utf-8", xml_declaration=True)

ROOT_MODULE = "quickjs-kt"
ROOT_BASE = "https://repo.maven.apache.org/maven2/io/github/dokar3/" + ROOT_MODULE + "/" + VERSION + "/"
ROOT_STEM = ROOT_MODULE + "-" + VERSION
OWNER_URL = "../../" + ROOT_MODULE + "/" + VERSION + "/" + ROOT_STEM + ".module"
ANDROID_URL = "../../" + MODULE + "/" + VERSION + "/" + STEM + ".module"

def identity(component):
    return (component.get("group"), component.get("module"), component.get("version"))

def metadata_digest(metadata, load_root):
    component = metadata.get("component", {})
    target = (GROUP, MODULE, VERSION)
    owner = (GROUP, ROOT_MODULE, VERSION)
    if identity(component) == target and "url" not in component:
        pass
    elif identity(component) == owner and component.get("url") == OWNER_URL:
        # Gradle target publications may name their KMP owner instead of
        # themselves. Accept only the exact pinned owner and a reciprocal
        # available-at reference; never follow a downloaded arbitrary URL.
        root = load_root()
        root_component = root.get("component", {})
        require(identity(root_component) == owner and "url" not in root_component,
                "Unexpected KMP root identity")
        links = [v.get("available-at", {}) for v in root.get("variants", [])]
        require(any(identity(link) == target and link.get("url") == ANDROID_URL for link in links),
                "KMP root does not reference pinned Android publication")
    else:
        # Do not print arbitrary remote metadata. Indicate which expected
        # fields matched to make future failures actionable.
        raise SystemExit("Unexpected upstream module metadata identity: "
                         + "group_match=" + str(component.get("group") == GROUP)
                         + " version_match=" + str(component.get("version") == VERSION)
                         + " android_module=" + str(component.get("module") == MODULE)
                         + " root_module=" + str(component.get("module") == ROOT_MODULE)
                         + " owner_url_match=" + str(component.get("url") == OWNER_URL))
    files = [f for v in metadata.get("variants", []) for f in v.get("files", []) if f.get("url") == STEM + ".aar"]
    identities = {(f.get("sha256"), f.get("size")) for f in files}
    require(len(identities) == 1, "Missing or ambiguous Android artifact digest")
    expected, size = identities.pop()
    require(isinstance(expected, str) and re.fullmatch(r"[a-f0-9]{64}", expected)
            and type(size) is int and 0 < size <= LIMIT, "Invalid Android artifact digest or size")
    return expected, size

def verify_wrapper(raw, expected, size):
    require(expected == WRAPPER_SHA256, "Published wrapper digest changed; manual review required")
    require(sha(raw) == WRAPPER_SHA256 and len(raw) == size, "Wrapper artifact checksum mismatch")

def prepare(directory, destination):
    lib = candidate(directory)
    metadata = json.loads(download(STEM + ".module"))
    expected, size = metadata_digest(
        metadata, lambda: json.loads(download(ROOT_STEM + ".module", ROOT_BASE)))
    require(expected == WRAPPER_SHA256, "Published wrapper digest changed; manual review required")
    raw = download(STEM + ".aar")
    verify_wrapper(raw, expected, size)
    pom = local_pom()
    patched = rewrite_aar(raw, lib)
    out = Path(destination) / GROUP.replace(".", "/") / MODULE / LOCAL
    out.mkdir(parents=True, exist_ok=False)
    local_stem = MODULE + "-" + LOCAL
    (out / (local_stem + ".pom")).write_bytes(pom)
    (out / (local_stem + ".aar")).write_bytes(patched)
    print("Original wrapper AAR SHA-256:", sha(raw))
    print("Patched wrapper AAR SHA-256:", sha(patched))
    print("Verified source-only JNI SHA-256:", sha(lib))

def verify_apk(directory, apk):
    lib = candidate(directory)
    with zipfile.ZipFile(apk) as archive:
        # APKs can be larger than the AAR size budget; inspect names and only read JNI.
        libs = [x for x in archive.infolist() if x.filename.rsplit("/", 1)[-1] == "libquickjs.so"]
        require(len(libs) == 1 and libs[0].filename == APK_JNI and libs[0].file_size == len(lib),
                "APK must contain exactly one ARM64 QuickJS library")
        require(archive.read(libs[0]) == lib, "APK contains wrong or modified QuickJS binary")
    print("APK source-only JNI verified SHA-256:", sha(lib))


# Check class definitions in actual final DEX, not names in a mapping report.
# Use the SDK dexdump parser; no DEX code is executed.
MEMORY_CLASS = "Lcom/dokar/quickjs/MemoryUsage;"
QUICKJS_CLASS = "Lcom/dokar/quickjs/QuickJs;"
EXCEPTION_CLASS = "Lcom/dokar/quickjs/QuickJsException;"
PROPERTY_CLASS = "Lcom/dokar/quickjs/binding/JsProperty;"
FUNCTION_CLASS = "Lcom/dokar/quickjs/binding/JsFunction;"
OBJECT_CLASS = "Lcom/dokar/quickjs/binding/JsObject;"
MEMORY_CTOR = "(" + "J" * 26 + ")V"
JNI_CLASSES = (MEMORY_CLASS, QUICKJS_CLASS, EXCEPTION_CLASS, PROPERTY_CLASS,
               FUNCTION_CLASS, OBJECT_CLASS)

# Exact descriptors from pinned QuickJs.jni.kt and jni_globals_generated.c.
# Require native methods to be instance native methods, callbacks to be
# instance methods, and named fields to be instance fields. Public access
# is required for the existing MemoryUsage constructor gate.
JNI_NATIVE_METHODS = {
    "newRuntime": "()J",
    "newContext": "(J)J",
    "initGlobals": "(JJ[Ljava/lang/Class;Z)J",
    "releaseGlobals": "(JJ)V",
    "releaseRuntime": "(J)V",
    "releaseContext": "(J)V",
    "defineObject": "(JJJLjava/lang/String;[Lcom/dokar/quickjs/binding/JsProperty;[Lcom/dokar/quickjs/binding/JsFunction;)J",
    "defineFunction": "(JJLjava/lang/String;Z)V",
    "gc": "(JJ)V",
    "nativeGetVersion": "()Ljava/lang/String;",
    "setMemoryLimit": "(JJJ)V",
    "setMaxStackSize": "(JJJ)V",
    "installInterrupt": "(J)J",
    "freeInterrupt": "(JJ)V",
    "requestInterrupt": "(J)V",
    "updateStackTop": "(J)V",
    "resetInterrupt": "(JJ)V",
    "wasInterrupted": "(J)Z",
    "pollInterrupt": "(J)Z",
    "clearPendingJobs": "(JJJ)V",
    "getMemoryUsage": "(JJ)Lcom/dokar/quickjs/MemoryUsage;",
    "compile": "(JJLjava/lang/String;Ljava/lang/String;Z)[B",
    "resolveModuleGraphBytecode": "(JJ[B)Ljava/lang/String;",
    "evaluate": "(JJLjava/lang/String;Ljava/lang/String;Z)J",
    "evaluateBytecode": "(JJ[B)J",
    "invokeJsFunction": "(JJJ[Ljava/lang/Object;)V",
    "executePendingJob": "(JJ)Z",
    "getEvaluateResult": "(JJJ)Ljava/lang/Object;",
    "isEvaluateResultPending": "(JJJ)Z",
    "getEvaluateResultPromiseId": "(JJJ)J",
    "releaseEvaluateResult": "(JJJ)V",
}
def verify_jni_symbols(lines):
    prefix = "Java_com_dokar_quickjs_QuickJs_"
    expected = {prefix + name for name in JNI_NATIVE_METHODS}
    observed = []
    for line in lines:
        fields = line.split()
        if not fields or not fields[-1].startswith(prefix):
            continue
        require(len(fields) == 8 and fields[3:6] == ["FUNC", "GLOBAL", "DEFAULT"]
                and fields[6].isdigit(), "Invalid JNI symbol definition")
        observed.append(fields[-1])
    require(len(observed) == len(expected) and set(observed) == expected,
            "Native JNI symbol contract differs from reviewed declarations")
    print("Native ELF JNI symbols verified:", len(observed))


JNI_CALLBACK_METHODS = {
    "onCallGetter": "(JLjava/lang/String;)Ljava/lang/Object;",
    "onCallSetter": "(JLjava/lang/String;Ljava/lang/Object;)V",
    "onCallFunction": "(JLjava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;",
    "setEvalException": "(Ljava/lang/Throwable;)V",
    "setUnhandledPromiseRejection": "(JLjava/lang/Object;)V",
    "clearHandledPromiseRejection": "(J)V",
}
# key = (class, kind, name, descriptor); value = (required flags, forbidden flags)
JNI_MEMBERS = {
    **{(QUICKJS_CLASS, "method", name, sig): (0x100, 0x8 | 0x400)
       for name, sig in JNI_NATIVE_METHODS.items()},
    **{(QUICKJS_CLASS, "method", name, sig): (0, 0x8 | 0x100 | 0x400)
       for name, sig in JNI_CALLBACK_METHODS.items()},
    (MEMORY_CLASS, "method", "<init>", MEMORY_CTOR): (0x1, 0x8 | 0x100 | 0x400),
    (EXCEPTION_CLASS, "method", "<init>", "(Ljava/lang/String;)V"): (0, 0x8 | 0x100 | 0x400),
    (EXCEPTION_CLASS, "method", "<init>", "(Ljava/lang/String;Ljava/lang/String;)V"): (0, 0x8 | 0x100 | 0x400),
    (OBJECT_CLASS, "method", "<init>", "(Ljava/util/Map;)V"): (0, 0x8 | 0x100 | 0x400),
    **{(PROPERTY_CLASS, "field", name, sig): (0, 0x8)
       for name, sig in (("name", "Ljava/lang/String;"), ("configurable", "Z"),
                         ("writable", "Z"), ("enumerable", "Z"))},
    **{(FUNCTION_CLASS, "field", name, sig): (0, 0x8)
       for name, sig in (("name", "Ljava/lang/String;"), ("isAsync", "Z"))},
}

def dex_contract(lines):
    classes = dict.fromkeys(JNI_CLASSES, 0)
    members = dict.fromkeys(JNI_MEMBERS, 0)
    current = kind = name = signature = None
    for line in lines:
        line = line.strip()
        match = re.fullmatch(r"Class descriptor\s*:\s*'([^']+)'", line)
        if match:
            current = match.group(1)
            if current in classes:
                classes[current] += 1
            kind = name = signature = None
            continue
        if current not in classes:
            continue
        if line.startswith(("Direct methods", "Virtual methods")):
            kind = "method"
            name = signature = None
        elif line.startswith("Instance fields"):
            kind = "field"
            name = signature = None
        elif line.startswith(("Static fields", "Class #")):
            kind = name = signature = None
        elif kind is not None:
            if re.match(r"#\d+\s*:", line):
                name = signature = None
            match = re.fullmatch(r"name\s*:\s*'([^']+)'", line)
            if match:
                name = match.group(1)
            match = re.fullmatch(r"type\s*:\s*'([^']+)'", line)
            if match:
                signature = match.group(1)
            match = re.match(r"access\s*:\s*0x([0-9a-fA-F]+)\b", line)
            if match:
                flags = int(match.group(1), 16)
                key = (current, kind, name, signature)
                if key in JNI_MEMBERS:
                    required, forbidden = JNI_MEMBERS[key]
                    if flags & required == required and not flags & forbidden:
                        members[key] += 1
                name = signature = None
    return classes, members

def verify_dex(apk, dexdump):
    totals = dict.fromkeys(JNI_CLASSES, 0)
    members = dict.fromkeys(JNI_MEMBERS, 0)
    with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory(prefix="quickjs-dex-") as tmp:
        entries = [e for e in archive.infolist() if re.fullmatch(r"classes(?:[2-9]\d*|1\d+)?\.dex", e.filename)]
        require(0 < len(entries) <= 64 and len({e.filename for e in entries}) == len(entries)
                and sum(e.file_size for e in entries) <= 4 * LIMIT, "Invalid APK DEX inventory")
        for entry in entries:
            require(0 < entry.file_size <= LIMIT and not entry.flag_bits & 1, "Invalid APK DEX size")
            dex = Path(tmp) / "input.dex"
            report = Path(tmp) / "report.txt"
            dex.write_bytes(archive.read(entry))
            with report.open("wb") as output:
                result = subprocess.run([dexdump, "-l", "plain", str(dex)],
                                        stdout=output, stderr=subprocess.DEVNULL,
                                        timeout=90, check=False)
            require(result.returncode == 0, "SDK DEX inspection failed")
            require(report.stat().st_size <= 8 * LIMIT, "DEX inspection output too large")
            with report.open(encoding="utf-8", errors="replace") as output:
                found, observed = dex_contract(output)
            for key in totals:
                totals[key] += found[key]
            for key in members:
                members[key] += observed[key]
    missing_classes = [key for key, count in totals.items() if count != 1]
    missing_members = [key for key, count in members.items() if count != 1]
    require(not missing_classes, "Final APK JNI class contract failed: " + repr(missing_classes))
    require(not missing_members, "Final APK JNI member contract failed: " + repr(missing_members))
    print("Final APK DEX: verified", len(totals), "JNI classes and", len(members), "members")

def source_aar(classes, rules, lib):
    # A standalone, minimal AAR; never copy any part of the published AAR.
    require(0 < len(classes) <= LIMIT and 0 < len(rules) <= 65536,
            "Invalid compiled wrapper size")
    with zipfile.ZipFile(io.BytesIO(classes)) as archive:
        entries = checked_entries(archive)
        names = {e.filename for e in entries}
        required_classes = {descriptor[1:-1] + ".class" for descriptor in JNI_CLASSES}
        required_classes.add("com/dokar/quickjs/NativeLibraryLoader.class")
        require(required_classes <= names, "Missing compiled wrapper classes")
        require(all(e.is_dir() or (e.filename.startswith("com/dokar/quickjs/") and
                    e.filename.endswith(".class")) or
                    (e.filename.startswith("META-INF/") and
                     (e.filename.endswith(".kotlin_module") or e.filename == "META-INF/MANIFEST.MF"))
                    for e in entries), "Unexpected compiled wrapper entry")
        require(archive.testzip() is None, "Invalid compiled wrapper ZIP")
    manifest = b'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.dokar.quickjs"><uses-sdk android:minSdkVersion="26"/></manifest>'
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for name, data in (("AndroidManifest.xml", manifest), ("classes.jar", classes),
                           ("proguard.txt", rules), (JNI, lib)):
            info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = (stat.S_IFREG | 0o644) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            archive.writestr(info, data)
    return output.getvalue()


# Independent expected evidence for the two reviewed compilation dependencies.
# Compiler plugins and all other transitive artifacts are not covered by this pin.
EXPECTED_WRAPPER_COMPILE_CLASSPATH = (
    b"org.jetbrains.kotlin:kotlin-stdlib:2.4.21=bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3\n"
    b"org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0=d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa\n"
)


EXPECTED_WRAPPER_FULL_CLASSPATH = EXPECTED_WRAPPER_COMPILE_CLASSPATH + (
    b"org.jetbrains:annotations:23.0.0=7b0f19724082cbfcbc66e5abea2b9bc92cf08a1ea11e191933ed43801eb3cd05\n"
)


def verify_compile_inventory(raw):
    # Exact bytes from matching independent DEV and TEST observations.
    require(raw == EXPECTED_WRAPPER_FULL_CLASSPATH,
            "Complete compile inventory differs from pinned observations")
    print("Verified complete wrapper compile classpath: 3 artifacts")

# Independent expected bytes for the exact observed compiler configuration.
# Plugin resolution itself and other toolchain components are not pinned here.
EXPECTED_COMPILER_CLASSPATH = (
    b"org.jetbrains.kotlin:kotlin-build-tools-api:2.4.21=c5cd6a49bd072b529ae10809111c16a7aa0f92147e95d288354017fd65799461\n"
    b"org.jetbrains.kotlin:kotlin-build-tools-compat:2.4.21=9e71ba89b6d26e46a087d4f8b64bc2f0a774282ea779fc08b26527d0a80d4fe8\n"
    b"org.jetbrains.kotlin:kotlin-build-tools-cri-impl:2.4.21=d1849f9b98033f5333905409074ca90e6a0e17258cd0eb8befa47d795e695841\n"
    b"org.jetbrains.kotlin:kotlin-build-tools-impl:2.4.21=3152b3e1fbaa4d48f3681734a2c0efc438359a48c8a3c5cac00d874670de1377\n"
    b"org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21=ef19419c765e7ac8404465fa026ca8fc4dbb8a822de0fc79aa53c8dce29f1d02\n"
    b"org.jetbrains.kotlin:kotlin-compiler-runner:2.4.21=75cd5956405697559e6925ebc5808449a2e12002d4f017275281ad3d4c0c7985\n"
    b"org.jetbrains.kotlin:kotlin-daemon-client:2.4.21=095903c4c4713bf91a562d226d7ba0464cf5424e76342d487deec494451ab29b\n"
    b"org.jetbrains.kotlin:kotlin-daemon-embeddable:2.4.21=7b3ef24674e5bcffcadfc4e43202ea314194939ecbcdd90a4770b2f1b04e0d07\n"
    b"org.jetbrains.kotlin:kotlin-reflect:1.6.10=3277ac102ae17aad10a55abec75ff5696c8d109790396434b496e75087854203\n"
    b"org.jetbrains.kotlin:kotlin-script-runtime:2.4.21=a658cf5902a1525a06c264a5e42b437e97a6679ddeef8ca641246f270cf6a013\n"
    b"org.jetbrains.kotlin:kotlin-stdlib:2.4.21=bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3\n"
    b"org.jetbrains.kotlin:kotlin-tooling-core:2.4.21=5fc5db083803232857408ed5c25bcc307c703b04bdef6cb2c34ebf4db611a622\n"
    b"org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.0=9860906a1937490bf5f3b06d2f0e10ef451e65b95b269f22daf68a3d1f5065c5\n"
    b"org.jetbrains:annotations:13.0=ace2a10dc8e2d5fd34925ecac03e4988b2c0f851650c94b8cef49ba1bd111478\n"
)


def verify_compiler_inventory(raw):
    require(raw == EXPECTED_COMPILER_CLASSPATH,
            "Compiler classpath differs from pinned observations")
    print("Verified pinned Kotlin compiler classpath: 14 artifacts")


# Matching output hashes from DEV and TEST builds of the device-tested
# baseline 47aba21. Never automatically learn a replacement digest.
REVIEWED_OUTPUT_SHA256 = {
    "classes.jar": "4c3690141ae0011265f0fdeba794454163849b42240b4744055f0154615b8424",
    "libquickjs.so": "b45d75edd743b0e1d8ea58951516cbbcaa2412b1638c955496e909001b1c4d88",
    "source.aar": "df46edef40bf036e3aec6343d098e67c28a5010514feadcbe5239ae7c8e32f50",
}


def verify_reviewed_output_digests(observed):
    require(observed.keys() == REVIEWED_OUTPUT_SHA256.keys(),
            "Incomplete reviewed QuickJS output inventory")
    for name, expected in REVIEWED_OUTPUT_SHA256.items():
        require(observed[name] == expected,
                "QuickJS output differs from reviewed baseline: " + name)


def verify_reviewed_outputs(classes, lib, aar):
    verify_reviewed_output_digests({
        "classes.jar": sha(classes),
        "libquickjs.so": sha(lib),
        "source.aar": sha(aar),
    })
    print("Reviewed QuickJS output hashes verified: classes.jar, libquickjs.so, source.aar")


def prepare_source(directory, wrapper_directory, destination, *, reviewed_baseline=False):
    lib = candidate(directory)
    wrapper = Path(wrapper_directory)
    records = bounded_file(wrapper / "SHA256SUMS", 4096).decode("ascii").splitlines()
    expected = {"classes.jar", "proguard.txt", "source-revisions.txt", "compile-classpath.txt", "compile-classpath-all.txt", "compiler-classpath.txt"}
    digests = {}
    for record in records:
        match = re.fullmatch(r"([0-9a-f]{64})  ([a-zA-Z0-9_.-]+)", record)
        require(match is not None, "Invalid wrapper evidence record")
        digest, name = match.groups()
        require(name in expected and name not in digests, "Unexpected wrapper evidence")
        digests[name] = digest
    require(digests.keys() == expected, "Incomplete wrapper evidence")
    data = {name: bounded_file(wrapper / name, LIMIT) for name in expected}
    require(all(sha(data[name]) == digests[name] for name in expected),
            "Compiled wrapper evidence checksum mismatch")
    require(data["source-revisions.txt"] == EXPECTED_SOURCE_REVISIONS,
            "Compiled wrapper source revisions differ from reviewed pins")
    require(data["compile-classpath.txt"] == EXPECTED_WRAPPER_COMPILE_CLASSPATH,
            "Wrapper compile dependency evidence differs from reviewed pins")
    verify_compile_inventory(data["compile-classpath-all.txt"])
    verify_compiler_inventory(data["compiler-classpath.txt"])
    patched = source_aar(data["classes.jar"], data["proguard.txt"], lib)
    if reviewed_baseline:
        verify_reviewed_outputs(data["classes.jar"], lib, patched)
    out = Path(destination) / GROUP.replace(".", "/") / MODULE / LOCAL
    out.mkdir(parents=True, exist_ok=False)
    local_stem = MODULE + "-" + LOCAL
    (out / (local_stem + ".pom")).write_bytes(local_pom())
    (out / (local_stem + ".aar")).write_bytes(patched)
    print("Source-built Kotlin classes SHA-256:", sha(data["classes.jar"]))
    print("Source-built Android AAR SHA-256:", sha(patched))
    print("Verified source-only JNI SHA-256:", sha(lib))

if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "verify-elf":
        verify_elf(bounded_file(Path(sys.argv[2]), LIMIT))
        print("Binary ELF protection checks passed")
    elif len(sys.argv) == 3 and sys.argv[1] == "verify-jni-symbols":
        verify_jni_symbols(bounded_file(Path(sys.argv[2]), LIMIT).decode("ascii").splitlines())
    elif len(sys.argv) == 4 and sys.argv[1] == "verify-dex":
        verify_dex(sys.argv[2], sys.argv[3])
    elif len(sys.argv) == 5 and sys.argv[1] == "prepare-source":
        prepare_source(sys.argv[2], sys.argv[3], sys.argv[4], reviewed_baseline=True)
    else:
        require(len(sys.argv) == 4 and sys.argv[1] == "verify-apk",
                "Usage: verify-elf ELF | verify-jni-symbols REPORT | verify-dex APK DEXDUMP | prepare-source CANDIDATE WRAPPER DEST | verify-apk CANDIDATE APK")
        verify_apk(sys.argv[2], sys.argv[3])
