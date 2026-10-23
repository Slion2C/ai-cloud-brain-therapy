import io
import zipfile

import numpy as np
import pytest
from pydicom.dataset import Dataset, FileDataset, FileMetaDataset
from pydicom.uid import ExplicitVRLittleEndian, CTImageStorage, generate_uid

from lesion.dicom import build_volume, read_series, unpack, import_batch


def ct(z, patient="P1", series=None):
    meta = FileMetaDataset()
    meta.TransferSyntaxUID = ExplicitVRLittleEndian
    meta.MediaStorageSOPClassUID = CTImageStorage
    meta.MediaStorageSOPInstanceUID = generate_uid()
    d = FileDataset(None, {}, file_meta=meta, preamble=b"\0"*128)
    d.SOPClassUID = CTImageStorage
    d.SOPInstanceUID = meta.MediaStorageSOPInstanceUID
    d.SeriesInstanceUID = series or "1.2.3"
    d.PatientID = patient
    d.Rows, d.Columns = 4, 5
    d.ImageOrientationPatient = [1, 0, 0, 0, 1, 0]
    d.ImagePositionPatient = [10, 20, z]
    d.PixelSpacing = [2, .5]
    d.RescaleSlope, d.RescaleIntercept = 2, -1024
    d.PhotometricInterpretation = "MONOCHROME2"
    d.SamplesPerPixel = 1
    d.BitsAllocated = d.BitsStored = 16
    d.HighBit = 15
    d.PixelRepresentation = 1
    d.PixelData = np.full((4, 5), z, dtype=np.int16).tobytes()
    d.BurnedInAnnotation = "NO"
    return d


def test_geometry_sort_hu_and_left_right():
    volume, meta = build_volume([(ct(z), None) for z in (4, 0, 2)])
    assert volume.shape == (5, 4, 3)
    assert volume[0, 0].tolist() == [-1024, -1020, -1016]
    assert meta["spacing"] == [.5, 2, 2]
    affine = np.array(meta["affineLps"])
    assert (affine @ [2, 3, 1, 1]).tolist() == [11, 26, 2, 1]


@pytest.mark.parametrize("positions", [(0, 2, 8), (0, 0, 2)])
def test_gaps_and_duplicates_rejected(positions):
    with pytest.raises(ValueError):
        build_volume([(ct(z), None) for z in positions])


def test_mixed_patient_and_repeated_instance_rejected(tmp_path):
    paths = []
    for i, patient in enumerate(("P1", "P2")):
        p = tmp_path/f"{i}.dcm"
        ct(i, patient).save_as(p, enforce_file_format=True)
        paths.append(p)
    with pytest.raises(ValueError, match="多个患者"):
        read_series(paths)
    with pytest.raises(ValueError, match="重复实例"):
        read_series([paths[0], paths[0]])


def test_multiframe_rejected(tmp_path):
    d = ct(0)
    d.NumberOfFrames = 2
    p = tmp_path/"enhanced.dcm"
    d.save_as(p, enforce_file_format=True)
    with pytest.raises(ValueError, match="单帧"):
        read_series([p])


def test_missing_calibration_rejected():
    rows = [(ct(z), None) for z in (0, 2, 4)]
    del rows[1][0].RescaleSlope
    with pytest.raises(ValueError, match="缺少"):
        build_volume(rows)


@pytest.mark.parametrize("filename", ["../../secret", "/tmp/file", "C:/file", "..\\escape"])
def test_zip_traversal_rejected(tmp_path, filename):
    archive = tmp_path/"bad.zip"
    with zipfile.ZipFile(archive, "w") as z:
        z.writestr(filename, b"x")
    with pytest.raises(ValueError, match="非法路径"):
        unpack([archive], tmp_path/"out")


def test_import_retains_originals_and_local_source_map(tmp_path):
    paths = []
    for i in (4, 0, 2):
        p = tmp_path/f"{i}.dcm"
        ct(i).save_as(p, enforce_file_format=True)
        paths.append(p)
    result = import_batch(paths, tmp_path/"archive")
    assert result["patientIdentifier"] == "P1"
    assert len(result["series"]) == 1
    assert "sourceInstances" not in result["series"][0]
    folder = tmp_path/"archive"/result["batchId"]
    assert len(list((folder/"originals").iterdir())) == 3
    assert (folder/result["series"][0]["id"]/"metadata.json").exists()
