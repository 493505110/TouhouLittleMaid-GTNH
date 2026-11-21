# 移植待办（canonical backlog）

规则：任何发现的 API 降级、依赖缺失、行为差异都记录在这里，并标注阶段。
完成的条目不删除，改为 `[x]` 并备注验证方式。

## 任务系统

- [x] P1 骨架：`api/task/IMaidTask`（1.7.10 返回 `EntityAIBase` 而非
      Brain behavior）、`task/MaidTaskManager`、idle / follow 两个任务、
      任务 id 存 NBT（`MaidTask`）
- [x] 任务 id 用 DataWatcher 18 同步到客户端；GUI 显示并可切换
      follow_owner / idle（自动冒烟：follow 1.56 → idle 14.34 →
      恢复 1.72，客户端显示 idle）
- [ ] 上游 `TaskManager` 的归属/等级/图标等元数据
- [x] 拾取任务 `touhou_little_maid:pickup`：搜索 8 格内掉落物、寻路
      拾取并入背包（自动冒烟：苹果 x3 进入背包，掉落物消失）
- [x] 火把任务 `touhou_little_maid:torch`：扫描 8 格内光照 <8 的地面，
      寻路并消耗主手/背包火把放置（自动冒烟：黑暗房间放置 1 个，
      主手 16→15）
- [x] 战斗任务 `touhou_little_maid:attack`：8 格内最近 `IMob`，追至 2 格
      内每 20 tick 攻击（自动冒烟：僵尸 20→0，女仆受 9 伤）
- [x] 剪羊毛任务 `touhou_little_maid:shears`：8 格内未剪的羊，消耗
      主手/背包剪刀（自动冒烟：羊毛 x2、剪刀耐久 1）
- [x] 挤奶任务 `touhou_little_maid:milk`：8 格内的牛，消耗空桶产出
      牛奶桶（自动冒烟：2 桶牛奶）
- [x] 喂食任务 `touhou_little_maid:feed_owner`：主人饥饿时走到身边，
      消耗背包食物（自动冒烟：饥饿 6→16，面包 2→0）
- [x] P3 农场任务族：`api/task/IFarmTask`（1.7.10 用原始坐标替代上游
      `BlockPos`/`BlockState`，位置始终指作物方块本身）+ 通用
      `EntityAIMaidFarm`（8 格水平 / ±2 垂直扫描、寻路、产物入背包）：
      - [x] 普通耕作 `farm`（`TaskNormalFarm`）：成熟 `BlockCrops`（meta 7）
            收获后 age 归零；主手持锄头时切换为毁灭模式（连根拔起，作物
            本体手动补齐）。自动冒烟：再生模式小麦 → age 0 且入包；毁灭
            模式方块移除且小麦 +1
      - [x] 甘蔗 `sugar_cane`（`TaskSugarCane`）：要求两格甘蔗 + 草/泥土/沙
            底座；种植要求底座同层相邻有水（上游 tag/fluid 检查改用显式
            `Material.water`）。自动冒烟：收获 1 个、补种成功
      - [x] 西瓜/南瓜 `melon`（`TaskMelon`）：相邻 `BlockStem` metadata 7
            视为成熟；主手带丝触时掉瓜方块本身。自动冒烟：西瓜 → 西瓜片
      - [x] 可可 `cocoa`（`TaskCocoa`）：metadata 为 `age << 2 | facing`，
            age >= 2 成熟；种植要求相邻丛林木（`Blocks.log` variant 3），
            朝向 metadata 指向木头。自动冒烟：收获可可豆、种下新可可
      - [x] 花草 `grass`（`TaskGrass`）：`tallgrass`（排除 meta 0 枯灌木）、
            `BlockFlower`、`double_plant` 下半；双格同时移除上下两格。
            自动冒烟：三类植物全部清空
      上述 8 个阶段在同一次自动冒烟中全部通过（小背包 + 高空平台场景）。
- [x] home/pick/ride 状态按钮渲染：上游
      `StateSwitchingButton.initTextureValues(u, v, pressedUOffset,
      hoverVOffset, tex)` 是按下态偏移 U（+21）、悬停态偏移 V（+21）。
      移植曾把按下态写成 V 偏移，导致 home/pick/ride 启用后仍显示灰色
      未启用帧；已按上游改回（home 启用显示彩色房子）。
- [x] 跟随对齐上游：上游没有 `follow_owner` 任务，
      `MaidFollowOwnerTask` 常驻在 `Activity.CORE`（优先级 3），任务只属于
      IDLE/WORK/REST activity。移植已删除 `TaskFollowOwner`，默认任务改为
      `TaskIdle`，跟随 AI 常驻优先级 3、任务 AI 优先级 4；旧存档里的
      `follow_owner` 回退为 idle。
- [x] home 模式与跟随：常驻 `EntityAIMaidFollowOwner` 的
      `shouldExecute`/`continueExecuting` 都检查 `isHomeMode()`，
      跟随途中打开 home 会立即停止。
- [ ] home 模式的“家”语义未移植：上游 `handleHome` 开启时校验日程点
      （维度 / 32 格距离）并 `SchedulePos.setHomeModeEnable` 记录家位置、
      按 `restrictTo` 限制活动范围，关闭时恢复 `MAID_NON_HOME_RANGE`。
      移植目前只有 `FLAG_HOME` 布尔（仅抑制跟随），女仆仍可能被
      `EntityAIWander` 带到离家较远处。

发现（P3）：

- [x] `EntityCreature` 不注册 `attackDamage` 属性，`getEntityAttribute`
      返回 null 会 NPE；需先 `getAttributeMap().registerAttribute(...)`。
- [x] **`EntityLivingBase.attackEntityAsMob` 在 1.7.10 是空实现**
      （`setLastAttacker` 后直接 `return false`），真正伤害逻辑在
      `EntityMob`。非 `EntityMob` 的生物必须自己重写。
- [x] **1.7.10 `BlockCrops#getDrops` 只返回种子**，作物本身由
      `BlockCrops#harvestBlock` 额外生成，没有 1.20 的战利品表。女仆收获要
      手动补上 `wheat` / `carrot` / `potato` 产物（`EntityAIMaidFarm`
      `getCropProduce`）；同类方块若以后接入，需要各自补映射。
- [x] 1.7.10 没有 `BlockState` / `CropBlock#isMaxAge`：成熟度用
      `BlockCrops` 的 metadata（7 = 成熟）；种子判定用 `IPlantable`，
      土壤用 `Block#canSustainPlant(..., ForgeDirection.UP, plantable)`。
- [x] 1.7.10 作物方块的支撑要求：`BlockStem` 只能种在 farmland，放在其他
      方块上会被随机刻移除；`BlockTallGrass` / `BlockFlower` /
      `BlockDoublePlant` 需要 grass/dirt/farmland。测试场景若放在石头上，
      植物会自己消失。
