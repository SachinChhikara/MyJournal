"""Run PaddleOCR locally and retain line boxes for TrOCR (Python 3.12)."""

import argparse
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--images", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--boxes", type=Path, required=True)
    args = parser.parse_args()

    from paddleocr import PaddleOCR

    ocr = PaddleOCR(use_doc_orientation_classify=False, use_doc_unwarping=False,
                    use_textline_orientation=False,
                    text_detection_model_name="PP-OCRv5_mobile_det",
                    text_recognition_model_name="PP-OCRv5_mobile_rec")
    args.output.mkdir(parents=True, exist_ok=True)
    args.boxes.mkdir(parents=True, exist_ok=True)
    images = sorted(args.images.glob("*.jpg"), key=lambda p: (len(p.stem), p.stem))
    if not images:
        raise SystemExit("No JPG images found")
    for image in images:
        target = args.output / f"{image.stem}.txt"
        box_target = args.boxes / f"{image.stem}.json"
        if target.exists() and box_target.exists():
            print(f"Skipping {image.name}: outputs exist", flush=True)
            continue
        print(f"Running {image.name}...", flush=True)
        results = list(ocr.predict(str(image)))
        if len(results) != 1:
            raise RuntimeError(f"Expected one result for {image.name}, got {len(results)}")
        record = results[0].json["res"]
        texts = record["rec_texts"]
        boxes = record["rec_boxes"]
        if len(texts) != len(boxes):
            raise RuntimeError(f"Text and box counts differ for {image.name}")
        lines = sorted(zip(boxes, texts), key=lambda pair: ((pair[0][1] + pair[0][3]) / 2,
                                                            (pair[0][0] + pair[0][2]) / 2))
        box_target.write_text(json.dumps([{"box": list(map(int, box)), "text": text}
                                          for box, text in lines], ensure_ascii=False, indent=2),
                              encoding="utf-8")
        target.write_text("\n".join(text for _, text in lines), encoding="utf-8")
        print(f"Saved {target} ({len(lines)} lines)", flush=True)


if __name__ == "__main__":
    main()
