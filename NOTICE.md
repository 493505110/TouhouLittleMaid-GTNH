# NOTICE

## Upstream project

Touhou Little Maid
- Repository: https://github.com/TartaricAcid/TouhouLittleMaid
- Reference branch: `1.20`
- Reference commit: `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`
- Reference version: `1.5.3-forge+mc1.20.1`
- Original Touhou Little Maid code: MIT, copyright (c) 2019–2025 tartaric_acid.
  Third-party components retain the licenses listed below.
- Asset license: CC BY-NC-SA 4.0
- Asset authors: Succinum, Pajinyi, ZeniCrow, Tian_mi, Paulzzh, YurisCat
- Original inspiration: Little Maid Mob (MMM and Verclene), Touhou Project (ZUN / Team Shanghai Alice)

## This port

This repository is an independent, unofficial 1.7.10 / GTNH port. It is not
endorsed by, affiliated with, or maintained by the upstream authors or the
GTNH team. Bugs introduced by the port are the port's own.

Files copied or adapted from upstream remain under their original licenses.
The bundled Rhino JavaScript engine is distributed under the Mozilla Public License 2.0.
Its corresponding source is published at
https://repo.maven.apache.org/maven2/org/mozilla/rhino/1.9.2/rhino-1.9.2-sources.jar.
Upstream art and audio keep the CC BY-NC-SA 4.0 terms, attribution and
share-alike requirements. Upstream asset copyright (c) 2019–2025 tartaric_acid.
The port's asset adaptations include 1.7.10 resource paths, sound event
metadata, lang files and GTNHLib blockstate/model references. The zero-duration
upstream `sounds/maid/empty.ogg` placeholder is replaced with generated 0.1-second
mono Vorbis silence at 22050 Hz for the 1.7.10 decoder; it retains CC BY-NC-SA 4.0.

If the automated upstream fetch script (`scripts/fetch-upstream.ps1`) is used,
the fetched sources land in `ref/`, which is gitignored and is only used as a
read-only development reference.

## Bundled assets

- `assets/touhou_little_maid/textures/gui/broom_warning.png` (16×16 warning icon cropped from the pinned upstream `textures/gui/download_background.png`, UV 48,16; CC BY-NC-SA 4.0, copyright (c) 2019–2025 tartaric_acid and the upstream asset authors credited above.)
- `assets/touhou_little_maid/textures/gui/skin_detail.png` (model / chair detail interface atlas,
  copied unchanged from the pinned upstream `src/main/resources/assets/touhou_little_maid/textures/gui/skin_detail.png`;
  CC BY-NC-SA 4.0, copyright (c) 2019–2025 tartaric_acid and the upstream asset authors credited above.)
- `assets/touhou_little_maid/textures/gui/skin_detail.png` (model / chair detail interface atlas,
  copied unchanged from the pinned upstream `src/main/resources/assets/touhou_little_maid/textures/gui/skin_detail.png`;
  CC BY-NC-SA 4.0, copyright (c) 2019–2025 tartaric_acid and the upstream asset authors credited above.)
- `assets/touhou_little_maid/models/bedrock/entity/cake_box.json` and
  `assets/touhou_little_maid/textures/bedrock/entity/cake_box/cake_box_{0..7}.png`
  (summoning cake-box geometry and eight original 256×256 textures, copied unchanged from the
  pinned upstream `src/main/resources/` paths; CC BY-NC-SA 4.0, copyright (c) 2019–2025
  tartaric_acid and the upstream asset authors credited above. Animation is implemented in port code.)
- `assets/touhou_little_maid/textures/painting/wine_fox.png` (unchanged 64×96 wine fox artwork, 32×48 logical painting pixels, from the pinned upstream
  `src/main/resources/assets/touhou_little_maid/textures/painting/`; CC BY-NC-SA 4.0, copyright (c) 2019–2025 tartaric_acid
  and the upstream asset authors credited above. The 1.7.10 atlas is composed at runtime using the active resource pack.)
