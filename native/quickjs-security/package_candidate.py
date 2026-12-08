#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a local ARM64-only diagnostic AAR; verify exact JNI bytes in the APK."""
import hashlib
import io
import json
import re
import stat
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path, PurePosixPath

GROUP = "io.github.dokar3"
MODULE = "quickjs-kt-android"
VERSION = "1.0.18"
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

def download(name):
    with urllib.request.urlopen(BASE + name, timeout=60) as response:
        require(response.geturl() == BASE + name, "Unexpected Maven redirect")
        data = response.read(LIMIT + 1)
    require(0 < len(data) <= LIMIT, "Invalid Maven response size")
    return data

def candidate(directory):
    directory = Path(directory)
    lib = (directory / "libquickjs.so").read_bytes()
    require(0 < len(lib) <= LIMIT, "Invalid candidate size")
    records = (directory / "SHA256SUMS").read_text(encoding="ascii").splitlines()
    expected = [x.split()[0] for x in records if x.endswith("  libquickjs.so")]
    require(expected == [sha(lib)], "Candidate library checksum mismatch")
    require(lib[:4] == b"\x7fELF" and lib[4:6] == b"\x02\x01"
            and int.from_bytes(lib[18:20], "little") == 183, "Not ARM64 ELF")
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
            target.writestr(JNI, lib)
    result = output.getvalue()
    with zipfile.ZipFile(io.BytesIO(result)) as check:
        entries = checked_entries(check)
        require([e.filename for e in entries if e.filename.endswith(".so")] == [JNI]
                and check.read(JNI) == lib and check.testzip() is None, "Rewritten AAR verification failed")
    return result

def local_pom(raw):
    root = ET.fromstring(raw)
    for tag, expected in (("groupId", GROUP), ("artifactId", MODULE), ("version", VERSION), ("packaging", "aar")):
        require(root.findtext(NS + tag) == expected, "Unexpected upstream POM " + tag)
    require(root.find(NS + "parent") is None and root.find(NS + "repositories") is None,
            "Unexpected POM resolution configuration")
    root.find(NS + "version").text = LOCAL
    ET.register_namespace("", NS[1:-1])
    return ET.tostring(root, encoding="utf-8", xml_declaration=True)

def prepare(directory, destination):
    lib = candidate(directory)
    metadata = json.loads(download(STEM + ".module"))
    component = metadata.get("component", {})
    require((component.get("group"), component.get("module"), component.get("version")) == (GROUP, MODULE, VERSION),
            "Unexpected upstream module metadata identity")
    files = [f for v in metadata.get("variants", []) for f in v.get("files", []) if f.get("url") == STEM + ".aar"]
    identities = {(f.get("sha256"), f.get("size")) for f in files}
    require(len(identities) == 1, "Missing or ambiguous Android artifact digest")
    expected, size = identities.pop()
    raw = download(STEM + ".aar")
    require(sha(raw) == expected and len(raw) == size, "Wrapper artifact checksum mismatch")
    pom = local_pom(download(STEM + ".pom"))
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

if __name__ == "__main__":
    require(len(sys.argv) == 4 and sys.argv[1] in ("prepare", "verify-apk"), "Usage: prepare|verify-apk CANDIDATE PATH")
    (prepare if sys.argv[1] == "prepare" else verify_apk)(sys.argv[2], sys.argv[3])
