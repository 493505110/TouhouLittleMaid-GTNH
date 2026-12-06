# 上游差异审计（2026-12-06）

本轮对照本端 `ed3e33b` 与 `ref/upstream-1.20` 的锁定上游
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`（1.5.3，`1.20` 分支）。
本地参照 HEAD 与 `UPSTREAM.md` 一致；没有修改或更新 `ref/`。
审计覆盖文件清点及实体 / AI、物品 / 方块、客户端模型 / 动画的重点调用链，
不是逐方法完全等价证明。下方缺陷描述保留初审快照，后续修复结果在本节追加。

## 对齐进度

| 条目 | 状态 | 验证 |
|---|---|---|
| AUD-01 | 已修复：掉落物无敌及虚空悬浮，保留拾取和自然过期 | `TESTING.md` 第 315 节，40 项专用服断言及完整构建通过 |
| AUD-02 | 已修复：死亡返还全部储存经验，保留原生时序及掉落规则 | `TESTING.md` 第 316 节，45 项专用服断言及完整构建通过 |
| AUD-03 / AUD-04 | 已修复：重绑保留预设，创造交互保留真实物品 NBT | `TESTING.md` 第 317 节，原生拆除 / 绑定 / 放置及完整构建通过 |
| AUD-05 | 已修复：四类实体任务使用当前活动范围，保留种群控制 8 格 | `TESTING.md` 第 318 节，37 项真实 Brain / 原生路径用例及完整构建通过 |
| AUD-06 | 已修复：混合攻速修饰符按原生顺序计算 | `TESTING.md` 第 319 节，12 项原生属性对照用例及完整构建通过 |
| AUD-07 / AUD-08 | 已修复：通用 MoLang 绑定及睡眠闭眼输入 | `TESTING.md` 第 321 节，231 项原生客户端 / 集成服断言及完整构建通过 |
| AUD-09 | 已修复：按状态生成碰撞形状，补齐跨格灯杆选择 | `TESTING.md` 第 320 节，96 项原生碰撞 / 移动 / 射线断言及完整构建通过 |

本轮九项已全部逐片修复并验证。下文保留 `ed3e33b` 初审证据，行号不随修复重排更新；
既定范围差异及其它历史验收缺口继续见 `PORTING_TODO.md`，不据此声明全系统逐方法等价。
收尾生产提交 `4c935ff` 的标准构建与发布归档检查通过，产物及 SHA-256 见 `TESTING.md` 第 322 节。
第二轮续查的 AUD-10–15 也已全部修复，见本文末节；生产提交 `8c76f14` 的最终构建与
产物归档检查通过，五个原生专项均为 PASS，产物及 SHA-256 见 `TESTING.md` 第 327 节。

下文 **L** 表示 `src/main/java/com/github/tartaricacid/touhoulittlemaid/`，
**U** 表示 `ref/upstream-1.20/src/main/java/com/github/tartaricacid/touhoulittlemaid/`。
行号对应上述本端和上游快照。严重度与 P0–P6 移植阶段分别列出。

## 初审发现（ed3e33b 修复前快照）

以下保留修复前的双端源码、实际调用入口和原生调用链证据；初审时未运行新的游戏内复现。
后续修复及原生专项见上表和 `TESTING.md` 第 315–321 节。

### AUD-01：保存女仆的掉落物缺少伤害和虚空保护

- 严重度：高；阶段：P2 / P6。
- L `item/AbstractStoreMaidItem.java:19–28` 继承普通 `Item`，没有实现物品实体更新保护；
  照片、胶片和魂符均继承此类，也没有其它事件或自定义物品实体接管保护。
  `item/ItemCamera.java:74–93` 在生成普通照片掉落物后移除原女仆。
- U `item/AbstractStoreMaidItem.java:38–52` 每 tick 设置物品实体无敌，
  并在低于世界最低高度时停止下坠、移回最低高度。
- 触发：存有女仆的照片等掉入火 / 岩浆、被爆炸破坏或落入虚空。
  本端会丢失物品中的女仆 NBT；管理员备份是另一个恢复途径，不能替代物品保护。
- 原生依据：`build/rfg/minecraft-src/java/net/minecraft/entity/item/EntityItem.java:91–99,288–305`
  会调用 `Item#onEntityItemUpdate`，并在普通伤害扣尽生命后销毁；
  `net/minecraft/entity/Entity.java:508–510,567–569` 处理低于 -64 的虚空销毁。
  1.7.10 的该物品 hook 只有一个实体参数，需要按目标签名实现。
- 上游此方法没有重置物品消失计时，本项不要求物品永不自然消失；现代发光轮廓单列平台差异。