- `assets/touhou_little_maid/models/block/scarecrow_{lower,upper}.json` and
  `assets/touhou_little_maid/textures/blocks/scarecrow_{lower,upper}.png` (upstream granite Inari fox geometry and
  textures copied from `src/main/resources/assets/touhou_little_maid/{models/block,textures/block}/`; CC BY-NC-SA 4.0,
  copyright (c) 2019–2025 tartaric_acid and the upstream asset authors credited above. The 1.7.10 renderer adapts the
  per-face UVs and metadata-based facing.)
- `assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/` (upstream maid and chair model packs: 234 maid-model entries and 63 chair-model entries, with geometry, textures, animations, metadata, translations, icons and contributor credits. Sound files are omitted because the port bundles its voice assets separately. CC BY-NC-SA 4.0; pinned upstream commit above.)
- `assets/touhou_little_maid/textures/entity/danmaku.png` (unchanged upstream danmaku sprite atlas,
  [source](https://github.com/TartaricAcid/TouhouLittleMaid/blob/8a3ac5e/src/main/resources/assets/touhou_little_maid/textures/entity/danmaku.png),
  CC BY-NC-SA 4.0)
- The upstream `geckolib` model pack inside the bundled pack above retains its
  geometry, textures, animations and contributor credits. Its `lang/zh_cn.json`
  credits blue to 蓝玫瑰 and 白帆小喵,
  matured to 受不了老师, JK to 伊蕾娜家的咸鱼 and 浅陌菌, and hanfu to
  纸板 and 海螺.
- `assets/touhou_little_maid/animation/{maid,chair,tac,iss,im}.animation.json`
  (the built-in maid / chair / TAC / ISS / Immersive Melodies clips merged into
  every model pack, taken from upstream `assets/touhou_little_maid/animation/`)
- `assets/touhou_little_maid/textures/items/maid_spawn_egg.png`
- `assets/touhou_little_maid/textures/items/{spawn_box,spawn_lightning_bolt,reborn_maid}.png`
  and `spawn_box.png.mcmeta` / `reborn_maid.png.mcmeta` (three altar placeholder icons and their
  two-frame animation metadata, copied from the pinned upstream `textures/item/` resources and
  relocated to the 1.7.10 item atlas path; CC BY-NC-SA 4.0, copyright (c) 2019–2025 tartaric_acid
  and the upstream asset authors credited above.)
- `assets/touhou_little_maid/textures/items/hakurei_gohei.png`
- `assets/touhou_little_maid/textures/items/tacz_gun_icon.png` (upstream advancement icon)
- `assets/touhou_little_maid/models/item/{camera,extinguisher,hakurei_gohei,sanae_gohei,snack_cabinet}_in_hand.json`
  and `assets/touhou_little_maid/textures/items/{camera_3d,extinguisher_in_hand,hakurei_gohei_in_hand,sanae_gohei_in_hand}.png`
  (upstream held item models and textures, with texture references adapted to the 1.7.10 paths)
- `assets/touhou_little_maid/textures/gui/{gomoku,xiangqi,chess}.png` (upstream board preview art)
- `assets/touhou_little_maid/board_states/{gomoku,xiangqi,chess}.json`
  (upstream board datasets with their original credits)
- `assets/touhou_little_maid/sounds/{block,entity,item,ui}/**` and
  `assets/touhou_little_maid/sounds/maid/empty.ogg` (the 10 shared
  sound effects copied from upstream `assets/touhou_little_maid/sounds/`)
- `assets/touhou_little_maid/sounds/maid/littlemaid_peco/**` and
  `assets/touhou_little_maid/sounds/maid/touhou_little_maid/**` (the full
  `littlemaid_peco` and `touhou_little_maid` voice packs, 435 ogg files, taken
  from upstream `tlm_custom_pack/touhou_little_maid-1.0.0/assets/`)
- `assets/touhou_little_maid/sounds.json` (generated from the voice packs by
  `scripts/gen-sounds-json.py`; 1.7.10 string sound events)
- `assets/touhou_little_maid/sound_packs/**/maid_sound.json` (voice pack
  metadata for the pack-selection GUI)
- `assets/touhou_little_maid/textures/sound_icon.png` (unchanged built-in voice pack icon from upstream `assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/`, CC BY-NC-SA 4.0)
- `assets/touhou_little_maid/textures/gui/maid_gui_{main,side,button,task,backpack,config}.png`
- `assets/touhou_little_maid/textures/gui/maid_{crafting_table,furnace,tank,ender_chest}.png` and
  `assets/touhou_little_maid/textures/slot/tank_{input,output}_slot.png` (functional backpack interface atlases
  and fluid slot icons, copied unchanged from the pinned upstream resource paths; CC BY-NC-SA 4.0,
  copyright (c) 2019–2025 tartaric_acid and the upstream asset authors credited above)
- `assets/touhou_little_maid/textures/gui/{default_task_config,skin_select,skin_select_side,maid_custom_sound,wireless_io}.png`
- `assets/touhou_little_maid/textures/gui/model_switcher.png` (unchanged upstream model-switcher list and preview atlas,
  from the pinned upstream resource path; CC BY-NC-SA 4.0, tartaric_acid and upstream asset authors)
- `assets/touhou_little_maid/textures/gui/wireless_io_slot_config.png` (unchanged upstream slot configuration atlas,
  [source](https://github.com/TartaricAcid/TouhouLittleMaid/blob/8a3ac5e/src/main/resources/assets/touhou_little_maid/textures/gui/wireless_io_slot_config.png),
  CC BY-NC-SA 4.0, tartaric_acid)
- `assets/touhou_little_maid/textures/gui/bauble_button.png` (unchanged upstream accessory-entry artwork)
- `assets/touhou_little_maid/textures/gui/attack_task_config.png` (unchanged upstream attack list interface)
- `assets/touhou_little_maid/textures/gui/maid_tips_icon.png` (unchanged upstream interaction prompt icon,
  [source](https://github.com/TartaricAcid/TouhouLittleMaid/blob/8a3ac5e/src/main/resources/assets/touhou_little_maid/textures/gui/maid_tips_icon.png),
  CC BY-NC-SA 4.0, tartaric_acid)
- `assets/touhou_little_maid/textures/chat_bubble/maid_emoji/` and `assets/touhou_little_maid/chat_bubble/kaomoji.json`
  (upstream image emojis and kaomoji data under CC BY-NC-SA 4.0, pinned commit above.
  The kaomoji file moves from the upstream `data/` tree to the 1.7.10 classpath.)
- `assets/touhou_little_maid/{models,textures}/bedrock/entity/{reimu_yukkuri,marisa_yukkuri}.*`,
  `textures/entity/point_item.png`, and `textures/items/{point_item,life_point}.png` (upstream optional
  vanilla appearance assets under CC BY-NC-SA 4.0, pinned commit above. The two item textures
  move from upstream `textures/item/` to the 1.7.10 texture path.)
- `assets/touhou_little_maid/models/bedrock/entity/{new_maid_fairy,baby_maid_fairy}.json`
  and the corresponding directories under `textures/bedrock/entity/` (upstream adult and baby fairy
  geometry and textures under CC BY-NC-SA 4.0, pinned commit above.)
- `assets/touhou_little_maid/textures/gui/{empty_model_pack_icon,maid_model_pack_icon}.png`
  (upstream fallback and Gecko pack icons, the latter from `assets/geckolib/textures/maid_icon.png` in the built-in pack)
- `assets/touhou_little_maid/textures/chair_icon.png` (unchanged icon from the upstream bundled chair pack)
- `assets/touhou_little_maid/textures/gui/maid_gui_bauble.png` (unchanged upstream maid accessory inventory artwork)
- `assets/touhou_little_maid/textures/gui/maid_beacon.png` (unchanged Shrine Lamp artwork from upstream `src/main/resources/assets/`)
- `assets/touhou_little_maid/{blockstates/maid_beacon,models/block/maid_beacon_{down,up},models/item/maid_beacon_in_hand}.json`
  and `assets/touhou_little_maid/textures/{blocks,items}/maid_beacon.png`
  (Shrine Lamp models and textures from upstream `src/main/resources/assets/`,
  with blockstate and texture references adapted for GTNHLib and 1.7.10)
- `assets/touhou_little_maid/lang/*.lang` includes translations adapted from the pinned upstream project's
  `lang/*.json` under CC BY-NC-SA 4.0. The port maps supported keys to 1.7.10 names and keeps its separate
  English and Simplified Chinese adaptations.
- `assets/touhou_little_maid/textures/slot/empty_back_show_slot.png`
- `assets/touhou_little_maid/textures/entity/debug_floor.png` (unchanged upstream model preview grid)
- `assets/touhou_little_maid/models/bedrock/entity/player_maid{,_slim}.json`
  (unchanged upstream player maid geometries under CC BY-NC-SA 4.0,
  [source](https://github.com/TartaricAcid/TouhouLittleMaid/tree/8a3ac5e/src/main/resources/assets/touhou_little_maid/models/bedrock/entity))
- `assets/touhou_little_maid/{models,textures}/bedrock/entity/easter_egg_model.{json,png}`
  (unchanged upstream model browser placeholder under CC BY-NC-SA 4.0,
  [geometry](https://github.com/TartaricAcid/TouhouLittleMaid/blob/8a3ac5e/src/main/resources/assets/touhou_little_maid/models/bedrock/entity/easter_egg_model.json),
  [texture](https://github.com/TartaricAcid/TouhouLittleMaid/blob/8a3ac5e/src/main/resources/assets/touhou_little_maid/textures/bedrock/entity/easter_egg_model.png))
- `assets/touhou_little_maid/{models,textures}/bedrock/entity/maid_banner.{json,png}`
  (unchanged upstream maid banner geometry and pole texture under CC BY-NC-SA 4.0).
- `assets/touhou_little_maid/{models,textures}/bedrock/entity/backpack/`
  (seven unchanged upstream wearable models and textures under CC BY-NC-SA 4.0).
- Furniture, tombstone, broom, fairy, altar and chessboard art from upstream
  `src/main/resources/assets/touhou_little_maid/`, under `models/bedrock/`
  and `textures/` in the port. This also covers the upstream block, item,
  particle, status, task and other interface artwork copied or adapted there.
- The built-in cushion pack from upstream
  `tlm_custom_pack/touhou_little_maid-1.0.0/assets/touhou_little_maid/`,
  including `maid_chair.json`, its geometry and textures. The manifest
  credits Succinum and Pajinyi.

- The *Memorizable Gensokyo* book content, illustrations, Chinese and English
  localizations, and inventory icon are from Touhou Little Maid at the pinned
  commit above. The port adapts pages and prose to 1.7.10. They are distributed
  under CC BY-NC-SA 4.0.
  The restored `assets/touhou_little_maid/textures/book/{last_slot,slime}.png`
  illustrations are copied unchanged from that commit and retain the same
  attribution and share-alike terms.

The sources are in [TouhouLittleMaid at the pinned upstream commit](https://github.com/TartaricAcid/TouhouLittleMaid/tree/8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6).
Voice-pack metadata preserves individual authors. The default voice uses
[Amitaro's voice resources](https://www14.big.or.jp/~amiami/happy/) and the
[LittleMaid PEKO pack](https://booth.pm/ja/items/1903163) credits 秋野かえで (CV)
and Tamemaru.

## Third-party notices

This notice, the MIT and CC BY-NC-SA 4.0 texts, and the Patchouli license
accompany the binary and source jars under `META-INF/licenses/`.

### Patchouli
- Author: Vazkii and Patchouli contributors.
- Source: https://github.com/VazkiiMods/Patchouli/tree/1a3eb97229a4763ec9d205ef0f102e1239de9c5a
- License: CC BY-NC-SA 3.0 Unported, see `LICENSE-PATCHOULI`.
- The port adapts the book content loader, spread layout, text commands, templates,
  page components, persistent reading data, achievement locks and multiblock
  projection conventions in `touhoulittlemaid/patchouli/` to 1.7.10. It also includes the
  upstream book atlases and GUI sprites under `assets/touhou_little_maid/textures/gui/patchouli/`,
  and the open/flip sounds under `assets/touhou_little_maid/sounds/patchouli/`.
  The `patchouli.gui.lexicon.*` translations embedded in the English and Chinese
  lang files are adapted from the same pinned Patchouli commit and retain
  CC BY-NC-SA 3.0. The 1.7.10 reader follows its layouts, atlas coordinates,
  category and entry controls, bookmarks, writer and text overflow defaults.

### Other bundled components

- GTNH ExampleMod1.7.10 build scaffolding (MIT, copyright (c) 2021 Johann
  Bernhardt). The license is retained in `LICENSE-MIT`.
- GeckoLib 4 (MIT), vendored from upstream Touhou Little Maid 1.20 under
  `com.github.tartaricacid.touhoulittlemaid.geckolib4`; upstream's Molang
  runtime is vendored as well. Jackson (Apache-2.0) is shaded into the jar
  with its own `META-INF/LICENSE` and `META-INF/NOTICE`.
- Gomoku AI under `api/game/gomoku` includes anlingyi's
  [xechat-idea](https://github.com/anlingyi/xechat-idea) code under Apache-2.0.
- The [XQWLight](https://github.com/xqbase/xqwlight) Chinese chess engine
  under `api/game/xqwlight` and the [chess engine](https://github.com/xqbase/chess)
  under `api/game/chess` retain their GPL-2.0-or-later source headers.
  Corresponding source is included in the source jar and is available in
  this repository. The port also includes the two engines' opening books
  from upstream at `assets/touhou_little_maid/book/{cchess,wchess}/BOOK.DAT`.
  The GPL-2.0 and Apache-2.0 texts are included under `META-INF/licenses/`.
- Cloth Config v11, copyright (C) 2020–2021 shedaniel and contributors,
  is adapted from [the Forge v11 branch](https://github.com/shedaniel/cloth-config/tree/3f08c07ad8ac425b34b9ddda0173850e9f4f2b52)
  under `com.github.tartaricacid.touhoulittlemaid.clothconfig2`. The modified
  Cloth Config source, adapted translations and original GUI atlas at
  `assets/cloth-config2/textures/gui/cloth_config.png` remain LGPL-3.0-or-later.
  The mod jar includes the LGPL-3.0 and GPL-3.0 texts in `META-INF/licenses/`.
  The corresponding source is in this repository and in the associated
  `-sources.jar`. New port code is contributed under the MIT license.
- Jankson 1.2.3 (MIT, Falkreon), toml4j 0.7.2 (MIT, Moandji Ezana), and
  SnakeYAML 2.6 (Apache-2.0) are relocated in the mod jar. Their license
  texts are bundled in `META-INF/licenses/`.
- [lunar-java 1.7.7](https://github.com/6tail/lunar-java/tree/v1.7.7)
  (MIT, copyright (c) 2018 6tail) is relocated in the mod jar for lunar festival
  animations. Its license is bundled as `META-INF/licenses/lunar-java-MIT.txt`.
- Vorbis Java Core 0.8 (Apache-2.0, Gagravarr) and Concentus 1.0.2
  (BSD-style, the Opus contributors and Logan Stromberg) are relocated in the mod jar
  for external Ogg Opus voice packs. Their original license texts from the pinned upstream
  are retained as `META-INF/licenses/vorbis-java-core-Apache-2.0.txt` and
  `META-INF/licenses/concentus-BSD.txt`. The port's Paulscode adapter is new MIT code;
  its decoder logic is adapted from upstream `util/OpusDecoderUtil` (MIT).
- The animation code in `client/animation`, `client/model/geo` and
  `client/resource` is a downgrade of upstream Touhou Little Maid (MIT).
