# 架构

## 分层

```
ref/upstream-1.20.1/      上游 1.20.1 源码，只读参照，不参与编译（gitignore）
src/main/java/            1.7.10 移植实现（唯一编译源）
  api/                    对附属开放的 API
  shim/                   可选的 1.12/1.20 风格兼容类（仅在收益明显时引入）
```

不采用“把 1.20 源码整体放进 src 再逐个改”的方式：那会让编译范围失控，
且上游代码大量依赖 1.20 类库。移植代码按模块重写，`ref/` 只用于对照。

## 依赖策略

| 能力 | GTNH 2.9.0 方案 |
|---|---|
| 坐标 | `com.gtnewhorizon.gtnhlib.blockpos.BlockPos` |
| GUI | 1.7.10 `GuiContainer` / `Container` + Forge `IGuiHandler` |
| 网络 | 自建 `SimpleNetworkWrapper`（基于 `FMLEventChannel`） |
| 物品栏 | 1.7.10 `IInventory` + 自定义 `IItemHandler` 适配（如需） |
| 渲染 | `RenderLiving` / `ModelBase` / `GL11`；Gecko 兼容层 |
| 动画 | GeckoLib 4（上游 1.20 vendored 到 `...geckolib4`，MIT） |
| AI | 优先 `EntityAIBase`；需要现代语义时用自建 Brain 运行时 |
| 饰品 | BaublesExpanded |
| 信息显示 | Waila |
| 配方查看 | NEI |

所有运行时依赖必须同时存在于 GTNH 2.9.0 中，或随本 mod shadow 打包并
通过许可审计。禁止引入仅 1.20 存在的依赖。

## 包布局

与上游保持同名包，便于搜索与对照：

```
touhoulittlemaid/
  api/            上游 api 包
  entity/         EntityMaid、AI、projectile
  client/         render/model/gui/animation/resource
  network/        消息与通道
  item/ block/ tileentity/ inventory/
  init/           注册入口
  compat/         逐模组的兼容代码
  config/
```

无法一一对应时，在类头写 `// PORT: upstream <path>` 并说明差异。

## 关键决策

### 1. 实体与数据

- 1.7.10 用 `DataWatcher`、`IExtendedEntityProperties`、NBT。
- 上游 1.20 的 Brain/Memory 不直接照搬；P3 先以 `EntityAIBase` 实现任务，
  再抽 Brain 适配层。
- 女仆主类会很大（上游 123 KB）。按上游职责拆分：`EntityMaid` 只保留实体，
  库存/任务/GUI 数据放到组件类。

### 2. 网络

1.7.10 没有 `SimpleImpl`。自建兼容层：

- `SimpleNetworkWrapper`：`sendToServer` / `sendToAll` / `sendToDimension`
- `IMessage` + `IMessageHandler` + `MessageContext`
- 底层使用 `NetworkRegistry.newEventDrivenChannel`，按 discriminator 分发

目标：上游消息类的编码逻辑可尽量原样保留。

### 3. 渲染

- 女仆模型使用 Gecko 兼容运行时 + `RenderLiving`。
- 1.7.10 无 `GlStateManager`：统一用 `GL11` 封装类，禁止逐文件散落。
- 物品/方块模型从 1.20 JSON 转为 1.7.10 的 `IIcon`/`ISBRH` 或 TESR。

### 4. GUI

女仆界面用 `GuiContainer` 绘制上游贴图和槽位，`Container` 管理物品栏，
Forge 的 `IGuiHandler` 按页签打开对应界面。

### 5. 资源

上游 848 个 JSON、706 张图、445 个音频。资源迁移按“先能跑、再补全”：
P1 只用 1 个模型 + 1 套音效，P5 再批量迁移。

## 性能约束

- GTNH 是 242 mod 的大型包，单次启动 5–10 分钟；日常开发用精简实例。
- 女仆数量上限、AI tick 频率、动画更新频率都做成配置项。
- 禁止在 `onUpdate` 中做字符串拼接、反射、资源查找。
