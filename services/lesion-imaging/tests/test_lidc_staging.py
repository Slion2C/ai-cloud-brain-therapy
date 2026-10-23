"""Adversarial checks for CT completeness, spatial registration and reader linkage."""
from pathlib import Path
import numpy as np
import pydicom
import pytest
from pydicom.dataset import Dataset, FileDataset, FileMetaDataset
from pydicom.uid import ExplicitVRLittleEndian, CTImageStorage, generate_uid
from lesion.lidc_staging import matching_sr, seg_regions
from scripts.validate_lidc_ct_download import validate_record, quarantine_temporaries
from scripts.stage_lidc_rois import partitions

def dataset(z=0):
    meta=FileMetaDataset()
    meta.TransferSyntaxUID=ExplicitVRLittleEndian
    meta.MediaStorageSOPClassUID=CTImageStorage
    meta.MediaStorageSOPInstanceUID=generate_uid()
    ds=FileDataset(None,{},file_meta=meta,preamble=b"\0"*128)
    ds.SOPClassUID=CTImageStorage
    ds.SOPInstanceUID=meta.MediaStorageSOPInstanceUID
    ds.PatientID="P1"; ds.Modality="CT"; ds.SeriesInstanceUID="1.2.3"; ds.StudyInstanceUID="1.2.4"
    ds.FrameOfReferenceUID="1.2.5"
    ds.Rows=4; ds.Columns=5
    ds.ImageOrientationPatient=[1,0,0,0,1,0]
    ds.ImagePositionPatient=[10,20,float(z)]
    ds.PixelSpacing=[2,.5]
    ds.SamplesPerPixel=1; ds.PhotometricInterpretation="MONOCHROME2"
    ds.BitsAllocated=ds.BitsStored=16; ds.HighBit=15; ds.PixelRepresentation=1
    ds.RescaleSlope=1; ds.RescaleIntercept=-1024
    ds.PixelData=np.zeros((4,5),np.int16).tobytes()
    return ds

def record():
    return {"subjectId":"P1","ctSeries":{"crdcSeriesUuid":"series","seriesInstanceUID":"1.2.3",
            "studyInstanceUID":"1.2.4","instanceCount":1}}

def put(tmp_path,ds,name="slice.dcm"):
    path=tmp_path/"ct"/"P1"/"CT"/"series"/name
    path.parent.mkdir(parents=True,exist_ok=True)
    ds.save_as(path,enforce_file_format=True)
    return path

def test_truncated_pixel_data_cannot_pass_header_only_count(tmp_path):
    ds=dataset()
    ds.PixelData=b"\0\0"
    put(tmp_path,ds)
    result=validate_record(record(),tmp_path/"ct")
    assert not result["complete"] and result["parseErrors"]

def test_wrong_patient_cannot_pass_matching_count(tmp_path):
    ds=dataset(); ds.PatientID="P2"; put(tmp_path,ds)
    assert not validate_record(record(),tmp_path/"ct")["complete"]

def test_duplicate_uid_cannot_replace_missing_slice(tmp_path):
    ds=dataset(); put(tmp_path,ds); put(tmp_path,ds,"duplicate.dcm")
    row=record(); row["ctSeries"]["instanceCount"]=2
    assert not validate_record(row,tmp_path/"ct")["complete"]

def test_temporary_quarantine_preserves_originals_and_requires_valid_pixels(tmp_path):
    canonical=put(tmp_path,dataset())
    partial=canonical.with_name("slice.dcm123")
    partial.write_bytes(b"unfinished")
    assert quarantine_temporaries(record(),tmp_path/"ct",tmp_path/"quarantine")==1
    assert canonical.exists() and not partial.exists()
    assert (tmp_path/"quarantine"/partial.relative_to(tmp_path/"ct")).read_bytes()==b"unfinished"
    assert validate_record(record(),tmp_path/"ct")["complete"]
    partial.write_bytes(b"retry")
    ds=dataset(); ds.PixelData=b"\0\0"; put(tmp_path,ds)
    with pytest.raises(ValueError):
        quarantine_temporaries(record(),tmp_path/"ct",tmp_path/"quarantine2")
    assert partial.exists()

def seq(**kwargs):
    item=Dataset()
    for k,v in kwargs.items():
        setattr(item,k,v)
    return [item]