- [x] 1.7.10 的 `BlockCocoa` metadata 是 `age << 2 | facing`（`age` 为
      `(meta & 12) >> 2`，`facing` 为 `meta & 3` 且指向附着的原木），
      `BlockStem` 的 metadata 只有 age，没有 1.8+ 的 attached 朝向。
- [x] 集成服务器冒烟的三个前置条件：`WorldServer#updateEntities` 在没有
      玩家时前 1200 tick 跳过实体 tick；`World#updateEntity` 要求实体周围
      32 格 chunk 已加载；`Minecraft#launchIntegratedServer` 传入
      `null` `WorldSettings` 会 NPE。测试场景必须建在玩家附近并等待玩家加入。

## P0 — 脚手架

- [ ] 构建通过：`gradlew.bat build`
- [ ] GTNH 2.9.0 加载测试：日志出现 preInit，无 ClassNotFound / NoSuchMethod
- [ ] 确认 GTNHLib 0.11.54 的 `blockpos.BlockPos` 可用
- [ ] 确认 jvmDowngrader 产物主类为 Java 8 字节码、MR 21/25 存在
- [ ] 精简测试实例搭建（见 docs/TESTING.md）

## 资源与依赖

- [ ] `compat/` 152 个上游类逐项分类：保留 / 重写 / 删除（Curios、Jade、TOP、
      Patchouli、JEI、REI、EMI、Cloth Config、KubeJS、Create、TConstruct、
      Sophisticated Backpacks、Travelers Backpack、Aquaculture、SlashBlade、
      Iron Chests、Immersive Melodies、Simple Hats、Domestication Innovation、
      Farmer's Delight、Inventory Profiles Next、Ponder）
- [ ] 25 个上游 Mixin：确认目标类，在 1.7.10 是否仍需 mixin；不需要则删除
- [ ] 上游两个 `.js`（datagen/资源）处理
- [x] 445 个 ogg 转换为 1.7.10 `sounds.json` + 字符串音效注册
      （两个内置语音包共 435 个 ogg 已入包，生成 57 个
      `maid.<pack>.<category>.<event>` 事件、2111 个变体；上游
      `reuseSounds` 回退已实现；生成脚本 `scripts/gen-sounds-json.py`。
      剩余 10 个 block/entity/item/ui ogg 随对应功能接入）
- [x] 语音包运行时切换：`DATA_SOUND_PACK` DataWatcher 同步 + NBT、`MaidSoundPackMessage`
      服务端校验、`GuiMaidSound` 选择与试听
- [x] 声音频率生效：服务端 `EntityMaid.playSound` 按单女仆 `soundFrequency`
      × 全局 `globalMaidSoundFrequency` 概率丢弃
- [x] `SoundUtil` 环境/战斗音效：morning/night/rain/snow/cold/hot/find_target
      （空语音包事件按 `EMPTY_FALLBACKS` 回退，避免 1.7.10 未注册名刷日志）
- [ ] 尚未接线的声音：`ai.item_get`（拾取）、`ai.game_win` / `ai.game_lost`
      （小游戏）、`other.credit`（语音包说明）、`MaidPlaySoundEvent` 扩展 API
- [ ] 848 个 json：blockstates / item models / loot / recipes / tags 分类转换

## 实体 / AI

- [ ] `EntityMaid` 123 KB 主类拆分
- [ ] `DataWatcher` 替代 `EntityDataManager`
- [ ] 1.7.10 `EntityTameable` / `EntityCreature` 基类适配
- [x] 轻量 Brain：`entity/ai/brain/MaidBrain` 按 `MaidSchedule` 在
      WORK / IDLE / REST 间切换，工作日历对齐上游（DAY 0–12000 工作、
      12000–16000 娱乐、16000–24000 休息；NIGHT 与 ALL 同上游）。任务 AI
      只在 WORK activity 注册，切出时 `removeTask`。自动冒烟通过：
      WORK 捡苹果 → REST 不捡 → 回 WORK 继续捡。
- [x] PANIC：受伤后 100 tick 内切 `PANIC`，`EntityAIMaidPanic` 远离攻击者
      （或最近 `IMob`），结束自动回到日程 activity。`IMaidTask#enablePanic`
      默认 true。自动冒烟：PANIC 期间距离 4.71 → 13.21，结束后恢复 WORK
      并完成拾取。
- [ ] 完整 Brain 运行时：上游的 Memory / Sensor / `BehaviorControl` 组合、
      `MaidRunOne`（Beg/HomeMeal/Joy/StealEdible）、`MaidBedTask` 休息行为、
      `MaidInteractWithDoor` 等 CORE 行为仍未移植；当前 CORE 仍是
      `EntityAIBase`（swim / sit / follow / panic）。
- [ ] RIDE_IDLE / RIDE_WORK / RIDE_REST activity 已建模但未激活（骑乘系统未移植）。
- [ ] `MaidSchedule` 的“家”位置限制仍只抑制跟随（见任务系统条目）。
- [ ] 寻路：`PathNavigateGround`、开门、跨维度跟随
- [x] 女仆背包数据层：`MaidInventory implements IInventory`，6 装备槽
      （主手/副手/头/胸/腿/脚）+ 27 背包格，NBT 往返，死亡掉落
- [x] 背包 GUI 槽位：ModularUI2 `ItemSlot` + `InventoryItemHandler`
      （`IInventory` → `IItemHandlerModifiable`）+ 玩家背包；容器 63 槽
      （玩家 36 + 女仆 27）冒烟通过
- [ ] 装备渲染（P5）

发现（P1）：

- [x] **致命：`EntityLiving.isAIEnabled()` 默认返回 `false`，`EntityCreature`
  不重写。** 自定义生物必须重写为 `true`，否则 `EntityAIBase` 任务永远不会
  被 tick（`onLivingUpdate` 走 `updateEntityActionState` 旧 AI），表现为
  “女仆不跟随、不游走”。已修复并用自动冒烟验证：玩家传送 10 格外后女仆
  追到 1.57 格并稳定。
- [x] 1.7.10 `EntityAISit` 不能直接复用：它把"已命令坐下"存成私有
      `isSitting` 字段（无 getter），`EntityAITasks.canUse` 一旦让该任务
      持续执行，就会永久阻塞优先级更低的移动任务。坐下状态改为直接读写
      `EntityTameable` 的 DataWatcher 标志，并用自己的 `EntityAIMaidSit`。
- [x] 1.7.10 `EntityAITasks` 每 3 tick 才检查新任务（`tickRate = 3`），
      任务切换最多有 2 tick 延迟，属正常行为。
