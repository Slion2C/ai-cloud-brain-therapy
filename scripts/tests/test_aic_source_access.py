"""Synthetic source authorization fixtures; never clinical or access evidence."""
import copy
import hashlib
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import aic_source_access as access


def synthetic_source(**overrides):
    source = {
        "sourceId": "synthetic-unit-source",
        "version": "synthetic-v1",
        "accessStatus": "VERIFIED",
        "credentialingVerified": True,
        "trainingVerified": True,
        "duaVerified": True,
        "verifiedAt": "2026-10-12T08:00:00+08:00",
        "attestationSha256": "a" * 64,
        "officialChecksum": {
            "status": "VERIFIED",
            "manifestSha256": "b" * 64,
            "files": [{"relativePath": "nested/synthetic.bin", "sha256": hashlib.sha256(b"synthetic-unit-content").hexdigest()}],
        },
    }
    source.update(overrides)
    return source


def registry(source=None):
    return {"schema": access.SCHEMA, "sources": [source if source is not None else synthetic_source()]}


def verify(payload, root):
    return access.verify_source_files(payload, "synthetic-unit-source", "synthetic-v1", root)


class NoSourceAccess:
    """Any premature root conversion is already a failed authorization gate."""
    def __fspath__(self):
        raise AssertionError("source path touched before authorization")


