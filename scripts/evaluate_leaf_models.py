"""Evaluate a TomatoScan export on one unseen source per classifier test photo.

Requires Python 3.11+, Pillow, numpy and TensorFlow 2.20. The manifest must be
from the same run. Run first with --detector alone to cache detection boxes.
Add --classifier to check crop accuracy, including misses and abstentions.
"""
import argparse
import csv
import hashlib
import io
import json
import re
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageOps
import tensorflow as tf


def source(row):
    # Augmented files contain the original UUID followed by an augmentation UUID.
    match = re.search(r"[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}", Path(row["member"]).name, re.I)
    if not match:
        raise ValueError("Unrecognized source name in manifest")
    return match[0].lower()


def independent_test(rows):
    seen = {source(r) for r in rows if r["split"] != "test"}
    test = [r for r in rows if r["split"] == "test"]
    eligible = [r for r in test if source(r) not in seen]
    unique = {}
    for r in sorted(eligible, key=lambda row: (len(row["member"]), row["member"])):
        unique.setdefault(source(r), r)
    print(f"Test {len(test)}, overlapping {len(test)-len(eligible)}, distinct unseen {len(unique)}")
    return list(unique.values())


def model(path, src, dst):
    runtime = tf.lite.Interpreter(model_path=str(path), num_threads=2)
    runtime.allocate_tensors()
    inp, = runtime.get_input_details()
    out, = runtime.get_output_details()
    assert tuple(inp["shape"]) == src and tuple(out["shape"]) == dst
    assert inp["dtype"] == out["dtype"] == np.float32

    def predict(data):
        runtime.set_tensor(inp["index"], np.ascontiguousarray(data[None], dtype=np.float32))
        runtime.invoke()
        result = runtime.get_tensor(out["index"])[0]
        assert np.isfinite(result).all()
        return result

    return predict


def locate(photo, detect):
    w, h = photo.size
    sw, sh = max(1, w * 640 // max(w, h)), max(1, h * 640 // max(w, h))
    left, top = (640 - sw) // 2, (640 - sh) // 2
    framed = Image.new("RGB", (640, 640), (114,) * 3)
    framed.paste(photo.resize((sw, sh), Image.Resampling.BILINEAR), (left, top))
    raw = detect(np.asarray(framed, dtype=np.float32).transpose(2, 0, 1) / 255)
    for i in np.argsort(-raw[4]):
        x, y, width, height, score = raw[:, i].tolist()
        if score < .60:
            break
        if max(x, y, width, height) <= 1.5:
            x, y, width, height = (v * 640 for v in (x, y, width, height))
        a = max(0, int((x - width / 2 - left) * w / sw))
        b = max(0, int((y - height / 2 - top) * h / sh))
        c = min(w, int((x + width / 2 - left) * w / sw))
        d = min(h, int((y + height / 2 - top) * h / sh))
        if c > a and d > b:
            dx, dy = (c - a) // 10, (d - b) // 10
            return [max(0, a - dx), max(0, b - dy), min(w, c + dx), min(h, d + dy)]
    return None


def classify(photo, predict):
    w, h = photo.size
    sw, sh = max(1, w * 320 // max(w, h)), max(1, h * 320 // max(w, h))
    resized = tf.image.resize(np.asarray(photo), [sh, sw], method="bilinear")
    data = tf.image.pad_to_bounding_box(resized, (320 - sh) // 2, (320 - sw) // 2, 320, 320)
    scores = predict(data.numpy())
    assert np.isclose(scores.sum(), 1, atol=1e-4)
    return int(scores.argmax()), float(scores.max())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ["manifest", "archive", "detector", "classifier", "out"]:
        parser.add_argument("--" + name, type=Path, required=name != "classifier")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    with args.manifest.open(encoding="utf-8-sig") as stream:
        test = independent_test(list(csv.DictReader(stream)))
    det_hash = hashlib.sha256(args.detector.read_bytes()).hexdigest()
    cache = args.out / f"boxes-{det_hash}.json"
    boxes = json.loads(cache.read_text()) if cache.exists() else {}
    detect = model(args.detector, (1, 3, 640, 640), (1, 5, 8400))
    predict = model(args.classifier, (1, 320, 320, 3), (1, 10)) if args.classifier else None
    results = []
    with zipfile.ZipFile(args.archive) as z:
        for i, row in enumerate(test, 1):
            with Image.open(io.BytesIO(z.read(row["member"]))) as raw:
                photo = ImageOps.exif_transpose(raw).convert("RGB")
            key = row["key"]
            assert hashlib.sha256(str(photo.size).encode() + photo.tobytes()).hexdigest() == key
            if key not in boxes:
                boxes[key] = locate(photo, detect)
            box = boxes[key]
            result = dict(label=row["label"], truth=int(row["class_id"]), detected=box is not None)
            if predict:
                result["whole"], _ = classify(photo, predict)
                if box:
                    pred, prob = classify(photo.crop(box), predict)
                    if prob >= .40:
                        result["accepted"] = pred
            results.append(result)
            if i % 100 == 0 or i == len(test):
                cache.write_text(json.dumps(boxes))
                print(i, "photos,", sum(r["detected"] for r in results), "detected", flush=True)

    def summarize(group):
        return dict(photos=len(group), detected=sum(r["detected"] for r in group),
                    **(dict(classifier_correct=sum(r["whole"] == r["truth"] for r in group),
                            accepted=sum("accepted" in r for r in group),
                            paired_correct=sum(r.get("accepted") == r["truth"] for r in group))
                       if predict else {}))

    total = summarize(results)
    print(total)
    report = dict(detector_sha256=det_hash, total=total, classes={
        name: summarize([r for r in results if r["label"] == name])
        for name in sorted({r["label"] for r in results})})
    if predict:
        report["classifier_sha256"] = hashlib.sha256(args.classifier.read_bytes()).hexdigest()
    (args.out / ("paired.json" if predict else "coverage.json")).write_text(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