- [x] 1.7.10 `PathNavigate` 在无路径时不会自动重算；follow 任务必须在
      `noPath()` 时主动 `tryMoveToEntityLiving`。

## 渲染 / 模型

- [x] **动画运行时改为上游 GeckoLib 4（vendored）**：从
      `ref/upstream-1.20` 复制 `geckolib3`（178 文件）、`molang/runtime`
      （36 文件）与 `client/animation/gecko/molang`；包名改为
      `com.github.tartaricacid.touhoulittlemaid.geckolib4`。3.x 的
      `com.eliotlash` / `net.geckominecraft` / `GeckoLibConfig` 已删除。
- [x] 1.7.10 兼容层：`Mth`、`Direction`、`Vec3`、`PoseStack`（JOML 矩阵
      栈）；实体渲染用 GL11 + Tessellator。mclib 19 与 Jackson shade。
- [x] 资源加载：`MaidAssetLoader` 用上游 `Converter` / `GeoBuilder` /
      `JsonAnimationUtils` 把 winefox 模型与动画放进 `GeckoLibCache`；
      冒烟确认加载成功。资源路径仍是 `geo/**` 与 `animations/**`。
- [x] 动画包装：`MaidAnimatable extends AnimatableEntity<EntityMaid>`，
      控制器命名对齐上游（`main`、`hold_mainhand/offhand`、`swing`、`use`、
      `misc`、`passenger`、`pre_parallel0-7`、`parallel0-7`、
      `head/chest/legs/feet`）。winefox 的面具（`Mask`）与四足形态（`FOX`）
      通过 scale 0 隐藏；`parallel3` 在头部槽有物品时停止。
- [x] 优先级状态机：新增 `client/animation/gecko/{Priority,AnimationState,
      AnimationRegister,AnimationManager}`，复刻上游 5 级优先级表
      （death/swim/ladder_up/stillness/down/joy/boat/chair/sit/swim_stand/
      attacked/jump/run/walk/idle），按优先级取第一个动画存在且 predicate
      命中的状态。
      - **降级**：1.7.10 无 `Pose.SLEEPING` / `isVisuallySwimming`；
        `sleep` 不注册，`swim` 用 `isInWater() && isSprinting()` 近似。
      - **降级**：1.7.10 只有 `EntityPlayer` 有 item-in-use 状态，
        `use` 控制器保留但无触发；`beg` / `game_win` / `game_lost` /
        `pick_up_snowball` 缺少 begging 标志、棋局记录与动画消息，未注册。
- [x] 条件动画：`client/animation/gecko/condition/*` 复刻
      `ConditionManager` 与 swing/use/hold/armor/vehicle/passenger/chair。
      - **降级**：1.20 item tag → OreDictionary 名（`#` 后缀）；
      - **降级**：`EquipmentSlot` → `MaidInventory` 槽位 +
        head/chest/legs/feet 名称；
      - **降级**：`InteractionHand` → 主手/副手常量（副手读 inventory
        `OFF_HAND` 槽）；
      - **降级**：TAC 条件未移植（GTNH 无 TAC）；
      - **降级**：实体 id 用 `EntityList` 名字归一化（Boat →
        minecraft:boat，Minecart* → minecraft:minecart，EntityHorse →
        minecraft:horse）。
- [x] 默认动画合并：复制上游
      `animation/{maid,chair,tac,iss,im}.animation.json`；
      `MaidAssetLoader` 在模型包动画缺 clip 时用默认文件补齐，再把合并后的
      全部 clip 名注册进 `ConditionManager`（等价上游
      `GeckoModelLoader#registerMaidAnimations`）。
- [x] 模型包加载（4.x）：`client/resource/MaidModelPacks` 扫描
      `<gameDir>/tlm_custom_pack` 的文件夹与 zip，读取
      `assets/<domain>/maid_model.json`，加载 Gecko geo、合并动画、上传
      贴图（`FilePackTexture` / `ByteArrayTexture`），条目并入皮肤选择列表。
      - 冒烟：上游 `tlm_custom_pack` 的 geckolib 包（27 个模型）加载为
        32 个条目；`geckolib:winefox_blue` 的 geo / 动画 / 自定义纹理
        切换后渲染正确。
      - **降级**：只处理 `is_gecko` 条目，legacy JS 模型跳过；
      - **降级**：无模型包分页、搜索、图标动画、详情页；条目名显示
        `model_id`（包内 lang 未加载）；
      - **降级**：手办 / 雕像 / 模型切换器仍只列内置皮肤。
- [x] 手持物品 / 头部 layer：`RenderMaid` 在骨骼矩阵内绘制主/副手物品
      （`RightHandLocator` / `LeftHandLocator`，`ItemRenderer`）与 head 槽
      方块（`ItemSkull` 走 `TileEntitySkullRenderer`，`ItemBlock` 走
      `ItemRenderer`，等价上游 `GeckoLayerMaidBipedHead`）。
      **上游 Gecko layer 本身不渲染普通头盔/胸甲/腿甲**，可见护甲由模型包的
      条件动画（如 `head:default`）表达；移植遵循这一点。
      - 冒烟：骷髅头与铁剑均正确显示在头/右手；骷髅头按 Gecko 头部 pivot
        上移 0.3 格校准。
      - **降级**：未移植背包 / 背物品 / 横幅 layer，也未做 locator 的额外
        手部偏移；不同模型的头部高度仍需逐包微调。
- [x] 硬编码动画：`SwimAnimation` 的游泳倾斜在 `RenderMaid` 中实现；
      `TridentAnimation` 不适用（1.7.10 无三叉戟）。
- [x] 头部跟踪：与上游一致。`RenderMaid` 按
      `GeoReplacedEntityRenderer#render` 填充 `EntityModelData`：
      body/head/pitch 逐一插值，`netHeadYaw` 先 `wrapDegrees` 再 clamp
      到 ±85° 后取负，`headPitch` 直接取负；`MaidAnimatable#updateHead`
      与 `GeckoMaidEntity#updateHead` 相同，把两者加到动画头部旋转上。
      - **降级**：1.7.10 的 `renderYawOffset` 会朝移动方向漂移且不同步，
        用它当身体朝向会让站着的女仆整个转身；改用 `rotationYaw`（身体）
        与 `rotationYawHead`（头）代替上游的 `yBodyRot`/`yHeadRot`。
      - **降级**：未移植上游 `shouldRiderSit` 的载具分支（1.7.10 的
        `EntitySit` 每 tick 把女仆 `rotationYawHead` 固定为座位朝向）。
      - **降级**：1.7.10 客户端不跑 AI（`EntityLivingBase.isClientWorld()`
        在服务端才为 true），头部朝向只靠 `S19PacketEntityHeadLook` 同步；
        `EntityTrackerEntry` 仅在服务端值变化 ≥ 4/256 圈（约 5.6°）时发包，
        且客户端直接赋值，转头呈阶梯状。`EntityMaid#setRotationYawHead`
        在客户端改为记录目标，`onLivingUpdate` 按 `EntityLookHelper` /
        `LookControl` 的 10°/tick 逐 tick 逼近，渲染端再用
        `prevRotationYawHead` 插值，与上游客户端自跑 look control 的
        平滑度一致。
      - 冒烟（客户端强制渲染一帧后读骨骼）：相对 yaw 180° → 头部
        85°（clamp 生效）；pitch -40°（抬头）→ 头部 X +40°，pitch +40°
        （低头）→ 头部 X -40°，与上游公式一致。手动冒烟：女仆面朝南、
        玩家站在东侧时，身体保持朝南，只有头转向玩家。
