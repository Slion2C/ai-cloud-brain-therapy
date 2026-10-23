"""Original DICOM stays on the local gateway. Remote payloads contain no DICOM tags."""
import hashlib
import json
import shutil
import uuid
import zipfile
from pathlib import Path, PurePosixPath

import numpy as np
import pydicom
from pydicom.uid import CTImageStorage

MAX_UPLOAD = 2 * 1024**3
MAX_EXPANDED = 4 * 1024**3
MAX_INSTANCES = 2000


def unpack(files, target):
    target.mkdir(parents=True, exist_ok=False)
    count = total = 0
    paths = []
    for source in files:
        members = []
        if zipfile.is_zipfile(source):
            with zipfile.ZipFile(source) as archive:
                for info in archive.infolist():
                    if info.is_dir():
                        continue
                    name = PurePosixPath(info.filename.replace("\\", "/"))
                    if name.is_absolute() or ".." in name.parts or ":" in str(name) or info.flag_bits & 1:
                        raise ValueError("ZIP 包含非法路径或加密文件")
                    count += 1
                    total += info.file_size
                    if count > MAX_INSTANCES or total > MAX_EXPANDED:
                        raise ValueError("解压后超过 4GB 或 2000 个实例")
                    out = target / f"{count}.dcm"
                    with archive.open(info) as src, out.open("wb") as dst:
                        copied = 0
                        while chunk := src.read(1024*1024):
                            copied += len(chunk)
                            if copied > info.file_size:
                                raise ValueError("ZIP 解压尺寸异常")
                            dst.write(chunk)
                    paths.append(out)
        else:
            count += 1
            total += source.stat().st_size
            if count > MAX_INSTANCES or total > MAX_EXPANDED:
                raise ValueError("资料超过 4GB 或 2000 个实例")
            out = target / f"{count}.dcm"
            shutil.copyfile(source, out)
            paths.append(out)
    return paths


def read_series(paths):
    groups, patients, instances = {}, set(), set()
    for path in paths:
        try:
            ds = pydicom.dcmread(path)
        except Exception as exc:
            raise ValueError("包含无法解析的 DICOM 文件") from exc
        if str(ds.get("SOPClassUID", "")) != str(CTImageStorage) or int(ds.get("NumberOfFrames", 1)) != 1:
            raise ValueError("首版只支持常规单帧 CT，增强多帧或其他模态不受支持")
        patient = str(ds.get("PatientID", "")).strip()
        if not patient:
            raise ValueError("DICOM 缺少患者标识，无法核对混合患者")
        patients.add((patient, str(ds.get("IssuerOfPatientID", ""))))
        uid = str(ds.get("SOPInstanceUID", ""))
        series = str(ds.get("SeriesInstanceUID", ""))
        if not uid or not series or uid in instances:
            raise ValueError("DICOM 缺少 UID 或存在重复实例")
        instances.add(uid)
        groups.setdefault(series, []).append((ds, path))
    if len(patients) != 1:
        raise ValueError("资料包含多个患者，不能混合导入")
    return groups, next(iter(patients))[0]


