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
- [ ] P3 任务：耕作

发现（P3）：

- [x] `EntityCreature` 不注册 `attackDamage` 属性，`getEntityAttribute`
      返回 null 会 NPE；需先 `getAttributeMap().registerAttribute(...)`。
- [x] **`EntityLivingBase.attackEntityAsMob` 在 1.7.10 是空实现**
      （`setLastAttacker` 后直接 `return false`），真正伤害逻辑在
      `EntityMob`。非 `EntityMob` 的生物必须自己重写。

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
- [ ] Brain 运行时或 `EntityAIBase` 任务适配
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

- [x] **动画运行时 vendored**：Geckolib-Unofficial 1.7.10 1.0.3（MIT）
      源码迁到 `com.github.tartaricacid.touhoulittlemaid.geckolib3`，
      Molang fork 在 `com.eliotlash`，1.7.10 兼容层在 `net.geckominecraft`。
      mclib 18/19 与 Jackson shade 进 jar，不再需要外部 `geckolib3` mod，
      `@Mod` 也不再声明该依赖。包名替换、示例配置解耦
      （`GeckoLibConfig`）、AT（`geckolib_at.cfg`）、资源监听与网络初始化、
      Spotless/Checkstyle 排除均已处理。P1.3 的自研
      `GeoModelData` / `GeoAnimationData` / `MaidAnimationController` /
      `MolangExpression` 已删除。
- [x] 资源迁到 Geckolib 约定：`assets/<ns>/geo/**` 与
      `assets/<ns>/animations/**`。冒烟确认 `GeckoLibCache` 索引到
      `touhou_little_maid:geo/entity/winefox.json` 与
      `touhou_little_maid:animations/entity/winefox.animation.json`。
- [x] 状态机：`MaidGeckoAnimations` 移植上游 `AnimationRegister` 的 12 个
      状态（death / ladder_* / boat / chair / sit / swim_stand / attacked /
      jump / run / walk / idle），缺失 clip 自动跳过。冒烟确认
      idle / walk / sit 切换。
- [x] 常量 clip 修复：winefox 的 sit / chair 等不含 `animation_length`，
      Geckolib 3 会当成已结束；`MaidGeoModel.getAnimation` 补 1 秒。
- [x] overlay：`swing_hand`（攻击时 `swingItem()` 触发，1.7.10 原生
      `S0BPacketAnimation` 自动同步）、四件护甲 `<slot>:default`、
      `passenger`（`riddenByEntity`）。
- [x] `render_entity_scale` 走 `renderEarly`：Geckolib 的
      `GeoEntityRenderer.doRender` 不调用 `preRenderCallback`，写在
      `preRenderCallback` 里的 0.65 从未生效，女仆接近 3 格高。现在在
      `renderEarly` 中按模型 id 应用缩放，winefox 约 1.6–1.7 格。
- [x] 并行层显隐：`parallel1`（满血时把 `FOX` 四足形态 scale 设为 0，
      低于 20% 血量才显示）、`parallel3`（默认把 `Mask` 面具 scale 设为 0，
      戴头盔时由 `head:default` 设回 1）、`parallel2`（耳朵摆动）、
      `pre_parallel0`（眨眼 + 尾巴摆动）、`pre_parallel1`（长发跟随）。
      缺这些控制器时 winefox 会一直显示面具和整只狐狸形态。
- [x] Molang：`query.vertical_speed` 与 `ysm.head_yaw / head_pitch /
      has_mainhand / has_offhand / is_close_eyes` 由
      `MaidMolangBindings` 注册并每帧写入；`ysm.has_offhand` 仍恒为 0。
- [x] 装备同步：新增 `MaidEquipmentMessage`（包 id 5，CLIENT）。服务端在
      6 个装备槽变化时推给 80 格内追踪玩家；否则 1.7.10 只在 GUI 打开时
      通过 Container 同步。
- [x] 模型包基础加载：扫描 `<gameDir>/tlm_custom_pack/*/assets/<ns>/
      maid_model.json`（仅文件夹包），`model_list` 注册到 `MaidModels`；
      模型/动画走 Geckolib 文件加载器，纹理走 `FilePackTexture`。
      `.js` 动画脚本跳过（1.7.10 无 JS 引擎）。`GuiMaidSkin` 列出全部
      模型 id。
- [ ] zip 形式的模型包（当前只支持解压后的文件夹包）
- [ ] 模型包 GUI：图标、搜索、分页（上游 `AbstractModelGui`）
- [ ] 条件动画（`*.condition.animation.json`）：hold / swing / armor /
      vehicle 的自定义 clip 选择
- [ ] `hold_mainhand` / `hold_offhand` 控制器（依赖条件动画；winefox
      本身没有这些 clip）
- [ ] `use` overlay：1.7.10 只有 `EntityPlayer.isUsingItem()`，非玩家
      女仆没有该状态
- [ ] 护甲/手持物品的实体 layer 渲染（上游 `GeckoLayerMaidBipedHead` /
      `GeckoLayerMaidHeld`）
- [ ] 硬编码 `inner/` 动画（11 个类）
- [ ] JS 动画（`CustomJsAnimationManger`）：1.7.10 无 Nashorn / GraalJS
- [ ] 皮肤选择面板预览图标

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

- [ ] `IBlockState` → metadata
- [ ] 多方块祭坛（上游 `Template` 在 1.7.10 不存在）
- [x] 折中：女仆刷怪蛋用工作台无序配方（钻石/青金石/金锭/红石/铁锭/煤，
      对应上游祭坛 `spawn_box` 的材料），祭坛落地后替换
- [ ] 物品模型 / 图标
- [ ] 配方（CraftingManager + CraftTweaker）

## 验证

- [ ] 每个里程碑的冒烟场景脚本化
- [ ] 存档升级路径（旧 1.7.10 存档不涉及，但需保证新存档稳定）
- [ ] 50 女仆性能基线