- [x] 1.7.10 渲染：`RenderMaid` 遍历 `AnimatedGeoBone` / `GeoMesh`；
      `render_entity_scale` 按模型条目应用（内置 0.65）；骨骼
      pivot/position 仍是 Bedrock 像素，渲染时乘 0.0625。冒烟确认约
      1.6–1.7 格。
- [x] 装备同步（`MaidEquipmentMessage`，包 id 5，CLIENT）保留。
- [x] 常量 clip（winefox sit / head:default 无 `animation_length`）在 4.x
      下能正常循环；自动冒烟确认 sit 与 head:default 持续生效。
- [ ] 皮肤选择面板预览图标 / 模型包图标
- [ ] `inner/` 旧版 `ModelRenderer` 动画与 `CustomJsAnimationManger`
      未移植（1.7.10 只渲染 Gecko 模型；JS 动画需 Rhino，不在依赖内）

## GUI / 网络

- [ ] SimpleNetworkWrapper 兼容层
- [ ] 58 个上游 network 类降级
- [ ] ModularUI2 主界面 / 任务 / 配置 / 模型 / 音效
- [ ] `MenuProvider` → `IGuiHandler` + `Container`
- [x] **GUI 改用 1.7.10 原版 `GuiContainer` + `Container` + `IGuiHandler`**：
      ModularUI2 的 `ModularPanel` 主题底板无法可靠关闭（`disableThemeBackground`
      需配合 `disableHoverThemeBackground`，且仍会画默认面板），自定义纹理被
      整块 `#C6C6C6` 覆盖。原版 `drawTexturedModalRect` 与上游 1.20 的
      `blit` 等价，背景与槽位位置可直接照搬。
- [x] 女仆主界面按 1.20 `AbstractMaidContainerGui` 逐项复刻：
      256×256 `maid_gui_main.png`、顶部三页签（main / task_config /
      maid_config）、角色预览（`GuiInventory.func_147046_a` + scissor 67×95 +
      鼠标跟随）、血/甲/经验/好感四条、任务切换按钮 + 12 项任务列表
      （翻页/关闭/滚轮/页码）、home/pick/ride 三态按钮、日程按钮、
      当前任务图标+名称、装备/背包槽（玩家背包 x=88 与上游一致）、
      按钮 tooltip
      （自动冒烟：依次打开 GuiMaid → GuiMaidTaskConfig → GuiMaidConfig →
      重开 GuiMaid → 点击任务列表 → GuiMaidSkin → GuiMaidSound，全部
      `instanceof` 断言通过后正常退出）
- [x] 女仆配置页 8 项：show_backpack / show_back_item / show_chat_bubble /
      sound_frequency / pick_type / open_door / open_fence_gate /
      active_climbing，值与上游 `MaidConfigManager` 默认一致，走
      `MaidConfigMessage` 同步
- [x] 任务配置页：上游 `DefaultMaidTaskConfigGui` 的 `default_task_config.png`
      + 提示文本；点击任务后服务端按上游行为切到该页
- [x] 皮肤页：`skin_select.png` / `skin_select_side.png`，左侧鼠标跟随预览、
      15×24 皮肤格（20/30 间距）、关闭按钮；五套内置 winefox 皮肤可切换
      （简化：无模型包分页/搜索，因为移植只有内置皮肤）
- [x] 音效页：上游两栏深色布局 + 默认语音包列表（移植无自定义语音包加载器）
- [ ] 侧边页签（任务书 / 全局配置）依赖 Patchouli 与 Cloth Config，
      GTNH 没有；不渲染，避免出现不可用按钮
- [ ] 模型下载按钮 `MaidDownloadButton` 依赖上游模型下载服务；1.7.10 无该
      后端，暂不渲染，避免出现不可用按钮
- [ ] 上游背包页（27 格大背包）通过背包物品打开，待物品系统落地后补
- [x] 女仆槽位底图：1.7.10 的 `Slot` 不画底，改用原版 `generic_54.png`
      的 18×18 格；最后一格背包槽画 `empty_back_show_slot.png` 箭头
- [ ] 上游 `getNoItemIcon` 的空槽物品轮廓（`empty_slot_helm/chest/legs/
      boots/sword/shield`）在 1.7.10 客户端不存在；先用原版格子替代
- [ ] 上游皮肤页的模型包分页、搜索框、详情页、图标缓存

发现（P4）：

- [x] `DataWatcher.addObject(id, expr)` 用对象类型决定同步类型。`byte | byte`
  在 Java 里提升为 `int`，会把 19 号（flags）注册成 Integer，
  随后 `getWatchableObjectByte` 抛 `ClassCastException`。必须写
  `(byte) (FLAG_A | FLAG_B)`。
- [x] 1.7.10 没有 `Minecraft#getRenderItem()`；`GuiScreen` 提供
  `protected static RenderItem itemRender`，GUI 直接用它。
- [x] 1.7.10 `EntityTameable` 的 owner 判断是 `func_152114_e(EntityLivingBase)`，
  没有 `isOwner`。已封装为 `EntityMaid#isOwnedBy`。
- [x] `GuiContainer.drawScreen` 的绘制顺序是
  背景 → `super.drawScreen`（按钮）→ 槽位物品 → foreground。
  按钮因此画在物品**下面**；GUI 文本/任务图标放 foreground 才能压在
  物品与按钮之上。
- [x] `GuiInventory.func_147046_a(int x, int y, int scale, float rotX, float
  rotY, EntityLivingBase)` 是 1.7.10 的
  `renderEntityInInventoryFollowsMouse`；配合 `ScaledResolution` +
  `GL11.glScissor` 得到上游同样的裁剪预览。
