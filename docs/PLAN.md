# 移植计划

## 目标

在 **GTNH 2.9.0（MC 1.7.10 / Forge 10.13.4.1614 / Java 17–25）** 中复现
**Touhou Little Maid 1.5.3（MC 1.20.1）** 的核心体验：

- 女仆实体：召唤、驯服、跟随、坐下、休息、死亡与墓碑
- 模型/皮肤：内置模型包、GTNH 风格资源、Gecko 动画
- 任务系统：跟随、待机、耕作、剪毛、火把、挤奶、拾取、战斗等
- 交互：御币、背包、祭坛、座椅、相机、P 点
- GUI：主界面、任务配置、女仆配置、模型/音效选择
- 服务端：多人同步、存档兼容

## 非目标（第一阶段）

以下上游系统对 GTNH 价值低或依赖缺失，默认不移植；如后续需要再单独立项：

- LLM 聊天 / TTS / STT / 语音服务
- 将棋。五子棋、中国象棋和国际象棋已纳入 P2 / P3
- 弹幕 / 符卡自定义脚本
- 与 JEI/REI/EMI、Create、Sophisticated Backpacks、KubeJS、
  Curios、Jade、TOP 的兼容层（GTNH 无对应模组）
- 上游新版 TConstruct 兼容层（GTNH 有 1.7.10 匠魂，但 API 不兼容，需单独适配）
- 上游的 24 个实际 Mixin 目标（按锁定源码核对，按需重写而非照搬，详见 `COMPATIBILITY_AUDIT.md`）

## 后续上游对齐（2026-11-29 复核）

