import unittest
from verify_app_identity import (
    parse_xmltree, validate_manifest, validate_quickjs_manifest,
    validate_quickjs_native_entries, QUICKJS_SERVICE,
)


def manifest(package):
    return parse_xmltree(f'''N: android=http://schemas.android.com/apk/res/android
  E: manifest (line=1)
    A: package="{package}" (Raw: "{package}")
    E: application (line=2)
      A: android:name(0x01010003)="com.nikhil.yt.App"
      E: activity (line=3)
        A: android:name(0x01010003)="com.nikhil.yt.MainActivity"
      E: service (line=4)
        A: android:name(0x01010003)="com.nikhil.yt.playback.MusicService"
      E: provider (line=5)
        A: android:authorities(0x01010018)="{package}.FileProvider"
      E: provider (line=6)
        A: android:authorities(0x01010018)="{package}.capsule.video.extractor"
''')


class AppIdentityTest(unittest.TestCase):
    def test_different_install_ids_can_keep_the_original_class_namespace(self):
        for suffix in ["", ".dev", ".debug"]:
            package = "com.vanimusic.capsule" + suffix
            self.assertEqual(2, len(validate_manifest(manifest(package), package)))

    def test_rejects_an_upstream_or_cross_variant_authority(self):
        for authority in ["com.nikhil.yt.FileProvider", "com.vanimusic.capsule.FileProvider"]:
            root = manifest("com.vanimusic.capsule.dev")
            root.find("application/provider").set("authorities", authority)
            with self.assertRaises(ValueError):
                validate_manifest(root, "com.vanimusic.capsule.dev")

    def test_rejects_broken_class_resolution_and_wrong_package(self):
        root = manifest("com.vanimusic.capsule.dev")
        with self.assertRaises(ValueError):
            validate_manifest(root, "com.vanimusic.capsule")
        root.find("application").set("name", "com.vanimusic.capsule.App")
        with self.assertRaises(ValueError):
            validate_manifest(root, "com.vanimusic.capsule.dev")


class QuickJsQuarantineTest(unittest.TestCase):
    def worker_manifest(self, exported="0", isolated="ffffffff", process=":capsule_js"):
        return parse_xmltree(f'''E: manifest
  E: application
    E: service
      A: android:name(0x01010003)="{QUICKJS_SERVICE}"
      A: android:process(0x01010011)="{process}"
      A: android:exported(0x01010010)=(type 0x12)0x{exported}
      A: android:isolatedProcess(0x010103a9)=(type 0x12)0x{isolated}
''')

    def test_experimental_isolation_and_production_absence(self):
        for variant in ("dev", "debug"):
            validate_quickjs_manifest(self.worker_manifest(), variant)
            for broken in (self.worker_manifest(exported="ffffffff"),
                           self.worker_manifest(isolated="0"),
                           self.worker_manifest(process=":other")):
                with self.assertRaises(ValueError):
                    validate_quickjs_manifest(broken, variant)
            root = self.worker_manifest()
            root.find("application/service").set("externalService", "true")
            with self.assertRaises(ValueError):
                validate_quickjs_manifest(root, variant)
        with self.assertRaises(ValueError):
            validate_quickjs_manifest(self.worker_manifest(), "release")
        validate_quickjs_manifest(manifest("com.vanimusic.capsule"), "release")

    def test_native_quarantine(self):
        validate_quickjs_native_entries([], "release")
        validate_quickjs_native_entries(["lib/arm64-v8a/libquickjs.so"], "dev")
        for variant, entries in (
            ("release", ["lib/arm64-v8a/libquickjs.so"]),
            ("debug", []),
            ("debug", ["lib/x86_64/libquickjs.so"]),
            ("dev", ["lib/arm64-v8a/libquickjs.so"] * 2),
        ):
            with self.assertRaises(ValueError):
                validate_quickjs_native_entries(entries, variant)


if __name__ == "__main__":
    unittest.main()
