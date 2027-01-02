# 代码与兼容复核

复核日期：2026-11-29。上游基准为 `docs/UPSTREAM.md` 锁定的
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`；未修改 `ref/`。

## 上游 compat 源码

上游 `compat/` 有 152 个 Java 源文件：148 个实现类和 4 个 `package-info.java`。
下表按上游各集成包归类；包内每个文件继承同一条适配结论，计数合计覆盖全部 152 个文件。

| 集成包 | 文件数 | 结论 |
|---|---:|---|
| aquaculture | 5 | 不移植：可选钓鱼模组专用适配，目标整包无对应依赖。 |
| carryon | 2 | 不移植：外部搬运模组兼容，目标整包无对应依赖。 |
| cloth | 3 | 已改写：由内置 Cloth Config v11 与 Forge 1.7.10 GUI factory 接管。 |
| curios | 6 | 已替代：Curios 槽 API 不兼容；饰品槽使用 BaublesExpanded 与本端 `BaubleManager`。 |
| domesticationinnovation | 2 | 不移植：可选宠物扩展模组适配，目标整包无对应依赖。 |
| emi | 5 | 已替代：配方查询映射到 NEI。 |
| extracontainer | 9 | 不带入上游 Curios/第三方背包绑定层；本端背包和 `IChestType` 保留自己的扩展注册。 |
| farmersdelight | 2 | 不移植：模组物品与食物 API 不属于目标依赖。 |
| gun | 19 | 不移植：TaCZ / Superb Warfare 枪械运行时不属于目标整包；动画资源中的可选条件不引入硬依赖。 |
| immersivemelodies | 6 | 可选兼容 ImmersiveMelodies-GTNH。TLM 向 MobInstrumentRegistry 注册女仆规则，主手乐器优先，其次副手，睡眠时停奏。客户端从 Voice 读取五个 MoLang 变量。 |
| invtweaks | 1 | 不移植：Inventory Tweaks 新版 GUI API 不存在于目标运行时。 |
| ipn | 1 | 不移植：Inventory Profiles Next 不属于目标运行时。 |
| ironchest | 1 | 已改写：新增可选反射适配，见下文。 |
| jade | 6 | 已替代：信息展示通过 Waila 1.7.10 适配器提供。 |
| jei | 7 | 已替代：祭坛查询使用 NEI，而非 JEI API。 |
| jmc | 2 | 不带入上游外部模组适配；目标整包没有对应实现依赖。 |
| kaleidoscope | 3 | 不移植：外部作物 / 食物适配，目标整包无对应依赖。 |
| kubejs | 36 | 不移植 KubeJS 脚本引擎；通用事件由 Forge API 提供，祭坛脚本由 CraftTweaker 提供。 |
| oculus | 1 | 不移植：目标渲染栈不使用 Oculus。 |
| patchouli | 4 | 已改写：内置多书阅读器、通用页面 / 模板组件、同步成就锁、文本编辑器、世界投影及第三方注册 API；现代机器 / 方块状态使用本端配方适配器与 metadata / matcher，详见 `PATCHOULI.md`。 |
| patpat | 2 | 不移植：目标整包无对应外部模组。 |
| ponder | 3 | 不移植：Create/Ponder 场景系统不属于目标整包。 |
| rei | 5 | 已替代：配方查询映射到 NEI。 |
| sbackpack | 4 | 不移植：Sophisticated Backpacks / Curios 运行时不属于目标整包。 |
| simplehats | 2 | 不移植：目标整包无对应外部模组。 |
| slashblade | 3 | 不移植：目标整包无对应外部模组。 |
| sodium | 2 | 不移植：目标渲染栈不使用 Sodium。 |
| tbackpack | 3 | 不移植：Traveler's Backpack / Curios 运行时不属于目标整包。 |
| top | 3 | 已替代：信息展示通过 Waila 1.7.10 适配器提供。 |
| ysm | 4 | 不移植：上游 YSM 专用事件和结构 API 不属于目标运行时。 |

`IronChest-6.1.13` 已在 GTNH 2.9.0 测试包中核实。新增
`compat/ironchest/IronChestCompat` 通过 `Loader.isModLoaded("IronChest")`
隔离可选类加载；适配 `cpw.mods.ironchest.TileEntityIronChest` 的 `IInventory`、
`isUseableByPlayer` 和 `getNumUsingPlayers`。打开人数查询失败时采取拒绝传输的安全回退。
没有新增 IronChest 编译依赖。2026-11-29 已完成实际库存搬运的专用服专项：
无 IronChest 的 24 组和使用真实 6.1.13 JAR 的 31 组检查通过，覆盖物品守恒、NBT、
双向传输、容器打开保护及原生开箱人数，见 `TESTING.md` 第 158 节。

后续兼容收尾（2026-11-29）：新增可选 Storage Drawers 2.2.31-GTNH 控制器 / 从属控制器网络和
EnderStorage 1.8.9 共享频率库存适配，均通过实际 JAR 的隔离专用服验证，未加入生产硬依赖。
前者将原生 GUI 包装器解析为底层抽屉，并拒绝无效 / 未加载组件；后者检查同频箱和末影袋共用的库存与打开计数。
载具跟随、Brain 和提示共用 IMaidVehicle 注册器，保留 Et Futurum 2.6.65 双人船原生座位 API，
同时核对单座箱船边界；其他模组须显式注册，不能把原生单座载具直接扩大为多座。
实际模组 46 + 13 + 6 + 6 组及载具扩展夹具 7 组检查通过，缺省环境也通过，详见 TESTING.md 第 168 节。
附件逐模型校准及旧 Bedrock 背部定位收尾见第 167 节。

## 上游 Mixin

上游 `mixin/` 共 28 个 Java 文件：24 个实际 `@Mixin` 目标，另有 1 个插件和 3 个 API mixin 接口。
旧待办所写的“25 个 Mixin”已按锁定源码纠正为 24 个。

| 上游目标 | 1.7.10 处理结论 |
|---|---|
| `ArrowMixin` | 改写为 `EntityMaidArrow`：只在前 60 tick 抵消原版箭重力，之后恢复下坠；此次复核修正了此前永久抵消重力的偏差。 |
| `BlockBurningCache`、`NodeEvaluatorBurningCacher` | 删除：这是 1.20 寻路燃烧方块缓存优化，不是游戏行为要求。 |
| `ConduitBlockEntityMixin` | 删除：目标导管方块实体不存在于 1.7.10。 |
| `EntityMixin` | 改写到 `EntityBroom`、乘客座位和女仆骑乘定位 / 碰撞逻辑。 |
| `FishingHookPredicateMixin` | 删除：对应 1.20 进度谓词；1.7.10 无该谓词系统，鱼钩行为由本端钓鱼任务实现。 |
| `MobInteractMixin` | 删除。ImmersiveMelodies-GTNH 的取回乐器交互只处理指定原版生物，女仆交互由 `EntityMaid.interact` 处理。 |
| `NavigationMixin` | 不移植 1.20 `PathNavigation` mixin 接口；核心寻路使用 1.7.10 导航实现，任务扩展走本端 API。 |
| `PersistentEntitySectionManagerMixin` | 改写为 Forge `ChunkWatchEvent.UnWatch` 路径 `MaidFollowChunkEvent`，并有区块卸载专项。 |
| `PlayerMixin` | 改写为扫帚控制、专用下车键和 1.7.10 骑乘事件；不保留对 1.20 `Player` 的注入。 |
| `StructureTemplateMixin` | 删除：结构模板、悦灵和掠夺者前哨生成都不在 1.7.10 目标中。 |
| `SweetBerryBushBlockMixin` | 删除：甜浆果灌木方块不在目标版本中。 |
| `ThrownTridentMixin` | 删除：三叉戟实体及对应任务不在移植范围。 |
| `client/ClientPacketListenerMixin` | 改写为 1.7.10 骑乘包、扫帚副座实体和 `MaidCarryHint`。 |
| `client/compat/InvTweaksMixin` | 删除：目标包无该新版 Inventory Tweaks GUI API。 |
| `client/HumanoidModelMixin` | 已改写为 `ModelBiped#setRotationAngles` 末尾注入：玩家载有女仆时，双臂俯仰 -65°，左右偏航 +10° / -10°；护甲共用，离座后恢复。 |
| `client/ItemPropertiesMixin` | 已改写为女仆的 `getItemIcon`：主手原版鱼竿有存活鱼钩时使用原版 cast 图标，副手与展示副本保持原样；不引入 1.20 物品属性 API。 |
| `client/LanguageMixin` | 改写为 Forge `.lang` 资源与本端语言回退。 |
| `client/LivingEntityRendererMixin` | 改写为本端 GL11 / Tessellator 女仆渲染与名称标签路径。 |
| `accessor/ArrowAccessor` | 已适配：1.7.10 的 `inGround` 同样为私有字段，以 accessor 读取，普通飞行箭不能被女仆回收；公开的抖动 / 拾取权限不足以判断，见 AUD-34 / TESTING 第 350 节。 |
| `accessor/CropBlockAccessor` | 不需要 mixin：1.7.10 作物以方块与 metadata 读取 / 更新。 |
| `accessor/EntityAccessor` | 不需要 mixin：1.7.10 单乘客关系由实体骑乘字段和专用座位实体处理。 |
| `accessor/FenceGateBlockAccessor` | 不需要 mixin：门状态与寻路通过 1.7.10 方块 API 处理。 |
| `accessor/LivingEntityAccessor` | 不需要 mixin：目标版本移动和跳跃状态通过本端实体 API 读取。 |

