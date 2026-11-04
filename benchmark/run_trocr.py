"""Recognize PaddleOCR-detected line crops with TrOCR locally (Python 3.12)."""

import argparse
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--images", type=Path, required=True)
    parser.add_argument("--boxes", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--checkpoint", default="microsoft/trocr-base-handwritten")
    parser.add_argument("--batch-size", type=int, default=4)
    parser.add_argument("--threads", type=int, default=4, help="PyTorch CPU threads")
    parser.add_argument("--max-new-tokens", type=int, default=64)
    args = parser.parse_args()

    import torch
    from PIL import Image
    from transformers import TrOCRProcessor, VisionEncoderDecoderModel

    if args.batch_size < 1:
        parser.error("--batch-size must be positive")
    if args.threads < 1:
        parser.error("--threads must be positive")
    if args.max_new_tokens < 1:
        parser.error("--max-new-tokens must be positive")
    torch.set_num_threads(args.threads)
    processor = TrOCRProcessor.from_pretrained(args.checkpoint)
    model = VisionEncoderDecoderModel.from_pretrained(args.checkpoint).eval()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    model.to(device)
    args.output.mkdir(parents=True, exist_ok=True)
    images = sorted(args.images.glob("*.jpg"), key=lambda p: (len(p.stem), p.stem))
    if not images:
        raise SystemExit("No JPG images found")
    for image_path in images:
        target = args.output / f"{image_path.stem}.txt"
        if target.exists():
            print(f"Skipping {image_path.name}: output exists", flush=True)
            continue
        box_path = args.boxes / f"{image_path.stem}.json"
        lines = json.loads(box_path.read_text(encoding="utf-8"))
        print(f"Running {image_path.name}: {len(lines)} line crops on {device}...", flush=True)
        with Image.open(image_path) as source:
            source = source.convert("RGB")
            crops = []
            for line in lines:
                x1, y1, x2, y2 = line["box"]
                pad_x = max(4, round((x2 - x1) * .02))
                pad_y = max(4, round((y2 - y1) * .15))
                crops.append(source.crop((max(0, x1 - pad_x), max(0, y1 - pad_y),
                                          min(source.width, x2 + pad_x),
                                          min(source.height, y2 + pad_y))))
        texts = []
        for start in range(0, len(crops), args.batch_size):
            batch = crops[start:start + args.batch_size]
            pixels = processor(images=batch, return_tensors="pt").pixel_values.to(device)
            with torch.inference_mode():
                generated = model.generate(pixels, max_new_tokens=args.max_new_tokens, num_beams=1)
            texts.extend(processor.batch_decode(generated, skip_special_tokens=True))
            print(f"  {min(start + len(batch), len(crops))}/{len(crops)} lines", flush=True)
        target.write_text("\n".join(texts), encoding="utf-8")
        print(f"Saved {target}", flush=True)


if __name__ == "__main__":
    main()
