import json
import os
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import audit_imported_aic_datasets as aud


def w(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(data, str):
        data = data.encode("utf-8")
    path.write_bytes(data)


def csv_text(header: list[str], rows: list[list]) -> str:
    def q(v):
        return '"' + str(v).replace('"', '""') + '"'
    lines = [",".join(q(h) for h in header)]
    lines += [",".join(q(v) for v in row) for row in rows]
    return "\n".join(lines) + "\n"


LABEL_COLS = ["Aortic enlargement", "Cardiomegaly", "No finding"]
ANN_HEADER = ["image_id", "class_name", "x_min", "y_min", "x_max", "y_max"]


def hex_id(i: int) -> str:
    return f"{i:032x}"


def _write_valid_dicom(path: Path, rows: int = 256, cols: int = 256) -> bool:
    """Write a minimal valid single-frame DICOM when pydicom is importable.

    When pydicom is unavailable we write an empty placeholder instead; that file
    is only ever read inside the `_HAS_PYDICOM` branch, so it is never parsed.
    """
    pyd = aud.pydicom
    path.parent.mkdir(parents=True, exist_ok=True)
    if pyd is None:
        path.write_bytes(b"")
        return False
    try:
        from pydicom.dataset import FileDataset, FileMetaDataset
        from pydicom.uid import ExplicitVRLittleEndian, SecondaryCaptureImageStorage, generate_uid
        fm = FileMetaDataset()
        fm.MediaStorageSOPClassUID = SecondaryCaptureImageStorage
        fm.MediaStorageSOPInstanceUID = generate_uid()
        fm.TransferSyntaxUID = ExplicitVRLittleEndian
        ds = FileDataset(str(path), {}, file_meta=fm, preamble=b"\0" * 128)
        ds.SOPClassUID = SecondaryCaptureImageStorage
        ds.SOPInstanceUID = fm.MediaStorageSOPInstanceUID
        ds.Rows = rows
        ds.Columns = cols
        # identity fields intentionally absent -> audit reports them as empty
        ds.save_as(str(path), enforce_file_format=True)
        return True
    except Exception:
        path.write_bytes(b"")
        return False


def build_cxr(root: Path, n_abnormal: int = 25, n_nofind: int = 25) -> tuple[list[str], list[str]]:
    """Return (image_ids, abnormal_ids)."""
    base = root / "vindr-cxr-demo"
    abnormal_ids = [hex_id(i) for i in range(n_abnormal)]
    nofind_ids = [hex_id(i) for i in range(n_abnormal, n_abnormal + n_nofind)]
    image_ids = abnormal_ids + nofind_ids

    # images
    for iid in image_ids:
        _write_valid_dicom(base / "images" / f"{iid}.dicom")
    w(base / "selection-manifest.json", json.dumps({
        "dataset": "VinDr-CXR", "version": "v1.0.0", "imageIds": image_ids,
        "selectedCount": len(image_ids), "labelRows": len(image_ids),
        "annotationRows": n_abnormal * 2 + n_nofind,
    }))

    label_header = ["image_id"] + LABEL_COLS
    label_rows = []
    for iid in abnormal_ids:
        label_rows.append([iid, "1", "0", "0"])
    for iid in nofind_ids:
        label_rows.append([iid, "0", "0", "1"])
    w(base / "image_labels_selected_50.csv", csv_text(label_header, label_rows))
    # full table = selected + one extra non-selected image
    extra_id = hex_id(n_abnormal + n_nofind)
    full_label_rows = list(label_rows) + [[extra_id, "0", "1", "0"]]
    w(base / "image_labels_test.csv", csv_text(label_header, full_label_rows))

    ann_rows = []
    for iid in abnormal_ids:
        ann_rows.append([iid, "Aortic enlargement", "10", "20", "100", "200"])
        ann_rows.append([iid, "Cardiomegaly", "5", "5", "50", "50"])
    for iid in nofind_ids:
        ann_rows.append([iid, "No finding", "", "", "", ""])
    w(base / "annotations_selected_50.csv", csv_text(ANN_HEADER, ann_rows))
    full_ann_rows = list(ann_rows) + [[extra_id, "Cardiomegaly", "1", "1", "2", "2"]]
    w(base / "annotations_test.csv", csv_text(ANN_HEADER, full_ann_rows))
    return image_ids, abnormal_ids


class SafeJoinTest(unittest.TestCase):
    def test_rejects_escape_drive_absolute(self):
        root = Path(tempfile.gettempdir())
        for rel in ("../x", "..", "/etc/passwd", "C:\\Windows\\win.ini", "C:/x", "//server/share", "a/../../b"):
            with self.assertRaises(ValueError):
                aud.safe_join(root, rel)

    def test_rejects_symlink_ancestor(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "real" / "f.txt", "x")
            try:
                (root / "lnk").symlink_to(root / "real", target_is_directory=True)
            except (OSError, NotImplementedError):
                self.skipTest("symlinks unavailable")
            with self.assertRaises(ValueError):
                aud.safe_join(root, "lnk/f.txt")


class TransferManifestTest(unittest.TestCase):
    def _write_manifest(self, root: Path, entries: list[dict]) -> str:
        p = root / "checksums.json"
        p.write_text(json.dumps(entries), encoding="utf-8")
        return aud.sha256_file(p)

    def test_top_level_array_full_success(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "a.bin", b"hello")
            sha = aud.sha256_bytes(b"hello")
            expected = self._write_manifest(root, [{"path": "a.bin", "bytes": 5, "sha256": sha}])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertEqual(rep["filesVerified"], 1)
            self.assertEqual(rep["failures"], [])

    def test_sha_and_bytes_mismatch_not_verified(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "a.bin", b"hello")
            expected = self._write_manifest(root, [{"path": "a.bin", "bytes": 99, "sha256": "0" * 64}])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertEqual(rep["filesVerified"], 0)
            self.assertIn(aud.R["BYTES_MISMATCH"], rep["failures"])
            self.assertIn(aud.R["SHA_MISMATCH"], rep["failures"])

    def test_duplicate_normalized_path(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "a.bin", b"x")
            expected = self._write_manifest(root, [
                {"path": "a.bin", "bytes": 1, "sha256": aud.sha256_bytes(b"x")},
                {"path": "./a.bin", "bytes": 1, "sha256": aud.sha256_bytes(b"x")},
            ])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertIn(aud.R["DUPLICATE_PATH"], rep["failures"])

    def test_empty_manifest_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            expected = self._write_manifest(root, [])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertIn(aud.R["EMPTY_MANIFEST"], rep["failures"])

    def test_invalid_hash_and_bytes(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "a.bin", b"x")
            expected = self._write_manifest(root, [
                {"path": "a.bin", "bytes": 1, "sha256": "nothex"},
                {"path": "b.bin", "bytes": -1, "sha256": "0" * 64},
            ])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertIn(aud.R["INVALID_HASH"], rep["failures"])
            self.assertIn(aud.R["INVALID_BYTES"], rep["failures"])

    def test_absolute_and_unc_paths_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "a.bin", b"x")
            expected = self._write_manifest(root, [
                {"path": "/secret/x", "bytes": 1, "sha256": "0" * 64},
                {"path": "\\\\server\\share\\x", "bytes": 1, "sha256": "0" * 64},
            ])
            rep = aud.verify_transfer_manifest(root, expected)
            self.assertIn(aud.R["ABSOLUTE_PATH"], rep["failures"])