本端当前注册 11 个共同 mixin：4 个战利品、霜冰甘蔗、箭命中、2 个床落地、导航，
以及箭嵌入状态 / 动物诱导参数的 2 个 accessor；3 个客户端 mixin 处理背负姿势、酒狐挂画与书籍统计。
新增 `EntityAITemptAccessor` 是本端降级补偿，读取原生任务的实体、速度、单 Item 及惊吓参数，
不是锁定上游的额外 Mixin 目标。字段 / refmap 及原生行为验证见 `TESTING.md` 第 353 节。
这些注入按目标 API 适配；1.20 战利品修饰器已按 Forge 1.7.10 入口重写。

## JSON 资源清点

2026-12-12 在锁定上游的 `src/main/resources` 与本端 `src/main/resources` 对照得到；
实际 Gson 2.10.1 / 2.2.4 的解析与分类证据见 `TESTING.md` 第 427 节：

| 指标 | 数量 |
|---|---:|
| 上游 JSON | 848 |
| 本端 JSON | 624 |
| 同路径 | 581 |
| 同路径原始字节不同 | 524 |
| 同路径解析树相同 | 569 |
| 同路径解析树不同 | 12 |
| 仅上游路径 | 267 |
| 仅本端路径 | 43 |
| 本端项目 Gson 解析失败 | 0 |

