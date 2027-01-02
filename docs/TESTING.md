# 测试与验收

## 1. 构建

```powershell
.\gradlew.bat build
```

允许使用 Gradle configuration cache。常规 `build`、`spotlessApply` 和 `spotlessCheck`
默认遵循 `gradle.properties` 中的 `org.gradle.configuration-cache=true`，不要求每次添加
`--no-configuration-cache`。专项冒烟或 init 脚本应按实际兼容性运行；只有确认配置缓存
不兼容时，才对该次调用局部禁用，并在对应验收记录中写明脚本、完整命令和具体错误。
这项约定不代表所有冒烟脚本均已兼容。下文历史命令中的 `--no-configuration-cache`
保留当时执行事实，不作为当前通用运行要求。

使用 JDK 25。构建通过后，在 `build/libs/` 选择本次构建重混淆后的
`touhou_little_maid-<版本>.jar`。该文件名在版本后直接以 `.jar` 结尾。
同目录的 `-dev`、`-sources`、`-api`、`-preshadow` 和
`-predowngrade` 等辅助产物用于开发。

2026-12-08 已修复 API JAR 降级时缺少本项目实现类的查找诊断，验证见第 349 节；
下文更早章节保留当时的报错记录。

## 2. 精简开发实例（推荐日常使用）

完整 GTNH 2.9.0 有 242 个 mod，启动 5–10 分钟，不适合迭代。建一个约 40 个
mod 的精简实例：

- Forge 10.13.4.1614 + lwjgl3ify 3.0.42 + UniMixins
- GTNHLib 0.11.54
- NotEnoughItems 2.8.171-GTNH（可选）
- Waila 1.19.34（可选）
- BaublesExpanded 2.2.27-GTNH（可选）
- Backhand 1.8.18（验证玩家副手时安装）
- 本 mod

目标：冷启动 ≤ 2 分钟。

### Gradle 开发客户端

在仓库根目录运行 `.\gradlew.bat runClient`，默认使用 Java 25、RFB 和 LWJGL3，
加载与 GTNH 2.9.0 一致的 lwjgl3ify 3.0.42、LWJGL 3.4.3、Angelica 2.2.43。
Gradle 开发运行时也加载 NotEnoughItems 2.8.143-GTNH 和 Baubles Expanded 2.2.24-GTNH。
首次运行需要联网下载依赖，并安装可被 Gradle 发现的 JDK 25。
Angelica 仅加入客户端启动任务，不进入发布依赖或 `runServer`。
`runClient17` / `runClient21` / `runClient25` 也加载同一版本的 Angelica；
这些任务继续使用 GTNHGradle 默认的 JetBrains JDK / HotSwap 准备流程。
`runClient` 默认加载 Angelica。排查客户端渲染错误时，可用
`-PwithAngelica=false` 运行同一个开发客户端作为对照；省略该属性或设为 `true`
时保持 GTNH 2.9.0 的 Angelica 渲染栈。
要在 Angelica 下启用 LWJGL GL debug callback，运行
`.\gradlew.bat -PlwjglDebug=true runClient`。

本机 Intel UHD Graphics P630 / OpenGL 4.6.0 / 驱动 31.0.101.2141 上，
Angelica 2.2.43 的 `multi_draw_mode=INDIRECT` 在进入世界后重复触发
`GL_INVALID_OPERATION (0x502)`。使用 `-PlwjglDebug=true` 后，Angelica debug
callback 将调用定位到 `MultiDrawElementsIndirect`。把本地
`run/client/config/angelica-options.json` 的 `advanced.multi_draw_mode` 改为
`DIRECT` 后复测，Angelica 保持加载，世界渲染期间不再出现该错误。
初始化阶段另有一次 `GL_INVALID_ENUM (0x500)`，来源为 `GetFloatv`，与上述帧渲染错误分开记录。
`run/client` 是本地忽略目录，这项设置不会进入发布包；完整 GTNH 实例仍须单独验证。

## 3. 完整 GTNH 2.9.0 验收

只在里程碑节点执行：

1. 解压 `GT_New_Horizons_2.9.0_Java_17-26.zip` 到独立实例目录。
2. 使用 Java 17–25（本机 Corretto 25）。
3. 将第 1 节指定的发布 jar 放入客户端和服务端各自的 `mods/`。
   模组已内置 GeckoLib 4、适配后的 Cloth Config 和 Patchouli 手册。
4. 启动客户端 → 主菜单 → 创建世界 → 验证。
5. 启动服务端 → 客户端连接 → 验证同步。

## 4. P0 验收清单

本节保留早期验收快照，未勾选不代表当前重新发现故障。后续实际 GTNH 独立服务端、
完整客户端及仓库代表性套件结果分别见第 154、160 节；当前未完成工作以 `PORTING_TODO.md` 为准。

- [ ] 客户端 FML 日志包含 `Touhou Little Maid <版本> (GTNH 1.7.10 port) preInit`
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
- [x] 早期任务同步冒烟：follow → idle → follow（1.56 / 14.34 / 1.72 格，
      客户端 DataWatcher 同步正确）。现行跟随是常驻 AI，工作模式回归见第 10 节。
- [x] 女仆语音（2026-11-21 人工验证）：两个语音包 435 个 ogg 注册为 57 个
      字符串音效事件；待机/受伤/死亡/驯服/环境音效正常；`GuiMaidSound`
      可切换语音包并试听
- [x] 存档退出重进 → 位置/状态/模型保留。后续独立进程真实重载已覆盖，见第 161 节；
      不再沿用早期“真实重载待测”状态。
- [x] 双客户端 → 另一方看到同步动画。后续专用服与双客户端验收、重连及快照核对见第 161 节。
- [ ] F3 帧率无明显下降（单女仆 < 1 ms/tick 客户端）

### 5.1 从仓库复验基础交互

1. 运行 `.\gradlew.bat runClient`，在新建的单人测试世界启用作弊。
2. 用 `/tlm spawn` 生成自己的女仆，再用 `/tlm status` 查看主人、坐姿和距离。
3. 移动约 10 格，确认女仆追上。潜行右键令其坐下，移开一段距离再返回，
   核对坐姿保持。潜行右键站起后再次验证跟随。
4. 普通右键打开主界面，检查任务页、配置页和皮肤/语音入口。
   在任务列表切换工作模式，关掉界面再打开，核对当前任务。

编写本地冒烟时，客户端用 `Minecraft.launchIntegratedServer` 启动集成世界，
服务端 tick 等待玩家进入后生成女仆。打开主界面走产品入口
`player.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.MAIN, world, maid.getEntityId(), 0, 0)`，
再在客户端 tick 检查 `Minecraft.currentScreen`。

第 7–11 节记录当时使用的本地冒烟。其 `_work/` 脚本、存档和离线缓存均被
Git 忽略。复跑历史脚本需要保留原测试工作区。从新检出可按本节和各节场景手工复验。

## 6. 日志与定位

- 客户端：`run/client/logs/latest.log`
- 服务端：`run/server/logs/latest.log`
- 崩溃报告在相应实例工作目录下的 `crash-reports/`。
- 提交 issue/记录时附：完整异常栈、mod 版本、Java 版本、最小复现步骤。

## 7. 2026-11-21 物品 / 方块 / 实体 / 祭坛回归

本节记录基于 `c567109` 的历史精简环境验证。完整 GTNH 整包验收见第 3 节。

- 完整构建：`spotlessApply build --offline --no-problems-report` 通过；
  产物 `build/libs/touhou_little_maid-c567109-master+c567109dec-dirty.jar`。
- 开发客户端：28 个冒烟标记全部 PASS、无冒烟 FAIL，正常退出。
- 独立开发服务端：验证 `/tlm` 注册、43 条祭坛配方和御币附魔初始化，
  `DEDICATED_SERVER_SMOKE_PASS`，正常保存主世界、下界和末地后退出。
- 截图检查：NEI 祭坛配方页、庭灯 / 无线 IO / 预设 / 卷轴界面，
  女仆与普通生物手办、底座、键盘 / 零食柜，以及三种棋盘的棋子位置。
- 发布 jar 检查：基础类字节码不高于 Java 8（major 52）；含 MR 21 类，
  未混入临时冒烟类，也没有项目提供的 `net/minecraft/**` 类。

### 7.1 场景与断言

| 标记 | 验证内容 |
| --- | --- |
| `ALTAR` | 负坐标搭建、历史版本生成空间受阻时保留原料和 P 点、重试生成召唤箱、开箱释放女仆、拆除恢复与唯一掉落 |
| `BACKPACK` | 功能背包槽位与数据、熔炉处理、水箱装卸 |
| `SCARECROW` | 狐像自然生成保护范围边界，拆除后解除 |
| `WORLD_INDEX` | 女仆持久索引保存与恢复 |
| `BOARDS` | 三种残局载入、无效数据保留旧棋局、清除旧胜负/选择状态、邀请女仆 |
| `HOME_TOOLS` | 床休息、醒来释放占位、家园工具交互 |
| `BEACON` | P 点存取守恒、容量边界、效果消耗、物品 NBT、远距操作拒绝 |
| `SWITCHER` | 预设捕获/循环/删除、NBT、主人校验 |
| `JOY_CHAIR` | 娱乐座位、同主生物落座、好感与冷却 |
| `PICNIC` | 野餐座位和食物消耗 |
| `ENCHANTMENT` | 三类御币附魔与弹幕命中效果 |
| `FAIRY` | 妖精目标和弹幕攻击 |
| `REVIVAL` | 旧死亡胶片 0 血恢复、失败保留、重复 UUID 拒绝、Forge 取消生成 |
| `WIRELESS` | 27 槽开关、传输守恒、开箱暂停、维度与面约束、熔炉输出拒绝、手持锁槽 |
| `GARAGE_KIT` | 三种蛋替换、不生成真实实体、NBT 复制独立、唯一掉落 |
| `TAMING_LIMIT` | 蛋糕驯服、离线归属保护、转换/召唤计数、创造绕过、死亡 clone、取消生成、命令和整数边界 |
| `CABINET` | 零食柜 full/half/none 顶饰切换 |
| `PLACEMENT` | 历史规则：女仆蛋/妖精蛋/坐垫/扫帚取消生成保留物品，成功后消耗及侧面坐标；当前取消消费已由 AUD-68 / 74 取代，见第 389 / 396 节 |
| `ENDER` | 末影人真实射弹及末影龙部位伤害 |
| `HOME_RANGE` | 家园中心/半径、日程切换、NBT 恢复、目标越界、坐下不返回、安全传送、维度/距离拒绝、罗盘清除 |
| `CAMERA` | 照片生成被取消保留女仆及耐久、墙遮挡、睡眠拒绝、归属选择、唯一照片和照片 home 关闭 |
| `DOUBLE_CHEST` | 双箱另一半存取、任一半开箱和复合容器识别暂停、物品守恒 |
| `SCHEDULE_PATH` | 真实 world tick 寻路到 8 格外工作点 |
| `HOME_RETURN_PATH` | 真实 world tick 越界后返回家园范围 |
| `NEI_GUI` | 打开 NEI 祭坛查询并绘制 43 条配方 |
| `RENDER_GUI` | 界面和女仆/普通生物手办预览绘制 |
| `BLOCK_RENDER` | 家具、柜子与国际象棋模型绘制 |
| `BOARD_RENDER` | 三种棋盘及棋子绘制 |

本节保留当时的历史测试结果。当前 `BlockAltar#altarCraft` 先尝试生成产物，成功后才扣除 P 点并清空材料；
生成失败保留 P 点和材料。仓库内 `MaidContentSmoke` 已覆盖受阻保留、解除阻挡后重试及成功扣料，见第 162 节。

每项日志格式为 `<标记>_SMOKE_PASS`。以下为原工作区的历史命令，
依赖 `_work/altar-smoke/` 的测试类和 init 脚本，以及当时的离线缓存。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/altar-gradle-home'
.\gradlew.bat spotlessApply build --offline --no-problems-report
.\gradlew.bat --init-script _work/altar-smoke/init.gradle -PaltarSmoke=true runClient --offline --no-problems-report
.\gradlew.bat --init-script _work/altar-smoke/server.gradle runServer --offline --no-problems-report
```

客户端与服务端测试脚本会使用相同的 test 输出，按顺序运行。上述历史冒烟使用降级后的
字节码和 Java 8；当前 `runClient` 已切换到 Java 25 + lwjgl3ify + Angelica，
`runServer` 仍保留原有启动配置。最新本地日志分别为
`_work/altar-smoke/content-final-client.log`、
`_work/altar-smoke/dedicated-content-final.log`，构建日志为
`_work/altar-smoke/build-content-final.log`。

### 7.2 尚未覆盖的验收

完整 GTNH 242 模组中的 Java 17–25 实际启动、附魔 ID 冲突、双客户端多人同步、
联机跨维度/断线重连、真实长期存档与 50 女仆性能仍需按里程碑验收。
开发日志还包含 Forge 在线更新检查、ASM5 扫描现代依赖等环境警告；
冒烟成功不表示所有日志警告均已解决。功能降级和未移植项目继续见 `PORTING_TODO.md`。

## 8. 2026-11-22 女仆主界面回归（P4）

精简开发实例使用 Java 25、lwjgl3ify 3.0.42、Angelica 2.2.43，窗口 1360×728，中文。
本地测试脚本与截图位于 `_work/ui-smoke/`，不提交、不打入产品 jar。

- 检查主页面、任务列表两页、小背包、工作台背包、任务配置、女仆配置的实际截图；
  装备空槽轮廓、锁定格、状态数值和背包物品图标正常显示。
- 用原版鼠标点击流程展开任务列表、切换下一页、关闭列表；断言第一页禁用上一页，
  第二页启用上一页。
- 初版测试曾覆盖 GUI 比例 3→2 与关闭后恢复；当前已移除这项自动调整，界面遵循玩家设置。
  旧本地脚本中的自动缩放断言不再适用。该轮其余检查结束时无 OpenGL 错误，
  日志输出 `MAID_UI_SMOKE_PASS`。
- 日志：`_work/ui-smoke/client.log`；完整构建：`_work/ui-build-final.log`。
  测试使用本地实体预览，未覆盖背包跳转的联机往返、真实物品转移和完整 GTNH 整包。
- 临时冒烟类借用 test 输出，复跑正常 `build` 前需清除本次生成的 `UiSmoke*.class`
  （`build/classes/java/test` 与 `build/tmp/downgradeTestClasses/test`），否则 Gradle 可能将
  它们误认为未发现测试的测试集。本次验证后已清理这些生成文件。

## 9. 2026-11-22 女仆拾取与背包容量回归（P3 / P4）

精简开发客户端使用 Java 25、lwjgl3ify 3.0.42、Angelica 2.2.43。
临时冒烟类位于 `_work/pickup-smoke/src/PickupSmoke.java`，不提交、不打入发布 jar。

- 真实服务端 world tick：未装背包、默认待机任务、坐下时仍可收取身边物品；
  WORK / IDLE / REST 下主动寻路拾取，火把任务无可执行工作时回退到拾取。
- 关闭拾取、选择 ONLY_XP、掉落物拾取延迟未结束、未驯服时不收取；
  重新开启、切到 ONLY_ITEM 或延迟结束后恢复。
- 基础 6 格背包仅剩 1 个苹果空位时，10 个苹果掉落物只收取 1 个，地面剩 9 个；
  多次 tick 仍保持 9 个，再腾出 1 个空位后剩 8 个。磁铁饰品同样检查类型和部分入库余量。
- 检查全部背包容量、容器储物槽索引唯一且不越界、槽位坐标无重叠；
  剪刀卸包保留基础 6 格、掉出溢出物品；NBT 往返保留基础容量和内容。
- 日志 `_work/pickup-smoke/client-verified.log` 包含 12 个 `PICKUP_SMOKE_PASS` 标记。
  这次验证不代替完整 GTNH 整包或双客户端联机验收。
- 后端检查完成后，可视截图阶段被开发环境音频线程锁阻塞，未生成截图；
  本轮容器布局验证限于槽位索引与坐标断言。线程转储保留在
  `_work/pickup-smoke/thread-dump.txt`，未将音频环境问题混入本次拾取修复。

原工作区复跑命令（需本地 init 脚本）：

```powershell
.\gradlew.bat --init-script _work/pickup-smoke/init.gradle runClient --offline --no-problems-report
```

测试物品生成点应在地板上方至少 0.125 格，避免 `EntityItem` 的 `yOffset` 让碰撞箱
陷入地板并触发原版脱困位移；磁铁每 60 tick 执行一次，断言前需等待完整周期。
复跑普通 `build` 前清除 `build/classes/java/test` 和 `build/tmp/downgradeTestClasses/test`
中的 `PickupSmoke*.class`，避免临时模组被当作没有测试方法的测试集。

## 10. 2026-11-22 工作模式回归（P3 / P4）

精简开发客户端使用 Java 25、lwjgl3ify 3.0.42、Angelica 2.2.43。
本地冒烟类与 init 脚本位于 `_work/task-smoke/`，不提交、不打入发布 jar。

- 检查 18 个可见模式按上游顺序排列；弩、三叉戟、采蜜不可选，服务端拒绝切换，
  对应存档任务回退待机；旧 `pickup` ID 仍能从 NBT 恢复。
- 真实 world tick：持铲清除雪层产出对应雪球并消耗耐久，空手仅清除；
  弓箭命中僵尸并消耗弹药和耐久，无限附魔保留箭。
- 繁殖动物消耗小麦并进入求偶状态；持武器且数量达到阈值时攻击成年牲畜。
- 游戏模式自行寻路到棋盘并落座，切换模式后离座。
- 钓鱼模式找到水边椅子并抛钩，等待真实收获周期，检查收杆耐久消耗；
  切换待机后钓钩和工作座位均释放。

完整构建及客户端冒烟均通过。客户端日志 `_work/task-smoke/run4.log` 包含
`TASK_SMOKE_PASS ALL CHECKS` 与 `TASK_SMOKE_COMPLETE`，正常保存并退出。
这次验证不代替完整 GTNH 242 模组整包或双客户端联机验收。

原工作区复跑命令（init 脚本会复制运行时类目录，避免并行构建改写正在加载的类）：

```powershell
.\gradlew.bat spotlessApply build --offline --no-problems-report
.\gradlew.bat -I _work/task-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache
```

临时冒烟借用 test 输出；普通构建前仅清除 `build/classes/java/test` 和
`build/tmp/downgradeTestClasses/test` 下本轮生成的 `TaskSmoke*.class`，
避免 Gradle 将其误判为没有测试方法的测试集。

## 11. 2026-11-22 副手与使用物品回归（P6）

精简开发集成客户端使用 Java 25、lwjgl3ify 3.0.42、Angelica 2.2.43 与
Backhand 1.8.18；独立服务端使用现有 Java 8 开发启动配置且不安装 Backhand。
临时冒烟源码、独立 class 输出与 init 脚本均放在 `_work/offhand-smoke/`，
不提交、不进入产品 jar，也不借用其他测试的 class 输出。

- 两种环境均检查主手→副手→可用背包的查找顺序，排除盔甲及锁定格；
  装备包序列化和库存 NBT 往返保留副手，使用物品的临时状态不持久化。
- 无 Backhand 时验证可选类正常加载及凿子背包照片回退；有 Backhand 时验证
  背包照片不能代替副手照片、主手凿子从副手取样、拒绝副手凿子触发。照片消耗行为后来按第 124 节对齐。
- 副手剪毛验证剪刀损坏后清槽；挤奶、灭火器、播种、御币弹幕、放火把检查
  正确来源槽、消耗/耐久和主手保留，弹幕附魔取自实际发射的副手御币。
- 真实 world tick 验证食物完整计时结束后才消耗一份并治疗，换物取消不消耗；
  自动治疗从背包借用面包，结束后恢复原先占用的双手，蘑菇煲保留一个碗。
- 集成客户端验证副手装备、使用手、挥手状态和动画条件；将玩家传送出追踪范围
  后返回，确认装备未变化时仍补发带 NBT 的副手快照。测试将女仆所在位置设为
  世界出生点以保留区块，独立验证同一实体的追踪重启，不混入区块重新载入。

两组日志分别为 `_work/offhand-smoke/server-no-backhand.log` 与
`_work/offhand-smoke/client-backhand.log`，均包含 `OFFHAND_SMOKE_PASS ALL CHECKS`
及对应的 `Backhand=false` / `Backhand=true`。动画验证为客户端状态与谓词断言，
未做逐帧截图验收；喂主人优先级、寻路补给时机和单份消费由 Brain 集成断言覆盖。
本轮也不替代完整 GTNH 242 模组、双客户端多人或跨维度/断线重连验收。

原工作区复跑命令（顺序执行）：

```powershell
.\gradlew.bat --init-script _work/offhand-smoke/init.gradle runServer --offline --no-problems-report
.\gradlew.bat --init-script _work/offhand-smoke/init.gradle -PoffhandBackhand=true runClient --offline --no-problems-report
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

在服务端 tick 末尾准备测试场景时，用 `world.theChunkProviderServer.loadChunk`
显式加载周边区块；普通 `getChunkFromBlockCoords` 在禁用按需加载时会返回空区块，
不能据此判定实体生成失败是产品逻辑问题。

## 12. Cloth Config v11

- 客户端入口：主菜单 → Mods → Touhou Little Maid → Config。单人世界中也可点女仆界面右侧的全局配置图标。
- 验证分类切换、搜索、列表编辑、重置和数值校验。保存后重开配置页核对文件值，重启后核对游戏值。取消时确认仍可返回编辑或放弃修改。
- 精简开发客户端（Java 25、Angelica）：验证中文全局布局、左侧目录折叠及跳转、跨分类文本搜索、滑块、列表插入和删除、重置、滚动条及内联下拉。另验证 FML 工厂、输入校验、取消确认、`touhou_little_maid.cfg` 保存、单人女仆入口与容器关闭，以及 AutoConfig JSON / JSON5 / TOML / YAML 往返。
- 精简开发服务端：`runServer` 成功加载模组并正常停服。完整 GTNH 2.9.0 整包验收按第 3 节执行。
- 配置项对齐冒烟：中文页面显示女仆、坐垫、杂项、原版设置、渲染设置和全局 AI 设定，庭灯容量以数值校验并写回 `touhou_little_maid.cfg`。临时单人服务器验证了跟随阈值、诱导物品、背包拒收、实体 ID 过滤、坐垫拆除权限，以及庭灯消耗、吸收范围、旧储量保留与 16 位窗口属性同步。
- 上游菜单对齐冒烟逐项校验六个分类、三个 AI 子分类和 76 个设置的顺序。占位项有中文说明，点击占位开关、重置及列表添加不会改变数据，列表仍可展开。

## 13. 普通耕作掉落回归（P3）

精简独立服务端用同一随机种子对照 Forge `BlockCrops#getDrops` 与女仆背包实际收到的
作物数量。覆盖小麦再生与毁灭模式、胡萝卜再生、马铃薯毁灭。再生保留植株并重置到
生长阶段 0，毁灭移除植株。四项检查通过，临时测试的本地日志为
`_work/crop-drops-doc-audit/run.log`，通过标记为 `CROP_DROPS_SMOKE_PASS`。
Brain 集成冒烟另验证特殊作物注册分发、下界疣成熟收获和再种，以及扩展 handler 覆盖成熟规则与收获回调，
通过标记为 `MAID_FARM_SPECIAL_CROP_PASS`。

## 14. 内置《记忆中的幻想乡》

- 默认在新玩家首次登录时发放一本。在世界中右击可读，也能从女仆界面右侧书签打开工作模式条目。
- 在封面进入三个分类及全部条目，搜索中英文条目名。验证翻页、页内跳转和外部链接确认。
- 查看御币工作台配方、祭坛六层结构及祭坛配方，确认材料、产物和 P 点与游戏内注册数据一致。
- 在 Cloth Config 的杂项页修改「是否给予帕秋莉手册」，重启后以新玩家验证；已领过的玩家重复登录时不再发放。

精简 Java 25 客户端已验证持书右键、女仆侧栏、中文搜索、章节跳转、翻页和外部链接确认。
渲染了 52 个条目的全部跨页，检查到两条御币工作台配方和 43 条不同的祭坛配方。
集成服覆盖首次发放、重复登录、关闭发放、满背包及腾出空间后重试。
独立开发服务端验证了手册注册及启动。日志在本工作树的 `_work/guide-smoke/client-final.log`
和 `_work/guide-server-smoke/server-final.log`。完整 GTNH 2.9.0 整包验收见第 3 节。

## 15. 上游 1.5.3 物品对齐

- 静态核对 73 个物品注册名、6 条工作台配方和 43 个祭坛配方 ID。
- 精简 Java 25 集成服加载旧存档，核对 `picnic_mat` 的物品映射与 `picnic_basket`
  指向同一物品，方块/物品仍共享数值 ID。Forge 会报告方块与物品名称不同。
- 实际工作台配方匹配覆盖混色羊毛坐垫、坐垫显示器及骨粉/玫瑰红/书合成手册。
- 大背包覆盖第 36 格的容器访问与实体 NBT 往返。无线 IO 覆盖 `C11PacketEnchantItem`
  的有符号字节反序列化和服务端最后一格切换。
- 要塞图书馆战利品生成及棋盘载入覆盖 15 个残局。精简客户端调用 GTNHLib
  提示渲染路径绘制三种棋盘。另覆盖带命名坐垫的回收与实体 ID 工具的事件拦截。

本地冒烟日志为 `_work/item-smoke/run.log` 和 `_work/item-smoke/final-client.log`。
冒烟运行时关闭 Angelica，完整 GTNH 2.9.0 验收见第 3 节。

## 16. 物品手持模型和扫帚共乘

- 查看相机、灭火器、两种御币与零食柜的第一人称、第三人称和掉落实体，核对
  网格和图集。物品栏和展示框仍使用平面图标。
- 在空地放置扫帚。玩家单独上座按空格时不会升空，靠近扫帚的同主女仆可自动上后座。
  共乘时核对前后座间距与升空。用潜行键下车后扫帚下落，女仆留在后座。
- 由主人潜行右击女仆，让她离座。再次登座后潜行攻击回收扫帚，确认乘客解绑且隐藏座位被移除。
- 本地精简 Java 25 客户端与集成服冒烟记录在 `_work/broom-model-smoke/`，运行时关闭 Angelica。

## 17. 女仆饰品栏

- 精简 Java 25 开发客户端点击女仆界面的饰品箱，集成服打开 20 槽饰品页并同步物品和耐久。
  点击开箱贴图返回主界面。另在服务端验证最低与最高槽位数量、普通物品限制和 Shift 转移。
- 读取无饰品栏字段的旧 NBT，验证首次迁移、隙间绑定和饰品耐久，再次读档不会迁移背包里的备用件。
  验证火焰防护、禁言、隙间传输只使用已装备的饰品。
- 验证降级掉落和 Forge 取消掉落后的物品保留。验证绀珠之药第六次破损、虚空伤害、
  墓碑收纳和胶片剔除饰品数据。

- 装备回调冒烟覆盖普通点击、替换、Shift 装卸、空槽操作与 NBT 恢复，检查每次装备变化仅触发一次，
  并确认收到非空卸下副本、实际装备堆和按序发布的 Forge 事件。
  通过标记 `MAID_BAUBLE_EQUIPMENT_HOOKS_PASS`，见 `_work/bauble-smoke/run-equipment-hooks-verified.log`。
- 伤害回调冒烟检查护甲、抗性和吸收结算后的数值、饰品按槽序修改数值、取消时停止后续回调，
  以及取消死亡后的生命保底、好感和绀珠之药。未取消的伤害仍进入正常死亡流程。
  通过标记 `MAID_BAUBLE_DAMAGE_HOOKS_PASS`，见 `_work/bauble-smoke/run-damage-hooks.log`。
- 上游饰品损坏效果通过定向网络冒烟验证：测试女仆的防火饰品吸收火焰伤害并刚好损坏，
  附近客户端收到 `ItemBreakMessage` 并生成对应 `EntityBreakingFX`。
  `_work/bauble-smoke/run-item-break-network.log` 含 `MAID_BAUBLE_BREAK_EFFECT_NETWORK_PASS`。
- 新增客户端网络包后复跑 Brain 全流程通过，日志 `_work/brain-smoke/run-bauble-break-message.log`
  含日程餐食、水下路径、区块救援、背包和女仆骑乘开关通过标记，无 `MAID_BRAIN_SMOKE_FAIL`。

本地冒烟脚本和日志见 `_work/bauble-smoke/`。该实例关闭 Angelica，完整 GTNH 验收见第 3 节。

## 18. 待机模式打雪球

- 在寒冷生物群系铺雪层，让待机女仆在 WORK 日程内站上去。她朝视线内的主人或较近的同主女仆投掷。
- 精简 Java 25 客户端和集成服通过真实世界 tick 验证拾雪状态和雪球实体同步、主副手选择、
  命中无伤害与惊慌、切换任务清理临时雪球、双手占用时不启动，以及临时状态不写入 NBT。
- 本地冒烟脚本和结果见 `_work/snowball-smoke/verified.log` 所在目录。该实例关闭 Angelica。
- 1/32 随机停止、真实 1.7.10 任务调度器重置与后续主调度检查重选见第 199 节。

## 19. 好感度等级属性

- Java 25 精简实例覆盖四级上限、基础攻击、降级血量截断、雷击一次性加成，以及旧 NBT 迁移。
  客户端收到服务端的二级女仆 40 点生命上限。
- 二级女仆可命中距离四格的可见敌人。死亡扣分保留等级下限，复活胶片保存扣分和冷却。
- 回归饰品页槽位、绀珠之药和墓碑。日志 `_work/bauble-smoke/favorability.log`
  包含 `FAVORABILITY_SMOKE_PASS` 与 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 20. 女仆战斗目标名单

- 精简 Java 25 客户端切到近战任务，验证自动打开配置页、初始八条名单同步、翻页、
  添加、双向切换状态、删除、无效实体 ID 提示及关闭重开。服务端拒绝错窗口和错女仆的编辑，
  覆盖玩家背包 Shift 转移与 NBT 往返。
- 覆盖默认敌对与中立、主人攻击与复仇、女仆复仇、全局忽略、命名排除和有主宠物，
  以及已设敌对的牛可被近战、弓箭、弹幕选择，设为友好后停止追踪。弹幕命中保护见 Brain 冒烟记录。
- 本地冒烟脚本、截图和日志见 `_work/attack-list-smoke/`。实例关闭 Angelica。

## 21. 女仆模型包浏览器

- Java 25 开发客户端加载内置模型、八个目录包描述文件和一个 ZIP 包，验证分组、
  动画包图标和额外贴图 ID。重复 ID 保留首个成功加载的外部条目，
  内置纹理在隔离的原版资源管理器中验证高优先级资源包覆盖低优先级包。
- 覆盖第二页的包标签、55 格网格及超出部分的滚动、跨包描述搜索和空结果、
  详情拖动、行走与装备预览、返回保留搜索，以及集成服同步三种内置模型和 ZIP 模型。
- 本地测试源码、包夹具生成脚本、截图及日志见 `_work/model-browser-smoke/`。
  `verified.log` 记录了关闭 Angelica 的精简实例通过。启用 Angelica 2.2.43 时，本机
  Mesa llvmpipe 在 Forge 启动画面的固定功能着色器链接阶段退出，未进入模型界面，
  见 `angelica.log`。
- `poses.log` 补测详情页讨食、骑乘与坐姿切换、地板开关、预览实体不进入世界，
  以及主人拿出、收起蛋糕时集成服启动和结束讨食任务，客户端收到两次状态更新。
- 在全局配置的「杂项」开启「缓存女仆模型缩略图」，保存并重启。切到大模型包，
  检查当前网格逐帧生成，滚动和搜索保持可用，重载资源后缩略图能重新生成。
  `cache-final-client.log` 验证默认关闭、可见 55 格分批生成、缩略图保留透明背景、
  实际资源重载后删除纹理和离屏缓冲，以及关闭 FBO 时回退到实时预览。
- `languages-client.log` 验证目录与 ZIP 的 JSON 和旧版 `.lang`、`zh_CN` 切换、
  缺少译文时回退英语、用翻译后的描述进行跨包搜索，以及原版资源包叠放。
- `switcher-verified.log` 使用便携 Mesa 26.2.6 运行 Angelica 2.2.43，
  通过上述浏览、详情与缓存回归。模型切换器另验证外部模型选择、Esc 返回、
  草稿名字和朝向保留，以及预设保存、客户端同步和应用。

## 22. 女仆拾取与棋局语音

- `_work/model-browser-smoke/voice-client.log` 验证 Forge 事件能取消环境、受伤、
  死亡和拾取语音。取消时仍拾取物品，且该次拾取不计入语音间隔。
- 四次物品拾取后保持安静，第五次拾取 P 点触发当前包的 `ai.item_get`。
  切换语音包后验证棋局胜负走对应包的事件名。精简实例为静音模式，断言检查服务端广播事件。

## 23. GTNH 2.9.0 整包定向冒烟

- 2026-11-23 使用官方 GTNH 2.9.0 客户端包副本和 JDK 25 启动发布 jar，FML 输出
  `Touhou Little Maid 7f66c78 ... preInit`，客户端到达主菜单并进入作弊已启用的新世界。
- 集成服执行 `/tlm spawn` 后客户端观察到同步的女仆实体；开启缩略图缓存并打开模型浏览器，
  客户端渲染并缓存五张女仆缩略图。日志包含三条 `TLM_FULL_PACK_PASS`，
  路径为 `_work/full-pack-smoke/no-opis-cheats-2.stdout.log`。
- 该隔离副本的 `mods/` 有 241 个 JAR，其中包含本 mod。Opis 1.4.12 在无桌面环境启动
  Swing 时抛出 `HeadlessException`，因此仅从测试副本移除 Opis；原 JAR 保存在
  `_work/full-pack-smoke/Opis-1.4.12-mapless.jar`。本轮验证覆盖其余 GTNH 模组组合，
  不等同于未删减的 242 mod 客户端 / 服务端验收。整包 Opis GUI 和独立服务端仍待验证。

## 24. 原版经验球和箭矢拾取

- 精简 Java 25 集成客户端生成自家女仆、经验球、可拾取箭和两件物品。女仆在 `ALL`
  模式下收取全部对象，经验值转入女仆、箭进入女仆背包，物品数量保持为 2。
- 切换到 `ONLY_ITEM` 后经验球仍在世界中，切换到 `ONLY_XP` 后箭仍在世界中；
  取消 `MaidPickupEvent.ExperienceResult` 后经验球和女仆经验保持不变。
- `MaidPickupEvent.ItemResultPre` / `ItemResultPost` 各收到一次。日志 `_work/pickup-smoke/run-4.log`
  包含 `PICKUP_SMOKE_PASS XP, arrows, pickup types, events and inventory`，客户端正常退出。

声音页的预览列表另外包含“制作人员”，点击时播放当前语音包的 `other.credit` 音频。

## 25. 任务启用事件

- 精简 Java 25 集成客户端生成自家女仆，注册 `MaidTaskEnableEvent` 监听器。
- 监听器取消攻击任务时，统一任务判定返回不可用；解除取消后追加 `event_gate` 条件提示，
  任务自身启用结果和提示列表分别保持正确；待机任务跳过事件覆盖。
- 日志 `_work/task-event-smoke/run-2.log` 包含
  `TASK_EVENT_SMOKE_PASS cancellation, conditions and idle exception`，客户端正常退出。

## 26. 女仆 NBT 存档往返

- 第一个精简客户端进程在已加载区块生成自家女仆，设置坐姿、攻击任务、`winefox` 皮肤和夜班日程，
  调用世界保存后退出。日志 `_work/nbt-smoke/run-2.log` 包含 `NBT_SMOKE_STAGE1_SAVED`。
- 第二个独立客户端进程打开同一存档，读取女仆实体并核对 owner UUID、坐姿、任务、皮肤、日程和位置，
  日志 `_work/nbt-smoke/run-3.log` 包含 `NBT_SMOKE_PASS owner, sitting, task, skin, schedule and position`。

## 27. Waila 与 BaublesExpanded

- 官方 GTNH 2.9.0 隔离副本安装 Waila 1.19.34、BaublesExpanded 和当前发布 jar，日志
  `_work/full-pack-smoke/waila-bauble-smoke.stdout.log` 出现 `Registered Waila maid information provider`。
- 同一进程的整包定向冒烟继续通过主菜单、女仆生成同步和五张模型缩略图三个
  `TLM_FULL_PACK_PASS`。Waila 女仆实体提示包含任务、当前日程、好感度、无敌状态和已装备饰品名称。

好感度回归另外验证等级变化事件只在等级改变时触发，日志 `_work/bauble-smoke/favorability-event.log`
包含既有 `FAVORABILITY_SMOKE_PASS` 和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 28. 50 名女仆服务器性能基线

- 精简 Java 25 开发客户端生成 50 名自家坐下女仆，预热 100 tick 后采样 200 个服务器 tick。
- 日志 `_work/performance-smoke/run.log` 输出
  `PERFORMANCE_SMOKE_PASS maid_count=50 samples=200 average_server_tick_ms=18.571`，
  全部女仆在采样结束时仍加载并正常退出。
- 绑定对齐后的复测日志 `_work/performance-smoke/run-aligned-final.log` 输出
  `PERFORMANCE_SMOKE_PASS maid_count=50 samples=200 average_server_tick_ms=28.483`，
  同时未出现本轮新增 YSM、TLM、CTRL 或 query 绑定的解析错误。该数值受精简开发环境
  波动影响，不作为跨环境性能回归阈值。
- 该场景未启用 Angelica，未测量客户端帧率，也不替代完整 GTNH 2.9.0 包基线。

## 29. 上游模型包与骑乘、零食柜 AI

- 精简 Java 25 客户端加载上游内置模型包。`UPSTREAM_MODEL_PACK registered=234` 检查了
  每个资源清单 ID。另检查了旧酒狐的贴图、头和四肢骨骼、默认行走 clip，以及钓瓶落
  重复躯干骨名下的后代骨骼。专用旧版动画和脚本未参与验证。
- 默认模型包随模组资源发布，并由 `BundledMaidModelPack` 安装到游戏目录。开发资源目录和正式 JAR
  类加载器两条路径均解出 808 个模型文件；两边分别读取到 234 个女仆模型条目和 63 个椅子条目。
  安装器专项不启动图形客户端；实际 234 个 ID 的模型注册由上述精简 Java 25 客户端场景验证。
- MoLang 对非零旋转、位置和缩放求值，覆盖缺失骨骼、世界位置插值、移动方向、护甲和背包。
- 骑乘场景验证钓鱼鱼钩保持、下班离座和收钩，骑乘讨食在休息时停止，耕作 AI 落地后只注册一次。
- 零食柜场景验证关闭 `mobGriefing` 时蛋糕不变，开启后只食用一份并增加好感，
  女仆放置随身蛋糕后只消耗一件物品。
- 最终日志位于 `_work/molang-model-smoke/run-stock-cake.log`。

## 30. Brain 活动、工作餐和水下脱险

- `_work/brain-smoke/BrainSmoke.java` 在精简 Java 25 客户端的集成服务端跑真实 tick。
  可见苦力怕会触发 PANIC，切近战后停止逃跑，休息后停止讨食。CORE 扩展在切日程后继续运行，
  WORK 扩展退出时重置，超出家园范围的旧路径清除。
- 检查工作餐禁用开关、单份消耗、手持物恢复、退出工作中断进食，以及好感冷却的 NBT 往返。
  工作餐好感和冷却在开始食用时记录；中断场景断言食物未消耗且冷却仍生效。
  餐点正则黑名单检查完整注册名匹配和不匹配结果。
  返还容器场景把面包映射到木棍，验证进食后木棍进入可用背包。
  检查女仆绕开顶板上浮、坐姿下饮用水下呼吸药水、返还空瓶及两条路径均未受到溺水伤害。标准
  `ItemFood#setPotionEffect` 效果支持已编译。Brain 客户端回归验证普通食物完成和药水脱险，日志
  `run/client/logs/fml-client-latest.log` 含 `MAID_BRAIN_BREATH_PASS`、`MAID_BRAIN_SWIM_ROUTE_PASS`
  和主人救援通过标记。定向场景构造确定性水下呼吸 `ItemFood`，确认效果识别、持续 600 tick、等级 1，
  通过 `MAID_FOOD_POTION_EFFECT_PASS`。
- 喂主人冒烟覆盖满饥饿时低血量使用金苹果、成就发放、只为可治且剩余超过 60 tick 的负面效果使用牛奶并返还空桶、
  饥饿缺口和营养值分级、合格副手食物先于背包、拒绝腐肉、生鸡肉、河豚及标准模组食物的负面药效，
  以及自定义 `IFeedTask` 回调。另验证抵达主人身边才请求补给，单次只消耗一份食物。
  日志 `_work/brain-smoke/run-feed-owner-alignment.log` 含 `MAID_FEED_OWNER_PRIORITY_PASS`。
- 繁殖动物回归验证女仆复用 Brain 可见实体记忆，在 12 格家园半径中找到相距 10 格的奶牛，
  检查率为 12–23 tick；寻路后消耗一份小麦并进入求偶状态；通过标记
  `MAID_FEED_ANIMAL_BREEDING_PASS`。
  被阻挡路径的跳过行为由 `build` 编译覆盖，当前场景未直接构造该情况。
- 人口超量控制冒烟令持铁剑女仆攻击已驯服狼，验证可驯服动物仍进入上游同款超量攻击候选；
  通过标记 `MAID_FEED_ANIMAL_TAMEABLE_CULL_PASS`。
- JDK 25 完整构建及精简客户端复验中，背包和副手都有小麦时只扣背包的一份。奶牛进入繁殖状态时，
  主人解锁独立的繁殖成就。种群控制攻击已驯服的狼时成就仍锁定。日志
  `_work/brain-smoke/run-feed-animal-achievement.log` 包含上述两个通过标记及 `MAID_BRAIN_FARM_HOME_RANGE_PASS`。
- `_work/brain-smoke/run-feed-animal-priority-recheck.log` 通过 `MAID_FEED_ANIMAL_PRIORITY_PASS` 和
  `MAID_FEED_ANIMAL_LIMIT_CLIENT_PASS`。通过任务调度器验证达到上限后停止投喂、持剑时可控制种群、
  目标超过 8 格后清除、低于上限时就绪的投喂优先，以及离开工作和重载配置时正确更新两个行为。
  客户端收到气泡翻译键并解析为两行文字。工作餐回归将断言移到第 310 tick，留足随机检查间隔和食用时间，
  复验通过 `MAID_BRAIN_SCHEDULE_MEAL_PASS` 和末尾的 `MAID_BRAIN_FARM_HOME_RANGE_PASS`。
- 灭火任务检查发射耐久消耗，启动后燃烧状态未立即改变，到延迟效果 tick 后女仆、附近燃烧实体和火方块被清除，
  且灭火剂仍在生命周期内；通过标记 `MAID_EXTINGUISHING_AGENT_DELAYED_EFFECT_PASS`。
- 火把任务无库存时检查上游搜索退避为 120–239 tick，通过 `MAID_BRAIN_TORCH_SCAN_RATE_PASS`。
  另在半径 16 的 home 中构造封闭和可达的两个暗处，验证跳过封闭目标、保留 10 格外的路径、
  失去路径后结束和成功选点后的 5 tick 延迟。跟随模式拒绝主人 9 格外的目标，接受 7 格内的目标，
  验证主人离开范围后取消、拒绝水中放置、替换草丛、火把直立和副手只扣一支。
  日志 `_work/brain-smoke/run-torch-path-final.log` 含 `MAID_BRAIN_TORCH_SEARCH_RANGE_PASS`。
- Brain 冒烟让未驯服的着火狼处于女仆碰撞箱扩大 `(2, 1, 2)` 范围内，验证灭火 AI 选中目标并投放灭火剂、消耗耐久；
  另验证着火主人在 home 内会启动灭火，而离开 home 后追踪停止。通过标记
  `MAID_BRAIN_EXTINGUISH_WILD_TAMEABLE_PASS`。完整 Brain 流程及构建通过，运行日志为
  `run/client/logs/fml-client-latest.log`。
- 近战扩展冒烟检查自定义任务筛选目标、副手灭火器对烈焰人投放灭火剂并消耗一格耐久，
  以及已有灭火剂时跳过重复投放。通过标记 `MAID_ATTACK_TASK_EXTRA_ATTACK_PASS`。
- 远程扩展冒烟检查弓箭、弹幕均优先选择近期攻击者，攻击者隔墙时回退到可见的 Brain 候选；
  验证射程判定、发射后扣除箭和弓耐久，以及副手御币扣除耐久并对两个同类候选发射八发弹幕。
  通过标记 `MAID_RANGED_ATTACK_TASK_PASS`，日志位于 `_work/brain-smoke/run-ranged-task.log`。
- 远程蓄力冒烟检查弓和副手御币均写入对应手的物品使用状态，蓄力满 20 tick 才发射，
  自定义 7 tick 的射击冷却会阻止提前蓄力，遮挡、换武器及退出任务会清除蓄力。
  通过标记 `MAID_RANGED_CHARGE_COOLDOWN_PASS`，日志位于 `_work/brain-smoke/run-ranged-charge.log`。
- 远程寻路冒烟检查弓手只追踪家园中间距离带内的可见目标，骑乘会清除路径并保留蓄力，
  副手御币可在相距 11 格时蓄力并发射弹幕。通过标记 `MAID_RANGED_WALK_PASS`，
  日志位于 `_work/brain-smoke/run-ranged-walk.log`。
- 远程横移冒烟检查弓手对近目标后撤、对远目标前移，同时产生横向位移；
  跟随女仆超过主人距离时不横移，弓和御币能继续攻击家园外射程内可见目标。
  通过标记 `MAID_RANGED_STRAFE_PASS`，日志位于 `_work/brain-smoke/run-ranged-strafe.log`。
- 御币弹道冒烟检查单发、八发和三十二发的初速与伤害，覆盖 40 格、半蓄力和急速 I，
  并确认弹幕在第 201 tick 消失。通过标记 `MAID_DANMAKU_BALLISTICS_PASS`，
  日志位于 `_work/brain-smoke/run-danmaku-ballistics-verified.log`。
- 弓箭冒烟检查 40 格初速与瞄准、蓄力及力量附魔伤害、前 60 tick 无重力并在第 61 tick 恢复下坠、
  落箭存档与拾取、
  无限附魔和客户端发射者及速度同步。通过标记 `MAID_BOW_BALLISTICS_PASS`、
  `MAID_BOW_CLIENT_PROJECTILE_PASS`，日志位于 `_work/brain-smoke/run-bow-ballistics-final.log`。
- 2026-11-29 复核：弓箭边界断言及客户端同步标记通过，日志 `_work/brain-smoke/run-bow-gravity-60-tick.log`；
  同一次完整 Brain 回归在 tick 650 的后续铁剑近战伤害断言失败，因此不记作完整 Brain 回归通过。
  后续仓库内串行夹具的通过结果及与旧场景的覆盖区别见第 160 节。
- 弹幕外观冒烟检查同一齐射共享外观、旧存档默认外观、四种样本的存档和客户端同步。
  在 Java 25、Angelica 2.2.43 和 Mesa 26.2.6 下检查四种图集形状的游戏截图。
  通过标记 `MAID_DANMAKU_APPEARANCE_PASS`、`MAID_DANMAKU_CLIENT_APPEARANCE_PASS`，
  见 `_work/brain-smoke/run-danmaku-appearance-angelica-verified.log`。
- 御币附魔冒烟检查附魔台候选、生存铁砧、副手快速装填 I–III 分别在 15、10、5 tick 满蓄力释放，
  多重射击产生 15 度扇形三发，六个同类目标仍触发三十二发。
  通过标记 `MAID_GOHEI_ENCHANTMENTS_PASS`，见 `_work/brain-smoke/run-gohei-enchantments.log`。
- 弹幕命中冒烟检查玩家、离线同主宠物、同队、独立命中名单、非主动目标的实际伤害与阻滞，
  以及越过草和撞石消失。客户端确认全局设置的命中名单可以编辑。
  通过标记 `MAID_DANMAKU_HIT_RULES_PASS`、`MAID_DANMAKU_HIT_CONFIG_MENU_PASS`，
  见 `_work/brain-smoke/run-danmaku-hit-verified.log`。
- 弹幕扫描冒烟先复现草丛截断实体检测，再验证同一 tick 穿过草丛命中最近实体，
  且前方石方块仍能保护墙后实体。通过标记 `MAID_DANMAKU_SWEEP_PASS`，
  见 `_work/brain-smoke/reproduce-danmaku-sweep.log` 和 `_work/brain-smoke/run-danmaku-sweep.log`。
- 饰品射击冒烟检查注册物品通过饰品槽校验并可存档，弓箭与副手御币在发射前通知已解锁槽位，
  背包、锁定槽位和已卸下的饰品不会触发回调。通过标记 `MAID_RANGED_BAUBLES_PASS`，
  见 `_work/brain-smoke/run-ranged-bauble.log`。
- 饰品行为冒烟确认关闭拾取也会逐 tick 更新已装备饰品，卸下后停止更新。
  近战回调可在伤害计算前修改属性。好感回调读取更新后的属性和槽位，先于 Forge 事件触发。
  通过标记 `MAID_BAUBLE_BEHAVIOR_PASS`，见 `_work/brain-smoke/run-bauble-behavior.log`。
- 运行命令为 `gradlew.bat -I _work/brain-smoke/init.gradle runClient --offline`，
  日志位于 `_work/brain-smoke/run-verified-2.log`。骑乘与工作时段零食柜的复测日志位于
  `_work/brain-smoke/run-ride-cake.log`。
- 方块食物扩展冒烟注册自定义 melon edible 实现，验证女仆在 WORK 活动寻路、调用消费逻辑、
  移除目标方块并记录好感冷却；另验证从背包放置蛋糕后立即食用一口。2026-11-25 通过，日志
  `run/client/logs/fml-client-latest.log` 含 `MAID_BRAIN_EDIBLE_BLOCK_EXTENSION_PASS`、
  `MAID_BRAIN_EDIBLE_CAKE_PLACE_EAT_PASS` 且无 `MAID_BRAIN_SMOKE_FAIL`。
  这是历史验证记录，其中“放置后立即食用”后来确认与上游不符，不再作为当前通过条件；
  操作生命周期的修正与正式专项见第 236 节，不能复用该旧标记宣称上游等价。
- 2026-11-25 Brain 全流程复测通过。合并场景的脱险女仆设 32 格跟随半径并切换专注任务，
  避免主人跟随和随机走动争用水下路线；PlayerManager 场景按真实移除 / 重新加入顺序更新追踪。
  工作餐中断、容器映射、上浮、呼吸药水及区块卸载均通过。日志 `_work/brain-smoke/run-alignment-2026-11-25.log`
  含 `MAID_BRAIN_SCHEDULE_MEAL_PASS`、`MAID_BRAIN_SWIM_ROUTE_PASS`、`MAID_BRAIN_BREATH_PASS`
  和 `MAID_BRAIN_CHUNK_RESCUE_PASS`，无 `MAID_BRAIN_SMOKE_FAIL`。
- 正则黑名单接入后的复跑使用 `^minecraft:bread$` 与 `^minecraft:rotten_flesh$`，
  验证匹配和非匹配结果；同一 Brain 全流程再次通过。日志 `_work/brain-smoke/run-meal-regex-2026-11-25.log`。
- 水下脱险复测将女仆放在有顶板、隔墙和偏移出口的水池内。确认她沿拐角绕墙、
  从东侧出口抵达空气，恢复氧气且生命值无损。日志 `_work/brain-smoke/run-swim-route.log`
  含 `MAID_BRAIN_SWIM_ROUTE_PASS` 和原有 Brain/呼吸回归标记。
- 区块防掉队复测通过原版 PlayerManager 移除并重新建立玩家追踪。源区块实际卸载后，
  跟随女仆仍以同一实体 ID 和实例进入主人附近的区块。重新加载源区块确认女仆未复制，
  坐下的女仆仍保存在源区块。日志 `_work/brain-smoke/run-chunk-rescue-watch.log`
  含 `MAID_BRAIN_CHUNK_RESCUE_PASS`。
- 2026-11-25 脱险救援复测：低氧女仆在水下找到空气路径后，主人位于同维度干地时会优先
  尝试传送到主人附近；传送失败仍沿原水下路径上浮。复合场景和独立低氧场景均通过，日志
  `_work/brain-smoke/run-breath-rescue.log` 含 `MAID_BRAIN_DRY_OWNER_BREATH_RESCUE_PASS`，
  且全流程无 `MAID_BRAIN_SMOKE_FAIL`。
- 家园近战索敌范围复测：工作半径 12 格的家园模式中，女仆与可见目标相距 10 格，
  确认索敌覆盖家园范围边沿；空手时拒绝索敌，主手装备铁剑后从 Brain 目标记忆取得同一目标。
  原有 Panic、工作餐、水下脱险和区块卸载场景也通过。最新日志
  `_work/brain-smoke/run-melee-weapon-gate.log` 含全部 Brain 流程通过标记，
  且无 `MAID_BRAIN_SMOKE_FAIL`。
- 任务搜索区域复测：`MaidBrain.NEARBY_LIVING` 在家园近战模式包含 10 格外目标，
  `TaskBowAttack.searchDimension` 扩展到配置射程。近战和弓箭 AI 在候选记忆为空时不索敌，恢复记忆后
  选中目标；同时复跑 Brain 全流程与主人救援。日志
  `_work/brain-smoke/run-melee-shared-memory.log` 含远程目标感知、家园边沿索敌及全部 Brain 流程通过标记，
  且无 `MAID_BRAIN_SMOKE_FAIL`。
- 主手铁剑近战回归验证 `attackDamage` 修饰符叠加及上游 `20 / attackSpeed` 冷却换算，日志
  `run/client/logs/fml-client-latest.log` 含 `MAID_MELEE_WEAPON_SPEED_PASS` 和
  `MAID_MELEE_WEAPON_DAMAGE_PASS`。
- 弹幕共享记忆后的 Brain 全流程复测通过，日志 `_work/brain-smoke/run-danmaku-memory-alignment.log`
  含远程目标感知、活动切换、工作餐、水下脱险、主人救援和区块卸载通过标记，且无
  `MAID_BRAIN_SMOKE_FAIL`。
- 呼吸导航协调复测验证 IDLE/WORK 环境 AI 在 `GOING_TO_BREATH` 记忆存在时让出导航，
  REST 环境行为仍可运行；低氧上浮、水下呼吸药水、干地主人救援及区块卸载回归均通过。日志
  `_work/brain-smoke/run-breath-ambient-coordination.log` 含完整 Brain 通过标记，
  且无 `MAID_BRAIN_SMOKE_FAIL`。

- Et Futurum 2.6.65 的 `EntityNewBoat` API 已通过 `javap` 核对 `getPassengers`、
  `hasSeat`、`addToBoat` 和 `EntityNewBoatSeat#getBoat`。兼容适配和
  `_work/brain-smoke/EtFuturumBoatSmoke.java` 均可编译，普通无 Et Futurum 的 Brain 集成冒烟通过。
- 独立去混淆客户端加载该官方 JAR 时，Et Futurum 在自身 `ModSounds$CustomSound` 预初始化因
  `Block.field_149769_e` 映射触发 `NoSuchFieldError`，测试未进入女仆登船代码。官方整包实例加载
  324 个 mod 后，当前无 Mesa agent 的 headless 窗口在主菜单渲染阶段反复触发 Angelica FFP shader
  链接错误（`u_MVPMatrix` invariant qualifier 不匹配）；自动测试未进入集成世界。因此实际主 / 副座登船、
  满座拒绝和主人下船后的脱座未在该环境验收。
- 使用同版本 Et Futurum 的 Java 25 精简发布客户端与 Mesa llvmpipe 复测，实际生成主船及副座，
  主人和女仆同乘后拒绝额外乘客，主人近距离下船后女仆自动离座。日志
  `_work/full-pack-smoke/run-etfuturum-boat-retest.log` 含 `TLM_ETFUTURUM_BOAT_PASS`。

## 31. 水下导航、传感器和旧版模型

- `RenderMaid` 载具坐姿复测使用 `_work/broom-model-smoke/BroomModelSmoke.java`，
  覆盖服务端双乘客扫帚座位、客户端同步和五种几何物品渲染。坐姿数据按载具
  `shouldRiderSit()` 生成。禁用 Angelica 后通过，日志 `_work/broom-model-smoke/run-rider-sit-alignment.log`
  含 `BROOM_MODEL_SMOKE_PASS ALL`；默认 Angelica FFP 在 llvmpipe 上仍有已记录的
  `u_MVPMatrix` invariant qualifier shader 链接错误。
- `_work/brain-smoke/run-swim-pose-3.log` 验证完整三维水下路径、终点停止横向漂移、上岸切回陆地
  导航以及低氧绕障。客户端收到游泳姿势，播放 `swim`，上岸后恢复 `walk` 与 `idle`。
  同一场景检查扩展传感器和目标运行顺序，以及不同女仆之间的记忆隔离。
- `_work/brain-smoke/run-heal-meal-2.log` 回归上述 Brain 场景，并验证任务禁食时不消耗食物，
  恢复进食后用一份熟牛肉回复 4.16 点生命。
- `_work/pickup-smoke/run-sensor-route-5.log` 验证可见但不可达的高柱物品被跳过，女仆拾取更远的
  可达物品。经验球、箭、类型过滤和取消事件一并回归。
- `_work/legacy-rhino/run-picnic-render.log` 验证 234 个上游模型 ID、专用动作、两段原版 JS、
  通用造型和随任务切换的饰件。野餐场景同时验证食物渲染、单份消耗、好感及冷却的 NBT 往返。
- `_work/legacy-rhino/run-download.log` 验证从模型浏览器进入上游目录，下载并校验 6309 字节的
  `inu_sakuya-1.0.0.zip`，返回浏览器后可见新增模型组。

## 32. 双客户端、断线重连和维度切换

- 精简 Java 25 实例用主人客户端的集成服务器及一个通过本机回环连接的观察客户端。
  两个客户端均收到女仆的驯服状态、坐姿、近战任务和 `winefox_blue` 模型。
- 主人跨维度到下界时，女仆留在主世界。返回后客户端重新收到女仆和站立状态。
  观察客户端主动断线并重启客户端进程，重连后收到最新状态。服务端检查所有权和实体唯一性。
- 日志 `_work/legacy-rhino/mp-owner.log` 与 `_work/legacy-rhino/mp-watcher-rejoined.log`
  包含 `TLM_MULTIPLAYER_SERVER_PASS` 及两个客户端的 `TLM_MULTIPLAYER_CLIENT_PASS`。

## 33. 对齐分支的 GTNH 2.9.0 回归

- `f7d92ca` 发布包在 241 JAR 隔离副本中输出模组 `preInit`。客户端完成资源加载后退出，
  未观察到进入世界的验收标记。日志 `_work/full-pack-smoke/upstream-alignment-retry.stdout.log`。
- 恢复 Opis 后以 242 个 JAR 启动，运行环境无法提供 AWT 屏幕设备，启动失败。
  日志 `_work/full-pack-smoke/upstream-alignment-242.stderr.log` 含 `java.awt.AWTError: no screen devices`。
  当时的完整客户端尝试未通过。后续通过记录见第 38 节和第 41 节。

## 34. CraftTweaker 祭坛配方

- 精简独立服务端使用 CraftTweaker 3.4.8。启动时加载 ZenScript，验证新增物品配方、
  替换并保留匹配优先顺序，以及删除内置雷击配方。验证红羊毛元数据、金锭矿辞、
  原料顺序不限、配方输出数量、P 点消耗配置和矿辞显示项。
- 两次重载仍只有一份脚本配方。第二次重载在 CraftTweaker 撤销阶段确认 43 条内置配方
  恢复原样且顺序一致。日志 `_work/crafttweaker-smoke/server-ct-3.log` 含
  `TLM_CRAFTTWEAKER_ROLLBACK_PASS` 和 `TLM_CRAFTTWEAKER_PASS`。
- 精简实例额外加载 GTNH 包中 IC2 的 API 类，以供 CraftTweaker 初始化其原版物品和矿辞
  括号处理器。复跑命令为
  `gradlew.bat -I _work/crafttweaker-smoke/init.gradle -PwithCraftTweaker runServer --offline --no-configuration-cache`。
- 去掉 CraftTweaker 后用同一精简独立服务端启动，43 条内置配方顺序一致。
  日志 `_work/crafttweaker-smoke/server-without-ct-2.log` 含 `TLM_WITHOUT_CRAFTTWEAKER_PASS`。

## 35. 好感冷却与旧存档

- Java 25 精简客户端的集成服务端读取含旧工作餐和死亡冷却的 NBT。推进世界时间
  48,000 tick 后重新读入女仆，工作餐冷却仍在，并在第 3 个女仆 tick 到期。
- 书架、野餐席和野餐进食冷却各自独立。等级属性、雷击、死亡降分、胶片复活、
  饰品解锁和降级回归通过。日志 `_work/bauble-smoke/favorability-ticks.log` 含
  `FAVORABILITY_TICK_COOLDOWNS_PASS` 和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 36. 旧版实体基础动作

- 精简 Java 25 客户端验证旧版动作的下界骨骼、第二天的昼夜切换、游戏和系统时钟、
  X/Y/Z 旋转以及同一女仆的随机骨骼选择。没有候选骨骼的模型也可加载。
- 同一进程注册并核对上游全部 234 个模型 ID，回归默认姿势、显式动作、JS、任务饰件、
  骑乘、零食柜和野餐。日志 `_work/molang-model-smoke/run-entity-actions.log` 含
  `LEGACY_ENTITY_ACTIONS_PASS`，完整构建通过。

## 37. 旧版坐垫模型动作

- Java 25 精简客户端读取内置清单并绘制水车、大型招财猫。断言覆盖水轮旋转和原始
  骨骼朝向、招财猫摆动及秒针。另用测试骨骼验证空座与有乘客时的显隐、相对偏航及俯仰插值。
- 日志 `_work/molang-model-smoke/run-chair-actions.log` 含 `LEGACY_CHAIR_ANIMATIONS_PASS`。
  234 个女仆模型 ID、骑乘、零食柜和野餐继续通过。

## 38. 官方 GTNH 2.9.0 独立服务端包

- 使用官方下载站的 `GT_New_Horizons_2.9.0_Server_Java_17-26.zip`。
  保留包内 216 个 JAR，附加本分支发布形态的 JAR。使用 Java 25 和包内 `java9args.txt`，
  通过本机回环启动并生成默认 RWG 世界。
- 服务端到达 `Done`。从控制台召唤一名女仆、执行保存并正常关闭。
  从原版 Anvil 区块读到预期的女仆实体 ID 和自定义名称。
- 完整包中的 CraftTweaker 3.4.8 应用 `tlm_smoke:gold_wool`。
  `_work/full-pack-smoke/official-server-driver.log` 含
  `TLM_GT_NH_OFFICIAL_SERVER_PASS`，完整引擎日志为
  `_work/full-pack-smoke/official-server.stdout.log`。
- 使用签名提交 `41f620f` 构建的发布 JAR 再次加载同一存档。
  `_work/full-pack-smoke/official-server-final-driver.log` 确认启动、召唤、保存、脚本注册
  及正常退出。Anvil 区块中原女仆和新召唤女仆各保留一份。

## 39. 旧版外观条件与女仆护甲

- Java 25 精简客户端验证额外骨骼姿势、反向眨眼、头发、讨食耳朵、生命刻度、
  背包显隐、护甲值与雨天变体、阳历和农历节日。
- 集成服以仙人掌伤害验证整套钻石护甲减伤 80%，只扣所穿装备耐久，护甲损坏后清空对应槽。
  日志 `_work/molang-model-smoke/run-legacy-appearance-final.log` 含
  `LEGACY_APPEARANCE_PASS` 和 `MAID_WORN_ARMOR_PASS`。同一轮回归全部 234 个女仆模型 ID。

## 40. 好感、睡眠、野餐与棋局成就

- 精简 Java 25 集成服验证好感升一级、满级、雷击及 100 点最大生命成就。上床恢复生命，
  重复调起时受独立好感冷却限制。日志为 `_work/bauble-smoke/favorability-achievements-final.log`。
- 真正的五子棋胜局使玩家解锁成就，三类棋盘的原有交互继续通过。
  日志 `_work/board-smoke/achievements.log` 含 `BOARD_SMOKE_PASS ALL CHECKS`。
- 女仆在野餐垫消耗一份食物后，主人获得野餐成就。
  日志 `_work/molang-model-smoke/run-picnic-achievement.log` 含 `MAID_PICNIC_FAVORABILITY_PASS`。

## 41. 官方 GTNH 2.9.0 完整客户端

- 从官方 `GT_New_Horizons_2.9.0.mrpack` 核对全部 241 个模组 JAR 的 SHA-256，文件与归档
  逐一一致，包含 Opis。附加签名提交 `41f620f` 构建的发布 JAR，共 242 个 JAR。
- 使用 Java 25、lwjgl3ify 3.0.42 和 Mesa llvmpipe。预先缓存整合包库文件并使用
  `-Djava.awt.headless=true`。Forge 加载 323 个 mod 容器并到达主菜单。
- 集成服务端加载新世界，`/tlm spawn` 生成的女仆同步到客户端。模型浏览器渲染并缓存五张
  缩略图，客户端保存并正常退出。日志
  `_work/full-pack-smoke/alignment-final-242-headless.stdout.log` 含三个不同的
  `TLM_FULL_PACK_PASS` 标记，缩略图标记重复输出一次。
- 本轮覆盖本模组整包启动和玩法入口。Opis 的 Swing 工具窗及硬件 OpenGL 性能未测量。

## 42. 饰品进食回调

- Java 25 精简客户端的集成服按顺序验证自愈餐、零食柜家庭餐、完成的工作餐和中断的
  工作餐各通知一次。水肺药水照常消耗并返还空瓶，未触发进食回调。
- 专项日志 `_work/brain-smoke/run-bauble-meals-focused.log` 含
  `MAID_BAUBLE_MEAL_HOOKS_PASS`。首次综合冒烟在游泳脱困的空气值断言处结束，
  专项运行验证完进食与药水即退出。完整构建通过。

## 43. 饰品客户端显示同步

- Java 25 精简客户端以非主人身份追踪女仆，未打开容器。验证初次追踪、原地修改
  NBT、更换物品、撤回公开、好感降级、卸下以及离开范围后重新追踪。
- 默认不公开的饰品和锁定槽均未进入显示槽，客户端容器槽保持独立。
  日志 `_work/bauble-smoke/run-display-sync.log` 含
  `MAID_BAUBLE_DISPLAY_SYNC_PASS`。完整构建通过。

## 44. 关闭任务设置后的 AI 刷新

- Java 25 精简客户端验证任务设置页切换和直接关闭。新目标读到刚保存的攻击分类，
  正在执行的旧目标只清理一次，Brain 记忆保留。
- 同一运行回归攻击分类选择、界面编辑、网络同步、重新打开、旧 NBT 和快速移动。
  日志 `_work/attack-list-smoke/run-task-refresh-final.log` 含
  `MAID_TASK_CONFIG_REFRESH_PASS` 和 `ATTACK_LIST_SMOKE_PASS ALL CHECKS`。完整构建通过。
- 同分支复跑游泳专项和 Brain 综合冒烟，均通过水下脱险断言。专项同时验证水下导航、
  上岸切回陆地导航、客户端游泳动画、自愈餐和扩展传感器。综合冒烟继续覆盖水肺药水、
  主人救援、区块救援和方块食物，执行到最后一项近战属性断言。日志为
  `_work/brain-smoke/run-swim-after-task-refresh.log` 和
  `_work/brain-smoke/run-brain-after-task-refresh.log`。

## 45. Brain 外部补给

- Java 25 精简集成服用 Forge 监听器给女仆的正常背包槽提供工作餐、自愈餐、水肺药水、
  主人喂食和弓箭弹药。验证真实的用餐、药水、喂食及箭矢消费。
- 验证库存已有物品时跳过请求、普通弹药查询无副作用、取消后跳过普通监听器、同一库存
  防递归，以及未实际插入库存时请求返回失败。完整构建和 Brain 综合冒烟通过。
  日志 `_work/brain-smoke/run-item-request-verified.log` 含 `MAID_ITEM_REQUEST_PASS`。

## 46. 默认自愈餐与工作餐的结算时机

- Java 25 精简集成服验证熟牛肉在使用开始时回复 4.16 点生命，使用中的食物仍在手中，
  随后只消耗一份，客户端收到 7–9 个红色粒子。日志
  `_work/brain-smoke/run-heal-meal-effects-verified.log` 含 `MAID_BRAIN_HEAL_MEAL_PASS`。
- Brain 综合场景验证中断自愈餐后保留治疗并退回原食物，以及缺 1 点生命时工作餐保持原血量。
  水下绕行探针不绑定主人，使其与后面的主人传送救援场景各自走到预期分支。
  `_work/brain-smoke/run-meal-effects-brain-final.log` 含 `MAID_BAUBLE_MEAL_HOOKS_PASS`、
  `MAID_BRAIN_SWIM_ROUTE_PASS`、`MAID_BRAIN_DRY_OWNER_BREATH_RESCUE_PASS` 和最后的近战通过标记。
  完整构建通过。

## 47. 自定义用餐规则

- Java 25 精简集成服注册三种餐型。工作餐验证默认规则和扩展注册顺序、副手条件、
  从背包借用、即时消费和装备归位。自愈餐验证定时完成回调、原食物引用及中断后归还。
- 零食柜和野餐垫各给自定义规则提供一份食物并写入冷却。同一场景验证了普通熟牛肉野餐
  仍回复生命、增加好感并消耗一份。完整构建通过，日志
  `_work/brain-smoke/run-custom-meals-final.log` 含 `MAID_CUSTOM_MEALS_PASS`。
- Brain 综合复跑固定区块救援探针的随机种子，覆盖饰品进食回调、外部补给、区块救援、
  放置和食用蛋糕，并执行到最后的近战断言。日志
  `_work/brain-smoke/run-custom-meals-brain-final.log`。

## 48. 物品使用速度属性

- Java 25 精简集成服验证每刻推进量按整数截断。2.9 倍率在 16 刻吃完一份面包，
  0 倍率暂停药水，恢复到 5 后应用水肺并归还空瓶。属性可随 NBT 往返。
- 极高倍率下，弓和副手御币都保留蓄力，直到各自的目标 AI 正常发射。
  客户端验证负倍率期间的动作计数，以及同一刻停用后用同一只手开始的新动作。
  完整构建通过，日志 `_work/brain-smoke/run-item-use-speed-verified.log` 含
  `MAID_ITEM_USE_SERVER_PASS` 和 `MAID_ITEM_USE_SPEED_PASS`。
- Brain 综合复跑验证默认弓箭蓄力与冷却、工作餐、水肺、区块救援和近战。
  首次运行的弹幕截图探针在有效截图前失效，延长测试探针的存续后全部通过。
  日志 `_work/brain-smoke/run-item-use-speed-brain-final.log`。

## 49. 就地拾取范围属性

- Java 25 精简集成服在同一个实体快照验证默认 0.5 格、负值夹到 0、
  以及属性修饰符扩大横向和竖向拾取范围。覆盖物品、箭矢、经验球和灵力点。
- 70 格只收取实际范围内的已加载物品，最大有限值查询正常结束。修饰符通过 NBT
  往返，并从服务端同步给实际追踪该女仆的客户端。
- 旧拾取测试通过类型、事件和寻路两组断言。先前把动态掉落物混入边界场景时，
  物品位置变化使边界断言不稳定，最终将边界与客户端追踪验证放入独立专项。
  完整构建通过，`_work/pickup-smoke/run-pickup-range-dedicated.log` 含
  `PICKUP_RANGE_SERVER_PASS` 和 `PICKUP_RANGE_ATTRIBUTE_PASS`。

## 50. 女仆背部横幅

- Java 25 的精简发布客户端使用 Et Futurum 2.6.65，在集成世界实测同一横幅的纯色与叠加图案，
  检查旗杆和旗面截图。背部物品开关、隐身、床上睡姿及上游 `geckolib:sta` 的
  `show_backpack: false` 均通过隐藏断言。`_work/full-pack-smoke/run-maid-banner-fixture.log`
  含 `TLM_MAID_BANNER_PASS`，同目录有 `maid-banner.png`、`maid-banner-plain.png` 和
  `maid-banner-hidden.png`。
- 未安装 Et Futurum 的发布客户端仍渲染背部铁剑，并遵循显示开关。
  `_work/full-pack-smoke/run-maid-banner-optional.log` 含 `TLM_MAID_BANNER_OPTIONAL_PASS`。
- JDK 25 完整构建通过。旧的本地 Minecraft 参考 JAR 曾导致发布包遗漏继承方法的 SRG 映射；
  重新生成参考 JAR 后，确认 `BlockSnackCabinet` 调用 `func_149711_c`，两组发布客户端均进入世界。

## 51. 自定义钓鱼类型

- Java 25 精简发布客户端在集成世界注册两种匹配同一物品的钓鱼类型。首个类型生效，
  任务条件认出自定义钓具，Brain 骑乘钓鱼使用其工厂在指定玻璃方块下钩，鱼钩在水外保持有效。
- 换成原版钓竿后旧钩清理且原钓具耐久不变。原版钓竿随后在水面下钩；探针推进咬钩计时后，
  由正常收杆逻辑消耗一点耐久。完整构建通过，`_work/full-pack-smoke/run-fishing-types-retest.log`
  含 `TLM_MAID_FISHING_TYPES_PASS`。

## 52. 女仆佩戴的 3D 背包

- Java 25 精简发布客户端逐一渲染小、中、大、工作台、末影箱、熔炉及储液背包。
  七种截图均与空背包及其余模型不同，检查了背部挂点、模型方向和贴图。
  背包显示开关、隐身、床上睡姿和 `geckolib:sta` 模型清单均通过隐藏断言。
- 完整构建通过。`_work/full-pack-smoke/run-backpack-models-production.log` 含
  `TLM_MAID_BACKPACK_PASS`，该目录的 `backpack-*.png` 为渲染截图。

## 53. 坐垫模型切换

- Java 25 精简发布客户端通过 `GuiChair` 点击课桌模型，经真实客户端和集成服网络验证
  改用 0.75 格座高、关闭跟宠骑乘、恢复重力，原乘客离座，客户端收到新设置。
- 同场景再发只带模型 ID 的旧格式包，模型切换后保留原设置。完整构建通过，
  `_work/full-pack-smoke/run-chair-model-switch-retest.log` 含 `TLM_CHAIR_MODEL_SWITCH_PASS`。

## 54. 外部坐垫包

- Java 25 精简发布客户端从目录加载上游 Gecko `geckolib:qingluka`，从 ZIP 加载旧式日式抽奖机。
  世界渲染截图验证两者各自的几何和贴图，并在 Gecko 控制器启动后采样，确认 `parallel0` 改变姿势。
- 同一 ZIP 验证 `extra_textures` 的上游变体 ID、共享几何和换色贴图，缺失模型被跳过。
  创造栏为变体生成独立物品并存入座高和骑乘、重力设置，Forge 为该物品选中坐垫渲染器。
  同 ID 的女仆模型仍可独立注册。完整构建通过，`_work/full-pack-smoke/run-custom-chair-packs-verified.log`
  含 `TLM_CUSTOM_CHAIR_PACK_PASS`。

## 55. 外部坐垫旧版脚本

- Java 25 精简发布客户端从目录和 ZIP 加载测试脚本。验证乘客身份与朝向、维度、跨日时间和天气，
  并通过骨骼值与截图确认偏移、旋转、部件显隐和 `GlWrapper` 整模平移。
- 两个同款坐垫以及卸下乘客后的坐垫均回到各自空座姿态。受限的 Java 调用只停用对应脚本，
  同一清单中的后续脚本继续执行。回归内置水车和上游 `pajinyi` 女仆模型的 `arm.js`、`float.js`。
  完整构建通过，`_work/full-pack-smoke/run-chair-legacy-scripts-production.log` 含
  `TLM_CHAIR_LEGACY_SCRIPT_PASS`。

## 56. 坐垫模型浏览与详情

- Java 25 精简发布客户端从服务端的潜行右键交互打开坐垫窗口。验证内置与外部包各有独立页签，
  切包后模型列表随之刷新，使用 lwjgl3ify 文本事件输入模型名称可跨包搜索。
- 详情在同一 Forge 窗口打开。验证乘客只挂到预览实体，支持拖动旋转、右键平移和地面开关。
  Esc 返回保留搜索结果，应用外部模型后客户端收到服务端同步的 1.5 格座高、禁骑和无重力设置。
- 完整构建通过。`_work/full-pack-smoke/run-chair-browser-final.log` 含 `TLM_CHAIR_BROWSER_PASS`，
  `screenshots/chair-browser-*.png` 记录模型列表、外部包、详情和乘客预览。

## 57. 扫帚物品栏快捷键

- Java 25 精简发布客户端通过 lwjgl3ify 的键盘和鼠标输入队列触发物品栏绑定。
  驾驶扫帚时用鼠标绑定打开自己的后座女仆，服务端创建女仆容器，客户端窗口编号一致。
- 步行、后座为空或同乘女仆属于他人时，键盘绑定打开玩家物品栏。错误扫帚 ID 或
  已经下车时的请求保持当前窗口。JDK 25 完整构建通过，
  `_work/full-pack-smoke/run-broom-inventory-raw-input.log` 含 `TLM_BROOM_INVENTORY_PASS`。

## 58. 扫帚控制器扩展

- Java 25 精简发布客户端加载测试扩展。验证各扫帚独立创建控制器、共乘时按优先级和
  注册顺序选择、扩展可以接管旋转与位移，以及旋转改变匹配条件后飞行回调重新选择。
- 通过实际的跳跃骑乘包验证默认控制器升空、只有玩家时无法起飞，以及驾驶者下车后扫帚下落。
  客户端跟踪扩展设置的偏航和俯仰。专项用跨越 ±180° 的转向和随后到达的纯位移更新，
  验证朝向仍沿短弧插值至目标。
- JDK 25 完整构建通过。`_work/full-pack-smoke/run-broom-controls-final.log` 含
  `TLM_BROOM_CONTROL_PASS`。

## 59. 女仆举盾

- Java 25 精简发布客户端加载 GTNH 2.9.0 的 Battlegear 2 1.6.8-backhand。铁盾立即挡下正面箭矢并
  扣减耐久。调整被动举盾属性后验证结束时机，反向箭矢正常命中，换下盾牌停止举盾。
- 骑乘近战任务对攻击距离外的目标举盾，客户端收到副手使用状态并识别 Gecko 的盾牌条件。
  斧击先被格挡，再禁止该盾牌举起 100 tick。冷却内箭矢正常伤害，冷却后恢复举盾。
  任务切换停止主动举盾，盾牌破损只清空副手。日志
  `_work/full-pack-smoke/run-maid-shield-game.log` 含 `TLM_MAID_SHIELD_PASS`。
- 移除 Battlegear 2 后仍能进入世界。普通副手物品不触发举盾，箭矢正常伤害。
  `_work/full-pack-smoke/run-maid-shield-optional-game.log` 含 `TLM_MAID_SHIELD_OPTIONAL_PASS`。
  JDK 25 完整构建通过。

## 60. 女仆友伤和受伤事件

- Java 25 精简发布客户端验证无队伍的主人伤害封顶 2 点，同队玩家射出的箭按五分之一结算，
  无关玩家的箭保留原伤害。
- 测试扩展分别监听女仆事件和 Forge 原版事件，核对原始伤害、友伤调整、护甲、吸收和饰品的顺序。
  三个阶段均可取消，后两阶段可修改伤害。最终阶段取消时只阻止扣血，已结算的吸收仍然消耗。
- JDK 25 完整构建通过，API JAR 含三个事件。`_work/full-pack-smoke/run-maid-damage-events.log`
  含 `TLM_MAID_DAMAGE_EVENTS_PASS`。
- 同一发布包复测 Battlegear 2 的女仆举盾。给测试僵尸装备头盔，避免日晒干扰近战距离断言。
  `_work/full-pack-smoke/run-maid-damage-events-shield-helmet.log` 含 `TLM_MAID_SHIELD_PASS`。

## 61. 女仆近战命中与死亡事件

- Java 25 精简发布客户端验证取消近战前置事件、目标拒绝伤害、正常命中和武器破损。
  确认后置事件在武器耐久结算后触发，并在任务追加攻击前报告主攻击结果。
- 分别由饰品、女仆死亡事件和 Forge 死亡事件拦截致死伤害，验证生命、好感和装备。
  确认正常死亡清除火焰及药水，只生成一座墓碑。剑、饰品和胶片各一件，重复调用不再掉落。
- 首次启动在原版集成服握手阶段失败，重启后全部断言通过。
  `_work/full-pack-smoke/run-maid-combat-lifecycle-retry.log` 含 `TLM_MAID_COMBAT_LIFECYCLE_PASS`。
  同一发布包通过受伤事件回归，见 `_work/full-pack-smoke/run-maid-combat-lifecycle-damage-regression.log`。
  JDK 25 完整构建通过。

## 62. 女仆击杀记录与成就

- Java 25 精简发布客户端验证近战和女仆箭的击杀归属、不同女仆独立计数及离线主人。
  玩家直接击杀和被 Forge 取消的死亡均不计入。验证上游旧 NBT 字段、存档读写和胶片恢复。
- 对原版末影龙头部调用实际弹幕命中逻辑。普通弹幕被阻挡，穿末影弹幕可击杀并归属女仆。
  死亡被取消时不计数，仅掉落被取消时仍计数。
- 主人解锁全部五项成就。总击杀和史莱姆挑战分别首次给予 50 经验，后续击杀无重复奖励。
  JDK 25 完整构建通过，`_work/full-pack-smoke/run-maid-kill-record.log` 含
  `TLM_MAID_KILL_RECORD_PASS`。

## 63. 女仆钓鱼结算事件

- Java 25 精简发布客户端以骑乘钓鱼任务创建自定义鱼钩。推进咬钩计时后走正常收杆，
  确认事件收到自定义抽取和追加的掉落。取消时使用指定的鱼竿耐久值，跳过战利品、经验、
  成就和收杆后回调。
- 成功收杆用事件替换的附魔书及鱼各掉落一份，各生成一个经验球，同时解锁两项成就。
  无效掉落条目被忽略。换回原版鱼竿后，仍由 Forge 抽取战利品并消耗 1 点耐久。
- JDK 25 完整构建通过，API JAR 含 `MaidFishedEvent`。
  `_work/full-pack-smoke/run-maid-fished-event.log` 含 `TLM_MAID_FISHED_EVENT_PASS`。

## 64. 家园日程切换寻路

- Java 25 精简开发客户端的集成服验证 WORK 切到 IDLE 时，已在新范围内的女仆仍立即前往
  新中心。途中再次切换日程会改道，进入按方块坐标计算的 3 格到达范围后释放该目标。
- 验证坐下和恐慌时保留请求，恢复移动后完成。封住路径时普通目标仍可运行，拆掉障碍后
  自动重试。远离家园仍可传送回安全落脚点，关闭 home 会清除剩余请求。
- JDK 25 完整构建通过。`_work/brain-smoke/run-home-schedule-walk-enclosed.log` 含
  `TLM_HOME_SCHEDULE_PASS`。

## 65. 女仆同伴通过木门和栅栏门

- Java 25 精简开发客户端集成服验证领路女仆开启木门及栅栏门后，附近同伴的有效路径即使
  直接以门后方块为航点，也能使门保持开启。领路女仆先通过后，等同伴越过门口才关闭。
- 朝远离方向行走的同伴不会阻止关门，取消通行路径后下一 tick 关闭门；红石供电门保持开启。
  `_work/brain-smoke/run-maid-door-hold-finished.log` 含 `TLM_MAID_DOOR_PASS`。
- JDK 25 完整构建通过。

## 66. 野餐垫入座距离

- Java 25 精简客户端 Brain 集成场景放置带面包的野餐垫。女仆与中心方块中心的距离为
  2.7 格，超过其最近实际座位 1.5 格的判定范围，但小于上游入座半径 √8。
  女仆仍然入座并取走一份食物。
- 同一轮 Brain 回归通过，`_work/brain-smoke/run-brain-picnic-radius-pass.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS`。

## 67. 娱乐点入座距离

- Java 25 精简客户端 Brain 集成场景将女仆放在键盘娱乐点中心外 1.8 格处，并验证
  日程为 IDLE 时启动居家 AI、抵达目标后入座。
- `_work/brain-smoke/run-brain-joy-radius-verified.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS`，JDK 25 完整构建通过。

## 68. 女仆床入睡距离

- Java 25 精简客户端 Brain 集成场景将休息日程女仆放在床中心外 1.8 格，验证寻床 AI
  识别中心到达范围并触发睡眠座位。方块仍标记占用但没有座位实体时，不会再次占床。
- `_work/brain-smoke/run-brain-bed-radius.log` 含 `MAID_BRAIN_SCHEDULE_MEAL_PASS`。

## 69. 家庭餐优先于娱乐点

- Java 25 精简 Brain 集成场景让 IDLE 女仆附近同时有零食柜和更近的键盘娱乐点。
  AI 先选择并食用家庭餐。
- `_work/brain-smoke/run-brain-home-meal-priority.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS`。
- 同一 Brain 集成回归覆盖居家床、娱乐、家庭餐和水下脱险行为，完整日志均通过。
  `_work/brain-smoke/run-brain-home-retry-cadence.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS` 与 `MAID_BRAIN_SWIM_ROUTE_PASS`。

## 70. 大半径家园目标搜索

- Java 25 精简 Brain 集成场景将 IDLE 家园半径设为 24 格，把女仆放在中心，零食柜放在
  约 13 格外但仍处于家园半径内。居家目标搜索能发现并验证该柜可用。
- `_work/brain-smoke/run-brain-home-wide-search.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS` 与 `MAID_BRAIN_SWIM_ROUTE_PASS`。

## 71. Brain 随机闲逛回归

- Java 25 完整构建及精简 Brain 集成回归验证随机闲逛、活动切换及水下脱险正常。
  `_work/brain-smoke/run-brain-speed-ratio.log` 含
  `MAID_BRAIN_SCHEDULE_MEAL_PASS` 与 `MAID_BRAIN_SWIM_ROUTE_PASS`。
- 导航速度按基础移速比例换算：上游 0.7、移植 0.35 时，任务路径 modifier 使用两倍值。
- Brain 随机闲逛、可用目标权重及鹦鹉注册名兼容复测通过。精简客户端日志
  `_work/brain-smoke/run-brain-look-weight-recheck.log` 含 `MAID_BRAIN_PARROT_LOOK_ID_PASS`、
  `MAID_BRAIN_SCHEDULE_MEAL_PASS` 与 `MAID_BRAIN_SWIM_ROUTE_PASS`。注视行为按附近可用目标类型
  加权，并识别 `Parrot` / `EntityParrot` 和常见命名空间格式。
- Brain 冒烟验证受伤但没有 `NEAREST_HOSTILE` 时坐姿保持、逃跑 AI 不启动；出现可见苦力怕后
  清除坐下命令且逃跑 AI 可启动，通过
  `MAID_BRAIN_PANIC_MEMORY_PASS`，见 `_work/brain-smoke/run-brain-panic-hostile-memory.log`。
  Et Futurum 共乘分支的新增运行时断言尚未通过验证：开发实例启动该可选 jar 时因
  `Block.field_149769_e` 缺失而在 Et Futurum 预初始化失败。
- PANIC 逃跑落点采用随机避开威胁的导航候选；同一 Brain 集成冒烟复验持续验证
  女仆从可见苦力怕处逃离并进入已有活动/水下回归，日志
  `_work/brain-smoke/run-brain-panic-random-escape.log` 含日程餐食与水下寻路通过标记。
- Brain 冒烟验证挤奶目标来自当前工作搜索范围的可见实体快照，并在库存无输出空槽时不启动；
  释放空副手后将奶桶放入手部输出槽，通过 `MAID_BRAIN_MILK_SENSOR_SLOT_PASS`。
- Brain 冒烟验证剪毛任务从可见实体记忆中选择通用 Forge `IShearable` 目标，使用主手剪刀完成
  Mooshroom 剪毛并生成掉落，并断言扫描间隔为 12–23 tick，通过
  `MAID_BRAIN_SHEAR_MEMORY_PASS`。
- Brain 冒烟断言钓鱼任务未骑乘找座位间隔为 12–23 tick，骑乘船后找水间隔为 100–199 tick，
  通过 `MAID_BRAIN_FISHING_SCAN_RATE_PASS`。完整构建通过。
- `_work/brain-smoke/run-farm-work-search-final.log` 含 `MAID_BRAIN_FARM_SEARCH_ORDER_PASS` 和
  `MAID_BRAIN_FARM_HOME_RANGE_PASS`。在独立地块验证就近播种先于外圈收割、同层先于更高层、普通耕作跳过
  上方有碰撞的地块，以及可可仍能在遮挡下播种。在高空平台用 16 格 home 半径验证跳过断路地块、安装到达
  10 格外作物的路径、丢失路径后释放目标，并从最近工作点复扫。成功地块释放后等待至少 5 tick，无地块时
  退避 120–239 tick。跟随模式拒绝主人 9 格外地块并接受 7 格内地块。JDK 25 完整构建和精简 Brain 回归均通过。
- `_work/brain-smoke/run-farm-harvest-plant.log` 中的 `MAID_BRAIN_FARM_HARVEST_PLANT_PASS`
  验证混合种子时仅消耗适合地块的副手种子、持锄收割并在同一 tick 补种，以及播种或收割各自能解锁成就。
  测试作物拒绝 `canEntityDestroy` 时保持原样，成就仍锁定。完整构建与 Brain 回归通过。
- `_work/brain-smoke/run-farm-cocoa-log.log` 含 `MAID_BRAIN_FARM_COCOA_LOG_PASS`。验证女仆以
  有遮挡的丛林原木为工作点，一次种下两株贴向同一原木的可可，替换草丛，保留原有果荚和实心障碍。
  选中的副手堆栈有一颗种子时只种第一面，背包里的备用种子保持原数。目标侧面被堵后不扣种子，成熟果荚仍可收割。
  JDK 25 完整构建及精简客户端 Brain 回归通过。
- `_work/brain-smoke/run-farm-surrounding.log` 含 `MAID_BRAIN_FARM_SURROUNDING_PATH_PASS`。
  高空平台上的路绕到地块南面。中心和迎面接近点的路径均超出交互距离，可可和西瓜任务能选出侧面路线，
  分别在路线终点执行播种和收割。完整构建和 Brain 回归通过。
- `_work/brain-smoke/run-farm-sugar-cane.log` 含 `MAID_BRAIN_FARM_SUGAR_CANE_PASS`。
  验证流动水旁的草丛可被替换，放置后甘蔗通过原版存活检查并从副手扣一根。收割只移除上层，
  选点后被液体占据时保留种子，普通冰不算灌溉水源。JDK 25 完整构建及精简 Brain 回归通过。
- `_work/brain-smoke/run-farm-melon-silk.log` 含 `MAID_BRAIN_FARM_MELON_SILK_PASS`。
  验证未成熟或种类不匹配的瓜茎不会触发收割，副手丝触仍以普通方式收割。主手丝触掉落一颗整西瓜到地面并扣工具耐久，
  工具损坏后清空主手，关闭 `doTileDrops` 时没有整瓜掉落。南瓜收割不扣丝触工具耐久。完整构建和 Brain 回归通过。
- `_work/brain-smoke/run-farm-snow.log` 含 `MAID_BRAIN_FARM_SNOW_PASS`。验证清雪跳过整块雪，副手铲子
  不消耗且清除雪层仍发送破碎效果。主手铲子从四层雪得到四个雪球并消耗一次耐久，最后一次仍入库并清空工具。
  JDK 25 完整构建及精简客户端 Brain 回归通过。
- `_work/brain-smoke/run-farm-replaceable-planting.log` 含 `MAID_BRAIN_FARM_REPLACEABLE_PLANTING_PASS`。
  验证耕地上的草丛能换成小麦、灵魂沙上的草丛能换成下界疣，每次只扣一份种子。选点后被水占据时保留原状和种子，
  直接调用播种回调也返回零成本。JDK 25 完整构建和精简客户端 Brain 回归通过。
- `_work/brain-smoke/run-farm-double-plant.log` 含 `MAID_BRAIN_FARM_DOUBLE_PLANT_PASS`。验收从高一格的平台
  选中玫瑰丛上半，清除两半并入库一份正确品种。验证孤立上半无掉落、清理残缺植物时保留附近的石块，
  以及任务仍会清除蕨而跳过枯灌木。JDK 25 完整构建和精简客户端 Brain 回归通过。

## 72. 玩家外观命名彩蛋

- Java 25 精简客户端验证 `=>Notch` 立即使用 Steve 皮肤与宽臂几何，Mojang 皮肤下载完成后用同一
  女仆渲染器绘制已上传的皮肤。两套几何均检查了手部定位骨骼，也验证了细臂宽度、改回普通名字恢复模型、
  坐下和骑乘动作、副手物品使用、64×32 镜像肢体，以及 64×64 皮肤外层和独立左臂。运行日志
  `_work/brain-smoke/run-player-maid-isolated.log` 含 `MAID_PLAYER_APPEARANCE_PASS` 与
  `MAID_PLAYER_REMOTE_SKIN_PASS`。
- 本地冒烟脚本可设置 `TLM_PLAYER_MAID_SMOKE=1`，通过现有 `_work/brain-smoke/init.gradle`
  运行 `runClient` 来单独检查玩家外观。远程皮肤断言需要能访问 Mojang。JDK 25 完整构建通过。
- 常规 Brain 独立复跑通过，水下绕障和农场搜索断言见 `_work/brain-smoke/run-brain-after-player-maid.log`。

## 73. 模型包命名彩蛋

- JDK 25 精简客户端使用上游目录包的 `moesumika` 验证命名换装、大小写和移除名字后恢复所选模型。
  通过模型下载注册入口装入 ZIP 后，在同名场景中验证 UTF-8 SHA-1 优先于明文，额外贴图参与匹配，
  直接使用摘要作为名字不会解锁，以及玩家名规则优先。
- 浏览器渲染上游占位缩略图。点击彩蛋条目不触发选择，普通模型可正常选用。
  定向日志 `_work/model-egg-smoke/client.log` 含 `MODEL_EGG_SMOKE_PASS`。完整构建通过。

## 74. 模型头部装饰与背包展示格

- Java 25 精简客户端验证服务端把展示格的红色羊毛同步为保留颜色的一份副本。关闭背部物品
  和背包显示后，仍在女仆渲染器中记录到羊毛位于头部装备玻璃上方。
- 从 ZIP 装入 `show_custom_head=false` 的模型和贴图变体，验证两种头部装饰均隐藏，铁剑仍只在背部绘制一次。
  把展示格替换为苹果再清空，验证苹果只同步、清空后客户端移除展示副本。
- `_work/custom-head-smoke/client.log` 含 `CUSTOM_HEAD_SMOKE_PASS`。JDK 25 完整构建通过。

## 75. 女仆装备栏的玩家头颅

- Java 25 精简客户端接收服务端同步的头部装备，使用本地皮肤缓存夹具验证原版
  `TileEntitySkullRenderer` 实际绑定 `SkullOwner` 指定的纹理。
- 另验证旧式字符串资料、无主人和无效资料的默认皮肤回退，以及模型关闭头部装饰时跳过头颅绘制。
  `_work/custom-head-smoke/player-skull-final-client.log` 含 `MAID_PLAYER_SKULL_PASS`。

## 76. 任务与日程切换成就

- JDK 25 精简客户端集成服通过两个消息处理器和服务端任务队列验证。非主人、未知任务、待机选择和原日程
  均不会误解锁，日程实际变更可独立解锁，接受非待机任务后解锁任务成就。重复处理后两项统计仍各为 1。
- `_work/brain-smoke/run-maid-switch-achievements.log` 含 `MAID_SWITCH_ACHIEVEMENTS_PASS`，完整构建和 Brain 回归通过。

## 77. 主人喂药与清除药效

- JDK 25 精简客户端集成服通过 `EntityMaid#interact` 验证，潜行右键时饮用药水同时施加瞬间治疗和持续加速，
  饮用者为女仆，主人收到空瓶。牛奶保留自定义不可由牛奶治疗的效果，清除其他效果，返还空桶并解锁「邪气退散」。
- 普通右键奶桶仍打开界面，喷溅药水不进入喂药交互，创造模式保留奶桶。日志
  `_work/brain-smoke/run-maid-potion-interaction.log` 含 `MAID_POTION_INTERACTION_PASS`，完整构建与 Brain 回归通过。

## 78. 女仆经验装瓶

- 精简客户端集成服通过 `EntityMaid#interact` 验证普通提取、潜行按经验或空瓶数限制批量提取、创造模式扣空瓶，以及
  每瓶扣 12 点经验。产物在玩家脚边掉落，生成受阻时保留经验和空瓶。低于 12 点经验不触发成就，成功后只解锁一次。
- 剩余经验通过 NBT 往返验证。`_work/brain-smoke/run-maid-xp-bottling.log` 含 `MAID_XP_BOTTLING_PASS`，
  JDK 25 完整构建和 Brain 回归通过。
- 后续更正：本节直调女仆交互只观察内部扣减暂态，没有覆盖玩家外层的创造恢复和生存销毁事件。
  AUD-104 已改由原生玩家完成，实际发布包八场景 / 86 项结果见第 431 节；不改写本节旧日志。

## 79. 鞍抱女仆

- 精简客户端集成服验证主人用鞍抱起女仆，关闭家园并单次解锁「公主抱」。已有乘客或禁用骑乘的女仆
  无法抱起。站立与潜行的高度偏移、抱起时的 NBT 存档以及低顶空间内放下均通过服务端断言。
- 用客户端原版右键流程触发抱起和右键空气放下，验证客户端提示、前向位置、双方的骑乘状态同步和鞍未消耗。
  `TLM_SADDLE_SMOKE_ONLY=1` 的独立场景日志 `_work/brain-smoke/run-maid-saddle-focused.log`
  含 `MAID_SADDLE_CARRY_SERVER_PASS` 与 `MAID_SADDLE_CARRY_NETWORK_PASS`。
- JDK 25 完整构建与 Brain 回归通过，见 `_work/brain-smoke/run-maid-saddle-regression.log`。
  跨维度解除骑乘和旧版自定义模型抱姿仍待专项实机验证。

## 80. 主人潜行右键解除骑乘

- 精简客户端集成服通过 `EntityPlayer#interactWith` 验证主人让女仆离船并放下其乘客，
  当次保留坐姿，下一次在地面切换坐姿。非主人无法解除骑乘，河童罗盘和背包交互优先。
- 实际调用坐垫的自动载客逻辑验证第 59 tick 仍拒绝重新入座，第 60 tick 可重新入座。
  同时验证鞍遵守冷却且骑乘不消费鞍。Et Futurum 双人船未在精简环境中加载。
- `_work/brain-smoke/run-maid-dismount.log` 含 `MAID_DISMOUNT_INTERACTION_PASS`。
  JDK 25 完整构建和 Brain 回归通过。

## 81. 好感度道具右键

- 精简客户端集成服通过 `EntityPlayer#interactWith` 验证普通右键加减 64 点、潜行加减 1 点、扣分降级和归零、
  满好感设为 384 点、降级时更新最大生命并钳制当前生命。生存模式下三种道具均可重复使用。
- 非主人无效。主人使用道具时不会打开界面、切换坐姿或解除骑乘。
  `_work/brain-smoke/run-maid-favorability-tool.log` 含 `MAID_FAVORABILITY_TOOL_PASS`，JDK 25 完整构建和 Brain 回归通过。

## 82. 空魂符收回女仆

- 精简客户端集成服通过 `EntityPlayer#interactWith` 验证非主人无法收回。主人收回后原实体移除，载具和乘客各自解除骑乘。
- 收放两方向均验证第 19 tick 仍有冷却且第 20 tick 开放。Forge 拒绝生成时保留原来的完整魂符，可立即重试。
  恢复后保留 UUID、主人、名字、经验和手持物，家园模式关闭，累计获得女仆数不变。
- `_work/brain-smoke/run-maid-smart-slab.log` 含 `MAID_SMART_SLAB_CAPTURE_PASS`，JDK 25 完整构建和 Brain 回归通过。

## 83. 女仆与物品转换事件

- 精简客户端集成服在 Forge 总线上分别订阅事件基类和 `ToMaid`。魂符、照片和胶片保存时，
  `ToItem` 写入的字段进入物品 NBT。恢复时 `ToMaid` 收到尚未读取 NBT 的女仆，修改名字后生成的女仆使用新名字。
- Forge 拒绝魂符生成时，原物品 NBT 不受监听器对副本的修改影响，重试可恢复女仆。
  胶片的转换事件收到已清理的死亡数据，恢复时不复制原经验或装备。
- `_work/brain-smoke/run-maid-item-transform.log` 含 `MAID_SMART_SLAB_CAPTURE_PASS` 和 `MAID_ITEM_TRANSFORM_PASS`。
  JDK 25 完整构建和 Brain 回归通过，API JAR 与模组 JAR 均含事件基类和两个子类。

## 84. 主人潜行右键喂金苹果

- 通过集成服 `EntityPlayer#interactWith` 验证普通右键和非主人不会触发喂食，主人潜行喂食优先于解除骑乘。
  普通和附魔金苹果分别核对生命恢复、伤害吸收、抗性和抗火的等级与时长，先喂普通再喂附魔时伤害吸收从 4 点升至 16 点。
- 生存和创造均消耗一枚，堆叠剩余物保留自定义名字，耗尽清空手持槽。仅附魔金苹果授予「Good Apple」，重复喂食不重复解锁。
- `_work/brain-smoke/run-maid-golden-apple.log` 含 `MAID_GOLDEN_APPLE_FEED_PASS`，JDK 25 完整构建和 Brain 回归通过。

## 85. 女仆准星交互提示

- 精简客户端在 Forge HUD 事件中注入自家女仆和附魔金苹果，确认准星右侧绘制物品图标、上游问号图标及换行提示。
  截图见 `run/client/screenshots/maid-interaction-tip.png`。
- 核对八项配置均可编辑、金苹果开关即时影响提示，以及普通金苹果、喷溅药水、空白命名牌、
  背包剪刀和主人转换工具的筛选。集成服通过 `EntityPlayer#interactWith` 验证主人使用已命名的命名牌。
- `_work/brain-smoke/run-maid-tip-overlay.log` 含 `MAID_TIP_OVERLAY_PASS` 和 `MAID_NAMED_TAG_PASS`。
  JDK 25 完整构建和 Brain 回归通过，Et Futurum 双人船的提示抑制仍待整包实测。

## 86. 普通指南针显示任务区域

- 精简客户端走原版实体右键发包流程。收到工作、休息和睡觉三个中心及服务端半径，核对 30 秒预览期限。
  截图 `run/client/screenshots/maid-compass-area.png` 确认三色范围、标签、女仆高亮及指南针准星提示。
- SimpleImpl 编解码往返覆盖负维度 ID、原点和缺失的日程点。配置菜单同时验证九个 HUD 开关均可编辑。
- `_work/brain-smoke/run-maid-compass-area.log` 含 `MAID_COMPASS_CODEC_PASS` 和 `MAID_COMPASS_PREVIEW_PASS`。
  JDK 25 完整构建和 Brain 回归通过。

## 87. 空白命名牌编辑

- 精简客户端走原版实体右键和 SimpleImpl 提交流程。取消与空白确认保留物品，改变窗口尺寸后保留草稿。
  确认含中文的名称后，生存模式消耗一张，客户端收到名称和始终显示选项，女仆渲染器接受该标签。
  截图见 `run/client/screenshots/maid-name-tag.png`。
- 服务端验证拒绝无效名称、非主人、超距和提交前换成已命名的命名牌。创造模式确认后保留命名牌，
  名称与始终显示选项可经 NBT 往返恢复。已命名的命名牌仍通过原版交互生效。
- `_work/brain-smoke/run-maid-blank-name-tag-recheck.log` 含 `MAID_NAME_TAG_NETWORK_PASS`、
  `MAID_BLANK_NAME_TAG_PASS` 和 `MAID_NAME_TAG_SERVER_PASS`。JDK 25 完整构建和 Brain 回归通过。

## 88. 女仆背包装备与剪除

- 集成服通过 `EntityPlayer#interactWith` 核对主人归属、生存与创造模式消耗、
  「Pack It Up」成就、剪刀耐久及第 19 和第 20 tick 的冷却边界。玩家冷却覆盖与另一名女仆的交互。
- 大背包换成水箱时返还旧背包并掉落超出新容量的物品，剪下水箱后验证容器物品和 1250 mB 水量。
  创造玩家物品栏已满时，旧背包落在玩家身边。
- 用 Forge 方块快照恢复状态拒绝掉落实体生成。换包失败时保留溢出槽、新旧背包，剪下失败时保留已装备背包。
  恢复掉落后在同一 tick 重试，验证换装正常完成。
- `_work/brain-smoke/run-maid-backpack-final.log` 含 `MAID_BACKPACK_INTERACTION_PASS`、
  `MAID_BLANK_NAME_TAG_PASS` 和 `MAID_NAME_TAG_SERVER_PASS`，没有 Brain 断言失败。
  完整 Brain 回归与 JDK 25 构建通过。背包冒烟安排在 AI 行为断言之后，避免改动寻路场景的共享随机状态。

## 89. 女仆骑乘开关

- 集成服通过 `EntityMaid#mountEntity` 核对关闭骑乘时拒绝普通船、坐垫和扫帚乘客座，
  活动用 `EntitySit` 仍可乘坐，重新开启后普通船恢复可用。
- `_work/brain-smoke/run-maid-mount-rideable.log` 含 `MAID_MOUNT_RIDEABLE_PASS`、
  `MAID_BACKPACK_INTERACTION_PASS` 和 `BUILD SUCCESSFUL`。完整 Brain 回归通过。

## 90. 女仆防止踩坏耕地

- 精简客户端定向冒烟直接调用落地处理，确认女仆不改变湿润耕地及其 metadata，跌落距离仍被清零。
  同一场景中的普通奶牛仍按 1.7.10 原版规则把耕地踩成泥土。
- `_work/brain-smoke/run-maid-farmland-focused.log` 含 `MAID_FARMLAND_TRAMPLE_PASS` 和 `BUILD SUCCESSFUL`。

## 91. Et Futurum 霜冰甘蔗灌溉

- Et Futurum 2.6.65-GTNH 的 `etfuturum:frosted_ice` 与甘蔗底座相邻时，女仆播种检查允许种植，
  原版甘蔗存活检查也通过；普通水源保持原行为，干燥底座的播种与存活检查均拒绝。
- RFG 生成的 mixin JSON 登记 `BlockReedMixin`，主 jar 清单通过 `MixinConfigs` 引用该配置。
  完整构建通过，`_work/frosted-ice-smoke/run-final.log` 含 `TLM_FROSTED_ICE_IRRIGATION_PASS`。
  该切片只涉及甘蔗方块兼容，不运行完整 Brain 回归。
- 精简客户端复跑命令为 `gradlew.bat -I _work/frosted-ice-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`。
  该 init 脚本使用本地 Et Futurum jar 经 RFG deobfuscate 后的开发依赖。

## 92. 骑乘讨食活动范围

- 完整 Brain 集成服在主人持蛋糕且女仆同乘时，分别切换日程对应活动。`RIDE_IDLE` 会启动讨食，
  `RIDE_WORK` 不会启动上游仅注册在骑乘待机活动中的 `MaidRideBegTask`。
- `_work/brain-smoke/run-ride-beg-activity.log` 含 `MAID_RIDE_BEG_ACTIVITY_PASS`，并通过完整 Brain 流程及构建。

## 93. 五子棋段位提升反馈

- 五子棋集成冒烟将女仆既有胜场设为 2，再由主人获胜跨入第二段。
  服务端只给该对局主人发送升段消息，客户端收到本地化提示并播放粒子与升级音效。
- `_work/board-smoke/run-rank-up.log` 含 `Congratulations! Your maid's Gomoku skill improved!`、
  五子棋胜场记录及三种棋局 `BOARD_SMOKE_PASS ALL CHECKS`。完整构建通过。
  新增客户端网络消息，因此另运行完整 Brain 回归。

## 94. 女仆任务手册扩展事件

- 精简集成客户端点击女仆主界面的任务手册按钮，Forge 事件监听器收到当前女仆和任务。
  未切换屏幕时打开内置任务手册，保留原有默认行为。
- `_work/gui-event-smoke/run.log` 含 `MAID_GUIDE_EVENT_PASS`，完整构建通过。

## 95. 无效日程点 home 警告

- 精简集成客户端为女仆配置 100 格外的日程点，点击主界面的 home 按钮后收到警告页。
  验证提示键、服务端拒绝 home、返回按钮恢复原女仆界面及客户端 home 状态回滚。
- `_work/schedule-warning-smoke/run.log` 含 `MAID_HOME_WARNING_PASS`，完整构建和 Brain 回归通过。

## 96. 祭坛原料破坏粒子

- 在客户端为祭坛 TE 写入雪层 metadata 5，触发 `BlockAltar#addHitEffects` 和 `addDestroyEffects`。
  EffectRenderer 的敲击粒子在雪层顶部生成，敲击和破坏粒子均引用保存的雪层方块。
- `_work/altar-particle-smoke/run.log` 含 `ALTAR_DESTROY_PARTICLE_PASS`，完整构建通过。

## 97. 祭坛原料脚步音

- 为祭坛 TE 存入雪层，向 Forge 声音事件发送脚步音并确认事件名切换为雪层的 step sound。
- `_work/altar-particle-smoke/run.log` 含 `ALTAR_STEP_SOUND_PASS`，完整构建通过。

## 98. 女仆准星提示扩展 API

- 客户端扩展注册物品提示和条件提示，核对自家女仆上的普通提示、条件命中与未命中。
  内置指南针提示项仍登记并保留其配置控制。
- `_work/maid-tip-api-smoke/run.log` 含 `MAID_TIP_API_PASS`，完整构建通过。

## 99. 自定义多方块注册 API

- 注册一个自定义 `IMultiBlock` 后，读取列表可同时看到内置祭坛和自定义结构。
  返回列表不可变，御币调用的同一注册表读取入口包含扩展结构。
- `_work/multiblock-api-smoke/run.log` 含 `MULTIBLOCK_API_PASS`，完整构建通过。

## 100. 扫帚专用下车按键

- JDK 25 完整构建通过。客户端注册默认 C 键的可重绑按键，仅在游戏内、玩家存活且正骑乘有效扫帚时于松开按键后发送请求。
- 服务端定向冒烟验证合法驾驶者下车，非扫帚骑乘者及另一把扫帚的后座女仆不受请求影响。
- Brain 全流程回归通过，日志 `_work/brain-smoke/run-broom-dismount-regression.log` 无失败标记。
- 扫帚定向日志 `_work/broom-model-smoke/run-dismount-regression.log` 含 `BROOM_DISMOUNT_SMOKE_PASS` 和 `BROOM_MODEL_SMOKE_PASS ALL`。

## 101. 手办模型包变体

- 创造栏手办变体集合与客户端模型注册表一致，覆盖所有内置、目录包和 ZIP 包模型 ID；公共代理仅返回内置模型。
- `_work/model-browser-smoke/garage-kit-variants.log` 含 `GARAGE_KIT_VARIANT_SMOKE_PASS` 和完整构建通过标记。
- 模型浏览器完整回归另通过切换器取消草稿、选择外部模型、保存同步及应用流程。
  `_work/model-browser-smoke/full-regression.log` 含 `MODEL_BROWSER_SMOKE_PASS ALL CHECKS` 和 `BUILD SUCCESSFUL`。

## 102. 仆人铃自定义名称

- Brain 集成客户端验证仆人铃名称消息的目标 ID 与名称编码，以及绑定女仆 UUID、自定义名称的 NBT 写入。
- `_work/brain-smoke/run-servant-bell-name.log` 含 `MAID_SERVANT_BELL_NAME_PASS`、全部 Brain 回归场景通过标记，
  无 `MAID_BRAIN_SMOKE_FAIL`，且 `BUILD SUCCESSFUL`。
- JDK 25 完整构建通过。名称编辑界面的鼠标交互未在此场景中端到端自动化。

## 103. 神庙稀有饰品战利品

此处记录早期共享池实现。当前独立抽取见第 141 节。

- loot-only 集成客户端检查沙漠与丛林神庙的 `ChestGenHooks`，两类均保留普通灵巧织物和磁铁，
  并包含实际生成带附魔 NBT 的灵巧织物条目。
- `_work/brain-smoke/run-rare-bauble-loot.log` 含 `MAID_RARE_BAUBLE_LOOT_PASS` 和 `BUILD SUCCESSFUL`。
- JDK 25 完整 build 通过。该切片不修改 AI、网络或存档契约。

## 104. 丛林神庙发射器 P 点战利品

- 精简集成服通过 `ChestGenHooks.PYRAMID_JUNGLE_DISPENSER` 和原版发射器填充方法执行 128 次固定种子抽取。
  抽样覆盖箭矢与 P 点，P 点物品堆均为 1–2 个。
- `_work/brain-smoke/run-power-point-dispenser.log` 含 `MAID_POWER_POINT_DISPENSER_LOOT_PASS`、
  `MAID_RARE_BAUBLE_LOOT_PASS` 和 `BUILD SUCCESSFUL`。JDK 25 完整构建通过。

## 105. Cloth Config 组合按键

- 精简客户端以模拟的键盘状态操作实际设置页。验证 Ctrl+Shift+K 与 Alt+鼠标右键的录入和精确匹配、
  修饰键单独绑定、Esc 清空、重置和保存回调，并确认单键字段仍可直接绑定 Shift。
- 设置 `TLM_CLOTH_KEY_SMOKE_ONLY=1`，使用 `_work/brain-smoke/init.gradle` 启动精简客户端。
  `_work/brain-smoke/run-cloth-modifier-key.log` 含 `MAID_CLOTH_MODIFIER_KEY_PASS`。
  JDK 25 完整构建通过。

## 106. Cloth Config 嵌套对象列表

- 精简客户端操作包含名称和启用开关的对象列表，验证新增、重置、子字段错误阻止保存、
  编辑、重排、删除和保存回调收到正确的对象顺序。同场景复测字符串列表新增和组合键。
- 设置 `TLM_CLOTH_LIST_SMOKE_ONLY=1`，使用 `_work/brain-smoke/init.gradle`。
  日志 `_work/brain-smoke/run-cloth-nested-list.log` 包含 `MAID_CLOTH_NESTED_LIST_PASS`
  和 `MAID_CLOTH_MODIFIER_KEY_PASS`。完整构建通过。

## 107. 坐垫物品栏动画预览

- 精简客户端通过 `RenderItem#renderItemAndEffectIntoGUI` 绘制内置水车、外部 Gecko
  `geckolib:qingluka` 与默认坐垫。比较两帧像素，检查缺失模型的默认坐垫回退、交替绘制时
  复用各自的预览实体、预览实体从未加入世界，以及卸载世界后清空缓存并恢复静态预览。
  使用原版 `RenderItem` 和 `RenderItemFrame` 另行绘制水车坐垫与默认坐垫，比较两种模型的像素差异、
  同一水车动画帧差异及展示框渲染标记恢复。通过原版 `ItemRenderer#renderItem` 验证两种手持渲染类型
  都渲染可见的动画模型。
- 使用 `gradlew.bat -I _work/chair-item-smoke/init.gradle build runClient --offline --no-problems-report --no-configuration-cache`。
  JDK 25 完整构建及定向冒烟通过，`_work/chair-item-smoke/run-held.log` 含 `MAID_CHAIR_ITEM_PREVIEW_PASS`。

## 108. 隙间主界面图标

- 精简客户端通过 `PlayerControllerMP#sendUseItem` 向集成服发送右键包，打开隙间并确认容器保持打开。
  比较三个按钮的常态与悬停像素，核对两种切换状态及本地化提示，进入槽位配置后禁用首格再返回。
  集成服检查手持隙间保存了传输方向、名单模式和首格设置。
- `gradlew.bat -I _work/wireless-gui-smoke/init.gradle build runClient --offline --no-problems-report --no-configuration-cache`
  在 JDK 25 下通过，`_work/wireless-gui-smoke/run.log` 含 `MAID_WIRELESS_GUI_PASS`。

## 109. 隙间槽位草稿与确认

- 精简客户端通过实际右键打开一个带旧 27 格 `SlotConfigData` 的隙间。确认第 27 格仍禁用、第 36 格默认允许，
  核对六列布局与禁用图标。等待数个服务端 tick 验证草稿未写入，取消和 Esc 均丢弃草稿。
- 确认同时禁用第 1 和第 36 格并恢复第 27 格，核对服务端和同步后的客户端物品内容。验证旧窗口 ID 与超出
  36 格的位掩码不会覆盖现有配置。JDK 25 完整构建通过，`_work/wireless-gui-smoke/run-slot-config.log`
  含 `MAID_WIRELESS_GUI_PASS` 和 `MAID_WIRELESS_SLOT_CONFIG_PASS`。
- 完整 Brain 回归通过，`_work/brain-smoke/run-wireless-slot-config.log` 含 `MAID_BRAIN_SCHEDULE_MEAL_PASS`、
  `MAID_BRAIN_SWIM_ROUTE_PASS` 和 `MAID_MOUNT_RIDEABLE_PASS`。

## 110. 隙间双手装备槽

- 精简集成服通过 `WirelessIOHelper.tick` 验证主手和副手各自的传输开关、储物优先顺序、堆叠补满与数量守恒。
  护甲和超出当前背包容量的槽位不搬运。旧绑定与 27/36 格配置默认保留双手，新绑定默认允许传输。
- 精简客户端复测隙间开窗、草稿及确认，核对双手按钮位置并提交一个禁用副手、启用主手的设置。
  服务端数据和同步后的客户端物品一致，超出 38 格的位掩码不生效。JDK 25 完整构建通过。
  `_work/wireless-gui-smoke/run-hands.log` 含 `MAID_WIRELESS_HAND_TRANSFER_PASS` 和 `MAID_WIRELESS_SLOT_CONFIG_PASS`。
- 完整 Brain 回归通过，见 `_work/brain-smoke/run-wireless-hands.log`。

## 111. 隙间活动半径

- 精简集成服用同一个绑定箱子验证跟随模式读取配置，半径边界可传输，刚超过边界时保留物品。
  切到家园后分别验证工作、休息和睡觉半径，以及从女仆当前位置量距。关闭家园后恢复跟随半径。
- JDK 25 完整构建与定向冒烟通过。`_work/wireless-gui-smoke/run-range.log` 含
  `MAID_WIRELESS_ACTIVITY_RANGE_PASS`，同次运行复测双手传输和槽位配置。

## 112. 隙间传输扩展事件

- 精简集成服从 `WirelessIOHelper.tick` 触发双向搬运。Forge 监听器检查可用储物格和双手的映射、
  箱子和名单状态，并分别取消两种传输，确认双方库存保持原样。箱子打开时不派发事件。
- 监听器临时改写过滤条目和槽位开关，验证本次搬运使用修改后的数据，随后核对隙间原有设置。
- JDK 25 完整构建和定向冒烟通过。`_work/wireless-gui-smoke/run-event.log` 含 `MAID_WIRELESS_EVENT_PASS`，
  同次运行复测活动半径、双手传输和槽位配置。

## 113. 隙间使用成就

- 精简集成服核对「小心地铁隙间」注册在模组的成就页、使用隙间图标且可独立解锁。
  通过 `WirelessIOHelper.tick` 验证有效尝试为在线主人授予成就，监听器取消搬运或箱子为空时仍可解锁。
  箱子打开、超出范围或女仆无主人时不授予，重复使用后成就计数仍为 1。
- JDK 25 完整构建和定向冒烟通过。`_work/wireless-gui-smoke/run-achievement.log` 含
  `MAID_WIRELESS_ACHIEVEMENT_PASS`，同次运行复测双向事件、活动半径、双手传输和槽位配置。

## 114. 物品磁铁拾取与成就

- 精简集成服在独立区块放置掉落物、经验球、P 点和箭。验证磁铁间隔为 60 tick，关闭拾取时保留目标，
  经验模式拾取经验球和 P 点，全部模式回收掉落物和可拾取的箭。超出范围的掉落物和不可拾取的箭保留原样。
- 核对磁铁图标、拾取数量和经验总量，验证空扫描不会解锁成就，有效扫描为在线主人解锁且只计一次。
- JDK 25 完整构建和定向饰品冒烟通过。`_work/bauble-smoke/run-magnet.log` 含 `MAID_MAGNET_PICKUP_PASS`
  和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 115. 保护饰品成就

- 精简集成服通过 `EntityMaid#attackEntityFrom` 分别验证防火、防爆、防弹射、防魔法、防摔落与防溺水饰品。
  对应伤害抵消后消耗 1 点耐久，在线主人解锁「保护！」，再次抵消时成就计数保持为 1。
- 饰品仅存放于背包、伤害类型不匹配或女仆自身无敌时，耐久和成就均无变化。核对独立解锁和防火饰品图标。
- JDK 25 完整构建和定向饰品冒烟通过。`_work/bauble-smoke/run-protect-achievement.log` 含
  `MAID_PROTECT_BAUBLE_ACHIEVEMENT_PASS` 和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 116. 闪避布落点与成就

- 精简集成服固定随机候选位置，通过 `EntityMaid#attackEntityFrom` 测试头顶碰撞、液体和可落地候选。
  16 次失败后女仆留在原处，仍抵消伤害并消耗 1 点耐久。开放落点后向下找到承重方块，成功传送并解锁「我闪！」。
- 同时装备防弹饰品时由闪避布先处理，防弹饰品耐久保持原值。
- JDK 25 完整构建和定向饰品冒烟通过。`_work/bauble-smoke/run-nimble.log` 含 `MAID_NIMBLE_FABRIC_PASS`
  和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 117. 绀珠之药复活成就

- 精简集成服通过 `EntityMaid#attackEntityFrom` 验证非致命伤、虚空伤害及其他饰品先取消死亡时，
  在线主人不会解锁成就。绀珠之药抵消致命伤并恢复女仆生命时使用 1 点耐久，为主人解锁「少女折寿中……」。
  再次触发时成就计数保持为 1，第六次触发仍会耗尽饰品。
- JDK 25 完整构建和定向饰品冒烟通过。`_work/bauble-smoke/run-undead-achievement-retry.log` 含
  `MAID_UNDEAD_BAUBLE_ACHIEVEMENT_PASS` 和 `BAUBLE_SMOKE_PASS ALL CHECKS`。

## 118. Et Futurum 不死图腾饰品

- 精简集成服使用 GTNH 2.9.0 的 Et Futurum 2.6.65，核对真实图腾可从玩家背包快捷移入女仆饰品槽。
  非致命伤不触发。首次致命伤消耗首槽的一枚图腾，以 1 点生命复活，清除旧药水效果，核对再生 II
  900 tick、伤害吸收 II 100 tick（8 点吸收生命）和抗火 I 800 tick。绀珠之药排在备用图腾之前时，
  下次致命伤由绀珠之药处理。两件饰品共用一个成就，重复触发后计数仍为 1。
- 虚空伤害绕过复活并将图腾完整留在墓碑中。锁定槽和背包中的图腾不会触发。未安装 Et Futurum
  的精简实例继续通过绀珠之药及既有饰品冒烟。
- JDK 25 验证命令为 `gradlew.bat -I _work/bauble-smoke/init.gradle -PwithEtFuturum build runClient --offline --no-problems-report --no-configuration-cache`。
  带模组日志 `_work/bauble-smoke/run-undying-totem-verified.log` 核对 `MAID_UNDYING_TOTEM_PASS`，
  无模组日志 `_work/bauble-smoke/run-undying-totem-absent.log` 核对 `MAID_UNDYING_TOTEM_OPTIONAL_PASS`。
  两个实例均以 `BAUBLE_SMOKE_PASS ALL CHECKS` 确认运行结果。

## 119. 小号持用、召回提示和成就

- JDK 25 精简集成服通过 `onItemRightClick` 和玩家松开动作验证小号的弓式持用。
  剩余 19 tick 松开不会召回，剩余 20 tick 时将自家女仆召至玩家身侧、解除家园模式和乘骑，
  其他主人的女仆留在原位。核对 199 tick 仍处于冷却，200 tick 后可再次使用，成就计数保持为 1。
- 客户端收到召回 1 名、召回 0 名及带红狐卷轴指引的未召回提示，确认数量可格式化、提示为深红色。
- 完整 `build` 及 `gradlew.bat -I _work/trumpet-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/trumpet-smoke/run.log` 含 `MAID_TRUMPET_PASS`。

## 120. 仆人铃松手召回与位置提示

- JDK 25 精简集成服验证原有 UUID 绑定和格挡姿势。持用结束或剩余 19 tick 松开均不召回，
  剩余 20 tick 松开时召回同维度已加载的自家女仆，解除家园模式和乘骑并解锁成就。
  切换另一只铃后，19 tick 仍处于冷却，20 tick 后可以再次响铃，成就计数保持为 1。
- 未绑定或绑定其他主人的铃分别提示未绑定或找不到女仆。同维度和跨维度的索引记录均显示
  正确的坐标，跨维度提示包含维度 ID 和红狐卷轴指引。对应目标区块在查询前后均保持未加载。
- 完整 `build` 及 `gradlew.bat -I _work/servant-bell-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/servant-bell-smoke/run-verified.log` 含 `MAID_SERVANT_BELL_PASS`。

## 121. 红白狐卷轴目标追踪

- JDK 25 精简集成服打开红、白狐卷轴并在客户端分页界面点选女仆、墓碑。分别核对成就图标、
  初次使用授予成就、坐标向下取整、物品 NBT 往返和客户端热栏同步。选中后玩家原地不动，
  同维度和跨维度的目标区块均保持未加载。
- 在客户端世界渲染末尾读取帧缓冲像素，确认手持红狐卷轴可见同维度距离文字，切换到记录另一维度
  的白狐卷轴后文字不再绘制。
- 完整 `build` 及 `gradlew.bat -I _work/fox-scroll-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/fox-scroll-smoke/run.log` 含 `MAID_FOX_SCROLL_PASS`。

## 122. 仆人铃世界内位置标记

- 精简集成服响铃查询未加载女仆后，核对坐标在铃铛的物品 NBT 中保存并同步至客户端，目标区块仍未加载。
  帧缓冲验证手持仆人铃时可见同维度的距离文字，跨维度记录保留但不渲染。
- 令绑定的女仆重新加载后召回，核对铃上坐标清除及客户端标记消失。保留同一绑定仅改名时的标记，
  换绑或查询无结果时清除旧标记。
- JDK 25 完整 `build` 通过。使用 `_work/servant-bell-smoke/init.gradle` 和 `_work/fox-scroll-smoke/init.gradle`
  分别运行 `runClient --offline --no-problems-report --no-configuration-cache`，
  日志 `run-marker.log` 和 `run-shared-marker.log` 分别含 `MAID_SERVANT_BELL_MARKER_PASS` 和 `MAID_FOX_SCROLL_PASS`。

## 123. 相机拍照成就、冷却与粒子

- JDK 25 精简集成服在生存模式验证相机直接交互与射线拍照。睡眠女仆和其他玩家的女仆不会被拍照。
  Forge 取消掉落时女仆保持原有状态，耐久和成就不变。立即重试成功后只掉落一张照片，保留女仆数据，
  关闭照片中的家园模式并消耗相机 1 点耐久。
- 换另一台相机后第 19 tick 仍受冷却，第 20 tick 可用射线捕捉另一名女仆，成就仍只计一次。
  客户端粒子列表确认收到拍照产生的爆炸粒子。
- 完整 `build` 及 `gradlew.bat -I _work/camera-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/camera-smoke/run.log` 含 `MAID_CAMERA_PASS`。

## 124. 凿子按点击面雕刻并保留照片

- 生存模式精简集成服用同一张照片雕刻两次。东侧点击使用东向的 2×4×2 黏土占用格，
  16 块雕像部件和核心数据均正确，额外黏土不受影响。从上面敲击单块黏土时使用北向微型雕像。
- 两次分别消耗 3 点和 1 点凿子耐久，保留照片数量及 NBT，成就只解锁一次。
  缺少适用照片或敲击非黏土时不雕刻、不消耗耐久、不解锁成就。
- JDK 25 完整 `build` 通过。使用 `_work/chisel-smoke/init.gradle` 执行 `runClient --offline`，
  加 `-PchiselSmokeBackhand` 时验证 Backhand 1.8.18 副手照片，默认验证背包回退。
  `run-with-backhand.log` 和 `run-without-backhand.log` 含对应的 `MAID_CHISEL_PASS`。

## 125. 神龛复活成就

- 生存模式精简集成服从方块交互入口插入旧死亡胶片。玩家血量不足或 Forge 取消女仆生成时，
  胶片和玩家生命均保留，成就仍未解锁。
- 重试成功后核对原女仆 UUID、主人和存活状态。神龛清空胶片，玩家生命降至 0.25，解锁以神龛为图标的成就。
  再次复活成功时成就计数保持为 1。
- JDK 25 完整 `build` 及 `gradlew.bat -I _work/shrine-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/shrine-smoke/run.log` 含 `MAID_SHRINE_REBORN_PASS`。

## 126. 祭坛复活成就与扣费

- 精简集成服为六个祭坛柱装入配方，从 `onBlockActivated` 触发合成。召唤箱配方成功生成产物并正常扣费，
  不解锁祭坛复活成就。空胶片、灵力不足或 Forge 拒绝女仆生成时，六份材料和灵力均保留。
- 原材料重试成功后恢复原女仆 UUID 和主人，清空六格材料、扣除 0.5 灵力，并解锁带复活配方占位图标的成就。
- JDK 25 完整 `build` 通过。使用 `_work/altar-revival-smoke/init.gradle` 运行 `runClient --offline`，
  `_work/altar-revival-smoke/run-verified.log` 含 `MAID_ALTAR_REBORN_PASS`。

## 127. 手办烧制和拾取成就

- 生存模式精简集成服等待真实随机 tick 将火上的微型雕像烧成手办，核对朝向与模型数据。
  无火的微型雕像和火上的非微型雕像保持原状。拆除烧制后的手办仅掉落一件带模型数据的物品。
- 掉落物仍在拾取延迟、背包已满或 Forge 取消拾取时，成就均未解锁。普通物品不触发；成功拾取手办时解锁，重复拾取只计一次。
- JDK 25 完整 `build` 和 `gradlew.bat -I _work/garage-kit-smoke/init.gradle runClient --offline --no-problems-report --no-configuration-cache`
  均通过。`_work/garage-kit-smoke/run.log` 含 `MAID_GARAGE_KIT_PASS`。

## 128. 祭坛召唤箱成就与蛋糕奖励

- 精简集成服通过祭坛交互触发 `spawn_box`。Forge 拒绝召唤箱生成时，材料、灵力和成就保持原状。
  重试成功后用召唤箱配方占位图标解锁「见习神明」，奖励一块蛋糕，重复合成不再发放奖励。
- 将玩家还原为未解锁状态并填满创造模式背包，核对首次成功合成时只掉落一块蛋糕。祭坛复活场景同时回归通过。
- JDK 25 完整 `build` 与定向冒烟通过。`_work/altar-revival-smoke/run-summon.log` 含
  `MAID_ALTAR_SUMMON_PASS` 和 `MAID_ALTAR_REBORN_PASS`。

## 129. 召唤箱清理掉落

- 精简集成服交互打开两个召唤箱，每箱各放出一名女仆。开盖和折叠时均不掉落纸。
- 手动拆除与折叠后第 100 tick 自动清理各掉落一张纸。对已清理的箱子重复交互或调用更新均无额外掉落。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/altar-revival-smoke/run-box-loot.log` 含
  `MAID_BOX_LOOT_PASS`、`MAID_ALTAR_SUMMON_PASS` 和 `MAID_ALTAR_REBORN_PASS`。

## 130. 女仆驯服成就

- 精简集成服通过女仆交互验证错误物品和获取数达到上限时，女仆保持原状态，成就仍锁定。
- 蛋糕驯服成功后归属玩家、消耗一块蛋糕并增加累计获取数，解锁以蛋糕为图标的成就。
  再次驯服仍只计一次。将成就重置后，使用主人转换工具成功转换也可解锁。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/altar-revival-smoke/run-taming.log` 含
  `MAID_TAMED_ACHIEVEMENT_PASS`，并通过祭坛召唤、复活及召唤箱清理回归。

## 131. 女仆模型与语音切换成就

- 精简集成客户端发送实际模型和语音选择消息。非主人、超距、无效模型 ID、无效语音包 ID 及禁止换装的生存玩家
  请求均保持原设置与成就状态。合法请求同步到客户端，分别解锁对应成就，重复选择时成就只计一次。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/maid-appearance-smoke/run.log` 含
  `MAID_APPEARANCE_ACHIEVEMENTS_PASS`。
- 完整 Brain 回归通过。`_work/brain-smoke/run-appearance-achievements.log` 到达最后的 `MAID_MOUNT_RIDEABLE_PASS`。

## 132. 坐垫制作与换装成就

- 精简集成服从工作台结果槽取出坐垫显示器、临时插入的同产物配方产出的坐垫及普通坐垫。
  只有最后一种解锁制作成就，重复制作仍只计一次。
- 客户端发送坐垫模型选择消息。非主人、超距、无效模型 ID 及禁止换装的生存玩家请求均不解锁成就。
  合法完整消息同步模型和座椅参数，重复选择仍只计一次。将成就重置后，合法旧格式消息也可解锁，
  并保留座高、跟宠骑乘和重力设置。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/maid-appearance-smoke/run-chair-verified.log` 含
  `CHAIR_ACHIEVEMENTS_PASS`。

## 133. 御币制作成就

- 精简集成服用原版木棍、钻石和纸各完成两种御币的工作台配方。博丽与早苗御币分别作为首次制作时，
  均解锁同一成就并奖励 50 点经验，继续制作另一种御币时成就和经验不再增加。
- 预览工作台结果和临时覆盖配方产出的同款御币均不授予成就或经验。回归普通坐垫的配方识别和换装成就。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/maid-appearance-smoke/run-gohei-verified.log` 含
  `GOHEI_CRAFT_ACHIEVEMENT_PASS` 和 `CHAIR_ACHIEVEMENTS_PASS`。

## 134. 妖精女仆击杀成就

- 精简集成服核对「退治异变」使用妖精刷怪蛋图标。玩家近战、归属玩家的箭矢以及驯服的狼和女仆击杀均可解锁。
  无玩家归属的环境死亡或未驯服女仆击杀不触发。重复击杀只计一次。
- 玩家命中后的第 100 tick 仍可因环境收尾解锁，第 101 tick 已失效。
  Forge 取消攻击时不记归属，到达伤害结算时保留归属。取消死亡时成就仍锁定。
- JDK 25 完整 `build` 和定向冒烟通过。`_work/maid-appearance-smoke/run-fairy-kill-verified.log` 含
  `FAIRY_KILL_ACHIEVEMENT_PASS`。

## 135. 女仆护甲挑战

- 使用女仆装备界面的容器槽穿上护甲。手持或背包内的护甲、错位护甲、卸下护甲、给无主女仆穿戴，
  以及随存档加载的已有装备均不解锁成就。首次穿上有效护甲时解锁「整装待发」。
- 启用 Et Futurum 2.6.65-GTNH 后，钻石套及混穿套装均不解锁全套挑战，穿上第四件下界合金护甲后
  解锁挑战并奖励 50 点经验。拆下一件再穿回时经验不再增加。
- JDK 25 完整 `build` 及两种精简实例的定向冒烟通过。
  `_work/maid-appearance-smoke/run-armor-with-etfuturum.log` 和 `run-armor-without-etfuturum.log`
  均含 `MAID_ARMOR_ACHIEVEMENTS_PASS`。

## 136. 娱乐方块与棋盘落座成就

- 精简集成服通过休闲和棋盘 AI 落座，核对「休息，休息一下」使用书架图标。首次落座解锁并奖励
  50 点经验，随后在另一类座位坐下时成就与经验保持不变。调换首次触发路径后，棋盘也可独立解锁。
- 玩家自行落座、已有乘客以及 Forge 取消生成座位均不授予成就。
- JDK 25 完整 `build`、定向冒烟及完整 Brain 回归通过。
  `_work/brain-smoke/run-joy-achievement-verified.log` 含 `MAID_SIT_JOY_ACHIEVEMENT_PASS`，
  并到达最后的 `MAID_MOUNT_RIDEABLE_PASS`。

## 137. 下界要塞储罐背包战利品

- 精简集成服运行两种原版要塞转角走廊的生成方法。逐项验证 15 个抽签结果，
  共 3 个结果各生成一个储罐背包，内含 3、4 或 9 桶岩浆。其余 12 个结果不添加背包。
- 核对原有战利品保留、已生成的箱子不会重抽，以及非转角走廊生成的箱子不参加该抽签。
  箱子经 NBT 往返后，储罐背包的岩浆与数量保持一致。
- JDK 25 完整 `build` 和带 Et Futurum 的精简实例冒烟通过。
  `_work/maid-appearance-smoke/run-fortress-loot-loaded.log` 含 `TLM_FORTRESS_TANK_LOOT_PASS`。

## 138. 出生奖励箱战利品

- 精简集成服调用原版奖励箱生成方法，核对全部 16 种背包抽签结果。每箱恰有一个背包，
  小、中、大分别占 3、9、4 个结果。固定 P 点覆盖 3–9 个，额外 P 点独立抽取。
- 核对原有战利品仍在，Forge 共用池中没有重复加入本模组的背包和 P 点。
- JDK 25 完整 `build` 及定向冒烟通过。
  `_work/maid-appearance-smoke/run-spawn-bonus-loot.log` 含 `TLM_SPAWN_BONUS_LOOT_PASS`。

## 139. VillageNames 职业宝箱

- 在精简集成服使用 VillageNames 4.5.21-GTNH 注册的制图师和神殿宝箱池，调用 Forge 的实际填充入口。
  制图师箱额外生成一个带数据的残局，覆盖五子棋、象棋和国际象棋。神殿箱覆盖空结果、多件结果及六种
  防护饰品的附魔结果。
- 用相同随机种子对比原始池。已有物品与槽位保持一致，其他宝箱无职业奖励。无 VillageNames 时不注入职业池。
- JDK 25 完整 `build` 及两种精简实例的定向冒烟通过。
  `_work/maid-appearance-smoke/run-village-loot-true.log` 和 `run-village-loot-false.log` 均含 `TLM_VILLAGE_LOOT_PASS`。

## 140. 要塞图书馆独立奖励

- 精简集成服生成双层图书馆，核对上下层宝箱均恰好追加一个带数据的残局。
- 使用相同随机种子对比共用池，原有战利品槽位保持一致。覆盖三种棋和神龛的全部十个抽签结果，
  其中一个结果追加神龛，十个结果均保留残局。回归 VillageNames 制图师及神殿箱。
- JDK 25 完整 `build` 与定向冒烟通过。`_work/maid-appearance-smoke/run-library-loot.log` 含
  `TLM_LIBRARY_LOOT_PASS` 和 `TLM_VILLAGE_LOOT_PASS`。

## 141. 沙漠与丛林神庙独立稀有饰品奖励

- 精简集成服通过 Forge 宝箱填充入口验证两类宝箱的全部九个结果。附魔织物、普通织物和磁铁各占一个，
  其余六个为空。强制两次成功抽取时，两件物品分别占用空槽。
- 同种子对照确认已有物品和槽位保持一致。丛林神庙发射器未接入饰品池。
- JDK 25 完整 `build` 与 VillageNames 集成实例定向冒烟通过。
  `_work/maid-appearance-smoke/run-pyramid-loot.log` 含 `TLM_PYRAMID_RARE_LOOT_PASS`、
  `TLM_LIBRARY_LOOT_PASS` 和 `TLM_VILLAGE_LOOT_PASS`。
- JDK 25 完整 `build` 与定向冒烟通过。日志 `_work/maid-appearance-smoke/run-pyramid-loot.log` 含
  `TLM_PYRAMID_RARE_LOOT_PASS`，以及要塞图书馆和 VillageNames 职业箱的回归通过标记。

## 142. 矿井、地牢与要塞走廊独立背包奖励

- 精简集成客户端通过 Forge 的实际宝箱填充入口，逐项检查矿井全部 66 个结果、地牢 10 个结果和
  要塞走廊 5 个结果。每箱最多追加一个背包，大小和功能类型的权重与上游独立奖池相同。
- 每类宝箱使用 100 个相同随机种子比较含标记的池与原始加权池，原有物品和槽位保持一致。
  满箱时不覆盖已有物品。回归要塞图书馆、两类神庙以及实际安装 VillageNames 的职业宝箱。
- JDK 25 `spotlessApply build --offline --no-problems-report` 通过；使用
  `_work/maid-appearance-smoke/village-loot.gradle` 和 `-PwithVillageNames` 运行精简客户端通过。
  `_work/upstream-alignment/run-backpack-loot.log` 包含 `TLM_BACKPACK_INDEPENDENT_LOOT_PASS`、
  `TLM_LIBRARY_LOOT_PASS`、`TLM_PYRAMID_RARE_LOOT_PASS` 和 `TLM_VILLAGE_LOOT_PASS installed=true`。

## 143. 通用宝箱、发射器与钓鱼独立 P 点奖励

- 在精简集成客户端通过 Forge 的两个实际填充方法覆盖 P 点成功 / 失败及数量 1 / 2 的结果。
  已有槽位保持不变，满箱不覆盖；检查原版和 VillageNames 奖池没有带正权重的 P 点条目。
  出生奖励箱固定奖励和通用追加组合后只保留一次通用抽取。
- 对照原始 Forge 鱼获，覆盖幸运、饵钓 0–3 级，以及垃圾、宝藏和鱼类别，保留原物品、数量和附魔 NBT。
  女仆实际鱼钩返回原物品加可选奖励；原版玩家实际回收方法生成一个原鱼获及可选的单个 P 点。
- JDK 25 `spotlessApply build --offline --no-problems-report` 和带 VillageNames 的精简集成客户端通过。
  `_work/upstream-alignment/run-power-point-loot.log` 含 `TLM_POWER_POINT_INDEPENDENT_LOOT_PASS`，
  并包含背包、图书馆、两类神庙及 VillageNames 职业箱的回归通过标记。

## 144. 外部文件夹及 ZIP 语音包

- 精简客户端创建两个文件夹语音命名空间和一个 ZIP 语音包。通过原生声音注册表核对事件权重、
  数字文件名及 idle / attack / hurt 的上游复用规则，读取 ZIP 中实际的 OGG 资源。
- 原生声音注册的存在性检查不会读取或关闭流，因此使用延迟打开流，保证检查后可立即重命名 ZIP。
  在 GUI 第二页选择 ZIP 语音包并试听，集成服接收后同步到客户端，女仆 NBT 往返保留外部 ID。
  非法路径及超长 ID 请求不能覆盖当前设置。
- 移走 ZIP 后执行实际资源重载，目录和原生声音注册表都移除对应条目；恢复并重载后只注册一次，
  已选 ID 保持不变。专用服务端不要求客户端语音文件存在，客户端缺包时保持上游静音行为。
- JDK 25 完整 `spotlessApply build --offline --no-problems-report` 及
  `_work/upstream-alignment/custom-voice.gradle` 精简客户端专项通过。
  `_work/upstream-alignment/run-custom-voice-final.log` 含 `TLM_CUSTOM_VOICE_PASS`。
  另覆盖显式空图标字段、窗口缩放后的分页、空事件与缺包静音，日志中没有对应的未知或空声音告警。
- 既有模型 / 语音权限与同步回归通过，日志 `_work/upstream-alignment/run-appearance-after-custom-voice.log` 含
  `MAID_APPEARANCE_ACHIEVEMENTS_PASS`。

## 145. 语音包浏览、应用与完整试听界面

- 使用 `_work/upstream-alignment/custom-voice.gradle` 启动原生精简集成客户端。
  文件夹和 ZIP 三个测试命名空间分别包含完整元数据、JSON 翻译、双帧竖排图标或显式空图标。
  对照实际文件清单及上游复用规则，核对两套内置包全部 62 个事件的真实数量和原生声音池权重；
  缺失事件显示 0，原生池使用一个静音占位。
- 遍历全部 31 项声音的 13 / 13 / 5 分页，捕获 PlaySoundEvent17 证明试听及制作人员按钮使用浏览中的包。
  浏览后等待 20 tick，服务端仍保留旧 ID；点击应用后才同步，并通过 NBT 往返和非法 ID 拒绝回归。
  HTTP(S) 网址进入原生确认页并取消，非网页协议按钮不可用；未实际打开外部网址。
- 保持页面打开，移走 ZIP 并执行实际资源重载，验证失效选择与控件清除、末页夹取及原生旧图标缓存移除。
  改写文件夹翻译、恢复 ZIP 再重载，确认元数据更新、已应用的 ID 保留且不自动选择。
  实际截图 voice-browser-selected.png 与 voice-browser-reloaded.png 已检查，无控件或文字越界。
- JDK 25 完整构建日志 `_work/upstream-alignment/build-voice-gui-complete.log` 与客户端日志
  `_work/upstream-alignment/run-voice-gui.log` 均为 BUILD SUCCESSFUL；后者含
  TLM_CUSTOM_VOICE_PASS 和 TLM_VOICE_GUI_PASS。该环境没有可用 OpenAL 输出设备，测试覆盖原生
  注册表、OGG 资源、播放事件和界面操作，实际可听效果仍需在有音频设备的客户端人工验证。

## 146. 静态语音生成器与流式标记

- 删除历史额外 EMPTY_FALLBACKS 后，用实际 OGG 文件数量和上游复用规则对照全部 62 个内置事件。
  现有 1786 个有效样本引用、10 个静音占位；8 个共享音效的 JSON 内容保持不变。
  按文件大小核对流式标记，连续两次运行 scripts/gen-sounds-json.py 生成内容完全一致。
- 原生客户端逐一检查声音池内所有样本的资源路径及 SoundPoolEntry.func_148648_d()，
  确认重建后的声音池保留全部 31 项长音频流式标记，避免丢失原生成资源中的设置。
- JDK 25 完整构建日志 `_work/upstream-alignment/build-voice-generator.log` 为 BUILD SUCCESSFUL。
  `_work/upstream-alignment/run-voice-streaming.log` 含 TLM_SOUND_STREAMING_PASS、
  TLM_CUSTOM_VOICE_PASS 和 TLM_VOICE_GUI_PASS，客户端任务成功结束。
  可听效果仍受第 145 节记录的音频设备边界限制。

## 147. 注解扩展发现与共同注册生命周期

- 使用 `_work/upstream-alignment/extensions.gradle` 和实际 FML 注解扫描，加载两个有效扩展。
  验证构造器在测试模组的 preInit / init 完成后才执行，按完整类名排序，按注册器依次回调。
  重复 ASM 数据去重，扩展列表不可变，多次初始化不重复添加注册项。
- 测试五类无效扩展：非 ILittleMaid、抽象类、无公开构造器、构造器抛出异常、缺少依赖。
  各自输出预期错误日志并跳过，其余有效扩展继续加载；这些故意制造的错误不代表回归失败。
- 验证任务、背包、饰品、多方块、用餐、扫帚、特殊作物与可食方块写入实际注册器，保留默认项和覆盖顺序。
  两只实际生成的女仆在 world tick 中分别运行独立 CORE 目标及传感器，setup 每只只执行一次；
  NBT 恢复保留扩展任务和背包 ID，并为恢复实体新建 Brain 行为。原有公开 setup 事件照常触发。
- JDK 25 完整构建 `_work/upstream-alignment/build-extensions.log` 为 BUILD SUCCESSFUL。
  精简客户端 `_work/upstream-alignment/run-extensions-client.log` 与独立专用服
  `_work/upstream-alignment/run-extensions-server-temurin.log` 均含 TLM_EXTENSION_DISCOVERY_PASS、
  TLM_EXTENSION_BRAIN_PASS，任务成功结束。客户端 tips=2，专用服 tips=0。
- 默认 runServer25 因离线环境没有其要求的 JetBrains 热替换工具链而未启动游戏。
  专用服测试在本地 init 脚本中复用现代服务端 classpath、JVM 参数与 RFB 入口，
  使用已安装的 Temurin JDK 25 执行 runServer；未修改发布依赖和项目默认服务端任务。

## 148. 女仆 tick 与墓碑生命周期事件

- 使用 `_work/upstream-alignment/lifecycle-events.gradle` 编译专项监听器，在精简客户端、
  集成服和独立专用服验证 `MaidTickEvent`。客户端和服务端取消期间女仆不移动、药水效果
  不递减且 Brain 不运行；取消解除后实体更新恢复。1.7.10 `World` 仍会在调用实体前递增
  `ticksExisted`，专项确认这一计数不受事件取消影响。
- 墓碑事件收到已收集的装备、背包物品和胶片；修改物品及女仆名称后保留在生成墓碑中。
  事件取消不生成墓碑、不回退普通掉落；Forge 的实体加入事件拒绝墓碑时保留原有物品掉落
  回退并移除加入事件可能提前写入的世界索引。重复死亡回调不会重复发布事件或重复掉落。
- JDK 25 完整构建 `_work/upstream-alignment/build-lifecycle-events-resume.log` 为
  `BUILD SUCCESSFUL`。集成客户端 `_work/upstream-alignment/run-lifecycle-client-final.log`
  含 `TLM_MAID_TICK_CLIENT_PASS`、`TLM_MAID_TICK_SERVER_PASS`、
  `TLM_MAID_TOMBSTONE_PASS`；独立专用服 `_work/upstream-alignment/run-lifecycle-server-final.log`
  含服务端和墓碑通过标记，任务成功结束。

## 149. 女仆进食完成事件

- 精简客户端让女仆实际完成一份定时工作餐，验证非取消 `MaidAfterEatEvent` 只发布一次，
  `getFoodAfterEat()` 带单件食物，原堆叠数量从 2 降为 1。居家即时金苹果场景验证恢复药水
  已生效后才发布事件；主人潜行喂金苹果场景验证消耗与效果均先于事件，创意模式测试玩家仍被
  按本端现有规则扣除一件物品。
- `consumeDefaultHomeMeal` 补上 1.7.10 端原本遗漏的 `ItemFood` 附加效果，再发布进食事件。
  专用服复测定时餐和居家餐；该环境无玩家，因此金苹果交互由集成客户端覆盖。
- JDK 25 `spotlessApply build --offline --no-problems-report` 日志
  `_work/upstream-alignment/build-after-eat-event-final.log` 为 `BUILD SUCCESSFUL`。
  集成客户端 `_work/upstream-alignment/run-lifecycle-eat-event-final.log` 和独立专用服
  `_work/upstream-alignment/run-lifecycle-eat-event-server.log` 均含
  `TLM_MAID_AFTER_EAT_PASS`；集成客户端同时通过第 148 节的 tick 与墓碑回归。

## 150. 背包物品事件注册与槽位操作

- Forge 1.7.10 `EventBus.register` 会反射实例化订阅的事件类。抽象的
  `MaidBackpackChangeEvent` 父类导致 `InstantiationException`，即使物品成功入槽，父类型监听也收不到通知。
  按既有饰品事件方案将父事件改为可实例化类，专项同时注册父类型和两个具体子类型监听器，
  确认三种订阅正确分发且父、子计数一致。
- 在实际容器入口验证基础六格和扩展存储的普通放取、右键取半、Shift 放入与取出。
  完整 Shift 取出只发布一次，部分 Shift 的载荷为实际转移量并保留 NBT；玩家库存已满时无事件。
  向已有堆叠普通合并或 Shift 合并只增加数量，不发布 `PutOn`。
  装备槽、直接库存改动和玩家末影箱放取不发布背包物品事件。
- JDK 25 `spotlessApply build --offline --no-problems-report` 日志
  `_work/upstream-alignment/build-backpack-change-event-fixed.log` 为 `BUILD SUCCESSFUL`。
  构建保留已有的 ClassDowngrader 无法定位 `MaidFishingHook` 诊断，未影响构建任务完成。
  集成客户端 `_work/upstream-alignment/run-backpack-change-event-fixed.log` 含
  `TLM_MAID_BACKPACK_CHANGE_PASS`，由真实 `EntityPlayerMP` 执行容器操作；
  同时通过 tick 双端、墓碑及进食专项，无 `TLM_LIFECYCLE_FAIL`。
- 独立 Temurin 25 专用服复跑日志
  `_work/upstream-alignment/run-backpack-change-event-fixed-server-owner.log` 同样含背包、
  tick、墓碑和进食通过标记，无失败标记，Gradle 为 `BUILD SUCCESSFUL`。
  容器专项使用临时加入世界玩家列表的 Forge `FakePlayer`，保留实际主人及距离检查，
  操作后移除；金苹果玩家交互仍由集成客户端覆盖。

## 151. 女仆装备变更事件

- `MaidEquipEvent` 对齐上游非取消服务端事件。Forge 1.7.10 没有 `EquipmentSlot`，
  因此 `getSlot()` 返回 `MaidInventory` 的六个装备槽索引。设置、部分取出和关闭取出均报告
  当前物品；普通背包槽不发事件，NBT 恢复使用静默入口。
- 精简集成客户端覆盖六槽、主手钓鱼附魔查询、背包槽隔离、部分堆叠取出、清空、
  装备消息六槽编解码和附魔物品 NBT 往返。通过 `MAID_EQUIP_EVENT_PASS`。
- JDK 25 完整构建 `gradlew.bat spotlessApply build --offline --no-problems-report` 通过。
  完整 Brain 回归日志 `_work/brain-smoke/run-equip-event.log` 同时含
  `MAID_EQUIP_EVENT_PASS` 和最终 `MAID_MOUNT_RIDEABLE_PASS`，无 `MAID_BRAIN_SMOKE_FAIL`。
- 提交前再次执行相同格式与完整构建命令，
  `_work/upstream-alignment/build-lifecycle-events-commit.log` 为 `BUILD SUCCESSFUL`。
- 独立 Temurin 25 专用服复跑日志
  `_work/upstream-alignment/run-backpack-change-event-fixed-server-owner.log` 同样含背包、
  tick、墓碑和进食通过标记，无失败标记，Gradle 为 `BUILD SUCCESSFUL`。
  容器专项使用临时加入世界玩家列表的 Forge `FakePlayer`，保留实际主人及距离检查，
  操作后移除；金苹果玩家交互仍由集成客户端覆盖。

## 152. 扩展任务数据、容器、气泡与客户端回调

- 扩展 `_work/upstream-alignment/ExtensionSmoke.java`，由两个带注解扩展注册任务数据、
  自定义容器类型、气泡类型、渲染层和动画状态。注册顺序和覆盖优先级符合回调契约。
- 集成客户端验证 `TaskDataKey` 的实体 NBT 往返和客户端同步、`MaidTypeNameEvent` 名称覆盖、
  `RenderMaidEvent` 取消短路、渲染层注册回调及自定义气泡类型 payload 解码和绘制回调。
  输出包含 `TLM_EXTENSION_API_CLIENT_PASS`、`TLM_EXTENSION_BRAIN_PASS` 和
  `TLM_EXTENSION_DISCOVERY_PASS`，无 `TLM_EXTENSION_FAIL`。
- 独立 Temurin 25 专用服使用同一夹具完成扩展发现、共同回调、任务数据注册和实体 NBT 往返，
  输出 `TLM_EXTENSION_BRAIN_PASS` 和 `TLM_EXTENSION_DISCOVERY_PASS`。专用服安全加载注册气泡类型接口，
  没有客户端类缺失错误。
- JDK 25 完整构建通过。复跑命令如下。

```powershell
.\gradlew.bat spotlessApply build --offline --no-problems-report
.\gradlew.bat --init-script _work/upstream-alignment/extensions.gradle runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat --init-script _work/upstream-alignment/extensions.gradle runServer --offline --no-problems-report --no-configuration-cache
```

完整客户端和服务端日志保存在 `_work/upstream-alignment/run-extension-api-client.log` 与
`_work/upstream-alignment/run-extension-api-server.log`。

## 153. 原生装备槽桥接

- JDK 25 精简集成客户端验证原版主手、靴、腿、胸、头的读取和写入，副手独立同步，
  呼吸附魔两端生效，取下后清除。原版写入每次触发一次服务端装备事件。
- 验证切换武器时立即生效，原版装备 tick 后伤害不重复累加，移除后恢复原值。
  女仆库存 NBT 保留六槽、呼吸附魔及装备提升后的最大生命与当前生命。
  单独的旧版原版装备 NBT 可读入，与自定义库存冲突时优先使用自定义库存。
- 验证已装备的剑随墓碑只收录一次，即使原版掉落率设为 100%。
  `_work/item-smoke/run-equipment-bridge.log` 含 `MAID_EQUIPMENT_BRIDGE_PASS`。

## 154. 初始魂符、女仆床和庭灯

- 精简集成客户端首次进入新世界收到绑定 UUID 的初始魂符和内置手册。通过 Forge 玩家死亡克隆
  检查两份奖励标记；用满背包的 Forge 假人验证配置关闭、掉落实体取消、重试及限领一次。
- 实际使用物品放置两格结构，并通过服务端玩家挖掘入口拆除。生存模式挖女仆床的任一半
  都只生成一张原色的床，两个中键选取位置也返回原色。生存模式挖庭灯两半、创造模式挖下部，
  以及世界移除上部均只掉一盏，保留 27.5 P 点、效果选择和溢出开关。
- JDK 25 完整构建通过。精简实例日志 `_work/item-smoke/run-item-block-alignment-fixed.log`
  含 `TLM_LOGIN_REWARDS_PASS` 和 `TLM_BED_BEACON_DROP_PASS`。

```powershell
.\gradlew.bat spotlessApply build --offline --no-problems-report
.\gradlew.bat -I _work/item-smoke/equipment.gradle runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I _work/item-smoke/alignment.gradle runClient --offline --no-problems-report --no-configuration-cache
```

### GTNH 2.9.0 发布包验收

- 使用 Temurin 25，在官方独立服务端包的隔离实例中加载发布 JAR，共 217 个 JAR。
  专用服完成启动。在服务端 tick 中用 `summon` 注入旧版 `Equipment` 存档格式，
  执行 `save-all` 并正常停服。读取 Anvil 区块时，仅找到一名测试女仆，
  铁剑和铁头盔已分别迁入 `MaidInventory` 槽位 0 和 2，旧 `Equipment` 字段已清除。
  CraftTweaker 祭坛测试配方仍然生效。日志为
  `_work/full-pack-smoke/item-alignment-server-final.stdout.log`。
- 完整客户端保留 242 个 JAR，Forge 加载 323 个模组容器。使用 Mesa llvmpipe，
  临时启用 lwjgl3ify 的共享 OpenGL 上下文以兼容 Better Loading Screen。
  首次进测试世界时 Forge 握手超时，同进程重进后通过登录、召唤同步、五张模型缩略图和正常退出。
  退出后的玩家 NBT 中有一张绑定该玩家 UUID 的初始魂符，并保存了已领取标记。
  日志 `_work/full-pack-smoke/item-alignment-client-final.stdout.log` 含三种 `TLM_FULL_PACK_PASS`。

## 155. P4 / P5 气泡、外观、动画和语言

- JDK 25 的 `spotlessApply build` 通过。精简客户端进入集成世界后验证表情开关、零权重、
  日程与受伤颜文字、文字通知、图片气泡同步和全局隐藏。文件夹 PNG 与 ZIP GIF 按文件名尺寸绘制，
  两帧 GIF 在真实 GL 纹理中切换，移除 ZIP 并重载后清除对应资源。
- 通过原生渲染入口绘制史莱姆、岩浆怪、经验球和新旧妖精模型，核对经验瓶图集物品资源。
  用测试监听器将僵尸绘制为女仆，并核对未转换的生物交回原渲染器，原生女仆直接取得接口。
  加载 Et Futurum 2.6.65-GTNH 后再跑同组检查，确认其图腾已注册且图集读到替换纹理。
  最终复测核对外部实体的头部装备槽映射，并确认渲染不会改写原手持物的堆叠数量。
- 对原版船校验嵌套标签、循环引用与显式 ID 优先级，对乘客校验玩家名和 Forge 注册 ID。
  服务端将女仆饥饿属性设为 7.9，客户端 MoLang 得到 7，普通实体回退 20。
  验证无敌标记同步、原有 NBT 键和饥饿属性往返。独立专用服通过共同代码加载、图片选择、
  颜文字和 NBT 验证。
- 15 份附加 `.lang` 重新生成后哈希一致。实际切换日语，校验原版 1.7.10 物品翻译键与
  本端专用键的英语回退，语言菜单包含文言。

```powershell
.\gradlew.bat spotlessApply build --offline --no-problems-report
.\gradlew.bat -I _work/upstream-alignment/appearance-alignment.gradle runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I _work/upstream-alignment/appearance-alignment-etfuturum.gradle runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I _work/upstream-alignment/appearance-alignment-server.gradle runServer --offline --no-problems-report --no-configuration-cache
```

日志在 `_work/upstream-alignment/run-p4p5-client-final.log`、
`_work/upstream-alignment/run-p4p5-client-equipment.log` 和
`_work/upstream-alignment/run-p4p5-server-final.log`。

## 156. P6 活动女仆性能探测

- `_work/p6-smoke/P6ActiveMaidSmoke.java` 通过 Gradle init 脚本自动启动固定种子的平坦集成世界，
  生成跟随移动中的玩家的女仆，预热 100 tick 后采样 200 tick。FPS 通过反射读取 `Minecraft.debugFPS` 计数器。
- 50 名女仆、seed 2、关闭 Angelica：50 名均发生移动，服务端平均 `17.605 ms/tick`、峰值 `76.483 ms`，
  客户端平均 `15.3 FPS`、最低 `2 FPS`。同配置单女仆对照为平均 `12.980 ms/tick`、峰值 `50.052 ms`，
  客户端平均 `51.6 FPS`、最低 `2 FPS`。
- 50 名女仆、seed 3、启用 Angelica：49 名发生移动，服务端平均 `23.131 ms/tick`、峰值 `97.218 ms`，
  客户端平均 `6.5 FPS`、最低 `1 FPS`。另一次 Angelica 启动在 FML 测试 mod 初始化前以 Windows 代码
  `0xC000041D` 退出，未进入场景；随后 seed 3 场景正常通过。
- 此结果显示该轮精简客户端下 50 名活动女仆的绘制帧率很低。该轮未使用完整包，后续完整包对照见第 162 节。

```powershell
.\gradlew.bat -I _work/p6-smoke/init.gradle -Pp6Seed=2 -PmaidCount=50 -PwithAngelica=false runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I _work/p6-smoke/init.gradle -Pp6Seed=2 -PmaidCount=1 -PwithAngelica=false runClient --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I _work/p6-smoke/init.gradle -Pp6Seed=3 -PmaidCount=50 -PwithAngelica=true runClient --offline --no-problems-report --no-configuration-cache
```

日志位于 `_work/p6-smoke/run-seed-2-no-angelica.stdout.log`、`run-seed-2-one-maid.stdout.log` 和
`run-seed-3-angelica.stdout.log`。

## 157. P3 / P6 仓库内近战与装备属性专项

- 夹具位于 `src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidMeleeSmoke.java`，
  启动脚本为 `scripts/maid-melee-smoke.gradle`。显式指定 init 脚本才创建专项 source set；
  使用 JDK 25、GTNHGradle 的 RFB 服务端 classpath 与 JVM 参数，在 `_work/maid-melee-smoke/`
  为每次运行创建独立世界，并在完成后自动停服。
- 检查空手 2、铁剑 8、石剑 7、钻石剑 9 点无甲伤害；覆盖立即换装、原版装备 tick、
  副手不叠加、两种取出入口、保存时活体属性不变，以及 NBT 恢复前后和后续 tick。
  另检查僵尸原生护甲减伤，并运行实际 `TaskAttack` 到场景第 650 tick，验证发生攻击、
  原始伤害及攻击属性仍为 8。对实体存活和实际 `ticksExisted` 设有独立断言。
- P6 测试环境差异：`spawn-animals=false` 会在 1.7.10 的
  `WorldServer#updateEntityWithOptionalForce` 中删除女仆，因为女仆继承 `EntityAnimal`。
  专项保留该设置为 `true`，改用 `doMobSpawning=false` 禁止自然生成。
  无玩家场景通过 Forge 区块票据保持更新；仅调用 `loadChunk` 不能保证后续持续加载。
- AI 假目标必须通过 FML 正式注册。匿名僵尸没有实体注册名，会被 `AttackListData` 正确拒绝，
  不能用于验证默认目标选择。夹具在开始 AI 场景前检查注册名和实际攻击名单判定。
- 成功时输出 `MAID_MELEE_AI_650_PASS`、`MAID_MELEE_COMPLETE_PASS` 并写入本次目录的
  `result.txt`。缺少成功文件时 Gradle 任务失败，避免断言后正常停服被误记为通过。

```powershell
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSeed=0 runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSeed=1 runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSeed=2 runServer --offline --no-problems-report --no-configuration-cache
```

2026-11-29：JDK 25.0.4 下种子 0 / 1 / 2 均通过。三次运行到第 650 tick 时均记录 45 次攻击，
每次原始伤害为 8，目标剩余生命为 `668.80066`。本机外层日志分别位于
`_work/melee-smoke/tracked-seed-0.log`、`tracked-seed-1.log` 和 `tracked-seed-2.log`。
`gradlew.bat -I scripts/maid-melee-smoke.gradle spotlessApply build --offline --no-problems-report --no-configuration-cache`
通过，包含 `checkstyleMaidMeleeRegression`；发布 JAR 和 dev JAR 均未包含专项测试类。

此专项隔离验证近战和装备属性，不包含旧完整 Brain 场景的水下脱险、日程切换和其他任务遗留状态，
也不替代完整 GTNH 包、双客户端或跨进程存档验收。后续仓库内串行回归见第 160 节。

## 158. P6 无线 IO 容器实际搬运与 IronChest

- 仓库内夹具 `src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/WirelessIOSmoke.java`，
  启动脚本 `scripts/maid-wireless-smoke.gradle`。每次在 `_work/maid-wireless-smoke/run-<时间戳>/`
  创建独立平坦世界，使用 Java 25 / RFB 专用服；成功写入 `result.txt` 后自动停服，否则 Gradle 任务失败。
  近战与无线 IO 脚本分别限定各自的源文件，不会同时加载两个测试 mod。
- 检查真实女仆在第 1–99 个实体 tick 不搬运，并在第 100 tick 由原生 `onLivingUpdate` 自动搬运。
  随后在该服务端 tick 通过公开 `WirelessIOHelper.tick` 逐项验证实际库存。初始物品使用木棍，避免
  女仆工作餐独立消耗食物干扰搬运守恒；FakePlayer 只屏蔽聊天发包，保留权限、距离与容器判定。
- 原版箱、通过 `@LittleMaidExtension` 注册的非 `IInventory` TileEntity，以及真实 IronChest
  均检查双向搬运、部分合并和满箱保护、NBT 不同的堆叠分离、双向取消事件、打开人数暂停 / 恢复，
  以及玩家容器槽引用相同库存时的暂停。每次传输前后比较物品总数。
- 另覆盖储物及双手槽位禁用、白名单、女仆界面打开保护、维度 / 距离拒绝、未加载区块不强行加载、
  双箱另一半的存取与开箱保护、扩展绑定权限、`ISidedInventory` 插入 / 抽取规则及自身库存别名保护。
- IronChest 使用本地 GTNH 2.9.0 实例的原始 `IronChest-6.1.13.jar`，仅由专项运行时配置经
  RFG 2.0.5 `modUtils.deobfuscate` 映射到 MCP 名称；没有新增生产依赖或复制到发布包。
  检查实际 mod 版本、54 格铁箱、`IronChestCompat` 优先级、原生 `isUseableByPlayer` 距离权限和
  `openInventory` / `closeInventory` 更新的 `getNumUsingPlayers`。

```powershell
.\gradlew.bat -I scripts/maid-wireless-smoke.gradle spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
$ironJar = (Resolve-Path '_work/prism/instances/GT New Horizons 2.9.0/.minecraft/mods/IronChest-6.1.13.jar').Path
.\gradlew.bat -I scripts/maid-wireless-smoke.gradle "-PironChestJar=$ironJar" runServer --offline --no-problems-report --no-configuration-cache
```

其他机器将 `$ironJar` 指向对应的本地 GTNH 2.9.0 JAR。2026-11-29：JDK 25.0.4 下无 IronChest 的
24 组、有真实 IronChest 6.1.13 的 31 组检查均通过，输出分别为
`MAID_WIRELESS_COMPLETE_PASS cases=24 ironChest=false` 和
`MAID_WIRELESS_COMPLETE_PASS cases=31 ironChest=true`。本机外层日志为
`_work/maid-wireless-smoke/no-iron.log` 和 `_work/maid-wireless-smoke/iron-6.1.13.log`。
包含专项编译、Checkstyle 的完整构建通过。此专项不替代 GUI 截图、双客户端同步或完整 GTNH 包验收。

## 159. P3 水下脱险错位出口多种子专项

- 仓库内夹具 `src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidSwimSmoke.java`，
  启动脚本 `scripts/maid-swim-smoke.gradle`。测试在 Java 25 / RFB 专用服中创建独立平坦世界，
  通过服务端 tick 运行实际 `EntityAIMaidBreath`，成功写入 `result.txt` 后停服；缺少结果文件时 Gradle 任务失败。
- 水池顶部封闭，内部隔墙的开口与东侧出口错位；女仆以 80 点空气从隔墙西侧开始，必须绕过隔墙、
  穿过水下出口并走到东侧空气中。断言包括出口位置、恢复至 300 空气、生命值不变，以及在原版
  `EntityLivingBase` 的 `-20` 溺水伤害阈值前到达空气；场景在 600 tick 超时失败。
- 种子同时决定平坦世界种子、女仆随机状态和水池内起始位置；每个世界强制加载场景区块，服务器保留
  `spawn-animals=true` 并通过 `doMobSpawning=false` 禁止自然生成。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSeed=1 runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSeed=2 runServer --offline --no-problems-report --no-configuration-cache
```

2026-11-29：JDK 25.0.4 下种子 0 / 1 / 2 均输出 `MAID_SWIM_PASS` 并写入 `PASS`。分别在 75 / 90 / 85 tick
抵达东侧出口，最低空气为 6 / -9 / -4，最终生命值均为 20。完整构建、Spotless 与专项 Checkstyle 通过；
发布 JAR 未包含 `MaidSwimSmoke`、`MaidMeleeSmoke` 或 `WirelessIOSmoke`。本机服务端日志位于
`_work/maid-swim-smoke/seed-<seed>-<timestamp>/logs/fml-server-latest.log`。

该专项只验证水下绕障路线，不覆盖主人干地救援、呼吸药水、区块卸载及完整 Brain 串行状态；第 30 节的
历史完整 Brain 回归的 tick 650 失败与后续仓库内串行夹具的覆盖边界见第 160 节。

## 160. 仓库内 P0–P6 冒烟入口与串行 Brain

`scripts/run-maid-milestone-smoke.ps1` 提供 `Server`（默认）、`Client`、`Network`、`FullPack`、`Extensions` 和 `All`。
使用 PowerShell 7、`JAVA_HOME` 指向 JDK 25，并预先准备 Gradle 离线缓存；完整包还需已下载完整依赖的本地 Prism 实例。
每个入口先完整构建；每个场景独立运行，断言失败、超时或缺少 PASS 文件均终止。结果与外层日志写入
`_work/maid-milestone-smoke/<时间戳>/`。这些是代表性回归入口，不替代本文此前记录的全部功能专项。

| 里程碑 | 可重复场景 | 入口 |
| --- | --- | --- |
| P0 | JDK 25 完整构建、真实 Forge 加载 | 所有套件 |
| P1 | 真实实体生成、跟随、坐姿、主人交互和跨进程持久化 | Server / Client |
| P2 | 生存祭坛结构、碰撞阻止生成、P 点与材料守恒、开箱召唤、拆除还原 | Client |
| P3 | 同一女仆串行 Brain、18 个任务切出、真实近战、水下绕障 | Server |
| P4 | 原生四种 GUI、双客户端权限与同步、断线重连 | Client / Network |
| P5 | 原生模型缩略图、音效包列表、Gecko 关键帧与旋转复位 | Client |
| P6 | 无线 IO、实际 Anvil 迁移、双客户端、完整包活动性能对照 | Server / Network / FullPack |
| P2 / P3 / P5 / P6 | 家庭餐、第三方背包、召唤箱及 CraftTweaker 自定义实体产出 | Extensions |

```powershell
.\scripts\run-maid-milestone-smoke.ps1 -Suite Server -Seed 2
.\scripts\run-maid-milestone-smoke.ps1 -Suite Client
.\scripts\run-maid-milestone-smoke.ps1 -Suite Network
.\scripts\run-maid-milestone-smoke.ps1 -Suite Extensions
.\scripts\run-maid-milestone-smoke.ps1 -Suite FullPack -Instance '<本地 Prism GTNH 2.9.0 实例目录>'
```

`MaidBrainSmoke` 在独立专用服用同一个实体运行至 1320 tick。工作餐仅消耗副手食物；CORE 行为持续运行，
WORK 在 REST / IDLE / PANIC 中退出并恢复；低氧水池脱险后保留铁剑，再由实际近战 AI 攻击正式注册的静止僵尸。
第 650 tick 检查攻击属性、无甲目标原始伤害均为 8，僵尸两点护甲后的每次实际伤害为 7.36；保存不改变活体属性。
随后逐个切换 18 个任务并运行 WORK / REST，检查用物状态无残留，再检查坐姿、船上和下船活动。
末尾覆盖死亡墓碑正常生成、事件取消、生成被拒后的散落回退，以及未驯服女仆掉落的物品守恒。

历史 `_work/brain-smoke` 夹具未保留在当前工作区，不能据此认定旧 tick 650 失败的具体根因。
新的串行场景固定并公开其覆盖范围；18 个任务的切出检查并不等于每个任务都完成一次有材料的工作。
原先只在某一 tick 要求空气恰好为 300 的断言，改为记录此前是否抵达空气、未溺水且已清除换气记忆。

2026-11-29：种子 0 / 1 的串行主流程通过，最终拆分版本的种子 2 通过全部串行和四种死亡库存检查，
记录 `coreTicks=1280 workResets=21`。最终统一服务端入口的证据目录为
`_work/maid-milestone-smoke/20261129-101652/`，其中 `brain.log` 含 `MAID_DEATH_INVENTORY_PASS cases=4` 和
`MAID_BRAIN_SERIAL_PASS seed=2`。此前两次外层日志为 `_work/todo-brain-ai-seed-0.log` 和
`_work/todo-brain-component-fixed-seed-1.log`。

## 161. 跨进程存档与双客户端

`MaidSaveSmoke` 的 write / read 阶段使用两个独立专用服 JVM，共享同一个新建 Anvil 存档。
写入当前格式女仆及旧 `Equipment` 五槽格式女仆；旧字段直接写入磁盘，并使用生产实体 ID，
下一进程必须恢复为真正的 `EntityMaid`，而非测试子类。检查 UUID 唯一、离线主人、坐姿、位置、
经验、好感度、外观 / 音效 ID、双手 / 护甲 / 储物及物品 NBT，随后确认实体实际运行。
不可用弩任务回退到待机；再次保存只写规范 `MaidInventory`，不会重复写旧装备。
这是支持的旧字段格式夹具，未运行历史发布二进制，也不表示跨 Minecraft 版本可迁移世界。

2026-11-29 最终 write / read 均通过，日志位于
`_work/maid-milestone-smoke/20261129-101652/save-write.log`、`save-read.log`。
当前与旧格式各恢复一名 UUID 唯一的生产实体，攻击属性均为 9（好感等级 1 基础 3，加铁剑 6）。
统一 Server 套件同时通过近战、水下脱险、24 组无线搬运和串行 Brain，写出 `MAID_MILESTONE_RUNNER_PASS suite=Server`。

升级现有本端 1.7.10 世界时，先正常停服 / 退出客户端并备份整个世界（含玩家数据与维度目录），
再替换旧项目 JAR，确保 mods 中只保留一个版本。在世界副本中加载，核对主人、任务、双手 / 护甲及背包，
保存退出并重进一次后再用于正式存档。迁移在实体读取时自动执行，不需修改 NBT；
旧 `Equipment` 转入 `MaidInventory`，不可用任务回退待机，缺失旧好感属性标记时重算属性。
若需退回旧二进制，应恢复升级前备份；本测试没有证明旧二进制能够理解新的规范存档。

```powershell
$save = '_work/maid-save-smoke/upgrade-check-1' # write 阶段必须使用新目录
.\gradlew.bat -I scripts/maid-save-smoke.gradle "-PsaveDir=$save" -PsavePhase=write build runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-save-smoke.gradle "-PsaveDir=$save" -PsavePhase=read build runServer --offline --no-problems-report --no-configuration-cache
.\scripts\run-maid-sync-smoke.ps1
```

双客户端入口自动启动一个专用服和两个独立原生客户端，各有独立 gameDir / 用户身份。
观察者先发送生产任务消息并被服务端拒绝，主人再改任务和模型；双方检查坐姿、装备、音效、好感度与饥饿。
观察者实际断线，服务端修改模型与经验后重连，双方核对快照并各写 PASS。
Forge 1.7.10 的模组实体生成包不承诺同步实体 UUID，跨端身份通过网络实体 ID 核对；存档 UUID 由上面的磁盘场景核对。
客户端经 `FMLClientHandler` 的正常连接入口建立 Forge 握手，不直接构造 `GuiConnecting`。
2026-11-29 最终双客户端通过日志：`_work/todo-sync-final.log`，运行目录
`_work/maid-sync-smoke/20261129-102336/`；专用服与双方客户端均写 PASS 并正常退出。

## 162. 原生客户端、Gecko 与完整包活动性能

`scripts/maid-client-smoke.gradle` 只编译客户端专项 source set；`MaidContentSmoke` 使用实际非创造玩家与
`BlockAltar.onBlockActivated` 完成祭坛测试。随后通过主人交互装卸背包，打开女仆主界面、配置、模型和音效页面，
每页显示后保存截图。2026-11-29 完整构建及此组检查通过，外层日志 `_work/todo-client-content.log`。

`GeckoKeyframeSmoke` 在原生客户端使用真实 JSON 解析器、动画控制器和骨骼处理器，检查乱序音效关键帧排序、
相同时间重复渲染去重、循环与重启重新派发，以及粒子的 effect / locator / script 负载。
停止动画并跳至晚时间后，旋转回到初始姿态，保留 vendored 的零重置锚点。
结果为 8 次音效、4 次粒子派发，旋转 0。此处验证监听器派发；没有新增默认声音 / 粒子播放器或修改 vendored 文件。

完整包入口复制本地 Prism 实例的 mods / config / scripts / resourcepacks / coremods，在副本替换本项目发布 JAR，
另放独立重映射测试 JAR。保留所有其他模组，并为每个 JAR 写 SHA-256 清单。原实例与存档不改动。
支持 `-ReuseDirectory` 重用 `_work/maid-full-pack-smoke/` 中的隔离目录；每次清除旧结果，防止误用先前的 PASS。
`-SkipBuild` 仅用于刚完成对应构建和 `packageMaidClientSmoke` 的本地复跑。

```powershell
.\scripts\run-maid-full-pack-smoke.ps1 -MaidCount 1
.\scripts\run-maid-full-pack-smoke.ps1 -MaidCount 50
```

平坦世界生成活动女仆，玩家持续绕圈，预热 200 tick 后采样 200 tick，至少 90% 女仆须移动且每名保持存活并实际运行。
服务端记录 tick 平均 / 峰值；客户端用实际 RenderTick 帧数除以采样墙钟时间计算 FPS，结束截图供检查可见实体。
单女仆与 50 女仆顺序运行，避免两个测试客户端互相争用 GPU。短窗口数据用于回归比较，不表示所有游戏场景的持续帧率。
镜头跟踪首名被测女仆，并通过原生 `RenderMaidEvent` 统计已加载模型的渲染调用，至少 80% 采样帧须出现女仆。
活动判定使用采样窗口内累计的 X/Z 平面移动距离，避免圆周运动回到相近 X 坐标时误判静止。
平均女仆渲染次数是每帧实际提交的调用数，允许正常视锥裁剪，不等于全部已加载女仆每帧都在视野中。

本机配置为 Corretto 25.0.4、NVIDIA P106-100 / 582.70、LWJGL 3.4.3、Angelica 2.2.43，854×480、
视距 4、帧率上限 120、DIRECT 绘制。隔离配置保留本地 GTNH 实例的 243 个生产 JAR（含项目 JAR、
GTNHLib 0.11.54 和 GTNHExtLib 1.0.5），加独立测试 JAR 为 244 个，Forge 报告 325 个容器。
该数量是本次实际清单，不能与早期 242 JAR 实例混写。最终清单及 SHA-256 保存在
`_work/todo-fullpack-visible-manifest.json`。

2026-11-29 同配置顺序测量（每组 200 tick 采样）：

| 已加载女仆 | 实际移动 | 平均 tick ms | 峰值 tick ms | FPS | 每帧女仆渲染调用 | 有女仆的帧占比 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 1 | 11.501 | 311.613 | 57.18 | 0.987 | 98.7% |
| 50 | 50 | 20.723 | 614.837 | 8.73 | 34.583 | 82.1% |

两组均输出 `MAID_FULL_PACK_RUNNER_PASS`。50 名场景在 84 帧中有 69 帧绘制女仆，满足至少 80% 的夹具要求；
截图确认镜头内同时存在大量女仆。完成此项表示回归与测量完成，不表示性能达标：同配置下 50 名场景仅 8.73 FPS，
大量女仆同时显示时客户端帧率仍低，且服务端出现 614.837 ms 的 tick 峰值，需要后续性能分析与优化。
此表保留峰值；短窗口内的尖峰不能用平均值掩盖。日志与原始指标为
`_work/todo-fullpack-visible-1.log` / `todo-fullpack-visible-1-metrics.txt`，以及相应的 `50` 文件。
隔离目录虽复用早先的 `performance-50-20261129-030822` 路径，每组实际数量由启动参数及指标中的 `count` 确认，
每次均创建新世界并清除旧 PASS 文件。截图位于该目录的 `screenshots/`。

## 163. P5 / P6 酒狐挂画、鱼竿与背负姿势

仓库内 `MaidVisualSmoke` 复用精简原生客户端入口，仅在 `alignment` 模式下运行；测试类不进入生产 source set。
2026-11-29 使用 JDK 25、RFB / lwjgl3ify 3.0.42 和 Angelica 2.2.43 完成完整构建及本节专项。

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle -PclientMode=alignment spotlessApply build runClient --offline --no-problems-report --no-configuration-cache
```

- 鱼竿：实际服务端女仆在坐垫上运行钓鱼 AI，客户端收到原生鱼钩及主人 watcher 后，主手使用 cast 图标。
  同时检查副手和展示副本不切换；切出钓鱼任务、鱼钩销毁后主手恢复。
- 背负：实际骑乘同步后检查变换过的 `ModelBiped`，双臂俯仰为 -65°、左右偏航为 +10° / -10°；
  护甲模型同样生效。下车后复用同一模型恢复，非女仆乘客及非玩家载体不触发。
- 挂画：通过原版 `EntityPainting` 随机候选选中酒狐，四个朝向均通过实体尺寸、表面检查、NBT 实体重建及
  `S10PacketSpawnPainting` 编解码，客户端实际收到四幅正确画作；无支撑墙面拒绝放置，生存伤害掉落一张原版挂画。
- 图集：原图文件与锁定上游的 SHA-256 一致；64×96 图片的 6144 个像素逐点与动态图集核对。
  原生 `RenderPainting` 只为酒狐切换图集，普通画作保留原路径。完整资源重载后动态纹理复用且仍可渲染。
  本次使用默认资源，未逐一验证第三方高清资源包；代码按图片分辨率扩大图集，不将原图缩成 32×48。

最终运行目录：`_work/maid-client-smoke/alignment-1795923420466/`；外层日志：
`_work/visual-alignment/client-alignment-hires.log`。该次输出 `MAID_VISUAL_ALIGNMENT_PASS` 并正常保存世界、退出客户端，
完整 Gradle 调用通过。`screenshots/01-rod-uncast.png`、`02-rod-cast.png`、`03-rod-retracted.png`、
`04-carry-pose.png` 和 `05-wine-fox-painting.png` 保留各阶段画面；已检查抛竿、背负及挂画截图。

专项初次运行暴露了测试事件类必须为 public，以及原图分辨率不能等同于挂画逻辑尺寸的问题；
前者只修改测试夹具，后者修正生产图集并重新完整构建、运行通过。历史失败日志保留，不作为通过证据。
本节未运行完整 GTNH 整包，也未做性能优化或重新进行性能采样。

同日补跑 `scripts/maid-brain-smoke.gradle` 的种子 2 专用服回归与完整构建，通过
`MAID_BRAIN_SERIAL_PASS seed=2 coreTicks=1280 workResets=21` 及四种死亡库存守恒检查，
确认共同侧的鱼钩引用和画作注册未引入客户端类加载问题。日志为 `_work/visual-alignment/server-regression.log`。

## 164. P2 物品、方块与描述收尾复核

2026-11-29 将只读参考的 HEAD 核对为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，
对照上游 `init/InitItems.java`、`init/InitBlocks.java` 与本端 `item/ModItems.java`、`block/ModBlocks.java`。
按注册调用中的 ID 逐项比较；物品对照同时计入方块注册产生的 ItemBlock，排除没有物品形态的 `picnic_mat`，
并单独计入注册为 `picnic_basket` 的野餐篮。

| 注册类别 | 上游 ID 数 | 本端对应数 | 缺失 ID | 本端额外注册 |
| --- | ---: | ---: | --- | --- |
| 物品 | 73 | 73 | 无 | 内置手册 `memorizable_gensokyo`，隐藏的 `altar` / `statue` ItemBlock |
| 方块 | 16 | 16 | 无 | 无 |
| TileEntity | 15 | 15 | 无 | 无 |

本次属于源码注册清点与文档修正，没有重跑所有物品 / 方块的游戏场景。P2 物品、方块的完成标记指本阶段
注册和核心行为已实现；核心行为的既有运行记录见第 7 节（物品 / 方块 / 实体 / 祭坛）、第 154 节（实际放置及
挖掘女仆床 / 庭灯两半）、第 158 节（无线搬运）和第 162 节（生存祭坛及 GUI）。
不据此宣称所有第三方库存、多乘客载具、模型定位或大量实体性能均已完成适配。

本次使用 JDK 25 运行 `.\gradlew.bat build --offline --no-problems-report --no-configuration-cache`，
结果为 `BUILD SUCCESSFUL in 1m 21s`（30 项任务，14 项执行、16 项最新），包含 Spotless 与 Checkstyle 检查。
构建日志为 `_work/todo-description-build.log`；`git diff --check` 通过。本次修改仅涉及文档。

按当前代码修正文档中的三处旧描述：

- 矿井、地牢和要塞走廊通过零权重来源标记，在原版抽取完成后独立追加背包；通用 P 点在箱子 / 发射器填充末尾追加。
  对应入口为 `MaidChestLoot`、`WeightedChestLootMixin` 和 `PowerPointLoot`，验证范围见第 142–143 节。
- 棋盘 AI 由 `BoardGameAiRequestHandler` 在客户端后台线程计算，服务端通过 `BoardGameAiResponseHandler`
  和对应棋盘的 `applyAiMove` 校验结果后落子；删除“仍同步执行”的旧表述。
- `BlockAltar#altarCraft` 在 `spawnOutput` 成功后才扣除 P 点并清空材料，失败直接返回；
  `MaidContentSmoke` 的受阻保留和重试断言与当前行为一致。

证据状态：第 160–162 节记载的历史结果继续保留，但本次工作区没有其中引用的
`_work/maid-milestone-smoke/20261129-101652/`、`_work/todo-sync-final.log`，以及
`_work/todo-fullpack-visible-1.log`、`_work/todo-fullpack-visible-50.log`、对应的 `-metrics.txt`，
以及 `_work/todo-fullpack-visible-manifest.json`。
这些结果本次仅能按历史文档引用，不能当作重新读取原始证据或重新运行通过。
第 163 节的 `_work/visual-alignment/client-alignment-hires.log` 与 `server-regression.log` 仍存在，
已核对视觉专项、种子 2 串行 Brain、四种死亡库存 PASS 及两次 BUILD SUCCESSFUL。
需要恢复第 160–162 节原始证据时，使用仓库内统一入口重新运行并记录新的目录，勿生成或补写旧 PASS 文件。

## 165. P6 无线 IO 复合库存身份与保护

2026-11-29 在仓库内 `WirelessIOSmoke` 增加不暴露底层类型的库存包装器，底层连接两个真实原版箱子，
通过 `@LittleMaidExtension` / `IChestType` 提供传输视图和底层库存清单。
先只增加夹具运行旧生产代码，基本搬运通过，但底层箱子打开时仍触发搬运，
以 `AssertionError: component viewer must pause before event` 失败；日志为 `_work/wireless-composite-before.log`。
该失败明确复现保护缺失，不作为通过记录。

修复后 `getInventoryParts` 默认返回原库存；包装器可提供真实底层身份，传输前检查组件打开人数、
正在打开的 GUI 槽位及原版双箱共享关系，并拒绝包含女仆自身库存的传输。组件清单为空或含空成员时暂停，
恢复有效清单后继续；实际搬运仍使用原传输视图。所用原版库存、双箱和槽位 API 已核对
`build/rfg/minecraft-src/java/net/minecraft/inventory/` 的 1.7.10 源码。

沿用第 158 节的 24 组无 IronChest 回归，新增 15 组复合库存检查：

- 双向搬运守恒、部分合并、满箱、NBT 区分、取消事件以及包装器自身打开人数和 GUI 暂停。
- 真实底层箱子的打开人数使导入 / 导出均在事件发布前暂停，关闭后恢复。
- GUI 分别引用两个组件，或引用包含其中一个组件的另一份原版双箱视图，均暂停双向搬运；关闭后恢复。
- 无关 GUI 不阻止传输；空组件列表及含空成员的列表暂停，恢复完整列表后继续。
- 包装器包含女仆自身库存时，导入 / 导出均不发布事件、不修改物品数量或位置。

```powershell
./gradlew.bat -I scripts/maid-wireless-smoke.gradle spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

JDK 25.0.5.1 / RFB 独立专用服输出 `MAID_WIRELESS_COMPLETE_PASS cases=39 ironChest=false java=25.0.5.1`，
正常停服并写入 `PASS`；完整 Gradle 调用为 `BUILD SUCCESSFUL in 1m 38s`，包括 Spotless、主代码与专项 Checkstyle。
外层日志为 `_work/wireless-composite-after.log`，运行目录为 `_work/maid-wireless-smoke/run-1795925778362/`。
测试夹具只由专项 init 脚本编译，不进入生产 source set；已检查本次发布 JAR 与 dev JAR，均无 smoke 测试类。

边界：本轮验证通用扩展契约及真实原版组件上的包装夹具，没有加载新的第三方复合库存模组，
也没有重跑真实 IronChest、完整 GTNH 包、客户端画面或性能。第三方须按契约提供真实组件身份、
完整的打开人数和已加载检查；任意未知包装器不会自动被反射展开。其他载具和模型定位尾项继续单独跟踪。

## 166. P5 动画附件定位矩阵

2026-11-29 对照锁定上游 `geckolib3/util/RenderUtils#prepMatrixForLocator` 和本端 `RenderMaid`：
本端 `renderBone` 已应用动画 position，再绕 pivot 旋转 / 缩放并移回；`renderBoneLayers` 原先又在
附件 pivot 平移中加入 position，使附件相对骨骼多移动一次。修复只移除第二次 position，保留模型网格、
已有缩放、手持物变换及定位骨骼名称，没有修改 vendored 引擎或资源文件。

仓库内新增 `MaidLocatorSmoke`，由 `maid-client-smoke.gradle` 的独立 source set 编译，接入默认 Client 套件。
在原生客户端构造有父子关系、非零 pivot 和旋转 / 非均匀缩放的骨骼，调用实际 `RenderMaid.renderBone`，
通过临时 Forge `IItemRenderer` 捕获物品绘制时的 GL model-view 矩阵；临时物品和渲染器不注册到生产游戏内容。
每次检查后恢复矩阵、矩阵模式、GL 属性和临时渲染器，测试使用独立的客户端女仆对象。

- 先只添加夹具运行旧生产代码：`RightHandLocator` 的 X 方向应移动 0.5 格，实际为 1.081676 格，
  以 `AssertionError` 失败。失败日志 `_work/locator-before.log` 保留，不作为通过记录。
- 修复后对左右手和头饰分别检查无父变换、父骨骼绕 Z 轴旋转 90 度并在 XY 放大两倍时的三轴位移。
  局部位移为 `(0.5, -0.25, 0.125)` 格，后一场景预期为 `(0.5, 1, 0.125)` 格，误差小于 0.0001。
- 每个定位点另检查本骨骼隐藏、零 X 缩放及父骨骼隐藏时不提交附件绘制；所有调用检查矩阵值与栈深恢复。
  合计输出 `MAID_LOCATOR_MATRIX_PASS cases=15 hands=2 head=true`。
- 同次祭坛、背包装卸、Gecko 关键帧及旋转复位、四种 GUI 均通过，末尾为 `MAID_CLIENT_COMPLETE_PASS mode=visual`。
  已检查主界面持剑预览及模型选择页截图，未见模型或界面缺失。

```powershell
./gradlew.bat -I scripts/maid-client-smoke.gradle spotlessApply build runClient --offline --no-problems-report --no-configuration-cache
```

JDK 25.0.5.1、lwjgl3ify 3.0.42、Angelica 2.2.43 / DIRECT、Intel UHD Graphics P630 下，
完整 Gradle 调用 `BUILD SUCCESSFUL in 2m 39s`，包括主代码及专项编译、Spotless 和 Checkstyle。
外层日志为 `_work/locator-after.log`；运行目录 `_work/maid-client-smoke/visual-1795926709693/` 写入 `PASS`。
截图位于该目录 `screenshots/2026-11-29_12.34.20.png` 和 `2026-11-29_12.34.22.png`。

覆盖边界：数值验证使用原生 GL 和真实附件调用路径上的构造骨骼，不代表所有模型包的头饰高度已校准，
也未逐项验证背包 / 横幅等共用入口的附件。锁定上游额外手部列表默认返回空且内置模型未实现，
本次没有新增额外骨骼命名规则。日志仍有 OpenAL 音频加载告警，本专项不验证音频，也未重跑整包或性能。

## 167. P5 逐模型头饰及背部附件收尾

2026-11-29，JDK 25.0.4、lwjgl3ify 3.0.42、Angelica 2.2.43 / DIRECT 原生开发客户端。
复用第 166 节的真实 GL 矩阵入口，并加载本地 Et Futurum 2.6.65-GTNH 实际 JAR。

- `HeadwearPlacement` 从每个 Head 骨骼的主要实体网格取得中心、尺寸和顶面。
  原版头颅渲染器已经自行翻转 Y，移除调用方重复翻转，按原生半格模型尺寸居中。
  帽子和头发子骨骼不参与测量；没有实体头部网格时保留标准半格回退。
- 逐个检查 259 个已注册模型 ID，包含内置模型和纹理变体；257 个允许头饰的模型实际调用原生头颅渲染器，
  尺寸、坐标有效且无 GL 错误。其余模型保留清单中的隐藏规则。
- 保留左右手 / 头饰的 15 组父子变换、隐藏、零缩放和矩阵恢复回归，新增背部物品三轴单次位移及显示开关 / 隐身。
  七种背包实际绘制后检查矩阵栈、矩阵值和 GL 状态；真实 Et Futurum 横幅使用黑白两种底色和底条图案，
  核对不同合成纹理、矩阵恢复及无 GL 错误。
- 图集首次复核发现头顶花朵使用手持图标路径而悬空，改用原版交叉面方块几何。
  又发现旧模型的 `backpackPositioningBone` 未接入：补齐别名，并为没有显式点的旧人形模型增加 Body 子定位点，
  位于模型颈部下方 3 像素。已有定位点优先，模型 ID、存档和上游资源保持原样。
- `MaidAttachmentGallery` 在原生 FBO 绘制所有模型的头颅 / 头顶植物前视图和小背包 / 铁剑后视图，
  输出带 ID 的 17 页 PNG；大型头部按高度缩小预览。逐页复核定位，模型自己的帽子、翅膀和其他装饰仍可遮住附件。

```powershell
$etFuturumJar = '_work/prism/instances/GT New Horizons 2.9.0/.minecraft/mods/etfuturum-2.6.65-GTNH.jar'
.\gradlew.bat -I scripts/maid-client-smoke.gradle "-PcompatJars=$etFuturumJar" spotlessApply build runClient --offline --no-problems-report --no-configuration-cache
```

最终日志 `_work/attachments-acceptance.log`，运行目录 `_work/maid-client-smoke/visual-1795929912542/` 写入 `PASS`。
图像为 `screenshots/attachments-0.png` 至 `attachments-16.png`。
输出 `MAID_MODEL_HEAD_FIT_PASS models=259 heads=257`、`MAID_BACK_ATTACHMENT_PASS backpacks=7`、
`MAID_REAL_BANNER_PASS colours=2 pattern=true` 和 `MAID_ATTACHMENT_GALLERY_PASS models=259 pages=17`。
祭坛、背包装卸、Gecko 关键帧和四个 GUI 同次通过，末尾 `MAID_CLIENT_COMPLETE_PASS`，完整构建 `BUILD SUCCESSFUL in 1m 19s`。
客户端测试源改用 Java 17 编译，以便在 Java 25 下访问生产代码的 record；测试源不进入发布 JAR。

范围：这是当前内置包及已注册变体的定位验收，未逐一安装网上的其他资源包，未修改 vendored 引擎，
未进行音频人工听测或重新测量第 162 节的完整包性能。

## 168. P6 真实第三方库存与载具扩展

2026-11-29，JDK 25.0.4 / RFB 隔离专用服，使用本地实际 JAR：IronChest 6.1.13、
Storage Drawers 2.2.31-GTNH、EnderStorage 1.8.9 和 Et Futurum 2.6.65-GTNH。
仅专项 init 脚本通过 `modUtils.deobfuscate` 加入运行依赖，生产依赖表不增加这些模组。

- 原有无线 IO 46 组检查通过，包含原版箱子、复合包装器、IronChest、NBT、取消、权限与打开保护。
- Storage Drawers 13 组：真实控制器、从属控制器和直接抽屉双向搬运；使用原生 ContainerDrawers 及其库存包装器，
  打开任一抽屉时三种绑定都暂停，关闭后恢复；无效缓存组件暂停，物品数量守恒。
  通过目标 JAR 的 `storage` / `StorageRecord.storage` 和 `controllerCoord` 核对底层集合及已加载坐标。
  首次实现的普通字段反射触发 InventoryStorage 的客户端 RenderItem 类型解析，在专用服失败；
  改为 `privateLookupIn(...).findGetter(...)` 只解析指定身份字段后通过，没有给服务端添加客户端类。
- EnderStorage 6 组：同频两箱解析到同一真实库存，双向搬运；从另一箱创建原生 ContainerEnderItemStorage
  时暂停，关闭后恢复；末影袋使用的共享库存打开计数同样生效，异频原生容器不阻止传输。
  注意 TileEnderChest.openInventory/closeInventory 原生为空方法，真正的打开计数由共享库存及原生容器维护。
- 真实 Et Futurum 船舶 6 组：原生服务端 tick 创建副座，主人主座后女仆通过跟随 AI 登副座，
  满座拒绝第三名且保留主人，主人下船后女仆离座，单座箱船不被当作双人船。
- `@LittleMaidExtension` 注册的载具适配夹具 7 组：主体 / 座位共同身份、玩家乘客查询、原生登乘、满座拒绝、
  骑乘开关、未知单座船排除和死亡主体拒绝。该夹具验证接口，不冒充新的第三方模组实机支持。
  FakePlayer 提供丢弃网络包的本地测试连接，并加入世界玩家列表，保留原生上下船和主人查找逻辑。

```powershell
$compatMods = '_work/prism/instances/GT New Horizons 2.9.0/.minecraft/mods'
$compatJars = "$compatMods/StorageDrawers-2.2.31-GTNH.jar;$compatMods/etfuturum-2.6.65-GTNH.jar;$compatMods/EnderStorage-1.8.9.jar"
.\gradlew.bat -I scripts/maid-wireless-smoke.gradle "-PcompatJars=$compatJars" "-PironChestJar=$compatMods/IronChest-6.1.13.jar" spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
# 不带这些可选模组，单独验证缺省环境。
.\gradlew.bat -I scripts/maid-wireless-smoke.gradle build runServer --offline --no-problems-report --no-configuration-cache
```

真实模组最终日志 `_work/compat-real-final.log`，目录 `_work/maid-wireless-smoke/run-1795929786147/` 写入 `PASS`，
输出 `MAID_STORAGE_DRAWERS_PASS cases=13`、`MAID_ENDER_STORAGE_PASS cases=6`、
`MAID_REAL_VEHICLE_PASS cases=6` 和 `MAID_VEHICLE_EXTENSION_PASS cases=7`，`BUILD SUCCESSFUL in 1m 13s`。
缺省环境日志 `_work/compat-absent-final.log`，目录 `_work/maid-wireless-smoke/run-1795929965446/` 写入 `PASS`，
原有无线 IO 39 组及载具扩展 7 组通过，正常停服，`BUILD SUCCESSFUL in 57s`。
最终发布 JAR 已检查不含 smoke 测试类；新增头饰定位、两种库存适配和载具注册器的基础 class 文件均为 Java 8 字节码。

GTNH 候选载具核对：Et Futurum 双人船有原生 passenger / seat API；其箱船、Adventure Backpack 充气船、
Galacticraft 月球车和 Steve's Carts 座位保留原生单乘客规则。其他多座载具通过 IMaidVehicle 显式接入，
不对未知类猜测字段，也不改变单座工具的容量。本轮未替代完整包、跨维度或双客户端载具同步专项。

## 169. P5 内置与 Gecko 包同名模型外观对照

2026-11-29 检查五组 `winefox`、`winefox_blue`、`winefox_matured`、`winefox_jk`、`winefox_hanfu`
及对应 `geckolib:` 条目。五张 PNG 的 SHA-256 完全一致，四个独立几何 JSON、九个动画 JSON
的内容也一致；不同 JSON 的字节差异仅为 CRLF / LF。几何选择、动画覆盖顺序及实体缩放一致。

原生 Java 25 / Angelica 客户端夹具位于 `_work/model-appearance-check/`。
采样修复前读取真实 GL_TEXTURE_MIN_FILTER / MAG_FILTER：五款内置均为 GL_NEAREST（9728），
目录模型包及 ByteArrayTexture 的 ZIP 上传路径均为 GL_LINEAR（9729）。
固定正交投影、视角、光照状态及 512×512 FBO 下，每组静态渲染差异分别为
35320、35042、41082、33344、41710 像素，复现同图不同采样导致的模糊和接缝。
这次采样基线已包含成熟版 / JK 的静态辅助骨骼隐藏修正。

修正两类上传为上游目录 / ZIP 纹理使用的 blur=false、clamp=false；静态隐藏规则按基础模型键
匹配内置与 Gecko 两套条目，纹理变体复用同一基础键。修复后五组 min / mag 均为 9728，
五组静态 RGBA 对照的差异像素全部为 0，ZIP 上传路径的 min / mag 也均为 9728。

```powershell
.\gradlew.bat -I _work/model-appearance-check/init.gradle -PappearancePhase=after spotlessApply build runClient --offline --no-problems-report --no-configuration-cache
```

基线日志 `_work/model-appearance-check/before-run.log` 输出
`MODEL_APPEARANCE_CHECK_PASS equal=false filterDiffs=5 imageDiffs=5`。
最终日志 `_work/model-appearance-check/after-run.log` 输出
`MODEL_APPEARANCE_CHECK_PASS equal=true filterDiffs=0 imageDiffs=0`，写入 `after/result.txt=PASS`，
完整构建 `BUILD SUCCESSFUL in 2m 2s`。前后各十张截图位于对应目录的 `screenshots/`。
本轮验证固定姿态下对应资源的渲染一致性，不替代完整 GTNH 包和任意第三方模型包的实机验收。

## 170. P6 自动女仆备份、轮换与恢复

2026-11-29，JDK 25.0.4 / RFB 精简独立服务端。两个独立 JVM 共用一个新建的真实 Anvil 存档，
使用生产 `EntityMaid`、备份管理器、已注册的 `/tlm` 命令和照片放置入口；测试类只加入专项 source set。

- 写入阶段：四次快照只保留最新三份，按时间倒序读取的经验值和修订号正确；
  入队后立即修改原实体 ForgeData 与物品 NBT，备份仍保留捕获时内容。离线主人仍可备份。
- 真实女仆 tick 在 5 秒配置下自动备份；UUID hash 为 `Integer.MIN_VALUE` 的实体也按错峰时间触发。
  配置使用 long tick 间隔，避免上游 int 乘法溢出和 `Math.abs` 最小整数边界。
- 不同主人文件隔离，路径穿越、错误主人、错误 UUID、错误实体类型及损坏 gzip 被拒绝。
  下界快照落在主世界 `data/maid_backups`，从下界查询同样使用主世界目录。
- 单独损坏第三位主人的索引后继续写四次，仍只保留三份且最新快照可读，原损坏索引字节保持原样。
  日志中的该组 WARN / ERROR 是故意注入故障的预期结果，索引仍需管理员修复。
- 第二个 JVM 读取相同索引、轮换文件和实体存档。照片保留主人、UUID、生命值、好感度、经验、日程、
  任务、模型、声音、背包、双手、护甲和带自定义 NBT 的物品；转换事件可扩展照片数据，备份原文不受影响。
- 管理员通过真实 CommandManager 完成列表、文件列表和照片交付，可点击行存在；无权限发送者被拒绝。
  背包满时成功掉落照片，Forge 取消掉落时报告失败，不把失败当作恢复成功；错误主人不能接收。
- 真实照片放置先拒绝已加载的同 UUID 原女仆，照片数量不变；原实体移除后成功释放并消耗一次。
  原女仆远处区块实际卸载后，即使 `loadChunkOnProvideRequest=false`，持久索引仍显式加载原区块并拒绝重复恢复；
  原实体真正移除、索引过期时可恢复。下界快照在主世界实际放置后使用目标维度与坐标，原 UUID、主人及库存保留。

```powershell
$backupDir = '_work/maid-backup-smoke/fresh-run' # 首次写入须选不存在或全新的目录
.\gradlew.bat -I scripts/maid-backup-smoke.gradle "-PbackupDir=$backupDir" -PbackupPhase=write spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-backup-smoke.gradle "-PbackupDir=$backupDir" -PbackupPhase=read spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

`scripts/run-maid-milestone-smoke.ps1 -Suite Server` 已串行包含备份的 write / read 两阶段。
初次写入验收日志 `_work/maid-backup-write.log` 输出 `MAID_BACKUP_DAMAGED_INDEX_ROTATION_PASS`、
`MAID_BACKUP_ROTATION_SCOPE_DETACH_PASS`、`MAID_BACKUP_AUTOMATIC_MIN_HASH_PASS` 及
`MAID_BACKUP_COMPLETE_PASS phase=write`，完整构建 `BUILD SUCCESSFUL in 1m 54s`。
初次重启验收日志 `_work/maid-backup-read.log` 输出 `MAID_BACKUP_RESTART_PHOTO_COMMAND_PLACE_PASS`、
`MAID_BACKUP_UNLOADED_DUPLICATE_STALE_INDEX_PASS` 及 `MAID_BACKUP_COMPLETE_PASS phase=read`，
完整构建 `BUILD SUCCESSFUL in 35s`。目录 `_work/maid-backup-smoke/acceptance-20261129/` 的两个阶段结果均为 `PASS`。

补充上述跨维度放置及关闭隐式加载边界后，使用全新目录 `_work/maid-backup-smoke/final-20261129/` 顺序复跑两阶段，
两个结果文件均为 `PASS`。最终日志 `_work/maid-backup-final-write.log` / `_work/maid-backup-final-read.log`
分别为 `BUILD SUCCESSFUL in 42s` / `33s`，包含全部既有标记及 `MAID_BACKUP_CROSS_DIMENSION_PHOTO_PLACE_PASS`。
最终发布 JAR 检查不含 smoke 类；备份管理器、备份命令和相机的基础字节码均为 Java 8（major 52），
里程碑 PowerShell 脚本通过语法解析检查，`git diff --check` 通过。

适配范围：1.7.10 NBT 格式用于本端恢复，不直接导入上游 1.20 的存档；备份仅覆盖已加载并 tick 的已归属女仆。
命令沿用等级 2 且目标玩家须在线。没有重跑完整 GTNH 整包或真实客户端聊天点击，不证明断电、磁盘损坏时的设备级持久性。

## 171. P2 / P5 召唤箱专用模型与展开动画

2026-11-29，JDK 25.0.4 / RFB、Angelica 2.2.43 原生精简客户端。
`scripts/maid-box-smoke.gradle` 单独编译 `MaidBoxSmoke`，不加入生产 source set。

- 采用锁定上游 `models/bedrock/entity/cake_box.json` 与 `cake_box_0..7.png`，
  九个文件 SHA-256 均与 `ref/upstream-1.20/` 相同，资产归属和 CC BY-NC-SA 4.0 已列入 `NOTICE.md`。
- 实际 FBO 绘制八种纹理各四种状态：闭盖、开盖、展开 50%、展开 100%。
  32 个画面核对真实源纹理色板、像素覆盖、阶段 / 纹理差异及 GL 状态恢复。
- 真实集成服务端只召唤一名女仆；三阶段交互、手动清理与自动清理各掉落一张纸。
  24 tick 中途 NBT 恢复、44 次动画进度采样、晚追踪及 partialTicks 插值通过。
- 首轮夹具要求采样色数大于 8，但纹理 6 原图本身仅有 8 种 RGBA 色，导致误报。
  最终改为匹配实际源色板和覆盖量，继续保留全部差异断言；另保存该纹理四阶段诊断图。
  首轮失败日志 `_work/remaining-box.log` 保留，没有补写旧 PASS。

```powershell
.\gradlew.bat -I scripts/maid-box-smoke.gradle spotlessApply build runClient --offline --no-problems-report --no-configuration-cache
```

最终日志 `_work/remaining-box-final.log` 含 `MAID_BOX_RENDER_PASS`、`MAID_BOX_NBT_RESTORE_PASS`、
`MAID_BOX_ANIMATION_SYNC_PASS`、`MAID_BOX_INTERACTION_PASS` 和 `MAID_BOX_SMOKE_PASS`，
完整构建 `BUILD SUCCESSFUL in 2m 26s`。
目录 `_work/maid-box-smoke/1795938390215/` 的 `result.txt` 为 `PASS`，
`screenshots/box-stages.png` 的 32 格画面已人工查看，几何、纹理和逐步展开可见。

适配边界：按同步游戏 tick 驱动动画，暂停时不推进；保留本端 `1.6 × 1.6` 交互碰撞箱。
本轮没有重跑完整 GTNH 整包。新建精简实例仍有既有 NEI 翻译配置、GTNH 团队和音频告警，
不将本专项通过扩大为这些系统的验收。

## 172. P3 / P5 家庭餐与野餐完整使用流程

2026-11-29，JDK 25.0.4 / RFB 精简独立服务端。`maid-home-meal-smoke.gradle`
仅编译独立的 `MaidHomeMealSmoke`，调用实际女仆用物状态和家庭 AI。

- 默认食物随机选取一个候选槽，借一份到真实主 / 副手，按完整使用时长消费后回血、应用药效、
  返还容器并发布一次 `MaidAfterEatEvent`。同时覆盖自定义即时消费及定时完成回调。
- 原持物可暂存到多个部分堆叠，使用完毕按实际剩余物恢复；无足够存储空间时拒绝开始并显示气泡。
  换手或受伤中断时不覆盖玩家新物品，源柜失效时将未吃食物退回可用库存或掉落。
- 包满且 Forge 取消食物掉落时，保留未吃食物在真实手位、原持物在真实背包，
  两种初始手位场景均验证 NBT 往返，取消操作不结算回血或完成事件。
- 九个野餐槽均可选食；160 tick 食物完成前不会因旧 100 tick 座位计时而离座。
  好感、野餐成就及冷却沿用上游在开始用餐时结算，与完成时的消费和药效分开。

```powershell
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSeed=0 spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

上一会话最终日志 `_work/remaining-home-meal-final.log` 输出
`MAID_HOME_MEAL_PASS checks=696 eatEvents=5`，`BUILD SUCCESSFUL in 33s`；
目录 `_work/maid-home-meal-smoke/seed-0-1795938672925/` 的 `result.txt` 为 `PASS`。

接续复核发现空野餐垫原先被选址预过滤，使“无食物”气泡只在直接调用夹具时可达。
修正为正常入座后检查，并在失败后等待 200 tick 再选择用餐目标；空零食柜仍不作为疗伤目标，
床和娱乐目标不受重试间隔影响。新增真实 AI 入口检查空垫提示、双手不动、101 tick 正常离座、
补食后 199 tick 内不重试、200 tick 后重新选择及完整消费 / 原物归位。
本轮日志 `_work/continue-home-meal-final.log` 输出 `MAID_HOME_MEAL_PASS checks=805 eatEvents=6`，
`BUILD SUCCESSFUL in 1m 10s`，目录 `_work/maid-home-meal-smoke/seed-0-1795941233982/` 结果为 `PASS`。

适配边界：普通默认食物通过本端非玩家回调完成，不能通用调用要求 `EntityPlayer` 的任意模组食用钩子。
进行中存档只保存真实手和背包库存，重载停止本次用餐，不恢复使用计时或自动将暂存原物换回手中。
此专项没有覆盖用餐中死亡或完整 GTNH 整包，也不替代客户端进食动画的人工验收。

## 173. P2 / P6 第三方功能背包契约

2026-11-29，JDK 25.0.4 / RFB 独立精简专用服与 Angelica 原生客户端。
`maid-backpack-extension-smoke.gradle` 仅在独立 source set 注册扩展背包夹具。

- 实际实体 tick 执行专用数据回调；NBT 恢复数值和自定义库存，旧存档缺标签时保留工厂默认值，
  背包更换或客户端 ID 同步后重建对应实例。七种内置背包与旧熔炉 / 储罐数据路径保留。
- 真实 FML GUI 入口检查归属、距离、当前包 ID；标准页字段从 456 同步到 789。
  客户端实际调用模型 / 纹理和展示物偏移，检查三轴单次变换与矩阵恢复。
- 穿脱回调和自定义卸下物品保留数据；墓碑、取消墓碑生成后的散落、未驯服死亡三种路径，
  分别只收集一份背包、三颗绿宝石及一份胶片，回调仅执行一次。
- 背包满且 Forge 拒绝卸下物品掉落时，保留装备及专用库存。
  另验证卸下产物为两件、已有 63 件时生存 / 创造模式均不部分插入或重复物品；
  已有 62 件时准确合并至 64，并成功卸下一次。
- 上一会话末轮 `actual server entity ticks invoke data callback` 失败来自夹具缺少完整 32 格已加载邻域。
  本轮保留断言并显式加载 5×5 区块；没有通过手动调用数据回调绕开实体更新。

```powershell
.\gradlew.bat -I scripts/maid-backpack-extension-smoke.gradle spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
.\gradlew.bat -I scripts/maid-backpack-extension-smoke.gradle runClient --offline --no-problems-report --no-configuration-cache
```

服务端日志 `_work/continue-backpack-server-final.log` 输出
`MAID_BACKPACK_EXTENSION_NBT_GUI_LEGACY_PASS`、
`MAID_BACKPACK_EXTENSION_CANCELLED_RETURN_PASS partialMerge=true creative=true`、
`MAID_BACKPACK_EXTENSION_DEATH_PASS cases=3` 和 `MAID_BACKPACK_EXTENSION_SERVER_PASS`，
`BUILD SUCCESSFUL in 1m 56s`；目录 `_work/backpack-extension-smoke/server-1795939936289/` 的结果为 `PASS`。
客户端日志 `_work/continue-backpack-client.log` 输出 `MAID_BACKPACK_EXTENSION_GL_MODEL_OFFSET_PASS`
及 `MAID_BACKPACK_EXTENSION_CLIENT_PASS models=33 textures=32 offsets=2`，
`BUILD SUCCESSFUL in 1m 41s`；目录 `_work/backpack-extension-smoke/client-1795940087900/` 的结果为 `PASS`。
已查看该目录 `screenshots/2026-11-29_16.16.24.png`，女仆预览、背包页及物品图标正常。

适配边界：本端使用原生 1.7.10 Container / GuiScreen 与 Bedrock ResourceLocation，
标准页字段是最多 256 项有符号 16 位 progress 值，不自动同步整个 NBT。
卸下快照先于墓碑回调，扩展应只选择一处保存专用库存；后续清空不会撤销快照。
此专项验证显式注册的扩展夹具，没有新增真实第三方背包模组或完整 GTNH 整包验收。

## 174. P2 / P6 祭坛自定义实体与 NBT 产出

2026-11-29，JDK 25.0.4 / RFB 精简专用服，运行真实 CraftTweaker 3.4.8。
专项从本地 GTNH IC2 JAR 提取 API，仅供 CraftTweaker 的原料解析加载；不新增生产硬依赖。

- 附加 NBT、指定子标签与完整根标签复制，递归保留 ForgeData；输入和配方 NBT 不被修改。
  新 UUID、位置、维度和缺省生命值保留；未知实体、碰撞和损坏 NBT 被拒绝。
- 不通用调用可能生成骑手的 `onSpawnWithEgg`，成功 / 取消 / 碰撞均没有该初始化副作用。
- 挂画四方向、缺省画作、旧 `Dir` 转换、物品框内容及绳结边界通过；
  没有支持表面、方向非法或绳结重复时拒绝生成。
- 实际 ZenScript 解析两种参数重载，连续两次 reload 后均为 43 条内置加 2 条脚本配方，
  物品实体的显示产物为副本。实际多方块祭坛失败保留精确材料和 P 点，成功只消费一次。

```powershell
.\gradlew.bat -I scripts/maid-altar-entity-smoke.gradle spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

日志 `_work/remaining-altar-entity-final.log` 输出 `ALTAR_ENTITY_NBT_UUID_COLLISION_PASS`、
`ALTAR_ENTITY_NO_SPAWN_SIDE_EFFECT_PASS`、`ALTAR_ENTITY_HANGING_PASS`、
`ALTAR_ENTITY_ZENSCRIPT_RELOAD_PASS`、`ALTAR_ENTITY_REAL_ALTAR_CONSERVATION_PASS`
和 `ALTAR_ENTITY_COMPLETE_PASS`，`BUILD SUCCESSFUL in 43s`。
目录 `_work/maid-altar-entity-smoke/run-1795938630016/` 的 `result.txt` 为 `PASS`。
日志中损坏 `DropChances` 和非法挂画方向的 ERROR 是故意注入的失败，不是未处理的验收故障。

适配边界：使用本端精确的 1.7.10 EntityList 注册名与 NBT，不导入 1.20 存档；
自然生成的随机职业、装备、幼体或骑乘变种须显式用 NBT 指定。
未覆盖真实第三方实体模组、完整 GTNH 整包或客户端自定义实体外观。

## 175. P4 / P5 在线资源包分类与本地管理

2026-11-30，JDK 25.0.5.1；完整构建、离线资源管理夹具和本地目录原生 GUI 夹具通过。

- `build` 通过，含编译、Spotless、Checkstyle、打包和重映射。
- 离线管理夹具 82 项通过：catalog 分类 / 语言 / 非法行隔离；改名和重复旧 CRC 识别；
  三类及混合包安装；更新和删除旧版副本；未知同名文件冲突；校验失败保留原包；
  ZIP entry 数据与声明 descriptor 检查。
- 原生 GUI 客户端夹具 110 项通过：ALL / MAID / CHAIR / SOUND / UPDATE、混合分类、
  当前 / 旧版 / 冲突按钮状态、分页行 ID、keyword 搜索、窗口尺寸变化时保留搜索光标和选区，
  以及异步删除后的状态扫描和更新列表刷新。生成四张界面截图。

```powershell
.\gradlew.bat build
.\gradlew.bat -I scripts/maid-pack-download-smoke.gradle maidPackDownloadSmoke
.\gradlew.bat -PwithAngelica=false -I scripts/maid-pack-download-gui-smoke.gradle runClient --offline --no-problems-report
```

离线夹具目录 `_work/maid-pack-download-smoke/run-3140461182357142000/` 的结果为 `PASS`；
原生客户端目录 `_work/maid-pack-download-gui-smoke/run-7143039414075256525/` 的结果为 `PASS`，
截图位于其 `screenshots/` 子目录。GUI 运行使用 `withAngelica=false`，隔离开发客户端的
软件 OpenGL / Angelica 组合会在初始化画面触发着色器链接崩溃；此设置不更改生产依赖或用户配置。

适配边界：所有类别安装、更新和删除均在客户端重启后生效，不热重载已加载资源。
本专项使用本地注入 catalog 和 ZIP，不访问在线目录，也没有覆盖真实 HTTP 下载 / 超时 / 重定向；
GUI 只实际执行删除，安装 / 更新路径由离线管理夹具验证。未覆盖完整 GTNH 整包。

### 截图证据复核（2026-11-30）

本次查看上述客户端目录的四张原图，`01-download-all.png` 实际为主菜单，
其余三张下载页在右侧保留主菜单区域。因此“生成截图”不代表截图内容已通过视觉验收，
本节原有110项控件 / 异步删除断言的 `PASS` 仍保留，不扩大为全页布局通过。

夹具 `src/smoke/gui/MaidPackDownloadGuiSmoke.java:191` 在 resize 检查中调用
`gui.setWorldAndResolution(mc, 320, 240)`，检查结束未恢复；启动脚本实际使用854×480窗口和
GUI比例2，正常逻辑尺寸应为427×240。截图按完整窗口尺寸保存（同文件`:297`至`:299`），
所以背景只覆盖左640px。截图从 `ClientTickEvent` 的 END 阶段发起（`:63`、`:77`、`:82`、
`:88`、`:110`），延迟按 tick 计数，没有确认目标页面已完成一帧渲染；首图主菜单旧帧说明
该等待不足以保证截图有效。修复夹具后须重拍核对，不能把这个尺寸差异当作生产 GUI 缺陷。

此次只复核现有源码、结果文件和截图，没有重新执行客户端夹具或新增鼠标点击验收。

### 本轮共用路径回归

接续完成四项切片后，使用同一份生产源码运行既有串行 Brain：

```powershell
.\gradlew.bat -I scripts/maid-brain-smoke.gradle -PbrainSeed=2 runServer --offline --no-problems-report --no-configuration-cache
```

日志 `_work/continue-brain-final.log` 输出 `MAID_BRAIN_SERIAL_PASS seed=2 coreTicks=1280 workResets=21`
和 `MAID_DEATH_INVENTORY_PASS cases=4`，`BUILD SUCCESSFUL in 1m 39s`；
目录 `_work/maid-brain-smoke/seed-2-1795941305149/` 的 `result.txt` 为 `PASS`。
覆盖 1320 tick 的既有任务切换、用物状态、活动切换及四种死亡库存路径。

同一份源码的原生客户端回归命令：

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle runClient --offline --no-problems-report --no-configuration-cache
```

日志 `_work/continue-client-final.log` 输出祭坛、背包组件、Gecko 关键帧、15 组附件矩阵、
七种背包、259 个模型及四种 GUI 的通过标记，末尾为 `MAID_CLIENT_COMPLETE_PASS mode=visual`，
`BUILD SUCCESSFUL in 1m 11s`；目录 `_work/maid-client-smoke/visual-1795941404585/` 的结果为 `PASS`。
本轮客户端仍有既有音频 / 配置告警，退出末尾还有未附堆栈的 `Client Shutdown Thread` 提示，
没有将功能专项通过扩大为这些日志问题已解决或音频人工验收。

已检查本轮发布 JAR 不含 smoke 测试类，包含九个召唤箱资源及 `META-INF/licenses/NOTICE.md` 署名；
`IBackpackData`、`IMaidBackpack`、`EntityBoxModel`、`MaidHomeMeal`、`AltarRecipe` 的基础 class 均为 Java 8（major 52）。
九个召唤箱资源与锁定上游 SHA-256 一致，里程碑 PowerShell 脚本语法检查及 `git diff --check` 通过。

## 176. P4 / P5 UI 首个切片：功能背包入口、基础槽与布局

2026-11-30，JDK 25.0.5.1。UI-01 的独立完整构建日志 `_work/ui-01-build.log` 为
`BUILD SUCCESSFUL in 3m 3s`。接续背包布局、末影六基础格和测试夹具后，执行：

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui -PbackpackSmokeNativeJdk=true build runClient --offline --no-problems-report
```

日志 `_work/ui-backpack-native-jdk.log` 为 `BUILD SUCCESSFUL in 3m 6s`，包含生产及专项编译、
Spotless / Checkstyle、降级、打包和原生客户端；目录
`_work/backpack-extension-smoke/ui-client-1795973246003/` 的 `result.txt` 为 `PASS`。
最终标记 `MAID_UI_ENTRY_COMPLETE_PASS backpacks=9 screenshots=9`，没有 `MAID_UI_ENTRY_FAIL`。

- 新夹具 `MaidUiEntrySmoke` 通过客户端 `playerController.interactWithEntitySendPacket` 正常空手、非潜行右击。
  覆盖空背包、小 / 中 / 大 / 工作台 / 熔炉 / 储罐 / 末影箱及自定义 provider；不是直接构造目标 GUI。
- 每种背包均从女仆配置、任务配置、饰品关闭和模型 ESC 返回 MAIN，调用实际生产控件回调并经过网络。
  核对两端容器类型、windowId、槽位数量、当前背包及 MAIN 选中不可点击状态。
  预期槽数依次为48 / 54 / 66 / 78 / 70 / 63 / 62 / 75 / 54；末影额外核对六基础格和27个私人末影格。
- 小背包经原生 `windowClick` 将三枚绿宝石 shift 移入玩家，再移回女仆，双端核对数量守恒。
  三个错误打开场景（非主人、超距、过期背包物品 ID）均拒绝；打开扩展包后换成空背包会关闭已失效窗口。
- 全部九页使用实际854×480窗口、GUI比例1；同一目标 screen 完成两次 RenderTick END 后截图，
  同时核对实际逻辑尺寸，没有沿用下载页旧夹具的 resize / 旧帧做法。
  已逐张检查 `screenshots/01-ui-empty.png` 至 `09-ui-extension.png`，未见主菜单旧帧、底图缺失或槽框错位。
  熔炉等待火焰和烹饪进度同步后抓帧，储罐等待5000 mB水同步后抓帧。
- 四张专用底图与两张储罐槽图标均与锁定上游 SHA-256 一致，`NOTICE.md` 登记来源和 CC BY-NC-SA 4.0。
  发布 JAR 包含全部六张新资源及署名，不含专项测试类；本轮涉及的 EntityMaid、GuiMaid、
  MaidBackpackContainer、MaidToggleTabMessageHandler 基础 class 均为 major 52。

同一源码另运行既有扩展背包回归，保持默认 `backpackMode=extension`：

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackSmokeNativeJdk=true runClient --offline --no-problems-report
```

`_work/ui-backpack-extension-regression.log` 输出 `MAID_BACKPACK_EXTENSION_GL_MODEL_OFFSET_PASS`
和 `MAID_BACKPACK_EXTENSION_CLIENT_PASS models=20 textures=19 offsets=2`，
`BUILD SUCCESSFUL in 1m 54s`。目录 `_work/backpack-extension-smoke/extension-client-1795973499840/`
结果为 `PASS`；覆盖既有模型 / GL 矩阵、扩展 GUI 工厂及字段456→789同步，默认扩展测试未被新 UI 模式替代。

### 专项编译环境与验证边界

默认 `--release 17` 专项编译报“致命错误: 无法关闭编译器资源”。仅针对该 JavaCompile 增加临时 `-XDdev`
后，在 `_work/ui-backpack-javac-cause.log` 定位为
`java.nio.file.AccessDeniedException: C:\Users\zhou2008\AppData\Local\Programs\Temurin\jdk-25.0.5.1+2\lib\ct.sym`，
来自 ZipFileSystemProvider.removeFileSystem 的路径解析；单目标编译也复现，不能归因于并行降级。
尝试 `--release 25` 仍复现，申请的沙箱外调用因自动权限审核超时没有执行。

最终脚本新增显式 `-PbackpackSmokeNativeJdk=true`：只对专项 source set 取消 `--release`，
使用当前 JDK API、source / target 17 编译。默认专项仍保留 `--release 17`，生产发布 / API JAR 的
JvmDowngrader 配置不变。此运行不构成 Java 17 客户端兼容验收。所有调用继续使用配置缓存，
没有加入 `--no-configuration-cache`；这不是配置缓存不兼容的例外记录。

`withAngelica=false` 沿用第175节的本地软件 OpenGL 隔离策略，不改变生产依赖。
实际渲染器为 Mesa llvmpipe；仍有既有无 OpenAL 设备、开发环境 FML / Mixin 和 stencil buffer 提示。
两次客户端退出末尾仍有未附堆栈的 `Client Shutdown Thread` 提示，本轮没有将其列为已修复。
控件通过其真实 mousePressed / keyTyped 回调执行，没有模拟硬件鼠标或 Forge 的整条点击事件链。
本专项未运行上游1.20客户端同屏逐像素对比、多人独立客户端或完整 GTNH 整包；储罐截图覆盖半满水，
没有将此扩大为其他流体、容量极值或 tooltip 边缘位置的运行验收。

## 177. P4 / P5 UI 接续切片：信息、仆人铃、切换器与隙间过滤

2026-11-30，JDK 25.0.5.1 / RFB 精简客户端。接续上一会话未完成的 UI-03 / UI-04 / UI-05 / UI-09，
保留此前背包入口与布局切片；所有命令沿用配置缓存，没有添加 `--no-configuration-cache`。

### 信息提示与仆人铃

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-input -PbackpackSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

日志 `_work/continue-ui-input.log` 为 `BUILD SUCCESSFUL in 3m 57s`，含生产完整构建、专项编译及客户端。
目录 `_work/backpack-extension-smoke/ui-input-client-1796018005742/` 的 `result.txt` 为 `PASS`，
最终标记 `MAID_UI_INPUT_COMPLETE_PASS languages=2 cancelCases=4 screenshots=4`。

- 使用实际中英语言资源，分别检查本地预览的 0 / 9 战绩及段位；五子棋名称只翻译一次，没有 `%d` 或翻译键泄露。
  这四项检查使用隔离预览实体，**不验证真实女仆非零战绩同步**；`gomokuWinCount` 仅存取 NBT 的既有限制仍在。
- 通过 `playerController.interactWithEntitySendPacket` 持铃正常右击自家女仆，核对客户端与服务端实体 UUID。
  确认编辑页覆盖普通玩家库存；关闭后服务端处理实体交互也没有另开 MAIN。
- 默认输入为空并聚焦，开启按键重复和光标计时；经文本事件及生产 `keyTyped` 输入中文 / 英文、删除、
  非空 / 空草稿 resize、32 字符上限和达到上限后的继续编辑均通过。Enter 不增加提交行为。
- Done 恰好发送 / 接收一条真实 FML 绑定消息，两端铃铛 UUID / 名称 NBT 一致，保留额外 `UiSentinel` 标签。
  空串、纯空格 Done、Cancel 和 ESC 四条路径均不发送额外消息，不改客户端 / 服务端 NBT，并关闭按键重复。
- 已查看 `screenshots/01-gomoku-info-en.png`、`02-gomoku-info-zh.png`、`03-bell-empty-uuid.png`、
  `04-bell-draft-after-resize.png`；均为目标页面，提示、UUID 与草稿位于对应控件区域，没有主菜单旧帧或尺寸遗留。

旧夹具失败原因及修正：临时信息页是 `GuiContainer`，本地关闭须走 `thePlayer.closeScreen()` 恢复原生玩家容器，
不能仅隐藏画面后开始真实交互；lwjgl3ify 3.0.42 又将输入框写字重定向至 SDL 文本缓冲。
日志先重现只有 `keyTyped` 不产生文字的空缓冲，再经实际公开 `InputEvents.injectTextEvent(TextEvent)`
进入已注册监听器，随后调用 GUI 按键回调。没有用 `setText` 绕过仆人铃输入断言，未改生产代码的输入方式。

### 模型切换器

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-switcher -PbackpackSmokeNativeJdk=true runClient --offline --no-problems-report
```

日志 `_work/continue-ui-switcher.log` 为 `BUILD SUCCESSFUL in 2m`，输出
`MAID_UI_SWITCHER_CLOSE_ORDER_PASS presets=2`、`MAID_UI_SWITCHER_DRAFT_APPLY_CANCEL_PASS`、
`MAID_UI_SWITCHER_SERVER_VALIDATION_PASS invalidLists=6 ownership=1 distance=1 replacement=1` 及
`MAID_UI_SWITCHER_COMPLETE_PASS checks=301 packets=6 screenshots=3`。
目录 `_work/backpack-extension-smoke/ui-switcher-client-1796018295178/` 的 `result.txt` 为 `PASS`。

- 真实方块入口、绑定女仆未加载时新增空预设，前后切换、resize、进入模型浏览器的选择 / ESC 返回均保留整表草稿。
  重复 S35 不覆盖本地草稿，打开或退出模型浏览器不会提前提交。
- 玩家原生 `closeScreen()` 先发送关闭包、后触发 `onGuiClosed`，整表仍成功提交；重开读取已保存的选中项。
  显式 Save、无已加载女仆的 Apply、加载真实女仆后 Capture / Apply 均通过，客户端绑定查找使用同步后的真实 UUID。
- Cancel 丢弃修改及新增 / 删除，16 项上限、删除释放容量、清空整表、背包键关闭保存、失效会话 ESC 退出、
  非法草稿保留待改及未收到服务端会话时禁用编辑均通过；原生客户端共发送六条生产快照。
- 服务端经消息编解码检查六类非法列表，以及非法索引 / 会话、非主人、超距和原坐标替换实例，均拒绝且不部分写入。
  这些拒绝路径直接驱动服务端消息处理和任务队列，不冒充另一个真实网络客户端。
- 已逐张查看 `01-switcher-unsaved-drafts.png`、`02-switcher-applied.png`、`03-switcher-waiting-for-server.png`；
  草稿、按钮和等待提示均位于目标页，无旧帧或底板错位。仍使用本端重绘布局，未声称上游像素对齐。

### 隙间过滤槽与客户端物品引用

首次接续执行 `spotlessApply build runClient` 的 UI-09 专项在 `_work/continue-ui-filter.log` 为
`BUILD SUCCESSFUL in 3m 54s`，九槽过滤、正常 / Shift 拒收和 NBT 一致通过。
随后补齐 window 0 热栏更新的引用重绑，并运行最终相同源码验证：

```powershell
.\gradlew.bat build --offline --no-problems-report
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-filter -PbackpackSmokeNativeJdk=true runClient --offline --no-problems-report
```

常规无 init 脚本构建日志 `_work/continue-ui-final-build.log` 为 `BUILD SUCCESSFUL in 18s`，
含编译、Spotless / Checkstyle、降级、打包和重映射任务；复用未变更任务不代表重新运行所有任务。
最终过滤日志 `_work/continue-ui-filter-final.log` 为 `BUILD SUCCESSFUL in 1m 56s`，输出
`MAID_UI_FILTER_HOTBAR_RESYNC_PASS clientServerNbt=true` 以及
`MAID_UI_FILTER_COMPLETE_PASS normalReject=true shiftReject=true singleSlots=9 conservation=16 filterModes=2`。
目录 `_work/backpack-extension-smoke/ui-filter-client-1796018468757/` 的 `result.txt` 为 `PASS`。

- 实际手持物品入口及 `playerController.windowClick`，正常放入和 Shift 均拒绝临时黑名单中的四个苹果，
  光标 / 玩家 / 过滤槽合计始终不变；十二枚绿宝石 Shift 填满九个单物品过滤槽后保留三枚，满槽不截断或丢失。
- Shift 取出、光标正常放回、再次填满及清空九槽均核对两端数量、单格上限和物品 NBT。
  过滤名单的白名单 / 黑名单匹配另直接调用既有传输匹配函数，未冒充完整世界传输测试。
- 服务端实际发送 window 0 热栏 S2F，等待客户端手持物品对象确实被替换后继续真实取出 / 放回；
  客户端过滤容器、手持物品和服务端 NBT 仍一致，最终十二枚绿宝石及四个苹果全部回到玩家。
  该包经过真实本地网络；夹具主动触发同步，不依赖外部模组恰好产生一次热栏更新。
- 旧版成功点击可能更新服务端容器缓存同时抑制槽同步；本轮修复客户端写入当前物品的引用，
  没有靠放宽 NBT 断言或延长等待把错误改成通过。服务端没有自动接纳替换的另一件隙间。

发布 JAR 检查不含 smoke 类，并包含 `META-INF/licenses/NOTICE.md`；EntityMaid、MaidInteraction、
GuiServantBellSet、WirelessIOContainer、WirelessIOInventory、GuiModelSwitcher、ModelSwitcherMessage 和
TileEntityModelSwitcher 的基础 class 均为 major 52。此前六张背包纹理再次核对与锁定上游 SHA-256 一致。
`git diff --check` 通过。没有新增资源或更改上游资产许可。

### 共同验证边界

截图等待同一目标 screen 完成两次 RenderTick END，并校验实际逻辑尺寸；实际窗口854×480，GUI比例1。
控件通过真实生产回调驱动，非硬件鼠标 / 键盘自动化；输入覆盖 BMP 中文，未覆盖操作系统 IME 组合或代理对。
运行继续使用第176节的 `backpackSmokeNativeJdk=true` 专项编译选项，不构成 Java 17 运行验收；
`withAngelica=false` 沿用本地软件 OpenGL 隔离设置，没有改变生产依赖。
本轮未运行上游1.20客户端逐像素对比、多客户端并发或完整 GTNH 整包；切换器实例 UUID 不是并发内容版本，
多个已授权窗口的整表提交仍为后提交覆盖前提交。日志仍有既有开发环境 / 音频 / stencil 提示，
以及被本地网络权限阻止的玩家皮肤请求；部分退出仍有未附堆栈的 `Client Shutdown Thread` 提示，均未列为已修复。

## 178. P4 / P5 UI-07 子切片：资源包删除与外链确认

2026-11-30，JDK 25.0.5.1。资源包下载页在执行删除或打开外链前显示原生 1.7.10 确认页：
删除使用 `GuiYesNo`，外链使用 `GuiConfirmOpenLink`；取消返回下载页，只有确认后才继续操作。
客户端关闭链接的设置会禁用网站按钮。外链仍经 `MaidPackDownloads.websiteUri` 的 HTTP(S) 校验与回退逻辑。

```powershell
.\gradlew.bat spotlessApply
.\gradlew.bat build --offline --no-problems-report
.\gradlew.bat -PwithAngelica=false -I scripts/maid-pack-download-gui-smoke.gradle runClient --offline --no-problems-report
```

格式化成功；完整构建 `BUILD SUCCESSFUL in 5m 28s`。GUI 夹具输出
`MAID_PACK_DOWNLOAD_GUI_PASS checks=124`，`BUILD SUCCESSFUL in 2m 38s`；
结果文件 `_work/maid-pack-download-gui-smoke/run-10730251776748670699/result.txt` 为 `PASS`。

- 取消删除后，已安装 ZIP 仍存在且后台操作没有启动；确认删除后执行真实异步删除，并复核安装状态、旧版 ZIP 与冲突文件。
- 外链确认覆盖取消不调用 opener、确认将校验后的 URI 交给注入 opener，以及关闭链接设置禁用网站按钮。夹具不访问在线目录、不启动系统浏览器。
- 本次验证交互回调，没有完成 GUI 像素对齐验收。第175节记录的截图尺寸恢复和目标页渲染屏障问题仍在；本轮生成的截图未作为视觉通过证据。

## 179. P4 / P5：移除在线资源包下载

2026-12-01，按用户决定放弃在线资源包下载。移除模型浏览器的下载按钮与提示、
`GuiMaidPackDownloads`、`MaidPackDownloads`、下载后注册入口及对应的两个 smoke 类和 Gradle init 脚本。
专用下载翻译与手册中的下载界面操作说明同步清理；外部模型、坐垫和语音包继续从
`tlm_custom_pack/` 的本地文件夹或 ZIP 加载。

第175、178节及更早的在线下载验证保留为历史记录，其中已删除脚本的命令不再适用于当前版本。
UI-07 下载页布局、进度显示和旧截图夹具问题退出验收范围。

## 180. P4：真实五子棋战绩同步

2026-12-01，JDK 25.0.5.1。`MaidStatusMessage` 在原有容器授权、窗口 / 女仆 ID 校验及 20 tick 刷新路径内
携带非负战绩；信息页读取已收到的服务器快照。没有增加每实体常驻包或改变存档格式。

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-gomoku -PbackpackSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

日志 `_work/goal-gomoku-sync.log` 为 `BUILD SUCCESSFUL in 4m 43s`，含生产与专项编译、Spotless、Checkstyle 和打包。
新夹具 `MaidGomokuSyncSmoke` 通过真实服务端 FML 开窗、原生编码 / 网络 / 客户端处理及开窗中变化，输出：
`MAID_GOMOKU_SYNC_PASS records=0,9,10 languages=2 reopen=true screenshots=2`。
客户端实体的本地战绩始终为 0，而实际信息页正确显示服务器的 9 / 10 次，避免再次使用本地修改冒充同步。

运行目录 `_work/backpack-extension-smoke/ui-gomoku-client-1796058903528/` 的 `result.txt` 为 `PASS`。
已人工查看 `screenshots/01-gomoku-network-en.png` 与 `02-gomoku-network-zh.png`，标签、非零次数和段位可见。
本次是精简集成服双端，不替代两个独立客户端或完整 GTNH 验收；`backpackSmokeNativeJdk=true` 仍非 Java 17 运行证据。
既有 OpenAL 设备不可用、皮肤请求受网络权限限制及退出 `Client Shutdown Thread` 提示没有在本切片修复。

## 181. P4 / P6：模型切换器过时提交保护

2026-12-01，JDK 25.0.5.1。整表提交在原有实例 UUID / 主人 / 距离检查之外携带运行时内容版本，
两个基于同一版本的快照只允许先提交者生效。客户端收到别处的新版本时保留本地草稿、停用保存 / 应用并提供显式重新加载；
已经发出的过时包仍由服务端拒绝，返回本地化聊天提示及当前 S35 快照。成功提交等待实际快照确认后才能再次提交。
内容版本不写入方块 / 物品 NBT，重复发布 S35 不增加版本；绑定与权限仍实时检查，不把只改绑定当作预设内容冲突。

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-switcher -PbackpackSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

日志 `_work/goal-switcher-concurrency.log` 为 `BUILD SUCCESSFUL in 3m 51s`，
输出 `MAID_UI_SWITCHER_CONCURRENCY_PASS staleRejected=true draftRetained=true reload=true` 和
`MAID_UI_SWITCHER_COMPLETE_PASS checks=376 packets=7 screenshots=4`。
原有整表草稿、浏览返回、关闭包先到、保存 / 应用 / 取消、无效列表、权限、距离及同坐标替换检查均保留。
新增用例既编码两个同版本快照，也通过真实 FML 网络故意发送一个过时应用包，确认没有覆盖更新后的服务端列表。
已查看 `_work/backpack-extension-smoke/ui-switcher-client-1796059542370/screenshots/04-switcher-concurrent-conflict.png`，
保留草稿、禁用按钮、Reload 和冲突提示均可见，运行目录 `result.txt` 为 `PASS`。

该证据是精简集成服双端和两个逻辑编辑快照，不冒充两个独立物理客户端；后续 UI-05 外观另行取证。
既有无输出设备、受限皮肤请求和退出提示仍保留，不将其列为本切片已修复。

## 182. P4 / P5：切换器列表与预览外观

2026-12-01，沿用第181节命令和JDK25，日志 `_work/goal-switcher-visual.log` 为 `BUILD SUCCESSFUL in 3m 50s`。
实际标记 `MAID_UI_SWITCHER_COMPLETE_PASS checks=452 packets=7 screenshots=6`，并保留并发、草稿及安全检查的全部标记。

主体恢复上游256×166底图、右侧每页六条模型列表、选中态、独立翻页、绑定UUID及左侧模型预览。
原模型ID输入、捕获/应用、取消和前后项快捷控件继续可用；其附加布局是本端便利入口，不声称整屏与上游逐像素相同。
新增原生用例由服务端同步七条预设，验证第七条初始打开第二页、上一页六条、点击列表更新预览且不提前发包。
原生resize、浏览返回、保存/应用、正常关闭、取消、过时草稿保留与重新加载均继续通过。

`textures/gui/model_switcher.png` 逐字节复制锁定上游，SHA-256为
`F5E34D1FCC9412E2950919C1C88286380EA0C2DB74A183CD7DCC0BB2F71CFDE1`，署名和CC BY-NC-SA4.0已记入`NOTICE.md`。
运行目录 `_work/backpack-extension-smoke/ui-switcher-client-1796060169461/` 的 `result.txt` 为 `PASS`。
已查看截图 `04-switcher-concurrent-conflict.png`、`05-switcher-list-page2.png`、`06-switcher-list-page1.png`，
主体背景、实际模型、两页列表、选中态及冲突入口可见，没有用主菜单旧帧冒充GUI取证。
本专项仍为精简集成服，不替代完整包、独立双客户端和Java17验收。

JDK 25 执行 `.\gradlew.bat spotlessApply build --offline --no-problems-report`，
完整构建 `BUILD SUCCESSFUL in 7m 19s`，配置缓存正常保存；日志为 `_work/remove-online-download-build.log`。
发布 JAR 及编译输出均不含下载器和下载页类；发布 JAR 保留本地模型 / 坐垫加载器和许可文件，
中文手册已使用「本地模型包」，无下载页专用翻译。`git diff --check` 通过。
本轮为功能移除、静态复核和打包验证，未重新运行客户端或完整 GTNH 整包验收。

## 183. P4：狐卷轴维度列表与原生追踪

2026-12-01，JDK 25.0.5.1。狐卷轴按数字维度分组，维度侧栏每页八项，目标每页五卡片，
显示名称、坐标、同维度距离 / 跨维度提示；独立追踪不会关闭列表。服务端保留实时主人、手持卷轴、
红白类型与 UUID 检查，并拒绝目标维度过时的追踪请求。不加载未注册维度来生成列表。

```powershell
.\gradlew.bat -I scripts/maid-fox-scroll-smoke.gradle -PfoxSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat -PwithAngelica=false -I scripts/maid-fox-scroll-smoke.gradle -PfoxSmokeNativeJdk=true runClient --offline --no-problems-report
.\gradlew.bat -PwithAngelica=false -I scripts/maid-fox-scroll-smoke.gradle -PfoxSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

专用服日志 `_work/continue-fox-server.log` 为 `BUILD SUCCESSFUL in 4m 29s`，
`MAID_UI_FOX_SERVER_PASS checks=87 dimensions=12 maxCards=5 codecs=2`；
目录 `_work/fox-scroll-smoke/server-1796104341945/result.txt` 为 `PASS`。
首次客户端 `_work/continue-fox-client.log` 为 `BUILD SUCCESSFUL in 3m 1s`，203 项检查和五图通过。
截图发现原版字体的 Unicode 翻页箭头不清，改用 `^` / `v` 后重新完整构建及运行；
最终日志 `_work/continue-fox-final.log` 为 `BUILD SUCCESSFUL in 3m 17s`，
`MAID_UI_FOX_NATIVE_PASS checks=188 screenshots=5 nativeOpen=true nativeTrack=true`。
检查数包含按 tick 执行的断言，次数可随时序变化，不是固定用例数量。
最终目录 `_work/fox-scroll-smoke/client-1796104872928/result.txt` 为 `PASS`。

原生 `sendUseItem` 开卷轴和真实 FML 请求覆盖 12 维度、主世界七条 5+2、维度翻页、追踪 NBT 与保持开窗、
空列表和 320×240 控件边界。专用服覆盖负数 / 极大页、陌生主人、红白隔离、未持卷轴、非法 UUID 及已变维度。
最终五图 `ui-fox-overworld-page1.png`、`ui-fox-overworld-page2.png`、`ui-fox-dimensions-page2.png`、
`ui-fox-cross-dimension.png`、`ui-fox-empty.png` 已逐张检查，卡片、翻页、距离及空状态均来自目标页面。

协议新增维度字段，客户端与服务端须同版本；数字维度替代上游 ResourceKey，没有引入现代 API 或新增资产。
这是精简专用服和集成客户端验证，不替代完整 GTNH、Java 17、第三方维度模组或物理鼠标验收。
本轮 OpenAL 实际初始化成功并启动声音引擎；仍不能据此声称已完成人工听测。

## 184. 接续验收的运行环境诊断

2026-12-01，恢复上一会话的完整包采样时，确认旧目录
`_work/maid-full-pack-smoke/comparison-1-50-20261201-014816-151/` 在依赖加载阶段失败：
`FalsePatternLib Deploader` 因 `java.awt.AWTError: no screen devices` 退出，没有生成有效性能数据。
隔离实例缺少源实例的 `falsepattern/` 缓存，旧启动参数还显式关闭 AWT headless。
运行脚本现在复制该依赖缓存；复用目录时只补缺失缓存文件。
保留原测试包只读来源，不以缺少采样结果推测帧率。

独立的 Mesa 预加载 agent 在初次恢复时另报原生 DLL 依赖缺失。
`run-maid-full-pack-smoke.ps1` 新增显式 `NativeLibraryDirectory` 参数，仅在启动子进程时前置到 PATH，
随后恢复调用方 PATH，并将目录记录到 `runtime.json`。实际启动选项和性能结果在后续验收节记录。
这些调整用于本地隔离环境，不进入模组发布 JAR。

系统输入法预检使用已安装的 Windows computer-use 技能和 `@oai/sky`。
`list_apps` 连续两次返回 `computer-use request timed out: list_apps`；按技能恢复流程重置 JavaScript 会话、
重新初始化后再次返回相同错误。未取得任何目标窗口，未发送应用输入，停止该自动化路径。
因此本次没有系统 IME 组合、候选选择或焦点切换证据，也不据此判定游戏输入法本身存在故障。
SDL 完整文本提交和代理项边界仍由独立的原生客户端专项验证，不能替代该人工 / 系统操作验收。

## 185. P3 / P6：进行中用餐存档及死亡物品守恒

2026-12-01，JDK 25.0.5.1。先仅加入回归夹具，在旧生产代码上运行，随后应用最小修复并重跑。
未驯服女仆死亡时，原代码把库存 `ItemStack` 直接交给掉落实体但未清空原槽，
用餐目标清理仍能操作同一对象。修复为使用已有 `getStackInSlotOnClosing` 移交物品所有权后再掉落，
不改已驯服女仆的墓碑流程或食用时机。

```powershell
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSeed=0 spotlessApply build --offline --no-problems-report
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSeed=0 -PhomeMealSmokeNativeJdk=true spotlessApply build --offline --no-problems-report
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSeed=0 -PhomeMealSmokeNativeJdk=true runServer --offline --no-problems-report
# 应用 MaidDeathInventory 的所有权移交修复后：
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSeed=0 -PhomeMealSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

首条命令的 `_work/continue-meal-build.log` 在 `compileMaidHomeMealRegressionJava` 以
“致命错误: 无法关闭编译器资源”失败，沿用第176节已记录的本地 `ct.sym` 限制。
脚本仅新增显式 `homeMealSmokeNativeJdk=true` 选项，解除专项编译的 release 并以 source / target17 编译；
默认 `--release8`、正式发布字节码与配置缓存设置均未改变。该选项不证明 Java8 / Java17 API 或运行兼容。
原代码下专项构建 `_work/continue-meal-native-build.log` 为 `BUILD SUCCESSFUL in 31s`。

实际缺陷复现日志 `_work/continue-meal-before-fix.log`：
`MAID_HOME_MEAL_IN_PROGRESS_NBT_PASS cases=2` 后，
`exact material count 128xitem.stick@0 death mode=3 kind=0 after goal cleanup` 断言失败，
未生成 PASS，Gradle 正确以 `BUILD FAILED in 1m 7s` 结束。
失败目录 `_work/maid-home-meal-smoke/seed-0-1796106019153/` 保留。

修复后 `_work/continue-meal-after-fix.log` 为 `BUILD SUCCESSFUL in 3m 36s`，包含正式编译、
Spotless / Checkstyle、降级、打包与专用服执行，输出：
`MAID_HOME_MEAL_IN_PROGRESS_NBT_PASS cases=2`、`MAID_HOME_MEAL_DEATH_IN_PROGRESS_PASS cases=8`、
`MAID_HOME_MEAL_PASS checks=1725 eatEvents=6`。
目录 `_work/maid-home-meal-smoke/seed-0-1796106110985/result.txt` 已读取为 `PASS`。

两类食物为原版金苹果及扩展计时食物。存档在真实非零使用进度、双手占用、原物分存两格时写出；
重新构造生产实体并加载 NBT 后不恢复计时，食物与原物仍在真实库存，不产生完成回调、容器或药效。
死亡八例为两类食物分别覆盖正常墓碑、事件接管墓碑、拒绝墓碑生成后的实际散落和未驯服散落。
清理前后及重复死亡 / 清理均重新读取实际掉落实体的物品，核对 NBT 与总量，不使用事件时的副本掩盖引用变化；
复生胶片不得重复保存已转移库存或未完成食物效果。
本切片是精简专用服回归，不代替完整 GTNH、外部食物模组或真实玩家操作验收。
## 186. P4 / P5：模型浏览器、详情页与缓存原生验收

2026-12-01，JDK 25.0.5.1。使用未修改的内置女仆模型包作为真实目录来源，另在隔离运行目录生成八个本地长元数据 / 分页夹具；夹具只复制上游模型和纹理，不进入发布资源。

```powershell
# Angelica 路径在本机 Mesa llvmpipe 启动阶段因 FFP shader invariant 冲突退出；未进入夹具逻辑。
.\gradlew.bat -I scripts/maid-model-ui-smoke.gradle -PmodelUiNativeJdk=true runClient --offline --no-problems-report
# 使用与其它 UI 专项一致的无 Angelica 客户端路径：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-model-ui-smoke.gradle -PmodelUiNativeJdk=true runClient --offline --no-problems-report
```

最终日志为成功的 Gradle `runClient`，运行目录
`_work/model-ui-smoke/run-1796119686781/` 的 `result.txt` 为 `PASS`；输出
`MAID_MODEL_UI_COMPLETE_PASS checks=3237 screenshots=9 java=25.0.5.1`。
原生夹具实际打开女仆和座椅浏览器，检查真实模型包数量、长描述换行、八页 / 七页目录、模型详情、Shift 入口、选择包后的服务端模型包、缩放到 GUI scale 2、返回链、缓存开启 / 关闭及共享 FBO/LRU 重载。

已生成 9 张目标页截图，并抽查模型列表、女仆详情和坐垫详情页面：`01-model-list.png`、`02-model-list-long.png`、
`03-model-list-scale2-long.png`、`04-model-details.png`、`05-chair-list.png`、
`06-chair-list-scale2-long.png`、`07-chair-details.png`、
`08-chair-list-cache-after-reload.png`、`09-chair-list-cache-off.png`。
本次为精简集成客户端 + 内置模型包验收，不替代完整 GTNH 包、独立双客户端或 Java 17 运行；OpenAL 无默认设备时由客户端切换静音，网络皮肤请求仍受本机权限限制。

## 187. P4：扫帚独乘无法飞行 HUD（UI-11）

2026-12-01，JDK 25.0.5.1。核对锁定上游 `client/overlay/BroomTipsOverlay`，以及本地 Forge 1.7.10
`GuiIngameForge#renderCrosshairs`、`RenderGameOverlayEvent.Post`、`Gui.func_146110_a` 和字体换行接口。
玩家骑乘扫帚而客户端没有女仆乘客时，绘制 16×16 警告图标及 150px 换行居中文案；隐藏 HUD 时跳过。
使用已有 `EntityBroom#getMaidPassenger` 读取同步座位，不新增网络字段。
独立图标裁自锁定上游 `download_background.png` 的 (48,16) 区域，署名及 CC BY-NC-SA 4.0 见 `NOTICE.md`。
17 个现有语言文件均保留同一提示键；上游缺少译文的六种语言回退上游英文。

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-client-smoke.gradle -PclientMode=broom-hud -PclientSmokeNativeJdk=true runClient --offline --no-problems-report
# 改用原生交互骑乘后，并追加隐藏 / 恢复 HUD 及截图文件检查：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-client-smoke.gradle -PclientMode=broom-hud -PclientSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

首轮目录 `_work/maid-client-smoke/broom-hud-1796122921443/` 在 phase 0 超时，Gradle 正确报错，未生成 PASS。
夹具在服务端 spawn 同 tick 直接 mount，S1B 骑乘包早于客户端实体出现；该失败不作为 HUD 验收通过。
经核对 `EntityPlayerMP#mountEntity`、`EntityTrackerEntry`、`NetHandlerPlayClient#handleEntityAttach` 与
`PlayerControllerMP#interactWithEntitySendPacket`，改为等客户端收到扫帚实体后发送原生交互包。
新夹具仅在 `broom-hud` 模式注册，原夹具在该模式跳过，防止其它客户端专项被重复启动世界。

最终日志 `_work/broom-hud-acceptance.log` 为 `BUILD SUCCESSFUL in 2m 32s`，配置缓存正常保存；
输出 `MAID_BROOM_HUD_PASS emptyFrames=46 occupiedFrames=20`。
运行目录 `_work/maid-client-smoke/broom-hud-1796124231370/` 的 `result.txt` 为 `PASS`。
客户端确认独乘、设置 `hideGUI=true`、恢复 HUD，再由服务端生成所属女仆并通过生产逻辑自动登乘。
夹具检查四张 PNG 均存在、可解码且与 framebuffer 尺寸一致。
已逐张查看 `broom-hud-empty.png`、`broom-hud-hidden.png`、`broom-hud-restored.png`、`broom-hud-occupied.png`：
英文图标 / 文案在独乘及恢复时可见，隐藏及共乘时消失。帧计数只证明状态事件发生，显示结论来自实际截图。

这是精简集成客户端的程序化交互及英文显示验收，不替代完整 GTNH、独立双客户端、Java 17、
其它语言 / GUI 缩放或物理 F1 按键验收。沿用无 Angelica 路径以避开第186节记录的 Mesa shader 初始化失败；
OpenAL 无默认设备时回退静音，退出后仍有 `Client Shutdown Thread` 提示，不据此声称已修复环境问题。

随后以默认依赖配置运行 `.\gradlew.bat build --offline --no-problems-report`，
日志 `_work/broom-hud-build.log` 为 `BUILD SUCCESSFUL in 15s`，Spotless / Checkstyle 均通过。
检查发布 JAR 已包含 `BroomTipsOverlay.class` 及独立警告图标，没有打入两个客户端 smoke 类；
`git diff --check` 通过。

## 188. P4：野餐篮物品图形 tooltip（UI-12）

2026-12-01，JDK 25.0.5.1。对照上游 `client/tooltip/ClientItemContainerTooltip`：按容器槽位顺序列出非空物品、绘制 20px 间距的物品图标和堆叠数量；空容器显示本地化灰色 `Empty`。
1.7.10 端先核对 Forge `GuiScreen` tooltip 调用、`Gui` / `FontRenderer`、`RenderItem#renderItemAndEffectIntoGUI` 与 `renderItemOverlayIntoGUI`，以及 GTNHLib 0.11.54 的 `RenderTooltipEvent` (`itemStack`、`gui`、坐标、字体和 `alternativeRenderer`)；不使用 1.20 tooltip component、`ItemStack.EMPTY` 或现代 GUI API。
本端以 `ClientProxy` 注册客户端事件监听器，在原版 tooltip 中保留野餐篮标题、已存格数和说明，并在中间绘制物品预览；空篮的 `tooltips.touhou_little_maid.item_container.empty` 已覆盖全部 18 个现有语言文件。预览只读 NBT，不改篮子堆叠数或内容。

```powershell
# 专项原生客户端：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-item-tooltip-smoke.gradle -PitemTooltipNativeJdk=true -PitemTooltipDir=_work/maid-item-tooltip-smoke/frame-acceptance runClient --offline --no-problems-report
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

最初的客户端夹具按客户端 tick 计数后立即截图，场景切换时可能读到前一帧：稀疏篮断言没有收到 tooltip 事件，截图与前一场景逐字节相同。夹具现按实际 `TooltipScreen.drawScreen` 帧数等待四帧后再截图，并断言当前场景、屏幕坐标和绘制帧一致。
最终专项日志 `_work/maid-item-tooltip-smoke/frame-acceptance/logs/fml-client-latest.log` 输出 `MAID_ITEM_TOOLTIP_PASS scenarios=5`；各场景均收到 4 次 tooltip 事件。`result.txt` 为 `PASS`，Gradle `runClient` 为 `BUILD SUCCESSFUL`。

五张 PNG 均存在、尺寸符合窗口，且已逐张抽查空篮、稀疏篮、满篮及普通物品画面。满篮在 320×240 窗口内显示九格物品与数量；堆叠带 NBT 的苹果显示 32 个数量覆盖；稀疏槽按顺序显示三个物品；空篮无物品图标并显示空态；普通钻石仍走原版 tooltip。夹具对五种情形检查内容 NBT / 篮子数量不变、tooltip 事件及替代渲染器调用，发布 JAR 不包含 smoke 类。

随后以默认生产依赖配置执行 `spotlessApply build --offline --no-problems-report`，Gradle `BUILD SUCCESSFUL in 27s`（34 项任务中 2 项执行、32 项为最新）。检查发布 JAR 包含 `ClientItemContainerTooltip.class`，不含 `MaidItemTooltipSmoke.class`；`git diff --check` 通过。

这是 `withAngelica=false` 的精简集成客户端验收，不代表完整 GTNH 整包、其他渲染器 / GUI 缩放或所有语言的人工验收；运行目录沿用该设备的 OpenAL 静音回退。

## 189. P4：已存女仆物品图形 tooltip（UI-12）

2026-12-01，JDK 25.0.5.1。对照上游 `AbstractStoreMaidItem#getTooltipImage` 和 `ClientMaidTooltip`：只在 `MaidInfo` 含有效模型 ID 时追加 70px 组件，优先显示自定义名，否则显示模型翻译，并按模型的 `render_item_scale` 绘制旋转预览。照片、已填充魂符以及继承 `AbstractStoreMaidItem` 的其他存储物品共用此行为；空魂符、无模型数据和未知模型维持原 tooltip。
核对 Forge 1.7.10 `GuiInventory.func_147046_a`、`RenderManager#renderEntityWithPosYaw`、`RenderHelper` 与 GTNHLib 0.11.54 `RenderTooltipEvent`。在替代 tooltip 回调里复用客户端预览 `EntityMaid`，用本地模型包及 GL11 状态栈绘制；不还原物品 NBT 到世界实体、不修改数据或堆叠数。上游 YSM 存储模型路径暂未移植；本地内置与 `tlm_custom_pack` 模型均使用现有模型渲染器。

```powershell
# 原生照片 / 魂符客户端：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-stored-maid-tooltip-smoke.gradle -PstoredMaidTooltipNativeJdk=true -PstoredMaidTooltipDir=_work/maid-stored-maid-tooltip-smoke/entity-acceptance runClient --offline --no-problems-report
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

最终专项目录 `_work/maid-stored-maid-tooltip-smoke/entity-acceptance/` 的 `result.txt` 为 `PASS`，日志输出 `MAID_STORED_MAID_TOOLTIP_PASS scenarios=6`。六个场景覆盖有自定义名的照片、已填充魂符、空照片、空魂符、无效模型 ID 照片和普通钻石；各截图检查事件 / 替代渲染器状态、模型图像像素、NBT 与物品数量守恒。已抽查照片、魂符两张模型图及空照片截图；标准/自定义模型预览可见，空照片仍显示原红色无数据提示。原生客户端运行任务成功；编译和完整构建结果在此节更新。

这是 `withAngelica=false` 的精简集成客户端验收，不代表完整 GTNH 整包、外部 YSM、其他 GUI 缩放或所有模型包 / 语言的人工验收；沿用该设备的 OpenAL 静音回退。

## 190. P4：女仆主界面扩展事件（UI-10）

2026-12-02，JDK 25.0.5.1。对照上游 `api/event/client/MaidContainerGuiEvent` 与 `AbstractMaidContainerGui`：`initGui` 在基础 / 附加控件创建后发布 `Init`，之后把命名按钮加入 1.7.10 `buttonList`；每帧先完成基础与子类渲染，再发布 `Render`，绘制普通按钮及子类 tooltip hook 后最后发布 `Tooltip`。三个阶段共用同一命名按钮映射，提供屏幕起点、鼠标坐标和 partial ticks。

核对 Forge 1.7.10 `GuiButton`、`GuiScreen.buttonList`、`GuiScreen.actionPerformed` 与 `MinecraftForge.EVENT_BUS`。`GuiButton` 没有现代 widget 的内置 press callback，因此 `Init.addButton(name, button, onPress)` 提供等价回调，按钮 ID 由 GUI 分配以避免与内置控件冲突。现代 `GuiGraphics` 在旧版即时绘制 API 中没有对应对象，渲染事件保留 GUI、坐标和时序供订阅者自行绘制。主界面与实体 ID 配置页的自有 tooltip 均在最后事件前绘制。

```powershell
# 原生主界面事件与按钮专项：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-gui-event-smoke.gradle -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/event-acceptance runClient --offline --no-problems-report
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

精简客户端目录 `_work/maid-gui-event-smoke/event-acceptance/` 的 `result.txt` 为 `PASS`，日志 `MAID_GUI_EVENTS_PASS init=1 render=4 tooltip=4 button=29`。真实创建并打开 `GuiMaid`，验证 `Init → Render → Tooltip` 顺序、三个事件共享的 live map、按钮进入 `buttonList`、ID 唯一及模拟鼠标点击后回调恰好执行一次；同时确认 `Tooltip` 在子类 tooltip hook 之后发布。JDK 25 完整构建和 `git diff --check` 通过。

这是 `withAngelica=false` 的精简集成客户端验收，不代表完整 GTNH 整包或任意第三方扩展的视觉设计；旧版渲染事件不提供 `GuiGraphics` 实例。

## 191. P4：女仆主界面侧栏（UI-10）

2026-12-02，JDK 25.0.5.1。恢复上游 `MaidSideTabs` / `MaidSideTabButton` 布局：26×24按钮从 GUI 左上角 (+251,+37) 起，第二项下移25px；21×50底板从 (+256,+37) 起，贴图 UV 为 (235,107)，图标在按钮内 (+6,+4) 并从 V=`107+index×25+4`（111 / 136）取16×16。入口无屏宽条件，延续上游由屏幕边界裁切的行为。

核对 Forge 1.7.10 `GuiButton` / `GuiContainer.drawTexturedModalRect` 与现有 `TextureButton`：旧版按钮可设为26×24并在 `drawButton` 绘制旧纹理，无需现代屏幕 API 或新资源。侧栏采用独立 `MaidSideTabButton` 绘制 16×16 图标、为禁用状态保留页签背景，并沿用现有 `ITooltipButton` 处理双行标题 / 说明。补齐上游已提供的侧栏译文；当前 `maid_gui_side.png` 与上游资源一致。

```powershell
# 常规窗口：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-gui-event-smoke.gradle -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/side-tabs-854 -PmaidGuiEventWidth=854 -PmaidGuiEventHeight=480 runClient --offline --no-problems-report
# 窄窗口保留部分图标：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-gui-event-smoke.gradle -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/side-tabs-280 -PmaidGuiEventWidth=280 -PmaidGuiEventHeight=480 runClient --offline --no-problems-report
# 仅露出按钮命中区的极窄窗口：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-gui-event-smoke.gradle -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/side-tabs-256 -PmaidGuiEventWidth=256 -PmaidGuiEventHeight=480 runClient --offline --no-problems-report
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

三个精简客户端的 `result.txt` 均为 `PASS`，日志分别为 `MAID_GUI_EVENTS_PASS init=2 render=8 tooltip=8 button=29 sideTabs=2`（854×480）、`init=2 render=9 tooltip=9 button=29 sideTabs=2`（280×480）和 `init=2 render=8 tooltip=8 button=29 sideTabs=2`（256×480）。专项验证按钮坐标、尺寸、始终可见、两行本地化提示、ID 唯一；对 854×480 和 280×480 截图，将底板及两个图标不透明纹理像素逐一与图集对照。256×480 时两图标完全在屏外，但两个按钮的窄屏可见命中边缘仍分别打开内置手册和 `ClothConfigScreen`。截图位于 `_work/maid-gui-event-smoke/side-tabs-{854,280,256}/screenshots/maid-gui-events.png`。

本专项运行时 Forge / Mojang 的在线版本查询及 NEI 缺省配置输出了网络 / 缺省文件日志，但客户端正常启动，三个断言集均通过；不代表完整 GTNH 整包或其它 GUI 缩放下的人工验收。

2026-12-02 补齐西班牙语、法语、印尼语、意大利语、日语、韩语、文言、俄语、越南语和繁体中文侧栏文案。逐项对照锁定上游 locale JSON：上游为侧栏提供文案的12种语言共44个键值均在本地 `.lang` 中一致；其它语言的上游未提供这些键。现有调用继续使用 Forge 1.7.10 `StatCollector.translateToLocal`，没有引入新运行时 API。资源比较输出 `PASS: 44 upstream-provided values match across 12 locales.`；构建资源目录也包含新增本地化。运行 `.\gradlew.bat spotlessApply build --offline --no-problems-report`（JDK 25.0.5.1），完整构建 `BUILD SUCCESSFUL in 3m 30s`。

## 192. P4：女仆界面键盘焦点导航（UI-10）

2026-12-02，JDK 25.0.5.1。对照上游女仆界面的可聚焦 `Button` 与 Forge 1.7.10 反编译源码：旧版 `GuiScreen.keyTyped` 默认只处理 Escape，`GuiButton` 没有焦点接口；`GuiContainer.mouseClicked` 会继续处理物品槽位，`GuiContainer.keyTyped` 会处理快捷栏键。主界面和配置页现以 Tab / Shift+Tab 轮转屏内可见且启用的按钮，显示键盘焦点框，并以 Enter / 小键盘 Enter / Space 激活。三个导航键在容器快捷键前处理；激活直接使用 `GuiButton.mousePressed` 和 Forge `ActionPerformedEvent.Pre/Post`，不走容器鼠标处理路径。焦点框在容器绘制后暂时禁用深度测试并恢复原状态，确保旧版容器的深度缓冲不会遮住轮廓。

攻击任务配置页的 `GuiTextField` 保留字符输入与 Enter 添加行为；输入框聚焦时按 Tab 会清除输入焦点并进入按钮循环。原生专项真实创建 `GuiMaid` 与攻击配置页，验证侧栏 Tab 聚焦、焦点框帧缓冲像素、文本框 Enter 不触发无关按钮、Tab 离开输入框，以及 Enter / Space 分别打开内置手册和全局配置。

```powershell
# 原生键盘焦点专项：
.\gradlew.bat -PwithAngelica=false -I scripts/maid-gui-event-smoke.gradle -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/keyboard-focus-delayed -PmaidGuiEventWidth=854 -PmaidGuiEventHeight=480 runClient --offline --no-problems-report
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

精简客户端 `result.txt` 为 `PASS`，日志输出 `MAID_GUI_EVENTS_PASS init=2 render=11 tooltip=11 button=29 sideTabs=2`。截图 `screenshots/maid-gui-keyboard-focus.png` 为 854×480；焦点框采样像素与其相邻背景有明显对比。专项同时验证扩展按钮原有点击回调、侧栏尺寸 / 本地化 tooltip 与配置界面跳转。专项运行时使用 OpenAL 静音回退；Forge / Mojang 在线查询在本环境因网络权限不可用，但不影响集成客户端断言。

2026-12-06 跟进：按交互要求，鼠标点击隐藏焦点框并保留逻辑焦点，Tab / Shift+Tab 导航重新显示。
初始化和攻击配置的焦点清除也重置显示状态。复查发现原轮廓四边形绕序与原版 `Gui.drawRect` 相反，
开启背面剔除时会消失；现改为原版方向。既有专项改为等待实际 GUI 绘制后再读取像素，
并用黄色的绿 / 蓝比例判断色相，修正旧 `blue < 50` 与实际颜色 `0xFFD44A` 不符的问题。

```powershell
.\gradlew.bat build
.\gradlew.bat --offline -I scripts/maid-gui-event-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PmaidGuiEventNativeJdk=true -PmaidGuiEventDir=_work/maid-gui-event-smoke/mouse-focus-accepted-20261206 -PmaidGuiEventWidth=854 -PmaidGuiEventHeight=480 build runClient
```

Temurin 25.0.5.1+2 的最终独立构建通过，日志 `_work/maid-gui-event-smoke/mouse-focus-build-20261206.log`
为 `BUILD SUCCESSFUL in 48s`，配置缓存成功保存。原生专项使用既有 Mesa 26 本地预加载配置，
键盘焦点像素、Enter 打开手册、攻击配置输入框的 Enter / Tab 交接已通过；截图
`_work/maid-gui-event-smoke/mouse-focus-accepted-20261206/screenshots/maid-gui-keyboard-focus.png`
已人工查看。此前绕序修正后的运行记录轮廓像素 `0xFFFFD44A`、相邻背景 `0xFF2A3342`。
最终专项随后在第二次 `checkSideTabs` 的 `task book tab icon texture is visible in the framebuffer`
断言失败（日志 `_work/maid-gui-event-smoke/mouse-focus-accepted-20261206.log`），未生成 `PASS`；
不将本轮记作完整 GUI 事件专项通过，也不声称已完成随后 Space 打开全局配置的检查。
鼠标隐藏与再次 Tab 恢复的状态转换已代码复查，未新增鼠标边框像素专项。

## 193. P4：名称输入的代理对安全编辑

2026-12-02，JDK 25.0.5.1。对照上游名称输入与 Forge 1.7.10 `GuiTextField` 反编译实现：旧字段对 `String` 截断、光标位移和删除按 UTF-16 单元处理，SDL 整段输入可能在插入 / 编辑 / 长度边界留下孤立代理项。新增客户端 `UnicodeTextField`，仅替换仆人铃备注、女仆名牌和模型切换器预设名；保留各自 32 / 32 / 64 的 UTF-16 长度上限。整段 `writeText`、光标和选区定位、左右移动、退格、删除及截断均维护完整码点；网络消息及切换器预设校验拒绝未配对代理项。模型 ID 和当时未纳入该专项的女仆椅搜索框继续使用原字段；椅子搜索框后续适配见第 196 节。

核对目标环境实际 lwjgl3ify 3.0.42 `InputEvents.injectTextEvent(TextEvent)`：注入会同步通知已注册监听器，随后 GUI 键盘回调消费文本缓冲；专项只在测试夹具中反射使用此公开测试入口，不给生产代码添加 lwjgl3ify API 依赖。完整编辑过程在铃铛 GUI 上驱动真实生产输入回调；名牌和切换器覆盖共用字段赋值、服务端校验及切换器 NBT 往返。操作系统 IME 的组合、候选选择及焦点切换不由该专项覆盖，单独列为人工验收。

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackMode=ui-input -PbackpackSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

首轮目录 `_work/backpack-extension-smoke/ui-input-client-1796156133986/` 的 smoke 暴露预期串写错（代理项过滤后应为 `XZMY`），修正测试断言后复跑。最终日志 `_work/backpack-extension-smoke/ui-input-client-1796156415002/logs/fml-client-latest.log` 输出 `MAID_UI_UNICODE_EDIT_PASS arrows=2 delete=1 backspace=1 selection=1 malformed=discard limits=32/64 nbt=1`、`MAID_UI_INPUT_DRAFT_PASS` 和 `MAID_UI_INPUT_COMPLETE_PASS languages=2 cancelCases=4 screenshots=4`；`result.txt` 为 `PASS`。最终 `spotlessApply build runClient` 的完整 Gradle 构建成功（39 项任务，2m 20s）。检查本轮发布 JAR 包含 `UnicodeTextField` 与 `Utf16Text`、不含 smoke 测试类，基础 `UnicodeTextField.class` 为 Java 8 major version 52。

专项使用 `withAngelica=false` 的精简集成客户端；四张截图均为目标界面。它覆盖公开 SDL 完整文本事件与生产键盘回调，不代表硬件输入、操作系统 IME、所有第三方输入法、任意 GUI 缩放或完整 GTNH 整包验收。

## 194. P3：女仆钓鱼开阔水域判定

2026-12-02，JDK 25.0.5.1。对照上游 `MaidFishingHook#calculateOpenWater` 与目标环境 Forge / Minecraft 1.7.10 反编译 API：确认 `World#blockExists/getBlock/getBlockMetadata`、`Block#getCollisionBoundingBoxFromPool` 及 `Blocks.water/flowing_water/waterlily` 可用。判定扫描钩点周围 5×5、y −1 至 +2 的四层区域，层内方块必须一致；水层先于任何空气 / 睡莲层。空气 / 睡莲视为水面上方；只有原版静止水或 metadata 0 的流动水且碰撞盒为空才视为源水。等待阶段每 tick 重置结果，靠近 / 咬钩阶段遇到无效池域后保持失败。离水计数在本 tick 判定后更新，与上游先检查 `< 10`、再增加计数的顺序一致；默认钓鱼类型允许 10 个连续干燥 tick，第 11 tick 清理鱼钩，自定义 `IFishingType` 默认不启用宽限。`IFluidBlock` 未提供通用源块判定 API，因此不把模组液体纳入池域。

精简集成客户端覆盖有效双层源水与空气、侧面遮挡、水平混合层、池底空气、非源流动水、metadata 0 流动水、完整睡莲层、睡莲层混入固体、阶段状态粘性 / 重置，以及自定义钓鱼类型的原有生命周期。测试确认默认鱼钩离水 10 tick 仍有效、连续第 11 tick 清理，并验证重新接触水后的宽限计数回退。开阔水域标志不改变现有 `PowerPointLoot` 战利品结算。

```powershell
# 精简集成客户端专项（测试夹具与发布 JAR 位于 _work/fishing-open-water-smoke）：
$javaExe = (Get-Command java.exe).Source
& $javaExe '@_work/fishing-open-water-smoke/launch-native.args' *> '_work/fishing-open-water-smoke/run-native-8.log'
# 格式化并执行完整生产构建：
.\gradlew.bat spotlessApply build --offline --no-problems-report
```

客户端日志 `_work/fishing-open-water-smoke/run-native-8.log` 含 `TLM_MAID_OPEN_WATER_GEOMETRY_PASS source=vanilla-water lily=1 sticky=1 reset=1 custom=preserved`、`TLM_MAID_OPEN_WATER_DRY_GRACE_PASS reentry=1 survive=10 expire=11` 和 `TLM_MAID_OPEN_WATER_PASS`。完整构建 `BUILD SUCCESSFUL in 1m 53s`（34 项任务，12 项执行）。专项使用 `withAngelica=false` 的精简客户端，音频回退到静音模式；在线认证 / Forge 版本查询因环境网络限制失败，但不影响集成断言。这不代表完整 GTNH 整包或所有第三方流体的验收。

## 195. P3：水下脱险搜索范围与遍历完整性

2026-12-02，JDK 25.0.5.1。对照上游 `MaidBreathAirTask` / `MaidPathFindingBFS`：`AIR_SEARCH_RANGE=16` 同时作为水平半径和垂直搜索范围，实际域为 `dx²+dz²≤256`、`|dy|≤16`；队列遍历至空气目标或范围内的可达节点耗尽，没有 24 步或 1024 次出队限制。核对目标编译产物的 Forge 1.7.10 API 签名：`World#blockExists`、`checkChunksExist`、`func_147461_a`、`isMaterialInBB`、`getActualHeight` 及 `PathPoint#distanceToSquared` 均存在。本端空气搜索继续用六轴邻接和实体碰撞盒扫描，并只读取已加载区块；上游 `MaidUnderWaterNodeEvaluator` 的邻接规则及找不到空气后的海平面回退仍是独立差异。普通水下目标导航保留自己的三维球形半径与访问上限。

专用服专项先直接运行生产 `MaidSwimPathFinder.findAir()`：一格宽蛇形水道要求路径超过 24 步；横向 12、垂直 12 的空气出口验证上游圆柱边界（平方距离 288）；密闭 11 层水池中的唯一出口为 21 步、位移平方距离 221，且其前方可达搜索层至少包含 4,926 个节点，验证目标能越过原有 1024 次出队截断。随后再运行真实低氧女仆水池脱险，检查绕隔墙、从偏移出口到空气、恢复氧气且不掉血。

```powershell
# 完整生产构建、专项编译及真实服务端脱险（首个种子）：
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
# 其余位置 / 随机状态种子：
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=1 runServer --offline --no-problems-report
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=2 runServer --offline --no-problems-report
```

本机 JDK 25 默认的专项 `--release 8` 编译在解析 `ct.sym` 时失败；`swimSmokeNativeJdk=true` 仅将 smoke source set 改为 `source/target=1.8` 并保留 Java 8 字节码，不改变正式源码的编译设置。三次运行目录 `_work/maid-swim-smoke/seed-0-1796165027963/`、`seed-1-1796165173221/`、`seed-2-1796165262181/` 的 `result.txt` 均为 `PASS`；各自 `logs/fml-server-latest.log` 都含上述搜索标记。真实脱险分别为 seed 0：75 tick、最低空气值 6、生命值 20；seed 1：90 tick、最低空气值 -9、生命值 20；seed 2：85 tick、最低空气值 -4、生命值 20。完整 `spotlessApply build runServer`（seed 0）为 `BUILD SUCCESSFUL in 1m 43s`；seed 2 的独立 `runServer` 为 `BUILD SUCCESSFUL in 1m 11s`。此专项验证本端已加载 1.7.10 区块内的路径范围，不代表完整 `MaidUnderWaterNodeEvaluator` 等价、区块未加载行为或完整 GTNH 整包验收。

## 196. P5：女仆椅模型搜索的完整 Unicode 编辑

2026-12-02，JDK 25.0.5.1。对照上游 `AbstractModelGui` 使用的 `EditBox`：搜索长度上限 48，文本变化会立即刷新跨包结果。目标 Forge 1.7.10 `GuiTextField` 的实际反编译签名提供本端所用的 `setText`、`setMaxStringLength`、`getMaxStringLength`、`textboxKeyTyped` 和 `drawTextBox`；已有 `UnicodeTextField` 继承该 API，按完整码点处理写入、光标、退格及删除。将 `GuiChair.search` 切换为该字段，保持筛选逻辑及 48 个 UTF-16 单元上限不变。

模型 UI 客户端专项为临时椅子目录加入一个 emoji 显示名，并通过 lwjgl3ify 完整文本事件驱动真实 `GuiChair.keyTyped`：验证字段类型、搜索文本不拆代理对、emoji 筛选精确命中、退格恢复结果及既有 ASCII 正负搜索。

```powershell
.\gradlew.bat -PwithAngelica=false -I scripts/maid-model-ui-smoke.gradle -PmodelUiNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

2026-12-02 执行目录 `_work/model-ui-smoke/run-1796166368958/` 的 `result.txt` 为 `PASS`；`logs/fml-client-latest.log` 含 `MAID_MODEL_UI_CHAIR_UNICODE_SEARCH_PASS input=1 filter=1 backspace=1 maxUnits=48`、`MAID_MODEL_UI_BROWSER_CONTROLS_PASS type=chair maxRow=3 packs=11` 及 `MAID_MODEL_UI_COMPLETE_PASS checks=3221 screenshots=9 java=25.0.5.1`。完整 `spotlessApply build runClient` 为 `BUILD SUCCESSFUL in 4m 37s`（40 项任务，20 项执行）。客户端在无 OpenAL 设备时回退静音，在线 profile 查询受网络限制失败，但专项通过。此测试覆盖当前 lwjgl3ify 完整 SDL 文本事件和真实椅子搜索过滤，不代表操作系统 IME、任意输入法或完整 GTNH 整包验收。

## 197. P3：默认攻击忽略目标（`mekanism:robit`）

2026-12-02，JDK 25.0.5.1。上游 `MaidConfig` 默认将 `mekanism:robit` 加入近战忽略列表；本端已有 `AttackListData.canAttack` 调用通用忽略判断，但配置默认值之前为空。Forge 1.7.10 `EntityRegistry.doModEntityRegistration` 以 `%s.%s` 生成 legacy 实体 ID（如 `tlm_melee_smoke.melee_target`），而上游配置使用 `namespace:path`。`GeneralConfig` 现在提供同一默认项，并在攻击 / 弹幕忽略 ID 比较时 trim、将 `:` 转为 `.`、按 `Locale.ROOT` 转小写；`readList` 仍让显式用户列表替换默认值。

近战专项的干净服务端配置检查默认包含 `mekanism:robit`，随后运行原第 650 tick AI 攻击场景。独立配置夹具写入 `tlm_melee_smoke:melee_target`，断言该条目被读取、替换默认值，并由生产 `canAttackTarget` 拒绝实际 legacy ID `tlm_melee_smoke.melee_target`。该精简实例未安装 Mekanism，因此没有执行真实 Robit 实体集成。

```powershell
# 显式 namespaced 配置到 legacy EntityList ID 的匹配专项：
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSmokeNativeJdk=true -PmeleeIgnoreFixture=true runServer --offline --no-problems-report
# 默认列表 + 第 650 tick AI 场景、格式化和完整生产构建：
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

显式配置场景日志含 `MAID_MELEE_IGNORE_PASS configured=tlm_melee_smoke:melee_target actual=tlm_melee_smoke.melee_target normalized=1`，`result.txt` 为 `PASS`。默认配置运行含 `MAID_MELEE_AI_650_PASS hits=45` 和 `MAID_MELEE_COMPLETE_PASS java=25.0.5.1 seed=0`；完整 Gradle 构建 `BUILD SUCCESSFUL in 1m 50s`，包括 `spotlessApply`、生产 `build` 与服务端专项。JDK 25 默认 `--release 8` 编译该 smoke source set 会报 `致命错误: 无法关闭编译器资源`；`meleeSmokeNativeJdk=true` 仅对专项改用 `source/target=1.8`，生成 Java 8 字节码，不改变生产编译配置。

该验证证明默认配置回归和 1.7.10 冒号 / 点号 ID 对齐，不证明 Mekanism 版本中 Robit 的实际注册名；完整 GTNH 整包仍需另行验收。

## 198. P3：普通水下目标路径超过 24 步

2026-12-02，JDK 25.0.5.1。上游 `MaidUnderWaterPathNavigation` 通过原版 `PathFinder` 的访问预算搜索目标，没有固定 24 路径步长截断；本端自定义 `MaidSwimPathFinder.findPath` 之前在 `search` 中拒绝继续扩展第 24 步节点，尽管搜索半径为 16 的 3D 球。核对 Forge 1.7.10 实际反编译 `PathNavigate#getPathToXYZ`、`PathEntity`、`PathPoint` 和 `Entity#handleWaterMovement/isInWater`；专项通过女仆真实 `MaidNavigate#getPathToXYZ` 进入自定义水下导航路径，并在未入世界的探针上显式刷新 `inWater` 状态。

实现移除 `MAX_STEPS` 及对应队列剪枝，保留现有半径、碰撞箱 / 扫掠碰撞检测、已加载区块检查和 1024 次最大出队预算。专用服在封闭双格水道构造仅有蛇形路径的目标：起点到目标仍在 16 格球形范围内，真实导航返回 46 步路线并抵达指定终点。之前的 24 步限制无法走完该通道。该项不移植上游 `MaidUnderWaterNodeEvaluator` 的全部邻接规则，也没有取消 1024 次访问上限。

```powershell
# 格式化、JDK 25 完整构建及水下目标 / 脱险服务端专项：
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

目录 `_work/maid-swim-smoke/seed-0-1796170823852/` 的 `result.txt` 为 `PASS`；日志含 `MAID_SWIM_TARGET_PATH_PASS steps=46 range=16`、既有空气搜索范围标记和 `MAID_SWIM_PASS seed=0 ticks=75 minAir=6 health=20.0`。`spotlessApply build runServer` 成功（37 项任务，6 项执行，1m 18s），包含生产编译、测试类 Checkstyle、完整构建及真实服务端专项。测试覆盖当前已加载区域和单个受限水道，不代表上游寻路器完全等价、复杂动态障碍下任意路径性能或完整 GTNH 整包验收。

## 199. P3：待机雪球战斗随机停止

2026-12-02，JDK 25.0.5.1。对照上游 `MaidSnowballTargetTask#canStillUse` 与 `chanceStop`：每次继续判断先调用女仆 RNG，`nextFloat() <= 1/32F` 时停止并由 `stop` 清除 `ATTACK_TARGET`。目标 Forge 1.7.10 反编译源码确认 `Entity#getRNG` 可用；活动任务每 tick 检查 `continueExecuting`，主启动检查每三 tick 一次。主启动检查中若目标停止，同轮会再次调用 `shouldExecute`；本端将刚释放的目标排除到当前实体 tick 结束，防止同轮立即重选。无论在哪个分支停止，仍有效的目标都可在后续主启动检查中重选，间隔最多三 tick。

受控专用服夹具铺设冰原雪层并生成同主女仆，直接将生产雪球目标加入真实 `EntityAITasks`，每次调度均推进真实实体 tick 计数。它用确定性种子覆盖 `nextFloat() > 1/32` 的继续分支，随后覆盖 `<= 1/32` 的停止分支，检查真实调度重置清除拾雪姿势、同轮不重选和后续主启动检查恢复。夹具只存在于 smoke source set，不进入发布 JAR。

```powershell
.\gradlew.bat -I scripts/maid-snowball-smoke.gradle -PsnowballSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

逐 tick 推进后的运行目录 `_work/maid-snowball-smoke/run-1796173152339/` 的 `result.txt` 为 `PASS`，服务端日志含 `MAID_SNOWBALL_STOP_PASS chance=1/32 schedulerReset=1 reacquire=nextScheduledCheck`。完整 `spotlessApply build runServer` 成功（37 项任务，6 项执行，1m 8s），包含生产编译、专项 Checkstyle、完整生产构建和专用服测试。`snowballSmokeNativeJdk=true` 让本机 JDK 25 的 smoke source set 使用 `source/target=1.8`，保持 Java 8 字节码而不修改生产编译设置。检查本次 dirty 发布 JAR 不含 `MaidSnowballFightSmoke`。该项验证目标有效且可见时的随机停止，不代表完整 GTNH 整包或双客户端验收。

## 200. P3：女仆经验管理命令

2026-12-02，JDK 25.0.5.1。对照上游 `command/subcommand/MaidCommand.java` 的 `/tlm maid <entity> xp <int>`。
Forge 1.7.10 使用已核实的 `ICommandSender#getEntityWorld()` 与 `World#getEntityByID(int)`；
管理员在当前维度以实体 ID 指定目标。命令沿用 `/tlm` 的等级 2 权限，分别处理不存在的实体和非女仆，
并用 `setExperience` 写值、读取最终经验反馈。1.7.10 适配未移植上游实体选择器；负数仍由女仆 setter 钳制为零。

专用服务端专项覆盖无权限调用不改值、女仆成功设置、非女仆目标、缺失实体 ID、负数钳制及成功本地化键。
夹具位于 smoke source set，不进入发布 JAR。执行命令：

```powershell
.\gradlew.bat -I scripts/maid-command-smoke.gradle -PmaidCommandSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

精简服务端 `_work/maid-command-smoke/run-1796175281246/` 的 `result.txt` 为 `PASS`；日志标记为
`MAID_COMMAND_XP_PASS permission=1 maid=1 wrongType=1 missing=1 negativeClamp=1`。`spotlessApply build runServer`
成功（37 项任务，1 项执行、36 项最新，1m 4s）。专项不覆盖上游实体选择器的选择语义或完整 GTNH 整包验收。

## 201. P3：女仆拾取经验修补

2026-12-02，JDK 25.0.5.1。对照上游 `EntityMaid` 的经验球和 P 点路径：各自从女仆可用物品中随机选一件带经验修补且受损的物品，按 `xpValue * 2` 修复耐久，再把剩余经验存入女仆。核对 GTNH 2.9.0 实际 Et Futurum 2.6.65-GTNH JAR 中的 `ModEnchantments#mending`，以及 Forge 1.7.10 `EnchantmentHelper#getEnchantmentLevel`、`ItemStack#getItemDamage/setItemDamage`。本端通过反射可选读取 Et Futurum 附魔，不新增硬依赖，也不使用 1.20 的 `ItemStack#getXpRepairRatio`。

经验球搜索全部 30 个 BaublesExpanded 槽，与上游 combined inventory wrapper 一致，也覆盖尚未丢弃的已锁定槽物品；P 点还搜索当前可用背包槽。1.7.10 没有数据包 item tag，所以上游 `maid_mending_blocklist_item` 通过 `maidMendingBlocklist` 物品注册名配置表达，默认仍含 `touhou_little_maid:ultramarine_orb_elixir`，模组包可追加自定义物品。专项验证默认项及自定义铁剑项同时对经验球和 P 点生效，且取消拾取事件时不先修复物品。`MaidMendingSmoke` 只加入专项 source set，不进入发布 JAR。

```powershell
# 加载 GTNH 2.9.0 的实际 Et Futurum JAR：
$etFuturumJar = '_work/full-pack-smoke/server-2.9.0/mods/etfuturum-2.6.65-GTNH.jar'
.\gradlew.bat -I scripts/maid-mending-smoke.gradle -PmaidMendingSmokeNativeJdk=true "-PmaidMendingEtfJar=$etFuturumJar" spotlessApply build runServer --offline --no-problems-report
# 基线：不传 Et Futurum JAR 参数，再运行相同专项。
.\gradlew.bat -I scripts/maid-mending-smoke.gradle -PmaidMendingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Et Futurum 运行目录 `_work/maid-mending-smoke/run-1796178764246/` 与无 Et Futurum 基线 `_work/maid-mending-smoke/run-1796178891651/` 的 `result.txt` 均为 `PASS`；日志分别含 `MAID_MENDING_PASS etf=true` 与 `etf=false`，并覆盖经验球、P 点、普通和锁定饰品、背包搜索范围、默认 / 自定义黑名单（两种拾取来源）、事件取消及无兼容模组回退。两种运行均包含完整 `spotlessApply build runServer`，成功结果分别为 1m 43s、1m 8s。发布 JAR 仅含生产兼容类 `EtFuturumMendingCompat`，不含 `MaidMendingSmoke`。该专项验证可选 Et Futurum 2.6.65 的实际兼容路径及无该模组时的回退，不代表完整 GTNH 整包验收。

## 202. P3：水下脱险海平面回退

2026-12-02，JDK 25.0.5.1。上游 `MaidBreathAirTask` 在半径 16、垂直 ±16 搜索没有可达空气时，改试女仆当前位置的海平面上方，再按中心优先扫描同高度 5×5 候选。核对 Forge 1.7.10 实际反编译 API：`WorldProvider#getAverageGroundLevel()` 和 `World#getActualHeight()` 可用，但没有 `World#getSeaLevel()`；本端用维度平均地面高度 +1 近似上游海平面，需注意自定义维度的海面可能不同。

`MaidSwimPathFinder.findAir()` 仅在原有空气搜索失败后启用回退；使用现有碰撞盒、眼部空气、水 / 固体支撑及已加载区块检查，为中心或 5×5 候选生成 A* 路线。路线横向仍限半径 16，垂直搜索限起点至目标高度外扩 16 格；中心候选最多展开 32,768 个节点，中心及平面候选的总预算不超过 65,536 次。专项在平坦世界以 provider 高度构造 25 格深的封闭水道，验证普通范围搜索无法到达时中心目标路线长度为 25；再封闭中心目标，验证其余 5×5 区域能选出偏移空气柱。原有 46 步目标寻路和真实低氧水池脱险一并回归。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

目录 `_work/maid-swim-smoke/seed-0-1796182542077/` 的 `result.txt` 为 `PASS`；日志含 `MAID_SWIM_SEA_LEVEL_FALLBACK_PASS centerSteps=25 square=5x5 y=5`、扩展后的 `MAID_SWIM_UPSTREAM_SEARCH_PASS`、`MAID_SWIM_TARGET_PATH_PASS steps=46` 和 `MAID_SWIM_PASS seed=0 ticks=75 minAir=6 health=20.0`。完整 `spotlessApply build runServer` 成功（37 项任务，14 项执行，2m 52s）；发布 JAR 不含 `MaidSwimSmoke`。该切片不移植上游水下节点评估器的完整邻接规则，也不证明自定义维度高度等同真实海平面或完整 GTNH 整包行为。

## 203. P3：女仆死亡墓碑高度边界

2026-12-02，JDK 25.0.5.1。对照上游 `EntityMaid#dropEquipment`：墓碑 Y 坐标限制在 `minBuildHeight + 5` 至 `maxBuildHeight`。Forge 1.7.10 没有负构建高度，实际编译目标的 `World#getActualHeight()` 可用；本端据此将 Y 限制在 5 至世界实际高度，避免低于世界边界的墓碑下一 tick 销毁并从索引移除，造成库存无法取回。

Brain 专项对已驯服女仆分别设置虚空位置和超过世界顶端的位置，触发真实死亡库存移交，验证墓碑生成于边界坐标、钻石 / 背包 / 胶片都保全、没有重复散落物，且更新后仍存活。夹具只存在于 smoke source set，不进入生产 JAR。

```powershell
.\gradlew.bat -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=0 spotlessApply build runServer --offline --no-problems-report
```

精简服务端 `_work/maid-brain-smoke/seed-0-1796187758708/` 的 `result.txt` 为 `PASS`；日志含 `MAID_TOMBSTONE_HEIGHT_PASS cases=2 lower=5 upper=256`、`MAID_DEATH_INVENTORY_PASS cases=4` 和 `MAID_BRAIN_SERIAL_PASS`。`spotlessApply build runServer` 成功（37 项任务，1 项执行、36 项最新，2m 12s）。JDK 25 默认 `--release 8` 编译该 source set 会报“无法关闭编译器资源”，开关仅对专项改用 `source/target=1.8`，保持 Java 8 字节码且不改变生产编译设置。发布 JAR 不含 `MaidBrainSmoke`。此项验证新死亡位置的夹紧，不迁移既有范围外墓碑，也不代表完整 GTNH 整包验收。

## 204. P3：替身地藏女仆交互

2026-12-02，JDK 25.0.5.1。对照上游 `ItemSubstituteJizo#onEntityInteract`：主人持物品右键尚未无敌的女仆时，
设置无敌状态、消耗一件并取消交互。此前本端只实现 `Item#itemInteractionForEntity`，但 Forge 1.7.10
`EntityPlayer#interactWith` 会先调用 `Entity#interactFirst`；女仆的 `interact` 先发布可取消的
`InteractMaidEvent` 并默认打开 GUI，只有 `interactFirst` 返回 false 才会到物品回调，因此主人无法用该道具。
本端现由已注册的 `UseSubstituteJizoEvent` 监听器在 GUI 前执行行为。核对本项目实际反编译源还确认
`EntityTameable#func_152114_e` 通过 `World#func_152378_a(UUID)` 解析玩家对象，因此专项将合成的
非 FakePlayer `EntityPlayerMP` 注册入世界，确保测试覆盖真实主人检查。

```powershell
.\gradlew.bat -I scripts/maid-substitute-jizo-smoke.gradle -PjizoSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

精简专用服 `_work/maid-substitute-jizo-smoke/run-1796191902408/` 的 `result.txt` 为 `PASS`，日志含
`MAID_SUBSTITUTE_JIZO_PASS survival=consumed creative=retained protected=no-repeat stranger=unchanged gui=cancelled`。
真实 `EntityPlayerMP#interactWith` 验证生存成功消耗、创造模式由原版外层恢复物品数量、已无敌时不消耗且照常打开 GUI、
非主人不触发保护或消耗。此前夹具未将玩家注册到世界，专项明确失败；修正夹具后同一完整命令通过，
`spotlessApply build runServer` 成功（37 项任务，6 项执行，1m 26s）。发布 JAR 不含 `MaidSubstituteJizoSmoke`。
专项证明本端真实事件路由和 1.7.10 创造模式回滚行为，不替代完整 GTNH 整包验收。

## 205. P3：水下寻路的上岸目标偏置

2026-12-02，JDK 25.0.5.1。上游 `MaidSelectivePathFinding` 在目标无流体时切换到
`MaidUnderWaterBoardingPathFinder`，其启发值为节点到目标的欧氏距离，并在节点低于目标时按每格
增加 100。此前本端 `MaidSwimPathFinder.findPath` 对所有目标统一使用 Manhattan 距离，干燥目标也可能
先探索更低的水域分支。本端现在仅对目标方块非液体的路径使用同一上浮偏置；水中目标和 `findAir()`
搜索维持原排序。经核对 Forge 1.7.10 反编译 API，`Material#isLiquid`、`PathPoint#distanceTo`、
`World#blockExists/getBlock` 均可用。

服务端 smoke 通过真实 `MaidNavigate#getPathToXYZ` 请求干燥和水中目标。隔墙夹具给出较短的低门路线和
较长的高门上浮路线，并用顶板限制偏置搜索的空气扩展：干燥目标到达指定端点且最低路径 Y 为 81，
水中目标保留低路线且最低 Y 为 77。夹具只进入专项 source set，不进入发布 JAR。执行完整验证：

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

专项日志包含 `MAID_SWIM_BOARDING_BIAS_PASS landMinY=81 waterMinY=77`，并回归 46 步目标路径、
海平面回退、上浮搜索及真实低氧脱险；`spotlessApply build runServer` 全部通过。该测试覆盖本端
单目标选择差异，不代表已移植上游水下节点评估器的邻接规则或完整 GTNH 整包行为。

## 206. P3：水下寻路起点 Y 对齐

2026-12-02，JDK 25.0.5.1。上游 `MaidUnderWaterNodeEvaluator#getStart` 使用
`floor(boundingBox.minY + 0.5)` 生成起始节点；本端此前直接向下取整。Forge 1.7.10 反编译源码及现有编译目标
确认 `AxisAlignedBB#minY`、`MathHelper#floor_double` 可用。本端仅在普通 `findPath` 中按上游方式调整搜索网格起点，
保留 `findAir()` 的脱险 BFS 坐标及限制。

专用服将未入世界的女仆放在 y=80.5 的水柱内，经真实导航接口请求其上方 y=97 的干燥目标。旧起点 y=80 会使
目标超出 16 格球形搜索范围；上游取整得到节点 y=81 后，目标回到 16 格边界内。专项断言导航返回 `SwimPath` 并抵达
目标，同时保留水中 / 干燥分支偏置、46 步水道、海平面回退及真实低氧脱险回归。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-swim-smoke/seed-0-1796200130707/` 的 `result.txt` 为 `PASS`；日志包含
`MAID_SWIM_BOARDING_START_PASS startY=80.5 nodeY=81 goalY=97 range=16`、上岸偏置、46 步水道和真实低氧脱险通过标记。
完整 `spotlessApply build runServer` 成功（37 项任务，19 项执行，3m 30s），最新发布 JAR 不含 `MaidSwimSmoke`。
该专项验证水下网格起点的 Y 取整边界，不改变游泳碰撞箱、X/Z 起点策略或六轴邻接规则。

## 207. P3：水下寻路起点 X/Z 对齐

2026-12-02，JDK 25.0.5.1。上游 `MaidUnderWaterNodeEvaluator#getStart` 以碰撞箱 `minX/minZ` 向下取整，
本端之前仍按实体中心 `posX/posZ` 取整。Forge 1.7.10 实际反编译源
`build/rfg/minecraft-src/java/net/minecraft/util/AxisAlignedBB.java` 确认 `minX/minZ` 是公开 `double` 字段；
本端 `EntityMaid` 宽 0.6，在整数坐标处其包围箱跨入前一 X/Z 方块。

专用服在 `(44,80,62)` 水域放置整数坐标探针，请求到实体中心格 `(44,80,62)`。上游起点取整为
`(43,80,61)`；在第 209 节补齐水平对角邻接后，该中心目标现在由独立对角专项以一步
`SwimPath` 验证，起点 X/Z 适配的现行回归则请求两格外的同层目标并保留两步路线。
此前起点与目标格相同，搜索因起点不作为终点而无法产生该路径。
测试同时回归 y=80.5 到 y=97 的垂直边界场景及前述上岸偏置、长路径、海平面回退和低氧脱险。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

该切片只更改普通水下目标搜索的水平起点格，不改变实体碰撞箱、脱险 BFS 起点或六轴邻接。

## 208. P3：水下目标节点 Y 坐标对齐

2026-12-02，JDK 25.0.5.1。上游 `AmphibiousNodeEvaluator#getTarget` 通过
`getTargetNodeAt(x, y + 0.5, z)` 将目标 Y 按半格边界向上取整；本端 `MaidNavigate.findSwimPath`
此前直接对导航请求的 Y 使用 `MathHelper.floor_double(y)`。Forge 1.7.10 反编译源确认该方法可用，
本切片只调整真实水下目标路径的目标节点，不改变陆地路径补全或脱险搜索。

专用服在已加载水域放置探针，调用真实 `MaidNavigate#getPathToXYZ(52.5, 80.5, 62.5)`。
日志包含 `MAID_SWIM_BOARDING_TARGET_Y_PASS requestY=80.5 targetY=81`，证明分数边界目标最终节点为
Y=81；同时回归上岸偏置、起点 Y/X/Z、46 步水道、海平面回退和低氧逃生。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 runServer --offline --no-problems-report
```

该专项验证目标坐标映射，不改变游泳碰撞箱、六轴邻接或上浮代价差异。

## 209. P3：普通水下目标水平对角邻接

2026-12-02，JDK 25.0.5.1。对照上游 `AmphibiousNodeEvaluator` 的水平八邻居，
核对 Forge 1.7.10 实际 API：`ForgeDirection` 只有六个轴向枚举，`PathPoint` 提供坐标和
`distanceTo` / `distanceToSquared`，没有现代 `Direction` 或 `costMalus` 字段。本端为普通目标
路径加入四个水平对角方向，使用自定义坐标步；脱险空气搜索和海平面回退继续六轴，避免改变
已验证的空气范围与回退路线。上浮节点的 `costMalus++` 仍因 1.7.10 `PathPoint` 缺少代价字段而
独立暂缓。

复用起点包围盒偏置夹具：独立对角探针的网格起点为 `(43,80,61)`，目标中心格为 `(44,80,62)`。
加入对角邻接后，真实 `MaidNavigate#getPathToXYZ` 返回长度 1 的 `SwimPath`；日志标记
`MAID_SWIM_DIAGONAL_TARGET_PASS start=43,80,61 goal=44,80,62 steps=1`。同一专项还保留
起点 X/Z、起点 Y、目标 Y、上岸偏置、46 步水道、海平面回退和真实低氧脱险回归。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-swim-smoke/seed-0-1796216050949/` 的 `result.txt` 为 `PASS`；日志同时含
`MAID_SWIM_BOARDING_START_XZ_PASS start=43,80,61 goal=45,80,61 steps=2`、
`MAID_SWIM_DIAGONAL_TARGET_PASS start=43,80,61 goal=44,80,62 steps=1`、
`MAID_SWIM_TARGET_PATH_PASS steps=46`、`MAID_SWIM_SEA_LEVEL_FALLBACK_PASS` 及
`MAID_SWIM_PASS seed=0 ticks=75 minAir=6 health=20.0`。完整 `spotlessApply build runServer`
成功（37 项任务，6 项执行，1m 14s），发布 JAR 不含 `MaidSwimSmoke`。该专项证明普通目标
路径的对角邻接，不代表上浮 `costMalus`、游泳碰撞箱或完整 GTNH 整包验收。

## 210. P3：主人手持物交互先于女仆 GUI

2026-12-02，JDK 25.0.5.1。上游 `EntityMaid#mobInteract` 先发布 `InteractMaidEvent`，再调用
`ItemStack#interactLivingEntity`，最后才打开女仆 GUI。核对 Forge 1.7.10 实际源码：
`EntityPlayer#interactWith` 先调用 `Entity#interactFirst`；`EntityLiving#interactFirst` 在女仆的
`interact` 返回 false 后才经 `super` 进入原版物品回调。女仆主人交互此前直接开 GUI，导致普通物品回调
被挡住。现于事件和背包交互之后显式调用 `ItemStack#interactWithEntity`；回调成功时消费交互，失败时
继续既有 GUI / 潜行流程。创造模式使用当前手持物的副本，匹配原版 `EntityPlayer#interactWith` 的
物品栈数量回滚行为。

专用服用真实 `EntityPlayerMP#interactWith` 验证：通用物品成功回调只执行一次并阻止 GUI，失败回调只执行
一次并继续打开 GUI；创造模式回调收到独立副本且原栈数量不变。真实河童罗盘交互验证非潜行写入工作 / 待机 /
休息坐标及维度，潜行清除配置，空罗盘显示无数据且不打开 GUI。该测试通过服务端登记的合成玩家和女仆执行，
夹具只存在于 smoke source set，不进入发布 JAR。

```powershell
.\gradlew.bat -I scripts/maid-item-interaction-smoke.gradle -PitemInteractionSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-item-interaction-smoke/run-1796225883908/` 的 `result.txt` 为 `PASS`，日志含
`MAID_ITEM_INTERACTION_PASS callback=before-gui compass=write/clear/no-data creative=copy fallback=gui`。
`spotlessApply build runServer` 成功（37 项任务，19 项执行，4m 5s）；发布 JAR 不含
`MaidItemInteractionSmoke`。此项验证主人交互回调顺序和 Forge 1.7.10 物品栈语义，不代表完整 GTNH 整包验收。

## 211. P3：钓鱼水点扫描顺序

2026-12-03，JDK 25.0.5.1。上游 `MaidRideFindWaterTask(6, 3)` 从 `getBrainSearchPos()` 开始，
垂直偏移按 `0,+1,-1,+2,-2,+3,-3` 遍历；每层扫描水平半径 0 到 5 的方形环，并返回首个通过
`IFishingType` 检查的水点。本端原先扫描 `[-6,+6]` 方框、选欧氏距离最近点；现改为对应偏移与环序、
首个合格点返回。Forge 1.7.10 的 `MathHelper#floor_double`、`World#blockExists`、
`EntityCreature#isWithinHomeDistance` 和 `World#rayTraceBlocks` 均在目标编译源中可用；
`IFishingType#suitableFishingHook` 使用 1.7.10 方块坐标签名。

专用服务端预置真实船只、主手鱼竿及两处水面，直接驱动骑乘中的 `EntityAIMaidFishing` 并检查新生成的
`MaidFishingHook`。水平场景中 A `(51,79,53)` 比 B `(53,79,50)` 更远，但按第 3 环顺序先遇到 A；
跨层场景中较近的上层水 `(90,80,50)` 晚于第 0 垂直偏移扫描出的 `(93,79,50)`，两项都断言钩点坐标。
夹具仅编译到独立 smoke source set，不进入发布 JAR。此切片保留本端额外视线检查及钩点相对水格 `y+0.85`
的差异，也尚未迁移上游家园限制中心和先寻座、后骑乘寻水的阶段行为。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

精简服务端 `_work/maid-fishing-smoke/run-1796228722341/` 的 `result.txt` 为 `PASS`，日志含
`MAID_FISHING_SCAN_ORDER_PASS horizontal=51,79,53 nearest=53,79,50 vertical=83,79,50 above=80,80,50`。
JDK 25 `spotlessApply build runServer` 成功（37 项任务，10 项执行，3m 59s），
独立 smoke source set 的 Checkstyle 通过；发布 JAR 不含 `MaidFishingSmoke`。

## 212. P3：钓鱼 home restriction 搜索中心

2026-12-03，JDK 25.0.5.1。上游 `EntityMaid#getBrainSearchPos()` 在 home restriction 生效时返回限制中心，
否则返回实体方块位置。1.7.10 反编译的 `EntityCreature` 确认 `setHomeArea` 设置 `ChunkCoordinates` 家园点，
`getHomePosition/hasHome/isWithinHomeDistance` 均可用；本端通过 `isHomeMode() && hasHome()` 选家园点，
其余情况继续取实体坐标向下取整。家园点仍使用本端既有 home restriction / `isWithinHomeDistance` 检查。

专用服务端让骑船女仆位于 `(131.5,80,50.5)`，限制中心设为 `(130,80,50)`，预置水点 A `(126,79,50)`、
B `(135,79,50)`。两点都在女仆的严格 6 格水点距离和 16 格家园半径内；以实体方块位置为中心时 B 较近且在第 4 环，
A 位于第 5 环；以限制中心为中心时 A 在第 4 环，早于 B 的第 5 环。真实 AI 生成的钩点断言命中 A。
该行为仍不覆盖上游和本端在未骑乘时的寻座阶段差异，也不改变附加视线检查或钩点高度。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

精简服务端运行目录 `_work/maid-fishing-smoke/run-1796229833302/` 的 `result.txt` 为 `PASS`，日志含
`MAID_FISHING_SCAN_ORDER_PASS horizontal=51,79,53 nearest=53,79,50 vertical=83,79,50 above=80,80,50 home=126,79,50 nearer=135,79,50`。
完整 `spotlessApply build runServer` 成功（37 项任务，19 项执行，3m 6s），专用服和 smoke Checkstyle 通过；
发布 JAR 不含 `MaidFishingSmoke`。这项验证家园限制开启时的搜索中心，不代表其他搜索阶段已完全等价。

## 213. P3：钓鱼先选座、骑乘后找水

2026-12-03，JDK 25.0.5.1。上游 `TaskFishing#createBrainTasks` 注册 `MaidFindSitTask(0.6)`，
它按存活、home restriction、无乘客和座椅类型选择 `EntityChair` / 船；合格水点由骑乘后的
`MaidRideFindWaterTask` 单独搜索。本端此前在 `EntityAIMaidFishing#shouldExecute` 中提前调用
`findFishingSpot(candidate)`，使座位附近没有水时连选座都无法开始。现在移除该预筛，保留本端现有的座椅可骑性、
归属、home 范围、距离和导航条件；没有水时仍会登座，后续骑乘阶段再按原间隔找水。

精简服务端在空水搜索体积内放置一把无人占用、可骑的 `EntityChair`，旁边生成持鱼竿且已驯服的女仆。
调用真实 `EntityAIMaidFishing.shouldExecute()` 和一次 `updateTask()` 后，断言 AI 接受座位并完成骑乘；
这验证选座不再依赖水点。用椅子验证上游可见 LivingEntity 座位候选，避免把船在可见实体传感器中的差异混入本项。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

精简服务端运行目录 `_work/maid-fishing-smoke/run-1796230945571/` 的 `result.txt` 为 `PASS`，日志含
`MAID_FISHING_SEAT_PHASE_PASS seat=chair water=none mounted=true` 及全部扫描顺序回归标记。
完整 `spotlessApply build runServer` 成功（37 项任务，20 项执行，2m 51s），服务端专项与 smoke Checkstyle 通过；
发布 JAR 不含 `MaidFishingSmoke`。此项只拆分选座和找水前提，不声称本端座位搜索范围 / 排序已与上游 Brain 完全相同。

## 214. P3：鱼钩落在水格中心

2026-12-03，JDK 25.0.5.1。上游 `MaidRideFindWaterTask#start` 使用 `Vec3.atCenterOf(waterPos)` 创建鱼钩，
因此位置为 `(x+0.5, y+0.5, z+0.5)`。本端 `MaidFishingHook(EntityMaid, Vec3)` 将 Forge 1.7.10 `Vec3` 的
三个坐标直接传给 `Entity#setPosition`；1.7.10 实体 setter 按传入坐标更新实体位置，没有额外的高度偏移。
现将选中水格的鱼钩 Y 坐标从 `y+0.85` 调整为 `y+0.5`，保留原有水点扫描、视线与适宜性判断。

精简专用服驱动真实 `EntityAIMaidFishing`，并检查其生成的 `MaidFishingHook` 坐标。水平环序、纵向扫描层序、
home restriction 搜索中心三个场景分别命中原目标水格中心；既有干燥椅子登座场景仍回归。
烟测夹具只存在于 smoke source set，不进入发布 JAR。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

目标 Forge 1.7.10 反编译源 `build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:345-352` 确认
`setPosition` 将参数直接写入 `posX/Y/Z`，再按实体尺寸更新包围盒。精简服务端运行目录
`_work/maid-fishing-smoke/run-1796232141427/` 的结果文件为 `PASS`，日志含
`MAID_FISHING_SCAN_ORDER_PASS horizontal=51,79,53 nearest=53,79,50 vertical=83,79,50 above=80,80,50 home=126,79,50 nearer=135,79,50 seatWithoutWater=true`；
干燥椅子用例也输出 `MAID_FISHING_SEAT_PHASE_PASS seat=chair water=none mounted=true`。完整
`spotlessApply build runServer` 成功（37 项任务，20 项执行，耗时 2m 49s），专用服与 smoke Checkstyle 通过；
发布 JAR 不含 `MaidFishingSmoke`。

## 215. P3：钓鱼找不到座位时提示

2026-12-03，JDK 25.0.5.1。上游 `MaidFindSitTask#start` 在每次 12–23 tick 的找座检查失败时，
通过 `ChatBubbleManager#addTextChatBubbleIfTimeout` 显示
`chat_bubble.touhou_little_maid.inner.fishing.no_sit`；默认文本气泡持续 300 tick。本端此前无座时只返回
`false`。现复用 `EntityMaid#showChatBubble`，保持逐女仆气泡开关、单气泡时序及 DataWatcher 同步，
并新增上游简中 / 英文对应翻译。Forge 1.7.10 生成反编译源确认 `DataWatcher#updateObject(int,Object)` 可用。

精简专用服启用女仆气泡开关，手持鱼竿且没有可用座椅时直接执行真实钓鱼 AI：断言寻座失败、同步气泡 key、
女仆保持未骑乘且没有存活鱼钩。干燥场景放置可骑椅后，AI 正常选择并登座，气泡保持空白。
烟测夹具仅在独立 smoke source set 编译，不进入发布 JAR。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Forge 1.7.10 生成反编译源 `build/rfg/minecraft-src/java/net/minecraft/entity/DataWatcher.java:149-159`
确认 `updateObject(int,Object)` 设置 watch 标记并触发实体数据同步。精简服务端运行目录
`_work/maid-fishing-smoke/run-1796233192852/` 的结果文件为 `PASS`；控制台含
`MAID_FISHING_NO_SEAT_BUBBLE_PASS key=chat_bubble.touhou_little_maid.inner.fishing.no_sit duration=300`、
`MAID_FISHING_SEAT_PHASE_PASS seat=chair water=none mounted=true` 及扫描顺序回归标记。
完整 `spotlessApply build runServer` 成功（37 项任务，19 项执行，耗时 2m 36s），专用服与 smoke Checkstyle 通过；
发布 JAR 不含 `MaidFishingSmoke`。

## 219. P3：钓鱼寻座忽略坐垫归属

2026-12-03，JDK 25.0.5.1。上游 `MaidFindSitTask#filterEntity` 只检查座椅存活、限制区、空乘客及椅子 / 船类型，
不限制坐垫 owner；坐垫归属仍用于玩家配置和破坏权限。本端此前额外要求 owner 为空或匹配女仆主人，使钓鱼女仆忽略其他玩家可骑坐垫。
Forge 1.7.10 `EntityChair#getOwner/setOwner(String)` 已由现有坐垫实现提供；现移除钓鱼候选中的 owner gate，保留 `isTameableCanRide()`。

精简专用服烟测给女仆装备钓鱼竿，并在其主人为空时放置一张 owner 为 `different-player` 的可骑椅；真实钓鱼 AI 选择该椅并登乘。
座位范围、视线、无座提示、登座距离和水点扫描回归同时执行。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

验证结果：`_work/maid-fishing-smoke/run-1796282702477/result.txt` 为 `PASS`；专用服日志通过
`MAID_FISHING_SEAT_OWNERSHIP_PASS chairOwner=different-player selected=true mounted=true`，并通过座位搜索范围、
视线、无座提示、无水登座、1.7 格登座和水点扫描回归。`spotlessApply build runServer` 完整成功（37 项任务，19 项执行，
耗时 6m 6s），主代码和 smoke Checkstyle 通过；发行 JAR `touhou_little_maid-4137c8b-master+4137c8b8db-dirty.jar`
不含 `MaidFishingSmoke`。

## 218. P3：钓鱼座位搜索使用任务范围

2026-12-03，JDK 25.0.5.1。上游 `MaidNearestLivingEntitySensor` 通过 `EntityMaid#searchDimension()` 取候选，
按女仆距离排序；默认 `IMaidTask#searchDimension` 以当前限制中心和任务搜索半径构造水平 AABB，并在垂直方向扩展 4 格。
`MaidFindSitTask` 从可见候选中取第一个存活、未载人、且处于限制区内的椅子 / 船，没有额外 12 格距离门槛或寻路成功门槛。
本端已核对 Forge 1.7.10 的 `World#getEntitiesWithinAABBExcludingEntity(Entity, AxisAlignedBB)`、
`AxisAlignedBB#expand(double,double,double)` 和 `EntityCreature#isWithinHomeDistance(int,int,int)`；
通过当前钓鱼任务的 `IMaidTask#searchDimension` 查询实体，并在存活、空座、限制区、视线条件中选择最近候选。

精简专用服烟测使用半径 20 的工作限制区：一个在任务 AABB 内但超出球形限制区的椅子不被选中；另一个距离女仆超过 12 格、
但仍在任务范围与限制区内的椅子被找到并实际登乘。该用例也验证目标不依赖额外寻路成功检查。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

验证结果：`_work/maid-fishing-smoke/run-1796281251742/result.txt` 为 `PASS`；专用服日志通过
`MAID_FISHING_SEAT_SEARCH_PASS radius=20 beyond12=true outsideRestriction=false selected=true`，并通过遮挡、
无座提示、无水登座、1.7 格登座及钓鱼水点顺序回归。`spotlessApply build runServer` 完整成功（37 项任务，19 项执行，
耗时 4m 15s），主代码和 smoke Checkstyle 通过；发行 JAR `touhou_little_maid-5bd5fb4-master+5bd5fb47b1-dirty.jar`
不含 `MaidFishingSmoke`。

## 217. P3：钓鱼寻座要求可见

2026-12-03，JDK 25.0.5.1。上游 `MaidNearestLivingEntitySensor` 先收集存活 `LivingEntity`，再由
`NearestVisibleLivingEntities` 过滤视线；`MaidFindSitTask` 只从该可见候选流选择椅子 / 船。本端此前直接遍历
范围内实体，未检查目标是否可见。目标 Forge 1.7.10 反编译源 `EntityLivingBase#canEntityBeSeen(Entity)`
（`build/rfg/minecraft-src/java/net/minecraft/entity/EntityLivingBase.java:2131-2134`）确认它使用双方眼部坐标进行方块射线检查；
现将此检查加入未骑乘座位筛选。

精简专用服在女仆和可骑椅之间放置石块，先断言 Forge 视线 API 返回不可见，再驱动真实钓鱼 AI：隐藏椅不被选中，
女仆保持未骑乘并显示无座提示。已有无遮挡干椅场景仍验证可见椅被选中并登座；水点顺序、落点、登座阈值和其它钓鱼回归继续运行。
烟测只编译到独立 smoke source set。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

验证结果：`result.txt` 为 `PASS`；专用服日志通过 `MAID_FISHING_SEAT_VISIBILITY_PASS`、
`MAID_FISHING_NO_SEAT_BUBBLE_PASS`、`MAID_FISHING_SEAT_PHASE_PASS`、`MAID_FISHING_MOUNT_RANGE_PASS` 和
`MAID_FISHING_SCAN_ORDER_PASS`。`spotlessApply build runServer` 完整成功（37 项任务，19 项执行，14m 12s）；
Checkstyle 通过，发行 JAR `touhou_little_maid-5bd5fb4-master+5bd5fb47b1-dirty.jar` 不含 `MaidFishingSmoke`。

## 216. P3：钓鱼女仆 2 格内立即登座

2026-12-03，JDK 25.0.5.1。上游 `MaidFindSitTask#start` 对目标椅 / 船使用 `sitEntity.closerThan(maid, 2)`，
在严格小于 2 格时直接骑乘。本端此前只在 `getDistanceSqToEntity(seat) <= 2.25`（1.5 格）时登座，
因此 1.5–2 格之间会多出一次导航等待。目标 Forge 1.7.10 反编译源
`build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:1330-1335` 确认 `getDistanceSqToEntity`
返回实体 `posX/Y/Z` 的三轴平方距离；本端现以平方距离 `< 4.0` 对齐上游严格阈值。

复用精简专用服真实钓鱼 AI：将无水且可骑的椅子放在距女仆 1.7 格处，并断言夹具距离平方处于旧阈值 `2.25` 与
上游阈值 `4.0` 之间。真实 `shouldExecute()` 选中椅子后只执行一次 `updateTask()`，女仆即完成登座；无座提示、
扫描顺序与其他钓鱼场景继续回归。烟测只编译进独立 smoke source set。

```powershell
.\gradlew.bat -I scripts/maid-fishing-smoke.gradle -PmaidFishingSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Forge 1.7.10 生成反编译源 `build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:1330-1335`
确认坐标平方距离语义。精简服务端运行目录 `_work/maid-fishing-smoke/run-1796233973652/` 的结果文件为 `PASS`；
日志含 `MAID_FISHING_MOUNT_RANGE_PASS distance=1.7 squared=2.8900000000000095 mounted=true`、
`MAID_FISHING_NO_SEAT_BUBBLE_PASS`、`MAID_FISHING_SEAT_PHASE_PASS` 及全部水点扫描回归标记。
完整 `spotlessApply build runServer` 成功（37 项任务，19 项执行，耗时 2m 53s），专用服与 smoke Checkstyle 通过；
发布 JAR 不含 `MaidFishingSmoke`。

## 220. P3：普通水下路径的水面上浮代价

2026-12-03，JDK 25.0.5.1。上游 `MaidUnderWaterNodeEvaluator#getNeighbors` 在水节点正上方流体为空时追加上方节点并将其
`costMalus` 增加 1。Forge 1.7.10 反编译的 `PathPoint.java` 只有坐标、距离及前驱字段，没有 `costMalus`；本端因此在
`MaidSwimPathFinder.Node` 保存累计水面上浮惩罚，并将 `steps + surfaceMalus` 纳入普通水下目标路径的 A* 代价，
空气逃生和海平面回退搜索不变。水平对角邻接的启发式改用 `max(dx,dz)+dy`，保持可采纳并支持代价一致的寻路。
流体判断以 Forge 1.7.10 `Material.isLiquid()` 近似上游 fluid state empty 检查；声明为非液体材料的自定义流体不在此等价范围内。

专用服务端在水池中构造一个水下障碍：水面路线与水下绕行路线各为 4 步，水面路线需从水格向上进入非液体格。
真实 `MaidNavigate#getPathToXYZ` 返回路径保持在 Y=80，并从障碍侧面水下绕行，证明同长水面路径被 +1 代价压过。
既有上岸目标偏置夹具也继续运行，预期目标为水格时选择当前较高的可达通路；46 步目标、水平对角目标、起点偏移、
上岸偏置、海平面回退及真实低氧脱险均回归通过。

```powershell
.\gradlew.bat -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

本轮运行结果目录 `_work/maid-swim-smoke/seed-0-1796290151551/` 的服务端日志含
`MAID_SWIM_SURFACE_MALUS_PASS steps=4 minY=80`、`MAID_SWIM_BOARDING_BIAS_PASS landMinY=81 waterMinY=80`、
`MAID_SWIM_TARGET_PATH_PASS steps=46`、`MAID_SWIM_DIAGONAL_TARGET_PASS`、`MAID_SWIM_SEA_LEVEL_FALLBACK_PASS` 和
`MAID_SWIM_PASS seed=0 ticks=75 minAir=6 health=20.0`；`result.txt` 为 `PASS`。该专项为精简专用服运行，
证明本端路径代价行为与水面偏置，不代表完整现代 evaluator / 第三方自定义流体等价或完整 GTNH 整包验收。

## 221. P3：熔岩游泳跳跃等待导航完成

2026-12-03，JDK 25.0.5.1。上游 `MaidSwimJumpTask#canStillUse` 在基础游泳行为有效之外还要求女仆不在水下且导航已结束。
Forge 1.7.10 反编译源 `build/rfg/minecraft-src/java/net/minecraft/entity/ai/EntityAISwimming.java` 确认基础 goal 会在水或熔岩中启动，
`updateTask()` 通过 jump helper 触发跳跃；`PathNavigate#noPath()` 在路径为空或完成时为真。本端旧匿名覆盖把 `handleLavaMovement()` 放在
`noPath()` 条件之前，因此熔岩中的有效路径会被忽略。本轮将导航结束门槛应用于熔岩及水面分支，并保留原有水下过滤。

精简专用服在已加载区块内将女仆放入熔岩并安装含两个节点的未完成 1.7.10 `PathEntity`，通过生产注册的 `EntityAISwimming` goal
断言 `shouldExecute()` 为假且路径对象与索引不变；清除路径后，同一熔岩条件允许 goal 启动。随后既有真实低氧脱险场景继续运行。
此专项验证 goal 启动门槛及导航保留，不覆盖熔岩中完整移动物理、所有水面液体状态或完整 GTNH 整包行为。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-swim-smoke/seed-0-1796293898360/` 的 `result.txt` 为 `PASS`；日志含
`MAID_SWIM_NAVIGATION_GATE_PASS lavaActivePath=true completedPath=true`、既有水下路径回归标记以及
`MAID_SWIM_PASS seed=0 ticks=75 minAir=6 health=20.0`。`spotlessApply build runServer` 完整成功（37 项任务，
35 项执行，约 9 分 22 秒）；首次使用默认 512 MiB Gradle daemon 时在 `downgradeJar` 因 GC thrashing 停止，
随后仅为该次验证通过 `--system-prop=org.gradle.jvmargs=-Xmx2g` 重跑，未修改仓库配置。发行 JAR
`build/libs/touhou_little_maid-1fc4c2a-master+1fc4c2a8f7-dirty.jar` 不含 `MaidSwimSmoke` 或
`MaidSwimRegression` 类。

## 222. P3：挤奶严格两格距离

2026-12-03，JDK 25.0.5.1。上游 `MaidMilkTask#start` 通过 `milkTarget.closerThan(maid, 2)`，要求女仆与成年牛的实体坐标距离严格小于 2 格。
Forge 1.7.10 反编译的 `Entity#getDistanceSqToEntity` 确认其返回三轴坐标平方距离；本端原 `EntityAIMaidMilk` 使用平方距离 6.25，
且在小于等于阈值时直接挤奶，会在 2.0–2.5 格提前消耗桶。本轮改为平方距离 4.0，并在大于等于边界时继续寻路。

复用 `MaidBrainSmoke` 的精简专用服，在已加载区块中放置真实成年牛和持空桶女仆，直接使用生产 `EntityAIMaidMilk` goal 与等价的可见目标记忆：
2.2 格时桶不消耗，恰好 2.0 格仍不消耗，1.9 格时消耗一桶并得到一桶奶。该边界夹具同时检查库存数量，随后继续原有餐食、日程、低氧脱险、战斗、骑乘和死亡守恒流程。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=0 spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-brain-smoke/seed-0-1796296968327/` 的 `result.txt` 为 `PASS`；服务端日志含
`MAID_BRAIN_MILK_REACH_PASS far=2.2 exact=2.0 near=1.9`、`MAID_BRAIN_SERIAL_PASS seed=0`，
以及既有 Brain、餐食、日程、游泳、战斗、骑乘、死亡守恒和各任务退出标记。完整命令成功（37 项任务，
19 项执行，约 9 分 46 秒）；同次 `spotlessApply` 与专用服 Checkstyle 通过。最新发行 JAR
`build/libs/touhou_little_maid-3e1079f-master+3e1079f74c-dirty.jar` 不含 `MaidBrainSmoke` 或
`maidBrainRegression` 类。

## 223. P3：剪毛严格两格距离

2026-12-03，JDK 25.0.5.1。上游 `MaidShearTask#start` 通过 `shearableEntity.closerThan(maid, 2)`，要求女仆与可剪毛实体的实体坐标距离严格小于 2 格。
Forge 1.7.10 反编译的 `Entity#getDistanceSqToEntity` 确认其返回三轴坐标平方距离；`EntitySheep` 的 `IShearable`
实现确认成年未剪羊可用 `isShearable`，`onSheared` 会设置剪毛状态并返回羊毛。本端原 `EntityAIMaidShears` 在平方距离等于 4.0 时也会直接剪毛，
本轮改为距离大于等于 4.0 时继续寻路，并将可执行路径终点改为严格小于 4.0。

复用 `MaidBrainSmoke` 的精简专用服，在已加载区块中放置真实成年羊和持剪刀女仆，直接使用生产 `EntityAIMaidShears` goal 与等价的可见目标记忆：
2.2 格时剪刀耐久和羊毛掉落不变，恰好 2.0 格仍不剪毛，1.9 格时剪刀损耗 1 点、羊进入剪毛状态并产生羊毛掉落。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=0 spotlessApply build runServer --offline --no-problems-report
```

运行目录 `_work/maid-brain-smoke/seed-0-1796301015746/` 的 `result.txt` 为 `PASS`；服务端日志含
`MAID_BRAIN_SHEAR_REACH_PASS far=2.2 exact=2.0 near=1.9`、`MAID_BRAIN_MILK_REACH_PASS far=2.2 exact=2.0 near=1.9`、
`MAID_BRAIN_SERIAL_PASS seed=0`，以及既有 Brain、餐食、日程、游泳、战斗、骑乘、死亡守恒和各任务退出标记。
完整命令成功（37 项任务，5 项执行，约 2 分 32 秒）；同次 `spotlessApply` 与专用服 Checkstyle 通过。最新发行 JAR
`build/libs/touhou_little_maid-14997b6-master+14997b6c17-dirty.jar` 不含 `MaidBrainSmoke` 或
`maidBrainRegression` 类。

## 224. P3：载具跟随严格三格距离

2026-12-03，JDK 25.0.5.1。上游 `MaidFollowOwnerVehicleTask` 将 `RANGE` 设为 3，并用严格
`closerThan(ownerControlledVehicle, RANGE)` 控制女仆登载；主人下车时同样要求女仆到主人的距离严格小于 3 格。
Forge 1.7.10 反编译的 `Entity#getDistanceSqToEntity`（`build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:1330-1334`）
确认平方距离 API。本端 `EntityAIMaidFollowOwnerVehicle` 的登载和离座条件由 `<= 9.0D` 改为严格 `< 9.0D`，
接近导航的 `STOP_DISTANCE_SQUARED` 不变。

复用第 168 节的真实 Et Futurum 2.6.65 双人船夹具，新增 3.0 格 / 2.9 格的登载和离座边界：3.0 格不执行
登载或离座，2.9 格执行；原有副座、满座拒绝、主人下车、箱船单座和其他兼容模组检查继续运行。
受限 Windows JDK 的 `ct.sym` 关闭权限会使 `--release` 的独立 smoke 编译失败，因此脚本增加可选的
`maidWirelessSmokeNativeJdk=true`，只对测试夹具取消 `--release`，不改变生产编译设置。

```powershell
$mods = 'D:\Projects\GTNH-Lite\work\client-comparison\20261202-abba\01-official\game\mods'
$compatJars = "$mods\StorageDrawers-2.2.31-GTNH.jar;$mods\etfuturum-2.6.65-GTNH.jar;$mods\EnderStorage-1.8.9.jar"
.\gradlew.bat --no-daemon --max-workers=1 --system-prop=org.gradle.jvmargs=-Xmx2g `
  -I scripts/maid-wireless-smoke.gradle -PmaidWirelessSmokeNativeJdk=true `
  "-PcompatJars=$compatJars" "-PironChestJar=$mods\IronChest-6.1.13.jar" `
  spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

运行目录 `_work/maid-wireless-smoke/run-1796304200853/` 的 `result.txt` 为 `PASS`；真实服务端日志含
`MAID_REAL_VEHICLE_PASS cases=10 secondarySeat=true full=true dismount=true rangeExact3=true rangeNear29=true chestBoat=true`、
`MAID_WIRELESS_COMPLETE_PASS cases=46 ironChest=true java=25.0.5.1`、`MAID_STORAGE_DRAWERS_PASS cases=13` 和
`MAID_ENDER_STORAGE_PASS cases=6`。完整命令成功（37 项任务，9 项执行，约 5 分 07 秒），
Spotless、主代码与专项 Checkstyle 均通过；发布 JAR
`build/libs/touhou_little_maid-3325dd8-master+3325dd8962-dirty.jar` 已检查包含生产
`EntityAIMaidFollowOwnerVehicle`，不含 `MaidCompatibilitySmoke`、`WirelessIOSmoke` 或
`maidWirelessRegression` 测试类。

## 225. P3：主人换乘载具时女仆离开旧船并跟乘

2026-12-04，JDK 25.0.5.1。上游 `MaidFollowOwnerVehicleTask` 在主人换到不同载具时，将新载具设为步行目标，
进入 3 格内再登载。本端 `EntityAIMaidFollowOwnerVehicle` 原先会将此场景当作主人下车，女仆可能留在旧船；
现于近距离直接换乘，远距离先下旧船并通过 `PathNavigate#tryMoveToEntityLiving` 追近。若实际登载时目标船
刚被其他乘客占满，登载失败会将女仆恢复到旧乘坐实体，空位释放后可重试。

Forge 1.7.10 反编译源确认 `Entity#mountEntity(null)` 解除现有乘坐关系；`WorldServer#theChunkProviderServer`
是公开的 `ChunkProviderServer` 字段，`ChunkProviderServer#loadChunk(int,int)` 会加载或生成指定区块。精简服务端
使用 GTNH Et Futurum 2.6.65 的真实双人船：验证主人从 A 换到远处 B 后女仆离开 A、安装到 B 的导航路径、
到达交互范围后登上 B 的真实副座；并在检查登载条件后占满 B，验证失败回退及重试。3.0 / 2.9 格登载与离座边界、
满座保护、主人下船、单座箱船及无线 IO、Storage Drawers、EnderStorage、IronChest 既有兼容场景继续通过。

首次路径夹具只调用 `World#getChunkFromChunkCoords`，但 Hodgepodge 的寻路检查要求搜索范围内区块已加载，日志显示
搜索范围仍包含未加载区块且路径为空；改用上述 `loadChunk` 后路径断言通过。此初始化脚本在配置缓存复用时会沿用
配置阶段捕获的旧运行目录，因此本次专项命令显式使用 `--no-configuration-cache`，确保服务端与 `result.txt` 使用新目录。

```powershell
$mods = 'D:\Projects\GTNH-Lite\work\client-comparison\20261202-abba\01-official\game\mods'
$compatJars = "$mods\StorageDrawers-2.2.31-GTNH.jar;$mods\etfuturum-2.6.65-GTNH.jar;$mods\EnderStorage-1.8.9.jar"
.\gradlew.bat --no-daemon --max-workers=1 --system-prop=org.gradle.jvmargs=-Xmx2g `
  -I scripts/maid-wireless-smoke.gradle -PmaidWirelessSmokeNativeJdk=true `
  "-PcompatJars=$compatJars" "-PironChestJar=$mods\IronChest-6.1.13.jar" `
  spotlessApply build runServer --offline --no-problems-report --no-configuration-cache
```

运行目录 `_work/maid-wireless-smoke/run-1796318176972/` 的 `result.txt` 为 `PASS`；服务端日志含
`MAID_REAL_VEHICLE_PASS cases=11 ... vehicleChange=true`、`MAID_WIRELESS_COMPLETE_PASS cases=46 ironChest=true`、
`MAID_STORAGE_DRAWERS_PASS cases=13` 和 `MAID_ENDER_STORAGE_PASS cases=6`。`spotlessApply build runServer` 完整成功
（37 项任务，7 项执行，约 2 分 39 秒）；Spotless、主代码与专项 Checkstyle 均通过。发行 JAR 包含生产
`EntityAIMaidFollowOwnerVehicle`，不含 `MaidCompatibilitySmoke`、`WirelessIOSmoke` 或 `maidWirelessRegression`
测试类。

## 226. P3：普通跟随固定两格停止距离

2026-12-04，JDK 25.0.5.1。上游 `MaidBrain#registerCoreGoals` 固定使用 `MaidFollowOwnerTask(0.5f, 2)`，
跟随范围只影响启动 / 传送门槛，停止距离仍为 2 格。本端 `EntityAIMaidFollowOwner` 原先使用
`min(2, maidNonHomeRange - 2)`，范围配置为合法最小值 3 时会追到 1 格内。本轮固定停止距离为 2 格，
启动门槛取原配置门槛与停止距离的较大值，防止在停止范围内被重新启动；默认 8 格范围仍在 6 格外启动。

Forge 1.7.10 反编译源确认 `Entity#getDistanceSqToEntity` 返回三轴实体坐标平方距离
（`build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:1330-1338`）；
`EntityAITasks#onUpdateTasks` 每三次执行完整检查，运行目标停止后，同一次完整检查仍会重新调用其
`shouldExecute`（`EntityAITasks.java:62-96`）。因此只改持续条件会产生重复启动。

复用 `MaidBrainSmoke` 的精简专用服，独立的真实女仆探针与 FakePlayer 主人在同高度平地上，
直接使用生产跟随 goal、真实 `EntityAITasks` 和导航器。范围 3 / 8 分别在 2.1 / 6.1 格建立真实路径，
恰好 2.0 格停止并清除路径，1.5 格不重新启动；每个近距场景连续检查六次调度，逐次断言路径为空。
重新远离后可恢复路径，2.1 格时继续跟随；默认范围在 5.9 格时仍不启动。
夹具在同步调用前显式设置平地 `onGround`，并将路径搜索放在已加载的 0–4 区块中央；Hodgepodge
2.7.206 的 `MixinPathNavigate` 会检查原生寻路范围额外 16 格内的全部区块。测试后恢复配置并移除探针，
后续原有餐食、日程、低氧脱险、战斗、骑乘及死亡守恒流程继续运行。

生产代码未修改时，修正上述夹具初始化后的基线 `_work/maid-brain-smoke/seed-2-1796319680976/`
在 `follow stops at exactly two blocks range=3` 断言失败；失败前已通过真实路径安装检查。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=3 spotlessApply build runServer --offline --no-problems-report
```

修复后运行目录 `_work/maid-brain-smoke/seed-3-1796319881785/` 的 `result.txt` 为 `PASS`；日志含
`MAID_BRAIN_FOLLOW_STOP_PASS ranges=3,8 near=1.5 exact=2.0 far=2.1 scheduler=true`、
`MAID_BRAIN_SERIAL_PASS seed=3 coreTicks=1280 workResets=21`，以及既有挤奶、剪毛、餐食、日程、
低氧脱险、战斗、骑乘、死亡守恒和 18 种任务退出检查。完整命令成功（37 项任务，15 项执行，约 4 分 50 秒），
Spotless、主代码与专项 Checkstyle 均通过。发布 JAR
`build/libs/touhou_little_maid-d3e2946-master+d3e294602b-dirty.jar` 已检查含生产
`EntityAIMaidFollowOwner`，不含 `MaidBrainSmoke` 或 `maidBrainRegression` 测试类。
本专项验证 1.7.10 真实服务端目标调度与路径生命周期，不替代完整 GTNH 整包的跟随体验验收。

## 227. P3：低氧救援遵守家园模式

2026-12-04，JDK 25.0.5.1。上游 `MaidFollowOwnerTask` 的低氧救援分支调用 `maidStateConditions`，
要求非家园模式，且女仆可以移动。本端已将坐下、骑乘、睡觉和拴绳限制映射到呼吸 AI 的 `canSurface()`，
但将救援迁入 `EntityAIMaidBreath#tryRescueToOwner` 时遗漏家园条件，导致家园女仆在有空气路线时仍传送到干燥主人附近。
本轮仅在救援入口增加 `!maid.isHomeMode()`；不改变本地脱险、呼吸物品和通用 `teleportToOwner` 的调用契约。

核对 Forge 1.7.10 反编译源：`Entity#isInsideOfMaterial(Material)` 按眼部位置判断流体
（`build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java:1136`），`getAir/setAir` 为原生空气接口
（同文件 `2144-2151`）；`moveEntity(double,double,double)` 为原生碰撞移动方法（同文件 `585`）。
`isHomeMode()` 为本端已有状态方法，不引入 1.20 API 或额外依赖。

`MaidSwimSmoke` 新增独立水柱和家园范围外的干地主人平台，使用真实女仆及 FakePlayer 主人、生产呼吸 goal：
先确认低氧、浸水与可达空气路线；家园模式更新后不传送，保留 `GOING_TO_BREATH` 并产生上浮速度，
原生 `moveEntity` 实际上移。随后不重置该 goal，关闭家园模式，等到重寻路检查时仍能原生传送救援并清理空气记忆；
重新启动的初始跟随场景也能救援。两次传送前均设定实体随机种子 13，避免采样偶然失败。
最后重置探针为低氧家园模式，由已注册生产 goal 通过真实世界 tick 到达水柱空气处，必须存活、不受溺水伤害，
且始终远离主人。原有无主女仆迷宫脱险及水下路径、搜索边界、海平面回退和熔岩导航门槛检查继续运行。

未修改生产代码的基线 `_work/maid-swim-smoke/seed-4-1796320755489/` 已通过路线前置检查，
在 `home breath does not teleport to owner` 断言失败。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=5 spotlessApply build runServer --offline --no-problems-report
```

修复后运行目录 `_work/maid-swim-smoke/seed-5-1796321170944/` 的 `result.txt` 为 `PASS`；日志含
`MAID_SWIM_HOME_BREATH_GATE_PASS homeRoute=true toggleRescue=true followRescue=true`、
`MAID_SWIM_HOME_BREATH_WORLD_PASS ticks=14 minAir=67 health=20.0`，以及既有水下路径、搜索边界、
海平面回退、熔岩导航门槛和 `MAID_SWIM_PASS seed=5 ticks=90 minAir=-9 ... health=20.0`。
完整命令成功（37 项任务，13 项执行，3 分 57 秒），保留并写入配置缓存；Spotless、主代码和专项
Checkstyle 均通过。发布 JAR `build/libs/touhou_little_maid-5ac0717-master+5ac0717378-dirty.jar`
已确认包含生产 `EntityAIMaidBreath`，不含 `MaidSwimSmoke` 或 `maidSwimRegression` 测试类。
本专项验证精简 1.7.10 服务端的生产 AI 与真实世界移动，不替代完整 GTNH 整包的行为验收。

## 228. P3：补氧后停止脱险路线并保留呼吸物品消费

2026-12-04，JDK 25.0.5.1。上游 `MaidBreathAirStopTask` 在正在脱险且空气恢复至 `>=290` 时，
清除脱险、行走及工作目标。本端呼吸路线由 `EntityAIMaidBreath` 的独立路线队列持有，
原非食用持续条件未检查空气，仍浸水时即使补到 290 或 300 也会继续上浮并阻塞日常行为。
本轮在非食用持续条件增加 `<290`，由原生调度器调用既有 `resetTask()` 清路线与记忆。
正在使用呼吸物品时仅清路线和 `GOING_TO_BREATH`，不调用会取消消费的 `MaidItemUse#reset()`；
达到恢复门槛后保持路线停止，直到空气再次低于 100，防止下一 tick 降到 289 时立即恢复上浮。
不强制归零实体速度，保留原生水中惯性；启动和重置均清理恢复状态。

已核对 Forge 1.7.10 反编译源：`Entity#getAir/setAir` 为原生空气接口（`Entity.java:2144-2151`），
`EntityLivingBase#onEntityUpdate` 在水下每 tick 扣减空气（`EntityLivingBase.java:251-280`），
`EntityAITasks#onUpdateTasks` 每 tick 检查持续条件，三 tick 完整检查时也可能在停止后重新检查启动。
`ItemPotion#getEffects` 支持 `CustomPotionEffects` NBT，`getMaxItemUseDuration` 返回 32；
`PotionEffect#writeCustomPotionEffectToNBT` 和 `IInventory#getSizeInventory` 均为现有 1.7.10 API。

`MaidSwimSmoke` 使用真实生产 goal、原生 `EntityAITasks` 和可达水柱路线，验证 289 保持、290 / 300 停止，
连续六次调度不重启、释放实际日常行为的记忆门槛，以及再降到 99 时恢复。另一个真实世界探针从背包借用
普通水下呼吸药水，保留主副手物品；喝药开始后补到 291，使下一次生产 AI 检查时恰为 290，
之后继续浸水经过 289，路线保持停止且消费不中断，最终必须生效、消耗一瓶、归还一个玻璃瓶并恢复双手。
家园模式水柱脱险和原有无主迷宫回归继续运行。

未修改生产代码的基线 `_work/maid-swim-smoke/seed-6-1796321913321/` 已通过真实路线启动、
289 持续及既有家园救援检查，在 `breath clears route memory at air=290` 断言失败。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=7 spotlessApply build runServer --offline --no-problems-report
```

首轮修复运行 `_work/maid-swim-smoke/seed-7-1796322189978/` 为 `PASS`，290 / 300 停止与 99 重启检查、
真实世界喝药补氧和既有脱险均通过（37 项任务，14 项执行，3 分 11 秒）。后续复核发现，恢复后物品消费
若被外部取消且没有水下呼吸效果，恢复锁可能让呼吸 goal 空占移动互斥位。本轮将非食用持续门槛在恢复锁
生效时保持为 `<100`，并添加确定性取消场景：补到 290、降到 289 后调用 `stopUsingItem()`，
验证生产 goal 停止、实际低优先级互斥目标获得调度、未消费的药水及副手归还，随后降到 99 可重新开始。
这也覆盖概率呼吸食物未提供效果时的相同退出条件，不依赖随机效果触发来构造回归。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=8 spotlessApply build runServer --offline --no-problems-report
```

最终运行 `_work/maid-swim-smoke/seed-8-1796322462629/` 的 `result.txt` 为 `PASS`，
`logs/fml-server-latest.log` 含 `MAID_SWIM_AIR_STOP_PASS keep=289 stop=290,300 restart=99 scheduler=true ambient=true`、
`MAID_SWIM_AIR_REFILL_CANCEL_PASS air=289 mutexReleased=true unconsumed=1 restart=99`、
`MAID_SWIM_AIR_REFILL_ITEM_PASS ticks=33 stop=290 hysteresis=true consumed=1 bottle=1 handsRestored=true`，
以及既有家园门槛、家园水柱脱险（14 tick，最低空气 67、生命 20）、水下路径和
`MAID_SWIM_PASS seed=8 ticks=75 minAir=6 ... health=20.0`。完整命令成功（37 项任务，14 项执行，
3 分 02 秒），保留并写入配置缓存；Spotless、主代码及专项 Checkstyle 均通过。
发布 JAR `build/libs/touhou_little_maid-b3f8f25-master+b3f8f25129-dirty.jar` 已检查包含生产
`EntityAIMaidBreath`，不含 `MaidSwimSmoke` 或 `maidSwimRegression` 测试类，且生成时间晚于最新编译类。
本专项验证真实 1.7.10 调度、世界 tick 和消费生命周期，不替代完整 GTNH 整包行为验收。

## 229. P3：消费呼吸物品时获得保护后停止脱险路线

2026-12-04，JDK 25.0.5.1。上游 `MaidBreathAirStopTask` 在获得水下呼吸效果或装备防溺水饰品时，
也会清理脱险、行走和工作目标。本端消费分支允许物品继续使用，但 `updateTask()` 原先在 `!isAtRisk()`
时仅返回，留下旧路线及 `GOING_TO_BREATH`。本轮缓存风险判断，将路线停止条件扩展为补氧恢复或已无溺水
风险；停止标记改称 `routeStopped`。仅在保护已移除且空气再次低于 100 时解除停止，并立即重置重寻路计时。
消费仍可完成或被取消，沿用原物品归还；不强制归零实体速度。

已核对 Forge 1.7.10 `EntityLivingBase` 的 `addPotionEffect(PotionEffect)`（700）、
`removePotionEffect(int)`（751）及 `isPotionActive(int)`（679）。本端 `BaubleInventory` 继承原生
`InventoryBasic`，其 `setInventorySlotContents(int, ItemStack)`（105）可设置或移除饰品；
`findEquipped` 仅识别解锁槽中数量为正的实际物品，测试使用必定解锁的第 0 槽，无新增依赖或现代版 API。

`MaidSwimSmoke` 的原生 `EntityAITasks` 探针对效果 / 饰品分别验证：80 空气开始喝药和真实路线，
获得保护后清记忆并停止新上浮请求、消费保持；移除保护后的下一调度立即重找路线；150 空气时移除保护
仍保持停止，降到 99 立即恢复；保护中取消消费后药水未消耗、无多余瓶子且副手恢复。
另有两个真实世界探针分别外加效果与饰品，在空气仍低于 100、保持浸水时完成普通水下呼吸药水消费，
要求一路无新的脱险请求，最终消耗一瓶、归还一个玻璃瓶、恢复双手并保持满生命。
完成判断使用真实物品使用状态、消耗与容器，不把外部效果误认为喝药完成；既有家园、补氧和迷宫场景继续运行。

未修改生产代码的基线 `_work/maid-swim-smoke/seed-9-1796323049708/` 已通过原有补氧 / 取消场景，
在 `protection clears route while drinking bauble=false` 断言失败，证实获得效果后仍保留旧记忆。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=10 spotlessApply build runServer --offline --no-problems-report
```

修复后运行 `_work/maid-swim-smoke/seed-10-1796323341197/` 的 `result.txt` 为 `PASS`；
`logs/fml-server-latest.log` 含
`MAID_SWIM_PROTECTION_STOP_PASS types=effect,bauble lowRestart=80 highWait=150 restart=99 cancel=true`，
及两条 `MAID_SWIM_PROTECTED_ITEM_PASS type=effect/bauble ticks=33 consumed=1 bottle=1 handsRestored=true`。
既有 289 / 290 / 300 边界、补氧取消、真实世界补氧消费、家园上浮（14 tick，最低空气 67、生命 20）和
`MAID_SWIM_PASS seed=10 ticks=85 minAir=-4 ... health=20.0` 继续通过。
完整命令成功（37 项任务，14 项执行，3 分 04 秒），保留并写入配置缓存；Spotless、主代码及专项
Checkstyle 均通过。发布 JAR `build/libs/touhou_little_maid-a3e6119-master+a3e61194bf-dirty.jar`
已检查包含最新生产 `EntityAIMaidBreath`，不含 `MaidSwimSmoke` 或 `maidSwimRegression` 测试类。
本专项验证精简 1.7.10 服务端的真实 AI、世界 tick 与消费生命周期，不替代完整 GTNH 整包行为验收。

## 230. P3：呼吸食物的开始营养治疗与独立延迟粒子

2026-12-04，JDK 25.0.5.1。上游 `MaidBreathAirTask#startEatBreatheItem` 在开始使用物品时，
按 `nutrition + nutrition * saturationModifier * 2` 计算总营养，以 `nextInt(5) < total` 判断治疗，
治疗量为 `max(total / 5, 1)`，不等到食物消耗。本端新增独立 `EntityMaid#startBreathingItem`，
只在实际使用启动成功后进行该判断；呼吸 AI 继续沿用背包借用与双手归还，不经 `HEAL_MEAL` 的餐食选择器或
饰品餐食回调。普通药水的总营养为 0，仍抽一次随机数；满血时若判定成功，仍安排治疗粒子。

已核对本地 Forge 1.7.10 `ItemFood#getMaxItemUseDuration(ItemStack)`（63，普通食物 32 tick）、
`func_150905_g(ItemStack)`（89，营养）、`func_150906_h(ItemStack)`（94，饱和系数）及
`setPotionEffect(int, int, int, float)`（111），未引入现代版食物属性 API。
粒子复用已有状态 65 的 7–9 个红色 `mobSpell` 表现，每次呼吸治疗成功均独立排程，消费中断不会删除，
快速再次开始也不会覆盖先前的事件；到期时仅对存活实体发送。

调度适配边界：上游 `SpawnParticleMessage` 的第三参数是延迟，客户端等待 `delayTicks * 50ms` 后触发一次；
本端沿用既有餐食粒子机制，在服务端实体 tick 中延迟后向当时的跟踪玩家发送状态包。因此服务器停顿及
追踪关系在延迟期间变化或区块卸载暂停实体 tick 时，触发时钟和接收者与上游客户端延迟消息不完全等价；本切片不将此适配声称为
客户端墙钟时序的完全对齐。

未修改生产代码的基线 `_work/maid-swim-smoke/seed-11-1796324126311/` 已编译通过新增专项，
运行至真实浸水、低氧目标选中并开始消费，随后在 `breath food immediately heals nutrition / 5` 断言失败。
普通 `ItemFood(6, 0.6F, false)` 的生命仍为 10，未达到开始时应有的约 12.64。

`MaidBreathNutritionSmoke` 作为 `maidSwimRegression` 的独立 helper 编译，物品仅在专项模组的 preInit
注册，不进入生产源码集。固定随机种子验证总营养 1 时抽样 0 / 1 的成功与失败、最少治疗 1，以及普通药水
成功开始仍只抽一次随机；零时长和已在使用时拒绝启动，不治疗也不前进随机序列。
11 个真实 `EntityMaid` 探针经生产呼吸 goal 与原生 selector 启动，之后在强制加载的干地区块进行世界 tick：
普通食物第 32 tick、速度属性为 2 时第 16 tick 消耗一份并获得水下呼吸，完成时不再次营养治疗，下一次
selector reset 恢复双手；中断保持食物与治疗，5 tick 后重启及同 tick 重启分别保留两次延迟事件。
满血成功也有事件；概率失败、普通药水和启动失败无治疗事件。死亡探针第 31 tick 生命归零，第 32 tick
确认尸体仍未移除且仍有真实跟踪观察者，但不发送已到期的治疗粒子。

服务端包验证使用未加入世界的原生 `EntityPlayerMP` 观察者和 `NetHandlerPlayServer`，通过
`EntityTracker#func_85172_a` 建立真实跟踪。捕获 `WorldServer#setEntityState` 产生的
`S19PacketEntityStatus`，以公共 `writePacketData(PacketBuffer)` 序列化后检查实体 ID 与状态 65，
不调用专用服不存在的 CLIENT-only getter。Netty `EmbeddedChannel` 为 Forge 跟踪事件提供非空 channel，
缓冲区和观察者均在成功 / 失败清理中释放；主夹具强制加载范围扩至 x 区块 4，确保干地探针持续实际更新。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=12 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-swim-smoke/seed-12-1796325082611/result.txt` 为 `PASS`，日志包含
`MAID_SWIM_BREATH_NUTRITION_START_PASS immediate=12.64 total1Rolls=0,1 randomDraws=1 potionHeal=0 zeroDurationDraws=0`，
及 `MAID_SWIM_BREATH_NUTRITION_WORLD_PASS ticks=42 consume=32 fastConsume=16 particle=32
restartParticles=32,37 sameTickParticles=32,32 interruptRetained=true fullHealthParticle=true
potionParticle=0 failedRollParticle=0 zeroDurationParticle=0 deadParticle=0 trackerPacket=true`。
原有家园水柱脱险、289 / 290 / 300 补氧边界、防溺水保护、真实世界喝药与
`MAID_SWIM_PASS seed=12 ticks=90 minAir=-9 ... health=20.0` 全部通过。
完整命令成功（37 项任务，5 项执行，1 分 49 秒），Spotless、主代码及专项 Checkstyle 通过并写入配置缓存。
此前独立生产 `build --offline --no-problems-report` 亦成功（30 项任务，10 项执行，2 分 36 秒）。
发布 JAR `build/libs/touhou_little_maid-42f1dc2-master+42f1dc26fd-dirty.jar` 包含生产
`EntityMaid` / `EntityAIMaidBreath`，未混入 `MaidSwimSmoke`、`MaidBreathNutritionSmoke` 或
`maidSwimRegression` 测试类。本专项覆盖精简服务端的真实消费、调度及发包，不替代客户端粒子视觉或
完整 GTNH 整包验收。

## 231. P3：按 BFS 选择较近空气出口

2026-12-04，JDK 25.0.5.1。上游 `MaidBreathAirTask#findAirPosition` 首先调用
`MaidPathFindingBFS#find`，以 FIFO 队列按层次选择可呼吸点。本端原先在 `findAir()` 的 BFS 前调用
`findStraightSurface()`，只要头顶有可达空气就立即返回，忽略距离更短的侧向出口。本轮移除该快捷分支及
仅供它使用的方向 helper / import，复用现有 `ArrayDeque` 搜索；保留向上优先的六轴邻居顺序、
水平 16 / 垂直 16 的圆柱范围、眼部空气和站姿扫掠碰撞检查。普通目标 A*、上岸代价及海平面回退不变。

核对本地 Forge 1.7.10 `World#blockExists`（417）、`checkChunksExist`（433）、
`func_147461_a(AxisAlignedBB)`（1648）和 `isMaterialInBB`（2582），以及
`AxisAlignedBB#addCoord`（48）、`getOffsetBoundingBox`（120）、`copy`（321）；本轮无新增运行时 API。

`MaidSwimSmoke` 在强制加载的独立区域构造两个竞争出口：起点 `(70.5,80,49.5)` 的头顶畅通，
5 步到达 `(70.5,85,49.5)`；侧向潜水钟仅需 3 步到达 `(72.5,81,49.5)`，第一步为水平向东。
潜水钟的空气室四侧及顶部封闭、入口在水下，避免普通侧口在实际世界 tick 中被水流灌满。
纯路径检查要求先选择 3 步侧口，封堵后仍可选择 5 步顶口。另有只保留生产呼吸 goal 的原生实体，
由真实 selector 和世界 tick 驱动，捕获首次 `swimTowards` 的方向，检查空气室持续干燥、女仆不抵达远顶口，
最终在近侧口补气且保有 20 生命；不手动推进 goal，也不使用呼吸物品或主人传送。

未修改本切片生产代码的基线 `_work/maid-swim-smoke/seed-13-1796325737046/` 完成编译和既有
长路线 / 海平面 / 上岸检查后，在 `nearer side air exit wins over an unobstructed five-step surface`
断言失败，证实直线上浮快捷分支遮蔽了较近出口。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=14 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-swim-smoke/seed-14-1796325994608/result.txt` 为 `PASS`，日志含
`MAID_SWIM_AIR_EXIT_CHOICE_PASS sideSteps=3 upperSteps=5 first=east blockedSide=upper` 和
`MAID_SWIM_AIR_EXIT_WORLD_PASS ticks=14 minAir=67 health=20.0 first=east exit=side`。
呼吸食物的开始治疗与全部独立状态包事件、家园水柱脱险、补氧 / 保护停止及消费归还继续通过，
原有迷宫为 `MAID_SWIM_PASS seed=14 ticks=80 minAir=1 ... health=20.0`。
完整命令成功（37 项任务，14 项执行，3 分 37 秒），Spotless、主代码及专项 Checkstyle 通过；
保持并写入配置缓存，未增加禁用参数。发布 JAR
`build/libs/touhou_little_maid-f8c2e17-master+f8c2e17554-dirty.jar` 的生成时间晚于最新生产类，
包含生产 `MaidSwimPathFinder`、不含两种 swim / nutrition 夹具或 `maidSwimRegression` 测试类；
`javap -p` 及 `javap --multi-release 21 -p` 确认旧 `findStraightSurface` 已从基础及 Java 21 发布类
移除，整数方向的两种 `step` 重载仍保留。
本专项验证精简 1.7.10 服务端的空气目标选择与真实世界移动，完整 GTNH 整包验收及性能基准仍按原计划执行。

## 232. P3：呼吸治疗粒子的客户端延迟与开始时接收者

2026-12-04，JDK 25.0.5.1。对齐上游 `MaidBreathAirTask#startEatBreatheItem`、
`NetworkHandler#sendToNearby(Entity, Object)` 和 `network/message/SpawnParticleMessage`：
开始营养治疗成功时立即发送实体 ID 与原使用时长，由客户端等待 `delayTicks * 50L` 毫秒，而非等待服务端
实体 tick。新增客户端消息 29；先经 `Minecraft#func_152344_a` 切主线程安排独立 daemon 调度，
后台到期任务只提交主线程回调，此时才查当前世界的实体 ID 与存活状态。消费中断不取消事件，同 tick 或
稍后再次开始各保留自己的延迟；不捕获旧实体或世界，也不在收包时提前要求实体已经出现。
非正延迟直接经主线程处理。只迁移呼吸治疗；普通 `HEAL_MEAL` 的服务端计时与状态 65 保持，
原有 7–9 个红色 `mobSpell` 粒子体提取后共用。

已核对本地 Forge 1.7.10 `WorldServer#getPlayerManager`（1111）、
`PlayerManager#isPlayerWatchingChunk`（315–318）、`PlayerInstance#addPlayer/removePlayer`（408–476）、
`EntityPlayerMP.loadedChunks`（124）、`Entity#getDistanceSq`（1308）、
`SimpleNetworkWrapper#sendTo`（185）与 `Minecraft#func_152343_a/func_152344_a`（2978–3009）。
旧版 watcher 查询会排除仍在 `loadedChunks` 待发送队列中的订阅者；该公开字段实际是待发送队列：
加入区块观察者后、底层区块加载完成时入队，
发送初始区块数据前移除。因此接收者取 `isPlayerWatchingChunk || loadedChunks.contains(chunk)`，
包含开始时已订阅但尚未收到初始区块的玩家，再以 `MathHelper.floor_double` 得到的整数 xyz 过滤
三维距离平方严格 `< 192²`，逐个调用真实 `NETWORK.sendTo`；不使用实体 tracker 或半径广播替代。
锁定上游 1.20.1 的 `getPlayers(chunk, false)` 不排除 pending 玩家；本端保留目标运行时的原生区块
订阅集合，其方形视距与上游圆角范围有差别，不把两版接收者的数学集合宣称为完全相同。

新增 `scripts/maid-heal-particle-smoke.gradle` 与独立 `MaidHealParticleSmoke`，
`baseline/fixed` 只改变运行标签，断言一致。运行目录在 task 执行时生成新时间戳，配置缓存复用不会读取
旧 PASS。真实集成服务器生成所属女仆，等待客户端完成实体同步和至少三次模型渲染后，实际启动并中断
生产呼吸 goal，确认立即治疗约 12.64（两次约 15.28）、未消耗食物且未提前获得呼吸效果。
只暂停服务端线程，客户端、Netty 与渲染继续；有界 latch 最长 3500ms，成功、失败和 finally 均释放。
记录器继承原生 `EffectRenderer`，只计入指定女仆附近、RGB 为 `(0.9,0.1,0.1)` 的
`EntitySpellParticleFX`，仍调用 `super.addEffect` 实际绘制，并检查创建线程为客户端主线程。

最初默认 Angelica 路径在初始化阶段因本机 Mesa llvmpipe 的 FFP shader 链接错误
`u_MVPMatrix` invariant qualifier 不匹配退出；崩溃报告在
`_work/maid-heal-particle-smoke/baseline-1796327625588/crash-reports/`，未进入专项，不作为行为基线。
随后按本文件既有客户端验收路径禁用 Angelica，生产代码保持原样运行：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-heal-particle-smoke.gradle -PclientSmokeNativeJdk=true -PhealParticleCase=baseline spotlessApply build runClient --offline --no-problems-report
```

`_work/maid-heal-particle-smoke/baseline-1796328051334/result.txt` 为 `FAIL`。
`observations.txt` 记录首例 `STALL particles=0 elapsedMs=2267 serverTickDelta=0`，
在应有 7–9 个粒子的实际时间界限断言失败；编译及构建步骤已完成，Gradle 正确以专项失败结束，
日志 `_work/heal-particle-baseline.log` 为 `BUILD FAILED in 3m 9s`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-heal-particle-smoke.gradle -PclientSmokeNativeJdk=true -PhealParticleCase=fixed spotlessApply build runClient --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=15 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-heal-particle-smoke/fixed-1796328480147/result.txt` 为 `PASS`，
`observations.txt` 的六例均为真实网络通知和原生渲染器采样，服务端与女仆 tick 在暂停期间不推进：

| 场景 | 红色粒子数 | 相对服务端开始的实际入渲染器时间 |
| --- | --- | --- |
| 暂停服务器并中断消费 | 9 | 1837–1838ms |
| 同 tick 两次开始 | 15 | 1803–1805ms |
| 间隔约 250ms 两次开始 | 7 + 8 | 1693–1694ms、1940ms 两批 |
| 满血仍开始治疗 | 7 | 1694ms |
| 600ms 时客户端实体死亡但仍注册 | 0 | 到期检查仍非存活 |
| 600ms 时从客户端世界移除实体 | 0 | 到期实体 ID 不存在 |

时限断言为首个样本不早于 1400ms、每次事件最后样本距其开始不晚于 2200ms；这些时间以服务端开始为
参考，证明低延迟集成环境中独立于服务端 tick 的实际延迟，不是精确的收包到执行延迟测量。
首例原生截图读回使最终检查时 elapsed 达 3344ms，但全部粒子已在 1837–1838ms 进入渲染器，
且服务端仍未推进。已实际查看 `screenshots/01-native-heal-particles.png`，女仆模型周围可见红色旋涡粒子。
日志 `_work/heal-particle-fixed.log` 含 `PASS case=fixed scenarios=6 nativeNetwork=true nativeRenderer=true`，
完整命令成功（39 项任务，14 项执行，5 分 44 秒）。

`MaidBreathNutritionSmoke` 保留原 11 例营养、随机、消费、容器、手部归还与中断回归，
改为核对开始时的真实 `sendTo` 消息：普通为 `[0]`，重启为 `[0,5]`，同 tick 重启为 `[0,0]`，
延迟字段恒为原始 32 tick，加速消费仍在第 16 tick 完成。服务端在真实 FML outbound pipeline 的 codec 前
观察消息、PLAYER 目标及具体观察者，并核对两个整数的序列化往返；仍继续原编解码。
该观察者加入真实世界玩家列表与 `PlayerManager`，但没有客户端 dispatcher，因此这里只证明实际发送入口
和接收者，不能单独当作客户端传输证据；传输和绘制由上述集成客户端六例独立验证。
额外验证 pending、delivered、non-watcher、整数位置严格 192 边界、负坐标 floor，以及开始后才订阅的玩家
在实际世界 tick 下不补收；保留状态包捕获，整个 42 tick 内呼吸路径不再发送旧状态 65，避免双粒子。

`_work/maid-swim-smoke/seed-15-1796328770996/result.txt` 为 `PASS`，日志
`_work/heal-particle-swim.log` 包含 `MAID_SWIM_BREATH_HEAL_RECIPIENT_PASS ... messages=4 wireInts=2`、
`MAID_SWIM_BREATH_NUTRITION_WORLD_PASS ticks=42 consume=32 fastConsume=16 startMessageTick=0 delay=32 ... legacyStatus65=0`、
`MAID_SWIM_BREATH_HEAL_NO_REPLAY_PASS ticks=42 lateWatcherMessage=0 lateWatcherStatus65=0`。
原有 BFS 近侧空气室仍在 14 tick 到达、最低空气 67、生命 20；全部补氧 / 保护停止与归还回归继续通过，
迷宫结果为 `MAID_SWIM_PASS seed=15 ticks=75 minAir=6 ... health=20.0`。
完整命令成功（37 项任务，8 项执行，2 分 33 秒），Spotless、主代码及两种专项 Checkstyle 均通过；
上述两次专项均保存配置缓存，未禁用。另行不带专项 init 脚本运行
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
亦成功（34 项任务均 up-to-date，19 秒），日志为 `_work/heal-particle-final-build.log`。发布 JAR
`build/libs/touhou_little_maid-a670ec1-master+a670ec1cbc-dirty.jar` 已检查包含新消息与客户端调度器，
无 smoke 类；基础与 Java 21 `EntityMaid` 均调用新消息，旧呼吸延迟列表均已移除。
本轮实际覆盖精简专用服和原生无 Angelica 集成客户端；不替代 Angelica 硬件环境、完整 GTNH 整包、
独立双客户端或 Java 17 运行验收，也不作硬件性能结论。

## 233. P3：普通治疗餐粒子的客户端延迟

2026-12-04，JDK 25.0.5.1。接续第 232 节，对齐上游
`entity/task/meal/DefaultMaidHealSelfMeal#onMaidEat`：普通 `HEAL_MEAL` 在开始营养治疗成功时，
立即发送实体 ID 与食物原始使用时长，复用已有 `MaidHealParticleMessage` 及客户端独立延迟。
删除单个服务端 `healMealParticleDelay` 字段和到期状态 65 发送分支；中断不取消、重启不覆盖。
保留 `startMeal` 的规则选择、饰品回调、回调后手持复查、餐食完成回调与实际消费；工作餐和家庭餐的
心形粒子及旧状态 65 的客户端接收兼容分支均未改变。
本切片无新增生产 Minecraft API；重新核对本地 1.7.10 `ItemStack#getMaxItemUseDuration`
（`build/rfg/minecraft-src/java/net/minecraft/item/ItemStack.java:470–472`）仍委托食物原始时长，
接收者和线程 API 沿用第 232 节已核对的实现。

扩展原客户端脚本，新增 `-PhealParticleSource=heal-meal`；默认 `breath` 保持原回归入口，
`baseline/fixed` 仍仅改变标签。普通餐食六例经真实 `startMeal(MAIN_HAND, HEAL_MEAL)`，
再 `stopUsingItem()` 中断；满血例通过公共入口直接开始，不宣称是自动自愈 AI 的自然选择。
沿用真实集成服务器、网络到原生 `EffectRenderer` 的采样、主线程检查和有界服务端暂停。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-heal-particle-smoke.gradle -PclientSmokeNativeJdk=true -PhealParticleSource=heal-meal -PhealParticleCase=baseline runClient --offline --no-problems-report
```

生产代码未修改时，`_work/maid-heal-particle-smoke/heal-meal-baseline-1796330128590/result.txt`
为 `FAIL`。首例为 `source=heal-meal scenario=STALL particles=0 elapsedMs=2231 serverTickDelta=0`，
在应有 7–9 个粒子的真实墙钟期限断言失败；编译及客户端启动成功，故为有效行为基线。
日志 `_work/heal-meal-particle-baseline.log` 正确以 `BUILD FAILED in 5m 50s` 结束。
本机 Angelica / Mesa llvmpipe 的已知启动限制见第 232 节，未重复执行该环境失败。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-heal-particle-smoke.gradle -PclientSmokeNativeJdk=true -PhealParticleSource=heal-meal -PhealParticleCase=fixed spotlessApply build runClient --offline --no-problems-report
```

修复后 `_work/maid-heal-particle-smoke/heal-meal-fixed-1796330494664/result.txt` 为 `PASS`。
`observations.txt` 六例的暂停期间服务端 tick 增量均为 0，且女仆实体 tick 也未推进：

| 场景 | 红色粒子数 | 相对服务端首次开始的实际入渲染器时间 |
| --- | --- | --- |
| 暂停服务器并中断消费 | 9 | 1666–1667ms |
| 同 tick 两次开始 | 16 | 1726–1728ms |
| 间隔约 250ms 两次开始 | 8 + 9 | 1785–1787ms、1979–1980ms 两批 |
| 满血仍开始治疗 | 8 | 1748–1749ms |
| 600ms 时客户端实体死亡但仍注册 | 0 | 到期仍非存活 |
| 600ms 时从客户端世界移除实体 | 0 | 到期实体 ID 不存在 |

断言保持首样本不早于 1400ms、末样本距最后一次开始不晚于 2200ms；间隔例还要求两批各 7–9 个，
两批之间至少 120ms。时间原点是服务端开始前，并非精确的客户端收包时间；间隔例对首批的统一最晚期限
多容许约 250ms，不能将此表宣称为逐包精确延迟测量。首例截图读回使最终检查 elapsed 达 2420ms，
但全部粒子早已在 1666–1667ms 进入渲染器，服务器仍暂停。已实际查看
`screenshots/01-native-heal-particles.png`，确认女仆模型周围可见红色旋涡粒子。
日志 `_work/heal-meal-particle-fixed.log` 含
`source=heal-meal PASS case=fixed scenarios=6 nativeNetwork=true nativeRenderer=true`，
完整命令成功（39 项任务，15 项执行，5 分 16 秒），主代码及客户端专项 Checkstyle 通过，配置缓存正常保存。

服务端在既有 `MaidHomeMealSmoke` 末尾追加普通治疗餐 12 例，仍经真实 `startMeal`，观察生产
`NETWORK` outbound pipeline 的 PLAYER 目标、具体 observer、实体 ID 与原始 delay=32，随后继续
原编解码。覆盖同 tick 两次消息 `[0,0]`、间隔重启 `[0,5]`、中断后保留事件、满血发送、失败抽签、
非食物、零时长、已在使用及饰品换手拒绝；同时检查饰品回调、自定义 HEAL 规则开始 / 完成回调、
消费数量、消费后药效与 after-eat 事件。加速消费为 16 tick，通知仍携带原时长 32。
observer 加入真实 `PlayerManager` 并建立实体 tracker 关系，捕获实际 `S19PacketEntityStatus`，
逐轮检查旧状态 65 为零。这里每个探针的 42 次为手工驱动原生实体 `onUpdate()`，不是 42 次世界 tick；
observer 没有真实客户端 dispatcher，也未独立断言发送 future 成功，因此 outbound 证据只证明
发送入口、目标和参数，客户端传输与墙钟行为由上述集成客户端六例独立证明。
HOME 脚本在每次执行前删除旧 `result.txt`，避免配置缓存重用目录时误读历史 PASS。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-home-meal-smoke.gradle -PhomeMealSmokeNativeJdk=true -PhomeMealSeed=16 spotlessApply build runServer --offline --no-problems-report
```

`_work/maid-home-meal-smoke/seed-16-1796330744975/result.txt` 为 `PASS`，日志
`_work/heal-meal-home-regression.log` 含 `MAID_HEAL_MEAL_SERVER_PASS cases=12 manualEntityTicks=42`
及 `MAID_HOME_MEAL_PASS checks=5127 eatEvents=13`，其中普通消费 32 tick、加速 16 tick、
重启消息 `[0,5]`、同 tick 消息 `[0,0]`、`legacyStatus65=0` 均实际通过。
原 HOME 的恢复 / 容量 / 取消 / 变更手持、容器与药效、自定义餐食、进行中 NBT、死亡与墓碑、
零食柜及野餐整套回归继续通过。完整命令成功（37 项任务，6 项执行，1 分 51 秒），
主代码及 HOME 专项 Checkstyle 通过，配置缓存正常保存。

发布 JAR `build/libs/touhou_little_maid-18d1e88-master+18d1e88971-dirty.jar` 已检查包含生产消息与
客户端调度器，无 smoke 类或两种专项 source set 的类；`javap -p -c` 及
`javap --multi-release 21 -p -c` 确认基础与 Java 21 `EntityMaid#startDefaultMeal` 均调用
新消息，旧 `healMealParticleDelay` 字段均已移除。
本轮为精简 Java 25 专用服与无 Angelica 的原生集成客户端验证，`*NativeJdk=true` 为本地夹具编译
选择，不构成 Java 8 API 或 Java 17 运行证明；不替代完整 GTNH 整包、Angelica 硬件环境或独立双客户端验收。

另行运行不带专项 init 脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
亦成功（34 项任务均 up-to-date，15 秒），日志 `_work/heal-meal-final-build.log`。
全部命令保留配置缓存，未增加禁用参数；本轮未改动共用调度器或呼吸入口，未重复第 232 节已通过的
呼吸 / 游泳专项，普通餐食新增的客户端和服务端边界由本节直接覆盖。

## 234. P3：挤奶目标的完整路径可达性

2026-12-04，JDK 25.0.5.1。核对上游
`entity/ai/brain/task/MaidMilkTask#start`，其在家园 / 存活 / 成年牛过滤后调用
`EntityMaid#canPathReach(Entity)`，后者为 `createPath(entity, 0)` 且要求 `path.canReach()`。
已经小于挤奶距离的目标也先做同样检查，不能仅因距离小于两格就绕过可达性。

本地 Forge 1.7.10 源码中，`PathFinder.java:142–150` 会在未到目标时返回到最近节点的部分路径；
`PathEntity#getFinalPathPoint` 在长度为零时返回 null（41–44），`isDestinationSame` 仅比较 x/z，
不能当作完整可达性。`getPathToEntityLiving` 的目标 x/z 还会减去女仆宽度的一半后 floor
（`PathFinder.java:86`），直接与牛所在格比较会误拒绝非中心位置目标。
因此本切片采用整数目标格的 `getPathToXYZ` 查询，末点必须精确匹配三轴。
已核对 `PathNavigate.java:118–120`、`World.java:3671–3685`、`PathFinder.java:49–51`：
整数坐标重载先加 0.5，再减女仆固定宽度 0.6 的一半，最终正好得到请求的整数格；
`MaidNavigate.completePath` 和游泳路径也采用该目标格。三轴均先用 `MathHelper.floor_double`，
避免负坐标和原生 y 强转的截断问题；不改变共用导航的安装 / 更新方式。

新增 `scripts/maid-milk-reachability-smoke.gradle` 与独立 `MaidMilkReachabilitySmoke`。
`baseline/fixed` 只改变标签，目录在执行时生成时间戳，配置缓存不能误读旧 PASS。
主场景通过真实 `setTask(TaskMilk.ID)`、DAY 日程、Brain 感知与 WORK goal 注册运行，
25 个真实世界 tick 等待落地和感知后，确认近牛成年 / 可见 / 在家园范围内、排序在先，
且原生路径非空但只到高台下；远牛位于 `(38.1,80,32.1)`，要求其整数目标格完整可达。
行动后不传送女仆、不手动执行主 goal、不替换导航；只清除无关随机走动与牛自身 AI，保留核心安全行为。
主场景有 240 世界 tick 期限，成功要求真正走到远牛严格两格内，并只将一个空桶换成一个奶桶。
另一只坐下女仆使用真实传感器记忆，以独立 `shouldExecute()` 检查全为不可达目标时拒绝启动；
该检查不混称为世界调度结果。夹具未覆盖负坐标或两个可达候选之间的最近选择。

最初两次生产代码未改的运行在夹具几何前提失败，不能作为生产行为失败基线：
`baseline-seed-0-1796331908408/` 在第 25 tick 得到 null 路径；加入诊断后的
`baseline-seed-0-1796332182709/` 确认实体均在预定位置、脚下为石块、range=16，但近远两条路径都为空。
实际 Hodgepodge 2.7.206 的 `preventLoadingChunksWhenPathfinding=true`；已用其 dev JAR 的
`javap -p -c` 核对 `chunkloading.pathfinding.MixinPathNavigate#checkExist`，XYZ 查询检查
`range+8`、实体查询检查 `range+16` 的整个 `World.checkChunksExist` 搜索框，缺区块时直接返回 null。
夹具原外圈缺少 chunk 0 / -1，保持原配置补齐外围区块后再做行为基线；修复后的非中心目标路线可能经过
`z≈31.5`，其搜索框也涉及 z=-1 区块，因此最终夹具覆盖 `x=-1..6,z=-1..4`，以两张票各强加载
24 个区块，避免超过 Forge 默认单票 25 个区块限制。开始前和行走中均显式检查完整搜索框，结束时释放两票。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-reachability-smoke.gradle -PmilkReachSmokeNativeJdk=true -PmilkReachCase=baseline -PmilkReachSeed=0 spotlessApply build runServer --offline --no-problems-report
```

补齐区块后的有效行为基线 `_work/maid-milk-reachability-smoke/baseline-seed-0-1796332478022/`
为 `FAIL`。近牛与远牛距离平方分别为 29.0 / 57.92；近牛的非空部分路径终点为 `(33,80,34)`，
目标为 `(34,83,34)`，远牛完整终点和目标均为 `(38,80,32)`，所有感知 / 可见 / 家园前提通过。
原注册任务第 3 tick 的首路径仍指向高台下；第 240 世界 tick 时停在约 `(33.62,80,34.57)`，
空桶仍为 1、奶桶为 0，在“近处不可达牛不能阻塞较远可达牛”断言失败。日志
`_work/milk-reachability-baseline-loaded.log` 为 `BUILD FAILED in 1m 38s`，构建和 Checkstyle
已完成（37 项任务，5 项执行），这是行为失败而非启动或几何准备失败。

生产修复仅在 `EntityAIMaidMilk#findCow` 原有最近距离比较后增加私有可达性查询：
按牛的整数脚底目标格调用真实 `getPathToXYZ`，拒绝 null / 空路径及三轴末点不匹配的部分路径。
不安装查询路径，不改原任务更新、桶交换、严格两格距离或其他目标筛选；最近候选比较保持原样。
旧 `MaidBrainSmoke#checkMilkReachBoundary` 原先位于地板外的 `(70.5,80,70.5)`，在 spawn 后立即
查询目标而未落地。该静态边界夹具改放到实际地板和完整搜索框内的 `(40.5,80,40.5)`，
用原生 `moveEntity(0,-0.1,0)` 与石板碰撞并断言 `onGround`，仍按 2.2 / 2.0 / 1.9 格检验原边界，
不为夹具加入生产近距豁免；这一步是独立的碰撞准备，不宣称推进了世界 tick。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-reachability-smoke.gradle -PmilkReachSmokeNativeJdk=true -PmilkReachCase=fixed -PmilkReachSeed=0 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-milk-reachability-smoke/fixed-seed-0-1796332816415/result.txt` 为 `PASS`。
相同近远几何和真实 Brain 前提通过，首个实际追踪路径在第 3 tick 指向远牛的原生 entity 路径末点
`(37,80,31)`，与可达性查询的完整目标格 `(38,80,32)` 区分开；后续仍使用原有实体跟踪导航。
`WORLD_PASS ticks=21 worldTickDelta=21 entityTickDelta=21`，女仆实际走到约 `(36.82,80,31.68)`，
距远牛平方距离约 1.8045、严格小于 4，距高台牛仍不能挤奶；`milk=1 bucket=0`，仅交换一个桶。
`ONLY_UNREACHABLE_PASS` 的路径末点 `(67,80,34)` 不等于目标 `(68,83,34)`，独立启动检查为 false，
仍保留 `bucket=1 milk=0`。日志 `_work/milk-reachability-fixed.log` 含
`PASS registeredTask=true actualWorldTicks=true nativeNavigation=true scenarios=2`，完整命令成功
（37 项任务，15 项执行，3 分 19 秒），主代码及新专项 Checkstyle 通过，配置缓存正常保存。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=17 spotlessApply build runServer --offline --no-problems-report
```

`_work/maid-brain-smoke/seed-17-1796332947595/result.txt` 为 `PASS`，日志
`_work/milk-reachability-brain.log` 含 `MAID_BRAIN_MILK_REACH_PASS far=2.2 exact=2.0 near=1.9`、
剪毛边界、跟随停止距离、伤害和任务退出标记，以及
`MAID_BRAIN_SERIAL_PASS seed=17 coreTicks=1280 workResets=21`。
原餐食、日程、低氧脱险、战斗、骑乘、死亡守恒和各任务退出流程整套继续通过；
完整命令成功（37 项任务，3 项执行，2 分 37 秒），主代码及 Brain 专项 Checkstyle 通过。
本轮使用新的 seed=17 配置与运行目录，未依赖原 seed=0 目录的历史 PASS。

另行运行不带专项 init 脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，19 秒），日志 `_work/milk-reachability-final-build.log`。
全部命令保留配置缓存，未增加禁用参数。发布 JAR
`build/libs/touhou_little_maid-ae8d04f-master+ae8d04fd35-dirty.jar` 无 smoke / 专项类；
`javap -p -c` 及 `javap --multi-release 21 -p -c` 确认基础与 Java 21 `EntityAIMaidMilk`
均从候选比较调用新 helper，内含三轴 floor、真实 `getPathToXYZ`、末点查询及精确三轴比较。
本轮覆盖默认 Hodgepodge 的精简 Java 25 专用服，`milkReachSmokeNativeJdk=true` 只选择本地夹具
source/target 8 编译，不构成独立 Java 8 API 或 Java 17 运行证明，也不替代完整 GTNH 整包验收。

## 235. P3：挤奶目标的死亡过渡

2026-12-04，JDK 25.0.5.1。接续第 234 节，核对上游
`entity/ai/brain/task/MaidMilkTask#start` 的 `Entity::isAlive` 过滤。
本地 Forge 1.7.10 `EntityLivingBase#isEntityAlive`（本地源码 1110–1112 行）要求
`!isDead && getHealth() > 0`；`attackEntityFrom` 在生命归零时调用 `onDeath`，
后者设置的是 `EntityLivingBase.dead`，并未立即设置 `Entity.isDead`。
`onEntityUpdate` 的死亡分支调用 `onDeathUpdate`，到 `deathTime == 20` 才 `setDead()`
（305–307、356–377、980–1003 行）。这些均为实际 1.7.10 API，无需新增兼容层。

本端 Brain 每 20 tick 重建 `NEARBY_LIVING` 时虽已排除非存活实体，但快照中的实体引用仍会
在两次感知之间死亡。仅在选点时检查 `cow.isDead` 会接受这段死亡过渡中的牛；已有
`continueExecuting()` 的存活检查也不能补救首次执行：原生 `EntityAITasks#onUpdateTasks`
在一次扫描的 `shouldExecute()` 成功后，直接调用 `startExecuting()` 和 `updateTask()`，
不先调用该新目标的 `continueExecuting()`（84–88、114、125 行）。

新增 `scripts/maid-milk-liveness-smoke.gradle` 与独立 `MaidMilkLivenessSmoke`。
`baseline/fixed` 仅改变标签，每次执行均新建时间戳目录。保留第 234 节的默认 Hodgepodge
配置、两张各 24 区块强加载票及完整 `range+16` 搜索框检查。主场景的近牛距女仆 1.6 格，
远牛位于 `(38.1,80,32.1)`；两者均先通过真实成年 / 家园 / 可见 / 完整路径检查。
女仆先坐下，经过至少 25 个真实世界 tick 并等到 Brain 原生感知相位为零后，以
`attackEntityFrom(DamageSource.generic,1000)` 致死近牛，确认生命为零、`!isDead`、
`deathTime=0`，然后给一个空桶并解除坐下。未写入 Brain 记忆、死亡字段或替换导航，
未手动调用主目标的启动 / 更新方法；只移除无关随机走动与牛自身 AI，保留核心安全行为。

首次实际导航或立即产奶时，要求 Brain 快照仍与致死时是同一对象，且尸体仍处于
`0 < deathTime < 20 && !isDead` 的原生窗口，避免等待下一次感知后碰巧成功。
新选点必须在死亡窗口内指向远活牛的原生 entity 路径终点；最终成功还要求真正行走、
进入远牛严格两格内，且仅将一个空桶换成一个奶桶。准备阶段最多 64 tick，行动最多 240 tick。
另一只坐下女仆的真实快照仅含本地牛，同样经伤害致死后独立调用 `shouldExecute()`，
记录是否拒绝并立即 reset，不推进目标；这是单独的入口契约检查，不混称世界调度验收。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-liveness-smoke.gradle -PmilkLivenessSmokeNativeJdk=true -PmilkLivenessCase=baseline -PmilkLivenessSeed=0 spotlessApply build runServer --offline --no-problems-report
```

生产代码未改时，`_work/maid-milk-liveness-smoke/baseline-seed-0-1796333956094/result.txt`
为 `FAIL`。近远距离平方分别为 2.56 / 57.92，完整目标格路径分别到 `(32,80,32)` /
`(38,80,32)`，所有感知及几何前提均通过。真实伤害后为 `health=0, isDead=false,
alive=false, deathTime=0, sameSnapshot=true`；第 3 世界 tick 已出现奶桶，近牛仍
`deathTime=3 && !isDead`，快照相同、远牛距离平方仍为 57.92，在“死亡牛不能在活牛范围外
产奶”断言失败。独立 only-dying 入口探针同时记录 `started=true`。日志
`_work/milk-liveness-baseline.log` 为 `BUILD FAILED in 3m 55s`（37 项任务，19 项执行），
主代码 / 新专项编译、Checkstyle 和完整 `build` 均已完成，失败来自真实任务行为。

生产修正仅将 `EntityAIMaidMilk#findCow` 的 `cow.isDead` 替换为
`!cow.isEntityAlive()`，在感知快照与实际选点之间重新核对生命状态。
最近比较、可达性、家园 / 成年 / 可见过滤、原导航与严格两格距离、桶交换和继续执行检查均保持。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-liveness-smoke.gradle -PmilkLivenessSmokeNativeJdk=true -PmilkLivenessCase=fixed -PmilkLivenessSeed=0 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-milk-liveness-smoke/fixed-seed-0-1796334210012/result.txt` 为 `PASS`。
相同感知及几何前提通过，`FIRST_WORLD_PATH tick=3 endpoint=37,80,31 deathTime=3
sameSnapshot=true`，证明未等待感知刷新或尸体移除便选中了远活牛。
第 22 世界 tick 才得到奶桶，远牛距离平方约 2.50186；近牛此时已由原生死亡计时自然移除
（`deathTime=20, isDead=true, sameSnapshot=false`），并非在到达前从尸体产奶。
`WORLD_PASS ticks=22 worldTickDelta=22 entityTickDelta=22 milk=1 bucket=0`，
女仆实际位置约 `(36.54,80,31.86)`；独立入口记录为 `ONLY_DYING_PASS started=false`。
日志 `_work/milk-liveness-fixed.log` 含
`PASS registeredTask=true actualWorldTicks=true nativeNavigation=true realDeath=true scenarios=2`，
完整命令成功（37 项任务，14 项执行，3 分 6 秒），主代码及新专项 Checkstyle 通过，配置缓存正常保存。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-reachability-smoke.gradle -PmilkReachSmokeNativeJdk=true -PmilkReachCase=fixed -PmilkReachSeed=1 spotlessApply build runServer --offline --no-problems-report
```

可达性回归 `_work/maid-milk-reachability-smoke/fixed-seed-1-1796334316854/result.txt`
为 `PASS`，近处高台牛仍不会阻塞远处活牛，实际世界 / 实体 tick 各 21，严格范围内仅交换一桶；
`ONLY_UNREACHABLE_PASS` 的独立入口契约继续拒绝。日志 `_work/milk-liveness-reachability.log`
为 `BUILD SUCCESSFUL in 1m 36s`（37 项任务，3 项执行），未复用第 234 节的旧结果。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=18 spotlessApply build runServer --offline --no-problems-report
```

完整 Brain 回归 `_work/maid-brain-smoke/seed-18-1796334446082/result.txt` 为 `PASS`。
日志 `_work/milk-liveness-brain.log` 含 `MAID_BRAIN_MILK_REACH_PASS far=2.2 exact=2.0 near=1.9`、
剪毛及跟随边界、伤害与所有任务退出标记、`MAID_DEATH_INVENTORY_PASS cases=4`、
`MAID_TOMBSTONE_HEIGHT_PASS cases=2 lower=5 upper=256` 和
`MAID_BRAIN_SERIAL_PASS seed=18 coreTicks=1280 workResets=21`，原串行套件整套完成。
完整命令成功（37 项任务，3 项执行，2 分 54 秒），主代码及 Brain Checkstyle 通过；
使用新的 seed=18 运行目录，未复用第 234 节的 seed=17 结果。

另行执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，19 秒），日志 `_work/milk-liveness-final-build.log`。
所有命令保留配置缓存，未增加禁用参数。

发布 JAR `build/libs/touhou_little_maid-10d8ebe-master+10d8ebe196-dirty.jar` 已检查无 smoke 类。
`javap -p -c` 和 `javap --multi-release 21 -p -c` 证实基础与 Java 21 的
`EntityAIMaidMilk#findCow` 都调用 `func_70089_S()`，不再读 `field_70128_L`。
本地 `mcp-srg.srg:11669` 已核实前者映射到 `EntityLivingBase#isEntityAlive`；
完整反汇编保留在 `_work/milk-liveness-jar-base.txt` / `milk-liveness-jar-21.txt`。
JAR 在本切片提交前构建，文件名中的 `10d8ebe` 是前一提交版本，不代表新增提交已包含同名构建。

本轮专项为一个真实世界任务场景及一个独立入口契约，验证默认 Hodgepodge 的精简 Java 25
专用服。`milkLivenessSmokeNativeJdk=true` 仅是本地 source/target 8 编译选择，不是独立
Java 8 API 或 Java 17 运行证明；不替代客户端、完整 GTNH 整包或 1.20 上游运行时对照验收。

## 236. P3：方块食物的操作交替与结束

2026-12-04，JDK 25.0.5.1。核对上游 `MaidStealEdibleMoveBlockTask#start`：
无动作记忆或上次为 `TRY_PLACE` 时，本次为 `TRY_STEAL`；上次为 `TRY_STEAL` 且当前有
可放物品时，本次为 `TRY_PLACE`，即使找不到放置点也不在同次搜索回退偷吃；没有可放物品则
继续 `TRY_STEAL`。状态在开始搜索时切换，不是仅在消费 / 放置成功时切换。
`MaidStealEdibleUseTask#handle` 在匹配实现的一次消费或放置调用后清目标及行走记忆，
不论回调成功与否均结束该匹配分支，成功才挥手；消费成功另尝试好感奖励，放置不直接接续消费。

上游 `MaidCheckRateTask#checkExtraStartConditions` 每次允许搜索先设置
`900 + random(900)`，失败搜索保留 900–1799 的计数；成功选点经 `MaidMoveToBlockTask`
调用被覆盖的 `setNextCheckTickCount`，强制改为 900。
计数在适用活动中、目标及行走记忆均为空时的检查才递减，并非绝对 `ticksExisted+900`。
IDLE / WORK 各自有一个 move task 计数器，动作记忆则由两者共享。
上游 move / use 和默认蛋糕实现均不以三分钟好感冷却禁止操作；该冷却仅由
`FavorabilityManager#apply` 限制奖励，本端 `recordEdibleBlock` 已有同样的限频入口。

已核对本地 1.7.10 源码：`EntityAITasks#onUpdateTasks` 每 3 tick 扫描新目标，
但每 tick 更新执行中的目标（64–85、120–125 行），不能在 `shouldExecute()` 中简单减一而
把 900 扩成约 2700 个世界 tick。`PathNavigate#getPathToXYZ / setPath / noPath /
clearPathEntity` 分别见 118–120、153、275–285 行；`EntityLivingBase#getRNG / swingItem`
见 418、1322 行。方块及 metadata 读取 / 写入沿用原生 `World` API（379、568、598 行），
不引入 1.20 的坐标、方块状态、库存或 Brain 类。

新增正式专项 `scripts/maid-edible-lifecycle-smoke.gradle` 和
`src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidEdibleLifecycleSmoke.java`。
四只探针均使用真实 WorldServer / 实体 tick、构造器注册的唯一食物目标及原生导航，
没有手动调用 `shouldExecute/updateTask` 或替换导航；只移除无关 Ambient 漫步。
56 个区块用三张各不超过 24 区块的票保持搜索及 Hodgepodge 的额外寻路边界加载。
初始远处自定义食物必须观察到实际路径和位移；另一探针使用原生蛋糕及空零食柜。
另两个扩展分别返回 `consume=false`、`placeAsFood=false`，验证匹配回调后的单次结束。
脚本的 `baseline/fixed` 仅为运行标签，两者断言相同，运行目录在执行时新建。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-lifecycle-smoke.gradle -PedibleLifecycleSmokeNativeJdk=true -PedibleLifecycleCase=baseline -PedibleLifecycleSeed=0 spotlessApply build runServer --offline --no-problems-report
```

修改生产前的有效失败基线为
`_work/maid-edible-lifecycle-smoke/baseline-seed-0-1796335847481/result.txt=FAIL`，
日志 `_work/edible-lifecycle-baseline.log`。ALTERNATING 在第 3 tick 先放置，
第 4 tick 紧接消费；CONSUME_FALSE 在第 3 tick 同次搜索先 PLACE 后 STEAL；
CAKE 第 3 tick 放下后 metadata 不再保持 0，并启动了消费奖励冷却。
夹具收集违规至第 20 tick 后统一失败，证明原先优先放置、同次回退及链吃偏差。
该命令已完成完整 build、主代码及新专项 Checkstyle，最终因运行时行为断言失败
（37 项任务，19 项执行，3 分 41 秒）；不作为成功验收。
后续另补三项失败重试实际间隔及至少一项超过 920 的联合断言，防止固定 900 也通过范围检查；
上述失败基线已证明其他原始偏差，不为这个覆盖补强重复运行。

生产实现将 `TRY_STEAL/TRY_PLACE` 放入共享的类型化运行时 Brain 记忆，不新增 NBT；
一个原生目标通过 EnumMap 保留 IDLE / WORK 各自计数，并由 `onLivingUpdate`
在服务端存活 tick、Brain 更新后和原生 AI 前推进同一注册实例。
仅适用活动、无食物目标、无导航路径时递减，正计数减到 0 的当 tick 仍禁止搜索；
原生每三 tick 启动扫描允许额外最多两个 tick 延迟。允许搜索先随机设 900–1799，
成功选点覆盖为 900；reset 不清计数或动作记忆。匹配操作成功 / false 后均清本地目标、
缓存路径、槽位及导航；移除仅针对奖励冷却的行为门禁，奖励仍经 `recordEdibleBlock` 限频。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-lifecycle-smoke.gradle -PedibleLifecycleSmokeNativeJdk=true -PedibleLifecycleCase=fixed -PedibleLifecycleSeed=0 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-edible-lifecycle-smoke/fixed-seed-0-1796336357081/result.txt=PASS`，
日志 `_work/edible-lifecycle-fixed.log`，整条命令成功（37 项任务，14 项执行，5 分 45 秒），
主代码及新专项 Checkstyle 均通过，配置缓存正常保存。
ALTERNATING 在第 3 tick 得到原生路径、第 10 tick 到达远处食物并成功偷吃；
坐下暂停 60 个实际世界 tick，第 70 tick 站起，随后操作回调为
`[STEAL, PLACE, STEAL, PLACE] @ [10,972,1875,1878]`。
两个 WORK 回调间隔分别为 962（含暂停）和 903，落在本场景的 960–980、900–920 窗口；
这是操作回调间的世界 tick 观测，不是精确逐次选点调用的 900 次计数测量。
第 1875 tick 仅此女仆由 WORK 切到 IDLE，第 1878 tick 即按共享动作记忆放置，
证明 IDLE 首次计数独立；本专项没有再次返回 WORK，旧 WORK 剩余值保留另由 EnumMap/reset 代码审查确认。
前三次操作仍在 3600 tick 奖励冷却内进行，全部四次操作合计仅首次获得 2 点好感。

CAKE 第 3 tick 初次空搜偷吃，第 1506 tick 放置，metadata 持续为 0 至后续 20 tick，
没有接续消费或启动消费奖励冷却。PLACE_FALSE 第 1797 tick 单次放置回调 false，
目标 / 导航立即结束，20 tick 后仍无第二次回调，原物品不变。
CONSUME_FALSE 搜索为 `[STEAL,PLACE,STEAL] @ [3,906,2700]`，消费回调仅在 3、2700，
中间找不到放置点也不回退偷吃；false 不改方块或奖励。
三项失败搜索实际重试间隔为 `cake=1503 placeFalse=1794 consumeFalse=1794`，
均在允许窗口且大于成功窗口，联合断言能拒绝全部固定 900 的错误实现。
`WORLD_PASS worldTickDelta=2720 entityTicks=true nativeNavigation=true customCallbacks=true probes=4`，
每只女仆的实际实体 tick 增量也与世界 tick 一致。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=19 spotlessApply build runServer --offline --no-problems-report
```

完整 Brain 回归 `_work/maid-brain-smoke/seed-19-1796336625047/result.txt=PASS`，
日志 `_work/edible-lifecycle-brain.log`。包含挤奶 / 剪毛严格范围、跟随停止边界、伤害、
全部任务退出、四项死亡库存和两个墓碑高度边界，最终
`MAID_BRAIN_SERIAL_PASS seed=19 coreTicks=1280 workResets=21`。
命令成功（37 项任务，8 项执行，3 分 44 秒），主代码及 Brain Checkstyle 通过，
配置缓存正常保存，没有复用上一切片 seed=18 的结果。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-home-meal-smoke.gradle -PhomeMealSmokeNativeJdk=true -PhomeMealSeed=236 spotlessApply build runServer --offline --no-problems-report
```

相邻餐食回归 `_work/maid-home-meal-smoke/seed-236-1796336877974/result.txt=PASS`，
日志 `_work/edible-lifecycle-home-meal.log` 包含
`MAID_HOME_MEAL_PASS checks=5127 eatEvents=13` 和
`MAID_HEAL_MEAL_SERVER_PASS cases=12 manualEntityTicks=42`，确认家园餐及治疗餐服务端既有契约未回归。
治疗餐部分沿用该夹具的手动实体 tick，不能代替本节生命周期的实际世界 tick 证据或客户端粒子验收。
命令成功（37 项任务，3 项执行，1 分 32 秒），主代码及餐食专项 Checkstyle 通过，配置缓存正常保存。

另行执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，21 秒），日志 `_work/edible-lifecycle-final-build.log`。
本节命令均保留配置缓存，未使用禁用参数。已读取主代码、生命周期、Brain、餐食四份
Checkstyle XML，均无 error 节点。

发布 JAR `build/libs/touhou_little_maid-5f6cdc4-master+5f6cdc4e59-dirty.jar` 已检查没有 smoke 类。
新的 `EntityAIMaidEdible` / `MaidEdibleBlockAction` 位于基础目录，`EntityMaid` 同时有基础及
`META-INF/versions/21` 覆盖类。`javap -p -c` 与 `javap --multi-release 21 -p -c`
均确认运行时选择的食物 AI 有 EnumMap 计数、`900 + nextInt(900)`、成功覆盖 900 及共享动作记忆，
女仆类的 `onLivingUpdate` 和任务注册均访问同一 `edibleBlockAI` 字段。
反汇编保留在 `_work/edible-lifecycle-jar-base.txt` / `_work/edible-lifecycle-jar-21.txt`。
此 JAR 在本切片提交前构建，文件名的 `5f6cdc4` 是前一提交版本。

本切片保留双手优先可用库存、到达重新扫描物品 / 实现、两格交互距离及家园 / 工作点
环形搜索差距，均列为独立 TODO。这里只验证匹配实现被调用后的单次结束，
不据此声称上游所有没有匹配实现的失效分支都立即清目标。
精简 Java 25 专用服和 `edibleLifecycleSmokeNativeJdk=true` 的 source/target 8 编译
不构成独立 Java 8 API、Java 17 运行、客户端或完整 GTNH 整包验收。

## 237. P3：方块食物的可用库存及到达复查

2026-12-04，JDK 25.0.5.1。上一切片 `95a5a53` 已验证操作交替及计时；
本节对齐上游 `MaidStealEdibleMoveBlockTask#start`、`#shouldMoveTo` 与
`MaidStealEdibleUseTask#start/handle` 的选择及到达契约，保留搜索几何和默认放置扩展独立 TODO。
上游 `EntityMaid#getAvailableInv(true)` 将双手置于当前可用背包之前；
选点寻找首个可放物品后，按所有注册实现的 `shouldPlaceTo` 查找位置，不把位置实现与物品实现绑定。
到达时重新读取当前动作记忆；STEAL 按当前目标方块状态重扫全部实现，PLACE 按当前可用物品
及实现顺序重扫 `canPlaceAsFood`，不绑定选点时的槽位或实现，也不额外要求新物品重新通过
`shouldPlaceTo`。第一个匹配的回调即使返回 false 也结束；若动作记忆缺失，或完全没有
匹配物品 / 实现，则保留目标等待，不以失败匹配提前结束或改为下一候选。

本端库存物理顺序为 `0 MAIN_HAND → 1 OFF_HAND → [6,getAvailableBackpackIndex())`，
排除 2–5 护甲和当前容量以外的槽。已核 `MaidInventory#getStackInSlot`、
`findHand/findItem/findBackpackItem`（67–99 行）及 `decrStackSize`（130–146 行）；
前者已有正确可用顺序，但 predicate 不带 slotIndex，不能直接承接可放回调。
`EntityMaid#getAvailableBackpackIndex` 将背包上限约束在 6–42（1360–1363 行），
`swingItem` 调用主手 `swingHand(0)`（1535–1536 行），匹配上游不论物品来自哪只手均挥主手。
女仆副手属于自有库存，`compat/backhand/BackhandCompat` 的接口仅用于 EntityPlayer。
当前方块及 metadata 继续使用 1.7.10 `World#getBlock/getBlockMetadata`（379、568 行），
导航继续使用 `PathNavigate#noPath/clearPathEntity`（275、283 行），不引入 1.20 库存或手部 API。

新增正式专项 `scripts/maid-edible-inventory-smoke.gradle` 与
`src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidEdibleInventorySmoke.java`，
共 14 个隔离探针，63 区块用三张 24/24/15 的票保持 Hodgepodge 完整寻路边界加载。
主流程使用真实 WorldServer / 实体 tick、生产注册目标及原生导航，未手动推进目标生命周期或替换导航；
`continueExecuting()` 只用于读取目标是否保留的断言。
PLACE 类探针在坐下准备期间预置上次动作为 `TRY_STEAL`，只隔离当前切片的放置库存契约；
首次交替仍以第 236 节为准。行走中干预须先看到原生路径、实际位移平方大于 0.16 且仍在交互范围外。
主手 / 副手 / 背包使用不同 token，同时核对 handler、物理槽、逐槽数量及实际方块结果；
护甲 2–5 和容量外 41 槽的 token 经实际 NBT 往返后仍须存在，排除空槽假通过。
等待类探针在范围内持续检查至少 12 个世界 tick 的零回调及目标保留，恢复后六 tick 内必须操作；
整个场景硬上限 200 tick，不能等下一轮 900 搜索碰巧通过，违规收集到 120 tick 统一失败。
脚本 baseline/fixed 仅为标签，执行时新建目录，PASS 前先检查全部违规和实际世界 / 实体 tick 一致性。

本端扩展回调继续使用物理槽索引，不能把上游 CombinedInvWrapper 的虚拟索引直接用于扣物。
专项使用固定 small_backpack 容量，不声称覆盖行走中换背包容量或独立零 stackSize 探针；
生产选择仍需每次读取当前容量并显式跳过 null / 非正数量。
换物是夹具主动移走 A 并给副手 B 的外部干预，不是物品来源守恒测试。
ACTION_WAIT 的自定义 B 放置有意允许覆盖原 A 方块，BRIDGE 有意允许不能放该物品的 B 提供位置、
再由 A 执行放置；它们验证扩展回调契约，不代替原版物品放置规则验收。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-inventory-smoke.gradle -PedibleInventorySmokeNativeJdk=true -PedibleInventoryCase=baseline -PedibleInventorySeed=0 spotlessApply build runServer --offline --no-problems-report
```

生产仍为 `95a5a53` 时的有效基线为
`_work/maid-edible-inventory-smoke/baseline-seed-0-1796338063825/result.txt=FAIL`，
日志 `_work/edible-inventory-baseline.log`。MAIN_PRIORITY 第 3 tick 选择了背包 C / 6 槽，
OFF_PRIORITY 选择背包 A / 6 槽；ONLY_MAIN / ONLY_OFF 没有执行。
五个远目标在第 3 tick 出现原生路径，第 4 tick 实际位移平方约 0.181、距目标平方约 14 后干预；
SWAP_ITEM / SWAP_BLOCK 到达后没有新实现回调。
PLACE_WAIT / CONSUME_WAIT 第 11 tick 进入范围后提前丢目标，第 23 tick 恢复物品 / 方块后不再执行；
ACTION_WAIT 擦除动作后仍于第 12 tick 通过旧 A 消费并奖励 2 点，明确区别于等待当前动作。
跨实现提供放置点的 BRIDGE 没有操作。EXCLUDED_SLOTS 的实际容量为 18，
2–5 和 41 槽经 NBT 往返存物的排除前提通过。
夹具在第 120 个世界 tick 汇总行为断言失败；完整 build、主代码及新专项 Checkstyle 已完成，
最终命令因运行时契约失败（37 项任务，19 项执行，3 分 52 秒），不作为成功验收。

生产目标现只保存目标存在标记、坐标和路径，移除选点 handler / slot / placing 缓存。
`tickSearchCooldown/shouldExecute/continueExecuting` 均用目标存在标记，
保证到达无匹配等待期间不倒计时或重新选点。选点和到达都按双手及当前背包上限遍历，
扩展收到本端实际物理槽；位置搜索只用 `shouldPlaceTo`。到达按当前共享动作分派，
重新选择当前物品或方块对应的首个实现，匹配一次后结束；动作缺失或完全无匹配时留在当前目标。
仍按当前 block 和 metadata 读取，但本专项扩展只区分 Block，不独立证明 metadata 变化匹配。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-inventory-smoke.gradle -PedibleInventorySmokeNativeJdk=true -PedibleInventoryCase=fixed -PedibleInventorySeed=0 spotlessApply build runServer --offline --no-problems-report
```

修复后 `_work/maid-edible-inventory-smoke/fixed-seed-0-1796338420711/result.txt=PASS`，
日志 `_work/edible-inventory-fixed.log`，整条命令成功（37 项任务，13 项执行，3 分 19 秒），
主代码及库存专项 Checkstyle 通过，配置缓存正常保存。
MAIN_PRIORITY / OFF_PRIORITY 分别使用 A / 0 与 B / 1，ONLY_MAIN / ONLY_OFF 同样成功，
BACKPACK_PRIORITY 使用 A / 6；以上均第 3 tick 操作，逐槽数量和实际方块结果一致。
五个远目标第 3 tick 出现原生路径、第 4 tick 位移平方约 0.181 时干预；
SWAP_ITEM 第 12 tick 使用当前 B / 1 放置，SWAP_BLOCK 第 12 tick 消费当前 B 方块并奖励 7 点。
PLACE_WAIT / CONSUME_WAIT / ACTION_WAIT 第 11 tick 到达，持续 12 个世界 tick 无回调且保留目标，
第 23 tick 恢复后均第 24 tick 操作；ACTION_WAIT 从已擦除动作转成当前 PLACE，未消费旧 A。
两个 FIRST_FALSE 只调用一次首个 A，不落到 FALLBACK 或后续物品，清目标 / 导航且无奖励。
BRIDGE 由不能放当前物品的 B 提供位置，再由 A / 6 放置；EXCLUDED_SLOTS 的全部存物保持不变。
最终 `WORLD_PASS worldTickDelta=80 actualEntityTicks=true probes=14`，
每只女仆实际实体 tick 增量与世界 tick 一致。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-lifecycle-smoke.gradle -PedibleLifecycleSmokeNativeJdk=true -PedibleLifecycleCase=fixed -PedibleLifecycleSeed=0 spotlessApply build runServer --offline --no-problems-report
```

相邻生命周期回归 `_work/maid-edible-lifecycle-smoke/fixed-seed-0-1796338731782/result.txt=PASS`，
日志 `_work/edible-inventory-lifecycle.log`。命令成功（37 项任务，8 项执行，5 分 18 秒），
主代码及生命周期 Checkstyle 通过，配置缓存正常保存。
实际 `WORLD_PASS worldTickDelta=2720 entityTicks=true nativeNavigation=true customCallbacks=true probes=4`；
操作序列仍为 `[STEAL,PLACE,STEAL,PLACE] @ [10,972,1875,1878]`，暂停 60 tick，
成功操作的 WORK 间隔 962 / 903，失败重试间隔 1503 / 1794 / 1794，蛋糕放置后不链吃。
该运行使用本节新生产代码，未复用第 236 节的 PASS。

发布 JAR `build/libs/touhou_little_maid-95a5a53-master+95a5a535ea-dirty.jar` 未含 smoke 类。
`EntityAIMaidEdible` 位于基础目录，没有同名多版本覆盖；基础及 `--multi-release 21`
反汇编均有 `hasTarget`、当前动作分派、双手优先跳槽和到达重读容量 / 库存 / 方块的路径，
见 `_work/edible-inventory-jar-base.txt` / `_work/edible-inventory-jar-21.txt`。
文件名沿用提交前 `95a5a53`；这不是独立 Java 17 运行验收。
已读取主代码、库存和生命周期三份 Checkstyle XML，均无 error 节点。
另行执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，17 秒），日志 `_work/edible-inventory-final-build.log`。
本节命令均保留配置缓存，未使用禁用参数。
精简 Java 25 专用服验证及 `edibleInventorySmokeNativeJdk=true` 的 source/target 8 编译
不构成独立 Java 8 API、Java 17 运行、客户端或完整 GTNH 整包验收。

## 238. P3：方块食物的默认放置扩展

2026-12-04，JDK 25.0.5.1。本切片对照上游 `api/block/IMaidEdibleBlock#placeAsFood`
及 `entity/passive/EntityMaid#placeItemBlock`，补充继承默认回调的扩展路径。
上游先从当前可用库存的实际槽提取一件，再把提取栈传给通用 helper；传入的待检测 stack
不代替实际槽，失败不退还。helper 仅接受 BlockItem，使用主手、UP 和目标上表面中心命中点。

上一轮只读审查缺少 1.20 放置上下文证据。本轮从 Mojang 官方版本清单获取并校验
1.20.1 [client.jar](https://piston-data.mojang.com/v1/objects/0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838/client.jar)
及[官方映射](https://piston-data.mojang.com/v1/objects/6c48521eed01fe2e8ecdadbd5ae348415f3c47da/client.txt)，
SHA1 分别为 `0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838`、
`6c48521eed01fe2e8ecdadbd5ae348415f3c47da`。`_work/placement-1.20.1/placement-javap.txt`
中 `cih` / `cij` / `cds` 分别是 BlockPlaceContext / UseOnContext / BlockItem。
字节码确认点击位置可替换时沿用原格，否则按点击面偏移一次；UP 即上移一格。
世界命中点保留原目标 `(x+.5,y+1,z+.5)`，上移后的局部 hitY 为 0。
空玩家的水平方向返回 `ha.c=NORTH`，rotation 返回 0；最近视线方向方法直接使用玩家，
没有独立的 null fallback，不能为其虚构默认竖直方向。
同时读取上游锁定的 [Forge 47.2.0 userdev](https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.2.0/forge-1.20.1-47.2.0-userdev.jar)
中的补丁：BlockItem 改动为敏感声音与注册代理，没有改变上述结果；两个 context 没有补丁。
下载和反汇编均仅在 `_work/`，不纳入提交或依赖。

1.7.10 API 已按本地 `build/rfg/minecraft-src/java` 核对：`ItemBlock#onItemUse`
有原生 replaceable / side 偏移，但依赖非 null 玩家，且 `placeBlockAt` 失败后仍可能返回 true。
`World#canPlaceEntityOnSide` 检查可替换性、`Block#canReplace` 和实体碰撞；碰撞传 null Entity，
不能把女仆作为排除对象。元数据依次经过 `ItemBlock#getMetadata`、`Block#onBlockPlaced`，
再动态调用 `ItemBlock#placeBlockAt`；其布尔结果不能根据最终方块或扣物量重新解释。
实际提取栈的 NBT 透传放置 hook；1.7.10 基类没有通用 BlockStateTag / BlockEntityTag 合并，
不把 1.20 标签格式当作本端方块格式。

空玩家不能直接传给旧放置回调：原版南瓜、楼梯、箱子、熔炉及本端多个方块读取 placer，
会产生 NPE。适配在当前 WorldServer 创建不入世界、不经 FakePlayerFactory 缓存的临时代理，
使用独立固定 profile，既不借主人 UUID，也不借女仆 UUID / 朝向。yaw=180 表示 NORTH，
但旧回调直接读到的是 180，不能同时提供上游的 rotation=0；代理是玩家也不等于 null 身份。
代理位于目标南侧 4.5 格，防止旧活塞回调的近身高低位置判断引入任意竖直朝向；
这不证明上游本就缺少 null fallback 的最近视线方法与本端活塞完全等价。
例如本端模型切换器会在玩家 placer 下恢复物品数据并设置该 profile 的 owner，
此身份分支的差异仍须作为兼容边界保留，不声称所有第三方玩家敏感回调都与 1.20 空玩家相同。

1.7.10 的半砖合并和叠雪位于 ItemSlab / ItemSnow 的 `onItemUse`，通用低层 hook 会漏掉它们。
因此仅原版注册的石半砖、木半砖、雪层且精确原版类使用原始坐标、UP、`(.5,1,.5)`
调用原生方法。该原生代码只有写入成功才消耗传入栈，但合并失败可能仍返回 true，
此特例以原生返回值及分离栈的实际消耗共同判定，失败直接返回，不追加第二次通用尝试。
其他 ItemBlock 的动态 `placeBlockAt` 仍原样采用布尔，不按最终方块或数量重新判断。
层物品原生分支直接修改世界，不经通用 by/post 回调；雪层碰撞使用旧 metadata 的旧版形状，
不据此宣称等同 1.20 新状态碰撞。该服务端路径也不额外调用玩家 `tryPlaceItemIntoWorld`
的 Forge PlaceEvent / 快照回滚链；上游调用的是 BlockItem.place，而非完整玩家用物入口。

固定种子 0 的旧基线 `_work/maid-edible-default-smoke/baseline-seed-0-1796340797990/result.txt`
为 `FAIL`：19 个 API 场景有 26 项违例，三个实际导航探针均走到目标但没有默认放置 hook。
修复后运行：
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-default-smoke.gradle -PedibleDefaultSmokeNativeJdk=true -PedibleDefaultCase=fixed -PedibleDefaultSeed=0 spotlessApply build runServer --offline --no-problems-report`
成功（37 项任务，1 分 35 秒）；`checkstyleMaidEdibleDefaultRegression` 无 error，
`_work/maid-edible-default-smoke/fixed-seed-0-1796341640407/result.txt=PASS`。
22 个 API 场景、0 项违例，覆盖真实 ItemBlock metadata / NBT hook、空 / 非正数量、非法高度、
可替换与偏移、占用与实体碰撞、扩展 hook 返回值、半砖 / 雪层合并及碰撞失败、命名箱子 TileEntity。
三条原生导航分别从物理槽 0 / 1 / 6 到达并在第 14 tick 完成放置；实际世界耗时 26 tick。
该夹具的直接默认 API 矩阵由 END tick 调用，不计为生产 AI 生命周期；导航探针才走生产目标和真实实体 tick。

之后另行执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务，21 秒），配置缓存正常保存。提交前构建 JAR
`build/libs/touhou_little_maid-5e3cad8-master+5e3cad830c-dirty.jar` 含 `MaidBlockPlacement`，
不含 smoke 类；降级 JAR 根目录该类为 Java 8 major version 52，编译目录原类为 Java 25 major version 69。
这是 JDK 25 精简服务端验证；夹具的 `source/target 8` 兼容编译不构成独立 Java 8 API、Java 17 运行、
客户端或完整 GTNH 整包验收。

## 239. P3：方块食物的两格交互距离

2026-12-04，JDK 25.0.5.1。本切片对照上游 `MaidStealEdibleUseTask(2)`：IDLE 与 WORK
均用目标方块中心位置计算完整 3D 平方距离，大于 4 才继续寻路等待；小于等于 4 即可交互。
已核对本地 1.7.10 `Entity#getDistanceSq(double,double,double)`，其实现是三个坐标差的平方和，
因此生产 goal 共用的阈值从 1.5 格（2.25）改为 2 格（4.0）。

新增 `scripts/maid-edible-range-smoke.gradle` 与
`src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidEdibleRangeSmoke.java`。
固定种子 0 的两个真实 `EntityMaid` 通过正式 goal 的选点、启动、更新和继续条件，位于真实
服务端世界并执行扩展消费回调。近距探针到方块中心的平方距离为 3.3125，处于旧半径之外、
新半径之内；验证不启动寻路、回调恰好一次且目标方块被移除。远距探针平方距离为 7.8125；
验证目标保留、消费回调尚未触发，且正式 goal 设置了通向目标附近的原生导航路径。

夹具服务器须启用 `spawn-animals`：本地 `WorldServer#updateEntityWithOptionalForce` 会在该项
关闭时直接标记 `EntityAnimal` 为死亡，而女仆继承自 `EntityAnimal`。自然刷怪规则仍关闭。
初次编译的地板断言误用了不存在的 `Probe.x`，随后改为按女仆实际坐标检查地面。初始夹具也曾在
坐姿时预检查一条近距目标实际不会使用的导航路径；最终只检查正式 goal 启动远距目标后产生的路径。

运行命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-range-smoke.gradle -PedibleRangeSmokeNativeJdk=true -PedibleRangeCase=fixed -PedibleRangeSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，6 项执行，1 分 13 秒），最终结果为
`_work/maid-edible-range-smoke/fixed-seed-0-1796346306740/result.txt=PASS`；观察记录显示
`WITHIN_TWO` 一次消费、`BEYOND_TWO` 零次消费并保留原生导航，最终
`WORLD_PASS nativeWorld=true productionGoal=true probes=2`。烟雾测试使用 JDK 25 专用服，
`edibleRangeSmokeNativeJdk=true` 的 source/target 8 编译不构成独立 Java 8 API、Java 17 运行、
客户端或完整 GTNH 整包验收。

随后单独运行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，18 秒），日志为 `_work/edible-range-final-build.log`。
`checkstyleMaidEdibleRangeRegression` XML 无 error；构建 JAR 中有 `EntityAIMaidEdible`，没有
`MaidEdibleRangeSmoke`。JAR 基础类常量确认 `REACH_SQUARED = 4.0d`。

## 240. P3：方块食物搜索中心

2026-12-04，JDK 25.0.5.1。上游 `MaidMoveToBlockTask#getWorkSearchPos` 在 home restriction 存在时，
优先沿用仍处于当前限制区内的 `currentWorkPos`，否则返回限制中心；无 restriction 时使用女仆的
`blockPosition()`。本地 Forge 1.7.10 `EntityCreature` 反编译源码确认有 `hasHome()`、
`getHomePosition()` 与 `isWithinHomeDistance(int, int, int)`。生产 `EntityAIMaidEdible` 的放置和偷取
扫描共用该选择规则，并将成功目标按 `MaidActivity` 分别缓存；完整搜索失败只清理当前活动的缓存。

新增 `scripts/maid-edible-search-center-smoke.gradle` 和
`src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidEdibleSearchCenterSmoke.java`。
固定种子 0 的 1.7.10 服务端实际创建女仆及 home restriction，并调用注册的生产 edible goal。
六个探针通过：限制中心首次搜索、同一 WORK 活动复用缓存位置、WORK 缓存不影响 IDLE、切回 WORK 后保留
WORK 自己的缓存、缓存目标离开新 home 限制后退回新中心、关闭 home 后退回女仆方块坐标。
活动切换探针设置服务端世界时间，显式调用生产 `updateHomeRestriction()` 与 `MaidBrain.tick()`，
然后检查实际活动和 home 中心；目标选择仍通过生产 goal 并核对原生导航路径。
日志 `_work/maid-edible-search-center-smoke/fixed-seed-0-1796349100578/result.txt=PASS`，
记录 `WORLD_PASS nativeWorld=true productionGoal=true centerCases=6`。

运行命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-search-center-smoke.gradle -PmaidEdibleSearchCenterSmokeNativeJdk=true -PmaidEdibleSearchCenterCase=fixed -PmaidEdibleSearchCenterSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，14 项执行，23 项 up-to-date，4 分 3 秒），专项 Checkstyle 与 `build` 均通过。
搜索范围边界及方形环遍历顺序没有由此专项覆盖，仍是独立上游差距。夹具使用 JDK 25 专用服，
smoke 源码 `source/target 8` 编译不构成独立 Java 8 API、Java 17 运行、客户端或完整 GTNH 整包验收。

随后单独执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，16 秒）。Checkstyle 报告
`build/reports/checkstyle/maidEdibleSearchCenterRegression.xml` 没有 error；构建 JAR
`touhou_little_maid-45c9d49-master+45c9d49fbe-dirty.jar` 含 `EntityAIMaidEdible`，没有 smoke 类。

## 241. P3：方块食物的水平搜索范围与限制过滤

2026-12-04，JDK 25.0.5.1。上游 `MaidMoveToBlockTask#getHorizontalSearchRange` 读取
`(int) maid.getRestrictRadius()`，`MaidStealEdibleMoveBlockTask` 再将其封顶为 5；搜索循环条件为
`i < searchRange`，因此范围 5 的最大水平偏移是 4 格。上游也在调用 edible `shouldMoveTo` 前检查
home restriction。本端使用 1.7.10 `EntityCreature#func_110174_bM()` 读取 home 半径，无 home 时取现有
`GeneralConfig.maidNonHomeRange`；两种 edible 扫描都按圈数裁剪并在 predicate 前执行
`isWithinHomeDistance` 过滤。`setTarget` 中的范围校验仍保留，用于验证路径目标。

扩展 `MaidEdibleSearchCenterSmoke` 的 `range` 场景，固定种子 0 在真实服务端调用生产 goal。五项断言通过：
半径 3 的工作 home 成功选中偏移 2 的缓存点；home 外但仍处于缓存扫描窗内的偏移 2 候选不会触发 predicate；
另一个仍处于 home 区内但距缓存 4 格的候选不会触发 predicate；non-home 半径 8 被 cap 后跳过偏移 5，
并接受偏移 4，目标由原生导航选中。

范围专项命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-search-center-smoke.gradle -PmaidEdibleSearchCenterSmokeNativeJdk=true -PmaidEdibleSearchCenterCase=range -PmaidEdibleSearchCenterSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，19 项执行，18 项 up-to-date，3 分 59 秒）；结果为
`_work/maid-edible-search-center-smoke/range-seed-0-1796350904602/result.txt=PASS`，日志记录
`WORLD_PASS nativeWorld=true productionGoal=true rangeCases=5`。随后用同一命令将 case 改为 `fixed`，
原有六个搜索中心探针也通过：37 项任务，6 项执行，31 项 up-to-date，3 分；结果为
`_work/maid-edible-search-center-smoke/fixed-seed-0-1796351108697/result.txt=PASS`。

专项中的 `source/target 8` 编译不证明独立 Java 8 API 或 Java 17 运行。上游竖直搜索范围和方形环遍历顺序
与本端仍有差异，作为后续独立切片保留；上述专项仅验证水平范围与 restriction predicate 顺序。

随后独立运行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，19 秒）。`build/reports/checkstyle/maidEdibleSearchCenterRegression.xml`
没有 error；JAR `touhou_little_maid-a03f7f1-master+a03f7f1a4a-dirty.jar` 含生产
`EntityAIMaidEdible`，不含 `MaidEdibleSearchCenterSmoke`。

## 242. P3：方块食物的垂直搜索层

2026-12-04，JDK 25.0.5.1。对照上游 `MaidStealEdibleMoveBlockTask` 的构造参数 `verticalSearchRange=2`
与 `MaidMoveToBlockTask#searchForDestination`：`verticalSearchStart` 默认 0，循环序列为
`0、+1、-1、+2、-2`，候选坐标为 `centerY + y - 1`。所以实际扫描层按检查顺序是搜索中心的
`-1、0、-2、+1、-3`，共 5 层。本端原先固定扫描 `-4..+4`，共 9 层；生产代码现用同一候选偏移序列。
横向 x/z 仍包在 y 循环外，因此跨位置的整体遍历优先级和上游水平方形环仍是待办差距。

此改动没有引入新 Forge 调用。核对目标构建生成的 1.7.10 源码
`build/rfg/minecraft-src/java/net/minecraft/entity/EntityCreature.java`，确认既有的
`isWithinHomeDistance(int,int,int)`、`getHomePosition()`、`func_110174_bM()` 与 `hasHome()` 均存在；
`World#blockExists/getBlock/getBlockMetadata` 也存在于相邻的 `World.java`。扫描仍用这些已核实 API。

扩展 `MaidEdibleSearchCenterSmoke` 的真实服务端 `range` 场景。新增四个垂直探针：中心上方 2 格被跳过，
上方 1 格被接受；相对已缓存工作点下方 3 格被接受，下方 4 格被跳过。home 半径设为 12，确保越界探针
不会先被 restriction 过滤。首轮夹具把新 home 点误当成搜索中心，实际目标缓存仍在限制区内并被上游逻辑复用；
随后按当前缓存点重设边界探针并通过。既有五个水平范围探针也在同次运行通过，共 9 项。

运行命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-search-center-smoke.gradle -PmaidEdibleSearchCenterSmokeNativeJdk=true -PmaidEdibleSearchCenterCase=range -PmaidEdibleSearchCenterSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，6 项执行、31 项 up-to-date，1 分 48 秒）；完整 `build` 成功，真实服务端结果为
`_work/maid-edible-search-center-smoke/range-seed-0-1796352610345/result.txt=PASS`，观察日志含
`WORLD_PASS nativeWorld=true productionGoal=true rangeCases=9`。专项 Checkstyle 报告
`build/reports/checkstyle/maidEdibleSearchCenterRegression.xml` 无 error。构建 JAR 含
`EntityAIMaidEdible`，不含 `MaidEdibleSearchCenterSmoke`。

专项使用 JDK 25 服务端；`source/target 8` 编译不证明独立 Java 8 API 或 Java 17 运行，也不代表客户端和完整
GTNH 整包验收。

## 243. P3：方块食物的候选遍历顺序

2026-12-04，JDK 25.0.5.1。按上游 `MaidMoveToBlockTask#searchForDestination` 对齐 edible 候选优先级：
先扫描当前垂直层，再从中心到外围逐个扫描方形环；环内 x/z 按上游 `0、+1、-1、+2、-2…` 的规则遍历，
跳过环内部已经扫描过的位置。本端放置和偷取扫描共用 `visitSearchPositions`，仍保留先检查已加载方块、
再检查 home restriction、最后调用 edible predicate 与目标可达性检查的顺序。此切片只重排已有整数坐标，
复用第 242 节核实的 Forge 1.7.10 API，没有引入 1.20 的位置或 Brain API。

新增 `MaidEdibleSearchCenterSmoke` 的 `order` 场景，在同一真实服务端生产 goal 上验证三种竞争目标。
女仆位于 `(60.75,80,24.5)`，所有目标都在两格交互距离内；专项依次核对 predicate 选点、正式
`startExecuting/updateTask` 和消费回调坐标：

- 搜索中心 `(60,80,24)` 时，下层第一圈 `(61,79,24)` 先于上层中心 `(60,81,24)`。
- 缓存中心 `(61,79,24)` 时，同层中心 `(61,79,24)` 先于第一圈 `(60,79,24)`。
- 同一缓存中心下，同层第一圈正 x `(62,79,24)` 先于负 x `(60,79,24)`。

运行命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-search-center-smoke.gradle -PmaidEdibleSearchCenterSmokeNativeJdk=true -PmaidEdibleSearchCenterCase=order -PmaidEdibleSearchCenterSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，7 项执行、30 项 up-to-date，3 分 48 秒），包含完整 `build` 与专项 Checkstyle。
结果为 `_work/maid-edible-search-center-smoke/order-seed-0-1796354078722/result.txt=PASS`，观察记录含
`WORLD_PASS nativeWorld=true productionGoal=true orderCases=3`。Gradle 日志为
`_work/edible-order-validation.log`。

随后同一专项命令将 case 改为 `range`，原有 9 项水平 / 垂直范围探针也全部通过：37 项任务，4 项执行、
33 项 up-to-date，1 分 57 秒；结果为
`_work/maid-edible-search-center-smoke/range-seed-0-1796354226615/result.txt=PASS`，日志为
`_work/edible-order-range-validation.log`。再单独执行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，23 秒），日志 `_work/edible-order-final-build.log`。
生产及专项 Checkstyle XML 无 error；JAR `touhou_little_maid-d391aa8-master+d391aa8b84-dirty.jar`
含 `EntityAIMaidEdible` 与内部 visitor，不含 smoke 类。

上述专项验证目标选择与实际消费优先级；z 方向环内顺序已与上游代码逐行核对，未单独实测。
可达性仍使用本端原生导航而非上游 `MaidPathFindingBFS`，非 home 模式的 owner 8 格距离校验仍待对齐。
专项使用 JDK 25 服务端，不构成 Java 17 运行、客户端或完整 GTNH 整包验收。

## 244. P3：方块食物的主人距离校验

2026-12-04，JDK 25.0.5.1。对齐上游 `MaidMoveToBlockTask#checkOwnerPos`：home 模式直接放行；
非 home 模式必须解析到主人，并且候选方块中心到主人脚底位置的三维距离严格小于 8 格。
校验位于 edible predicate 与路径检查之后、目标和活动缓存写入之前，两种食物动作共用该入口。
本地反编译的 Forge 1.7.10 `EntityTameable#getOwner` 返回 `EntityLivingBase`，通过
`World#func_152378_a(UUID)` 查询 `world.playerEntities`；`Entity#getDistanceSq(double,double,double)`
使用 `posX/posY/posZ` 三轴平方和，不使用眼高。

扩展 `MaidEdibleSearchCenterSmoke` 的 `owner` 场景，目标固定为 `(54,80,24)`，女仆位于
`(53.75,80,24.5)`。夹具使用临时 FakePlayer 提供真实 UUID 主人解析，仅在同一个服务端 tick 的
同步探针调用期间加入世界玩家列表，正常或异常结束都会先移除，避免其参与下一次世界 tick。
七项探针检查：非 home 且 UUID 主人不在世界时拒绝；距方块中心恰好 8 格拒绝；
平方距离 `60.0625` 接受（同时区分误用方块角点）；8 格外拒绝；水平距离 7、垂直距离 4，
三维平方距离 65 时拒绝；home 下主人远离 100 格仍接受；home 下主人缺席仍接受。
每项均确认 edible predicate 已命中，接受项还检查生产 goal 的启动与继续状态；本专项不执行消费。
既有 `fixed` / `range` 的 non-home 探针同步补入距离内的主人，保留原先的搜索中心和范围断言。

运行命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-search-center-smoke.gradle -PmaidEdibleSearchCenterSmokeNativeJdk=true -PmaidEdibleSearchCenterCase=owner -PmaidEdibleSearchCenterSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，19 项执行、18 项 up-to-date，8 分 18 秒），包含完整 `build` 与专项 Checkstyle。
结果为 `_work/maid-edible-search-center-smoke/owner-seed-0-1796355395388/result.txt=PASS`，观察记录含
`WORLD_PASS nativeWorld=true productionGoal=true ownerCases=7`；Gradle 日志为
`_work/edible-owner-validation.log`。

同一命令将 case 改为 `fixed`，原有六项搜索中心探针通过（37 项任务，4 项执行、33 项 up-to-date，
1 分 29 秒）。结果为 `_work/maid-edible-search-center-smoke/fixed-seed-0-1796355545038/result.txt=PASS`，
日志 `_work/edible-owner-fixed-validation.log`。

再将 case 改为 `range`，原有九项水平 / 垂直范围探针通过（37 项任务，1 项执行、36 项 up-to-date，
1 分 27 秒）。结果为 `_work/maid-edible-search-center-smoke/range-seed-0-1796355655322/result.txt=PASS`，
日志 `_work/edible-owner-range-validation.log`。

随后单独运行不带专项脚本的
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，20 秒），日志 `_work/edible-owner-final-build.log`。
生产及专项 Checkstyle XML 无 error；发布 JAR
`touhou_little_maid-4f21a33-master+4f21a33b8c-dirty.jar` 含 `EntityAIMaidEdible`，不含 smoke 类。

上游共享可达性 BFS 仍是独立待办。本专项使用 JDK 25 服务端；smoke 的 `source/target 8` 编译不证明
独立 Java 8 API 或 Java 17 运行，也不代表客户端和完整 GTNH 整包验收。

## 245. P3：方块食物的陆地共享可达性图

2026-12-04，JDK 25.0.5.1。上游 `MaidMoveToBlockTask` 在一次搜索中共享 `MaidPathFindingBFS`，
`MaidStealEdibleMoveBlockTask#checkPathReach` 检查目标周围 `3×3×3` 查询点，每点接受其本身或上方
一格已访问节点。本端原先在两格交互范围内直接接受目标，远处则逐候选检查原生路径尾点。

新增 `MaidPathFindingBFS` 复用 Forge 1.7.10 `PathFinder` 的邻接枚举：本地反编译源码确认
`findPathOptions(Entity,PathPoint,PathPoint,PathPoint,float)` 和 `pathOptions` 为 private，
通过 `PathFinderAccessor` Mixin 桥接，不修改原生寻路规则。生成 refmap 确认映射到
`func_75860_b` / `field_75864_d`。`PathPoint` 坐标、`getMaxSafePointTries()`、
`World#checkChunksExist`、`getActualHeight()` 及原生碰撞体积取整均已对照实际 1.7.10 源码。
外层 BFS 按 home / 女仆中心、当前任务搜索半径的水平圆柱及上下各 7 格裁剪，无额外访问次数上限。
原生邻接的目标球形距离裁剪被解除；节点读取前检查完整四邻碰撞体积、头顶与安全落差列所在区块。
现有门 / 栅栏门 / 梯子补路邻居抽出后与原生邻居共用，原补路器的顺序、成本及 special 标记保留。

生产 edible 搜索每次创建新图，放置与偷取的所有候选共用队列和已访问集合。近距离也必须通过图查询；
队列耗尽不会清除已访问节点。通过 BFS 的陆地目标不再由旧的原生路径尾点 `±1` 检查否决。
此图只决定选点，实际移动仍调用现有导航；BFS 可达而目标原生路线为空时的动作层重试是独立差距。
水下仍使用已有三维导航及旧的逐候选检查，水下共享图和 1.20 节点评估器的完整等价仍待后续对齐。

新增 `scripts/maid-edible-reachability-smoke.gradle` 与 `MaidEdibleReachabilitySmoke`。
固定种子 0 的真实服务端中，女仆位于 `(60.65,80,24.5)`，困于内宽一格、内部两格高的石室；
外部食物位于 `(62,80,24)`，三维距离平方 `3.6725`。旧实现基线 `build` 通过，实际专项在
`sealed nearby food is rejected despite interaction distance` 断言失败：
`_work/maid-edible-reachability-smoke/fixed-seed-0-1796356371091/result.txt=FAIL`，
日志 `_work/edible-reachability-baseline.log`（37 项任务，19 项执行，4 分 49 秒）。

修复专项包含四项：封闭石室拒绝近距隔墙目标且不消费；先遇到不可达候选、耗尽 BFS 后仍能复用起点
访问记录选择并消费后来的可达候选；打开石室后同一外部食物被消费；远处高位目标通过邻域可达性、
启动原生路线并在到达前保留目标等待。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true -PmaidEdibleReachabilityCase=fixed -PmaidEdibleReachabilitySeed=0 spotlessApply build runServer --offline --no-problems-report
```

修复命令成功（37 项任务，15 项执行、22 项 up-to-date，4 分 54 秒），完整 `build` 和真实服务端专项通过。
结果为 `_work/maid-edible-reachability-smoke/fixed-seed-0-1796356916729/result.txt=PASS`，观察记录含
`WORLD_PASS nativeWorld=true productionGoal=true reachabilityCases=4`；远处高位目标的原生路线终点为
`(63,80,24)`。日志 `_work/edible-reachability-validation.log`。

范围回归首轮在旧夹具的 `small home range includes the second block from its center` 断言失败：
女仆仍位于 home 中心 7 格外，而 home 半径已缩为 3；上游 BFS 起点虽被记录，其四邻都在圆柱外，
因此也不能扩展到目标。保留这一情况为新增“home 外 BFS 拒绝”断言，再将女仆移到限制区内继续原有
九项扫描边界断言；没有放宽生产 BFS 边界。首轮日志 `_work/edible-bfs-range-validation.log`，
结果为 `_work/maid-edible-search-center-smoke/range-seed-0-1796357133154/result.txt=FAIL`。

修正夹具后的 `range` 命令（同第 244 节、case=range）通过十项探针，包含原有九项边界与新增的
home 外 BFS 边界；37 项任务，6 项执行、31 项 up-to-date，1 分 34 秒。结果为
`_work/maid-edible-search-center-smoke/range-seed-0-1796357303204/result.txt=PASS`，日志
`_work/edible-bfs-range-validation-2.log`。下界目标 `(53,78,24)` 的接收也覆盖可达脚点高于目标两格时的
`above()` 查询语义。

相同搜索中心命令的 `fixed` 六项回归通过（37 项任务，1 项执行、36 项 up-to-date，1 分 34 秒），
结果为 `_work/maid-edible-search-center-smoke/fixed-seed-0-1796357422427/result.txt=PASS`，日志
`_work/edible-bfs-center-validation.log`。`owner` 七项回归通过（37 项任务，1 项执行、36 项 up-to-date，
1 分 51 秒），结果为 `_work/maid-edible-search-center-smoke/owner-seed-0-1796357606348/result.txt=PASS`，
日志 `_work/edible-bfs-owner-validation.log`。

库存 / 回调回归使用既有十四项探针，确认真实世界 tick、原生导航、到达时重新匹配 handler 与当前库存，
以及放置 / 消费成功和失败回调的奖励边界：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-inventory-smoke.gradle -PedibleInventorySmokeNativeJdk=true -PedibleInventoryCase=fixed -PedibleInventorySeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，3 项执行、34 项 up-to-date，1 分 45 秒），结果为
`_work/maid-edible-inventory-smoke/fixed-seed-0-1796357748535/result.txt=PASS`，观察记录含
`WORLD_PASS worldTickDelta=80 actualEntityTicks=true probes=14` 与 `nativeNavigation=true`；日志
`_work/edible-bfs-inventory-validation.log`。

最后单独运行
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，21 秒），日志 `_work/edible-bfs-final-build.log`。生产、可达性、
搜索中心与库存专项 Checkstyle XML 均为零 error；`git diff --check` 通过。发布 JAR
`touhou_little_maid-f403866-master+f403866a56-dirty.jar` 含新 BFS、accessor 和对应原生方法 / 字段的
refmap 映射，不含 smoke 类。

本片专项运行于 JDK 25 专用服务端，不代表 Java 17、客户端和完整 GTNH 整包验收。
专项的 `source/target 8` 编译不构成独立 Java 8 API 兼容性证明。

## 246. P3：女仆默认 64 格寻路范围

2026-12-04，JDK 25.0.5.1。上游 `entity/passive/EntityMaid#createAttributes` 明确设置
`Attributes.FOLLOW_RANGE=64`，注释说明用于最大 64 格寻路。本端遗漏该设置，继承了 1.7.10
`EntityLiving#applyEntityAttributes` 的 16。核对本地反编译源码：该父类已注册
`SharedMonsterAttributes.followRange`，子类须设置其 base value，不能重复注册；
`PathNavigate` 保存该属性实例，并通过 `getAttributeValue()` 获取实际路径搜索范围。
本端战斗目标扫描仍使用任务 / home / non-home 半径，未注册会直接读取此属性的原版目标 AI。

本次调查也修正了第 245 节的后续方向：上游 `MaidBrain` 使用原版 `MoveToTargetSink`，并非无条件
保留空路线目标。对照本地 1.20.1 客户端 JAR 与 Mojang mappings，目标路线为空时，它会尝试一次
`DefaultRandomPos.getPosTowards(10,7,target,π/2)` 的备用路线；仍为空才清 `WALK_TARGET`，
`MaidStealEdibleUseTask` 随后清除两格外的食物目标。该随机回退仍待实现；1.7.10 的
`RandomPositionGenerator` 使用不同的立方体抽样及筛选规则，不能宣称为同分布替代。

新增 `MaidPathRangeSmoke` 与 `scripts/maid-path-range-smoke.gradle`。女仆在 `(60.5,80,24.5)`，
home 中心 `(60,80,24)`、半径 24，食物位于 `(60,80,28)`。横墙位于 `z=25`、
`x=42..78`、`y=80..83`；绕过任一墙端仍在 home 内，但超出以目标为中心的旧 16 格原生寻路球。
夹具先记录属性 / BFS / 原生路线，随后要求完整绕墙路线，以区分可达性与实际移动失败。
八项探针覆盖默认 64 和完整绕墙路线、40 格实体目标路线、默认属性 NBT 往返、自定义 32 往返、
旧 base 16 加持久修饰符 16 得有效值 32 的往返、缺 `Attributes` 列表、仅缺 follow-range 项，
以及注册生产 goal 经原生调度器实际绕墙并消费一次。

Hodgepodge 2.7.206 的当前 JAR 已核对：XYZ 入口检查 `range+8`，实体目标入口检查 `range+16`
的已加载区域。本专项保守加载 210 个区块，既有三个食物夹具相应扩大外围加载区域，保留其生产断言。

`EntityLivingBase` / `SharedMonsterAttributes` 的原生 NBT 读取会恢复保存的 base 和 modifiers。
本片保留该语义：新实体以及没有对应属性条目的 NBT 使用默认 64，已保存的 16、自定义值和修饰符继续
生效。旧 16 无法区分历史默认与用户明确配置，不做无条件覆写，尚未实现版本化迁移。
普通水下目标导航仍有独立的 16 格搜索范围，本片属性修复不证明水下 64 格等价。

运行专项与完整构建：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-path-range-smoke.gradle -PmaidPathRangeSmokeNativeJdk=true -PmaidPathRangeCase=fixed -PmaidPathRangeSeed=0 spotlessApply build runServer --offline --no-problems-report
```

未修改生产属性的基线完成 `build`，随后专项在
`native route reaches the food after the long detour` 断言处预期失败。结果为
`_work/maid-path-range-smoke/fixed-seed-0-1796358898938/result.txt=FAIL`，观察记录明确为
`DETOUR_DIAGNOSTIC range=16.0 bfsReachable=true nativeRoute=null`，不是区块缺失或 BFS 不可达。
日志 `_work/maid-path-range-baseline.log`（37 项任务，19 项执行、18 项 up-to-date，4 分 29 秒）。

设置默认 base 64 后，同命令完整通过（37 项任务，14 项执行、23 项 up-to-date，5 分 2 秒）。
结果为 `_work/maid-path-range-smoke/fixed-seed-0-1796359230109/result.txt=PASS`，日志
`_work/maid-path-range-validation.log`。观察记录为 `range=64.0 bfsReachable=true nativeRoute=61,80,28`，
原生绕墙路径有 42 个节点；女仆真实水平位移最大 `19.46777` 格，在 109 个世界 / 实体 tick 后
消费一次、获得一次奖励并清理路线。`WORLD_PASS` 明确包含
`nativeWorld=true productionGoal=true nativeScheduler=true nativeNavigation=true probes=8`。
40 格实体目标路径终点为 `(100,80,24)`，其余五项 NBT 探针也均通过。

既有陆地可达性专项在扩大已加载范围后通过四项探针（同第 245 节命令，37 项任务，3 项执行、
34 项 up-to-date，1 分 31 秒）。结果为
`_work/maid-edible-reachability-smoke/fixed-seed-0-1796359402926/result.txt=PASS`，日志
`_work/maid-path-range-reachability.log`，观察记录含 `reachabilityCases=4`。

既有库存 / 回调专项（同第 245 节命令）通过十四项探针（37 项任务，3 项执行、34 项 up-to-date，
2 分 7 秒）。结果为 `_work/maid-edible-inventory-smoke/fixed-seed-0-1796359522845/result.txt=PASS`，
日志 `_work/maid-path-range-inventory.log`；观察记录含
`WORLD_PASS worldTickDelta=80 actualEntityTicks=true probes=14` 与 `nativeNavigation=true`。

既有搜索中心专项（同第 244 节命令，case=`fixed`）通过六项探针（37 项任务，6 项执行、
31 项 up-to-date，1 分 41 秒）。结果为
`_work/maid-edible-search-center-smoke/fixed-seed-0-1796359664973/result.txt=PASS`，日志
`_work/maid-path-range-center.log`，观察记录含
`WORLD_PASS nativeWorld=true productionGoal=true centerCases=6`。本片合计通过 32 项服务端探针。

最后单独运行
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务全部 up-to-date，18 秒），日志 `_work/maid-path-range-final-build.log`。生产、
寻路范围、陆地可达性、库存和搜索中心专项的 Checkstyle XML 均为零 error；`git diff --check` 通过。
发布 JAR `touhou_little_maid-b8d7d43-master+b8d7d4329c-dirty.jar` 含 `EntityMaid`、
`MaidPathFindingBFS`，不含 smoke 类。

本片专项运行于 JDK 25 专用服务端，不代表 Java 17、客户端和完整 GTNH 整包验收。
专项的 `source/target 8` 编译不构成独立 Java 8 API 兼容性证明。

## 247. P3：普通水下导航的有效范围与累计路程

2026-12-04，JDK 25.0.5.1。上游 `MaidUnderWaterPathNavigation` / `MaidSelectivePathFinding`
将原版导航的 `maxRange` 原样传给水下及上岸寻路器。本地 1.20.1 客户端 JAR 与 Mojang mappings
确认 `PathNavigation` 在新请求时读取有效 follow-range，构造时按默认范围乘 16 创建节点预算。
原版 `PathFinder` 先检查弹出节点是否命中目标，再以到起点的直线距离严格小于范围决定是否展开；
邻居的 `walkedDistance` 逐边累加 float 欧氏距离，必须严格小于范围。范围不包含节点 malus。
默认预算 1024 的循环在第 1024 次弹出前停止。改变属性或读取 NBT 不会重建该构造预算；
同目标的活动路径也允许继续复用。

Forge 1.7.10 本地反编译的 `PathNavigate#getPathSearchRange()` 已公开读取属性有效值，
`PathPoint#distanceTo()` 使用与 1.20 节点距离相同的 float 运算及平方根，无须新增兼容 API。
本端原先普通水下目标固定为 16 格球形范围，且不限制累计路程；空气出口与海平面回退使用另外的
搜索语义，继续保留各自 16 格边界。

本片普通目标通过 `MaidNavigate` 传入每次新搜索的有效范围，节点独立保存几何累计距离及逐边
`g + distance + malus` 的 float 路径成本，替代把对角移动也计为一步的旧成本。有效弹出节点
最多 1023 个，陈旧队列项不占该预算。空气 BFS 和海平面回退继续使用原步数排序及原有边界，
不使用新增的普通目标成本。旧起点 Y 回归显式使用 16.5 格属性，区分四舍五入后 16 格和旧起点
17 格的路线，避免与新的严格边界冲突；历史记录保持原样。

新增 `MaidSwimRangeSmoke` 与独立脚本，225 个已加载区块覆盖全部起点及原生回退缓存。
13 项探针包含 40 格 XYZ / 实体目标完整 `SwimPath`、63 / 64 默认边界、15 / 16 自定义 base 边界、
31 / 32 修饰符边界、位移 4 格而累计 44 格的绕行、两步 / 三步对角欧氏距离以及真实 40 格游动。
路径检查同时验证类型和终点，拒绝场景不把原生回退或部分路线误判为完整水下路线。
世界探针仅移除竞争 AI goal，保留原生 `EntityLiving` 导航及实际世界 / 实体 tick，使用水下呼吸
效果排除缺氧干扰；它验证原生导航移动，不宣称覆盖某个生产移动 goal。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true -PmaidSwimRangeSeed=0 spotlessApply build runServer --offline --no-problems-report
```

旧生产代码基线完成构建后，专项在首项 40 格完整水下路线断言预期失败：
`_work/maid-swim-range-smoke/seed-0-1796360685907/result.txt=FAIL`，观察记录为
`BASELINE_DIAGNOSTIC range=64.0 path=PathEntity:64,83,24`。这条原版回退路线位于屋顶，
不能替代真正的水下路线。日志 `_work/maid-swim-range-baseline.log`，37 项任务，19 项执行、
18 项 up-to-date，4 分 58 秒。

修复后同命令成功（37 项任务，13 项执行、24 项 up-to-date，4 分 34 秒），完整构建和新专项
13 项探针全部通过。结果为 `_work/maid-swim-range-smoke/seed-0-1796361013556/result.txt=PASS`，
日志 `_work/maid-swim-range-validation.log`。40 格 XYZ / 实体路线各有 40 个节点，实际女仆在
201 个世界 / 实体 tick 内完成 40.0 格位移并停止导航，保持浸水且未受伤；记录含
`WORLD_PASS nativeWorld=true nativeNavigation=true actualEntityTicks=true probes=13`。
绕行累计为 44.0 格，属性 64 接受、32 拒绝；两步对角距离约 2.828 在范围 4 内，三步约 4.243 超出。

既有游泳回归首轮完成构建，随后在 `testBoardingTargetBias` 的旧水目标高通路断言失败：
最低 Y 从旧单位步数成本下的 80 变为 77；干燥上岸目标偏置、46 步目标路线、海平面回退和独立
水面 malus 同长选择断言已通过。首轮日志 `_work/maid-swim-range-regression.log`，目录
`_work/maid-swim-smoke/seed-0-1796361143931/`，37 项任务，6 项执行、31 项 up-to-date，2 分 3 秒。
后续夹具必须比较可行高 / 低通路的实际欧氏距离及上浮成本，以验证路线变化的原因。

修正夹具保留干目标的上浮偏置断言，并分别封堵高 / 低开口，取得同一水目标的竞争路线，独立计算
float 欧氏路程加纯竖直水面上浮惩罚。高道搜索若耗尽既有预算，仅允许使用已经验证的干目标路线中、
到相同水目标的完整可行前缀，不扩大生产预算。比较低道成本小于高道，双开口路线成本不大于独占低道。
独立水面 malus 同长选择断言继续保留，不把任意高通路偏好当作上游要求。

修正夹具后运行：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，6 项执行、31 项 up-to-date，2 分 6 秒），结果为
`_work/maid-swim-smoke/seed-0-1796361588601/result.txt=PASS`，日志 `_work/maid-swim-range-regression-2.log`。
成本探针实测 `waterCost=23.0 lowerCost=23.0 upperCost=24.142134`，高道独立寻路成功，未使用干目标
前缀替代；`landMinY=81 waterMinY=77`。46 步目标、起点及目标取整、水平对角、水面 malus、
空气圆柱边界与超 1024 节点 BFS、海平面回退、熔岩导航门槛、家园 / 侧出口脱险、呼吸消费、
补氧停止、效果 / 饰品保护和粒子接收者回归均通过。真实迷宫脱险为 75 tick、最低空气 6、生命 20。
生产、新范围和既有游泳专项的 Checkstyle XML 均为零 error，`git diff --check` 通过。

独立运行标准命令
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务，2 项执行、32 项 up-to-date，18 秒），日志 `_work/maid-swim-range-final-build.log`。
发布 JAR `touhou_little_maid-3e09bef-master+3e09bef1ca-dirty.jar` 含导航、寻路器及新增节点字段所在类，
不含 smoke 类。

本片仍保留本端启发式、队列及碰撞体积，上游的加权启发式、闭集、完整节点评估与部分路线返回尚未
完全对齐，相同访问上限不证明展开集合相同。专项运行于 JDK 25 专用服务端，不代表 Java 17、客户端
或完整 GTNH 整包验收；`source/target 8` 编译也不构成独立 Java 8 API 兼容性证明。

## 248. P3：普通水下部分路线与原请求身份

2026-12-04，JDK 25.0.5.1。上游 `MaidSelectivePathFinding` /
`MaidUnderWaterBoardingPathFinder` 继承原版 `PathFinder` 的部分路径行为。本地 1.20.1 JAR、
Mojang mappings 与 `javap` 确认：初始化起点及改善邻居时更新最佳节点，按 float 欧氏启发值严格
改善，相等保留首次生成者；上岸启发值另加低于目标的每格 100 偏置。起点队列成本为 h，其他节点
为 g + 1.5h，弹出后关闭且不再改善；默认预算 1024 在第 1024 次有效弹出前停止。
到达状态只在弹出命中目标时成立，预算终止时即使最佳节点坐标等于目标，也仍未到达。
上游 `entity/passive/MaidNavigationManager#switchToNavigation` 要求新路线 `canReach()`，
避免部分水路覆盖已有活动陆地路径。

已核对 Forge 1.7.10 `PathEntity#isSamePath` 可重写，`PathNavigate#setPath` 通过传入路径的该方法
决定是否替换旧对象，且拒绝零节点路线。本端 `SwimPath` 因此保存原请求目标及 reached 标志，
比较身份时包含两者；活动缓存按原请求复用，完成后重新搜索。全封起点返回实际脚底位置的单节点，
下一导航更新即可结束。已有非空移动路线继续省略起点，保留本端航点布局；空气 BFS 与海平面回退
不使用本片的加权启发式或部分结果。

`MaidSwimRangeSmoke` 保留第 247 节范围 / 累计距离检查，追加封墙 XYZ / entity 部分路线、原请求
复用、同节点不同请求与 reached 身份、完成后开墙重试、单起点停止、严格等距选择、预算边界和
陆地导航切换保护。预算用例在已加载区块内构造 1023 步单线蛇形水道、范围设为 1024；最后一次
展开生成目标却不能弹出，验证终点等于目标而 reached=false。食物用例调用实体已注册的生产
`EntityAIMaidEdible`，确认扫描命中四格外食物后，拒绝三格短缺的部分尾点，消费及奖励均为零。
实际世界移动先到墙前 9 格部分终点停留 5 tick，开墙后重新请求原 40 格目标并完成。

旧生产代码基线只运行格式化及专项，不重复完整打包：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true -PmaidSwimRangeSeed=0 spotlessApply runServer --offline --no-problems-report
```

日志 `_work/maid-swim-partial-baseline.log`，5 分 24 秒，24 项任务（10 项执行、14 项 up-to-date）。
前 12 项原范围检查通过，首项封墙断言失败：
`_work/maid-swim-range-smoke/seed-0-1796362618350/result.txt=FAIL`，
`PARTIAL_BASELINE_DIAGNOSTIC requested=64 path=PathEntity:64,83,24`，旧版转向屋顶的陆地路线。

修复后的完整构建、新专项与既有全套游泳回归使用：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true -PmaidSwimRangeSeed=0 spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true -PswimSeed=0 spotlessApply build runServer --offline --no-problems-report
```

本片新专项成功（37 项任务，16 项执行、21 项 up-to-date，4 分 13 秒），完整构建和 27 项探针通过。
日志 `_work/maid-swim-partial-validation.log`，结果
`_work/maid-swim-range-smoke/seed-0-1796362967895/result.txt=PASS`。
预算用例实测 `steps=1023 endpointEqualsGoal=true reached=false`，严格等距保留先生成的 south；
单起点一更新结束且位移零，生产食物筛选确实命中后拒绝，消费 / 奖励均为零。
真实女仆在第 46 tick 到达部分终点、停止 5 tick，开墙后于累计第 207 tick 完成 40.0 格位移，
全程保持浸水及满血，实际世界 / 实体 tick 计数一致。生产和新专项 Checkstyle XML 均为零 error。

既有游泳回归同样成功（37 项任务，6 项执行、31 项 up-to-date，1 分 38 秒），日志
`_work/maid-swim-partial-regression.log`，
`_work/maid-swim-smoke/seed-0-1796363121006/result.txt=PASS`。
旧高通路成本探针改为同时检查 SwimPath 类型及精确末点，避免把部分结果当成完整候选；未完成时
仍只使用原先验证过的干目标路线前缀，不扩大生产预算。范围 / 起点取整 / 对角、水面 malus、
干目标上浮偏置、空气 BFS 与海平面回退、家园 / 侧出口脱险、消费补氧与保护、粒子接收者回归通过；
真实迷宫脱险仍为 75 tick、最低空气 6、生命 20。既有游泳专项 Checkstyle XML 也为零 error。

独立标准命令
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report`
成功（34 项任务均 up-to-date，22 秒），日志 `_work/maid-swim-partial-final-build.log`。
发布 JAR `touhou_little_maid-d140779-master+d140779190-dirty.jar` 含导航、寻路器与新 `TargetResult`
及 `SwimPath` 类，不含 smoke；三份 Checkstyle XML 零 error，`git diff --check` 通过。

本片尚未完整复制上游节点邻接、全部 malus 或同分堆排序，单目标接口按 accuracy 0 工作；相同
预算不证明任意场景下展开集合相同。专项使用 JDK 25 精简专用服务端，不代表 Java 17、客户端或
完整 GTNH 整包验收，`source/target 8` 也不构成独立 Java 8 API 兼容性证明。

## 249. P3：方块食物的水中共享可达性图

2026-12-04，JDK 25.0.5.1。上游 `MaidMoveToBlockTask#getOrCreateArrivalMap` 无条件以当前导航的
节点 evaluator 创建同次搜索共享 BFS，`MaidStealEdibleMoveBlockTask` 对水中和陆地候选均检查
`3×3×3` 邻域；每点还接受其上方一格。第 245 节仅补齐陆地分支，水中原先仍跳过共享图，两格内
又不请求实际路径，因此近距离隔墙食物仍可被接受。本片不把普通水路的部分结果当成图的可达证明。

已对照本地 Forge 1.7.10 源码核实 `PathPoint`、`World#checkChunksExist`、`func_147461_a` 及
`isMaterialInBB`。水中共享图复用现有水下导航的十向合法邻接、实际起点小数位置与扫掠碰撞规则；
陆地继续使用已有原生邻居 / 门梯桥接。BFS 只按任务搜索半径、home / 女仆中心圆柱和上下各 7 格
限制，队列耗尽后的已访问集合仍可查询；普通水路的 follow-range、累计路程与 1024 预算不适用于此图。
实际移动仍通过现有导航，完整上游节点 evaluator 与路线为空后的随机备用点保持独立待办。

专项复用 `MaidEdibleReachabilitySmoke` 的陆地四项，再让同一真实生产女仆进入 Y112 的封顶水室，
保留非居中 X=60.65。追加水下两格内密闭目标拒绝、先遇不可达候选耗尽图后仍从已访问起点命中
后续候选并消费、开墙后消费原近目标三项。只扩展本片必要行为，不追加独立大池或全边界审计。

旧生产代码基线：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true -PmaidEdibleReachabilityCase=fixed -PmaidEdibleReachabilitySeed=0 spotlessApply runServer --offline --no-problems-report
```

陆地四项通过后，新增首项 `sealed underwater food is rejected despite interaction distance` 失败，
日志 `_work/edible-water-bfs-baseline.log`（24 项任务，10 项执行、14 项 up-to-date，3 分 44 秒），
`_work/maid-edible-reachability-smoke/fixed-seed-0-1796364146478/result.txt=FAIL`。
水下食物三维距离平方约 3.6725，仍被旧逻辑接受，证明不是普通水路部分结果修复已经覆盖的场景。

修复后的完整构建及专项：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true -PmaidEdibleReachabilityCase=fixed -PmaidEdibleReachabilitySeed=0 spotlessApply build runServer --offline --no-problems-report
```

命令成功（37 项任务，16 项执行、21 项 up-to-date，3 分 26 秒），完整构建及陆地四项、水下三项
均通过；日志 `_work/edible-water-bfs-validation.log`，
`_work/maid-edible-reachability-smoke/fixed-seed-0-1796364428872/result.txt=PASS`。
水下密闭拒绝保留食物且不奖励，后两项均经真实生产回调消费一次；观察记录含
`WORLD_PASS nativeWorld=true productionGoal=true reachabilityCases=7 landCases=4 waterCases=3`。

共享邻接抽取后的既有水下导航回归：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true -PmaidSwimRangeSeed=0 runServer --offline --no-problems-report
```

命令成功（16 项任务，3 项执行、13 项 up-to-date，3 分 54 秒），27 项探针全部通过；日志
`_work/edible-water-bfs-swim-regression.log`，
`_work/maid-swim-range-smoke/seed-0-1796364698768/result.txt=PASS`。
范围、累计路程、部分路径身份、预算边界与真实 40 格移动均无回归。
完整构建生成 `build/libs/touhou_little_maid-cee9139-master+cee91397f7-dirty.jar`，
含三个生产类而无 smoke 类；生产与食物专项 Checkstyle XML 零 error，`git diff --check` 通过。
本片已完成完整 build，不因切换专项重复打包。验证范围为 JDK 25 精简专用服务端，
不代表 Java 17、客户端或完整 GTNH 整包验收。

## 250. P2 / P6：独立背包附属 JAR 发现与双端契约

2026-12-04，JDK 25.0.5.1。第 173 节通过显式注册及目录 classpath 验证背包契约；本片将夹具
打成独立附属 JAR，只放进隔离实例的 `mods/`，从实际 Forge 发现流程进入公开扩展接口。
默认旧 UI 专项仍可使用目录模式，本片通过显式 `backpackSmokeAddonJar=true` 选择打包模式。

已对照上游 `util/AnnotatedInstanceUtil`、`api/ILittleMaid#addMaidBackpack` 与
`init/registry/CommonRegistry#modApiInit`，并核对本地 Forge 1.7.10 源码
`build/rfg/minecraft-src/java/cpw/mods/fml/` 下的 `JarDiscoverer`、`Loader`、
`FMLPreInitializationEvent`、`ModClassVisitor` 和 `SideTransformer`：JAR 先由 ASM 读取字节及
CLASS 注解，全局扫描表经 preInit 提供；客户端类仅存在于 JAR 中不会被全部实例化。
错误端类加载会被拒绝，客户端专用方法会被剥离；共同入口仍须保留端判断和 `@SideOnly`。

`BackpackExtensionProvider` 为公开无参 `@LittleMaidExtension`，通过真实 postInit 回调注册背包；
JAR 模式禁用旧的手工注册。专用服、客户端和集成服均检查生产扩展列表中唯一 provider、构造一次、
注册一次、直接注册零次，以及 ID / 物品查找返回同一背包。关键类的 `CodeSource` 必须来自当前
隔离 `mods/` 下同一真实 JAR，不能由 smoke 输出目录替代。

本片命令（沿用配置缓存）：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-backpack-extension-smoke.gradle -PbackpackSmokeNativeJdk=true -PbackpackSmokeAddonJar=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-backpack-extension-smoke.gradle -PbackpackSmokeNativeJdk=true -PbackpackSmokeAddonJar=true runClient --offline --no-problems-report
```

脚本每次启动先删除该实例旧 `result.txt`，避免配置缓存复用运行目录时沿用旧 PASS；将同一构建的
`_work/backpack-extension-smoke/package/tlm-backpack-extension-smoke-dev.jar` 复制到实例 `mods/`。
JAR 模式不将 smoke 输出目录加入启动 classpath，不使用 coremod 注入。

首轮日志 `_work/backpack-addon-server-validation.log` 已显示 `Loaded 1 maid extensions`，但夹具
在 `Paths.get(CodeSource URI)` 抛出 `FileSystemNotFoundException`（3 分 52 秒）：
RFB / LaunchWrapper 返回 `jar:` URL，而非普通 `file:` URL。修正为通过 `JarURLConnection`
取得外层 JAR URL，再检查本地普通文件及精确 `mods/` 父目录；没有放宽来源断言，也未修改生产加载器。

修复后的专用服和完整构建成功（38 项任务，7 项执行、31 项 up-to-date，1 分 53 秒），日志
`_work/backpack-addon-server-validation-fixed.log`，
`_work/backpack-extension-smoke/server-1796365678176/result.txt=PASS`。
实际输出 `ADDON_DISCOVERY_PASS side=server instances=1 registrations=1 directRegistrations=0`，
且来源是该实例 `mods/tlm-backpack-extension-smoke-dev.jar`；随后 NBT / 原生 GUI / 旧数据、
拒绝卸下的完整归还、生存 / 创造合并边界、三种死亡回收和真实实体 tick 全部通过。

客户端专项成功（20 项任务，1 项执行、19 项 up-to-date，3 分 48 秒），日志
`_work/backpack-addon-client-validation.log`，
`_work/backpack-extension-smoke/extension-client-1796365832074/result.txt=PASS`。
客户端与集成服分别输出相同的唯一发现 / 注册断言，来源均为客户端实例的 `mods/` JAR；
原生 GUI 打开后字段从 456 更新为 789，实际资源加载器、模型 / 纹理、三轴展示物偏移及矩阵恢复通过，
结果 `CLIENT_PASS models=24 textures=23 offsets=2`。
已查看 `screenshots/2026-12-04_14.34.03.png`，女仆预览、背包页和物品图标正常。

打包产物及两个实例加载的附属 JAR SHA-256 均为
`CE7345A63C0EBB0828A15CD42F619B27DC9C5ED765476E693105951DDEFD53C4`，不含主模组 API / 实体类副本。
发布 JAR `build/libs/touhou_little_maid-be09793-master+be09793324-dirty.jar` 不含 smoke 类；
生产与专项 Checkstyle XML 均零 error，`git diff --check` 通过。

本片验证的是本仓库独立附属夹具，使用开发映射下的主模组、JDK 25 精简专用服及
`withAngelica=false` 原生客户端 / 集成服；没有将夹具冒充已发布第三方附属，也不代表发布重映射
附属 JAR、Java 17 或完整 GTNH 整包验收。客户端因无可用 OpenAL 设备进入静音模式，声音听测待办保留。

## 251. P6：备份聊天点击、照片接收与原生放置包链

2026-12-04，JDK 25.0.5.1。第 170 节保留两个独立 JVM 的备份轮换、索引、权限及 NBT 恢复证据；
本片补齐真实登录客户端的聊天点击、照片接收及使用链，不以 FakePlayer 直接调用命令或物品回调代替。
客户端夹具与旧 write / read 夹具按 `backupPhase=client` 隔离编译，旧两阶段流程保持独立。

已核对本地 Forge 1.7.10 源码 `GuiChat#mouseClicked`、`GuiNewChat#func_146236_a`、
`EntityClientPlayerMP#sendChatMessage`、`PlayerControllerMP#onPlayerRightClick`、
`NetHandlerPlayServer#processPlayerBlockPlacement`、`WorldSettings#enableCommands` 及
Forge `CommandEvent` / `PlayerInteractEvent`。聊天点击读取真实 `Mouse.getX/Y()`，仅传入方法
坐标不能证明命中；测试设置并确认光标实际位置、检查命中继承的 `RUN_COMMAND` 后才点击。
命令经过原生 C01 路径，照片使用由 controller 发出 C08 路径；服务端事件记录实际命令和方块交互。

专项命令（沿用配置缓存）：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-backup-smoke.gradle -PbackupPhase=client -PbackupSmokeNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

首轮日志 `_work/backup-client-chain-validation.log`（39 项任务，19 项执行、20 项 up-to-date，
5 分 6 秒）完成 build，并收到真实玩家的三参数列表命令，但在 stage 1 的实际鼠标命中断言失败；
`_work/maid-backup-smoke/client-1796366666328/result-client.txt=FAIL`。
用本地 `lwjgl3ify-3.0.42-dev.jar` 的 `javap -p -c org.lwjglx.input.Mouse` 确认：
`setCursorPosition` 异步排到 SDL 主线程，且参数直接传给顶部原点的 `SDL_WarpMouseInWindow`；
`getY` 则使用 `Display.height - SDL.y`。夹具因此转换原点并跨客户端 tick 等待实际坐标更新，
仍须通过 `func_146236_a(Mouse.getX(), Mouse.getY())` 命中原命令才能调用原生点击方法。
100 tick 内未命中则失败，不写入鼠标私有字段或绕过聊天链接分发。

修复后使用同一命令完成完整构建和客户端专项（39 项任务，5 项执行、34 项 up-to-date，
3 分 19 秒），Gradle 退出 0，配置缓存正常保存。日志
`_work/backup-client-chain-validation-fixed.log`，隔离实例
`_work/maid-backup-smoke/client-1796367089223/result-client.txt=PASS`。
`observations-client.txt` 确认真实登录玩家 Developer 依次发出 3 / 4 / 5 参数命令，两个
`RUN_COMMAND` 均在实际光标坐标 `8,56` 命中；照片及存档 UUID / owner / XP 通过客户端库存同步收到。

同一照片、同一无碰撞放置点的两次原生 C08 均由服务端事件观察：原 UUID 仍存活时拒绝生成、
保留一张照片且只有原实体；移除原实体后成功恢复原 UUID / owner、名字、坐姿、XP 4321、好感 123、
自定义实体 NBT、主副手 / 头盔与带 NBT 的三颗钻石。存档后的 XP / 实体标记 / 库存已被修改，
恢复断言仍要求备份快照值。生存模式照片最终为零，客户端另行核对恢复 UUID / owner / 名字 / 装备同步。
最终输出 `PASS commands=3 mouseRunCommandLinks=2 blockUses=2 savedSnapshot=true duplicateRejected=true`。

已查看该实例 `screenshots/backup-maid-list.png`、`backup-file-list.png`、
`backup-restored-client.png`。聊天列表、文件名与照片图标可见；截图在 client tick 末读取最近已渲染帧，
文件列表图仍显示前一列表，最终图仍显示消耗前照片且未显示恢复实体。因此截图仅作界面辅助记录，
文件点击、最终库存与恢复实体同步以生产网络链及双端断言为证，不将三张截图当成恢复外观验收。

发布产物 `build/libs/touhou_little_maid-ce70dfb-master+ce70dfb427-dirty.jar` 不含 smoke 类；
生产与 `maidBackupRegression` Checkstyle XML 均零 error，`git diff --check` 通过。
生产备份逻辑未改，第 170 节跨 JVM 轮换 / 索引证据保留，不重复运行旧 write / read 专项。
日志末尾存在未附堆栈的 `Exception in thread "Client Shutdown Thread"` 残行，
发生在全部断言、世界保存与 `BUILD SUCCESSFUL` 后；本次进程退出 0，不据此宣称关闭过程完全无异常。

本片使用 JDK 25、开发映射、`withAngelica=false` 精简客户端及集成服；自动设置光标后调用原生聊天
点击方法、controller 发包，不代表真人输入、独立双端、Java 17 或完整 GTNH 整包验收。
客户端无可用 OpenAL 设备而进入静音模式，声音听测待办保留。

## 252. P2 / P6：真实暮色实体祭坛产出与 Java 17 发布包运行

2026-12-04。复用本地 GTNH 2.9.0 完整客户端及真实 `TwilightForest-2.7.45.jar`，
控制器按实际类 `twilightforest.entity.passive.EntityTFTinyBird` 查询运行时 `EntityList` 注册名，
并检查其 CodeSource 为真实暮色 JAR（兼容 RFB 的 `jar:` URL）。不将本仓库临时注册的实体作为第三方产出。

已对照上游 `crafting/AltarRecipe` 的实体及附加 NBT 分支，核对本地 1.7.10 的
`EntityList`、`Entity#writeToNBT`、`WorldServer#saveAllChunks`、实体追踪及
`GuiInventory#func_147046_a`。对真实暮色 JAR 使用 `javap -c` 确认 `BirdType` 为整数 NBT，
读写分别调用 `setBirdType/getBirdType`，通过 DataWatcher 16 同步；该值可选择实际客户端纹理。

专项控制器独立重映射后装入完整包隔离实例，只包含自身两个 class，逐一要求 major ≤61；
不增加生产模组依赖、不复制暮色源码或资产。Java 25 完整构建及打包命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-real-entity-smoke.gradle -PrealEntityNativeJdk=true spotlessApply build verifyMaidRealEntitySmoke --offline --no-problems-report
```

日志 `_work/real-entity-build.log`：`BUILD SUCCESSFUL in 3m 3s`，39 项任务，21 项执行、18 项 up-to-date，
配置缓存保存；生产与 `maidRealEntityRegression` Checkstyle XML 均零 error，
控制器输出 `REAL_ENTITY_JAR_JAVA17_PASS classes=2`。
显式 `realEntityNativeJdk=true` 只绕过已记录的本地 `ct.sym` 限制，source / target17
不单独作为 Java 17 API 兼容证明；后续证据来自实际选定 Java 17 的独立客户端 JVM。

```powershell
.\scripts\run-maid-real-entity-smoke.ps1 -JavaExecutable 'D:\Projects\TouhouLittleMaid-GTNH\_work\gradle-home\jdks\eclipse_adoptium-17-amd64-windows.2\bin\java.exe' -JavaMajor 17 -NativeLibraryDirectory 'D:\Projects\GTNH-Lite\work\toolchains\mesa26-mingw\x64' -JvmArgument '-Djava.awt.headless=true' -SkipBuild
```

脚本顺序启动 write / read 两个实际 JVM，前者通过真实多方块祭坛生产回调生成实体；
取消一次实体加入事件后要求三份材料及 1P 守恒，再成功消费一份材料及 0.1P。
产物要求暮色专属 `BirdType=2` 和附加 `ForgeData` 标记，随后保存真实 Anvil 存档。
read 只从同一存档加载原 UUID，不重新合成；两轮分别等待真实追踪实体和暮色客户端渲染器，
在 RenderTick END 等待三帧后截图，并检查实体预览区域非背景像素。
脚本校验同一发布 JAR 的 SHA-256、实际 JVM major、各轮结果及必要标记；启动前清除旧 PASS。

首轮隔离配置复制完成后，Java 17 客户端实际加载 Mesa 24.1.0 llvmpipe，
Angelica FFP 着色器反复以 `u_MVPMatrix` 的 invariant qualifier 不一致链接失败。
该轮尚未进入祭坛，确认此图形错误后停止测试 JVM，保存至同实例
`diagnostics/mesa24-first-attempt/`；不是祭坛失败证据，也不作为 PASS。
随后旧 `mesa-only-agent.jar` 被 Java 17 以 class major69 拒绝（该轮退出 1），
原日志保存为 `diagnostics/java25-preloader/`。本地预加载器源码只有
`public static void premain(String path) { System.load(path); }`，重新编译为 major61：

```powershell
& 'C:\Users\zhou2008\AppData\Local\Programs\Temurin\jdk-25.0.5.1+2\bin\javac.exe' -source 17 -target 17 -d '_work/full-pack-smoke/mesa-preloader-java17' '_work/full-pack-smoke/MesaOnlyAgent.java'
& 'C:\Users\zhou2008\AppData\Local\Programs\Temurin\jdk-25.0.5.1+2\bin\jar.exe' cfm '_work/full-pack-smoke/mesa-only-agent-java17.jar' '_work/full-pack-smoke/mesa-only-manifest.mf' -C '_work/full-pack-smoke/mesa-preloader-java17' .
.\scripts\run-maid-real-entity-smoke.ps1 -JavaExecutable 'D:\Projects\TouhouLittleMaid-GTNH\_work\gradle-home\jdks\eclipse_adoptium-17-amd64-windows.2\bin\java.exe' -JavaMajor 17 -NativeLibraryDirectory 'D:\Projects\GTNH-Lite\work\toolchains\mesa26-mingw\x64' -JvmArgument @('-Djava.awt.headless=true','-javaagent:D:\Projects\TouhouLittleMaid-GTNH\_work\full-pack-smoke\mesa-only-agent-java17.jar=D:\Projects\GTNH-Lite\work\toolchains\mesa26-mingw\x64\opengl32.dll') -ReuseDirectory 'D:\Projects\TouhouLittleMaid-GTNH\_work\maid-full-pack-smoke\visual-1-20261204-151545-852' -SkipBuild
```

`ReuseDirectory` 仅复用本片隔离副本，第一阶段仍要求不存在旧的 `real-entity.properties`，
防止覆盖已有写入证据；未删除源配置、未移除其他整包模组，预加载工具不进入发布 JAR。

预加载修复轮日志 `_work/real-entity-java17-mesa26-fixed.log`：实际 Mesa 26.2.6 /
`D3D12 (Microsoft Basic Render Driver)`，Forge 识别 324 个容器，控制器确认 Java 17.0.21。
完成资源加载后在进入祭坛前以原生退出码 `-2147024809` 终止，没有 PASS 或实体状态文件；
诊断副本 `diagnostics/mesa26-d3d12/` 保留。后续相同命令只在调用作用域设置
`GALLIUM_DRIVER=llvmpipe`，恢复调用方原值，运行脚本的 `runtime.json` 记录实际图形环境。

llvmpipe write 轮归档为同实例 `runs/20261204-154725-472/count-1/`，实际 Java 为
Temurin 17.0.21+9，`result.txt=PASS`，进程正常退出，runner 输出 `MAID_FULL_PACK_RUNNER_PASS`。
运行时注册名为 `TwilightForest.Tiny Bird`，实体 UUID 为
`ac074442-70f6-465c-a572-f35fe79ce5d4`；生成、专有 NBT、取消生成守恒和成功扣料断言均通过。
真实客户端选择 `twilightforest.client.renderer.entity.RenderTFTinyBird`，截图中心有 745 个非背景像素。
已查看 `screenshots/real-third-party-entity-write.png`，红色小鸟几何及纹理正常显示。
本轮发布包 SHA-256 为 `E763395AFE4BBA2081D3AF5A4A2A65D53ACE9A5BF6072079335669FC6B94F7FD`；
该软件渲染截图只用于外观与运行验收，不作为硬件帧率证据。

read 轮归档为同实例 `runs/20261204-160320-603/count-1/`，第二个实际 JVM 从原 Anvil
加载同一 UUID，`BirdType=2` 与 `ForgeData.RealCompatMarker` 均保留，输出
`REAL_COMPAT_ENTITY_ANVIL_RESTART_PASS`。客户端再次选择同一暮色渲染器，预览有 683 个非背景像素；
已查看 `screenshots/real-third-party-entity-read.png`，重载后红色小鸟外观正常。
两轮均正常退出且 `result.txt=PASS`，发布包 SHA-256 一致；最终脚本输出
`REAL_ENTITY_ACCEPTANCE_RUNNER_PASS java=17`，汇总
`_work/maid-real-entity-smoke/results/20261204-161742-234-java17.json`。

本片覆盖当前发布包在完整 GTNH 客户端 / 集成服中的真实第三方实体祭坛产出、失败守恒、
NBT 同步、跨 JVM 持久化及预览外观；不扩大为全部新增功能、独立专用服或硬件性能验收。
OpenAL 无可用默认输出设备，进入静音模式，声音人工听测仍未完成。

## 253. P2 / P6：Java 17 完整专用服的扩展、备份与真实实体持久化

2026-12-04。将第 250 节独立背包附属、第 170 节备份跨 JVM 检查及第 252 节真实暮色实体祭坛
串接为物理专用服控制器。复用已核对的 1.7.10 `EntityList`、`Entity#writeToNBT`、
`WorldServer#saveAllChunks`、`FakePlayer`、`CompressedStreamTools` 和本端公开扩展 API；
控制器仅调用共同端 API，附属 GUI / GL 入口由 `SideOnly` 隔离。对应上游 `api/backpack/IMaidBackpack`、
`world/backups/MaidBackupsManager`、`command/subcommand/BackupCommand` 及 `crafting/AltarRecipe`。

独立附属与控制器分为两个 source set，分别打包、重映射，并逐 class 检查 major ≤61、
拒绝空包、拒绝将生产入口或附属夹具打入错误的 JAR。运行时要求物理端为 SERVER、实际 JVM major
等于选定版本、主模组 / 控制器 / 附属均来自不同本地 JAR；RFB 的 `jar:` CodeSource 先解析外层 JAR。
write 完成附属发现与后台契约、备份轮换和保存、真实暮色祭坛；read 在第二个 JVM 中
验证备份索引、照片恢复、未加载原实体的重复 UUID 保护及暮色小鸟原 UUID 的 Anvil 重载。

runner 从 `_work/full-pack-smoke/server-2.9.0` 复制配置、脚本、库及模组到全新隔离目录，
不复制源存档、日志、备份及权限文件。固定发布 JAR 路径，记录模组清单与 SHA-256，
两阶段分别要求正常退出、独立 PASS 文件及各子流程标记，结束后再次检查所有输入 JAR 哈希。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-dedicated-acceptance.gradle -PdedicatedNativeJdk=true spotlessApply build verifyMaidDedicatedAcceptanceJars --offline --no-problems-report
```

显式 `dedicatedNativeJdk=true` 沿用本地 `ct.sym` 限制的 source / target17 绕行；
实际 Java 17 运行证据须由选定的独立专用服 JVM 提供，编译目标版本本身不作为该证据。

构建日志 `_work/dedicated-acceptance-build.log`：`BUILD SUCCESSFUL in 5m 40s`，
43 项任务，31 项执行、12 项 up-to-date，配置缓存保存。两个验收 JAR 分别有 5 / 6 个 class，
均输出 `DEDICATED_JAR_JAVA17_PASS`；生产、附属及控制器 Checkstyle XML 均零 error，
runner PowerShell AST 与 Java 17 `-PlanOnly` 输入预检通过。

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe' -JavaMajor 17 -ReleaseJar '_work/maid-full-pack-smoke/visual-1-20261204-151545-852/mods/touhou_little_maid-ae35b73-master+ae35b733ac-dirty.jar' -SkipBuild
```

固定为第 252 节已通过客户端的同一生产 JAR（SHA-256
`E763395AFE4BBA2081D3AF5A4A2A65D53ACE9A5BF6072079335669FC6B94F7FD`）；
第 252 节提交只包含验收夹具和文档，没有后续生产代码变更。
本片附属为本仓库独立测试 JAR，不冒充已发布第三方扩展；专用服的容器字段检查通过同步监听器，
不代替真实联网客户端或 GUI 外观验收。

首轮隔离目录 `_work/maid-dedicated-acceptance/java17-20261204-162754-525/` 已确认
Java 17.0.21、物理 SERVER、独立附属发现及真实发布包来源；在背包初始字段同步断言失败，
没有 PASS。原因是测试 Proxy 按开发名 `sendProgressBarUpdate` 匹配，而发布环境使用重混淆方法名；
未将此次失败归因于生产同步。核对 1.7.10 `ICrafting` 源码后，控制器按唯一
`(Container, int, int)` 参数签名捕获该回调，保留初始值、变化值和字段 setter 原断言。
首轮日志及失败存档保留，不复用为修复后的成功证据。

修正后同一完整构建命令日志 `_work/dedicated-acceptance-build-fixed.log`：
`BUILD SUCCESSFUL in 52s`，43 项任务，8 项执行、35 项 up-to-date，控制器 Checkstyle 零 error。
runner 的隔离目录复制改用 `robocopy /E /XJ /MT:8 /R:1 /W:1`，仅复制到新目录，
不使用镜像或删除参数；通过 `ProcessStartInfo.ArgumentList` 传路径，退出码 0–7 为成功，
各目录复制日志保留在运行目录。修正轮从创建目录到启动 JVM 为约 32 秒，首轮为约 5 分钟。

修正轮隔离目录 `_work/maid-dedicated-acceptance/java17-20261204-164812-656/`：
实际 Temurin 17.0.21、物理 SERVER；保留官方服务端 218 个源 JAR 中的 217 个，
替换源女仆包并注入主模组、控制器和独立附属，最终 mods 顶层 219 个、含子目录共 220 个 JAR。
write 于 16:59:20 输出 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write`，
`dedicated-result-write.txt` 为 `PASS`，正常停服后 runner 自动启动独立 read JVM。
背包 NBT / 字段同步、取消卸包守恒、三种死亡分支、自动备份及轮换均通过；
损坏索引场景刻意写入非法 GZIP，相关读取 / 更新异常是该负例的预期日志，随后要求轮换通过。
真实暮色小鸟祭坛产出 UUID 为 `aaa08479-29ec-4b33-b60a-1b9ea1010d22`。

read 于 17:08:01 输出 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=read`，
`dedicated-result-read.txt` 为 `PASS`；重启备份命令 / 照片放置、跨维度恢复、
原实体未加载时的重复 UUID 拒绝 / 过时索引保护及暮色小鸟同 UUID Anvil 重载均通过。
runner 在两个 JVM 正常退出并复核全部输入 JAR 哈希后输出
`DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`，日志为 `_work/dedicated-acceptance-java17-fixed.log`。
本轮证明上述三条功能链可在实际 Java 17 完整 GTNH 专用服运行；
其余新增功能的完整客户端 / 专用服回归、真实联网 GUI 和真人声音验收继续保持原有待办。

## 254. P3：普通作物非破坏收割的主手时运

2026-12-04。上游 `entity/task/TaskNormalFarm#harvest` 在非破坏路径将主手工具交给
`EntityMaid#dropResourcesToMaidInv`；持锄破坏则经 `destroyBlock` 使用空工具。
核对本地 `build/rfg/mcp_patched_minecraft-sources.jar`：
`EnchantmentHelper#getFortuneModifier` 仅从实体 `getHeldItem()` 读取时运，
`BlockCrops#getDrops` 对成熟作物执行 `3 + fortune` 次额外掉落抽签。
本端 `EntityMaid#getHeldItem()` 指向主手槽；默认非破坏收割据此传入时运值，持锄仍传 0，
特殊作物处理器继续优先返回。未引入现代 loot API 或修改扩展处理器契约。

新增独立 source set 的 `MaidFarmFortuneSmoke` 与 `scripts/maid-farm-fortune-smoke.gradle`，
由真实服务端 tick 调用已注册的生产收割回调。使用原版作物 / WorldServer / 背包，
每次重置掉落 RNG 为 0，期望值由原方块 `getDrops(0 / 3)` 计算，并先要求两组实际不同。
小麦、胡萝卜、马铃薯各测空主手、普通工具、主手 Fortune III、仅副手 Fortune III、
主手 Fortune III 锄破坏五例，检查精确入包数量、作物重生 / 移除与双手物品守恒；
再验证原 `NetherWartCropHandler` 仍只产一份并重置年龄，共 16 例。
baseline / fixed 只改变运行目录标签，使用相同断言；每次生成新目录并要求独立 `result.txt=PASS`。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-fortune-smoke.gradle -PfarmFortuneSmokeNativeJdk=true -PfarmFortuneCase=baseline -PfarmFortuneSeed=0 spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-fortune-smoke.gradle -PfarmFortuneSmokeNativeJdk=true -PfarmFortuneCase=fixed -PfarmFortuneSeed=0 spotlessApply build runServer --offline --no-problems-report
```

先仅添加夹具运行 baseline：`_work/farm-fortune-baseline.log`、
`_work/maid-farm-fortune-smoke/baseline-seed-0-1796374715776/observations.txt` 确认主手时运小麦种子
期望 4、实际 2，`result.txt=FAIL`，Gradle 以专项缺少 PASS 失败；空手和普通工具两例先通过。
再应用生产修复运行 fixed：`_work/farm-fortune-fixed.log` 为 `BUILD SUCCESSFUL in 4m 44s`，
37 项任务，14 项执行、23 项 up-to-date，配置缓存保存。
`_work/maid-farm-fortune-smoke/fixed-seed-0-1796375108759/` 的结果为 `PASS`，
标记 `MAID_FARM_FORTUNE_PASS crops=3 cases=16`；时运使小麦种子 2→4、胡萝卜 3→5、马铃薯 3→5，
副手与持锄两例均保持普通产量。生产和专项 Checkstyle XML 零 error，发布 JAR 无 smoke class。
产物 `build/libs/touhou_little_maid-6a1a258-master+6a1a2585d1-dirty.jar` 的 SHA-256 为
`11A1E0C667E0BF72F605B893F73691630668AA87EAEC606EF37AC25D23700705`。

本片实际运行 JDK 25.0.5.1；`farmFortuneSmokeNativeJdk=true` 仅沿用本地受限 `ct.sym`
的 source / target8 显式绕行，不作为 Java 8 API 或 Java 17 实际运行证据。
覆盖范围为生产收割回调与原版真实掉落，未覆盖完整 AI 导航、任意特殊作物或完整 GTNH 整包；
现代工具 loot context 仍受 1.7.10 整数 Fortune API 限制。

## 255. P3：农场溢出掉落的规则与拾取延迟

2026-12-04。上游 `EntityMaid#dropResourcesToMaidInv` 先向可用背包插入掉落，仅把剩余物
交给 `Block.popResource`。本地官方 `_work/placement-1.20.1/client.jar` 与 mappings 确认
`Block` 映射 `cpn`、`RULE_DOBLOCKDROPS` 映射 `cmi.g`；`javap` 的剩余物生成路径检查服务端、
非空堆栈与该 gamerule，再调用 `ItemEntity#setDefaultPickUpDelay`。Forge userdev 的
`patches/net/minecraft/world/level/block/Block.java.patch` 为同一条件增加
`!restoringBlockSnapshots`。字节码审计保留在 `_work/farm-overflow-block-javap.txt`。

核对 `build/rfg/mcp_patched_minecraft-sources.jar` 中 1.7.10 的 `Block#dropBlockAsItem`：
同样使用 `!world.isRemote`、`doTileDrops`、`!world.restoringBlockSnapshots`，
并设置 `EntityItem#delayBeforeCanPickup=10`；这些世界字段公开可用。
`World#spawnEntityInWorld` 本身也会在快照恢复时拒绝物品实体，故旧代码此分支已有底层保护。
本片在 `EntityAIMaidFarm#storeDrops` 先完成入包，仅对溢出应用上述门槛与 10 tick 延迟。

新增 `MaidFarmOverflowSmoke` 与 `scripts/maid-farm-overflow-smoke.gradle`，独立 source set
调用真实 WorldServer 中已注册的 `TaskNormalFarm` 收割回调；胡萝卜空手重生 / 持锄破坏两条路径，
各自组合空包、仅剩一个合并空间、全满包，以及 `doTileDrops` 与快照恢复标志的四种组合，共 24 例。
期望产量由固定掉落种子 0 的原版 `Blocks.carrots#getDrops` 得到，每例为 3；逐槽比较背包和工具，
检查作物状态、真实世界落地数量及即时拾取延迟。部分合并从 63 增至 64，其余 2 件才进入溢出判定。
每例恢复 gamerule / 快照标志并清理测试掉落；普通比较失败收集到末尾，保证基线执行全部 24 例。
baseline / fixed 只改变目录标签，使用相同断言；新目录和独立 `result.txt=PASS` 避免复用旧结果。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-overflow-smoke.gradle -PfarmOverflowSmokeNativeJdk=true -PfarmOverflowCase=baseline -PfarmOverflowSeed=0 spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-overflow-smoke.gradle -PfarmOverflowSmokeNativeJdk=true -PfarmOverflowCase=fixed -PfarmOverflowSeed=0 spotlessApply build runServer --offline --no-problems-report
```

先仅增加夹具运行旧实现：`_work/farm-overflow-baseline.log` 为 `BUILD FAILED in 4m 43s`，
失败来自专项缺少 PASS；`_work/maid-farm-overflow-smoke/baseline-seed-0-1796376517796/observations.txt`
记录 `SUMMARY cases=24 failures=24`，这里的 failures 为断言条数。
满包且 `doTileDrops=false` 时期望 0、实际落地 3，部分合并后期望 0、实际落地 2；
实际掉落拾取延迟均为 0。空包入库、原生快照恢复阻挡及作物 / 工具状态检查保持通过。

应用生产修复后，同一矩阵在 `_work/maid-farm-overflow-smoke/fixed-seed-0-1796376826832/`
输出 `result.txt=PASS`、`SUMMARY cases=24 failures=0`，日志
`_work/farm-overflow-fixed.log` 含 `MAID_FARM_OVERFLOW_PASS cases=24` 与
`BUILD SUCCESSFUL in 4m 17s`，37 项任务，13 项执行、24 项 up-to-date，配置缓存保存。
满包允许掉落时为 3 件且延迟 `[10,10,10]`；关闭掉落规则或恢复快照时为 0。
部分合并在四种规则组合中始终入包 1 件，仅在允许落地时生成剩余 2 件。
生产和专项 Checkstyle XML 零 error；发布 JAR 逐条检查未包含 smoke class。
产物 `build/libs/touhou_little_maid-a8cae52-master+a8cae5287b-dirty.jar` 的 SHA-256 为
`059FC7D8481ED27ADCB1E16F648F0597D88387511E96F9EE82AF8C262AC7394A`。

基线的 API JAR 降级任务曾输出无法定位 `AbstractMaidContainerGui` 的 ClassDowngrader 诊断，
随后主包构建与专项仍完成；修复轮该任务为 up-to-date。本片没有改动该客户端 API。
实际服务端为 JDK 25.0.5.1；`farmOverflowSmokeNativeJdk=true` 仅沿用本地受限 `ct.sym`
的 source / target8 显式绕行，不作为 Java 8 API 或 Java 17 实际运行证据。
本片覆盖真实收割回调及入包 / 溢出规则，不扩展为完整 AI 导航、完整 GTNH 整包或任意第三方作物验收。

## 256. P3：灭火任务的主人追踪与独立本地分支

2026-12-04。上游 `entity/ai/brain/task/MaidExtinguishingTask.java#start` 使用三个独立 `if`，
依次处理近处燃烧主人、女仆自身、扩大 `(2,1,2)` 碰撞箱内的燃烧 `TamableAnimal`。
附近查询有结果时只在女仆位置投放一次；远处主人只设置行走和注视目标，不提前跳过本地分支。
上游 `MaidCheckRateTask` 设置 12–23 的随机检查计数；本端已有固定 12 tick 扫描，
本片保留此降级，并为持续主人追踪中的动作增加 12 tick 节流，首次动作立即执行。
继续保留本端副手支持、主人 home / 12 格约束，以及生成取消时不耗工具的契约。

核对 `build/rfg/mcp_patched_minecraft-sources.jar` 的 `World#getEntitiesWithinAABB`、
`Chunk#getEntitiesOfTypeWithinAAAB`、`EntityAIBase`、`PathNavigate` 和 `ItemStack#damageItem`。
类查询不排除调用者；本端 `EntityMaid` 继承 `EntityTameable`，实际进入区块且燃烧时也能满足
附近分支，故自燃与附近分支可以同时投放。每次投放重新查找手位，避免前一分支耗尽工具后免费生成。
现有灭火剂仍在原生实体更新的第 5 tick 清火，本片不改其范围、效果延迟与寿命。
API 审计保留在 `_work/extinguish-local-draft/api-evidence.txt`。

新增 `MaidExtinguishLocalSmoke` 与独立 `scripts/maid-extinguish-local-smoke.gradle`，
在真实 `WorldServer` 中生成女仆、狼和带空网络发送器的 FakePlayer 主人；主人必须同时进入
区块实体表和世界玩家表，不能以仅返回 owner 的替身冒充范围效果对象。12 组同步状态链覆盖：

- 两只位于 `(±1.6,0,±1.6)` 的狼在两格欧氏球外、真实 AABB 内，含未驯服及其他主人狼；
  一剂原地投放在第 5 次原生实体更新同时熄灭两狼和火方块，范围外狼保持燃烧。
- 6 格外主人追踪与本地灭火同周期进行；追踪开始后新增本地火情最多等待 12 次 goal update。
- 近主人、自燃、附近动物三个分支同周期分别投放，共 3 剂，主人中心 1 剂、女仆中心 2 剂。
- 主人启动前在 home 外，以及追踪中离开 home：停止主人路径 / 投放，同时保留本地动物分支。
- 仅副手、仅剩一次主手耐久、主手耗尽后副手接替；生成事件观察实际源手，动画检查真实挥手状态，
  不把同周期动画合并解释成逐剂可见挥动。
- Forge 取消全部三次生成后不扣耐久 / 挥手；下一动作周期重试，期间不每 tick 重发；
  未着火、错误实体类型、范围外以及无工具等拒绝条件，并保留原有近主人灭火路径。

每组在一个 `ServerTick END` 中直接调用实际生产 goal，不替换寻路或灭火剂实现；
只对已入世界的灭火剂调用 `World#updateEntityWithOptionalForce(agent,true)` 推进原生年龄和效果，
不手写 `ticksExisted`。组后立即移出测试实体，避免跨组污染。
baseline / fixed 只改变日志标签，12 组断言一致；每组失败分别记录，目录在执行时新建并强制检查 PASS。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-extinguish-local-smoke.gradle -PextinguishLocalSmokeNativeJdk=true -PextinguishLocalCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-extinguish-local-smoke.gradle -PextinguishLocalSmokeNativeJdk=true -PextinguishLocalCase=fixed spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-brain-smoke.gradle -PbrainSmokeNativeJdk=true -PbrainSeed=20 runServer --offline --no-problems-report
```

先只增加专项运行旧生产实现：`_work/extinguish-local-baseline.log` 为
`BUILD FAILED in 4m 3s`，失败来自专项缺少 PASS；运行目录
`_work/maid-extinguish-local-smoke/baseline-seed-0-1796377876552/` 的 `result.txt=FAIL`，
`SUMMARY cases=12 failures=9 nativeWorldEntityUpdates=10`。
角落狼实际只获得路径、0 剂；远主人同样已有真实路径但本地投放为 0；
追踪中新火情经历 12 次 update 仍未投放；主人 / 自身 / 附近同时燃烧时只生成自身 1 剂，
期望为 3 剂；主手耗尽后副手未接替；取消生成时也仅尝试互斥的 1 次。
单次主手耗尽、类型 / 范围 / 无工具拒绝及原有近主人路径三组保持通过。

应用生产补丁后，`_work/maid-extinguish-local-smoke/fixed-seed-0-1796378125805/`
输出 `result.txt=PASS`、`SUMMARY cases=12 failures=0 nativeWorldEntityUpdates=50`。
`_work/extinguish-local-fixed.log` 含 `MAID_EXTINGUISH_LOCAL_PASS cases=12` 和
`BUILD SUCCESSFUL in 3m 47s`，37 项任务，16 项执行、21 项 up-to-date，配置缓存保存。
角落双狼只生成一剂且无宠物路径；远主人路径继续存在，本地狼先被熄灭，主人保留燃烧；
追踪中新火情在第 12 次 update 投放。三分支真实生成 3 剂、扣 3 点耐久；
主手末次耗尽后第二分支使用副手，全部耗尽则不生成免费灭火剂。
三次取消均未扣耐久或开始动画，经过 11 次 update 不重试，第 12 次接受三次投放。
生产和专项 Checkstyle XML 均零 error；发布 JAR 未包含任何 smoke 类。
产物 `build/libs/touhou_little_maid-5529c56-master+5529c56cfc-dirty.jar` 的 SHA-256 为
`5F3F1F690E46B81985A8BFDEA4595BB4B9DD17C2F321CA85B9DB368C40A6E261`。

本轮 `downgradeApiJar` 输出无法定位 `AttackListData` 和 `AbstractMaidContainerGui` 的
ClassDowngrader 诊断，任务和主包完整构建仍成功；本片未修改这些 API 类型。
实际运行 JDK 25.0.5.1，`extinguishLocalSmokeNativeJdk=true` 沿用本地受限 `ct.sym`
的 source / target8 显式绕行，不作为 Java 8 API 或 Java 17 实际运行证据。
本专项证明直接生产 goal 与原生实体效果契约；不扩称自动任务调度、真实主人联机行为或完整 GTNH 整包验收。

同一生产实现补跑完整 Brain 回归：`_work/maid-brain-smoke/seed-20-1796378277636/result.txt=PASS`。
`_work/extinguish-local-brain.log` 含 `MAID_BRAIN_TASK_EXIT_PASS touhou_little_maid:extinguishing`、
`MAID_DEATH_INVENTORY_PASS cases=4`、`MAID_TOMBSTONE_HEIGHT_PASS cases=2` 和
`MAID_BRAIN_SERIAL_PASS seed=20 coreTicks=1280 workResets=21`；
`BUILD SUCCESSFUL in 2m 49s`，16 项任务，2 项执行、14 项 up-to-date，配置缓存保存。

## 257. P3：剪毛回调的真实工具上下文

2026-12-04。上游 `entity/ai/brain/task/MaidShearTask.java#start` 调用
`IForgeShearable#onSheared(null, mainHandItem, world, pos, fortune)`；第一个可空参数是玩家，
第二个才是剪刀。Forge 1.7.10 `IShearable#onSheared(ItemStack, IBlockAccess, int, int, int, int)`
没有玩家参数，工具移到首位。旧端降级调用仍传 `null`，会丢失来源手实际工具和 NBT。

实查 `build/rfg/minecraft-src/java/net/minecraftforge/common/IShearable.java` 与
`build/rfg/mcp_patched_minecraft-sources.jar` 的 `ItemShears`：接口允许调用者传空，
但原版剪刀实体交互会把同一个实际 `ItemStack` 传给 `isShearable` 和 `onSheared`，
并从该工具读取 Fortune。原版羊与蘑菇牛忽略工具参数，故此前原版专项没有覆盖该上下文缺失。
原生调用证据保留在 `_work/shear-tool-draft/native-item-shears.txt`。

新增 `MaidShearToolSmoke` 与 `scripts/maid-shear-tool-smoke.gradle`，在真实 `WorldServer`
生成实体，由已注册 `TaskShears` 创建生产 goal；只注入候选感知记忆，直接推进 goal，
明确记录 `memoryInjected=true directGoal=true schedulerDriven=false`。6 组覆盖主副手带 NBT / Fortune
的工具敏感羊、主副手最后一次耐久损坏、原版羊及蘑菇牛。工具敏感羊先验证回调收到同一工具对象，
再调用原生羊逻辑并将工具 NBT 写入实际掉落；同时检查真实掉落、来源手耐久 / 清槽、另一手和挥手。
每组独立捕获失败并立即移除实体及掉落，baseline / fixed 只改变日志标签，断言完全一致。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-shear-tool-smoke.gradle -PshearToolSmokeNativeJdk=true -PshearToolCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-shear-tool-smoke.gradle -PshearToolSmokeNativeJdk=true -PshearToolCase=fixed spotlessApply build runServer --offline --no-problems-report
```

旧实现 `_work/shear-tool-baseline.log` 为 `BUILD FAILED in 4m 20s`，失败来自专项缺少 PASS；
`_work/maid-shear-tool-smoke/baseline-seed-0-1796379234808/result.txt=FAIL`，
`SUMMARY cases=6 failures=4`。四个工具敏感回调均记录 `sameTool=false actual=null`，
原版羊与蘑菇牛两组通过。修复只将生产 `onSheared` 的首参由 `null` 改为实际 `shears`。

修复后 `_work/maid-shear-tool-smoke/fixed-seed-0-1796379520392/result.txt=PASS`，
`SUMMARY cases=6 failures=0`，四个工具敏感场景均记录 `sameInstance=true`，
末次耐久主副手均正确清槽。`_work/shear-tool-fixed.log` 含
`MAID_SHEAR_TOOL_PASS cases=6`、`BUILD SUCCESSFUL in 4m 15s`，
37 项任务，16 项执行、21 项 up-to-date，配置缓存保存；生产和专项 Checkstyle XML 均零 error。
发布 JAR 已确认不含 smoke 类。

构建的 `downgradeApiJar` 仍输出缺少部分非 API 类型的 ClassDowngrader 诊断，完整构建成功；
本片未修改 API 打包配置。构建和专项实际使用 JDK 25.0.5.1；
`shearToolSmokeNativeJdk=true` 显式 source / target8 绕行只解决本地受限 `ct.sym`，
不作为 Java 8 API 或 Java 17 实际运行证据。本片验证生产 goal 与原生回调，
不扩称自动感知 / 调度或完整 GTNH 整包验收。

## 258. P3：特殊作物默认播种与旧回调兼容

2026-12-04。对照上游 `api/task/ISpecialCropHandler` 的可替换非液体格及
`EntityMaid#placeItemBlock` 播种流程，核对实际 1.7.10 `IPlantable#getPlant/getPlantMetadata`、
`Block#isReplaceable`、`Block#canSustainPlant`。底座的 `canSustainPlant` 内部以 `y + 1`
查询植物；本端接口传入作物高度，实际放置应在该目标 `x/y/z` 查询植物及 metadata。
API 关键行保留在 `_work/special-crop-default-draft/api-evidence.txt`。

旧默认实现仅接受空气，实际放置却在底座高度查询植物并硬编码 metadata 0；
工作点成本回调无条件返回 1。现复用已有 `canReplaceForPlanting` / `placeCrop`，
默认处理器按实际放置返回 0 / 1；保留旧类、继承及子接口 `void plant` 覆写的单次虚调用和历史成本 1。
旧回调没有返回值，扩展如需精确报告成本，仍应覆写公开的 `plantAtWorkSite`。
方法归属按实现类缓存，仅判断声明者，不反射调用；显式工作点成本覆写继续优先。

新增 `MaidSpecialCropPlantingSmoke` 与独立 Gradle source set，在真实 `WorldServer` 中注册
`ItemSeeds` / `IPlantable` 探针和可替换作物，调用已注册的生产普通耕作任务。
探针返回初始 metadata 2，并记录植物 / metadata 查询坐标；原生 `World#setBlock`
对同一方块及同一 metadata 返回 false，作为无变化成本场景的前置证据。
16 组覆盖注册任务与直接默认 `plant` 的空气 / 草丛四组、水 / 熔岩 / 实心方块 / 错误物品 /
null / 空数量种子六组拒绝、同状态无变化成本 0、三种旧覆写、显式成本 2 及原下界疣。
baseline / fixed 只改变运行标签，每组独立捕获失败并汇总，运行目录每次新建且强制检查 PASS。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-special-crop-planting-smoke.gradle -PspecialCropPlantingSmokeNativeJdk=true -PspecialCropPlantingCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-special-crop-planting-smoke.gradle -PspecialCropPlantingSmokeNativeJdk=true -PspecialCropPlantingCase=fixed spotlessApply build runServer --offline --no-problems-report
```

旧实现 `_work/special-crop-planting-baseline.log` 为 `BUILD FAILED in 4m 7s`，
失败来自专项缺少 PASS；`_work/maid-special-crop-planting-smoke/baseline-seed-0-1796379901513/`
的 `result.txt=FAIL`，`SUMMARY cases=16 failures=6`。两组空气种植实际查询高度为 79（目标为 80），
实际 metadata 为 0 且 metadata 回调从未调用；两组草丛被拒绝，空数量种子被默认检查接受，
同状态场景被仅空气限制挡住。三种旧覆写、显式成本及原下界疣均通过。

修复后 `_work/maid-special-crop-planting-smoke/fixed-seed-0-1796380167231/result.txt=PASS`，
`SUMMARY cases=16 failures=0`。四组默认种植实际 metadata 均为 2，植物和 metadata 坐标均为
`8,80,8`；草丛可替换，空数量种子拒绝，同状态无变化成本为 0；三种旧覆写仍调用一次且成本 1，
显式成本 2 与原下界疣均保持。`_work/special-crop-planting-fixed.log` 含
`MAID_SPECIAL_CROP_PLANTING_PASS cases=16` 和 `BUILD SUCCESSFUL in 3m 44s`，
37 项任务，16 项执行、21 项 up-to-date，配置缓存保存。
生产和专项 Checkstyle XML 均零 error；API JAR 包含默认方法依赖的辅助类及 Java 21 覆盖，
发布 JAR 已确认不含 smoke 类。`downgradeApiJar` 仍输出部分非 API 类型缺失的诊断，任务与完整构建成功。

本专项验证注册生产回调、原生世界放置和返回的种子成本；
输入种子堆的实际扣减由农场 AI 处理，本片不扩称完整 AI 寻路 / 调度或任意已发布扩展验收。
构建和运行使用 JDK 25，显式 source / target8 绕行只解决本地受限 `ct.sym`，
不作为独立 Java 8 API 或 Java 17 实际运行证据。

## 259. P3：GTNH 蜂蜜解毒与服务端效果分类

2026-12-04。上游 `entity/task/TaskFeedOwner#getPriority` 在蜂蜜瓶且主人中毒时返回 HIGH，
喂食仍调用物品原生消费回调。GTNH 2.9.0 实际配置 `enableHoney=true`、`enableBees=false`；
采蜜任务的排除不影响已有蜂蜜瓶用途。实际 `etfuturum-2.6.65-GTNH.jar` 的
`ItemHoneyBottle extends BaseItem extends Item`，不是 `ItemFood`，当前本端 `isFood` 完全拒绝它。
实查真实 JAR 及反混淆 JAR 的注册、`onEaten`、`EnumAction.drink` 和 32 tick 使用时长；
上游、配置、注册及字节码证据保留在 `_work/feed-owner-honey-draft/`。

原生消费每次减少一瓶并只移除 poison，保留其他负面 / 正面效果；单瓶消费后返回玻璃瓶，
生产 goal 将返回物写回女仆来源槽。堆叠消费后返回剩余蜂蜜，并直接尝试把一个玻璃瓶放入主人背包。
该第三方实现没有补饥饿值，也没有满背包时的掉瓶回退；本片保留其原生语义，不声称与现代蜂蜜营养或容器兜底完全等价。
创造模式原生不扣蜂蜜、不返瓶但清毒，亦不由本片重写。

现通过可选 `GameRegistry.findItem("etfuturum", "honey_bottle")` 识别实际物品，
主人中毒时接受并给 HIGH，否则返回 NONE，避免无营养蜂蜜在饥饿或低血量时被无效消耗。
不添加主工程第三方依赖；模组或物品缺席时普通食品和奶桶路径仍有效。

新增 `MaidFeedOwnerHoneySmoke` 与独立 init script，运行时可选加入真实第三方反混淆 JAR，
验证注册名、实际实现类和 JAR CodeSource，禁止同名测试替身。
原 7 组覆盖主手 / 副手单瓶、背包堆叠、短时中毒、无中毒但饥饿 / 低血 / 其他负面效果时拒绝，
以及原奶桶和普通食品；有效基线发现原奶桶分支的公共代码也调用客户端 API 后，
增加第 8 组原版蜘蛛眼和腐肉拒绝。缺席第三方模组时运行奶桶、面包、有害食物三组。
每组真实注册 FakePlayer 主人和女仆，
由已注册生产任务创建 goal 并直接推进，检查原生解毒、数量、容器去向、其他效果和匹配挥手；
组后立即移出实体，baseline / fixed 仅改变标签，全部组执行后汇总。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-feed-owner-honey-smoke.gradle -PfeedOwnerHoneySmokeNativeJdk=true -PfeedOwnerHoneyCase=baseline '-PfeedOwnerHoneyEtfJar=_work/full-pack-smoke/game/mods/etfuturum-2.6.65-GTNH.jar' runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-feed-owner-honey-smoke.gradle -PfeedOwnerHoneySmokeNativeJdk=true -PfeedOwnerHoneyCase=fixed '-PfeedOwnerHoneyEtfJar=_work/full-pack-smoke/game/mods/etfuturum-2.6.65-GTNH.jar' spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-feed-owner-honey-smoke.gradle -PfeedOwnerHoneySmokeNativeJdk=true -PfeedOwnerHoneyCase=fixed runServer --offline --no-problems-report
```

夹具初轮 `_work/feed-owner-honey-baseline-fixture-api.log` 为 `BUILD FAILED in 3m 22s`，
7 组均在前置设置失败：`NoSuchMethodError: FoodStats.setFoodLevel(int)`。
实查 MCP 源码该方法带 `@SideOnly(Side.CLIENT)`，专用服会移除；现改用公共
`FoodStats#writeNBT/readNBT` 设置 `foodLevel`，此轮不作为功能失败基线。
首次未将含点号的 `-P...EtfJar=...` 参数整体引用，PowerShell 将路径截断导致配置阶段退出；
日志保留于 `_work/feed-owner-honey-baseline-args.log`，上述命令已修正引用。

修正夹具后的有效基线 `_work/maid-feed-owner-honey-smoke/baseline-seed-0-1796380714285/`
为 `result.txt=FAIL`，`SUMMARY cases=7 expected=7 failures=5`；
`_work/feed-owner-honey-baseline.log` 为 `BUILD FAILED in 1m 49s`。
四个中毒蜂蜜场景均为 `accepted=false priority=NONE`，无中毒拒绝及面包通过；
奶桶场景触发真实生产 `NoSuchMethodError: Potion.isBadEffect()`。
MCP 源码确认该方法同样仅客户端可用，私有构造标志 `isBadEffect` 则存在于两端；
实际 MCP→SRG 映射为 `field_76418_K`。现通过 FML `ObfuscationReflectionHelper` 读取标志，
供奶桶和已有 `MaidFoodEffects#hasHarmfulEffect` 共用，保留模组自定义 Potion 的构造分类。
新增有害食物用例验证同一服务端分类路径；未将初轮夹具错误冒充生产缺陷。

修复后 `_work/maid-feed-owner-honey-smoke/fixed-seed-0-1796381015791/result.txt=PASS`，
`SUMMARY cases=8 expected=8 failures=0`。四个中毒蜂蜜场景均为 `accepted=true priority=HIGH`，
实际原生消费清除 poison 且保留其他效果；单瓶在女仆原槽返瓶，堆叠在主人背包返一瓶，
来源槽保留一瓶蜂蜜。奶桶清除原生可治疗效果并返桶，面包补 5 点饥饿且消耗一份，
蜘蛛眼和腐肉拒绝且不扣数量 / 挥手。
`_work/feed-owner-honey-fixed.log` 为 `BUILD SUCCESSFUL in 3m 29s`，
37 项任务，16 项执行、21 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 均零 error。
无第三方模组回退 `_work/maid-feed-owner-honey-smoke/fixed-seed-0-1796381192747/result.txt=PASS`，
`SUMMARY cases=3 expected=3 failures=0`、`actualEtF=false`；
`_work/feed-owner-honey-no-etf.log` 为 `BUILD SUCCESSFUL in 2m 9s`，
16 项任务，2 项执行、14 项 up-to-date，配置缓存保存。
发布 JAR 已确认不含 smoke 类或第三方 Et Futurum 实现类。
`build/libs/touhou_little_maid-8016a2b-master+8016a2b19d-dirty.jar` 的 SHA-256 为
`85D33D6343C9165F3635C7DE8354C91A15BFDEB4378C2F6AF79B88CE51549553`。

使用 JDK 25，显式 source / target8 绕行仅解决本地受限 `ct.sym`，
不作为 Java 8 API 或 Java 17 实际运行证据。本专项验证直接生产 goal 和真实第三方物品消费，
不扩称自动调度、真人联机或完整 GTNH 整包验收。
## 260. P5：抱起女仆时隐藏第一人称手部

2026-12-04。补齐上游 `client/event/CarryMaidHideArmEvent`：本地玩家的首乘客为女仆时，
取消 Forge `RenderHandEvent`。本端此前只有 FML tick 上方提示和第三人称双臂抱姿，
没有第一人称隐藏钩子；1.7.10 以 `riddenByEntity` 映射唯一乘客，在 `ClientProxy` 的
Forge 总线注册监听器，空玩家和普通乘客保留原版渲染。

真实 API 核对：`RenderHandEvent` 带 `@Cancelable`；
`ForgeHooksClient#renderFirstPersonHand` 将其发到 Forge 总线并返回取消结果，
`EntityRenderer` 在该结果为 false 时才清深度并调用 `renderHand`。
`PlayerControllerMP#interactWithEntitySendPacket` 发送 C09 / C02，
`sendUseItem` 发送 C09 / C08，即使客户端物品回调返回原栈也会先发包。

新增独立 `MaidCarryHandSmoke` 和 init script。6 条显式契约探针经真实
`ForgeHooksClient` 分别覆盖无乘客 / 普通猪 / 女仆与 renderPass 0 / 1；
探针只暂时替换本地 passenger 字段，不计入自然帧。
后续通过真实鞍实体交互和右键空气包抱起 / 放下女仆，要求两向骑乘引用同步，
LOWEST / receiveCanceled 监听器统计三种状态的自然手部事件。
切回真实钻石剑后等待 15 tick，在 RenderTick END 保存三张 854×480 帧缓冲图。
baseline / fixed 只改变运行标签，使用相同断言，失败汇总后仍保留三张图。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-carry-hand-smoke.gradle -PcarryHandSmokeNativeJdk=true -PcarryHandCase=baseline runClient --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -PwithAngelica=false -I scripts/maid-carry-hand-smoke.gradle -PcarryHandSmokeNativeJdk=true -PcarryHandCase=fixed spotlessApply build runClient --offline --no-problems-report
```

首次默认 Angelica 启动的 `_work/carry-hand-baseline.log` 尚未进入专项即遇到本机
Mesa 24.1.0 llvmpipe 的 FFP shader 链接错误：`u_MVPMatrix` invariant qualifier 不一致。
崩溃报告保留于 `_work/maid-carry-hand-smoke/baseline-1796382275441/crash-reports/`，
该轮不作为功能基线。随后使用上述已验证的无 Angelica 路径。

有效基线 `_work/maid-carry-hand-smoke/baseline-1796382774469/result.txt=FAIL`；
`_work/carry-hand-baseline-vanilla.log` 为 `BUILD FAILED in 8m 32s`，
`SUMMARY busChecks=6 naturalFrames=24,34,21 canceled=0,0,0 failures=3`。
两条女仆乘客探针均错误返回未取消，抱起期间的 34 个自然事件也均未取消；
无乘客 / 普通乘客探针及原生抱起、放下同步通过。
三张截图已完整保存，根代理查看抱起截图确认右侧钻石剑仍显示在女仆模型之前。

修复后 `_work/maid-carry-hand-smoke/fixed-1796383284990/result.txt=PASS`，
`SUMMARY busChecks=6 naturalFrames=25,38,47 canceled=0,38,0 failures=0`。
女仆乘客两个渲染通道均正确取消，抱起期间 38 个自然事件全部取消；
未抱起和放下后的自然帧保持可见，普通猪乘客两个通道均不取消。
根代理逐张查看修复后的 `01-before-carry.png` / `02-carrying.png` / `03-after-release.png`，
确认钻石剑先显示、抱起时隐藏、放下后重现，女仆模型和原版 HUD 仍正常显示。
`_work/carry-hand-fixed.log` 为 `BUILD SUCCESSFUL in 7m 17s`，
39 项任务，16 项执行、23 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR 已核对包含生产监听器且不含 smoke 类；`downgradeApiJar` 的既有非 API 类型缺失诊断
仍存在，任务与完整构建成功。

构建和运行使用 JDK 25，专项 source / target17 仅绕过本地受限 `ct.sym`，不是 Java17 实际运行证据。
本轮为 `withAngelica=false` 的 Mesa 软件渲染精简集成客户端验收，音频采用静音回退；
不扩称完整 GTNH、Angelica 或硬件渲染兼容验收，也不改变既有第三人称抱姿。

## 261. P3：棋盘按活动中心与半径搜索

2026-12-04。上游 `entity/ai/brain/task/MaidBoardGameTask#findGameBlock` 使用
`getBrainSearchPos()` 与整型活动限制半径搜索 JOY_BLOCK POI，按女仆距离择近且排除占座。
本端虽然已用已加载棋盘 TE 替代 POI，但额外固定 `12 * 12` 的女仆到座位距离上限，
导致家园大半径内的远棋盘永不入选；非家园默认半径 8 却会接受 8–12 格棋盘。

真实 1.7.10 `EntityCreature` 提供 `hasHome` / `getHomePosition` / `func_110174_bM`，
`ChunkCoordinates#getDistanceSquared(int,int,int)` 为三轴整数坐标距离平方。
复用项目任务 `searchRadius` 的活动限制 / 非家园半径，以及
`World#loadedTileEntityList` 和 `PathNavigate#getPathToXYZ` / `tryMoveToXYZ`。
候选改从有效家园中心或女仆方块位置按半径筛选，保留原占座、有效性、家园限制和路径规则。

新增独立 `MaidBoardSearchSmoke` 与 init script。每次生成新隔离专用服世界，
把活动工作半径设为 32、非家园半径设为默认 8；每组使用真实注册任务创建生产 goal，
放置原生棋盘方块、检查实际 TE 在 loaded 列表，并清理本组实体 / 棋盘。
8 组覆盖家园内距女仆 20 格棋盘、女仆距家园中心 -20 而棋盘在 +20 的偏移、
非家园 7 格接受 / 9 格拒绝、近盘真实占座后选择远盘、家园外拒绝，以及中国 / 国际象棋回归。
接受组实际启动原生路径并核对路径终点属于目标座位；baseline / fixed 仅标签不同。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-board-search-smoke.gradle -PboardSearchSmokeNativeJdk=true -PboardSearchCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-board-search-smoke.gradle -PboardSearchSmokeNativeJdk=true -PboardSearchCase=fixed spotlessApply build runServer --offline --no-problems-report
```


夹具前置错误独立保留，均不作为生产范围失败基线：
`_work/board-search-baseline-fixture-metadata.log`（3m 46s）按 metadata 0 直接放置棋盘，
该 metadata 对应外围部件，未创建中心 TE；现调用真实 `onBlockPlacedBy`，生成完整 3×3 棋盘。
`_work/board-search-baseline-fixture-path.log`（1m 44s）与
`_work/board-search-baseline-fixture-diagnostic.log`（1m 32s）只加载了目标附近区块，
Hodgepodge 2.7.206 的 `preventLoadingChunksWhenPathfinding=true` 在完整搜索框缺区块时
提前返回 null；诊断轮显示女仆 tamed=true、sitting=false、onGround=true、riding=null，
但所有原生路径均为空，包含本应通过的 7 格近盘。
实查当前 JAR 的 `MixinPathNavigate#checkExist` 字节码，XYZ 使用 floor 位置的
`int(range+8)` 三轴搜索框，本端实际 path range=64。
现以 6 张每张最多 24 区块的票保活 `cx=-6..6,cz=-5..4`，
每组先要求 `World.checkChunksExist` 完整通过，并对接受组和非家园越界组要求原生路径非空，
从而保证范围拒绝不因缺路径误通过；结束释放票。不改 Hodgepodge 或生产寻路器。
`_work/board-search-baseline-fixture-ticket.log`（1m 29s）缺少 Forge chunk callback，
`requestTicket` 抛出 `Invalid ticket request`；现于 init 注册回调，复用已验证的路径范围专项做法。

有效基线 `_work/maid-board-search-smoke/baseline-seed-0-1796384585179/result.txt=FAIL`，
`_work/board-search-baseline.log` 为 `BUILD FAILED in 1m 51s`，`SUMMARY cases=8 failures=6`。
全部组的完整区块检查通过，全部原生路径均非空；家园 20 格、偏移中心、占座选远盘及
中国 / 国际象棋均漏选，非家园 9 格误入选。7 格近盘和家园外拒绝正确。

修复后 `_work/maid-board-search-smoke/fixed-seed-0-1796384863088/result.txt=PASS`，
`SUMMARY cases=8 failures=0`；所有接受组成功建立原生路径并核对座位终点，非家园 9 格正确拒绝。
`_work/board-search-fixed.log` 为 `BUILD SUCCESSFUL in 3m 48s`，37 项任务，
16 项执行、21 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-ac37bcf-master+ac37bcf857-dirty.jar` 包含生产 goal 且不含 smoke 类，
SHA256 为 `771F278B26C22AA7953FD2AE0DD3CF71F27F9115A0AC03890AB8D5DCFF1242A7`。
`downgradeApiJar` 仍有既有非 API 类型缺失诊断，任务与完整构建成功。

实际构建和专用服使用 JDK 25；专项 source / target8 仅绕过本地 `ct.sym` 限制，
不作为 Java17 运行证据。本轮验证注册任务创建的真实生产 goal、世界候选、占座与原生路径，
不扩称自动调度、完整行走入座、真人联机或完整 GTNH 整包验收。

## 262. P3：普通农场接受 Crop 类型的非 BlockCrops 种子

2026-12-04。上游 `entity/task/TaskNormalFarm#isSeed` 按 Forge `PlantType.CROP` 与非空气植物识别，
`canPlant` 按底座支持判断；本端额外要求 `BlockCrops`，漏掉原版南瓜和西瓜茎。
上游与本端 `TaskMelon` 均只负责果实收获，种茎属于普通农场职责。

真实 1.7.10 源码核对：`ItemSeeds` 实现物品 `IPlantable`，除下界疣为 `Nether` 外返回 `Crop`；
`BlockStem` 继承 `BlockBush`，不是 `BlockCrops`，`BlockBush#getPlantType` 明确将两种茎列为 `Crop`。
`Block#canSustainPlant` 在底座 y+1 查询植物与类型，`Crop` 支持 farmland。
本端通过物品 `IPlantable#getPlant` / `getPlantType` / `getPlantMetadata` 映射上游 block plantable，
保留 seed handler 优先与既有收获逻辑；底座 handler 路由另列未完成项。

新增独立 `MaidFarmSeedSmoke` 与 init script，使用真实 WorldServer、注册普通农场及其生产 goal。
12 组包含主手南瓜、副手西瓜替换草丛、可用小背包槽小麦、自定义非 BlockCrops Crop 植物与目标 metadata3；
验证实际方块、扣一份种子、对应手挥动和目标坐标查询。拒绝 Plains 却返回 BlockCrops 的错误类型、
空气 / null 植物、null / 零数量栈；回归普通 Item 的旧 seed handler void 回调、handler 否决和内置下界疣。
baseline / fixed 仅改变标签，执行相同矩阵。自定义探针仅为专项注册的扩展，不代表已发布附属模组。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-seed-smoke.gradle -PfarmSeedSmokeNativeJdk=true -PfarmSeedCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-seed-smoke.gradle -PfarmSeedSmokeNativeJdk=true -PfarmSeedCase=fixed spotlessApply build runServer --offline --no-problems-report
```

有效基线 `_work/maid-farm-seed-smoke/baseline-seed-0-1796385183420/result.txt=FAIL`，
`_work/farm-seed-baseline.log` 为 `BUILD FAILED in 3m 26s`，`SUMMARY cases=12 failures=4`。
南瓜、西瓜、自定义 Crop 非 BlockCrops 植物未识别，Plains 却返回 BlockCrops 的探针被误收；
小麦背包种植、内置下界疣、旧 handler 回调与否决、其余无效种子拒绝均通过。

修复后 `_work/maid-farm-seed-smoke/fixed-seed-0-1796385396841/result.txt=PASS`，
`SUMMARY cases=12 failures=0`。主手南瓜、副手西瓜替草丛、背包小麦与扩展 Crop 均真实放置，
metadata 正确，3 份种子减至 2 份，对应工作手挥动；扩展 metadata 在目标坐标查询一次。
Plains 类型正确拒绝，旧 handler 与下界疣回归通过。
`_work/farm-seed-fixed.log` 为 `BUILD SUCCESSFUL in 3m 11s`，37 项任务，
16 项执行、21 项 up-to-date，配置缓存保存，生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-4239b81-master+4239b813a9-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `2AB7A5B7B2F202D8E9B48385886C623108C95F27F3997CD7CE1AAE2379473401`。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，任务与完整构建成功。

实际构建和服务端使用 JDK 25，专项 source / target8 为本地 `ct.sym` 绕行，不作为 Java17 运行证据。
所有地块均在 2.5 格实际交互范围内；本轮验证真实生产 goal 的选种、放置与库存行为，
不扩称自动调度、自然行走、完整 GTNH 整包或外部已发布附属验收。

## 263. P3：普通农场底座判定与种子放置分别分派

2026-12-04。上游 `entity/task/TaskNormalFarm#canPlant` 先按支持方块查询 block crop handler，
存在时直接采用其裁决；`plant` 则按 seed item handler 分派实际放置。本端此前在两处均先查种子，
导致底座允许 / 否决被忽略，并让种子 gate 覆盖底座规则。

真实 1.7.10 源码核对 `World#getBlock(int,int,int)` 与
`Block#canSustainPlant(IBlockAccess,int,int,int,ForgeDirection,IPlantable)`；
复用既有 `SpecialCropManager` 的两个注册表。公开回调继续接收本端作物高度，底座为 y-1，
保持 `IFarmTask` 和下界疣现有约定。无底座处理器时保留 seed gate 兼容入口，
有底座处理器时其 false 不回退；工作时重新读取当前底座。实际放置始终只分派种子处理器。
默认分支独立检查物品可种植性及非 null / air 植物，底座允许普通物品也不发生强转异常或扣种。

独立 `MaidBaseCropRouteSmoke` 使用真实 WorldServer 和注册普通农场。15 组中前 10 组走生产 goal，
验证底座单独允许 / 否决、底座与种子两向冲突、选点后换底座、无底座的旧 void 回调 / 否决、
继承默认底座规则、默认土壤与背包种植。检查真实方块 metadata、原槽成本 1 / 2 和工作手挥动；
底座的两个 plant 入口若被误调用立即失败，种子 gate 仅统计目标坐标以排除正常扫描噪声。
后 5 组直接调用 API，验证底座允许的普通物品、null / 零数量栈、null / air 植物均安全返回零成本。
这 5 组刻意不经过生产种子过滤，不能计作自动工作场景。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-base-crop-route-smoke.gradle -PbaseCropRouteSmokeNativeJdk=true -PbaseCropRouteCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-base-crop-route-smoke.gradle -PbaseCropRouteSmokeNativeJdk=true -PbaseCropRouteCase=fixed spotlessApply build runServer --offline --no-problems-report
```

有效基线 `_work/maid-base-crop-route-smoke/baseline-seed-0-1796385811747/result.txt=FAIL`，
`_work/base-crop-route-baseline.log` 为 `BUILD FAILED in 4m 9s`，`SUMMARY cases=15 failures=10`。
底座单独允许 / 否决、两向冲突及工作前换底座 5 组均失败；5 组直接 API 也因底座裁决被忽略失败。
无底座旧入口、继承默认规则和默认土壤 / 种植回归 5 组通过，无夹具前置失败。

修复后 `_work/maid-base-crop-route-smoke/fixed-seed-0-1796386138350/result.txt=PASS`，
`SUMMARY cases=15 failures=0`。底座否决成功阻止 seed allow；底座允许绕过 seed veto，
由副手种子回调放置 metadata5、扣 2 份并挥副手。底座变化后未放置 / 扣种 / 挥手，
无底座旧 void 回调仍调用一次、成本 1；默认背包种植 metadata3 与原槽扣种通过。
5 组直接 API 均经底座允许后在默认分支安全返回零成本，所有底座 plant 入口均未被误分派。
`_work/base-crop-route-fixed.log` 为 `BUILD SUCCESSFUL in 4m 15s`，37 项任务，
16 项执行、21 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-0e7dfb4-master+0e7dfb46fe-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `EF972149D83E6DB5DD70F063382A23B15B81374224DEDB479CA7FE57CF4408FF`。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，任务与完整构建成功。

实际构建和服务端使用 JDK 25；专项 source / target8 为本地 `ct.sym` 绕行，不建立 Java17 运行证据。
目标均在实际 2.5 格工作范围内，本轮验证处理器分派及真实种植 / 库存行为，
不扩称自动调度、自然行走、完整 GTNH 或已发布附属模组验收。
默认放置仍为本端 `placeCrop`，原生物品放置 hook 和目标语义另列 TODO；
本片没有以额外可替换空间 / 土壤限制覆盖自定义底座裁决。

## 264. P3：火把任务在寻位与到达时请求外部补给

2026-12-04。上游 `MaidTorchMoveTask#start` 和 `MaidTorchPlaceTask#start` 均经
`ItemsUtil.getStack` / `findStackSlot` 查询火把，空库存时通过真实 `MaidInvWrapper` 发布
`MaidRequestItemEvent`；声明返回类型为 `CombinedInvWrapper` 不妨碍该路径。
本端此前只查本地库存，且 `continueExecuting` 在途中耗尽后立即取消路径，使到达时的请求不可达。

复用已有 1.7.10 `MaidInventory#findItemOrRequest`：在服务端 Forge 总线发布请求，监听器实际把物品
转入可用槽并上报后再复扫库存。寻位请求受既有扫描冷却限制；途中不再以库存中断路径，
到达才重新查库存或请求，实际成功放置后仍按原槽扣一份并挥对应手。
到达时暂未取得补给则保留当前目标，后续动作可重新请求并继续放置，
对应上游仅在持有火把的成功分支清除目标；目标失效仍由既有继续条件终止。
`TaskTorch#getConditions` 保持只读。原生 `PathNavigate` / `PathEntity`、
`World#getBlockLightValue_do` / `calculateSkylightSubtracted` 与 Forge 区块票 API 均经当前源码核对。

`getAvailableInv(false)` 的真实包装顺序为背包在双手前；新增显式 `handsFirst` 重载保持这一顺序，
并让请求后的复扫采用相同顺序，已有无顺序参数的调用保留其原约定。

独立 `MaidTorchRequestSmoke` 的最终 8 组覆盖空库存补给后实际放置、无供给时请求一次及扫描冷却、
已有库存不请求、途中移除库存后到达立即 / 延迟补给成功、任务条件只读和只上报未转移的拒绝。
提供者为专项 Forge 监听器，校验火把过滤器及 `maxCount=-1`，把外部 4 份火把实际转入背包或副手；
检查真实直立火把 metadata5、原槽余量及对应手挥动。重复 12 次途中生命周期调用必须保持零请求。
延迟补给组首次到达请求失败后要求无放置 / 消耗 / 挥手且目标继续有效；
提供者随后可用时直接再次执行当前目标，请求第二次并真实放置，成功后结束目标。
新增同时持有背包 / 主手 / 副手火把的真实放置案例，要求先消耗背包，双手数量不变。
脚本 baseline / fixed 只改变标签；本次初始基线先运行前 7 组，复核包装顺序后补入第 8 组。
最终复核还将原“到达缺货后结束”断言改为保留目标后延迟补给恢复，案例总数仍为 8。

前置使用 Forge init callback 和 5 张票保活 `cx/cz=-4..5` 的 100 个区块，覆盖女仆位置的
原生 range64+8 完整 XYZ 搜索框；每组要求实际光照 <9、原生路径完整到达目标格。
专项直接调用注册任务创建的生产 goal，并在到达阶段显式定位女仆，不使用假路径或导航子类，
不作为自然行走或自动调度验收。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-torch-request-smoke.gradle -PtorchRequestSmokeNativeJdk=true -PtorchRequestCase=baseline runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-torch-request-smoke.gradle -PtorchRequestSmokeNativeJdk=true -PtorchRequestCase=fixed spotlessApply build runServer --offline --no-problems-report
```

有效基线 `_work/maid-torch-request-smoke/baseline-seed-0-1796386730626/result.txt=FAIL`，
`_work/torch-request-baseline.log` 为 `BUILD FAILED in 3m 41s`，`SUMMARY cases=7 failures=5`。
空库存与无提供者均未请求；途中丢失库存的两组提前取消路径；只上报未转移案例也未进入请求。
已有库存放置、只读条件两组通过，所有实际光照及原生路径前置通过。

最终 `_work/maid-torch-request-smoke/fixed-seed-0-1796387533421/result.txt=PASS`，
`SUMMARY cases=8 failures=0`。空库存提供 4 份后真实放置并余 3；途中连续 12 次检查无请求，
到达立即供给与首次失败后恢复供给均放置 metadata5、扣副手一份并挥副手。
延迟供给首次请求保持目标，第二次请求成功后才结束；背包与双手同时有货时仅扣背包。
无提供者的寻位扫描冷却、只上报未转移的拒绝和只读 UI 均通过。
`_work/torch-request-final.log` 为 `BUILD SUCCESSFUL in 3m 21s`，37 项任务，
14 项执行、23 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-11462bd-master+11462bdb7b-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `4661A924A8413E7BE1F39CE5637A09C2B6B89C6E373CAC7EA34FB2D205CE1C4C`。
此前 `_work/torch-request-fixed.log` 的 8/8 及完整构建通过只覆盖初版，最终生命周期以上述结果为准。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，最终完整构建成功。

实际构建和专用服使用 JDK 25，专项 source / target8 仅为本地 `ct.sym` 绕行，
不建立 Java17 运行证据。本片验证真实生产 goal、原生路径、实际放置和物理库存转移，
不扩称自然行走、自动调度、完整 GTNH 整包或已发布外部存储模组验收。

## 265. P3：挤奶任务请求外部空桶并按阶段选择库存顺序

2026-12-04。直接核对上游 `entity/ai/brain/task/MaidMilkTask`：启动检查使用
`getAvailableInv(true)`，实际挤奶使用 `getAvailableInv(false)`，两者均经 `ItemsUtil`
在缺少空桶时发布请求。本端此前两处共用仅本地、双手优先的 `findItem`。
现使用已验证的 `MaidInventory#findItemOrRequest(predicate, handsFirst)`，启动双手在前，
实际动作背包在前；监听器需实际转入物品并上报，随后按该阶段顺序复扫。
途中只保持导航和目标检查，不逐 tick 请求；到达才再次找空桶。
`TaskMilk#getConditions` 仍只读，保留现有输出槽保护、原槽扣一份及来源手挥动。

真实 1.7.10 `PathNavigate#getPathToXYZ` / `tryMoveToEntityLiving` 和 `World` 源码核对：
XYZ 搜索框为 follow-range+8，以 floor(posY) 为中心；实体路径为 follow-range+16，
以 floor(posY+1) 为中心。本片复用实际 API 与已有库存事件，没有新增运行时依赖。

本片通过源码直接确认差距，不另运行失败基线；专项实际结果在运行后记录。

新增独立 `MaidMilkRequestSmoke` 与 init script，8 组覆盖空库存补给后产奶、途中移出空桶后
到达补给成功 / 无供给、实际动作优先背包、现有副手空桶不请求、无提供者的扫描冷却、
只上报未实际转移的拒绝和 12 次 UI 条件只读。提供者为专项 Forge 事件监听器，
检查 `maxCount=-1` 及空桶过滤器，将外部计数库存实际转入可用背包 / 副手槽并报告。
途中原桶转出至外部库存，逐例核对本地空桶 + 奶桶 + 外部空桶总数，防止丢失或复制；
同时检查真实成年牛存活、原槽余量、对应手挥动及失败时无产出。

夹具通过 Forge callback 与 6 张票保活 `cx/cz=-5..5` 共 121 区块，每票至多 24 个，
并在每个场景实际核对完整实体搜索框和真实可见成年牛、完整原生目标格路径。
Brain 的附近实体快照受控设置为该牛，调用注册任务创建的真实生产 goal；
到达阶段显式定位女仆，不使用假 Path / 导航子类，不扩称自然行走、感知器发现或自动调度验收。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-milk-request-smoke.gradle -PmilkRequestSmokeNativeJdk=true -PmilkRequestCase=fixed spotlessApply build runServer --offline --no-problems-report
```

实际结果 `_work/maid-milk-request-smoke/fixed-seed-0-1796388002987/result.txt=PASS`，
`SUMMARY cases=8 failures=0`。空库存转入 4 桶后余 3 空桶与 1 奶桶；途中移出原桶，
到达补给后余 4 空桶与 1 奶桶，总容器数保持 5，无供给时仍全部留在外部库存且无奶 / 挥手。
主手 2 桶与背包 3 桶并存时，仅背包减至 2，主手不变；现有副手消耗与挥手正确。
缺提供者扫描仅请求一次，20 次冷却检查不再请求；只上报未转移与只读 UI 均通过。

`_work/milk-request-fixed.log` 为 `BUILD SUCCESSFUL in 4m 6s`，37 项任务，
19 项执行、18 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-9a39e2a-master+9a39e2a3fb-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `F428F96DE0C75272E4C64217D2A499E8314CF6C28A1002094D022C17E95023A1`。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，任务与完整构建成功。

实际构建与专用服使用 JDK 25；专项 source / target8 仅为本地 `ct.sym` 绕行，
不建立 Java17 运行证据。验证范围为受控感知快照下的生产 goal、真实路径与物理桶交换，
不扩称自动调度、自然行走、完整 GTNH 整包或已发布外部存储附属验收。

## 266. P3：繁殖投喂在选择与到达时请求外部食物

2026-12-04。上游 `entity/ai/brain/task/MaidFeedAnimalTask` 在候选过滤及实际近距离投喂时
分别调用 `ItemsUtil.isStackIn` / `getStack`，库存均为 `getAvailableInv(false)`，故缺粮可发请求。
本端原 `eligible` 同时用于选目标和途中继续条件，只调用本地 `foodSlot`，缺粮还会提前取消路线。
现拆分动物就绪判定与请求入口：在原 `12 + random(12)` 次检查退避后的候选选择、实际到达时
调用 `MaidInventory#findItemOrRequest(animal::isBreedingItem, false)`，保持背包在双手前；
途中不请求且不按库存取消，工作前再核对存活 / 可见 / 范围 / 年龄 / 求偶状态。

上游 `MaidFeedAnimalTask` 在到达分支最后无条件清除 `feedEntity`，包括未取得食物的情况；
因此本端到达缺粮时结束当前动作，不能照搬火把保留目标的语义。成功仍只消耗原槽一份并
调用原生 `EntityAnimal#func_146082_f(null)` 进入 600 tick 求偶状态，保持来源手挥动和既有成就。
真实 1.7.10 `EntityAnimal` 源码核对 `isBreedingItem(ItemStack)`、`getGrowingAge()`、`isInLove()`
及该回调；路径继续使用实际 `PathNavigate`，没有新增 Minecraft API 或运行依赖。
种群控制保持原只读查询，其补给路径和真实上游调度节奏单列 TODO，不将其逐 tick guard 变成请求。

新增 `MaidAnimalFeedRequestSmoke` 8 组：初始空库存补给后投喂、途中把原粮转出再到达补给成功 /
无提供者、背包优先于双手、无供给扫描退避、只上报未转移的拒绝、任务 UI 只读、
工作前动物变成幼体的拒绝。专项提供者监听真实 Forge 请求并实际把外部库存转入可用槽；
统计本地食物 + 外部食物 + 已消耗食物守恒，检查真实动物求偶状态、挥手和原槽数量。
无供给扫描重复检查 10 次，严格小于原最小 12 次冷却；途中重复 12 次继续 / 更新，要求零请求。

夹具复用 Forge callback、6 张每张至多 24 区块的票保活 121 区块，核对完整 follow-range+16
搜索框、真实成年牛可见性和完整原生目标格路径。Brain 附近实体快照受控，直接调用注册任务
创建的生产 goal，到达显式定位；不使用假路径或导航替身，不扩称自动感知 / 调度或自然行走。
本片直接核对源码差距，不另运行失败基线。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-animal-feed-request-smoke.gradle -PanimalFeedRequestSmokeNativeJdk=true -PanimalFeedRequestCase=fixed spotlessApply build runServer --offline --no-problems-report
```

实际 `_work/maid-animal-feed-request-smoke/fixed-seed-0-1796388406466/result.txt=PASS`，
`SUMMARY cases=8 failures=0`。初始提供 4 份后剩 3，真实牛进入求偶；途中原粮转出，
12 次检查无请求，到达补给后剩 4、消耗 1，总量 5；无供给时 5 份全留外部且不求偶 / 挥手。
背包 3、主手 2、副手 4 同时存在时，仅背包减至 2，总数 8 加成本 1 保持 9。
扫描退避、只上报未转移、只读 UI 与工作前幼体拒绝均通过。

`_work/animal-feed-request-fixed.log` 为 `BUILD SUCCESSFUL in 3m 43s`，37 项任务，
19 项执行、18 项 up-to-date，配置缓存保存；生产及专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-59f3bc2-master+59f3bc23fb-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `2A24DA7770B8B010E2933810694EE6ABF33C422FF7FC289A6B15ED14AEA603F8`。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，任务与完整构建成功。

实际构建和专用服使用 JDK 25；专项 source / target8 仅为本地 `ct.sym` 绕行，
不建立 Java17 运行证据。验证边界为受控快照、显式到达下的真实生产 goal、原生路径与物理投喂，
不扩称自然行走、自动感知 / 调度、完整 GTNH 整包或已发布附属验收。

## 267. P3：种群控制选敌接入外部食物请求

2026-12-04。上游 `entity/task/TaskFeedAnimal#findFirstValidAttackTarget` 在数量门槛、
成年与可求偶判定后，经 `ItemsUtil.isStackIn(maid.getAvailableInv(false), animal::isFood)`
确认食物；缺粮时真实 `MaidInvWrapper` 会发 `MaidRequestItemEvent`，并在外部物理转移后复扫。
本端此前种群控制单独使用只读 `foodSlot`，现在与繁殖选点共用已有背包优先请求入口。
删除不再使用的本地只读 helper；继续条件、移动与攻击分支不加入库存请求，攻击不消耗食物。

用本地官方 1.20.1 client.jar 和 Mojang mappings 实际反汇编 `StartAttacking`、`OneShot`、
`Brain` 与生成的 `BehaviorBuilder`：选敌条件只有攻击目标缺失和不可达记忆已注册，
没有失败冷却或 WALK_TARGET 缺失条件。finder 未找到食物 / 目标返回 false 后仍为 STOPPED，
可在下次启用的 Brain tick 重试；成功设置 ATTACK_TARGET 后才由记忆门阻止再次查询。
client.jar 实际 SHA1 与官方 version 元数据均为 `0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838`，
反汇编及来源记录位于 `_work/population-request-audit/`，未声称实际运行上游 1.20。

核对当前真实 1.7.10 `EntityAITasks` 源码：默认 tickRate3，未运行 goal 在有效调度轮次调用
`shouldExecute`，运行中调用 continue / update。本片保留该平台节奏，不新增上游没有的冷却；
直接生命周期调用的请求次数不能换算成自动调度请求频率。沿用 `EntityMaid#attackEntityAsMob`
及现有战斗 API，没有新增运行依赖。繁殖原有 12–23 次检查冷却和实际投喂分支保持原语义。

本片通过源码和实际字节码直接确认差距，不另启动失败基线。

新增 `MaidPopulationRequestSmoke` 6 组，使用注册任务优先级 6 的生产 goal：外部实际转入
4 份小麦后选敌并攻击、已有副手粮不请求、无提供者连续 4 次选敌均请求、原生路线启动后
移走库存并重复 12 次继续 / 更新不请求且到达仍攻击、只上报未转移拒绝、无武器 / 未达数量
门槛 / 幼体在请求前拒绝。真实木剑使成年牛受到非致命伤害，所有攻击均未消耗食物。
数量配置采用合法最小值 6，夹具以 1 成年牛和 3 幼牛达到上限减 2，结束时恢复配置。
实际 WorldServer、121 个保活区块和完整原生路径已核对；Brain 快照受控、到达显式定位，
不使用假导航，不扩称自然行走或自动调度验收。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-population-request-smoke.gradle -PpopulationRequestSmokeNativeJdk=true -PpopulationRequestCase=fixed spotlessApply build runServer --offline --no-problems-report
```

实际 `_work/maid-population-request-smoke/fixed-seed-0-1796388978208/result.txt=PASS`，
`SUMMARY cases=6 failures=0`，每次成功攻击牛的生命值从 10 降至 4，食物总数不变。
先行生产完整构建 `_work/population-request-build.log` 成功，耗时 3m26s，34 项任务，
17 项执行、17 项 up-to-date；随后上述完整构建与专项日志 `_work/population-request-fixed.log`
为 `BUILD SUCCESSFUL in 1m 46s`，37 项任务，5 项执行、32 项 up-to-date，配置缓存保存。
生产和专项 Checkstyle 均零 error。发布 JAR
`touhou_little_maid-8c8e309-master+8c8e3098b9-dirty.jar` 包含生产类且不含 smoke 类，
SHA256 为 `A4F4D4CB553C335EDDA12985694051B9055E3998F0D499384409C640E303F831`。
`downgradeApiJar` 的既有非 API 类型缺失诊断仍存在，任务和完整构建成功。
构建及实际专用服均为 JDK 25；专项 source / target8 只是本地 `ct.sym` 绕行，
不建立 Java17、完整 GTNH 整包或外部附属验收证据。

## 268. P3：默认农场种植接入原生放置检查与回调

2026-12-04。对照上游 `entity/task/TaskNormalFarm#plant`、
`api/task/ISpecialCropHandler#plant` 与 `EntityMaid#placeItemBlock`：默认种植直接执行
`BlockItem.place`，具备目标重定向、存活 / 碰撞检查、metadata 和放置回调。本端此前
`placeCrop` 直接 setBlock，扩展植物的原生否决和初始化未执行。本片给
`MaidBlockPlacement` 新增农场入口，普通默认分支、继承默认的 seed handler 和内置下界疣
共用它；原有自定义 void / 明确成本回调维持动态分派，底座 handler 仍只裁决候选。

核对真实 1.7.10 `World#canPlaceEntityOnSide`、`Block#canReplace` / `onBlockPlaced`、
`BlockBush#canPlaceBlockAt` / `canBlockStay` 和 `ItemBlock#placeBlockAt`：最终目标先执行
碰撞、可替换和原生存活检查，再计算 metadata、执行 placed-by / post。不可替换的原点击格
按 UP 重定向，保留原 world-space hit，替换时 hitY1、上移后 hitY0。ItemBlock 种子使用
其 backing block、metadata 和动态 placeBlockAt；普通 IPlantable 种子用最终坐标查询植物与
metadata，并显式适配同样的 placed-by / post 流程。旧 ItemSeeds / ItemSeedFood 的 onItemUse
要求 air、固定 metadata0 且自行扣栈，不能用它代替本片入口，否则会回归草丛替换与扩展 metadata。

回调收到真实源栈，保留 NBT 与额外数量变更；helper 报告成本 1，由原 farm AI 对实际原槽扣种
并挥手，不重复标准扣种。放置动作成功后即使 post hook 移除 / 改变自身方块仍算成功，
沿用 native ItemBlock 语义。方块食物入口的消费契约保持原实现；共用未生成 / 未缓存的
北向 FakePlayer actor 与播放声音函数，不新增完整玩家 PlaceEvent snapshot 包装链。

本片以源码及官方 1.20.1 实际反汇编确认差距，不额外运行失败基线。反汇编文件为
`_work/placement-1.20.1/planting-javap.txt` 与 `planting-context-javap.txt`。
版本边界：1.7.10 isReplaceable 与 canReplace 不具备上游 contextual BlockState API；
旧碰撞检查先于 metadata，无法覆盖任意第三方未放置状态的碰撞。BlockBush 存活以植物 block
作为 IPlantable 查询底座，与候选时 seed item 的对象身份可能不同，保留真实 native gate。
原版 CropBlock 在 1.20 还要求亮度至少 8 或可见天空，旧 BlockCrops / BlockBush 只检查底座，
该明确差异单列后续工作；本片不声称所有版本存活规则或第三方玩家身份等价。

新增 `MaidFarmPlacementSmoke` 16 组，直接使用注册普通农场创建的生产 goal：原生 canReplace
否决；metadata3 经 onBlockPlaced 变5，placed-by / post 顺序与源栈 NBT；hook 额外减1加
AI 标准减1；动态 ItemBlock 允许 / 拒绝；真实牛的实体碰撞与不重叠对照；原点击格被占时
UP 重定向及上方也阻挡的拒绝；无底座 handler 保留旧候选 gate；继承默认、旧 void、
明确成本和 seed veto 四种回调；真实下界疣；post hook 移除自身仍消耗一次。
UP 组使用坐标敏感种子，原格 getPlant 返回 air、最终上方返回植物，证明动作没有先在原格
重复否决。实体碰撞和上方阻挡组均先证明生产 goal 能选中地块，避免候选预过滤制造假通过。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-seed-smoke.gradle -PfarmSeedSmokeNativeJdk=true -PfarmSeedCase=fixed spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-placement-smoke.gradle -PfarmPlacementSmokeNativeJdk=true -PfarmPlacementCase=fixed spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-base-crop-route-smoke.gradle -PbaseCropRouteSmokeNativeJdk=true -PbaseCropRouteCase=fixed runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-special-crop-planting-smoke.gradle -PspecialCropPlantingSmokeNativeJdk=true -PspecialCropPlantingCase=fixed runServer --offline --no-problems-report
```

新专项 `_work/maid-farm-placement-smoke/fixed-seed-0-1796389789671/result.txt=PASS`，
`SUMMARY cases=16 failures=0`。真实源栈 NBT 保留，metadata5，正常4份减至3、额外回调成本
从4减至2，拒绝均维持4且不挥手；ItemBlock 动态回调在 by/post 之前仅执行一次。
种子回归 `_work/maid-farm-seed-smoke/fixed-seed-0-1796389662927/result.txt=PASS`，
`SUMMARY cases=12 failures=0`，覆盖草丛替换、扩展metadata、旧种子回调和真实下界疣。
底座路由 `_work/maid-base-crop-route-smoke/fixed-seed-0-1796389902231/result.txt=PASS`，
`SUMMARY cases=15 failures=0`；旧回调兼容
`_work/maid-special-crop-planting-smoke/fixed-seed-0-1796389993648/result.txt=PASS`，
`SUMMARY cases=16 failures=0`。对应日志 `_work/farm-placement-base-route.log`、
`_work/farm-placement-special.log` 分别为 `BUILD SUCCESSFUL in 1m 25s` / `1m 37s`，
各16项任务、2项执行、14项 up-to-date，配置缓存保存；本片4套真实服专项合计59组全部通过。

先行生产完整构建 `_work/farm-placement-build.log` 成功，耗时2m53s、34项任务，
16项执行、18项 up-to-date；最终生产修改后的种子专项和完整构建
`_work/farm-placement-seed.log` 成功，耗时3m11s、37项任务，14项执行、23项 up-to-date。
新专项和完整构建 `_work/farm-placement-fixed.log` 为 `BUILD SUCCESSFUL in 1m 24s`，
37项任务，5项执行、32项 up-to-date，配置缓存保存。生产、种子和新专项 Checkstyle 零 error。
发布 JAR `touhou_little_maid-3745b16-master+3745b166ed-dirty.jar` 包含生产 helper、不含 smoke 类，
SHA256 为 `2CF512318142AE0E1667B58E84C78A5770E33473E399F203C18AA305AB70C90F`。
已知 `downgradeApiJar` 非 API 类型缺失诊断仍存在，任务和完整构建成功。

构建及真实专用服均使用 JDK25；专项 source / target8 是本地 ct.sym 绕行，不建立 Java17
运行证据。验收为近距离地块、直接生产 goal 生命周期、真实世界 / 库存 / 回调，
不扩称自然行走、自动调度、完整 GTNH 整包或所有第三方作物验收。

## 269. P3：对齐原版作物放置时的光照存活检查

2026-12-04。接续第268节的默认原生放置适配：官方1.20.1 `CropBlock#canSurvive`
要求实际放置格 `getRawBrightness(pos,0)>=8 || canSeeSky(pos)`，再检查底座。
小麦直接使用该类，胡萝卜、马铃薯继承它且未覆写此规则；`StemBlock` / `NetherWartBlock`
继承 BushBlock，无此放置光照门。Forge userdev 对应补丁没有改变该区分，实际反汇编及补丁
位于 `_work/placement-1.20.1/` 和 `_work/farm-survival-next/`。旧1.7.10 `BlockCrops`
继承的 `BlockBush#canBlockStay` 只查底座，原有生长 tick 的9亮度条件也不能代替放置时的8。

核对真实1.7.10 `World#getFullBlockLightValue` 调用 `Chunk#getBlockLightValue(...,0)`，
对应上游不减昼夜的 raw brightness；`getBlockLightValue_do(...,false)` 仍会扣
`skylightSubtracted`，不能替用。旧 `canBlockSeeTheSky` 只查高度图，不判断无天空维度，
因此见天空分支同时要求 `!world.provider.hasNoSky`。最终坐标须先完成 UP 重定向，
在写方块、metadata / placed-by / post 回调、声音与扣种前读取现场光照。

`MaidBlockPlacement` 的农场和通用 ItemBlock 放置入口共用此检查，精确按
`Blocks.wheat` / `Blocks.carrots` / `Blocks.potatoes` 身份适配。候选选择、底座 handler
裁决和自定义 seed plant 覆写维持原契约，不按 `instanceof BlockCrops` 给第三方植物统一
施加阈值。本片对齐女仆默认放置动作，不改变全局作物存活、随机生长或已有作物的世界 tick。
本片直接根据源码差距实施，不另运行失败基线。

新增 `MaidFarmSurvivalSmoke` 16组：15组调用注册普通农场的真实生产goal，另1组明确标为
`DIRECT_HELPER`，只验通用 ItemBlock `place` 入口的7拒绝 / 8允许及其自扣一次契约。
生产组覆盖三种作物的7 / 8边界、夜间屋檐天空散射光、真实下界高处先黑暗后照亮、
全黑南瓜茎 / 西瓜茎 / 下界疣 / 扩展 BlockCrops、旧自定义与继承默认seed handler、
选择后到动作前亮度8→7与7→8。原生更新需完整±17区块加载；夹具实际加载邻区，
用真实石室 / 屋檐和荧石，通过 `World#func_147451_t` 更新，不写入光照数组。
每案记录原始 / 昼夜修正亮度、保存的方块光 / 天空光、旧高度图见天空与维度hasNoSky。

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-survival-smoke.gradle -PfarmSurvivalSmokeNativeJdk=true -PfarmSurvivalCase=fixed spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-seed-smoke.gradle -PfarmSeedSmokeNativeJdk=true -PfarmSeedCase=fixed runServer --offline --no-problems-report
```

实际 `_work/maid-farm-survival-smoke/fixed-seed-0-1796390529997/result.txt=PASS`，
`SUMMARY cases=16 failures=0`。密室实际raw7拒绝、raw8成功；夜间屋檐下raw13、修正2、
savedSky13、savedBlock0、旧见天空false仍成功。真实Nether的(16,200,16)旧见天空true，
但hasNoSky=true、raw0时拒绝，加入真实光源至raw8后成功。黑暗其它植物及自定义处理器成功，
继承默认的小麦处理器被拒绝，工作时光变化与独立通用入口对照全部通过。
相关种子回归 `_work/maid-farm-seed-smoke/fixed-seed-0-1796390674993/result.txt=PASS`，
12组全部通过；`_work/farm-survival-seed.log` 为 `BUILD SUCCESSFUL in 1m 29s`，
16项任务，1项执行、15项 up-to-date，配置缓存保存。本片合计28组通过。

先行生产完整构建 `_work/farm-survival-build.log` 为 `BUILD SUCCESSFUL in 3m 23s`，
34项任务，17项执行、17项 up-to-date；完整构建及专项 `_work/farm-survival-fixed.log`
为 `BUILD SUCCESSFUL in 1m 55s`，37项任务，5项执行、32项 up-to-date，配置缓存保存。
生产与新专项Checkstyle均零error。发布JAR
`touhou_little_maid-61539da-master+61539dab34-dirty.jar` 包含生产helper且不含smoke类，
SHA256为 `4C64A248FA5B316FD2F4318CF7A8A1126166A05EF491557CFC37DE53C19487C6`。
`downgradeApiJar` 的既有非API类型缺失诊断仍存在，任务和完整构建成功。

构建与实际专用服均使用JDK25，专项source / target8仅绕行本地ct.sym，不证明Java17运行。
验收范围为受控原生光场、近距离生产goal生命周期与真实库存；未验证自动调度 / 自然行走，
也不扩称任意第三方光引擎、全局作物生长或完整GTNH整包验收。

## 270. P3：对齐农场目标重试与播种生命周期

对照上游 `MaidFarmPlantTask` 后修正 `EntityAIMaidFarm`：`continueExecuting` 不因临时缺种
而取消仍有效的目标；到达后缺种或所有当前种子都被 `canPlantAtWorkSite` 否决时保留目标，
供补充种子或回调状态改变后重试。第一个通过回调的种子表示动作已尝试，即使
`plantAtWorkSite` 返回 0 也挥手并清目标，但不扣除库存。收割后同一 update 继续尝试补种；
收割和播种分别触发农场成就。

先核对 1.7.10 `EntityAIBase`、`EntityAITasks` 与本端导航 / `MaidInventory` 实际接口；本片只调整
生产 AI 的生命周期，不引入新 Minecraft API。新增 `MaidFarmLifecycleSmoke`，在真实
`WorldServer`、注册普通农场 goal 与实际库存上检查：缺种后补种重试、回调 veto 后重试、
零成本有效播种、收割后同轮补种、无种子收割清目标。5 组均通过。

```powershell
.gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-lifecycle-smoke.gradle -PfarmLifecycleSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

`_work/farm-lifecycle-fixed.log`：`BUILD SUCCESSFUL in 1m 36s`，37 项任务；结果目录
`_work/maid-farm-lifecycle-smoke/fixed-1796395280853/` 的 `observations.txt` 与 `result.txt`
记录 5/5 通过。服务端运行于 JDK 25；专项 source / target 8 是本地 `ct.sym` 绕行，不代表
Java 17 运行验证。夹具明确使用 `explicitPositionControl=true`、`naturalTravel=false`，因此只证明
生产 goal 的真实服务端生命周期与库存行为，不覆盖自然行走或远程寻路。

## 271. P3：方块食物目标的随机备用寻路

对照上游 1.20.1 `MoveToTargetSink`：目标路线为空时尝试一次
`DefaultRandomPos.getPosTowards(10, 7, target, π/2)`；备用路线建立后仍保留原始 `WALK_TARGET`，
以便备用路径结束后重新尝试目标路线。直接路线和备用路线都为空时才放弃该目标。该差距此前列在
第 249 节。

核对 Forge 1.7.10 反编译接口：`RandomPositionGenerator.findRandomTargetBlockTowards(EntityCreature, int, int, Vec3)`
及 `PathNavigate#getPathToXYZ` 均可用。方块食物 goal 仅在远端原目标路径为空时调用前者，使用
10 格水平和 7 格竖直采样；随机路线成功后保留 edible 坐标，随机路径结束时重试原目标一次，
失败则清理本地目标。旧版随机生成器使用立方体采样与前向半空间筛选，不等价于 1.20 的 90°锥形分布。

复用真实 `MaidEdibleReachabilitySmoke`，新增路径故障注入场景：探针只令首次精确原目标请求返回空，
备用坐标及之后的原目标重试均交给真实 `WorldServer` 的 1.7.10 `PathNavigate` / `PathFinder`。
固定女仆随机种子，断言备用查询、超过起始点的多节点行走路线、目标未提前消费，以及备用路线结束后
重新建立原目标路线。专项证明了故障分支及真实候选路径可执行，不声称自然地形必然触发该空路线情形。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true -PmaidEdibleReachabilityCase=fixed -PmaidEdibleReachabilitySeed=0 spotlessApply runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g build --offline --no-problems-report
```

加强断言后的实际结果 `_work/maid-edible-reachability-smoke/fixed-seed-0-1796399646150/observations.txt`
记录 `RANDOM_PATH_FALLBACK PASS`，原目标空路径后产生 13 节点备用路线，末点为 `(66,80,18)`，
路线结束后原目标重试成功；全专项共 9 项通过。完整构建通过（37 项任务）。服务端与构建使用 JDK 25；
专项 source / target 8 是本地 `ct.sym` workaround，不代表 Java 17 运行验证。

## 272. P3：农场候选共用一次可达性搜索

对照上游 `MaidMoveToBlockTask#searchForDestination`，农场扫描应由一个 `MaidPathFindingBFS` 逐候选扩展并缓存可达节点，而不是对每块可工作土地分别调用 `PathNavigate` 进行整条路线查询。本端现在在候选业务过滤后查询同一张可达图；可可 / 瓜类仍接受上游周边交互区域。选中候选后继续使用 Forge 1.7.10 `PathNavigate` 生成实际移动路线，并校验末点交互距离，保证共享 BFS 只负责选点可达性。

先核对上游 `MaidPathFindingBFS#canPathReach` 与本端 `MaidPathFindingBFS` 的起点、候选邻居和查询点，并核对 1.7.10 `PathFinder` / `PathNavigate` 用于实际路线的 API；本端图只在一次扫描内持有，没有 evaluator prepare / done 配对。扩展真实 `WorldServer` 农场生命周期专项：在女仆与作物间构造双格高封闭墙，断言普通农场跳过不可达作物且不播种、不扣种；原有五组 lifecycle 场景继续回归。1.7.10 反编译确认 `PathNavigate#getPathToXYZ` 用于被选目标的移动路线，BFS 查询通过本端已核实的 `PathFinder#findPathOptions` 节点接口实现。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-farm-lifecycle-smoke.gradle -PfarmLifecycleSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

工作区复核实际运行 `spotlessCheck build runServer`：构建成功（33 项任务，1 项执行、32 项
up-to-date，配置缓存保存），真实服务端生命周期 smoke 6/6 通过。结果目录
`_work/maid-farm-lifecycle-smoke/fixed-1796424922770/` 的 `observations.txt` 记录了六组通过项；
服务端使用 JDK 25，夹具使用 `explicitPositionControl=true`、`naturalTravel=false`，不覆盖自然行走或远程寻路。

## 273. P2：野餐篮放置与 Forge 取消的物品守恒

2026-12-05。对照上游 `item/ItemPicnicBasket` 的标准 BlockItem 放置及
`block/BlockPicnicMat#setPlacedBy`，修复本端重写 `ItemBlock#onItemUse` 后遗漏扣数的问题。
核对 Forge 1.7.10 的 `ItemBlock`、`ForgeHooks#onPlaceItemIntoWorld` 和
`ItemInWorldManager#activateBlockOrUseItem`：成功回调扣一件，Forge 取消回滚源数量 / NBT，
创造管理器恢复数量。野餐垫 `breakBlock` 另跳过 `restoringBlockSnapshots`，避免回滚直掉篮。

新增 `MaidPicnicPlacementSmoke`，五例通过真实 `EntityPlayerMP` 的物品管理器放置和挖掘。
九槽使用不同数量及 NBT 的面包，验证中心 / 侧边拆除只返还一个含原食物的篮子；
第二个生存案例使用人为构造的两件源栈，仅检验按件扣数，不声称篮子正常可堆叠。
另覆盖创造数量和两模式 `MultiPlaceEvent` 取消，断言全部 25 格回滚、无残留 TE、
无额外掉篮且源数量 / 完整 NBT 不变。没有实际网络客户端，发送端为无输出网络处理器。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g spotlessApply build --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-picnic-placement-smoke.gradle -PpicnicPlacementSmokeNativeJdk=true spotlessApply runServer --offline --no-problems-report
```

完整构建 `_work/upstream-audit-20261205/picnic-build.log` 成功（4m 47s，34 项任务）；
专项 `_work/upstream-audit-20261205/picnic-smoke.log` 成功（1m 43s，24 项任务），
`_work/maid-picnic-placement-smoke/fixed-1796427149603/observations.txt` 为五例全通过。
构建和真实服务端使用 JDK 25；专项的 source / target 8 延续本机已记录的 ct.sym 绕行，
不建立 Java 17 或完整 GTNH 包运行证据。已有降级非 API 类型诊断不阻止构建成功。

## 274. P2 / P5：女仆床的语义染色与保色重放

2026-12-05。上游 `block/BlockMaidBed#use` 读取 `DyeItem#getDyeColor()`。
本端床 NBT / 物品 / 模型一直采用白 0、粉 6、黑 15 等色号，但旧 `ItemDye` 的
metadata 正好相反；现在只在交互边界转换 `15 - metadata`，不迁移已有颜色存档。
已核对原生 `ItemDye` 的颜色表和 ItemInWorldManager 的激活 / 扣数入口。

新增 `MaidBedDyeSmoke`，通过真实服务端玩家物品管理器放置和激活床，用显式语义表
覆盖七种允许染料的两半入口（14 例），另覆盖红 / 青 / 品红拒绝、同色不扣、创造不扣，
以及分别挖掘床头 / 床尾后只掉一个床、用原掉落物重放仍保留黄色。共 21 例全部通过。
本片检查实际 TE 和物品颜色及数量，没有启动客户端检查床模型画面。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-bed-dye-smoke.gradle -PbedDyeSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

`_work/upstream-audit-20261205/bed-dye-fixed.log` 为 `BUILD SUCCESSFUL in 3m 42s`，
37 项任务，20 项执行、17 项 up-to-date，生产和专项 Checkstyle 通过；
`_work/maid-bed-dye-smoke/fixed-1796427504668/observations.txt` 记录 `cases=21 failures=0`。
构建和真实服务端使用 JDK 25；source / target 8 的本机 ct.sym 绕行不建立 Java 17 运行证据。

## 275. P3：非家园活动候选使用配置半径

2026-12-05。对照上游 `MaidJoyTask#findJoy`、`MaidFindHomeMealTask#findPicnicMat`
及 `EntityMaid` 的初始 `RESTRICT_RADIUS`，将 `EntityAIMaidHome#nearbyTiles` 的非 home
固定 12 格改为 `GeneralConfig.maidNonHomeRange`；家园中心与实际家园半径保持原有逻辑。
候选通过已存在的 `WorldServer` / `TileEntity` 查询及 `PathNavigate` 求路，无新 API。

新增 `MaidHomeRangeSmoke`：真实世界在 IDLE 时段放置键盘，调用生产 goal 选点并启动原生路径。
六组覆盖默认 8 格拒绝 10 格目标、配置 20 格接受 16 格、4 格拒绝 6 格、12 格接受 10 格，
以及家园 6 格在 non-home 配置 3 / 20 下仍按家园半径接收 / 拒绝。
只验证候选范围和被选目标的原生路线终点；不把直接 goal 生命周期当成自然行走抵达。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-home-range-smoke.gradle -PhomeRangeSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

`_work/upstream-audit-20261205/home-range-fixed.log` 为 `BUILD SUCCESSFUL in 4m 1s`，
37 项任务，19 项执行、18 项 up-to-date，生产和专项 Checkstyle 通过；
`_work/maid-home-range-smoke/run-1796427815280/result.txt=PASS`，日志六组全通过。
构建和真实服务端使用 JDK 25；source / target 8 的本机 ct.sym 绕行不建立 Java 17 运行证据。

## 276. P5：Gecko 重复挥手与钓鱼持竿动画

2026-12-05。对照上游 `client/animation/gecko/AnimationManager`，在本端原生挥手计数
-1 / 0 时调用已有 `AnimationController#markNeedsReload`，使同手同 clip 的 `PLAY_ONCE`
重新计时；不要求模型包含 `empty` 动画。钓鱼持物分支复用已有鱼钩归属同步，双手均未
挥动 / 用物且存在有效鱼钩时优先循环 `hold_mainhand:fishing`，缺失 clip 时回退普通持物。

新增 `GeckoActionAnimationSmoke`，独立 JDK 25 JVM 调用真实生产谓词和动画控制器。
使用隔离实体状态及原生 60 / 61 状态处理，18 项断言覆盖首次完成、间隔重复、播放中
同手重触发、时钟归零、双手 clip、缺失 clip，以及鱼钩收回和动作优先级。初始源码的
隔离探针已分别复现重复挥手不重播与钓鱼 clip 不被选择；修复后的专项全部通过。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-gecko-action-animation-smoke.gradle spotlessApply build maidGeckoActionAnimationSmoke --offline --no-problems-report
```

首轮 `_work/upstream-audit-20261205/gecko-action-fixed.log` 因专项运行类路径遗漏
compile-only fastutil，报 `NoClassDefFoundError: ReferenceArrayList`。已仅在专项脚本加入
主源码编译类路径，不改变发布依赖。重跑 `_work/upstream-audit-20261205/gecko-action-verified.log`
为 `BUILD SUCCESSFUL in 46s`，37 项任务，生产和专项 Checkstyle 通过，输出
`GECKO_ACTION_ANIMATION_SMOKE PASS checks=18`；配置缓存保存。
本片验证控制器时序和 clip 选择，未启动游戏窗口，不扩称客户端视觉验收或 Java 17 运行验证。

## 277. P3 / P6：管理员 NoAI 命令与停止 / 恢复

2026-12-05。对照上游 `command/subcommand/MaidCommand` 与 `EntityMaid` 的更新边界，
补齐 `/tlm maid <entityId> no_ai true|false`，保留 XP 命令和等级 2 管理员权限。
Forge 1.7.10 没有 `Mob#setNoAi`；已核对 `CommandBase#parseBoolean`、
`EntityAITasks#removeTask` 及 `EntityLiving(Base)` 的实际调度入口。使用独立 `NoAI` NBT
和已有 int DataWatcher 的空闲位，避免 GUI byte flags 覆盖。旧档没有该键时默认开启 AI。

禁用时移除并按原顺序重加相同目标实例，使原生调度器只对运行中的目标调用 `resetTask`，
并清理攻击目标、主动用物、导航、跳跃和移动控制。禁用期间暂停 Brain、目标与主动拾取，
保持 `isAIEnabled()` 为 true，避免原生改走旧游荡 / 浮水分支；重力、伤害、氧气、
日程家园中心刷新、物品计时、背包、无线 IO、饰品、护盾被动响应和备份继续运行。
NoAI 阻止按敌人主动举盾，但受箭矢触发的被动举盾仍正常到期收回。

P3 适配边界：本端回家传送属于 `EntityAIMaidReturnHome` goal，NoAI 时暂停；
上游 `SchedulePos#tick` 在外层更新中仍可按家园越界条件传送。这里保留本端冻结主动移动的
语义，不把命令补齐声明为所有日程边界完全等价。

新增 `MaidNoAiSmoke`，通过注册命令管理器和真实 `WorldServer#updateEntityWithOptionalForce`
检查权限、错误布尔 / 目标反馈、重复禁用、GUI flags、XP、目标与扩展 Brain 传感器停止，
以及导航 / 跳跃请求清理、主动拾取暂停、被动扩展背包继续、恢复后自然走到小麦并收割。
另验证压缩 NBT 文件往返和旧档默认、原生 watcher 数据包编码 / 解码、落地和受伤、
水下物理下沉与氧气减少，并加载完整包的真实 Battlegear 铁盾验证伤害拦截、耐久和 8 tick 被动时序。
专项的可选盾依赖仅由 init script 注入，发布依赖未改变；可用 `-PnoAiShieldJar=<jar>` 指定测试 JAR。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-no-ai-smoke.gradle -PnoAiSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

首轮 `_work/upstream-audit-20261205/no-ai-fixed.log` 的生产 build 任务通过，但专项设置
`spawn-animals=false` 使原生 WorldServer 删除继承 EntityAnimal 的女仆；已允许动物实体，
并用 `doMobSpawning=false` 关闭自然刷怪。第二轮 `no-ai-verified.log` 的生产 build 仍通过，
但 watcher 夹具调用客户端专用 `updateWatchedObjectsFromList`，专用服报 `NoSuchMethodError`；
已改为原生 `PacketBuffer` 编码 / 解码后用 common setter 应用至服务端镜像。

最终 `_work/upstream-audit-20261205/no-ai-final.log` 为 `BUILD SUCCESSFUL in 1m 10s`，
37 项任务，6 项执行、31 项 up-to-date，生产和专项 Checkstyle 通过、配置缓存保存。
`_work/maid-no-ai-smoke/run-1796428873399/result.txt=PASS`，日志记录三个分组通过、
`nativeUpdates=396`，被动背包累计 323 tick，重力落地 Y=80，水中 Y≈80.49、air=80。

构建与服务端均为 JDK 25；source / target 8 仅绕行本机 ct.sym，不建立 Java 17 运行证据。
本专项在固定世界时钟下推进原生实体更新；NBT 没有跨 JVM，watcher 镜像没有客户端联机，
盾测试使用实际箭矢伤害源与 Forge 攻击事件，没有验证箭实体飞行 / 碰撞。
未做完整 GTNH 整包或本轮 Gecko 客户端视觉验收。

## 278. P3：方块食物的已加载区块边缘

2026-12-05。`MaidPathFindingBFS` 原先在四个方向的整体读取包内出现任一未加载区块时，
跳过当前节点的全部邻居。真实 provider 西侧卸载、东侧保持加载的夹具先在旧实现复现
`AssertionError: loaded inward route remains reachable at an unloaded edge`；
`_work/remaining-todo-20261205/edible-edge-baseline.log` 为 `BUILD FAILED in 1m 17s`。

核对 `build/rfg/minecraft-src/java/net/minecraft/pathfinding/PathFinder.java` 的
`findPathOptions`、`getSafePoint` 和 `func_82565_a` 后，保留原版南 / 西 / 东 / 北顺序及
抬升门槛，改为分别检查目标足迹、抬升头顶与安全下落列，再通过 Mixin 调用原生私有
`getSafePoint`。门 / 栏 / 梯备用读取增加 `blockExists`，不隐式加载区块。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -I scripts/maid-mesh-cache-smoke.gradle -I scripts/maid-client-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true -PclientSmokeNativeJdk=true spotlessApply build maidMeshCacheSmoke packageMaidClientSmoke runServer --offline --no-problems-report
```

修复后日志 `_work/remaining-todo-20261205/navigation-mesh-build-smoke-fixed.log` 为
`BUILD SUCCESSFUL in 1m 32s`，44 项任务，23 项执行、21 项 up-to-date；
`_work/maid-edible-reachability-smoke/fixed-seed-0-1796435776511/result.txt=PASS`。
九组检查包括陆地 / 水中隔墙、开墙、耗尽后缓存、抬高目标、随机备用路线以及真实区块边缘。
新增边缘输出 `inwardReachable=true unloadedRejected=true chunksAdded=0`。
这项边缘检查验证生产 BFS 图，不扩称自然行走或完整现代节点评估器验收。

## 279. P3：普通水下搜索核心

2026-12-05。对照锁定上游 `MaidSelectivePathFinding`、`MaidUnderWaterBoardingPathFinder`
与本地官方 1.20.1 字节码，使用可原地更新的索引最小堆，保持严格比较和同分右子节点规则，
避免 Java `PriorityQueue` 的不同平局顺序及重复旧条目改变访问预算。
新增 `Set<GTNHLib BlockPos>` 多目标入口、Manhattan accuracy、预算倍率和请求快照。
到达候选按路径节点数选择，未到达候选先比较剩余 Manhattan 距离，再比较节点数。
非空移动路线仍省略起点，零长度结果保存实际小数起点；空气 BFS 和海平面回退独立。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true build runServer --offline --no-problems-report
```

初轮 `_work/remaining-todo-20261205/swim-search-build-smoke.log` 为
`BUILD SUCCESSFUL in 36s`，10 组通过，含同分堆、增减优先级、多目标、请求快照、
Manhattan 容差、零预算和缩放预算。对应
`_work/maid-swim-search-smoke/seed-0-1796435939322/result.txt=PASS`。
既有范围专项 `swim-range-regression.log` 为 `BUILD SUCCESSFUL in 47s`，27 探针通过，
包含 1024 预算边界、部分路线停止和实际 40 格移动；
`_work/maid-swim-range-smoke/seed-0-1796436053448/result.txt=PASS`。
综合 `swim-full-regression.log` 为 `BUILD SUCCESSFUL in 42s`，
`_work/maid-swim-smoke/seed-0-1796436151752/result.txt=PASS`，
保留脱险、游泳跳跃门槛、呼吸补充、营养、物品守恒与实际实体更新检查。

以上编译和开发服均使用 JDK 25；NativeJdk 属性仅绕行本机 `ct.sym`，不作为 Java 17 运行证据。
搜索核心对齐不表示本端站姿扫掠碰撞图与现代 evaluator 等价；节点分类与成本的后续检查另行记录。

续接复核发现普通女仆水路实际使用 `AmphibiousNodeEvaluator(true)` 的水边 / 可步行格成本和
深水惩罚，故在现有合法碰撞图上补齐。足迹取最大基础 malus，缓存节点保留最大基础成本；
WATER_BORDER=4、WALKABLE=6，纯 WATER 且 Y<53 时每次输出累计 +1，保留既有水面进入惩罚。
1.7.10 没有现代 `getSeaLevel`；`getAverageGroundLevel` 实为出生高度代理（普通 64、超平坦 4），
这里使用原版 `ChunkProviderGenerate` 的海平面常数 63。自定义维度海平面仍有适配边界。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true -PdedicatedNativeJdk=true -PclientSmokeNativeJdk=true spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke runServer --offline --no-problems-report
```

第一条在旧生产上先运行新增用例；`swim-malus-baseline.log` 为 `BUILD FAILED in 33s`，
原 10 组通过，首个新增检查报 `open water is preferred over the shorter route alongside blocked stone`。
修复后 `swim-malus-fixed-build.log` 为 `BUILD SUCCESSFUL in 1m 24s`，50 项任务，
21 项执行、29 项 up-to-date；13 组全部通过，含贴墙绕行、避开干燥桥、Y52 上浮与 Y53 保持深度。
`_work/maid-swim-search-smoke/seed-0-1796437362384/result.txt=PASS`。
这些成本只影响普通 A* 偏好，食物 BFS 的可达性、站姿尺寸和邻接图保持原契约；
现代危险方块分类、第三方路径类型、水浸方块、台阶落差及部分邻接仍未完整移植。

成本补齐后再次运行范围专项，`swim-range-malus-regression.log` 为
`BUILD SUCCESSFUL in 1m 9s`，33 项任务、7 项执行，27 探针及真实 40 格移动全部通过。
综合专项的旧夹具则先后在 `swim-full-malus-regression.log`、`swim-full-malus-final.log` 失败：
水面等长路线的石地板额外引入 WATER_BORDER，上岸偏好夹具的石墙 / 屋顶使约 6930 个候选在
默认 1024 访问预算内只返回部分路线。`swim-target-budget-diagnostic.log` 保留诊断：默认终点
`(56,83,30)`，8 倍预算可到目标 `(56,85,30)`；这不是最终验收或提高生产预算的依据。

仅调整专项：使用仍碰撞、但分类为 LEAVES 的墙 / 顶隔离 WATER_BORDER，并分别封路测量
两条候选及实际搜索累计成本。水面 / 水下几何长度均为 4，成本分别为 5 / 4；
上岸偏好仍用默认 1024 预算，水下低路成本 23、上路约 25.142，原有目标与路线断言保留。
最终没有改动已用于第 282–283 节验收的生产代码或 JAR。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

最终 `_work/remaining-todo-20261205/swim-full-malus-verified.log` 为
`BUILD SUCCESSFUL in 48s`，37 项任务、6 项执行、31 项 up-to-date，配置缓存保存；
`_work/maid-swim-smoke/seed-0-1796439884694/result.txt=PASS`。
水面 / 上岸偏好、起点偏移、空气搜索、导航门槛、家园与侧向脱险、呼吸保护、营养消息和
药瓶 / 持物守恒通过，最终主场景运行 75 tick、最低氧气 6、生命 20。

## 280. P5 / P6：女仆静态顶点缓存

2026-12-05。`MaidMeshVertices` 按已烘焙 `GeoMesh` 缓存坐标 / UV，使用弱引用键允许旧模型回收，
不缓存实体或骨骼动画。`RenderMaid` 保留即时 Tessellator / GL11 提交，只有实际含内置附件的
四个定位骨才执行附件矩阵操作。缓存构造保留原 float 加法顺序和面顺序。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-mesh-cache-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle -PdedicatedNativeJdk=true -PclientSmokeNativeJdk=true spotlessApply build maidMeshCacheSmoke verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke --offline --no-problems-report
```

续接构建日志 `_work/remaining-todo-20261205/resumed-build.log` 为
`BUILD SUCCESSFUL in 17s`，50 项任务，16 项执行、34 项 up-to-date，配置缓存保存。
生产和全部专项 Checkstyle 通过。独立 JVM 读取 winefox / matured / jk / hanfu 四款真实模型，
逐项比较原始 Tessellator 缓冲区，输出
`MAID_MESH_CACHE_PASS models=4 meshesChecked=444 cubes=1848 vertices=44240 checks=1344`。
三轮 400 次提交，原分配均为 27,430,400 字节，缓存后均为 12,800 字节，减少约 99.95%；
本次局部耗时为原路径 31.84–36.96 ms、缓存 29.14–29.61 ms。
这只测 CPU 顶点提交，不代替 GL 视觉、整包 FPS、服务器 tick 或上游性能对照。

初轮整包性能夹具瞄准首个贴近玩家的活动女仆，群体绕行后在“80% 帧可见女仆”断言失败。
`fullpack-baseline-50.log` 及 `performance-50-20261205-100041-614` 保留为失败记录；
不把它写成启动失败或生产渲染失败。中间尝试过群体中心和第三人称尾随；最终夹具使用独立的
固定外部相机、隐藏 UI，并等待全部女仆同步到客户端后再预热。失败前也记录指标与截图。
之后的优化前后比较使用相同最终夹具，见第 283 节，不能与第 162 节旧镜头数据直接比较。

## 281. P4 / P5 / P6：声音解码与人工验收边界

2026-12-05。新增 `scripts/check-maid-sounds.py`，解析实际 `sounds.json` 中的事件及样本引用，
拒绝缺失或越出 assets 的路径，并通过 FFmpeg 对每一个随附 OGG 实际解码。

```powershell
python scripts/check-maid-sounds.py --output _work/remaining-todo-20261205/sounds-decode-continued.json --jobs 4
```

本轮报告 `passed=true events=70 sampleReferences=1805 uniqueReferencedFiles=445
shippedFiles=445 decodedFiles=445 errors=[]`，16.088 秒。报告保存每个文件的 SHA-256、
解码状态和 registry SHA-256，并显式记录 `listeningTest=NOT_PERFORMED`。
`_work/remaining-todo-20261205/sounds-release-resources.json` 进一步逐项核对第 282 节当前
发布 JAR 的注册表和 445 个音频，均与实际解码文件哈希一致。
静态事件引用及文件解码通过，不建立 Minecraft OpenAL 播放、真实输出设备或音量、失真、
空间感、声道听感证据；这些人工验收仍为未完成。

当前会话的原生应用控制不可用，无法操作系统 IME 组合 / 候选 / 焦点切换。
第 193 节 SDL 文本与码点专项继续有效，但不将文本事件注入当作系统输入法验收，
也不将工具缺少原生控制能力归因于游戏输入功能失败。

## 282. P3 / P6：当前发布 JAR 的 Java 17 完整专用服回归

2026-12-05。在第 253 节独立控制器基础上新增 `DedicatedBehaviorChecks`，通过服务端
`EntityPlayerMP` 夹具的原生用物 / 破坏入口、命令管理器、实体更新和导航检查本轮功能。
控制器与附属分别打包，未将生产代码装进测试 JAR；没有真实网络玩家联机。
`verifyMaidDedicatedAcceptanceJars` 确认附属 5 个、控制器 10 个 class，major 均不超过 61。

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable 'C:/Users/zhou2008/.jdks/ms-17.0.16/bin/java.exe' -JavaMajor 17 -ReleaseJar 'build/libs/touhou_little_maid-2557662-master+2557662ddd-dirty.jar' -SourceServerDirectory '_work/maid-dedicated-acceptance/java17-python-20261205-101851-723398' -SkipBuild
```

来源目录是本次官方 GTNH 2.9.0 服务端解压后的独立克隆：216 个源模组 JAR 与原始官方目录和
输入清单逐项 SHA-256 一致，没有复制任何存档；另预种同版本已有的 5 个运行时缓存 JAR，
有独立缓存清单。实际正式运行使用仓库 PowerShell runner；目录名中的 python 仅指前期复制准备，
没有用 Python 替换正式验证。原始官方压缩包大小 568,348,402 字节，SHA-256 为
`0ab3de26e4d0de80a2df286916570d9af31c3394cb1f44aee8b9aa1f2ead9831`。

runner 的 Java 版本查询及启动改用隐藏的 `Start-Process` 和文件重定向，避免当前 Windows
沙箱拒绝 `.NET LOCAL/dotnet_*` 命名管道。保留超时、正常退出、分阶段 PASS、各子流程标记及
输入 JAR 哈希复核；PowerShell AST 和实际 Java 17 `-PlanOnly` 通过。
没有改变 Gradle 配置缓存，也没有因命名管道错误添加全局 `--no-configuration-cache`。

运行目录 `_work/maid-dedicated-acceptance/java17-20261205-102428-215`，
实际 Microsoft OpenJDK 17.0.16、物理 SERVER；216 个官方源包加生产、控制器和附属，共 219 个 JAR。
固定生产 SHA-256 为 `C27B528A76B0B3C1206DF788783DA3C61B0F7B17D3092E9494045EC8B9D3F1D3`。
聚合日志 `_work/remaining-todo-20261205/dedicated-java17-continued.log` 最终为
`DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`，write / read 两个独立 JVM 均正常退出。

- write 于 10:28:20 完成，`dedicated-result-write.txt=PASS`。野餐九槽与侧边拆垫、取消放置守恒，
  七色床染色，NoAI 禁用 40 tick / 恢复农作 / NBT，非家园 8 / 20 范围，水下生产路径和
  蛋糕封闭拒绝 / 开口消费均通过；其中 NoAI 夹具显式推进 303 次原生实体更新（3 + 40 + 260）。
- 既有独立背包附属发现、字段 / NBT 契约、死亡 / 卸包、自动备份轮换和真实暮色祭坛链继续通过。
- read 于 10:30:52 完成，`dedicated-result-read.txt=PASS`。NoAI 与 XP 的跨 JVM NBT 为
  `disabled=true xp=73 legacyDefault=true`，备份照片恢复和未加载原实体重复 UUID 保护通过；
  暮色小鸟 UUID `bec6de1a-4dfe-4c0f-862b-e2495c0ee68a` 的 Anvil 重载一致。

结束后原始 216 个官方 JAR、219 个验收输入 JAR和 5 个缓存库的哈希均保持一致。
两服务端进程已结束。以上是当前生产 JAR 的选定功能链回归，不代表所有新增功能或任意第三方扩展
都完成整包验收；服务端容器监听也不代替真实联网 GUI。专用服不验证 Gecko 视觉、系统 IME 或听感。

## 283. P5 / P6：当前发布 JAR 的完整客户端视觉与固定相机性能对照

2026-12-05。使用本地 GTNH 2.9.0 隔离副本、Microsoft OpenJDK 17.0.16 和实际 NVIDIA
P106-100（OpenGL 4.6.0，驱动 582.70）。输入含 244 个模组 JAR，Forge 报告 326 个容器。
生产 JAR 名称均为 `touhou_little_maid-2557662-master+2557662ddd-dirty.jar`：

- 本轮修改前基线 SHA-256：`23254D1D5D9581C1E8D253231BB40DB43DCD0483E4AEF5B67EEC6DB1B71F74BC`。
- 当前 SHA-256：`C27B528A76B0B3C1206DF788783DA3C61B0F7B17D3092E9494045EC8B9D3F1D3`。
- 三次运行共用烟测 JAR SHA-256：`7052D1BF39965AE584597C81701D9C8FDA0BAD24DA8A9846563774D90CFF2388`。

```powershell
& scripts/run-maid-full-pack-smoke.ps1 -Mode visual -JavaExecutable 'C:\Users\zhou2008\.jdks\ms-17.0.16\bin\java.exe' -ProductionJar 'build/libs/touhou_little_maid-2557662-master+2557662ddd-dirty.jar' -JvmArgument '-Djava.awt.headless=true' -SkipBuild -TimeoutSeconds 1200 -ReuseDirectory '_work/maid-full-pack-smoke/performance-50-20261205-100041-614' *> '_work/remaining-todo-20261205/fullpack-current-visual.log'
& scripts/run-maid-full-pack-smoke.ps1 -Mode performance -MaidCount 50 -JavaExecutable 'C:\Users\zhou2008\.jdks\ms-17.0.16\bin\java.exe' -ProductionJar '_work/remaining-todo-20261205/baseline/touhou_little_maid-2557662-master+2557662ddd-dirty.jar' -JvmArgument '-Djava.awt.headless=true' -SkipBuild -TimeoutSeconds 1200 -ReuseDirectory '_work/maid-full-pack-smoke/performance-50-20261205-100041-614' *> '_work/remaining-todo-20261205/fullpack-baseline-fixed-camera.log'
& scripts/run-maid-full-pack-smoke.ps1 -Mode performance -MaidCount 50 -JavaExecutable 'C:\Users\zhou2008\.jdks\ms-17.0.16\bin\java.exe' -ProductionJar 'build/libs/touhou_little_maid-2557662-master+2557662ddd-dirty.jar' -JvmArgument '-Djava.awt.headless=true' -SkipBuild -TimeoutSeconds 1200 -ReuseDirectory '_work/maid-full-pack-smoke/performance-50-20261205-100041-614' *> '_work/remaining-todo-20261205/fullpack-current-fixed-camera.log'
```

当前视觉运行 `MAID_CLIENT_COMPLETE_PASS mode=visual`，runner 正常通过。
`_work/remaining-todo-20261205/fullpack-current-visual/` 保存输出、运行信息与截图：
259 个模型、17 页附件图集、4 个 GUI、Gecko 关键帧、15 组定位矩阵、7 种背包、257 个头部适配
及真实旗帜矩阵检查通过；实际查看图集首尾页，未见异常。visual 模式实际生成 1 名女仆，
runner 目录 / 外层默认 count=50 只是标签，不能据此声称 50 名视觉专项。

性能夹具明确使用 winefox，固定外部相机 `(0, 94, 25)`、yaw=180、pitch=30，隐藏 UI，
渲染距离 4、帧率上限 120。等待客户端收到全部 50 名女仆后预热 200 tick，再采样 200 tick。
基线与当前串行运行，采样期间未并发运行其他 Java 测试或 Gradle。
两侧 `java.args` 完全一致，244 项模组清单除生产 JAR 外全部同哈希；对照结果保存在
`_work/remaining-todo-20261205/fullpack-ab-comparison.json`。

| 指标 | 本轮修改前基线 | 当前版本 |
| --- | ---: | ---: |
| FPS | 17.909 | 16.626 |
| 平均服务端 tick / ms | 12.353 | 14.982 |
| 峰值服务端 tick / ms | 688.276 | 859.322 |
| 实际移动女仆 / 客户端女仆 | 50 / 50 | 50 / 50 |
| 有女仆的帧 / 采样帧 | 179 / 179 | 167 / 167 |
| 平均每帧女仆渲染调用 | 50.073 | 49.838 |
| 采样时长 / 秒 | 9.995 | 10.045 |

两侧均有 `MAID_FULL_PACK_RUNNER_PASS count=50`，分别归档于
`_work/remaining-todo-20261205/fullpack-baseline/` 和 `fullpack-current/`，含指标、stdout / stderr、
输入清单、运行参数及截图。当前原始运行归档为
`_work/maid-full-pack-smoke/performance-50-20261205-100041-614/runs/20261205-104001-868/count-50/`。

本轮 FPS 低约 7.2%，平均 tick 高约 21.3%，没有建立端到端性能改善证据。
这里只完成一对约十秒的新世界样本，实体 UUID、调度和加载 / GC 噪声未完全固定；
也不是仅切换网格缓存的隔离对照，不能将差异归因于某一项修改。
第 280 节的局部缓冲区一致和分配减少证据仍成立，大量女仆 FPS / tick 性能总待办继续开放。

runner 新增显式 `-ProductionJar`，避免对照时按最新修改时间误选同名 JAR。
续接复核还发现选定输入若放在复用目录的 `mods/` 内，会在解析前被清除；已将解析与校验前置，
并在任何 JAR 清理前明确拒绝该重叠路径。实际保护检查保存于
`_work/remaining-todo-20261205/fullpack-input-overlap-check.json`：选中 JAR 与旁边哨兵 JAR 均保留、
选中 SHA-256 不变，PowerShell AST 无解析错误。该保护修正不改变上述外部输入的 A/B 条件或生产 JAR。

## 284. P3：水下邻接、岸上台阶与方块食物共用可达性

2026-12-05。对照锁定上游 `entity/ai/navigation/MaidUnderWaterNodeEvaluator`，以及本地官方
1.20.1 客户端及映射所确认的 `AmphibiousNodeEvaluator` / `WalkNodeEvaluator`：先生成
南 / 西 / 东 / 北、四个水平对角，再生成上 / 下，最后增加 maid 的独立水面出口。
普通垂直候选要求聚合类型严格为 WATER；WATER_BORDER 仍可水平通行。对角检查两侧
cardinal 存在且没有抬升，闭门不参与对角；已打开门继续按实际碰撞检查。
水到干燥岸点的 cardinal 升降仍按上游拒绝。

本端在固定 `0.6 × 1.8` 站姿下适配一格岸上台阶和安全落差，使用实际 Forge 1.7.10
`Entity#getMaxSafePointTries()`（默认 3）、`World#func_147461_a` 和 `AxisAlignedBB#addCoord`。
台阶先检查原位抬升再横移，落差先横移再下降；最终 SwimPath 增加对应中间航点，让执行
路线采用相同分段。搜索成本和候选优先级仍按图节点计算，中间移动航点不改变原请求身份。
`MaidPathFindingBFS` 复用同一 evaluator，空气 BFS 和海平面回退继续保留独立规则。

新增 `MaidSwimEvaluatorSmoke`。旧生产实现基线日志为
`_work/swim-evaluator-20261205/baseline.log`，结果目录
`_work/maid-swim-evaluator-smoke/seed-0-1796440976146`：十组独立场景中四组 FAIL，
普通 A* 与食物 BFS 均把贴墙水柱向上 / 向下误判为可达，岸上台阶和安全落差均漏判。
开放水域上下、贴墙水平、水面出口 / 顶板及超限落差的原有正反例保留。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

全部使用 JDK 25；实际精简服务端报告 Amazon Corretto 25.0.4。上述专项串行执行，保留配置缓存。
`movement-diagnostic.log` 为 `BUILD SUCCESSFUL in 58s`，37 项任务、8 项执行；新专项结果目录
`_work/maid-swim-evaluator-smoke/seed-0-1796441601242` 为 PASS，十组图场景的 A* / 食物 BFS
均符合预期且 `chunksAdded=0`。随后真实世界实体从水面出发，通过平岸及一格高台阶：
第 10 tick 已切换至原生 PathEntity，第 29 tick 在 `(28.089, 82, 24.487)` 停止，
离水、落地、满血，世界与实体 tick 一致，汇总 `probes=11 failures=0`。

首轮图检查已全过，但移动夹具使用 64 格范围时未观察到陆地交接，日志保留于 `fixed-build.log`；
移动阶段单独设为 8 格，使原生导航的 range+8 缓存足迹落在九个强制区块内，保持原有交接与
落地断言后通过，未修改生产交接逻辑。图查询仍使用 64 格。最初直接 `build` 的格式问题
保留在 `first-build.log`，后续 `spotlessApply build` 已通过。

本轮回归日志均位于 `_work/swim-evaluator-20261205/`：

- `search-regression.log`：13 组搜索 / 成本场景通过，33 秒。
- `range-regression.log`：27 组通过，含原请求 / 部分路线及真实 40 格游动，207 tick 抵达，44 秒。
- `edible-regression.log`：真实生产 goal 的九组可达性通过（陆地六组、水中三组），33 秒。
- `swim-verified.log`：完整构建与综合游泳回归通过，40 秒、37 项任务，5 项执行、32 项 up-to-date。
  低氧主场景 75 tick 完成，最低空气 6、生命 20；呼吸物品、海平面回退和上岸偏置继续通过。

完整构建产物为 `build/libs/touhou_little_maid-c8586a7-master+c8586a7a90-dirty.jar`，
SHA-256 为 `6E2A5A4F0F09064BB751B5029ECB3F8679274560152A82E8C60E01A119CC671A`。
本节服务端专项使用 Gradle 开发类路径；该产物尚未追加完整 GTNH 发布环境运行验收。

综合回归的首轮失败保留在 `swim-regression.log`：旧水面成本夹具的叶子障碍会产生新的
水到水台阶边，因而不再隔离显式水面出口。改用底部关闭活板门阻止该台阶旁路，保留原来
四格几何路程、真实搜索成本 5 / 4 的精确断言；`MAID_SWIM_SURFACE_MALUS_PASS` 确认通过。
该修改仅调整夹具，生产寻路未在这些回归之间改变。

本节覆盖精简 JDK 25 服务端的共用图及代表性移动，不代替当前完整 GTNH / Java 17 回归。
危险节点及第三方路径类型、特殊形状地板高度和自定义阶高仍独立跟踪；1.7.10 无原生水浸状态。
站姿尺寸继续保留，低矮游泳碰撞箱按用户决定放弃。

## 285. P3：共用水下图的危险分类与选路成本

2026-12-05。接续第 284 节，对照锁定上游
`entity/ai/navigation/MaidUnderWaterNodeEvaluator` 及本地官方 1.20.1 客户端 / 映射，
核对 `WalkNodeEvaluator` 的 raw 类型、脚下伤害继承和邻近危险扫描，以及
`AmphibiousNodeEvaluator` 的 WATER=0、WALKABLE=6、WATER_BORDER=4。
官方反编译与映射保留于 `_work/swim-alignment/`，没有写入 `ref/`。

本端增加 DAMAGE_FIRE=16、DANGER_FIRE=8、DAMAGE_OTHER=-1、DANGER_OTHER=8 和 LAVA=-1：
火 / 仙人掌上方的开放格继承直接伤害类型；只有 WALKABLE 扫描 24 格邻域，
按 x / y / z 顺序跳过整条中心竖列，每格按仙人掌、燃烧、水的顺序首命中返回。
水格继续走水 / 水边类型，不因邻近危险直接变为 DANGER。
体积中任一负成本类型优先返回，目标邻接统一拒绝负类型；正成本仍能进入食物 BFS，
普通 A* 只增加代价。分类结果按单次目标查询 / 食物候选扫描缓存。
空气出口 BFS 与海平面回退仍使用原有碰撞 / 邻接入口。

Forge 1.7.10 API 已核对本地反编译 `Block#isBurning(IBlockAccess, int, int, int)`、
`Block#getBlocksMovement`、`BlockBush` 和 `Material`。燃烧判断使用火 / 熔岩材质及
真实 `isBurning` 接触伤害钩子，不把木头等可燃材质视作正在燃烧。
开放格后处理覆盖空气及确实可通行的 `BlockBush` 花草，排除现代为特殊类型的睡莲；
其他 raw 类型、第三方专有危险行为、特殊地板高度和自定义阶高继续单独跟踪。
1.20 的甜浆果、岩浆块、营火和熔岩炼药锅没有 1.7 原生对应，不按方块名称猜测替代。

`MaidSwimEvaluatorSmoke` 新增五组独立危险场景，均在从水中出发后的两格高干地区域：

- 唯一通道穿火：普通路径、食物 BFS 和实际 `canReachEdible` 均可达；直接火 / 上方火成本 16，
  邻近火成本 8。后续同一入口补草格与花格的分类及可达检查。
- 中央火、侧边仙人掌、侧边熔岩三组：有替代时实际 A* 路线绕行，食物图仍可达。
- 仙人掌堵死窄廊：两图均不可达，本格与上方为 DAMAGE_OTHER=-1。
  该场景同时受仙人掌碰撞和屋顶限制，不单独证明负成本过滤机制；统一过滤另由调用链复核确认。

修改前基线 `_work/swim-hazards-20261205/baseline-formatted.log` 完成生产 build 任务后，
专项按预期失败：15 组图探针中五组失败，三个危险场景都选择直路。
结果目录 `_work/maid-swim-evaluator-smoke/seed-0-1796447408093/` 保留 FAIL 及独立观察。
最初未格式化的 `baseline.log` 因 smoke 源码格式检查失败，随后 `spotlessApply` 后才运行上述行为基线。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true runServer --offline --no-problems-report
```

危险分类首版 `fixed.log` 为完整构建与 16 组专项通过，1m 41s。
随后串行执行以上四项既有回归，日志均在 `_work/swim-hazards-20261205/`：

- `search-regression.log`：多目标 / 队列 / 成本 13 组通过，58s。
- `range-regression.log`：27 组通过，含原请求、预算与真实 40 格游动，207 tick 抵达，46s。
- `edible-regression.log`：实际生产 goal 九组可达性通过（陆地六组、水中三组），34s。
- `swim-regression.log`：低氧、呼吸物品、海平面回退及综合游泳通过，41s；
  主场景 75 tick，最低空气 6、生命 20。

以上四项回归后，仅补齐可通行花草的 raw OPEN 后处理，并在原火廊场景加入草 / 花检查。
受影响专项及完整构建再次执行相同 evaluator 命令，日志 `final-evaluator.log` 为
`BUILD SUCCESSFUL in 1m 31s`，37 项任务、14 项执行、23 项 up-to-date；
最终 `_work/maid-swim-evaluator-smoke/seed-0-1796447903672/result.txt` 为 PASS，
`SUMMARY probes=16 failures=0`，每次图查询 `chunksAdded=0`。
实际上岸移动仍于第 10 tick 交给原生陆地导航，第 29 tick 落地抵达，站姿保持 0.6 × 1.8。
新增危险场景验证生产图与选路，不扩称全部危险地形的自然行走或客户端视觉验收。

构建和实际服务端均使用 Amazon Corretto 25.0.4，保留 Gradle 配置缓存；
NativeJdk 的 source / target 8 仅沿用既有 smoke 编译适配，不构成 Java 17 实际运行证据。
最终产物 `build/libs/touhou_little_maid-1cb7658-master+1cb7658818-dirty.jar`，
SHA-256 为 `36E15FF4D957A675D8D54735BE5C02525F5A5F60F6092FA1C7CDB2FBE5427C92`，已检查不包含 smoke 类。
本节专项使用开发类路径；该产物尚未完成 Java 17 完整 GTNH 客户端 / 专用服回归，
不沿用第 282–283 节旧 SHA 的验收结果。

## 286. P3：共用水下图的自定义整格阶高与长抬升航点

2026-12-05。接续第 285 节，仅补齐从水中开始的普通目标图与方块食物 BFS 在整格岸地上的
自定义阶高，不重写陆地原生图，也不合并特殊 / 分数碰撞地板的剩余适配。
对照锁定上游 `entity/ai/navigation/MaidUnderWaterNodeEvaluator` 及其父类官方 1.20.1
`WalkNodeEvaluator`；本地 `_work/swim-alignment/decompiled/dxy.java` 的向上次数为
`floor(max(1, maxUpStep))`，不是 ceil：`client_mappings.txt:52562` 明确将 `apa.d(float)`
映射为 floor，`:52567` 的 `apa.f(float)` 才是 ceil。候选另受 `max(1.125, maxUpStep)` 的高度差限制。

1.7.10 API 已核对 `_work/model-build/rfg/minecraft-src/java/net/minecraft/entity/Entity.java`：
`stepHeight` 是真实 public float，原生 `moveEntity` 也读取此字段；`EntityLivingBase` 默认设为 0.5。
本端 finder 每次创建时读取该字段，保留普通一格跳跃，逐层检查障碍与源竖列顶空，
在整格岸地按实际脚底差限制上升。源上方负类型、门 / 活板门 / 栅栏等原有特殊障碍排除、
对角侧节点限制及斜向水到干地过滤继续保留。

原输出只在上升的水平边前插入一个最终高度折点；新可达的大阶高会让该单航点超过 mover 的
35 tick 超时。现将已通过完整 swept-AABB 检查的源竖列按每段不超过一格细分，再保留最终折点
与水平目的点；`points` / 实际 `positions` 同步追加。没有放宽超时或速度，也不改变 A* 节点成本、
候选选择与食物图。空气 BFS、海平面回退和 0.6 × 1.8 站姿尺寸保持原样。

`MaidSwimEvaluatorSmoke` 新增七组图检查：默认拒绝两格、1.99 拒绝两格、2.0 可达两格、
2.99 拒绝三格、3.0 可达三格、2.0 但源抬升顶空受阻拒绝、6.0 可达六格。
每组同时查询实际 A* 与食物 BFS；两格干地将岸阶与水格的半格 floor 代理分开。
六格目标相对出发点 +7，保留食物图原有垂直搜索界限；真实移动第三场 follow-range 取 12，
使累计约 10.08 的路线不被前两场的 8 截断，原生区块缓存仍在九个强制加载的夹具区块内。

日志均在 `_work/swim-stepheight-20261205/`，前后证据按实际顺序保留：

- `baseline.log`：旧生产完成 build 任务，21 组图检查仅自定义两格 / 三格可达两例失败；
  结果目录 `_work/maid-swim-evaluator-smoke/seed-0-1796448631922/` 为 FAIL，整体 1m 49s。
- `fixed.log`：首版阶高实现完整构建及当时 23 项通过，1m 34s；尚未增加六格慢速移动。
- `long-segment-baseline.log`：增加六格、speed=0.5 后在水边失败，第 46 tick 停在
  `(24.69999998807907, 80.99999999999994, 24.5)`，尚未进入高台抬升段；该结果不是长竖段超时证据。
  观察到 0.1 格步进的水面脚底略低于整格，本片未处理，作为独立剩余边界记录。
- `long-segment-isolated-baseline.log`：仅将第三场 speed 改为 0.625，实际步进 0.125 可精确表示，
  六格仍需 48 tick。未拆分生产的图检查通过，但第 60 tick 在源竖列 `(26.5,85.375,24.5)`
  清路，未到 Y=87；结果目录 `seed-0-1796448981025/` 为 FAIL，整体 42s。
- `final-evaluator.log`：拆分航点后完整构建和 25 项全部通过，`BUILD SUCCESSFUL in 1m 34s`，
  37 项任务、14 项执行、23 项 up-to-date。最终结果目录
  `_work/maid-swim-evaluator-smoke/seed-0-1796449102637/` 为 PASS，`SUMMARY probes=25 failures=0`。
  22 组图检查没有增加区块；默认一格 / 两格 / 慢速六格的真实实体分别在 29 / 33 / 86 tick
  满血、干燥且 grounded 抵达，均观察到最终陆地交接。六格移动先经过实际逐格抬升，未传送或手工推进 tick。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-search-smoke.gradle -PmaidSwimSearchSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-edible-reachability-smoke.gradle -PmaidEdibleReachabilitySmokeNativeJdk=true runServer --offline --no-problems-report
```

最终生产修改后串行复用三项受影响的既有回归，全部通过：

- `search-regression.log`：搜索核心 / 多目标 / 队列 / 成本 13 组，36s。
- `range-regression.log`：范围 / 原请求 / 预算及实际移动 27 组，45s；真实 40 格移动在 207 tick 抵达。
- `edible-regression.log`：生产 goal 九组可达性（陆地六组、水中三组），33s。

两个长竖段基线只执行 `spotlessApply runServer`，此前首版完整构建已通过；最终生产修改后重新执行上述完整构建。
构建和实际服务端均使用 Amazon Corretto 25.0.4，保留配置缓存；NativeJdk 的 source / target 8
仅沿用现有 smoke 编译适配，不作为 Java 17 运行证明。分发 JAR
`build/libs/touhou_little_maid-d26a276-master+d26a276317-dirty.jar` 的 SHA-256 为
`B536477C8F8744CFAF41DF6BD17B24BEA98F6BE250685BE286833E366F6ADBED`，已检查不包含 smoke 类。
文件名记录构建时的提交前 HEAD / dirty 状态；本产物尚未完成 Java 17 完整 GTNH 客户端 / 专用服验收，
不沿用旧 SHA 的整包结果。特殊 / 分数地板、其他 raw 类型与第三方路径类型仍独立待办。

## 287. P3：低速出水的岸沿停滞

2026-12-05。接续第 286 节单独记录的每 tick 0.1 格停滞，仅修复 `MaidNavigate#swimAlong`
接受上升航点及向下落地修正的条件，不重写寻路图、搜索成本或原生陆地导航。

核对本地 1.7.10 `Entity#moveEntity` 与 `AxisAlignedBB#calculateXOffset`：先裁剪并移动 Y，
再按实际碰撞体裁剪 X / Z；脚底只要仍低于岸面，就可能被岸沿水平阻挡。
旧实现距离小于 0.06 即接受上升航点。速度 0.5 对应每 tick 0.1 格，上浮至
`80.99999999999994` 时提前切到水平航点；剩余高度再乘水平缩放比例后小于该坐标的半 ULP，
每 tick 加回仍不改变脚底。此时 `isInWater=false`、`onGround=false`，中心下方仍是水，
既有岸上向下接地条件无法触发。速度 0.7 的 0.14 格步进还可能在差 0.02 格时提前接受上升航点。

现仅在距离小于 0.06 且 `dy<=0` 时接受航点；正高度余量继续走一帧，此时既有最小步长 0.1
使 scale 为 1，完整剩余位移交给原生碰撞。向下接地另要求 `dy<=0`，不抵消未完成的上升。
`EntityLivingBase` 的 0.005 motion 截断发生在 navigation 之前，不会清除本帧新写入的余量。
没有 `setPosition`、额外上抬补偿、碰撞箱缩小或速度 / 35 tick 节点超时放宽；下降容差保持原样。

复用 `MaidSwimEvaluatorSmoke`，保留 22 组共用图检查和原三场移动，新增 speed=0.5 的默认一格、
自定义两格 / 六格，以及 speed=0.7 的默认一格移动。新增四场均要求真实世界与实体自然 tick、
满血、0.6 × 1.8 站姿碰撞、最终干燥且 grounded，并观察到原生陆地导航交接。

日志位于 `_work/swim-water-edge-20261205/`：

- `baseline.log`：未修复生产的 22 组图及原三场移动通过，新增 speed=0.5 默认一格在第 46 tick
  停于 `(24.69999998807907,80.99999999999994,24.5)`，未到目标、未交接陆地，断言失败；
  结果目录 `_work/maid-swim-evaluator-smoke/seed-0-1796451803262/` 为 FAIL，整体 1m 47s。
  其 `SUMMARY probes=25 failures=0` 只统计已完成探针和独立图异常；移动断言由外层捕获写入 FAIL，不能视为通过。
- `fixed-evaluator.log`：修复后 `spotlessApply build runServer` 全部通过，整体 1m 52s，
  37 项任务、15 项执行、22 项 up-to-date；结果目录 `seed-0-1796451950217/` 为 PASS，
  `SUMMARY probes=29 failures=0`。原三场为 29 / 33 / 86 tick；新增四场为 63 / 72 / 116 / 44 tick，
  七场均观察到陆地交接。共用 A* / 食物 BFS 图检查无新增区块。

```powershell
$env:JAVA_HOME='C:\Program Files\Amazon Corretto\jdk25.0.4_7'
$env:GRADLE_USER_HOME='D:\.gradle'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

生产代码此后未再修改，串行复用两项受影响的既有回归：

- `range-regression.log`：27 项范围 / 原请求 / 预算及真实移动检查通过，1m 11s；
  40 格实际游泳在 207 tick 抵达，部分路径停点检查也通过。
- `swim-regression.log`：水下脱险、家园内本地空气出口、呼吸物品及进食相关回归通过，40s；
  主脱险场景 75 tick，最低空气 6、最终满血，家园与侧向空气出口均在 14 tick 完成。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true runServer --offline --no-problems-report
```

构建和实际服务端使用 Amazon Corretto 25.0.4，保留配置缓存；NativeJdk 的 source / target 8
不作为 Java 17 运行证明。分发 JAR 为
`build/libs/touhou_little_maid-36aa96f-master+36aa96f549-dirty.jar`，SHA-256 为
`6EA76B48CD8B98A7BB4AF22ECD49A93BA71AEDCB60EFD43E004E4C66FFEE141E`；已检查不包含 smoke 类。
文件名反映提交前 HEAD / dirty 状态。本产物尚未完成 Java 17 完整 GTNH 客户端 / 专用服验收，
不沿用旧 SHA 的整包结果。特殊碰撞地板、第三方及其他未适配的 raw 路径类型和陆地原生图差异继续独立待办。

## 288. P3：特殊碰撞地板与其余可映射原版路径类型

2026-12-05。接续第 284–287 节，在普通目标 A* 与食物 BFS 的共用水下图中完成本片。
搜索范围、预算、堆顺序、独立空气 BFS 与站姿尺寸 0.6 × 1.8 保持原有契约。

### 碰撞地板与移动

- `MaidSwimPathFinder` 对干燥候选下方调用真实 `Block#addCollisionBoxesToList`，从所有盒取最高顶面，
  按单次查询缓存；不使用 `doesBlockHaveSolidTopSurface` 的面附着语义代替可站立碰撞。
  半砖回调会按 metadata 更新共享 block bounds；楼梯回调可能产生 2 / 3 个盒，并在结束后重置 bounds，
  所以直接读取一次 `getCollisionBoundingBoxFromPool` 不能替代其真实多盒形状。
- 整数 PathPoint 继续标识逻辑节点，Vec3 与站姿扫掠使用实际脚底高度。
  即使源 / 目标的逻辑 Y 相同，实际高度变化也拆成先升后横或先横后落，并生成同样的移动拐点。
  使用实际脚底差检查 `max(1.125, stepHeight)`，保留顶空、安全下落和逐层特殊障碍限制。
- 接地改用脚底下方 0.06 格的原生碰撞探测，保留上升余量必须完成的规则；没有传送、缩小尺寸、
  加速或放宽节点超时。低速出水仍经自然世界 / 实体 tick 与原生碰撞。
- 原生数据与现代形状不同：下半砖为 1/2、上半砖为 1；雪层碰撞为 `(metadata & 7)/8`，
  不是可见的 `(metadata+1)/8`；灵魂沙为 7/8，并保留原生水平减速；
  1.7.10 耕地实际碰撞是整格 1，不能按渲染的 15/16 计算；睡莲为 1/64。
  证据来自本地 `BlockSlab / BlockStairs / BlockSnow / BlockSoulSand / BlockFarmland / BlockLilyPad` 源码。
- 已加载检查对 Stairs / Fence / Wall / Pane 的原生连接形状回调额外核对四个水平依赖格，
  仅拒绝依赖未加载的候选，不给所有普通方块增加 halo。
  预扫描精确匹配 `World#func_147461_a` 的三轴 `floor(max+1)-1` 上界及下方额外一层，
  避免浮点舍入使 `floor(max)` 漏掉原生实际枚举的列。

### raw 类型与平台边界

- 新增包内 `MaidSwimTerrain`：BLOCKED、OPEN、WALKABLE、水 / 水边、现有火 / 仙人掌 / 熔岩危险，
  以及门、栅栏 / 墙 / 栅栏门、活板门 / 睡莲、铁轨、树叶、可可。
  体积聚合按官方优先处理 FENCE、UNPASSABLE_RAIL、负成本，再比较成本；保留原点 OPEN 的零成本特例。
- 水下遵从 `MaidUnderWaterPathNavigation` 的 canPassDoors=true / canOpenDoors=false：
  已打开的木 / 铁门可通行，闭门仍是负成本，陆地开门设置不改变这个裁决。
  门上下半均读取组合 metadata。开放门处眼睛所在格是木 / 铁材料，不能沿用只允许 air / water 的旧目标门槛；
  普通目标图改由实际站姿碰撞、熔岩与体积路径类型裁决，独立空气 BFS 保留旧眼部材料条件。
- 起点脚格或下方没有轨道时，RAIL 变为 UNPASSABLE_RAIL；起点在轨道上下文时保留 RAIL=0。
  LEAVES=-1；女仆 COCOA=-1 由上游先构造的 `MaidPathNavigation` 设置为 mob 全局成本，水下也生效。
  原版危险传播、24 邻格首命中顺序及 WATER_BORDER 只检查 raw BLOCKED 的规则保持。
- 第三方使用目标平台真实存在的 `isAir / isLeaves / isBurning / getBlocksMovement / addCollisionBoxesToList`；
  不按方块或模组名称猜测危险类型。1.7.10 没有现代 getBlockPathType、原生水浸、蜂蜜 / 粉雪等状态，
  不伪造现代类或 hook。模组专用语义、未知碰撞回调及其任意邻居读取仍需逐模组适配 / 验收；
  本片不能保证任意第三方回调绝不加载区块。陆地原生图的危险 / 门梯语义仍独立跟踪。

### 验证记录

日志均在 `_work/swim-special-20261205/`，继续使用 JDK 25、离线依赖及配置缓存。

- `baseline.log`：旧 finder / mover 配合新增夹具，35 组图中 10 组失败，结果目录
  `seed-0-1796452888845` 为 FAIL，整体 1m 53s。失败包括特殊地板不可达或物理高度错误，以及缺少可可、门、活板门分类。
  这是修复前证据，不能把其中通过的旧用例或已完成的 build 当作整个专项通过。
- `fixed-evaluator.log`：地板及 raw 类型接入后，35 图仅开放门通行失败；类型本身已正确，
  进一步定位为旧眼部材料门槛，结果 `seed-0-1796453057189` 为 FAIL，整体 1m 36s。
- `final-evaluator.log`：修复目标图的眼部误拒绝后，`spotlessApply build runServer` 成功，1m 59s；
  结果 `seed-0-1796453215591` 为 PASS，`SUMMARY probes=44 failures=0`。
  35 图包括原 22 组与新增 13 组矩阵：上下石半砖、交替木半砖 metadata、楼梯全部 8 metadata 及内 / 外角多盒、
  雪 0 / 1 / 7、灵魂沙、耕地、睡莲、低顶空拒绝、实际上升 1.5 拒绝 / 1.125 接受、
  可可 / 树叶 / 铁轨负类型的真实路线拒绝、门上下半 / 栅栏门开闭、活板门真实碰撞。
  普通 A* 与食物 BFS 结论一致，图查询没有增加已加载区块。
- 原 7 场真实移动分别为 29 / 33 / 86 / 65 / 73 / 117 / 45 tick；新增下半砖与灵魂沙分别 95 / 120 tick。
  新夹具在第 52 / 54 tick 实际接地，脚底分别为 81.5 / 81.875；并非仅检查有路线或最后到达。
  九场均保持满血和站姿尺寸，观察到原生陆地交接，最终干燥且 grounded。
- 此后复核修正上面记录的碰撞预扫描上界，最终生产源码执行 `spotlessApply build runServer` 范围回归：
  `range-regression.log` 成功，1m 36s，结果 `seed-0-1796453372942` 为 PASS；27 项范围 / 原请求 / 预算 / 部分路线与真实移动通过，
  40 格实际游泳仍为 207 tick，部分路线停点也通过。没有重新运行已经完成的 44 项阶段。
- 最终生产源码的 `swim-regression.log` 成功，43s，结果 `seed-0-1796453413779` 为 PASS；
  脱险、家园 / 侧空气出口、呼吸药水 / 食物 / 饰品、营养消费与消息相关回归通过。
  主脱险 75 tick，最低空气 6，最终生命 20；家园与侧空气出口沿用 14 tick。

```powershell
$env:JAVA_HOME='C:\Program Files\Amazon Corretto\jdk25.0.4_7'
$env:GRADLE_USER_HOME='D:\.gradle'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-evaluator-smoke.gradle -PmaidSwimEvaluatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-range-smoke.gradle -PmaidSwimRangeSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true runServer --offline --no-problems-report
```

第 288 节构建产物 `build/libs/touhou_little_maid-84b23dc-master+84b23dc8c6-dirty.jar`，
SHA-256：`3CD09E59F9C8A9A65F69D70AE62731CEB5BFAF91744965FE14A2B5DCC4468D2E`；
已检查不包含 smoke 类，文件名反映当时的 HEAD / dirty 状态。后续陆地地形分类与选路改动见第 289 节。
该构建产物未完成 Java 17 完整 GTNH 客户端 / 专用服验收，不沿用第 282–283 节旧 SHA 的结果。
第三方专用路径语义及陆地原生 evaluator 仍不是第 288 节的完成声明。

## 289. P3：陆地寻路与方块食物共享地形成本

2026-12-05。陆地 A* 与食物 BFS 改为共享 `MaidLandNodeEvaluator`，并将水下图的类型分类抽到
`MaidPathTerrain`。A* 对负成本节点拒绝、对正成本加权；食物 BFS 忽略正成本以保留物理可达性，
但拒绝负成本。`PathNavigateMixin` 在原版路径 shortcut 平滑期间验证经过单元的成本，避免 A* 绕过
危险节点后又由原生平滑线穿回危险区。现代 evaluator 的完整邻接 / 几何规则仍未移植，范围见
`PORTING_TODO.md` 对应未完成项。

专项在真实服务端世界通过 19 项探针：火、仙人掌和熔岩邻近成本，火 / 熔岩 / 仙人掌 / 可可负类型，
安全替代路线、门、栅栏门、梯子、未加载区块边缘，以及陆地 A*、食物 BFS 与路径平滑结论。
实际女仆在自然实体 tick 下绕过火焰并于 55 tick 抵达，全程生命值 20、未着火；图查询没有额外加载区块。
日志与世界位于 `_work/maid-land-path-smoke/seed-0-1796461205946/`，结果为 `PASS`，
`SUMMARY probes=19 graphFailures=0 actualWorld=true`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

本专项不证明现代 evaluator 完全等价，也未完成 Java 17 完整 GTNH 整包验收。

## 290. P3：陆地 evaluator 斜向邻接与地板抬升

2026-12-05。陆地节点在原有南 / 西 / 东 / 北邻居后新增 NW / NE / SW / SE 同层斜向候选，
并使用原生 `getSafePoint` 生成候选。斜向边要求目标与两个侧向节点都存在，侧节点不能高于起点，
目标成本非负；可开启木门节点不允许被斜穿。普通陆地 A* 与方块食物 BFS 共用该邻接实现。
候选边另按节点下方方块的 1.7.10 碰撞盒最高点估算地板高度，拒绝超过 `max(1.125, stepHeight)` 的
向上抬升；下落仍由旧版安全点几何和安全落差限制处理。

真实 Forge 服务端复跑原 19 项，并新增开放斜角直达、单侧障碍拒绝斜边但允许正向绕行、双侧封堵拒绝切角、
可开启木门要求正向通过、普通一格台阶接受而两格实际地板抬升拒绝五项，共 24 项通过。自然 tick 下的绕火移动
56 tick 抵达，生命值 20、未着火；节点图查询没有加载额外区块。日志与世界位于
`_work/maid-land-path-smoke/seed-0-1796463018930/`，结果为 `PASS`，
`SUMMARY probes=24 graphFailures=0 actualWorld=true`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

此片仍沿用 1.7.10 的安全点与下落候选生成。地板高度通过 1.7.10 方块碰撞盒计算；完整节点类型分支与
现代 findAcceptedNode 行为仍未完全移植。

## 291. P3：陆地 evaluator 多层阶高及抬升净空

2026-12-05。陆地节点按 `floor(max(1, stepHeight))` 逐层尝试抬升候选，并保留 `max(1.125, stepHeight)`
实际地板抬升上限。对宽度小于 1 的女仆，还会检查源节点脚下至目标地板高度的竖向碰撞净空；碰撞查询先验证
相关区块及楼梯 / 栅栏 / 墙 / 铁栏杆的邻接依赖均已加载，再查询方块碰撞盒，不将实体碰撞作为障碍。

真实 Forge 服务端在原 24 项探针上新增阶高边界验证：`stepHeight=1.99` 不生成两格抬升，`2.0` 可生成；
源节点上方的悬挑方块及两格抬升中间的熔岩节点都会阻断该路线。阶高候选还要求源节点上方有非负路径成本，
且源节点不处于水中。25 项全部通过，自然 tick 绕火移动 57 tick 抵达、生命值 20、未着火，
图查询没有额外加载区块。日志与世界位于 `_work/maid-land-path-smoke/seed-0-1796464159933/`，结果为
`PASS`，`SUMMARY probes=25 graphFailures=0 actualWorld=true`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

此片仍使用 1.7.10 的安全点和下落候选生成，不能视为现代 evaluator 的完整移植；余项记录在
`PORTING_TODO.md`。

## 292. P3：浮水陆地节点的地板高度

2026-12-05。陆地导航对应上游 `MaidPathNavigation#setCanFloat(true)`，水节点地板高度按现代 evaluator
规则设为节点 `y + 0.5`。为使抬升候选能接受水节点，阶高搜索从每个逐层抬升的节点坐标调用 1.7.10
安全点生成，再通过共享成本与地板高度规则筛选。

真实 Forge 服务端在此前 25 项基础上新增浮水高度场景：同层浅水邻居可达；以石块作水下支撑、但水面高出
干燥起点 1.5 格的候选因超过 `max(1.125, stepHeight)` 被拒。共 26 项探针全部通过；真实女仆自然 tick
绕火 57 tick 抵达，生命值 20、未着火，图查询没有额外加载区块。日志与世界位于
`_work/maid-land-path-smoke/seed-0-1796465070799/`，结果为 `PASS`，
`SUMMARY probes=26 graphFailures=0 actualWorld=true`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

该规则补齐了浮水节点地板高度，但节点类型分类、`findAcceptedNode` 递归和完整碰撞扫掠仍有差异。

## 293. P3：陆地阶高递归与中间节点类型

2026-12-05。阶高候选现在按现代 `findAcceptedNode` 的递归形状逐层评估，每一层先调用旧版安全点并验证
成本和地板抬升，再决定是否递归。栅栏、活板门和不可通行铁轨遵守现代的递归终止条件；1.7.10 没有粉雪类型。
宽度小于 1 的女仆在最终节点为 OPEN / WALKABLE 时继续执行源节点竖向碰撞净空检查。

真实 Forge 服务端保留此前 26 项，并增加两格阶高中间活板门拒绝用例；`stepHeight=1.99/2.0` 边界、两格石墙
可达及源头悬挑阻挡仍通过。27 项探针零失败，女仆自然 tick 绕火 56 tick 抵达，生命值 20、未着火；
查询未加载额外区块。日志与世界位于 `_work/maid-land-path-smoke/seed-0-1796466110162/`，结果为 `PASS`，
`SUMMARY probes=27 graphFailures=0 actualWorld=true`。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

阶高接受规则仍通过 1.7.10 地形与碰撞 API 近似；现代特殊路径类型和沿途碰撞采样尚未完整移植。

## 294. P3：陆地 evaluator 空中起点下落

2026-12-05。对照上游 `WalkNodeEvaluator#getStart`，未着地且不处于水中的女仆从当前位置方块开始，
按 1.7.10 可验证的空气 / 移动通行条件沿竖直列向下扫描，并将首个不可通行方块上方设为起点。陆地 A* 与
方块食物 BFS 共用 evaluator 起点；每次读方块前检查当前区块已加载。已着地起点及水下专用起点维持原路径。

真实 Forge 服务端新增空中起点回归：女仆在平地上方两格、`onGround=false` 时，A* 首节点和探针均落到地面
节点，邻接地面目标可达；同样的起点放到已加载区块边缘时仍能到达区块内目标，且未加载西侧区块保持卸载。
随后覆盖中心坐标边界及无效中心回退：贴近方块西北边缘时起点使用实体中心方块；中心格放置仙人掌后，起点按
上游顺序回退到首个有效包围盒角点，A* 与食物 BFS 仍共享该起点。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

起点的竖向扫描和角点判断使用 1.7.10 方块通行与地形成本 API；其它类型和碰撞采样差异仍见 `PORTING_TODO.md`。

## 295. P3：陆地 evaluator 特殊源节点碰撞扫掠

2026-12-05。对照上游 `WalkNodeEvaluator#findAcceptedNode`，源节点路径类型为 `FENCE`、
`DOOR_WOOD_CLOSED` 或 `DOOR_IRON_CLOSED` 时，对已接受的直接候选执行女仆实际包围盒扫掠；采样数按
`ceil(位移长度 / width)` 计算。每个采样位置复用 1.7.10 世界碰撞盒查询，并先检查所需区块及连接形状邻格，
不加载新区块。普通源节点不额外套用这项特殊检查；多层抬升仍由既有竖向净空探针处理。

真实 Forge 服务端将女仆放在宽度 0.6 的站姿下，以源节点栅栏和相邻空地构造直接候选：沿途实际碰撞盒相交时
邻接拒绝；移除栅栏后同一候选接受。此前空中起点、中心节点及角点回退也通过；总计 31 项探针通过，图查询未
额外加载区块，真实女仆自然 tick 绕火到达且全程满血、未着火。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

普通候选的逐边碰撞采样、更多特殊类型及未知模组碰撞形状仍需后续逐项对照。

## 296. P3：陆地 evaluator 梯子上行入口

2026-12-05。对照上游 `MaidNodeEvaluator#createClimbNode`，攀爬启用时除检查当前节点梯子格外，
还检查同列上方一格；若该格是可攀爬梯子，则加入一个向上的独立路径节点。本端先确认梯子方块所在区块已加载，
再确认目标节点成本非负并将其按现代实现设为零 malus；梯子竖向边不使用普通地面阶高门控。

真实 Forge 服务端保留同格起始梯子的启用 / 禁用探针，并新增梯子从脚节点上方一格开始的封闭竖井：
攀爬启用时可达 Y+3，禁用时不可达。33 项探针零失败，图查询不加载额外区块，真实女仆仍以 20 点生命值绕火抵达。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

## 297. P6：多玩家女仆数量命令与 AI 超时诊断

2026-12-05。对照上游 `command/subcommand/MaidNumCommand`、`config/ServerConfig` 和
`entity/passive/EntityMaid#customServerAiStep`，完成续查中的两项管理入口差异。
1.7.10 的 `PlayerSelector.matchPlayers` 返回玩家数组；原生 `CommandBase#getPlayer` 仅接受单个结果。
女仆数量命令改为先验证参数再遍历结果，保留等级 2 权限和单用户名回退。
`general.MaidAITimeDebug` 默认关闭；开启后只计时服务端启用 AI 的 Brain 更新，超过 50 ms
以 ERROR 级别记录耗时、方块坐标、任务和当前家园 / 非家园范围。关闭时不增加时钟调用。

扩充既有 `MaidCommandSmoke`，在真实 Forge 服务端通过原生命令管理器验证：两个
`EntityPlayerMP` 进入原生玩家列表后，`@a` 的 get / set / add / min 均作用于两个玩家；
单用户名、按名称过滤、权限拒绝、负数及空选择器也通过。玩家是隔离构造的原生实例，
本专项不声称进行了两个联网客户端的实际操作。
真实 Brain 扩展传感器各延迟至少 75 ms，Log4j 捕获两条生产日志，实测 75.3113 / 76.0428 ms，
坐标 `(33,80,33)`、任务 `touhou_little_maid:idle`，非家园 / 家园范围分别为 13 / 19。
关闭诊断、普通快速 Brain 及 NoAI 不产生慢日志；原 XP 命令检查同时通过。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-command-smoke.gradle -PmaidCommandSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Amazon Corretto 25.0.4，配置缓存保留；完整构建和专项成功，1m 26s、37 项任务。
日志 `_work/upstream-fixes-p6.log`，结果目录 `_work/maid-command-smoke/run-1796474697966/`，
`result.txt=PASS`，输出 `MAID_COMMAND_XP_PASS` 并含 `maidNumSelectors=true twoPlayers=true aiSlowLog=true`。
NativeJdk 的 source / target 8 仅为夹具编译设置，不作为 Java 17 实际运行证明。

## 298. P3：近战附魔链与幼年妖精速度

2026-12-05。对照上游 `entity/passive/EntityMaid#doHurtTarget` 与
`entity/monster/EntityFairy#setBaby`，完成续查中的两项实体行为差异。
本地反编译 `EntityMob#attackEntityAsMob` 与 `EnchantmentHelper` 已核对真实 API：
额外附魔伤害在目标受伤前计算；成功命中后应用击退、攻击者水平减速、火焰附加和双方
`func_151384_a` / `func_151385_b` 回调，再保留现有物品命中耐久及女仆事件。

扩充既有 `MaidMeleeSmoke`：锋利 II 对普通目标造成 10.5 而非 8 点原始伤害；
亡灵杀手 II 只对亡灵加成；击退 II、火焰附加 II 与双方扩展附魔回调均通过。
目标拒绝受伤时，不施加击退、点燃、附魔回调或武器耐久消耗。
原有装备替换、六槽属性、存档和 650 tick 实际近战 AI 回归仍通过，45 次命中。

1.7.10 没有现代 FLYING_SPEED 属性；幼年加成映射为本端飞行转向加速度 ×1.2，
沿用原来的阻尼与实际世界碰撞。十次实际 mover 调用的成年 / 幼年位移为
2.3212999068 / 2.7855598881 格，比值 1.1999999999999957；重复设幼年不叠加，
NBT 往返保留，恢复成年后回到原速度。该对照不是自然实体 tick 或现代绝对航迹等价证明。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-melee-smoke.gradle -PmeleeSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Amazon Corretto 25.0.4，保留配置缓存；完整构建与专项成功，2m 8s、37 项任务。
日志 `_work/upstream-fixes-p3.log`；结果目录 `_work/maid-melee-smoke/seed-0-1796474910219/`，
`result.txt=PASS`。输出 `MAID_MELEE_ENCHANTMENT_PASS`、`MAID_FAIRY_FLIGHT_PASS`、
`MAID_MELEE_AI_650_PASS` 及 `MAID_MELEE_COMPLETE_PASS`。未补 Java 17 完整 GTNH 验收。

## 299. P2：实体占位物生成与消耗

2026-12-05。对照上游 `item/ItemEntityPlaceholder#useOn`，本端使用真实 1.7.10
`Item#onItemUse`：点击可编辑方块顶面，按 RecipeId 查找非物品配方并调用既有 spawnOutput；
生成成功后扣一件。`ItemInWorldManager#activateBlockOrUseItem` 恢复创造模式的物品数与 metadata；
取消生成或碰撞失败保留原物品。空中右键 NEI 查询保留，中英文提示和旧类说明已更新。
上游占位物传入 null 库存并跳过原料复制；本端 findCopyData 同样允许 null，
但真实祭坛传入非 null 库存时仍要求复活胶片，不放宽实际祭坛的材料规则。

复用 AltarEntitySmoke 和真实 CraftTweaker 3.4.8：通过原生 ItemInWorldManager 验证
生存 / 创造成功和 EntityJoinWorldEvent 取消，各一次生成尝试、正确物品数量及 NBT；
五个非顶面、无标签 / 无效 RecipeId / 物品配方、空栈和碰撞拒绝均通过。
内置召唤箱与默认女仆均能从占位物生成；真实空祭坛库存仍不能无胶片复活。
原有实体附加 NBT、UUID / 碰撞、挂画 / 物品框 / 绳结、脚本重载和真实祭坛守恒检查同时通过。
测试损坏 NBT 的拒绝分支会主动产生错误日志，不能把这些预期错误当作专项失败。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-altar-entity-smoke.gradle spotlessApply build runServer --offline --no-problems-report
```

专项脚本将 IC2 API 的 zipTree 在配置阶段解析，移除执行期闭包对 Project 的捕获；
未新增生产依赖，也未禁用配置缓存。本次完整构建及专项在 Amazon Corretto 25.0.4 成功，
1m 38s、38 项任务，配置缓存已存储。日志 `_work/upstream-fixes-p2.log`，
目录 `_work/maid-altar-entity-smoke/run-1796475173024/` 的 result.txt 为 PASS；
输出 `ALTAR_ENTITY_PLACEHOLDER_PASS` 和 `ALTAR_ENTITY_COMPLETE_PASS`。未执行完整 GTNH 整包验收。

## 300. P5：药水动画分类、模型缩放与手办名称

2026-12-05。对照上游 InnerClassify、MaidModelInfo#decorate 和 ItemGarageKit#getName。
1.7.10 ItemPotion.isSplash(metadata) 区分喷溅与可饮用药水；女仆包实体缩放夹取
0.2–2.0，保留有限数校验和独立的物品缩放；手办经客户端代理读取模型元数据名称，
CommonProxy 保留普通语言键 / 原始 ID 回退，不加载客户端模型类。

新增隔离原生客户端专项，不改变生产模型资产：使用既有 winefox 几何 / 纹理生成本地测试包，
包位于忽略运行目录并附来源 / CC BY-NC-SA 4.0 说明，生产目录无新资产。
实际验证水瓶、普通与喷溅药水四种 metadata 的双手 hold / swing 条件，普通 drink 动作保留；
真实载入 -1、0、0.1、10、0.65 五种实体缩放，结果分别为 0.2、0.2、0.2、2、0.65，
每项 render_item_scale=10 均保持独立；中英文模型包名称、字面名称、内置短 ID、
未知模型、普通 / 未注册实体名称及实际 ItemStack tooltip 均通过。
测试覆盖真实客户端生产谓词与资源数据，不替代动画逐帧肉眼验收。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-client-parity-smoke.gradle -PclientParityNativeJdk=true spotlessApply build runClient --offline --no-problems-report
```

初次 `_work/upstream-fixes-p5.log` 已通过行为检查及构建（1m 59s），但 JVM 退出与
集成服保存竞争，末尾出现无完整堆栈的 Client Shutdown Thread 异常。
夹具调整为先原生 loadWorld(null) 等待集成服停止再 shutdown，生产逻辑未因此修改。
复跑 `_work/upstream-fixes-p5-final.log` 完整构建 / 客户端成功（56s、40 项任务），
集成服正常保存、卸载三维度，没有上述退出异常。结果目录
`_work/maid-client-parity-smoke/run-1796475574765/` 为 PASS，输出 MAID_CLIENT_PARITY_PASS。
日志 checks=99 含启动轮询断言，不代表 99 个独立功能场景。
两轮均为 Amazon Corretto 25.0.4 / Angelica，保留配置缓存；新增脚本执行期不捕获 Project。
本专项不覆盖 Java 17 完整 GTNH 整包或真实外部模型包的全部兼容性。

## 301. P6：AI 诊断覆盖原生调度并报告完整耗时

2026-12-05。完成第 297 节诊断的后续适配：上游 `EntityMaid#customServerAiStep` 的
Brain 同时调度传感器和行为，本端 Brain 与 1.7.10 `EntityLiving#updateAITasks` 分开执行。
仅包住本端 Brain 会漏记原生任务；首阶段越过阈值即输出又会低报双阶段的总耗时。
现对两阶段分别计时、按 `ticksExisted` 合计，在 `onLivingUpdate` 的 finally 统一输出，
每 tick 至多一条；原生阶段包含目标选择器、任务、导航和控制器。该范围是旧版适配边界，
不声称与现代 Brain 逐方法一致。默认关闭、客户端及 NoAI 不增加时钟调用。

扩充 `MaidCommandSmoke`，加载原生世界更新所需区块后，通过
`WorldServer#updateEntityWithOptionalForce` 驱动实体，而非手工调用 goal：

- 慢任务、慢目标选择器均产生告警；关闭诊断时慢任务仍执行但静默，NoAI 跳过任务及日志。
- 传感器 / 原生任务各延迟至少 75 ms，同一 tick 只有一条日志，报告 153.1557 ms；
  下一 tick 独立报告 150.791 ms，没有在第一阶段提前写出约 75 ms 的不完整结果。
- 两个各自小于 50 ms 的 30 ms 延迟合计产生一条 62.2158 ms 告警。
- 原 Brain 单阶段、家园 / 非家园元数据、普通快速 Brain、多玩家选择器及 XP 命令回归同时通过。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-command-smoke.gradle -PmaidCommandSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Amazon Corretto 25.0.4；配置缓存保留并存储；完整构建与原生服务端专项通过，
1m 35s、37 项任务。日志 `_work/continue-ai-timing.log`，结果目录
`_work/maid-command-smoke/run-1796479636590/` 的 result.txt 为 PASS。
输出 `MAID_AI_NATIVE_TIMING_PASS`（含 `completeDuration=true combinedThreshold=true`）
及 `MAID_COMMAND_XP_PASS`，服务端正常保存并卸载三维度。`test` 仍为 NO-SOURCE，
行为证据来自独立 Forge 冒烟；本轮未重跑 Java 17 / 完整 GTNH 整包验收。

## 302. P3：弓箭友军命中保护

2026-12-05。对照锁定上游 `event/EntityHurtEvent#onArrowImpact`，以
`ArrowImpactMixin` 在原生 EntityArrow 的碰撞候选查询中过滤同主宠物、主人 / 同队实体和
`maidRangedAttackIgnore`。已核对真实 `EntityTameable#func_152113_b`、`isOnSameTeam`
与 `EntityArrow#onUpdate`；空主人串不构成同主关系。1.7.10 没有 ProjectileImpactEvent，
原生箭在伤害调用前点燃、拒绝伤害又会反弹，因此只取消伤害事件无法复现保护。

独立无 Mod 注解的 MaidArrowProtectionChecks 由精简服 wrapper 或整包 controller 调用，
通过实际 WorldServer.updateEntityWithOptionalForce 更新 EntityArrow / EntityMaidArrow。
15 场景检查生命、点燃、击退、嵌箭、存活和飞行方向，覆盖主人、同主狼 / 女仆、队友、
忽略名单、异主宠物、陌生生存玩家、空主人串、其他驯服射手、普通玩家 / 骷髅 / 无主箭、
友军后方目标、方块嵌入及女仆早期重力补偿。普通箭不会因女仆的命中忽略配置而失去原生伤害。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-arrow-protection-smoke.gradle -PmaidArrowSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Amazon Corretto 25.0.4，完整构建和专项成功（3m 23s，37 项任务），配置缓存保留。
日志 `_work/remaining-align/arrow-build-smoke.log`，结果目录
`_work/maid-arrow-protection-smoke/run-1796480797823/` 为 PASS，输出 MAID_ARROW_PROTECTION_PASS cases=15。
服务端正常保存 / 卸载三维度。平台适配允许同一 tick 命中被保护友军背后的敌人，不声称与
现代取消最近命中后的逐 tick 射线时序完全相同。

## 303. P3：替换陆地原生安全点并对齐类型接受流程

2026-12-05。依据上游 MaidNodeEvaluator 和锁定 1.20.1 WalkNodeEvaluator，移除本端
PathFinder.getSafePoint 及 PathFinderAccessor。陆地 A* 与食物 BFS 共享现代类型接受流程：
全体积类型 / 成本缓存、逐层阶高和下落、方向相关净空、部分碰撞源扫掠、独立梯子节点、
浮水起点与 OPEN 中心的包围盒角落回退。修正把 WATER 当成禁止阶高来源的错误；现代限制
STICKY_HONEY 在目标原版不存在。普通候选按类型接受，扫掠用于现代对应的特殊分支。

既有 32 组图检查扩充为 42 组，覆盖水中和边缘触水起点、OPEN 角落、底部闭合活板门、
轨道起点上下文、半砖、3 格接受 / 4 格拒绝的落差、下落熔岩、水源阶高及斜向悬挑净空。
连同原生 tick 绕火移动共 43 项，零失败；女仆 56 tick 满血抵达，未点燃，图查询零新增区块。
普通坐标导航、实体目标导航和食物 BFS 的对应路线判断同时通过。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

Amazon Corretto 25.0.4，完整构建及专项通过（1m 33s，37 项任务），配置缓存保留。
初轮 `_work/remaining-align/land-build-smoke.log` 的 42 项通过后，交叉审查发现深落差拒绝会污染
同坐标的原始地形缓存。现将原始地形与可变节点状态分离，仅部分碰撞节点关闭；
新增同一个 evaluator 先拒绝 4 格、再从较低来源接受同一 3 格落点的回归，避免新建 evaluator 掩盖时序问题。
最终日志 `_work/remaining-align/land-final-build-smoke.log`，结果目录
`_work/maid-land-path-smoke/seed-0-1796481525160/` 为 PASS；SUMMARY probes=43 graphFailures=0。
地板和净空使用 Forge 1.7.10 实际碰撞回调；没有引入现代 Minecraft API。
粉雪 / 蜂蜜 / 水浸状态及任意第三方现代路径 hook 没有通用对应入口，保留明确的平台边界。
水下仍使用既有站姿图；本节不恢复已放弃的游泳碰撞箱或低矮水道通行。

## 304. P5：本地女仆与坐垫模型包 F3+T 完整重载

2026-12-05。对照上游 ReloadResourceEvent、CustomPackLoader 和 GeckoModelLoader，在
ClientProxy 注册真正的 IReloadableResourceManager listener，注册时立即初始化，F3+T 时
重新扫描 tlm_custom_pack 文件夹 / ZIP。释放加载器拥有的纹理、图标、缩略图、几何、动画、
条件和语言数据，移除坐垫在 TextureManager 中保留的旧 ZIP 纹理对象；不清理附属手动注册的条件。
版本号使现有女仆 / 坐垫重建动画队列，已打开的列表和详情改用新元数据；删包时返回列表或默认
外观，保留实体原有模型 ID。玩家外观请求仍由既有请求身份校验阻止过期异步结果提交。
本地包手册改为 F3+T 文案；既有音效资源域枚举触发的重载路径保留。

MaidModelReloadSmoke 在真实客户端调用 Minecraft.refreshResources（F3+T 同一路径），
使用夹具原创生成的 MIT 几何、动画与 PNG，执行文件夹 / ZIP 增改删；检查真实 GL 贴图红→绿、
几何与 clip 替换、已删条件消失、旧实体 / 浏览器 / 女仆详情 / 坐垫详情更新、GPU 缩略图释放、
重复重载无资源数量累积、删包不改存档 ID、外部条件对象保留及声音资源版本增长。48 项断言通过。
初轮 `_work/remaining-align/reload-build-smoke.log` 因夹具没有启用默认关闭的模型图标缓存，
在“重载前确实已有 GPU 缩略图”断言失败；夹具临时开启并 finally 恢复配置，保留此断言，
没有把空缓存清理当作通过证据。生产同时将条件清理收窄至 owned animation keys。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-model-reload-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle -PmodelReloadNativeJdk=true -PdedicatedNativeJdk=true spotlessApply build packageMaidModelReloadSmoke verifyMaidDedicatedAcceptanceJars runClient --offline --no-problems-report
```

Amazon Corretto 25.0.4，配置缓存保留；完整构建、客户端专项与独立验收 JAR 包装成功，
2m 1s、50 项任务。最终日志 `_work/remaining-align/reload-final-build-smoke.log`，
目录 `_work/maid-model-reload-smoke/run-1796481590543/` 为 PASS，输出 MAID_MODEL_RELOAD_PASS checks=48。
集成服正常卸载后客户端退出。独立重混淆夹具
`_work/maid-model-reload-smoke/package/tlm-model-reload-smoke.jar` 的目标为 Java 17，
包装验证不代替实际完整 GTNH / Java 17 运行；该证据另记下一节。

## 305. P5 / P6：Java 17 完整 GTNH 模型热重载验收

2026-12-05 22:47–22:54。使用 Prism GT New Horizons 2.9.0 的隔离实例、
Microsoft OpenJDK 17.0.16+8-LTS 和实际 NVIDIA P106-100（OpenGL 4.6.0，驱动 582.70）。
归档清单包含 244 个 JAR（含一个测试 JAR），FML 报告 325 个模组标识。
生产包为 `build/libs/touhou_little_maid-6749d73.jar`，SHA-256：
`1BC0FD48DD26994A03CB57948C09D9E01C937804F83CD53F7FC4B6A6766978AB`。

```powershell
.\scripts\run-maid-full-pack-smoke.ps1 -JavaExecutable 'C:/Users/zhou2008/.jdks/ms-17.0.16/bin/java.exe' -Mode visual -ProductionJar 'build/libs/touhou_little_maid-6749d73.jar' -SmokeJar '_work/maid-model-reload-smoke/package/tlm-model-reload-smoke.jar' -ReuseDirectory '_work/maid-full-pack-smoke/performance-50-20261205-100041-614' -SkipBuild
```

runner 将模型重载专项复制为 `tlm-client-smoke.jar`，SHA-256 为
`E477646429890EF3F9667AECD7CEA0A8568917279F53D807997C9E05C9BD22D5`；
实际资源列表含 `Maid model reload smoke`。22:54:22 输出
`MAID_MODEL_RELOAD_PASS checks=48`，覆盖文件夹 / ZIP 增改删、元数据、几何、动画、条件、
GL 纹理、现有实体、已打开浏览器 / 坐垫详情、重复重载及声音重载。
根目录及归档 `result.txt` 均为 PASS，22:54:28 正常保存并卸载集成服。

聚合日志 `_work/remaining-align/java17-client-reload.log` 输出
`MAID_FULL_PACK_RUNNER_PASS count=50`。完整证据归档在
`_work/maid-full-pack-smoke/performance-50-20261205-100041-614/runs/20261205-224700-382/count-50/`，
含 JVM 参数、运行时信息、模组哈希清单、图形信息、stdout / stderr 和 PASS 文件。
`count=50` 是复用 runner 的默认标签，本次执行模型重载夹具，不是 50 女仆性能测量。
日志仍有 AE2 CSV Export 及 Forge load-complete 等第三方诊断，本节不声称日志零错误、
系统 IME 或真人音频听测通过。

同一发布包已核查基础类 2956 个，最大 major 52，Java 21 覆盖层 555 个，
Multi-Release=true；无 smoke 类或 `net/minecraft/` 类，包含 ArrowImpactMixin，
不含已移除的 PathFinderAccessor。检查结果为 `_work/remaining-align/release-verification.json`。

## 306. P3 / P6：Java 17 完整专用服弓箭与寻路回归

2026-12-05。使用第 305 节同 SHA-256 的 `touhou_little_maid-6749d73.jar`，
将第 302 节弓箭检查及第 303 节代表性陆地 evaluator 检查加入独立专用服控制器。
初轮目录 `_work/maid-dedicated-acceptance/java17-20261205-224602-348/` 的
`DEDICATED_LAND_EVALUATOR_PASS` 和既有行为检查通过，弓箭首例在“箭继续飞行”断言失败。
主人生命、未点燃、无嵌箭和无击退断言均已通过；失败存档确认旧备份夹具的
`backup-automatic-min-hash` 女仆正处在箭道中，生命由 13 降为 6、Fire=86，且受正向击退。
这证明箭穿过主人后实际命中了另一名异主实体，不能据此修改生产命中保护。

夹具移到 `(736,120,736)` 的独立场地，预载实体更新需要的区块范围、检查无外部实体并
清空射线空间，全部 15 场景断言保留。Witchery 的加入世界监听器会绕过
`NetHandlerPlayServer#sendPacket`，通过 FML 直接读取 NetworkManager.channel；
原夹具的空 channel 导致 NPE。现使用原生 EmbeddedChannel 激活 NetworkManager，
没有握手 dispatcher 时 FML 正常忽略外发，finally 关闭通道并释放消息。
这些是 P6 测试隔离及整包夹具适配，不改变发布包生产代码，也不构成真实网络玩家验证。

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-arrow-protection-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle -PmaidArrowSmokeNativeJdk=true -PdedicatedNativeJdk=true spotlessApply build verifyMaidDedicatedAcceptanceJars runServer --offline --no-problems-report
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable 'C:/Users/zhou2008/.jdks/ms-17.0.16/bin/java.exe' -JavaMajor 17 -ReleaseJar 'build/libs/touhou_little_maid-6749d73.jar' -SkipBuild
```

JDK 25 完整构建、专项及 Java 17 夹具打包通过（2m 23s，46 项任务），配置缓存保留。
日志 `_work/remaining-align/arrow-isolated-build-smoke.log`，独立弓箭专项仍为
`MAID_ARROW_PROTECTION_PASS cases=15`。打包校验附属 5 个、控制器 13 个 class，
major 均不超过 61；控制器 SHA-256 为
`0F8E9B15C2339440D4237787DF70606D7ABA12CF3AD260CEF5B352FE00CFA18D`。

第二轮 `_work/maid-dedicated-acceptance/java17-20261205-231619-925/` 的前六个弓箭场景
及陆地检查通过，普通骷髅箭伤害断言未通过，未生成 write PASS。后续将普通箭场景的 Cow
目标分别创建，避免不同场景复用目标状态；增加只读 LivingAttack / LivingHurt 旁听和实体前后状态，
不修改事件取消、伤害或生产判定。现有证据不能仅凭失败断言认定 Battlegear 替换箭或模组禁止
骷髅伤害动物。该版完整构建、全部 15 场景及夹具包装通过（43s，46 项任务），日志
`_work/remaining-align/arrow-isolated-diagnostic-build.log`，独立结果目录
`_work/maid-arrow-protection-smoke/run-1796484364659/` 为 PASS。
该版控制器 14 个 class，major 不超过 61，SHA-256 为
`AE06FC0E0C6767C94EA08BAAFE669D2D41574B6A47C1F7F2FBFB2777AEA7E6E6`。

第三轮 `_work/maid-dedicated-acceptance/java17-20261205-232752-640/` 的普通玩家、骷髅和
无主箭均实际造成 8 点伤害，保留点燃、嵌箭和事件分发；陌生玩家场景没有触发伤害事件，
未生成 write PASS。原生箭在命中前会跳过 capabilities.disableDamage 玩家；夹具在创建和
world spawn 后都通过原生管理器设置 SURVIVAL，并在每次射击前检查生存能力、原生碰撞候选及射线交点，保护场景
也执行同样的前置断言。停放点移到同一区块的射线外以简化场地，输出区块归属、玩家能力和
同队判定；现有证据不据此认定此前失败由跨区块缓存或特定模组造成。

最终 JDK 25 完整构建、全部 15 场景及 Java 17 包装通过（40s，46 项任务），配置缓存保留。
日志 `_work/remaining-align/arrow-post-join-build.log`，独立结果目录
`_work/maid-arrow-protection-smoke/run-1796485434564/` 为 PASS。测试源码集使用 Java 8
语法目标，新增诊断使用显式类型转换；生产代码的现代 Java 配置保持原有规则。
最终控制器 14 个 class、附属 5 个 class，major 均不超过 61；控制器 SHA-256：
`106D9B5C9164F9EDF3A82509B5E461CD1A59F6E4B578A3645063A503A8B5E9F2`，
附属 SHA-256：`6281E93EA44FF1D4A3DB07087E679B6220A15F6008DE582A7374A07CC560395D`。

2026-12-06 00:00–00:03，使用 Microsoft OpenJDK 17.0.16+8-LTS，
同一固定生产包 SHA-256 `1BC0FD48DD26994A03CB57948C09D9E01C937804F83CD53F7FC4B6A6766978AB`，
在独立 219 JAR GTNH 2.9.0 专用服目录完成 write / read 双 JVM 验收：
`_work/maid-dedicated-acceptance/java17-20261205-235631-321/` 的两个 result 文件均为 PASS，
日志分别输出 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write/read java=17.0.16`；
写入阶段 `DEDICATED_ARROW_PROTECTION_PASS cases=15`、`DEDICATED_LAND_EVALUATOR_PASS`，
读取阶段 `MAID_BACKUP_RESTART_PHOTO_COMMAND_PLACE_PASS`、
`MAID_BACKUP_UNLOADED_DUPLICATE_STALE_INDEX_PASS`、`DEDICATED_REAL_ENTITY_ANVIL_RELOAD_PASS`
及 `DEDICATED_NO_AI_CROSS_JVM_NBT_PASS` 均通过。最终控制器 SHA-256 为
`106D9B5C9164F9EDF3A82509B5E461CD1A59F6E4B578A3645063A503A8B5E9F2`，附属为
`6281E93EA44FF1D4A3DB07087E679B6220A15F6008DE582A7374A07CC560395D`。
runner 输出 `_work/remaining-align/java17-dedicated-final-final.log` 的
`DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`。运行还包含第三方加载诊断，本结果只声明列出的
行为检查、写入和重载成功。

## 307. P2 / P3 / P5 / P6：六项上游行为差异修复（2026-12-06）

基于本端 `ff133e5` 和锁定上游 `8a3ac5e9`，完成雕像材料、墓碑提取、跨维度拦截、
日程三维范围、MoLang 用物查询和死亡坐标通知六项修复。
新增夹具仅在显式 init 脚本中编译，不进入发布 JAR。

实际执行命令（Amazon Corretto 25.0.4）：

```powershell
.\gradlew.bat -I scripts/maid-statue-restore-smoke.gradle spotlessApply build runServer
.\gradlew.bat -I scripts/maid-entity-parity-smoke.gradle spotlessApply build runServer
.\gradlew.bat -I scripts/maid-home-range-smoke.gradle spotlessApply build runServer
.\gradlew.bat -I scripts/maid-molang-use-query-smoke.gradle -PwithAngelica=false spotlessApply build runClient
```

四组最终调用均保留 configuration cache 并返回成功；无需禁用缓存或使用 NativeJdk 绕过开关。
服务端夹具使用 `release=8`，客户端夹具使用 `release=17`，实际执行 JVM 均为 Java 25，
这些编译级别不是 Java 8 / 17 实际运行证据。标准 `test` 仍为 `NO-SOURCE`。

- 雕像：`MAID_STATUE_RESTORE_PASS cases=12`。通过真实凿子玩家入口创建四尺寸雕像，
  经原生 `ItemInWorldManager.tryHarvestBlock` 验证核心 / 非核心及生存 / 创造破坏。
  大型 54 格只移除被破坏格，其余 53 格为黏土且无残留 TE；生存仅掉一块黏土。
  原生 `Explosion.doExplosionB` 的单格影响列表覆盖核心 / 非核心回调，不掉隐藏雕像物品；
  微型雕像仍能在有支撑的火上烘焙。爆炸测试不覆盖射线选点 / 爆炸事件取消；
  大范围爆炸仍可继续摧毁影响列表中的黏土。构建与专项 1m 40s、37 项任务，
  日志 `_work/six-parity-statue-smoke.log`。
- 墓碑 / 维度 / 死亡通知：`MAID_ENTITY_PARITY_PASS assertions=43`。
  覆盖整座墓碑累计容量预检、普通满包原子拒绝、潜行强取、63+64 原生部分合并、
  `ItemTossEvent` 和 `EntityJoinWorldEvent` 取消后的 NBT 余量守恒及重试。
  对 `travelToDimension(-1/1)` 验证当前世界 / 维度 / UUID 不变、安全落点、无加载落点及死亡对象。
  这是原生迁移入口验证，不等同于自然走入完整门框的端到端场景。
  确认死亡后发送模型名、取整 XYZ 和数字维度；默认 / 显式开启、关闭、重复回调、
  两层死亡取消及离线主人均通过。构建与专项 41s、37 项任务，
  日志 `_work/six-parity-entity-smoke.log`。
- 日程：`MAID_HOME_RANGE_PASS cases=15`。保留六个原水平半径用例，新增纯纵向超界、
  圆柱内球外、球内不同楼层、非家园纵向 / 斜向精确边界，以及家园范围和中心 Y 用例。
  先用不带 home 的真实导航证明地形可达，再附加家园限制并运行生产 goal，防止把不可达当成范围拒绝。
  采用中心附近的真实石阶；不声明自然调度完整走完楼梯或联机表现通过。
  构建与专项 40s、37 项任务，日志 `_work/six-parity-home-range-smoke-fixed.log`。
- MoLang：`MAID_MOLANG_USE_QUERY_PASS serverChecks=51 clientChecks=142`（客户端数含启动检查）。
  真实客户端及集成服使用生产 `MolangParser`、`AnimationContext` 和原生实体，
  核对六种查询、query / q 别名、主手进食、加速进食、副手弓、停止、睡眠 / 苏醒及秒单位。
  从真实女仆复制 watcher 到客户端女仆并调用生产用物状态 tick，验证剩余时间来自同步值；
  同一批表达式在女仆 / 玩家 / 牛之间切换，普通生物回退为 false / 0，复合表达式保持有效。
  使用 `withAngelica=false` 的精简客户端，没有新增视觉截图或模型包逐帧外观验收。
  构建与专项 1m 3s、39 项任务，日志 `_work/six-parity-molang-smoke-final.log`。

API / 平台适配：

- `PoiManager#getInRange` 的三维球及包含边界语义已直接核对 Mojang 官方 1.20.1 字节码和映射。
  本地证据在 `_work/upstream-home-range-20261206/`，包含官方 manifest、映射和 javap 输出；
  仅用于核对，不纳入提交。
- 本地传送复用既有 helper，候选 X/Z 为 ±8、Y 为脚底取整后 [-8,7]，最多 16 次、首次成功即停。
  上游外层循环可能继续多次成功传送；现代发光效果不移植。本轮修复保证不进入目标维度，
  不宣称绝对航迹或现代状态效果完全等价。
- 原版 1.7.10 没有 `showDeathMessages` gamerule。缺省按上游默认开启，若显式添加并设为 false 则关闭。
  数字维度消息通过字符串断言；JourneyMap 实际导入 UI 未单独验收。

专项夹具修正与保留日志：日程首轮在添加 home 后仍要求超界路径，触发现有家园节点限制，
失败见 `_work/six-parity-home-range-smoke.log`；调整预检时序与阶梯几何后 15 例通过。
MoLang 首轮的复合运算采用 float，旧绝对容差 1e-7 对 1.6 秒加权过严；
独立查询仍用 1e-7，复合改为 max(1e-6, 4 × float ULP)，此容差仍足以检测缺失的布尔分支及整体归零。
第二轮行为断言通过，但在 tick 内卸载世界触发原版 `thePlayer` 空指针；
改为让当前 tick 返回后走原生 shutdown，最终命令和 result.txt 均成功。
前两轮分别保留 `_work/six-parity-molang-smoke.log` 和 `_work/six-parity-molang-smoke-fixed.log`。
最终日志末尾仍有无完整堆栈的 `Client Shutdown Thread` 提示，Gradle 返回 0；
本专项不以临时世界保存或重进作为验收目标，不将该提示包装为已验证的无警告关机。

本节不扩展为 Java 17、完整 GTNH 客户端 / 专用服、多人联机或既有性能目标验收。

## 308. P5：统一上游模型包并移除额外内置目录（2026-12-06）

按用户要求取消移植版额外的五款酒狐注册、33 条椅子注册和两个虚拟内置分类，
保留上游默认包安装、本地文件夹 / ZIP 加载及公共动作。
默认女仆及缺失模型回退采用上游 `touhou_little_maid:hakurei_reimu`；
酒狐短 ID 仅保留兼容映射，不再作为独立模型注册。

实际执行（Amazon Corretto 25.0.4，保留 configuration cache）：

```powershell
.\gradlew.bat -I scripts/maid-model-parity-smoke.gradle -PwithAngelica=false spotlessApply build runClient
.\gradlew.bat -I scripts/maid-model-reload-smoke.gradle -PwithAngelica=false build runClient
```

上游模型目录专项最终输出 `MAID_MODEL_PARITY_PASS checks=108`，完整构建和客户端任务
`BUILD SUCCESSFUL in 2m 16s`，39 项任务。标准 `test` 仍为 `NO-SOURCE`；
新夹具仅由显式 init 脚本编译，不进入发布 JAR。日志 `_work/model-parity-20261206-final.log`，
隔离实例 `_work/maid-model-parity-smoke/run-1796525915623/` 的 `result.txt` 为 PASS。

- 254 个规范女仆 ID（234 个基础条目和 20 个纹理变体）、六个女仆包、
  63 个椅子条目与三个椅子包；无虚拟内置分类或短 ID 重复选项，女仆包顺序与上游一致。
  默认坐垫来自包内已加载几何，缺失 ID 回退包中的默认坐垫。
- 新女仆与空手办数据使用灵梦；未知自定义模型 ID 保留，渲染回退灵梦。
  五种酒狐短 ID 的 setter、旧实体 NBT 读取与重存、模型条目解析及手办本地化名称通过；
  空预设切换器不改变外观。普通资源刷新后版本递增一次，模型与椅子目录均无重复。
- 实际 GPU 缩略图包含灵梦、五款酒狐和默认坐垫，逐张验证可见像素并导出 PNG；
  六张女仆图各有 2231–3551 个可见像素，坐垫为 665 个。
  已查看 `_work/model-parity-thumbnails.png` 七图合成，几何和纹理可见；
  此项验证不等同于所有模型、动作及附件的逐项视觉验收。

首轮 `_work/model-parity-20261206.log` 在加入世界首个 ClientTick 即生成缩略图，
早于原生 RenderManager 初始化，首张透明且像素断言失败，不计为通过。
夹具改到 RenderTick END，至少等待 20 个世界渲染帧及 10 个玩家 tick；
最终实际为 20 帧 / 12 tick。保留原有像素断言，改为先保存 PNG 再断言以便诊断，
未为此修改生产渲染器。

随后对最终生产代码复跑既有资源生命周期专项，输出 `MAID_MODEL_RELOAD_PASS checks=48`，
`BUILD SUCCESSFUL in 2m 24s`，35 项任务。目录 / ZIP 的元数据、几何、动画、条件、纹理，
既有实体、已打开选择界面、坐垫详情、移除与重复重载均通过，音效资源重载也保持有效。
日志 `_work/model-parity-reload-20261206.log`，
隔离实例 `_work/maid-model-reload-smoke/run-1796526052980/` 的 `result.txt` 为 PASS。

最终发布 JAR `build/libs/touhou_little_maid-f66e657-master+f66e657321-dirty.jar` 的
SHA-256 为 `EF05FD7C10DFCBE73636D34E2385E6DF4810895B50DD9048915531A92123497C`。
已检查 6405 个归档条目：移除的酒狐独立几何 / 动画 / 纹理、`MaidGeoModel` 及新专项夹具
均不在发布 JAR；上游包内灵梦、酒狐和共享动作继续保留。

本节使用关闭 Angelica 的精简客户端与 Java 25；未重新验收 Java 17、完整 GTNH、
多人联机及性能指标。空模型目录路径完成源码检查，不宣称模拟了磁盘故障。

## 309. P3：中国象棋盘面与棋子交点对齐（2026-12-06）

截图复核发现棋盘顶面 atlas 的 U/V 与模型 X/Z 反向，网格中心与棋子横向相差约
0.298 方块，重置纹理也落在逻辑重置区的另一侧。恢复 `TileEntityCChessRenderer`
盘面自身的 Y180 补偿；共享 facing、棋子、选中标记及点击坐标保持原有实现。
此前将该补偿与共享 facing 旋转混为一谈并移除的结论不成立，已更正移植记录。

实际执行（Amazon Corretto 25.0.4，保留 configuration cache）：

```powershell
.\gradlew.bat -I scripts/maid-cchess-alignment-smoke.gradle build runClient
```

主工作区同时有进行中的 Patchouli 改动：首轮因 `BookPages.resolveItems` 的访问级别和
手册格式检查失败；随后又遇到共享 `build/libs` 的 JAR 占用，独立输出尝试仍被手册格式检查阻断。
因此在 `43f0996` 的独立检出中仅加入本次象棋修复和专项运行上述完整命令，
生产 renderer、专项 Java 和 init 脚本均与主工作区逐一比较 SHA-256，确认完全一致。
未修改或回退正在进行的手册工作。

最终 `BUILD SUCCESSFUL in 2m 58s`，42 项任务；`test` 为 `NO-SOURCE`。
精简客户端使用 Angelica 2.2.43 和 DIRECT 模式，输出
`MAID_CCHESS_ALIGNMENT_PASS checks=935`，`result.txt` 为 PASS。
专项经真实 TESR 和 512×512 FBO 验证：

- 四朝向共 360 个局部点击交点映射、360 个实际 GPU 网格交点和 36 个横线之间的非对称边线采样。
- 八个实际重置区位于对应朝向的逻辑正 X 一侧，128 个初始棋子区域与点击位置重合，四个选中标记可见。
- 四组旧反向贴图的 GPU 负对照均被边线采样拒绝，防止仅验证坐标公式互逆而漏掉盘面纹理错位。
- 输出八张空盘 / 选中盘 PNG；已查看四个朝向的完整棋盘，棋子与网格交点对齐，棋盘边缘和重置区完整。

成功日志复制到 `_work/cchess-alignment-20261206-pass.log`，
截图及结果复制到 `_work/cchess-alignment-validation/`。
原始隔离检出位于 `C:\Users\zhou2008\.codex\worktrees\cchess-alignment\TouhouLittleMaid-GTNH`。
该片验证客户端渲染及局部点击换算，不扩展为完整 GTNH、Java 17、真实右键落子对局或多人同步验收。
日志结尾仍有无完整堆栈的 `Client Shutdown Thread` 提示；Gradle 返回 0、全部像素断言通过，
不将该提示表述为已验证的无警告关机。

## 310. P4：补齐内置 Patchouli 通用手册功能（2026-12-06）

接续内置阅读器，补齐多书 / 资源包索引、语言回退、通用页面 / 文本宏、模板组件与处理器、
原生成就 / flag 锁、书签 / 阅读位置 / 手动任务持久化、文本预览、三维结构投影和公共开书 API。
新增配方产物自动映射、快捷栏持书 Ctrl/Shift 悬停查书、生存背包入口、动态名称 / 版次、
`pamphlet`、自定义填充 / 配方贴图、正文溢出模式及真实统计同步后的解锁提示。
接口、资源约定及明确的平台替代见 `PATCHOULI.md`。

实际执行（Amazon Corretto 25.0.4，保留 configuration cache）：

```powershell
.\gradlew.bat -I scripts/patchouli-smoke.gradle spotlessApply build runClient
.\gradlew.bat -I scripts/patchouli-server-smoke.gradle spotlessApply build runServer
```

最终客户端使用 Angelica 2.2.43 / DIRECT 与精简依赖栈，加载 25 个模组。
`_work/patchouli-final-client.log` 为 `BUILD SUCCESSFUL in 2m 32s`，39 项任务，
输出 `PATCHOULI_SMOKE_PASS checks=277`；隔离目录
`_work/patchouli-smoke/run-1796529510842/result.txt` 为 PASS。
总数包含 `PATCHOULI_LOOKUP_PASS checks=15`、`PATCHOULI_ITEM_PASS checks=15`、
`PATCHOULI_TOAST_PASS checks=9`，不是将这三组再次相加。覆盖：

- 外置 / 模组 / 启用资源包书籍发现、ZIP 追加和移除、语言覆盖与回退、父分类 / secret / flag / 原生成就锁。
- 真实字体文本格式 / 样式栈、默认与扩展宏、链接 / tooltip / command，模板变量 / include / group / guard / processor。
- 原生工作台 / 熔炉、`recipe2` 与命名机器适配器；产物到章节的自动映射、spotlight 显式开启和覆盖优先级。
- 工作台四个木板输入的实际候选与 GPU 像素均可见；公开适配器复制矿辞候选，不修改原配方或矿辞列表。
- 实际持书、背包 Init / Action / tooltip 事件、其它模组控件及 Slot 冲突、锁变化和过时入口保护。
- 名称 / 字幕 / 版次的根元数据缓存、资源重载失效、中英文变更、旧式书籍 NBT 和高级 tooltip。
- 真实 S37PacketStatistics 经 NetHandlerPlayClient / Mixin 后的通知、首包静默、去重、父分类锁、关闭提示和 HUD GL。
- `pamphlet` 直接开章节、缺省滚动、TRUNCATE / RESIZE / OVERFLOW 与缩放后的正文链接点击区域。
- 页面 / 模板 / 实体的严格 JSON NBT、显示名和自定义实体名称；普通 SNBT 的 byte / short / long 和原生数组类型保持。
- pattern / sparse / metadata / ore / ANY / AIR、旋转、分层、实际 38 方块祭坛及转换后的原始方块信息。
- 真实客户端确认 / 旋转 / 分层 / 取消输入入口、三维预览及世界幽灵网格、卸载清理；开书包序列化及边界拒绝。

书籍、配方、编辑器、实体 / 模板、pamphlet、四种正文模式和祭坛预览共输出 14 张 PNG，
位于上述目录的 `patchouli-screenshots/`；已查看主要页面。专项在同一测试帧直接绘制多组内容，
书外像素不作为连续帧残影验证。日志中的缺失 `item_smoke:manual/.../missing.json` 是元数据专项
故意缺少正文的夹具，用于确认显示名称不读取整本书。结尾仍有无完整堆栈的 `Client Shutdown Thread`
提示；Gradle 返回 0、结果为 PASS，不把它表述为已验证的无警告关机。

服务端记录 `_work/patchouli-continue-server.log` 为 `BUILD SUCCESSFUL in 57s`，37 项任务，
输出 `PATCHOULI_SERVER_SMOKE_PASS checks=53 side=SERVER connection=none`；
`_work/patchouli-server-smoke/run-1796529346359/result.txt` 为 PASS。
真实专用服覆盖通用 API 初始化、客户端方法剥离（含书籍名称 / tooltip）、安全服务端物品名称、
书籍 NBT / 旧标签、条件 / 配方映射、开书包 round trip 与损坏数据拒绝；无客户端连接，
不将序列化专项表述为实际多人远程开书。其后修改限于客户端 NBT / 模板解析和客户端专项，
未修改本节已通过的通用 API、数据包或服务端行为。

本轮发现并修复：

- 1.7.10 的 OreDictionary.UnmodifiableArrayList 委托迭代却继承空存储 spliterator，
  现代 JDK 的 stream 会丢失实际候选；原生转换和公开 Recipe 适配器改为迭代深拷贝。
- 客户端未加载位置仍可能 `blockExists=true`。专项记录 EmptyChunk，加载数检查前后均为 49；
  投影拒绝该占位区块，不发起加载或方块写入。
- 原生 JsonToNBT 保留 JSON 对象键的引号。严格 JSON 递归转原生标签，普通 SNBT 继续原生解析。
- `scripts/patchouli-server-smoke.gradle` 初次完整运行虽输出 51 项 PASS，Gradle 最后报告
  `cannot serialize object of type 'org.gradle.api.internal.project.DefaultProject'`；
  原因为执行期闭包捕获 Project。把实例 File 在配置期解析后，后续 53 项及构建通过，缓存成功保存。
  未添加例行 `--no-configuration-cache`。

客户端验收使用的提交前发布 JAR 为
`build/libs/touhou_little_maid-43f0996-master+43f0996e16-dirty.jar`，SHA-256：
`7EFCCE61C51966E6EF3A19EBC41160E1B9E3A59517534979A814340EB6E245DB`。
归档检查 6502 项：新增运行类、9 张手册贴图、2 个声音和 Patchouli 许可 / NOTICE 均已打包，
`src/smoke` 夹具不进入发布 JAR。`test` 仍为 NO-SOURCE，本节证据来自上述原生专项。
本轮未重新执行 Java 17、完整 GTNH、实际多人联机和性能验收，不宣称现代插件二进制兼容。

### P4 手册正文与插图复核（2026-12-06）

对照锁定上游的中英文手册，恢复展示槽和油库里插图页及语言键，补齐饰品保护、召唤女仆、
祭坛和 P 点修补说明。修正原版外观页、`/tlm` 重载说明及妖精生成 / 目标描述，
Et Futurum 旗帜、经验修补和图腾按实际条件说明。附魔之瓶与独立 P 点物品分别说明经验和 Power。
现代进度 / 方块状态 / 配方接口及明确排除项仍见 `PATCHOULI.md`，不因文案复核宣称运行行为完全一致。

静态逐文件核查通过：52 章节、129 页，书目与资源文件一致，中英文无重复手册键、缺失页面翻译
或图片引用；上游只缺在线下载截图和前哨站生成对应的两条已排除语言键。
恢复的 `last_slot.png`、`slime.png` SHA-256 与锁定上游一致，许可和署名已记入 `NOTICE.md`。
现有章节内部链接及祭坛配方 ID 核查未发现无效引用。

使用 Temurin 25.0.5.1+2 执行 `.\gradlew.bat build`，保留 configuration cache，
`_work/patchouli-content-build.log` 为 `BUILD SUCCESSFUL in 2m 3s`，30 项任务。
`test` 为 NO-SOURCE；本次静态核查不计作新增单元测试。

随后执行现有客户端专项：

```powershell
.\gradlew.bat -I scripts/patchouli-smoke.gradle -PpatchouliSmokeDir=_work/patchouli-content-smoke build runClient
```

构建任务完成后，Angelica 2.2.43 在 Mesa llvmpipe 24.1.0 的 SplashProgress 启动线程中失败：
`FFP shader link failed`，`u_MVPMatrix` 的 invariant qualifiers 不一致。
`_work/patchouli-content-client.log` 最终为 `BUILD FAILED in 3m 28s`，
崩溃报告位于 `_work/patchouli-content-smoke/crash-reports/crash-2026-12-06_15.34.55-client.txt`。
此时未进入手册专项，不将此轮描述为客户端通过。

使用原版渲染路径复跑同一专项：

```powershell
.\gradlew.bat -I scripts/patchouli-smoke.gradle -PpatchouliSmokeDir=_work/patchouli-content-compat-smoke -PwithAngelica=false build runClient
```

`_work/patchouli-content-compat-client.log` 为 `BUILD SUCCESSFUL in 3m 19s`，35 项任务，
`PATCHOULI_SMOKE_PASS checks=277`；结果文件为 PASS，configuration cache 成功保存。
输出 14 张 PNG，已查看 `reader.png` 与显示本轮新祭坛正文的 `altar-preview.png`。
此轮覆盖既有阅读器、资源与语言重载、配方、模板、进度和投影专项；不是 52 章节逐页截图验收。
日志仍包含既有 `item_smoke` 缺正文夹具及内存注册书籍的缺资源记录，不表述为零警告验收。
此处结果仅适用于关闭 Angelica 的精简客户端，本轮未重跑完整 GTNH 或实际多人验收。

发布 JAR `touhou_little_maid-3de27a0-master+3de27a0cd8-dirty.jar` 的归档核查通过：
两份语言文件、两份恢复页面 JSON、两张恢复插图共六项与当前源码 SHA-256 一致。

## 311. P5：声音实例、语音触发与 Vorbis / Opus 对齐（2026-12-06）

对照锁定上游的 `client/sound/data/MaidSoundInstance`、`client/event/MaidSoundFreqEvent`、
`network/message/PlayMaidSoundMessage`、`client/sound/OggReader` 及实体 / 任务触发，
以 1.7.10 的 `MovingSound`、SimpleImpl 和 Paulscode 编码器实现对应行为。
基础声音不再通过原版定点广播，声音实例保留客户端女仆引用；选择的包 ID 已包含在事件名中。
继续使用原生随机声音池；仅已识别的女仆 Opus 样本使用专用 `.tlmopus` 资源别名。

实际执行（Amazon Corretto 25.0.4，保留 configuration cache）：

```powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat spotlessApply -I scripts/maid-opus-codec-smoke.gradle runMaidOpusCodecSmoke
.\gradlew.bat -I scripts/maid-sound-alignment-smoke.gradle -PwithAngelica=false -PsoundAlignmentFfmpeg=C:/Path/ffmpeg.exe spotlessApply build runClient
```

第一个完整构建为 `BUILD SUCCESSFUL in 1m 43s`。早期两次代理构建被资源加载器的
Spotless 格式检查阻止；统一格式后编译、Checkstyle、降级及发布 JAR 构建通过。
`downgradeTestClasses` 的既有项目类查找 ERROR 仍存在，未使完整构建失败；`test` 为 NO-SOURCE。

独立解码最终日志 `_work/sound-alignment/codec-smoke-final.log` 为
`MAID_OPUS_CODEC_PASS checks=949`、`BUILD SUCCESSFUL in 28s`。使用 FFmpeg 生成的
1 秒单声道 / 立体声 Ogg Opus，实际经过 Concentus 解码，确认 48 kHz / 16 bit、
非静音 PCM、声道数、pre-skip / 尾部 granule 修剪、分块与完整读取一致及结束 / 清理状态。
同时确认原有 OGG codec 未被替换、原生声音池权重 / 音量 / 音调 / stream 属性保留、
最终编码判定按声音池缓存、Vorbis 覆盖不使用旧 Opus 别名，以及旧模型包清单的精确迁移条件。
两项解码依赖重定位随包，原许可证和 NOTICE 保留；没有增加独立音频模组要求。

基础原生客户端日志 `_work/maid-sound-alignment-smoke/first-client.log` 为
`MAID_SOUND_ALIGNMENT_PASS checks=277`、`BUILD SUCCESSFUL in 2m 34s`。
真实客户端 / 集成服覆盖服务端女仆在 0% 频率时仍发送生产消息，经 SimpleImpl 到达客户端实例；
客户端 Forge 声音事件独立取消频率为零的声音，GUI 试听豁免概率但仍遵守睡眠静音。
声音跟随位置、实体移除停止、死亡过程保留、有效音量 / 音调 1、玩家受伤 120 tick 冷却静音、
喂动物专属声音池、消息往返和热区 / 高海拔气候语音均通过。
重建旧版随附模型包的原始无音频清单，再执行实际资源重载，确认两套内置包的全部 62 个事件
计数与原生池权重保持，缺失事件仍用静音占位而不计入可用样本数。

最终原生客户端日志 `_work/maid-sound-alignment-smoke/final-client.log` 为
`MAID_SOUND_ALIGNMENT_PASS checks=311`、`BUILD SUCCESSFUL in 2m 18s`，40 项任务，
16 项执行、24 项 up-to-date，配置缓存成功保存；隔离目录
`_work/maid-sound-alignment-smoke/run-1796534914661/result.txt` 为 PASS。
精简 Java 25 客户端加载 22 个模组，本轮未启用 Angelica。脚本独立用 FFmpeg 生成
短 Vorbis、短 Opus、大于 64 KiB 的长 Vorbis 及不同信号的替换 Opus，均留在隔离目录。
实际资源重载后核对原生混合池三份样本不累积、随机路径、权重与 stream 标记；
Opus 别名经原生 SoundManager 资源 URL 真正解码为 1 秒非静音 PCM。
高优先 FolderResourcePack 先用 Vorbis 覆盖原 Opus，再换为另一份 Opus，每次执行 F3+T；
确认编码判定缓存刷新、Vorbis 保留原路径，Opus 别名读取的是覆盖后的真实字节，最后移除夹具包恢复资源。
日志确认 OpenAL 初始化成功；这只证明本轮引擎初始化，不作为听感结论。

提交前发布 JAR `build/libs/touhou_little_maid-499dcb3-master+499dcb38bc-dirty.jar`
SHA-256 为 `D92AA1D8BD14C97DF92A3D92D932AE3894F81E69C14C69508B53942F576349D8`。
归档核对 6762 项，新声音实例 / 消息 / 编码器和两份许可证均存在；两解码库位于本模组 shadow 包，
不存在原始包路径，也不包含 `src/smoke` 的回归类。

网络收包检查使用临时 SoundHandler 委托探针，在原生播放入口捕获收到的声音实例后继续交给原引擎。
它不依赖输出设备，也不证明实际发声；解码检查读取真实 PCM，不将字节长度或事件派发冒充真人听测。
早晚语音继续使用每天取模窗口，未复刻上游未取模的首日窗口问题；降水仍按 1.7.10 群系标记适配。
本轮未重新执行完整 GTNH、Java 17 发布包或真实多人远程联机，也未完成人工听感验收。

## 312. P5：修复零时长静音占位的 OpenAL 加载失败（2026-12-06）

针对 `LibraryLWJGLOpenAL` 加载 `touhou_little_maid:sounds/maid/empty.ogg` 时的
`Sound buffer null in method 'loadSound'` 及后续 source 创建 / 播放错误，直接使用目标端
`com.paulscode:codecjorbis:20101023` 和 `soundsystem:20120107` 复现。
上游原文件的 SHA-256 为 `EB8868F0F97E0E6B9E3590FC0C544BDB15ADC198EBFB204ADA517E04229F283E`，
Vorbis 文件头有效，但所有 Ogg 页的 granule position 均为零；`initialize()` 成功，
`readAll()` 返回 `null`。新增专项在该原文件上按预期触发非空 PCM 断言失败。

将占位资源替换为独立生成的 22050 Hz、单声道、0.1 秒 Vorbis 静音；保留原路径及全部事件回退。
生成使用临时安装在 `_work/empty-sound/python` 的 SoundFile 0.14.0 / libsndfile，
输入为 2205 个全零 int16 样本，没有新增模组或构建依赖。新文件 3485 字节，SHA-256 为
`69FC00CB382DD9B7B523086C6564B1A0CA23C5335ABE32E4088334A0B71969CA`。
对应资源适配已记录于 `NOTICE.md`，沿用 CC BY-NC-SA 4.0。

实际执行（Temurin 25.0.5.1+2，保留 configuration cache）：

```powershell
.\gradlew.bat -I scripts/maid-opus-codec-smoke.gradle spotlessApply build runMaidSilentSoundSmoke
```

最终日志 `_work/empty-sound/build-final.log` 为 `BUILD SUCCESSFUL in 29s`，37 项任务，
6 项执行、31 项 up-to-date，配置缓存成功保存。`MaidSilentSoundSmoke` 输出
`MAID_SILENT_SOUND_PASS pcmBytes=4864 seconds=0.11029478458049886`：
目标端解码得到非空、全零、单声道 16-bit PCM，整段 / 分块读取一致且均到达 EOS。
旧解码器包含尾部补齐，因此 PCM 时长略长于文件 granule 声明的 0.1 秒。
首轮专项因测试复用了已 `cleanup()` 的旧解码器实例而失败；改为两个独立实例后通过，
不改动生产解码器、事件注册或用户资源包覆盖行为。

发布 JAR `build/libs/touhou_little_maid-3ff2b73-master+3ff2b737f0-dirty.jar` 的 SHA-256 为
`B6A9B32986DC2342E7231BEC2061C75EE57059909A66F25A0B12EE35EB0C81F9`。
直接从该 JAR 读取静音资源，与源码资源逐字节一致；随后仅将发布 JAR 作为资源来源再次运行
同一原生解码专项，得到相同 PASS。归档中不包含 `MaidSilentSoundSmoke`。
本轮为资源 / 真实解码器回归，没有启动客户端，也未重新进行完整 GTNH 或人工听测。

## 313. P3 / P6：修复深层骨骼手办触发 NEI 火焰占位（2026-12-06）

用户截图中的二维火焰可由 NEI 的渲染错误占位产生。直接核对本地 NEI 2.8.143 / 2.8.171：
`GuiContainerManager.safeItemRenderContext` 捕获物品渲染异常，或检测到矩阵栈 / Tessellator
状态不平衡时，将带 NBT 的物品记入 `renderingErrorItems` 并绘制 `Blocks.fire`；
`ItemZoom` 放大预览使用相同入口。关闭背包不会清除此缓存，资源重载或重启才会清除。

新增 `scripts/maid-garage-kit-render-smoke.gradle` 与独立 smoke source set。
修复前通过 `ItemGarageKit#getSubItems` 枚举全部真实创造变体，再调用 NEI 实际绘制入口，
在第 47 号（从零计数）`geckolib:zhiban_new_year` 稳定复现
`Modelview matrix stack too deep`，随后得到同类火焰占位。
日志为 `_work/garage-kit-creative-inventory-smoke/render-nei-all.log`，截图为
`_work/maid-garage-kit-render-smoke/nei-all-mesa26-20261206/screenshots/garage-kit-nei-variant-failed.png`。
该模型骨骼深度为 27，加上物品 / GUI 的调用层会超过原生矩阵栈容量。

`RenderMaid` 与 `StaticGeoModelRenderer` 的骨骼递归共用 `BoneMatrixStack`：
按 `GL_MAX_MODELVIEW_STACK_DEPTH` 与当前深度计算可用容量，为已有 layers 保留八层；
超出部分按递归深度保存 / 恢复 modelview 矩阵，不硬编码驱动的最大层数。
保留原变换次序、骨骼可见性与 `try/finally` 配对。

最终使用 Temurin 25.0.5.1+2、Mesa 26.2.6 llvmpipe / LLVM 23.1.4 串行执行：

```powershell
.\gradlew.bat --offline -I scripts/maid-garage-kit-render-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PgarageKitRenderDir=_work/maid-garage-kit-render-smoke/fixed-native-sequential-20261206 build runClient
.\gradlew.bat --offline -I scripts/maid-garage-kit-render-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PgarageKitRenderDir=_work/maid-garage-kit-render-smoke/fixed-angelica-sequential-20261206 runClient
```

第一轮不启用 Angelica，含完整 `build` / Checkstyle，日志
`_work/garage-kit-creative-inventory-smoke/render-nei-native-sequential.log` 为
`BUILD SUCCESSFUL in 2m 38s`，35 项任务，2 项执行、33 项 up-to-date，`checks=3953`。
第二轮启用默认 Angelica 2.2.43，日志
`_work/garage-kit-creative-inventory-smoke/render-nei-angelica-sequential.log` 为
`BUILD SUCCESSFUL in 2m 26s`，19 项任务，1 项执行、18 项 up-to-date，`checks=4029`。
两轮配置缓存均成功保存，运行目录 `result.txt` 均为 `PASS`。

每轮均通过 254 种创造变体连续两遍、共 508 次 NEI 绘制，未清空 NEI 错误缓存，
逐次检查缓存未新增失败、Tessellator 空闲、modelview / projection 栈平衡和 GL 错误。
另对普通 / 新年纸板狐、普通 / 成熟酒狐、灵梦做五条入口的 25 个画面对照，
比较实际 GPU 输出与源纹理颜色，而非只断言画面非空。
新年纸板狐再额外保留四层真实 native 矩阵，分别验证 NEI 放大与静态模型路径的两次像素输出。
两轮均得到 `nativeFrames=25 nestedFrames=2 nativeNesting=4 neiVariantFrames=508`。
已人工查看正常输出的 gallery、嵌套 NEI 与静态截图；不再出现失败火焰或空白。
运行目录 `screenshots/` 保存 `garage-kit-render-gallery.png`、
`garage-kit-nei-nested-new-year.png`、`garage-kit-static-nested-new-year.png` 与创造栏截图。

环境 / 夹具排错记录：默认 Mesa 24.1.0 会在 Angelica 启动时因 `u_MVPMatrix` 的
invariant qualifiers 不一致而失败，沿用既有 Mesa 26 本地预加载方式。
本地 `mesa26.gradle` 加载 `_work/full-pack-smoke/mesa-only-agent-java17.jar`，指向
`D:/Projects/GTNH-Lite/work/toolchains/mesa26-mingw/x64/opengl32.dll`，并设置
`GALLIUM_DRIVER=llvmpipe` 及相应 PATH；没有新增生产依赖，也未关闭 configuration cache。
生产修复后的首轮已通过 508 次 NEI 绘制，但 gallery 的正交投影原为 ±1000，
被 NEI 增加的 zLevel 乘以 12 倍放大后裁剪；夹具改为 ±10000 后最终两轮均通过。
此前两次最终尝试与同一 checkout 的其他构建重叠，出现 JAR 的 invalid LOC / END header、
类转换和 Checkstyle XML NUL 错误，均不计为通过；最终重跑时加载的 JAR 未再被重写。
native 通过日志末尾另有无异常类型和栈帧的 `Client Shutdown Thread` 残行，
不据此声称退出全过程无异常；渲染断言和结果文件已在正常保存 / 关闭前完成。

发布 JAR `build/libs/touhou_little_maid-3de27a0-master+3de27a0cd8-dirty.jar` 为 30334614 字节，
SHA-256 为 `897F6B1D6683A6EBF9F280B1D8C313E49CA9FA756137B771E1010455B4E65268`。
完整读取归档 6766 项，基础与 Java 21 覆盖目录均含 `BoneMatrixStack.class`，没有 smoke 类。
本轮覆盖精简开发客户端、当前模型包和两种渲染配置，不等同完整 GTNH 整包、任意外部模型、
所有实体动画 / 装备 layers 或性能验收；未重新执行服务器和 Java 17 发布包验收。

## 314. P4 / P5：手册正文、阅读器布局及原生交互对齐（2026-12-06）

内容固定对照 Touhou Little Maid `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，
阅读器固定对照 Patchouli `1a3eb97229a4763ec9d205ef0f102e1239de9c5a` 的
`Xplat/src/main/java/vazkii/patchouli/`；不把该基准称为最新上游。
范围、1.7.10 内容适配及既有排除项见 `PATCHOULI.md`，控件 / 页面对应见
`UI_ALIGNMENT_AUDIT.md`。新增代码不要求安装外部 Patchouli。

静态检查记录为 `_work/patchouli-ui-static-audit.txt`：当前保留范围共 52 个章节、129 页，
引用的 142 个语言键在 `en_US.lang` 和 `zh_CN.lang` 均存在且无重复键。
展示格的旗帜 / 武器 / 植物、Et Futurum 条件、P 点修补的随机单物品行为、
可选原版外观替换、经验与 Power 区别、实际命令 / 资源重载、妖精生成与保护、祭坛说明
均按目标端真实实现校对。恢复的 `last_slot.png` 与 `slime.png` 与固定上游逐字节相同，
SHA-256 分别为 `1753739c7818ea476474b405ee7152303329ac3b96d7ebb9e33bd1e2526581f9`
和 `903a15addbb095a785314d215c552d812f509373fb0ef01709000ed904bbfbbc`。
资源及阅读器适配许可保留在 `NOTICE.md` / `LICENSE-PATCHOULI`。

新增 `scripts/patchouli-ui-alignment-smoke.gradle` 和独立 source set 的
`PatchouliUiAlignmentSmoke`，通过真实 `GuiScreen` 键盘 / 鼠标入口、原生文本输入缓冲、
GPU framebuffer 和图集采样检查实际输出，不以源码坐标断言代替绘制验证。
45 章节 / 7 分类夹具覆盖首页四列图标、首屏 11 条 / 后续 26 条、翻页 / 返回、
输入搜索及 Enter、同章节不同双页书签、编辑器与模拟标题、长文本五种模式、
320×240 / 640×480 / 256×240 视口和独立缩放。
中英内置书另覆盖真实目录 / 检索、两幅恢复图片、妖精模型、祭坛旋转 / 世界投影及实体产物。
末尾验证最近阅读顺序、返回栈，以及全部已读不污染独立历史。

最终源码使用 Temurin JDK 25.0.5.1+2 串行构建和验收，保留 configuration cache：

```powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/patchouli-ui-alignment-smoke.gradle -I _work/patchouli-ui-audit/freeze-runtime.gradle -PwithAngelica=false -PpatchouliUiDir=_work/patchouli-ui-alignment-smoke/complete-native runClient
```

构建日志 `_work/patchouli-ui-build-complete.log`：`BUILD SUCCESSFUL in 2m 22s`，
34 项任务，12 项执行、22 项 up-to-date；包括 Checkstyle 和发布 JAR。
最终原生渲染日志 `_work/patchouli-ui-complete-native.log`：`checks=543`，
`BUILD SUCCESSFUL in 4m 9s`，19 项任务，9 项执行、10 项 up-to-date。
运行目录 `result.txt` 为 `PASS`，`patchouli-ui-screenshots/` 有 64 张实际截图；
另对中文首页、妖精和展示格增加真实 2× 缩放截图，并断言实际 framebuffer 比例为 2。

最终代码继续串行执行原有客户端及专用服务器回归：

```powershell
.\gradlew.bat -I scripts/patchouli-smoke.gradle -I _work/patchouli-ui-audit/freeze-runtime.gradle -PwithAngelica=false -PpatchouliSmokeDir=_work/patchouli-smoke/complete-native runClient
.\gradlew.bat -I scripts/patchouli-server-smoke.gradle -I _work/patchouli-ui-audit/freeze-runtime.gradle -PwithAngelica=false -PpatchouliServerSmokeDir=_work/patchouli-server-smoke/complete runServer
```

`_work/patchouli-ui-regression-complete.log` 为 `checks=284`、`BUILD SUCCESSFUL in 2m 27s`，
19 项任务，2 项执行、17 项 up-to-date；覆盖旧页面 / 模板 / 资源包、文本、查书、
物品元数据、解锁提示和投影回归，并增加历史 MRU、全部已读隔离和双页书签持久化检查。
`_work/patchouli-ui-server-complete.log` 为 `checks=53 side=SERVER connection=none`、
`BUILD SUCCESSFUL in 51s`，16 项任务，2 项执行、14 项 up-to-date。
两份独立运行目录的 `result.txt` 均为 `PASS`，配置缓存均成功保存。
服务器验证包括无客户端连接时的侧剥离、书籍 API、物品入口及包序列化，
不把客户端实体预览带入服务端加载。

人工检查首页 / 目录、编辑器 / 模拟标题、书签、恢复插图、妖精、祭坛配方 / 结构、
历史 / 全部已读及窄窗口 / 缩放截图。截图复核发现并修复两处生产问题：
1.7.10 实体名称需要 `.name` 后缀，补齐 `entity.touhou_little_maid.fairy.name` 中英文键；
保留上游工具及进度条位置，同时使首页说明在工具栏前、目录说明在进度标题前重新排版，
消除长说明覆盖控件。最终截图中 `Maid Fairy` / `女仆妖精` 标题、正文与控件间距均正常。
中文 1× 原生点阵有缺笔，已实看 2× 截图确认可读，不把英语缩放截图当作中文字体证据。
祭坛实体产物约十像素高符合上游模板的 `render_size: 16`，不是占位物品。
256×240 小于固定 272px 书宽，居中时封皮 / 外部标签少量裁切属于该布局边界；
正常大小视口和正文点击已验证，不据此宣称任意极小窗口都能完整显示书本。

夹具及环境排错记录：早期将 `build runClient` 放入同一任务图，以及之后另一聊天并行构建，
均曾在运行中重写开发 JAR，出现 `EOFException`、ZIP invalid LOC / END header 和随后类加载失败；
这些失败不计入验收。最终构建与运行串行；本地 `freeze-runtime.gradle` 只把本项目 build
classpath 文件快照到独立目录，完整读取 JAR，并检查拷贝前后大小 / 修改时间未变化，
运行时使用快照以隔离共享 checkout 的其它构建。它不进入生产 JAR，也不改变产品依赖。
另一次搜索失败来自 lwjgl3ify 3.0.42 的 `MixinGuiTextField` 实际消费
`TextFieldHandler.textBuffer`，裸反射 `keyTyped(char, 0)` 未注入字符；
夹具改由真实 `InputEvents.TextEvent` / `TextFieldHandler.onTextInput` 注入，
断言缓冲写入和消费后再检查搜索结果，没有在生产搜索中添加测试专用分支。

原生客户端使用 Mesa 24.1.0 llvmpipe / LWJGL 3.4.3。
默认 Angelica 2.2.43 最终验收沿用已有 Mesa 26 本地预加载方式：

```powershell
.\gradlew.bat -I scripts/patchouli-ui-alignment-smoke.gradle -I _work/patchouli-ui-audit/freeze-runtime.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PpatchouliUiDir=_work/patchouli-ui-alignment-smoke/complete-angelica runClient
```

该命令没有 `-PwithAngelica=false`。日志 `_work/patchouli-ui-complete-angelica.log`
确认加载 Angelica 2.2.43，OpenGL 4.6 Core / Mesa 26.2.6 / llvmpipe LLVM 23.1.4；
`checks=543`、`BUILD SUCCESSFUL in 2m 40s`，19 项任务，1 项执行、18 项 up-to-date，
配置缓存成功保存。独立运行目录 `result.txt` 为 `PASS`，同样生成 64 张实际截图。
已实看该配置的中英首页 / 索引、中文展示格 / 妖精、编辑器、祭坛配方和独立缩放，
相对原生配置未发现新增裁切、重叠或空模型。
本地预加载脚本加载 `_work/full-pack-smoke/mesa-only-agent-java17.jar`，指定
`D:/Projects/GTNH-Lite/work/toolchains/mesa26-mingw/x64/opengl32.dll`，设置
`GALLIUM_DRIVER=llvmpipe` 和对应 PATH；默认 Mesa 24.1.0 下既有的 Angelica splash
`u_MVPMatrix` invariant qualifiers 链接问题不通过修改生产 UI 绕过。

本次构建的发布 JAR 为 `build/libs/touhou_little_maid-53d3624-master+53d362436d-dirty.jar`，
30369414 字节，SHA-256 为
`77AD0C7035D85A8CA82B9A2C0B5C303E8E938DEA2B18CC5C31033012D191CA9E`。
完整读取 6768 个归档项目，包含两幅恢复插图、中英文妖精名称键、
`META-INF/licenses/LICENSE-PATCHOULI` 与 `NOTICE.md`，没有 smoke 测试类。

日志仍包含已有依赖、纹理和音频设备告警，不宣称整个客户端零告警；
验收针对当前精简开发实例，不等同完整 242 模组 GTNH 整包、任意第三方书籍或跨版本逐像素一致。

## 315. P2 / P6：女仆存储掉落物伤害与虚空保护（2026-12-06）

对齐锁定上游 `item/AbstractStoreMaidItem.java#onEntityItemUpdate`（AUD-01）。
本端 Forge hook 只有 `EntityItem` 参数；通过 FML 重映射反射设置 `Entity.invulnerable`
（MCP `invulnerable` / SRG `field_83001_bt`），而非调用目标平台没有的 setter。
1.7.10 世界下界固定为 0；掉入下界后清空移动并托至 Y=0，将悬浮状态保存到 ForgeData，
后续更新抵消原生掉落物固定重力。没有短路原生拾取延迟、寿命及 `ItemExpireEvent`，也没有实现现代发光轮廓。

```powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-stored-item-protection-smoke.gradle -PstoredItemProtectionSmokeNativeJdk=true runServer
```

Temurin 25.0.5.1+2：完整构建 `BUILD SUCCESSFUL in 1m 42s`，专项 `BUILD SUCCESSFUL in 43s`，
均保留配置缓存并成功保存。日志分别为 `_work/upstream-audit-20261206/stored-item-build.log`
和 `stored-item-smoke.log`。独立精简专用服目录
`_work/maid-stored-item-protection-smoke/run-1796552653766/result.txt` 为 `PASS`，
`MAID_STORED_ITEM_PROTECTION_PASS assertions=40`。

使用原生 `EntityItem` 分别验证照片、胶片和已存女仆魂符：更新后无敌、火 / 岩浆 / 爆炸伤害、
真实岩浆更新、从 Y=-70 托底后连续 10 tick 悬浮、动量清零、女仆 NBT 保留、原生 NBT 往返、
上移后保持无重力、拾取延迟与年龄继续递增、普通过期仍销毁；普通钻石掉落物仍会受伤害销毁。
没有把反射字段断言替代真实伤害和更新调用。本次未做完整 GTNH / Java 17 发布环境专项；
构建中已有 API JAR 降级类查找诊断仍存在，不影响本次构建结果。


## 316. P3 / P6：女仆死亡返还储存经验（2026-12-06）

对齐上游 EntityMaid#getExperienceReward / isAlwaysExperienceDropper（AUD-02）。
覆写本端 getExperiencePoints 返回储存经验；在原生死亡第 20 tick 发放前临时放行 recentlyHit 门，
finally 恢复原值，没有将女仆伪装为玩家，也不改变击杀归属、普通受击计时、原生经验球拆分或 doMobLoot。
发放仍遵守 1.7.10 的 20 tick 死亡时序，不声明现代生命周期逐方法一致。

验证命令：

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-death-experience-smoke.gradle -PdeathExperienceSmokeNativeJdk=true runServer
~~~

Temurin 25.0.5.1+2：完整构建 BUILD SUCCESSFUL in 1m 54s；最终专项 BUILD SUCCESSFUL in 44s，
均保留并保存配置缓存。日志在 _work/upstream-audit-20261206/death-xp-build.log 和 death-xp-smoke-final.log。
独立目录 _work/maid-death-experience-smoke/run-1796553122769/result.txt 为 PASS；
MAID_DEATH_EXPERIENCE_PASS assertions=45。

真实 EntityMaid / WorldServer 验证：环境与玩家致死返还 1234 点、零经验不产生随机动物经验、
doMobLoot=false 不发放、前 19 tick 不提前发放、第 20 tick 单次发放、重复死亡回调不重复、
临时标志不伪造持久玩家归属、两种可取消死亡保留经验、存活更新不发放、胶片不复制已返还经验。
另在死亡第 10 / 19 tick 分别通过原生 NBT 保存与恢复，剩余更新后仅返还一次 357 点。
没有将调用经验 getter 代替原生死亡更新和实际经验球总量。

初版 37 项专项通过，但合成玩家没有 Netty channel，FML 装备同步打印空 channel 异常；
最终夹具改用原生 NetworkManager + EmbeddedChannel 提供属性（无远端 dispatcher），
上述 45 项最终日志不再出现该异常。修改仅在测试夹具，不为生产同步增加测试分支。
本次为 JDK 25 精简专用服专项，不等同 Java 17 完整 GTNH 回归。


## 317. P2 / P4：切换器重绑保留设置及创造交互（2026-12-06）

对齐上游 item/ItemModelSwitcher.java 和 EntityMaid#mobInteract（AUD-03 / AUD-04）。
重绑读取已有 StorageData/ForgeData，仅替换 UUID；物品回调传递真实手持栈。
核对原生 EntityPlayer#interactWith:1261–1308 对已处理的实体交互恢复创造消耗数量、
ItemStack#damageItem:321–324 跳过创造玩家，因此无需牺牲 NBT 修改来保留创造物品。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-item-interaction-smoke.gradle -PitemInteractionSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 BUILD SUCCESSFUL in 2m 2s，原生专用服专项 BUILD SUCCESSFUL in 43s；
保留配置缓存，均成功保存。日志为 _work/upstream-audit-20261206/switcher-build.log 和 switcher-smoke.log，
专项独立目录 result.txt=PASS，日志含 MAID_ITEM_INTERACTION_PASS。

专项扩充原有 held-item-before-GUI 夹具，通过真实 owner.interactWith 路径检查生存 / 创造回调
仅运行一次、收到真实栈、数量 / 原生耐久规则、NBT 修改保持和 GUI 短路；
真实拆除配置过的切换器，手持掉落物重绑后用 ItemInWorldManager 原生放置，
两预设、当前索引、名称 / 朝向 / 新 UUID 和未知嵌套标签保留；创造新物品绑定也实际写回。
原有罗盘写入 / 清除 / 无数据和 GUI 返回行为继续通过。
没有真人 UI 截图、真实远端联网或完整 GTNH / Java 17 验收；本专项在服务端验证原生交互及状态。

## 318. P3：实体工作任务范围对齐（2026-12-06）

对齐上游 `TaskAttack#farAway`、`MaidMilkTask`、`MaidShearTask` 和 `MaidFeedAnimalTask`（AUD-05）。
近战在非家园且有主人时以主人为中心，否则使用女仆中心，半径取当前任务搜索半径；
保留女仆跟随主人安全门及骑乘近距判断。挤奶、剪毛、喂动物去除额外固定 24 格限制，
不为上游没有的非家园续行添加搜索范围门；选点仍由 Brain、家园及可达性约束。
喂动物种群控制独立的 8 格上限保留。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-entity-task-range-smoke.gradle -PentityTaskRangeSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 2m 12s`，原生专用服专项 `BUILD SUCCESSFUL in 1m 13s`；
配置缓存均成功保存。日志为 `_work/upstream-audit-20261206/task-range-build.log` 和 `task-range-smoke.log`。
独立目录 `_work/maid-entity-task-range-smoke/run-1796553707022/result.txt=PASS`；
`MAID_ENTITY_TASK_RANGE_PASS cases=37 actualBrain=true nativePaths=true productionGoals=true naturalTravel=false`。

四项实际注册 goal 分别测试家园 32 格内 30 格、64 格内 63 格、缩小范围拒绝、家园精确边界拒绝、
非家园 32 格内 30 格、离开家园终止；三项动物任务在非家园追踪时保留上游续行语义。
另测近战主人中心选点与续行、无主人、家园女仆到目标距离、骑乘近距及种群控制 8 格。
夹具真实装载区块、Brain 感知和原生路线，显式驱动 goal 生命周期；没有以此声称自然完整行走或完整 GTNH 回归。

## 319. P3 / P6：扩展武器攻速修饰符（2026-12-06）

对齐上游 `entity/ai/brain/task/MaidMeleeAttack.java` 读取原生攻速的语义（AUD-06）。
1.7.10 未提供现代攻速属性，保留本端扩展物品适配；修正为先叠加 op0，
op1 乘叠加后的基础值，最后应用 op2。实际原生依据为 `ModifiableAttributeInstance#computeValue`。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-attack-speed-smoke.gradle -PattackSpeedSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 1m 56s`，原生专用服专项 `BUILD SUCCESSFUL in 46s`，
配置缓存成功保存。日志在 `_work/upstream-audit-20261206/attack-speed-build.log` 和 `attack-speed-smoke.log`。
独立目录 `_work/maid-attack-speed-smoke/run-1796554112891/result.txt=PASS`；
`MAID_ATTACK_SPEED_PASS cases=12 nativeAttributeOracle=true registeredExtensionItem=true productionCooldown=true`。

真实注册扩展物品通过 `ItemStack#getAttributeModifiers` 到生产冷却入口；独立的原生
`ServersideAttributeMap` 计算预期。覆盖纯 op0、正负 op0 与 op1、三操作混合、各类多修饰符、
遍历顺序、零 / 负攻速兜底、最短 1 tick，另保留铁剑 12 tick 与空手 5 tick。
例如基础 4、op0=-2、op1=0.5 现为攻速 3 / 冷却 6 tick。
这是精简原生服中的生产数值链验证，不代表真人战斗手感或完整 GTNH / Java 17 验收。

## 320. P2：庭灯上下半碰撞与跨格灯杆选择（2026-12-06）

对齐上游 `block/BlockMaidBeacon.java#getShape`（AUD-09）。碰撞入口每次读取 metadata，
不依赖原生 Block 的共享可变 bounds；下杆 x/z 为 6.5/16–9.5/16、高 26/16，
上罩 x/z 为 3/16–13/16、局部 y 为 1/16–1，选择 bounds 使用同一形状。
原生 `World` 碰撞扫描额外检查 mask 下方一格，可覆盖突出灯杆；其射线 DDA 只访问经过的格，
因此上半 `collisionRayTrace` 补查正下同庭灯的合法下半，选较近命中并恢复当前 bounds。
盒内起点保留原生出口面，不宣称现代 VoxelShape 的 inside-hit 逐方法等价。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-beacon-collision-smoke.gradle -PbeaconCollisionSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 2m 4s`，原生服专项 `BUILD SUCCESSFUL in 1m 21s`；
配置缓存均成功保存。日志在 `_work/upstream-audit-20261206/beacon-build.log` 和 `beacon-smoke.log`。
独立目录 `_work/maid-beacon-collision-smoke/run-1796554333778/result.txt=PASS`，
`MAID_BEACON_COLLISION_PASS checks=96`。

实际 `World` 碰撞 mask、`Entity#moveEntity` 与 `World#rayTraceBlocks` 覆盖初次查询、
上下半交错、污染为整块 bounds 后查询、上下精确形状、跨格灯杆、罩底间隙、罩外边角及 metadata 8/12。
射线覆盖底缝轴线上选中杆、杆外穿过、选中灯罩、杆内 / 罩内 / 重叠区域起点、上下入射和出口，
孤立上半不虚构下杆。不是仅直接读取形状数值，也没有把小型探针的通过性外推为任意玩家可穿过 1/16 缝隙。

## 321. P5：通用 MoLang 查询与睡眠闭眼（2026-12-06）

对齐上游 `client/animation/gecko/molang/YSMBinding.java`、其 `functions/` 和
`geckolib3/core/molang/builtin/QueryBinding.java` 中可映射的通用输入（AUD-07 / AUD-08）。
补齐天气、维度、FPS、乘坐 / 睡眠 / 空气 / 护甲 / 受伤 / 梯子 / 箭数及原生属性，
药效、附魔、相对方块名、模组版本、装备数和耐久、月相、死亡 / 朝向 / 视角等查询。
共用装备解析覆盖女仆、原生玩家 / 生物及可选 Backhand 副手，数量不大于 0 的栈视为空。
睡眠期间持续闭眼，清醒时按动画 tick 与 UUID 相位眨眼，沿用上游 85–90 / 90 tick 区间。
没有改变全局表达式失败策略，而是注册缺项，防止正常复合表达式丢掉常数项。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-molang-common-query-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PmolangCommonQueryDir=_work/upstream-audit-20261206/molang-common-final runClient
.\gradlew.bat -I scripts/maid-molang-use-query-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PmolangUseQueryDir=_work/upstream-audit-20261206/molang-use-final runClient
~~~

Temurin JDK 25：最终生产片完整构建 `BUILD SUCCESSFUL in 1m 34s`，34 项任务，11 执行 / 23 up-to-date；
日志 `_work/upstream-audit-20261206/molang-final-build.log`。通用专项 `BUILD SUCCESSFUL in 1m 38s`，
19 项任务，2 执行 / 17 up-to-date，`MAID_MOLANG_COMMON_QUERY_PASS serverChecks=82 clientChecks=149 expressions=72`，
共 231 项断言。原有使用状态专项 `BUILD SUCCESSFUL in 1m 39s`，同为 19 项任务，2 执行 / 17 up-to-date，
`MAID_MOLANG_USE_QUERY_PASS serverChecks=51 clientChecks=144`，共 195 项断言。
配置缓存均成功保存，未例行关闭。两专项日志为 `molang-common-final-smoke.log` 和 `molang-use-final-smoke.log`，
上述独立目录 `result.txt` 均为 `PASS`。

没有 `-PwithAngelica=false`，日志确认默认 Angelica 2.2.43、OpenGL 4.6 Core / Mesa 26.2.6、
llvmpipe LLVM 23.1.4。使用第 314 节同一本地驱动预加载方式，没有修改生产渲染依赖。
通用专项通过真实 parser 的严格入口与模型加载回退入口解析表达式，并在状态变化及女仆 / 玩家 / 牛之间
复用缓存表达式；覆盖空上下文、空世界、零数量装备、非法 / 未知参数、原生药效 / 附魔 / 耐久、
天气 / 月相 / 梯子 / 水下 / 遮挡及相对方块变化。FPS 对照原生字段并临时改为 73 验证缓存表达式动态取值，
随后恢复。女仆与玩家睡眠 / 清醒均检查真实随附眼球公式 `ysm.is_close_eyes ? 0 : 1`，
清醒眨眼边界与健康实体已移除的死亡查询反例也通过。
原有使用时长专项继续验证主手进食、副手弓、睡眠、秒单位、加速剩余时长同步及原生玩家状态。

首轮通用专项失败于客户端负坐标区块尚未加载，`setBlock` 返回 false 后查到空气，见 `molang-common-smoke.log`。
夹具改为原生 `WorldClient#doPreChunk` 装载两处测试区块，断言放块成功，梯子四向加合法支撑并核对 metadata；
没有为生产查询增加测试分支。新增 false 占位值使用变量绑定，避免 vendored parser 不接受 raw Boolean 常量。

P5 平台映射及验收边界：

- 1.7.10 无现代药效 / 附魔名称注册表，显式映射原版及本模组可配置附魔；未知合法名称为 0，非法名称为 null，
  二者在算术中均保留其它项。上游 `minecraft:multishot` / `quick_charge` 与本端命名空间均查到同一御币附魔。
  `minecraft:mending` 复用已有 Et Futurum 反射桥；本开发实例日志明确 `available=false etfuturumLoaded=false`，
  只验收缺失时 0 / 常数保留分支，不声称本次运行覆盖安装 Et Futurum 的正分支。Backhand 在此实例也未安装。
- 维度读取当前客户端世界：三种原版维度保留 canonical ID，其它维度返回数字 ID 字符串。
  原生高度图近似现代 MOTION_BLOCKING；梯子 hook 保留 Forge 扩展，但方向只映射当前原版 metadata，
  未知方向及离开梯子均为 0，没有现代 `lastClimbablePos` 历史。
- `actor_count` 取客户端已加载实体，`walk_distance` 取原生步行修改距离，摄像距离取观察实体位置，
  不包含现代第三人称相机偏移。FPS 原生无 getter，通过缓存的 `debugFPS` / `field_71470_ab` 字段读取。
- 没有加入现代 tags / 冻结 / 激流 / 现代专用属性或外部 YSM 运行时；占位值保持上游约定。
  本专项验证动画输入和实际资源公式，不替代任意第三方模型逐像素截图或完整 GTNH / Java 17 验收。

日志仍有已有的纹理 / 依赖 / 音频设备告警，退出尾部出现未带栈的 `Client Shutdown Thread` 异常片段；
两次均在 PASS 写入后正常返回退出码 0、Gradle 成功，不据此宣称客户端日志零异常。

## 322. 本轮九项上游差异收尾与发布归档（2026-12-06）

AUD-01–09 全部完成，生产修复依次提交为 `e811485`、`5eb20b5`、`f7f5dc2`、
`8abe041`、`9eee5b4`、`bb6b17f`、`4c935ff`。每片均完成标准完整构建及必要原生专项，
最终八个专项的 PASS 日志见第 315–321 节；没有将 `test NO-SOURCE` 当作行为验证。
本地只读上游仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6` 且工作区无改动。

在干净生产提交 `4c935ff` 上执行 `gradlew.bat build`：
`BUILD SUCCESSFUL in 3m 27s`，30 项任务（16 执行 / 14 up-to-date），配置缓存成功保存；
Spotless / Checkstyle 通过。日志 `_work/upstream-audit-20261206/alignment-final-build.log`。
API JAR 降级仍有已记录的项目实现类查找 ERROR，未导致构建失败；不据此证明第三方消费 API JAR 可用。

发布产物：`build/libs/touhou_little_maid-4c935ff.jar`，30,417,627 字节，SHA-256：
`593543C1E9EC86F38F295E459A2646716EA8FF19B9B109F37D9C343662C3E1A5`。
本地只读 `Verify-FinalJar.ps1` 检查报告 `_work/upstream-audit-20261206/final-jar-check.json=PASS`：
6,786 个归档项目完整可读、无重复及 smoke / `_work` / `ref` 内容，16 个目标生产类、注册资源、
混入配置及许可证齐全。4,340 个 class 中基础目录 major 不超过 52、无预览字节码，
多版本目录与 `Multi-Release: true` 一致。
Java 17 / 21 / 25 各选择 3,234 个逻辑 class，最高 major 分别为 55 / 65 / 69，均不超对应运行时。
这只是归档与字节码选择检查，不替代类链接、Java 17 游戏运行或完整 GTNH 验收。

本轮关闭的是审计报告九项新增行为缺陷；既定范围排除、全整包 / Java 17 当前产物、
性能、系统 IME 与真实音频设备等历史验收边界继续保留在 canonical backlog。

## 323. P4：切换任务时保持当前页面（2026-12-07）

对齐上游 `network/message/MaidTaskMessage.java`（AUD-10），仅重建已打开的任务配置页。
历史第 20 节的“切换后自动打开配置页”是旧行为记录，由本节限定为上游的条件式重建。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-task-page-smoke.gradle -PtaskPageSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 3m 54s`，34 项任务（16 执行 / 18 up-to-date）；
精简原生服专项 `BUILD SUCCESSFUL in 55s`，16 项任务（2 执行 / 14 up-to-date），均保存配置缓存。
日志为 `_work/upstream-audit-round2-20261206/task-page-build.log` 和 `task-page-smoke.log`。
`_work/maid-task-page-smoke/run-1796573363811/result.txt=PASS`，`MAID_TASK_PAGE_PASS checks=12`。

专项通过真实世界、女仆 / 主人及原生容器，编码再解码消息后反射调用生产服务端 apply 入口。
验证主页面 / 女仆配置页保持、关闭后不重开、同任务重建、攻击 / 默认任务页替换、
无效任务及距离拒绝；窗口打开由探针转给生产 MaidGuiHandler 创建对应容器。
没有验证实际远程网络运输、客户端页面截图或完整 GTNH / Java 17 运行。
API JAR 降级阶段仍有历史项目实现类查找 ERROR，构建退出码 0，不声称第三方 API JAR 消费已验收。

## 324. P3：熔炉背包经验归属与时序（2026-12-07）

对齐 `entity/backpack/data/FurnaceBackpackData.java`（AUD-11）。每次成功烧成直接给女仆
floor(recipeXP) 加分数概率进位，不乘产物数量。专用 `MaidFurnaceResultSlot` 保留原生
物品 onCrafting、Forge smelt event 和铁锭 / 烤鱼成就回调，不在取出时再向玩家支付经验球。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-furnace-experience-smoke.gradle -PfurnaceExperienceSmokeNativeJdk=true runServer
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 2m 24s`，34 项任务（16 执行 / 18 up-to-date）；
原生服专项 `BUILD SUCCESSFUL in 42s`，16 项任务（2 执行 / 14 up-to-date），均保存配置缓存。
日志 `_work/upstream-audit-round2-20261206/furnace-build.log`、`furnace-smoke.log`。
`_work/maid-furnace-experience-smoke/run-1796573720277/result.txt=PASS`；
`MAID_FURNACE_EXPERIENCE_PASS assertions=289`，其中分数配方采样 256 次。
0.5 / 2.5 XP 各 128 次，上进位分别 62 / 59 次，二者均出现 floor 和 ceiling。

专项通过生产女仆 onLivingUpdate、真实注册配方及原生容器普通 / Shift 取货，检查 0 / 2 / 0.5 / 2.5 XP、
一次配方产 3 件仍只结算 2 XP、满槽 / 不匹配 / 无燃料 / 未完成 / 无配方不结算、
取货无玩家经验球 / 无重复女仆经验且回调保留、未完成与已完成 NBT 恢复。
1.7.10 `FurnaceRecipes#func_151398_b` 按产物及 Item hook 查经验，不能表达现代同产物不同输入配方的 XP。
不将此精简 JDK 25 专项外推为完整 GTNH / Java 17 或第三方 API 消费验收；构建已有降级诊断边界同第 323 节。

## 325. P3：妖精基础护甲与幼年物理尺寸（2026-12-07）

对齐上游 `entity/monster/EntityFairy.java`（AUD-12 / AUD-13）。自然护甲加 1，
幼年使用 0.45×1.125 碰撞体和 0.85625 眼高；成年保留 0.6×1.5 和 1.275。
原生 DataWatcher 回调同时处理设置、NBT 和客户端 metadata，避免乘法累积。
先写目标 width 再调用 setSize，保留原生尺寸类别而抑制其增宽 moveEntity 分支，最后重建居中 AABB。
装备护甲不额外封顶，旧版减伤公式仍按目标原生实现；渲染缩放保持独立。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeSmokeNativeJdk=true runServer
.\gradlew.bat -I scripts/maid-fairy-sync-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PfairySyncDir=_work/upstream-audit-round2-20261206/entity/client-final runClient
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 2m 4s`，34 项任务（16 执行 / 18 up-to-date）；
服务端最终专项 `BUILD SUCCESSFUL in 1m 19s`，16 项任务（2 / 14）；
客户端专项 `BUILD SUCCESSFUL in 2m 14s`，19 项任务（2 / 17）。三次均保存配置缓存。
日志在 `_work/upstream-audit-round2-20261206/fairy-build.log`、`fairy-server-final.log`、`fairy-client-smoke.log`。
`_work/maid-melee-smoke/seed-0-1796574144881/result.txt=PASS`，
`entity/client-final/result.txt=PASS`（后者目录相对上述审计根）。

服务端覆盖原生障碍碰撞、上半身射线、尺寸 / AABB / 眼高、重复设置、NBT、watcher、四次变幼年 / 成年
不调用 moveEntity 且位置 / 速度 / 碰撞 / 其它运动状态保留；自然 + 装备护甲、普通伤害与穿甲伤害、
完整钻石 21 点及原生扩展装备求和 33 点保留。复用原近战属性 / 附魔和 650 tick AI 回归，
`MAID_FAIRY_GEOMETRY_ARMOR_PASS`、`MAID_MELEE_AI_650_PASS hits=45`，幼年十步横向飞行距离比 1.2。
飞行夹具目标高度随实际 fairy.height/2 设置，保持原横向速度 oracle。
客户端通过真实 spawn / metadata 包检查成年初生、变幼年、恢复成年和幼年初生，
`MAID_FAIRY_SYNC_PASS checks=34`，核对尺寸、居中 AABB、眼高及基础护甲。

首轮服务端在“普通伤害”断言失败（52s），见 `fairy-server-smoke.log`：夹具使用的
`DamageSource.generic` 在 1.7.10 带 bypassArmor，实测生命 16 而非 16.16。
核对真实 DamageSource 源码后只将夹具改为不穿甲的伤害源，并显式断言 !isUnblockable；生产无需修改。

客户端默认 Angelica 2.2.43、Mesa 26.2.6 / OpenGL 4.6 Core、llvmpipe，本地驱动预加载同第 321 节。
存在既有依赖 / Mixin / 纹理 / 音频告警；不以 PASS 声称零告警、现代绝对伤害 / 航迹相同、
任意模组护甲或完整 GTNH / Java 17 实际运行验收。

## 326. P5：身体隐身与通用 parallel3（2026-12-07）

对齐上游 `GeoReplacedEntityRenderer` 的身体可见性和 `GeckoMaidEntity` 的通用并行控制器（AUD-14 / AUD-15）。
身体按目标原生正常 / 完全隐藏 / 本地可见半透明 0.15 三分支渲染，骨骼和独立装备层仍遍历。
MaidMeshVertices 的 alpha 重载写入实际顶点色，旧入口固定 1；半透明 mesh 局部保存 / 恢复 blend、
depth-write、alpha-test 和当前色。所有 parallel0..7 使用同一通用谓词，移除全模型头盔停止特判。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-visibility-parallel-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PvisibilityParallelDir=_work/upstream-audit-round2-20261206/client/final runClient
~~~

Temurin JDK 25：完整构建 `BUILD SUCCESSFUL in 1m 55s`，34 项任务（16 执行 / 18 up-to-date）；
原生客户端专项 `BUILD SUCCESSFUL in 2m 33s`，19 项任务（3 执行 / 16 up-to-date）。均保存配置缓存。
日志 `_work/upstream-audit-round2-20261206/client-build.log` 与 `client-smoke.log`；
`client/final/result.txt=PASS`，`MAID_VISIBILITY_PARALLEL_PASS checks=180`。

专项真实加载随附 `geckolib:hailuo_new_year`，对比戴 / 不戴头盔的 parallel3 当前 clip、
运行态及 33 tick 的 EarRight / EarLeft 旋转，确认实际运动；酒狐无装备 Mask=0、装备后
head:default 使 Mask=1 且 parallel3 继续运行。生产资源管理器装载单面红色模型，
原生 FBO 验证正常实体红色网格、完全隐藏零着色像素、本地可见 0.15 顶点 alpha 的中心红色 35–41，
独立持物和头饰保留、blend / depth-write / alpha-test 恢复，解除隐身后图像与正常分支一致。
五张截图位于 `client/final/screenshots/`，已查看；这些是定位像素夹具，非完整模型外观验收。

默认 Angelica 2.2.43、OpenGL 4.6 Core / Mesa 26.2.6、llvmpipe，本地驱动预加载同第 321 节。
日志仍有依赖 / 纹理告警；PASS 前的资源重载阶段出现 Thread-16 OpenAL context
IllegalStateException 及 ALSOFT 设备错误（0x80070005 / 0x88890004）。
退出清理出现 SoundSystem “Illegal call / Problem during Library.cleanup” 后
继续 cleanup，最终进程退出码 0 且 Gradle 成功；不声称无告警日志或真人音频设备验收。
本地可见半透明使用目标原生扩展 hook，不宣称上游 Gecko 也采取同一 alpha 分支；现代轮廓未引入。
不据本专项声明任意模型逐像素等价、硬件 FPS、完整 GTNH 或 Java 17 运行通过。

## 327. 第二轮六项上游差异收尾与产物归档

AUD-10–15 全部逐片修复并验证，生产提交依次为 `cfb432c`、`93fec55`、`c8c370d`、`8c76f14`。
第 323–326 节的五个原生专项结果文件均复核为 PASS。
本地只读上游仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6` 且工作区无改动。

在干净生产提交 `8c76f14` 上使用 Temurin JDK `25.0.5.1+2` 执行标准 `gradlew.bat build`：
`BUILD SUCCESSFUL in 1m 57s`，30 项任务（16 执行 / 14 up-to-date），配置缓存成功保存，
Spotless / Checkstyle 通过；日志 `_work/upstream-audit-round2-20261206/final-build.log`。
`test` 仍为 `NO-SOURCE`；API JAR 降级仍输出已记录的项目实现类查找 ERROR，未导致构建失败，
不据此证明第三方消费 API JAR 可用。

产物：`build/libs/touhou_little_maid-8c76f14.jar`，30,420,306 字节，SHA-256：
`78663E9E347C19D311A7B21FD97E9CFDAA4309182EFCC9F8CA4652EA0CB6DED9`。
本地只读检查报告 `_work/upstream-audit-round2-20261206/final-jar-check.json=PASS`：
6,787 个归档项目完整可读，无重复及 smoke / `_work` / `ref` 内容，23 个目标生产类、
注册资源、混入配置及许可证齐全。4,341 个 class 中基础目录 major 不超过 52、无预览字节码，
多版本目录与 `Multi-Release: true` 一致。
Java 17 / 21 / 25 各选择 3,235 个逻辑 class，最高 major 分别为 55 / 65 / 69，均不超对应运行时。
检查只覆盖归档及字节码版本选择，不代替类链接、Java 17 游戏运行或完整 GTNH 验收。

本轮关闭六项新增行为缺陷；既定范围排除及当前产物的完整 GTNH / Java 17、性能、
系统 IME、真实音频设备等验收缺口继续保留在 `PORTING_TODO.md`，不声明两端全系统完全等价。

## 328. P4：三类棋盘的终局文字与国际象棋结算反馈（2026-12-07）

对齐上游三个 `client/renderer/tileentity/TileEntity{Gomoku,CChess,WChess}Renderer#renderTipsText`。
16 格内显示朝向相机的胜负 / 和局、回合数和重置说明；棋盘复位后不显示终局文字。
通过已有 S35 棋局状态还原提示，不另加结果包。国际象棋补齐聊天结算与逼和后的实际重置入口，
重复终局回包不重复提示；限着使用其自身五十回合翻译，并补独立逼和文案。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-board-result-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PboardResultDir=_work/board-result-smoke/final3 spotlessApply runClient
~~~

Temurin JDK `25.0.5.1+2`：完整构建 `BUILD SUCCESSFUL in 6m 18s`，34 项任务（16 执行 / 18 up-to-date）；
精简原生客户端专项 `BUILD SUCCESSFUL in 1m 39s`，27 项任务（4 执行 / 23 up-to-date），两次均保存配置缓存。
日志 `_work/board-result-build.log`、`_work/board-result-smoke/client3.log`。
`_work/board-result-smoke/final3/result.txt=PASS`，
`MAID_BOARD_RESULT_PASS checks=447 cases=15 languages=2 screenshots=24 nativeTesr=true realS35=true chessChat=6`。

专项在集成服创建真实棋盘，15 种终局 / 重置输入经真实 S35 到达客户端，包含同步回合计数。
客户端使用生产 TESR 和真实 FBO 比较有 / 无终局文字的像素，验证中英翻译、重置隐藏及 GL 状态恢复。
24 张图片位于 `final3/screenshots/`；已查看中英文五子棋获胜、中文五子棋失败、中国象棋获胜及国际象棋逼和图片。
这些展示场景由夹具直接设置终局状态，不代表三种棋类完整自然对局验收。

另以真实入座女仆、引擎 FEN / 合法走子执行生产 `BlockWChess.applyAiMove`，覆盖玩家胜 / 负、
双方各一次无合法走法的逼和、100 半步限着和实际循环产生的重复局面；验证终局聊天各发送一次、
重放不再发送，女仆回合逼和后可点击实际重置区域恢复。
标记 `MAID_BOARD_RESULT_CHESS_CHAT_PASS cases=6 win=1 lose=1 stalemate=2 moveLimit=1 repeat=1`。
这部分使用模拟玩家捕获聊天消息，不声明 AI 请求 / 回包的完整远程网络运输验收。

首轮夹具在失败后重复初始化，覆盖最初异常为同位置放块返回 false；第二轮锁定首因后确认
模拟主人未加入 `world.playerEntities`，1.7.10 女仆无法从世界解析主人而正常拒绝对局。
修正夹具等待玩家初始化、保留首异常并在同 tick 验证段注册 / 清理模拟主人后通过；
`client.log`、`client2.log` 失败日志保留，不作为通过证据，生产无需为夹具问题修改。

客户端使用默认 Angelica 2.2.43、Mesa 26.2.6 / llvmpipe，驱动预加载同第 321 节。
音频设备不可用时回退静音；依赖 / 纹理告警及完整构建 API JAR 的既有降级诊断仍存在。
不据此声明真人音频、完整 GTNH、Java 17 或三棋类所有自然对局通过。

## 329. P5：女仆受击 / 死亡红色覆盖（2026-12-07）

对齐上游 `geckolib3/geo/GeoReplacedEntityRenderer#getPackedOverlay` 和
`client/renderer/entity/geckolayer/GeckoLayerMaidBackpack`：身体及功能背包在
`hurtTime > 0 || deathTime > 0` 时变红，独立手持物、头饰和背部展示物保持自身渲染。
从本地 1.20.1 客户端核对 `OverlayTexture` 的红色 texel 为 ABGR `0xB20000FF`，
实体 cutout shader 在 lightmap 前执行原色 × 178/255 + 红色 × 77/255，保留原 alpha。
1.7.10 使用临时 GL 纹理组合器适配，绘制后恢复纹理环境和活动纹理单元。

~~~powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-hurt-overlay-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PhurtOverlayDir=_work/maid-hurt-overlay-smoke/current spotlessApply runClient
~~~

Temurin JDK `25.0.5.1+2`：完整构建 `BUILD SUCCESSFUL in 2m`，34 项任务（16 执行 / 18 up-to-date）；
原生客户端专项 `BUILD SUCCESSFUL in 2m 12s`，27 项任务（5 执行 / 22 up-to-date），均保存配置缓存。
日志 `_work/maid-hurt-overlay-smoke/build.log`、`_work/maid-hurt-overlay-smoke/client.log`。
`_work/maid-hurt-overlay-smoke/current/result.txt=PASS`，标记：
`MAID_HURT_OVERLAY_PASS checks=142 hurt/death/recovery=true transparentHoles=true localInvisibleAlpha=true hiddenEquipment=true backpack=true glState=true`。

专项通过生产资源加载器和 `RenderMaid#renderAppearance` 在真实 FBO 绘制带透明孔的青色模型，
验证受击变色、死亡同色、清零后像素完全恢复、透明孔与轮廓不变；本地可见隐身保留 0.15 alpha，
完全隐身身体不出现，隐藏身体的独立铁剑保持原色。隔离的 `BackpackLocator` 使用真实小背包验证
受伤 / 死亡变红及纹理轮廓不变。逐次检查活动纹理单元、纹理环境模式 / 常量、矩阵栈、
blend / depth-write 恢复和无 GL 错误。

六张图片位于 `current/screenshots/`；已查看正常、受伤、本地可见隐身受伤和背包受伤四张。
这些是定位像素夹具，直接设置原生受伤 / 死亡计时，不代表自然战斗网络运输或任意模型逐像素验收。
默认 Angelica 2.2.43、OpenGL 4.6 Core / Mesa 26.2.6 / llvmpipe，驱动预加载同第 321 节。
日志仍有既有依赖 / 纹理告警；完整构建 API JAR 的既有降级诊断未导致构建失败。
不据此声明完整 GTNH、Java 17、外部光影包或硬件性能验收通过。

## 330. 第三轮上游状态审计构建（2026-12-07）

以干净生产提交 `4f4685c` 对照只读锁定上游 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。
本轮核对注册清单和部分真实生产调用链，确认 AUD-16–22 七项差异，记录于
`UPSTREAM_DIFF_AUDIT.md` 与 `PORTING_TODO.md`；没有修改生产代码，也没有新增游戏内行为复现。

~~~powershell
.\gradlew.bat build
~~~

Temurin JDK `25.0.5.1+2`：`BUILD SUCCESSFUL in 2m 14s`，30 项任务（16 执行、14 up-to-date），
配置缓存成功保存，Spotless / Checkstyle 通过。日志 `_work/upstream-status-20261207/build.log`。
`test` 为 `NO-SOURCE`；API JAR 降级仍输出既有项目实现类查找 ERROR，未导致构建失败，
不能据此确认 API JAR 的第三方消费可用。

静态清点确认上游 73 个物品 ID 和 16 个方块 ID 均有本端注册对应项；不将注册覆盖率当作行为完成率。
资源 / 源码清点为 `_work/upstream-status-20261207/inventory.json`，JSON 同路径规范化差异仍为 61 个。
严格 `JSON.parse` 不接受两份带注释资源（棋谱与颜文字），这项工具输出不作为游戏 Gson 加载失败证据。
本轮结论不扩展为全系统逐方法等价、当前新增功能完整 GTNH / Java 17 回归、系统 IME 或真人听测通过。

## 331. P5：墓碑标题与名称高度（2026-12-07）

AUD-22 对齐上游 `client/renderer/entity/EntityTombstoneRenderer.java`：显示金色带下划线的
本地化“女仆之墓”标题及原色女仆名，两行相对实体脚底分别为 1.6 / 1.85 格。
经实际目标 `Render.java:340–385` 核对，原生 `func_147906_a` 会增加 `height + 0.5`，
调用前抵消该偏移，避免沿用原来过高的单行标签位置。空名称和距离门保持原生入口规则。

~~~powershell
.\gradlew.bat spotlessApply build
~~~

Temurin JDK `25.0.5.1+2`：`BUILD SUCCESSFUL in 2m 3s`，34 项任务（16 执行 / 18 up-to-date），
配置缓存成功保存。日志 `_work/upstream-round3-fixes/tombstone-build.log`。
本片为小范围文本 / 坐标修复，使用双端及原生源码核对和完整构建，没有新增镜像单元测试。
客户端中英实际渲染和截图复核已随第三轮妖精渲染专项补充，见第 335 节。

## 332. P3：女仆禁求爱及主人套绳（2026-12-07）

AUD-20 / 21 对齐上游 `entity/passive/EntityMaid.java` 的 `isFood`、`getBreedOffspring` 和
`canBeLeashed`。1.7.10 使用 `isBreedingItem=false`、`createChild=null`，以及仅驯服时放行
`allowLeashing`；原生 final `interactFirst` 继续检查具体主人 UUID，并先处理现有绳的解除。

~~~powershell
.\gradlew.bat -I scripts/maid-animal-interaction-smoke.gradle -PanimalInteractionSmokeNativeJdk=true spotlessApply build runServer
~~~

Temurin JDK `25.0.5.1+2`：完整构建和原生专用服同次 `BUILD SUCCESSFUL in 2m 30s`，
37 项任务（19 执行 / 18 up-to-date），配置缓存成功保存。
日志 `_work/upstream-round3-fixes/interaction-build-smoke.log`，
`_work/maid-animal-interaction-smoke/run-1796624873827/result.txt=PASS`，
`MAID_ANIMAL_INTERACTION_PASS checks=134 cases=18 nativePlayerEntry=true`。

18 场景从真实 `EntityPlayerMP#interactWith` 进入，覆盖生存 / 创造下野生、他人及主人小麦与套绳，
小麦不扣且不求爱、归属不变、主人 GUI 仍分流；主人可拴 / 解绳，陌生人不能替换或解除，
旧版已套绳的野生女仆仍能由当前持绳者解除，解除后不能重绑。蛋糕驯服、原生牛求爱和正常成本通过。
GUI 使用覆写 `openGui` 计数，不代表真实联网 GUI 运输；旧绳直接设置，不代表跨 JVM 存档回归。
专项 opt-in source/target 8 仅绕过本机 ct.sym 限制，不作为 Java 8 或完整 GTNH / Java 17 运行证明。
API JAR 的既有降级诊断未导致完整构建失败，适用边界同第 330 节。

## 333. P2 / P3：河童罗盘缺点回退（2026-12-07）

AUD-16 对齐上游 `item/ItemKappaCompass.java`：按请求点 → IDLE → WORK 读取活动中心，
记录计数只统计原始合法 int[] 键，避免单点回退被算作三点。部分记录重写会更新女仆三种点位。

~~~powershell
.\gradlew.bat -I scripts/maid-compass-comparator-smoke.gradle -PcompassComparatorSmokeNativeJdk=true -PcompassComparatorMode=compass -PcompassComparatorDir=_work/upstream-round3-fixes/compass spotlessApply build runServer
~~~

Temurin JDK `25.0.5.1+2`：完整构建及原生专用服 `BUILD SUCCESSFUL in 2m 17s`，
37 项任务（20 执行 / 17 up-to-date），配置缓存成功保存。
日志 `_work/upstream-round3-fixes/compass-build-smoke.log`，`compass/result.txt=PASS`（相对同目录），
`MAID_COMPASS_COMPARATOR_PASS mode=compass checks=57 nativeOwner=true partialRewrite=true rawCount=true homeCenter=true`。

真实 `ItemInWorldManager#activateBlockOrUseItem` 依次放点，实际 `EntityPlayerMP#interactWith`
将单点 / 双点罗盘写给已有旧三点女仆；验证三点更新、计数不膨胀、物品 NBT 往返、第三点及满额拒绝，
DAY 日程工作 / 待机 / 休息中心、创造真实栈和潜行清空。主人 GUI 以覆写计数确认未打开，
不代表网络 GUI 运输或跨 JVM 存档回归。本模式不运行比较器部分；其验收单列第 334 节。
本机 source/target opt-in、完整 GTNH / Java 17 和 API JAR 边界同第 332 节。

## 334. P2：零食柜比较器库存信号（2026-12-07）

AUD-17 对齐上游 `block/BlockSnackCabinet.java`：目标原生比较器接口返回库存填充强度。
库存变化继续使用已有 `TileEntity#markDirty` 通知，不新增定时轮询或伪造比较器状态。

~~~powershell
.\gradlew.bat -I scripts/maid-compass-comparator-smoke.gradle -PcompassComparatorSmokeNativeJdk=true -PcompassComparatorMode=comparator -PcompassComparatorDir=_work/upstream-round3-fixes/comparator spotlessApply build runServer
~~~

Temurin JDK `25.0.5.1+2`：完整构建及原生专用服 `BUILD SUCCESSFUL in 2m 18s`，
37 项任务（19 执行 / 18 up-to-date），配置缓存成功保存。
日志 `_work/upstream-round3-fixes/comparator-build-smoke.log`，`comparator/result.txt=PASS`（相对同目录），
`MAID_COMPASS_COMPARATOR_PASS mode=comparator checks=51 scheduledComparator=true`。

实际放置零食柜和原生比较器，metadata 0 的后方输入为 +Z、输出为 side 3，已核对原生方向表。
每次等待 10 个服务端 tick，依次检查空柜 0、单个石块 1、27 格各半组 8、原地改满后 markDirty 15，
最后经 `decrStackSize` 全部取空回到 0。同时检查方块读取值、真实 `TileEntityComparator` 输出值及弱充能，
没有在夹具中直接调用比较器更新或设置输出。此模式未重复罗盘专项，其他运行边界同第 332 节。

## 335. P5：妖精隐身 / 红色覆盖与双语墓碑（2026-12-07）

AUD-18 / 19 对齐上游 `client/renderer/entity/EntityFairyRenderer.java`、
`NewEntityFairyRenderer.java`、`EntityBabyFairyRenderer.java` 继承的原生
`LivingEntityRenderer` 身体可见性及受击覆盖路径。目标原生 `isInvisibleToPlayer` 控制身体隐藏，
本地可见隐身用 0.15 alpha、混合及关闭深度写入；静态网格保留当前颜色。
`hurtTime > 0 || deathTime > 0` 时复用 `MaidHurtOverlay`，纹理 × 178/255 + 红色 × 77/255，
在 finally 恢复覆盖与 GL 状态。新增重载不改变旧 `renderBound` 的白色行为。

~~~powershell
.\gradlew.bat -I scripts/fairy-render-state-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PfairyRenderDir=_work/upstream-round3-fixes/fairy spotlessApply build runClient
.\gradlew.bat -I scripts/fairy-render-state-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PfairyRenderDir=_work/upstream-round3-fixes/fairy-final spotlessApply runClient
.\gradlew.bat -I scripts/fairy-render-state-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PfairyRenderDir=_work/upstream-round3-fixes/fairy-verified spotlessApply runClient
~~~

Temurin JDK `25.0.5.1+2`，精简原生客户端，Angelica `2.2.43`，Mesa `26.2.6` / llvmpipe，
OpenGL `4.6 Core`。本地 `mesa26.gradle` 仅选择已有驱动环境；配置缓存全程保留并成功保存。

- 初轮完整构建及客户端 `BUILD SUCCESSFUL in 3m 15s`，39 项任务（19 执行 / 20 up-to-date），
  日志 `_work/upstream-round3-fixes/fairy-build-smoke.log`。411 项妖精检查通过，
  但墓碑夹具相机朝向使文字背面被原生剔除，初轮墓碑截图不算验收。
- 修正夹具 `RenderManager.playerViewY=180`，增加空名称基线与文本区域像素比较，原生产代码未改。
  `fairy-final-client.log` 中渲染断言通过，但夹具在 ClientTick END 手动 `loadWorld(null)` 后，
  原生同 tick 继续访问玩家导致 NPE，`runClient` 非零退出；该次命令整体失败。
- 仅修正夹具退出时序：写结果后调用 `mc.shutdown()`，由原生关闭流程卸载世界。
  最终 `fairy-verified-client.log` 为 `BUILD SUCCESSFUL in 1m 31s`，
  27 项任务（4 执行 / 23 up-to-date），客户端正常退出，
  `_work/upstream-round3-fixes/fairy-verified/result.txt=PASS`，
  `FAIRY_RENDER_STATE_PASS checks=415 realAppearances=4 visibility=true hurt/death/recovery=true alphaCutout=true glState=true tombstoneLanguages=2`。

实际注册渲染器覆盖旧成年 / 旧幼年 / 新成年 / 新幼年四种外观的普通、受击、死亡及恢复，
不可见状态下即使受击 / 死亡仍不绘制；受控本地可见子类检查 0.15 alpha。
带透明孔的青色平面隔离验证红色混合权重、透明孔与本地可见隐身透明度，完成后恢复模型缓存和纹理。
检查纹理单元、纹理环境及常量、混合 / 深度写入 / alpha 阈值、矩阵栈等 GL 状态恢复。
夹具在原生客户端直接设置受击 / 死亡状态并调用实际渲染器，不代替自然战斗网络或第三方光影验收。

同次 AUD-22 中英墓碑实际渲染与空名称基线相比，文本区域均有可见像素变化；
已查看 `fairy-verified/screenshots/tombstone-zh_CN.png` 和 `tombstone-en_US.png`，
原色“博丽灵梦” / “Hakurei Reimu” 在上，金色带下划线“女仆之墓” / “Maid's Grave” 在下。
最终目录共 17 张截图，抽查妖精普通 / 红色覆盖和透明孔图像通过。
fixture 仅位于 smoke source set；本轮 API JAR、完整 GTNH / Java 17、系统 IME 和人工听测边界同前。

## 336. 第三轮七项上游差异收尾与产物归档（2026-12-07）

AUD-16–22 全部逐片修复并验证，生产提交依次为墓碑 `b9da56d`、女仆交互 `7713f48`、
河童罗盘 `15099a5`、零食柜 `b852b3c`、妖精渲染 `33811f4`。
第 332–335 节四个最终专项结果文件已复核为 PASS，专用服 134 + 57 + 51 = 242 项，
客户端 415 项，共 657 项检查；中英墓碑最终截图已查看。
只读上游仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，参考工作区无改动。

~~~powershell
.\gradlew.bat build
~~~

在干净生产提交 `33811f46418d0a960e4277332ecc98d398243a60` 上使用 Temurin JDK `25.0.5.1+2`：
`BUILD SUCCESSFUL in 2m 2s`，30 项任务（14 执行 / 16 up-to-date），配置缓存成功保存，
Spotless / Checkstyle 通过。日志 `_work/upstream-round3-fixes/final-build.log`。
`test` 为 `NO-SOURCE`；API JAR 降级仍输出既有项目实现类查找 ERROR，未导致构建失败，
不据此证明 API JAR 外部消费可用。

正式产物 `build/libs/touhou_little_maid-33811f4.jar`，30,434,384 字节，SHA-256：
`A0DE14814718F0458D0FCD7A0196188AF740B5194330E85F96958ABD8D27EE9E`。
本地只读检查脚本 `_work/upstream-round3-fixes/verify-final-jar.ps1`，
报告 `final-jar-check.json=PASS`（同目录）：6,793 个归档项目全部可读、无重复，
无 smoke / `_work` / `ref` 内容，14 个指定入口、混入配置及许可证齐全。
4,347 个 class 中基础目录 major 不超过 52、无预览字节码，多版本目录与 `Multi-Release: true` 一致。
Java 17 / 21 / 25 各选择 3,238 个逻辑 class，最高 major 分别为 55 / 65 / 69，均不超对应运行时。
本检查限定归档内容与字节码版本选择，不替代类链接、Java 17 游戏运行或完整 GTNH 验收。

本轮关闭七项新增差异；既定范围排除及性能、当前新增功能完整 GTNH / Java 17、系统 IME、
真人听测等独立验收缺口继续按 `PORTING_TODO.md` 跟踪，不声明两端全系统完全等价。
此后归档提交仅更新文档，正式 JAR 对应上述已验证生产提交。

## 337. P3：女仆基础 tick 随机回血（2026-12-07）

AUD-25 对照锁定上游 `EntityMaid#baseTick/randomRestoreHealth`，将受伤后每 tick
`nextFloat() < 0.0025` 的 1 点治疗接入目标原生 `onEntityUpdate`。
双端保留概率及 7–9 数量抽样，客户端复用 `mobSpell`；服务端不发送额外粒子包。
原生 `heal` 保留 Forge 事件、生命上限和零血不复活，不以 NoAI、坐睡、日程或驯服状态过滤。

Temurin JDK `25.0.5.1+2`，配置缓存保持开启：

```powershell
.\gradlew.bat spotlessApply build
.\gradlew.bat -I scripts/maid-passive-healing-smoke.gradle -PpassiveHealingSmokeNativeJdk=true runServer
```

完整构建 `BUILD SUCCESSFUL in 3m 15s`，34 项任务（17 执行、17 up-to-date）；
最终专用服 `BUILD SUCCESSFUL in 44s`，19 场景 / 111 项检查，
`MAID_PASSIVE_HEALING_PASS`，`_work/maid-passive-healing-smoke/run-1796636827222/result.txt=PASS`。
日志 `_work/upstream-round4/healing-build.log`、`healing-smoke-verified.log`。

用公开原生基础 tick 检查零值、紧邻 double 阈值的 float 边界、普通未命中、封顶、
零血及死亡第 19 / 20 tick、Forge 取消 / 改量、野生 / NoAI / 坐睡 / 三种日程。
另将实际生产实体加入 `WorldServer`，让世界自然运行 5 tick，逐 tick 检查命中、未命中、
NoAI、坐下与 `MaidTickEvent` 取消；没有通过调用新私有方法代替真实生命周期。

首次专项因夹具仅加载中心区块，未满足原生 `World#updateEntityWithOptionalForce` 的周围
32 格完整加载条件，实体未 tick，整次专项失败；日志 `healing-smoke.log`。
夹具改为每 tick 开始加载周边区块，并验证邻域、实体存活及世界 / 区块准入；
严格的逐 tick 年龄和回复断言不变，复跑通过，没有为夹具改动生产行为。

本片没有新做客户端粒子截图；本端粒子分布沿用既有目标平台实现，不声明现代运动轨迹相同。
精简 JDK 25 专项不代替 Java 17 或完整 GTNH 验收；API JAR 降级的既有实现类查找诊断仍保留。

## 338. P3 / P4：关闭可骑乘立即下车（2026-12-07）

AUD-24 对照上游 `network/message/MaidConfigMessage.java`，在服务端可骑乘开关
由开变关时立即调用现有 `EntityMaid#dismountByOwner`，保留 60 tick 登乘冷却。
`EntitySit` 与空中扫帚保留，本端 `EntityBroomSeat` 通过实际扫帚识别例外。
直接 setter 与客户端 GUI 预测不主动下车，重复关闭请求不延长冷却。

Temurin JDK `25.0.5.1+2`，默认配置缓存：

```powershell
.\gradlew.bat -I scripts/maid-rideable-config-smoke.gradle spotlessApply build runServer
```

最终 `BUILD SUCCESSFUL in 49s`，37 项任务（5 执行、32 up-to-date），
9 场景 / 103 项检查，`MAID_RIDEABLE_CONFIG_PASS`；
`_work/maid-rideable-config-smoke/run-1796637367041/result.txt=PASS`。
日志 `_work/upstream-round4/rideable-verified.log`；首次日志 `rideable-build-smoke.log` 中
完整 `build` 任务已通过，但后续场景准备失败，整体命令失败，不计为专项通过。

夹具用真实 `EntityPlayerMP`、生产消息序列化 / 解码、`onMessage` 及 `ServerTasks` 队列执行：
普通船、坐垫和落地扫帚立即释放，娱乐座位 / 空中扫帚保留；
扫帚由生产登乘逻辑创建真实第二座位。验证乘客双向引用、重新开启登乘、
冷却第 59 / 60 tick 和重复 false 不续期，拒绝外人、过远及死亡对象，
并检查 home / pickup / schedule / subconfig 等其它状态。
这不是实际 socket 发包或联网 GUI 验收；精简实例 `etFuturum=false`，
夹具可选的真实 Et Futurum 双座船分支本次未运行。

首次扫帚场景失败因所有用例同 tick 共用位置，已 `setDead` 的普通船尚留在原生区块实体列表，
其 `getBoundingBox` 仍阻挡扫帚上方空间。修正夹具为两处独立登乘位置，
新增实际候选、状态门和空间前置断言；不修改生产登乘条件，复跑全部通过。
本专项在 JDK 25 上运行；夹具 release 17 不进入生产 JAR，也不据此宣称 Java 17 运行验收。

## 339. P2 / P4：模型切换器左右红石输入（2026-12-07）

AUD-23 对照上游 `BlockModelSwitcher#neighborChanged/calculateIndex`，按现有放置 metadata
映射 `0=N,1=E,2=S,3=W`，只取左右两面信号。左前进、右后退，双侧同时输入左优先，
共享 `powered` 状态只接受上升沿；绑定实体暂未加载时仍推进索引。
`canConnectRedstone` 使用 Forge hook 的独立水平 side 序号，不与六侧取信号参数混用。
索引变动经现有 `setIndex` 更新同步及 `editRevision`，继续保护过时 GUI 草稿。
普通右键直接切换 / 潜行编辑的既有本端交互保留。

Temurin JDK `25.0.5.1+2`，默认配置缓存：

```powershell
.\gradlew.bat -I scripts/maid-switcher-redstone-smoke.gradle -PswitcherRedstoneSmokeNativeJdk=true -PswitcherRedstoneDir=_work/upstream-round4/switcher spotlessApply build runServer
```

`BUILD SUCCESSFUL in 2m 33s`，37 项任务（19 执行、18 up-to-date），
`MAID_SWITCHER_REDSTONE_PASS checks=318 facings=4`；
`_work/upstream-round4/switcher/result.txt=PASS`，日志 `switcher-build-smoke.log`（同父目录）。

四次实际主人绑定、`ItemInWorldManager` 放置与 metadata 检查后，使用真实红石块和
原生邻居通知触发切换；检查前进 / 后退及两端环回、持续供电不重复、
同时输入左优先、左右换源不重触发、前后上下四个面忽略。
另通过 `BlockRedstoneWire.isPowerProviderOrWire` 验证实际连接判断，
不存在的绑定 UUID 仍能双向推进 / 环回，并核对实际女仆的模型、姓名及朝向。
预设使用随附清单存在的灵梦、魔理沙及咲夜 ID，没有引入新模型或资产。

第四轮 AUD-23–25 三项均已逐片构建、修复与验证，三个原生专用服专项共
`111 + 103 + 318 = 532` 项检查。本轮未修改或更新锁定上游，未新增生产依赖或资产。
精简 JDK 25 专项不代替新增功能的完整 GTNH / Java 17 验收；
第 337 节粒子画面及第 338 节 Et Futurum 可选分支的未覆盖范围继续保留。
最后一次构建产物的 6,793 个归档项中没有 `smoke`、`_work` 或 `ref` 路径，
检查报告 `_work/upstream-round4/fixture-exclusion-check.json=PASS`。
该检查针对本轮工作树构建产物，不将带 dirty 版本的验证包重新命名为干净提交发布包。

## 340. P2：野餐篮点击面与放置支撑（2026-12-07）

AUD-26 对齐上游 `ItemPicnicBasket` 继承的 `BlockItem` 放置链和
`BlockPicnicMat#getStateForPlacement/canSurvive`：不可替换格按点击面偏移，可替换格保持原位；
中心下方要求坚固顶面。通过目标原生 `canPlayerEdit`、`World#canPlaceEntityOnSide` 和
`Block#canPlaceBlockAt` 完成权限、中心实体碰撞及 5×5 足迹检查。
Forge 多格快照负责取消回滚，创造数量仍由 `ItemInWorldManager` 恢复。

```powershell
.\gradlew.bat -I scripts/maid-picnic-placement-smoke.gradle -PpicnicPlacementSmokeNativeJdk=true spotlessApply build runServer
```

Temurin JDK `25.0.5.1+2`，默认配置缓存：`BUILD SUCCESSFUL in 3m 2s`，
37 项任务（19 执行、18 up-to-date），Spotless / Checkstyle 通过，配置缓存成功保存。
日志 `_work/upstream-round5/picnic-build-smoke.log`，
`_work/maid-picnic-placement-smoke/fixed-1796639264573/result.txt=PASS`，
`MAID_PICNIC_PLACEMENT_PASS cases=16`。

16 场景全部走真实 `EntityPlayerMP` 的 `ItemInWorldManager#activateBlockOrUseItem`。
保留原有生存单个 / 非标准两叠篮子的九槽食物守恒、中心 / 边缘拆除、创造保留及
生存 / 创造 Forge 多格放置取消；新增底面正确落点、四个水平面拒绝占用足迹、
高草原位替换、无支撑拒绝、上下半砖、玩家编辑 hook 拒绝和真实牛的中心碰撞拒绝。
水平面偏移后的 5×5 足迹包含被点击的实心块，故正确结果为拒绝，不能放到该块上方。
不额外要求边缘各格都有支撑，也不以直接物品回调替代创造 / Forge 消费链。

本片为 JDK 25 精简原生专用服验证，不代替实际 socket、客户端预览或 Java 17 完整 GTNH 验收。
专项 source/target 8 opt-in 仅绕过本机 ct.sym 限制，不证明 Java 8 运行可用。
`test` 为 `NO-SOURCE`；API JAR 降级仍有既有项目实现类查找诊断，未导致完整构建失败。

## 341. P3：妖精标签目标与六格弹幕蓄力（2026-12-07）

AUD-27 / 28 对齐上游 `FairyNearestAttackableTargetGoal`、`TagEntity` 及 `FairyAttackGoal`。
原生目标任务保留玩家优先级 1，新增优先级 3、1/5 检查的注册 ID 目标任务，默认铁傀儡
映射为 `VillagerGolem`，保留上游六个可选 ID；不存在的模组实体不会匹配，不新增依赖。
现代实体标签降为服务端 `general.fairyAttackTargets`，可通过既有 Cloth 杂项列表编辑。
严格 `<6` 格累计 21 tick 发射，伤害 / 速度系数按 6 格计算，误差参数为 0.2；
已选近距目标在遮挡后继续充能，飞行接近阈值同步到 6 格。

```powershell
.\gradlew.bat -I scripts/fairy-combat-smoke.gradle -PfairyCombatSmokeNativeJdk=true spotlessApply build runServer
```

Temurin JDK `25.0.5.1+2`，默认配置缓存：`BUILD SUCCESSFUL in 2m 42s`，
37 项任务（19 执行、18 up-to-date），Spotless / Checkstyle 通过，配置缓存成功保存。
日志 `_work/upstream-round5/fairy-build-smoke.log`，
`_work/fairy-combat-smoke/run-1796639637238/result.txt=PASS`，
`FAIRY_COMBAT_PASS checks=216 ... naturalWorldTicks=69`。

原生选择器验证默认铁傀儡、忽略更近的非名单猪、空列表、自定义替换列表和注册 ID 大小写 / 空格处理，
并验证新目标的视线过滤及搜索盒内、球形 follow-range 外的候选拒绝。
精确距离探针仅用子类冻结物理移动，保留生产 `onLivingUpdate`、实际目标任务与弹幕生成，
覆盖 3 / 5.999 / 6 / 8 格、首发 / 连发的 21 tick、离开射程清空充能、近距墙后继续充能，
检查真实弹幕 NBT 伤害和初速度。夹具固定随机数选中瞄准支，未新验扇形或精确随机误差分布。

自然阶段使用实际生产 `EntityFairy`，目标原生铁傀儡 / 猪仅清空自身 AI。
逐 tick 年龄断言确认真实世界更新；先选铁傀儡，生存玩家进入后抢占，再将玩家变为创造后释放，
接着确认第 20 tick 仍无弹幕、第 21 tick 正常首发。最后从 10 格外自行接近，30 个自然 tick 后
实际进入 `<6` 格并开火，整个自然阶段 69 tick。测试没有通过新私有方法替代生命周期。

新配置项和中英手册默认铁傀儡说明已编译打包，本片未新跑配置页或手册客户端截图。
索敌仍使用目标原生可攻击性和视线语义，现代数据包重载及 FlyingPathNavigation 的轨迹不由本片证明等价。
JDK 25 精简专用服、source/target 8 opt-in 和既有 API JAR 降级诊断的边界同第 340 节；
不代替 Java 17 完整 GTNH、独立联网画面或真人听测。

## 342. 第六轮上游差异审计基线构建（2026-12-07）

本端基线 `4ecc4d0b9f00769fb5e75fd1ba31c5138b28ceba`，初始工作区干净；
`ref/upstream-1.20` 实际 HEAD 为锁定的 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。
Git 只对本次只读核对使用 `-c safe.directory=...`，没有修改全局配置或上游。

```powershell
.\gradlew.bat build
```

Temurin JDK `25.0.5.1+2`，遵守默认配置缓存设置：`BUILD SUCCESSFUL in 4m 42s`，
30 项任务（11 执行、19 up-to-date），Spotless / Checkstyle 通过，配置缓存成功保存。
日志 `_work/upstream-audit-round6-20261207/build.log`；`test` 为 `NO-SOURCE`。
API JAR 的降级仍输出既有项目实现类查找 ERROR（`ModBlocks`、`MaidInventory`、
`AbstractMaidContainerGui`），未导致构建失败；此次没有新增 API JAR 外部消费验证。

AUD-29–33 来自双端源码和目标原生调用链检查，详见 `UPSTREAM_DIFF_AUDIT.md` 第六轮。
没有修改生产实现、依赖或资产，也没有新增游戏专项；不将这次基线构建计作五项缺陷的修复 / 复现验收。
完整 GTNH / Java 17、实际联网和客户端画面的原有独立边界继续保留。

## 343. P2 / P3：床、棋盘和稻草人原生形状（2026-12-08）

AUD-29：固定薄方块直接返回独立 AABB，五子棋与稻草人按上游部件 / 朝向返回多盒碰撞，
逐盒射线跳过复合体内部接缝；选择外框保留联合包围盒。目标 1.7.10 的碰撞扫描不会刷新共享 bounds，
因此不依赖客户端渲染或先前射线查询。未引入新坐标类型、依赖或资产。

```powershell
.\gradlew.bat -I scripts/maid-block-shape-smoke.gradle -PblockShapeSmokeNativeJdk=true spotlessApply build runServer
```

Temurin JDK `25.0.5.1+2`，默认配置缓存：`BUILD SUCCESSFUL in 1m 22s`，37 项任务
（7 执行、30 up-to-date），完整构建、Spotless / Checkstyle 通过。
日志 `_work/upstream-round6-fixes/collision-recheck.log`，
`_work/maid-block-shape-smoke/run-1796659565304/result.txt=PASS`，`MAID_BLOCK_SHAPE_PASS checks=584`。
床 16 metadata、两象棋 18 部件、五子棋 36 朝向 / 部件及稻草人 8 半体 / 朝向组合通过真实 World
碰撞扫描、原生 moveEntity 站立 / 穿越 / 阻挡与世界射线；污染共享 bounds 和上下半交错查询仍正确。
专项源仅在显式 init script 中编译，不进入生产 JAR。

首跑生产构建已通过，但夹具用 World#setBlock 直接切换同块 metadata，触发旧块 breakBlock
并拆掉棋盘，导致 `place test block` 失败。夹具改用原生 setBlockMetadataWithNotify 后复跑通过，
生产修复未因该失败修改；首跑日志 `_work/upstream-round6-fixes/collision-build-smoke.log`。
这项为 JDK 25 精简专用服验证，没有新验客户端选择外框画面或 Java 17 完整 GTNH。
`test` 仍为 `NO-SOURCE`，API JAR 降级保留既有实现类查找诊断；专项 source/target 8 opt-in 不证明 Java 8 运行支持。

## 344. P2：女仆床软着陆与反弹（2026-12-08）

AUD-32：床的原生 `onFallenUpon` 在伤害结算前减半 fallDistance；`Entity.moveEntity` 的
updateFallState 至 canTriggerWalking 切片内，仅对床面向下、非潜行的落地速度应用 0.66 系数，
非生物额外乘 0.8。目标没有现代落地回调，使用局部字段写入 Mixin，不改变其它方块的速度写入。
官方现代 ItemEntity 字节码另有向下速度条件，1.7.10 没有；第二个局部 Mixin 对床面向上物品
跳过旧反射，保留摩擦。refmap 已核到 onGround / motionY 及方法切片的正确 SRG 映射。

```powershell
.\gradlew.bat -I scripts/maid-bed-landing-smoke.gradle -PbedLandingSmokeNativeJdk=true spotlessApply build runServer
```

Temurin JDK `25.0.5.1+2`，默认配置缓存：`BUILD SUCCESSFUL in 2m 29s`，37 项任务
（19 执行、18 up-to-date），Spotless / Checkstyle 通过。
日志 `_work/upstream-round6-fixes/bed-build-smoke.log`，
`_work/maid-bed-landing-smoke/run-1796660063315/result.txt=PASS`，
`MAID_BED_LANDING_PASS cases=35 checks=150`。

真实 Cow、EntityMaid 和 EntityPlayerMP 使用原生 moveEntityWithHeading 下落，验证床两半、
高 / 低落距、半距 LivingFallEvent 与实际生命变化、潜行不反弹及下一步真正上升；普通石块为对照。
MP 的原生 handleFalling 独立于 moveEntity，夹具显式调用真实入口，没有声明 socket 验证。
另外覆盖原生 Entity 直接碰撞、noClip、不具生命值的普通 mover，以及真实 EntityItem 完整 onUpdate
中的 0.8 系数和连续上升，物品数量与存活保持。夹具显式推进原生物理，不等同全部场景自然世界调度。
这项为 JDK 25 精简专用服；未新验 Java 17 完整 GTNH、联网玩家画面。生产 JAR 不含专项类。
`test`、API JAR 降级诊断和专项 source/target 8 opt-in 的边界同第 343 节。

## 345. P3：主动攀爬后的 30 tick 防摔窗口

AUD-33：基础更新递减运行时倒计时并清落距，不写入 NBT。导航仅在主动攀爬开启、未完成路径
邻近有同列竖向节点且当前或脚下真实为梯子时续期；暂停、零 rise 时仍续期，不依赖 climb 成功移动。

```powershell
.\gradlew.bat -I scripts/maid-climb-fall-smoke.gradle -PclimbFallSmokeNativeJdk=true spotlessApply build runServer
```

Temurin JDK `25.0.5.1+2`，默认配置缓存：`BUILD SUCCESSFUL in 2m 42s`，37 项任务
（19 执行、18 up-to-date），Spotless / Checkstyle 通过。
日志 `_work/upstream-round6-fixes/climb-build-smoke.log`，
`_work/maid-climb-fall-smoke/run-1796660428510/result.txt=PASS`，
`MAID_CLIMB_FALL_PASS checks=955 cases=6`。

生产 EntityMaid 在自然世界 tick 中实际攀爬后拆梯，无饰品下 13 tick 落地无伤；
等待窗口到期后落地受到 2 点伤害。关闭攀爬、水平路径、无路径对照均不启动保护且正常摔伤。
在梯子停留 31 tick 无路径后，安装零 rise 且邻近竖向段的路径，真实导航 tick 续到 30，拆梯落地无伤。
另外检查倒计时精确递减及 NBT 新实例不恢复。专项类只由显式 init script 编译，不进入生产 JAR。
本项为 JDK 25 精简专用服验证，未新验 Java 17 完整 GTNH。`test`、API JAR 降级诊断及
专项 source/target 8 opt-in 的边界同第 343 节。

## 346. P3 / P5：坐垫原生位置同步

AUD-31：客户端原生位置回调安排逐 tick 插值，每步调用 setPosition 更新真实坐标和射线碰撞箱。
角度立即保存供后续无角度 S14 包复用；步数不大于零时立即定位并取消旧插值。
不调用会按碰撞推高实体的基类回调，客户端没有独立重力。

```powershell
.\gradlew.bat -I scripts/chair-position-sync-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle spotlessApply build runClient
```

Temurin JDK `25.0.5.1+2`、Mesa 26 llvmpipe、默认配置缓存：复跑
`BUILD SUCCESSFUL in 2m 10s`，39 项任务（6 执行、33 up-to-date）。
日志 `_work/upstream-round6-fixes/chair-recheck.log`，
`_work/chair-position-sync-smoke/run-1796661100689/result.txt=PASS`，
`CHAIR_POSITION_SYNC_PASS checks=29 worldTicks=267`。

真实集成服拆除支撑后自然下落，客户端生产 EntityChair 的实际坐标和碰撞箱收敛到地面；
再移动到空中开启无重力，验证原生绝对位置和跨 180 度角度同步，applyModelData 恢复重力后再次落地。
独立生产实体探针验证三步 XYZ、即时网络角度、后续 position-only 角度保持、无客户端重力、
0 / -1 步立即定位、取消旧插值及石块内定位不被推高。网络为真实本地集成连接，不声明远程延迟覆盖。

首跑 29 项行为已 PASS，随后夹具在 tick 回调内调用 loadWorld(null)，导致原生 runTick
继续访问空 thePlayer 而失败；日志 `_work/upstream-round6-fixes/chair-build-smoke.log`。
夹具改为写结果并请求原生 shutdown，由游戏循环正常清理，复跑通过，生产补丁未因该失败改变。
专项使用 Java 17 编译，运行时为 JDK 25 精简客户端，不代替 Java 17 完整 GTNH；专项类不进入生产 JAR。
`test` 为 NO-SOURCE，API JAR 降级的既有实现类查找诊断不影响构建。

## 347. P5：女仆原生牵引绳绘制

AUD-30：RenderMaid 保留原继承、Entity bridge、名称规则与事件取消；通过局部 RenderLiving
适配器调用目标原生 func_110827_b，不依赖其 renderManager 或纹理路径。用 ENABLE / CURRENT
属性栈恢复原生画绳无条件改变的灯光、纹理、剔除与颜色状态，身体隐身时仍绘制绳索。

```powershell
.\gradlew.bat -I scripts/maid-leash-render-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PleashRenderDir=_work/upstream-round6-fixes/leash spotlessApply build runClient
```

Temurin JDK `25.0.5.1+2`、Mesa 26 llvmpipe、默认配置缓存：
`BUILD SUCCESSFUL in 3m 45s`，39 项任务（20 执行、19 up-to-date），Spotless / Checkstyle 通过。
日志 `_work/upstream-round6-fixes/leash-build-smoke.log`，
`_work/upstream-round6-fixes/leash/result.txt=PASS`，`MAID_LEASH_RENDER_PASS checks=129`。

通过 RenderManager 实际注册的 RenderMaid 的 Entity 重载绘制打包 winefox 模型，读取真实 framebuffer，
验证未拴绳基线、玩家绳索新增像素、栅栏绳结端点、partialTicks 插值、隐身身体只留绳索、解绑、
RenderMaidEvent 取消、GL 状态与矩阵栈恢复以及无 GL 错误。五张 384×384 PNG 已实际查看：
`_work/upstream-round6-fixes/leash/screenshots/` 下的 `visible-unbound.png`、
`visible-player-leash.png`、`invisible-player-leash.png`、`invisible-knot-leash.png`、
`interpolated-player-leash.png`。绳索可见且连续，玩家 / 绳结端点及插值结果有预期差别。

本项为 JDK 25 精简客户端，原生绑定状态直接用于绘制，不声明远程 socket 绑定新验或现代绳索逐像素等价；
不替代 Java 17 完整 GTNH。专项用 Java 17 编译，不进入生产 JAR。
`test` 为 NO-SOURCE，API JAR 降级的既有实现类查找诊断不影响构建。

## 348. P6：第六轮对齐收尾构建与发布归档

生产代码提交 `c222058`，构建前工作区干净。本轮五个切片依次为 `45e0591`（碰撞）、
`d746603`（床落地）、`e0c7fd7`（攀爬）、`123aca2`（坐垫同步）和 `c222058`（绳索）。
各片原生专项已通过第 343–347 节，此处只验证最终标准构建和归档，不重复运行已通过且未改变的专项。

```powershell
.\gradlew.bat build
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 5s`，30 项任务
（14 执行、16 up-to-date），Spotless / Checkstyle 通过；日志 `_work/upstream-round6-fixes/final-build.log`。
`test` 仍为 NO-SOURCE；API JAR 降级保留既有实现类查找诊断，构建整体成功。

- 发布产物：`build/libs/touhou_little_maid-c222058.jar`，30,450,827 字节。
- SHA-256：`c0e50ba8b65d6fa263a7a8405c90e5271ffa62f6c84380c0592e71a2067176f9`。
- 归档检查：碰撞形状、两项床 Mixin、女仆 / 导航 / 坐垫 / 绳索类、Mixin 配置与 refmap、床纹理均存在；
  两项床 Mixin 已启用，生产 JAR 无本项目 smoke 类。
- EntityMaid 基础 class major 为 52，保留 608 个 Java 21 override class；不由此推断 Java 8 运行支持。
- 检查记录：`_work/upstream-round6-fixes/release-check.txt=PASS`。

本次未新运行 Java 17 完整 GTNH 客户端 / 专用服，也不扩展为全系统等价或性能达标声明。
本节及其链接的纯文档收尾按 AGENTS 规则检查 diff、链接与一致性，不额外触发 Gradle。

## 349. P0：API JAR 字节码降级类路径

GTNHGradle 2.0.33 的 `downgradeApiJar` 未追加项目主类输出，JvmDowngrader 2.0.1
默认只取 `main.compileClasspath`。API 中的实体、任务和 GUI 接口会调用非 API 实现类，
因此缺少其类型元数据。已核对本地插件任务的真实 `classpath` getter / setter，
在 `build.gradle.kts` 中将 `main.output.classesDirs` 追加到该任务类路径；
文件集合保留编译依赖，不修改 API JAR 输入范围、降级目标或运行时依赖。

Temurin JDK `25.0.5.1+2`、默认配置缓存，修复前后均运行：

```powershell
.\gradlew.bat build --console=plain
```

- 修复前：`baseline-build.log` 为 `BUILD SUCCESSFUL in 6m 24s`，但含 136 条
  `ClassDowngrader ... ERROR: Could not find class`，涉及 8 个本项目实现类。
- 修复后：`fixed-build.log` 为 `BUILD SUCCESSFUL in 3m 27s`，30 项任务
  （14 执行、16 up-to-date）；`downgradeApiJar` 实际执行，日志 ERROR 为零，Spotless / Checkstyle 通过。
- 增量复跑：`cached-build.log` 为 `BUILD SUCCESSFUL in 11s`，30 项任务均 up-to-date。
  配置缓存保持开启并成功保存；本次因动态插件版本缓存过期重新配置，不声称已复用配置缓存。

上述日志和 `artifact-verification.json` 位于 `_work/bytecode-downgrade-fix/`。
产物检查通过：API JAR 的 160 个类与修复前清单完全一致，全部位于 `api/**`；
101 个基础类均为 major 52，59 个 MR21 类均为 major 65，未混入解析所需的实现类。
正式 JAR 的 3243 个基础类均不超过 major 52，608 个 MR21 类均为 major 65；
依赖的 MR9 / MR11 / MR25 类版本符合目录。两包均保留 `Multi-Release: true`，
无重复 ZIP 项，正式包无本项目 smoke 类。

当前没有 `src/test`，`test` 为 NO-SOURCE；此前临近 `downgradeTestClasses` 的同类
ERROR 是并行日志位置造成的归因偏差，实际来自 API JAR 降级。本次仅修复构建类路径，
不额外启动 Minecraft，也不由字节码版本检查推断 Java 8 运行支持。

## 350. P3：飞行箭拒绝拾取与自然弓箭命中

AUD-34：`EntityMaid#canPickupArrow` 增加原生嵌入状态要求，所有拾取入口共用。
新增 `mixin/accessor/ArrowAccessor` 读取私有 `inGround`；已核对 MCP / SRG 映射为
`field_70254_i:Z`，发布 refmap 含该映射。1.7.10 没有现代无物理箭 flag，沿用目标原生嵌入语义。

Temurin JDK `25.0.5.1+2`，默认配置缓存：

```powershell
.\gradlew.bat spotlessApply build --console=plain
.\gradlew.bat -I scripts/maid-arrow-pickup-smoke.gradle -ParrowPickupSmokeNativeJdk=true runServer --console=plain
```

完整构建 `BUILD SUCCESSFUL in 2m 16s`，34 项任务（17 执行、17 up-to-date），
Spotless / Checkstyle 通过，API 降级无类查找 ERROR，日志 `_work/upstream-round7-fixes/arrow-build.log`。
专项 `BUILD SUCCESSFUL in 48s`，16 项任务（2 执行、14 up-to-date），均保存配置缓存；
日志 `_work/upstream-round7-fixes/arrow-smoke.log`，结果
`_work/maid-arrow-pickup-smoke/run-1796664028425/result.txt=PASS`，`MAID_ARROW_PICKUP_PASS checks=101`。

覆盖直接拾取、传感器和磁铁拒绝飞行箭；箭由原生更新撞石墙并走完抖动后，直接 / 磁铁可回收，
不可拾取权限仍生效。两轮自然射击不手动调用生产女仆的 AI、tick 或发射入口：
普通弓和无限弓均在生产世界 tick 中蓄力、发射并实际命中原生骷髅（各第 24 tick，生命 100→96）。
新箭在发射当 tick 存活，普通弹药 8→7、无限弹药保持 8，两轮弓耐久各消耗 1。
测试靶移除自身 AI，女仆 AI 保持完整；`spawn-monsters=true` 与 `doMobSpawning=false` 防止原生删除靶子。

本片为 JDK 25 精简专用服，假主人用内存网络通道支持原生服务端逻辑，不冒充实际 socket 联网。
未新跑客户端或 Java 17 完整 GTNH；独立 smoke 类不进入生产 JAR，`test` 仍为 NO-SOURCE。

## 351. P2：神龛与电脑分层形状

AUD-37：神龛三层与电脑四层盒复用 `BlockCollisionShape`，碰撞 / 射线返回上游联合外表面，
碰撞 broad-phase 和选择框显式返回联合 AABB。移除电脑早期只能单盒的错误说明。

```powershell
.\gradlew.bat -I scripts/maid-remaining-block-shape-smoke.gradle -PremainingBlockShapeSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 32s`，37 项任务
（19 执行、18 up-to-date），Spotless / 主源码与专项 Checkstyle 通过，配置缓存成功保存。
日志 `_work/upstream-round7-fixes/shapes-build-smoke.log`，
`_work/maid-remaining-block-shape-smoke/run-1796664272947/result.txt=PASS`，
`MAID_REMAINING_BLOCK_SHAPE_PASS checks=176`。

两方块四朝向覆盖真实 World 各层碰撞及外围空隙、每层前沿 / 外围穿透世界射线、
联合体内部接缝跳过、原生实体移动通过 / 阻挡、台阶 / 顶面站立，以及共享 bounds 污染后的正确外框。
目标仍用原生 AABB 列表适配现代 VoxelShape；专用服不调用 `@SideOnly(CLIENT)` 选框方法，
后者由生产源码显式返回相同联合外框，不作为客户端运行新验。
本片为 JDK 25 精简专用服，不替代 Java 17 完整包；smoke 类不进入发布 JAR，`test` 为 NO-SOURCE。

## 352. P5：女仆床混色与原生边缘视锥

AUD-39 / 40：蓝床显式使用 `SRC_ALPHA / ONE_MINUS_SRC_ALPHA`，另六色关闭混色；属性栈与
finally 恢复 alpha / blend / 灯光 / 剔除 / 颜色 / 纹理绑定及矩阵。客户端 TE 覆写渲染包围盒为
Forge 原生 `INFINITE_EXTENT_AABB`，对应上游 `shouldRenderOffScreen=true`，薄碰撞盒不变，
dispatcher 的默认 64 格绘制距离仍生效。已核实目标 TileEntity 的方法及客户端注解。

```powershell
.\gradlew.bat -I scripts/maid-bed-render-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PbedRenderDir=_work/upstream-round7-fixes/bed-native spotlessApply build runClient --console=plain
.\gradlew.bat -I scripts/maid-bed-render-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PbedRenderMode=appearance -PbedRenderDir=_work/upstream-round7-fixes/bed-angelica runClient --console=plain
```

Temurin JDK `25.0.5.1+2`、Mesa 26 llvmpipe、默认配置缓存：完整构建与原生专项
`BUILD SUCCESSFUL in 1m 28s`，39 任务（5 执行、34 up-to-date）；Angelica 外观专项
`BUILD SUCCESSFUL in 1m 34s`，19 任务（2 执行、17 up-to-date）。均保存配置缓存，
Spotless / Checkstyle 通过。日志 `bed-native-retry.log`、`bed-angelica.log` 位于
`_work/upstream-round7-fixes/`，对应目录 `result.txt` 均为 PASS。

- 原生 all：`checks=1344 appearances=28 nativeFrustumCases=28`。真实注册 TESR 绘制打包模型，
  验证蓝床黑 / 白背景贡献、另六色 cutout、错误 additive / 关闭混色进入时画面一致、前景遮挡和状态恢复。
  同边缘视角先独立证明模型与原生 lightmap 绘制可见，再经真实 RenderGlobal / Frustrum 确认
  旧床头碰撞盒被剔除时，生产渲染盒仍让床尾 / 上部绘出。
- Angelica 2.2.43 appearance：`checks=1045 appearances=28 nativeFrustumCases=0`。
  验证相同七色四朝向外观与状态；明确不把它称为 Angelica 区块缓存视锥验收。
- 已实际查看十张 384×384 截图：两目录 `screenshots/` 内各四张背景 / 遮挡 / pink cutout，
  原生另有 `blue-native-edge-facing-0.png` / `1.png`。蓝床透出背景、前景遮挡正确，边缘几何仍可见。

失败记录保留：`bed-build-smoke.log` 首跑在未收到真实 chunk 时放置；原生 EmptyChunk 的
setBlock 可返回 true 却丢弃方块，夹具改为等待真实 loaded chunk 并回读方块 / metadata / TE。
`bed-build-smoke-retry.log` 误向 Angelica 已移除的 vanilla tileEntities 循环注入候选，
其实际路径从已编译区块缓存取 TE；拆分原生 all 与 Angelica appearance，默认全部断言保留。
`bed-native.log` 首个世界帧的原生 lightmap 路径仍无像素；等待 20 个真实世界渲染帧后，
独立直接 / lit / RenderGlobal 三路径检查通过。不据此前日志独断唯一根因，也未改生产绕过失败。

本片为 JDK 25 精简客户端，不替代 Java 17 完整 GTNH、真实网络或现代透明批处理排序验收；
不声明跨运行时逐像素等价。专项类不进生产 JAR，`test` 为 NO-SOURCE。

## 353. P3：原版生物避让与动物诱导

AUD-35 / 36：服务端加入世界时为苦力怕添加原生 EntityAIAvoidEntity，优先级 1、距离 6、
速度 1 / 1.2；为已有 EntityAITempt 的动物复制首个任务的参数与优先级，添加双手女仆诱导。
两任务防止同实例重复注册，新 NBT 实例正常重建，不替换原玩家任务。

```powershell
.\gradlew.bat -I scripts/maid-vanilla-ai-smoke.gradle -PvanillaAiSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 3m 3s`，37 项任务
（19 执行、18 up-to-date），Spotless / Checkstyle 通过并保存配置缓存。日志
`_work/upstream-round7-fixes/vanilla-ai-build-smoke.log`；
`_work/maid-vanilla-ai-smoke/run-1796666373810/result.txt=PASS`，`MAID_VANILLA_AI_PASS checks=342`。

原生世界 tick 观察苦力怕第 20 tick 逃离且未点燃，牛主 / 副手各 38 tick 靠近至 2.5 格内，
撤食后停止。豹猫转头不惊吓、附近位移触发停止并在第 101 tick 重新开始。
另外验证重复 join、原生 NBT 新实例、牛 / 羊同优先级、无诱导任务的马不注入，
以及自定义首个原生任务的胡萝卜条件、速度 1.7、优先级 7 和惊吓设置。
自然移动不手动调用生产 AI；参数复制检查有独立直接任务调用，不冒充自然 tick。

已核对原生 EntityAITempt 四私有字段，生成 refmap 为 `temptedEntity→field_75284_a`、
`scaredByPlayerMovement→field_75285_l`，另两字段保持 SRG `field_75282_b` / `field_151484_k`。
1.7.10 原生诱导条件只有单 Item，普通动物头部角度用 75+20 度映射；现代 reducedTickDelay
及调度频率按约 100 个已加载实体 tick 的截止值适配，目标原生调度允许至多 2 tick 量化。
视距保留蹲伏 / 隐身与四护甲槽可见度映射，不引入现代 TargetingConditions / Ingredient。

本片为 JDK 25 精简专用服，内存网络假主人不代表真实 socket；未单独新验玩家竞争、
客户端或 Java 17 完整包。专项不进入生产 JAR，`test` 为 NO-SOURCE，API 降级无类查找 ERROR。

## 354. P2 / P3：妖精刷怪蛋实体右击生成幼体

AUD-38：通过原生 `Item#itemInteractionForEntity` 接入上游 `ItemFairySpawnEgg#spawnOffspringFromSpawnEgg`。
服务端先执行正常生成初始化，再强制幼年、定位到目标妖精并继承蛋名称；成功加入世界后才扣除生存物品。
允许与目标重叠，不额外要求成年、主人或自然生成条件；错误 / 死亡目标拒绝，客户端分支仅返回交互成功。

```powershell
.\gradlew.bat -I scripts/fairy-spawn-egg-smoke.gradle -PfairySpawnEggSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 35s`，37 项任务
（20 执行、17 up-to-date），Spotless / 主源码与专项 Checkstyle 通过，配置缓存成功保存。
日志 `_work/upstream-round7-fixes/fairy-egg-build-smoke.log`；
`_work/fairy-spawn-egg-smoke/run-1796666552025/result.txt=PASS`，
`FAIRY_SPAWN_EGG_PASS scenarios=8 checks=94`。

8 个场景均通过真实 `EntityPlayerMP#interactWith` 进入生产物品回调：

- 成年 / 幼年目标分别覆盖生存与创造模式，生成一个新 UUID 的生产妖精，保留原目标。
- 验证新妖精必定幼年、尺寸 / 眼高、精确小数位置、零旋转、蛋名称及正常生成初始化一次；
  生存扣一枚且末枚由原生玩家代码清槽，创造保留数量，源物品 NBT 不变。
- 非妖精与死亡目标不生成、不消耗；`EntityInteractEvent` 与 `EntityJoinWorldEvent` 取消均保留数量和 NBT，
  取消加入的候选不进入原生实体列表或 ID 索引。

本片为 JDK 25 精简专用服，内存网络玩家不代表实际 socket；`clientPrediction=not-run`，
未新验客户端预测、画面或 Java 17 完整 GTNH。专项类不进入生产 JAR，`test` 为 NO-SOURCE；
API 降级未出现实现类查找 ERROR。第七轮 AUD-34–40 七项至此均有逐片完整构建和对应专项记录，
验证范围仍分别遵守第 350–354 节，不外推为完整包或跨运行时全等价。

本节为当时的历史验证；加入取消保留和显式命名顺序后续由 AUD-75 修正，当前行为与新专项见第 399 节。

## 355. P3：熔炉输入身份与断燃进度

AUD-41：输入 item / metadata / NBT 改变时归零，同身份仅改变数量时保留。扣减燃烧时间后，
仅未燃烧且不具备非空输入和燃料时每 tick 衰退 2 点并夹到 0；燃烧或 ready 分支无法烧成仍立即清零。
熔炼、燃料、固定 200 tick 及 AUD-11 经验适配保持既有目标规则。

```powershell
.\gradlew.bat -I scripts/maid-furnace-input-smoke.gradle -PfurnaceInputSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：最终 `BUILD SUCCESSFUL in 2m 19s`，37 任务
（14 执行、23 up-to-date），Spotless / 主源码和专项 Checkstyle 通过，配置缓存保存。
日志 `_work/upstream-round8-fixes/furnace-build-smoke-final.log`；
`_work/maid-furnace-input-smoke/run-1796667727635/result.txt=PASS`，
`MAID_FURNACE_INPUT_PASS scenarios=9 checks=38`。

原生菜单 swap / click / Slot.putStack 覆盖 199 进度换物、新输入完整 200 周期、NBT 改名、同物数量合并、
其它槽、末件取空；生产女仆 onLivingUpdate 及直接背包更新覆盖断燃衰退、原生添煤续烧、
NBT 重载及 invalid input / fuel、堵输出在不同燃烧 / ready 分支的区别。
夹具在同一真实服务端 tick 内驱动这些操作，不把显式女仆调用称为自然世界调度或真实 socket。

失败记录：`furnace-build-smoke.log` 首次完整构建后，夹具主人未加入世界，原生所有权解析令菜单拒绝；
已用真实 world spawn 和 EmbeddedChannel 接线。`furnace-build-smoke-retry.log` 则发现目标 Slot 末件移除
不调用空栈 setter。已核对目标 Container / TileEntityFurnace，以及缓存官方 1.20.1 Slot 字节码的
tryRemove→setByPlayer(EMPTY) 路径，熔炉输入槽在实际移空后显式 putStack(null)，部分取出保留进度。
没有通过放松末件断言绕过生产差异。

本片为 JDK 25 精简专用服；客户端同步 / 画面、Java 17 完整 GTNH 未在此新验。
专项不进入生产 JAR，`test` 为 NO-SOURCE；未出现本片实现 API 类查找 ERROR。

## 356. P3：水箱转换容器归还与容量预检

AUD-42：转换先在单件容器副本上计算，完整模拟结果进入女仆可用库存后才改变罐量、插入结果并清专槽。
复用 WirelessMaidInventory 的可用储物格→主手→副手身份，先合并后空槽，排除护甲 / 锁定格并检查黑名单。
已核对目标 FluidContainerRegistry / IFluidContainerItem / ItemFluidContainer 及生产库存 setter。

```powershell
.\gradlew.bat -I scripts/maid-tank-container-smoke.gradle -PtankContainerSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 26s`，37 任务
（19 执行、18 up-to-date），Spotless / 主源码与专项 Checkstyle 通过并保存配置缓存。
日志 `_work/upstream-round8-fixes/tank-build-smoke.log`；
`_work/maid-tank-container-smoke/run-1796667928235/result.txt=PASS`，
`MAID_TANK_CONTAINER_PASS scenarios=13 checks=282`。

原生菜单点击及生产女仆 onLivingUpdate 覆盖注册式水桶双向、注册 / 接口容器满包双向守恒、
主 / 副手各自回退、15→16 空桶堆合并、原生 ItemFluidContainer 部分排空 / 填充及名称 NBT、
结果黑名单、待处理容器 NBT 重载和容量恢复后的重试；满包时逐槽比对全部库存，包含空护甲和锁定格。
主人通过真实 world spawn 可被原生菜单解析，网络为内存通道；显式女仆更新不冒充自然世界调度。

本片保留已有生产 tick 转换 / 失败重试，上游 setter 同步触发不完全相同；
现代 capability 使用目标 1.7.10 流体注册 / 容器接口映射。未新验实际 GTNH 第三方液体容器、
客户端预测 / 画面或 Java 17 完整包；不保证任意第三方容器及库存事件 hook 的行为。
专项不进生产 JAR，`test` 为 NO-SOURCE；未出现本片实现 API 类查找 ERROR。

## 357. P3：保护饰品受伤阶段及附带响应

AUD-43：六类内置保护与扩展 onInjured 在 Forge 受伤、护甲 / 药水减伤和吸收后按解锁槽顺序处理，
仅正实际伤害进入；灵巧布保留攻击阶段，不死饰品保留死亡阶段。防火给予 300 tick 抗火并生成生产灭火实体，
防溺水补回目标原生 300 空气，防魔法清除全部药效，溺水 / 魔法 / 跌落 / 投射物发送对应粒子。
毒伤发生在原生药效迭代内时，延迟至该迭代 finally 后清除，避免修改遍历中的映射。
已核实 EntityLivingBase 的 updatePotionEffects / clearActivePotions、WorldServer 粒子入口和 PacketBuffer。

```powershell
.\gradlew.bat -I scripts/maid-protection-response-smoke.gradle -PprotectionResponseSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 57s`，37 任务
（19 执行、18 up-to-date），Spotless / 主源码与专项 Checkstyle 通过，配置缓存保存。
日志 `_work/upstream-round8-fixes/protection-build-smoke.log`；
`_work/maid-protection-response-smoke/run-1796668262930/result.txt=PASS`，
`MAID_PROTECTION_RESPONSE_PASS checks=124`。

原生 attackEntityFrom 覆盖女仆 / Forge 两层攻击与受伤取消、既有抗火免疫、受击冷却、完全吸收、
内置 / 扩展槽顺序和取消、混合火焰 / 爆炸来源的首匹配槽、最后一点耐久、灵巧布前置，以及其余三类保护。
46 个真实世界 tick 验证自然燃烧触发一次、300 tick 抗火、生产灭火实体实际清除附近牛 / 女仆 / 火块；
持续水下补气后不再每 20 tick 耗耐久，卸下饰品后原生溺水仍伤血；自然毒伤同时清除毒、缓慢和再生，
无迭代失败或重复耗损。内存网络记录并序列化实际 S2APacketParticles，确认 bubble 8 / cloud 20 及取消分支无响应粒子。

1.7.10 没有 LivingDamageEvent，沿用现有 damageEntity 晚期适配；没有最大空气属性，使用原生 300。
原生粒子包向 16 格内玩家发送，分布和速度按目标包参数映射，不保证现代轨迹 / 可见范围完全一致。
本片为 JDK 25 精简专用服；未新验实际 socket、客户端粒子画面或 Java 17 完整 GTNH，
也不等同真人听测。专项不进生产 JAR，`test` 为 NO-SOURCE；未出现本片实现 API 类查找 ERROR。

## 358. P6：最终包验收控制器接线与 Java 17 打包

专用服 write 阶段新增第七轮箭拾取 / 苦力怕避让 / 牛诱导接线，以及第八轮熔炉输入 / 降温、
生产女仆 tick 水桶归还与实际火伤保护响应检查。前者走原生箭 NBT 和正常生物 world spawn，
检查注入任务优先级、重复 join 去重、生产类来自同一正式 JAR；runner 要求两个新增 PASS marker。
不把这些代表性接线检查替代第 350–357 节的完整专项。

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidClientSmoke verifyMaidDedicatedAcceptanceJars --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 33s`，47 任务
（28 执行、19 up-to-date），Spotless 及主源码 / 客户端 / 附属 / 控制器 Checkstyle 通过。
日志 `_work/upstream-round8-fixes/acceptance-package-build.log`；独立附属 5 类、控制器 14 类均不高于
Java 17 major 61，且生产类和附属发现夹具的包边界检查通过。runner PowerShell 语法及 diff 检查通过。
此处仅为完整构建 / 打包证据，尚不声明本次正式 JAR 已在 Java 17 游戏中通过；运行结果后续追加。

## 359. P6：第八轮最终干净构建与固定发布 JAR

生产与验收输入提交 `ceb9d2f`，构建开始时工作区干净；锁定上游仍为 `8a3ac5e9`，未改动 ref。

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle build packageMaidClientSmoke verifyMaidDedicatedAcceptanceJars --console=plain
```

Temurin JDK `25.0.5.1+2`、默认配置缓存：`BUILD SUCCESSFUL in 2m 19s`，43 任务
（25 执行、18 up-to-date），Spotless、主源码及三类验收源 Checkstyle 通过，配置缓存保存。
独立附属 5 类 / 控制器 14 类 Java 17 打包校验再次通过；`test` 为 NO-SOURCE。
日志 `_work/upstream-round8-fixes/final-release-build.log`，产物检查为同目录 `final-release-verification.json`。

- 正式产物：`build/libs/touhou_little_maid-ceb9d2f.jar`，30,474,496 字节。
- SHA-256：`BE64DEF0DD73DFD9EDC49C664EE216E7AE3063DB8C8DD77C8340609538981AF7`。
- 基础层 3249 类均 major ≤52；Multi-Release 的 Java 9 / 11 / 21 / 25 层分别为 2 / 497 / 612 / 4 类，均不高于其层级。
- 清单含 Multi-Release；新生产类、11 公共 / 3 客户端 Mixin 和箭 / 诱导五字段映射存在；无 smoke 类。
- MIT、资产 CC、上游及 vendored 第三方许可 / NOTICE 文件在正式包内，未新增导入上游资产。

后续整包验收固定上述路径和 SHA，测试控制器 / 附属独立放入隔离实例，源包及原世界不改。
首次启动编排误用 PowerShell 脚本之后的旧 LASTEXITCODE，尽管产物 JSON 已 PASS，仍在启动专用服前退出；
改用脚本异常传播后启动，没有重新构建或更换 JAR，也不把该次编排退出计为游戏失败。

## 360. P6：第八轮固定发布包 Java 17 完整专用服双 JVM 回归

使用第 359 节同一正式 JAR / SHA-256，没有重新构建；控制器与独立背包附属单独注入隔离副本。

```powershell
$taskRelease = (Resolve-Path 'build/libs/touhou_little_maid-ceb9d2f.jar').Path
$taskJava17 = '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe'
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable $taskJava17 -JavaMajor 17 -ReleaseJar $taskRelease -SourceServerDirectory '_work/full-pack-smoke/server-2.9.0' -SkipBuild
```

实际 Temurin `17.0.21+9`；隔离实例 `_work/maid-dedicated-acceptance/java17-20261208-024011-874`，
219 个顶层 / 220 个全部 mods JAR。write / read 两个独立 JVM 均以 0 退出，
`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为 PASS，全部 runner 必需 marker 通过，
根日志 `_work/upstream-round8-fixes/java17-dedicated.log` 为 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`。
runner 在两阶段后逐一核对输入 JAR 哈希，正式包仍为第 359 节 SHA；实际 JVM、输入和文件清单见实例 runtime / manifest。
另逐一核对全部 220 个保留 / 注入的运行时 JAR 副本，均与 manifest 一致（`DEDICATED_RUNTIME_COPIES_SHA_PASS count=220`）。

- write 新增 `DEDICATED_UPSTREAM_ROUND7_WIRING_PASS`：原生箭飞行 / 插地 NBT 进入生产拾取入口，
  正常 world spawn 注入苦力怕避让优先级 1 / 牛诱导优先级 3，重复 join 不重复任务，生产类来自正式包。
- `DEDICATED_UPSTREAM_ROUND8_WIRING_PASS`：熔炉换输入归零和断燃降温、生产女仆 tick 的水桶转换 / 容器归还、
  实际火伤触发保护响应及后续抗火免疫；这些代表性接线不代替第 350–357 节完整专项。
- 野餐、七色床染色、NoAI、活动范围、水下 / 食物导航、陆地 evaluator 与 15 例箭保护通过；
  当前行为记录 `nativeEntityUpdates=304`，显式实体更新不冒充全部自然世界调度。
- 独立背包附属发现 / 字段同步、备份轮换 / 损坏索引 / 重启恢复 / 未加载重复 UUID 防护通过；
  read 验证 NoAI 跨 JVM NBT 和同一暮色小鸟 UUID `79bbcbab-2152-44b0-9081-74372132da1a` 的 Anvil 重载。

完整包首次加载 3814 个 BetterQuesting 任务耗时较长；只读线程快照确认等待任务数据读取，
没有因此重启或放松超时。两阶段 stderr 均保留 ForgeModContainer.onAvailable 的
`SEVERE: Could not dispatch event`，未附详细异常堆栈；验收随后完成，不声明完整包零警告 / 零错误。
本轮不验证真实 socket 双人 GUI、全部第三方容器 / 路径 hook、客户端像素或真人听感。

## 361. P6：第八轮固定发布包完整客户端回归

客户端使用第 359 节正式 JAR，Temurin `17.0.21+9`，隔离副本
`_work/maid-full-pack-smoke/visual-1-20261208-025304-977`，manifest 含 243 个顶层 JAR。

首次运行未设置 GALLIUM_DRIVER，实际为 Microsoft Corporation / D3D12 (Microsoft Basic Render Driver)、
OpenGL 4.2 Core / Mesa `26.2.6 (git-a44c011e2d)`；完整加载后、进入验收世界前以 `-2147024809` 退出，
没有 PASS、截图或 Java 崩溃报告，不计为通过，也不据此断定唯一根因。
根日志 `_work/upstream-round8-fixes/java17-client-visual.log`，运行日志、参数、runtime / manifest 已复制到
`_work/upstream-round8-fixes/client-first-failure/`。后续在同一隔离副本显式设置 GALLIUM_DRIVER=llvmpipe 重试，
不重新构建或更换正式 JAR。

llvmpipe 首次重试实际为 Mesa / llvmpipe (LLVM 23.1.4, 256 bits)、OpenGL 4.6 Core。
成功进入世界并通过祭坛 / 背包检查，但 `worldTicks=157 guiPhase=0` 的客户端实体同步断言失败，
没有 PASS；runner 正确拒绝该次退出码 0 的失败。日志及输入已另存
`_work/upstream-round8-fixes/client-sync-failure/`，根日志为 `java17-client-visual-retry.log`。

核对原生 EntityTrackerEntry：发送实体取决于玩家开始观看区块，服务端固定推进 50 tick 不证明客户端已收到实体。
夹具新增最多 1200 个客户端 tick 的有界等待，记录双方位置、维度、区块观看状态及原 ID / UUID；
服务端目标必须持续存活、保持身份且在注册的 80 格追踪范围内，客户端收到后核对相同 UUID。
不重新生成或注入客户端女仆，原装备 / GUI 断言继续保留；等待后结果仍以实际重跑为准。

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle spotlessApply build packageMaidClientSmoke --console=plain
```

夹具变更后的 Temurin JDK `25.0.5.1+2` 完整构建 `BUILD SUCCESSFUL in 3m 40s`，
38 任务（20 执行、18 up-to-date），主源码 / 客户端 Checkstyle 与 Spotless 通过，配置缓存保存。
日志 `_work/upstream-round8-fixes/client-sync-build.log`，新客户端控制器 SHA-256
`408CB420F4B15D36221EC41A4D9593D4FBA91D0215E47F63A782BFEC074C0A05`。
本次构建产物没有替换固定生产输入，后续仍显式选择第 359 节 `ceb9d2f` JAR / SHA。

同步等待后的实际运行中，区块观看状态由 false 变为 true，原女仆 UUID / 装备同步及
`MAID_GECKO_KEYFRAME_PASS sounds=8 particles=4` 通过；随后在 `worldTicks=989 guiPhase=1`
失败，根因为定位骨骼夹具仍反射旧三参数 `RenderMaid#renderBone`，抛出 NoSuchMethodException。
该次仍无 PASS，日志 / runtime / manifest 另存 `_work/upstream-round8-fixes/client-locator-signature-failure/`，
根日志 `java17-client-visual-sync.log`。不能把同步通过外推为整次客户端通过。

夹具改为反射当前五参数入口，传入真实 `BoneMatrixStack` 与不透明 `bodyAlpha=1.0F`；
保留原 GL 父矩阵、真实 Forge 物品渲染回调、父子位移、隐藏和矩阵恢复断言。
没有改动生产渲染器或重算坐标替代实际渲染。再次执行上面完整构建 / 打包命令，
`BUILD SUCCESSFUL in 20s`，38 任务（6 执行、32 up-to-date），Spotless / Checkstyle 通过，配置缓存保存。
日志 `_work/upstream-round8-fixes/client-locator-build.log`；新控制器 SHA-256 为
`DD07A4992A70D0AE1872994826E79ED05CB5A80C1BB1F411E8AD82799B51EE91`，生产输入继续固定不变。

最终重跑保持同一隔离副本、Java 17、Mesa 原生目录及既有 mesa-only agent；调用时临时设置
`GALLIUM_DRIVER=llvmpipe`，结束后恢复原环境值：

```powershell
.\scripts\run-maid-full-pack-smoke.ps1 -CachedArguments '_work/full-pack-smoke/launch-242.args' -SourceGameDirectory '_work/full-pack-smoke/game' -JavaExecutable '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe' -ProductionJar 'build/libs/touhou_little_maid-ceb9d2f.jar' -Mode visual -MaidCount 1 -SkipBuild -ReuseDirectory '_work/maid-full-pack-smoke/visual-1-20261208-025304-977' -NativeLibraryDirectory 'D:/Projects/GTNH-Lite/work/toolchains/mesa26-mingw/x64' -JvmArgument @('-Djava.awt.headless=true','-javaagent:D:/Projects/TouhouLittleMaid-GTNH/_work/full-pack-smoke/mesa-only-agent-java17.jar=D:/Projects/GTNH-Lite/work/toolchains/mesa26-mingw/x64/opengl32.dll')
```

游戏及 runner 均以 0 退出，新 `result.txt=PASS`、`MAID_CLIENT_COMPLETE_PASS mode=visual` 与
`MAID_FULL_PACK_RUNNER_PASS count=1` 齐全，无 `MAID_CLIENT_FAIL`。根日志
`_work/upstream-round8-fixes/java17-client-visual-locator.log`；本次独立归档位于隔离实例
`runs/20261208-033828-960/count-1/`，包含 stdout / stderr、参数、runtime、manifest、graphics 和截图。
实际日志确认 Mesa / llvmpipe（LLVM 23.1.4, 256 bits）、OpenGL 4.6 Core / Mesa 26.2.6，
Angelica 采用该验收配置的 DIRECT 模式；不把软件渲染结果外推到所有显卡 / 渲染配置。

- 祭坛与背包装卸、原实体同 UUID / 装备同步、Gecko 关键帧（声音事件 8 / 粒子 4）通过。
- 定位矩阵 15 例、7 种背包、背部物品平移 / 隐藏和真实 Et Futurum 旗帜两色 / 图案通过。
- 此隔离实例实际加载的 254 个模型 ID、其中 252 个头部适配检查和 16 页附件图集通过；
  此为运行时加载数量，不改写锁定上游的 234 个模型目录清点。
- GuiMaid、GuiMaidConfig、GuiMaidSkin、GuiMaidSound 四页打开检查通过。
- 已实际查看归档内全部 21 张截图：四种 GUI、音效页重复末帧，以及 `attachments-0.png` 至 `15.png`。
  模型缩略图与附件可见；图集大尺寸模型 / 自带装饰会跨格，不据此宣称所有模型装饰与装备无相交。
  末帧仍为音效页，没有把它当作额外的世界截图或真实音频试听。

运行后逐一核对 manifest 内全部 243 个运行时 JAR 副本、241 个保留源 JAR、固定生产包和独立控制器 SHA，
全部一致；核对结果 `_work/upstream-round8-fixes/client-final-verification.json=PASS`。
正式包仍为第 359 节 SHA，控制器仍为上面的 DD07…EE91，源实例和原世界未改。

最终运行仍记录 Forge loadComplete 的 `SEVERE: Could not dispatch event` 和 145 missing / 0 broken textures。
早先首跑另有 AE2 导出中的 `wireFineLumiium` 缺项 / CircuitComponentFakeItem 异常；
最终重跑的 AE2 使用既有 CSV 缓存并跳过导出，不能说该问题已修复。
相关异常未见女仆调用栈，不能把本次通过描述为完整包零错误。
OpenAL 不能打开默认输出设备，实际进入 Silent Mode；关键帧声音事件检查不等同真人听测。
本轮未覆盖系统 IME、真实 socket 双人 GUI、全部第三方容器 / 路径 hook、大量同屏性能或全系统逐方法等价。

## 362. P4 / P6：系统 IME 原生工具预检及本轮边界

本轮早先的 Windows 原生工具 `list_apps` 成功返回应用清单，当时没有游戏窗口；仅证明该次 helper 可用，
没有执行中文组合、候选选择或焦点切换。随后完整客户端加载期间重新检查，node 会话先因闲置重置；
重新初始化后 `list_apps` 超时，按 computer-use skill 等待并重试一次仍超时，再显式重置、初始化后第三次仍返回
`computer-use request timed out: list_apps`。没有取得唯一目标窗口，因此未发送任何游戏键盘 / 鼠标输入。

该结果既不把历史工具失败永久外推到当前环境，也不把一次枚举成功标为 IME 通过。
系统输入法组合 / 候选 / 焦点切换仍须单独验收；整段 Unicode / SDL 文本注入不能替代真实输入法操作。

## 363. P6：第七、八轮对齐收尾核对

锁定参考仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，只读参考工作区干净。
本轮确认的 AUD-34–40 及接续 AUD-41–43 均已分片修复、完整构建并提交；
第 350–357 节记录目标 API、正常调用链、原生专项及各自边界，未用最终包的代表检查替代这些专项。
最终生产输入为干净 `ceb9d2f` 构建，发布结构 / 字节码 / 许可见第 359 节，
同一 SHA 的 Java 17 完整 GTNH 专用服双 JVM 和客户端结果见第 360–361 节。
后续夹具两次修正只改变独立 smoke JAR，均重新完整构建，生产代码和固定发布输入没有变化。

`PLAN.md` / `PORTING_TODO.md` 当前条目按上述证据更新，历史专项的“当时未验完整包”范围保留。
已确认的既定范围实现差距 AUD-01–43 均有完成记录；本次收尾表示所列范围与回归完成，
不声明锁定上游与本端全系统等价，也不把缺失现代模组集成或用户放弃功能重新纳入。
大量活动女仆性能仍为已知限制，系统 IME 和真人听测保留未完成状态；第 362 节记录本轮工具障碍。
文档收尾的 `git diff --check` 通过，四份计划 / 审计 / 待办 / 验收文档共 11 个本地 Markdown 链接均存在；
最后仅修改文档，按 `AGENTS.md` 不再为此重复运行 Gradle 或游戏。

## 364. P3：御币与女仆信标的默认攻速（AUD-44）

基线 `133a1ea`，独立分支 `codex/upstream-round9`；JDK 为 Temurin `25.0.5.1+2`。
上游 `ItemHakureiGohei` / `ItemMaidBeacon` 的主手攻速修饰符分别为 `-2` / `-3.2F`，
目标继续由生产 `EntityMaid#getMeleeAttackCooldownTicks` 消费字符串属性。
1.7.10 原生 `BaseAttributeMap` 跳过未注册属性，不强行添加现代玩家攻击机制。

```powershell
.\gradlew.bat spotlessApply build --console=plain
.\gradlew.bat -I scripts/maid-attack-speed-smoke.gradle -PattackSpeedSmokeNativeJdk=true runServer --console=plain
```

独立工作树首次完整构建 `BUILD SUCCESSFUL in 8m 22s`，41 任务全部执行，
Spotless / Checkstyle 通过、配置缓存保存。专项 `BUILD SUCCESSFUL in 1m 3s`，
`_work/maid-attack-speed-smoke/run-1796710728557/result.txt=PASS`，
`MAID_ATTACK_SPEED_PASS cases=24 nativeAttributeOracle=true registeredExtensionItem=true productionCooldown=true`。
日志为工作树 `_work/upstream-round9-fixes/attack-speed-build.log` / `attack-speed-smoke.log`。

原有 12 例属性运算保留；两种御币及女仆信标各覆盖真实注册物品主手、NBT 往返、副手隔离和换回铁剑，
生产入口返回 10 / 10 / 25 tick，攻击伤害修饰符保持 `+4` / `+4` / `+3`。
补中英文原生属性提示，避免显示未翻译的 `attribute.name.generic.attackSpeed`。
专项覆盖原生物品回调到生产冷却计算，不把它称为本轮自然战斗 AI 或 Java 17 整包验收。
NativeJdk 选项沿用历史 source / target 8 适配，不作为 Java 8 运行证明。

共享主目录早先尝试 `spotlessApply build runServer` 时，构建任务完成，但启动读取开发 JAR
报 `ZipException: zip END header not found` / `MissingModsException`，没有 PASS；
第二次构建遇到 `compileJava` 输出目录 `client/resource` 的 `NoSuchFileException`。
当时存在另一会话并发修改和构建 Cloth Config，因此隔离工作树后串行执行上面两条命令。
共享目录失败日志保留在 `D:/Projects/TouhouLittleMaid-GTNH/_work/upstream-round9-fixes/`；
没有禁用配置缓存，也没有将失败计为通过。

## 365. P5：女仆死亡翻转与名称倒置（AUD-45）

`RenderMaid#renderAppearance` 用 1.7.10 已有的 `RendererLivingEntity#rotateCorpse`
替换单独 Y 旋转；父类仍只消费已插值一次的 bodyYaw，随后继续执行原有抱起 / 游泳 / 模型缩放。
对应上游 legacy `EntityMaidRenderer#setupRotations` 和 Gecko `GeoReplacedEntityRenderer#setupRotations`
的先调用父类规则。未改 vendored Gecko、模型、动画或资源。

```powershell
.\gradlew.bat -I scripts/maid-rotation-smoke.gradle spotlessApply build compileMaidRotationRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-rotation-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PmaidRotationDir=_work/upstream-round9-fixes/rotation-client runClient --console=plain
```

Temurin JDK `25.0.5.1+2`，完整构建 `BUILD SUCCESSFUL in 2m 23s`，
36 任务（18 执行、18 up-to-date）；主源码和专项 Checkstyle、Spotless 通过。
客户端 `BUILD SUCCESSFUL in 2m 5s`，配置缓存均保存，独立目录 `rotation-client/result.txt=PASS`。
日志为工作树 `_work/upstream-round9-fixes/rotation-build.log` / `rotation-client.log`。

`MAID_ROTATION_PASS checks=782 models=legacy/gecko productionBridge=true`：
使用真实注册渲染器的 Entity bridge，分别对 `geckolib:winefox` 和
`touhou_little_maid:hakurei_reimu` 验证正常姿态、死亡初段 / partial tick / 90 度封顶、
Dinnerbone、带格式 Grumm、死亡优先、名称大小写、跨 180 度 bodyYaw 插值及调用者矩阵恢复。
每模型十次模型空间探针，实际 FBO 有非空像素，死亡 / 倒置与正常图像不同，未以计算矩阵替代生产渲染。
已逐一查看 `rotation-client/screenshots/` 的六张正常 / 横倒 / 倒置图，两条模型管线均符合预期。

图形实际为 Mesa / llvmpipe（LLVM 23.1.4，256 bits）、OpenGL 4.6 Core / Mesa 26.2.6，
Angelica DIRECT；不外推到所有显卡、全部模型或 Java 17 整包。日志仍有 NEI untranslator、
三张缺失纹理及 CTM 配置诊断，未声明客户端零错误。OpenAL 默认设备不可用并进入 Silent Mode，
本片不涉及听测。

## 366. P2 / P5：零食柜遮挡与首末开关音效（AUD-46 / AUD-47）

`BlockSnackCabinet` 覆写 `isOpaqueCube` / `renderAsNormalBlock` 返回 false；
原生 `Block` 构造动态调用前者，因此内部 opaque / lightOpacity 从构造起为 false / 0。
`TileEntitySnackCabinet` 在服务端首个 `openInventory`、末个 `closeInventory` 播声，
每 5 tick 按附近玩家当前真实 `ContainerChest` 的下层库存身份校正计数，额外关闭不会计为负数。
IInventory 没有玩家参数，保留原生容器构造先 open、随后赋 `player.openContainer` 的顺序。

现代原版木桶音频不在锁定上游随附资源内。沿用 1.7.10 原版 `random.chestopen` /
`random.chestclosed` 作为音色适配，保留朝向前侧半格声源、音量 0.5、音高 0.8–0.9；
不复制现代 Minecraft 音频，不依赖 Et Futurum 的外部 AssetDirector 下载器。
目标 metadata 仍按既有放置 / 存档映射，没有改动方块朝向或库存格式。

```powershell
.\gradlew.bat -I scripts/maid-snack-cabinet-smoke.gradle spotlessApply build compileMaidSnackCabinetRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-snack-cabinet-smoke.gradle -PsnackCabinetDir=_work/upstream-round9-fixes/cabinet-server runServer --console=plain
.\gradlew.bat -I scripts/maid-snack-cabinet-client-smoke.gradle spotlessApply build compileMaidSnackCabinetClientRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-snack-cabinet-client-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PsnackCabinetClientDir=_work/upstream-round9-fixes/cabinet-client runClient --console=plain
```

Temurin `25.0.5.1+2`：完整构建 `BUILD SUCCESSFUL in 2m 22s`，36 任务（18 执行、18 up-to-date）；
服务端专项 `BUILD SUCCESSFUL in 1m 26s`，`cabinet-server/result.txt=PASS`、
`MAID_SNACK_CABINET_PASS checks=120`。加入客户端夹具后再次完整构建 `BUILD SUCCESSFUL in 15s`，
客户端 `BUILD SUCCESSFUL in 1m 37s`，`cabinet-client/result.txt=PASS`、
`MAID_SNACK_CABINET_CLIENT_PASS checks=112`。Spotless / 主源码及对应专项 Checkstyle 通过，
所有调用均保存配置缓存。工作树 `_work/upstream-round9-fixes/` 内保存
`cabinet-build.log`、`cabinet-server.log`、`cabinet-client-build.log`、`cabinet-client.log`。

- 服务端通过生产方块交互、生产 `MaidGuiHandler` 和真实 `ContainerChest` 打开容器；
  测试玩家覆写 `openGui` 接入同一服务端 handler，没有发送真实 GUI 网络包。
  IWorldAccess 捕获四放置朝向的声音坐标 / 音量 / 音高、多查看者首末转换、
  异常丢失关闭回调、世界移除后的自然 tile tick 校正，以及 NBT / 无效 TE 行为。
- 客户端在真实 WorldClient 等待玩家所在 Chunk 完成加载后放置临时探针。
  四 metadata × 六邻面均由 `Blocks.stone#shouldSideBeRendered` 返回 true，
  将邻接目标换为不透明石块后 24 项负对照均返回 false；最后恢复七格。
  这验证原生面剔除决策，不声称本片完成像素截图比较。

图形为 Mesa / llvmpipe、OpenGL 4.6 Core / Mesa 26.2.6，Angelica DIRECT。
客户端仍记录 NEI / CTM / 缺失纹理诊断、OpenAL Silent Mode，退出日志末尾另有
`Exception in thread "Client Shutdown Thread"` 无后续堆栈；游戏及 runner 退出码均为 0，PASS 文件已核对，
不据此声明客户端零异常。服务端声音事件不是实际 socket 投递或真人听测，未重跑 Java 17 完整 GTNH。

本片生产产物为 `build/libs/touhou_little_maid-e80f681-codex-upstream-round9+e80f681a58-dirty.jar`，
30,476,482 字节，SHA-256 `A0AB35BC918C350301CF1489F25CAC5810F874548BA1593DAC125D89E7450D6A`。
归档检查确认 smoke 类为零、许可目录含 16 项；结果存于 `jar-verification.json`。
文件名保留构建时 HEAD / dirty 状态，没有把历史固定发布包的整包验收沿用到此 SHA。

## 367. P4：Cloth Config 保存失败、列表类型与 YAML 往返

2026-12-08 使用 JDK 25 分片修复并完整构建。可复验的纯 JVM 回归源码位于
`src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/`，由独立 source set 编译，
不进入生产 JAR。最终命令：

```powershell
.\gradlew.bat -I scripts/cloth-config-smoke.gradle spotlessApply build clothConfigSmoke
```

命令成功，保持 configuration cache 启用并保存缓存；未使用 `--no-configuration-cache`。
日志为 `_work/cloth-audit/final-build-smoke-retry.log`。此前首轮新增测试缺少 `ConfigBuilder`
导入而未通过编译，补齐后重跑最终命令，通过以下四组回归：

- `ForgeConfigSaverSmoke`：普通 `.cfg` 的 UTF-8 / UTF-16LE 输出与原 Forge 逐字节一致；
  版本、注释、显式属性顺序及嵌套分类保留。两个 `global.cfg` 分区中只改一个，另一分区值不丢失。
  写入中途异常、DOS 只读文件及符号链接目标的失败 / 恢复 / 重试均通过；本机实际创建了符号链接，
  通过标记包含 `FORGE_CONFIG_SYMLINK_PASS` 和 `FORGE_CONFIG_SAVER_PASS`。
- `ClothSaveGuiSmoke`：通过真实 `AutoConfig.getConfigScreen()` 和默认 provider 生成页面，
  调用实际 `ClothConfigScreen.save()`。故障保存保持页面、错误提示与编辑草稿，恢复实际配置原值；
  实际确认放弃后重开读取原值。确认页保存失败返回编辑页，恢复后重试成功返回父界面。
  子分类内先写值再抛错的回调可回滚，未执行的回调不被调用。另验证启动 / 普通保存容错与
  严格保存的异常 / 监听器取消反馈，标记 `CLOTH_SAVE_GUI_PASS`。
- `ClothAutoConfigListSmoke`：20 种具体 / 抽象 / 接口 / 自定义列表及基本 / 装箱数组字段，
  覆盖继承泛型、私有构造器、草稿隔离、编辑、增删、重排、无效输入、重置及真实回调保存类型。
  通过标记 `CLOTH_AUTOCONFIG_LIST_PASS fields=20 checks=306`。
- `ClothYamlSmoke`：使用真实 FML 配置目录访问和生产序列化器，验证明确嵌套对象、
  `Object` / 接口默认子类型及列表 / 映射中的对象往返，兼容旧根标签；未知应用类和 JDK 类标签
  被拒绝，未知类构造器未执行。未知运行子类型保存失败时保留旧文件并清理临时文件，
  测试结束恢复 FML 单例。通过标记 `CLOTH_YAML_SMOKE_PASS`。

这些检查不创建游戏窗口。GUI 测试以隔离的 Minecraft 替身提供切屏行为，执行真实页面的保存、
取消与确认逻辑，不替代游戏内渲染、鼠标键盘或输入法验收。基础列表 / 装箱数组编辑器要求非空元素；
不可构造的自定义列表会显式保存失败。YAML 类型策略仅信任默认配置中的子类型，任意运行子类型
需显式配置自定义 `Yaml`。自定义扩展条目的保存副作用由其 `rollbackSave()` 负责恢复。

## 368. P3 / P4：睡眠开页限制与开页清导航（AUD-49 / AUD-50）

基线 `b69fb46`，Temurin JDK `25.0.5.1+2`。`EntityMaid#openMaidGui` 的两个重载共用睡眠判断、
当前背包 / 饰品槽参数和开页前清路；翻页及任务页重建调用该入口，避免其它页面绕过限制。
对应上游 `entity/passive/EntityMaid#openMaidGui`、`network/message/OpenMaidGuiMessage`
与 `network/message/MaidTaskMessage`，沿用原有归属 / 距离检查和已打开任务页才重建的条件。

```powershell
.\gradlew.bat -I scripts/maid-task-page-smoke.gradle -PtaskPageSmokeNativeJdk=true spotlessApply build compileMaidTaskPageRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-task-page-smoke.gradle -PtaskPageSmokeNativeJdk=true runServer --console=plain
```

初次完整构建通过（3m 26s）；静态复核发现夹具 `setPath` 对同坐标路径保留旧实例时返回新实例会误判，
已返回原生导航器实际路径，并补充睡眠中的任务页重建分支。最终完整构建
`BUILD SUCCESSFUL in 1m 37s`，36 任务（6 执行、30 up-to-date）；Spotless、主源码和专项 Checkstyle 通过。
专用服 `BUILD SUCCESSFUL in 1m 7s`，`_work/maid-task-page-smoke/run-1796724519204/result.txt=PASS`，
标记 `MAID_TASK_PAGE_PASS checks=69 nativeContainers=true decodedPacket=true directServerApply=true sleepGate=true openStopsPath=true`。
日志为 `_work/upstream-round10-fixes/gui-build.log` / `gui-server.log`，全部调用保留配置缓存。

原生 `EntityPlayerMP#interactWith` 到生产女仆入口验证清醒主界面、已装备炉背包的 MAIN / BACKPACK、
饰品 / 任务 / 配置页；开页前即 `noPath`，非法页签保留路径。实际 `EntitySit.MAID_BED` 骑乘报告睡眠，
此时主人空手交互、各翻页、直接开页及已有任务页重建均不开新页；原库存、容器和导航保留。
任务修改本身继续有效，潜行交互仍可离床，随后正常打开炉背包。既有任务切换页保留 / 重建断言继续通过。

测试玩家的 `openGui` 覆写调用真实 `MaidGuiHandler` 创建容器，未发送实际 GUI socket 包；
床座由夹具建立，未以此声明自然 AI 寻床过程或客户端画面新验。只检查开页瞬间清路，不要求后续 AI 冻结。
本片为 JDK 25 精简专用服；Java 17 完整 GTNH 结果另行记录。

## 369. P2 / P5：坐垫物品模型名称（AUD-51）

对应上游 `item/ItemChair#getName`。生产提交 `472d600` 通过公共代理隔离客户端模型元数据，
客户端按模型显示本地化前缀及名称，专用服 / 未知模型回退原物品名；原生自定义名称仍优先。
独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-round10-chair/TouhouLittleMaid-GTNH`，
Temurin JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle spotlessApply build compileMaidChairAlignmentRegressionJava
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PchairAlignmentDir=_work/chair-alignment/names-client-final runClient
```

分片完整构建 `BUILD SUCCESSFUL in 9m 48s`，43 任务（42 执行、1 up-to-date），
Spotless / 主源码及专项 Checkstyle 通过。客户端 `BUILD SUCCESSFUL in 3m 59s`，
`MAID_CHAIR_ALIGNMENT_PASS checks=103 names=true creativeSearch=true`，
`_work/chair-alignment/names-client-final/result.txt=PASS`；日志 `names-build.log`、
`names-client-final.log` 位于该工作树 `_work/chair-alignment/`。所有调用保留配置缓存。

在真实 Minecraft 客户端检查 en_US / zh_CN、三个内置模型、本地扩展模型的字面名称、
缺失模型回退、铁砧自定义名和 NBT 不变；通过真实创造搜索页面读取物品 tooltip 并筛选。
103 包括夹具引导检查，不等同于 103 个独立名称场景；没有名称像素截图。
Hodgepodge 默认禁用原生创造搜索，前两次 `names-client.log` / `names-client-retry.log` 因此失败；
专项脚本仅在隔离目录设置 `removeCreativeSearchTab=false` 后通过，未修改用户配置。
图形为 Angelica DIRECT / Mesa llvmpipe；不将名称查询检查扩展为原生无 Angelica 的画面验收。

合入主目录后再次执行：

```powershell
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle spotlessApply build compileMaidChairAlignmentRegressionJava --console=plain
```

`BUILD SUCCESSFUL in 2m 59s`，36 任务（18 执行、18 up-to-date），
日志 `_work/upstream-round10-fixes/chair-name-merged-build.log`；包含最终诊断输出的 Spotless 重排。
Java 17 完整 GTNH 专用服名称回退另由最终整包验收记录。

## 370. P5：坐垫显示器真实碰撞箱（AUD-52）

对应上游 `client/renderer/entity/EntityChairRenderer#renderHitBox`，合入生产提交 `11e49e4`。
潜行且主手持坐垫显示器时隐藏模型，以目标原生 `RenderGlobal.drawOutlinedBoundingBox` 绘制真实红色 AABB；
独立预览保持模型，框不乘坐高、模型缩放或实体 yaw，GL 状态在 finally 恢复。
第 369 节独立椅子工作树使用 Temurin JDK `25.0.5.1+2`，所有命令保留配置缓存：

```powershell
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle spotlessApply build compileMaidChairAlignmentRegressionJava
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PchairAlignmentMode=hitbox -PchairAlignmentDir=_work/chair-alignment/hitbox-native-final runClient
.\gradlew.bat -I scripts/maid-chair-alignment-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PchairAlignmentMode=hitbox -PchairAlignmentDir=_work/chair-alignment/hitbox-angelica runClient
```

生产实现首次完整构建通过（1m 32s，36 任务）；最终夹具修正后完整构建
`BUILD SUCCESSFUL in 23s`，36 任务（5 执行、31 up-to-date），主源码及专项 Checkstyle / Spotless 通过。
日志 `_work/chair-alignment/hitbox-build-final.log`、`hitbox-build-occlusion-fix.log`。
原生客户端 `BUILD SUCCESSFUL in 1m 58s`，Angelica `BUILD SUCCESSFUL in 2m 2s`，
各 19 任务（1 执行、18 up-to-date），各有 `MAID_CHAIR_ALIGNMENT_PASS checks=125 mode=hitbox`。
对应目录 `hitbox-native-final` / `hitbox-angelica` 的 `result.txt=PASS`，同名日志均保留。

检查通过实际注册渲染器覆盖 legacy 坐垫、真实 Gecko 模型及缺失模型回退，
普通 / 仅持显示器 / 潜行普通物品 / 潜行持显示器的分支、独立预览、非零世界坐标、
非对称实际 AABB 的 X / Y / Z 范围、座高与 yaw 独立性、前景深度遮挡以及 GL 状态恢复。
两后端各八张截图已逐格查看，`screenshots/` 及 `montage.png` 保留于各运行目录；
真实 Gecko 模型在固定测试窗口内顶部被裁，不将该截图作为完整模型取景验收。
两条图形路径均为 Mesa llvmpipe，Angelica `2.2.43` 使用 DIRECT，不外推到其它驱动 / 设置。

失败历史：`hitbox-build.log` 的夹具曾直接赋值原生 final `boundingBox`，改用原生 `setBounds`；
首跑 `hitbox-native.log`（1m 57s）中深度遮挡 quad 继承了状态检查的高 alpha 门槛，未写入深度。
只为遮挡 quad 显式关闭纹理 / alpha 测试后重跑通过，生产代码未因该失败修改。
历史“座位高度标记”仍是当时的验收记录，不等同于本次真实碰撞箱实现。

合入主目录后以相同完整构建 / 专项编译命令再次通过：2m 15s，36 任务（19 执行、17 up-to-date），
日志 `_work/upstream-round10-fixes/chair-hitbox-merged-build.log`；主源码、专项 Checkstyle 和 Spotless 通过。

## 371. P5：女仆持物与背部物品分层染色（AUD-48）

对应上游 `client/renderer/entity/geckolayer/GeckoLayerMaidHeld` / `GeckoLayerMaidBackItem`。
目标 1.7.10 `ItemRenderer` 每次只绘制传入 pass，调用者需按原生 `RenderBiped` 契约循环并设置颜色。
`RenderMaid#renderEquippedItem` 共用该流程；Forge 自定义完整模型只调用一次，
既有 `HeldModelItemRenderer#renderInMaidHand` 专用入口保留，并在 finally 恢复 GL 属性。
分片提交 `85a5f1f`，合入主目录为 `8da61f9`；独立工作树
`C:/Users/zhou2008/.codex/worktrees/upstream-round10-render/TouhouLittleMaid-GTNH`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -I scripts/maid-item-pass-smoke.gradle spotlessApply build compileMaidItemPassRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-item-pass-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PmaidItemPassDir=_work/item-pass-evidence/native-settled runClient --console=plain
.\gradlew.bat -I scripts/maid-item-pass-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PmaidItemPassDir=_work/item-pass-evidence/angelica-final runClient --console=plain
```

最终分片完整构建 `BUILD SUCCESSFUL in 14s`，36 任务（4 执行、32 up-to-date）；
主源码 / 专项 Checkstyle 和 Spotless 通过，日志 `_work/item-pass-evidence/build-settled.log`。
原生客户端成功 1m 53s，19 任务（2 执行、17 up-to-date）；Angelica 成功 1m 52s，
19 任务（1 执行、18 up-to-date）。
两目录 `native-settled` / `angelica-final` 的 `result.txt=PASS`，同名日志标记分别为
`MAID_ITEM_PASS_PASS checks=933` / `checks=931`，并带有
`productionRegistration=true potion/leather/threePass=true main/off/back=true nativePixels=true customOnce=true heldModelPath=true glState=true`。
检查数包含启动 tick 和每帧检查，差异来自启动时序，不代表独立场景数量不同；所有调用保留配置缓存。

真实客户端使用注册的生产 `RenderMaid`，原生 `ItemRenderer` 记录器仍实际绘制每层：
水瓶、染色皮甲和三层图标覆盖主 / 副手，皮甲和三层图标另覆盖背部展示，共八组；
逐层调用次数、顺序和 RGB 符合原生 API，最终帧缓冲与原生 `RenderBiped` 调用契约逐字节相同。
背部药水仍受既有耐久物品展示条件限制，没有为测试放宽生产条件。
三层声明的 Forge 完整 renderer 在三槽各执行一次；真实 Winefox 和孤立定位点模型均验证两手御币专用绘制。
颜色、blend / lighting / cull 开关、混合函数、深度、alpha 测试及纹理绑定恢复断言通过，矩阵栈平衡且无 GL 错误。
两轮 `screenshots/` 各 14 张图片均已逐张查看，包括八张普通物品和两手空模型 / 御币 / 孤立御币。

图形均为 Mesa `26.2.6` / llvmpipe；原生 OpenGL 4.6 Compatibility，Angelica `2.2.43` 为 4.6 Core / DIRECT。
早期夹具使用带时间变化 glint 的药水，严格像素比较不稳定，后改原生水瓶；
御币继承 bow use action，默认持弓动画先隐藏主手定位点，再于 1.0–1.25 秒逐渐展开；
原先只推进 20 tick 恰停在 1.0 秒零缩放边界。
夹具改为独立实体、自然推进至 40 tick，并断言定位点已显示后保留原像素门槛，未改动生产御币模型入口。
早期 `native5.log` 未预载 Mesa 26，实际为 Mesa 24.1.0 / OpenGL 4.5，发生 FFP shader 链接失败；
与最终环境有多项差别，没有单独确认 DIRECT 为失败根因。失败和诊断日志仍保留于该工作树 `_work/item-pass-evidence/`。
两后端日志均有 OpenAL 设备初始化失败和 Silent Mode，真人听测仍未完成；
Angelica 日志在 PASS / Gradle 成功后另有一行 `Exception in thread "Client Shutdown Thread"`，
没有异常类型 / 堆栈，保留为退出阶段日志限制，不将其描述为无警告运行或已定位根因。
这些专项通过构造库存和模型状态验证实际绘制，不替代所有第三方物品 / 驱动或真实 GUI 配装流程验收。

## 372. P6：第十轮最终干净构建与固定发布 JAR

生产输入为干净提交 `8da61f9f6699c8e4b82010f638c298c58208e040`，锁定上游仍为 `8a3ac5e9`。
合入 AUD-48 后以 Temurin JDK `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle -I scripts/maid-item-pass-smoke.gradle -PdedicatedNativeJdk=true -PclientSmokeNativeJdk=true spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke compileMaidItemPassRegressionJava --console=plain
```

`BUILD SUCCESSFUL in 3m 9s`，49 任务（30 执行、19 up-to-date），配置缓存保存；
主源码、物品专项、客户端控制器及专用服控制器 / 附属的 Checkstyle 和 Spotless 全部通过，构建后工作区干净。
日志 `_work/upstream-round10-fixes/final-build.log`。专用服控制器 14 类、独立附属 5 类均通过 major ≤61 检查。
`NativeJdk` 两参数只调整测试控制器的编译方式，不代表 Java 17 API 静态验证，正式包实际运行另记。

固定正式包 `build/libs/touhou_little_maid-8da61f9.jar`，30,497,511 字节，SHA-256：
`959C7266708CA2E816A4CF7701524AE8D3A0D036AA54E0354BE2F8C11E88426F`。
本地 `_work/upstream-round10-fixes/verify-final-jar.ps1` 完整读取全部 6,817 个 ZIP 条目、
70,115,639 字节展开内容，确认无重名、无 smoke / `_work` / `ref` 内容，17 个关键类 / 元数据 / 许可条目存在。
4,368 个 class 均有正确文件头，无 preview 字节码；基线不超过 Java 8，`Multi-Release: true`。
按 Java 17 / 21 / 25 选择各 3,250 类后的最高 major 分别为 55 / 65 / 69，均不超过对应运行时；
其中包含 Java 9、11、21 和 25 的合法覆盖。该次结果另存
`_work/upstream-round10-fixes/jar-8da61f9-check.json=PASS`，避免后续固定包检查覆盖历史记录。
此为归档结构 / 字节码选择检查，Java 21 / 25 不据此视为完整整包新验。

## 373. P2 / P4：完整专用服发现炉背包客户端 API 调用（AUD-53）

第 372 节固定 JAR 首次 Java 17 完整专用服执行：

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe' -JavaMajor 17 -ReleaseJar 'build/libs/touhou_little_maid-8da61f9.jar' -SourceServerDirectory '_work/full-pack-smoke/server-2.9.0' -SkipBuild
```

运行目录 `_work/maid-dedicated-acceptance/java17-20261208-193126-670`，Temurin `17.0.21+9`，
219 顶层 / 220 递归模组目录 JAR；根日志 `_work/upstream-round10-fixes/java17-dedicated-final.log`。
write 已通过原有存档 / 备份和 ROUND7 / ROUND8 生产接线检查，但 ROUND10 的普通主人交互打开炉背包时失败：
`NoSuchMethodError: int BackpackFurnace.func_145953_d(int)`，调用点为 `MaidBackpackContainer.java:193`。
控制器打印 `DEDICATED_ACCEPTANCE_FAIL phase=write stage=2`；runner 退出 1，write 没有 PASS，read 未启动。
失败前后 221 个源输入 / 220 个运行副本 SHA 均一致；失败摘要
`_work/upstream-round10-fixes/java17-dedicated-failed-summary.json`。

核对原生源码及最终字节码后确认：两个缩放方法都标为 `@SideOnly(Side.CLIENT)`，
专用服原生类没有 `func_145953_d` / `func_145955_e`，不属于自定义 `IBackpackData#getField` 名称冲突。
未燃烧使第一处分支被绕过，烹饪进度先失败；燃烧进度调用也一并修复。
公共容器现直接读取原版公共炉状态字段计算缩放值，总燃烧时长为零时使用局部 200 tick 分母，
保留原同步协议且不改变燃料状态。没有使用客户端方法覆写或客户端类补丁掩盖服务端缺失。
专用服夹具仍走真实普通玩家和原生 FML 开页，新增燃烧 80 / 总时长 160 / 烹饪 50 → 7 / 6，
零总时长 → 火焰 6 且总时长仍为零，以及清零 → 0 / 0 的同步断言；发布包重验另记。

同一旧包的完整客户端回归已成功，归档
`_work/maid-full-pack-smoke/visual-1-20261208-025304-977/runs/20261208-193223-195/count-1`。
客户端结果只说明该包的对应客户端范围通过，不弥补专用服失败，也不作为修复后新 JAR 的验收。

## 374. P6：炉背包修复后的干净构建与固定发布 JAR

AUD-53 修复和夹具加强后的首次完整构建成功 3m 51s，49 任务（29 执行、20 up-to-date），
日志 `_work/upstream-round10-fixes/furnace-progress-build.log`；随后提交为
`91ac537606045508508631044b10ae554eeab3c5`。在该干净提交上重复第 372 节的完整构建 / 三组专项编译 / 两端控制器打包命令，
`BUILD SUCCESSFUL in 2m 17s`，49 任务（24 执行、25 up-to-date），构建后工作区干净；
日志 `_work/upstream-round10-fixes/final-fixed-build.log`。两次均使用 JDK `25.0.5.1+2` 并保存配置缓存，
主源码和专项 Checkstyle / Spotless 通过，未使用 `--no-configuration-cache`。

新固定正式包 `build/libs/touhou_little_maid-91ac537.jar`，30,497,654 字节，SHA-256：
`D6E21BDCB5DBE7B37D9D8BC3C03378BF28F90F530EC6A2F4DFE38B8569AE0911`。
同一归档检查重新读取 6,817 条目、70,115,837 展开字节，4,368 个合法 class，17 个关键条目存在；
无重名、测试夹具 / 本地目录混入或 preview 字节码，Multi-Release / Java 17、21、25 选择检查均 PASS。
最终字节码 `javap -c MaidBackpackContainer` 不再包含 `func_145953_d` / `func_145955_e` 调用，
留档 `_work/upstream-round10-fixes/furnace-fixed-javap.txt`；归档结果 `final-jar-check.json=PASS`。

新专用服控制器 SHA-256 `18B44BDC274C722B7F151EFC99DE95ACD22781C45ACB11ACE16C759F80F3513E`，
独立附属 `6281E93EA44FF1D4A3DB07087E679B6220A15F6008DE582A7374A07CC560395D`，
客户端控制器 `B1D3B3F53E4CC180089697658A076A1C0999DE994AAFF4D25B2085BABDB38454`。
控制器和附属仍单独打包，不进入正式 JAR；Java 17 双端实际结果另记，不将旧包结果外推至此 SHA。

## 375. P6：修复固定包的 Java 17 完整专用服双阶段验收（AUD-53）

使用第 374 节生成的固定发布包重新创建隔离运行目录，未复用第 373 节的失败运行：

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 `
  -JavaExecutable '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe' `
  -JavaMajor 17 `
  -ReleaseJar 'build/libs/touhou_little_maid-91ac537.jar' `
  -SourceServerDirectory '_work/full-pack-smoke/server-2.9.0' `
  -SkipBuild *> _work/upstream-round10-fixes/java17-dedicated-fixed-final.log
```

运行目录为 `_work/maid-dedicated-acceptance/java17-20261208-201446-535`，Temurin `17.0.21+9`。
write 与 read 均启动并完成，根日志末尾为 `DEDICATED_ACCEPTANCE_RUNNER_PASS`；
`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为 `PASS`。

write 阶段的 `write.stdout.log` 由真实普通玩家 `EntityPlayerMP#interactWith`
进入女仆共享开页和原生 FML handler，打印 wiring 标记；两个阶段分别打印完成标记：

```text
write: DEDICATED_UPSTREAM_ROUND10_WIRING_PASS nativePlayer=true registeredFmlGui=true main/furnace=true openStopsPath=true sleepGate=true inventoryNbt=true sneakWake=true chairCommonName=true furnaceProgress=true zeroFuelFallback=true actualSocket=false
write: DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write java=17.0.21
read: DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=read java=17.0.21
```

其中新增炉背包断言覆盖燃烧剩余 80 / 总时长 160 → 7、烹饪 50 → 6，零总时长回退时火焰 6，
以及清零后的 0 / 0；未再出现 `func_145953_d` / `func_145955_e` 的 `NoSuchMethodError`。
运行清单共 221 条源输入，运行目录保留 220 个模组 JAR（顶层 219 个）；
`runtime.json` 的发布包为 `build/libs/touhou_little_maid-91ac537.jar`，SHA-256
`D6E21BDCB5DBE7B37D9D8BC3C03378BF28F90F530EC6A2F4DFE38B8569AE0911`。
这次结果补齐 AUD-53 的固定包专用服证据；第 373 节的旧包失败仍保留为发现记录。

## 376. P6：修复固定包的 Java 17 完整客户端回归

第 374 节同一正式包 `touhou_little_maid-91ac537.jar` 已完成完整 GTNH 客户端回归，源提交为
`91ac537606045508508631044b10ae554eeab3c5`，SHA-256 为
`D6E21BDCB5DBE7B37D9D8BC3C03378BF28F90F530EC6A2F4DFE38B8569AE0911`。
先前结果已生成但漏记在文档，本节补录既有运行，不重复启动客户端。

```powershell
.\_work\upstream-round10-fixes\run-final-client.ps1 -Jar 'build/libs/touhou_little_maid-91ac537.jar'
.\_work\upstream-round10-fixes\verify-final-client.ps1 -Jar 'build/libs/touhou_little_maid-91ac537.jar' -SourceCommit '91ac537606045508508631044b10ae554eeab3c5'
```

根日志 `_work/upstream-round10-fixes/java17-client-fixed-final.log` 为 `MAID_FULL_PACK_RUNNER_PASS`，
归档目录 `_work/maid-full-pack-smoke/visual-1-20261208-025304-977/runs/20261208-200658-407/count-1`。
Temurin `17.0.21+9`，Mesa `26.2.6` / llvmpipe，Angelica 使用 OpenGL 4.6 Core。
复核脚本核对 243 个运行副本、241 个保留源 JAR、正式包 / 控制器哈希及 13 个必需标记，结果均 PASS；
报告 `_work/upstream-round10-fixes/client-final-verification.json`。归档含 21 张截图，
此前已查看主界面、配置页、模型选择和音效页等代表性截图，不据此声明 21 张均已逐张人工复核。

必需标记覆盖祭坛、背包、Gecko、15 例定位矩阵、七种背包附件、254 个模型 / 252 个头部适配、
旗帜、16 页附件图集及主界面 / 配置 / 模型 / 音效四页 GUI。它们不代替所有功能与真实双客户端联机验收。
声音仍有 OpenAL 初始化失败 / Silent Mode，系统 IME 和真人听测待办不关闭。

本次收尾另对第 375 节专用服清单逐条重新计算 SHA-256：221 个源输入与 220 个运行副本全部相符，
运行目录没有清单外的模组 JAR；未为文档补录重新运行 Gradle 或游戏。

## 377. P3 / P4：GUI 持续期 Brain 暂停（AUD-54）

对照上游 `AbstractMaidContainer#guiOpening` 和 `EntityMaid#customServerAiStep`，本端从主人当前
原生窗口及目标女仆 identity 派生开启状态，暂停 Brain 与原生目标 / 行为 selectors。
保留 1.7.10 原生导航、移动 / 看向 / 跳跃控制、mob tick 以及外层背包 / 日程 / 冷却更新。
容器有效性补上睡眠拒绝。未持久化 GUI 标记，也没有在构造临时容器时设置全局状态。

JDK `25.0.5.1+2` 执行（全部保留配置缓存）：

```powershell
.\gradlew.bat -I scripts/maid-task-page-smoke.gradle spotlessApply build compileMaidTaskPageRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-gui-pause-smoke.gradle spotlessApply build compileMaidGuiPauseRegressionJava --console=plain
.\gradlew.bat -I scripts/maid-gui-pause-smoke.gradle spotlessApply build runServer --console=plain
.\gradlew.bat -I scripts/maid-task-page-smoke.gradle runServer --console=plain
```

首次生产完整构建成功 4m52s，36 任务（19 执行、17 up-to-date），日志
`_work/upstream-round11-fixes/gui-build.log`；新增夹具编译完整构建成功 29s。
最终新专项及完整构建成功 1m35s，37 任务（6 执行、31 up-to-date），
`_work/upstream-round11-fixes/gui-pause-final.log` 打印 `MAID_GUI_PAUSE_PASS checks=42`；
目录 `_work/maid-gui-pause-smoke/run-1796747895258/result.txt=PASS`。
原任务页专项成功 1m24s，69 项通过，日志 `gui-task-page-regression.log`，目录
`_work/maid-task-page-smoke/run-1796748067330/result.txt=PASS`。Checkstyle / Spotless 均通过。

夹具使用普通 `EntityPlayerMP`、本地 EmbeddedChannel 及已注册 FML handler，真实主人交互打开
炉背包，随后五类页签替换、任务配置页重建均保持暂停；构造未挂载容器不暂停。
Brain 扩展 sensor 不运行，生产火把任务在停留期间不放置 / 不消耗，炉 cook / burn 继续推进；
原生关闭后 sensor 恢复，生产任务经实际 selectors 自行放置并消费火把。
真实床座使已开容器失效，原生玩家 tick 自动关闭；离开距离范围也自动关闭并释放暂停。
源码另核对 FML 的“构造新页 → 关闭旧页 → 安装新页”顺序，派生状态不会被旧页关闭覆盖。

首轮新夹具在“关闭后 sensor 恢复”失败，因为直接调用实体 `onUpdate` 未推进由 World 管理的
`ticksExisted`；前面的炉 / GUI 断言已通过。对照原生 `World#updateEntity` 后，夹具每次更新前
推进该计数再重跑，未放宽行为断言；旧日志 `gui-pause-server.log` 保留。
这是 JDK 25 精简专服实际 FML / 原生实体行为验证，不声称实际 socket、GUI 画面或 Java 17 完整包已新验。

## 378. P2 / P4：庭灯降容量后的旧储量恢复（AUD-55）

普通充值仍按容量限制，NBT / 掉落物导入改走 `restoreStoragePower`：保留有限非负旧储量，
负值、NaN 和正负无穷值归零。上游对应 `ItemMaidBeacon#loadData` 的恢复契约。

独立工作树 `codex/upstream-round11-beacon` 先用未修复基线复现：容量 100 存 80，容量降到 10，
原生挖下仍为 80，但真实重新放置后只剩 10；基线日志 `_work/beacon-storage-evidence/baseline.log` 保留。
修复后 JDK `25.0.5.1+2` 执行（配置缓存启用）：

```powershell
.\gradlew.bat -I scripts/maid-beacon-collision-smoke.gradle -PbeaconCollisionSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

独立片完整构建 / 专项成功 3m2s，37 任务（16 执行、21 up-to-date），日志
`_work/beacon-storage-evidence/fixed.log`；目录 `_work/maid-beacon-collision-smoke/run-1796747687445/result.txt=PASS`。
主分支合入 `59fc94a` 后以同命令再次通过：3m54s，37 任务（20 执行、17 up-to-date），
日志 `_work/upstream-round11-fixes/beacon-merged.log`，目录
`_work/maid-beacon-collision-smoke/run-1796748222627/result.txt=PASS`。Checkstyle / Spotless 通过。

两次均打印 `MAID_BEACON_STORAGE_PASS ... checks=196` 与 `MAID_BEACON_COLLISION_PASS checks=196`。
覆盖容量 10 / 0、上下半原生挖掘、单次掉落、真实物品重放、NBT 重载、设置和储量守恒、
充值 / 取用边界与四种无效值；原庭灯碰撞、跨格查询和射线检查继续通过。
这验证开发专服的实际生产入口，不替代本轮固定发布包的 Java 17 完整包验收。

## 379. P4：双手及炉输入的黑名单（AUD-59）

上游 `MaidHandsInvWrapper` 和 `FurnaceBackpackContainer` 都使用女仆的插入黑名单。
本端主副手与炉输入已补同一校验；护甲保持独立装备规则，旧物取出 / 存档不受新插入限制。

独立工作树 `codex/upstream-round12-inventory`，JDK `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-inventory-blacklist-smoke.gradle -PinventoryBlacklistSmokeNativeJdk=true spotlessApply build compileMaidInventoryBlacklistRegressionJava --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-inventory-blacklist-smoke.gradle -PinventoryBlacklistSmokeNativeJdk=true runServer --console=plain
```

完整构建成功 8m51s，43 任务（42 执行、1 up-to-date）；服务端成功 1m2s，16 任务，
`MAID_INVENTORY_BLACKLIST_PASS scenarios=6 checks=46`。Checkstyle / Spotless 通过，配置缓存保存。
日志为该工作树 `_work/inventory-blacklist-evidence/{build,server}.log`，目录
`_work/maid-inventory-blacklist-smoke/run-1796748140527/result.txt=PASS`。

夹具走真实 `slotClick` 和 Shift 转移，覆盖主手 / 副手 / 炉输入的黑名单拒绝、白名单正常插入并实际开烧、
配置变化前已存物品的取出及 NBT，以及护甲不受背包黑名单影响的独立规则。
生产提交 `4a8db8b` 已合入主分支为 `70a2704`；这是开发专服专项，不外推为所有容器和完整包穷尽检查。

主分支合并后，将同一黑名单 init 与 `maid-dedicated-acceptance.gradle` 组合，开启
`inventoryBlacklistSmokeNativeJdk` / `dedicatedNativeJdk`，执行 `spotlessApply build verifyMaidDedicatedAcceptanceJars runServer`。
成功 2m54s，46 任务（27 执行、19 up-to-date），46 项再次通过；日志
`_work/upstream-round11-fixes/inventory-merged-controller-build.log`，目录
`_work/maid-inventory-blacklist-smoke/run-1796748821950/result.txt=PASS`。Java 17 控制器字节码与独立 addon 边界检查通过。

## 380. P4：护甲装备 hook 与单件限制（AUD-60）

上游 `MaidMainContainer` 护甲槽使用 `canEquip` 并限制单件；目标 Forge 1.7.10 的
`Item#isValidArmor(stack, armorType, entity)` 同时支持普通护甲、默认头槽南瓜 / 头颅及模组 hook。
本端以实际女仆和 stack 调用该 hook，四个护甲槽使用 `MaidArmorSlot#getSlotStackLimit()=1`。
已有 Shift 转移逻辑尊重目标槽限制，无须另写转移分支。

同一库存独立工作树以 JDK `25.0.5.1+2` 执行（配置缓存启用）：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-armor-insertion-smoke.gradle -ParmorInsertionSmokeNativeJdk=true spotlessApply build compileMaidArmorInsertionRegressionJava --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-armor-insertion-smoke.gradle -ParmorInsertionSmokeNativeJdk=true runServer --console=plain
```

完整构建成功 3m28s，36 任务（18 执行、18 up-to-date）；服务端成功 2m14s，16 任务
（2 执行、14 up-to-date），打印 `MAID_ARMOR_INSERTION_PASS scenarios=5 checks=67`。
Checkstyle / Spotless 通过，日志 `_work/armor-insertion-evidence/{build,server}.log`，目录
`_work/maid-armor-insertion-smoke/run-1796748716054/result.txt=PASS`，独立提交 `e948bfd`。

真实原生 `slotClick` / Shift 覆盖南瓜、玩家头颅 metadata / NBT、Forge 自定义 hook 的
实体及 NBT 参数、四种普通护甲正确 / 错误槽、单件上限、剩余和提取数量守恒，
以及背包黑名单与护甲装备规则相互独立。尚不据该专项声明本轮新发布包的完整客户端 / 专服验收完成。

后续独立复核发现目标原生 `Container#slotClick` 的 mode=2 热键交换不检查槽上限：
空护甲格可直接放入整栈南瓜。上述 67 项未覆盖该模式，故仅凭单件槽并未闭合全部原生插入入口；
该问题继续作为 AUD-60 后续片修复和专项，未将本节结果改写为热键已通过。

首片合入 `fc8a56b` 后，同一护甲 init 与 dedicated init 组合、开启两项 nativeJdk 属性，
执行 `spotlessApply build verifyMaidDedicatedAcceptanceJars runServer`：成功 3m，46 任务
（27 执行、19 up-to-date），67 项再次通过。日志
`_work/upstream-round11-fixes/armor-merged-controller-build.log`，目录
`_work/maid-armor-insertion-smoke/run-1796749033098/result.txt=PASS`。该次仍未包含后续热键片。

热键后续片先在未修复生产上运行扩展专项，原有 67 项通过后，空护甲格插入三枚带名南瓜的
真实 mode=2 断言失败；保留 `_work/armor-insertion-evidence/hotkey-baseline.log`、
目录 `_work/maid-armor-insertion-smoke/run-1796749600485/result.txt=FAIL`。
最小适配只拦截 `MaidArmorSlot` 的 mode=2，保留余量、旧装备与原生 drag 中断；
满背包置换旧装备只掉落一次。其它输入模式按实际源码核对及专项保留原生行为。

同一独立工作树，以本节护甲 init 和 `armorInsertionSmokeNativeJdk=true` 执行
`spotlessApply build runServer --console=plain`，成功 1m44s，37 任务（9 执行、28 up-to-date），
`MAID_ARMOR_INSERTION_PASS scenarios=8 checks=95`；日志
`_work/armor-insertion-evidence/hotkey-final.log`，目录
`_work/maid-armor-insertion-smoke/run-1796750132724/result.txt=PASS`。提交 `06b4c12` 已合入为 `470301f`。
新增热键覆盖空 / 有装备、单件 / 整栈、NBT、满包掉落、非法物品、拖动中断；
左右拖动、双击取出、手部 / 玩家槽快捷键以及继承布局的炉背包均有回归对照。
中间夹具误引用 `BackpackManager` 包路径导致的专项编译错误保留在 `hotkey-fixed.log`，
已改为实际 `entity.backpack` 路径，未降低行为断言；配置缓存、Checkstyle / Spotless 均通过。

热键片合入主分支后，同一护甲 init 与 dedicated init 组合，开启各自 nativeJdk 属性，
执行 `spotlessApply build verifyMaidDedicatedAcceptanceJars runServer`，成功 5m28s，46 任务
（27 执行、19 up-to-date），95 项再次通过；日志 `_work/upstream-round11-fixes/armor-hotkey-merged.log`，
目录 `_work/maid-armor-insertion-smoke/run-1796750345908/result.txt=PASS`。
同时扩展 Java 17 专服控制器：真实 FML 开页期间检查 Brain sensor / 原生 selectors 暂停、关闭恢复、
炉 cook / burn 继续与睡眠前有效 → 睡眠后原生关闭，并通过真实主容器 mode=2 验证带名南瓜 3 → 头槽 1 / 余量 2 及精确提取。
该次已编译和打包控制器，Java 17 字节码 / 独立 addon 边界通过；新断言实际执行结果留待固定发布包整包验收。

## 381. P5：雕像占用中心与相对四向旋转（AUD-56 / 57）

底座和女仆共用按尺寸 / 朝向计算的父层中心平移，相对旋转改为 `180 - facing×90`，
保持已有 facing 存档含义。专项真实凿子生成四尺寸 × 四方向 16 组，以实际占用格平均中心
作为独立参考，再调用已注册生产 TESR，对 framebuffer 逐字节比较。

独立工作树 `codex/upstream-round11-visual`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-statue-transform-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PstatueTransformDir=_work/visual11/statue-native-final spotlessApply build runClient --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-statue-transform-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PstatueTransformDir=_work/visual11/statue-vanilla-final runClient --console=plain
```

第一条未显式传 `withAngelica`，构建默认值为 true，日志确实加载 Angelica；
虽历史目录 / 日志命名为 `statue-native-final`，本节按真实加载后端记录，不称其为原生。
该次完整构建及客户端成功 2m18s，39 任务（6 执行、33 up-to-date），147 项检查；
第二次明确禁用 Angelica，原生成功 2m7s，19 任务（1 执行、18 up-to-date），145 项检查。
两者均为 `MAID_STATUE_TRANSFORM_PASS ... nativeChisel=16 actualRegisteredTesr=true nativeVolumeCenter=true fourWayPose=true pixelEquality=true`。
计数差异来自加载期间 bootstrap tick，16 组像素断言完全相同。Checkstyle / Spotless 通过，配置缓存保存。

两套证据在该工作树 `_work/visual11/statue-native-final.log`、`statue-vanilla-final.log`，
对应同名目录 `result.txt=PASS` 及各 16 张截图。两张完整 contact 图
`statue-angelica-contact.png` / `statue-vanilla-contact.png` 和大型第四向原图已查看，
主代理也复核两张完整 contact 图。Mesa `26.2.6` / llvmpipe 由上述 init 提供，使用既有 Java agent 重定向 OpenGL。

首轮中型第零向有 11 个差异像素，图像几何一致；原因是独立参考拆成两次等价平移，
与生产单次父层平移的浮点计算顺序不同。参考已整理为单次父层平移，中心仍来自真实占用格，
没有降低逐字节比较断言；原始失败及差异图保留。生产提交 `3b49a3b` 已合入为 `d140c15`。
该专项验证几何中心及相对四向顺序，不扩大雕像静态姿态适配边界。

主分支合入后，组合 dedicated / client 控制器 init 并启用各自 nativeJdk 属性，
执行 `spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke`，
成功 4m3s，47 任务（26 执行、21 up-to-date）；日志
`_work/upstream-round11-fixes/statue-merged-package-build.log`。两端控制器打包及专服 Java 17 字节码边界通过；
当时工作树仍有验收源 / 文档改动，生成的是 `d140c15` dirty 包，未将它当作最终干净发布产物。

## 382. P5：扫帚准星悬停自定义名称（AUD-58）

生产 renderer 使用原生 `Render#func_147906_a`，通过 `Minecraft.objectMouseOver.entityHit`
识别非 Living 扫帚的真实准星命中。保留 GUI、可见性、玩家 / 女仆乘客和 64 格距离限制。
原实现 `1a67742` 已完成但此前未合入，核对工作树与证据后合入为 `a5e4aa6`，没有重新制作补丁。

原 visual 工作树以 JDK `25.0.5.1+2` 执行（主目录路径缩写为 `$taskRepo`）：

```powershell
.\gradlew.bat -g "$taskRepo/_work/gradle-home" -I scripts/maid-broom-name-smoke.gradle -I "$taskRepo/_work/garage-kit-creative-inventory-smoke/mesa26.gradle" -PwithAngelica=false -PbroomNameDir=_work/visual11/broom-native-pass spotlessApply build runClient --console=plain
.\gradlew.bat -g "$taskRepo/_work/gradle-home" -I scripts/maid-broom-name-smoke.gradle -I "$taskRepo/_work/garage-kit-creative-inventory-smoke/mesa26.gradle" -PbroomNameDir=_work/visual11/broom-angelica-pass runClient --console=plain
```

原生完整构建 / 客户端成功 5m12s，39 任务；Angelica 客户端成功 1m50s，19 任务。
两者 `MAID_BROOM_NAME_PASS checks=47`，同名目录 `result.txt=PASS`；日志
`_work/visual11/broom-native-pass.log` / `broom-angelica-pass.log`。覆盖真实物品放置、原生准星射线、
名称 / 未命名、指向 / 移开、距离、NBT、GUI / 隐身 / 两种乘客门控。
两套四图 contact 已由子代理和主代理复核，只有命名且指向的近距离图包含名称。
历史 `broom-native-verified` / `broom-native-final` 失败保留，不作为通过证据。
这是 JDK 25 精简客户端验证；固定发布包整体验收另记。

## 383. P2 / P3：刷怪蛋方块生成继承铁砧名称（AUD-61）

上游两类蛋继承 `ForgeSpawnEggItem` / 原生 `SpawnEggItem` 的 stack 命名配置。
本端女仆和妖精方块分支在初始化完成后、加入世界前复制显式名称；无名妖精保留随机 Rick 彩蛋，
带名蛋覆盖初始化名。精确 Forge / Mojang 官方源码与字节码依据见上游审计第十三轮。

独立工作树 `codex/upstream-round13-spawn`，JDK `25.0.5.1+2`、配置缓存启用：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-name-smoke.gradle -PspawnEggNameSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

未修复基线完整构建并运行后，实际铁砧命名输出、原生方块用物与实体索引均先通过，
在实体继承名称的断言真实失败；日志 `_work/spawn-egg-name-evidence/baseline.log`，耗时 9m40s，
44 任务（43 执行、1 up-to-date），目录 `_work/spawn-egg-name-smoke/run-1796749683684/result.txt=FAIL`。
修复后完整构建 / 专服成功 5m55s，37 任务（15 执行、22 up-to-date），
`SPAWN_EGG_NAME_PASS scenarios=14 checks=146`，日志同目录 `fixed.log`，
目录 `_work/spawn-egg-name-smoke/run-1796750374435/result.txt=PASS`。Checkstyle / Spotless 通过。

夹具取真实 `ContainerRepair` 铁砧输出，使用普通 `EntityPlayerMP` 的 `ItemInWorldManager#activateBlockOrUseItem`，
覆盖两类蛋、生存 / 创造、命名 / 无名、上面 / 侧面、原生妖精 Rick 初始化对照、实体名称 NBT 往返、
Forge 交互 / 加入取消和碰撞失败时源数量、名称及 NBT 守恒。独立提交 `e3d43e6` 已合入 `e78612d`。
这是 JDK 25 开发专服行为证据，不替代最终固定包 Java 17 整体验收。

## 384. P2 / P3：两类刷怪蛋的原生发射器生成（AUD-62）

新增独立 `MaidSpawnEggDispenseBehavior` 并为两蛋注册。按上游相邻格、方向和目标碰撞表面
决定初始位置；初始化后复制栈名，Forge 取消加入仍消耗一枚。普通玩家方块入口的保护策略不变。

spawn 工作树以 JDK `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-dispenser-smoke.gradle -PspawnEggDispenserSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

未实现基线在真实红石计划 tick 后没有生成实体，保留 `_work/spawn-egg-dispenser-evidence/baseline-runtime.log`。
修复完整构建 / 专服成功 6m19s，37 任务（16 执行）；`SPAWN_EGG_DISPENSER_PASS scenarios=30 checks=476`，
日志同目录 `fixed.log`，`_work/spawn-egg-dispenser-smoke/run-1796795939833/result.txt=PASS`。
覆盖双蛋六方向、命名 / 无名、半砖落点、末枚清槽、Forge 拒绝仍消费及源 NBT 守恒。
初始坐标在真实 `EntityJoinWorldEvent` 捕获，避免后续重力 tick 改变观察值；拆除旧发射器前清空库存。
Checkstyle / Spotless 及配置缓存通过；提交 `84a7b24` 已合入为 `053993d`。

## 385. P2 / P3：两类刷怪蛋的液体右键入口（AUD-63）

双蛋原生 `onItemRightClick` 通过目标 `getMovingObjectPositionFromPlayer(...,true)` 取得 source-only
射线，核对液体与原生权限，在源格中心生成。初始化、声音和栈名先于加入；按上游语义，
Forge 取消加入仍消耗生存蛋，创造保留。没有把方块入口碰撞拒绝规则套入液体入口。

spawn 工作树同一 JDK 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-liquid-smoke.gradle -PspawnEggLiquidSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

未实现基线在真实液体射线及权限断言通过后于首个实体生成断言失败，2m41s / 37 任务；
日志 `_work/spawn-egg-liquid-evidence/baseline.log`，`run-1796796764612/result.txt=FAIL`。
修复完整构建 / 专服成功 4m5s，37 任务（14 执行）；
`SPAWN_EGG_LIQUID_PASS scenarios=28 checks=273`，同目录 `fixed.log`，
`_work/spawn-egg-liquid-smoke/run-1796797052572/result.txt=PASS`。
覆盖双蛋水 / 岩浆、命名 / 无名、生存 / 创造、末枚、Forge 取消、略过流动水、实体方块遮挡、
未命中、非 OP 出生点保护、源 NBT 与液体守恒。提交 `8e5576c` 已合入为 `3b36640`。

## 386. P2 / P3：两类刷怪蛋设置原生刷怪笼（AUD-64）

独立 `SpawnEggSpawner` 使用目标 `EntityList` 实际注册名，更新当前 `EntityId` 和已有
`SpawnData` 当前类型，保留属性、候选、延迟及其它配置。原生 `ItemInWorldManager` 外层恢复创造数量。

visual 工作树同一 JDK 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-spawner-smoke.gradle -PspawnEggSpawnerSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

完整构建 / 专服成功 2m59s，37 任务（5 执行）；
`SPAWN_EGG_SPAWNER_PASS scenarios=14 checks=160`，日志 `_work/spawner64-evidence/fixed.log`，
`_work/spawn-egg-spawner-smoke/run-1796795939783/result.txt=PASS`。
覆盖双蛋、生存 / 创造、普通非 OP、权限和 Forge 交互取消、已有属性 / 候选 / 计时守恒、
NBT 重载、原生注册创建并实际加入。专项源蛋不含重定向 id；`EntityTag` 独立列为 AUD-65。
首轮 `first.log` 在原生生成的 Health 断言失败，且观察器清理 Proxy.equals 返回 null；
按目标源码补 `HealF` 优先字段并修正 Object 方法后通过，没有放宽断言。
提交 `3241f81` 已合入为 `ae66906`；这些是开发专服证据，固定包 Java 17 验收另记。

## 387. P2 / P3：刷怪蛋 EntityTag 目标与原生实体 NBT（AUD-65）

统一 `SpawnEggEntityData` 在四种普通入口解析目标，未知值回落默认。配置顺序为生物初始化 / 声音、
栈名、递归合并原生 NBT；命令矿车 / 刷怪笼矿车 / 落沙仅 OP 玩家可配置属性，发射器不导入这些
受限属性。妖精子代仅检查解析后的类型、保留独立创建 / 名称规则。
目标原生注册名（如 `Cow`）和已存在的 `namespace.path` 对应冒号名受支持；
不承诺现代 registry 全表、JSON 文本、UUID int[4] 或其它现代 NBT 字段自动转换。

visual 工作树以 JDK `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-entity-tag-smoke.gradle -PspawnEggEntityTagSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

第四轮完整构建 / 服务端成功 2m29s，37 任务（14 执行、23 up-to-date），
`SPAWN_EGG_ENTITY_TAG_PASS scenarios=33 checks=133`；日志
`_work/spawner64-evidence/entitytag-fourth-server.log`，目录
`_work/spawn-egg-entity-tag-smoke/run-1796811555333/result.txt=PASS`。
覆盖真实普通玩家 / OP、四种入口、目标回退 / 自定义注册名、递归 compound / list 替换 / 无别名、
Health / HealF、显式原生 UUID 与无 UUID 的唯一性、构造失败、受限属性、初始化声音顺序和子代门控。
前三轮失败保留在同目录 `entitytag-{first,second,third}-server.log`：创造液体入口 `tryUseItem`
在栈无变化时原生返回 false，专项改用实际 join / 数量判定；非生物矿车则不能套用生物碰撞预检。
没有将这两种不同问题合并为游戏已通过的证据。生产 `15d9b7f` 已合入为 `c251413`。

本节保留首片的地面碰撞 / 取消回滚规则；后续精确上游复核确认应按 AUD-68 对齐形状偏移、
允许重叠和加入取消仍消费，专项相应旧断言须更新。固定包 Java 17 整体验收待最终片另记。

## 388. P2：照片恢复采用真实点击坐标（AUD-66）

独立工作树 `codex/upstream-round14-photo`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-backup-smoke.gradle -PbackupDir=_work/maid-backup-smoke/photo-click -PbackupPhase=write spotlessApply build runServer --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-backup-smoke.gradle -PbackupDir=_work/maid-backup-smoke/photo-click -PbackupPhase=read runServer --console=plain
```

完整构建 / 写入成功 8m1s，44 任务（43 执行、1 up-to-date）；第二 JVM 重载成功 44s，
16 任务（1 执行、15 up-to-date）。Spotless / Checkstyle 通过，配置缓存保存。
工作树 `_work/photo-click-evidence/write-build.log` / `read-server.log`，
`_work/maid-backup-smoke/photo-click/result-write.txt` 和 `result-read.txt` 均为 PASS。
`MAID_PHOTO_CLICK_LOCATION_PASS nativeItemUse=true offset=0.25/0.75 center=true duplicate/collision/nbt=true`。

`ItemPhoto` 将已有 hitX / hitY / hitZ 加到点击方块坐标，不再固定中心。
专项通过原生 `ItemInWorldManager` 使用照片，偏心位置为 `42.25/80/32.75`，
重复 UUID 与目标碰撞时完整照片 NBT / 数量保持；清障后恢复并消费。
另保留中心跨维恢复、完整女仆 NBT、真实 Anvil 重载和卸载区块 / 过期索引回归。
提交 `1292476` 已合入为 `5dd6a6f`；固定包 Java 17 验收另记。

## 389. P2 / P3：刷怪蛋实际形状落点及地面取消消费（AUD-68）

visual 工作树，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/spawn-egg-name-smoke.gradle -PspawnEggNameSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

基线 `_work/spawner64-evidence/ground68-baseline.log` 先通过旧场景，实际在 slab-top 初始坐标断言失败，
`_work/spawn-egg-name-smoke/run-1796812262852/result.txt=FAIL`。
修复日志同目录 `ground68-fixed.log`，完整构建 / 专服成功 2m52s，37 任务（14 执行、23 up-to-date），
`SPAWN_EGG_NAME_PASS scenarios=28 checks=246`，`run-1796812962941/result.txt=PASS`。

以点击方块实际碰撞盒是否为空选择原格 / 邻格，再按上游 getYOffset 的 -1 / -2 下降范围
用目标方块碰撞盒计算初始高度。共享 `position` 同时保留液体不偏移、发射器向上不偏移的参数区别。
加入取消仍消费已成功创建的实体对应的一枚蛋；Forge 玩家交互取消仍阻止整个入口。
覆盖双蛋、铁砧名称、上下半砖 / 侧半砖、无碰撞 torch、可替换但有碰撞 snow、fence、
实心目标与已有实体重叠、Forge 交互 / 加入取消。提交 `3e372dd` 已合入为 `11d066e`。
本节地面专项替代第 383 / 387 节中的旧地面碰撞 / 取消预期；EntityTag 旧断言重跑和固定包验收另记。

EntityTag 的旧取消断言随后按同一契约更新，以第 387 节命令再次完整构建 / 专服，成功 4m19s，
37 任务（16 执行、21 up-to-date），33 场景 133 项通过。
visual 工作树 `_work/spawner64-evidence/entitytag-ground68-regression.log`，
`_work/spawn-egg-entity-tag-smoke/run-1796815227766/result.txt=PASS`；
专项独立提交 `223d77d` 合入为 `eee33f2`。

主目录也扩展 Java 17 发布包控制器：双蛋真实方块用物须落到半砖 y+0.5；
照片偏心使用、重复 / 碰撞时 NBT 与数量守恒以及跨维中心使用均通过原生 ItemInWorldManager 接线。
控制器实际执行留待整包，当前只记录构建与打包：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke --console=plain
```

成功 1m56s，47 任务（6 执行、41 up-to-date），配置缓存保存；两款独立专服 JAR 的 Java 17 字节码检查通过。
日志 `_work/upstream-round14-fixes/click-shape-merged-build-memory.log`。
前一同命令未给堆参数时，默认 512 MiB 堆在 downgradeJar 阶段触发
`Gradle build daemon has been stopped: since the JVM garbage collector is thrashing`，
失败日志 `click-shape-merged-build.log` 保留；仅重跑时局部增加堆，未关闭配置缓存或修改构建默认配置。

## 390. P5：手办黏土命中 / 破坏粒子（AUD-67）

独立工作树 `codex/upstream-round14-garage-particles`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-garage-kit-particle-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=false -PgarageKitParticleDir=_work/maid-garage-kit-particle-smoke/native-pass spotlessApply build runClient --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home -I scripts/maid-garage-kit-particle-smoke.gradle -I D:/Projects/TouhouLittleMaid-GTNH/_work/garage-kit-creative-inventory-smoke/mesa26.gradle -PwithAngelica=true -PgarageKitParticleDir=_work/maid-garage-kit-particle-smoke/angelica-pass runClient --console=plain
```

原生完整构建 / 客户端成功 5m5s，39 任务（16 执行）；Angelica 成功 2m44s，19 任务（1 执行）。
两次 `MAID_GARAGE_KIT_PARTICLE_PASS checks=122 hitSides=6 destroyFragments=64 clay=true`，
其中功能语义检查 41 次，81 次为有界 bootstrap 等待；不将后者当作额外功能覆盖。
工作树 `_work/maid-garage-kit-particle-smoke/{native-pass,angelica-pass}.log`，两目录 `result.txt=PASS`。

通过 `EffectRenderer#addBlockHitEffects/addBlockDestroyEffects` 真实分派到注册方块，
验证每面只有一粒、原生地形粒子类型、clay 图标与完整立方体表面坐标，破坏生成 64 碎片。
客户端 hooks 有 `@SideOnly`；没有改手办自身碰撞 / 材料或引入现代粒子类型。
最初夹具因远端 chunk 未加载失败；显式加载后，坐标严格断言又发现 float 0.1 的微小误差，
生产按上游 double 精度改正后通过，失败日志保留，不放宽断言。
图形为 Mesa 26.2.6 / llvmpipe、OpenGL 4.6，Angelica DIRECT；本专项没有截图 / 像素渲染，
不称作画面验收。提交 `3004996` 合入为 `a4f3050`。

主目录将相同 41 项检查加入独立发布客户端控制器，并用 FML ReflectionHelper 同时支持 MCP / SRG
`particleIcon` 字段；独立 smoke 自动建世界流程在整包控制器 mode 下不注册。
`spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke`（沿第 389 节 2 GiB 参数）
成功 4m19s，47 任务（26 执行、21 up-to-date），日志 `_work/upstream-round14-fixes/particle-merged-build.log`。
控制器的 Java 17 整包运行另记，当前只确认编译 / 打包。

## 391. P2 / P3：刷怪蛋偏移使用可碰撞实体表面（AUD-70）

精确 `EntityType#getYOffset` 使用 `CollisionGetter#getCollisions(null,query)`，
包含 `EntitySelector.CAN_BE_COLLIDED_WITH` 实体与方块；活船属于可碰撞对象，普通生物不属于。
目标 `World#func_147461_a` 仅查方块，补以 `getEntitiesWithinAABBExcludingEntity` 和实际非空
`Entity#getBoundingBox`，跳过已死实体并按精确来源膨胀查询 1e-7。使用目标船自身尺寸。
只对 offset=true 生效，液体和向上发射器继续不抬升。

visual 工作树，JDK `25.0.5.1+2`，第 389 节地面命令和第 384 节发射器命令分别执行完整构建 / 专服。
基线 `_work/spawner64-evidence/entity-collision70-baseline.log` 在普通生物重叠对照通过后，
首个活船高度断言失败（2m53s），name `run-1796816484919/result.txt=FAIL`。
修复 `entity-collision70-fixed.log` 成功 3m24s，37 任务（14 执行），34 场景 300 检查，
name `run-1796816775956/result.txt=PASS`。
发射器 `entity-collision70-dispenser.log` 成功 3m3s，37 任务（8 执行），34 场景 544 检查，
dispenser `run-1796817020804/result.txt=PASS`。
覆盖双蛋原生用物在活船上 / 侧放置、死船与普通生物对照，真实红石发射器侧面抬升 / 向上保持。
提交 `fc8c709` 已合入为 `4c7c6f9`，合并后发布包验收另记。

在这片前 AUD-68 共享位置重构还分别回归了原 30 场景 476 项发射器（4m41s）和
28 场景 273 项液体（44s）；这些是当时共享重构回归，活船偏移的新增证明以上述扩展专项为准。

## 392. P2：P 点跟随查询的独立时钟（AUD-69）

上游 `EntityPowerPoint` 自有 `tickCount` 在跟随检查后递增；目标 `World` 在调用实体 `onUpdate` 前
已经递增 `ticksExisted`，旧实现又手动增加一次，导致余数相位和查询频率偏移。
修复使用独立 `followClock`，保留上游先查询后递增；寿命仍使用独立 `age`。

基线 `_work/power-point-follow-evidence/baseline.log` 在真实 World 更新、实体 id 余数 0 的第 11 tick
提前吸引玩家，`run-1796816823568/result.txt=FAIL`（完整构建 10m6s / 44 任务）。
按以下命令以 JDK `25.0.5.1+2` 修复复验：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/power-point-follow-smoke.gradle -PpowerPointFollowSmokeNativeJdk=true spotlessApply build runServer --console=plain
```

成功 2m21s，37 任务（15 执行、22 up-to-date），
`POWER_POINT_FOLLOW_PASS scenarios=7 checks=1207`；日志 `_work/power-point-follow-evidence/fixed.log`，
`_work/power-point-follow-smoke/run-1796817461368/result.txt=PASS`。
覆盖两名真实玩家的吸引 / 替换、六种 id 余数和 65 帧调度、原生计数单增、NBT Age / Value、
5998 重载到 6000 精确到期。源码另确认 Fairy 掉落和投掷 P 点进入同一生产实体，
本专项不把构造链检查称作实际击杀 / 投掷行为验证。

合并 AUD-69 / 70 后主目录沿第 389 节两款控制器打包命令再次完整构建通过，2m17s，
47 任务（28 执行、19 up-to-date），日志 `_work/upstream-round14-fixes/power-boat-merged-build.log`。
独立发布专服控制器也已加入双蛋真实用物的活船顶落点检查；编译 / 打包成功不代替实际整包执行。

## 393. P2：坐垫与扫帚原生命名牌入口（AUD-71）

独立工作树 `codex/upstream-round14-vehicle-name-tag`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/vehicle-name-tag-smoke.gradle spotlessApply build runServer --console=plain
```

基线 `_work/vehicle-name-tag-evidence/baseline.log`、`run-1796817631241/result.txt=FAIL`，
经真实 `EntityPlayer#interactWith` 在已命名物品分支失败；最终 `final.log` 完整构建 / 专服成功 2m11s，
37 任务（15 执行、22 up-to-date），`VEHICLE_NAME_TAG_PASS scenarios=18 checks=139`，
`_work/vehicle-name-tag-smoke/run-1796818939946/result.txt=PASS`。

覆盖双载具生存 / 创造 / 末枚、空白牌、普通乘坐优先、已死目标、Forge 取消、玩家占座及扫帚自身乘坐回退；
名称同步、实体 NBT 往返、恢复物品名和真实潜行攻击回收掉落通过。
已死目标按精确上游消费交互，但不改名 / 扣栈；生存末枚清槽和创造恢复由原生玩家外层处理。
独立提交 `bf545f0` 已合入为 `c37dc1a`。不把这一原生命名牌适配扩大为任意第三方 LivingEntity 物品回调兼容。

P 点与命名牌合并后的发布控制器构建 / 整包执行另记；夹具将 P 点放在已加载区块的原生更新范围内，
并让真实玩家加入世界，避免将直接构造玩家误当作原生最近玩家查询的候选。
主目录沿第 389 节两端控制器打包命令完整构建成功 3m56s，47 任务（27 执行、20 up-to-date），
日志 `_work/upstream-round14-fixes/name-tag-merged-build.log`；本结果只确认构建，整包运行另记。

## 394. P2：已骑乘玩家换乘空扫帚（AUD-72）

沿第 393 节工作树和 JDK 25 命令，新增实际玩家从另一扫帚换乘，以及扫帚自身乘坐时空白牌回退对照。
第一轮 `transfer72-baseline.log` 因旧载具默认坐标未加载而失败，只是夹具问题；修正坐标后生产未改的
`transfer72-baseline-loaded.log` 在旧 18 场景通过后于真实换乘断言失败，1m29s，
37 任务（6 执行、31 up-to-date），`run-1796819709816/result.txt=FAIL`。

移除额外 `player.ridingEntity == null` 后 `transfer72-fixed.log` 完整构建 / 专服成功 3m37s，
37 任务（15 执行、22 up-to-date），`VEHICLE_NAME_TAG_PASS scenarios=20 checks=152`，
`run-1796819868809/result.txt=PASS`。原生 `mountEntity` 解除旧 `riddenByEntity` 并建立新关系；
扫帚本身为乘客时仍不允许玩家乘坐，空白命名牌保持回退。提交 `4fdcb32` 已合入为 `a7ee649`。

## 395. P2：P 点投掷的 Forge 加入取消消费（AUD-73）

独立工作树 `codex/upstream-round16-power-use`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/power-point-use-smoke.gradle spotlessApply build runServer --console=plain
```

`_work/power-point-use-evidence/baseline.log` 完整构建 / 专服 7m38s、44 任务，正常四场景先通过，
首个加入取消 / 生存三枚场景在数量断言处失败，`run-1796819589009/result.txt=FAIL`。
修复 `fixed.log` 成功 3m14s，37 任务（15 执行、22 up-to-date），
`POWER_POINT_USE_PASS scenarios=8 checks=66`，`run-1796820193623/result.txt=PASS`。

通过原生 `ItemInWorldManager#tryUseItem`，覆盖正常 / 取消、生存 / 创造、三枚 / 末枚、
实际注册使用统计恰好 +1、源物品 NBT、末枚清槽、真实投掷者和世界实体索引。
取消只阻止世界加入，物品与统计仍按上游结算。精确 Forge 47.2.0 patch 及链路说明存于证据目录；
独立提交 `8d32abc` 已合入为 `0138ca6`，未改投射物运动或外观。

主目录补充发布专服原生换乘及加入取消检查后的完整构建 / 两端控制器打包成功 2m31s，
47 任务（27 执行、20 up-to-date），日志 `_work/upstream-round14-fixes/item-joins-merged-build.log`。
此时 AUD-74 尚未合入，故不把编译成功当作其运行断言已通过。

## 396. P2：坐垫与扫帚放置的 Forge 加入取消消费（AUD-74）

独立工作树 `codex/upstream-round16-vehicle-cancel`，JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/vehicle-place-cancel-smoke.gradle spotlessApply build runServer --console=plain
```

初轮 `fixture-overlap-baseline.log` 同步检查里 `World#removeEntity` 延后清理旧候选，使后续正常场景碰撞，
不作为缺陷证据。夹具先挪离旧候选再移除后，未改生产的 `baseline.log` 在八个正常场景通过后，
首个加入取消场景的成功返回断言真实失败，55s，37 任务（7 执行），`run-1796820597473/result.txt=FAIL`。

仅移除两类物品生成失败的早退；最终使用上述主缓存路径的 `final.log` 完整构建 / 专服成功 2m55s，
37 任务（12 执行、25 up-to-date），`VEHICLE_PLACE_CANCEL_PASS scenarios=18 checks=167`，
`run-1796822562855/result.txt=PASS`。此前 `fixed.log` 也通过，但命令误指定新局部 Gradle home，
额外下载导致 16m42s；最终证据以上述正确路径复验为准，未修改默认缓存配置。

真实 `ItemInWorldManager#activateBlockOrUseItem` 覆盖双载具、正常 / join 取消、生存 / 创造、
合法单件栈末枚、有名 / 无名、坐垫模型 / 高度 / 乘坐 / 重力数据、候选实体 NBT 与世界索引。
两个外层方块交互取消对照仍不创建候选 / 不消费；加入取消只否决实体进入世界。
原生方块用物在末枚时只将栈数置零，本专项没有将其表述为已清槽。
独立提交 `14aa1da` 已合入为 `9b85d1c`。

## 397. P6：AUD-65–74 合并后的干净构建与固定发布 JAR

生产与发布控制器全部合入后，在干净提交 `9b85d1c87256052667d1f303c6ebf6947c377f3a`
执行第 389 节两端控制器构建 / 打包命令，JDK `25.0.5.1+2`，完整构建成功 2m50s，
47 任务（27 执行、20 up-to-date），配置缓存保存，构建前后工作区干净。
日志 `_work/upstream-round14-fixes/vehicle-cancel-merged-build.log`。
独立专服控制器 16 类、附属 5 类通过 major ≤61 检查，测试类未打入正式包。

固定包 `build/libs/touhou_little_maid-9b85d1c.jar`，30,512,823 字节，SHA-256：
`189B26633E5E4BF8B3A131049238F7B152512CD91433FA854815402116119BF5`。
本地 `verify-final-jar.ps1` 重新完整读取 6,824 条目、70,146,729 展开字节，4,375 个合法 class，
无重复条目、本地 / 测试目录混入或 preview 字节码；22 个关键条目存在。
五份项目许可 / 声明的归档内容与源文件逐字节相同，Multi-Release 为 true；
Java 17 / 21 / 25 各选择 3,256 类，最高 major 分别为 55 / 65 / 69，均合法。
结果 `_work/upstream-round14-fixes/final-jar-check.json=PASS`。
此为归档 / 许可 / 字节码选择验证，完整 Java 17 双端实际运行另记，Java 21 / 25 不据此宣称整包已新验。

## 398. P6：固定包专服失败证据与验收场地区块门控修正

第 397 节固定 JAR 的 Java 17 完整专服目录
`_work/maid-dedicated-acceptance/java17-20261209-213153-722/`，实际运行 Temurin `17.0.21+9`，
顶层 219 / 递归 220 个模组 JAR。写入 JVM 已正常结束，但没有写入 PASS，读取 JVM 未启动；
runner session `24962` 退出 1，聚合日志 `_work/upstream-round14-fixes/java17-dedicated-final.log`。
本次不是成功验收，也不是启动观察超时。

`write.stdout.log:3408–3422` 在 `upstreamRound10Wiring` 的首轮真实 World 更新断言失败。
GUI 女仆位于 `(644.5,100,584.5)`，目标原生 `World#updateEntityWithOptionalForce` 要求
X/Z ±32 格的全部区块已加载，即 `cx=38..42, cz=34..38`；夹具原先只加载 `cx=28..41`，
遗漏第 42 列。前一轮 x=628 的场景范围恰好止于第 41 列，因而先通过。
现将预加载上限扩到 42，并在首个 GUI advance 前检查真实 `addedToChunk` / `checkChunksExist`；
继续使用原生 World 更新，不手动递增实体时钟或调用替代 AI。

发布控制器另加入六例妖精蛋原生实体交互：生存 / 创造的正常、加入取消及外层交互取消，
覆盖末枚清槽、源 NBT、join 可观察名称、最终幼体名和原生 NBT 往返。
runner 要求 `DEDICATED_FAIRY_OFFSPRING_PASS`；这些断言的实际整包结果须在 AUD-75 合入后另记。

沿第 389 节两端控制器命令，JDK `25.0.5.1+2` 完整构建 / 打包通过 3m55s，
47 任务（27 执行、20 up-to-date），配置缓存保存；独立控制器 16 类及附属 5 类均为 major ≤61。
日志 `_work/upstream-round14-fixes/offspring-controller-build.log`。本轮只修改验收代码和 runner，
未改生产；该构建成功不代替新固定包的实际 write / read 或客户端运行。

## 399. P2 / P3：妖精幼体加入取消的消费与命名时序（AUD-75）

独立工作树 `codex/upstream-round16-fairy-offspring`，Temurin JDK `25.0.5.1+2`：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" -I scripts/fairy-spawn-egg-smoke.gradle spotlessApply build runServer --console=plain
```

最初 `baseline.log` 在 compileJava 中断，恢复时无 Java / Gradle 进程且无专项结果，不作为负基线。
未修改生产的 `baseline-resumed.log` 完整构建后执行真实玩家交互，六个正常、两个无效及四个外层取消场景先通过，
首个 join 取消场景在成功返回断言失败，4m49s，37 任务（17 执行、20 up-to-date），
`_work/fairy-spawn-egg-smoke/run-1796824210636/result.txt=FAIL`。
监听器保存的不可变名称字符串还证明旧实现将显式蛋名提前到 join 之前。

仅去掉加入失败早退并将显式命名移到加入后，`fixed.log` 完整构建 / 专服通过 2m33s，
37 任务（15 执行、22 up-to-date），配置缓存保存，`FAIRY_SPAWN_EGG_PASS scenarios=16 checks=205`，
`run-1796824542782/result.txt=PASS`。正常成年 / 幼年、生存 / 创造、有名 / 无名、末枚 / 多枚、
错误 / 死亡目标、两层取消各生存 / 创造和末枚 / 多枚均覆盖；源 NBT、幼体尺寸 / 位置、
join 初始化名、最终显式名、取消候选 NBT 与两套世界索引通过。

日志与精确 Forge patch 保存在该工作树 `_work/fairy-offspring75-evidence/`。
实际命令未带 NativeJdk 属性：默认 release 8 专项编译成功，runServer 无条件选择 JDK 25，
日志确认 Java `25.0.5.1`；不据目标字节码声明 Java 8 运行支持。
独立提交 `2f7a0ab` 已合入为 `ed28ba6`。第 354 节是当时历史结果，其中“join 取消保留”和
加入前显式命名已被本节替代；客户端预测、真实 socket 和新固定包整包结果仍须各自证据。
主目录合并后沿第 389 节两端控制器命令完整构建 / 打包通过 4m23s，
47 任务（26 执行、21 up-to-date），配置缓存保存，日志
`_work/upstream-round14-fixes/offspring-merged-build.log`；本次未把构建成功写作整包运行通过。

## 400. P4 / P6：当前系统 IME 工具预检

2026-12-09 重新读取 computer-use skill 及 guidance / API / confirmation，正常导入 `@oai/sky`。
首次 `sky.list_apps()` 返回 `computer-use request timed out: list_apps`；按技能等待 2 秒后重试仍同错，
重置 node 会话、重新导入后的第三次调用也返回同错，随后停止 Windows UI 操作。
本轮没有取得唯一游戏窗口，也没有发送输入或变更系统设置，不能标记为系统 IME 成功或功能失败。
组合输入、候选选择及焦点切换继续保留未验，不将旧工具障碍视为当前永久不可用。

## 401. P2 / P4：坐垫陌生玩家配置权限（AUD-76）

未改生产的 `baseline-native-netty.log` 在真实 `EntityPlayerMP` / FML 容器和解码消息入口中，
owner / unowned、距离 / 死亡 / 错类型 / 回收对照通过，但陌生玩家开窗与排队修改模型失败；
旧 `baseline.log` 的 Netty 清理失败仅保留为中断记录。修复后独立 JDK 25 完整构建 / 专服通过 3m37s，
37 任务（15 执行、22 up-to-date），`CHAIR_CONFIGURATION_PASS scenarios=15 checks=98`，
`run-1796825727280/result.txt=PASS`；保留距离、存活、格式、配置开关、创造和独立回收权限校验。
提交 `c979f80` 已合入，本片未声明真实 socket。

## 402. P2 / P3：坐垫普通宠物自动登座（AUD-77）

未改生产基线在六个拒绝 / 同主控制后，野生无主狼首个 World 更新登座断言失败；
`_work/chair-pets77-evidence/baseline.log` 记录 8m39s 完整构建 / 专服失败。
修复移除普通宠物的驯服 / 主人 / 十 tick限制，改用上方扫描盒并过滤已有载具 / 乘客；
保留女仆专有门控。JDK 25 完整构建 / 专服通过 2m30s，37 任务（14 执行、23 up-to-date），
`CHAIR_PETS_PASS scenarios=21 checks=150 nativeWorldUpdates=30`，
`_work/chair-pets-smoke/run-1796825609576/result.txt=PASS`。提交 `08b4f26` 已合入；女仆生命周期差异由 AUD-78 继续验证。

## 403. P2 / P3：坐垫女仆生命周期门控（AUD-78）

独立工作树 `codex/upstream-round17-maid-chair`，JDK `25.0.5.1+2`。负基线使用未修复生产代码，
在 `_work/chair-pets-smoke/run-1796828520233/result.txt=FAIL` 首个女仆 cadence 场景失败，
证明旧坐垫每十 tick门控会拒绝上游应在首次 World 更新尝试的女仆。

修复移除 `EntityChair` 坐垫侧对女仆的 cadence、驯服、owner、hurtTime 和活动过滤及重复踢下座；
保留 rideable、坐姿、已有载具 / 乘客安全检查，以及 1.7.10 为 owner-dismount boarding cooldown 提供的本地代理。
Schedule / Panic / 工作点生命周期仍由现有 Maid Brain 处理。真实服务端命令为：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/chair-pets-smoke.gradle spotlessApply build runServer --console=plain
```

完整构建成功 1m33s，37 项任务（8 执行、29 up-to-date）；真实 World 更新专项目录
`_work/chair-pets-smoke/run-1796829911342/` 的 `result.txt=PASS`，服务端日志包含
`CHAIR_PETS_PASS scenarios=21 checks=145 nativeWorldUpdates=21`，覆盖 cadence、冷却、不可骑乘、坐姿、
受伤、工作和异主女仆，以及普通宠物的已有乘客、下方碰撞盒和每 tick 登座边界。提交 `9a5e73a` 已合入。

本专项没有把直接状态夹具扩大为人工伤害、完整自然 Brain 路径、真实 socket、性能或 Java 17 完整 GTNH 双端验收；
这些边界继续由最终发布包和既有未关闭项记录。

## 404. P2 / P3 / P6：娱乐座位生命周期、刷怪蛋坐标与当前包专服接续验证

2026-12-10 接续核对当前工作树。`EntitySit` 按上游每 20 tick 结算好感并检查日程：
IDLE 可以保留任意娱乐座位，WORK 仅在当前任务 `canSitInJoy` 明确允许时保留。
`IMaidTask` 默认拒绝，棋局任务仅允许共用的 `Gomoku` 座位类型；不再因棋局任务 / WORK 硬编码拒绝 IDLE 棋盘乘客。
床和野餐的本端生命周期仍由各自分支处理。坐垫普通交互保留上游 `!player.isPassenger()` 条件，
对应本端 `player.ridingEntity == null`；已骑其它实体的玩家点击空坐垫应保留原乘坐关系，目标仍为空。

目标 `Entity#setPosition` 以 `posY - yOffset + ySize` 构造箱底，而 `setLocationAndAngles` 自行加 `yOffset`。
`SpawnEggEntityData.position` 的初始碰撞查询位置保留 `+yOffset-ySize`，最终调用改为 `y+offsetY-ySize`，
避免重复加 `yOffset`。普通女仆 / 妖精通常为零偏移，不能仅凭这两类实体的通过证明非零偏移分支；
新补的原生 Boat 非零 `yOffset` probe 在本节记录时尚未构建 / 执行，其结果另记。

GTNH 的 Et Futurum `replaceOldBoats` join hook 会拒绝旧船并自动创建 `EntityNewBoat`。
旧专服夹具又另造一艘，只清理后一艘，导致遗留船箱顶 `100.862503` 污染下一轮妖精下半砖落点。
已改为复用自动替代船，并登记附近所有替代船以供场景清理；不为此修改妖精 resize。

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/spawn-egg-name-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle `
  -I scripts/maid-client-smoke.gradle spotlessApply build packageMaidClientSmoke verifyMaidDedicatedAcceptanceJars runServer --console=plain
```

Temurin JDK 25 完整构建 / 打包及开发专服专项成功，`BUILD SUCCESSFUL in 58s`，50 任务（10 执行、40 up-to-date），
配置缓存保存；日志 `_work/upstream-round14-fixes/spawn-coordinate-fixture-special.log` 包含
`SPAWN_EGG_NAME_PASS scenarios=34 checks=300`，两种蛋的地面 / 半砖 / 活船 / 死船、命名和取消场景通过。
独立 addon / 专服控制器分别包含 5 / 19 个 Java 17 兼容类，均有 `DEDICATED_JAR_JAVA17_PASS`。

随后使用正式发布文件 `build/libs/touhou_little_maid-7f2ee70-master+7f2ee704a9-dirty.jar`，SHA-256
`8931A7821FD686ED4F68B0CED7D7E9103DA5529A666BED668F67FAB12E4717CF`，执行：

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 `
  -JavaExecutable '_work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe' `
  -JavaMajor 17 -ReleaseJar 'build/libs/touhou_little_maid-7f2ee70-master+7f2ee704a9-dirty.jar' `
  -SourceServerDirectory '_work/full-pack-smoke/server-2.9.0' -SkipBuild -TimeoutSeconds 1800
```

隔离目录 `_work/maid-dedicated-acceptance/java17-20261210-104307-184/` 的 runtime 确认 Temurin `17.0.21+9`，
219 个顶层 / 220 个 mods 目录 JAR。`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为 `PASS`，
两阶段均包含 `DEDICATED_ACCEPTANCE_COMPLETE_PASS`。write 另实际执行并通过：

- `DEDICATED_JOY_SEAT_LIFECYCLE_PASS cases=3 idleAnyJoy=true workOptIn=true cadence=20`；
- `DEDICATED_CHAIR_PASSENGER_GATE_PASS nativePlayer=true oldRetained=true targetEmpty=true`；
- `DEDICATED_SPAWN_EGG_WIRING_PASS` 的半砖 / 实体船表面、发射器、液体、刷怪笼及 EntityTag；
- `DEDICATED_FAIRY_OFFSPRING_PASS cases=6` 的加入取消消费、显式命名时序、创造与末枚 / NBT。

此结果针对上述 dirty 发布包及该次控制器；后补 probe 尚不在该证据内。当前新客户端运行没有 PASS，
其失败须独立诊断，不能把历史客户端结果或本次专服成功外推为当前完整双端验收已完成。

## 405. P2 / P6：原生 Boat 非零偏移验证与完整客户端粒子夹具诊断

第 404 节之后补齐独立专服 probe，以原生 `EntityBoat` 的非零 `yOffset` 直接调用发布包
`SpawnEggEntityData.position`，分别核对普通地板与下半砖的实际 `boundingBox.minY`。
probe 与专服控制器同在独立验收 JAR，未加入生产 JAR，也不通过将目标实体的偏移改成零规避检查。

Temurin JDK 25 构建 / 两端控制器打包通过，日志
`_work/upstream-round14-fixes/nonzero-yoffset-probe-build.log` 为 `BUILD SUCCESSFUL in 1m 7s`，
47 任务（7 执行、40 up-to-date）；独立 addon 5 类、专服控制器增至 20 类，均有
`DEDICATED_JAR_JAVA17_PASS`。随后沿第 404 节命令，用同一生产包与新增控制器执行 Java 17 整包专服：

- 隔离目录 `_work/maid-dedicated-acceptance/java17-20261210-132922-575/`，实际运行时 Temurin `17.0.21+9`；
- write / read 结果文件均为 `PASS`，两阶段均有 `DEDICATED_ACCEPTANCE_COMPLETE_PASS`；
- write 实际包含 `DEDICATED_SPAWN_EGG_Y_OFFSET_PASS nativeBoat=true floor=true lowerSlab=true`，
  以及带 `nonzeroYOffset=true` 的 `DEDICATED_SPAWN_EGG_WIRING_PASS`。

runtime 记录生产 SHA-256 仍为
`8931A7821FD686ED4F68B0CED7D7E9103DA5529A666BED668F67FAB12E4717CF`，生产未因 probe 改动。
这补齐第 404 节未执行的非零 `yOffset` 直接证据，不等同原生船加入后的自然物理或任意第三方实体覆盖。

完整客户端隔离目录 `_work/maid-full-pack-smoke/visual-1-20261210-111933-346/` 的首次运行失败，
`stdout.log` 在 `worldTicks=1573 guiPhase=1` 包含 `MAID_CLIENT_FAIL`，错误为
`native clay destroy creates 4x4x4 terrain fragments`。此前六个 hit-side 坐标及附件图集 marker 已出现，
不能据此将整个客户端运行计为通过。

核对实际加载的 Et Futurum `boundedparticles.client.MixinEffectRenderer`：其注入与原 dispatcher
可能重复调用自定义 destroy hook，旧夹具把整个 dispatcher 的总碎片数固定断言为 64，混淆了单次 hook
与整包 dispatcher 的调用次数。失败日志未打印碎片总数，不能声称该次已观察到 128。
仅修改独立粒子夹具：直接调用一次生产 hook 时严格要求只委托黏土一次且产生 64 个碎片；
真实 dispatcher 另记录实际委托次数 `n`，要求 `n >= 1`、碎片总数严格为 `64*n`，并逐个验证黏土纹理及地形粒子类型。

夹具变更后的 JDK 25 构建 / 打包已成功，日志
`_work/upstream-round14-fixes/particle-dispatcher-probe-build.log` 为 `BUILD SUCCESSFUL in 22s`，
47 任务（8 执行、39 up-to-date），addon / 专服控制器仍分别通过 5 / 20 类 Java 17 检查。
此构建结果不替代修改后的完整客户端实际运行。接续审计中的两个上游差异候选仍在修复 / 验证，
本节不预记其通过，也不宣称最终发布包验收已完成。

## 406. P2 / P3：载具中键复制名称与扫帚登座扫描方向（AUD-79–80）

2026-12-10 续查锁定上游 `8a3ac5e9`，新增两项源码确认差异，当前已修改生产实现并补充独立专项 / 发布包控制器断言。
主目录 `_work/upstream-round14-fixes/vehicle-pick-bounds-build.log` 的 JDK 25 完整构建 / 打包与命名专项已通过，
`BUILD SUCCESSFUL in 3m 48s`，55 项任务（29 执行、26 up-to-date），配置缓存保存；
`VEHICLE_NAME_TAG_PASS scenarios=20 checks=152`。发布包两项新行为的整包验收仍按下述实际结果记录。

- AUD-79：上游 `AbstractEntityFromItem#getPickedResult` 直接返回 `getKilledStack()`，仅真实回收的
  `killEntity` 为掉落物复制实体自定义名。本端曾让回收调用带名称的 `getPickedResult`，同时使中键选取也带名。
  现将两条入口拆开：中键直接使用 `createDrop()`，真实潜行攻击回收单独复制名称。
  夹具补充双载具中键结果无名、NBT 重载与真实回收产物仍有名的断言；坐垫模型 / 座高 / 重力等设置仍由
  `createDrop()` 写入，不因名称规则丢失。普通触发是创造玩家对已命名坐垫 / 扫帚按中键，与潜行攻击回收分别观察。
- AUD-80：上游 `EntityBroom#pushEntities` 以 `expandTowards(0.5,0.1,0.5)` 查询女仆，
  只向 X / Y / Z 正方向延伸原盒；本端 `expand` 同时扩大两端，额外接受负 X / Z 侧盒外女仆。
  已改为目标原生 `AxisAlignedBB#addCoord(0.5,0.1,0.5)`，保持原有归属、乘客关系和可登座条件。
  发布包夹具新增中心、正 X / 正 Z、负 X / 负 Z 五个真实 World 更新场景，待检查生产扫帚是否按方向接受 / 拒绝登座。
  普通触发是同主可登座女仆从扫帚负 X 或负 Z 外侧接近，比较与正方向等距候选的自动登座边界。

这两项不改变 `EntityChair` 的玩家乘客门控：已骑其它实体的玩家普通点击空坐垫仍应保留原载具，
不将扫帚允许玩家换乘的独立规则扩展到坐垫。

上述生产包 SHA-256 为 `7671EF4FA52AFFF693F37F6B47222A744A98E3FBF5659D79401AC5FEF26CF90A`。
Java 17 完整专服首跑目录 `_work/maid-dedicated-acceptance/java17-20261210-140525-193/` 已通过
`DEDICATED_VEHICLE_PICK_RECOVERY_PASS cases=6 nativePick=true unnamedPick=true namedRecovery=true`；
随后在扫帚场景的 `release native world update actually ticks the broom` 断言失败，未产生 write PASS，read 未启动。

失败场景位于 `(624.5, 100, 608.5)`，目标原生 `World#updateEntityWithOptionalForce` 在调用实体更新前要求
周围 32 格区块均已加载。场景需要 X 区块 37–41、Z 区块 36–40；旧共享预载的 Z 上界仅为 39，
缺失 Z=40 整排，实体 `onUpdate` 未执行。仅补齐夹具局部预载与 `checkChunksExist` 前置断言，
保留真实 World 更新、ticks 递增和双向乘客关系检查，没有据此修改生产登座规则。

夹具修正后的 JDK 25 完整构建 / 两端打包通过 18s，47 项任务（8 执行、39 up-to-date），配置缓存保存；
addon / 专服控制器分别通过 5 / 20 类 Java 17 字节码检查，生产 SHA 不变。日志为
`_work/upstream-round14-fixes/broom-bounds-fixture-build.log`。随后重跑专服目录
`_work/maid-dedicated-acceptance/java17-20261210-142108-687/`，实际 Java 仍为 Temurin `17.0.21+9`，
生产 SHA 仍为 `7671EF4F…26CF90A`。本次两项新增检查均已执行通过：

- `DEDICATED_VEHICLE_PICK_RECOVERY_PASS cases=6 nativePick=true unnamedPick=true namedRecovery=true`；
- `DEDICATED_BROOM_BOARDING_BOUNDS_PASS cases=5 nativeWorld=true centre=true positiveXZ=true negativeXZ=false`。

后续原有取消放置场景在 `release vehicle item use succeeds despite native join cancellation` 失败，
write 未产生 PASS，read 未启动；本次不得记为专服整体验收通过。新增回收检查只将已核验的掉落物 `setDead`，
但目标 `Chunk#getEntitiesWithinAABBForEntity` 不过滤死亡实体，直到下一次 World 更新才会清除区块条目；
后续同 tick 的坐垫放置检查会仍看到原场地内的回收物。夹具现先移走已核验掉落物再按原生方法移除，
与已有载具清理一致；未删除生产碰撞检查、取消场景或消费断言。

该夹具修正与后续推荐音效包 GUI 小片一起完整构建 / 打包通过，日志
`_work/upstream-round14-fixes/sound-recommendation83-build.log`：3m32s，47 任务（22 执行、25 up-to-date），
配置缓存保存。后续 GUI 改动使生产 SHA 变为 `F4E38EFC10B1200690E8136283424AC3375C690F419BB55B91D8E551539F1979`，
此构建不替代修正后的完整专服、客户端及后续切片验收。

## 407. P2 / P5：空白照片凿制、底座渲染及旧照片迁移（AUD-81）

2026-12-10 在独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-empty-photo/TouhouLittleMaid-GTNH`
完成。上游凿子只检查副手为照片，读取空 MaidInfo 后仍凿制；雕像 TESR 先绘底座，仅可解析实体 ID 才绘实体。
本端已删除凿子非空数据门控，并让无 Backhand 的库存回退接受实际存在的空白照片；照片仍不消费。
TESR 用目标原生 EntityList 验证女仆注册 ID，空白、局部无 ID、未知 ID 仅绘底座。

上游相机在 saveWithoutId 后显式补注册 ID；本端旧 writeToNBT 照片从未写 ID。现新照片写实际注册名，
旧完整快照只有同时含 UUIDMost / UUIDLeast（long）、MaidSkin（string）、MaidFlags / MaidExperience（数值），
且没有显式 ID 时才补本端女仆注册名；返回副本，原照片及 tile 输入 NBT 不变。已有未知 ID 不迁移。
此兼容层保护旧存档，不把空白或局部数据伪装成默认女仆；相机的既定 EntityMaid 范围未扩大。

负基线 `_work/empty-photo81-evidence/baseline.log` 为 BUILD FAILED（9m3s），
首个原生生存空白照片场景在 `native empty photo carves the clicked clay` 失败，result=FAIL。
初修 `_work/empty-photo81-evidence/fixed.log` 已通过四种空照片用物，随后夹具删除共享 NBT 的 ID 污染正控而失败；
已在删除前深拷贝，新增序列化断言直接读取原始 MaidInfo。下一次 `fixed-copy.log` 在进入专项前遇到
既有 Mesa 24.1.0 Angelica splash 着色器 `u_MVPMatrix` invariant qualifier 链接错误，不计功能结果。

最后用 Temurin JDK `25.0.5.1+2`、本地 Mesa 26.2.6 llvmpipe / DIRECT 路径串行执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/maid-statue-transform-smoke.gradle -I _work/empty-photo81-evidence/mesa26.gradle `
  -PstatueTransformDir=_work/statue-transform/empty-photo-fixed-mesa26 spotlessApply build runClient --console=plain
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/maid-statue-transform-smoke.gradle -I _work/empty-photo81-evidence/mesa26.gradle `
  -PstatueTransformBackhand=true -PstatueTransformDir=_work/statue-transform/empty-photo-backhand-mesa26 `
  spotlessApply build runClient --console=plain
```

本地 init script 仅设置 GALLIUM_DRIVER、Mesa PATH 及既有 Java17 字节码的 Mesa preloader agent；
不加入生产依赖，不关闭 configuration cache。两次日志为 `_work/empty-photo81-evidence/fixed-mesa26.log`
和 `backhand-mesa26.log`，分别 BUILD SUCCESSFUL 3m8s（39任务，4执行）及2m（39任务，1执行），配置缓存保存，
两目录 result.txt 均 PASS。Backhand 实际加载记录与 marker 分别为 false / true，没有仅靠属性推定已加载。

两次均通过 `MAID_STATUE_PHOTO_ID_PASS`（实际 ID `touhou_little_maid.maid`）、四种
`MAID_STATUE_EMPTY_PHOTO_CASE` 和 `MAID_STATUE_EMPTY_PHOTO_PASS cases=4`，覆盖生存 / 创造×无根 NBT / 空 MaidInfo、
原生 ItemInWorldManager 用物、源栈 NBT、照片保留、耐久、成就及 tile 重载；空 / 局部 / 未知 ID 的实际 TESR
与底座像素完全相等，有效 ID 和完整旧 tile 则保持模型像素。原16种尺寸 / 朝向检查也保留，
`MAID_STATUE_TRANSFORM_PASS checks=255 / 258 nativeChisel=16 ... pixelEquality=true`。

每目录归档20张截图；已分别查看空底座与 BIG-0 有效模型正控，确认底座可见且模型仍绘制。
本专项不代替最终合并发布包的 Java17 完整 GTNH 双端验收；本机 OpenAL 未取得默认输出设备，
未将本次渲染专项写为声音听测通过。

## 408. P3：娱乐座位只按日程检查，移除棋局额外超时（AUD-82）

续查上游 `EntitySit#tickMaid` 的完整 Brain 调用链后，确认第 404 节三例尚未覆盖的两条普通可达差异。
上游座位每 20 tick 读取 `EntityMaid#getScheduleDetail`，该方法按 DAY / NIGHT / ALL 及世界日间时间直接计算
WORK / IDLE / REST；它不读取当前 Brain 的 PANIC 活动。受伤会使 `MaidPanicTask` 激活 PANIC，
但真正的 `MaidRunAwayTask` 离座需要其父行为要求的 `NEAREST_HOSTILE` 记忆存在。因此空闲女仆仅受伤、
附近没有可见苦力怕时，上游仍允许保留娱乐座位；本端额外 hurt / PANIC 早退及 20 tick 的 `getBaseActivity`
会把她踢下座。另一本端棋盘座位的 6000 tick 上限在上游座位、寻棋任务及棋局记录管理器中均无对应规则，
ALL 工作日程下正常长对局可被任意中断。

生产已修复并通过下述构建与运行验证：娱乐与棋盘的 20 tick 检查直接调用
`maid.getSchedule().getActivityAt(worldTime)`，映射上游纯日程；`MaidBrain#getBaseActivity` 及其余调用者
继续保留 PANIC 语义。普通娱乐座位移除额外 PANIC / hurt / 坐姿 / 死亡直接门控，棋盘移除 hurt 与 6000 上限，
保留方块 / 棋盘 TE 失效清理。真实危险下座仍由 Brain 的可见 hostile 逃跑路径负责。
本片没有改变床以专用 `EntitySit` 映射上游 sleeping、家庭餐使用计时及长食物延后离座的已记录降级边界。

当前发布包控制器保留原三例，并扩展为七组检查：

- IDLE 任意娱乐座位、WORK 棋局 opt-in、默认任务在第 19 / 20 tick 的拒绝边界；
- 真实 `attackEntityFrom` 导致生命下降、原生 hurt 与 PANIC，但无 hostile 时，娱乐座位和棋盘均跨检查保持骑乘；
- ALL 工作棋局实际执行超过 6000 次原生座位更新，确认不再因旧超时离座；
- 仍处 PANIC 时切到纯 REST 日程，确认检查后离座；
- 生成真实可见苦力怕，等待原生传感器感知，确认 Brain 逃跑处理实际解除双向乘坐关系。

实际通过 marker 为 `DEDICATED_JOY_SEAT_LIFECYCLE_PASS cases=7`，包含
`hurtNoHostile=true longBoardUpdates=6002 pureSchedule=true actualHostile=true rest=true`。
没有反射设置座龄或直接注入 hostile 记忆；长对局检查是固定世界日程下的同步原生实体更新，
不宣称已等待五分钟、进行自然完整棋局或真实 socket 联机。

主目录 Temurin JDK `25.0.5.1+2` 沿第 409 节相同命令执行完整构建与两端打包，日志
`_work/upstream-round14-fixes/joy-seat82-build.log` 为 `BUILD SUCCESSFUL in 2m 2s`，
47 任务（28 执行、19 up-to-date），配置缓存保存；独立 addon / 专服控制器仍有 5 / 20 类 Java 17 检查。
产物 `build/libs/touhou_little_maid-565c85a-master+565c85a102-dirty.jar` 的 SHA-256 为
`F3E86BF344D211D1A16EA5666149855BE20B3A0899B378B49809FB69698BC3D0`。

沿第 404 节命令将该包交给 Java 17 完整 GTNH 专服，隔离目录
`_work/maid-dedicated-acceptance/java17-20261210-144642-133/`，runtime 确认 Temurin `17.0.21+9`。
`dedicated-result-write.txt` / `dedicated-result-read.txt` 均为 PASS，runner 正常退出 0 并输出
`DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`。write 实际通过上述七组 marker，以及第 406 节载具复制 / 回收、
扫帚五方向、取消加入结算检查；read 通过照片落点、跨 JVM NoAI、备份重启恢复及铁砧实体重载。

本地独立 verifier 复核 220 个实际运行 JAR（219 顶层、1 嵌套）、221 个源输入及其 SHA，
217 个保留来源和 3 个注入包；补充精确七组 / 复制回收 / 方向 / 非零偏移 marker 后，
`final-verification.json` 为 PASS。此包的结构 / 许可证检查也已通过，6824 条目、4375 类、
Java 8 基础字节码及 Java 17 / 21 / 25 多版本选择有效。以上不替代最终合并包的完整客户端验证，
也不宣称真实 socket、自然五分钟棋局、系统 IME、真人听测或性能达标。

## 409. P4：模型推荐缺失音效包的选择行为（AUD-83）

上游 `client/gui/entity/model/MaidModelGui#notifyModelChange` 对非空推荐音效包 ID 直接发消息；
本端 GUI 原额外要求客户端已加载该包。现仅将 `MaidSoundPacks.exists` 改为既有 `isValidId`，
与消息 handler 和实体 setter 一致，合法但未安装的推荐包也会保存，缺失内容仍按既定规则静音。
空值和既有 ID 格式边界保留，不新增网络协议或资源下载。

实际使用 Temurin JDK `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle `
  spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke --console=plain
```

日志 `_work/upstream-round14-fixes/sound-recommendation83-build.log` 为 `BUILD SUCCESSFUL in 3m 32s`，
47 任务（22 执行、25 up-to-date），配置缓存保存；独立 addon / 专服控制器的 5 / 20 类通过 Java 17 字节码检查。
产物 SHA 为 `F4E38EFC10B1200690E8136283424AC3375C690F419BB55B91D8E551539F1979`。

此为低影响 GUI 条件修正，复用原消息与合法性检查，没有另立测试套件。已静态核对现有模型 UI 与声音专项没有
依赖旧门控的断言；本节没有声称未安装推荐包已通过真实客户端发包或当前包完整 GTNH 双端验收。

## 410. P4 / P6：系统 IME 本轮原生工具预检

2026-12-10 重新读取 computer-use skill、guidance、API 与 confirmations，`@oai/sky` 成功初始化。
第一次 `list_apps` 返回请求超时；等待 2 秒后重试仍超时；重置会话、重新初始化后的第三次调用返回同样超时。
本轮未取得唯一目标游戏窗口，未发送游戏键盘 / 鼠标输入，也未执行系统输入法组合、候选选择或焦点切换。

这些结果只记录当前工具预检障碍，不计为 IME 成功或游戏 IME 功能失败；
系统 IME 仍待取得实际目标窗口后单独验证，不将完整 Unicode / SDL 文本注入替代系统输入法操作。

## 411. P2：已有载具玩家换乘娱乐方块座位（AUD-84）

2026-12-10 对照锁定上游 `8a3ac5e9` 的 `BlockJoy#use` 及精确官方 1.20.1 /
Forge 47.2.0 的方块用物与 `Entity#startRiding` 调用链，确认键盘 / 书架 / 电脑的玩家交互不拒绝
已有载具。此处与上游 `EntityChair` 明确要求玩家未乘坐的坐垫交互规则不同。
本端只为玩家移除两处额外拒绝，保持女仆 AI 已乘坐与登座冷却门控。

独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-joy-player-transfer/TouhouLittleMaid-GTNH` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/joy-player-transfer-smoke.gradle `
  spotlessApply build compileJoyPlayerTransferRegressionJava runServer --console=plain
```

实际 Java 为 Temurin `25.0.5.1+2`，沿用默认 configuration cache。
同一夹具先对未修复生产实现执行：三类娱乐方块的持物、已占用、外层 Forge 取消、步行、
女仆已有载具和女仆登座冷却共 18 组对照均通过，随后首个已乘坐玩家点击空闲键盘的成功断言失败。
证据为该树 `_work/joy84-evidence/baseline.log`，`BUILD FAILED in 9m 34s`，隔离目录
`_work/joy-player-transfer-smoke/run-1796886288524/result.txt=FAIL`。该失败包含首次 RFG 准备开销，
不视为构建或测试通过。

修复后同命令 `BUILD SUCCESSFUL in 2m 36s`，37 任务（15 执行、22 up-to-date），配置缓存保存；
日志为 `_work/joy84-evidence/fixed.log`，新目录
`_work/joy-player-transfer-smoke/run-1796886952736/result.txt=PASS`。实际 marker：

```text
JOY_PLAYER_TRANSFER_PASS scenarios=30 checks=256 nativeBlockUse=true joy=keyboard/bookshelf/computer mounts=chair/broom modes=survival/creative onFoot=true held=true occupied=true blockCancel=true maidRiding=true maidCooldown=true
```

12 个正例覆盖三类方块、原坐垫 / 扫帚、生存 / 创造组合。全部走真实 `ItemInWorldManager`
方块用物入口，验证原生 Forge 方块事件、恰好一个生产 `EntitySit` 加入、世界索引和 TE 座位记录，
以及新旧载具的双向乘客关系。18 组对照保留原先拒绝与步行行为；夹具没有直接给玩家改骑乘字段。
所用 `EntityPlayerMP` 的内存网络接收器不建立实际 socket，不能据此声称真实联机包或客户端交互已验证。

另在 `DedicatedBehaviorChecks` 补齐三类方块从扫帚换乘的实际方块用物检查，
runner 必须发现完整 marker
`DEDICATED_JOY_PLAYER_TRANSFER_PASS cases=3 nativeBlockUse=true oldDetached=true targetMounted=true actualSocket=false`。
本节的独立专项没有执行该发布包控制器；JDK 25 打包检查与最终 Java 17 完整 GTNH 实际运行分别记录，
不将控制器存在当作运行通过。

控制器补充后以同一 JDK 执行 `-I scripts/maid-dedicated-acceptance.gradle spotlessApply build
verifyMaidDedicatedAcceptanceJars --console=plain`，日志 `_work/joy84-evidence/controller-build.log`
为 `BUILD SUCCESSFUL in 1m 3s`，43 任务（11 执行、32 up-to-date），配置缓存保存；
独立 addon / 控制器分别有 5 / 20 类通过 Java 17 字节码检查。
`git diff --check` 和专服 runner PowerShell 语法解析通过，本节仍不预记最终发布包控制器实际运行结果。

## 412. P2 / P5：稻草人真实放置朝向、非对称碰撞及模型基准（AUD-85）

上游 `BlockScarecrow#getStateForPlacement` 使用玩家水平同向，原生 yaw 0 / 90 / 180 / 270 对应
SOUTH / WEST / NORTH / EAST。本端原先放置相反 metadata，又以相反模型基准渲染，外观偶然抵消，
但上半非对称碰撞和射线仍处于反侧。现将放置映射改为 `{1,2,0,3}`，渲染按上游 blockstates
SOUTH=0、NORTH=180、WEST=90、EAST=270 解释已有方向值；法线以零原点旋转，避免对侧光错误应用模型平移。
没有修改模型 / 纹理资产或引入新依赖。已有方块继续使用保存的方向，其模型会改为与碰撞一致；
不按无法恢复的历史玩家 yaw 猜测翻转存档。

独立工作树 `_work/scarecrow85/baseline-build.log` 的 JDK `25.0.5.1+2` 完整构建及新专项编译通过，
8m50s、43 任务（42 执行、1 up-to-date），配置缓存保存。
随后在未修改生产的状态下执行真实客户端负基线：`_work/scarecrow-facing/baseline/result.txt=FAIL`，
`baseline.log` 为 `BUILD FAILED in 2m 11s`，错误为 `both native halves face the player yaw=0`。
此前真实生存 `ItemInWorldManager#activateBlockOrUseItem` / `ItemBlock` 已创建上下半体并消费物品，
首个玩家 yaw 0 的 metadata 检查即暴露旧相反映射；未将该失败伪记为渲染或碰撞检查已执行。

生产修复后首跑 `_work/scarecrow-facing/fixed/` 已通过四方向服务端放置 / 碰撞 / 射线 marker，
但客户端等待测试位置的区块 metadata。合成测试玩家没有真实 socket / 区块订阅，真正客户端出生在别处，
该等待不能证明生产同步失败。停止该次测试进程并保留日志；仅将服务器真实放置后的八个 metadata
快照通过只读 `IBlockAccess` 交给实际客户端 handler，光照等其余查询委托真实客户端世界。
没有修改生产同步代码或用预期 metadata 替代放置结果。客户端 bootstrap 保留 12000 tick 有限上限。

随后执行以下命令，完整构建、控制器验证及客户端专项均成功：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  "-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" `
  -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-scarecrow-facing-smoke.gradle `
  -I _work/scarecrow85/mesa26.gradle -PscarecrowFacingDir=_work/scarecrow-facing/fixed-snapshot `
  spotlessApply build verifyMaidDedicatedAcceptanceJars runClient --console=plain
```

本地 `mesa26.gradle` 沿用既有 Java 17 兼容预加载 agent、Mesa `26.2.6` / llvmpipe、DIRECT 路径，
不关闭配置缓存；默认旧 Mesa 的 FFP shader 链接问题不通过修改生产渲染绕过。
修复后的客户端专项从四方向真实生存 ItemBlock 放置开始，检查两半 metadata 和消费、
原生 World 占用 / 空隙碰撞扫描及非对称部位射线；客户端通过 `RenderingRegistry` 实际注册 handler
提交上下半 8 份 Tessellator 网格，按随附模型第一元素及上游 blockstates 的独立预期检查首个顶点，
另检查侧面轴向着色、实际 GL 绘图非空和四张截图。此范围不等于所有模型顶点 / 纹理的穷尽像素比较。

`_work/scarecrow85/fixed-snapshot.log` 为 `BUILD SUCCESSFUL in 1m 52s`，48 任务（6 执行、42 up-to-date），
配置缓存保存，退出 0；`_work/scarecrow-facing/fixed-snapshot/result.txt=PASS`。实际输出：

```text
MAID_SCARECROW_PLACEMENT_PASS cases=4 nativeItemBlock=true survival=true bothHalves=true worldCollision=true worldRay=true
MAID_SCARECROW_FACING_PASS checks=135 nativePlacement=4 registeredMeshes=8 worldCollision=true worldRay=true modelVertex=true axisShade=true screenshots=4
DEDICATED_JAR_JAVA17_PASS tlm-independent-backpack-addon.jar classes=5
DEDICATED_JAR_JAVA17_PASS tlm-dedicated-acceptance.jar classes=21
```

逐张查看 `screenshots/scarecrow-yaw-0.png`、`scarecrow-yaw-90.png`、`scarecrow-yaw-180.png`、
`scarecrow-yaw-270.png`，四方向模型、底座与随模型旋转的小物件可见，未出现空白 / 裁剪；
这些是独立受控帧缓冲绘图，不能据此声称实际区块网格跨 socket 同步已验证。

发布包专服控制器另加入原生四方向放置 / 碰撞 / 射线检查，要求精确 marker
`DEDICATED_SCARECROW_FACING_PASS directions=4 nativeItemBlock=true collision=true ray=true`。
当前只准备并构建该控制器，最终合并包的 Java 17 完整 GTNH 专服实际执行由最终验收另记；
不据开发客户端专项外推真实 socket、性能、系统 IME 或真人听测通过。

## 413. P2：女仆床原生活塞破坏与配对清理（AUD-86）

2026-12-10 对照锁定上游 `block/BlockMaidBed#getPistonPushReaction` 的 `DESTROY`，
以及目标 `BlockPistonBase#canPushBlock` / `tryExtend` 的源码，确认 1.7.10 的对应入口为
`Block#getMobilityFlag() == 1`。该分支在 TE 不可推判断之前接受破坏，先正常掉落再移除目标块；
本片仅补齐女仆床的该 override，继续由已有彩色掉落和配对半体清理处理其余行为。

独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-bed-piston/TouhouLittleMaid-GTNH`
先对旧生产加入专项并完整构建。中断后恢复的首次 `shadowJar` 因该树 SnakeYAML 展开缓存中
`BlockEndToken.class` 为 0 字节而失败，原共享 JAR 同条目为 725 字节；坏展开缓存已保存在本地
`_work/bed86-evidence/truncated-snakeyaml-expansion`。没有修改依赖或共享缓存；
重新解压后 `baseline-build-recovered.log` 为 `BUILD SUCCESSFUL in 1m 30s`，
36 任务（3 执行、33 up-to-date），专项编译 / Checkstyle 通过，配置缓存保存。

随后用 Temurin `25.0.5.1+2` 执行旧生产负基线：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-bed-piston-smoke.gradle runServer --console=plain
```

`_work/bed86-evidence/baseline.log` 为 `BUILD FAILED in 4m 14s`，
`_work/maid-bed-piston-smoke/run-1796891753792/result.txt=FAIL`。
四朝向未通电床及普通 / 黏性活塞被黑曜石阻挡共六组对照均先通过；
首个 yaw 0、床头、普通活塞通电场景在等待 6 次自然世界 tick 后，
准确失败于 `native powered piston destroys the bed and extends`，不是启动或编译失败。

修复后将物理场景抽为 `DedicatedBedPistonChecks`，独立 wrapper 保留 22 场景，
标准发布包控制器 write 阶段复用四例并按自然 tick 逐步执行；共享 helper 不写结果文件、不拥有关闭服务器权限。
首次修复运行 `_work/bed86-evidence/fixed.log` 在六组对照后进入真实掉落链，
因 helper 初版为 package-private，Forge 跨 classloader 的 ASM 事件调用抛出 `IllegalAccessError`，
该次 `BUILD FAILED in 6m 4s` 不算通过。将 helper 明确设为 public，并将掉落监听限制在测试场地；
新一次完整构建 / 控制器打包及专项另记，不用这次旧编译产物外推最终源码。

当前源码稳定后执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-bed-piston-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle `
  spotlessApply build verifyMaidDedicatedAcceptanceJars runServer --console=plain
```

`_work/bed86-evidence/fixed-public.log` 为 `BUILD SUCCESSFUL in 2m 31s`，
46 任务（10 执行、36 up-to-date），配置缓存保存，退出 0；
`_work/maid-bed-piston-smoke/run-1796892620864/result.txt=PASS`，服务端正常保存并卸载三维度。
两份 fixture 编译产物时间均晚于最终源文件，确认 public / 场地过滤已实际重编。
实际输出：

```text
MAID_BED_PISTON_PASS scenarios=22 checks=415 nativeRedstone=true naturalWorldTicks=true halves=head/foot directions=4 pistons=normal/sticky colors=7 singleDrop=true orphan=false retraction=true controls=unpowered/obsidian
DEDICATED_JAR_JAVA17_PASS tlm-independent-backpack-addon.jar classes=5
DEDICATED_JAR_JAVA17_PASS tlm-dedicated-acceptance.jar classes=24
```

16 个破坏场景覆盖四朝向 × 床头 / 床脚 × 普通 / 黏性活塞，轮换七个受支持颜色；
六个对照与负基线相同。每例经真实生存 ItemBlock 建立两半及床头颜色、消费实际物品，
放置相邻红石方块并自然等待 6 tick 检查活塞伸出，再撤电等待 6 tick 检查收回。
记录实际 EntityItem 加入世界，核对恰好单份床、原色、真实世界索引，且两半 / TE / 移动块没有残留。
夹具未直接调用活塞事件或 tick 方法，也未以写 metadata 制造伸出结果。

标准发布包 write 控制器另复用四例自然物理链，runner 强制要求：

```text
DEDICATED_BED_PISTON_PASS cases=4 nativeRedstone=true naturalWorldTicks=true halves=head/foot pistons=normal/sticky singleDrop=true orphan=false retraction=true
```

本次命令只构建 / 校验该发布包控制器，没有实际启动完整 GTNH Java 17 双阶段；
最终同 SHA 的 write / read 实际执行另行记录。生存测试玩家使用内存网络接收器，
本节不证明真实 socket、客户端动画 / 像素、性能、系统 IME 或真人听测通过。

## 414. P2 / P4：熔炉背包空桶燃料槽与原生交互限额（AUD-87）

锁定上游 `inventory/container/backpack/FurnaceBackpackContainer#FurnaceBackpackFuelSlot` 允许燃料或空桶，
对空桶的 item-aware limit 为 1，煤等普通燃料保留正常容量。本端原先沿用原生熔炉 inventory 的燃料判断，
因此空桶被拒绝。目标 `Slot` 只有无参数 `getSlotStackLimit`，原生数字键交换还绕过该限额；
已给专门 FuelSlot 增加空桶资格和当前 cursor 限额，对 Shift 和数字键使用实际 incoming item 限额，
数字键适配只给既有 armor 与此 FuelSlot opt-in，普通槽仍走原生分支。

读过实际 patched Minecraft `TileEntityFurnace`、`Slot` 和 `Container`，未引入现代库存 API。
独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-backpack-entry/TouhouLittleMaid-GTNH`，
Temurin `25.0.5.1+2` / 默认配置缓存。未修复生产的真实负基线 `_work/backpack-entry-evidence/aud87-baseline.log`
为 `BUILD FAILED in 59s`，隔离目录 `_work/maid-furnace-fuel-slot-smoke/run-1796892837485/result.txt=FAIL`。
煤 64、熔岩桶、木棍 64 与非燃料对照通过，随后首个空桶左键插入断言失败；不是启动或编译失败。

修复后执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-furnace-fuel-slot-smoke.gradle `
  spotlessApply build verifyMaidDedicatedAcceptanceJars --console=plain
```

`_work/backpack-entry-evidence/aud87-fixed-build.log` 为 `BUILD SUCCESSFUL in 4m 2s`，
45 任务（23 执行、22 up-to-date），配置缓存保存；完整生产构建、专项编译 / Checkstyle 和
Java 17 addon 5 / controller 21 类字节码检查通过。

修复后专用熔炉窗口单独执行（未与其它 `runServer` 夹具并行，避免一个 init script 的 smoke 关闭共享服务器）：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-furnace-fuel-slot-smoke.gradle `
  spotlessApply build verifyMaidDedicatedAcceptanceJars runServer --console=plain
```

先前将 armor 与 fuel 两个独立 `runServer` init script 合并执行时，armor 先正常关闭共享服务器，
燃料夹具未运行，故该次 `BUILD FAILED` 不作为生产断言；独立重跑目录
`_work/maid-furnace-fuel-slot-smoke/run-1796918749823/result.txt` 为 `PASS`。
实际日志 `_work/backpack-entry-evidence/aud87-fuel-standalone.log` 为 `BUILD SUCCESSFUL in 1m 32s`，
46 任务（6 执行、40 up-to-date），配置缓存保存；日志 marker 为：

```text
MAID_FURNACE_FUEL_SLOT_PASS scenarios=12 checks=53 nativeSlotClick=true bucketLimit=1 coalLimit=64 left=true right=true hotbar=true shift=true drag=true collect=true
```

覆盖空桶左右键 / NBT 守恒、普通煤 / 熔岩桶 / 木棍燃料容量、无效物品、cursor 交换、数字键、Shift、
拖拽、取消拖拽、收集 / 丢弃及已有护甲热键回归。此前独立 `MaidArmorInsertionSmoke` 同一日志
`aud87-specialized.log` 已有 `MAID_ARMOR_INSERTION_PASS scenarios=8 checks=95`；
所有运行均为真实 FML 原生容器入口，内存网络 / `actualSocket=false` 边界仍保留。

发布包控制器另在真实 FML 熔炉窗口加入 cursor 空桶 16→1+15、cursor 持桶时 Shift 煤 64、
数字键桶替换与旧煤守恒，并要求完整 marker
`DEDICATED_FURNACE_FUEL_SLOT_PASS nativeSlotClick=true cursor=true shift=true hotbar=true bucketLimit=1 coalLimit=64 nbt=true actualSocket=false`。
本节开发专项不等于该发布控制器已在 Java 17 完整 GTNH 执行；最终合并包实际运行另记。
`git diff --check` 与 runner PowerShell AST 通过，未将无 socket 的原生交互外推为真实多人客户端验收。

## 415. P2：熔炉 / 流体背包取下时专用槽掉落语义（AUD-88）

上游 `FurnaceBackpack#onTakeOff` / `TankBackpack#onTakeOff` 使用女仆原生掉落函数逐个弹出机器专用槽；
背包主体才归还玩家。旧端将机器槽先收进 `collect`，导致这些矿石、燃料、产物及流体容器成为玩家库存内容。
旧生产负基线 `_work/backpack-entry-evidence/aud88-baseline.log` 已启动真实 Forge 世界并运行生产玩家交互，
通过普通背包主体移除准备后，在验证专用槽未进入主人可用库存时失败，证明失败来自目标行为而非启动 / 编译。

修复对真实 FML 玩家交互先归还主体物品，再在旧类型仍附着时按专用槽原顺序调用女仆原生掉落，最后清空槽、
重置炉进度 / 水箱流体与背包 ID。流体快照留在返还水箱背包中；主体归还被 Forge 取消时不卸背包、
不掉专用槽、不损耗剪刀，可在容量恢复后重试。死亡路径继续通过 tombstone hook 收纳内容。

Temurin `25.0.5.1+2` 完整构建及控制器打包命令在独立工作树执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  spotlessApply build compileMaidBackpackUnloadRegressionJava verifyMaidDedicatedAcceptanceJars --console=plain
```

最终执行日志 `_work/backpack-entry-evidence/aud88-fixed-build.log` 为 `BUILD SUCCESSFUL in 19s`，
45 任务（9 执行、36 up-to-date），配置缓存保存；生产完整构建、卸载回归编译和控制器 / addon
Java 17 字节码检查均通过。

修复后使用隔离真实 FML 专项，重复运行目录
`_work/maid-backpack-unload-smoke/run-1796924432524/result.txt` 和
`_work/maid-backpack-unload-smoke/run-1796925523371/result.txt` 均为 `PASS`；第二次在最终 build / 控制器打包后
重跑，Gradle 日志为 `BUILD SUCCESSFUL in 39s`。最新服务端日志 marker 为：

```text
MAID_BACKPACK_UNLOAD_PASS scenarios=18 checks=579 nativeInteraction=true furnace/tank=true survival/creative=true shears/replacement=true maidDrop=true pickupDelay=10 capture=true joinCancel=true tombstone=true
```

18 场景覆盖炉 / 水箱、创造 / 生存、剪刀 / 更换背包、Forge 拒绝掉落实体、主体物品归还取消及重试、
取下后数据清空、流体保留、死亡墓碑和原生 pickup delay / capture 语义。附加扩展背包服务器回归目录
`_work/backpack-extension-smoke/server-1796924607477/result.txt` 为 `PASS`，包括 NBT / GUI / 遗留数据、
取消归还的库存守恒与重试、死亡行为。

发布包 `DedicatedBackpackChecks` 已加入炉 / 水箱、创造 / 生存、剪刀 / 替换、主体归还取消重试、
Forge 取消地面掉落与死亡墓碑检查；`scripts/run-maid-dedicated-acceptance.ps1` 已将精确卸载 marker 设为
write 阶段必需项，并由 controller JAR Java 17 字节码检查覆盖。**此处没有声称控制器已在
Java 17 完整 GTNH 发布包中实际执行**；最终合并 JAR、完整包双阶段与哈希证据仍须在整包验收中记录。

## 416. P6：9418068 固定发布包完整 GTNH 双端验收

2026-12-10 在主目录 `9418068` 干净检出执行本地编排脚本
`_work/upstream-round14-fixes/run-integrated-acceptance.ps1 -SourceCommit 9418068`。
它先用 Temurin `25.0.5.1+2` 执行以下构建，随后将同一个生产 JAR 分别交给正式双端 runner：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle `
  spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke --console=plain
```

`_work/upstream-round14-fixes/integrated-9418068.log` 为 `BUILD SUCCESSFUL in 1m 58s`，
47 任务（28 执行、19 up-to-date），配置缓存保存；构建前后均检查工作区干净。
固定输入 `build/libs/touhou_little_maid-9418068.jar` 的 SHA-256 为
`B3E845B6DD076D75A861730833343EC9BCC89ADDEA91D1666224F106D6A93669`，长度 30,513,786 字节。
`final-jar-check-9418068.json` 为 PASS：完整解压读取 6,824 条目，检查必需资源与许可、
无测试类混入及 4,375 类字节码；base 不高于 Java 8，Java 17 / 21 / 25 的 MR 选择有效。

专服调用 `scripts/run-maid-dedicated-acceptance.ps1`，参数为
`-JavaExecutable _work/gradle-home/jdks/eclipse_adoptium-17-amd64-windows.2/bin/java.exe -JavaMajor 17`
`-ReleaseJar build/libs/touhou_little_maid-9418068.jar`
`-SourceServerDirectory _work/full-pack-smoke/server-2.9.0 -SkipBuild -TimeoutSeconds 1800`。
实际 Java 为 Temurin `17.0.21+9`；隔离目录
`_work/maid-dedicated-acceptance/java17-20261210-153727-041` 的 write / read 均 PASS 并正常停止。
再执行本地 `verify-final-dedicated.ps1 -Run <该目录> -Jar <固定输入> -SourceCommit 9418068`，
逐份核对源输入 / 运行副本 SHA 和双阶段日志，`final-verification.json` 为 PASS：
221 源输入、217 保留来源、3 注入、220 运行 JAR，以及 22 个本轮关键 marker。
AUD-84 三类娱乐方块实际换乘、AUD-85 四方向真实稻草人放置 / 碰撞 / 射线和 AUD-82 七组座位生命周期
均已由发布包控制器执行；这补足第 411–412 节当时尚未执行的整包证据。

客户端由本地 `run-final-client.ps1` 调用 `scripts/run-maid-full-pack-smoke.ps1` 的 visual / 1 名模式，
同样使用上述 Java 17 与生产 SHA，Mesa `26.2.6` / llvmpipe 和既有 Mesa 预加载 agent。
隔离目录 `_work/maid-full-pack-smoke/visual-1-20261210-154841-800` 为 PASS，正常关闭；
归档 `runs/20261210-155635-621/count-1`。
本地 `verify-final-client.ps1 -Run <该目录> -Jar <固定输入> -SourceCommit 9418068` 实际执行通过，
`final-verification.json` 核对 243 运行 JAR、241 官方来源 SHA、14 必需 marker 与 21 张截图。
控制器 SHA 为 `983D5A0F7761BF798D6C7E395A4E1DC40FF7793C066CE96BEBB8426BEBC5EFC6`。
定位矩阵、背部 / 头部附件、旗帜、254 模型 / 16 页图集、四 GUI 与 complete 均通过，未出现 `MAID_CLIENT_FAIL`。
粒子实际 marker 为：

```text
MAID_GARAGE_KIT_RELEASE_PARTICLE_PASS checks=430 hitSides=6 directFragments=64 dispatcherClayCalls=2 dispatcherFragments=128 clay=true
```

21 张原始截图已逐张查看，记录在本地 `client941-screenshot-review.md` / `.json`。
实际组成是 16 页附件、四个不同 GUI 和一张完全重复的声音页；最后截图尚未刷新世界帧缓冲，
不能当作独立世界场景图。主体 / 装备可见，未见空白模型槽或明显缺纹理；
图集按头高缩放，部分大翼 / 特效越格或被页边缘裁剪，不能宣称所有装饰完整无裁剪。
声音页未选择包，空预览符合 `selectedPack` 条件；此图不证明播放听感。

上述为该固定 SHA 的完整包回归证据，不能外推后续床 / 背包等代码或新的性能改动。
控制器使用内存网络接收器，相关 marker 的 `actualSocket=false` 保持原边界；
本轮日志显示 OpenAL 默认设备初始化失败并降为 NoSound，未完成真人听测。
系统 IME 也未执行，工具预检障碍见第 410 节；大量同屏性能另行采样验收。

## 417. P6：补足附件图集 / 世界帧与性能预热夹具

第 416 节逐张查看发现附件图集按头高缩放，大翼和特效可能越格 / 触页边缘；
最后一张截图仍是声音页。此处仅修改测试夹具，保留原有 16 页，并为 35 个明确选择的装饰模型及
全部 Cirno 系列运行时变体添加独立前 / 后视图。每面 1536×1280，从放大视图开始按需缩小重绘，
绘图后检查非背景像素非空且四边至少留 48 像素，再添加标签与保存。
该像素边缘检查不代替人工逐张查看，也不证明每一动画帧的完整包围范围。

世界截图在关闭 GUI 后等待至少两个实际 `RenderTickEvent.END`，且原始女仆 UUID 已经过
模型存在的渲染事件，使用固定外部相机保存为 `world-scene.png`。
正式完整客户端 runner 强制发现附件 / 独立视图 / 世界帧 / 四 GUI / complete marker，
核对独立截图数与两视图 / 模型关系，并拒绝世界图与其它截图 SHA 相同。

另为性能模式加入可选 `-Dtlm.client.warmup=true`：客户端全数量同步后，原有圆形跟随仍持续运行，
至少 200 server tick、120 个实际 END 帧可见女仆模型、30 秒三门槛同时满足后开窗；
`warmupTicks` / `warmupFrames` / `warmupSeconds` 可配置。
采样长度由 `-Dtlm.client.sampleTicks=600` 等指定，默认仍为 200，未启用预热时保留历史默认窗口。
预热 begin / end 与采样 begin / end 明确记录 epochMillis、nanoTime、tick / 帧数与门槛。
开发 runner 可用 `-PmaidPerformance.warmup=true` / `-PmaidPerformance.sampleTicks=600` 等透传。
这些夹具变化本身不证明 FPS / tick 改善。

独立工作树 `C:/Users/zhou2008/.codex/worktrees/upstream-gallery-evidence/TouhouLittleMaid-GTNH`，
Temurin `25.0.5.1+2` 执行：

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  -I scripts/maid-client-smoke.gradle spotlessApply build packageMaidClientSmoke --console=plain
```

首次 `_work/gallery417-evidence/build.log` 为 `BUILD SUCCESSFUL in 8m 45s`，
38 任务（37 执行、1 up-to-date）；最后调整后 `build-final.log` 为 `BUILD SUCCESSFUL in 1m 18s`，
38 任务（4 执行、34 up-to-date）。两次配置缓存均保存，完整构建及专项编译 / Checkstyle 通过。
`git diff --check`、正式 runner PowerShell AST 和 35 个显式模型 ID 对照实际 pack JSON 均通过。
此时仅完成构建，尚未执行新 visual / 预热运行或查看新截图；不得将第 416 节旧控制器的结果当作本节运行证据。

接续后使用同一正式 runner 对 `9418068` 固定生产 SHA
`B3E845B6DD076D75A861730833343EC9BCC89ADDEA91D1666224F106D6A93669`
执行 visual 单人模式。目录 `_work/maid-full-pack-smoke/visual-1-20261211-001115-042/`
的本地 `final-verification.json` 为 PASS，runner archive 为
`runs/20261211-002052-636/count-1`，测试控制器 SHA 为
`EBF3F48D82A37F83381D78DF721C91588D6AFEBE14B954D5883BD34B17256EE8`。
103 张截图分为 16 页图集、82 张详情前后视图、4 张 GUI 和 1 张独立世界帧；
21 张 detail review sheet 已全部人工查看。未见空白模型或明显意外裁切；像素边缘门槛仍不能证明所有动画帧完整。
此运行只证明截图夹具在上述旧固定 SHA 上的行为，不能代替最终合并 JAR 的客户端验收，也没有执行性能预热采样。

## 418. P2 / P5：普通饰品附魔光效（AUD-89）

2026-12-10 读取锁定上游的 `ItemNormalBauble#isFoil`、`ItemDamageableBauble#isFoil` 及实际注册，
确认磁铁 / 静音两种普通饰品与耐久饰品一样始终发光；本端合并类原以是否存在耐久为条件。
只将 `ItemMaidBauble#hasEffect(ItemStack)` 改为 true，保留原耐久 / 修复规则。
另读取 `build/rfg/mcp_patched_minecraft-sources.jar` 的真实目标源码：
`Item#hasEffect(ItemStack,int)` 委托单参数方法，库存 / 掉落 / 持物渲染均通过 pass 敏感入口查询。

```powershell
.\gradlew.bat -g D:/Projects/TouhouLittleMaid-GTNH/_work/gradle-home `
  '-Dorg.gradle.jvmargs=-Xmx2G -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8' `
  spotlessApply build --console=plain
```

实际 Java 为 Temurin `25.0.5.1+2`，日志 `_work/upstream-round14-fixes/aud89-build.log`：
`BUILD SUCCESSFUL in 9m 23s`，34 任务（17 执行、17 up-to-date），配置缓存保存。
`git diff --check` 通过；未为这项单方法条件修正另建套件或启动游戏，
不将构建与调用链检查描述为实际光效像素验证。第 416 节的旧固定包证据不包含本修复。

## 419. P6：首轮 JFR 采样边界、线程身份与分析器兼容检查

2026-12-10 的 `9418068` 完整包性能运行仅用于调查热点，不作为稳定 A/B 基线或性能达标证据。
生产 SHA 与第 416 节相同。本地 `profile-baseline941/live-after-sample.jfr` 由 JFR consumer
投影为 `window.events.json`；实际 Client thread 的 Java ID 18 / OS ID 22220 与 thread dump
一致，JFR 保留创建时名称 `RFB-Main`，故使用该名字及 `Server thread` 选择角色。
直接按字面 `Client thread` 筛选为零不能解释为客户端零成本。

原始采样 marker 为 50 名全部移动、200 server tick、7 个实际渲染帧，7 帧可见女仆；
8.9819634 秒、0.7793396263 FPS、平均 tick 49.8359625 ms、尖峰 2814.084 ms。
客户端之后长时间停留 native 绘图，需要停止，缺少正常退出证据；
秒精度 FML 时刻推导的内缩窗口为 `16:24:36.018037–16:24:43 +08:00`。
选中 113 个 ExecutionSample、41 个 NativeMethodSample、92 个 ObjectAllocationSample。
客户端 native 30/36 样本的 leaf 为 `GL11C.nglDrawElements`；29/36 栈包含女仆 mesh 提交链。
样本同时含首次纹理 / 动画队列建立和世界后台工作，不能视为稳定每帧成本。
JFR 不能将该 native 工作直接分解为 GPU、软件驱动、上传或等待各自耗时。

本地分析器 `_work/upstream-round14-fixes/analyze-performance-jfr.py` 现优先读取唯一
`SAMPLE_BEGIN` / `SAMPLE_END` 的 epochMillis / nanoTime，并要求 SAMPLE 中四个边界字段
逐项相同；epoch 与单调时钟时长相差不得超过 50 ms，预热模式的 elapsedSeconds 还须在 10 ms 内一致。
存在部分新字段或时钟冲突时拒绝分析，不静默回退；旧 marker 保留原秒精度窗口逻辑。
JFR 事件使用 epoch 毫秒选窗，nanoTime 只核对时长，不视作 JFR 时间原点或纳秒精确边界。

以下实际局部验证使用 bundled Python `3.12.16`：

```powershell
& 'C:/Users/zhou2008/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe' `
  _work/upstream-round14-fixes/check-jfr-boundaries.py
& 'C:/Users/zhou2008/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe' `
  _work/upstream-round14-fixes/check-jfr-full-regression.py
```

`jfr-window-boundary-check.json` 为 PASS：旧窗口全部 10 字段一致、人工 epoch 30 秒窗口通过，
时钟冲突和缺少 BEGIN 两个负例均被拒绝。`jfr-window-full-regression.json` 为 PASS：
同一旧 `window.events.json` 走新旧窗口函数，top10000 不截断并按方法名比较后，
113 / 41 / 92 个事件、全部计数及分配权重一致；没有重复导出或重读大型全量事件 JSON。
这些仅证明本地分析器窗口逻辑 / 兼容性，不是新的 Minecraft 运行或优化结果。
第 417 节预热门槛仍须由新的实际运行证明，大量同屏性能待办继续保留。


## 420. P6：缓存女仆地面寻路的回调对象

`MaidLandNodeEvaluator` 将 `computeIfAbsent` 的两个绑定方法引用存为每个 evaluator 的实例字段，
避免每次地形缓存查询重新求值捕获当前 evaluator 的回调。寻路结果和缓存键未改变；该局部优化尚无稳定前后性能 A/B 数据，
因此不声称 FPS 或平均 tick 已改善。

Temurin `25.0.5.1+2` 完整构建日志为 `_work/upstream-round14-fixes/land-callback-build.log`，
`BUILD SUCCESSFUL in 2m 44s`（36 任务，19 执行、17 up-to-date）。随后新运行
`_work/maid-land-path-smoke/seed-0-1796921679137/` 的真实服务端专项通过：
`MAID_LAND_PATH SUMMARY probes=43 graphFailures=0 actualWorld=true`；关闭门、栅栏门、梯子、
加载区块边缘的正反路径场景通过，真实世界火焰绕行在 56 tick 到达目标、生命值保持 20、未着火。
本专项只证明寻路行为回归通过，不是定量性能结果。

## 421. P2 / P5：服务端为新生女仆选择模型（AUD-91）

2026-12-11 对照锁定上游 `EntityMaid#finalizeSpawn`、`ServerCustomPackLoader`、`ServerMaidModels` 与
`ItemSmartSlab#spawnNewMaid`。本端新增服务器 metadata catalog；Smart Slab 只调用选型 helper，
而 `onSpawnWithEgg` 保留 1.7.10 父类行为后调用同一 helper。

Temurin `25.0.5.1+2` 下执行 `spotlessApply build`：`BUILD SUCCESSFUL in 2m 29s`（34 任务，6 执行）；
随后用 `-I scripts/maid-model-spawn-smoke.gradle runServer --console=plain --no-problems-report`
启动真实 FML 服务端，`BUILD SUCCESSFUL in 53s`（16 任务）。目录 `_work/maid-model-spawn-smoke/run-1796928146839/`
记录 `PASS`，日志输出 `TLM_MODEL_SPAWN_PASS checks=13 folder=true zip=true textureVariants=true easterEggExcluded=true invalidIdExcluded=true emptyFallback=true spawnHook=true dataWatcherSave=true clientClassesLoaded=false`。
测试验证目录与 ZIP manifest、坏清单整体拒绝、Easter Egg 排除、纹理 MD5 变体、空 catalog 默认值、生成选型及实体 NBT 往返。
此服务端专项未建立真实 socket 客户端，因而不将 DataWatcher 的网络送达或客户端像素列为已验收。
将发布控制器和独立 addon 打包为 Java 17 后，`verifyMaidDedicatedAcceptanceJars` 输出
`DEDICATED_JAR_JAVA17_PASS tlm-dedicated-acceptance.jar classes=25`；runner 现在要求 write marker 中包含
`modelSpawnChecks=11`，确保完整包实际执行模型选型检查。该打包检查不等同于最终 GTNH write/read 验收。

## 422. P2 / P3：寻路可通行标志与 Java 25 专服阶段状态（AUD-93）

生产构建已包含 `BlockJoy`、`BlockPicnicMat` 的 `getBlocksMovement=true` 以及
`BlockComputer` 的显式 `false` 覆盖。`_work/maid-dedicated-acceptance/java25-20261211-140156-645/`
的 write 阶段实际输出 `DEDICATED_JOY_PLAYER_TRANSFER_PASS ... pathfindable=true computerBlocked=true`、
`DEDICATED_PICNIC_NATIVE_PASS ... pathfindable=true`，并输出
`DEDICATED_CURRENT_BEHAVIORS_WRITE_PASS ... modelSpawnChecks=11 spawnConsumptionChecks=31` 与
`DEDICATED_MODEL_SPAWN_RELOAD_PASS ...`。

该目录的 read 阶段在 `DedicatedBackupChecks` 的既有重复 UUID fixture 断言
`loaded duplicate UUID denied` 处失败（`MAID_BACKUP_FAIL phase=read tick=40`），因此本次运行不能记作完整
write / read PASS，也不能把 Java 25 结果外推为 Java 17 完整 GTNH 验收；修复夹具后须使用同一正式 runner 重跑。

同轮源码对照还确认祭坛、女仆床和雕像的上游 `isPathfindable=false`；当前生产类已分别覆盖
`getBlocksMovement=false`。现 `DedicatedBehaviorChecks` 将在 write 阶段放置对应真实方块，检查 altar、
maid bed 的 foot/head metadata 0 / 8 及 statue，输出独立 marker
`DEDICATED_PATHFINDABILITY_PASS altar=false maidBedMetadata=0/8:false statue=false`；正式 runner 已将其设为必需 marker。
该次构建只证明专项已编译；修正夹具后的阶段包 Java 17 / 25 真实执行结果见第 423 节。本节保留早期失败时状态，不代表最新 SHA 的待验清单。

## 423. P2 / P3：AUD-94 阶段生产 JAR 的双 Java 专服验收

2026-12-11 使用同一阶段生产 JAR `build/libs/touhou_little_maid-d16bf70-master+d16bf70061-dirty.jar`（SHA-256 `577B240164E2472B001E8091E26ACF1AF508B5FE38BCFEF80175F82F091D88DA`）执行正式 GTNH 专服 runner。Temurin 25 目录 `_work/maid-dedicated-acceptance/java25-20261211-182128-214/` 的 write/read 均为 `PASS`，runner 输出 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=25`；Temurin 17 目录 `_work/maid-dedicated-acceptance/java17-20261211-183048-804/` 的 `dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为 `PASS`，日志输出 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=read java=17.0.21` 及 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`。Java 17 read 日志同时包含备份跨维照片、重启恢复、未加载重复 UUID、NoAI 跨 JVM、真实实体 Anvil 重载等 marker；两次运行均使用上述 SHA。此后 AUD-95–98 继续修改生产代码，本节保留为历史证据，不代替第 425 节新产物的验收。

write 阶段的当时行为 marker 包含 `DEDICATED_PATHFINDABILITY_PASS altar=false maidBedMetadata=0/8:false statue=false` 以及 `DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=8 ... photoOverlap=true`（35 项检查），并继续覆盖模型选型、Joy/Picnic/Computer 寻路、床活塞、背包卸载和照片 / 胶片取消生成语义。该项补齐了第 422 节旧 Java 25 read 失败记录；旧失败保留为历史负基线。

## 424. P2 / P3 / P5：最终生产 JAR 完整 GTNH 客户端 visual 验收

此节的原计划尚未形成新 SHA 的最终验收。`_work/maid-full-pack-smoke/visual-1-20261211-201327-070/runs/20261211-203351-728/count-1/` 曾在 Temurin 17 / Mesa llvmpipe 下取得 `PASS`，但其 `runtime.json` 的生产 SHA 为 `B2D6943B4FB7CD5B7E16FA6C389E76A80FF0ED8078E48CDCFE6F95EF7258E448`。该证据只对应当时版本；AUD-95–98 最新生产包必须重新执行，结果另列第 425 节。

## 425. P2 / P3 / P5：AUD-95–98 阶段构建与 Java 25 固定产物验收

2026-12-11 22:10，Temurin 25.0.5.1+2 执行下列命令，`BUILD SUCCESSFUL in 1m 55s`；生产、客户端控制器及专服控制器编译、Checkstyle、Spotless、打包及降级均通过，configuration cache 按项目默认开启。独立 addon 为 5 个类，专服控制器为 28 个类，均通过 Java 17 字节码与无生产类打包检查。

```powershell
.\gradlew.bat -I scripts/maid-client-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidClientSmoke verifyMaidDedicatedAcceptanceJars --offline --no-problems-report
```

本节阶段生产输入为 `build/libs/touhou_little_maid-d16bf70-master+d16bf70061-dirty.jar`，SHA-256 为 `8B8B69AA6422BA14E6D5C912695751A3289AB800D463B64DCCD38195669903E5`。Java 25 正式专服 `_work/maid-dedicated-acceptance/java25-20261211-221150-062/` 的旧胶片已通过真实加入、新 UUID 和整数坐标检查，随后在主人解析断言失败；`DedicatedBehavior` 是未放进 `world.playerEntities` 的原生控制器玩家，`EntityTameable#isOwnedBy` 的身份比较依赖该列表，不能用于此离线夹具。断言改核对已加载的 `func_152113_b()` 主人 UUID；只修改夹具，不修改生产恢复逻辑。该失败不记作 write / read PASS，随后以重建控制器执行下述新隔离运行。

旧 `_work/maid-dedicated-acceptance/java25-20261211-214718-467/` 使用 SHA `9B7B45B10E3233085FB11A204DDD447523A260056CCB023F6D9D508C373D92A5`，在旧胶片“原 UUID 的真实加入事件”断言失败。夹具 x=688 落在原预加载范围以外的 chunk 43，Hodgepodge 阻止隐式载入，原生生成在 Forge 加入事件前即返回 false；迁移 ID 与存储 UUID 字段检查此前已通过。本轮显式载入夹具区块，并根据上游 `readAdditionalSaveData` 改为新 UUID / 整数位置断言，不把旧失败冒充旧胶片生产迁移缺陷的证据。

```powershell
.\scripts\run-maid-dedicated-acceptance.ps1 -JavaExecutable 'C:/Users/zhou2008/AppData/Local/Programs/Temurin/jdk-25.0.5.1+2/bin/java.exe' -JavaMajor 25 -ReleaseJar 'build/libs/touhou_little_maid-d16bf70-master+d16bf70061-dirty.jar' -SourceServerDirectory '_work/full-pack-smoke/server-2.9.0' -SkipBuild
```

新目录 `_work/maid-dedicated-acceptance/java25-20261211-221917-338/` 的 `runtime.json` 确认上述 `8B8B69...` SHA、Temurin `25.0.5.1+2`、219 个顶层 / 220 个递归模组目录 JAR。`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为 `PASS`，两阶段日志分别包含 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write java=25.0.5.1`、`phase=read java=25.0.5.1`；正式 runner 以 0 退出并输出 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=25`。

write 阶段输出 `DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=9 ... invalidEntityIds=true legacyFilm=true filmNewIdentity=true filmIntegerPosition=true`，汇总 `DEDICATED_CURRENT_BEHAVIORS_WRITE_PASS ... modelSpawnChecks=11 spawnConsumptionChecks=76`；覆盖合法数据取消加入后的消费、未知 / 非女仆 ID 拒绝、旧胶片迁移、新 UUID 与整数落点、神龛生存 / 创造插入等当前服务端专项。服务端 `/tlm pack reload` 目录增删与候选选型输出 `DEDICATED_MODEL_SPAWN_RELOAD_PASS command=/tlm pack reload added=true selectable=true existingStable=true removed=true`。read 阶段还输出 `DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false`，证明管理员代查时列表发给目标玩家；备份 write / read complete 均通过。

同轮生产改动还包括 `/tlm pack reload` 经客户端代理主线程刷新模型包（AUD-95）、相机关闭 home 后序列化及掉落取消时恢复 home / 三类日程点 / 维度 / configured 状态（AUD-98）、备份结果回复目标玩家（AUD-100）。本节 Java 25 服务端证据不证明相机取消回滚的单独断言或客户端粒子 / 聊天像素。完整客户端仍须取得 `MAID_RELEASE_PARTICLE_NETWORK_PASS clouds=20 coordinates=true motion=true integratedSocket=true`、`MAID_CAMERA_CLOUD_PASS clouds=20 clientPrediction=true` 与 `MAID_PACK_COMMAND_CLIENT_RELOAD_PASS`，连同模型 / GUI / world-scene 及正常退出证据；胶片粒子路径限单人集成服务器收包，不代表独立真实 socket 客户端。

后续照片子类最小片仍在修改生产实现；`8B8B69...` 是已通过 Java 25 双阶段的历史固定输入，不是最终产物。最新生产 SHA 需要重新完成 JDK 25 构建、Java 17 / 25 专服及完整 242 模组客户端 visual，并另记证据；不得沿用本节或第 424 节旧包 PASS 关闭这些验收项。

## 426. P2 / P4 / P5：照片子类及相机取消回滚收尾（AUD-93–100）

2026-12-11 接续核对第 425 节 Java 25 runner 已正常退出、两阶段 PASS 后，补齐照片注册子类恢复与胶片基础类型保存，并修正相机取消照片掉落后对缺省日程点的回滚。Temurin `25.0.5.1+2` 执行第 425 节相同的完整构建及两端打包命令，日志 `_work/upstream-round14-fixes/aud93-100-build.log` 输出 `BUILD SUCCESSFUL in 1m 46s`，47 任务（21 执行、26 up-to-date），配置缓存保存。独立 addon 6 类、专服控制器 31 类，Java 17 字节码及无生产类混入检查通过。

固定输入 `build/libs/touhou_little_maid-d16bf70-master+d16bf70061-dirty.jar` 为 30,544,440 字节，SHA-256 `D4035F3FCFBC21EEE111065AD0DB118023282AB02A7636719AD0071A8802A843`。本地 `verify-final-jar.ps1` 完整读取 6,834 条目 / 4,385 类，必需资源、许可与源文本一致、无 smoke / ref / _work 内容、Java 8 base 与 Java 17 / 21 / 25 MR 选择检查均 PASS。

正式 Java 25 专服目录 `_work/maid-dedicated-acceptance/java25-20261211-224209-459/` 的 write / read 均 PASS，runner 以 0 退出。两阶段包含 complete，write 包含 `spawnConsumptionChecks=113`、六场景 `DEDICATED_PHOTO_SUBTYPE_PASS`（含 `filmBaseId=true`）与两例 `DEDICATED_CAMERA_CAPTURE_PASS`；后者从真正入世界的原生玩家 `interactWith` 开始，覆盖全日程点 / 缺省 idle-rest、转换事件修改 live schedule、取消掉落后的完整回滚与原 camera 栈、立即重试，以及相机掉落的普通易损 / 重力属性。

上述首次相机夹具没有连接本地 Netty channel，第三方 Witchery 在玩家加入时尝试发送数据而记录空 channel 异常；虽所有断言及 runner 均 PASS，仍需修正并复跑以取得干净集成证据。夹具现复用已有 GUI 专项的 `EmbeddedChannel`，不修改生产逻辑；同命令构建日志 `aud93-100-fixture-build.log` 为 `BUILD SUCCESSFUL in 16s`（47 任务，8 执行），生产 SHA 不变。该次观察时 `java17-20261211-225128-312/` 与修正后的 Java 25 尚未结束；它们随后均以 PASS 完成，见本节下文。控制器原生玩家及本地 channel 不代表独立真实 socket 客户端操作。

同 SHA 的 Java 17 目录 `java17-20261211-225128-312/` 随后 write / read 均 PASS，runner 以 0 退出；新版夹具的相机与子类 marker 均存在，没有再出现 `SimpleChannelHandlerWrapper exception`。该结果仍是相机类型规则续修前的历史阶段包；其 read 另包含 `DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false`。完整客户端 visual 尚未运行此 SHA。

接续亲读 U `ItemCamera` 两个照片生成入口，确认其均在 ToItem 前覆盖基础女仆 ID；backup 先按注册类型构造 / 加载，事件仍看到真实子类。本端现同步这两条规则，子类专项扩为八场景 / 52 项；生成入口和照片释放入口分别核验。本段记录时新构建及固定 SHA 待补；后续 DF38 构建及专服证据见本节末。客户端必须取得 20 cloud 的原始输入与实际 EntityCloudFX 计数、相机预测、集成服务器胶片收包及客户端 pack reload marker；全部模型 / 附件、world-scene、四 GUI 与正常退出同样保留为门槛。

相机类型续修后的同命令 JDK 25 构建为 `BUILD SUCCESSFUL in 1m 49s`（47 任务，21 执行），日志 `aud99-camera-types-build.log`，专服控制器 32 类 / addon 6 类均通过 Java 17 检查。子类夹具仅使用目标旧 Netty 已存在的 `EmbeddedChannel#finish`，未引入新版方法。新生产输入长度 30,544,809 字节，SHA-256 `DF38BA768A76FC7EB4A462A77302F8937F9B7E650110A572292EF9B33ABF308B`；完整 6,834 条目 / 4,385 类、许可、base 与 MR 检查仍 PASS。本段观察时 Java 17 正式运行尚未终态，后续完整结果见下文。

该次观察时 write 已 PASS，包含八场景 `DEDICATED_PHOTO_SUBTYPE_PASS ... cameraBaseId=true backupActualSubclass=true cameraActualSubclass=true`、两例相机回滚 marker、`modelSpawnChecks=11 spawnConsumptionChecks=128` 及 `DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write java=17.0.21`；read 尚在执行。后续终态见紧接的汇总，不把 write 单阶段单独视作完整通过。

随后 `java17-20261211-230346-958/` 的 read 也 PASS，正式 runner 以 0 退出并输出 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=17`，原生备份目标回复、点击位置、跨 JVM NoAI / Anvil 等检查通过。本地 `verify-final-dedicated.ps1 -JavaMajor 17` 对全部 221 输入、217 保留来源、3 注入、220 运行 JAR 的 SHA 及两阶段 49 个关键 marker 核对 PASS，报告在该目录 `final-verification.json`，明确 `actualSocket=false`。当时 Java 25 正式运行仍在启动；其最终结果见下文。

上述为 Java 25 运行启动时的记录；随后 `_work/maid-dedicated-acceptance/java25-20261211-231348-055/` 的 write / read 均 PASS，正式 runner 以 0 退出并输出 `DEDICATED_ACCEPTANCE_RUNNER_PASS java=25`。Java 25 `verify-final-dedicated.ps1 -JavaMajor 25` 对同一 DF38 SHA、221 个输入、217 个保留来源、3 个注入、220 个运行 JAR 和 49 个关键 marker 核验 PASS，结果保存在该运行目录 `final-verification.json`；Java 17 与 Java 25 均为隔离正式专服双阶段验收，不代表真实 socket 多客户端。

DF38 固定 JAR 的前两次完整 GTNH 客户端 visual 当时尚未通过。首个新运行 `_work/maid-full-pack-smoke/visual-1-20261211-232338-900/` 在进入世界后由 Forge event adapter 触发 `IllegalAccessError`；修复验收类为 public 后，第二次 `_work/maid-full-pack-smoke/visual-1-20261211-234707-358/` 因命令测试的 `executeCommand` 返回 0 而失败。当时先改为等待客户端模型资源 revision 实际递增，第三次运行才由日志确认无 OP 权限原因，见下文。该两次运行均为测试控制器失败，不能记为包通过；最终成功运行同样见下文。

修正后的完整 JDK 25 build 为 `BUILD SUCCESSFUL in 24s`（47 任务、8 执行），生产 JAR 未改，控制器重新打包。第三次正式 242 模组 visual 运行目录为 `_work/maid-full-pack-smoke/visual-1-20261212-000725-604/`，固定生产 SHA-256 仍为 `DF38BA768A76FC7EB4A462A77302F8937F9B7E650110A572292EF9B33ABF308B`，控制器 SHA-256 为 `49D09998A2580BC24FC514F7CE9BB9E6E3EB370C03CEDC84002767984D333E11`。本次实际通过 20-cloud 客户端预测 / 网络粒子检查、254 模型图集、41 模型 / 82 视角详情、四 GUI 和世界帧检查，并生成 104 张 PNG；但没有 `result.txt=PASS`，客户端以 `AssertionError: pack command reloads client model metadata` 终止。日志确认控制器用无 OP 权限的合成玩家执行管理员命令，服务器返回 `You do not have permission to use this command`；这是验收夹具错误，不是生产差异。随后改为由集成服控制台分发，并同时验证命令执行和客户端模型资源 revision 递增。

该控制器的 JDK 25 `spotlessApply build packageMaidClientSmoke` 为 `BUILD SUCCESSFUL in 31s`（38 项任务、7 执行），生产 SHA 未变，控制器 SHA 为 `8CB42180847E7BBC64CEC62EC74A46468AF51C041F42CE2A571D96EDAF8E8B1E`。第四次运行 `_work/maid-full-pack-smoke/visual-1-20261212-002457-568/` 中 `/tlm pack reload` 已由控制台成功执行（`commandResult=1`，客户端 revision=3），粒子、254 模型图集、41 模型 / 82 视角详情、四 GUI、世界帧及 `MAID_CLIENT_COMPLETE_PASS` 全部出现，`result.txt` 为 `PASS`，并生成 103 张 PNG。然而 `Minecraft.shutdown()` 返回前测试 tick 又运行一次，重新安装粒子观察器并输出 `MAID_CLIENT_FAIL`；完整包 runner 因同一日志含 PASS 与 FAIL 而拒绝该运行。夹具现增加 `shutdownStarted` 一次性短路，在清理和调用 shutdown 前停止后续 tick，避免已完成检查后再次执行。

关闭保护后的 JDK 25 `spotlessApply build packageMaidClientSmoke` 为 `BUILD SUCCESSFUL in 11s`（38 项任务、7 执行），生产 SHA 仍为 DF38，本次控制器 SHA 为 `F1F9767414E4F9AD3BFCA268DD807FBD185CFCABA52F99D70E955319CA9C9E52`。第五次全量 GTNH 客户端 visual 运行 `_work/maid-full-pack-smoke/visual-1-20261212-004351-320/` 已通过，runner 以 0 退出并输出 `MAID_FULL_PACK_RUNNER_PASS count=1`；归档位于 `runs/20261212-004524-909/count-1/`。本次 `result.txt=PASS`、`MAID_CLIENT_COMPLETE_PASS mode=visual` 与正常退出均存在，日志没有 `MAID_CLIENT_FAIL`，此前第四次通过 PASS 后出现 FAIL 的结果仍不计作通过。

本地 `verify-final-client.ps1` 已核对当前 DF38 生产 SHA 与 F1F976 控制器 SHA、243 个运行 JAR、241 个保留来源及 19 个必需 marker，`final-verification.json` 为 `PASS`。截图共 103 张，包含 16 张附件图集、41 个大模型的前后 82 张独立详情、四 GUI 和一张独立 `world-scene.png`；世界图不与其它截图重号或重复。首次 verifier 把原版同秒自动追加 `_2` 的合法 GUI 文件名排除，误计 GUI=3；查看四张真实 GUI 后修正本地文件名正则，后续完整核验通过，没有重跑或更改游戏数据。

本次关键实际 marker 为 `MAID_CAMERA_CLOUD_PASS clouds=20 clientPrediction=true`、
`MAID_RELEASE_PARTICLE_NETWORK_PASS clouds=20 coordinates=true motion=true integratedSocket=true`、
`MAID_PACK_COMMAND_CLIENT_RELOAD_PASS revision=3`；相机检查客户端预测，胶片检查集成服务器加入后消息到客户端，
分别核验原始 world 粒子输入及实际 `EntityCloudFX` 数量。命令由集成服务器控制台分发，
不把未授权玩家拒绝当作重载失败。既有 Gecko 关键帧、15 例持物 / 头饰矩阵、7 背包、254 模型 / 252
头部、两色实际旗帜、祭坛和四 GUI 均通过；黏土粒子为 `checks=430 hitSides=6 directFragments=64
dispatcherClayCalls=2 dispatcherFragments=128 clay=true`，遵守完整包实际 dispatcher 委托次数。

主代理实际查看全部 16 张图集和四张 GUI 的联系图及原尺寸世界图：模型与附件可见、四界面完整，
世界图实际显示原女仆实体及场景，未将 GUI 最后一帧当作世界截图。部分大模型的普通图集单元仍会超出
缩略格，独立前后详情专门用于查看其轮廓；不能将图集 / 文件数量检查外推为所有动画帧都无裁切。
子代理通过七张保留完整画面的联系图实际查看全部 82 张独立详情（41 模型前后视角），并放大复核
Sariel 前后、菊理前、黑谷山女后、Pajinyi 前、玄爷前、灵乌路空后及摩多罗隐岐奈前共八张原图。
所审静态画面未见空白模型、缺贴图棋盘格或画面边缘截断；菊理的洋红外焰与锁定上游纹理一致，
没有仅凭颜色将其判作缺图。审阅记录为 `_work/final-client-image-review-20261212/review.md`。
这些结果只覆盖选定的静态前后视角，不证明所有动画帧、装备组合或逐像素上游等价。
本次 OpenAL 仍初始化失败并进入 Silent Mode，未关闭真人听测；
客户端为单人集成服务器证据，不代替独立真实 socket 多客户端、系统 IME 或大量同屏性能验收。

## 427. P6：当前资源 JSON 结构复核与原生输入工具预检

2026-12-12 对锁定上游与本端的 `src/main/resources` 重新清点，不把行尾或格式变化当作行为差异。
只读程序 `_work/resource-json-audit-20261212/JsonResourceAudit.java` 使用项目的
`new JsonParser().parse(Reader)`，分别在 Temurin `25.0.5.1+2-LTS` / 完整 GTNH 启动 classpath 的
Gson 2.10.1 与构建缓存 Gson 2.2.4 下执行，均以 0 退出，日志为该目录的 `gson-2.10.1.txt`、
`gson-2.2.4.txt`。两次结果一致：上游 848、本端 624、同路径 581、仅上游 267、仅本端 43；
同路径字节相同 57、不同 524，解析树相同 569、不同 12；两端实际 Gson 解析失败均为 0。
两个含 `//` 注释的 JSONC 也由实际 Gson 成功读取，没有用严格 JSON 拒绝结果推断项目失败。
12 项结构差异的逐项分类已更新 `COMPATIBILITY_AUDIT.md`：1 个 metadata blockstate、7 个旧版
贴图路径模型、3 个已声明的手册内容适配和 1 个声音定义；在线下载图页属于既定范围排除，
不恢复已移除下载入口的截图或说明。该复核不修改运行资源，仅修正文档统计，不单独触发 Gradle。

同轮读取并遵守 computer-use 技能后重新预检原生系统输入工具。node 初始化第一次只报告闲置重置，
未执行代码；重新导入 `@oai/sky` 在 30 秒超时后再次重置，未得到可用的 sky 实例或任何目标窗口，
没有执行输入、IME 切换或系统设置修改。这只证明当次工具初始化障碍，不计作 IME 成功或功能失败；
系统组合 / 候选 / 焦点操作和有输出设备真人听测仍未验收。

## 428. P6：冻结输入的完整 GTNH 50 女仆 ABBA 对照（用户暂缓）

2026-12-12 在确认上次 visual 已退出、通过 `gradlew.bat --stop` 正常停止唯一空闲 Gradle daemon 后，
执行本地 `_work/performance-abba-20261212/run-abba.ps1`。编排进程 PID 14400，第一轮客户端
PID 22712 已启动。01:47 再核两进程仍存活，第一轮尚无正常退出结果；
不能把计划、冻结或采样结束计为整轮性能验收通过。

A 是 `touhou_little_maid-9418068.jar`，SHA-256
`B3E845B6DD076D75A861730833343EC9BCC89ADDEA91D1666224F106D6A93669`；
B 是第 426 节 DF38 固定生产包，控制器固定为该节 F1F976。
顺序为 A → B → B → A，每轮新独立世界，Java 17.0.21 / Mesa 26 llvmpipe / 854×480，
50 名活动女仆；同时满足至少 200 tick、120 个可见帧、30 秒预热后采样 600 tick，关闭 JFR。
冻结 242 个源 JAR，保留 241 个来源并注入生产包及控制器，运行目录应有 243 个顶层 JAR。
配置等全文件清单的 SHA-256 为
`10DDF8BA5A3EA3EC8EACE00A2F946C3FCCE12ACAF27722E5297D21EAD0AB1B5C`，
生产包、控制器、启动参数、Mesa agent、JDK 启动器及 classpath / native 文件的 SHA 均另列于
该目录 `inputs.json`。编排器每轮复核冻结输入及复制，拒绝其它 Java 并发，失败即停；
`state.json`、各轮 `command.json` / runner 日志 / verification 和最终 `comparison.json`
分别记录真实进度与终态，未完成轮不生成通过结论。

第一轮 A 的实际运行目录为
`_work/maid-full-pack-smoke/performance-50-abba-round-01-A-attempt-01-20261212-011831-610/`。
01:34:32 同时满足预热门槛（4518 tick、120 可见帧、234.905 秒），01:35:02 完成 600 tick 采样，
记录 50 / 50 女仆移动、平均 tick 17.617 ms、峰值 292.672 ms；29.985 秒内仅 15 个采样帧，
FPS 为 0.500，平均每帧 49.8 次女仆绘制。已有 `MAID_ACTIVE_PERFORMANCE_PASS`，
但截至上述进程核对，没有 `MAID_CLIENT_COMPLETE_PASS`、`result.txt` 或 runner 正常退出，
不生成 ABBA 前后比较或性能改善结论。

采样结束后于 01:38:16、01:47:27 两次只读线程快照，客户端均处于
`GL11C.nglDrawElements` → Angelica Tessellator → `RenderMaid.renderMesh/renderBone`，
服务端线程为正常 sleep；快照保存在编排器该轮目录的 `post-sample-threads*.txt`。
控制器在服务端采样后设置 volatile `done`，但完整退出须由下一次 `ClientTick.END`
执行截图、写结果和 shutdown；不能仅凭这两张栈确认死锁或已进入截图。
随后用户明确要求“暂时放弃性能优化”。01:50 核对命令行身份后停止编排器 PID 14400 和
客户端 PID 22712，第二次进程核对确认两者均已退出；原 command session 77114 的终态为 -1。
这是按用户要求中止，不记为正常退出、PASS 或已完成 ABBA；其余 B / B / A 轮均未启动。
保留冻结输入、该轮采样与两份线程快照，性能优化和后续对照退出当前推进范围，等待用户恢复。

该实验比较两个包含多项功能变化的完整包，只能评估此固定 llvmpipe 场景下的包整体前后变化；
即使四轮通过，也不能归因于单个优化、证明统计显著性、性能目标达标或与 1.20 上游性能相等。

## 429. P2 / P3：照片与已存石板的运动、落距及角度（AUD-101）

2026-12-12 停止用户暂缓的 ABBA 并确认所有游戏进程退出后，应用 AUD-101 最小修复：
共享照片 / 石板 writer 保留 `Motion`，照片完整加载后保留原运动、落距和角度；已存石板改用
基础女仆专用恢复入口，在 `ToMaid` 后完整加载、覆盖目标位置 / 维度并归零角度。
祭坛公共 `spawnMaid` 与胶片复活的运动 / 落距清零规则保持原样；后续确认的内置祭坛根身份差异
另由 AUD-105 追踪，本片祭坛对照不作为新 UUID 验证。

Temurin `25.0.5.1+2` 完成下列构建，日志 `_work/photo-motion-fix-20261212/build.log`
为 `BUILD SUCCESSFUL in 5m 43s`，38 任务（20 执行、18 up-to-date），configuration cache 已保存。
生产和独立专项控制器编译、Checkstyle、Spotless、打包及生产字节码降级均通过。

```powershell
.\gradlew.bat -I scripts/maid-stored-motion-smoke.gradle spotlessApply build packageMaidStoredMotionSmoke --offline --no-problems-report
```

阶段生产 `build/libs/touhou_little_maid-0260ed9-master+0260ed9f35-dirty.jar` 的 SHA-256 为
`1DAC58126E3CDA56F437946DADD4935C6ABB6D8A92DE7CD1E14198C626D09CD4`；
独立控制器为 `05F1E29532990EB6ACE3DADD61CB512AC8AF69047DE74F3397CEFC2EA1DCD14C`。
两者连同旧 DF38 生产包已冻结到 `_work/photo-motion-fix-20261212/inputs/`，以 manifest 记录预期 SHA。
实际 Java 17 发布包负基线从 `release-camera-20261212-015959-716/` 开始，
控制器 `stored-motion-runtime.json` 已确认生产、控制器及辅助类来自两个预期注入 JAR，
Java 为 `17.0.21` 且 SHA 匹配。该轮随后准确失败于
`java.lang.AssertionError: camera/camera: camera event snapshot retains Motion list`，
`stored-motion-result.txt=FAIL`，场景 / suite PASS 均为零且恰有一个同场景 FAIL。
Java 和 helper 均以 0 正常退出，`verification.json=NEGATIVE_BASELINE_CONFIRMED`，
运行后 221 个 retained 文件及实际 JAR SHA 仍匹配。该结果独立证明旧相机 writer 丢弃 Motion，
不作为新包修复通过。

随后照片 reader 的旧包独立运行 `release-photo-20261212-020842-894/` 和石板 reader 的
`release-slab-release-20261212-021525-767/` 均准确失败于对应场景的 `join-time root physics`。
两次 `stored-motion-result.txt=FAIL`，场景 / suite PASS 均为零且各有唯一同场景 FAIL；
Java / helper 正常以 0 退出，`verification.json=NEGATIVE_BASELINE_CONFIRMED`，实际生产 / 控制器
来源、SHA、Java 17 及 221 个 retained 文件核验通过。石板负基线由外部写入非零 Motion 隔离
writer 缺陷，证明 reader 本身也额外清零。新包七场景 `release-all-20261212-022126-987/`
随后以 `PASS` 完成，Java / helper 以 0 正常退出，`verification.json=PASS`。
实际生产来源仍为 `1DAC58...`，控制器为 `05F1E2...`；7 个逐场景 marker、唯一 summary、
0 个失败 marker、221 个 retained 文件及运行后两个注入 JAR 的 SHA 全部核对通过。
七场景为 live 相机取消 / 重试与实际照片、备份生成与交付、事件改写照片恢复、
真实捕获并等待 20 tick 的石板释放、缺运动字段旧照片、胶片复活及自定义照片祭坛运动边界。
实际 summary 为 `DEDICATED_STORED_MAID_MOTION_PASS cases=7 selection=all nativeCamera=true
nativeBlockUse=true eventBeforeLoad=true joinImmediate=true filmAltarFresh=true actualSocket=false assertions=100`。
其中 `filmAltarFresh` 在本阶段只证明两条路径的运动 / 落距归零；胶片另断言新 UUID，
祭坛新身份仍由 AUD-105 待修复 / 验证，不将该标志扩写为祭坛新 UUID 已通过。

本片已接入正式 dedicated write 阶段并由 runner 强制对应 marker。
JDK 25 命令 `.\gradlew.bat -I scripts/maid-dedicated-acceptance.gradle spotlessApply build
verifyMaidDedicatedAcceptanceJars --offline --no-problems-report` 随后通过，日志
`_work/photo-motion-fix-20261212/dedicated-build.log` 为 `BUILD SUCCESSFUL in 43s`，
43 任务（11 执行）；35 类正式控制器及 6 类 addon 的 Java 17 字节码检查通过，生产 SHA 未变。
最终包含其它待修复差异的新固定包 Java 17 / 25 双阶段及完整客户端重验尚待执行，
本片独立发布专项不替代该项。上述原生玩家使用本地 EmbeddedChannel，不代表真实 socket 多客户端。

## 430. P2 / P3：河童罗盘访问与日程清除（AUD-102 / 103）

2026-12-12 在照片专项正常退出后，先仅安装独立罗盘夹具，保留未修复生产。
Temurin JDK `25.0.5.1+2` 两次 `spotlessApply build runServer` 的生产 / 夹具编译及 build 任务均完成，
随后由专项失败使整个命令以 1 退出；不是编译失败的负基线。命令公共参数为：

```powershell
.\gradlew.bat -I scripts/maid-kappa-alignment-smoke.gradle -PkappaAlignmentSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report
```

分别增加 `-PkappaAlignmentMode=access` / `reset` 与
`-PkappaAlignmentDir=_work/maid-kappa-alignment-smoke/baseline-access-20261212` /
`baseline-reset-20261212`。`_work/kappa-alignment-fix-20261212/baseline-access.log` 的首个失败为
`access ownership=1 creative=false sneaking=false sitting=true native player interaction succeeds`；
`baseline-reset.log` 首个失败为
`reset creative=false home=false missingWork=false sitting=true work expected=34,80,34`。
两者各有唯一 `MAID_KAPPA_ALIGNMENT_FAIL`、没有 suite PASS，`result.txt=FAIL`，服务端保存世界后正常退出。
access 总命令为 `BUILD FAILED in 2m 45s`，reset 为 `BUILD FAILED in 41s`；两次仅由 runner 要求 PASS 拒绝预期失败。

随后生产移除额外归属限制，增加罗盘专用 `resetScheduleToWorkPoint`，保留原 work、
idle / rest 回到 work、configured=false、当前维度并更新原生活动限制。缺省 work 映射上游初始 ZERO；
相机回滚依赖的通用 `clearSchedulePoints` 保持三点清空契约。
相同命令的 mode=all、目录 `fixed-all-20261212` 为 `BUILD SUCCESSFUL in 2m 17s`，
37 任务（16 执行），`result.txt=PASS`，实际 marker 为
`MAID_KAPPA_ALIGNMENT_PASS mode=all accessCases=24 resetCases=12 controlCases=6 checks=633
nativePlayerInteraction=true accessChecked=true resetChecked=true sittingStates=true actualSocket=false`。

42 场景覆盖 owner / visitor / wild、生存 / 创造、写入 / 潜行清除、坐 / 立，home 开 / 关、
原工作点远于女仆当前位置、缺省 work、跨维度旧日程、三类活动限制中心 / 半径及 NBT 重载即时限制；
还检查原生 GUI fallback、无数据 / 维度拒绝、手持数量 / 归属 / 坐姿守恒和相机通用清空。
阶段生产为 `build/libs/touhou_little_maid-109b2c3-master+109b2c3be2-dirty.jar`，
长度 30,545,725 字节，SHA-256 `23A7D0D4CCB8FEBBAEA9EF70830B4E714F3219966A24461AC022F7D977637E11`。
原生玩家使用本地 EmbeddedChannel；精简开发运行不代替固定发布 JAR / 完整 GTNH 多客户端。

修订旧清除契约后的 `maid-item-interaction-smoke.gradle` 以
`-PitemInteractionSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report`
通过，日志 `shared-interaction.log` 为 `BUILD SUCCESSFUL in 44s`，并输出
`MAID_ITEM_INTERACTION_PASS ... compass=write/clear/no-data creative=real-stack/count/durability/nbt`。
原罗盘 / 比较器回归也已通过：`maid-compass-comparator-smoke.gradle` 加
`-PcompassComparatorSmokeNativeJdk=true spotlessApply build runServer --offline --no-problems-report`，
日志 `compass-comparator.log` 为 `BUILD SUCCESSFUL in 44s`，实际
`MAID_COMPASS_COMPARATOR_PASS mode=all checks=107 nativeOwner=true partialRewrite=true rawCount=true
homeCenter=true scheduledComparator=true`，两项共享回归均以 0 正常退出。
最终固定包双版本专服及完整客户端统一待后续切片收尾。

## 431. P3：经验装瓶原生玩家完成（AUD-104）

2026-12-12 罗盘切片提交后，仅应用经验装瓶新夹具，保持生产旧清槽实现。
Temurin JDK `25.0.5.1+2` 执行
`.\gradlew.bat -I scripts/maid-xp-bottling-native-smoke.gradle spotlessApply build packageMaidXpBottlingNativeSmoke --offline --no-problems-report`，
日志 `_work/experience-bottle-fix-20261212/fixture-build.log` 为 `BUILD SUCCESSFUL in 1m 49s`，
38 任务（20 执行）；独立控制器按 Java 17 编译、重混淆，不将测试类装入生产包。

控制器冻结到该目录 `inputs/tlm-xp-bottling-native-smoke.jar`，SHA-256
`AE18E4A92BB5C67F62570A234CC14D602C6F601157D0CB40FD3C9D7CF4A65169`；
旧 DF38 生产路径与 SHA 同见 `inputs/manifest.json`。正常停止空闲 Gradle daemon 后，启动
`run-release.ps1 -JavaMajor 17 -ExpectNegativeBaseline` 的独立完整服务端，目录
`release-negative-20261212-024537-674/`，实际 Java 为 `17.0.21`。
控制器 preInit 已检查 `EntityMaid`、实际 `GetExpBottleEvent` 来自固定生产 JAR，
runtime marker 的生产 / 控制器 SHA 均匹配；随后运行以 0 正常退出，
`verification.json=NEGATIVE_BASELINE_CONFIRMED`。
负基线只接受首例生存普通末瓶的原生销毁事件 `expected=1 actual=0`、零完成场景、
唯一 suite FAIL 及正常退出，不把启动异常当作缺陷复现。
实际精确失败为 `java.lang.AssertionError: creative=false sneaking=false exhaust=true native item-destroy
event count expected=1 actual=0`，`completedCases=0`，0 个 case / summary PASS、唯一 FAIL；
运行后 221 个 retained 文件、实际 handler / production / controller 来源及 SHA 复核通过。
该结果证明旧 DF38 的原生末瓶销毁缺陷，不作为新包通过。随后应用只删除手动清槽的最小修复。

同一 JDK 25 命令随后以 `BUILD SUCCESSFUL in 2m 36s` 完成，38 任务（20 执行），
日志为 `_work/experience-bottle-fix-20261212/fixed-build.log`。新生产冻结为该目录
`inputs/touhou_little_maid-fixed.jar`，SHA-256
`915785A49E511778DA6D4D4548A7547872588FF45BD4F16FB387719A589219A3`，
与原冻结控制器共同运行 `release-acceptance-20261212-025814-010/`。
实际 Java `17.0.21`，八个 case PASS、唯一 summary、零失败 marker、`result.txt=PASS`；
Java / runner 均以 0 正常退出，`verification.json=PASS`。运行后 221 个 retained 文件、
实际生产 / handler / 控制器来源及两个注入 JAR 的 SHA 全部核对通过。
实际 summary 为 `MAID_XP_BOTTLING_NATIVE_PASS cases=8 checks=86 nativePlayerInteraction=true
creativeRestore=true itemDestroyEvents=true experienceCost=12 ownerStable=true actualSocket=false`。
覆盖生存 / 创造 × 普通 / 潜行 × 末瓶 / 部分瓶，检查真实产物、每瓶 12 经验、原栈引用与数量、
生存耗尽时一次原生销毁事件、其余零次，以及主人、坐姿和无 GUI fallback。

八场景已按相同检查逻辑接入正式 write 阶段，runner 强制唯一完整 summary；
JDK 25 执行 `-I scripts/maid-dedicated-acceptance.gradle spotlessApply build
verifyMaidDedicatedAcceptanceJars --offline --no-problems-report`，日志 `formal-build.log` 为
`BUILD SUCCESSFUL in 42s`，43 任务（11 执行）。正式控制器 38 类和独立 addon 6 类的 Java 17
字节码 / 包隔离检查通过，生产 SHA 保持 915785。最终新固定包的 Java 17 / 25 双阶段、
完整客户端验收继续待其余切片收尾后执行，不借用本专项替代。
本专项使用本地 EmbeddedChannel，不代表独立真实 socket 多客户端；掉落取消保护保持原有规则。

## 432. P2 / P3：内置祭坛胶片复活的根身份（AUD-105，验证中）

2026-12-12 经验装瓶专项正常退出后，仅安装祭坛新夹具，保留旧生产读取入口。
夹具实际构建多方块，通过六次原生祭坛方块交互匹配内置 `reborn_maid`，不注册替代配方。
死亡胶片按最大堆叠 1 提供合法单件，其余材料提供两件并逐项检查只插入一件。
观察真实加入事件中的新 UUID / 根 ForgeData，另检查附加状态、胶片 NBT 不改写、取消输出后
六格材料和 P 点保全、占用格重试及成功只扣一次 0.5 P。夹具为服务端 FakePlayer 方块回调，
不是实际 socket 玩家。

Temurin JDK `25.0.5.1+2` 执行
`.\gradlew.bat -I scripts/maid-altar-reborn-smoke.gradle spotlessApply build packageMaidAltarRebornSmoke --offline --no-problems-report`，
日志 `_work/altar-reborn-fix-20261212/fixture-build.log` 为 `BUILD SUCCESSFUL in 2m 16s`，
38 任务（20 执行），configuration cache 已保存。独立控制器按 Java 17 编译及重混淆，
冻结为该目录 `inputs/tlm-altar-reborn-smoke.jar`，SHA-256
`2F6762DE59504ED160A15537816123296B14C7B2BB7D7A76BA5320AAB61C2B95`。
旧生产仍为 DF38 固定包，来源与预期 SHA 记于 `inputs/manifest.json`。
独立 Java 17 完整服务端负基线目录为 `release-reborn-20261212-031337-008/`，
仅接受 `reborn/reborn: built-in rebirth creates a fresh UUID` 的精确断言、唯一 FAIL、
零 case / suite PASS 及正常退出。随后实际精确出现
`java.lang.AssertionError: reborn/reborn: built-in rebirth creates a fresh UUID`，唯一
`MAID_ALTAR_REBORN_FAIL case=reborn`，`altar-reborn-result.txt=FAIL`，零 case / suite PASS。
Java / runner 正常以 0 退出，`verification.json=NEGATIVE_BASELINE_CONFIRMED`；实际生产 / 恢复类 /
控制器 / helper 来源及预期 SHA、Java `17.0.21`、运行后 221 个 retained 文件核验通过。
该结果独立复现旧包祭坛死亡身份恢复，不作为修复通过。

后续复核官方 1.20.1 字节码与目标反编译确认，`CustomName` / `CustomNameVisible` 在上游根实体
load 中读取，本端却位于 `EntityLiving#readEntityFromNBT`。原夹具要求复活保留根名的断言
因此不正确，不能据其通过宣称附加数据语义等价；将随 AUD-112 修订祭坛 / 胶片共享读取边界，
照片完整恢复继续保留根名。证据在该目录 `root-field-ownership.json`，初始冻结控制器及负基线不覆盖重写。

## 433. P2 / P3：附加恢复的根名称边界（AUD-112，验证中）

2026-12-12 在第 432 节初始控制器之外，新建 `additional-names/` 候选与冻结输入，
没有覆盖既有祭坛 UUID 负基线。新增独立 `film-photo-names` 选择，使用真实公开胶片恢复入口；
无事件赋名时忽略存储根名 / 可见性，`ToMaid` 监听器设置当前实体名称时保留事件名称，
另以真实照片 `onItemUse` 对照完整加载的 UUID、名称 / 可见性及根 ForgeData。
两个入口均检查 NoAI / 女仆无敌状态和源物品 NBT 不变；祭坛与名称全量选择为两个 case。

Temurin JDK `25.0.5.1+2` 执行
`.\gradlew.bat -I scripts/maid-altar-reborn-smoke.gradle spotlessApply build packageMaidAltarRebornSmoke`，
日志 `_work/altar-reborn-fix-20261212/additional-names/fixture-build.log` 为
`BUILD SUCCESSFUL in 2m 56s`，38 任务（20 执行），configuration cache 已保存。
Java 17 控制器冻结为该目录 `inputs/tlm-altar-reborn-smoke.jar`，SHA-256
`EB101ED0097EF63925A12A0324D6AE09ABC59A3185FE272196E37F86EE250895`；旧生产仍为 DF38。
停止 Gradle daemon 后运行新 runner 的 `-Case film-photo-names -ExpectedFailure
'film additional restore ignores stored root name'`，目录
`release-film-photo-names-20261212-033456-235/` 精确出现
`java.lang.AssertionError: film/photo-names: film additional restore ignores stored root name`。
唯一 `MAID_ALTAR_REBORN_FAIL case=film-photo-names`、零 case / suite PASS、结果文件 FAIL，
Java / runner 正常以 0 退出；`verification.json=NEGATIVE_BASELINE_CONFIRMED`。
实际 Java `17.0.21`、生产 / 恢复类 / 胶片类及控制器 / helper 来源、固定 SHA 和运行后
221 个 retained 文件核验均通过。这是旧包缺陷复现，尚不是修复通过。

生产候选复核另发现背包 `IBackpackData.load` 可在女仆附加读取期间合法改名，上游在该回调之后
不恢复旧名称；因此不能在整个附加读取结束后无条件恢复事件前置名称。适配应仅隔离原生父类的
根名称读取，并保留随后女仆 / 背包附加读取的效果；相关扩展对照随修复补充。

修复新增 `EntityMaid.readMaidAdditionalData`：仅原生父链读取使用含当前名称 / 可见性的 NBT 副本，
女仆自身及扩展回调仍读取完整原输入；完整 `readEntityFromNBT` 保持库存、父类、自身字段的原顺序。
原自身读取正文抽取前后逐字一致。祭坛 `spawnMaid` 和胶片共用新入口；照片与已存石板继续完整读取。
扩展夹具在同一名称 case 中追加第三次真实胶片恢复：`ToMaid` 注入唯一背包及完整子数据，
公开注册的 `IBackpackData.load` 先观察事件名称 / 可见性，再改名，加入世界后应保留回调值。
共享夹具同时服务独立专项和正式专服，完整 summary 新增 `additionalLoadNames=true`。

JDK 25 执行
`.\gradlew.bat -I scripts/maid-altar-reborn-smoke.gradle -I scripts/maid-stored-motion-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidAltarRebornSmoke packageMaidStoredMotionSmoke verifyMaidDedicatedAcceptanceJars`，
`additional-names/load-callback/fixed-build.log` 为 `BUILD SUCCESSFUL in 2m 41s`，
51 任务（28 执行），configuration cache 已保存。正式 controller 的 41 类与独立 addon 的 6 类
Java 17 / 包隔离检查通过。新固定输入保存在该目录 `inputs/manifest.json`：

| 输入 | SHA-256 |
| --- | --- |
| 生产 `touhou_little_maid-fixed.jar` | `6FE18BC6432EFF4BCA739E49FB435367DA54F3127F3D61D0E6FEB6E113F50DA3` |
| 祭坛 / 名称 controller | `F59DB6D96C94884A2404D21C19B8A9895883D23FF60CC496BF003CA7438DA904` |
| 存储运动 controller | `BCC0A2B77F3ED99A0B052862DC499D9B0F2EFA810EF9D9E9013F856960DB8AC1` |
| 正式 dedicated controller | `A0448C2BB812A8F7BFB9586EBB19ED30CE5EFC614D908CCA394A8B4FC9561556` |
| 独立 backpack addon | `F43FC4327B275B5D725A73771E8C27D9707C9986E2FEF42AC3C844AFD909362C` |

构建完成并停止 Gradle daemon 后启动新 runner 的 `-Case all`，目录
`additional-names/load-callback/release-all-20261212-035139-157/`。该次实际结果为 FAIL，
首个断言 `reborn/reborn: rebirth keeps fresh root angle and destination dimension`，
Java 正常以 0 退出，runner 因缺少完整 PASS marker 以 1 退出；没有生成通过的 verification。
复核目标 `EntityLivingBase` 构造器第 162–163 行确认 yaw 随机初始化，并令 head yaw 等于初始 yaw；
夹具错误地把保留新生角度要求写成了 yaw=0，存储运动夹具新增的祭坛断言也有同样问题。
此结果不计为生产修复通过；应修正夹具并重新构建 / 冻结控制器，不把生产强行归零来满足错误断言。
最终合并固定包的双版本 / 客户端验收仍待全部切片收尾。

修正夹具后再次执行同一 JDK 25 完整构建 / 三控制器命令，
`additional-names/constructor-angles/fixed-build.log` 为 `BUILD SUCCESSFUL in 52s`，
51 任务（15 执行），configuration cache 已保存；正式 controller 41 类 / addon 6 类的
Java 17 与包隔离检查通过。新夹具按两端构造器验证随机 yaw、零 pitch、head yaw 及目标维度，
另以当前 `51.5/-17.25` 对存储 `73/-19` 验证公开附加读取 helper 保留调用者角度且不改原 NBT。
仅夹具修改，生产 SHA 仍为 `6FE18BC6432EFF4BCA739E49FB435367DA54F3127F3D61D0E6FEB6E113F50DA3`。
新冻结输入在 `additional-names/constructor-angles/inputs/manifest.json`，旧失败控制器及运行目录保留：

| 输入 | SHA-256 |
| --- | --- |
| 祭坛 / 名称 controller | `0DBBA17AA19B6A4604E4D8C567D87F84A2A080F98A239FD454CFA062CF9C0E31` |
| 存储运动 controller | `B7669D1C02493488BFDC74C46B43F320BC059743EB8D7E8C64595AA7FE7B2241` |
| 正式 dedicated controller | `5BE9DD5CF4BFD43FC4DE38E0F74E1AB224A859E1074DCCAF0987E7B08B9E2B32` |

停止 Gradle daemon 后，对同一生产 SHA 启动祭坛 / 名称 `-Case all`，运行目录为
`additional-names/load-callback/release-all-20261212-040745-501/`；终态待核对，尚不据此标记修复通过。

该次祭坛 / 名称专项已终态通过：`verification.json=PASS`，Java `17.0.21` / runner 均正常退出 0，
221 个 retained 文件、实际生产 / restore / film 与 controller / helper 来源及固定 SHA 复核通过。
恰好两个有序 case PASS（`reborn`、`film-photo-names`）、唯一完整 summary、零 FAIL，实际断言 130 项。
覆盖六材料真实祭坛激活、取消加入后材料 / P 点守恒及重试、新生 UUID / 根 ForgeData 隔离、
随机构造角度与公开 helper 哨兵、胶片根名忽略 / 事件赋名、背包 load 回调改名及照片完整恢复对照。
没有使用错误零 yaw 夹具的失败结果作为修复通过，也没有覆盖两个旧包独立负基线。
同一生产 SHA 与新冻结存储运动 controller 随后启动七场景回归，目录
`_work/photo-motion-fix-20261212/release-all-20261212-041430-698/`；其终态独立核对后记录。

七场景运动回归也已终态通过：`release-all-20261212-041430-698/verification.json=PASS`，
Java `17.0.21` / runner 正常退出 0，221 个 retained 文件及运行来源 / 固定输入 SHA 核验通过。
恰好七个有序 case PASS（camera、backup、photo、slab、legacy、film、altar）、唯一完整 summary、
零 FAIL，实际断言 103 项。该回归确认照片 / 已存石板完整运动保留，以及胶片 / 祭坛的新生根状态，
不把全部恢复入口统一过滤为附加读取。AUD-105 / 112 按本片已验证范围关闭；正式write接线已加入，
最终合并固定包 Java 17 / 25 专服双阶段及完整客户端验收仍待剩余实现片完成。

## 434. P3：原生驯服与背包装备完成链（AUD-106 / 108，验证中）

2026-12-12 在提交 `cf9dcca` 后仅应用共享 Native completion 夹具，未应用两项生产修复。
唯一 `DedicatedNativeCompletionChecks` 同时供独立薄 FML wrapper 和后续正式write阶段复用；
当前六模式分别隔离驯服事件时序、末件销毁、创造背包恢复、回调相对销毁顺序与真实余栈。
真实 `EntityPlayerMP.interactWith`、原生销毁事件、内存 channel 及世界玩家查找可验证交互链，
仍明确 `actualSocket=false`，不外推为真人网络验收。

Temurin JDK `25.0.5.1+2` 执行
`.\gradlew.bat -I scripts/maid-native-completion-smoke.gradle spotlessApply build packageMaidNativeCompletionSmoke`，
日志 `_work/native-taming-backpack-20261212/shared-validation/fixture-build.log` 为
`BUILD SUCCESSFUL in 2m 46s`，38 任务（20 执行），configuration cache 已保存。
共享薄wrapper的静态runner契约检查通过6模式 / 5独立负例 / 156项合成断言，此结果不是游戏行为通过。
新冻结输入记于该目录 `inputs/manifest.json`：

| 输入 | SHA-256 |
| --- | --- |
| 未修106/108生产包 | `6FE18BC6432EFF4BCA739E49FB435367DA54F3127F3D61D0E6FEB6E113F50DA3` |
| 共享独立 controller | `990E92E1991814DABAB05D78B8A0E19E445F59F63E5B0DF94305361D99CBF083` |

停止Gradle daemon后开始串行执行五个新目录的独立负例：`taming`、`taming-destroy`、
`backpack`、`backpack-events`、`backpack-hooks`。每项仅接受所选模式精确首断言、
零case/suite PASS、唯一FAIL、实际运行来源/SHA与正常退出，待逐项终态后追记；当前不宣称已复现或修复。

首项 `release-taming-negative-20261212-042716-620/` 已终态：
`verification.json=NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: taming/taming conversion=false creative=false count=1: MaidTamedEvent sees completed held count`。
Java `17.0.21` / runner 正常退出0，221 retained、实际三项生产类 / 共享helper来源及冻结SHA通过；
零case/suite PASS、唯一所选模式FAIL。该结果证明旧包事件可见扣减时序错误，不作为修复通过。
随后串行第二项为 `release-taming-destroy-negative-20261212-043331-771/`，尚待终态。

第二项 `release-taming-destroy-negative-20261212-043331-771/` 已终态：
`verification.json=NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: taming-destroy/taming conversion=false creative=false count=1: native taming item-destroy event count expected=1 actual=0`。
Java / runner 正常退出0，221 retained、固定来源/SHA通过，零case/suite PASS、唯一FAIL。
这独立区分驯服事件时序与玩家末件销毁缺失，仍未应用106生产修复。
第三项串行开始于 `release-backpack-negative-20261212-043940-709/`，待终态核对。

第三项也已终态：`release-backpack-negative-20261212-043940-709/verification.json`
为 `NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: backpack/backpack id=small_backpack creative=true count=1: native creative restores original held reference and count`。
Java `17.0.21` / runner 正常退出0，221 retained、实际生产 / helper 来源与冻结SHA通过，
零case/suite PASS、唯一FAIL。该负例独立证明旧创造背包换栈阻止原生数量恢复；
第四项 `release-backpack-events-negative-20261212-044550-220/` 已串行启动，尚不预记其结果。

第四项现已终态：`release-backpack-events-negative-20261212-044550-220/verification.json`
为 `NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: backpack-events/backpack id=native_completion_smoke:stacked creative=false count=1: put-on hook precedes native stack destruction`。
Java / runner 正常退出0，221 retained、实际来源与固定SHA通过，零case/suite PASS、唯一FAIL。
该结果独立证明生存末件提前销毁使扩展回调观察不到原生完成前状态。
第五项 `release-backpack-hooks-negative-20261212-045222-424/` 随后串行启动，仍待终态。

第五项已终态：`release-backpack-hooks-negative-20261212-045222-424/verification.json`
为 `NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: backpack-hooks/backpack id=native_completion_smoke:stacked creative=false count=3: put-on hook sees actual original remainder`。
Java / runner 正常退出0，221 retained、实际来源及冻结SHA通过，零case/suite PASS、唯一FAIL。
该结果独立证明未耗尽背包回调收到副本而非真实余栈。五项批次 runner 已正常退出0并报告
`NATIVE_COMPLETION_FIVE_NEGATIVE_RUNNERS_FINISHED`；核对无活Java进程后，才应用106生产修复并启动完整构建。

AUD-106 生产片保留原手持栈供 `EntityPlayer.interactWith` 完成末件销毁，并把 `MaidTamedEvent`
移到扣减、获取计数、清导航 / 目标及成就之后。JDK 25 执行同一完整构建 / standalone打包命令，
`aud106-validation/build.log` 为 `BUILD SUCCESSFUL in 2m 19s`，38任务（15执行），configuration cache已保存。
停止daemon后冻结 `aud106-validation/inputs/manifest.json`：生产
`32E037C35683F756F59D1D74BFAB8A5CABCA8239A08255198EA7FA249E50E7E9`；
controller继续使用负基线同一个 `990E92E1991814DABAB05D78B8A0E19E445F59F63E5B0DF94305361D99CBF083`。
依次启动 `taming`、`taming-destroy` 正例，第一目录为
`release-taming-acceptance-20261212-050333-066/`；须逐项终态核对，不以构建成功代替行为通过。

第一正例已终态：该目录 `verification.json=PASS`，Java `17.0.21` / runner退出0，
221 retained、实际类来源和固定SHA通过，6条有序驯服case、唯一summary、零FAIL，实际130项检查；
覆盖生存 / 创造、普通 / 配置可堆叠驯服 / 转换工具，以及事件内扣栈 / 计数 / 目标 / 成就和回调修改保留。
第二正例 `release-taming-destroy-acceptance-20261212-051010-851/` 随后串行启动，尚待终态。

第二正例也已终态：`verification.json=PASS`，Java `17.0.21` / runner正常退出0，
221 retained、固定来源 / SHA复核通过，6条有序case、唯一summary、零FAIL，实际88项检查。
这独立确认末件 `PlayerDestroyItemEvent` 恰一次并携带原栈、发生在驯服成就之后；
生存余件及创造模式无错误销毁。两个正例批次退出0，AUD-106按本片范围关闭；
尚未应用108，正式共享接线及最终合并固定包双版本 / 客户端验收继续后续执行。

随后应用 AUD-108 生产片与五个旧扩展 / 卸包夹具修订：`onPutOn` 接收扣减后真实余栈，
原生玩家外层负责创造恢复及生存末件销毁。JDK `25.0.5.1+2` 执行
`.\gradlew.bat -I scripts/maid-native-completion-smoke.gradle -I scripts/maid-backpack-extension-smoke.gradle -I scripts/maid-backpack-unload-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidNativeCompletionSmoke verifyMaidDedicatedAcceptanceJars`，
`aud108-validation/build.log` 为 `BUILD SUCCESSFUL in 3m 11s`，51任务（31执行），configuration cache已保存。
正式 controller 45类与独立 addon 6类的Java17/包隔离检查通过。新冻结输入
`aud108-validation/inputs/manifest.json`：生产
`DC18B737CA3F53619AB79318C847E9464D279E1699C64D414E7ED1E5BDA768A6`，
共享controller仍为负基线同一 `990E92E1991814DABAB05D78B8A0E19E445F59F63E5B0DF94305361D99CBF083`。
完整GTNH原生联合专项 `-Mode all` 已启动于
`release-all-acceptance-20261212-052742-338/`，尚待终态，不以构建成功替代业务通过。

该次联合专项现已终态通过：`verification.json=PASS`，实际Java17.0.21，Java / runner退出0，
221 retained文件、实际生产三类与helper/controller来源及固定SHA均通过。恰好24条有序case、
唯一summary、零FAIL：6个驯服、18个背包、10组对照，共386项检查。包含7种内置背包与真实扩展、
单件 / 余件、生存 / 创造、`onPutOn`实际原栈与修改传播、成就后原生销毁，以及换装返回物 / 液体 /
冷却 / 取消掉落守恒。内存channel / 入世界EntityPlayerMP仍不代表实际socket客户端。
随后应用正式write共享helper注册、执行及幂等清理，runner强制24条有序case和唯一完整summary；
该接线的独立完整构建结果另行核对，最终合并固定包双版本write/read与客户端仍待其余切片完成。

正式接线的同命令JDK25完整构建已通过：`aud108-validation/formal-build.log` 为
`BUILD SUCCESSFUL in 46s`，51任务（8执行），configuration cache已保存，controller45类 / addon6类
Java17与隔离核验通过。本片没有宣称正式write整套已运行；该调用将随最终合并固定包执行。

## 435. P6：精简固定发布模板的启动依赖（验证中）

2026-12-12 从同一完整GTNH发布实例按文件来源/SHA冻结的精简模板用于日常独立专项，
不替代最终完整GTNH包双版本write/read及客户端验收。此工作没有恢复暂缓的性能优化。
`_work/trimmed-release-template-20261212/server` 首次试跑复用已通过AUD-106的生产32E与
controller990E，运行目录为第434节同根下的 `release-taming-acceptance-20261212-052450-596/`。
Java17进程2828正常退出0，runner因缺少场景结果退出1；未进入任何业务case。
实际错误为 EtFuturum `PotionLevitation` preInit 调用原生 `Potion` 构造器时
`ArrayIndexOutOfBoundsException: Index 134 out of bounds for length 32`，不能当作驯服负例或回归通过。

原GTNH配置保留 `levitationID=134`，原包由EndlessIDs扩展药水数组；模板漏掉这一隐含依赖。
v2保留原模板全部文件字节，仅补原发布包的EndlessIDs1.7.4、ChunkAPI0.8.4及
`endlessids.cfg`（`extendPotion=true`）。实际EndlessIDs注解要求ChunkAPI>=0.8.3及
FalsePatternLib>=1.12.2，模板已有FalsePatternLib1.12.2；实际PotionMixin将数组扩为65536。
没有修改EtFuturum功能或药水ID。v2位于该目录 `v2/server`，77文件、16个物理mod JAR，
133252127字节；逐文件源与目标SHA/库存核验通过，见 `v2/static-verification.json`。
当前仅静态核验，尚未通过v2游戏启动；原v1失败现场与manifest均保留。

v2首轮动态试跑已通过：第434节同根目录的
`release-taming-acceptance-20261212-053633-843/verification.json=PASS`，Java17.0.21 / runner正常退出0，
18 retained文件（16个模板mod加生产 / controller）、实际来源与固定32E / 990E SHA通过。
6个有序驯服case / 2组对照 / 130项检查、唯一summary、零FAIL；这只证明该精简组合加载及该专项通过。
之后的独立金苹果 / 用餐专项可明确使用v2作为复制源，每个缺陷仍需自身实际运行证据。
最终专服总验收仍使用完整包，不使用本精简模板运行依赖暮色 / GT等内容的正式controller。

## 436. P3：金苹果原生完成与实际食物余栈（AUD-107，验证中）

2026-12-12 提交背包片 `29cb571` 后，安装唯一共享 `DedicatedGoldenAppleNativeChecks` 与薄FML
wrapper，尚不修改生产金苹果处理。真实入世界 `EntityPlayerMP.interactWith`、原生销毁事件及
`MaidAfterEatEvent` 观察覆盖14场景；内存channel明确 `actualSocket=false`。

JDK25.0.5.1+2执行
`.\gradlew.bat -I scripts/maid-golden-apple-native-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidGoldenAppleNativeSmoke verifyMaidDedicatedAcceptanceJars`，
`_work/golden-apple-native-fix-20261212/shared-validation/fixture-build.log` 为
`BUILD SUCCESSFUL in 2m 59s`，47任务（28执行），configuration cache已保存。
正式controller48类 / addon6类Java17与隔离核验通过。冻结 `shared-validation/inputs/manifest.json`：
未修107生产复用已验DC18，controller为
`9632012993E6D28A092213183C6EC7B053DBC89B635C3A85F71C558618F95A2A`。

停止Gradle daemon后，使用第435节已动态通过的v2模板、同一冻结输入，分别运行独立
`count` / `payload` 负例。第一目录 `release-count-negative-20261212-054218-224/` 已终态：
`verification.json=NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: creative=true enchanted=false count=1 mutate=false native creative retains original apple stack`。
Java17.0.21 / runner退出0，18 retained文件、实际生产 / handler / helper / controller来源及固定SHA通过，
零case/suite PASS、唯一所选FAIL、completedCases=0；不是启动失败或修复通过。
第二目录 `release-payload-negative-20261212-054328-301/` 正在独立运行，待核终态。

第二项现已终态：同目录 `verification.json=NEGATIVE_BASELINE_CONFIRMED`，精确
`java.lang.AssertionError: creative=false enchanted=false count=1 mutate=false post-eat event retains actual remainder object`。
Java17.0.21 / runner退出0、18 retained、实际来源 / 固定SHA通过，零case/suite PASS、唯一FAIL、
completedCases=0。两项批次runner退出0，核对没有活Java后应用生产最小修复及正式共享接线，
正在重新完整构建；原两个负基线与冻结controller保留，尚不宣称新包14场景通过。

生产及正式write接线的同命令JDK25完整构建已通过：`shared-validation/fixed-build.log` 为
`BUILD SUCCESSFUL in 2m 10s`，47任务（23执行），configuration cache已保存，controller48类 / addon6类
Java17与隔离通过。`shared-validation/fixed-inputs/manifest.json` 冻结新生产
`BC591DD059BBC217426037B09BE24D4619FD1A4CC13360ABFEA76EECFA3EC79B`、原9632共享controller，
正式controller `569D3A062810FCC0677F889D01BED9E711C62F7D00F9F65BC7EC8623C3BD786C`。
生产按进食前metadata抓取附魔类型，对原栈扣一并直接发布真实余栈；正式write复用同一helper，
runner强制14个有序case与唯一完整summary。停止daemon后对v2启动新包 `-Mode all`，目录
`release-all-acceptance-20261212-054840-525/`，尚待终态核对。

该次新包专项现已终态通过：同目录 `verification.json=PASS`，Java17.0.21 / runner退出0，
18 retained文件、实际handler / maid / helper / wrapper来源及冻结SHA通过；14个有序case、
唯一summary、零FAIL，共250项检查。覆盖12个食用 / 2个归属与GUI对照，普通 / 附魔、生存 / 创造、
数量1 / 3、事件内count0 / 2及真实引用、NBT / count / metadata修改传播、类型快照成就、药效与
原生销毁事件；并未覆盖自主进食另两个入口或实际socket客户端。AUD107按本片范围关闭，
正式write整套及最终合并固定包双版本 / 客户端仍待后续实现收尾。

## 437. P3：自主用餐食后余栈与普通家园餐治疗（AUD-109 / 110，验证中）

2026-12-12 核对中断现场：HEAD `12afc9a`，仅109/110共享夹具三个新增文件未提交，
无遗留Java进程。中断前JDK25.0.5.1+2的
`.\gradlew.bat -I scripts/maid-meal-remainder-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidMealRemainderSmoke verifyMaidDedicatedAcceptanceJars`
已成功，`_work/meal-event-remainder-20261212/shared-validation/fixture-build.log` 为
`BUILD SUCCESSFUL in 2m 35s`，47任务（28执行），configuration cache已保存；正式controller50类 /
addon6类Java17与包隔离通过。本次直接续用冻结输入，没有重复该构建。

`shared-validation/inputs/manifest.json` 固定未修生产
`BC591DD059BBC217426037B09BE24D4619FD1A4CC13360ABFEA76EECFA3EC79B`，共享controller
`59BC878B0F60B58E77DAADE07EF78DB80BF9DBE84543D9A67CE76AE0B9A8477D`。
停止daemon后以第435节v2模板分别运行 `formal-shared/run-release.ps1 -Mode remainder`
和 `-Mode home-health`，均带 `-ExpectNegativeBaseline`，两次已终态：

- `formal-shared/release-remainder-20261212-055656-488/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确断言为 `remainder/WORK_MEAL/0/3/item.bread/mutation=0: event uses original hand stack`。
- `formal-shared/release-home-health-20261212-055848-489/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确断言为 `home-health/item.bread/main: home meal does not add nutrition healing`。

两次均为Java17.0.21 / runner正常退出0、18 retained文件、实际生产四类与helper / wrapper来源及
固定SHA核验通过；completedCases=0、零case / suite PASS、唯一所选FAIL。启动或其它异常没有
计作负基线。随后只应用109生产片，正在完整构建；110生产仍未修改，尚不宣称修复通过。

109生产片完整构建已通过：`shared-validation/aud109-build.log` 为
`BUILD SUCCESSFUL in 2m 34s`，47任务（23执行），configuration cache已保存，正式controller50类 /
addon6类Java17与隔离核验通过。`aud109-inputs/manifest.json` 冻结生产
`A60E15072F8ACEE128BAAD179E74F223046729957C10EBB81C10C8CA37D14850`；重打的共享controller
与负基线59BC逐字节相同。停止daemon后使用该固定输入运行 `-Mode remainder`，
`formal-shared/release-remainder-20261212-060349-860/verification.json=PASS`：Java17.0.21 / runner退出0，
18 retained、固定SHA及实际来源通过；72个有序case、唯一summary、零FAIL，2,896项检查 /
2,304手动实体tick。范围包括WORK / HEAL / HOME双手、末件 / 余件、原栈数量 / NBT修改、
普通事件换手、汤返回结果、容器、呼吸入口、中断及真实HOME借餐；不代表自然Brain或实际socket。

随后单独应用110及109/110正式共享接线，完整构建同时显式编译旧家园餐专项的新健康断言：
`.\gradlew.bat -I scripts/maid-meal-remainder-smoke.gradle -I scripts/maid-home-meal-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build compileMaidHomeMealRegressionJava packageMaidMealRemainderSmoke verifyMaidDedicatedAcceptanceJars`。
构建及新固定包的健康 / 联合专项结果待终态核对。独立新增AUD120的装备事件边界已登记，
本片没有用109食后事件专项替代它，也没有恢复暂缓的性能优化。

110及正式接线的完整构建已通过：`shared-validation/aud110-formal-build.log` 为
`BUILD SUCCESSFUL in 2m 56s`，49任务（23执行），configuration cache已保存；旧家园餐专项显式
Java8编译、正式controller50类 / addon6类Java17与隔离均通过。冻结 `aud110-inputs/manifest.json`：
生产 `B1820F0DE2F322CBE69260B3ACAF91C9B33C542D504E25FD10F8372032128DD1`，
共享controller仍59BC，正式controller
`1E4FE6794A5AF3558D05137721FE20E795CCCBF1D557AA8402C796F4BE41B751`。

停止daemon后以固定新生产 / 原共享controller运行 `-Mode all`，
`formal-shared/release-all-20261212-060917-975/verification.json=PASS`，Java17.0.21 / runner退出0，
18 retained、实际生产 / helper来源和SHA通过。80个有序case、唯一summary、零FAIL，
3,210项检查 / 2,560手动实体tick，包含72余栈场景及8个独立新女仆健康对照。
AUD109/110按本片范围关闭；旧HOME专项其余库存契约将随111等后继片迁移后整体回归，
正式write整套与最终合并固定包双版本 / 客户端仍待其余实现，不借本次专项宣称完成总目标。

## 438. P3：正常完成副手整理与持久隐藏库存（AUD-111，验证中）

2026-12-12 在 `70b8550` 上仅安装共享 `MaidHandLifecycleChecks`、薄wrapper及发布来源适配，
尚未修改111生产。JDK25.0.5.1+2执行
`.\gradlew.bat -I scripts/maid-hand-lifecycle-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidHandLifecycleSmoke verifyMaidDedicatedAcceptanceJars`，
`_work/meal-hand-lifecycle-20261212/current-validation/fixture-build.log` 为
`BUILD SUCCESSFUL in 2m 47s`，47任务（26执行），configuration cache已保存；正式controller50类 /
addon6类Java17与包隔离核验通过。

冻结 `current-validation/inputs/manifest.json`：未修111生产直接复用第437节已验B182包，
独立controller为 `1912095897CCB3AF035D56F3CA6BF82118491A953B277155DB7F8BA8B4DDF43E`。
停止daemon后使用第435节v2模板，以同一冻结输入串行运行 `formal-shared/run-release.ps1`
的 `aud111-direct` / `aud111-borrow` / `aud111-home -ExpectNegativeBaseline`；结果待各进程终态核对。
这三个入口分别复现副手未整理、源背包仍占位、家园原手物实际占储物格，不能由第一个失败推定其余负例。

三个负例现均已终态 `NEGATIVE_BASELINE_CONFIRMED`：
`formal-shared/release-aud111-direct-20261212-061621-721/`、
`release-aud111-borrow-20261212-061730-288/`、`release-aud111-home-20261212-061832-151/`。
精确断言分别为 `direct/WORK_MEAL/1/3/0: completed offhand is empty after hand-back`、
`borrow/0/2: source is emptied instead of storing the displaced hand`、
`home/2: capacity check does not actually park the original in storage`。
每次Java17.0.21 / runner正常退出0、18 retained、固定来源 / SHA通过；completedCases=0、
零case / suite PASS、唯一所选FAIL，没有将启动或其它异常当作缺陷复现。

随后应用strict core、109最终位置迁移、旧Brain / 呼吸 / 家园餐夹具迁移及正式共享接线；
没有应用改变上游同步可见顺序的optional保护。109迁移使用
`resume-20261212/after111-formatted-fixture.patch`，保留事件监听器正文与原栈断言逐字不变。
首次完整构建 `current-validation/core-build.log` 失败于旧HOME统计方法仅接受MaidInventory，
新增隐藏槽 / 餐桌调用导致8个IInventory / InventoryBasic类型不匹配；不是生产或游戏负例。
将该方法参数放宽为它实际使用的IInventory接口，未修改统计实现或断言；重新执行
`.\gradlew.bat -I scripts/maid-hand-lifecycle-smoke.gradle -I scripts/maid-meal-remainder-smoke.gradle -I scripts/maid-home-meal-smoke.gradle -I scripts/maid-brain-smoke.gradle -I scripts/maid-swim-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build compileMaidHomeMealRegressionJava compileMaidBrainRegressionJava compileMaidSwimRegressionJava packageMaidHandLifecycleSmoke packageMaidMealRemainderSmoke verifyMaidDedicatedAcceptanceJars`，
结果待终态核对。旧HOME / Brain / 呼吸动态回归仍需执行，不以编译代替行为通过。

该重建 `core-rebuild.log` 在1m11s后发现旧Brain夹具两个既有 `List.of` 调用，与其init脚本声明的
Java8 `--release 8` 不兼容；HOME类型修正已编译通过，呼吸夹具也已进入编译。
将这两个单元素列表改为等价的Java8 `Collections.singletonList`，保留场景与断言，按同一完整命令
再次构建到 `core-rebuild-2.log`。没有放宽release级别或以失败构建的JAR启动游戏。

该次重建已终态成功：`BUILD SUCCESSFUL in 28s`，57任务（13执行），configuration cache已保存。
冻结 `current-validation/core-inputs/manifest.json` 的生产
`4CC618F4C7614545DBFD5171921FA54850A9C63A35C06C8009FCFD29625F5B6C`，
原独立hand controller仍为1912，迁移后的109/110 controller为
`58FFA48951CD28B4EAC367E53A0B0DC2F58323F5E52845994964741B27C52ED2`。
首次正例 `formal-shared/release-all-20261212-062858-198/` Java正常退出0，但业务在完成53例后失败，
精确为 `rejected/inflight-read/1/retry: retry releases the replacement snapshot at most once`；runner退出1，
没有记为通过。源码复审确认夹具先填满背包、随后借餐清空来源6格，生产重试会优先将余物放进空格，
夹具却要求5根木棍必须出现在世界；失败日志没有打印实际库存ledger，不据此声称已观测库存5根。
只在该场景重试前重新填满储物格，明确原定world输出路线；
没有修改生产所有权逻辑或放宽守恒断言。

同一完整构建命令重跑到 `current-validation/core-retry-fixture-build.log`，
`BUILD SUCCESSFUL in 47s`，57任务（12执行），configuration cache复用。
冻结 `current-validation/core-retry-inputs/manifest.json`：生产仍为4CC6，
更新hand controller为 `187A39371D2E45B9106DAC6E7C1DD85539365F5DCB0A038FE46963757D32A401`，
109/110 controller仍58FF，正式controller为
`D3C8D24EC42B85B33E2BBFC76C01C353433FF232586C22090DD1F4CC299F6755`。
停止daemon后使用精简v2模板复跑all，
`formal-shared/release-all-20261212-063548-047/verification.json=PASS`：Java17.0.21 / runner退出0，
18 retained、生产六类 / 隐藏库存 / helper / wrapper来源与固定SHA通过；58个有序case、唯一summary、
零FAIL，3,813项检查 / 2,637手动实体tick。覆盖normal27、cancel9、NBT5、death5、rejected12，
没有额外启动这些分类的独立重复运行，不将手动tick称自然Brain或socket验证。
三个独立111正例及迁移后109/110 all80已在同一冻结输入下终态通过，编排报告为
`current-validation/core-positive-20261212-063758-236/verification.json=PASS`；它严格复核上述all58证据，
没有重复启动all或各分类。三个新包入口分别为
`release-aud111-direct-20261212-063759-415/`（17检查 / 8tick）、
`release-aud111-borrow-20261212-063907-076/`（19检查 / 8tick）、
`release-aud111-home-20261212-064012-054/`（18检查 / 8tick），均位于原formal-shared目录，
各唯一case / summary、零FAIL、Java / runner退出0、固定SHA和实际来源通过。
109/110回归为 `_work/meal-event-remainder-20261212/formal-shared/release-all-20261212-064119-642/`，
80有序case、唯一summary、零FAIL，Java17.0.21 / runner退出0、固定4CC6 / 58FF及实际来源通过。
正式write已接同一111 helper并完成构建；旧HOME / Brain / 呼吸动态回归、
最终完整GTNH双版本write/read与客户端仍未由本次精简专项证明。

## 439. P3：等价换栈继续与NoAI用物计时（AUD-114 / 115，验证中）

2026-12-12 111已提交 `4f6877c`。沿用第438节固定生产4CC6和hand controller187A，
使用 `_work/meal-hand-lifecycle-20261212/aud114115-resume/run-release.ps1`，
精简v2模板分别运行两个独立 `-ExpectNegativeBaseline`，均已终态：

- `aud114115-resume/release-aud114-equal-stack-20261212-064243-989/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确为 `java.lang.AssertionError: AUD114 equivalent replacement continues original item timer`。
- `aud114115-resume/release-aud115-noai-20261212-064347-561/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确为 `java.lang.AssertionError: AUD115 NoAI setter preserves an existing use`。

两个目录均在上述111私有根，Java17.0.21 / runner退出0、18 retained、实际生产六类 / 隐藏槽 /
helper / wrapper来源和固定SHA通过，completedCases=0、零case/suite PASS、唯一对应FAIL。
没有以API或启动异常代替缺陷复现。

先只应用114生产与正式接线。实际111经过Spotless后原114候选的if上下文不能直接应用，使用
`aud114115-resume/aud114-formatted-after111-production.patch`（SHA
`CF36982203480E5F76CB9B659996E39CA8ADFFAD8D4D85D52841E7F577609E14`），
与原候选词法token等价，实际树严格check/apply通过。
`.\gradlew.bat -I scripts/maid-hand-lifecycle-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidHandLifecycleSmoke verifyMaidDedicatedAcceptanceJars`
在 `current-validation/aud114-build.log` 成功：JDK25.0.5.1+2、2m39s、47任务（26执行），
configuration cache已保存；正式controller55类 / addon6类Java17与隔离核验通过。
`current-validation/aud114-inputs/manifest.json` 冻结生产
`1FF57CC2434B9F155639F4C3C7001A149A7D9600BB87DE4DE8F084C2A498CE1F`，
hand controller仍187A，正式controller
`A9968A0BD4846021FF6EC3F8E514820A70946F0F906E366F469D7D7F6767ADB9`。
停止daemon后，以同一负例hand controller运行四组等价 / 改数量 / 改tag / 改物品正对照，
`aud114115-resume/release-aud114-equal-stack-20261212-064854-280/verification.json=PASS`：
Java17.0.21 / runner退出0、18 retained、固定SHA与实际来源通过；四个有序case、唯一summary、零FAIL，
27项检查 / 38手动实体tick。等价及变数量栈继续第3tick、只消费当前栈并正常整理；
改tag / 物品终止且无完成事件或消费。正式write已接同helper四例并构建，不将手动tick当自然Brain或socket验收。
115生产尚未应用，不将已取得的负例或114构建当作115修复通过。

114四例通过后提交 `3f5d8ef`，随后单独应用115生产、格式化后的core-policy迁移和115正式接线。
只移除NoAI setter的额外 `stopUsingItem`；目标 / 移动暂停仍沿用原平台适配，
cancel9 / all58中的NoAI场景改为验证原计时完成一次、消费一份及普通副手整理，场景数不变。
同一完整构建命令在 `current-validation/aud115-build.log` 成功：JDK25.0.5.1+2、2m38s、
47任务（28执行），configuration cache已保存；正式controller55类 / addon6类Java17与隔离通过。
`current-validation/aud115-inputs/manifest.json` 冻结生产
`0FC7729B9700B466D47E017D63A6663A9DA786D772CEF147188CFEEDCA235B1C`，
迁移后的hand controller为 `A45234FCCDAD3DAEC25E3D810663FC1951E809B70942DAAA16724A28FD33F0D7`，
正式controller为 `A8376230945E590CF564FDADCD4F94C76256434FC8302B043AF58390EA13F177`。
停止daemon后以原负例controller187A分别运行115两例 / 114四例；all58使用新policy controllerA452，
109/110 all80继续使用第438节冻结58FF。各运行均用同一新生产0FC7、精简v2模板及全新目录，
当前正在串行验证，未将构建成功当作动态通过。

上述串行验证现已全部终态通过，各Java17.0.21 / runner退出0、18 retained、固定输入SHA与实际来源通过，
每组精确有序case、唯一summary、零FAIL：

- `aud114115-resume/release-aud115-noai-20261212-065504-801/verification.json=PASS`：
  两例 / 29检查 / 16手动tick，直接与借餐切换NoAI后继续原计时、完成一次并正常整理隐藏手物。
- `aud114115-resume/release-aud114-equal-stack-20261212-065617-240/verification.json=PASS`：
  四例 / 27检查 / 38手动tick，原187A controller回归。
- `aud114115-resume/release-all-20261212-065720-208/verification.json=PASS`：
  新A452 policy controller的58例 / 3,815检查 / 2,637手动tick；包含cancel9，没有重复启动cancel分类。
- `_work/meal-event-remainder-20261212/formal-shared/release-all-20261212-065822-085/verification.json=PASS`：
  原58FF controller的109/110联合80例回归，生产仍为同一0FC7。

前三个目录仍位于 `_work/meal-hand-lifecycle-20261212/`。正式write使用同一迁移后helper，
严格要求all58 / 114四例 / 115两例三个summary、64个case并拒绝额外marker；已完成构建。
这里不覆盖自然Brain、实际socket或完整包既有NoAI命令 / 物理 / 被动盾 / 跨JVM场景；
这些仍随最终同SHA完整GTNH验收复核，旧HOME / Brain / 呼吸后继迁移及动态回归也继续后续。

## 440. P3：所选用餐规则分派与饰品归属（AUD-116）

2026-12-12 接续核对 HEAD `522534c`：111 / 114 / 115已提交，只有116夹具三文件未提交，
无遗留Java进程；没有重复构建已完成的fixture。其JDK25完整构建记录为
`_work/meal-dispatch-116-20261212/current-validation/fixture-build.log`：2m36s、47任务（28执行）。
夹具采用 `check116-current-20261212/fixture-seeded.patch`，只在每次真实 `onUpdate` 前设RNG种子0，
隔离NoAI外随机回血对健康对照的干扰；未改变生产随机行为、case、tick或断言。

以下路径均以 `_work/meal-dispatch-116-20261212/` 为根。`current-validation/inputs/manifest.json`
冻结未修116生产 `0FC7729B9700B466D47E017D63A6663A9DA786D772CEF147188CFEEDCA235B1C`，
独立controller `4FA86F995032007D4DB10D9006A073F17741E7F614B576D5DA1E7D93D1E90C8F`。
使用本目录 `run-release.ps1`、Java17.0.21、精简v2模板，逐组 `-ExpectNegativeBaseline`：

| 模式 | 实际目录 | 结果 |
| --- | --- | --- |
| custom | release-custom-negative-20261212-070537-535 | 自定义规则隐式饰品精确负例 |
| active | release-active-negative-20261212-070717-353 | 已有用物时规则被拒精确负例 |
| hand | release-hand-negative-20261212-070824-319 | 饰品换手后规则被拒精确负例 |
| count | release-count-negative-20261212-070950-070 | 饰品改数量后规则被拒精确负例 |
| bauble-start | release-bauble-start-negative-20261212-071051-574 | 饰品启动另一动作后规则被拒精确负例 |
| default-repeat | release-default-repeat-negative-20261212-071151-532 | 默认规则重复分派缺饰品精确负例 |

六次均 `NEGATIVE_BASELINE_CONFIRMED`，Java / runner退出0、18 retained、实际来源与固定SHA通过；
completedCases=0、零case / suite PASS、唯一所选精确FAIL。汇总为
`current-validation/negative-evidence.json`，未将启动、类缺失或其它断言当作缺陷复现。

随后严格应用116生产与旧HOME饰品次数迁移；通用入口直接调用所选规则，默认规则自己发布饰品，
保留原参数与回调前营养快照。执行
`.\gradlew.bat -I scripts/maid-meal-dispatch-smoke.gradle -I scripts/maid-home-meal-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build compileMaidHomeMealRegressionJava packageMaidMealDispatchSmoke verifyMaidDedicatedAcceptanceJars`，
`current-validation/production-build.log` 为JDK25.0.5.1+2完整成功：2m41s、49任务（25执行），
configuration cache保存，旧HOME显式编译、正式controller59类 / addon6类Java17与隔离通过。
停止daemon后冻结 `current-validation/fixed-inputs/manifest.json`，生产为
`7159869396524BA440C0B9DFB24FA551C72338C9DE0629B56DF442891C3AC9E7`；独立controller仍为原4FA8。

同一原负例controller运行 `-Mode all`，
`release-all-acceptance-20261212-071642-540/verification.json=PASS`：九个有序case、60检查、
16手动实体tick、唯一summary、零FAIL；Java17.0.21 / runner退出0、18 retained、生产七类及helper /
wrapper来源与固定SHA通过。all9已包含六个负模式及HEAL / WORK / HOME三默认对照，
没有机械重复启动各正子模式，不将手动tick称自然Brain或socket验收。

正式write接线复用同一 `DedicatedMealDispatchChecks`，核对helper / 生产实际来源与SHA；
write严格all9，read禁止重复suite。同一完整构建命令在 `current-validation/formal-build.log` 成功：
48s、49任务（7执行），configuration cache保存，正式controller59类 / addon6类隔离通过。
`current-validation/formal-inputs/manifest.json` 冻结生产仍7159，正式controller为
`FE02B3767B581E3BBF7A4149384653DA5ADD9532F1C50FF830B36C3E39F3DB0A`；正式runner解析通过。
最终完整GTNH双版本write/read及客户端、旧HOME动态回归仍待后继片完成。
本片不证明113周期结算、117分类、118新动作归属、119 HOME开始边界或120装备事件已经修复。

## 441. P3：自然周期用餐调度（AUD-113）

2026-12-12 116已提交 `4e0a026`。安装
`_work/meal-periodic-scheduler-20261212/natural-fixture/formal-shared/fixture.patch`，
采用唯一共享自然helper，未叠加旧版fixture。JDK25完整命令
`.\gradlew.bat -I scripts/maid-periodic-scheduler-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidPeriodicMealSchedulerSmoke verifyMaidDedicatedAcceptanceJars`
在 `current-validation/fixture-build.log` 成功：2m3s、47任务（28执行），configuration cache保存，
正式controller64类 / addon6类Java17和隔离通过。以下current-validation路径均以
`_work/meal-periodic-scheduler-20261212/` 为根。

停止daemon后冻结 `current-validation/inputs/manifest.json`；未修113生产沿用已验116包7159，
自然controller为 `F1288D4BFFE4FFF942C9E5E44636BC7E93E0C7937EB47DB95099C4FA3BC4F043`。
使用 `natural-fixture/formal-shared/run-release.ps1`、Java17.0.21及精简v2模板，
分别运行 `heal` / `work -ExpectNegativeBaseline`：

- `natural-fixture/formal-shared/release-heal-negative-20261212-072321-969/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确为 `natural HEAL rechecks an active long food through the registered Brain`。
- `natural-fixture/formal-shared/release-work-negative-20261212-072439-725/verification.json=NEGATIVE_BASELINE_CONFIRMED`，
  精确为 `first RIDE_WORK evaluation has its independent fresh rate counter`。

两次Java / runner正常退出0、18 retained、固定SHA及实际来源通过，completedCases=0、
零case / suite PASS、唯一所选FAIL；不把启动或其它异常当缺陷复现。

随后严格应用113生产、HOME开始效果迁移及HOME / BREATH隔离。完整构建命令为
`.\gradlew.bat -I scripts/maid-periodic-scheduler-smoke.gradle -I scripts/maid-home-meal-smoke.gradle -I scripts/maid-brain-smoke.gradle -I scripts/maid-swim-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build compileMaidHomeMealRegressionJava compileMaidBrainRegressionJava compileMaidSwimRegressionJava packageMaidPeriodicMealSchedulerSmoke verifyMaidDedicatedAcceptanceJars`。
`current-validation/production-build.log` 中源码与三个旧sourceSet均编译完成，但512MiB daemon
在downgrade阶段因 `JVM garbage collector is thrashing` 被停止，完整build失败，不据此启动游戏。
保留正常configuration cache，仅本次增加 `--system-prop=org.gradle.jvmargs=-Xmx2g` 重跑到
`current-validation/production-rebuild.log`，终态 `BUILD SUCCESSFUL in 2m1s`，53任务（9执行），
configuration cache保存；正式controller64类 / addon6类隔离通过。
停止daemon后冻结 `current-validation/fixed-inputs/manifest.json`，生产为
`737A5614ADDA38235FE52999CCE090AE9B39FB64CCC96036D80AB931F84B4532`，controller仍原F128。
冻结时首次输入文件名的提交后缀写错，复制前即报不存在，未生成文件或启动游戏；核对真实文件名后
重新冻结到空目录。使用原负例controller在精简v2模板运行 `-Mode all`，
`natural-fixture/formal-shared/release-all-acceptance-20261212-073238-135/verification.json=PASS`：
三有序case、3,050检查、唯一summary、零FAIL，Java17.0.21 / runner退出0、18 retained及来源 / SHA通过。
自然观察为heal400 / work320 / cooldown160实体tick，directGoalCalls=0、manualEntityTicks=0；
all已覆盖三个子模式，没有为相同覆盖重复独立正例启动。不声称实际socket验证。

旧HOME开发回归 `home-regression.log` 首次失败，目录为
`_work/maid-home-meal-smoke/seed-0-1797032165524/`，449检查后精确断言
`death cleanup stops use without completing it`。此断言仍要求 `MaidHomeMeal.reset` 停用，
与111已对齐的上游 `MaidHomeMealTask#stop` 仅清任务引用不一致；生产死实体用物在下一tick停止。
仅把该断言移到夹具已有的 `dying.onUpdate()` 后，死亡材料守恒、无食后事件和重复死亡检查全部保留；
未修改生产死亡或用物逻辑。随后按2GiB完整构建命令重跑到 `home-death-fixture-build.log`，
成功19s、53任务（6执行）。

重跑 `home-regression-retry.log` 在2,906检查后失败于
`ordinary heal does not heal again at completion: consume`；42轮手动tick仍可能触发与AI独立的
`EntityMaid.onEntityUpdate` / 上游 `randomRestoreHealth`。仅在该夹具每轮实体tick前设seed0，
隔离被动随机回血，保留开始阶段的随机数推进、完成时点、治疗量及事件断言。
`swim-regression.log` 则失败于 `cancelled use returns its unconsumed potion and displaced hand`：
两个取消断言仍要求111前立即归还隐藏物品。现改为实际副手保留未消费药水、隐藏槽保留一份燧石、
可见库存无重复燧石及零空瓶；正常完成恢复与消费检查保持。
`brain-regression.log` 在tick40失败于 `shear selection far`。上游先选中可达目标并设寻路，
只在严格小于两格时剪毛；旧断言把选择等同实际动作。夹具先落地到真实地面，要求三组可达目标
均被选中，实际2.2 / 2.0不剪、1.9剪毛的耐久 / 掉落 / 羊状态断言保留，并清理目标路线。
这些是旧夹具迁移，不修改生产；共同完整构建记录为 `existing-fixture-migrations-build.log`，
成功17s、53任务（9执行）。`home-regression-final.log` 成功44s，
`MAID_HOME_MEAL_PASS checks=5215 eatEvents=13`、12治疗场景及2重载 / 8死亡场景通过。
`swim-regression-final.log` 的两个取消 / 保护检查已通过，但真实世界tick12因
`no completion-time healing: restart health=16.28` 失败，此时尚未到37tick消费期限。
为精确治疗量检查在夹具开始及每个END检查后给所属探针设seed0，隔离下一真实实体tick的被动回血；
仍由WorldServer实际tick驱动消费，不调用实体update或屏蔽被测呼吸入口，开始阶段RNG检查保留。
`breath-random-isolation-build.log` 完整构建成功19s、53任务（6执行）。

随后串行运行的 `brain-regression-final.log` 成功1m46s，
`MAID_BRAIN_SERIAL_PASS seed=0 coreTicks=1280 workResets=21`；同一女仆完成1320tick场景、
剪毛 / 挤奶 / 跟随边界、战斗、18任务退出、骑乘及死亡守恒。
`swim-regression-seeded.log` 成功42s，`MAID_SWIM_PASS seed=15 ticks=75 minAir=6`；
BREATH真实WorldServer42tick、消费32 / 快速16 / 重启37、开始消息和晚观察者无重放均通过。
这些是JDK25开发回归，不冒充冻结发布包或socket验收。

严格应用自然formal及backup保存隔离片：自然suite仅write stage2最先执行，read不重复；
备份轮转验证后暂缓自动capture，停止 / 失败finally恢复，避免自然suite覆盖read所需revision。
相同2GiB完整命令在 `formal-build.log` 成功20s、53任务（7执行），
正式controller64类 / addon6类Java17与隔离通过，正常configuration cache保存，正式runner解析通过。
`current-validation/formal-inputs/manifest.json` 保存本阶段输入；首次addon文件名写错而冻结中断，
核对真实文件名后逐一比较已有副本SHA并补齐清单，无游戏启动或覆盖固定输入。
本片不声明117–124或最终合并固定包完整验收已完成。

## 442. P3：默认餐分类与完成动作归属（AUD-117 / 118）

2026-12-12 113已提交 `674e919`。严格应用
`_work/meal-rule-boundaries-20261212/fixture.patch`（BE610ED1）及
`current-after113/fixture-passive-heal-isolation.patch`（F22536A9）：standalone及正式接线共用
同一物理helper，每次手动实体tick前固定seed0，仅隔离与AI独立的被动随机回血；开始RNG及动作归属断言保留。
以下验证根为 `_work/meal-rule-boundaries-20261212/`。
完整命令为
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-meal-rule-boundary-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidMealRuleBoundarySmoke verifyMaidDedicatedAcceptanceJars`。
`current-validation/fixture-build.log` 成功2m20s、47任务（27执行），正常configuration cache保存。
停止daemon且无其它Java后，冻结 `current-validation/inputs/manifest.json`：未修117/118生产
`5260E56A4833A90EC251D030207F4EBBB6785943209AB2131ACB3EF96E658130`，独立控制器
`49106D8EC30E48B5AF100A246793761E85FDCA66941DC2FFF021757998954657`。
四个独立旧包负模式已串行完成，`negative-runs.log` 及各新目录 `verification.json` 均确认：
`zero-nutrition` / `zero-duration` / `restart` / `nested` 各为指定精确 AssertionError、
completedCases=0、无 case / summary PASS、唯一 FAIL，Java及runner退出0。

应用117生产片（9704202D）及旧HOME夹具迁移片（7BBB9B41），加入
`-I scripts/maid-home-meal-smoke.gradle` 与 `compileMaidHomeMealRegressionJava` 的共同完整命令，
`after117-build.log` 成功2m34s、49任务（21执行），正式controller64类 / addon6类Java17隔离通过。
停止daemon后冻结 `after117-inputs/manifest.json`：修复后生产
`0540E6840B1EBB5FD3F22543D4B5EAE6202A50C99EA8C0E963C9D7438C1574D4`，
继续复用原49106D8E控制器。`after117-runs.log` 的两个Java17.0.21发布正例均通过：
`release-zero-nutrition-acceptance-20261212-082014-930` 为1例 / 10检查 / 4手动实体tick，
`release-zero-duration-acceptance-20261212-082152-963` 为1例 / 18检查 / 8手动实体tick。
两者18个保留输入、实际JAR来源及SHA均通过；不代表自然调度或socket验收。
旧HOME开发回归 `after117-home-regression.log` 成功2m16s、16任务（1执行），
`MAID_HOME_MEAL_PASS checks=5221 eatEvents=13`；12治疗 / 2重载 / 8死亡场景通过，
新增零时长开始反馈保留原时长0、无using / 无消耗，使用seed0场景目录
`_work/maid-home-meal-smoke/seed-0-1797035078539`。这是JDK25开发回归，不是冻结发布包。
已严格应用118生产片（E96AF411），`after118-build.log` 完整构建成功3m54s、49任务（26执行），
正式controller64类 / addon6类Java17隔离通过。停止daemon后冻结 `after118-inputs/manifest.json`：
生产 `7E2BED911DE30AE08B9BA8650052DCA5C081AE8AD3997106DB4CDD99D0C86099`，
继续复用49106D8E控制器。`after118-runs.log` 的首次all在
`release-all-acceptance-20261212-083205-461` 完成前六例后，精确失败于
`AUD118 default HOME adapter delegates actual non-food action to native potion completion`，
completedCases=6、result FAIL、Java退出0；runner正确拒绝，不记为通过。
静态核对生产 `MaidInventory.decrStackSize` 的末件分支把原对象从槽中移除并返回，
不会把已取出对象的stackSize改0；夹具错误要求该对象归零。现仅改末件对象仍1、
库存药水总数0及空瓶1的断言，原食物保留 / 零食后事件 / using结束和HOME好感检查保留，
生产未变。完整构建 `after118-container-fixture-build.log` 成功39s、49任务（7执行），
生产SHA仍7E2BED91；新控制器冻结为
`D21CE9267B11D57536D24158DD6E3116FCA923E9CCD4DB0A8CB74A23EBC17122`，
见 `after118-container-fixture-inputs/manifest.json`（release继续引用先前after118不可变副本）。
fixture增量保存为 `current-validation/potion-container-fixture.patch`，已按真实Spotless后源码反向严格check。
`after118-container-fixture-runs.log` 在
`release-all-acceptance-20261212-083611-545` 通过all7 / 50检查 / 33手动实体tick，
七个case有序且唯一、summary唯一、零FAIL，Java17.0.21及runner退出0、18保留输入 / 来源 / SHA通过。
随后严格应用117/118正式增量（F9FBC246），仍共享唯一物理helper；
完整构建 `formal-build.log` 成功52s、49任务（7执行），正式controller新增helper后70类、addon6类
Java17字节码及生产隔离通过；正常configuration cache保存。
从实际 `scripts/run-maid-dedicated-acceptance.ps1` 提取真实三函数的
`formal-shared/check-actual-contract.ps1` 36项合成检查通过，未执行游戏启动段。
最终合并固定包完整GTNH双版本验收仍待后续，不能以本专项或合成检查替代。

## 443. P3：HOME 开始阶段快照与反馈边界（AUD-119）

2026-12-12，117/118已提交 `c738065`，工作树干净后严格应用
`_work/home-meal-start-snapshot-20261212/fixture.patch`（9D493BAA）。
本节验证根为 `_work/home-meal-start-snapshot-20261212/current-validation/`。
JDK25完整命令为
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-home-meal-snapshot-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidHomeMealSnapshotSmoke verifyMaidDedicatedAcceptanceJars`。
`fixture-build.log` 成功2m8s、47任务（28执行），正式controller74类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon后冻结 `inputs/manifest.json`：
未修119生产 `73B0F7BA838DC652896E7B39F1C7A7492B3C4CDBE19580281C87A8E398D0CF72`，
唯一控制器 `67B22FCA41FAB13ED8849F5CEA865DB5D9DA5119B8FFC0ED45652EA745C9C308`。
Java17精简v2模板的五个独立旧包负模式已串行完成：`dismount`、`snapshot`、`rng`、
`capped-feedback`、`cooldown-feedback` 的各目录 `verification.json` 均为
`NEGATIVE_BASELINE_CONFIRMED`，指定精确AssertionError、completedCases=0、零case / summary PASS、
唯一FAIL，Java及runner退出0；汇总在 `negative-runs.log`。
严格应用119生产片（A4A609AD）及117/118好感迁移片（C5F76562），迁移保留药水末件对象size1、
库存药水0 / 空瓶1守恒断言。共同完整命令另加 `-I scripts/maid-meal-rule-boundary-smoke.gradle`
及 `packageMaidMealRuleBoundarySmoke`，`after119-build.log` 成功2m42s、51任务（26执行），
正式controller74类 / addon6类Java17隔离通过，正常configuration cache保存。
停止daemon且无其它Java后冻结 `after119-inputs/manifest.json`：新生产
`F89D5057B10031F388D8E225C547DAA1903B648B3C51E89ABFB293663C974FAC`，
119控制器仍67B22FCA，迁移后的117/118控制器
`715E403D0EF97314EF9AD3ED071286455434D7C54911C0CBADA7A4004D7E1F3F`。
`after119-runs.log` 的同冻结包Java17.0.21两轮串行运行均正常退出：
119 `release-all-acceptance-20261212-090149-095` 通过all5 / 51检查 / 8手动实体tick，
117/118 `release-all-acceptance-20261212-090255-954` 通过all7 / 50检查 / 33手动实体tick。
各自18个保留输入、实际生产 / 控制器 / helper来源及SHA均通过，case有序唯一、summary唯一、零FAIL。
119原生爱心粒子包经真实NetHandlerPlayServer和内存channel捕获，不代表实际socket或客户端显示。
随后严格应用正式接线（672E3A89）及read防重片（C477740C），write共用唯一物理helper，read只注册
和验证来源。相同共同完整命令 `formal-build.log` 成功1m21s、51任务（7执行），
正式controller74类 / addon6类Java17字节码与隔离通过，正常configuration cache保存。
`check-actual-formal.ps1` 抽取实际正式runner唯一HOME snapshot验证块，32项合成检查及AST解析通过，
包括缺失 / 重复 / 乱序case、错误summary及read重跑拒绝；证据 `actual-formal-contract.json`。
本专项与合成契约不替代最终同SHA完整GTNH双版本write/read和客户端视觉验收。

## 444. P3：同引用用物完成的装备事件（AUD-120）

2026-12-12，119已提交 `a5bd8f5`，工作树干净后严格应用唯一fixture（8AA68FC5）。
本节验证根为 `_work/meal-event-remainder-20261212/review-current/aud120/current-validation/`。
完整JDK25命令为
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-meal-equip-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidMealEquipSmoke verifyMaidDedicatedAcceptanceJars`。
`fixture-build.log` 成功2m7s、47任务（28执行），正式controller76类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon且无其它Java后冻结 `inputs/manifest.json`：
未修120生产 `6FE997FF707642C0BF2F31293052C5578BB97DAA4FDCFA3F5CE2E8416BD899B6`，
唯一controller `B814AEA20AA98F8B493A53A82A625DD50B78CD33AF2AC48E5958738344D3FDBB`。
精简v2模板Java17独立 `food-negative` 在
`adapter/release-food-negative-20261212-091144-004` 精确复现指定AssertionError：
`same-result/WORK_MEAL/main/3: native food completion emits no main-hand equip event`。
`negative-run.log` 和 `verification.json` 确认Java / runner退出0、completedCases=0、零case / summary、
唯一FAIL、18保留输入及来源 / SHA通过。随后严格应用生产片（9FA2604A），修后构建与动态回归待终态核对。
`after120-build.log` 完整构建成功2m21s、47任务（22执行），正式controller76类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon后冻结 `after120-inputs/manifest.json`：修后生产
`7664233476450F31EB41493675595BA108945306FFF42F50C9600F1BD73519AB`，保持原B814AEA2控制器；
111回归控制器187A3937、109/110迁移后控制器58FFA489均从旧不可变副本逐一核SHA后另存。
首次修后all在 `adapter/release-all-20261212-091655-308` 完成前22例，精确失败于第23例
`potion/off/3: existing potion completion consumes exactly one`，Java退出0，runner正确拒绝。
检查原生 `ItemPotion` 最大堆叠1，`MaidHandItemMemory.finishUsingItem` 把副手余栈复制插入，
`MaidInventory.addItemStackToInventory` 按原生上限把余下两瓶分为两个单瓶槽；夹具错误只要求首槽数量2。
现仅把副手药水改为储物区总数守恒，另逐槽检查size1及原NBT；主手引用、全部装备事件、药效、
空瓶及副手恢复断言保留，生产未变。111和109/110回归未在该失败后启动；待夹具完整构建后续跑。
夹具修正后的完整构建 `after120-potion-fixture-build.log` 成功1m19s、47任务（13执行），
Java17隔离通过，生产SHA仍76642334。新控制器
`C237313C4A538A5C84A0DD28CC4A97DC7792B7CC1FD4FFC01834B16A0EF9B6FE` 冻结在
`after120-potion-fixture-inputs/manifest.json`，保留原输入和失败目录。
最小夹具增量 `potion-split-fixture.patch`（238C8281）按实际格式化源码反向严格check通过，
只改药水方法，旧包负例首个普通食物场景正文未改。
`after120-potion-fixture-runs.log` 中
`adapter/release-all-20261212-092136-657` 通过24例 / 2,047检查 / 768手动实体tick，
实际来源 / SHA、18保留输入、24连续case / 唯一summary / 零FAIL及Java17.0.21正常退出通过。
随后111 all58首次在 `release-all-20261212-092239-429` 完成33例后，精确失败于旧
`cancel/NoAI-policy: documented current NoAI transition clears proactive use`，Java正常退出、runner拒绝。
原因是本次误选115修复前的187A3937控制器；当前源码和已通过115全回归的不可变
`meal-hand-lifecycle-20261212/current-validation/aud115-inputs/tlm-hand-lifecycle-smoke.jar`
均已采用“NoAI保留已开始计时”的新断言，SHA为
`A45234FCCDAD3DAEC25E3D810663FC1951E809B70942DAAA16724A28FD33F0D7`。
保留本次错误选择及失败证据；`after120-correct-controls-inputs/manifest.json` 固定该控制器与同76642334生产，
只续跑111 all58、109/110 all80，不重复已通过24场景，不修改生产或当前夹具。
`after120-correct-controls-runs.log` 两轮均正常退出并通过：
111 `meal-hand-lifecycle-20261212/formal-shared/release-all-20261212-092455-695`
为58例 / 3,815检查 / 2,637手动实体tick；109/110
`meal-event-remainder-20261212/formal-shared/release-all-20261212-092605-025`
为80例 / 3,342检查 / 2,560手动实体tick。
两者实际Java17.0.21、同76642334生产SHA、各冻结controller来源 / SHA、18保留输入、
完整有序case / 唯一summary / 零FAIL均通过，不等同自然Brain或实际socket验收。
严格应用刷新正式片（D2138EAA）与read防重（0E174DDA），write复用同一共享helper，read拒绝重跑。
相同完整命令 `formal-build.log` 成功49s、47任务（7执行），正式controller76类 / addon6类
Java17字节码及隔离通过，正常configuration cache保存。`check-actual-formal.ps1`
提取实际runner唯一证据函数与phase guard，33项合成检查 / 函数逐字契约 / AST解析通过，
见 `actual-formal-contract.json`。最终合并同SHA的完整GTNH双版本及客户端验收仍待后续。

## 445. P3：呼吸食物分类及家园餐候选权重（AUD-121 / 122）

2026-12-12，120已提交 `17ae0a2`，严格应用唯一共享fixture（5B5432B6），未先应用生产。
验证根为 `_work/meal-followup-audit-20261212/current-validation/`。
完整JDK25命令为
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-meal-followup-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidMealFollowupSmoke verifyMaidDedicatedAcceptanceJars`。
`fixture-build.log` 成功1m59s、47任务（28执行），正式controller79类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon且无其它Java后冻结 `inputs/manifest.json`：
未修121/122生产 `805B6F068FF01E6EB03BA12D1540898202CC3770A2102581F1A5FE3F9AA074C8`，
唯一控制器 `BF05B7E5B68D402F61A5159CF6518A86C3CA86C35DA8F77226D47CAFED60156C`。
Java17精简v2模板两个独立旧包负例均精确复现且 `NEGATIVE_BASELINE_CONFIRMED`：
`release-breath-negative-negative-20261212-093340-549` 与
`release-home-negative-negative-20261212-093446-672`。
两者Java / runner退出0、completedCases=0、唯一指定FAIL、零case / summary、18保留输入及实际来源 / SHA通过。
严格应用121生产片（6B78320F）；`after121-build.log` 完整构建成功2m15s、47任务（20执行），
正式controller79类 / addon6类Java17隔离通过，正常configuration cache保存。
停止daemon且无其它Java后冻结 `after121-inputs/manifest.json`：生产
`958D3B4E13730136DEA0CC2A1D15E3199E111F0354939D11D13547F34C6712BC`，原BF05B7E5控制器不变。
`release-breath-acceptance-20261212-094709-409` 通过3例 / 33检查 / 8手动实体tick，
覆盖零概率选择及完成不施效、概率1正常施效、非水肺拒绝，实际Java17.0.21正常退出。
随后严格应用122生产片（90519E1F）；`after122-build.log` 完整构建成功2m23s、47任务（20执行），
相同Java17隔离及正常configuration cache通过；冻结 `after122-inputs/manifest.json`：生产
`1771E6DFE2B4ABC4289AD88CF755D8201A7D7F3836486AA1DC1379FACDB03E9E`，原控制器不变。
`release-all-acceptance-20261212-095643-375` 通过5例 / 67检查 / 16手动实体tick，
包含前述breath3及重叠规则固定RNG选择 / 无重叠槽位均匀对照；来源 / SHA、18保留输入、
完整有序case、唯一summary、零FAIL及Java17.0.21正常退出通过。
随后严格应用刷新正式片（A3AB1A06），write复用唯一共享helper，read核来源且拒绝整个
`MAID_MEAL_FOLLOWUP_` 前缀；正式构建和实际AST契约待终态核对。
`formal-build.log` 成功49s、47任务（7执行），正式controller79类 / addon6类Java17隔离通过，
正常configuration cache保存。原实际检查器44E2E81D在Spotless换行后的
`" helperSha256=" + mealDispatchSha256(controller)` 文本匹配上误拒；已核实际调用未缺失，
保留原检查器，另以仅容忍该表达式词间空白的 `check-actual-formal-formatted.ps1`（013F0E7B）复核。
`actual-formal-contract.json` 记录真实runner C4B64E95、27项来源 / SHA / write完整 / read防重合成契约全过，
并不执行主runner或游戏。最终同冻结完整GTNH双版本及客户端验收仍待后续。

## 446. P3：拾取候选事件及经验球本次存活时钟（AUD-123 / 124）

2026-12-12，121/122已提交 `c891588`，严格应用v2共享fixture（ED826D31），保持123/124生产未修。
证据根为 `_work/next-slices-execution-20261212/aud123124-v2/`。
完整JDK25命令为
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-pickup-parity-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidPickupParitySmoke verifyMaidDedicatedAcceptanceJars`。
`fixture-build.log` 成功2m21s、47任务（28执行），正式controller80类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon且无其它Java后冻结 `inputs-before123/manifest.json`：
生产 `ED9A3C16406D301B3DAC7721E8BA825FFB283BA27014298B862419FB9251A4C7`，
唯一控制器 `EFC5AF1E6BA704CEB8E902D539539D6235AD5A612F63D3B17C7E04FCE1460D47`。
原v2 runner 9B09970E顶层负例守卫遗漏三个新增XP模式，函数合成未覆盖此入口；保留原冻结bundle，
实际统一使用最小守卫修正版 `run-release.ps1`（23EC809C），31项真实入口及原100项合成通过。
显式源模板为精简v2，冻结脚本记录其mods清单 / SHA，实际runner核真实保留输入 / 加载来源。
`before123-runs.log` 四独立旧包负例全部 `NEGATIVE_BASELINE_CONFIRMED`：
`release-item-negative-negative-20261212-101630-727`、
`release-arrow-negative-negative-20261212-101733-201`、
`release-capacity-negative-negative-20261212-101836-484`、
`release-nearby-negative-negative-20261212-101942-317`。
四轮Java / runner退出0、唯一精确目标FAIL、completedCases=0、零case / summary及18保留输入来源 / SHA通过。
随后严格应用123生产片（7851E67F），单独完整构建和原控制器pickup10专项通过；124生产仍未改。
`after123-build.log` 成功2m22s、47任务（19执行），正式controller80类 / addon6类Java17隔离通过，
正常configuration cache保存。停止daemon后冻结 `inputs-after123/manifest.json`：生产
`C4892B8D2918B2980DCF81B182D01652CF365A458E02D6A5FBF00639CAF996A7`，原EFC5AF1E控制器不变。
`release-pickup-acceptance-20261212-103246-837` 通过10例 / 71检查 / 0世界更新，
覆盖物品 / 箭模拟拒绝、满包扩展、普通 / 部分拾取、近身collector；18保留输入、实际来源 / SHA、
10连续case / 唯一summary / 零FAIL与Java17.0.21正常退出通过。
同一已修123 / 未修124冻结包正串行运行4个独立XP负例，待实际终态核对。
`after123-runs.log` 的4个XP负例均 `NEGATIVE_BASELINE_CONFIRMED`：
`release-xp-candidate-negative-negative-20261212-103357-460`、
`release-xp-event-negative-negative-20261212-103500-702`、
`release-xp-zero-negative-negative-20261212-103603-114`、
`release-xp-negative-negative-20261212-103712-817`。
候选、低龄事件、零值候选和真实NBT重载首tick四个指定断言均精确失败，零case / summary、唯一FAIL、
Java / runner退出0及实际来源 / SHA通过，未用仅替换字段的合成场景代替重载证明。
随后严格应用124生产片（608F93DC）及旧Mending时钟迁移（2C86FF14）。完整命令在前述123命令上
另加 `-I scripts/maid-mending-smoke.gradle` 与 `compileMaidMendingRegressionJava`。
首次 `after124-build.log` 在旧Mending夹具的Java8编译发现原有 `Set.of`（第216行）不可用，
1m56s后失败；未进入任何修后动态运行，保留失败日志。仅改该单元素集合为Java8等价的
`Collections.singleton`，不改生产或断言，重新完整构建成功。
`after124-mending-java8-build.log` 完整构建成功1m13s、49任务（15执行），旧Mending源码Java8编译、
正式controller80类 / addon6类Java17隔离及正常configuration cache通过。
停止daemon后冻结 `inputs-after124/manifest.json`：生产
`EE671F553D566E9F133311D8268BD2E3CDB8522DC17A4D1EAA911077EEDB0C08`，原EFC5AF1E控制器不变。
`release-all-acceptance-20261212-105043-498` 通过17例 / 139检查 / 9真实 `World.updateEntity`，
完整pickup10与XP7均通过，包含NBT重载、存活第2 / 第3tick边界、事件内杀球、零值球及P点对照。
18保留输入、实际来源 / SHA、17连续case / 唯一summary / 零FAIL及Java17.0.21正常退出通过。
随后将共享拾取helper、preInit来源核验与read防重接入正式专服controller及实际runner。
`formal-build.log` 再次完整构建成功（47任务、7执行）；Java17 controller80类 / addon6类隔离通过；
真实根runner的27项synthetic formal contract通过，核对唯一来源SHA、写阶段完整17例标记、
read仅核来源、缺失 / 重复 / 漂移拒绝。正式共享helper沿用既有 `DedicatedAcceptanceSmoke` sourceSet，
不把 standalone @Mod 测试包装器打入controller。
Et Futurum与无兼容模组的Mending JDK25开发回归分别通过：
`mending-etf-verification.json` / `mending-noetf-verification.json` 核对唯一精确摘要、独立新世界 `result.txt`
及成功构建日志；它们仅为开发回归，不代表完整发布包验收。
第446节所述负例、正例、冻结包、控制器与工具SHA均保存在该节所列证据根。
AUD-123/124已完成；最终合并包仍需同冻结的Java17 / Java25完整GTNH及客户端视觉验收。

## 447. P3：主人投喂附魔金苹果优先级（AUD-125）

2026-12-12，证据位于 `_work/audit-after124-resume-20261212/`。AUD-125独立夹具构建命令：
`.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-owner-feed-priority-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidOwnerFeedPrioritySmoke verifyMaidDedicatedAcceptanceJars`。
修复前完整构建47任务（19执行）成功；冻结 `inputs-before125/manifest.json` 的生产 / 控制器SHA为
`EE671F553D566D9F133311D8268BD2E3CDB8522DC17A4D1EAA911077EEDB0C08` /
`BE5E60F8A6C29CA79F47424C9E687D0DDA401680D22B9746CFF64DBDCFEE5763`。
Java17.0.21旧包运行 `release-enchanted-priority-negative-negative-20261212-112957-796` 精确复现
`AUD125 enchanted golden apple uses food priority for a hungry healthy owner`，completedCases=0、
零PASS case / summary、唯一目标FAIL、运行器退出0，18保留输入来源 / SHA核验通过。

应用production patch `2FC9397D` 后重新完整构建47任务（20执行）成功。冻结源错误最初选到旧commit文件名，
未将该包用于修复后测试；保留在 `inputs-after125-stale-source-path/` 并记录
`after125-stale-freeze-audit.json`。纠正后的实际发布JAR来自当前构建的
`touhou_little_maid-beead9b-master+beead9bb17-dirty.jar`，SHA
`3CB48669BE3236FF8D073BE9AB039C664ECA20BBEFCA4F270E046841BE98FB18`；其
`TaskFeedOwner.class` SHA从旧包 `825A245A...` 变为 `D85AFAEF...`。原控制器SHA仍为BE5E60F8。
同一纠正冻结包在 `release-all-acceptance-20261212-113722-142` 实际通过all14 / 175检查：
8公开priority、6次实际AI goal、4次真实原生食用完成、0手动World.update；Java17.0.21、
生产与controller分离及逐类来源 / SHA均通过。

随后严格应用正式接线片 `8E6B623D`，write复用唯一helper并核对真实生产 / controller来源，read只核来源且
拒绝整个 `MAID_OWNER_FEED_PRIORITY_` 前缀。包含两个required init script的最终JDK25完整构建成功
47任务（7执行），正式controller 82类、addon 6类的Java17隔离通过。实际根runner AST / synthetic
checker报告 `owningChecks=24 syntheticChecks=29`；该检查器不启动JVM。最终合并发布包仍需完整GTNH
Java17 / Java25及客户端visual验收。
复跑结果保存在 `formal-build-final.log`（SHA-256 `606C14257163711C1D9773AAC96F8F86F70CC14CEA9E118811E09E67BCE3C04E`）。

## 448. P3：替身地藏留待原生玩家交互完成末件（AUD-126）

2026-12-12，修复 `UseSubstituteJizoEvent` 不再于 `InteractMaidEvent` 总线返回前调用
`destroyCurrentEquippedItem`；成功时仅缩减玩家原栈，由真实 `EntityPlayer#interactWith`
在实体交互后完成生存末件清槽及 `PlayerDestroyItemEvent`。这样 LOWEST / `receiveCanceled`
监听器仍可观察原手持引用与事件栈，并有机会恢复原栈。

冻结的未修生产包 `088D28640D4468050EB467010AA59B7740D06DADED3875EDEB295C5DF8CC70EB`
来自当前前置提交 dafab07 的 AUD-126 fixture build；Java17.0.21 原生负例
`release-depletion-negative-negative-20261212-115532-460/verification.json`
精确复现断言 `AUD126 Jizo depletion remains in the native interaction completion phase`，
`NEGATIVE_BASELINE_CONFIRMED`、零通过case / summary、唯一FAIL、runner退出0。

JDK25完整命令：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-jizo-native-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidJizoNativeSmoke verifyMaidDedicatedAcceptanceJars
```

构建成功（47任务，7执行）；发布包SHA为
`935C13437F916DC44DC0AE424A68DD5E6A989CBFB514AF4D0E910AA8F1381E5A`，正式专服controller
SHA `7CE27A82E2952A548965BE9936B95089C04F529886408D0FF07C55C57606274A`、addon SHA
`2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9`；85个controller类与6个addon类
均通过Java17 class-file隔离检查。`scripts/run-maid-dedicated-acceptance.ps1` 已增加写阶段六例顺序、
唯一summary / 来源、read防重检查，Java17编译和PowerShell语法解析均通过。

相同修后发布包及独立controller `A88A1B5B01C9753CF7DDF72BC68FB2C9F6C5DEB664866FC0F817D9A046A34DE1`
运行Java17.0.21原生专项 `release-all-acceptance-20261212-121531-821`，通过6例 / 57检查、
0手动World更新；使用真实 `EntityPlayerMP#interactWith`，检查取消事件后的晚监听器快照、
生存末件 / 余栈 / 创造 / 已保护女仆 / 非主人控制，并仅在生存末件产生一次原生销毁事件。
专项结果 `verification.json` 的生产SHA与本节修后SHA一致，`actualSocket=false`。

以上是AUD-126独立专项和正式controller构建；当前尚未以最终合并输入执行正式专服runner双阶段，
也未执行同一最终SHA的Java17 / Java25完整GTNH专服及242模组客户端视觉验收。性能优化仍按用户要求暂停。

## 449. P3：拾取事件后目标状态与P点严格零值冷却（AUD-128）

2026-12-12，恢复后确认共享HEAD为 `5e12bb3`、工作树干净，原Java进程只是Gradle daemon。
候选导出漏掉玩家碰撞门槛，且夹具引用不存在的 `TrackingPlayer`；修正交付保存在
`_work/aud128-player-gate-review-20261212/`。生产实际事件先发布，再重查目标存活；P点新增公开
临时 `throwTime`，仅正值逐tick递减，女仆与玩家收集均要求零值，玩家 `xpCooldown` 也要求严格零值。

在JDK25.0.5.1+2执行：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-pickup-parity-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidPickupParitySmoke verifyMaidDedicatedAcceptanceJars
```

仅应用扩展夹具的 `fixture-build.log` 成功3m9s、47任务（28执行）；未修生产包冻结在
`inputs-before128/manifest.json`，SHA `9C34F4FDBDB765B452BFEDF44F3760FE4A20640EC62CD09774A6F5EC4D146D15`。
独立controller SHA `2AA7609A9402B5FA15AAD0965AC4D193644A4042C1589CAB0230E9EC6847F84B`。
使用本地 `run-release.ps1`、Java17.0.21和 `_work/trimmed-release-template-20261212/v2/server`，
四个独立旧包负例均为 `NEGATIVE_BASELINE_CONFIRMED`，分别为
`release-item-listener-negative-negative-20261212-132540-054`、
`release-arrow-listener-negative-negative-20261212-132651-804`、
`release-power-listener-negative-negative-20261212-132752-609`、
`release-power-throwtime-negative-negative-20261212-133351-139`。
前三项精确失败于事件内销毁后的指定默认动作断言，第四项失败于旧包缺公开计时器；均零case / summary、
唯一目标FAIL、Java与runner正常退出，并核对18个保留输入和实际来源/SHA。第四项不作为玩家冷却门的独立负例。
首次连续负例脚本在三项完成后，因根并行启动构建而被runner的Java进程互斥检查拒绝第四项；
该次没有启动第四个JVM，待构建结束、停止daemon后只补跑缺项，没有重跑前三项。

应用生产与正式runner合同后，同命令 `after128-build.log` 成功4m15s、47任务（23执行）；
正常保存configuration cache，正式controller86类 / addon6类通过Java17字节码隔离。
修复生产包冻结在 `inputs-after128/manifest.json`，SHA
`8E2C8B856A05E6E51F34A47095A2F03338E8817BA3E22FC91C9A2E93B2813E89`；同一原controller运行
`release-all-acceptance-20261212-133458-479`，实际通过21例 / 158检查 / 10次 `World.updateEntity`。
包含Item / Arrow / P点事件内销毁、P点倒计时、真实EntityPlayerMP的正负冷却与零值成功、
原AUD-123模拟查询及AUD-124经验球真实保存重载回归。唯一summary、21有序case、零FAIL、实际生产/控制器
来源与SHA、18保留输入、Java17正常退出通过；`actualSocket=false`。

独立runner的181项AST/合成检查保存在 `runner-validation.json`，正式Get/Assert合同与其一致；
正式controller SHA为 `D7745ECE8FB38A73BA1BACC0853EDE86E4DA45BC8D0300D82D47592A74953C75`。
以上为独立专项及正式接线构建，尚未执行最终合并同冻结包的完整GTNH Java17 / Java25 write/read或
242模组客户端visual。实际拾取入口重复女仆策略门的后继AUD-130另行处理；性能优化继续暂停。

## 450. P3：主人喂药容器合并与原生交互完成（AUD-127）

2026-12-12，恢复时HEAD为 `0250e0e`。上次仅夹具已应用的构建仍在运行；核对终态后发现
`EmbeddedChannel.finishAndReleaseAll()` 不存在于目标Netty4.0.10。以实际jar的javap验证
`finish`、`readInbound`、`readOutbound` 和 `ReferenceCountUtil.release` 后修正清理，
`fixture-build-fixed.log` 完整构建通过51s。初次fixture控制器的两个旧包负例已复现，但随后扩展了
切手 / 晚耗尽范围，因此以下以最终同一控制器重新运行的结果为正式证据。

修复保留原药物引用，容器按原生库存合并优先顺序返还；入包时仅将耗尽源槽适配为null空槽。
`MaidPotionContainerMixin` 在实际 `EntityPlayer#interactWith` 的成功实体分支比较 / 销毁位置完成原栈。
目标源码的getter ordinal1和destroy ordinal1均已核对；满包时容器占据原手槽仍保留容器。
复核还修正两个候选遗漏：晚监听器切手不能阻止原药物销毁，返还容器时尚有余栈而监听器随后耗尽并
切手也应完成。异常不进入完成队列；嵌套交互分别弹出自己的作用域后再发事件。

原生API边界：现代Forge在该事件传交互前的 `itemstack1` 副本，目标1.7.10 Forge清槽后传
已耗尽原引用。本端保留目标事件payload，未宣称两平台payload值 / 引用等价；容器占手或监听器切手时
同样传目标耗尽引用，并保留替换手物。上游Forge补丁证据在
`_work/audit-after125-resume-20261212/player-forge-patch.txt`。

在JDK25.0.5.1+2执行（配置缓存保持默认）：

```powershell
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-potion-container-smoke.gradle -I scripts/maid-dedicated-acceptance.gradle spotlessApply build packageMaidPotionContainerSmoke verifyMaidDedicatedAcceptanceJars
```

最终实现构建 `after127-late-exhaust-build.log` 成功1m34s、47任务（24执行），正式controller90类 /
addon6类通过Java17 class-file隔离。冻结输入在 `_work/aud127-final-candidate-20261212/`：

- 未修生产 `inputs-before127/production.jar` SHA-256 `A1A3AC1D036E3A91C1FC289A8B0F364153B59704830AE261CF64BA0AC12E4F77`。
- 修后生产 `inputs-after127/production.jar` SHA-256 `CC18080B26AC6B48CE910090C84CD9D84444D5B6C3389B4B8FB1C6E7D0263F8B`。
- 独立控制器 `inputs-after127/controller.jar` SHA-256 `8C8B436DC1DDDDE60530259002D251BCEC4258E33651D31C1AB5BA47B01B9279`。
- 正式控制器 `A65D69D17258E7CF70EE76A1CDFAF54B1175BA36EB467E3831C9CB7C58742505`；addon保持 `2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9`。

使用 `scripts/run-maid-potion-container-smoke.ps1`、Java17.0.21及
`_work/trimmed-release-template-20261212/v2/server`，同一最终独立控制器先后运行旧包
`container-merge` / `native-destroy` 的 `-ExpectNegativeBaseline`。
`_work/maid-potion-container-smoke/release-container-merge-negative-20261212-135845-656` 与
`release-native-destroy-negative-20261212-135952-558` 均为 `NEGATIVE_BASELINE_CONFIRMED`：
精确目标断言、零case / summary通过、唯一FAIL、Java与runner退出0；旧包三项新增桥接类明确为ABSENT，
原有owner、来源/SHA与18个保留输入仍强制核对。

随后相同控制器运行修后包 `release-all-acceptance-20261212-140056-016`，`verification.json=PASS`，
39个有序场景 / 399检查 / 43次真实非Fake `EntityPlayerMP#interactWith` / 16次销毁事件通过。
覆盖药水 / 牛奶、末件 / 多件、生存 / 创造、合并 / 空槽 / 满包、切手、晚耗尽切手、恢复数量、
异常后的下一次交互、同玩家嵌套、取消溢出掉落、药效 / 不可治愈效果 / NBT及三类拒绝控制。
实际生产 / 交互 / handler / bridge / scope / mixin资源及controller来源、固定SHA、唯一summary、
39case、零FAIL、18保留输入与正常退出均通过；0手动World更新，`actualSocket=false`。

正式write在原生完成夹具关闭后以独立标志运行同一helper，read仅核来源并拒绝整段行为前缀。
保留AUD-126来源加固与AUD-128合同；实际正式owner36项 / 合成29项、独立runner来源7项静态检查通过，
新证据 `actual39-contract-validation.json` 明确替代旧37例合同。静态检查不能替代正式双阶段运行。
本节是精简发布模板独立专项与正式接线构建，最终合并同冻结包的完整GTNH Java17 / Java25 write/read及
242模组客户端visual仍待其它切片完成后执行。性能优化继续暂停。

## 451. P3：妖精注视女仆目标与上游获取过滤（AUD-129，待动态验收）

上游 `EntityFairy` 同时注册玩家注视、女仆注视和随机张望，目标优先级为4 / 5 / 6，两个注视范围均为8格。
当前实现补齐女仆目标及随机张望顺序，并在目标获取时对普通可视实体实施与上游一致的距离、存活、视线、隐身可见率、
潜行缩距，并按双方脚底距离过滤后按观察者眼位选最近；玩家候选还排除骑在妖精上的乘客链。1.7.10 的 `EntityAIWatchClosest` 会在
`continueExecuting` 才限制距离，因此实现另在获取阶段拒绝边界外目标，避免首个执行 tick 的短暂错误注视。

正式专服夹具由实际 server END tick 推进，要求 `WorldServer` 时间与妖精 `ticksExisted` 都增长，不手动推进实体或世界。
十二个有序场景覆盖8格内 / 外边界、玩家优先级、遮挡 / 死亡 / 隐身近目标竞争、观察者眼位排序、隐身护甲覆盖率、
潜行缩距和玩家乘客排除。write 要求唯一来源 marker、全部场景及唯一 summary；read 只核生产 / 控制器来源并拒绝重跑行为。

当前共享工作树基线为 `218f9c3`，AUD-129实现与正式控制器接线已应用。JDK 25完整build通过；正式专服十二例尚未运行，
本节不记录动态通过。上游1.20.1距离语义及目标平台映射证据见 `_work/fairy-maid-look-20261212/upstream-look-targeting-javap.txt`、
`upstream-living-javap.txt` 与 `upstream-selector-javap.txt`。完整候选的来源合同须另经静态变异检查、JDK25 构建、
Java17 / 25 同冻结发布包 write/read 验收后才能关闭 AUD-129。性能优化继续暂停。

## 452. P3：AUD-130–134 拾取、御币、仆人铃与 Trumpet（已接线，最终整包待运行）

共享工作树已加入 AUD-130 拾取 API / 模拟事件、AUD-131 拾取候选批次、AUD-132 Backhand 御币主手，
AUD-133 仆人铃旧定位保留，以及 AUD-134 Trumpet 聊天和跨维已加载统计修复。JDK 25 `build` 已通过；
这只证明当前源码可构建；AUD-130 后续独立发布包专项证据见本节追加记录，其余最终整包证据仍待完成。

实际 `scripts/run-maid-dedicated-acceptance.ps1` 已接入这些 suite 的真实生产 / controller class 来源唯一性、
注入 JAR SHA、write 场景顺序 / 唯一 summary / FAIL 拒绝及 read 防重合同。AUD-130 有52例，AUD-131有45例，
AUD-132有2例 / 20检查，AUD-133有2例，AUD-134有4例。AUD-129十二例亦已接入，定义和覆盖范围见第451节。
正式 runner token 清单位于 `_work/final-merged-verification-20261212/required-runner-tokens.json`。

AUD-129–134 正式 write/read 仍待按同一冻结输入完成 Java 17 和 Java 25 全量专服运行。
勿将 runner 文本合同、独立 helper 编译、build 成功或下面的独立专项描述为最终合并包动态验收通过。

2026-12-13 补核此前已完成的 AUD-130 动态证据：`_work/aud130-pickup-direct-api-candidate-20261212/` 下
`release-item-negative-negative-20261212-141108-394/`、`release-arrow-negative-negative-20261212-141220-522/`、
`release-xp-negative-negative-20261212-141343-708/`、`release-power-negative-negative-20261212-141456-800/`
四个 `verification.json` 均为 `NEGATIVE_BASELINE_CONFIRMED`、Java 17.0.21、packaged=true、退出码0；
每次准确捕获对应物品 / 箭 / 经验球 / P点实际拾取不应重复调用方策略门的断言。旧生产 SHA 为
`3F17C8585EEB5665756B3397D5A738A9D05984A49C6D26A5870B47447CA0EFC1`，旧控制器 SHA 为
`FE8276FB39B3B764755822E0EAC8282704DF997264292916C6C19D865A76CA62`。

修复包运行 `release-all-acceptance-20261212-152015-732/verification.json` 为 PASS，实际 Java 17.0.21、
52个有序case / 231项检查、221个保留文件、唯一summary、零FAIL、退出码0；生产 SHA 为
`1C6CB5D3AA96B01F3D9FB877477536BB5CE7998510E8982698D08859AFE812F1`，控制器 SHA 为
`2DC040C676D3ED35B0BCC82AF796892EA829E38392F503383B01D81EEB71FF46`。`stdout.log` 实际输出：

```text
MAID_PICKUP_API_PASS mode=all cases=52 checks=231 actualEntry=true callbackPolicy=true nativeNearby=true schedulerDriven=false manualWorldUpdates=0 directGoalCalls=0
```

这些证据关闭“旧包负例 / 修复专项尚未执行”的过时状态，不替代后续新冻结生产包的完整双版本 write/read 验收。

## 453. P3：Joy 方块重载后立即拆除座椅（AUD-135，待验收）

本端 `TileEntityJoy` 不持久化运行期座椅实体 ID。重载后到 `EntitySit` 首次 tick 回写该 ID 前若拆除 Joy 方块，
上游通过 TileEntity 保存的持久 UUID 清理座椅；本端此前按失效 ID 查询会漏掉仍载有乘客的座椅。
`BlockJoy#breakBlock` 现先按运行期 ID 查询，失效时改用 `EntitySit.findSeat(world,x,y,z,type)` 回退。

正式 `DedicatedBehaviorChecks#joySeatLifecycle` 新增 WorldServer 场景：建立真实键盘方块、座椅和女仆乘客，
对 TileEntity 执行 NBT write/read 令运行时 ID 回到 -1，然后立即调用真实 `BlockJoy#breakBlock`，要求座椅死亡且
乘客脱离。当前工作树已经接入该检查；JDK 25 构建、针对性专项和最终冻结发布包验收尚待记录。

## 454. P5：祭坛占位物的配方名称和动态图标（AUD-136）

`ItemEntityPlaceholder` 现按 NBT `RecipeId` 生成 `jei.<namespace>.altar_craft.<basename>.result` 名称键，
Forge 物品 renderer 将上游生成式模型的 `layer0` 映射到 1.7.10 物品 atlas，并在模型缺失、配方贴图缺失或
ID 非法时依序回退。三类内置结果图标及 `spawn_box` / `reborn_maid` 两帧动画元数据已从上游复制，
保留 CC BY-NC-SA 4.0 许可、帧布局与两 tick 帧时长；客户端专属图标方法标记为 `SideOnly`。

首轮默认 Mesa 24.1.0 客户端在 Angelica 的 Forge SplashProgress FFP shader 链接阶段退出，未执行检查；
采用既有 Mesa 26.2.6 / llvmpipe 预加载环境后进入正常客户端。第一次专项暴露了夹具对嵌套生成模型纹理
期望值的错误（将 `addon:item/nested/output` 错当成 `addon:output`）；修正为保留 `nested/output` 后复跑通过。
执行命令为：

```powershell
.\gradlew.bat --offline -I scripts/maid-client-smoke.gradle -I _work/garage-kit-creative-inventory-smoke/mesa26.gradle -PclientMode=entity-placeholder runClient --no-problems-report
```

最终本地专项运行目录 `_work/maid-client-smoke/entity-placeholder-1797094502973/`，日志产生唯一
`MAID_ENTITY_PLACEHOLDER_PASS recipes=3 names=true atlas=true model-precedence=true fallback=true animated=2 render=true reload=true`，
Gradle `BUILD SUCCESSFUL`。实际 GPU framebuffer 绘制在资源重载前后均有可见像素；另外检查三个配方的本地化名、
atlas 资源、生成模型优先级、未知 / 格式错误 ID、嵌套 addon 纹理路径及动画图像尺寸 / 元数据。
这证明精简开发客户端专项通过；AUD-136 及 AUD-129–135 的最终同冻结发布包完整验收状态另见本节后续记录，
不得以此专项替代 242 模组 visual/1 或专服 write/read。

## 455. P3：灭火剂加入世界取消时的耐久处理（AUD-137）

2026-12-13 对照上游发现，旧第256节的专项将 Forge 取消灭火剂加入视为免费的重试：本端 `launchAt` 和近战附加攻击
在 `spawnEntityInWorld` 返回 false 时提前退出；上游则在尝试加入后照常扣耐久。独立灭火分支还会照常挥动实际工具手，
近战附加攻击没有额外挥手。本节记录的是修复后的边界，第256节和旧运行日志仍保留当时验证的历史结果。

`MaidExtinguishLocalSmoke` 现在覆盖 13 组情景：取消的主人 / 自身 / 附近三次投放各消耗一格并挥动；11 次中间 goal update
不重试，下一动作周期再尝试三次；取消的烈焰人近战附加攻击仍返回成功并消耗副手耐久，但不生成灭火剂，也不额外挥手。
旧版零耐久、无挥动断言已替换为上游行为断言。

在 Temurin JDK `25.0.5.1+2` 下执行：

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-extinguish-local-smoke.gradle -PextinguishLocalSmokeNativeJdk=true -PextinguishLocalCase=fixed runServer --offline --no-problems-report
```

运行目录 `_work/maid-extinguish-local-smoke/fixed-seed-0-1797101252305/` 的 `result.txt=PASS`，
`observations.txt` 输出 `SUMMARY cases=13 failures=0 nativeWorldEntityUpdates=50` 和唯一
`PASS cases=13 directGoal=true nativeWorldEntityUpdates=true`；Gradle `BUILD SUCCESSFUL in 42s`，
16 项任务中 2 项执行、14 项 up-to-date，复用配置缓存。运行链实际重编专项夹具，生产类在本次进入 server 前为 up-to-date；
此前同 JDK 的第一次运行已完成生产 `compileJava`，但新攻击夹具因主副手同为灭火器而将首次匹配手误判为主手，
修正为主手木棍后重跑通过。该开发服务器专项不替代最终冻结 GTNH 发布包 Java 17 / 25 专服及 visual/1 验收。

## 456. P3：Joy 座椅加入取消后的关联与挂载（AUD-138，待整包验收）

上游 `BlockJoy#use` / `startMaidSit` 在尝试加入座椅后，继续记录座椅身份并挂载乘客，不以加入结果提前退出。
本端共用的 `BlockJoy#trySit` 已按此顺序处理；正式 write 的两例通过真实 `EntityJoinWorldEvent` 分别取消
玩家交互和女仆入口创建的 `EntitySit`，检查交互结果、座椅 ID、双向挂载引用及世界内没有加入成功的座椅。
正式 runner 要求包含 marker `DEDICATED_JOY_SEAT_CANCEL_JOIN_PASS cases=2 nativeJoinCancel=true player=true maid=true phantomMount=true`。

2026-12-13 的 r2 冻结生产 SHA 为 `49D3C4853A83B10AACACE6C0BFE8849460256B26F016D7B8507CBE01F77D04DA`，
控制器 SHA 为 `9803D794F0DC150DAD765299A7D97FE152A2B7EBC6DF06CB891678437702DE0E`。
Java 17 运行 `_work/maid-dedicated-acceptance/java17-20261213-050928-813/` 在 write stage 2 因
`fairy look case BOUNDARY timed out after 180 world ticks` 失败，read 未开始；捕获收据的退出码为 1，
`runnerCompleted=false`，输入 SHA 保持不变。证据保留于
`_work/final-merged-verification-20261213-aud137-139-r2/evidence/dedicated17-capture/`。
本次失败不构成 AUD-138 或整个发布包的验收通过，须修复失败原因后使用新冻结输入完成双版本与客户端验收。

## 457. P3：普通灭火只使用主手（AUD-139，待整包验收）

普通 `MaidExtinguishingTask` 只接受主手灭火器；本端已移除从副手启动或在主手损坏后转用副手的行为。
近战 `TaskAttack#doExtraAttack` 仍按上游使用副手。第455节十三场景专项包含“仅副手不启动”及
“主手末次耐久后不切副手”，正式专服另要求包含 marker
`DEDICATED_EXTINGUISH_MAINHAND_ONLY_PASS cases=1 offhandIgnored=true noSpawn=true`。

最新 r2 的 Java 17 write 在女妖注视 BOUNDARY 场景超时，未完成整包验收，运行及 SHA 见第456节。
后续复审另发现实体加入回调内换手的取栈时机差异（AUD-140），须修复并扩展专项后重新冻结；
十三场景结果仅证明当时已覆盖范围，不证明事件回调换手语义。

## 458. P3：灭火加入事件回调内的手持栈语义（AUD-140，待验证）

上游 `MaidExtinguishingTask#start` 的三个独立分支共用一次捕获的主手栈；本端此前每分支重新取栈，
回调换手会使本轮剩余行为改变。上游 `TaskAttack#doExtraAttack` 则在加入实体后才读当前副手并扣耐久。
本端现分别遵循这两个取栈时机，并在清除耗尽栈时检查当前槽仍指向该引用，避免删掉加入回调的替换物。
已核对目标原生 `ItemStack#damageItem`：女仆工具耗尽会减数量并重置 damage，不自动清其手槽；
因此普通任务另要求捕获栈数量为正，耗尽后停止后续分支。

`MaidExtinguishLocalSmoke` 扩展为19例，新增主手快照、旧末次耐久替换保留，以及附加攻击副手替换为
灭火器、空、普通工具和末次耐久工具六例。正式 `DedicatedBehaviorChecks` 加入对应六例 / 八次真实
Forge 加入回调，强制取消实体加入并检查实体不在世界索引；write 要求六个有序 case 和唯一 summary：

```text
DEDICATED_EXTINGUISH_JOIN_HANDS_PASS cases=6 joinCallbacks=8 capturedMain=true rereadOffhand=true replacementPreserved=true nativeJoinCancel=true actualSocket=false
```

read 拒绝整个 `DEDICATED_EXTINGUISH_JOIN_HANDS_` 前缀，防止重复运行。

2026-12-13 使用第455节相同 JDK 25 命令运行新版专项，目录
`_work/maid-extinguish-local-smoke/fixed-seed-0-1797110911673/` 的 `result.txt=PASS`；
`observations.txt` 有19个 `CASE_PASS`、零 `CASE_FAIL`、唯一 `SUMMARY cases=19 failures=0 nativeWorldEntityUpdates=50`
和唯一总 PASS。Gradle 以0退出，`BUILD SUCCESSFUL in 4m 43s`，16项任务中5项执行、11项 up-to-date。
完整日志为 `_work/final-merged-verification-20261213-aud140/extinguish-local.log`。
合成 FakePlayer 未连接 Netty Channel，原生 tracking 同步产生异步发送异常；世界索引、加入事件、耐久与真实实体更新
断言均执行完成，本专项不证明网络同步或零错误日志。后续包含AUD-141的二十例专项和完整构建见第460–461节；
最终同冻结包整体验收仍待追加。

## 459. P3 / P6：妖精注视夹具的自然 tick 回归（AUD-129）

第456节 r2 的 BOUNDARY 超时来自夹具固定随机种子只适合旧的调用顺序：原生
`EntityLiving#onEntityUpdate` 在 AI 前先消耗一次随机数，原种子令女仆注视 goal 每次都拒绝启动。
夹具现选择能覆盖该次序的种子，并用世界内的活动玩家锚点维持自然实体 tick；锚点不进入 GTNH 在线玩家表，
位置在8格注视范围外且每个 END tick 固定，结束时释放强制区块 ticket、实体和 channel。

私有开发适配器直接编译当前 `DedicatedFairyLookChecks.java`，在真实 server END tick 调用同一 helper。
初次适配器未注册 Forge ticket callback，在第一个观察点报 `Invalid ticket request`，已补齐 callback；
随后快测发现眼位排序场景期望约 -54 度，超出原生每 tick 40 度的俯仰限制，已降低目标高度，仍保留眼位 / 脚底
排序相反的竞争条件和原有角度断言。再一次运行发现 `1200.5 + 6.4` 的实际距离略大于6.4，已采用最邻近的范围内
可表示坐标并输出实际距离；6.41格外侧拒绝和生产严格比较均未放宽。

最终命令使用 JDK 25、`-I _work/fairy-look-current-20261213/fairy-look-current.gradle runServer --offline --no-problems-report`。
运行 `_work/fairy-look-current-20261213/runs/natural-1797111557751/` 的 result 和 receipt 均为 PASS，
唯一 summary 为 `DEDICATED_FAIRY_MAID_LOOK_PASS cases=12 range=8 player=4 maid=5 idle=6 naturalWorldTicks=44 fairyTicks=44 actualSocket=false checks=63`，
十二个有序 case 全部通过，Gradle 以0退出、`BUILD SUCCESSFUL in 38s`，复用配置缓存。
日志保留在 `_work/final-merged-verification-20261213-aud140/fairy-look-current-r3.log`，此前三次失败日志也保留。
此快测使用开发类，receipt 明确 `packagedReleaseValidation=false`，最终仍须通过冻结发布包双版本专服验收。

## 460. P3：主人灭火的严格两格边界（AUD-141，专项通过，待整包验收）

上游 `MaidExtinguishingTask#start` 使用 `maid.closerThan(owner, 2)`，距离平方严格小于4才向主人投放灭火剂；
恰好两格时只继续追赶。本端原先以 `distanceSq > REACH_SQ` 才导航，恰好两格会提前投放并消费工具。
`EntityAIMaidExtinguish#updateTask` 已改为 `distanceSq >= REACH_SQ` 进入导航分支。

开发专项新增 `owner_strict_two_block_boundary`：同一真实主人先置于精确2.0格，要求零加入 / 零耐久变化 / 无挥手；
移动至1.9格后，在下一12次update行动周期要求一次主人位置投放、一格耐久及主手挥动。专项矩阵因此由19例增为20例，
不额外推进灭火剂实体，原有50次真实世界实体更新合同保持。

JDK 25 按第455节命令执行新版专项，运行目录
`_work/maid-extinguish-local-smoke/fixed-seed-0-1797112035209/` 的 `result.txt=PASS`；
`observations.txt` 有20个 `CASE_PASS`、零 `CASE_FAIL`、唯一
`SUMMARY cases=20 failures=0 nativeWorldEntityUpdates=50` 和唯一总PASS。Gradle以0退出，
`BUILD SUCCESSFUL in 1m 52s`，16项任务中5项执行、11项 up-to-date。
完整日志为 `_work/final-merged-verification-20261213-aud140/extinguish-local-aud141.log`。
第458节十九例PASS保留为此前输入结果，本次二十例覆盖新增严格边界及既有换手矩阵；
开发专项的合成玩家网络证据边界仍按第458节，不能外推为实际socket或零错误日志通过。

正式 `DedicatedBehaviorChecks` 已加入 `exact-two` / `inside-two` 两个有序场景、22项检查，
通过真实加入回调控制投放，并由runner要求唯一summary：

```text
DEDICATED_EXTINGUISH_OWNER_REACH_PASS cases=2 checks=22 joinCallbacks=1 strictTwoBlocks=true nativeJoinCancel=true actualSocket=false
```

read拒绝 `DEDICATED_EXTINGUISH_OWNER_REACH_` 整个前缀。正式夹具及runner已编译入第461节冻结输入，
最终同冻结包Java 17 / 25专服及完整客户端验收仍待完成。

## 461. P3 / P6：AUD-129–141 合并构建与首轮冻结输入（Java17 write夹具失败）

包含AUD-141及正式两例边界夹具的当前工作树在Temurin JDK `25.0.5.1+2` 下执行：

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '_work/gradle-home'
.\gradlew.bat --system-prop=org.gradle.jvmargs=-Xmx2g -I scripts/maid-dedicated-acceptance.gradle -I scripts/maid-client-smoke.gradle -PdedicatedNativeJdk=true -PclientSmokeNativeJdk=true spotlessApply build verifyMaidDedicatedAcceptanceJars packageMaidClientSmoke --offline --no-problems-report
```

Gradle以0退出，`BUILD SUCCESSFUL in 53s`，47项任务中19项执行、28项 up-to-date；
专服controller的108个类及独立addon的6个类均通过Java17 class-file检查。
完整日志为 `_work/final-merged-verification-20261213-aud140/build-aud141.log`。
冻结manifest为同目录 `frozen-inputs.json`，sourceHead为 `0e81cbcc8e206ebce838bd78d51e2d1f1b40d420`，
同时记录工作树修改状态、来源文件哈希及runner哈希。四个只读副本的实际SHA与manifest一致：

| 输入 | SHA-256 |
| --- | --- |
| 生产发布JAR | `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` |
| 专服controller | `0CC70CA4DA21A57548774BC79A354BE0AAC8F792888960C9DBE2EE88BCB8BCF3` |
| 独立addon | `2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9` |
| 客户端controller | `3958720CBB5157232E47601D9212D3CE4F08FF0324F6B980F002FCA9475F128C` |

该冻结生产JAR的 `evidence/jar-verified.json` 为PASS：完整读取6,851个归档项、4,396个类，
校验27个必需项，base类最高Java8，Multi-Release选取的Java17 / 21 / 25最高class major分别为55 / 65 / 69。
冻结时的 `evidence/source-inputs-verified.json` 为PASS，核对2,990个运行来源文件、两个runner、
四个冻结输入及216个必需runner token，`javaExecuted=false`。这两项证明当时输入结构与来源一致，
不证明Minecraft运行通过；后续夹具修改也不能复用该来源检查代表新控制器。

Java17完整专服新隔离运行 `_work/maid-dedicated-acceptance/java17-20261213-055130-299/` 的
`runtime.json` 记录Java17.0.21及上述生产SHA。write stage2在
`DedicatedBehaviorChecks.extinguishCapturedMain` 加入主人（当时第1312行 `world.spawnEntityInWorld(owner)`）时失败：
新建 `EntityPlayerMP` 的NetworkManager没有Channel，完整GTNH的实体加入 / tracking回调进入
`FMLOutboundHandler` 后抛出 `Channel.attr` 的NullPointerException；随后输出
`DEDICATED_ACCEPTANCE_FAIL phase=write stage=2`，read未开始。

`evidence/dedicated17-capture/runner-receipt.json` 终态为 `status=EXITED`、`exitCode=1`、
`runnerCompleted=false`、`frozenInputsUnchanged=true`；生产 / controller / addon SHA均保持上表值。
原始异常栈保留于该运行的 `write.stdout.log`。此失败不改变第460节开发专项通过的历史事实，也不构成正式套件通过。
后续仅修正 `DedicatedBehaviorChecks` 的合成玩家网络夹具，无生产改动；r2重建及新冻结输入见第463节。
新输入仍须完成Java17 / 25完整专服write/read及242模组客户端visual/1，不能复用此次首轮失败的终态。
更早r2的妖精BOUNDARY失败现场与SHA保留于第456节。

## 462. P4 / P6：当前原生工具与游戏窗口核查（系统IME仍待实窗验收）

2026-12-13 当前 `@oai/sky` 原生控制路径首次 `list_apps` 超时，重试仍超时；reset并重新初始化后，
第三次 `list_apps` 也超时。随后备用 `mcp__cua_repl` 的 `cua.getState()` 成功枚举当前应用，
可见窗口只有Codex与Taskmgr，没有Minecraft游戏窗口；当时未选择游戏窗口或发送输入。

这些结果只说明上述枚举路径和当时窗口状态：不能据此判定系统IME功能失败，也不能把备用路径成功枚举
写成全部原生工具不可用。系统IME组合、候选选择、焦点切换仍需在实际游戏窗口出现后继续验收；
SDL文本注入和无游戏窗口的工具预检均不替代该验收。第427节及更早工具超时记录保留为各自时点的历史。
有输出设备的真人音量、失真、空间感及声道听测仍开放，本次预检没有产生听测结果。

## 463. P3 / P6：正式灭火夹具补齐主人Channel及r2冻结（灭火通过，妖精注视超时）

第461节失败后，`DedicatedBehaviorChecks` 对AUD-140两例捕获主手场景及AUD-141两例严格主人距离场景，
共四个新建主人均在 `world.spawnEntityInWorld(owner)` 之前为其真实NetworkManager安装 `EmbeddedChannel`。
`finally` 先移除实体，再关闭容器、finish channel、释放进出队列引用并关闭channel、清理handler。
这些主人仍只加入WorldServer的实体查询，不进入服务端在线玩家表；该夹具不构成实际socket连接，
也不更改生产灭火逻辑或既有加入回调、工具引用、耐久及距离断言。

Temurin JDK `25.0.5.1+2` 再次执行第461节完整构建及控制器打包命令，以0退出，
`BUILD SUCCESSFUL in 1m 18s`，47项任务中8项执行、39项 up-to-date；
专服controller的108个类及独立addon的6个类均通过Java17 class-file检查。
日志为 `_work/final-merged-verification-20261213-aud140-r2/build.log`。
同目录 `frozen-inputs.json` 再次记录sourceHead `0e81cbcc8e206ebce838bd78d51e2d1f1b40d420` 及工作树来源；
四个实际只读副本均与manifest SHA一致，生产JAR、独立addon和客户端controller与首轮相同，仅专服controller改变：

| 输入 | SHA-256 |
| --- | --- |
| 生产发布JAR | `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` |
| 专服controller | `4671E1060F8769E203E4FF006E042BD4BAFBBB13A5AF640D7CBE521080C99458` |
| 独立addon | `2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9` |
| 客户端controller | `3958720CBB5157232E47601D9212D3CE4F08FF0324F6B980F002FCA9475F128C` |

本次专服使用 `evidence/dedicated17-capture/` 的独立capture启动，核查时runner PID12144及其Java17 write子进程PID15844
均真实存在。准确运行目录为 `_work/maid-dedicated-acceptance/java17-20261213-060519-279/`：
其 `runtime.json` 明确引用本节r2冻结生产路径，运行目录专服controller实算SHA也等于本节新值；
此归属未使用共享latest指针。初次观察时write仍在执行，随后取得以下实际终态。

06:11:49，write日志实际输出AUD-140六个有序 `DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS`、
AUD-141两个有序 `DEDICATED_EXTINGUISH_OWNER_REACH_CASE_PASS` 及各自唯一summary：

```text
DEDICATED_EXTINGUISH_JOIN_HANDS_PASS cases=6 joinCallbacks=8 capturedMain=true rereadOffhand=true replacementPreserved=true nativeJoinCancel=true actualSocket=false
DEDICATED_EXTINGUISH_OWNER_REACH_PASS cases=2 checks=22 joinCallbacks=1 strictTwoBlocks=true nativeJoinCancel=true actualSocket=false
```

这证明本次Channel夹具修正使上述两套正式检查在完整GTNH的Java17 write中执行完成；
不表示该进程全部套件、零错误日志或实际socket同步验收通过。

06:12:04，妖精BOUNDARY场景再次报 `fairy look case BOUNDARY timed out after 180 world ticks`，
随后 `DEDICATED_ACCEPTANCE_FAIL phase=write stage=2`；read未开始。最后观察marker记录
`elapsed=181 worldTicks=181 fairyTicks=181 targetAlive=true distanceSq=64.0 visible=true yaw=0.0 bearing=-90.0`，
因此不能把本次超时归因为没有世界 / 妖精tick，也不能以第459节精简开发快测推断完整包已通过。
`evidence/dedicated17-capture/runner-receipt.json` 实际终态为 `status=EXITED`、`exitCode=1`、
`runnerCompleted=false`、`frozenInputsUnchanged=true`；生产 / controller / addon仍为本节冻结SHA。

后续按完整包专用诊断检查原生AI调度，定位及夹具修正见第464节；本次失败终态不因后续改动被覆盖。
Java17 / 25完整专服write/read及242模组客户端visual/1仍须完成，第461节首轮失败保留不覆盖。

## 464. P3 / P6：完整包RNG差异与妖精注视概率夹具（构建、合同及定向运行通过）

完整GTNH的 `config/bugtorch/mixins.cfg` 启用 `replaceRandomInEntity=true`，Entity RNG被替换为
`jss.util.RandomXoshiro256StarStar`。旧夹具假设原生Random调用序列，逐tick重置到种子453424；
该种子在完整包替换算法下不命中watch启动概率门，因反复重置而持续拒绝目标注视。
这与第459节精简开发环境的种子快测条件不同，解释了第463节世界 / 妖精自然tick正常但yaw始终0的现象。

当前仅修改测试夹具：`DedicatedFairyLookChecks.LookProbabilityRandom#nextFloat` 在真实调用栈为
`EntityFairy$FairyWatchClosest#shouldExecute` / `func_75250_a` 时返回0，在原生
`EntityAILookIdle` 的同一启动门返回1以抑制其随机频率；其余调用执行 `super.nextFloat()`。
夹具逐场景记录 `watchGateCalls`、`idleGateCalls`、`otherFloatCalls`，并要求真实watch门调用次数大于0。
生产目标查找、过滤、4 / 5 / 6优先级、12个case及世界 / 妖精自然tick推进断言保持；
本项控制的是目标获取专项的随机前置条件，不证明自然概率分布或空闲张望频率等价。

正式runner已将该内部类加入实际来源与唯一owner检查，并对以下四类诊断marker约束格式、次数、场景顺序及位置，
read拒绝重跑相关前缀：`DEDICATED_FAIRY_MAID_LOOK_RNG`、`DEDICATED_FAIRY_MAID_LOOK_RNG_CALLS`、
`DEDICATED_FAIRY_MAID_LOOK_OBSERVATION`、`DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE`。

JDK25完整build、正式控制器和私有定向控制器打包以0退出，日志
`_work/fairy-look-current-20261213/fullpack/build-probability.log` 为 `BUILD SUCCESSFUL in 45s`，
51项任务中11项执行、40项 up-to-date；正式controller新增内部类后109个类、独立addon6个类均通过Java17 class-file检查。

同目录 `check-formal-contract.ps1` 读取正式runner函数并执行合成日志检查；
`check-formal-contract-result.json` 为PASS，PowerShell解析错误0，2个正例、11个write反例、50个read反例全部符合预期，
来源映射形状检查覆盖9个类并包含新内部类断言。该报告明确 `runtimeSourcesStubbed=true`、
`actualRuntimeJarsVerified=false`、`actualBehaviorVerified=false`，因此只证明日志合同及AST形状，
不证明实际JAR来源或生产行为。检查时runner SHA为
`189C51C1381FBF5C5C48D62482AD7BDCC07CE7CDCD2227271E2C6093B270D6EA`。

真实完整包定向运行已启动于 `_work/maid-fairy-look-smoke/release-java17-20261213-062848-591/`；
`runtime.json` 记录完整源目录 `_work/full-pack-smoke/server-2.9.0`、生产SHA
`2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` 及私有定向controller SHA
`A0208766F7AA9FF8B90F21977FCA4CD6AC9D6C2D0366CEB1ADE8C05F9FEBCBD2`。
启动观察时PID15284真实存在且Java17启动参数与上述预期SHA一致；随后取得真实终态：
`verification.json` 为PASS、退出码0，实际Java17.0.21，12个case / 75项检查、44个世界tick与44个妖精tick、
`manualWorldUpdates=0`。日志各场景记录原RNG类确为 `jss.util.RandomXoshiro256StarStar`，唯一summary为：

```text
DEDICATED_FAIRY_MAID_LOOK_PASS cases=12 range=8 player=4 maid=5 idle=6 naturalWorldTicks=44 fairyTicks=44 actualSocket=false checks=75
```

该私有发布控制器从当前正式helper源码编译，其verification实际核对了生产 / controller及相关内部类来源；
但JAR名称是 `tlm-fairy-look-smoke.jar`，不同于正式 `tlm-dedicated-acceptance.jar`。
本次定向PASS不证明正式runner的来源、全suite、双JVM write/read或242模组visual/1；后续正式冻结状态见第465节。

## 465. P3 / P6：概率夹具与正式runner收尾后的r3冻结（妖精通过，Trumpet断言失败）

`_work/final-merged-verification-20261213-aud140-r3/frozen-inputs.json` 记录当前构建来源及四个只读输入，
实际副本哈希均与manifest一致；生产、addon及客户端controller与第463节相同，正式专服controller更新为：

| 输入 | SHA-256 |
| --- | --- |
| 生产发布JAR | `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` |
| 专服controller | `BF4E77C09049D35BB3B0745CA4A47BFC47C0101C7ADC822453D225F57F97F837` |
| 独立addon | `2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9` |
| 客户端controller | `3958720CBB5157232E47601D9212D3CE4F08FF0324F6B980F002FCA9475F128C` |

manifest SHA为 `A30C3B33ABED252DDA7FF1BEC06EB12BC9A18600D014C816458D59FD0AE76E8A`，
`required-runner-tokens.json` SHA为 `238BA2D6FC3C9916EAA14D490938BA57951214DB47137F626F0270EB21608572`。
同目录 `evidence/source-inputs-verified.json` 为PASS，核对四输入、2,990个来源文件、两个runner及233个必需token，
`javaExecuted=false`；`evidence/jar-verified.json` 为PASS，实际读取6,851个归档项 / 4,396个类和27个必需项，
base最高Java8，MR的Java17 / 21 / 25有效选择最高major为55 / 65 / 69。
这是当前r3输入的结构与来源证据，不能据此预记Minecraft全套运行PASS。

r3 Java17正式完整套件已通过独立 `evidence/dedicated17-capture/` 启动，观察时runner PID16060真实存在。
准确运行目录为 `_work/maid-dedicated-acceptance/java17-20261213-063715-115/`，其runtime明确引用本节r3冻结路径；
本次归属不使用共享latest指针。启动后取得的实际终态如下。

06:43:44，实际正式 `tlm-dedicated-acceptance.jar` 中的妖精检查完成十二个case，并输出唯一summary：

```text
DEDICATED_FAIRY_MAID_LOOK_PASS cases=12 range=8 player=4 maid=5 idle=6 naturalWorldTicks=44 fairyTicks=44 actualSocket=false checks=75
```

这证明第464节概率夹具也在正式controller的完整包Java17 write中执行完成；
不以该局部summary代表runner全部来源合同、完整write/read或其他suite通过。

紧接着日志出现 `TrumpetZeroRecall... has just earned the achievement [Zun-pets]`，随后
`DedicatedTrumpetParityChecks.runZeroRecallCase` 抛出 `AssertionError: zero recall produces no extra success chat`，
输出 `DEDICATED_ACCEPTANCE_FAIL phase=write stage=2`；read未开始。
当时继续诊断首次 `USE_TRUMPET` 成就广播是否混入夹具收集的messages；该相邻日志不自动证明因果，
后继实际捕获结果见第466节，不据此预判生产逻辑仍发送了上游不存在的召回数量聊天。

`evidence/dedicated17-capture/runner-receipt.json` 终态为 `status=EXITED`、`exitCode=1`、
`runnerCompleted=false`、`frozenInputsUnchanged=true`，实际生产 / controller / addon仍为本节冻结SHA。
本次正式全套验收失败；Java17 / 25完整专服及242模组客户端visual/1仍待完成，
第461、463节失败与第464节私有专项边界均保留。

## 466. P3 / P6：Trumpet加入提示污染实证与HOME实际RNG夹具（后续构建及定向结果见第467节）

r3失败后，旧诊断运行 `_work/trumpet-home-current-20261213/runs/release-java17-20261213-065303-039/`
在 `stdout.log` 第3292、3304行实际输出同一失败，零召回检查的消息列表只有一个
`TranslatableComponent{key='yamcore.char.protection.give', ...}`。结果文件实际名为
`trumpet-home-result.txt`，内容FAIL；外层runner以1退出。`process-state.json` 另记录Java PID16296
已EXITED、exitCode=0：这是控制器捕获失败后正常停止游戏的退出码，不能与外层runner的失败码混淆。
运行生产SHA为 `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`，
旧私有诊断controller SHA为 `6AB7C94D7486DC10BE80ECC9FFCE0C71AC34AC96805BF18BF618F155E815E241`。

`_work/trumpet-home-current-20261213/chat-origin-review.md` 及其原始字节码审阅位于
`_work/fairy-look-current-20261213/fullpack/trumpet-chat-review/`；这些只读文件保留诊断尚未出结果时的历史措辞。
实际安装的 `AngerMod-1.0.7.jar` SHA为 `6FA83C2A23C5A43733F2DBCCFDD7A105966EC6C810138CA2562FD5415714A434`，
其 `PlayerSpawnProtection#onPlayerSpawn(EntityJoinWorldEvent)` 经 `protectPlayer` 构造上述key，
调用玩家虚方法 `func_145747_a`，可到达夹具 `TrackingPlayer#addChatMessage`。
完整源包 `config/angermod.cfg` 启用spawn-protection、maxDuration=90，因此新生存玩家加入时会产生该setup提示。
原生成就广播则从StatisticsFile经ServerConfigurationManager向在线玩家发包，不调用该覆盖方法；
不能根据相邻 `[Zun-pets]` 日志去过滤 `chat.type.achievement`，也不能将这次失败登记为生产Trumpet额外召回聊天。

当前仅修正消息夹具：TrackingPlayer初始将全部消息保存在setupMessages；调用原生
`ItemTrumpet#onPlayerStoppedUsing` 前只允许一次切换到operation捕获，并检查setup中没有召回 / 未加载提示key，
输出setup原消息作为证据。之后所有消息原样留在operation messages，不清空、不按key过滤。
原零召回、跨维已加载、本维召回的零操作消息断言，以及真正卸载场景恰一条UNLOADED_KEY、参数1和无召回数量聊天
断言均保留；原生ring、成就和完整GTNH监听器继续执行。

同轮另修正 `DedicatedHomeMealSnapshotChecks#rng` 的期望来源：完整包BugTorch可替换女仆RNG，
此前以 `new Random(seed)` 对照可能与实际算法不同。现对实际 `maid.getRNG()` 设置seed，先取期望nextInt后恢复同seed再执行HOME；
正余数场景先从同一实际RNG取得nextInt(15)及后续nextInt，再恢复seed并执行原生开始链。
因此仍严格验证整倍数 / 零营养不推进RNG、正余数恰推进一次、对应好感和冷却，未替换生产随机源或改断言为任意结果。

上述setup / operation和HOME预采样修正后续已执行完整构建与定向运行，实际范围和新的失败见第467节。
旧诊断FAIL保留；最终仍需新冻结输入的Java17 / 25完整专服write/read和242模组visual/1。

## 467. P3 / P6：Trumpet捕获修正构建及真实区块卸载等待（定向前两例通过，后续失败）

包含第466节消息捕获和HOME实际RNG预采样修正的JDK25完整构建以0退出，
`_work/trumpet-home-current-20261213/build-capture.log` 为 `BUILD SUCCESSFUL in 49s`，
51项任务中12项执行、39项 up-to-date；正式controller109个类及独立addon6个类均通过Java17 class-file检查。
生产SHA仍为 `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`，
正式controller SHA为 `584CDF146B2706055C1B872B4FAD77457B8940523E809ACB99FC3A3BA935EDD0`。

定向运行 `_work/trumpet-home-current-20261213/runs/release-java17-20261213-070223-541/` 使用同生产SHA，
私有controller SHA为 `07D5BB8B9FE304B405A6708866F5E601530B6D6903D7959596E57DFCAEDA5142`。
其 `stdout.log` 第3290、3293行实际将 `yamcore.char.protection.give` 留在 `TRUMPET_FIXTURE_SETUP_MESSAGES`，
随后依次输出 `MAID_TRUMPET_CASE_PASS case=zero-recall-no-chat` 和
`MAID_TRUMPET_CASE_PASS case=loaded-cross-dimension-excluded`。
07:07:36再报 `AssertionError: server chunk provider performs the real chunk unload`，
`trumpet-home-result.txt=FAIL`，外层runner以1退出；Java PID1548的 `process-state.json` 为EXITED、exitCode=0。
HOME场景尚未执行，因此本次构建不能外推其动态断言通过。

对完整包Hodgepodge 2.7.221配置与字节码的后继核查确认：`speedupChunkUnload=true`、
`throttleChunkGeneration=true`；FastUnload路径调用 `ChunkGenScheduler#shouldProtectFromUnload`，
DeferPopulation路径登记未完成地形，scheduler内部地形保护使用600个服务器tick。
这为旧夹具连续手动调用10次 `unloadQueuedChunks` 后仍在provider中的失败提供强解释；
但本次日志未直接读取失败瞬间scheduler的内部status，不能把字节码路径推断写成当时状态的直接观测。

当前测试夹具已改为：begin只排入原生卸载队列，不再手动调用卸载10次；后续真实server END tick最多等待1200个
`MinecraftServer#getTickCounter` tick，并在仍存在时维持原生queue。等待中记录server / world tick、provider和实体是否仍在，
持续要求女仆存活；只有provider与loadedEntityList都移除后才继续原有持久索引、全维已加载查询及准确未加载提示检查。
Nether目标区块中心另放安全地面、清空站位空间，防止自然等待期间跌落或窒息，不替代卸载断言。
前述49秒构建不证明后续自然等待源码已编译；其新完整构建与动态结果见第468节。

`_work/final-merged-verification-20261213-aud140-r4/` 已冻结上述旧controller输入，但未运行游戏、未完成静态verifier；
后续卸载夹具改动使该冻结输入不能代表当前源码。r4保留不覆盖；新构建后的r5冻结见第468节，
最终仍须正式同冻结包Java17 / 25完整专服write/read和242模组visual/1。

## 468. P3 / P6：自然卸载及HOME定向通过、r5正式冻结（后续Java17完整结果见第469节）

包含自然等待及安全站位修正的JDK25完整构建实际以0退出，
`_work/trumpet-home-current-20261213/build-natural-unload.log` 为 `BUILD SUCCESSFUL in 54s`，
51项任务中12项执行、39项 up-to-date；正式controller109个类及独立addon6个类通过Java17 class-file检查。

私有完整包定向运行 `_work/trumpet-home-current-20261213/runs/release-java17-20261213-071559-792/` 的
`trumpet-home-result.txt` 和 `verification.json` 均为PASS，外层runner以0退出，Java PID17284亦EXITED、exitCode=0。
runtime记录生产SHA仍为 `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`，
私有controller SHA为 `64E56974B5C3289AE153E1D32DDFEDFB562E340CD24EB56623175311D46194F3`。
`stdout.log` 第3299–3307行实际记录serverTicks与worldTicks同步推进1、100、200、300、400、500、600；
前六个观察点provider / 实体仍在且存活，第600tick为 `chunkPresent=false entityPresent=false alive=true`。
这是自然卸载结果的直接观察，与第467节600tick字节码保护解释一致；不追加未记录的scheduler内部状态断言。
之后四个Trumpet case及五个HOME case依序通过，真实summary为：

```text
DEDICATED_TRUMPET_PASS cases=4 checks=1233 actualWorldServer=true realChunkUnload=true loadedCrossDimension=true currentDimensionRecall=true actualSocket=false
MAID_HOME_MEAL_SNAPSHOT_PASS mode=all cases=5 checks=51 manualEntityTicks=8 realBaubleCallbacks=true nativeParticlePackets=true schedulerDriven=false actualSocket=false
```

HOME此次真正执行了包括实际RNG消费在内的五例，8次手动实体tick属于既有HOME延迟粒子反馈检查，
不作为自然调度或真实socket证据。此私有 `tlm-trumpet-home-smoke.jar` 结果不替代正式controller来源、全suite及双JVM write/read验收。

新正式冻结目录为 `_work/final-merged-verification-20261213-aud140-r5/`，四个只读副本实际SHA均与manifest一致：

| 输入 | SHA-256 |
| --- | --- |
| 生产发布JAR | `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` |
| 专服controller | `863ACD9A52BE1F2C2CEC18EA44086A60CFF5A536302BF798C9D91680B29CA607` |
| 独立addon | `2B76465DB3DE359CDF08AFC02A20BF8265113F41BC6015D53747BB0F365640C9` |
| 客户端controller | `3958720CBB5157232E47601D9212D3CE4F08FF0324F6B980F002FCA9475F128C` |

manifest SHA为 `6B7DECA992F492459CF93B8D8B64A2078DDF49F883E52A20DD955E45946FC00C`，
requirements SHA为 `238BA2D6FC3C9916EAA14D490938BA57951214DB47137F626F0270EB21608572`。
`evidence/source-inputs-verified.json` 为PASS：四输入、2,990个来源文件、两个runner及233个必需token，
`javaExecuted=false`；`evidence/jar-verified.json` 为PASS，生产归档结构范围与第465节相同。
这证明r5静态结构及来源一致，不代表正式动态验收通过。

r5 Java17完整正式套件已通过独立 `evidence/dedicated17-capture/` 启动，观察时runner PID14956真实存在；
准确运行目录为 `_work/maid-dedicated-acceptance/java17-20261213-072258-237/`，runtime精确引用r5冻结生产路径，
不依赖共享latest指针。启动后取得的Java17完整write/read及正式verifier终态见第469节；
当时同冻结包Java25完整专服及242模组客户端visual/1仍待完成，不外推为全目标PASS；后续Java25正式终态见第471节。

## 469. P3 / P6：r5冻结发布包Java17完整GTNH正式write/read通过

`_work/maid-dedicated-acceptance/java17-20261213-072258-237/` 的
`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为PASS；两阶段实际日志分别输出
`DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write java=17.0.21` 和read对应marker，随后正常Stopping server。
独立capture的 `evidence/dedicated17-capture/runner-receipt.json` 为EXITED、exitCode=0、
`runnerCompleted=true`、`frozenInputsUnchanged=true`，准确run归属与第468节一致。

`_work/final-merged-verification-20261213-aud140-r5/evidence/dedicated17-verified.json` 为PASS，
verifier以0退出，检查正式runner全套write/read合同、来源与副本SHA、有序case / 唯一summary及read防重。
实际完整GTNH源包保留217个来源JAR、运行副本220个、源输入221个，必需runner token为233个；
实际Java17.0.21，`actualSocket=false`。生产SHA与第468节相同，正式controller SHA为
`863ACD9A52BE1F2C2CEC18EA44086A60CFF5A536302BF798C9D91680B29CA607`，runner SHA为
`189C51C1381FBF5C5C48D62482AD7BDCC07CE7CDCD2227271E2C6093B270D6EA`。
write / read日志SHA分别为 `056A86C5A936D86EF77637935CCDEB730D3C739CCACEFAC9F28F4CFEF8E81DF2`、
`F2EAF2211E6578040865ACFFB061787284693BECE3524FE250055875B2074268`。

本轮相关正式summary实际包括：

| 检查 | 实际证据 |
| --- | --- |
| 妖精注视 | 12例 / 75检查，44世界tick与44妖精tick，4 / 5 / 6优先级 |
| 拾取API | 52例 / 231检查，真实入口 / 回调策略 / nearby，无手动世界更新 |
| 拾取批次 | 45例 / 908检查，真实世界选择、精确事件轨迹和混合顺序 |
| 御币主手 | 2例 / 20检查，实际Backhand API和原生方块使用 |
| 仆人铃 | 2例 / 7检查，实际WorldServer |
| Trumpet | 4例 / 1,311检查，实际区块卸载、跨维已加载排除及本维召回 |
| HOME快照 | 5例 / 51检查 / 8手动实体tick，真实饰品回调及原生粒子包 |
| 灭火换手 | 6例 / 8次真实加入回调，主手快照 / 副手重读 / 替换物保留 |
| 灭火距离 | 2例 / 22检查 / 1次加入回调，严格两格边界 |

Joy生命周期八例、座椅取消加入两例、灭火仅主手一例marker亦实际出现；read实际通过备份恢复及
`DEDICATED_NO_AI_CROSS_JVM_NBT_PASS disabled=true xp=73 legacyDefault=true`，且正式runner拒绝write-only套件重跑。
这些结果证明本节冻结输入的Java17完整正式验收通过；不是所有第三方、真实socket、零错误日志或所有动画帧的穷尽证明。
当时同冻结包Java25完整专服正在运行，尚无终态；后续正式终态见第471节。242模组客户端visual/1亦未完成，不能据Java17提前关闭总目标。
第461、463、465节旧失败和第464、468节私有专项均保留原范围。

## 470. P4 / P6：Java17验收后CUA预检（未取得游戏目标、未输入）

后续尝试恢复CUA文档时，`rewriteDocumentation` 因会话idle reset而未执行；随后 `cua.getState()` 的
native list_apps路径超时，`listWindows` 也超时。未取得可操作游戏窗口，也未发送任何游戏输入。
这只记录本次具体工具调用结果，不外推所有原生工具都失败，也不表明系统IME功能失败。
系统IME组合、候选选择、焦点切换及有输出设备的真人听测仍开放，不能用该预检或既有自动化事件替代。

## 471. P3 / P6：r5冻结发布包Java25完整GTNH正式write/read通过

`_work/maid-dedicated-acceptance/java25-20261213-073531-684/` 的
`dedicated-result-write.txt` 与 `dedicated-result-read.txt` 均为PASS；两阶段实际输出
`DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=write java=25.0.5.1` 和read对应marker，随后正常Stopping server。
独立capture的 `evidence/dedicated25-capture/runner-receipt.json` 为EXITED、exitCode=0、
`runnerCompleted=true`、`frozenInputsUnchanged=true`，实际runner PID21376。

`_work/final-merged-verification-20261213-aud140-r5/evidence/dedicated25-verified.json` 为PASS，
独立verifier以0退出，核对完整正式write/read合同、来源与副本SHA、有序case / 唯一summary及read防重。
实际Java为Temurin25.0.5.1+2；220个运行副本、221个源输入、217个保留来源JAR及233个必需token均与正式合同一致。
生产SHA为 `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`，
正式controller SHA为 `863ACD9A52BE1F2C2CEC18EA44086A60CFF5A536302BF798C9D91680B29CA607`，
runner SHA为 `189C51C1381FBF5C5C48D62482AD7BDCC07CE7CDCD2227271E2C6093B270D6EA`；
均与第468–469节的同一r5冻结输入一致。write / read日志SHA分别为
`6A16FA2D105FD1370AFA2173A6CA51227D56A1351B287F1B1B5EB71945F430C7`、
`3B196FDB4FD9C4F69BCF80BD308A13168639F1436EC83C9E208A3D1214BABF21`。

本轮相关正式summary实际通过：妖精12例 / 75检查 / 44世界与妖精自然tick；拾取API52例 / 231检查；
拾取批次45例 / 908检查；御币主手2例 / 20检查；仆人铃2例 / 7检查；Trumpet4例 / 1,311检查；
HOME快照5例 / 51检查 / 8手动实体tick；灭火换手6例 / 8次真实加入回调；严格主人距离2例 / 22检查。
座椅取消加入两例marker亦实际出现。Trumpet本次自然卸载日志在server / world第600tick记录
`chunkPresent=false entityPresent=true alive=true`，第639tick才同时记录chunk / entity均移除且仍存活，
没有以私有定向的第600tick结果替代本次真实观察。read实际通过
`DEDICATED_NO_AI_CROSS_JVM_NBT_PASS disabled=true xp=73 legacyDefault=true`，且未重跑write-only套件。

由第469及本节共同证明同冻结输入Java17和Java25完整正式专服write/read均通过；
`actualSocket=false`、HOME手动tick及历史失败范围继续保留，不作真实socket或全系统穷尽等价证明。
当时242模组客户端 `visual-1-20261213-074647-274` 已启动，尚无终态；后续自动验收终态见第472节。
103张新图实审、系统IME及有输出设备真人听测仍待完成，不能据双版本专服提前关闭总目标。

第470节后续在 `@oai/sky` 初始化完成后，`sky.list_apps()` 首次超时，按恢复流程重试成功返回应用 / 窗口列表；
尚未选择或操作游戏窗口，未发送游戏输入。本次成功枚举不等同系统IME验收，也不覆盖第470节当时的超时记录。

## 472. P5 / P6：r5冻结发布包完整GTNH客户端visual/1自动验收通过

实际运行 `_work/maid-full-pack-smoke/visual-1-20261213-074647-274/` 的 `result.txt=PASS`，
08:08:51输出 `MAID_CLIENT_COMPLETE_PASS mode=visual`；客户端runner及独立verifier均以0退出。
独立capture的 `evidence/client-capture/runner-receipt.json` 为EXITED、exitCode=0、
`runnerCompleted=true`、`frozenInputsUnchanged=true`，准确归档为
`runs/20261213-075205-274/count-1/`，不依赖共享latest指针。

`_work/final-merged-verification-20261213-aud140-r5/evidence/client-verified.json` 为PASS：
核对243个运行JAR、241个保留来源、19个必需marker、103张截图及其逐图长度 / SHA；
另核对430项粒子检查、2次Clay分派和128个碎片。实际Java17.0.21、Mesa26 llvmpipe；
生产SHA为 `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`，
客户端controller SHA为 `3958720CBB5157232E47601D9212D3CE4F08FF0324F6B980F002FCA9475F128C`，
runner SHA为 `7591AA5EF9B54AF51CBE04DECDA88DA533B962D529182E906B567CDE50BEEC95`。
stdout SHA为 `B10C1BC8D93B308199C6B4F5E8FC394C3D381274B49C239598A25DE77A317356`，
完整客户端报告SHA为 `DBA25DF9E6825483150C12F81F168248F8A56D4E6232DC994EF3D8BEAED1DCCD`。

`evidence/client-placeholder-verified.json` 同为PASS，精确要求下列summary仅出现一次、无FAIL；
实际stdout第6008行与报告均确认：

```text
MAID_ENTITY_PLACEHOLDER_PASS recipes=3 names=true atlas=true model-precedence=true fallback=true animated=2 render=true reload=true
```

这在最终冻结完整包中覆盖AUD-136的三种配方名称、atlas、模型优先级、回退、两种动画、实际绘制及资源重载，
不再借用第454节的开发实例结果。附件实际输出41模型 / 82前后视图，另有16页图集、4张GUI与1张世界图，
共103张；当时实际内容审阅另行进行，后续103张实审结果见第473节。报告的 `actualScreenshotReview=false` 不因哈希 / 数量通过而改变。

皮肤选择页此次运行较慢。08:07:29的只读线程快照
`_work/final-merged-verification-20261213-aud140-r5/client-thread-observation-0807.txt`
显示Client thread为RUNNABLE，栈在 `GL11C#nglDrawElements`、`RenderMaid` 和 `GuiMaidSkin` 渲染路径；
随后实际输出声音页及完整完成marker，不能将观察等待超时当作游戏失败，也不据该快照定位唯一性能原因。
未修改生产渲染或声称性能优化完成，性能仍按用户要求暂缓。

本次stdout第5813–5833行记录OpenAL无法打开默认ALC输出设备并进入Silent Mode；
声音页、关键帧 / 播放事件通过不代表实际声音输出或真人听感通过。
由第468–469、471及本节确认同冻结输入的构建 / 静态、双版本正式专服及完整客户端自动验收均通过；
当时103张新图实际审阅仍待完成，后续结果见第473节；系统IME组合 / 候选 / 焦点、
有输出设备真人音量 / 失真 / 声道 / 空间感验收仍开放，不据自动验收提前关闭总目标，
也不宣称全部第三方、真实socket或所有动画帧穷尽等价。

## 473. P5 / P6：r5客户端103张新截图实际审阅完成

本次全部103张源图均已实际显示并查看，来自第472节唯一归档
`visual-1-20261213-074647-274/runs/20261213-075205-274/count-1/screenshots/`，未借用旧轮图片。
根代理查看四张完整图集联系表的16页图集，以及4张GUI和1张world原图；两名审阅代理分别查看
`details-01.png`至`details-10.png`的40张来源、`details-11.png`至`details-21.png`的42张来源，
并分别回看4张和5张1536×1280原图确认复杂遮挡及细线。详情共41模型的82张front/back视图。

独立观察和汇总保存在 `_work/final-merged-verification-20261213-aud140-r5/evidence/screenshot-review/`：

| 记录 | 实际范围 | SHA-256 |
| --- | --- | --- |
| `gallery-gui-world-review.md` | 16页图集 + 4 GUI + 1 world，21源图 | `68D1FDFFB09215D82DBCF4808559057BEB04BC40180F8EB24752EAA83F9E9AB1` |
| `details-01-10-review.md` | 前20模型的40源视图 | `43CE4CEFD154D49D0D97B1789B90344C1105C92A52F1486805F237D6A769EA17` |
| `details-11-21-review.md` | 后21模型的42源视图 | `491478E4412EE5E3B96674D1FF104CC9E74DB6CD526314243C0CD2149D6B0EDD` |
| `aggregate-actual-review.md` | 独立核读上述记录与映射的103图汇总 | `7A4DD8AE2E8A9F96484C95FBB8068319BCE9696BD6AC776B341B1E642241F3EC` |

汇总者核对21 + 40 + 42 = 103个不重名来源，精确覆盖第472节报告的全部图片，
重新核对103张源图和25张联系表SHA均与准备manifest一致；manifest SHA为
`88BB86DD700078C6FBA9914A7AC25056C54A627052CFC609F53DDE0332616B8B`。
这些核对仅绑定材料身份；实际观看结论来自上述三份独立观察记录，而非计数或非空像素。

在所审固定角度、时刻及尺度内，未确认新增生产实现缺陷：详情模型及外延造型完整入画，
未确认图边截头截脚、翼尖裁断、紫黑missing纹理棋盘、整个人形消失或附件明显漂离。
主界面、配置、皮肤与声音四张GUI的面板 / 字体 / 控件和预览可辨，world为GUI关闭后的实际世界场景。
以下实际外观与边界继续保留，不能以“通过”概括为无遮挡或所有姿态无穿插：

- 大翼、尾、火焰和光环在图集可跨格，图集缩略图不证明完整边界；详情图提供本次独立取景证据。
- flower_candy薄翼外缘竖向点状亮线经原图确认，daiyousei翼缘也有细点线；未凭单帧断定透明边或三角面原因，
  不声明无透明面伪影。pajinyi白色斜刃 / 紫发头饰与骷髅叠合，复杂背部遮挡背包；Junko紫焰遮住背剑部分。
- Keiki弯曲部件遮背包下部，Ran九尾遮红背包主体而肩剑露出，Yukari斜带与人物 / 背包投影叠合；
  Genjii龟形两个方向均不见人形附件。单张不可见未直接判为附件丢失。
- Okina白色双线门框与人物前方相交，Kikuri金色圆盘 / 人物配饱和紫环，Utsuho背翼大面积纯白仅边缘少量深色；
  均回原图确认，未将特殊颜色本身诊断为missing纹理，也未误写为羽纹全部可见或上游逐像素等价。
- 声音页捕获时尚未选择包、预览列空白；皮肤页单帧不测加载 / 渲染等待，不作音频或性能通过依据。

准备manifest及自动报告的pending / `actualScreenshotReview=false`保留为当时步骤记录，
本节和独立汇总承载其后的实际审阅结论。由第468–469、471–473节确认本轮已知实现切片的构建、
固定输入正式双版本专服、完整客户端自动验收及103张新图实际审阅完成；仅按所列覆盖范围关闭实现项。
固定帧不覆盖全部动画、相机、坐姿 / 死亡或装备组合，也不证明任意附件无穿插、真实socket或全部第三方兼容。
系统IME与有输出设备真人听测仍须各自实际验收；本次Silent Mode和截图审阅均不关闭它们，未提前结束总目标。

## 474. P4 / P5 / P6：r5真实窗口已准备，IME工具调用与音频输出仍阻塞

在第472节自动验收完成后，以其真实run准备隔离交互实例
`_work/final-merged-verification-20261213-aud140-r5/manual-client-20261213-081355-215/`。
`manual-preparation.json` 记录同生产SHA `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA`、
243个手工运行JAR、排除唯一自动visual控制器、`headless=false`，保留Mesa26和Java17；
该准备阶段的 `started=false` 是历史步骤，实际启动以独立 `manual-process.json` 为准：
Java PID7012于08:17:58启动。后续实际进程检查仍存活，窗口标题为 `GT: New Horizons 2.9.0`；
08:26–08:27的日志继续输出帧节奏记录，不能把工具观察失败当作游戏已停止。

根代理的原生控制会话idle reset后重新初始化 `@oai/sky`；`sky.list_windows()` 初次及规定重试均超时，
随后reset JS、重新初始化后再试仍超时，按恢复流程停止此次UI控制。没有取得工具返回的唯一游戏窗口对象，
也没有发送游戏输入；进程窗口标题不能替代实际可操作窗口及IME组合 / 候选 / 焦点切换证据。
第471节曾成功枚举应用的结果仍保留，不据本次失败宣称所有工具永久不可用，也不诊断IME功能损坏。

本次手工实例 `manual.stdout.log` 在08:20:43和08:23:21均记录
`Could not open ALC device: default`，随后进入Silent Mode；这是当前实例的实际输出设备失败，
不是沿用旧visual推断。只读 `Win32_SoundDevice` 和MMDevices Audio Render注册表查询均返回0项，
没有取得可用于验收的输出设备；不将该查询扩展为所有可能外部设备的永久不存在证明。
真人音量、失真、声道与空间感仍未验收，等待的用户听测信息尚无回复，不把无回复当作通过或范围排除。

本轮构建、专项、固定输入双版本专服、完整客户端自动验收和103张新图实审均已有证据；
剩余系统IME须取得实际窗口操作记录，真人音频须有可用输出设备及真实听感反馈。
性能优化继续暂缓；真实socket、穷尽第三方或所有动画帧等既有边界没有新增为本次人工门槛。
目前证据不足以关闭这两项，不能宣称总goal完成。

## 475. P4 / P5 / P6：提交推送后窗口恢复错误与断开会话核对

本轮15文件实现 / 验收记录已提交为 `ab3a030d4188dc3f845b778ab1382adea21822bf`
（`P3: 对齐座椅与灭火回调并完成冻结包验收`），并推送至 `origin/master`。
推送后 `git ls-remote origin refs/heads/master` 返回同一完整SHA；新增本节前 `git status --short` 无输出。
这证明该次提交和远端对齐，不表示仍开放的系统IME与真人听测已通过；本节是提交后的独立文档补充。

第474节后再次恢复时，`sky.list_apps()` 已成功返回Java17游戏窗口，ID658194、标题
`GT: New Horizons 2.9.0`，`get_window` 成功。随后 `activate_window` 报
`GetCursorPos failed: 拒绝访问 (0x80070005)`；重新枚举 / 选择后，`get_window_state` 报
`IGraphicsCaptureItemInterop.CreateForMonitor failed`，参数错误 `0x80070057`。
根代理按恢复流程停止，没有取得可用截图或发送游戏输入。此次已取得返回窗口对象，
不沿用第474节“没有取得窗口”的旧阶段状态，但仍无组合、候选选择或焦点切换的实际验收证据。

只读 `query user` / `query session` 实际显示：用户zhou2008在会话1、状态Disc（已断开），
console会话4为Conn且没有用户；Java PID7012及当前PowerShell进程均在SessionId1。
Java仍有上述游戏窗口标题。断开会话为激活 / 捕获失败提供环境线索，未据此断言两个错误的唯一原因，
也未将错误诊断为IME功能损坏或全部原生工具永久不可用。

同期 `Audiosrv` 与 `AudioEndpointBuilder` 均为Running，但 `Win32_SoundDevice` 及MMDevices Audio Render
端点查询各0项；第474节当前手工实例的默认ALC设备失败 / Silent Mode证据仍有效。
服务运行不等同输出设备可用，查询0项也不证明系统永久没有声卡。
已异步请用户重新连接该会话并启用可用音频输出，当前尚无回复；等待不视为通过、取消门槛或范围排除。

下一步在可交互会话恢复后，继续既定三个输入框（铃铛备注、空白名牌、模型切换器预设名）的
真实系统IME组合 / 候选 / 焦点与保存 / 取消检查，并在实际输出设备可用后取得真人音量、失真、声道和空间感反馈。
已有冻结包自动验收与103图实审不因此重跑，性能优化仍暂缓；这两项未完成前goal保持active，不标complete。

## 476. P3 / P5：麻石狐像底座缺面与腿部共面条纹

2026-12-13，按用户截图修正 `ScarecrowRenderer` 的逐面顶点 / UV 顺序。
顶面及底面改为朝外绕序，保留上游上半模型反向坐标定义的朝内外壳，
使腿部共面的内外层在背面剔除下不会同时朝向观察者；着色法线按各轴反向情况同步调整。

JDK `25.0.5.1` 执行以下命令，保留默认配置缓存：

```powershell
.\gradlew.bat -I scripts/maid-scarecrow-facing-smoke.gradle -PscarecrowFacingDir=_work/scarecrow-render-fix spotlessApply build runClient --offline --console=plain
```

`BUILD SUCCESSFUL in 2m 57s`，39 任务（26 执行、13 up-to-date），配置缓存保存。
`_work/scarecrow-render-fix/result.txt` 为 `PASS`，
`logs/fml-client-latest.log` 包含 `MAID_SCARECROW_PLACEMENT_PASS cases=4` 和
`MAID_SCARECROW_FACING_PASS checks=167`，覆盖四向原生放置、碰撞、射线及八份注册渲染网格。
专项新增底座上下法线、双腿内外层相反绕序检查，四张截图均启用 `GL_BACK` 背面剔除。
逐张查看 `screenshots/scarecrow-yaw-0.png`、`scarecrow-yaw-90.png`、
`scarecrow-yaw-180.png`、`scarecrow-yaw-270.png`，底座表面完整，腿部未见截图中的共面条纹。
本次为 Intel UHD Graphics P630 / Angelica 2.2.43 开发客户端受控帧缓冲验收，
实际游玩实例的区块网格画面仍需重新加载修复后的 jar 验证。

## 477. P3 麻石狐像放置、双块同步与水平保护范围

2026-12-13，JDK `25.0.5.1` 执行

```powershell
.\gradlew.bat -I scripts/maid-scarecrow-facing-smoke.gradle -PscarecrowFacingDir=_work/fox-lifecycle-01 spotlessApply build runClient --offline --console=plain
```

`BUILD SUCCESSFUL in 1m 13s`，保留默认配置缓存。`_work/fox-lifecycle-01/result.txt` 为 `PASS`。
`_work/fox-lifecycle-run.log` 包含 `MAID_SCARECROW_LIFECYCLE_PASS`、
`MAID_SCARECROW_PLACEMENT_PASS cases=4` 和 `MAID_SCARECROW_FACING_PASS checks=188`。

- 集成服务端通过原生玩家交互验证生存及创造模式上方受阻时返回失败，手持物、方块及掉落数量不变。
  另查高度上限、上下双向同步、破坏任一半、孤块清理和相邻完整双块保留。
- 直接查询保护索引，覆盖跨高度方形角点、范围外一格、零范围同列、整数最大范围。
  用合成 NBT 验证未加载区块的存储位置可查且不引起加载。退出后解压测试世界的
  `data/touhou_little_maid_scarecrows.dat`，确认仅保存四座下半块，X 为 8、11、14、17，Y 为 90，Z 为 8。
  本次未重启读档或统计妖精自然生成频率。

## 478. P2 三种棋盘、女仆床及庭灯的多方块放置

2026-12-13，JDK 25，以下三个命令均通过完整构建和开发专服专项，保留默认配置缓存。

```powershell
.\gradlew.bat -I scripts/maid-beacon-collision-smoke.gradle -PbeaconCollisionSmokeNativeJdk=true spotlessApply build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-bed-dye-smoke.gradle -PbedDyeSmokeNativeJdk=true spotlessApply build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-board-search-smoke.gradle -PboardSearchSmokeNativeJdk=true -PboardSearchCase=fixed build runServer --offline --console=plain
```

- `_work/multi-bed.log` 记录 `MAID_MULTIBLOCK_PASS blocked=10 adjacentBoards=3 occupied=true orphans=4`。
  通过原生玩家入口分别验证五种方块在生存和创造模式受阻时返回失败、手持栈及 NBT 不变、
  无额外掉落。三种棋盘均在已有棋盘中心西侧两格尝试重叠放置，再在西侧三格正常放置并拆除边块，
  核对原盘九格编号及中心实体身份。另验庭灯高度上限、床头与床脚占用和释放、床色、四种孤块清理。
  原有 `MAID_BED_DYE_PASS cases=21` 染色及采收重放矩阵通过。
- `_work/multi-beacon.log` 记录 `MAID_BEACON_COLLISION_PASS checks=196` 及
  `MAID_BEACON_STORAGE_PASS`，覆盖碰撞、射线、上下半采收、储量及 NBT 读回。
- `_work/multi-board.log` 记录 `MAID_BOARD_SEARCH_PASS cases=8`，使用已注册棋盘任务和原生寻路，
  未运行完整 AI 调度器。三个测试目录的 `result.txt` 均为 `PASS`。

## 479. P2 / P3 棋盘朝向、回合恢复、棋谱与走兵计数

2026-12-13，JDK 25，保留默认配置缓存。

```powershell
.\gradlew.bat -I scripts/maid-board-search-smoke.gradle -PboardSearchSmokeNativeJdk=true -PboardSearchCase=fixed build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-board-result-smoke.gradle -PboardResultDir=_work/board-turn-03 spotlessApply build runClient --offline --console=plain
```

- `_work/board-turn-server.log` 记录 `MAID_BOARD_SEARCH_PASS cases=8`，覆盖三种棋盘的原生寻路。
- 首次客户端未完成登录，停止该测试进程。第二次在重试点击断言失败。测试显式清空玩家当前槽并检查座位与中心方块后，
  `_work/board-turn-run3.log` 记录 `MAID_BOARD_TURN_PASS facing=4 pawn=2 retry=true swing=true export=true reset=2`。
  覆盖国际象棋四向白方与黑方座位、离座拒绝回复、再入座请求和同刻节流、主手挥动、双方非吃子走兵清零、
  两种象棋等待中重置及创造木棍导出五子棋聊天文本且棋局不变。回复由测试直接调用生产处理函数，
  未计时等待客户端搜索回包，未读取系统剪贴板。
- 同次 `MAID_BOARD_RESULT_PASS checks=456 cases=15 languages=2 screenshots=24 nativeTesr=true realS35=true chessChat=6`，
  `_work/board-turn-03/result.txt` 为 `PASS`。

## 480. P2 / P3 五子棋世界坐标、末手、棋子距离与自陷将军提示音

2026-12-19，JDK 25，默认配置缓存。

```powershell
.\gradlew.bat spotlessApply build --offline --console=plain
.\gradlew.bat -I scripts/maid-board-result-smoke.gradle -PboardResultDir=_work/board-align-02 build runClient --offline --console=plain
```

- 完整构建通过。首次客户端在第二种语言的远处棋子检查失败，测试通过 NBT 共享棋盘行数组。
  测试摆子前调用 reset 分配独立数组，并增加近处棋子可见断言。重跑结果为 PASS，见
  `_work/board-align-client2.log` 与 `_work/board-align-02/result.txt`。
- `MAID_GOMOKU_AXES_PASS facing=4 legacy=4 marker=true far=true` 覆盖木棍四向点击、旧档棋子与末手转换、
  再次保存读取不重复旋转，以及真实 TESR 的末手像素、近处棋子和移远 64 格后隐藏。
  未单测恰好 24 格的边界或两种象棋的远景。
- `MAID_BOARD_RESULT_PASS checks=470 cases=15 languages=2 screenshots=24 nativeTesr=true realS35=true chessChat=6`。
  正式 JAR 内的 sounds.json 及 chess_check.ogg 与源注册和音频匹配，FFmpeg 解码通过。
  两种象棋的自陷将军提示音仅核对代码分支与资源，未做实机触发听测。

## 481. P2 / P3 棋盘选盘、残局、野餐库存与渲染

2026-12-19，JDK 25，默认配置缓存，分别执行以下命令。

```powershell
.\gradlew.bat -I scripts/maid-board-search-smoke.gradle -PboardSearchSmokeNativeJdk=true -PboardSearchCase=fixed spotlessApply build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-picnic-placement-smoke.gradle -PpicnicPlacementSmokeNativeJdk=true spotlessApply build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-home-meal-smoke.gradle -PhomeMealSmokeNativeJdk=true -PhomeMealSeed=0 build runServer --offline --console=plain
.\gradlew.bat -I scripts/maid-board-result-smoke.gradle -PboardResultDir=_work/board-picnic-align spotlessApply build runClient --offline --console=plain
```

- `_work/align-picnic.log` 中 20 个场景通过。新增 Shift 拒绝木棍、接受苹果并核对 NBT，
  中心与外围爆炸、禁止掉落。检查 25 格均不实现 IInventory，四个对角座位占满后无空位，
  拆垫立即清除座椅。未实际搭建漏斗或载入有外围库存的旧档。
- `_work/align-home.log` 中 `MAID_HOME_MEAL_PASS checks=5222 eatEvents=13`，含首个野餐座位实际骑乘坐标。
- `_work/align-client.log` 中 `MAID_BOARD_RESULT_PASS checks=603 cases=15 languages=2 screenshots=24`。
  检查国际象棋四、六字段 FEN 和拒绝五字段、黑先，重复与限着同时成立时存档及 S35 只有限着。
  `MAID_PICNIC_RENDER_PASS` 比较四向空盘、1 和 64 个苹果的像素变化，检查手持两种视角和掉落物可见。
  未逐像素对照上游，未听测音源位置，未实测展示框、中国象棋同时和棋条件或四名女仆同时进食。
  `_work/board-picnic-align/result.txt` 为 PASS，Gradle 退出码 0。日志末尾出现
  `Exception in thread "Client Shutdown Thread"`，无后续堆栈，未定位原因。
- `_work/align-board-search2.log` 中 13 个场景通过，但与家庭用餐并行构建时
  `checkstyleMain` 转换 XML 报“前言中不允许有内容”。单独重跑构建成功，见 `_work/align-board-final.log`。
  13 个场景再次通过，包括按中心距离选择空盘、五子棋四向实际入座及 2 格边界。

## 482. P2 扫帚碰撞、登座与提示

JDK 25，使用默认配置缓存。

```powershell
.\gradlew.bat -I scripts/maid-broom-name-smoke.gradle spotlessApply build runClient --offline --console=plain
```

`_work/broom-align.log` 记录 `MAID_BROOM_NAME_PASS checks=55`，构建成功，退出码 0。
`_work/maid-broom-name-smoke/run-1797676457477/result.txt` 为 PASS。
验证世界碰撞查询、低顶登座、女仆座高、单乘通过和双乘受阻、驾驶时不可选取、
单行灰色说明及既有放置、名称和渲染用例。未手测改键提示、组合键、失焦和鼠标捕获，
未单独测量阴影。退出末尾再次出现 `Exception in thread "Client Shutdown Thread"`，无后续堆栈。

## 483. P2 魂符归属与释放

JDK 25，使用默认配置缓存。

```powershell
.\gradlew.bat -I scripts/maid-stored-motion-smoke.gradle spotlessApply build runServer --offline --console=plain
```

首次专服断言通过，但 `:runServer` 的 doFirst 捕获 DefaultProject，Gradle 报
`cannot serialize object of type 'org.gradle.api.internal.project.DefaultProject'`。
将项目路径解析移到配置阶段，运行时仍生成新目录。重跑和复用缓存均通过，
见 `_work/slab-final.log`、`_work/slab-reuse.log`，世界目录分别为
`run-1797678745755` 和 `run-1797678793270`。
7 个场景共 111 项断言。魂符在实际收回并等待 20 tick 后拒绝缺失、空白和他人的主人字段，
原主可正常释放。初始魂符拒绝他人锁定，全零 UUID 可用。未实测客户端提示颜色和显示名称。

## 484. P2 相机瞄准与遮挡

JDK 25，使用默认配置缓存。

```powershell
.\gradlew.bat -I scripts/maid-stored-motion-smoke.gradle -I scripts/maid-client-smoke.gradle spotlessApply build runServer runClient --offline --console=plain
```

首轮负 X、负 Z 对角线单方块遮挡失败，加入反向视线判定后保留原例和正面遮挡例。
客户端等待真实区块加载，按实际眼位瞄准，并在移除测试实体前检查存活。
`_work/camera-final4.log` 记录专服 7 场景、116 项断言通过，包括背向右击、正面和对角线
遮挡、移除遮挡后距离平方 72 的目标、取消掉落与重试。客户端相机预测和胶片网络粒子
各 20 个，visual 通过。未单独跑专服日程回滚和子类专项，未实测多个候选的顺序。
Gradle 构建成功，退出码 0。日志末尾仍有无堆栈的 Client Shutdown Thread 异常。

## 485. P2 方块抗性、任务条件与射击结算

JDK 25，默认配置缓存。首次扩充测试时，Java 8 的 `--release` 无法读取
`IMaidTask.Condition` 的基类 `java.lang.Record`。专项默认改用 Java 17 API 编译。

```powershell
.\gradlew.bat -I scripts/maid-entity-task-range-smoke.gradle build runServer --offline --console=plain
```

`_work/aligned-tasks.log` 记录 39 个场景通过。通过 Forge 抗性接口读取 16 种注册方块，
覆盖共用 BlockJoy 的三个子类及两种按硬度推导抗性的方块。验证主副手灭火器、无弓有箭、
主手弓配副手箭、取消箭实体并替换箭栈、取消弹幕并替换即将损坏的御币，以及清空近邻
记忆后不发射。没有通过实际爆炸范围推算抗性。

## 486. P2 照片放置与相机回归

```powershell
.\gradlew.bat -I scripts/maid-stored-motion-smoke.gradle -I scripts/maid-client-smoke.gradle spotlessApply build runServer runClient --offline --console=plain
```

`_work/aligned-photo.log` 记录专服 7 场景、122 项断言通过，包含空玩家、非顶面拒绝及有效
照片释放。客户端验证有效照片预测扣除一张、相机预测和胶片网络粒子各 20 个，visual 通过。
未对睡眠目标快门、凿子及扫帚音源做听测。

## 487. P2 / P5 物品提示

复用第 486 节命令。`_work/aligned-tooltips.log` 中专服 7 场景、122 项断言再次通过。
客户端 `MAID_ITEM_TOOLTIPS_PASS` 覆盖坐垫普通提示第三行翻译、无标签流体背包、
2500 mB 水的用量显示及罗盘四行颜色和分隔行。未模拟高级提示下按住 Shift。
visual 通过，Gradle 构建成功并以 0 退出。日志末尾再次出现无堆栈的 Client Shutdown Thread 异常。

## 488. 移植边界回归

本轮基于 3c837545 工作区，JDK 25，使用隔离的 Forge 开发世界。没有启动完整 GTNH。原清单 44 项逐条备注在 [移植待办](PORTING_TODO.md) 顶部和原整包、听测、输入法条目。测试控制器位于 src/smoke，未打进正式包。

```sh
./gradlew --offline spotlessJavaApply build
./gradlew --offline -I scripts/maid-port-boundary-smoke.gradle runServer
./gradlew --offline -I scripts/maid-native-completion-smoke.gradle runServer
./gradlew --offline -I scripts/maid-altar-reborn-smoke.gradle runServer
./gradlew --offline -I scripts/maid-molang-common-query-smoke.gradle runClient
./gradlew --offline -I scripts/maid-model-parity-smoke.gradle -PclientParityNativeJdk=true runClient
./gradlew --offline -I scripts/maid-garage-kit-render-smoke.gradle -PclientParityNativeJdk=true runClient
./gradlew --offline -I scripts/maid-sound-alignment-smoke.gradle -PsoundNativeVorbis=true runClient
python3 scripts/check-maid-sounds.py --output _work/sound-check.json
```

- 构建成功，正式 jar 通过 unzip -tq。Gradle test 无测试源。port-boundary 最终 372 项，包含 100 组随机序列、100 轮单槽与满箱、箱型注册、任务数据两次快照、260 槽墓碑及旧槽号、扫帚重载后双候选、拒绝死亡与击杀回读。门闸和床直接调用导航、候选方法，跟随目标用受控实体，农务通过路径终点及距离方法验证。没有模拟整段自然行走。
- native-completion 386 项，altar-reborn 130 项。初次执行上方两个 runServer 命令在配置缓存写入时报告 `Task :runServer ... cannot serialize object of type 'org.gradle.api.internal.project.DefaultProject', a subtype of 'org.gradle.api.Project', as these are not supported with the configuration cache.` 仅这两条命令追加过 `--no-configuration-cache` 排查。将目录解析移到配置阶段，并让 native-completion 从独立控制器 jar 加载，解决散装 class 路径触发的 `native checks loaded with standalone controller` 断言。两个脚本均已恢复默认配置缓存并通过。
- 其他服务端日志按脚本名保存在本地 _work 下。protection-response 147 项，arrow-protection 15 例，arrow-pickup 101 项，climb-fall 955 项，passive-healing 111 项，fairy-combat 216 项，switcher-redstone 358 项，rideable-config 103 项，task-page 70 项，board-search 14 例。hand-lifecycle 58 例 3815 项，home-meal 5225 项。farm-lifecycle、farm-placement、farm-survival 分别 7、16、16 例，torch-request 8 例。农务沿用已接受放置尝试的挥手语义，地狱用例降至有效世界高度内。火把、农务等脚本遇到 Java 8 无法读取 java.lang.Record 时使用脚本自带 NativeJdk 属性。
- 模型索引 254 个，model-parity 108 项，garage-kit-render 3891 项，含 NEI 508 帧。Winefox Matured 的 2048×2048 贴图原先读回零像素，文件和内存贴图分行上传后原断言通过。statue-transform 253 项，含四向像素对比。
- overlay.log 中 MoLang 服务端 82 项、客户端 165 项，实际 OpenGL 查询主手三圈和标签共 152 个图元，无线 IO 同维绘制、异维及清空后零图元。offhand=false，未加载 Backhand。图元计数不验证文字内容或颜色。
- FFmpeg 缺 libvorbis 时，soundNativeVorbis 属性只让 Vorbis 夹具改用内置双声道编码器。临时脚本 316 项，正式脚本复跑 307 项，均通过，计数随播放帧数变化。音频离线检查覆盖 73 事件、1808 次引用和 448 个文件。实际声音消息跨端、音包覆盖、试听入口和流式解码通过，listeningTest=NOT_PERFORMED。未操作系统 IME。
- 补跑 joy-player-transfer 30 场景 256 项、maid-picnic-placement 20 场景、fox-scroll 服务端 87 项通过。卷轴脚本本地副本仅增加回环地址绑定。未找到 altar-entity 所需 industrialcraft-2-2.2.828-experimental.jar，未跑扩展配方控制器。
- `./gradlew --offline -I scripts/patchouli-ui-alignment-smoke.gradle runClient` 通过 551 项。中英文均实际打开本地模型包说明及世界生成章节，检查妖精展示，点击到祭坛第四个跨页并检查雷击配方注册和可见像素。按第 179 节保留本地包工作流。

## 489. 交互、距离与选框

基于 ecf41b76，对照 docs/UPSTREAM.md 指定的 8a3ac5e9。macOS，JDK 25。Blowdryer 在离线模式下载格式脚本超时，仓库自带 gtnhShared 使用未缓存的 ktlint 1.7.1。测试时临时使用 GTNewHorizons/ExampleMod1.7.10 标签 0.2.2（71cdb85b）的 gtnhShared，执行 `./gradlew --offline -Pgtnh.settings.blowdryerTag=LOCAL spotlessJavaApply build`，退出后恢复目录。配置缓存保持开启。正式 jar 通过 unzip -tq，Gradle test 无测试源。

精简实例沿用上述离线和 LOCAL 选项，使用 `-I scripts/maid-<名称>-smoke.gradle runServer`。farm 系列、bed-landing、home-meal、board-search、switcher-redstone、home-range、task-page、torch-request 和 no-ai 使用各脚本的 NativeJdk 参数。日志在本地 _work/align-*.log。

- port-boundary 381 项。农作、草、雪在 0.999、1、1.001、2.5 格和竖直边界、部分路径检查。床和电脑检查正好两格、略小于两格和脚部偏移。bed-landing 150 项，home-meal 5225 项，home-range 15 例。保留封闭近床时尝试可达远床。
- farm-lifecycle 7 例、placement 16 例、survival 16 例、fortune 16 例、seed 12 例、overflow 24 例。操作夹具向目标靠近至水平偏移 0.84 格，垂直差 0.5 格。torch-request 8 例。手动控制位置和 tick，未覆盖自然行走全程。
- native-completion 398 项。原生玩家交互包含潜行时的相机、铃、乘坐、罗盘、背包、起身返家记忆、无关物品触发上限提示和好感度升降时的锁槽处理。task-page 70 项。no-ai 通过 396 次原生更新，使用 -PnoAiShieldJar 指向 Battlegear 2 1.6.8-backhand，实测被动盾牌持续 8 tick。
- board-search 15 例，含内置棋谱及四朝向从左上角拆除、四个孤立角块的高度。未测回退旧版读取新元数据。
- switcher-redstone 358 项，altar-reborn 130 项。altar-entity 使用 -PaltarIc2Jar 指向 IC2 2.2.828 experimental，仅提取 API。脚本本地副本仅将服务端绑定到 127.0.0.1。实际 CraftTweaker 3.4.8 解析、重载、扩展实体、取消生成、碰撞和占位物通过。空胶片不生成女仆，纸箱第一次释放被拒仍关闭，重试成功后再次交互不会重复生成。

客户端使用 runClient。backpack-extension 加 `-PwithAngelica=false -PbackpackMode=ui-switcher -PbackpackSmokeNativeJdk=true`。首次在第 8 阶段等待旧模型短 ID 超时，按 MaidSkins.resolve 修正实体及捕获值预期，保留短 ID 输入。复跑 484 项、7 个包、6 张截图通过。broom-name 55 项通过，含载人碰撞与射线。molang-common-query 加 `-PmolangCommonQueryBackhand=true`，服务端 82 项、客户端 170 项，实际 Backhand 1.8.18 副手可用，罗盘主副手各 152 个图元，异维和清空后不绘制。只计图元，未验证文本与颜色。未执行完整整合包验收、真人听测或系统输入法验收。

## 490. 调度与跨版本读档

以 f1475f07 加工作区改动对照上游 8a3ac5e9。沿用第 489 节 JDK 25 和本地锁定脚本，执行 `./gradlew --offline -Pgtnh.settings.blowdryerTag=LOCAL spotlessJavaApply build` 通过。以下均为隔离环境，未加载整个 GTNH。

- port-boundary 868 项。固定种子下棋局与灭火各跑 240 tick 原生任务选择器，另测原版与派生苦力怕、无效旧钩、信标容器经 ICrafting 回调模拟有符号短整数同步。board-search 15 场景、extinguish-local 20 场景通过。
- no-ai 使用 Battlegear 1.6.8 Backhand 铁盾，持斧攻击禁盾通过。WorldServer 原生更新中，第 1 tick 选中八格外的小麦，清路后第 7 tick 重选，第 27 tick 收割并补种，第 28 tick 空扫。切换火把后旧农作目标移除。夜间撤萤石后截止点 263，放置 276、285。时间是一次运行的观测值，重扫存在随机性。
- home-range 原 15 场景通过。夜班转全天、全天转白班和自然转入空闲均验证原生路径与头部转向，骑船或坐 EntitySit 时不启动返家。已有中心路径时保留路径，清路后验证落脚高度 79、80、81。两名女仆同时选床，水平两格不入床，靠近后只有首位占用，受伤解除占用。手动换班直接调用实体方法。
- swim 通过末地高度回退和封闭上浮，land-path 通过。task-page 76 项含 8 格提交边界、离开后拒绝与非法音包名。fox-scroll 回环副本 94 项含移动、换维、残留索引阻止释放和清理后重试。
- bed-render 使用 runClient 和 `-PwithAngelica=false`，1487 项含 28 个视锥用例。祭坛四向检查 GL 矩阵，娱乐方块检查视锥与渲染盒相交，像素断言仅覆盖床。

跨版本重跑用 `-I scripts/maid-save-smoke.gradle -PsaveDir=_work/round-save-03 -PsaveWriterJar=build/libs/touhou_little_maid-3c83754-master+3c83754592-dirty-dev.jar`，分别加 `-PsavePhase=write runServer` 和 `-PsavePhase=read runServer`。新测试应另选空目录。两阶段类加载日志确认 EntityMaid 分别来自 3c83754 和 f1475f0 工作区 dev 包。save-current、save-legacy 两名女仆重启后 UUID、主人、位置、装备、经验和任务等通过。仅覆盖生成的测试世界。

## 491. 区块重载与跨端同步

对照上游 8a3ac5e9。JDK 25 离线构建沿用第 489 节本地格式脚本。专项命令在相同 Gradle 选项下运行。

- `-I scripts/maid-gecko-action-animation-smoke.gradle maidGeckoActionAnimationSmoke`。25 项，含额外渲染不执行指令、调度恢复后按序补执行、同 tick 去重、挥手重播从零开始，以及循环末尾补齐后再执行零帧。使用真实控制器及记录执行次序的 IValue。
- `-PwithAngelica=false -I scripts/maid-pickup-sync-smoke.gradle runClient`。实际窗口模式 0 Hz、桌面 60 Hz，限速器接受首帧和完整间隔，跳过半间隔。集成客户端与服务端通过跟踪实体和实际消息交换验证。客户端先看到带自定义名称的 3 个苹果，服务端只剩一个可叠加位置，拾取后槽位 63 → 64，原掉落实体在客户端仍为同一 ID，余 2 个且名称保留。ItemResultPost 只触发一次，数量 1，名称相同，回调内语音计数已从 5 降至 4。扫帚双向过期 ID 不开界面，空座打开 GuiInventory，自家女仆登乘后打开 GuiMaid。
- `-I scripts/maid-world-smoke.gradle -PworldSmokeNativeJdk=true -PworldSmokeDir=<空目录> runServer`。另用不同目录加 `-PvillageJar=<VillageNames-4.5.21-GTNH.jar>`。手动发送 UnWatch 并执行 START 队列，使用真实 PlayerManager、Forge 强制加载票和乘客。重观察、强制加载或载客均阻止救援，解除后转移到主人所在的已观察区块并更新索引。
- 主世界主人在下界目标加载和卸载后分别使用女仆铃，均得维度 −1 和坐标 (−1026, 80, 40)。卸载后仅定位不加载区块。Hodgepodge 2.7.206 对新地形可保护 600 tick，测试等待真实卸载。重载前等待 Anvil 写盘完成，关闭隐式加载，验证非主人拒绝、主人按 UUID 显式加载和重复查询只有一个实体。等待写盘仅用于测试，不在游戏线程添加等待。
- 宝箱调用原生生成入口，普通抽取设为 0 以隔离追加奖励。每池满箱 1 次、仅剩单槽 255 次，验证不覆盖已有物品。六个基础池和两个 VillageNames 池均出现额外物品，图书馆与制图师均验证残局数据。固定随机值触发原生奖励箱和下界要塞走廊，检查独立 P 点、背包及 9、4、3 桶熔岩和空结果。发射器每组 512 次，检查 P 点堆叠 1–2。未统计自然世界生成频率。

两组新世界均通过。基础环境和 VillageNames 环境发射器分别为 167/512、173/512。村庄神庙和制图师单槽奖励分别为 101/255、255/255。另复跑 fox-scroll 服务端 94 项，覆盖 12 维度和两种编解码。早期直接在卸载后立即读取时一次出现 indexed reload 失败，另一次成功。最终测试显式等待异步写盘结束，只证明存盘完成后的重载，未确认写盘期间的并发读取。未执行全整合包自然生成验收。

## 492. 异步写盘与家园行为

沿用第 489 节本地格式脚本，JDK 25 执行 `./gradlew --offline -Pgtnh.settings.blowdryerTag=LOCAL spotlessJavaApply build` 通过。以下专项沿用相同离线参数。

- `-I scripts/maid-world-smoke.gradle -PworldSmokeNativeJdk=true -PworldSmokeDir=<空目录> runServer` 通过。第 491 节的真实卸载改为逐 tick 检查目标区块写入状态，取消全局 waitForFinish。另建下界区块 (−200, 2)，在测试中持有对应 RegionFile 的锁，调用原生 Anvil 保存含女仆的区块。确认写线程已出队但尚未提交时，查询不加载旧区块，hasLiveMaid 仍阻止释放，另一只已加载女仆仍可定位。放锁后重新查询成功，返回从磁盘恢复的实体，重复解析得到同一实例。标记 MAID_CONCURRENT_WRITE_PASS 和 MAID_BELL_RELOAD_PASS。未模拟磁盘写入失败或替换 Anvil 的第三方加载器。
- 本地 fox-scroll 服务端脚本 `-I _work/fox.gradle -PfoxSmokeNativeJdk=true runServer` 通过 94 项，覆盖 12 维度和两种编解码。
- `-I scripts/maid-home-range-smoke.gradle -PhomeRangeSmokeNativeJdk=true runServer` 通过原有 15 个范围场景及新增断言。用原生寻路选择开放远床，再将女仆移至床边验证占用。受击后进入恐慌，无敌情目标时不启动逃跑。无敌帧拒绝等量伤害时不刷新，更高伤害刷新，100 次大脑更新后退出。三个楼层分别通过 WorldManager 记录传送起点、终点的声音名称、顺序、坐标、音量和音高，仅验证事件。

## 493. 导航、成就与拾取边界

沿用第 489 节的 JDK 25 和本地格式脚本，使用 `./gradlew --offline -Pgtnh.settings.blowdryerTag=LOCAL`，每次专项使用隔离目录。

- `-I scripts/maid-mending-smoke.gradle -PmaidMendingSmokeNativeJdk=true runServer` 分别不加可选依赖和加 `-PmaidMendingEtfJar=<etfuturum-2.6.65-GTNH.jar>` 通过。实际附魔物品通过 Forge 事件设置倍率，5 点经验乘 1.5 修复 7 耐久并留下 2 点经验，20 P 点折算 5 经验乘 3 修复 15 耐久，不扣已有经验。零倍率不修，负数、NaN 和正无穷保留默认倍率。无 Et Futurum 时走原有回退。
- 同一 Et Futurum 环境下，分别装备不死图腾、绀珠之药。调用 canPreventDeath 和 onDeath，空伤害源、虚空及带创造伤害标志的自定义源均不生效且保留物品和生命。仅带绕甲和绝对伤害标志的自定义源触发复活。图腾消耗且生命变为 1，药恢复满血。该用例验证回调，不覆盖所有模组的伤害实现。
- `-I scripts/joy-player-transfer-smoke.gradle runServer` 通过 30 个既有交互场景和新增奖励断言，共 294 项检查。键盘、书架、电脑分别由其他实体占座再让座。抢座失败不发奖，主人在三次成功登座后合计只获得一次成就和 50 经验。
- `-PwithAngelica=false -I scripts/maid-client-smoke.gradle -PclientSmokeNativeJdk=true -PclientMode=alignment runClient` 通过。四向原版随机放置的画作均为 32×48，NBT 的 Motive 与 S10PacketSpawnPainting 解码标题均为 tlm_wine_fox。客户端收到四幅画，贴图重载、原版画作对照和生存掉落通过。另跑 visual 模式通过，画作断言仅在 alignment 模式执行。
- `spotlessJavaApply build` 和 `-I scripts/maid-climb-fall-smoke.gradle -PclimbFallSmokeNativeJdk=true runServer` 通过。11 个场景共 1737 项检查，使用真实世界、导航路径、实体更新与 LivingJumpEvent。修复前梯口最高到 Y=87.26 后滑回梯底，修复后从 Y=80 爬至 Y=88，沿 Z 方向移动 3 格并安全落地。旧版对脚底 Y 加 0.5 后取整，曾把下半砖和后方栅栏顶视作同高，实体卡在 Z=26.075。修正移动节点高度后，以下四个封闭走廊场景通过。

| 地形 | 跳跃事件 | 脚底最高 Y | 结果 |
| --- | ---: | ---: | --- |
| 下半砖 | 0 | 80.50 | 直接迈过 |
| 上半砖 | 1 | 81.25 | 跳过 |
| 平地栅栏 | 0 | 80.00 | 无完整路径，观察 60 tick 未越过 |
| 下半砖接栅栏 | 1 | 81.75 | 从半砖跳过栅栏，在另一侧落地 |

修复后复跑 `-I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true runServer` 和 `-I scripts/maid-swim-smoke.gradle -PswimSmokeNativeJdk=true runServer` 均通过。陆地 43 项 PASS，游泳 seed=0 在 75 tick 内完成，最低空气值 6，最终生命值 20。

## 494. 卷轴追踪与物品冷却

基于 82cee2c8，使用 JDK 25。以下两条命令通过，均保留配置缓存。

```sh
./gradlew --offline spotlessJavaApply build
./gradlew --offline -PwithAngelica=false -I scripts/maid-fox-scroll-smoke.gradle -PfoxSmokeNativeJdk=true runServer runClient
```

- 专用服 96 项检查通过，覆盖请求编号往返、首次打开不带编号、主人校验和分页。集成服 89 项检查通过。
- 客户端 316 项检查通过，生成 5 张卷轴截图。通过实际网络请求翻页、切换维度和追踪，在空列表点击刷新后立即关闭并等待 20 tick，界面保持关闭。另在客户端世界直接调用物品方法，检查已绑定仆人铃和号角松手后不能立即再次起手，平板收起后冷却截止时间为当前时间加 20 tick，立即释放返回 false。未模拟高延迟下的两端时钟偏差。
- 本地临时 Java 夹具提取 ScrollRenderEvent 的距离和位移表达式，目标 (0, 64, 0)，渲染原点 (1.25, 63, -2)，视距 3 区块。沿 X 正负两侧各测 4.999、5、5.5、48、100 格，10 例通过。仅 4.999 格隐藏，100 格时标签仍为 100 m，绘制位置距玩家 48 格。箭头缩放按源码核对，未做像素比对。

## 495. 初始智能平板数量限制

基于 43dcf475，JDK 25 复跑[第 494 节](#494-卷轴追踪与物品冷却)的两条命令，构建、专服 96 项、集成服 89 项、客户端 228 项通过，生成 5 张卷轴截图。客户端计数含逐 tick 超时检查，随运行时间变化。

MaidUiFoxSmoke 在集成服将累计数量设为上限减一，客户端收到后确认还可新增。服务端调用 recordAcquisition 用掉最后一个名额，客户端再次收到数量后直接调用初始平板 onItemUse，确认生存模式返回 false 且未写入空平板冷却，切换创造模式后返回 true。未单独计数粒子，未模拟高延迟、跨维度或在线修改配置。

## 496. 物品冷却同步与仆人铃高亮

基于 43dcf475，JDK 25，冷却同步与高亮分别执行 `./gradlew --offline spotlessJavaApply build`，两次通过。再执行 `./gradlew --offline -PwithAngelica=false -I scripts/maid-fox-scroll-smoke.gradle -PfoxSmokeNativeJdk=true runServer runClient`，专服 96 项、集成服 89 项、客户端 616 项通过，6 张截图。客户端检查次数含逐 tick 超时判断。

- 集成服直接启动和提前清除相机冷却，客户端验证两次状态。该测试使用 200 tick 以留出界面操作时间，正常拍照为 20 tick。另测号角与铃客户端预判、平板收起后立即释放、初始平板数量限制。第 494、495 节引用的旧冷却 NBT 断言已换成临时计时状态检查。
- 集成服创建关闭 AI 的自有女仆，调用仆人铃松手逻辑，召回后移到玩家前方 5 格处并在中间放置石墙。服务端逐 tick 验证前 199 tick 高亮，第 200 tick 关闭。客户端验证视线受阻且高亮同步，随后等待高亮和号角冷却消失。人工查看 `ui-bell-occluded.png`，墙面可见金色四角标记，快捷栏第一格可见号角冷却遮罩。
- 未覆盖高延迟多人环境、Angelica、替换快捷栏的模组或跨维度切换时的冷却显示。

## 497. 界面换班与渲染边界

基于 1d5b1512，macOS、JDK 25，以下精简环境专项均构建通过。日志在本地 `_work/eight/` 的 gui.log、query.log 和 bed.log。

```sh
./gradlew --offline -I scripts/maid-task-page-smoke.gradle -PtaskPageSmokeNativeJdk=true -I scripts/maid-gui-event-smoke.gradle -PwithAngelica=false spotlessJavaApply build runServer runClient
./gradlew --offline -I scripts/maid-port-boundary-smoke.gradle -I scripts/maid-molang-common-query-smoke.gradle -PwithAngelica=false spotlessJavaApply build runServer runClient
./gradlew --offline -I scripts/maid-bed-render-smoke.gradle -PwithAngelica=false build runClient
```

- task-page 87 项。服务端保留同一条未走完的路径，分别开关拾取和骑乘。关闭旧容器不刷新，关闭当前任务配置容器重建工作目标并保留大脑对象。蛋糕选点后禁用 mobGriefing，拒绝放置且不扣物，恢复规则后放置并扣一件。
- gui-event 在客户端实际点击两次日程按钮。家园模式下女仆保持坐姿，集成服先在 13000 tick 接收夜班转全天，清掉返家记忆并调至 1000 tick，再接收全天转白班。两次均检查 WORK 返家请求。此处用客户端创建的界面验证发包，行走和注视由 home-range 独立验证。该专项使用 `-PhomeRangeSmokeNativeJdk=true` 通过 15 例，默认 release 8 无法读取 Record。gui-pause 42 项，rideable-config 103 项，chair-pets 145 项，extinguish-local 20 例通过。
- port-boundary 872 项，含信标降容同步、座高、钓钩替换、负损耗和消息往返。另确认妖精环境、受伤、死亡使用旧版蝙蝠声音，雕像和手办用砂砾声音替代泥巴。只核对声音标识和方块属性。
- MoLang 生产解析器服务端 82 项、客户端 168 项。distance_from_camera 按渲染原点插值并加 ActiveRenderInfo 的反投影偏移。测试临时设置三组偏移并恢复，未模拟实际镜头碰撞。旧版取近裁剪面中心，与现代相机光心存在小偏差。
- bed-render 1523 项。28 个原生视锥场景检查雕像、祭坛、野餐垫、电脑、键盘和书架的渲染盒相交。床另有遮挡和像素断言。祭坛四向矩阵见第 490 节。

## 498. GTNH 整包跨版本存档与载具

macOS、JDK 25、本地 GTNH 2.9.0 客户端副本，FML 报告加载 326 个模组，含测试控制器。只在隔离实例中使用新建的平坦世界 BoundaryClean。测试控制器会修改玩家背包和周围方块。

1. 用 `./gradlew --offline -I scripts/maid-pack-boundary-smoke.gradle spotlessJavaApply build packageMaidPackBoundarySmoke` 编译并重混淆控制器。把 `_work/pack-boundary/tlm-check.jar` 和旧版正式包放入空白测试实例的 mods，启动参数加 `-Dtlm.phase=write`。
2. 等待日志出现 `PACK_BOUNDARY_PASS write` 和集成服保存退出。保留一份原始测试世界，每次读取使用它的新副本。保持玩家身份不变，替换为当前正式包，改用 `-Dtlm.phase=read`。必须检查日志里的阶段 PASS 和正常退出，单凭退出码无法判断断言是否通过。
3. 旧包 43dcf475 工作区 SHA-256 为 `1535002a11fd0ffa95552b79679715a0ba65be5e89378d4b043f98a0319240bf`，当前 1d5b1512 工作区为 `b6358f9855c5a26ded02509ce93053f9f55d379df10221e1d370f10f62a3b493`。本地日志在 `_work/eight/`。

首次启动误用 Guava 15，改用实例清单的 17。首次写入时声音观察器重复跟踪实体，退出保存异常，弃用该世界。观察器改为空实现实体跟踪回调，客户端先断开并等待集成服停止，再关窗口。write2.log 通过生成高度、40 tick 后高度、无重力坐垫及两次 dig.cloth 事件检查。

read.log 与 read2.log 分别在空手冲刺和空手回收时失败。检查整包 battlegear2-1.6.8-backhand 的 BattlemodeHookContainerClass.attackEntity，生存空手距离上限为 4.5 − 2.2 格，测试载具距离为 3 格。改为持铁剑，保留距离和原有速度断言。read2.log 确认坐垫和扫帚受击后冲刺结束、三轴速度仍为零。直接调用雷击回调，隔离火方块影响。另通过坐垫回收、最后一发灭火剂、近战和弹幕御币破损、原生寻路和辅助座位跨端同步。该轮在回收扫帚前已用尽手中御币。

修复测试控制器的收尾顺序后，以 `old-world` 新副本执行 `read6.log`。客户端实际瞄准测试黏土并发送 1.7.10 方块使用包，服务器确认黏土转为雕像、最后一点凿子耐久耗尽且手持栈清空，日志出现 `PACK_CHISEL_PASS`；随后座位同步、扫帚回收掉落、相机最后一点耐久依次通过，最终出现 `PACK_BOUNDARY_PASS read` 并正常退出。此前 `read5.log` 没有凿子 marker，不能作为该用例通过证据。启动日志另有 AE2 CSV Export 后台线程 NPE，整包客户端继续启动且上述服务端断言完整通过。

## 499. 通用寻路与食物规则

macOS、JDK 25、精简独立服务端。脚本仅在隔离世界写入测试配置。两条命令均通过完整构建和服务端断言。

- `./gradlew --offline -I scripts/maid-land-path-smoke.gradle -PmaidLandPathSmokeNativeJdk=true spotlessApply build runServer`
  共 47 项 PASS。以羊毛元数据测试通配与覆盖、禁行、减速、高温、黏性地面跨步限制、
  食物 BFS 和路径平滑。非法元数据 16 被跳过，后续规则生效。
- `./gradlew --offline -I scripts/maid-meal-remainder-smoke.gradle -PmealRemainderDir=_work/maid-meal-remainder-smoke/rules-final-01 spotlessApply build runServer`
  共 80 例、3444 项检查、2560 次实体更新。复跑请换一个未使用的目录。
  用面包、蘑菇煲和测试模组食物验证多效果、瞬时治疗、移除效果、概率 0 与 1、
  错误元数据不匹配、NaN 跳过、独立 NBT 副本、原生效果、进食中断及容器返还。

两项回归均未连接真人客户端，未运行完整 GTNH 整合包。正式包与 API 包均已核对新规则类。

## 500. 匠魂近战可选兼容

使用 JDK 25，将 GTNH 2.9.0 的 Mantle 和 TConstruct 两个发布包放在本地 `_work/`。
脚本仅为本次测试服反混淆并加载这两个包。先跑原版武器，再跑匠魂武器。

```powershell
.\gradlew.bat -I scripts/maid-melee-smoke.gradle runServer
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeTConstruct=true '-PcompatJars=_work/Mantle-0.5.4.jar;_work/TConstruct-1.14.123-GTNH.jar' runServer
```

匠魂用例通过 ToolBuilder 组装铁制阔剑、长剑、西洋剑和劈刀。对无甲牛的单次伤害
分别为 7、7、4 和 12。测试将铁制部件自带的 `Unbreaking` 设为 0，排除随机免耗后
验证命中消耗 1 耐久，无敌帧内被拒绝的攻击不扣耐久。
另检查损坏标记开关和阔剑的 Fiery 强化。两组均让女仆运行 650 tick 的近战 AI，
分别用原版铁剑和匠魂阔剑攻击固定僵尸。未覆盖完整整合包、真人联机及玩家专用招式。

### Iguana Tweaks 工具升级

在上述测试服中额外加载 GTNH 2.9.0 的 IguanaTweaksTConstruct，使用隔离目录生成的默认配置。

```powershell
.\gradlew.bat -I scripts/maid-melee-smoke.gradle -PmeleeIguana=true -PmeleeTConstruct=true '-PcompatJars=_work/Mantle-0.5.4.jar;_work/TConstruct-1.14.123-GTNH.jar;_work/IguanaTweaksTConstruct-2.7.15.jar' spotlessApply runServer
```

`MAID_IGUANA_PASS` 验证无主人不加经验、击杀剩余 4 点生命的牛获得 2 点工具经验、
距下一级 1 点经验时攻击僵尸触发原生升级、目标拒绝伤害不加经验、女仆 NBT 重载后武器一致。
测试用 Forge FakePlayer 代替主人，攻击者仍是女仆。升级可能提高下一击伤害，
所以拒绝伤害的用例使用显式返回 false 的目标。

调用农务 AI 的收获入口验证手斧收南瓜、鹤嘴锄收小麦各加 1 点，空收获不加经验，
铲雪消耗 1 耐久且经验不变。直接传入原木、铁矿石测试预留接口，分别加 1、2 点。
未新增采矿或伐木任务。650 tick 阔剑 AI 测试命中 45 次。

## 501. Immersive Melodies 可选联动

2027-01-02 在 JDK 25 上分别构建两端。以下测试使用本地临时脚本，脚本及运行目录均不随仓库分发。

- 单独安装 IM 时，专用服确认未加载 TLM，僵尸主手持钢琴开始演奏，换铁剑后停止。
  日志位于 `_work/im-alone/run-1798874908531/`。单独安装 TLM 时，原有 `maid-attack-speed-smoke.gradle` 通过。
- 两端同时安装时，专用服通过六项换装检查及主、副手各一次入睡与唤醒检查。
  睡眠期间连续调用 40 次生物更新，自动演奏和显式播放均未启动，醒来使用原物品和原曲目。
- 双客户端使用 `scripts/run-maid-sync-smoke.ps1` 的本地变体，监听回环地址。
  首次同时登录时 Forge 的 `HandshakeCompletionHandler` 报 `dispatcher` 为空，旁观者断开。
  错开登录后 `_work/maid-sync-smoke/20270102-153348/` 中服务端和两个客户端均写入 PASS 并正常退出。
  两端用同一实体 ID 验证主手铁剑搭配副手钢琴、主手长笛优先、清空双手停止播放。
  旁观者断开后重新装备副手钢琴，重连时读取到 3450 ms 的播放进度。
  检查覆盖客户端 Voice 和动画查询数据，未人工听音或检查模型姿势。

临时脚本 `_work/im-check/duo.gradle` 首次运行
`gradlew.bat -I _work/im-check/duo.gradle -PsyncDir=<运行目录> exportMaidSyncRuntime --offline --no-problems-report`
时，`runClient` 和 `runServer` 的 `doLast` 捕获了无法序列化的 `DefaultProject`。
将输出目录解析移至配置阶段后，保持配置缓存启用并通过。