def segmentation(ct):
    ds=dataset()
    ds.SOPClassUID="1.2.840.10008.5.1.4.1.1.66.4"
    ds.Modality="SEG"; ds.SegmentationType="BINARY"; ds.NumberOfFrames=1
    ds.SegmentSequence=seq(SegmentNumber=1,TrackingUID="1.2.6",TrackingID="Nodule 1",
        SegmentLabel="Nodule 1",SegmentedPropertyTypeCodeSequence=seq(CodeMeaning="Nodule"))
    ds.ReferencedSeriesSequence=seq(SeriesInstanceUID=ct.SeriesInstanceUID,
        ReferencedInstanceSequence=seq(ReferencedSOPInstanceUID=ct.SOPInstanceUID))
    ds.SharedFunctionalGroupsSequence=seq(
        PlaneOrientationSequence=seq(ImageOrientationPatient=ct.ImageOrientationPatient),
        PixelMeasuresSequence=seq(PixelSpacing=ct.PixelSpacing))
    ds.PerFrameFunctionalGroupsSequence=seq(
        SegmentIdentificationSequence=seq(ReferencedSegmentNumber=1),
        DerivationImageSequence=seq(SourceImageSequence=seq(ReferencedSOPInstanceUID=ct.SOPInstanceUID)),
        PlanePositionSequence=seq(ImagePositionPatient=ct.ImagePositionPatient))
    pixels=np.zeros((4,5),np.int16); pixels[1:3,2:4]=1; ds.PixelData=pixels.tobytes()
    return ds

def regions(seg,ct):
    uid=str(ct.SOPInstanceUID)
    return seg_regions(seg,{uid:ct},{uid:0},{}, "P1","1.2.4","1.2.3")

def test_seg_box_axis_order_and_compact_mask():
    ct=dataset(); r=regions(segmentation(ct),ct)[0]
    assert r["box"]==[2,1,0,4,3,1]
    assert r["voxelCount"]==4 and r["mask"].shape==(2,2,1)

@pytest.mark.parametrize("field",["position","orientation","spacing","frameOfReference","sourceUid"])
def test_same_series_is_insufficient_for_seg_registration(field):
    ct=dataset(); seg=segmentation(ct)
    if field=="position":
        seg.PerFrameFunctionalGroupsSequence[0].PlanePositionSequence[0].ImagePositionPatient=[11,20,0]
    elif field=="orientation":
        seg.SharedFunctionalGroupsSequence[0].PlaneOrientationSequence[0].ImageOrientationPatient=[0,1,0,1,0,0]
    elif field=="spacing":
        seg.SharedFunctionalGroupsSequence[0].PixelMeasuresSequence[0].PixelSpacing=[1,1]
    elif field=="frameOfReference":
        seg.FrameOfReferenceUID="1.9.9"
    else:
        seg.PerFrameFunctionalGroupsSequence[0].DerivationImageSequence[0].SourceImageSequence[0].ReferencedSOPInstanceUID="1.9.9"
    with pytest.raises(ValueError):
        regions(seg,ct)

def test_reader_scores_require_direct_seg_and_tracking_identity():
    group={"segmentReferences":[{"segSOPInstanceUID":"seg1","segmentNumber":1}],
           "fields":{"Tracking Unique Identifier":[{"value":"tracking1"}]}}
    region={"segmentNumber":1,"trackingUID":"tracking1"}
    assert matching_sr([group],"seg2",region)==[]
    assert matching_sr([group],"seg1",region)==[group]
    with pytest.raises(ValueError,match="TrackingUID"):
        matching_sr([group],"seg1",{"segmentNumber":1,"trackingUID":"tracking2"})

def test_patient_partition_is_deterministic_and_reserves_used_cases():
    ids=[f"LIDC-IDRI-{i:04}" for i in range(1,1001)]
    a=partitions([{"subjectId":i} for i in ids])
    b=partitions([{"subjectId":i} for i in reversed(ids)])
    assert a==b
    assert [list(a.values()).count(s) for s in ("gallery","development","test")]==[700,150,150]
    assert all(a[p]=="gallery" for p in ("LIDC-IDRI-0001","LIDC-IDRI-0003","LIDC-IDRI-0005"))