旧清点的 634 / 578 / 94 / 270 / 56 已过时。581 项同路径文件中有 569 项 JSON 解析树相同；
524 项原始字节不同的文件中有 512 项结构仍相同，说明格式、空白、编码等改写不能直接计为行为差异。
双方各有两个含 `//` 注释的 JSONC 文件
（`board_states/gomoku.json`、`chat_bubble/kaomoji.json`）；严格 Python JSON 解析器会拒绝这两项，
但内容在两端逐字相同，且项目使用的 Gson 解析器可读，因此不计为本端项目解析失败。

12 个结构差异已经逐项分类：一个女仆信标 blockstate 将上游 `position` 枚举改为 1.7.10 metadata `0–3`
并增加物品专用位置 `4`；七个旧版 block/item 模型只把贴图路径 `block` / `item` 改为 `blocks` / `items`；
`sounds.json` 将通用事件转成按语音包 ID 前缀索引的事件，并把妖精声音适配到原版蝙蝠音效。
本端没有实现字幕系统，故上游字幕声明不适用。三项 Patchouli 页面差异分别是：下载模型包页省略在线下载
截图页（在线目录和下载 / 安装 / 更新 UI 已按 `UI_ALIGNMENT_AUDIT.md` 的既定范围决定移除，保留本地文件 / ZIP
说明与 Discord 链接页）；世界生成页移除悦灵替换图页（目标 1.7.10 没有悦灵）；祭坛多方块页新增一页
本端配方说明。以上不属于尚未分类的 JSON 差异。