### AUD-02：女仆死亡没有返还储存经验

- 严重度：高；阶段：P3 / P6。
- L `entity/passive/EntityMaid.java:2265–2288` 的死亡处理没有经验返还，
  全部生产源码也没有经验掉落覆写或其它补偿事件。
  继承链 `EntityMaid → EntityTameable → EntityAnimal` 仍使用动物的原生经验规则。
- U `entity/passive/EntityMaid.java:1671–1677` 明确总是允许掉经验，奖励值为 `getExperience()`。
- 原生依据：`build/rfg/minecraft-src/java/net/minecraft/entity/passive/EntityAnimal.java:349–351`
  只返回随机 1–3 点；`net/minecraft/entity/EntityLivingBase.java:356–372`
  在死亡第 20 tick 生成经验，要求近期玩家攻击等条件并开启 `doMobLoot`。
- 触发：已有储存经验的女仆死亡。玩家击杀至多走动物原生的 1–3 点，
  没有近期玩家攻击的环境死亡不返还经验。L `item/ItemFilm.java:57`
  又从复活胶片中清除 `MaidExperience`，因此不能靠复活取回这部分经验。

### AUD-03：重新绑定模型切换器清空已有预设

- 严重度：中；阶段：P2 / P4。
- L `item/ItemModelSwitcher.java:80–88` 重新创建 `StorageData/ForgeData`，
  仅写入女仆 UUID 后整体替换旧数据。
- U 同文件 `:48–60` 读取已有 `ForgeData`，只更新 UUID。
- 触发：生存模式挖下已有预设的切换器 → 手持物品右击自家女仆重新绑定 → 放回。
  预设列表及当前选择会丢失；L `tileentity/TileEntityModelSwitcher.java:153–180`
  确认 `info_list`、`list_index` 正存于被覆盖的 compound 中。
- L `entity/passive/MaidInteraction.java:37–44` 显式分派该物品交互，属于可到达的正常入口。

### AUD-04：创造模式的切换器绑定只修改临时副本

- 严重度：中；阶段：P2 / P4。
- L `entity/passive/MaidInteraction.java:42–44` 在创造模式把 `held.copy()`
  传给交互回调，成功后直接返回，没有写回 NBT。
  `item/ItemModelSwitcher.java:74–91` 写的是传入栈，并发送绑定成功提示。
- U `entity/passive/EntityMaid.java:657–669` 将真实手持栈交给回调；
  U `item/ItemModelSwitcher.java:48–60` 的 UUID 修改因此能保留。
- 触发：创造玩家手持未绑定的切换器右击自家女仆。会收到成功提示，但手中物品仍未绑定。
  既有 `TESTING.md` 第 210 节检查了 `creative=copy` 和数量，未证明这类 NBT 修改能保留。
  本项与 AUD-03 的触发模式和修复位置不同。

### AUD-05：扩大工作范围后，部分实体任务仍被固定 24 格截断

- 严重度：中；阶段：P3。
- L `config/GeneralConfig.java:231` 允许家园工作半径最高 64 格，
  但 `entity/ai/EntityAIMaidAttack.java:22,58–62` 使用固定 24 格追击上限。
  `EntityAIMaidMilk.java:51–54`、`EntityAIMaidShears.java:119–121`
  的继续条件也固定为 24 格；`EntityAIMaidFeedAnimal.java:23,89,140`
  在选择和继续时同样限制 24 格。
- U `entity/task/TaskAttack.java:120–129` 使用当前 `getRestrictRadius()`；
  上游其它上述工作任务依据活动限制区和可达性，没有这一固定上限。
  U `api/task/IMaidTask.java:229–246` 的搜索范围也跟随活动半径。
- 触发：家园工作半径设为 32，女仆在中心，可达目标在 30 格处。
  近战 / 挤奶 / 剪毛可选中并启动路线，但后续继续判断失败、清路；喂动物会直接拒绝该候选。
  原生 `EntityAITasks.java:58–125` 确认继续条件失败会触发重置；不表述为女仆绝不迈出第一步。

### AUD-06：扩展武器的混合攻速修饰符计算错误

- 严重度：中；阶段：P3 / P6。
- L `entity/passive/EntityMaid.java:1914–1921` 从扩展武器的 `generic.attackSpeed`
  计算近战冷却；`:1953–1965` 使用
  `(base + op0 + base * op1) * op2`，把 op1 乘在未叠加 op0 的基础值上。