- [x] ModularUI2 2.4.1 接入：实体实现 `IGuiHolder<EntityGuiData>`，
      `EntityGuiFactory.INSTANCE.open` 打开面板；服务端动作走
      `InteractionSyncHandler`。已加入 `required-after:modularui2`。

## 方块 / 物品

- [x] 物品 A 组：`sanae_gohei`、`extinguisher`、`favorability_tool_add/reduce/full`、
      `kappa_compass`、`monster_list`、`entity_id_copy`、`owner_conversion_tool`
      - `kappa_compass`：1.7.10 无 `Activity`，点位键改为 `work`/`idle`/`rest`，
        维度由 `ResourceLocation` 降为 `int`；写入女仆依赖新增的
        `EntityMaid` 日程坐标（NBT `MaidSchedulePos`）
      - `entity_id_copy`：物品交互只在服务端执行，改为聊天栏输出注册名，无剪贴板
      - `owner_conversion_tool`：上游 `tameMaid` 的 NTR 分支移到
        `EntityMaid#interact`（非主人右键转让）
      - 音效：上游 `InitSounds.COMPASS_POINT` 未注册，暂用原版 `random.orb`
- [x] 背包 C 组：`maid_backpack_small/middle/big`、`crafting_table_backpack`、
      `ender_chest_backpack`、`furnace_backpack`、`tank_backpack`
      - `api/backpack/IMaidBackpack` + `entity/backpack/BackpackManager` +
        `item/BackpackLevel`；右键女仆装备、剪刀取下，换背包时归还旧背包
      - 女仆物品栏物理仍为 33 槽（6 装备 + 27 背包）；容量按背包类型限制
        （上游大背包 36 槽 → 本移植 33），超出容量的物品在换/取背包时掉落
      - `tank_backpack` 的流体数据（上游 `TankBackpackData`）未移植，
        tooltip 暂显示“空”
- [x] 物品 B 组（纯物品）：`chair_show`、`substitute_jizo`、`trumpet`
      - 1.7.10 `Entity` 没有 `setEntityInvulnerable`；`EntityMaid` 增加
        `maidInvulnerable` 标志并覆盖 `isEntityInvulnerable`
      - `trumpet`：无物品冷却与 `MaidWorldData`，只能召回已加载区块内的女仆，
        不提示未加载数量
- [x] 方块基础切片（`BlockJoy` 家族）：`keyboard`、`bookshelf`、`computer`
      - `block/BlockJoy` + `tileentity/TileEntityJoy` + `entity/item/EntitySit`；
        `block/ModBlocks` 用 `GameRegistry` 注册方块、`ItemBlock` 与 TileEntity
      - 上游 `BlockState` 属性改为 metadata：0=north、1=south、2=west、3=east；
        放置时按玩家朝向取反
      - 右键空手生成 `EntitySit` 并让玩家骑乘；方块被破坏时移除座椅实体；
        无乘客 10 tick 后座椅自动消失
      - 渲染：`StaticGeoModelLoader` / `StaticGeoModelRenderer` 复用 vendored
        GeckoLib 4 几何解析器加载上游 bedrock 模型（`models/bedrock/block/*`），
        方块本体 `getRenderType() = -1`，由 TESR 绘制
      - 物品栏：这些方块的 `ItemBlock` 通过 `GeoBlockItemRenderer`
        （`IItemRenderer`）绘制 `textures/items/<name>.png` 2D 图标，
        不再依赖方块本体模型
      - 旧格式：`LegacyGeoConverter` 把 `format_version 1.10.0`
        （`geometry.model`）转换为 1.12 结构，供 chair 模型包使用
      - **降级 2**：上游 `EntitySit` 用 `Activity` 判断女仆该不该起身；1.7.10
        无 Brain，女仆自动落座/起身待任务系统接入，目前只支持玩家坐
      - **降级 3**：上游按类型 20 分钟冷却加好感；本移植每次坐下加 2 点
- [x] `chair`（椅子，实体 + 物品）
      - `ItemChair` 右击方块放置 `EntityChair`；潜行右击回收；Shift 左击破坏
        （仅 owner 或无人拥有时可破坏）；朝向按 45° 取整
      - 实体数据经 1.7.10 dataWatcher 同步：模型 ID、坐高、可骑乘、无重力、
        owner；NBT 持久化
      - 渲染：`ChairModelLoader` 读取内置 `maid_chair.json`（33 个模型），
        按 modelId 加载 `models/entity/<id>.json` 与 `textures/entity/<id>.png`；
        `mounted_height` 按上游 `(v-3)*0.0625` 转换
      - **降级 1**：只内置默认 chair 模型包（未做资源包扫描/模型图标缓存/
        动画）；模型加载失败回退占位盒体
      - 潜行右击打开 `GuiChair`（每页 8 个模型 + 翻页），点击发送
        `ChairModelMessage`（网络 id 6，SERVER）；服务端校验 owner/距离后
        更新实体 dataWatcher，客户端立即换模型
      - 创造栏按内置 `maid_chair.json` 填充全部 33 个椅子模型
        （`ItemChair#getSubItems` 从 jar 内 manifest 读取，服务端同样可用）
      - **降级 4**：女仆自动落座（`pushEntities`）待 AI；`canRide`/`noGravity`
        标志已保留
- [x] `scarecrow`（麻石狐像，双格方块）
      - metadata 编码：bit 3 = 上半，低 2 位 = 朝向；放置时一起放上半，
        空间不足则回退并掉落；破坏任一半移除另一半且不重复掉落
      - 上游用 POI 阻止妖精女仆生成；1.7.10 无 `PoiManager`，妖精女仆也
        未移植，当前仅提供放置/碰撞/装饰功能
      - 上半碰撞箱按朝向旋转，本移植统一为一个盒子（视觉模型同样占位）
- [x] `maid_bed`（女仆床）
      - 双格方块，metadata 编码：bit 3 = 头，bit 2 = 占用，低 2 位 = 朝向；
        放置时生成头部，空间不足回退并掉落
      - 染料右键改色（白/黑/黄/蓝/绿/紫/粉），颜色存于 `TileEntityMaidBed`
        的 `BedColor`（上游 `DyeColor` → 1.7.10 染料 metadata）
      - 掉落物通过 `dropBlockAsItemWithChance` 写入颜色 NBT，物品 tooltip 显示颜色
      - 渲染：TESR 按颜色加载 `maid_bed/<color>` bedrock 模型与纹理
        （白/黑/黄/蓝/绿/紫/粉），复刻上游变换
      - **降级 2**：女仆睡觉（`MaidBedTask`）依赖 Brain/POI 与 `startSleeping`，
        本切片只提供方块本身；`OCCUPIED` 位保留给后续睡觉任务