def build_volume(items):
    if len(items) < 3:
        raise ValueError("三维分析至少需要三张连续 CT 切片")
    try:
        first = items[0][0]
        if int(first.Rows)*int(first.Columns)*len(items) > 512*512*2000:
            raise ValueError("体数据超过首版处理容量，请导出较小的诊断序列")
        direction = np.asarray(first.ImageOrientationPatient, dtype=float)
        spacing_yx = np.asarray(first.PixelSpacing, dtype=float)
        normal = np.cross(direction[:3], direction[3:])
        if direction.shape != (6,) or spacing_yx.shape != (2,) or not np.isfinite(direction).all() or not np.isfinite(spacing_yx).all():
            raise ValueError("空间信息无效")
        if not np.allclose([np.linalg.norm(direction[:3]), np.linalg.norm(direction[3:]), np.linalg.norm(normal)], 1, atol=1e-4) or np.any(spacing_yx <= 0):
            raise ValueError("方向或像素间距无效")
        # Axial only in v1; never label an oblique/coronal reformat as an axial series.
        if abs(normal[2]) < .999:
            raise ValueError("首版仅支持轴位 CT，斜位序列需要重新导出")
        items = sorted(items, key=lambda pair: np.dot(np.asarray(pair[0].ImagePositionPatient, float), normal))
        positions = np.asarray([ds.ImagePositionPatient for ds, _ in items], float)
        distances = np.diff(positions @ normal)
        dz = float(np.median(distances))
        if not np.isfinite(positions).all() or dz <= 0 or not np.allclose(distances, dz, rtol=.02, atol=.05):
            raise ValueError("切片重复、不连续或层间距不一致，请选择连续序列")
        if not np.allclose(positions, positions[0]+np.arange(len(items))[:, None]*dz*normal, atol=.1):
            raise ValueError("不支持机架倾斜或切片平移")
        volume = np.empty((int(first.Columns), int(first.Rows), len(items)), dtype=np.float32)
        for index, (ds, _) in enumerate(items):
            if not np.allclose(ds.ImageOrientationPatient, direction, atol=1e-4) or not np.allclose(ds.PixelSpacing, spacing_yx, atol=1e-5):
                raise ValueError("序列的方向或像素间距不一致")
            if ds.get("PhotometricInterpretation") != "MONOCHROME2" or int(ds.get("SamplesPerPixel", 1)) != 1:
                raise ValueError("不支持的像素编码")
            pixels = ds.pixel_array
            if pixels.shape != (first.Rows, first.Columns) or pixels.size > 4096**2:
                raise ValueError("切片尺寸不一致或过大")
            slope, intercept = float(ds.RescaleSlope), float(ds.RescaleIntercept)
            if not np.isfinite([slope, intercept]).all() or slope <= 0:
                raise ValueError("HU 转换参数无效")
            volume[:, :, index] = pixels.T.astype(np.float32)*slope+intercept
        affine = np.eye(4)
        affine[:3, 0] = direction[:3]*spacing_yx[1]
        affine[:3, 1] = direction[3:]*spacing_yx[0]
        affine[:3, 2] = normal*dz
        affine[:3, 3] = positions[0]
        return volume, {"shape": list(volume.shape), "spacing": [float(spacing_yx[1]), float(spacing_yx[0]), dz],
                        "affineLps": affine.tolist(), "orientation": direction.tolist(),
                        "pixelReviewRequired": True,
                        "burnedInFlag": any(str(ds.get("BurnedInAnnotation", "UNKNOWN")) != "NO" for ds, _ in items),
                        "sourceInstances": [str(ds.SOPInstanceUID) for ds, _ in items]}
    except (AttributeError, KeyError) as exc:
        raise ValueError("缺少方向、位置、间距或 HU 转换信息") from exc
    except (NotImplementedError, RuntimeError) as exc:
        raise ValueError("压缩像素无法解码，请导出未压缩单帧 CT") from exc


def import_batch(files, root):
    batch = uuid.uuid4().hex
    directory = root / batch
    paths = unpack(files, directory / "originals")
    groups, patient = read_series(paths)
    result = []
    for _, items in groups.items():
        identifier = uuid.uuid4().hex
        destination = directory / identifier
        destination.mkdir()
        volume, meta = build_volume(items)
        np.save(destination / "volume.npy", volume, allow_pickle=False)
        digestor = hashlib.sha256()
        for z in range(volume.shape[2]):
            digestor.update(volume[:, :, z].tobytes())
        digestor.update(json.dumps(meta["affineLps"]).encode())
        digest = digestor.hexdigest()
        meta.update(id=identifier, batch=batch, digest=digest)
        (destination / "metadata.json").write_text(json.dumps(meta), encoding="utf-8")
        result.append({k: v for k, v in meta.items() if k != "sourceInstances"})
    # Identity is returned only to the local Java boundary for explicit order matching.
    return {"batchId": batch, "patientIdentifier": patient, "series": result}
