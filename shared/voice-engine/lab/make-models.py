#!/usr/bin/env python3
"""Writes the voice engine's model list, adapter/android/src/main/assets/lab/models.json, or the file given.

Every model is one GGUF file for transcribe.cpp, published by transcribe.cpp's authors under huggingface.co/handy-computer,
pinned to the revision below, with its size and SHA-256 from Hugging Face. The languages and the published word error
rates (LibriSpeech test-clean, FLEURS English, percent, Q8_0) are copied from transcribe.cpp's model catalog. Bumping a
revision is a deliberate change: edit REVISIONS, run this, and check the diff. A model given no parameter count or word
error rates (None) leaves those keys out.

  python3 make-models.py [out.json]
"""
import json
import os
import sys
import urllib.request

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "../adapter/android/src/main/assets/lab/models.json")

REVISIONS = {
    "handy-computer/parakeet-tdt-0.6b-v2-gguf": "58239cf6d0ecb0af921e7936c1e5e0a8dba91dbb",
    "handy-computer/parakeet-tdt_ctc-110m-gguf": "1c3f0d5378fdd358905cc410a93ed9e64f52d170",
    "handy-computer/whisper-base-gguf": "42fcd2077de47c36d779309e0e91b76ec620f56d",
    "handy-computer/whisper-small-gguf": "4afdc7942ecf1997f359deae48a63506b062eac4",
    "handy-computer/parakeet-ultra-gguf": "a1539be1b849ea7463b88343e5277b373d0c4ea9",
    "handy-computer/whisper-large-v3-turbo-gguf": "18ada752005f5fddef499256f9a458d0b37a203a",
}

# Whisper's 99 languages, as transcribe.cpp's catalog lists them.
WHISPER_LANGUAGES = (
    "af am ar as az ba be bg bn bo br bs ca cs cy da de el en es et eu fa fi fo fr gl gu haw ha he hi hr ht hu hy id is "
    "it ja jw ka kk km kn ko la lb ln lo lt lv mg mi mk ml mn mr ms mt my ne nl nn no oc pa pl ps pt ro ru sa sd si sk "
    "sl sn so sq sr su sv sw ta te tg th tk tl tr tt uk ur uz vi yi yo zh"
).split()

# Parakeet Ultra's 25 European languages.
PARAKEET_ULTRA_LANGUAGES = "bg hr cs da nl en et fi fr de el hu it lv lt mt pl pt ro ru sk sl es sv uk".split()


def gguf(repo, name):
    rev = REVISIONS[repo]
    tree = {f["path"]: f for f in json.load(urllib.request.urlopen(f"https://huggingface.co/api/models/{repo}/tree/{rev}"))}
    f = tree[name]
    return [{"name": name, "url": f"https://huggingface.co/{repo}/resolve/{rev}/{name}", "bytes": f["size"],
             "sha256": f["lfs"]["oid"]}]


def model(id, title, repo, name, family, params, license, languages, note, librispeech=None, fleurs=None):
    entry = {"id": id, "title": title, "engine": "transcribe.cpp", "kind": name.rsplit("-", 1)[1].split(".")[0],
             "family": family, "params": params, "license": license, "source": "huggingface.co/" + repo,
             "revision": REVISIONS[repo], "languages": languages, "wifiFirst": True, "note": note,
             "librispeechWer": librispeech, "fleursWer": fleurs, "files": gguf(repo, name)}
    return {k: v for k, v in entry.items() if v is not None}


models = [
    model("parakeet-110m-q8", "Parakeet 110M · Q8", "handy-computer/parakeet-tdt_ctc-110m-gguf",
          "parakeet-tdt_ctc-110m-Q8_0.gguf", "parakeet", 114113670, "CC-BY-4.0", ["en"],
          "The default. NVIDIA's Parakeet TDT-CTC 110M, Hex's faster English model, on transcribe.cpp.", 2.43, 6.11),
    model("parakeet-v2-q8", "Parakeet V2 · Q8", "handy-computer/parakeet-tdt-0.6b-v2-gguf", "parakeet-tdt-0.6b-v2-Q8_0.gguf",
          "parakeet", 617869958, "CC-BY-4.0", ["en"],
          "More accurate and larger: NVIDIA's Parakeet TDT 0.6B V2, the model the iPhone runs. About four times "
          "slower on a phone's CPU.", 1.69, 4.11),
    model("whisper-base-q8", "Whisper Base · Q8", "handy-computer/whisper-base-gguf", "whisper-base-Q8_0.gguf",
          "whisper", 72610400, "Apache-2.0", WHISPER_LANGUAGES,
          "OpenAI's Whisper Base for other languages. Small and quick, weak outside the big languages.", 5.12, 9.88),
    model("whisper-small-q8", "Whisper Small · Q8", "handy-computer/whisper-small-gguf", "whisper-small-Q8_0.gguf",
          "whisper", 241751392, "Apache-2.0", WHISPER_LANGUAGES,
          "OpenAI's Whisper Small for other languages: better than Base, about three times the size.", 3.33, 6.51),
    model("parakeet-ultra-q8", "Parakeet Ultra · Q8", "handy-computer/parakeet-ultra-gguf", "parakeet-ultra-Q8_0.gguf",
          "parakeet", None, "CC-BY-4.0", PARAKEET_ULTRA_LANGUAGES, "Parakeet for 25 European languages."),
    model("whisper-large-v3-turbo-q8", "Whisper Large v3 Turbo · Q8", "handy-computer/whisper-large-v3-turbo-gguf",
          "whisper-large-v3-turbo-Q8_0.gguf", "whisper", None, "MIT", WHISPER_LANGUAGES,
          "OpenAI's Whisper Large v3 Turbo: accurate in many languages, slow on a phone."),
    {"id": "android-on-device", "title": "Android on-device speech", "engine": "android", "kind": "system", "params": 0,
     "license": "Part of the phone", "source": "android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer",
     "note": "The phone's own recognizer. Works while you talk, so only the end is left when you let go.", "files": []},
]
json.dump({"models": models}, open(OUT, "w"), indent=2)
for m in models:
    print(m["id"], sum(f["bytes"] for f in m["files"]) // 1_000_000, "MB")