- [x] `snack_cabinet`（零食柜）
      - `BlockContainer` + `TileEntitySnackCabinet`（`IInventory`，27 槽）；
        上游用 `ChestMenu.threeRows`，本移植直接复用原版 `ContainerChest` /
        `GuiChest`，GUI id 为 `MaidGuiHandler.SNACK_CABINET`
      - 朝向存 metadata；在上表面手持方块物品时不打开 GUI；破坏时掉落内容物；
        支持铁砧自定义名称
      - **降级**：上游 `TYPE` 属性（依据上方方块高度切换模型）只影响渲染，
        当前整体渲染同一模型；女仆食用/放置食物方块的行为待 AI
- [x] P 点系统：`power_point` 物品、`EntityPowerPoint`、`EntityThrowPowerPoint`
      - 1.7.10 无 Forge capability，玩家 P 点存于 `PlayerPersisted` NBT，
        上限 5；吸收比例 value/100，溢出按上游 4P=1XP 转经验
      - `EntityPowerPoint`：6000 tick 寿命、向 8 格内最近玩家漂移、可被伤害、
        value 经 dataWatcher 同步；渲染按 4×3 sprite sheet 取图标
      - `EntityThrowPowerPoint`：1.7.10 `EntityThrowable`，重力 0.07，
        命中撒出 30–89 点；投掷物用同一 sprite 占位渲染
- [x] `maid_beacon`（神社庭灯）
      - 双格方块：metadata bit 3 = 上半，bit 2 区分 N-S / W-E；上半发光 15
      - `TileEntityMaidBeacon`：每 80 tick 给 8 格内女仆施加效果
        （速度/抗火/力量/抗性/再生），消耗存储；吸收 6 格内 P 点，上限 100，
        存储值随掉落物保存
      - 右键循环效果，潜行右键存入 1 P 点（0.01）
      - **降级**：上游 GUI（效果按钮/存取/溢出开关）→ 聊天栏提示 + 右键循环；
        效果序号不随物品保存；上游作为武器的 3 点攻击力未移植
- [x] `gomoku`（五子棋）
      - 纯 Java 部分直接移植：`api/game/gomoku` 的 `Point`/`Statue`/`AIService`/
        `ZhiZhangAIService`/`GomokuCodec`（Apache 2.0，保留许可头）；`Point` 的
        NBT 方法改为 1.7.10 `NBTTagCompound`，`GomokuCodec` 去掉 commons-lang3
      - 3×3 多方块：metadata 存 `GomokuPart`（0–8），中心块带 `TileEntityGomoku`；
        破坏/爆炸任一块清理整盘且只掉一份物品
      - TE 保存 15×15 棋盘、胜负、回合、落子数、最近落点；落子后用 `S35` 包
        手动广播给同维度玩家
      - 点击格点换算沿用上游 0.1316 格距与各 PART 偏移；TESR 加载
        `gomoku` / `gomoku_piece` bedrock 模型与黑白棋子纹理
      - AI 由服务端以 `NORMAL` 难度计算，搜索前深拷贝棋盘，避免污染真实棋局
      - **降级 1**：女仆对弈任务（`TaskBoardGames`/Brain/胜场段位）未移植，
        玩家始终执黑，AI 固定 NORMAL
      - **降级 2**：无棋盒点击重置（改为潜行右键）；无棋盘朝向/旋转；
        无残局道具与胜负文字渲染
- [x] `cchess` / `wchess`（中国象棋 / 国际象棋）
      - 纯 Java 引擎移植：`api/game/xqwlight`（象棋）与 `api/game/chess`
        （国际象棋），并复制开局库 `book/cchess|wchess/BOOK.DAT`
      - 复用 gomoku 的 3×3 多方块、TE、`S35` 同步模式；棋局以 FEN 保存
      - 玩家执红/白，AI 由服务端 `Search(position, 12).searchMain(300)` 计算；
        搜索在 FEN 副本上进行，避免污染真实棋局
      - 和棋：象棋 60 回合自然限着 / 长打；国际象棋 50 回合 / 三次重复
      - 点击换算沿用上游（象棋 0.304、国际象棋 0.25 格距）；TESR 加载
        `cchess`/`wchess` 棋盘与 `*_pieces` 棋子模型，按棋子类型渲染对应 bone
      - **降级**：女仆对弈任务未接入；棋盘朝向旋转未实现；无残局道具、
        棋子模型与胜负文字；AI 在服务端主线程计算（每步约 300 ms）
- [x] `picnic_basket` / `picnic_mat`（野餐篮 + 5×5 野餐垫）
      - `ItemPicnicBasket` 是野餐垫的 `ItemBlock`：右击空气打开 9 槽食物
        容器（`PicnicBasketContainer` + `GuiPicnicBasket`，槽位 0-8 来自物品
        NBT 的 `Items` 列表），右击方块放置整块垫子
      - 5×5 由 25 个方块组成：metadata bit 3 = 中心，低 2 位为朝向
        （0=N/1=S/2=W/3=E，取玩家朝向的反方向）；每格都有
        `TileEntityPicnicMat` 记录中心坐标，任一格破坏都会回收整块垫子并把
        9 槽内容写回掉落的野餐篮
      - 右键垫子：手持食物放入（每槽最多 64），空手潜行依次取回
      - TESR 只在中心格渲染 `picnic_mat` bedrock 模型；槽 0/1/2 为空时隐藏
        `basketHide`/`breadHide`/`cakeHide` 骨骼；槽 3-8 的食物用
        `RenderItem` 以掉落物形式摆盘，每 10 个食物额外叠一份
      - **降级**：女仆野餐任务（`MaidHomeMealTask`）与四个 `SitIds` 座位
        尚未移植（数据结构保留在 TE）；上游的祭坛配方改为工作台无序合成
        （箱子 + 4 甘蔗 + 白色地毯，1.7.10 无竹子）；槽位 UI 复用原版
        `generic_54.png`
- [x] `broom`（魔理沙的扫帚）
      - `ItemBroom`：右击方块在落点生成 `EntityBroom`（1.375×0.5625，
        接触方块的 `checkNoEntityCollision` 通过才放置）；右击扫帚骑乘；
        攻击（未被骑乘时）掉落本体
      - 飞行控制移植自上游 `PlayerBroomControl`：WASD 水平、鼠标俯仰
        （`-(pitch-10)/360`）控制升降、空格上升、Shift 下降；
        速度按玩家移动速度属性缩放（`(speed-0.1)*2.5+0.1`），
        速度以 25%/tick 插值、无输入时 ×0.75 衰减，另有悬浮正弦晃动
      - 无乘客时施加重力并缓慢下落；骑乘时 `fallDistance` 清零
      - 1.7.10 骑乘输入（`C0CPacketInput`）已由客户端每 tick 同步到
        `EntityPlayerMP.moveStrafing/moveForward/isJumping/isSneaking`，
        因此无需自定义网络包；`isJumping` 通过 AT 公开
        （`public net.minecraft.entity.EntityLivingBase field_70703_bu`）
      - 渲染：`models/bedrock/entity/broom.json` + 同名纹理，按实体
        yaw/俯仰（`pitch/10`）绘制
      - **降级**：1.7.10 实体只有一个 `riddenByEntity`，女仆共乘、
        `BroomControlManager` 扩展 API 与"无女仆不能飞"的限制均未移植；
        自定义名称不复制到实体；原生下马键改为 Shift+空格