- 原生 `build/rfg/minecraft-src/java/net/minecraft/entity/ai/attributes/ModifiableAttributeInstance.java:180–201`
  明确先叠加 op0，再用更新后的基础值计算 op1，最后处理 op2。
  U `entity/ai/brain/task/MaidMeleeAttack.java:37–43` 直接读取原生攻击速度属性。
- 例：基础值 4、op0 为 -2、op1 为 +0.5，正确攻速为 3 / 冷却 6 tick；
  本端算为 4 / 冷却 5 tick。仅含 op0 的普通武器不受该混合运算错误影响。

### AUD-07：缺失的通用 MoLang 绑定使完整表达式归零

- 严重度：中；阶段：P5。
- L `client/animation/gecko/molang/YSMBinding.java:16–50` 未注册上游已有的
  `weather`、`is_passenger`、`is_sleep`、`air_supply`、`armor_value`、`hurt_time`、`on_ladder`
  及 `effect_level`、`equipped_enchantment_level` 等通用查询 / 函数。
  U 同类 `:30–31,43,50–56,66–71` 可核对。
- L `geckolib4/core/molang/builtin/QueryBinding.java:20–67` 还缺少上游
  `geckolib3/core/molang/builtin/QueryBinding.java:32–33,40,71,77` 的
  `max_durability`、`remaining_durability`、`moon_phase`、`is_playing_dead`、`equipment_count`。
- L `geckolib4/resource/GeckoLibCache.java:40`、
  `geckolib4/core/molang/binding/PrimaryBinding.java:26–27` 固定使用上述绑定，
  没有其它注册补齐；`molang/parser/MolangParserImpl.java:143–148` 对缺属性抛错，
  `geckolib4/core/molang/MolangParser.java:24–29` 再把整个表达式替换为零。
  因此 `1 + ysm.weather` 和 `1 + query.equipment_count` 的常数部分也不能保留。
- 影响限定于引用这些缺项的外部 Gecko 模型；本轮未在随附包发现对应引用。
  所列状态有本端可映射来源，不把现代 tags、冻结、鞘翅等平台缺失混入必须补齐项。
  `compat/ysm` 专用集成排除不等于排除 TLM 自带的 `ysm.*` 动画查询。

### AUD-08：睡眠期间的闭眼查询仍按普通眨眼输出

- 严重度：低；阶段：P5。
- L `client/animation/gecko/molang/YSMBinding.java:64–70`
  只使用 ticks / UUID 相位，每 90 tick 短暂为真，没有睡眠条件。
- U 同类 `:122–125` 明确返回 `isSleeping() || isBlinkTime`。
  L `entity/passive/EntityMaid.java:1751–1752` 已提供同步后的 `isSleeping()`。
- 随附 `src/main/resources/assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/`
  下的 `assets/geckolib/animation/foxmaid.animation.json:499–506`
  用此查询移动眉毛、隐藏 `EyeBalls`；酒狐的其它变体及织板模型也有引用。
  默认睡眠动画另行处理眼睑，不能替代这些骨骼的输入。
- 本项确认的是睡眠闭眼输入不等价，未实测睡眠画面，不扩大为所有模型睡眠动作失效。

### AUD-09：庭灯碰撞入口没有按当前 metadata 刷新形状

- 严重度：中；阶段：P2。
- L `block/BlockMaidBeacon.java:34,42–51` 直接继承 `Block`，构造器未设置 bounds；
  `:70–76` 只在 `setBlockBoundsBasedOnState` 中按上下半设置细杆 / 灯罩范围，
  没有覆写碰撞查询入口。
- 原生 `build/rfg/minecraft-src/java/net/minecraft/block/Block.java:455`
  把初始 bounds 设为完整 `[0,0,0] → [1,1,1]`；`:661–677`
  的碰撞方法直接读取共享 bounds，不调用 `setBlockBoundsBasedOnState`。
  `net/minecraft/world/World.java:1619,1677` 也没有先刷新该形状。
- 因此专用服初始化后、尚未经过其它显式 bounds 更新时，第一次碰撞查询返回完整方块，
  而非下半 X/Z 为 `6.5/16 → 9.5/16` 的细杆；后续还可能沿用另一半留下的共享形状。
- U `block/BlockMaidBeacon.java:39–40,81–84` 每次依据当前状态返回上下半形状。
  本项只记录碰撞入口的状态刷新缺口，不把其它方块、灯杆高度近似或自然行走结果一并外推。
  初审时未运行新的游戏内碰撞专项。

## 文件与资源清点

统计基准同初审 `ed3e33b`。范围为两端的 `src/main`，包括随附代码 / 资源，不包括生成源码、`build/`、`_work/`。
“同路径一致”对 Java / JSON 去掉 UTF-8 BOM 并统一 CRLF / LF 后逐字比较，不忽略其它格式变化。

