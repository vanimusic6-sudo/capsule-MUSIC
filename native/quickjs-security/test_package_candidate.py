#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
import copy
import unittest
import package_candidate as p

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

if __name__ == "__main__":
    unittest.main()