class CxrTest(unittest.TestCase):
    def test_full_success(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            rep = aud.audit_vindr(root, False)
            self.assertEqual(rep["status"], "PASS", rep["failures"])
            self.assertEqual(rep["images"]["count"], 50)
            self.assertEqual(rep["selectedImageLabels"]["abnormal"], 25)
            self.assertEqual(rep["selectedImageLabels"]["noFinding"], 25)
            self.assertEqual(rep["selectedAnnotations"]["rows"], 75)
            self.assertFalse(rep["pixelDecodeVerified"])
            if aud._HAS_PYDICOM:
                self.assertTrue(rep["dicom"].get("verified"))
            else:
                self.assertFalse(rep["dicom"].get("verified"))

    def test_label_changed_value_mismatch(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            ids, abnormal = build_cxr(root)
            base = root / "vindr-cxr-demo"
            rows = [["image_id"] + LABEL_COLS]
            for iid in ids:
                if iid == abnormal[0]:
                    rows.append([iid, "0", "0", "0"])  # changed from abnormal
                else:
                    nf = "1" if iid not in abnormal else "0"
                    rows.append([iid, "1" if iid in abnormal else "0", "0", nf])
            w(base / "image_labels_selected_50.csv", csv_text(rows[0], rows[1:]))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["LABEL_MISMATCH"], rep["failures"])

    def test_annotation_dropped_row_mismatch(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            ids, abnormal = build_cxr(root)
            base = root / "vindr-cxr-demo"
            header, rows = aud._read_csv_rows(base / "annotations_selected_50.csv")
            rows = rows[:-1]  # drop one row; full still has it
            w(base / "annotations_selected_50.csv", csv_text(header, rows))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["ANNOTATION_MISMATCH"], rep["failures"])

    def test_no_finding_with_coords_contradiction(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            ids, abnormal = build_cxr(root)
            base = root / "vindr-cxr-demo"
            header, rows = aud._read_csv_rows(base / "annotations_selected_50.csv")
            for r in rows:
                if r[1].strip().lower() == "no finding":
                    r[2] = r[3] = r[4] = r[5] = "10"
                    break
            w(base / "annotations_selected_50.csv", csv_text(header, rows))
            w(base / "annotations_test.csv", csv_text(header, rows))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["NO_FINDING_WITH_COORDS"], rep["failures"])

    def test_negative_coord_invalid(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            header, rows = aud._read_csv_rows(base / "annotations_selected_50.csv")
            for r in rows:
                if r[1].strip().lower() != "no finding":
                    r[2] = "-5"
                    break
            w(base / "annotations_selected_50.csv", csv_text(header, rows))
            w(base / "annotations_test.csv", csv_text(header, rows))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["ANNOTATION_COORD_INVALID"], rep["failures"])

    def test_manifest_count_mismatch(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            m = json.loads((base / "selection-manifest.json").read_text())
            m["selectedCount"] = 49
            (base / "selection-manifest.json").write_text(json.dumps(m))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["MANIFEST_COUNT_MISMATCH"], rep["failures"])

    def test_missing_no_finding_column(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            w(base / "image_labels_selected_50.csv",
              csv_text(["image_id", "Aortic enlargement", "Cardiomegaly"], [["0" * 32, "1", "0"]]))
            w(base / "image_labels_test.csv",
              csv_text(["image_id", "Aortic enlargement", "Cardiomegaly"], [["0" * 32, "1", "0"]]))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["LABEL_HEADER_INVALID"], rep["failures"])

    def test_label_header_mismatch_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            header, rows = aud._read_csv_rows(base / "image_labels_test.csv")
            header[1] = "Renamed finding"
            w(base / "image_labels_test.csv", csv_text(header, rows))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["LABEL_HEADER_INVALID"], rep["failures"])

    def test_annotation_header_wrong_position_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            header, rows = aud._read_csv_rows(base / "annotations_selected_50.csv")
            header[1], header[2] = header[2], header[1]
            w(base / "annotations_selected_50.csv", csv_text(header, rows))
            w(base / "annotations_test.csv", csv_text(header, rows))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["ANNOTATION_HEADER_INVALID"], rep["failures"])

    def test_manifest_missing_required_field_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            base = root / "vindr-cxr-demo"
            m = json.loads((base / "selection-manifest.json").read_text())
            del m["selectedCount"]
            (base / "selection-manifest.json").write_text(json.dumps(m))
            rep = aud.audit_vindr(root, False)
            self.assertIn(aud.R["MANIFEST_FIELD_MISSING"], rep["failures"])


