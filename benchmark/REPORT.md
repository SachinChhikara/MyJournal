# Handwriting transcription benchmark

**Run date:** 2026-10-30  
**Data:** 15 photographed pages (`Samples/page1.jpg`–`page15.jpg`) and 15 user-supplied checked transcriptions (`correct_transcription/`).  
**Score file:** `data/results.csv` (raw per-page scores and weighted totals).  
**Lower is better.** CER is character error rate; WER is word error rate.

## Results

- **Qwen 2.5 VL 7B via local Ollama:** 4.7% CER, 8.4% WER on 15/15 pages. Its highest CER pages were page 3 (15.8%), page 12 (14.9%), and page 15 (8.4%).
- **PaddleOCR 3.3.0, PP-OCRv5 mobile detection and recognition:** 39.5% CER, 83.1% WER on 15/15 pages. Its per-page CER ranged from 26.7% to 56.6%.
- **Microsoft TrOCR small handwritten with PaddleOCR line boxes:** 130.5% CER, 184.2% WER on 15/15 pages. The output often contained unrelated or repeated text; insertions can make error rates exceed 100%.
- **Microsoft TrOCR base handwritten pilot:** page 1 only, 40.8% CER and 75.6% WER. This one-page result is not comparable to the complete totals above.

Qwen was the clear winner on these pages. It should still be treated as a draft: the worst pages have substantial errors, and a language model can produce plausible text that is absent from the photo. Neither tested PaddleOCR mobile nor TrOCR small is a good replacement for this handwriting as configured.

## Offline phone pilot (2026-10-30)

The target device is a Samsung Galaxy S24 FE (SM-S721W, 8 GB advertised RAM). A native `llama.cpp` Android build ran the published `ggml-org/Qwen2.5-VL-3B-Instruct-GGUF` Q4_K_M model (1,929,901,056 bytes) with its Q8_0 vision projector (844,757,728 bytes). Both Wi-Fi and mobile data were disabled during inference and restored afterward. The image and weights were already stored on the phone; inference made no network request.

On `page1.jpg` (1153 × 2048 pixels), a 1024-token image minimum and maximum, 4096-token context, four CPU threads, temperature 0, and a 512-token output cap produced **3.1% CER and 7.4% WER** in **270 seconds** (about 4.5 minutes). The same page scored 2.0% CER and 6.7% WER with the computer-hosted Qwen 2.5 VL 7B. The raw phone output and log are in `data/onphone/`.

This is a one-page feasibility result, not a 15-page accuracy score. The phone completed inference without a memory failure, but 4.5 minutes per page is too slow for the intended capture-and-correct flow. The unbounded image-token configuration was stopped after about five minutes in image encoding. The Android build omitted KleidiAI CPU optimizations because its dependency download stalled; an optimized build or a smaller model may materially change latency. Test those before choosing the app's transcription model.

### InternVL3 1B follow-up (2026-11-02)

The same phone and native runner tested `ggml-org/InternVL3-1B-Instruct-GGUF` with its Q8_0 image component on the same `page1.jpg`. The test used the same transcription prompt, four CPU threads, 4096-token context, temperature 0, and 512-token output cap. Wi-Fi and mobile data were disabled during inference and restored afterward. InternVL3 completed in **155 seconds** (2 minutes 35 seconds), with **35.9% CER and 50.4% WER**. Its raw output and log are in `data/onphone/internvl3-page1-run.*`.

InternVL3 was faster than the Qwen 2.5 VL 3B phone pilot (155 versus 270 seconds), but its page-one accuracy was much worse (35.9% versus 3.1% CER). It omitted and changed substantial text. These one-page results are sufficient to reject this configuration as the app's recognizer; they are not full-set scores. The image-token setting differs between the two runs because the 1024-token bounds used for Qwen were model-specific. A 15-page InternVL3 run is not warranted unless its configuration or checkpoint changes materially.

## Method

- The scorer lowercases and collapses whitespace, while retaining punctuation. It uses Levenshtein distance over characters for CER and whitespace-separated words for WER. Totals are weighted by reference character and word counts, not averages of page percentages.
- Qwen used `qwen2.5vl:7b` through a local Ollama server, temperature 0, with a literal-transcription prompt. The raw outputs are in `data/outputs/qwen2.5vl/`.
- PaddleOCR used pretrained `PP-OCRv5_mobile_det` and `PP-OCRv5_mobile_rec`, with document orientation, unwarping, and text-line orientation disabled. It detected and recognized text on each original page. Raw text and detected boxes are in `data/outputs/paddleocr-v5-mobile/` and `data/paddle-boxes-v5-mobile/`.
- TrOCR used pretrained `microsoft/trocr-small-handwritten` on crops from PaddleOCR's detected boxes, in reading order. It used greedy decoding with a 64-token per-line cap. The raw text is in `data/outputs/trocr-small-handwritten/`. This is a combined Paddle detection + TrOCR recognition test; TrOCR did not detect lines itself.
- No model was fine-tuned on these pages. The sample pages and references were not uploaded for inference; model weights were downloaded and inference ran locally.

## Limits and next step

The supplied reference text was used as ground truth; it was not independently audited in this run. Model checkpoints and runtime versions can affect results. TrOCR's result especially depends on the quality of the line crops; a better line segmentation method or fine-tuning could change its score. The app's current ML Kit output was not collected on these same pages, so this report does not quantify improvement over the app's present OCR.

The app must transcribe entirely on the phone while offline. The next test should reduce latency with an optimized native build or a different small vision model, then score all 15 pages on the device only if an initial page has acceptable speed and accuracy. Capture ML Kit outputs on the same pages for an app baseline. Fine-tuning TrOCR would require line-level image/transcription pairs, not just the page-level references used here.

## Reproduce

From the repository root, with the isolated environments already installed:

```powershell
python benchmark/run_ollama.py --images benchmark/Samples --output benchmark/data/outputs/qwen2.5vl --model qwen2.5vl:7b --timeout 1200
benchmark/.venv-paddle/Scripts/python.exe benchmark/run_paddleocr.py --images benchmark/Samples --output benchmark/data/outputs/paddleocr-v5-mobile --boxes benchmark/data/paddle-boxes-v5-mobile
benchmark/.venv-trocr/Scripts/python.exe benchmark/run_trocr.py --images benchmark/Samples --boxes benchmark/data/paddle-boxes-v5-mobile --output benchmark/data/outputs/trocr-small-handwritten --checkpoint microsoft/trocr-small-handwritten --batch-size 8 --threads 4 --max-new-tokens 64
python benchmark/score.py --references benchmark/correct_transcription --output benchmark/data/results.csv
```

The runners skip existing outputs. To test a changed model or preprocessing setting, use a new output folder and a distinct model name in `data/manifest.json`.
