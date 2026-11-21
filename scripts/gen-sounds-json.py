#!/usr/bin/env python3
"""Generate the 1.7.10 sounds.json from the bundled maid voice packs.

1.7.10 resolves every played sound through sounds.json, so each voice pack
gets its own name prefix -- maid.<pack>.<category>.<event> -- and every entry
lists all .ogg variants of that event. Switching packs at runtime is then just
a matter of choosing a different sound name; no resource reload is required.

Run from anywhere after adding or removing files under
src/main/resources/assets/touhou_little_maid/sounds/maid/<pack>/<category>/.
The generated file is committed; `gradlew build` does not regenerate it.
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "touhou_little_maid"
SOUND_ROOT = ASSETS / "sounds" / "maid"
OUTPUT = ASSETS / "sounds.json"

PACKS = ("littlemaid_peco", "touhou_little_maid")

# Mirrors upstream InitSounds: CustomSoundLoader maps directories to events.
CATEGORIES = {
    "mode": (
        "idle",
        "attack",
        "range_attack",
        "danmaku_attack",
        "farm",
        "feed",
        "shears",
        "milk",
        "torch",
        "feed_animal",
        "extinguishing",
        "snow",
        "break",
        "furnace",
        "brewing",
    ),
    "ai": (
        "find_target",
        "hurt",
        "hurt_fire",
        "hurt_player",
        "tamed",
        "item_get",
        "death",
        "game_win",
        "game_lost",
    ),
    "environment": ("cold", "hot", "rain", "snow", "morning", "night"),
    "other": ("credit",),
}

# Upstream CustomSoundLoader.reuseSounds: a pack without a dedicated voice for
# an event reuses another event's variants, appended to its own.
FALLBACKS = (
    ("mode", "range_attack", "mode", "attack"),
    ("mode", "danmaku_attack", "mode", "attack"),
    ("mode", "farm", "mode", "idle"),
    ("mode", "feed", "mode", "idle"),
    ("mode", "shears", "mode", "idle"),
    ("mode", "milk", "mode", "idle"),
    ("mode", "torch", "mode", "idle"),
    ("mode", "feed_animal", "mode", "idle"),
    ("mode", "extinguishing", "mode", "idle"),
    ("mode", "snow", "mode", "idle"),
    ("mode", "break", "mode", "idle"),
    ("mode", "furnace", "mode", "idle"),
    ("mode", "brewing", "mode", "idle"),
    ("ai", "hurt_fire", "ai", "hurt"),
)

# 1.7.10 warns on every play of an unregistered sound name, so events that a
# pack simply does not have (upstream would silently play nothing) fall back
# only when they are empty. A pack with its own voices keeps them untouched.
EMPTY_FALLBACKS = (
    ("environment", "cold", "mode", "idle"),
    ("environment", "hot", "mode", "idle"),
    ("environment", "rain", "mode", "idle"),
    ("environment", "snow", "mode", "idle"),
    ("environment", "morning", "mode", "idle"),
    ("environment", "night", "mode", "idle"),
    ("ai", "hurt_player", "ai", "hurt"),
)

# 1.7.10 decodes non-streaming sounds fully into memory. Only longer voices are
# streamed; short ones are cached by the sound engine after first playback.
STREAM_THRESHOLD = 64 * 1024

# The 1.7.10 sound category for all maid voices.
CATEGORY_NAME = "neutral"


def match_event(stem: str, events: tuple[str, ...]) -> str | None:
    """Return the event whose name prefixes the file stem, digits allowed after."""
    for event in sorted(events, key=len, reverse=True):
        rest = stem[len(event):] if stem.startswith(event) else None
        if rest is not None and (rest == "" or rest.isdigit()):
            return event
    return None


def collect_pack(pack: str) -> dict[tuple[str, str], list[Path]]:
    result: dict[tuple[str, str], list[Path]] = {}
    for category, events in CATEGORIES.items():
        folder = SOUND_ROOT / pack / category
        if not folder.is_dir():
            continue
        for ogg in sorted(folder.glob("*.ogg")):
            event = match_event(ogg.stem, events)
            if event is None:
                raise SystemExit(f"Unmatched voice file: {ogg.relative_to(ROOT)}")
            result.setdefault((category, event), []).append(ogg)
    return result


def apply_fallbacks(result: dict[tuple[str, str], list[Path]]) -> None:
    for category, event, from_category, from_event in FALLBACKS:
        source = result.get((from_category, from_event), [])
        target = result.setdefault((category, event), [])
        for ogg in source:
            if ogg not in target:
                target.append(ogg)
    for category, event, from_category, from_event in EMPTY_FALLBACKS:
        if result.get((category, event)):
            continue
        source = result.get((from_category, from_event), [])
        if source:
            result[(category, event)] = list(source)


def sound_entry(pack: str, files: list[Path]) -> dict:
    sounds = []
    pack_root = SOUND_ROOT / pack
    for ogg in files:
        # Fallback voices come from another category; use the real file path.
        relative = ogg.relative_to(pack_root).with_suffix("")
        name = f"touhou_little_maid:maid/{pack}/{relative.as_posix()}"
        if ogg.stat().st_size > STREAM_THRESHOLD:
            sounds.append({"name": name, "stream": True})
        else:
            sounds.append(name)
    return {"category": CATEGORY_NAME, "sounds": sounds}


def main() -> None:
    loudness: dict[str, dict] = {}
    for pack in PACKS:
        result = collect_pack(pack)
        apply_fallbacks(result)
        for category, events in CATEGORIES.items():
            for event in events:
                files = result.get((category, event))
                if not files:
                    continue
                key = f"maid.{pack}.{category}.{event}"
                loudness[key] = sound_entry(pack, files)

    OUTPUT.write_text(
        json.dumps(loudness, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
        newline="\n",
    )
    print(f"Wrote {OUTPUT.relative_to(ROOT)}: {len(loudness)} sound events")


if __name__ == "__main__":
    main()
