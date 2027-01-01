# AGENTS.md — development and maintenance rules

This file is the contract for any AI assistant (Claude Code or otherwise)
working in this repository. Read it before editing code.

## Project

Unofficial port of **Touhou Little Maid 1.5.3 (upstream branch `1.20`)** to
**Minecraft 1.7.10 / Forge 10.13.4.1614 / GTNH 2.9.0**.

- Upstream reference code lives in `ref/` (gitignored, read-only).
- Port implementation lives in `src/main/java`.
- Upstream is **not** the same runtime: do not copy 1.20 APIs into 1.7.10 code.

## Project status and priorities

The primary port is substantially complete. Focus on maintenance, upstream
gameplay parity, GTNH compatibility, and release stability. When choosing work,
prioritize crashes, data loss, item duplication, and multiplayer desync, then
regressions and user reports, then remaining gameplay differences.

Follow [the project plan](docs/PLAN.md) for scope, exclusions, and deferred work.
Start new features, reopen excluded work, or launch broad audits only on request.
The user explicitly dropped online pack browsing, downloads, and management,
including server-provided URLs. Keep local folder and ZIP loading from
`tlm_custom_pack/`. Restore online features only on explicit request.

## Runtime and dependencies

- GTNH runtime target is Java 17–25. Build with JDK 25. JvmDowngrader targets
  Java 8 for base bytecode. Modern Java syntax is allowed. Check
  [Gradle settings](gradle.properties) and the built release JAR when
  verifying multi-release contents.
- GTNH includes GTNHLib, ModularUI2, Waila, NEI, BaublesExpanded, Backhand,
  CraftTweaker, and ForgeMultipart. Check [dependency declarations](dependencies.gradle)
  for versions and classpaths. Keep optional integrations optional.
- GTNH lacks JEI, The One Probe, MCMultiPart, CustomNPCs, Neat, Curios,
  Jade, KubeJS, Create, and standalone Patchouli and Cloth Config mods.
  Adapt or remove incompatible code. Never add these dependencies to fix a build.
  Use the bundled [Patchouli book implementation](docs/PATCHOULI.md) and
  adapted Cloth Config v11.
- **GeckoLib 4** is vendored from upstream 1.20 (MIT) under
  `com.github.tartaricacid.touhoulittlemaid.geckolib4`, together with
  upstream's `molang/runtime`. The 1.7.10 compatibility shims (`PoseStack`,
  `Vec3`, `Mth`, `Direction`) and the GL11/Tessellator entity renderer are
  project code. Jackson is shaded. No external GeckoLib mod is required.
  Models live under `assets/<ns>/geo/`, animations under
  `assets/<ns>/animations/`. Vendored files are excluded from Spotless/Checkstyle.

## Minecraft 1.7.10 API constraints

- Verify Minecraft and Forge APIs against 1.7.10 MCP mappings, decompiled
  sources in `.gradle/`, or the target jars. Check third-party APIs against
  the dependency jars. Never infer availability from modern upstream code.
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

## Upstream parity

- Use the revision pinned in [UPSTREAM.md](docs/UPSTREAM.md). Check the
  relevant implementation on both sides before changing behavior.
  If the reference checkout is missing, run
  `powershell -ExecutionPolicy Bypass -File scripts/fetch-upstream.ps1`
  from the repository root. The script skips an existing checkout, so verify
  its revision against the pin before using it.
- Compare observable behavior. Preserve intentional platform adaptations
  and user decisions. A structural difference alone does not justify a rewrite.
- Check existing systems and extension points before adding a replacement.

## Compatibility and regression safety

- Preserve existing worlds, player data, and maid ownership, inventories,
  equipment, tasks, model selections, and tombstones. Keep registry names,
  entity IDs, NBT keys, and configuration keys stable. Provide a migration
  and verify old data loads if a change is unavoidable.
- Keep gameplay state server-authoritative. Check synchronization after
  changes to shared state. Keep client-only classes off dedicated server paths.
- Preserve custom model, sound, and animation pack compatibility and public
  extension APIs wherever practical. Document unavoidable breaking changes
  and migration steps in the release notes.

## Implementation workflow

