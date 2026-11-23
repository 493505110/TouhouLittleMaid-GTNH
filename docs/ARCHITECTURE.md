# 架构

## 分层

```
ref/upstream-1.20/        上游 1.20 分支源码，只读参照（gitignore）
src/main/java/            1.7.10 移植实现与随包分发的兼容代码
src/main/resources/       模型、动画、贴图、语音、语言和模组元数据
```

移植按模块对照上游实现，编译使用本仓库的 1.7.10 代码和依赖。

## 依赖策略

| 能力 | 当前方案 |
|---|---|
| 坐标 | 原版世界接口使用整数坐标，GTNHLib 提供 `com.gtnewhorizon.gtnhlib.blockpos.BlockPos` |
| GUI | 原版 `GuiContainer` / `Container` 和 FML `IGuiHandler`，全局配置使用内置 Cloth Config v11 |
| 网络 | FML `NetworkRegistry.newSimpleChannel` 和 `SimpleNetworkWrapper` |
| 物品栏 | 1.7.10 `IInventory` 和 `Slot` |
| 渲染 | Gecko 兼容层、GL11 / Tessellator、TESR 和 GTNHLib 方块模型 |
| 动画 | 内置来自上游 1.20 的 GeckoLib 4 |
| AI | `EntityAIBase` 和轻量 `MaidBrain` |
| 女仆饰品 | BaublesExpanded 可选兼容，女仆独立饰品栏和 Waila 汇总 |
| 玩家副手 | 可选 Backhand |
| 信息显示 | Waila 可选反射注册，展示女仆状态与已装备饰品 |
| 配方查看 | 可选 NEI 祭坛查询 |

运行时依赖必须能在 GTNH 2.9.0 中使用，或按原许可打包为本模组的一部分。

## 包布局

```
touhoulittlemaid/
  api/            上游 API 的移植
  entity/         EntityMaid、AI、projectile
  client/         渲染、模型、动画、资源与客户端专用界面
  gui/            女仆容器与页签
  network/        消息与通道
  item/ block/ tileentity/
  init/           注册入口
  compat/         模组及配置集成
  config/         Forge .cfg 持久化
  clothconfig2/   内置 Cloth Config v11
  geckolib4/      内置 GeckoLib 4 与 1.7.10 兼容层
```

尽量沿用上游包名。无法一一对应时，在类头写 `// PORT: upstream <path>` 并说明差异。

## 关键决策

### 1. 实体与数据

- 同步实体状态使用 `DataWatcher`，持久化使用 NBT。
- 轻量 `MaidBrain` 管理日程和任务 AI。跟随、拾取等常驻行为与工作模式分开。
  上游 Memory / Sensor / Behavior 组合仍待移植。
- `EntityMaid` 管理实体状态，`MaidInventory` 管理库存，
  `MaidTaskManager` 管理任务注册和查询，容器负责 GUI 同步。

### 2. 网络

使用 FML 的 `cpw.mods.fml.common.network.simpleimpl`。`CommonProxy` 注册通道，
按消息 ID 和接收侧分发。实体状态使用 `DataWatcher`，物品与窗口属性由容器同步。
自定义消息处理操作请求、装备快照和状态数据，需要访问世界的处理转到对应游戏线程。

### 3. 渲染

- 女仆模型使用内置 GeckoLib 4，由 `RenderMaid` 通过 GL11 和 Tessellator 绘制骨骼树。
- 物品和方块按需使用 `IIcon`、TESR、自定义物品渲染器或 GTNHLib JSON 模型。

### 4. GUI

女仆界面用 `GuiContainer` 绘制贴图和槽位，`Container` 管理物品栏，
FML 的 `IGuiHandler` 按页签打开对应界面。主菜单的全局配置通过 FML
`IModGuiFactory` 打开，保存至 Forge `.cfg`。

### 5. 资源

实体动画使用 `geo/`、`animations/` 及共享的 `animation/` 剪辑。
内置五套酒狐皮肤，额外的 Gecko 模型包从游戏目录的 `tlm_custom_pack/`
加载。语音和共享音效使用 1.7.10 的 `sounds.json` 和字符串事件名。

## 性能约束

- 日常开发使用精简实例，完整 GTNH 2.9.0 实例用于里程碑验收。
- 已提供累计获得女仆上限和 AI 搜索范围等配置。50 女仆 TPS / 帧率基线待测。
- 禁止在 `onUpdate` 中做字符串拼接、反射、资源查找。
