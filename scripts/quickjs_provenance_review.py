#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Collect bounded, untrusted Maven signature evidence. Never trust a new key."""
import hashlib
import json
import re
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request
from pathlib import Path

BASE = "https://repo.maven.apache.org/maven2/io/github/dokar3/quickjs-kt-android/1.0.18/"
STEM = "quickjs-kt-android-1.0.18.aar"
PIN = "bc0481d4a4d7d72369f78ae1bcee73845d08d3b492b3a2e419c4e3dc2645c356"
LIMIT = 32768


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise urllib.error.HTTPError(req.full_url, code, "redirect refused", headers, None)


def collect(suffix):
    url = BASE + STEM + suffix
    opener = urllib.request.build_opener(NoRedirect())
    try:
        with opener.open(url, timeout=20) as response:
            if response.status != 200 or response.geturl() != url:
                return "unexpected-response", None
            data = response.read(LIMIT + 1)
        if not data or len(data) > LIMIT:
            return "invalid-size", None
        return "retrieved", data
    except urllib.error.HTTPError as exc:
        return "http-" + str(exc.code), None
    except (OSError, urllib.error.URLError):
        return "unavailable", None


def main(destination):
    out = Path(destination)
    out.mkdir(mode=0o700, parents=True, exist_ok=False)
    report = {
        "artifact": "io.github.dokar3:quickjs-kt-android:1.0.18",
        "pinned_aar_sha256": PIN,
        "publisher_authenticated": False,
        "signature_verified": False,
    }
    for suffix, field in ((".sha256", "checksum"), (".asc", "signature")):
        status, data = collect(suffix)
        report[field + "_status"] = status
        if data is None:
            continue
        (out / (STEM + suffix)).write_bytes(data)
        report[field + "_evidence_sha256"] = hashlib.sha256(data).hexdigest()
        if suffix == ".sha256":
            digest = data.strip()
            report["published_checksum_matches_pin"] = (
                re.fullmatch(rb"[a-fA-F0-9]{64}", digest) is not None
                and digest.lower() == PIN.encode("ascii")
            )
        else:
            # Parse only. No network key retrieval, import or trust decision.
            # Keep raw remote-controlled diagnostic text out of CI logs.
            with tempfile.TemporaryDirectory() as home:
                try:
                    result = subprocess.run(
                        ["gpg", "--no-options", "--homedir", home, "--batch",
                         "--no-tty", "--no-auto-key-retrieve", "--list-packets",
                         str((out / (STEM + suffix)).resolve())],
                        capture_output=True, timeout=15, check=False,
                    )
                    report["signature_packet_parse_ok"] = result.returncode == 0
                    if result.returncode == 0:
                        fingerprints = re.findall(
                            rb"issuer fpr v[456] ([0-9A-Fa-f]{40,64})(?![0-9A-Fa-f])",
                            result.stdout,
                        )
                        # Older signatures can omit the full issuer fingerprint.
                        # A claimed 64-bit key ID is only a lookup hint, never a trust root.
                        key_ids = re.findall(
                            rb"issuer key ID ([0-9A-Fa-f]{16})(?![0-9A-Fa-f])",
                            result.stdout,
                        )
                        report["claimed_issuer_key_ids"] = sorted({
                            k.decode("ascii").upper() for k in key_ids
                        })
                        report["claimed_issuer_fingerprints"] = sorted({
                            f.decode("ascii").upper() for f in fingerprints
                            if len(f) in (40, 64)
                        })
                except (OSError, subprocess.TimeoutExpired):
                    report["signature_packet_parse_ok"] = False
    report["review_status"] = "UNVERIFIED_EVIDENCE_ONLY"
    rendered = json.dumps(report, indent=2, sort_keys=True)
    (out / "report.json").write_text(rendered + "\n", encoding="utf-8")
    print(rendered)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: quickjs_provenance_review.py OUTPUT_DIRECTORY")
    main(sys.argv[1])