- [x] `smart_slab_init/empty/has_maid`（魂符）
      - `AbstractStoreMaidItem` 统一 `MaidInfo` NBT 读写；恢复女仆时走
        `writeToNBT`/`readFromNBT` 往返（1.7.10 无 `EntityType` 反查）
      - `INIT` 生成新女仆并驯服给玩家，`HAS_MAID` 校验 `OwnerUUID` 后释放，
        使用后手中物品替换为 `SMART_SLAB_EMPTY`
      - **降级**：上游祭坛在 `INIT` 魂符上写入 `InitMaidOwner` 锁定，
        1.7.10 没有祭坛发放流程，锁定逻辑仅在 NBT 存在时生效；
        玩家女仆数量上限（`MaidNumCapability`）未移植
- [x] `photo` / `film` / `camera`（胶片、照片、文文的相机）
      - 相机右击或视线命中 8 格内自家女仆时拍成照片（`AxisAlignedBB`
        射线检测），女仆移除、掉落带 NBT 的照片；照片右击地面恢复女仆
      - 女仆死亡时生成 `EntityTombstone`，放入全部背包物品与胶片；
        墓碑仅主人或主人转换工具可打开，取完即销毁
      - `filmToMaid` 供神龛与祭坛 `reborn_maid` 配方复活使用
      - **降级**：相机 3D 第一人称模型未做（用平面图标）；胶片移除了
        `MaidInventory` 标签，避免复活时复制背包物品
- [x] `chisel` / `statue` / `garage_kit`（凿子、雕像、手办）
      - 雕像四种尺寸（TINY 1×1×1 / SMALL 1×2×1 / MIDDLE 2×4×2 /
        BIG 3×6×3），普通方块只存 metadata 的 tiny 位，尺寸/朝向/占用格
        列表/女仆数据放在 `TileEntityStatue`，用 S35 同步
      - 凿子：从最大尺寸开始扫描黏土、从最大到最小尝试放置；1.7.10 无副手，
        改为在玩家背包任意位置找照片
      - TESR 用 `statue_base` bedrock 模型 + 静态 winefox 模型
        （皮肤取自 `MaidInfo.MaidSkin`）
      - 小手办（TINY）下方是火时随机 tick 烘焙为 `garage_kit`；手办渲染
        沿用 `statue_base` + 女仆模型（0.5 缩放）
      - **降级**：雕像/手办的实体渲染改为静态模型（无动画、无 YSM）；
        手办物品栏 3D 预览未做（用方块图标）；刷怪蛋改手办实体未移植
- [x] `wireless_io`（隙间）
      - 物品保存 IO 模式、黑白名单、9 槽过滤列表与绑定坐标；右击任意
        `IInventory` 方块绑定（1.7.10 无 `IChestType`/`ChestManager`），
        右击空气打开 `WirelessIOContainer` + `GuiWirelessIO`
      - 女仆每 100 tick 扫描背包中的隙间，按模式在 32 格内与绑定容器
        双向搬运，过滤列表按物品 + 伤害值匹配；过滤列表上限 1 个/槽
      - **降级**：上游是 Bauble 饰品槽触发，1.7.10 改为"背包中有即可"；
        GUI 用两个文字按钮替代上游纹理开关；槽位配置文件
        （`SlotConfigData`）未实现；箱子打开计数未检查
- [x] `servant_bell` / `red_fox_scroll` / `white_fox_scroll`
      - 仆人铃：右击自家女仆记录 UUID 与名字，长按 100 tick 后松开召回；
        显示名字用金色下划线
      - 红狐卷轴：右键在聊天栏列出已加载区块中玩家名下女仆
        （名字/维度/坐标），潜行右键传送到最近的女仆
      - **降级**：上游 `MaidWorldData`（未加载区块的女仆/墓碑索引）未移植，
        只能找到已加载的女仆；狐符 GUI 未移植；白狐卷轴提示世界索引
        未移植（墓碑实体已实现，但未接入索引）
- [x] `model_switcher`（模型切换器）
      - 方块 + TE 保存绑定女仆 UUID；红石上升沿或普通右击循环切换
        内置皮肤；潜行右击（手持模型切换器物品）重新绑定；破坏时保留
        NBT 数据
      - **降级**：上游的模型/名字/朝向预设列表与编辑 GUI 未移植，改为
        循环 `MaidSkins` 皮肤
- [x] 女仆饰品 ×10（`ultramarine_orb_elixir`、7 种保护饰品、
      `nimble_fabric`、`item_magnet_bauble`、`mute_bauble`）
      - `ItemMaidBauble`（可耐久/普通两种），100% 移植上游 `onInjured` 语义：
        爆炸/火焰/弹射物/魔法/摔落/溺水伤害被对应饰品完全抵消并消耗 1 耐久；
        闪避布取消弹射物伤害并随机传送；绀珠之药在致命伤害时满血复活
      - 物品磁铁每 60 tick 吸引 6 格内掉落物；禁言饰品让女仆语音静音
      - **降级**：1.7.10 无 Curios/Baubles 饰品槽，改为"放在女仆背包中
        生效"；饰品耐久不可用经验修补（`setNoRepair` 语义未实现）
- [x] `fairy_spawn_egg`（女仆妖精）
      - `EntityFairy`：飞行怪物，18 种纹理随机、10% 幼年、5% 名为
        `rick`；直线追踪目标并近战；死亡掉落 1-4 个 P 点
      - 渲染用 `maid_fairy` bedrock 模型 + `maid_fairy_<n>.png`
      - **降级**：弹幕攻击改为近战；飞行导航、翅膀/手臂动画、
        稻草人 POI 阻止生成、音效均未移植
- [x] `entity_placeholder` / `gomoku|cchess|wchess_board_state`
      - 占位物品与三种残局道具已注册；残局道具支持 `BoardStateData`/
        `Desc`/`Author` NBT 与 tooltip 文本
      - **降级**：占位物品点击只提示（1.7.10 无 JEI 配方页）；
        残局道具的棋盘图形 tooltip 与战利品箱获取未移植