class FakePixelPydicom:
    """Fake pydicom whose pixel_array always raises (decode failure)."""

    def dcmread(self, path, stop_before_pixels=False):
        if stop_before_pixels:
            return _FakeDs()
        raise RuntimeError("pixel decode failed")


class _FakeDs:
    Rows = 256
    Columns = 256
    PatientID = ""
    PatientName = ""
    StudyInstanceUID = ""
    Modality = ""
    file_meta = type("FM", (), {"TransferSyntaxUID": "1.2.840.10008.1.2.4.90"})()


class PixelDecodeTest(unittest.TestCase):
    def test_verify_pixels_without_pydicom_unavailable_and_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            old = aud._HAS_PYDICOM, aud.pydicom
            try:
                aud._HAS_PYDICOM = False
                aud.pydicom = None
                rep = aud.audit_vindr(root, True)
            finally:
                aud._HAS_PYDICOM, aud.pydicom = old
            self.assertFalse(rep["pixelDecodeVerified"])
            self.assertIn(aud.R["PIXEL_DECODE_UNAVAILABLE"], rep["failures"])
            self.assertEqual(rep["status"], "FAIL")

    def test_decode_failure_marks_failed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            build_cxr(root)
            old_pydicom, old_has = aud.pydicom, aud._HAS_PYDICOM
            try:
                aud.pydicom = FakePixelPydicom()
                aud._HAS_PYDICOM = True
                rep = aud.audit_vindr(root, True)
            finally:
                aud.pydicom, aud._HAS_PYDICOM = old_pydicom, old_has
            self.assertFalse(rep["pixelDecodeVerified"])
            self.assertIn(aud.R["PIXEL_DECODE_FAILED"], rep["failures"])
            self.assertEqual(rep["status"], "FAIL")


