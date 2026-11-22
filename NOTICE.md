# NOTICE

## Upstream project

Touhou Little Maid
- Repository: https://github.com/TartaricAcid/TouhouLittleMaid
- Reference branch: `1.20`
- Reference commit: `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`
- Reference version: `1.5.3-forge+mc1.20.1`
- Code license: MIT
- Asset license: CC BY-NC-SA 4.0
- Asset authors: Succinum, Pajinyi, ZeniCrow, Tian_mi, Paulzzh, YurisCat
- Original inspiration: LittleMaidMob (Verclene), Touhou Project (ZUN / Team Shanghai Alice)

## This port

This repository is an independent, unofficial 1.7.10 / GTNH port. It is not
endorsed by, affiliated with, or maintained by the upstream authors or the
GTNH team. Bugs introduced by the port are the port's own.

Files copied or adapted from upstream remain under their original licenses.
Upstream assets bundled here are listed under "Bundled assets" below and keep
the CC BY-NC-SA 4.0 terms, attribution and share-alike requirements.

If the automated upstream fetch script (`scripts/fetch-upstream.ps1`) is used,
the fetched sources land in `ref/`, which is gitignored and is only used as a
read-only development reference.

## Bundled assets

- `assets/touhou_little_maid/geo/entity/winefox.json`
- `assets/touhou_little_maid/geo/entity/winefox_{matured,jk,hanfu}.json`
- `assets/touhou_little_maid/textures/entity/winefox.png`
- `assets/touhou_little_maid/animations/entity/winefox.animation.json`
- `assets/touhou_little_maid/animations/entity/{foxmaid.tac,winefox_blue,winefox_hanfu}.animation.json`
- `assets/touhou_little_maid/animations/entity/winefox_matured.{main,condition}.animation.json`
- `assets/touhou_little_maid/animations/entity/winefox_jk.{main,condition,tac}.animation.json`
  (geometry and animation files copied unchanged from the upstream `geckolib`
  model pack; its `lang/zh_cn.json` credits blue to 蓝玫瑰 and 白帆小喵,
  matured to 受不了老师, JK to 伊蕾娜家的咸鱼 and 浅陌菌, and hanfu to
  纸板 and 海螺)
- `assets/touhou_little_maid/animation/{maid,chair,tac,iss,im}.animation.json`
  (the built-in maid / chair / TAC / ISS / Immersive Melodies clips merged into
  every model pack, taken from upstream `assets/touhou_little_maid/animation/`)
- `assets/touhou_little_maid/textures/items/maid_spawn_egg.png`
- `assets/touhou_little_maid/textures/items/hakurei_gohei.png`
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
- `assets/touhou_little_maid/textures/gui/maid_gui_{main,side,button,task,backpack,config}.png`
- `assets/touhou_little_maid/textures/gui/bauble_button.png` (unchanged upstream accessory-entry artwork)
- `assets/touhou_little_maid/textures/gui/maid_beacon.png` (unchanged Shrine Lamp artwork from upstream `src/main/resources/assets/`)
- `assets/touhou_little_maid/{blockstates/maid_beacon,models/block/maid_beacon_{down,up},models/item/maid_beacon_in_hand}.json`
  and `assets/touhou_little_maid/textures/{blocks,items}/maid_beacon.png`
  (Shrine Lamp models and textures from upstream `src/main/resources/assets/`,
  with blockstate and texture references adapted for GTNHLib and 1.7.10)
- `assets/touhou_little_maid/lang/{en_US,zh_CN}.lang` includes the 1.20 configuration
  menu translations adapted from upstream `lang/{en_us,zh_cn}.json` under CC BY-NC-SA 4.0.
- `assets/touhou_little_maid/textures/slot/empty_back_show_slot.png`
- `assets/touhou_little_maid/textures/entity/winefox{,_blue,_matured,_jk,_hanfu}.png`

Source: TartaricAcid/TouhouLittleMaid branch `1.20` @ `8a3ac5e`,
`tlm_custom_pack/touhou_little_maid-1.0.0/assets/`. Voice pack authors are
recorded in each `maid_sound.json` (default pack: Amitaro). Licensed under
CC BY-NC-SA 4.0; any redistribution must keep attribution and share-alike.

## Third-party notices

Third-party code adapted by later milestones (for example GTNH's example
project scaffolding, GeckoLib compatibility references, or Baubles/Waila
adapters) is listed here and in `THIRD_PARTY_NOTICES.md` once introduced.

- GTNH ExampleMod1.7.10 (LGPL-3.0), used as build scaffolding.
- GeckoLib 4 (MIT), vendored from upstream Touhou Little Maid 1.20 under
  `com.github.tartaricacid.touhoulittlemaid.geckolib4`; upstream's Molang
  runtime is vendored as well. mclib (MIT) and Jackson (Apache-2.0) are
  shaded into the jar.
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
- The animation code in `client/animation`, `client/model/geo` and
  `client/resource` is a downgrade of upstream Touhou Little Maid (MIT).
