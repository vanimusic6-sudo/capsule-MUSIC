#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
import io
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch
import package_candidate as p

class DownloadTest(unittest.TestCase):
    def test_redirects_are_rejected_before_following(self):
        import urllib.request
        from email.message import Message
        handler = p.RejectMavenRedirect()
        request = urllib.request.Request("https://example.invalid/artifact")
        for status in (301, 302, 303, 307, 308):
            with self.subTest(status=status):
                with self.assertRaisesRegex(SystemExit, "Unexpected Maven redirect"):
                    handler.redirect_request(request, None, status, "redirect",
                                             Message(), "https://example.invalid/other")

    def test_download_uses_rejecting_handler(self):
        from unittest.mock import MagicMock
        response = MagicMock()
        response.__enter__.return_value = response
        response.geturl.return_value = p.BASE + "synthetic"
        response.read.return_value = b"synthetic"
        with patch.object(p.urllib.request, "build_opener") as build:
            build.return_value.open.return_value = response
            self.assertEqual(p.download("synthetic"), b"synthetic")
            self.assertIsInstance(build.call_args.args[0], p.RejectMavenRedirect)
            build.return_value.open.assert_called_once_with(
                p.BASE + "synthetic", timeout=60)
            response.read.assert_called_once_with(p.LIMIT + 1)


class MetadataTest(unittest.TestCase):
    def setUp(self):
        self.target = dict(group=p.GROUP, module=p.MODULE, version=p.VERSION)
        self.owner = dict(group=p.GROUP, module=p.ROOT_MODULE, version=p.VERSION)
        self.digest = "a" * 64
        self.metadata = {"component": self.target.copy(), "variants": [
            {"files": [{"url": p.STEM + ".aar", "sha256": self.digest, "size": 123}]}]}
        self.root = {"component": self.owner.copy(), "variants": [
            {"available-at": dict(self.target, url=p.ANDROID_URL)}]}

    def check(self):
        return p.metadata_digest(self.metadata, lambda: self.root)

    def test_direct(self):
        self.assertEqual(self.check(), (self.digest, 123))

    def test_owner(self):
        self.metadata["component"] = dict(self.owner, url=p.OWNER_URL)
        self.assertEqual(self.check(), (self.digest, 123))

    def test_owner_without_reciprocal_link(self):
        self.metadata["component"] = dict(self.owner, url=p.OWNER_URL)
        self.root["variants"] = []
        with self.assertRaises(SystemExit):
            self.check()

    def test_wrong_identity_or_url(self):
        for change in [{"group": "other"}, {"version": "latest"},
                       {"module": "other"}, {"url": "https://example.org/other"}]:
            self.metadata["component"] = dict(self.owner, url=p.OWNER_URL)
            self.metadata["component"].update(change)
            with self.assertRaises(SystemExit):
                self.check()

    def test_invalid_digest(self):
        self.metadata["variants"][0]["files"][0]["sha256"] = "invalid"
        with self.assertRaises(SystemExit):
            self.check()

def synthetic_elf():
    """Minimal structural ELF fixture; not executable code."""
    phnum = 5
    offset = 64 + phnum * 56
    ident = b"\x7fELF\x02\x01\x01" + bytes(9)
    header = ident + struct.pack("<HHIQQQIHHHHHH",
                                3, 183, 1, 0, 64, 0, 0, 64, 56, phnum, 0, 0, 0)
    def ph(tag, flags, start, length, memory):
        return struct.pack("<IIQQQQQQ", tag, flags, start, start, start,
                           length, memory, 8)
    return (header + ph(1, 5, 0, offset, offset) +
            ph(1, 6, offset, 32, 32) + ph(0x6474E551, 6, 0, 0, 0) +
            ph(0x6474E552, 4, offset, 32, 32) +
            ph(2, 6, offset, 32, 32) +
            struct.pack("<qQqQ", 24, 0, 0, 0))


