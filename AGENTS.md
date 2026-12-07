# AGENTS.md — working rules for AI-assisted porting

This file is the contract for any AI assistant (Claude Code or otherwise)
working in this repository. Read it before editing code.

## Project

Unofficial port of **Touhou Little Maid 1.5.3 (upstream branch `1.20`)** to
**Minecraft 1.7.10 / Forge 10.13.4.1614 / GTNH 2.9.0**.

- Upstream reference code lives in `ref/` (gitignored, read-only).
- Port implementation lives in `src/main/java`.
- Upstream is **not** the same runtime: do not copy 1.20 APIs into 1.7.10 code.

## Hard facts

- GTNH runtime target is Java 17–25. Build with JDK 25. JvmDowngrader targets
  Java 8 for base bytecode and defaults to release levels 21 and 25. The
  current jar contains Java 21 overrides. Modern Java syntax is allowed.
- 1.7.10 has **no** `BlockPos`, `Vec3d`, `EnumHand`, `EnumFacing`, `IBlockState`,
  `GlStateManager`, `ItemStackHandler`, `ITextComponent`,
  `SoundEvent`, `ITooltipFlag`, `EnumActionResult`, `EntityDataManager`.
  Verify every such class against the Forge 1.7.10 jar / decompiled sources
  before using it. If in doubt, use the 1.7.10 equivalent:
  `ForgeDirection`, `Vec3`, `IIcon`, `GL11`, `IInventory`,
  `StatCollector`, `IChatComponent`, `String` sound names, `boolean` results.
- FML 1.7.10 provides `cpw.mods.fml.common.network.simpleimpl`.
  `net.minecraft.client.resources.I18n` is client-only. Use `StatCollector`
  for translations in common code.
- GTNHLib provides `com.gtnewhorizon.gtnhlib.blockpos.BlockPos` and other GTNH
  utilities. Prefer it over inventing a new coordinate type.
- GTNH has: GTNHLib, ModularUI2, Waila, NEI, BaublesExpanded, Backhand,
  CraftTweaker 3.4.8, ForgeMultipart.
- GTNH does **not** have: JEI, Patchouli, The One Probe, MCMultiPart,
  CustomNPCs, Neat, Curios, Jade, a standalone Cloth Config mod, KubeJS, Create.
  Code depending on them must be rewritten or removed — never add those
  dependencies "to make it compile". This port bundles an adapted Cloth Config v11.
- **GeckoLib 4** is vendored from upstream 1.20 (MIT) under
  `com.github.tartaricacid.touhoulittlemaid.geckolib4`, together with
  upstream's `molang/runtime`. The 1.7.10 compatibility shims (`PoseStack`,
  `Vec3`, `Mth`, `Direction`) and the GL11/Tessellator entity renderer are
  project code. Jackson is shaded; no external Geckolib mod is
  required. Models live under `assets/<ns>/geo/`, animations under
  `assets/<ns>/animations/`. Vendored files are excluded from
  Spotless/Checkstyle.

## Non-negotiable process

1. **Compile after every meaningful implementation change.** Changes to code,
   runtime resources, dependencies, or build configuration require
   `gradlew.bat build` to pass. An implementation change that has not been
   compiled is not done.
   **Documentation-only changes are exempt.** For edits limited to documentation
   (such as Markdown, plans, and TODOs) that do not affect build inputs or runtime
   behavior, check `git diff --check`, links, and consistency. Do not run Gradle
   builds, Spotless, or smoke tests solely for these edits unless the user
   explicitly requests them.
2. **Do not invent APIs.** If a method is not in the 1.7.10 MCP mappings or the
   provided dependency jars, it does not exist. Check the decompiled sources in
   `.gradle/` or `ref/` before writing.
3. **One vertical slice at a time.** Keep `main` buildable. Large mechanical
   sweeps are split into commits that each compile.
4. **Record discoveries.** Any API downgrade, removed dependency, or behavioral
   divergence goes into `docs/PORTING_TODO.md` with the phase it was found in.
5. **Do not commit `_work/` or `ref/`.** They are local only.
6. **License hygiene.** New project code is MIT. Adapted third-party code
   keeps its original license. Upstream assets are CC BY-NC-SA 4.0.
   Never import assets without attribution and share-alike compliance.

## Layout conventions

```
src/main/java/.../touhoulittlemaid/
  TouhouLittleMaid.java      mod entry point
  proxy/                     common + client proxy
  config/                    Forge Configuration storage
  api/                       public extension API (upstream api package)
  entity/                    entities and AI
  client/                    rendering, models, GUI
  network/                   FML SimpleNetworkWrapper messages
  ...                        mirror upstream package names where practical
```

- Mirror upstream **package names** to keep `ref/` diffs searchable.
- For code whose 1.7.10 shape differs a lot, keep an upstream comment header:
  `// PORT: upstream <path> — <reason>`.
- Avoid wildcard imports (Checkstyle).

## Build / test commands

```powershell
.\gradlew.bat build          # compile + jar
.\gradlew.bat runClient      # client dev run
.\gradlew.bat runServer      # server dev run
.\gradlew.bat spotlessApply # formatting before commit
```

Gradle configuration cache is allowed. Standard `build` and Spotless commands
follow `org.gradle.configuration-cache=true` in `gradle.properties`; do not add
`--no-configuration-cache` routinely. If a specific smoke test or init script
actually fails because of configuration-cache incompatibility, disable it only
for that invocation and record the script, command and concrete error in
`docs/TESTING.md`. This does not imply that every smoke script is compatible.
Keep historical validation commands as records of what was run.

Use the trimmed GTNH test instance described in `docs/TESTING.md` for fast
iteration; the full 242-mod GTNH pack is only for milestone acceptance.

## Commit style

- Write commit messages in Chinese, using imperative wording.
- Prefix: `P0:`, `P1:`, `P2:` … matching the milestone in `docs/PLAN.md`.
- Reference the upstream path when a file is a downgrade of a specific class.
- For commits created by Codex, append the following trailer after a blank line:
  `Co-Authored-By: Codex <noreply@openai.com>`.