本端新增路径主要是 1.7.10 模型 / 动画 / Geo 资源和改写后的手册资源。

267 个上游专属路径并非等量的遗漏功能：49 个配方 JSON 已改为 6 个工作台配方和 43 个祭坛 Java 配方；
10 个战利品表及 1 个战利品修饰器已映射到本端 Forge 战利品代码 / Mixin；Curios 数据由 BaublesExpanded
和独立女仆槽替代；现代 blockstate / item model 由 metadata、Bedrock 模型、TESR 与物品渲染器接管；
语言 JSON 转为 1.7.10 `.lang`。1.20 的数据包标签不会作为本端运行资源加载，逐项差异见下节。

## 跨版本标签与专项边界

- `piglin_loved` 指向猪灵行为，目标版本没有猪灵；TaCZ 与 Spawn Animations 标签对应的依赖也不在 GTNH 目标包。
- 载具 / 乘客动画标签已由本端 `EntityAnimationTags` 读取 `assets/<namespace>/tags/entity_types/`，支持嵌套标签、
  资源包覆盖和显式实体 ID 优先；这与上游 `data/` 标签系统是分开的。
- `twilightforest:breaks_lich_shields` 在本端无需标签或 mixin：目标整包 TwilightForest 2.7.45 的
  `EntityTFLich#attackEntityFrom` 按“投射物伤害且伤害值大于 2”减少护盾。本端普通弹幕走
  `DamageSource.causeThrownDamage`，`MaidRangedShot` 以系数 1.0 调用弹幕任务，默认攻击力 2 会得到大于 2 的伤害；
  末影终结者的特殊来源仅用于末影人 / 末影龙，命中巫妖仍使用投射物来源。此结论由目标 JAR 字节码和本端调用路径核对。
- 酒狐画作在 1.20 中是 32×48 逻辑像素的 `PaintingVariant`，实际独立图片为 64×96 像素。
  本端用 Forge `EnumHelper.addArt` 注册 2×3 格原版挂画候选；内部画名 `tlm_wine_fox` 保持在原版生成包的
  13 字符限制内，原版物品、表面检测、NBT 和掉落继续生效。仅该画作使用按资源分辨率生成的图集，
  保留 64×96 原图、当前资源包的画背与边框，并支持资源重载。原图和 CC BY-NC-SA 4.0 署名已纳入分发，
  四向同步、逐像素检查及原生画面验证见 `TESTING.md` 第 163 节。
- `EntityMaid` 原为 125,351 bytes / 3,048 行。2026-11-29 将交互、背包、用物状态和死亡物品收集提取为四个包内组件，
  主类降至 105,526 bytes；保留实体继承、公开 API、watcher 编号及 NBT 格式。组件拆分的运行验证见 `TESTING.md` 第 160–162 节。

## 本轮代码修正与验证

- 新增可选 IronChest 1.7.10 适配，不增加硬依赖。
- 修正女仆专用箭的重力抵消窗口，恢复 60 tick 后的正常下坠；弓箭集成冒烟增加了 60 / 61 tick 边界断言。
- `gradlew.bat spotlessApply` 与 JDK 25 `gradlew.bat build --offline --no-problems-report --no-configuration-cache` 通过。
- 弓箭重力边界及客户端发射者同步断言通过，日志 `_work/brain-smoke/run-bow-gravity-60-tick.log`；
  同次完整 Brain 冒烟在后续 tick 650 近战伤害断言失败，不作为完整回归通过记录。
- IronChest 无线 IO 的实际库存搬运已通过第 158 节专用服专项；酒狐画作、女仆钓鱼竿 cast 外观和背负姿势已由第 163 节专项补齐。
- 后续补充仓库内 P0–P6 代表性冒烟入口，覆盖串行 Brain、存档迁移、原生祭坛 / GUI / Gecko、双客户端及完整包性能对照，
  详见 `TESTING.md` 第 160–162 节。历史 tick 650 的失败没有可用原夹具用于确定根因；新串行夹具单独明确伤害与护甲断言。