class SourceDeclarationsTest(unittest.TestCase):
    def test_verified_and_pending_declarations_are_valid_without_source_reads(self):
        pending = synthetic_source(
            accessStatus="PENDING", credentialingVerified=False, trainingVerified=None,
            duaVerified=False, verifiedAt=None, attestationSha256=None,
            officialChecksum={"status": "PENDING", "manifestSha256": None, "files": []},
        )
        with patch.object(Path, "lstat", side_effect=AssertionError("unexpected source stat")), \
             patch.object(Path, "open", side_effect=AssertionError("unexpected source read")), \
             patch.object(os, "open", side_effect=AssertionError("unexpected source open")):
            for source in (synthetic_source(), pending):
                report = access.validate_source_access_registry(registry(source))
                self.assertTrue(report["valid"])
                self.assertEqual(report["reasons"], [])
            authorized = access.authorize_source(registry(), "synthetic-unit-source", "synthetic-v1")
            self.assertTrue(authorized["authorized"])
            self.assertFalse(authorized["clinicalScorable"])

    def test_invalid_registry_shapes_and_duplicate_sources_fail(self):
        invalid = [None, [], {}, {"schema": "synthetic-invalid-schema", "sources": []},
                   {"schema": access.SCHEMA, "sources": None},
                   {"schema": access.SCHEMA, "sources": [None]}]
        duplicate = registry()
        duplicate["sources"].append(copy.deepcopy(duplicate["sources"][0]))
        invalid.append(duplicate)
        for payload in invalid:
            with self.subTest(payload_type=type(payload).__name__):
                self.assertFalse(access.validate_source_access_registry(payload)["valid"])
                self.assertFalse(verify(payload, NoSourceAccess())["authorized"])

    def test_verified_access_requires_strict_flags_timestamp_and_attestation(self):
        for field in ("credentialingVerified", "trainingVerified", "duaVerified"):
            for value in (None, False, 0, 1, "true", []):
                with self.subTest(field=field, value_type=type(value).__name__):
                    payload = registry(synthetic_source(**{field: value}))
                    self.assertFalse(verify(payload, NoSourceAccess())["authorized"])
            source = synthetic_source()
            del source[field]
            self.assertFalse(verify(registry(source), NoSourceAccess())["authorized"])
        for value in (None, "", "2026-10-12T08:00:00", "2026-10-12", "2026-02-30T08:00:00Z",
                      "2026-10-12T08:00:00+25:00", "2026-10-12T08:00:00+08:60",
                      "2026-10-12T08:00:00+08:99", "2026-10-12T08:00:00Z\n", 1):
            self.assertFalse(verify(registry(synthetic_source(verifiedAt=value)), NoSourceAccess())["authorized"])
        for value in (None, "", "a" * 63, "a" * 65, "A" * 64, "g" * 64, "a" * 64 + "\n", 1):
            self.assertFalse(verify(registry(synthetic_source(attestationSha256=value)), NoSourceAccess())["authorized"])

    def test_timezone_offsets_and_z_are_accepted(self):
        for value in ("2026-10-12T08:00:00Z", "2026-10-12T08:00:00.123456+08:00", "2026-10-12T08:00:00-04:00"):
            self.assertTrue(access.validate_source_access_registry(registry(synthetic_source(verifiedAt=value)))["valid"])

    def test_malformed_checksums_are_rejected_before_source_access(self):
        checksums = [None, [], {}, {"status": "UNKNOWN", "files": []},
                     {"status": "VERIFIED", "manifestSha256": None, "files": []},
                     {"status": "VERIFIED", "manifestSha256": "A" * 64, "files": []},
                     {"status": "VERIFIED", "manifestSha256": "b" * 64, "files": None}]
        for row in (None, [], {}, {"relativePath": "file.bin", "sha256": "A" * 64},
                    {"relativePath": "file.bin", "sha256": "a" * 64 + "\n"}):
            checksums.append({"status": "VERIFIED", "manifestSha256": "b" * 64, "files": [row]})
        for checksum in checksums:
            report = verify(registry(synthetic_source(officialChecksum=checksum)), NoSourceAccess())
            self.assertEqual(report["status"], "BLOCKED")
            self.assertGreater(len(report["reasons"]), 0)

    def test_pending_and_unknown_source_never_stat_or_open_source_files(self):
        cases = [registry(synthetic_source(accessStatus="PENDING")),
                 registry(synthetic_source(officialChecksum={"status": "PENDING", "manifestSha256": None, "files": []})),
                 registry(synthetic_source(version="synthetic-other-version"))]
        with patch.object(Path, "lstat", side_effect=AssertionError("unexpected source stat")), \
             patch.object(Path, "open", side_effect=AssertionError("unexpected source read")), \
             patch.object(os, "open", side_effect=AssertionError("unexpected source open")):
            for payload in cases:
                report = verify(payload, NoSourceAccess())
                self.assertEqual(report["status"], "BLOCKED")
                self.assertEqual(report["filesVerified"], 0)
        self.assertTrue(access.authorize_source(cases[1], "synthetic-unit-source", "synthetic-v1")["authorized"])

    def test_relative_paths_reject_escape_absolute_windows_and_aliases_without_io(self):
        invalid_paths = ["../secret.bin", "nested/../../secret.bin", "nested\\..\\secret.bin", "/secret.bin",
                         "C:\\secret.bin", "C:secret.bin", "//server/share/secret.bin", "\\\\server\\share\\secret.bin",
                         "file.bin:secret", "", None, "nested/./file.bin", "nested//file.bin", "file.bin\x00", "NUL.txt",
                         "nested/file.bin.", "nested/file.bin ", "nested/*.bin"]
        for relative in invalid_paths:
            source = synthetic_source()
            source["officialChecksum"]["files"][0]["relativePath"] = relative
            report = verify(registry(source), NoSourceAccess())
            self.assertEqual(report["status"], "BLOCKED")
        for paths in (("file.bin", "file.bin"), ("nested/file.bin", "nested\\file.bin"), ("File.bin", "file.bin")):
            source = synthetic_source()
            source["officialChecksum"]["files"] = [{"relativePath": name, "sha256": "a" * 64} for name in paths]
            report = verify(registry(source), NoSourceAccess())
            self.assertIn("DUPLICATE_RELATIVE_PATH", report["reasons"])


class SourceFileVerificationTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="aic-source-synthetic-unit-")
        self.root = Path(self.tmp.name)
        (self.root / "nested").mkdir()
        (self.root / "nested" / "synthetic.bin").write_bytes(b"synthetic-unit-content")

    def tearDown(self):
        self.tmp.cleanup()

    def test_authorized_matching_files_verify_without_exposing_source_values(self):
        result = verify(registry(), self.root)
        self.assertEqual(result["status"], "VERIFIED")
        self.assertTrue(result["authorized"])
        self.assertTrue(result["verified"])
        self.assertEqual(result["filesDeclared"], 1)
        self.assertEqual(result["filesVerified"], 1)
        self.assertEqual(result["reasons"], [])
        self.assertFalse(result["clinicalScorable"])
        serialized = json.dumps(result)
        for value in (str(self.root), "synthetic-unit-source", "synthetic-v1", "synthetic.bin", "synthetic-unit-content", "a" * 64):
            self.assertNotIn(value, serialized)

    def test_hash_mismatch_missing_file_and_directory_are_fail_closed(self):
        source = synthetic_source()
        source["officialChecksum"]["files"][0]["sha256"] = "0" * 64
        result = verify(registry(source), self.root)
        self.assertFalse(result["verified"])
        self.assertEqual(result["filesVerified"], 0)
        self.assertIn("FILE_SHA256_MISMATCH", result["reasons"])
        source["officialChecksum"]["files"][0]["relativePath"] = "missing.bin"
        self.assertIn("SOURCE_FILE_MISSING", verify(registry(source), self.root)["reasons"])
        source["officialChecksum"]["files"][0]["relativePath"] = "nested"
        self.assertIn("NONREGULAR_SOURCE_FILE", verify(registry(source), self.root)["reasons"])

    def test_full_manifest_is_checked_before_any_file_is_opened(self):
        source = synthetic_source()
        source["officialChecksum"]["files"].append({"relativePath": "missing.bin", "sha256": "0" * 64})
        with patch.object(os, "open", side_effect=AssertionError("manifest preflight must finish before reads")):
            result = verify(registry(source), self.root)
        self.assertEqual(result["filesVerified"], 0)
        self.assertIn("SOURCE_FILE_MISSING", result["reasons"])

    def test_filesystem_error_messages_are_never_reported(self):
        private = "synthetic-private-error-and-content-do-not-emit"
        with patch.object(os, "open", side_effect=OSError(private)):
            result = verify(registry(), self.root)
        self.assertIn("SOURCE_FILE_ACCESS_FAILED", result["reasons"])
        self.assertNotIn(private, json.dumps(result))

    def _link(self, path, target, directory=False):
        try:
            path.symlink_to(target, target_is_directory=directory)
        except (OSError, NotImplementedError):
            self.skipTest("synthetic symlink creation unavailable on this platform")

    def test_symlink_file_is_rejected_before_content_open(self):
        linked = self.root / "linked.bin"
        self._link(linked, self.root / "nested" / "synthetic.bin")
        source = synthetic_source()
        source["officialChecksum"]["files"][0]["relativePath"] = "linked.bin"
        with patch.object(os, "open", side_effect=AssertionError("symlink must not open")):
            result = verify(registry(source), self.root)
        self.assertIn("SYMLINK_REJECTED", result["reasons"])

    def test_symlink_parent_and_symlink_root_are_rejected(self):
        linked = self.root / "linked"
        self._link(linked, self.root / "nested", directory=True)
        source = synthetic_source()
        source["officialChecksum"]["files"][0]["relativePath"] = "linked/synthetic.bin"
        with patch.object(os, "open", side_effect=AssertionError("symlink parent must not open")):
            self.assertIn("SYMLINK_REJECTED", verify(registry(source), self.root)["reasons"])
            self.assertIn("SYMLINK_REJECTED", verify(registry(), linked)["reasons"])

    def test_mocked_windows_reparse_point_is_rejected(self):
        class ReparseInfo:
            st_mode = 0o040700
            st_file_attributes = 0x400
        with patch.object(Path, "lstat", return_value=ReparseInfo()), \
             patch.object(os, "open", side_effect=AssertionError("reparse path must not open")):
            result = verify(registry(), self.root)
        self.assertIn("SYMLINK_REJECTED", result["reasons"])

    def test_failed_declarations_never_echo_raw_keys_or_values(self):
        private = "synthetic-private-key-and-path-do-not-emit"
        source = synthetic_source(sourceId=private, version=private, attestationSha256=private)
        source["officialChecksum"]["files"] = [{"relativePath": f"../{private}", "sha256": private, private: private}]
        report = access.verify_source_files(registry(source), private, private, NoSourceAccess())
        self.assertNotIn(private, json.dumps(report))
        self.assertGreater(len(report["reasons"]), 0)


if __name__ == "__main__":
    unittest.main()