class PackagingTest(unittest.TestCase):
    def archive(self, entries):
        out = io.BytesIO()
        with zipfile.ZipFile(out, "w") as z:
            for name, data in entries:
                z.writestr(name, data)
        return out.getvalue()

    def test_wrapper_pin_rejects_metadata_and_payload_substitution(self):
        original = b"synthetic original"
        digest = p.sha(original)
        with patch.object(p, "WRAPPER_SHA256", digest):
            p.verify_wrapper(original, digest, len(original))
            forged = b"synthetic modified"
            with self.assertRaises(SystemExit):
                p.verify_wrapper(forged, p.sha(forged), len(forged))
            with self.assertRaises(SystemExit):
                p.verify_wrapper(forged, digest, len(original))
            with self.assertRaises(SystemExit):
                p.verify_wrapper(original, digest, len(original) + 1)

    def test_local_pom_has_only_reviewed_dependencies(self):
        import xml.etree.ElementTree as ET
        root = ET.fromstring(p.local_pom())
        def value(node, tag):
            return node.findtext(p.NS + tag)
        self.assertEqual(value(root, "version"), p.LOCAL)
        self.assertEqual(value(root, "packaging"), "aar")
        deps = root.findall(p.NS + "dependencies/" + p.NS + "dependency")
        self.assertEqual(
            [tuple(value(d, t) for t in ("groupId", "artifactId", "version", "scope")) for d in deps],
            [("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.21", "compile"),
             ("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.11.0", "runtime")],
        )
        exclusions = deps[1].findall(p.NS + "exclusions/" + p.NS + "exclusion")
        self.assertEqual(
            [(value(e, "groupId"), value(e, "artifactId")) for e in exclusions],
            [("org.jetbrains.kotlin", name) for name in (
                "kotlin-stdlib-common", "kotlin-test-common", "kotlin-test-annotations-common")],
        )
        for tag in ("parent", "repositories", "pluginRepositories", "profiles", "build", "dependencyManagement"):
            self.assertIsNone(root.find(p.NS + tag))
        self.assertEqual(p.local_pom(), p.local_pom())

    def test_source_aar_is_minimal_and_deterministic(self):
        classes = self.archive([
            *((descriptor[1:-1] + ".class", b"synthetic class") for descriptor in p.JNI_CLASSES),
            ("com/dokar/quickjs/NativeLibraryLoader.class", b"synthetic loader"),
        ])
        aar = p.source_aar(classes, b"synthetic rules", b"synthetic JNI")
        self.assertEqual(aar, p.source_aar(classes, b"synthetic rules", b"synthetic JNI"))
        with zipfile.ZipFile(io.BytesIO(aar)) as z:
            self.assertEqual(set(z.namelist()), {"AndroidManifest.xml", "classes.jar", "proguard.txt", p.JNI})
            self.assertEqual(z.read("classes.jar"), classes)
            self.assertEqual(z.read(p.JNI), b"synthetic JNI")
            import xml.etree.ElementTree as ET
            manifest = ET.fromstring(z.read("AndroidManifest.xml"))
            self.assertEqual(manifest.attrib["package"], "com.dokar.quickjs")
            self.assertEqual(manifest.find("uses-sdk").attrib[
                "{http://schemas.android.com/apk/res/android}minSdkVersion"], "26")
        for name in ("unrelated/Other.class", "com/dokar/quickjs/payload.so", "../outside"):
            bad = self.archive([
                ("com/dokar/quickjs/QuickJs.class", b"x"),
                ("com/dokar/quickjs/NativeLibraryLoader.class", b"x"),
                (name, b"x"),
            ])
            with self.assertRaises(SystemExit):
                p.source_aar(bad, b"rules", b"JNI")
        with self.assertRaises(SystemExit):
            p.source_aar(self.archive([("com/dokar/quickjs/QuickJs.class", b"x")]), b"rules", b"JNI")

    def test_replacement_entry_is_deterministic(self):
        raw = self.archive([("classes.jar", b"classes"), (p.JNI, b"old")])
        first = p.rewrite_aar(raw, b"candidate")
        second = p.rewrite_aar(raw, b"candidate")
        self.assertEqual(first, second)
        with zipfile.ZipFile(io.BytesIO(first)) as z:
            self.assertEqual(z.getinfo(p.JNI).date_time, (1980, 1, 1, 0, 0, 0))

    def test_replacement_removes_every_original_abi(self):
        raw = self.archive([("classes.jar", b"synthetic classes"),
                            (p.JNI, b"original arm64"),
                            ("jni/x86_64/libquickjs.so", b"original x86")])
        patched = p.rewrite_aar(raw, b"candidate")
        with zipfile.ZipFile(io.BytesIO(patched)) as z:
            self.assertEqual(z.read(p.JNI), b"candidate")
            self.assertEqual(z.read("classes.jar"), b"synthetic classes")
            self.assertNotIn("jni/x86_64/libquickjs.so", z.namelist())

    def test_unexpected_library_and_traversal_rejected(self):
        for name in ["jni/arm64-v8a/other.so", "../outside", "/absolute"]:
            raw = self.archive([("classes.jar", b"x"), (p.JNI, b"x"), (name, b"x")])
            with self.assertRaises(SystemExit):
                p.rewrite_aar(raw, b"candidate")

    def write_candidate(self, directory, binary, revisions=p.EXPECTED_SOURCE_REVISIONS):
        records = []
        for name in sorted(p.CANDIDATE_FILES):
            if name == "source-revisions.txt":
                data = revisions
            elif name == "jni-symbols.txt":
                data = ("\n".join("1: 0000000000000000 8 FUNC GLOBAL DEFAULT 1 Java_com_dokar_quickjs_QuickJs_" + n
                                  for n in p.JNI_NATIVE_METHODS) + "\n").encode("ascii")
            else:
                data = binary if name == "libquickjs.so" else b"synthetic build evidence"
            (directory / name).write_bytes(data)
            records.append(p.sha(data) + "  " + name)
        (directory / "SHA256SUMS").write_text("\n".join(records) + "\n", encoding="ascii")

    def test_elf_protections_are_checked_from_binary(self):
        valid = synthetic_elf()
        p.verify_elf(valid)
        # Each mutation retains the rest of the ELF metadata.
        def edit(fmt, at, value):
            changed = bytearray(valid)
            struct.pack_into(fmt, changed, at, value)
            return bytes(changed)

        for invalid in (
            valid[:64],
            edit("<Q", 32, len(valid)),  # program header table outside file
            edit("<H", 56, 65535),  # unbounded program header count
            edit("<I", 64 + 4, 7),  # writable + executable LOAD
            edit("<I", 64 + 2 * 56 + 4, 7),  # executable stack
            edit("<I", 64 + 3 * 56, 0),  # missing RELRO
            edit("<Q", 64 + 56 + 32, len(valid)),  # segment outside file
            edit("<q", len(valid) - 32, 22),  # DT_TEXTREL
            edit("<q", len(valid) - 32, 1),  # missing BIND_NOW
            edit("<q", len(valid) - 16, 1),  # missing dynamic terminator
        ):
            with self.subTest(invalid=invalid[:64].hex()):
                with self.assertRaises(SystemExit):
                    p.verify_elf(invalid)

    def test_candidate_rejects_bad_elf_even_with_matching_hashes(self):
        binary = bytearray(synthetic_elf())
        struct.pack_into("<I", binary, 64 + 4, 7)
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            self.write_candidate(directory, bytes(binary))
            with self.assertRaisesRegex(SystemExit, "Writable executable"):
                p.candidate(directory)

    def test_candidate_requires_complete_unmodified_evidence(self):
        binary = synthetic_elf()
        binary = bytes(binary)
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            self.write_candidate(directory, binary)
            self.assertEqual(p.candidate(directory), binary)
            report = directory / "parser-fuzz.txt"
            report.write_bytes(b"altered report")
            with self.assertRaises(SystemExit):
                p.candidate(directory)
            self.write_candidate(directory, binary)
            report.unlink()
            with self.assertRaises(SystemExit):
                p.candidate(directory)
            self.write_candidate(directory, binary)
            manifest = directory / "SHA256SUMS"
            records = manifest.read_text(encoding="ascii")
            for invalid in (records + records.splitlines()[0] + "\n",
                            "\n".join(records.splitlines()[1:]) + "\n",
                            records + p.sha(b"x") + "  unexpected.txt\n",
                            records.replace("  parser-fuzz.txt", "  ../parser-fuzz.txt")):
                manifest.write_text(invalid, encoding="ascii")
                with self.assertRaises(SystemExit):
                    p.candidate(directory)
            manifest.write_text(records, encoding="ascii")
            report.unlink()
            target = directory / "other.txt"
            target.write_bytes(b"synthetic build evidence")
            report.symlink_to(target)
            with self.assertRaises(SystemExit):
                p.candidate(directory)

    def test_candidate_rejects_wrong_revisions_even_with_matching_checksums(self):
        binary = synthetic_elf()
        binary = bytes(binary)
        expected = p.EXPECTED_SOURCE_REVISIONS
        lines = expected.splitlines(keepends=True)
        wrong = [
            expected.replace(line, line.split(b"=")[0] + b"=" + b"a" * 40 + b"\n")
            for line in lines
        ] + [
            b"".join(lines[:-1]),
            expected + lines[0],
            expected + b"extra=unknown\n",
            expected.rstrip(b"\n"),
        ]
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            self.write_candidate(directory, binary)
            self.assertEqual(p.candidate(directory), binary)
            for index, revisions in enumerate(wrong):
                with self.subTest(index=index):
                    self.write_candidate(directory, binary, revisions)
                    with self.assertRaisesRegex(SystemExit, "Candidate source revisions differ"):
                        p.candidate(directory)

    def test_source_packaging_requires_pinned_compile_dependency_evidence(self):
        binary = synthetic_elf()
        classes = self.archive([
            *((descriptor[1:-1] + ".class", b"synthetic class") for descriptor in p.JNI_CLASSES),
            ("com/dokar/quickjs/NativeLibraryLoader.class", b"synthetic loader"),
        ])
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            candidate = root / "candidate"
            candidate.mkdir()
            self.write_candidate(candidate, bytes(binary))
            wrapper = root / "wrapper"
            wrapper.mkdir()
            base = {
                "classes.jar": classes,
                "proguard.txt": b"synthetic rules",
                "source-revisions.txt": p.EXPECTED_SOURCE_REVISIONS,
                "compile-classpath.txt": p.EXPECTED_WRAPPER_COMPILE_CLASSPATH,
                "compile-classpath-all.txt": p.EXPECTED_WRAPPER_FULL_CLASSPATH,
                "compiler-classpath.txt": p.EXPECTED_COMPILER_CLASSPATH,
            }

            def write_wrapper(files):
                for old in wrapper.iterdir():
                    old.unlink()
                for name, payload in files.items():
                    (wrapper / name).write_bytes(payload)
                (wrapper / "SHA256SUMS").write_text(
                    "".join(p.sha(payload) + "  " + name + "\n"
                            for name, payload in sorted(files.items())), encoding="ascii")

            write_wrapper(base)
            p.prepare_source(candidate, wrapper, root / "valid")
            with self.assertRaisesRegex(SystemExit, "differs from reviewed baseline"):
                p.prepare_source(candidate, wrapper, root / "unreviewed",
                                 reviewed_baseline=True)
            self.assertFalse((root / "unreviewed").exists())
            lines = p.EXPECTED_WRAPPER_COMPILE_CLASSPATH.splitlines(keepends=True)
            for i, invalid in enumerate((
                b"".join(lines[:1]), b"".join(reversed(lines)),
                p.EXPECTED_WRAPPER_COMPILE_CLASSPATH + lines[0],
                p.EXPECTED_WRAPPER_COMPILE_CLASSPATH.replace(b"1.11.0", b"1.10.0"),
                p.EXPECTED_WRAPPER_COMPILE_CLASSPATH.replace(b"bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3", b"a" * 64),
            )):
                write_wrapper(dict(base, **{"compile-classpath.txt": invalid}))
                destination = root / ("invalid-" + str(i))
                with self.assertRaisesRegex(SystemExit, "compile dependency evidence"):
                    p.prepare_source(candidate, wrapper, destination)
                self.assertFalse(destination.exists())
            # Even correctly rehashed wrapper evidence cannot admit a new compiler.
            write_wrapper(dict(base, **{"compiler-classpath.txt": p.EXPECTED_COMPILER_CLASSPATH.replace(b"2.4.21", b"2.4.20")}))
            with self.assertRaisesRegex(SystemExit, "Compiler classpath differs"):
                p.prepare_source(candidate, wrapper, root / "compiler-drift")
            write_wrapper({name: data for name, data in base.items() if name != "compile-classpath.txt"})
            with self.assertRaisesRegex(SystemExit, "Incomplete wrapper evidence"):
                p.prepare_source(candidate, wrapper, root / "missing")
            write_wrapper(base)
            (wrapper / "compile-classpath.txt").write_bytes(b"altered")
            with self.assertRaisesRegex(SystemExit, "checksum mismatch"):
                p.prepare_source(candidate, wrapper, root / "tampered")

    def test_dex_contract_requires_exact_defined_members(self):
        # Build a complete textual dexdump fixture with every pinned member.
        sample = []
        for index, cls in enumerate(p.JNI_CLASSES):
            sample.extend(["Class #%d -" % index, "Class descriptor : '%s'" % cls])
            for kind, section in (("field", "Instance fields"), ("method", "Direct methods")):
                sample.append(section + " -")
                for key, (required, _) in p.JNI_MEMBERS.items():
                    owner, member_kind, name, sig = key
                    if owner != cls or member_kind != kind:
                        continue
                    sample.extend(["#0 : (in %s)" % cls, "name : '%s'" % name,
                                   "type : '%s'" % sig, "access : 0x%x" % required])
        classes, members = p.dex_contract(sample)
        self.assertTrue(all(count == 1 for count in classes.values()))
        self.assertTrue(all(count == 1 for count in members.values()))
        memory_key = (p.MEMORY_CLASS, "method", "<init>", p.MEMORY_CTOR)
        native_key = (p.QUICKJS_CLASS, "method", "newRuntime", "()J")
        for old, new, key in (
            ("type : '%s'" % p.MEMORY_CTOR, "type : '(J)V'", memory_key),
            ("name : 'newRuntime'", "name : 'renamed'", native_key),
            ("access : 0x100", "access : 0x0", native_key),
        ):
            broken = [new if line == old else line for line in sample]
            self.assertEqual(p.dex_contract(broken)[1][key], 0)
        self.assertEqual(p.dex_contract(sample + sample)[0][p.MEMORY_CLASS], 2)
        self.assertEqual(p.dex_contract(sample + sample)[1][memory_key], 2)

    def test_complete_compile_inventory_is_exact(self):
        full = p.EXPECTED_WRAPPER_FULL_CLASSPATH
        p.verify_compile_inventory(full)
        extra = b"unknown:artifact:1=" + b"a" * 64 + b"\n"
        for bad in (p.EXPECTED_WRAPPER_COMPILE_CLASSPATH, full + extra,
                    full + full, b"".join(reversed(full.splitlines(keepends=True))),
                    full.replace(b"23.0.0", b"24.0.0"), full[:-1]):
            with self.assertRaises(SystemExit):
                p.verify_compile_inventory(bad)

    def test_native_jni_symbols_are_exact(self):
        lines = ["1: 0000000000000000 8 FUNC GLOBAL DEFAULT 1 Java_com_dokar_quickjs_QuickJs_" + n
                 for n in p.JNI_NATIVE_METHODS]
        p.verify_jni_symbols(lines)
        for broken in (lines[1:], lines + lines[:1],
                       [lines[0].replace("DEFAULT 1", "DEFAULT UND")] + lines[1:],
                       [lines[0].replace("FUNC", "OBJECT")] + lines[1:],
                       lines + [lines[0] + "Unexpected"]):
            with self.assertRaises(SystemExit):
                p.verify_jni_symbols(broken)

    def test_reviewed_output_digests_require_exact_complete_inventory(self):
        good = dict(p.REVIEWED_OUTPUT_SHA256)
        p.verify_reviewed_output_digests(good)
        for key in good:
            altered = dict(good)
            altered[key] = "0" * 64
            with self.assertRaisesRegex(SystemExit, "differs from reviewed baseline"):
                p.verify_reviewed_output_digests(altered)
            incomplete = dict(good)
            del incomplete[key]
            with self.assertRaisesRegex(SystemExit, "Incomplete reviewed"):
                p.verify_reviewed_output_digests(incomplete)
        with self.assertRaises(SystemExit):
            p.verify_reviewed_output_digests(dict(good, unexpected="0" * 64))
        with self.assertRaises(SystemExit):
            p.verify_reviewed_outputs(b"unreviewed classes", b"unreviewed JNI", b"unreviewed AAR")

    def test_compiler_inventory_is_exact(self):
        raw = p.EXPECTED_COMPILER_CLASSPATH
        lines = raw.splitlines(keepends=True)
        self.assertEqual(len(lines), 14)
        p.verify_compiler_inventory(raw)
        for bad in (raw + raw, raw.replace(b"2.4.21", b"2.4.20"),
                    raw.replace(lines[0], lines[0].split(b"=")[0] + b"=" + b"a" * 64 + b"\n"),
                    b"".join(lines[1:]), b"".join(reversed(lines)),
                    raw + b"unknown:artifact:1=" + b"a" * 64 + b"\n", raw[:-1]):
            with self.assertRaises(SystemExit):
                p.verify_compiler_inventory(bad)

    def test_candidate_and_apk_exact_bytes(self):
        binary = synthetic_elf()
        binary = bytes(binary)
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            self.write_candidate(directory, binary)
            apk = directory / "test.apk"
            apk.write_bytes(self.archive([(p.APK_JNI, binary)]))
            p.verify_apk(directory, apk)
            for entries in [[(p.APK_JNI, binary[:-1] + b"x")],
                            [(p.APK_JNI, binary), ("lib/x86_64/libquickjs.so", binary)],
                            [("classes.dex", b"x")]]:
                apk.write_bytes(self.archive(entries))
                with self.assertRaises(SystemExit):
                    p.verify_apk(directory, apk)

if __name__ == "__main__":
    unittest.main()