- [x] `shrine`（神龛）
      - 单方块 + `TileEntityShrine`：放入胶片（潜行右击取回），空手右击
        消耗玩家生命到 0.25（需 ≥ 半血）并复活胶片中的女仆
      - TESR 渲染 `shrine` bedrock 模型
      - **降级**：上游神龛是单方块（已对齐），但战利品箱生成与物品
        tooltip 未移植；复活所需的胶片可由祭坛多方块的 `reborn_maid`
        配方产出（见下方多方块祭坛条目）
- [x] 物品清单已对齐上游 `InitItems`（73 项）：除以下两项外全部注册
      - `tacz_gun_icon` 未注册：它服务于 TACZ 枪械模组的进度图标，
        GTNH 没有 TACZ
      - `picnic_basket` 的注册名在 1.7.10 为 `picnic_mat`（ItemBlock 跟随
        方块名），物品本体与功能一致
      - 进度图标物品 ×8 已注册但仅作占位（1.7.10 无 Advancement 系统），
        不进入创造模式物品栏
- [x] 创造模式物品栏页签（上游 `InitCreativeTabs`）：主体 / 坐垫 / 手办
      - 三个页签依次注册（index 12–14，落在 1.7.10 创造栏第二页），
        标题使用上游 `item_group.touhou_little_maid.*` 翻译键
      - 主体页签由 `ModItems.fillMainTab` 按上游 `MAIN_TAB` 顺序手动填充；
        无 1.7.10 对应的 Patchouli 手册与附魔书跳过；非物品祭坛配方
        （`reborn_maid`、`spawn_lightning_bolt`）生成占位物品
      - 坐垫页签列出 `maid_chair.json` 的全部椅子模型；手办页签列出
        `MaidSkins` 的全部皮肤
      - **降级**：1.7.10 界面仍是原版竖排页签，无法呈现上游 1.20 的顶部
        横排分页；本次只对齐页签划分、标题、图标与物品顺序
      - **1.7.10 注意**：`ItemBlock#getCreativeTab()` 返回的是方块页签，
        `Item#setCreativeTab` 对 ItemBlock 无效——方块必须自己
        `setCreativeTab`。手办页曾因 `BlockGarageKit` 未设置而整页为空
- [x] 兼容 shim 包名修正：GeckoLib 4 的 `Direction`/`Mth`/`Vec3` 曾放在
      `net.minecraft.*` 下。jar 打包后 FML/RFB 会把含 `net/minecraft/**`
      类的 mod jar 当作 Minecraft 类提供者，加载真实 minecraft 类
      （如 `BlockContainer`）时从 mod jar 查找失败（`Class bytes are
      null`），preInit 直接标记 `UCE` 崩溃。现已移到
      `geckolib4.compat`。**新代码禁止在 `net.minecraft.*` 下放置任何类**
- [ ] `IBlockState` → metadata（已用于 `BlockJoy` 的朝向；其余方块待迁移）
- [x] 多方块祭坛（`BlockAltar` + `TileEntityAltar` + `MultiBlockAltar`）
      - 御币右键红羊毛鸟居触发；上游 `structures/altar_*.nbt` 解析为
        8×6×8 格子网格（`MultiBlockStructure`），四个朝向由旋转生成
      - 每格 TE 保存原方块 + meta。拆除任意一格会恢复其他祭坛格，柱顶原料各掉落一次；
        生存模式手动拆除还会掉落被拆格的原材料。鼠标中键选取返回原材料。
        只有点击的核心格由 TESR 渲染 `altar` 模型，柱顶物品悬浮旋转展示
      - 祭坛配方 43 条（`AltarRecipes`）：上游 JSON 数据包改写为 Java 常量，
        forge tag 手工映射为 1.7.10 ore dict（`plankWood`、`ingotGold` 等）；
        缺少 1.20 物品的配方用替代——`shield`→铁块、`bamboo`→甘蔗、
        `barrel`→箱子、`wool_carpets`→地毯、`fishes`→`listAllfishraw`
      - `spawn_box` 在祭坛消耗钻石、青金石、金锭、红石、铁锭、煤与 0.5 P 点。
        产物在结构中央生成，空间不足时保留原料与 P 点。腾出空间后手持物品
        右击放有原料的柱顶即可重试。
      - **P2 降级**：1.7.10 的 `EntityBox` 将开箱阶段存入 DataWatcher 和 NBT，
        右击打开时直接放出未驯服女仆。原版陶瓦纹理绘制箱体，使用原版箱盖音效，
        保留开盖与拆箱两步交互。旧工作台刷怪蛋临时配方已由祭坛配方取代。
      - **P2 降级**：未按原方块返回脚步音效，挖掘粒子暂未移植。合成和
        召唤箱消失的粒子由服务端发送给附近玩家。
- [x] 折中：A/C/B 组祭坛配方的材料暂时镜像为工作台配方（见 `ModItems`）
- [ ] 物品模型 / 图标（其余物品）
- [ ] 配方（CraftingManager + CraftTweaker）——当前配方直接写在 `ModItems`

## 引擎迁移状态

- [x] GeckoLib 4 迁移（`3a088fd`，取代 `5d2eac8`/`b0a5f5c` 的 3.x 运行时）：
      上游 1.20 的 GeckoLib 4 + Molang 已 vendored 到 `geckolib4/**`，
      3.x 运行时与旧 mclib 已删除；女仆经 `MaidAssetLoader` / `MaidAnimatable`
      驱动，`RenderMaid` 用 GL11 + Tessellator 绘制骨骼树
      - `clean build` 通过（38 任务，2m 4s）；物品与新增方块改动均基于该运行时
      - **降级**：1.20 的 GeckoLib 渲染只用 packed light map，不参与方向光。
        1.7.10 的实体渲染默认开启标准物品光照（`RenderHelper`），而
        `RenderMaid` 给所有 quad 固定 `(0,1,0)` 法线；GL 会把 winding 背向
        相机的面按「背面翻转法线」处理，导致这些面只剩 0.4 环境光（酒狐
        狐狸形态的白色尾尖因此渲染成灰色）。修复：渲染模型期间
        `glDisable(GL_LIGHTING)`，保留 lightmap 的方块亮度，结束后按原状态恢复。
        `StaticGeoModelRenderer`（TESR）仍是固定法线，若同样出现暗面再统一处理。
- [x] 方块基础设施：`ModBlocks` 注册方块/ItemBlock/TileEntity，
      `BlockJoy` 建立 metadata 朝向 + 座椅实体模式（本切片 3 个方块）

## 验证

- [ ] 每个里程碑的冒烟场景脚本化
- [ ] 存档升级路径（旧 1.7.10 存档不涉及，但需保证新存档稳定）
- [ ] 50 女仆性能基线