1. **Compile after every meaningful implementation change.** Changes to code,
   runtime resources, dependencies, or build configuration require
   `gradlew.bat build` to pass. An implementation change that has not been
   compiled is not done.
   **Documentation-only changes are exempt.** For edits limited to documentation
   (such as Markdown, plans, and TODOs) that do not affect build inputs or runtime
   behavior, check `git diff --check`, links, and consistency. Do not run Gradle
   builds, Spotless, or smoke tests solely for these edits unless the user
   explicitly requests them.
2. **Keep changes focused.** Address one independent issue at a time. Avoid
   unrelated refactors. Split large mechanical changes into independently
   buildable commits and keep `master` buildable.
3. **Do not commit `_work/` or `ref/`.** They are local only.
4. Keep HTTP and HTTPS proxy settings local, for example in `GRADLE_OPTS`.
   Never commit local proxy settings or credentials.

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

Use the trimmed GTNH instance in [TESTING.md](docs/TESTING.md) for iteration.
Reuse relevant smoke tests in `scripts/`. Add regression coverage for
reproducible bugs where practical. Choose checks by affected behavior.

| Change | Checks |
| --- | --- |
| Maid AI or tasks | Exercise the affected task and state transitions. |
| GUI, models, rendering | Verify in the client and inspect screenshots where useful. |
| Networking | Check server state and affected clients, including reconnects where relevant. |
| NBT, inventories, death drops | Save and reload, checking ownership and item counts for loss or duplication. |
| Mod integration | Exercise the affected mod and check startup without optional dependencies. |
| Release or milestone | Test the packaged release JAR in the full GTNH instance. |

Use the full pack for compatibility issues that depend on pack interactions.
Report build, automated smoke, and manual results separately. Identify what
remains unverified, especially dedicated server and real multiplayer behavior.

## Documentation

The user maintains [README.md](README.md). Edit it only on explicit request.
Update the relevant record without duplicating routine bug fixes across logs.

- [BACKUP.md](docs/BACKUP.md), [CRAFTTWEAKER.md](docs/CRAFTTWEAKER.md), and
  [CUSTOM_PACKS.md](docs/CUSTOM_PACKS.md) cover backup recovery, altar scripts,
  and local resource packs. Keep examples in sync with changes to these features.
- [PORTING_TODO.md](docs/PORTING_TODO.md) tracks API downgrades, removed
  dependencies, and behavioral divergences by phase. Mark resolved entries
  with `[x]` and verification details. Preserve their history.
- [TESTING.md](docs/TESTING.md) covers test procedures, significant regression
  checks, and acceptance evidence.
- [RELEASE_NOTES.md](docs/RELEASE_NOTES.md) covers player-facing changes,
  migration instructions, and known limitations.
- [ARCHITECTURE.md](docs/ARCHITECTURE.md) and [EXTENSIONS.md](docs/EXTENSIONS.md)
  describe internal design and public extension contracts respectively.
- [UPSTREAM_DIFF_AUDIT.md](docs/UPSTREAM_DIFF_AUDIT.md) records focused
  upstream comparisons. Verify historical findings against current code.

## Licensing

New project code is MIT. Adapted third-party code keeps its original license.
Upstream assets are CC BY-NC-SA 4.0. Preserve attribution and share-alike
requirements. Update [NOTICE.md](NOTICE.md) when importing third-party material.

## Commit style

- Follow Conventional Commits 1.0.0. Use `type(scope): description` or
  `type: description` when no scope is needed. Omit milestone prefixes.
- Use a lowercase type such as `feat`, `fix`, `docs`, `refactor`, `perf`,
  `test`, `build`, `ci`, `style`, `chore`, or `revert`. Scope by affected module.
- Write a concise imperative description in Chinese, e.g.
  `fix(maid): 修复女仆重载后丢失任务配置的问题`. Write the body in Chinese.
- Mark breaking changes with `!` before the colon and explain the impact
  and migration in a `BREAKING CHANGE:` footer.
- Reference the upstream path in the body when porting a specific class.
- For commits created by Codex, append the following trailer after a blank line:
  `Co-Authored-By: Codex <noreply@openai.com>`.
