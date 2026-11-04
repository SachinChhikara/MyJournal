"""Save literal OCR outputs from a local Ollama vision model (Python 3.10+)."""

import argparse
import base64
import json
import socket
import urllib.request
import urllib.error
from pathlib import Path

PROMPT = ("Transcribe all handwriting in this photo literally, in reading order. "
          "Preserve spelling, punctuation, and line breaks. Write [illegible] for "
          "unreadable words. Return only the transcription. Do not infer missing text.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--images", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--model", default="llama3.2-vision")
    parser.add_argument("--url", default="http://127.0.0.1:11434")
    parser.add_argument("--timeout", type=int, default=600, help="Seconds allowed per page")
    parser.add_argument("--exclude", nargs="*", default=[], help="Page stems to skip, e.g. page9")
    parser.add_argument("--force", action="store_true", help="Replace existing raw outputs")
    args = parser.parse_args()
    if args.timeout <= 0:
        parser.error("--timeout must be positive")
    images = sorted(args.images.glob("*.jpg"), key=lambda p: (len(p.stem), p.stem))
    if not images:
        raise SystemExit("No JPG images found")
    args.output.mkdir(parents=True, exist_ok=True)
    failed = []
    for image in images:
        if image.stem in args.exclude:
            continue
        target = args.output / f"{image.stem}.txt"
        if target.exists() and not args.force:
            print(f"Skipping {image.name}: output exists")
            continue
        payload = {"model": args.model, "stream": False,
                   "messages": [{"role": "user", "content": PROMPT,
                                 "images": [base64.b64encode(image.read_bytes()).decode("ascii")]}],
                   "options": {"temperature": 0}}
        request = urllib.request.Request(args.url.rstrip("/") + "/api/chat",
                                         data=json.dumps(payload).encode("utf-8"),
                                         headers={"Content-Type": "application/json"})
        print(f"Running {image.name}...", flush=True)
        try:
            with urllib.request.urlopen(request, timeout=args.timeout) as response:
                result = json.load(response)
        except urllib.error.HTTPError as error:
            failed.append(image.stem)
            print(f"Failed {image.name}: Ollama HTTP {error.code}: {error.read().decode('utf-8', errors='replace')}", flush=True)
            continue
        except (TimeoutError, socket.timeout, urllib.error.URLError) as error:
            failed.append(image.stem)
            print(f"Failed {image.name}: {error}", flush=True)
            continue
        target.write_text(result["message"]["content"], encoding="utf-8")
        print(f"Saved {target}", flush=True)
    if failed:
        raise SystemExit("Incomplete run; rerun to resume. Failed pages: " + ", ".join(failed))


if __name__ == "__main__":
    main()
