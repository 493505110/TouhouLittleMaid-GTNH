# 测试与验收

## 1. 构建

```bash
gradlew.bat build
```

要求：`build/libs/touhou_little_maid-*.jar` 生成；Spotless 通过；
JvmDowngrader 产物无报错。

## 2. 精简开发实例（推荐日常使用）

完整 GTNH 2.9.0 有 242 个 mod，启动 5–10 分钟，不适合迭代。建一个约 40 个
mod 的精简实例：

- Forge 10.13.4.1614 + lwjgl3ify 3.0.42 + UniMixins
- GTNHLib 0.11.54
- ModularUI2 2.4.1-1.7.10
- NotEnoughItems 2.8.171-GTNH（可选）
- Waila 1.19.34（可选）
- BaublesExpanded 2.2.27-GTNH（P6 前不需要）
- 本 mod

目标：冷启动 ≤ 2 分钟。

## 3. 完整 GTNH 2.9.0 验收

只在里程碑节点执行：

1. 解压 `GT_New_Horizons_2.9.0_Java_17-26.zip` 到独立实例目录。
2. 使用 Java 17–25（本机 Corretto 25）。
3. 将本 mod 放入 `.minecraft/mods/`（Geckolib 已 vendored，无需额外安装）。
4. 启动客户端 → 主菜单 → 创建世界 → 验证。
5. 启动服务端 → 客户端连接 → 验证同步。

## 4. P0 验收清单

- [ ] 客户端日志包含 `Touhou Little Maid 0.x.x (GTNH 1.7.10 port) preInit`
- [ ] 无 `NoClassDefFoundError` / `NoSuchMethodError` / `ClassCastException`
- [ ] `required-after:gtnhlib` 依赖被正确解析
- [ ] 服务端同样可启动
- [ ] `/tlm` 命令（P1 引入）在无权限时给出正确提示

## 5. P1 验收清单

- [x] 召唤女仆 → 生物可见、模型正确、无紫黑方块（自动冒烟：winefox
      站立 / 坐下渲染正常）
- [x] 女仆动画冒烟：主状态控制器读到 idle → sit → idle；装备骷髅头后
      `head_controller` 读到 `head:default`，头部 layer 与主手铁剑 layer
      正确显示（默认动画合并后 184 个 clip）
- [x] 跟随 → 坐下 → 站起（自动冒烟：10 格外追到 1.56；坐下后保持
      11.24 不动；站起后恢复 1.66）
- [x] 右键打开 GUI → 关闭无残留（客户端打开 `GuiMaid`，原版 `GuiContainer`）
- [x] GUI 三页签与子页面（自动冒烟：`GuiMaid` → `GuiMaidTaskConfig` →
      `GuiMaidConfig` → `GuiMaid` → 点击任务列表 → `GuiMaidSkin` →
      `GuiMaidSound`，逐个 `instanceof` 断言，无崩溃后正常退出）
- [x] 任务切换：follow → idle → follow（自动冒烟 1.56 / 14.34 / 1.72，
      客户端 DataWatcher 同步正确）
- [x] 女仆语音（2026-11-21 人工验证）：两个语音包 435 个 ogg 注册为 57 个
      字符串音效事件；待机/受伤/死亡/驯服/环境音效正常；`GuiMaidSound`
      可切换语音包并试听
- [ ] 存档退出重进 → 位置/状态/模型保留（NBT 往返已验证 owner/sitting，
      真实重载待测）
- [ ] 双客户端 → 另一方看到同步动画
- [ ] F3 帧率无明显下降（单女仆 < 1 ms/tick 客户端）

### 5.1 自动冒烟（无可视交互）

无头验证 AI/交互时，可临时加一个 `ClientTickEvent` +
`ServerTickEvent` 的测试类（**不提交**，验证后删除）：

1. 主菜单 tick 中调用
   `Minecraft.launchIntegratedServer("TlmSmoke", "TlmSmoke", settings)`，
   `settings.enableCommands()`。
2. 服务端 tick 中直接构造 `EntityMaid`、`setMaidOwner(player)`、
   `world.spawnEntityInWorld`。
3. 用 `player.setPositionAndUpdate` 拉开距离，按 tick 记录
   `getDistanceToEntity` / `navigator.noPath()`。
4. 需要 GUI 时在服务端调用
   `EntityGuiFactory.INSTANCE.open(player, maid)`，客户端 tick 检查
   `Minecraft.currentScreen` 类名。
5. 结束时 `Minecraft.getMinecraft().shutdown()`。

已用它确认：`isAIEnabled()` 缺失会让所有 `EntityAIBase` 静默失效。

## 6. 日志与定位

- 客户端：`run/client/logs/latest.log`
- 服务端：`run/server/logs/latest.log`
- 崩溃：`crash-reports/`
- 提交 issue/记录时附：完整异常栈、mod 版本、Java 版本、最小复现步骤。
