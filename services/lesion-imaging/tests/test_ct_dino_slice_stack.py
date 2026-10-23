import hashlib

from PIL import Image

from scripts.evaluate_ct_dino import crop_receipt, image_specs, load_image_spec
from scripts.train_ct_dino import MultiCropDataset


def test_slice_stack_boundaries_match_training_and_evaluation(tmp_path):
    paths = []
    for index, value in enumerate((25, 125, 225)):
        path = tmp_path / f"{index}.png"
        Image.new("L", (32, 32), value).save(path)
        paths.append(path)

    samples = [{"path": str(path), "caseId": "one", "scale": "tight", "slice": index}
               for index, path in enumerate(paths)]
    dataset = MultiCropDataset(samples, 224, 98, 1, 7, slice_stack=True)
    expected = [(25, 25, 125), (25, 125, 225), (125, 225, 225)]

    assert dataset.triplets == [(0, 0, 1), (0, 1, 2), (1, 2, 2)]
    assert [dataset._image(index).getpixel((0, 0)) for index in range(3)] == expected
    assert [load_image_spec(spec, True).getpixel((0, 0))
            for spec in image_specs(paths, True)] == expected


def test_slice_stack_cache_signature_differs_from_rgb(tmp_path):
    images = []
    for index in (3, 1, 2):
        path = tmp_path / f"{index}.png"
        Image.new("L", (8, 8), index).save(path)
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        images.append({"slice": index, "tightPath": str(path), "tightSHA256": digest,
                       "contextPath": str(path), "contextSHA256": digest})
    row = {"caseId": "one", "evidenceId": "evidence-one", "images": images}

    rgb_paths, rgb_signature = crop_receipt(row)
    stack_paths, stack_signature = crop_receipt(row, slice_stack=True)
    assert rgb_paths == stack_paths
    assert [path.name for path in stack_paths["tight"]] == ["1.png", "2.png", "3.png"]
    assert rgb_signature != stack_signature
