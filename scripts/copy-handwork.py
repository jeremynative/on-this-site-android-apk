"""Copies the website's models of things made by hand into AR's Place drawer (ArHandwork).

    python scripts/copy-handwork.py <checkout of on-this-site-web>

Takes each shape and picture (assets/quest/pieces/hand-*.bin, .webp), its drawer picture (assets/models/hand-*.webp) and its
words (the "handwork" piece of pieces.json) into app/src/main/assets/ar/handwork. The website builds them
(scripts/quest/build-handwork.py); nothing is changed here, so the app and the website say the same.
"""
import json
import shutil
import sys
from pathlib import Path

web = Path(sys.argv[1])
out = Path(__file__).resolve().parent.parent / "app/src/main/assets/ar/handwork"
out.mkdir(parents=True, exist_ok=True)
pieces = web / "assets/quest/pieces"
piece = next(one for one in json.loads((pieces / "pieces.json").read_text(encoding="utf-8"))["pieces"] if one["id"] == "handwork")


def size(measure):
    """The size as a sentence of the card: "Size: about 29 cm (11 in) long, our estimate." or "Shown at real size."."""
    if measure.lower().endswith("real size"):
        return f"Shown at {measure[0].lower()}{measure[1:]}."
    return f"Size: {measure[0].lower()}{measure[1:]}."


words = {}
for choice in piece["choices"]:
    key, card = choice["model"].removeprefix("hand-"), choice["cards"][0]
    shutil.copyfile(pieces / f"{choice['model']}.bin", out / f"{key}.bin")
    shutil.copyfile(pieces / f"{choice['model']}.webp", out / f"{key}.webp")
    shutil.copyfile(web / f"assets/models/{choice['model']}.webp", out / f"{key}-tile.webp")
    words[key] = {"kicker": card["kicker"], "title": card["title"], "size": size(choice["measure"]), "text": card["text"], "more": card["more"], "credit": card["credit"]}
(out / "words.json").write_text(json.dumps(words, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
print(len(words), "things,", sum(file.stat().st_size for file in out.iterdir()) // 1024, "KB")