class Sha256SumsTest(unittest.TestCase):
    def test_duplicate_and_invalid_lines_flagged(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "f.txt", b"x")
            text = (f"{aud.sha256_bytes(b'x')}  f.txt\n"
                    f"{aud.sha256_bytes(b'x')}  f.txt\n"
                    "not-a-valid-line\n")
            w(root / "SHA256SUMS.txt", text)
            rep = aud.verify_sha256sums_file(root, "SHA256SUMS.txt")
            self.assertIn(aud.R["SHA_MANIFEST_DUPLICATE"], rep["failures"])
            self.assertIn(aud.R["SHA_MANIFEST_INVALID"], rep["failures"])

    def test_absolute_and_unc_names_rejected_before_normalize(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            w(root / "f.txt", b"x")
            text = (f"{aud.sha256_bytes(b'x')}  /etc/passwd\n"
                    f"{aud.sha256_bytes(b'x')}  \\\\server\\share\\x\n")
            w(root / "SHA256SUMS.txt", text)
            rep = aud.verify_sha256sums_file(root, "SHA256SUMS.txt")
            self.assertIn(aud.R["ABSOLUTE_PATH"], rep["failures"])


class MieticTest(unittest.TestCase):
    def _base(self, root: Path, validate_rows: list[list], mi_rows: int = 9630) -> None:
        base = root / "mietic-demo" / "mietic_1.0.0"
        w(base / "MIETIC.csv", csv_text(["instruction", "input", "output"],
                                        [["i", "in", "out"]] * mi_rows))
        header = ["\ufeff\u5806\u7e36ubject_id", "acuity", "Expert 1 Opinion",
                  "Expert 2 Opinion", "Expert 3 Opinion", "Final Decision"]
        w(base / "MIETIC-validate-samples.csv", csv_text(header, validate_rows))
        sums = []
        for name in ("MIETIC.csv", "MIETIC-validate-samples.csv"):
            sums.append(f"{aud.sha256_file(base / name)}  {name}\n")
        w(base / "SHA256SUMS.txt", "".join(sums))

    def test_expert_opinion_distinct_from_final_and_acuity(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            rows = []
            for i in range(50):
                rows.append([f"s{i}", str(i % 5 + 1), "AGREE" if i % 2 == 0 else "DISAGREE",
                             "AGREE", "UNCERTAIN" if i % 3 == 0 else "",
                             "RETAIN" if i < 36 else "REMOVE"])
            self._base(root, rows)
            rep = aud.audit_mietic(root)
            self.assertEqual(rep["status"], "PASS", rep["failures"])
            self.assertEqual(rep["validateSamples"]["subjects"], 50)
            self.assertEqual(rep["validateSamples"]["acuityRange"], [1, 5])
            self.assertIn("AGREE", rep["validateSamples"]["expertOpinionCounts"])
            self.assertIn("RETAIN", rep["validateSamples"]["finalDecisionCounts"])
            self.assertNotIn("RETAIN", rep["validateSamples"]["expertOpinionCounts"])
            self.assertNotIn("AGREE", rep["validateSamples"]["finalDecisionCounts"])
            self.assertTrue(rep["subjectIdHeaderNormalized"])

    def test_invalid_expert_and_duplicate_subject_fail(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            rows = [["s1", "3", "AGREE", "AGREE", "", "RETAIN"],
                    ["s1", "3", "AGREE", "AGREE", "", "RETAIN"],
                    ["s2", "9", "MAYBE", "AGREE", "", "REMOVE"]]
            self._base(root, rows)
            rep = aud.audit_mietic(root)
            self.assertEqual(rep["status"], "FAIL")
            self.assertIn(aud.R["DUPLICATE_SUBJECT"], rep["failures"])
            self.assertIn(aud.R["ACUITY_INVALID"], rep["failures"])
            self.assertIn(aud.R["EXPERT_INVALID"], rep["failures"])

    def test_float_acuity_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._base(root, [["s1", "2.9", "AGREE", "AGREE", "", "RETAIN"]], mi_rows=3)
            rep = aud.audit_mietic(root)
            self.assertIn(aud.R["ACUITY_INVALID"], rep["failures"])
            self.assertEqual(rep["status"], "FAIL")

    def test_short_row_missing_required_field_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            base = root / "mietic-demo" / "mietic_1.0.0"
            header = ["\ufeff\u5806\u7e36ubject_id", "acuity", "Expert 1 Opinion",
                      "Expert 2 Opinion", "Expert 3 Opinion", "Final Decision"]
            w(base / "MIETIC.csv", csv_text(["instruction", "input", "output"], [["i", "in", "out"]]))
            w(base / "MIETIC-validate-samples.csv", csv_text(header, [["s1", "3", "AGREE", "AGREE", ""]]))
            sums = []
            for name in ("MIETIC.csv", "MIETIC-validate-samples.csv"):
                sums.append(f"{aud.sha256_file(base / name)}  {name}\n")
            w(base / "SHA256SUMS.txt", "".join(sums))
            rep = aud.audit_mietic(root)
            self.assertIn(aud.R["REQUIRED_FIELD_MISSING"], rep["failures"])
            self.assertEqual(rep["status"], "FAIL")


class MimicEdTest(unittest.TestCase):
    def test_stream_sha_ok_and_mac_junk_counted(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            base = root / "mimic4-ed-demo"
            z = base / "mimic-iv-ed_2.2.zip"
            base.mkdir(parents=True)
            data = b"ed/triage.csv.gz content"
            with zipfile.ZipFile(z, "w") as zf:
                zf.writestr("ed/triage.csv.gz", data)
                zf.writestr("__MACOSX/._triage", b"junk")
                zf.writestr("SHA256SUMS.txt",
                            f"{aud.sha256_bytes(data)}  ed/triage.csv.gz\n".encode())
            rep = aud.audit_mimic_ed(root)
            self.assertEqual(rep["status"], "PASS", rep["failures"])
            self.assertEqual(rep["shaManifestVerified"], 1)
            self.assertEqual(rep["macJunkMembers"], 1)

    def test_internal_sha_mismatch_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            base = root / "mimic4-ed-demo"
            z = base / "mimic-iv-ed_2.2.zip"
            base.mkdir(parents=True)
            with zipfile.ZipFile(z, "w") as zf:
                zf.writestr("ed/triage.csv.gz", b"actual")
                zf.writestr("SHA256SUMS.txt", f"{'0' * 64}  ed/triage.csv.gz\n")
            rep = aud.audit_mimic_ed(root)
            self.assertEqual(rep["status"], "FAIL")
            self.assertIn(aud.R["SHA_MISMATCH"], rep["failures"])

    def test_zip_member_escape_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            base = root / "mimic4-ed-demo"
            z = base / "mimic-iv-ed_2.2.zip"
            base.mkdir(parents=True)
            with zipfile.ZipFile(z, "w") as zf:
                zf.writestr("../escape.txt", b"x")
                zf.writestr("SHA256SUMS.txt", f"{aud.sha256_bytes(b'x')}  ../escape.txt\n")
            rep = aud.audit_mimic_ed(root)
            self.assertIn(aud.R["ZIP_BAD_MEMBER"], rep["failures"])


class NoPhiTest(unittest.TestCase):
    def test_report_has_no_patient_text_or_raw_ids(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            base = root / "mietic-demo" / "mietic_1.0.0"
            w(base / "MIETIC.csv", "instruction,input,output\nsecret-name,secret-in,secret-out\n")
            w(base / "MIETIC-validate-samples.csv",
              "\ufeff\u5806\u7e36ubject_id,acuity,Expert 1 Opinion,Expert 2 Opinion,Expert 3 Opinion,Final Decision\n"
              "PRIVATE-ID,3,AGREE,AGREE,,RETAIN\n")
            w(base / "SHA256SUMS.txt", "")
            rep = aud.build_report(root, False, aud.DEFAULT_EXPECTED_MANIFEST_SHA)
            text = json.dumps(rep, ensure_ascii=False)
            for forbidden in ("secret-name", "secret-in", "secret-out", "PRIVATE-ID"):
                self.assertNotIn(forbidden, text)


class OutputSafetyTest(unittest.TestCase):
    @unittest.skipUnless(os.name == "posix", "requires POSIX permissions")
    def test_write_private_does_not_chmod_existing_parent(self):
        with tempfile.TemporaryDirectory() as tmp:
            parent = Path(tmp) / "existing"
            parent.mkdir()
            os.chmod(parent, 0o755)
            out = parent / "report.json"
            aud._write_private(out, {"x": 1})
            self.assertEqual(os.stat(parent).st_mode & 0o777, 0o755)
            self.assertEqual(os.stat(out).st_mode & 0o777, 0o600)

    @unittest.skipUnless(os.name == "posix", "requires POSIX permissions")
    def test_write_private_creates_multilevel_0700(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "a" / "b" / "c" / "report.json"
            aud._write_private(out, {"x": 1})
            self.assertEqual(os.stat(out.parent).st_mode & 0o777, 0o700)
            self.assertEqual(os.stat(out.parent.parent).st_mode & 0o777, 0o700)
            self.assertEqual(os.stat(out.parent.parent.parent).st_mode & 0o777, 0o700)
            self.assertEqual(os.stat(out).st_mode & 0o777, 0o600)

    def test_main_end_to_end_success(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / "src"
            root.mkdir()
            w(root / "a.bin", b"hello")
            sha = aud.sha256_bytes(b"hello")
            manifest = root / "checksums.json"
            manifest.write_text(json.dumps([{"path": "a.bin", "bytes": 5, "sha256": sha}]))
            expected = aud.sha256_file(manifest)
            build_cxr(root)
            MieticTest._base(None, root, [[f"s{i}", "3", "AGREE", "AGREE", "", "RETAIN"] for i in range(10)], mi_rows=5)
            base = root / "mimic4-ed-demo"
            base.mkdir()
            z = base / "mimic-iv-ed_2.2.zip"
            data = b"ed/triage.csv.gz content"
            with zipfile.ZipFile(z, "w") as zf:
                zf.writestr("ed/triage.csv.gz", data)
                zf.writestr("SHA256SUMS.txt", f"{aud.sha256_bytes(data)}  ed/triage.csv.gz\n")
            out = Path(tmp) / "out" / "report.json"
            code = aud.main(["--sources-root", str(root), "--output", str(out),
                             "--expected-manifest-sha256", expected])
            self.assertEqual(code, 0)
            d = json.loads(out.read_text())
            self.assertTrue(d["ok"])
            self.assertEqual({k: v["status"] for k, v in d["datasets"].items()},
                             {"vindr-cxr-demo": "PASS", "mietic-demo": "PASS", "mimic4-ed-demo": "PASS"})

    def test_write_private_rejects_symlink_ancestor(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            real = root / "real"
            real.mkdir()
            try:
                (root / "lnk").symlink_to(real, target_is_directory=True)
            except (OSError, NotImplementedError):
                self.skipTest("symlinks unavailable")
            with self.assertRaises(ValueError):
                aud._write_private(root / "lnk" / "report.json", {"x": 1})

    def test_main_rejects_output_inside_sources(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / "src"
            root.mkdir()
            code = aud.main(["--sources-root", str(root), "--output", str(root / "r.json")])
            self.assertEqual(code, 2)


if __name__ == "__main__":
    unittest.main()
