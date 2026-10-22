import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from audit_lidc_derived_demo import audit_archive


def _archive(root: Path, *, overlap: bool = True) -> Path:
    path = root / "demo.zip"
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("data.yaml", "names: ['Benign', 'Equivocal', 'Malignant']\n")
        for split, patient in (("train", "0001"), ("valid", "0001" if overlap else "0002"), ("test", "0003")):
            stem = f"LIDC-IDRI-{patient}slice_10_bmp.rf.{split}"
            zf.writestr(f"{split}/images/{stem}.jpg", b"fake")
            zf.writestr(f"{split}/labels/{stem}.txt", "2 0.5 0.5 0.25 0.25\n")
    return path


class AuditTest(unittest.TestCase):
    def test_private_demo_is_technically_usable_but_clinically_blocked(self):
        with tempfile.TemporaryDirectory() as directory:
            report = audit_archive(_archive(Path(directory)))
        self.assertTrue(report["ok"])
        self.assertTrue(report["useScope"]["privateUseOnly"])
        self.assertTrue(report["useScope"]["internalTechnicalMetricsEligible"])
        self.assertFalse(report["useScope"]["clinicalScorable"])
        self.assertEqual(report["crossSplitPatientOverlap"]["train__valid"], 1)


    def test_invalid_yolo_row_is_counted_without_failing_archive_integrity(self):
        with tempfile.TemporaryDirectory() as directory:
            path = _archive(Path(directory), overlap=False)
            rewritten = Path(directory) / "invalid.zip"
            with zipfile.ZipFile(path) as source, zipfile.ZipFile(rewritten, "w") as target:
                for entry in source.infolist():
                    data = source.read(entry.filename)
                    if entry.filename == "test/labels/LIDC-IDRI-0003slice_10_bmp.rf.test.txt":
                        data = b"2 1.2 0.5 0.25 0.25\n"
                    target.writestr(entry, data)
            report = audit_archive(rewritten)
        self.assertTrue(report["ok"])
        self.assertEqual(report["splits"]["test"]["invalidLabelRows"], 1)
