"""Regenerate the Android registry from the owner-supplied calibration snapshot."""

import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
MODEL = hashlib.sha256((ASSETS / "maia3_5m.onnx").read_bytes()).hexdigest()


def row(bot):
    params = bot["parameters"]
    if bot["engine"] == "maia3":
        level, budget = params["selfElo"], params["temperature"]
        valid = bot["modelSha256"] == MODEL and params == {
            "selfElo": level, "opponentElo": level, "temperature": budget,
            "topP": 1, "historyLength": 8, "historyPadding": "repeat-earliest",
            "sampling": "legal-softmax-temperature-then-nucleus-v1",
        }
    elif bot["engine"] == "stockfish" and bot["version"] == "19":
        level, budget = params["skillLevel"], params["nodes"]
        valid = params == {
            "skillLevel": level, "nodes": budget, "threads": 1, "hashMB": 16,
            "uciLimitStrength": False, "ponder": False, "newGamePerGame": True,
        }
    else:
        raise ValueError(bot["engine"])
    if not valid or any(c in bot["name"] + bot["id"] for c in "|\r\n"):
        raise ValueError(bot["id"])
    fields = bot["id"], bot["name"], level, budget, bot["estimatedRating"], bot["targetRating"] or 0
    return "|".join(map(str, fields))


if __name__ == "__main__":
    source = json.loads((ROOT / "docs/all-bots.json").read_text(encoding="utf8"))
    bots = source["bots"]
    if len({bot["id"] for bot in bots}) != len(bots) or len(bots) != source["poolSize"]:
        raise ValueError("Duplicate or missing bots")
    data = "".join(row(bot) + "\n" for bot in bots)
    (ASSETS / "calibration.txt").write_bytes(data.encode("utf8"))