下列里程碑的完成标记限定于条目描述的功能和验证范围，不表示 1.5.3 全系统已完全等价。
当前源码复核确认的剩余差距统一记录在 [移植待办](PORTING_TODO.md#上游差距复核2026-11-29)，
自动女仆 NBT 备份已完成，验证见 `TESTING.md` 第 170 节；召唤箱专用模型与动画、
完整家庭餐 / 野餐、第三方功能背包契约和祭坛自定义实体 / NBT 产出已完成专项验证，见第 171–174 节。

后续功能切片从 P4 / P5 / P6 在线包分类、搜索、更新 / 删除及服务端指定资源包下载开始。
P3 游泳碰撞箱按 2026-11-29 用户决定、结合本端 1.7.10 适配限制暂缓，保留当前站立尺寸与寻路，
不纳入本轮实现或完成验收；重新启动时须一起处理眼高、导航、受限空间恢复和两端同步。

P6 的大量女仆同屏帧率和 tick 尖峰继续作为性能待办；已有测量不代表性能达标，
也没有上游同场景数据可用于量化退化。平台边界与明确排除项仍遵守本计划和移植待办，
本次复核不扩大已排除的系统范围。未完成待办来自静态源码对照；实现及验收完成后逐项注明证据。

## 里程碑与验收标准

### P0 — 工程脚手架

- [x] RFG（gtnhgradle 2.0.x）+ JvmDowngrader 工程可编译
- [x] `@Mod` 主类、代理、配置骨架
- [x] 文档、许可证、上游锁定
- [x] `gradlew.bat build` 通过
- [x] 在 GTNH 2.9.0 实例中加载并输出 preInit 日志（2026-11-23：官方包副本中
      241 个 JAR 含本 mod，日志出现 preInit；该次有一个 Opis GUI 模组因无桌面环境而移除，
      当次未覆盖其余完整包验收；后续服务端、完整客户端与活动性能记录见 `TESTING.md` 第 154、162 节）
- [x] git 仓库初始化并完成首次提交

**验收：** 构建产物 `build/libs/*.jar` 可在 GTNH 2.9.0 中加载，日志出现
`Touhou Little Maid ... preInit`，无 ClassNotFound / NoSuchMethod。

### P1 — 垂直切片（最重要）

- [x] `EntityMaid` 实体注册、生成
- [x] NBT 存档往返（两次独立客户端进程重进世界后 owner/sitting/任务/皮肤/日程/位置保留）
- [x] 调试命令：`/tlm spawn`
- [x] 调试命令：`/tlm status`
- [x] Gecko 兼容层（1.7.10）加载 winefox 静态模型并渲染
- [x] winefox 待机动画：内置 GeckoLib 4，资源位于 `geo/` 与
      `animations/`
- [x] 女仆动画状态机：上游 `AnimationRegister` 五级优先级表
      （idle/walk/run/sit/chair/boat/swim/ladder/joy/attacked/jump/death）
      + swing/use/hold/passenger/armor 控制器，缺失 clip 自动跳过；
      条件动画（swing$/hold$/head$/vehicle$…）与默认动画合并已接入
- [x] Molang：Geckolib 内置 query + 端口注册 `ysm.*` /
      `query.vertical_speed`
- [x] 并行动画层：swing / 四件护甲 / passenger；装备槽通过
      `MaidEquipmentMessage` 同步到客户端
- [x] 模型包基础加载：`tlm_custom_pack` 文件夹和 ZIP 格式的 Gecko 模型包
- [x] 主人右键打开原版 `GuiContainer` 女仆界面，潜行右键切换坐姿
- [x] 常驻跟随 AI：精简实例冒烟通过（10 格外 → 1.57 格并稳定）
- [x] 任务切换骨架：`IMaidTask` + `MaidTaskManager`，内置
      `touhou_little_maid:idle`，支持 `/tlm task <id>`，持久化到 NBT。
      早期 `follow_owner` 存档 ID 回退为待机，由常驻 AI 负责跟随
- [x] 精简实例双客户端验证女仆坐姿、驯服状态、任务和模型同步

**验收：** 全新存档召唤女仆 → 可跟随 → 可坐下 → 退出重进状态保留；
服务端无异常；F3 下模型动画无闪烁。

### P2 — 注册与内容

- [x] 物品（P2 注册与核心行为）：
      - 已完成：`hakurei_gohei`、`sanae_gohei`、`maid_spawn_egg`、
        `extinguisher`、`favorability_tool_add/reduce/full`、`kappa_compass`、
        `monster_list`、`entity_id_copy`、`owner_conversion_tool`、
        7 种背包、`chair_show`、`substitute_jizo`、`trumpet`、
        `camera` / `photo` / `film`、`chisel`、`smart_slab_init/empty/has_maid`、
        `wireless_io`、`servant_bell`、`red_fox_scroll` / `white_fox_scroll`、
        `entity_placeholder`、`gomoku/cchess/wchess_board_state`、
        `fairy_spawn_egg`、10 种女仆饰品（含绀珠之药）、`garage_kit`、
        `model_switcher`
      - 已完成方块物品：键盘、书架、电脑（Joy 方块基础切片）、麻石狐像、
        女仆床（含染料改色与颜色掉落）、零食柜（27 槽容器 GUI）、
        神社庭灯（P 点存储与效果）、五子棋 / 中国象棋 / 国际象棋
        （3×3 棋盘 + AI）、野餐篮（9 槽食物容器 + 5×5 野餐垫）、
        神龛（胶片复活女仆）、雕像（四尺寸，凿子从黏土雕出）、手办、
        模型切换器
      - 已完成实体物品：`chair`（放置/骑乘/配置/回收，33 种内置坐垫模型）、
        `power_point`（投掷物 + P 点实体 + 玩家 P 点存储）、
        `broom`（放置/玩家和女仆共乘飞行/回收，bedrock 模型）、
        `tombstone`（女仆死亡墓碑，bedrock 模型 + 维度纹理）
      - 上游 `InitItems` 的 73 项均已按原 ID 注册。9 个进度图标保留为隐藏物品，
        含 `tacz_gun_icon`，用于保持物品清单一致。
      - 已接入默认开启的登录奖励，绑定玩家的初始魂符限领一次。
      - 6 条工作台配方与 43 条祭坛配方均已移植，手册配方产出内置版本。
        2026-11-29 复核 73 个上游物品 ID 均有对应注册，清单与验证范围见 `TESTING.md` 第 164 节。
        物品行为和仍存在的运行时差异见 `PORTING_TODO.md`。
- [x] 方块（P2 注册与核心行为）：
      - 已完成：Joy 方块 `keyboard`、`bookshelf`、`computer`
        （metadata 朝向 + `EntitySit` 玩家/女仆落座；TESR 绘制上游模型）、
        `scarecrow`（双格方块）、`maid_bed`（双格 + 颜色 TE）、
        `snack_cabinet`（27 槽容器 GUI）、`maid_beacon`（双格 + P 点效果）、
        `picnic_mat`（5×5 野餐垫 + 食物摆盘渲染）、`statue`（四尺寸雕像）、
        `garage_kit`（手办展示）、`model_switcher`（红石/右击切换皮肤）、
        `shrine`（胶片复活女仆）、`altar`（御币搭建的多方块祭坛）
      - 祭坛配方 43 条（`AltarRecipes`）已移植，包含生存模式召唤女仆的 `spawn_box`
      - 女仆日程已接入睡觉、四人野餐、零食柜、娱乐方块与罗盘点位寻路；
        家园模式按日程限制活动范围，越界后返回，罗盘点维度/距离校验已接入。
      - P3：庭灯 GUI、模型预设 GUI、狐卷轴持久索引、NEI 祭坛查询与御币附魔已接入。
      - 手办刷怪蛋替换/物品 3D 展示、零食柜顶饰、累计获取上限与蛋糕驯服已接入；
        修复主人离线重认主、死亡胶片 0 血、重复掉落和取消放置仍消耗的问题。
      - 16 个方块及 15 类 TileEntity 的 ID 已核对；实际挖掘两半均保留女仆床染料与庭灯设置。
      - 2026-11-29 复核 16 个方块及 15 类 TileEntity 的 ID 均与锁定上游一致，验证范围见 `TESTING.md` 第 164 节。
      - 移植差异与后续验证继续记录在 `docs/PORTING_TODO.md`；完成标记不表示所有第三方兼容或性能均已达标。
- [x] 祭坛多方块与结构（`MultiBlockStructure` 取代 1.7.10 不存在的 Template）
- [x] 墓碑：女仆死亡生成 `EntityTombstone`，主人/转换工具可打开取回物品
- [x] 原版工作台配方通过 `GameRegistry` 注册
- [x] CraftTweaker 可选对接，支持祭坛配方增删、替换和重载

**验收：** 生存模式可从祭坛仪式获得女仆；所有方块可放置/破坏/存档。

### P3 — AI / Brain

- [x] Brain：地面及骑乘日程、可见苦力怕与受伤触发的 PANIC、互斥张望/走动、
      低氧脱险、工作餐、类型化运行时记忆、传感器及按活动注册的扩展行为。
      1.7.10 适配差异见 `docs/PORTING_TODO.md`。
- [x] 18 个可选工作模式，含待机、近战、弓箭、弹幕、耕作、清雪、喂食、剪毛、
      挤奶、火把、牲畜、钓鱼、灭火及棋盘游戏。跟随和拾取为常驻行为
- [x] 待机模式在寒冷生物群系的雪层上与主人或同主女仆打雪球
- 弩、三叉戟和采蜜不列入移植范围，保留不可用任务 ID 供存档与扩展查找
- [x] 导航接入木门、栅栏门、主动攀爬、水下绕障及上岸切换，并同步游泳姿势
- [x] 骑乘日程、骑乘讨食和钓鱼离座，待机时可在零食柜放置或食用蛋糕
- [x] 好感度数值、等级属性、近战距离、雷击生命加成、死亡扣分和部分交互奖励
- [x] 对齐好感冷却、奖励反馈、床上休息恢复与关联成就。平台差异见移植记录

**验收：** 每个任务有独立冒烟场景；任务切换不残留状态。

### P4 — GUI 与网络

- [x] 内置 Patchouli 阅读界面和《记忆中的幻想乡》。右键手册物品或点击女仆界面右侧书签打开。

- [x] 女仆主界面（背包、装备、状态、任务）
- [x] 任务配置、女仆配置、模型/音效选择
- [x] 近战、弓箭和弹幕共用每名女仆的战斗目标名单
- [x] 内置 Cloth Config v11，接入 Mods 菜单和女仆全局配置，保留 Forge .cfg 存储
- [x] 全局与单女仆气泡显示、随机颜文字和资源包 PNG / GIF 表情
- [x] FML SimpleNetworkWrapper 和已移植功能的 13 条消息
- [x] 独立饰品页、好感度解锁、装备生效和存档迁移
- [x] 精简实例验证观察客户端断线重连及主人跨维度往返，保留女仆所有权及状态

**验收：** GUI 所有页签可用；双人客户端同步一致。

### P5 — 模型 / 皮肤 / 音效

- [x] Gecko 模型包加载（`assets/<namespace>/maid_model.json`）
- [x] 旧版 Bedrock 模型加载、专用骨骼动作及自定义 JS 动画，上游模型包 234 个模型 ID 均通过注册验证
- [x] 五套内置皮肤切换与独立纹理，支持外部 Gecko 模型包
- [x] 音效包与声音事件（1.7.10 字符串音效名）
- [x] 模型包分组分页、跨包搜索、交互预览和资源包优先级
- [x] 浏览上游女仆模型目录并下载 ZIP，安装后即时更新模型浏览器
- [x] 详情页讨食、骑乘和地板预览
- [x] 女仆模型缩略图缓存
- [x] 模型切换器可通过同一浏览器为预设选取外部模型
- [x] 原版与扩展生物的可选外观、成年和幼年妖精切换、载具 / 乘客标签动画条件
- [x] 同步女仆饥饿属性，并转换 15 份附加语言表
- [x] 酒狐 2×3 格挂画、女仆鱼竿抛竿外观和玩家背负女仆时的双臂姿势，验证见 `TESTING.md` 第 163 节

**验收：** 至少 3 个内置模型 + 1 个外部模型包可切换。

### P6 — 兼容、性能与发布

- [x] 可选 NEI 祭坛配方查询
- [x] Waila 信息展示与 BaublesExpanded 饰品对接（可选反射注册，显示任务、日程、
      好感度、无敌状态和已装备饰品）
- [x] Backhand 副手（可选；玩家交互与女仆独立双手状态，精简实例回归通过）
- [x] 官方 GTNH 2.9.0 独立服务端包回归，覆盖启动、召唤女仆、存档与祭坛脚本
- [x] GTNH 242 JAR 完整客户端回归，覆盖启动、进世界、女仆同步与模型缩略图
- [x] 精简开发客户端 50 个女仆服务器 tick 基线：200 个采样平均 18.571 ms/tick；
      完整 GTNH 隔离副本的 1 / 50 名活动女仆对照测量已完成，平均 tick 为 11.501 / 20.723 ms，
      客户端为 57.18 / 8.73 FPS。大量女仆同时显示时帧率偏低及 tick 尖峰仍是已知限制，见 `TESTING.md` 第 162 节
- [x] 发布说明与分发 JAR 的许可清单核对

## 时间假设

全职 + AI 辅助：P0 1–2 周、P1 3–4 周、P2 4–6 周、P3 6–10 周、
P4 5–8 周、P5 4–6 周、P6 6–10 周。任何阶段的验收失败都优先修复，不并行推进下一阶段。
