"""Score literal OCR transcripts against checked references (Python 3.10+)."""

import argparse
import csv
import json
import re
from pathlib import Path


def distance(left, right):
    previous = list(range(len(right) + 1))
    for row, item in enumerate(left, 1):
        current = [row]
        for column, other in enumerate(right, 1):
            current.append(min(current[-1] + 1, previous[column] + 1,
                               previous[column - 1] + (item != other)))
        previous = current
    return previous[-1]


def normalized(text):
    return re.sub(r"\s+", " ", text.casefold()).strip()


def read_under(root, relative):
    path = (root / relative).resolve()
    if not path.is_relative_to(root.resolve()):
        raise ValueError(f"Path escapes benchmark folder: {relative}")
    return path.read_text(encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", type=Path, default=Path(__file__).parent / "data")
    parser.add_argument("--references", type=Path, help="Reference directory (defaults to data/references)")
    parser.add_argument("--output", type=Path, help="Optional CSV report path")
    parser.add_argument("--allow-partial", action="store_true", help="Score available pages only")
    args = parser.parse_args()
    root = args.data.resolve()
    references = (args.references or root / "references").resolve()
    manifest = json.loads((root / "manifest.json").read_text(encoding="utf-8"))
    pages = manifest["pages"]
    models = manifest["models"]
    if not pages or not models:
        raise ValueError("Manifest needs at least one page and one model")
    missing = [f"outputs/{model}/{page}.txt" for model in models for page in pages
               if not (root / "outputs" / model / f"{page}.txt").is_file()]
    if missing and not args.allow_partial:
        raise SystemExit(f"No score yet: {len(missing)} model output file(s) missing. "
                         f"First missing: {missing[0]}. Run the model before scoring; "
                         "check that the manifest model name matches its output folder.")
    rows = []
    for model in models:
        char_errors = word_errors = char_total = word_total = 0
        scored_pages = 0
        for page in pages:
            if not (root / "outputs" / model / f"{page}.txt").is_file():
                continue
            reference = normalized(read_under(references, f"{page}.txt"))
            prediction = normalized(read_under(root, f"outputs/{model}/{page}.txt"))
            if not reference:
                raise ValueError(f"Empty reference: {page}")
            ref_words, pred_words = reference.split(), prediction.split()
            chars = distance(reference, prediction)
            words = distance(ref_words, pred_words)
            char_errors += chars
            word_errors += words
            char_total += len(reference)
            word_total += len(ref_words)
            scored_pages += 1
            rows.append({"model": model, "page": page, "cer": round(chars / len(reference), 4),
                         "wer": round(words / len(ref_words), 4)})
        if scored_pages:
            rows.append({"model": model, "page": f"ALL ({scored_pages}/{len(pages)})",
                         "cer": round(char_errors / char_total, 4),
                         "wer": round(word_errors / word_total, 4)})
    if not rows:
        raise SystemExit("No model outputs available to score")
    for row in rows:
        print(f"{row['model']:<20} {row['page']:<20} CER {row['cer']:.1%}  WER {row['wer']:.1%}")
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        with args.output.open("w", newline="", encoding="utf-8") as file:
            writer = csv.DictWriter(file, fieldnames=["model", "page", "cer", "wer"])
            writer.writeheader()
            writer.writerows(rows)


if __name__ == "__main__":
    main()