| 类型 | 上游 | 本端 | 同路径 | 同路径一致 | 同路径有差异 | 仅上游路径 | 仅本端路径 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Java | 1488 | 797 | 276 | 1 | 275 | 1212 | 521 |
| JSON | 848 | 624 | 581 | 520 | 61 | 267 | 43 |

61 个 JSON 差异中，52 个是手册分类 / 正文适配，8 个是模型 / 方块状态，1 个是声音池。
直接按原始字节比较会把 524 个同路径 JSON 标成不同，其中大量只是行尾差异。
这也与 `COMPATIBILITY_AUDIT.md` 的历史清点时间、口径不同，不能直接推导资源退化。

仅上游路径不等于未移植功能：Brain 改写为本端 goals，GUI 合并承载，
`geckolib3` 对应本端 `geckolib4`，配方转为 Java 注册，语言 JSON 转为 `.lang`。
源码数量不能用作功能完成率。注册与兼容契约继续参见 `PLAN.md`、`COMPATIBILITY_AUDIT.md`。

## 已声明的范围差异与验收缺口

- 明确放弃 / 排除：在线资源包目录与下载、缩小游泳碰撞箱、LLM / TTS / STT、
  将棋、弩 / 三叉戟 / 采蜜、自定义弹幕脚本及缺失现代模组集成。它们不计入上述九项新增缺陷。
- 平台适配：现代 Brain / 网络 / 状态 / 字体 / 进度、Curios / JEI 等分别由本端实现、
  BaublesExpanded / NEI / Waila 等接管；原有钓鱼、JS 沙箱、食用钩子及第三方路径语义边界保留。
- 仍需验证 / 优化：大量活动女仆同屏的 FPS / tick、最新产物的 Java 17 完整 GTNH 回归、
  系统 IME 操作、带真实输出设备的听测。历史性能数据没有上游同场景对照，不能量化相对退化。
- 初审发现 README 重载描述过时，现已纠正为启动或 F3+T 后加载，与第 304 节及生产重载流程一致。
  `PLAN.md` 的旧五款内置皮肤完成条目需结合 2026-12-06 模型目录调整记录理解；保留该历史记录。

## 初审构建记录（修复前）

使用 Temurin JDK `25.0.5.1+2` 执行标准 `gradlew.bat build`：
`BUILD SUCCESSFUL in 2m 4s`，30 项任务（16 项执行、14 项 up-to-date），配置缓存成功保存，
Spotless / Checkstyle 通过。没有例行关闭配置缓存。

记录九项待办后再次执行相同命令，`BUILD SUCCESSFUL in 2m`，
30 项任务（14 项执行、16 项 up-to-date），配置缓存成功保存；
日志为 `_work/upstream-audit-20261206/final-build.log`。

`test` 仍为 `NO-SOURCE`。API JAR 降级阶段仍输出已有的项目实现类查找 ERROR，
没有使构建失败；本轮没有据此判断 API JAR 的第三方消费一定可用。
初审阶段没有运行新的游戏内行为复现、客户端截图、真人听测或完整 GTNH / Java 17 专项。
这些初审构建仅证明当时源码可构建。后续修复和必要原生专项见上表，不证明两端全系统完全等价。

## 第二轮续查（2026-12-07，43f871a）

本轮以干净本端 `43f871a` 为基线，继续对照只读锁定上游
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。上一轮 AUD-01–09 不重复计入；
本轮聚焦网络交互、熔炉背包、妖精属性 / 尺寸和客户端身体 / 并行动画。
既定放弃项、平台差异和历史验收边界继续保留，不据局部审查声明全系统完全等价。

| 条目 | 初查差异 | 阶段 | 处理 |
|---|---|---|---|
| AUD-10 | 从任意女仆页切换任务都强制打开任务配置页，关闭后的请求也会重开 | P4 | 已修复；TESTING.md 第 323 节 |
| AUD-11 | 熔炉背包不向女仆结算烧成经验，原生输出槽反而向玩家发经验球 | P3 | 已修复；TESTING.md 第 324 节 |
| AUD-12 | 妖精缺少上游基础 1 点护甲 | P3 | 已修复；TESTING.md 第 325 节 |
| AUD-13 | 幼年妖精仅缩放外观，碰撞尺寸 / 眼高未同步缩小 | P3 | 已修复；TESTING.md 第 325 节 |
| AUD-14 | 女仆自定义身体渲染绕过隐身判断 | P5 | 已修复；TESTING.md 第 326 节 |
| AUD-15 | 所有模型的 parallel3 均被头盔占用条件停止 | P5 | 已修复；TESTING.md 第 326 节 |

AUD-10 的上游依据是 `network/message/MaidTaskMessage.java`：仅当当前菜单为
`TaskConfigContainer` 时重新打开任务配置。本端 `network/MaidTaskMessageHandler.java`
原本在任意接受请求后无条件 `openGui`，而 `gui/AbstractMaidContainerGui.java`
的通用任务按钮可由多个页面触发。修复保留服务端任务 / 权限判定，仅限制页面重建条件。

AUD-11 的上游 `entity/backpack/data/FurnaceBackpackData.java:133–140,163–169`
在 burn 成功后把配方 XP 的整数部分与分数概率进位记入女仆。本端对应
`entity/backpack/BackpackFurnace.java` 初审只调用 `smeltItem`，且
`gui/MaidBackpackContainer.java` 使用 1.7.10 `SlotFurnace` 向取货玩家发经验球。
实际入口为已装备炉背包女仆的服务端 `onLivingUpdate`；不是未使用的辅助类。
本端改为完成烧成即记女仆 XP，专用结果槽保留原生物品 / Forge / 成就回调并省去玩家 XP。
已通过本地官方 1.20.1 字节码核对：现代 FurnaceResultSlot 只对 AbstractFurnaceBlockEntity
库存支付 XP，上游的 SimpleContainer 不满足，不能因同样使用原生结果槽就推断两端相同。

AUD-12 / AUD-13：上游 `entity/monster/EntityFairy.java:75–80` 声明基础 ARMOR=1，
`:119–124,238–245` 在幼年同步状态变化时刷新尺寸、返回 0.75 scale 并降低眼高 0.1。
本端初审只有 0.6×1.5 的固定尺寸和 watcher 标记，没有自然护甲、尺寸 hook 或眼高覆写。
本地官方现代 LivingEntity / Entity 字节码确认 getDimensions 读取 getScale，眼高使用已缩放高度×0.85，
故幼年目标为 0.45×1.125、眼高 0.85625；成年保持 0.6×1.5、眼高 1.275。
本端 DataWatcher 两条更新路径均调用 `func_145781_i`，可覆盖设置、NBT 和客户端初次 / 后续 metadata。
适配使用真实 `setSize` 更新尺寸分类并重建居中 AABB，事先写目标 width 避开原生增宽 moveEntity 副作用。
基础护甲通过 `getTotalArmorValue` 加 1，不借用僵尸专属 20 点封顶；旧版减伤公式仍属平台差异。
既有视觉缩放独立保留，不是此前放弃的女仆游泳碰撞箱功能。

AUD-14：本端 `client/renderer/entity/RenderMaid.java` 覆写 doRender / renderAppearance，
绕过 RendererLivingEntity 的隐身判断，无条件绘制身体网格；背包、背部物品和气泡另有隐身条件。
上游 `EntityMaidRenderer` 的 Gecko 分支通过 `GeoReplacedEntityRenderer.java:204–217`
按本地可见性控制身体，装备层仍独立；旧模型继承原生隐身流程。
本端按目标 `RendererLivingEntity.java:303–330` 恢复正常 / 本地可见半透明 0.15 / 完全隐藏三分支，
仅控制身体网格，保持骨骼和装备层遍历。顶点缓存新增 alpha 重载，旧入口仍为 1；
每个半透明 mesh 的 blend、depth-write、alpha-test 和当前色局部恢复。
不引入目标平台不存在的现代轮廓渲染，也不声称 Gecko 上游自身采用相同半透明分支。

AUD-15：本端 `client/animation/MaidAnimatable.java` 初审把所有模型 parallel3 都附加
“头槽非空则 STOP”的旧酒狐特判；上游 `client/entity/GeckoMaidEntity.java:75–79`
将全部 parallel0..7 绑定通用 predicateParallel。随附 geckolib:hailuo_new_year 的
`animation/hailuo.main.animation.json:5197–5218` 用 parallel3 驱动 EarRight / EarLeft，
戴头盔会因此丢掉耳部动画。酒狐 Mask 由 parallel3 隐藏，后续 head:default 条件动画设置为显示，
不需要全模型统一 STOP。已恢复通用控制器，旧 TODO 的酒狐特判仅作为历史实现记录。

第二轮六项均已完成，生产提交依次为 `cfb432c`、`93fec55`、`c8c370d`、`8c76f14`。
干净生产提交上的标准完整构建和最终 JAR 检查通过，五个原生专项 PASS；
收尾产物、校验值及适用边界见 `TESTING.md` 第 327 节。
