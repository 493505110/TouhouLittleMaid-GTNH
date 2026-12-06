# UI 上游对齐审计（2026-12-06 手册补充）

初次审计基准：本端 HEAD 为 `5153a82`，上游为 `ref/upstream-1.20/` 的
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`（1.5.3 / Minecraft 1.20.1），已核对实际 Git revision。
本报告检查界面布局、控件、入口、提交及容器同步，并补查 HUD 和图形 tooltip。
“基本对齐”指静态源码中的主要结构和操作对应，不表示像素、运行效果或多人交互已经验收。
静态审计本身不修改生产代码；发现的差距在 `PORTING_TODO.md` 的 GUI / 网络节跟踪。
后续资源包管理切片的历史记录已补充到 UI-07；2026-12-01用户决定放弃在线下载，当前范围见下节。

## 2026-12-06 手册阅读器布局与交互

此切片单独复核内置手册。Touhou Little Maid 内容基准仍为上述固定 revision；
阅读器基准为 Patchouli `1a3eb97229a4763ec9d205ef0f102e1239de9c5a`，
上游路径位于 `Xplat/src/main/java/vazkii/patchouli/`。
直接对照 `client/book/gui/GuiBook`、`GuiBookLanding`、`GuiBookEntryList`、
`GuiBookEntry`、`GuiBookWriter`、`gui/button/GuiButtonCategory`、`GuiButtonEntry` 及核心 page 实现。
下面列出生产实现的对应关系；实际构建、原生点击和截图证据以 `TESTING.md` 的本次手册专项为准，
不把源码坐标一致扩大为所有平台的像素一致。

| 部分 | 本端实现及对照 |
|---|---|
| 书本 / 首页 | 272×180 书本，左右页起点 x=15 / 141，顶部留白 18，正文 116×156；首页名称牌和四列分类图标使用原图集，分类从 (151,43) 起按 24px 间隔排列，附总目录图标。 |
| 章节目录 / 搜索 | 首个双页左侧说明、右侧 11 个章节；后续每双页 26 个，左右各 13，行距 11。条目使用半尺寸图标及悬停背景；非空查询显示页底搜索纸条，按本地化标题及关联配方物品名称筛选，唯一结果可按 Enter 打开。 |
| 翻页 / 返回 / 工具 | 外侧翻页箭头及中央返回箭头恢复图集；首页工具使用缩放、历史、可选成就、创作编辑器图标。Backspace / 右键返回，Shift 返回首页，Esc 关闭，滚轮通常翻页。移除旧字母底栏；本端多书书架与重载另保留 B / R 快捷键。 |
| 书签 / 进度 | 书签恢复右侧外部标签，按章节及双页记录，Shift 点击移除，目录 Shift 点击可切换首页书签。show_progress 未关闭且未禁用成就支持时显示解锁进度条，阅读状态不作为解锁比例。未读 / 待提交 / 已完成使用图集标记，分类递归汇总；最近阅读独立记录实际打开过的 13 个章节，标为已读不追加历史。 |
| 编辑器 / 缩放 | 编辑输入、模拟标题图标与预览恢复上游相对位置；手册独立比例按窗口和 Unicode 字体限制计算并保存，最大比例大于 2 时才提供缩放图标。 |
| 文本 / 图片 | 正文默认黑色、9px 行距，章节第 0 页为文本页时显示章节标题和分隔线；默认溢出模式改为上游 RESIZE，另保留 OVERFLOW / TRUNCATE。图片恢复 100×100 视窗、标题 / 说明及图集翻图箭头。显式 SCROLL 作为本端扩展。 |
| 物品 / 配方 / 实体 | 聚焦物品框、原生工作台 / 熔炉配方背景、机器图标和无序合成标记恢复；link / quest 使用目标端原生按钮。实体与多方块使用 106×106 图集边框，多方块眼睛图标控制投影。 |
| 祭坛 | 对照 `ref/upstream-1.20/src/main/resources/assets/touhou_little_maid/patchouli_books/memorizable_gensokyo/en_us/templates/altar_recipe.json`，恢复六材料框、标题 / 分隔线、P 点图标及消耗、箭头和产物位置；实体产物使用只读客户端预览。 |

本端证据路径为 `patchouli/client/book/gui/GuiBook.java`、`BookPages.java`、`BookRecipeRegistry.java`，
持久书签与比例位于 `patchouli/client/book/BookData.java`。
移植继续使用 Forge 1.7.10 `GuiScreen` / `FontRenderer`、GL11、原生物品与实体渲染；
配置的成就入口打开 1.7.10 `GuiAchievements`，不复制现代 advancement 树界面。
字体度量、现代注册内容、原生按钮和实体渲染随运行时不同而有差异；
本端显式正文滚动、多书书架和世界投影操作属于保留扩展。
本轮截图复核保留上游工具 / 进度条固定坐标，仅将首页正文底界限制在工具栏顶部减 3px，
显示进度条的目录说明底界限制在书本 y=132，以重新排版避让 1.7.10 字体度量造成的重叠；这是明确的目标端字体适配。
实体页另补齐女仆妖精的上游中英文名称键（女仆妖精 / Maid Fairy），不再显示原始翻译键。
内容适配、51 个上游章节及 1 个本端补充章节、许可和范围排除见 `PATCHOULI.md` 与 `NOTICE.md`。
本节不改变下方其它界面历史审计的证据边界。

## 2026-12-01 范围变更：放弃在线下载

在线资源包目录、下载页和安装 / 更新 / 删除流程已退出范围，服务端指定 URL 下载一并放弃。
UI-07 的布局、详情、数值进度及旧下载截图夹具修复不再作为后续 UI 待办；下载入口随功能移除。
保留 `tlm_custom_pack` 本地文件夹 / ZIP 的模型、坐垫和音效包加载及选择界面。
下方下载页审计和 `TESTING.md` 第175、178节均保留为移除前的历史证据，不代表当前版本仍提供在线下载。

## 2026-11-30 复核

当前本端 HEAD 为 `5b57e5f56b686f06197660d1df22808c176b6379`，上游 revision 未变。
本次重新核对生产源码、上游源码、GUI 资源 SHA-256 及既有客户端截图，没有修改生产实现。

- UI-01 至 UI-06、UI-08 至 UI-12 的既有缺口仍在；尤其功能背包正常入口仍未分派当前装备背包，
  不能将直接构造背包界面的旧冒烟结果视为玩家入口已通过。
- UI-07 的三类资源包分类、搜索、安装状态、更新和删除已经补齐；六条文字列表仍未对齐上游
  四卡片及完整详情 / 数值进度。初审发现的删除和外链确认差异已在后续子切片补齐，见下文与第178节。
- GUI 纹理复核仍为上游49个、本端同路径21个且全部一致、缺28个、本端额外2个；
  排除 AI / Curios 后的八个缺路径与原报告相同，不能只按资源数量推算 UI 完成率。
- 既有下载 GUI 夹具的 `PASS` 可支持控件和异步删除断言，但四张截图不能作为完整视觉验收：
  `01-download-all.png` 实际为主菜单，其余三张右侧残留主菜单。
  夹具 `MaidPackDownloadGuiSmoke.java:191` 将 GUI 逻辑尺寸改为320×240后未恢复，
  与854×480、GUI比例2的实际窗口不一致；`:63`/`:75`/`:297` 在客户端 tick 中等待后直接抓帧，
  没有目标页面渲染完成的屏障。这是测试夹具问题，不据此判定生产 GUI 背景错位。
  详细验证边界见 `TESTING.md` 第175节的截图证据复核。

本轮使用 JDK 25.0.5.1 执行 `gradlew.bat build --offline --no-problems-report`，
结果为 `BUILD SUCCESSFUL in 2m 40s`，Spotless / Checkstyle 通过；沿用项目配置缓存，
没有添加 `--no-configuration-cache`。日志为 `_work/ui-alignment-review-20261130-build.log`。
`test` 仍为 `NO-SOURCE`；API JAR 降级阶段仍有实现类找不到的诊断，不能将构建通过扩大为
运行或像素对齐验收。本轮未启动客户端或服务端，也没有重新生成截图。

## 首个实施切片：背包入口与布局（2026-11-30）

上述复核保留为实施前基线。本轮实现 UI-01、UI-02 和 UI-06 的功能背包部分：

- 正常右击、配置 / 任务页返回、饰品关闭和模型页返回共用 `EntityMaid.openMaidGui`，
  由服务端按当前背包选择既有 BACKPACK provider；空背包保留 MAIN，扩展工厂及权限校验继续复用。
  功能背包的顶部 MAIN 现在正确显示为选中状态。
- 末影页恢复女仆基础六格；27 个私人末影格按上游 6 / 5 / 5 / 5 / 6 分区排列。
  小 / 中 / 大背包恢复上游分区及锁定遮罩；第三方背包继续使用原通用网格。
- 工作台、熔炉、储罐、末影箱使用锁定上游专用底图，移除覆盖底图的重复通用槽框；
  熔炉恢复图集火焰 / 箭头，储罐使用 1.7.10 Fluid / IIcon / Tessellator 绘制垂直液体并显示名称 / 容量提示。
  1.7.10 的流体 atlas API 替代上游渲染 API，没有引入 JEI。
- 新增四张 GUI 图及两张储罐槽图，全部与上游 SHA-256 一致，来源、作者和 CC BY-NC-SA 4.0 记录在 `NOTICE.md`。

运行证据和适配边界见 `TESTING.md` 第176节；以下已修复条目保留原缺陷描述以说明修复依据。

## 接续实施切片：信息提示、输入草稿与过滤槽（2026-11-30）

本轮补齐 UI-03、UI-04、UI-05 和 UI-09 的生产实现，并通过本地原生客户端专项，
验证记录与边界见 `TESTING.md` 第177节；不扩大为多人、完整 GTNH 整包或上游像素对齐通过。

- UI-03：五子棋信息行改用方块本地化名称作标签，再追加带参数翻译的战绩，避免二次无参翻译泄露 `%d`。
  此历史切片只修正提示格式；非零战绩另于2026-12-01通过真实容器网络专项，见 `TESTING.md` 第180节。
- UI-04：仆人铃保留 resize 名称草稿，补齐初始聚焦、按键重复、光标计时、UUID 行和空输入提示。
  自家女仆交互先放行给仆人铃，避免普通 MAIN 覆盖物品编辑页；Forge 实体附加生成数据同步服务端 UUID。
- UI-05：切换器支持未加载女仆时新增空预设、本地整表草稿、切换条目与模型浏览后保留草稿，
  保存 / 应用及正常关闭均提交完整列表，显式取消放弃本地编辑。
  服务端原子校验条目、主人、距离和实时方块实例；实例会话只随 S35 同步，不写入存档，
  也不提供多个编辑窗口间的内容版本冲突检测。切换器仍使用重绘布局，未做上游像素对齐。
- UI-09：过滤槽显式复用本端女仆背包黑名单；Shift 插入逐空格移动一件，保持单格上限和数量守恒。
  客户端在原生容器 / 热栏更新替换手持 ItemStack 后重新绑定写入目标，避免预测操作修改已失效的对象。
  1.7.10 没有上游 `Item.canFitInsideContainerItems` 原生 API，此处不新增现代容器依赖。

输入专项覆盖两种语言、四种取消路径及四张截图；模型切换器专项覆盖301项检查、六次提交及三张截图，
这七张截图已逐张复核。过滤专项通过热栏原生包替换后的重绑回归及完整过滤场景。
日志分别为 `_work/continue-ui-input.log`（`BUILD SUCCESSFUL in 3m 57s`）、
`_work/continue-ui-switcher.log`（`BUILD SUCCESSFUL in 2m`）、
`_work/continue-ui-filter-final.log`（`BUILD SUCCESSFUL in 1m 56s`）。
无专项 init script 的默认构建 `_work/continue-ui-final-build.log` 为 `BUILD SUCCESSFUL in 18s`。
首个背包切片的第176节验证记录和实施前审计基线继续保留。

## 结论

主界面框架、女仆配置、默认任务页、攻击配置、语音包、隙间、庭灯、野餐篮和命名牌的主要布局与操作已有对应实现。
功能背包正常入口、末影箱基础槽及背包布局已在首个实施切片补齐。
UI-03 / UI-04 / UI-05 / UI-09 的生产实现已补齐，并通过本地原生客户端专项，见 `TESTING.md` 第177节。
模型详情和坐垫的外观或交互仍有明显差距，不能整体标为“完全对齐”；狐卷轴已通过第183节分组、距离及追踪专项。
五子棋非零战绩已于2026-12-01由独立切片补齐，不把第177节本地预览值作为网络证据。
在线下载、AI / Curios / YSM 等范围排除，以及内置 Cloth / 手册替代缺依赖警告页，单独说明，不计入应补齐的 UI 缺陷。

以下路径缩写均相对 `com/github/tartaricacid/touhoulittlemaid/`：

- **L**：`src/main/java/`。
- **U**：`ref/upstream-1.20/src/main/java/`；表中的上游路径默认位于 `client/gui/`。
- 本端 `gui/GuiMaid` 用不同 Container 合并承载空背包、功能背包和饰品屏幕；类合并本身不构成缺失。

## 逐屏清单

| 上游界面 | 本端对应 | 状态与具体边界 |
|---|---|---|
| `entity/maid/AbstractMaidContainerGui` | `gui/AbstractMaidContainerGui` | 基本框架对齐：256×256 底板、人物预览、四状态条、12 项任务分页、家园/拾取/骑乘、日程、顶部三页签；UI-03 提示格式已修复并通过本地原生客户端专项，见第177节，非零战绩同步仍有限制。UI-10 侧栏位置/底板/窄屏入口与扩展事件已恢复，见第190–191节；在线下载入口已按范围决定移除。 |
| `backpack/EmptyBackpackContainerScreen` | 普通 `GuiMaid` + `MaidContainer` | 基本对齐：165×128 背包分区、三组锁定区和六个基础储物槽。这里的 backpack 路径属于 `entity/maid/`。 |
| `backpack/SmallBackpackContainerScreen` | `GuiMaid` + `MaidBackpackContainer` | 入口已接通；扩展行 y=59，余区锁定遮罩恢复。 |
| `backpack/MiddleBackpackContainerScreen` | 同上 | 入口已接通；扩展行 y=59/82/100，下区锁定遮罩恢复。 |
| `backpack/BigBackpackContainerScreen` | 同上 | 入口已接通；扩展行 y=59/82/100/123/141。 |
| `backpack/CraftingTableBackpackContainerScreen` | 同上 | 入口已接通；九格及结果格坐标、专用底图和图形箭头对应。 |
| `backpack/FurnaceBackpackContainerScreen` | 同上 | 入口已接通；专用底图及同步进度的图集火焰 / 箭头已恢复。 |
| `backpack/TankBackpackContainerScreen` | 同上 | 入口已接通；专用底图、29×50 垂直流体、输入输出槽图标及流体 / 容量提示已补齐。 |
| `backpack/EnderChestBackpackContainerScreen` | 同上 | 入口已接通；六个基础格保留，27 个私人末影格按 6/5/5/5/6 排列并使用专用底图。 |
| `backpack/BaubleContainerScreen` | `GuiMaid` + `MaidBaubleContainer` | 基本对齐：5×2/4/6 格、好感度解锁、遮罩、开关箱按钮；关闭恢复当前背包。Curios 专页另列排除。 |
| `entity/maid/config/MaidConfigContainerGui` | `gui/GuiMaidConfig` | 基本对齐：八项顺序、(86,52) 起点、13px 行距、左右操作、声音频率/拾取类型配色。 |
| `entity/maid/task/DefaultMaidTaskConfigGui` | `gui/GuiMaidTaskConfig` | 基本对齐：底图 (80,28)、说明 (88,38)、160px 换行区域。任务页基类合入共用界面。 |
| `entity/maid/task/AttackTaskConfigGui` | `gui/GuiMaidAttackConfig` | 基本对齐：每页七条、添加、删除、三态、翻页；本端按操作立即提交，使用 1.7.10 实体注册名，属于交互/数据适配。 |
| `entity/maid/other/CheckSchedulePosGui` | `gui/GuiSchedulePosWarning` | 基本对齐：300px 换行、返回按钮及父页面返回；服务端警告消息链存在。 |
| `entity/model/AbstractModelGui`、`MaidModelGui` | `gui/GuiMaidSkin` | 主要布局对齐：七包页签、11×5 网格、逐行滚动、拖动滚动条、搜索、Shift 详情、模型关联声音及包信息；详情页控件位置、信息栏和默认视角仍有差异，见 UI-06。 |
| `entity/detail/AbstractModelDetailsGui`、`MaidModelDetailsGui` | `gui/GuiMaidModelDetails` | 预览动作和相机操作已有实现；控件位置、信息栏、默认视角均不同，见 UI-06。 |
| `entity/model/ChairModelGui` | `client/gui/GuiChair` 浏览模式 | 功能适配：深色自适应面板、112px 侧栏、分页网格；未复刻模型选择页外观。 |
| `entity/detail/ChairModelDetailsGui` | `GuiChair` 详情模式 | 合并在同一个 Forge 窗口内；具备旋转/平移/缩放/地板/乘客及应用按钮；默认关闭地板，上游默认开启。 |
| `entity/cache/CacheScreen`、`CacheIconManager` | `client/gui/entity/cache/MaidThumbnailCache` | 有意改写为可见女仆图标后台缓存，每帧最多五张、最多192张，FBO 不可用时实时渲染；无独立进度页，坐垫未接缓存。 |
| `entity/ModelDownloadGui` | 已移除（原 `gui/GuiMaidPackDownloads`） | 2026-12-01按用户决定放弃在线下载及管理页，UI-07 退出范围；历史实现及验证见该节。 |
| `sound/MaidSoundPackGui` | `gui/GuiMaidSound` | 基本对齐：400×220 双栏、四包/页、13音效/页、应用、网站确认、试听、作者/版本/日期及动画图标。 |
| `block/ModelSwitcherGui` | `client/gui/GuiModelSwitcher` | UI-05 生产实现已补齐：新增空预设、整表草稿、保存/应用/关闭提交及显式取消；通过本地原生客户端专项，见第177节。布局仍重绘，未像素对齐。 |
| `block/ModelSwitcherModelGui` | `GuiMaidSkin` 的回调模式 | 复用模型浏览、详情和返回；只改切换器草稿，不直接切换真实女仆。 |
| `item/WirelessIOContainerGui` | `client/gui/GuiWirelessIO` 主模式 | 基本对齐：176×166、三按钮、传输方向、名单模式、过滤蒙层；UI-09 的黑名单、Shift 单格插入和客户端物品重绑已补齐并通过本地原生客户端专项，见第177节。 |
| `item/WirelessIOConfigSlotGui` | `GuiWirelessIO` 内页 | 155×160、六列六行和双手两个配置项、完成/取消对应；同一 Forge 容器内切页代替上游服务端重开窗口，ESC 放弃草稿。 |
| `block/MaidBeaconGui` | `client/gui/GuiMaidBeacon` | 基本对齐：300×113、五效果、P 点条/数值、小时消耗、存取一点和溢出开关；用1.7.10药水图集与窗口属性同步。 |
| `item/PicnicBasketContainerScreen` | `client/gui/GuiPicnicBasket` | 基本对齐：176×132、九食物槽、原版箱子纹理拼接、玩家槽和当前热栏锁定。 |
| 原版三行箱子菜单 | `MaidGuiHandler` 的 `ContainerChest/GuiChest` | 零食柜采用两端各自原版三行箱子界面，属于等价适配。 |
| `item/NameTagGui` | `client/gui/item/NameTagGui` | 主要布局/输入/提交对齐，保留 resize 草稿、聚焦、非空提交和始终显示按钮；图标由旧版原版图集替代。 |
| `item/ServantBellSetScreen` | `gui/GuiServantBellSet` | UI-04 生产实现已补齐：UUID/空输入提示、聚焦、键盘生命周期和 resize 草稿保留，正常物品入口已接通；通过本地原生客户端专项，见第177节。 |
| `item/FoxScrollScreen` | `client/gui/GuiFoxScroll` | UI-08 已补数字维度栏、每维度五卡片、距离与独立追踪；实际物品入口、双端专项和五张截图通过，见第183节。 |
| `compat/cloth/MenuIntegration` 打开的 Cloth 配置页 | `compat/cloth/MenuIntegration` + 内置 `clothconfig2/gui/ClothConfigScreen` | 六分类与 AI 子分类、Globalized 目录、搜索、滚动、重置/校验/保存确认已适配；远程服只读，Forge cfg/重启策略及禁用占位项不等于上游功能均已实现。 |
| `compat/patchouli` 打开的手册 | 内置 `patchouli/client/book/gui/GuiBook` | 双页、分类、搜索、历史返回、锚点及图文/物品/实体/配方可用；已补齐三维祭坛预览/世界投影、成就锁、编辑器和通用多书 API。正文与插图按当前实现复核，现代进度/方块状态/机器配方的适配边界见 `PATCHOULI.md`。 |

## 应优先处理的缺陷

下面的“高/中/低”是本次审计的处理优先级；`P4/P5` 是项目里程碑，两者含义不同。

### UI-01（已修复，P4/P5）：功能背包入口未接到正常交互

实施前，装备任一种功能背包，正常右击自家女仆，或从配置/饰品返回主界面，仍走普通空背包主界面。
`EntityMaid.openMaidGui` 固定打开 MAIN，`MaidGuiHandler` 的 MAIN 固定构造普通容器，
而 `GuiMaid` 只有饰品切换按钮。全生产源码中 `MaidGuiHandler.BACKPACK` 仅出现在页类型判断和接收端，
没有发送/打开调用。上游 MAIN 的默认分派使用当前背包的 `getGuiProvider`。
因此已有扩容、工作台、熔炉、储罐、末影箱及扩展背包界面不能据“类存在”判为玩家可达。

证据：L `entity/passive/EntityMaid.java:1193`、`gui/MaidGuiHandler.java:105`/`:170`、
`gui/GuiMaid.java:75`、`network/MaidToggleTabMessageHandler.java:40`；U `entity/passive/EntityMaid.java:1520`。
既有 `_work/ui-smoke`、`_work/pickup-smoke` 的相关检查直接 `new GuiMaid(..., backpack)`，绕过了入口。
后续验收应从实际右击进入，并覆盖主界面页签和饰品页返回。

本轮已让正常交互和 MAIN 返回统一按当前背包分派，保留扩展 provider、当前 ID、主人与距离校验；
功能背包页 MAIN 为选中状态。新增原生回归直接经过玩家交互发包和生产控件回调，见第176节。

### UI-02（已修复，P4）：末影箱背包少了女仆基础六格

实施前，本端末影箱容器向父类传 `quickSlots=false`，删除女仆自身基础六格；上游末影箱只替换扩展区域，
父类仍执行 `addMainDefaultInv()`。修复入口后，该页仍会少一组可访问的女仆库存；这里不主张物品已丢失。

证据：L `gui/MaidBackpackContainer.java:38`、`gui/MaidContainer.java:43`；
U `inventory/container/MaidMainContainer.java:43`、`inventory/container/backpack/EnderChestBackpackContainer.java:18`。

本轮删除该禁用参数，末影页恢复六基础格；布局同时按上游调整，具体运行证据见第176节。

### UI-03（生产实现已补齐，P4）：女仆信息悬停提示泄露格式占位符

实施前，`maidInfoLine("game_skill.gomoku", formatted)` 又将同一格式串当标签无参数翻译，
中文会生成形如 `输：%d次，段位：%d: 输：0次，段位：0`，英语也暴露 `%d`。
上游以“五子棋”方块名作标签，再追加格式化记录。

证据：L `gui/AbstractMaidContainerGui.java:481`/`:492`、语言表 `zh_CN.lang:104`/`en_US.lang:104`；
U `client/gui/entity/maid/AbstractMaidContainerGui.java:541`。

本轮改用五子棋方块名作标签，仅对战绩执行带参数翻译；已通过本地原生客户端专项，见 `TESTING.md` 第177节。
此历史切片只修复格式；后续非零战绩网络实现和原生开窗专项见 `TESTING.md` 第180节。

### UI-04（生产实现已补齐，P4）：仆人铃 resize 丢失名称草稿

实施前，`GuiServantBellSet.initGui` 每次重建字段并填入初始名字；编辑后改变窗口尺寸会覆盖未提交文本。
上游 resize 明确保留旧文本。本端还缺默认聚焦、光标计时/按键重复、UUID 行与空输入提示。

证据：L `gui/GuiServantBellSet.java:28`/`:71`；U `client/gui/item/ServantBellSetScreen.java:35`/`:44`/`:56`。

本轮保留 resize 草稿并补齐空输入提示、UUID、初始聚焦和键盘生命周期；女仆交互放行仆人铃，
实体附加生成数据恢复客户端 UUID；已通过本地原生客户端专项，见 `TESTING.md` 第177节。

### UI-05（生产实现已补齐，P4/P5）：模型切换器新增及提交流程不同

上游有新增空预设，并在关闭时提交全部草稿。实施前，本端只有保存/捕获/删除/应用/前后项/朝向，
保存只更新当前索引，新增主要依赖捕获已加载的绑定女仆。因此女仆未加载且已有预设时，无法离线新增另一条任意预设。
关闭或切换条目前没有显式保存的文本会被放弃；这是可确认的行为差异，不推断为数据已损坏。

证据：L `client/gui/GuiModelSwitcher.java:44`/`:88`、`network/ModelSwitcherMessage.java:56`、
`tileentity/TileEntityModelSwitcher.java:75`；U `client/gui/block/ModelSwitcherGui.java:131`/`:223`。

本轮增加空预设与完整本地草稿，切换条目和模型浏览不提前提交；保存、应用和正常关闭提交整表，
显式取消放弃草稿。服务端对整表原子校验，并检查实时方块实例、主人和距离，兼容原生关闭包先执行的顺序。
第177节只覆盖实例会话；2026-12-01另加入仅运行时的内容版本、过时提交拒绝、保留草稿与显式重新加载，见第181节。
2026-12-01已恢复上游256×166底图、六行列表、分页与模型预览，六张原生截图和452项检查见第182节。
原有模型ID输入、捕获、应用、取消及前后项快捷入口保留于主体之外，不把这些本端便利控件称为上游逐像素一致。

## 外观、信息和扩展差距

### UI-06（中，P4/P5）：背包、模型预览与坐垫已完成本端验收切片

- 功能背包部分本轮已补齐：小 / 中 / 大分区与锁定区域、四张专用底图、火焰 / 箭头、储罐流体与提示，
  对应 U `client/gui/entity/maid/backpack/*ContainerScreen` 和 `inventory/container/backpack/*Container`。
  旧版 Fluid / IIcon / Tessellator 负责液体图集绘制，扩展背包仍保留原通用槽框及自定义工厂。
模型选择页现有滚动 / 搜索 / 分页和包信息悬停，详情页保留 1.7.10 适配后的预览控件；坐垫选择与详情继续合并为同一 Forge 窗口。
原生内置包和长元数据夹具已覆盖这些页面的实际打开、缩放、返回、服务端选择、缓存开关及共享 FBO/LRU 重载，
9 张截图和 3237 项检查见 `TESTING.md` 第186节。与上游独立进度页、部分 FPS / 三轴信息和坐垫缓存策略的差异属于已记录的平台 / 设计适配，
不再作为本端功能缺口；证据：L `gui/GuiMaidSkin.java`、`gui/GuiMaidModelDetails.java`、`client/gui/GuiChair.java`、
`client/gui/entity/cache/MaidThumbnailCache.java`。

### UI-07（已放弃，P5）：下载页历史审计

2026-12-01按用户决定移除在线下载及管理页，以下内容保留为移除前的审计与验证记录。
四卡片布局、数值进度、完整详情及下载截图夹具修复均退出待办，服务端指定下载也不再移植。

上游为420×240、四卡片/页、详情区、搜索、全部/女仆/坐垫/声音/更新分类，以及网站、更新/删除和打开目录。
本端保留六条文字按钮和最多两行说明。接续子切片已补齐 ALL/MAID/CHAIR/SOUND/UPDATE 分类，
名称/说明/文件名/keyword 搜索，以及三类包共享的当前/旧版 CRC 状态、校验后更新、删除、网站和打开目录。
改名或多份旧 ZIP 统一关联，当前 CRC 优先；同名未知文件显示冲突并禁用覆盖/删除。
状态扫描和文件操作在后台执行，界面缓存结果，成功或失败后重扫；第二页资源行与分类按钮 ID 分离。
仍缺四卡片布局、数值进度和完整详情；下载时不能返回，已有全页下载状态提示。
删除使用 1.7.10 `GuiYesNo`，外链使用 `GuiConfirmOpenLink`；只有确认后才启动删除或打开浏览器。
取消删除不启动文件操作，外链使用经注入的 URL opener 检查确认回调；原生专项见 `TESTING.md` 第178节。
三类安装、更新和删除均须重启客户端加载，成功提示已注明此适配边界；功能专项见 `TESTING.md` 第175节。
上述管理功能曾补齐，但没有完成全页视觉验收；现已放弃，不标记为上游全页对齐完成。

历史证据（本端文件现已移除）：L `gui/GuiMaidPackDownloads.java:29`/`:166`/`:312`/`:378`、`client/resource/MaidPackDownloads.java`；
U `client/gui/entity/ModelDownloadGui.java:62`/`:80`/`:92`/`:142`/`:363`/`:375`。

### UI-08（已补齐，P4）：狐卷轴维度分组与距离信息

上游400×208，维度侧栏、每维度五卡片、同维度距离/跨维度提示及独立追踪按钮；
本端现按数字维度分组，每维度五卡片，侧栏独立八项分页；追踪按钮保留列表打开。
同维度显示距离，跨维度显示提示，320×240 下检查全部按钮范围。
服务端实时检查归属、手持卷轴、红白类型、UUID 与维度。2026-12-01 完整构建、专用服和原生客户端专项通过；
五张目标页截图已检查，见 `TESTING.md` 第183节。数字维度及本端平面按钮是平台适配，未作上游逐像素验收。

证据：L `client/gui/GuiFoxScroll.java:29`/`:67`、`network/FoxScrollListMessage.java:20`；
U `client/gui/item/FoxScrollScreen.java:19`/`:73`/`:103`。

### UI-09（生产实现已补齐，P4）：隙间过滤物品槽的接收规则较宽

上游过滤槽 `mayPlace` 调 `EntityMaid.canInsertItem`；实施前，本端 `WirelessIOInventory.isItemValidForSlot` 恒为 true，
容器使用普通 Slot，因此界面可放入上游拒绝的女仆背包黑名单物品。
这是过滤物品槽校验差距，不能据此声称实际传输已经绕过全局黑名单。

证据：L `gui/WirelessIOInventory.java:103`、`gui/WirelessIOContainer.java:29`；
U `inventory/container/other/WirelessIOContainer.java:108`。

本轮过滤槽显式委托本端背包黑名单规则，Shift 逐空格移动一件，并在客户端原生包替换手持物品后重绑 NBT 写入对象。
没有臆造 1.7.10 不存在的 `Item.canFitInsideContainerItems` API；已通过本地原生客户端专项，见 `TESTING.md` 第177节。

### UI-10（中，P4/P5）：主界面侧栏和扩展事件

手册/全局设置现恢复上游(+251,+37)起的26×24按钮、(+256,+37)起21×50底板、双行 tooltip 和窄屏裁切下仍可点击的入口；
补齐上游已有的十种 locale 文案，原生截图/纹理像素与两个入口点击见 `TESTING.md` 第191节。下载入口曾搬到模型浏览器，现已随2026-12-01范围决定移除。
已恢复 `MaidContainerGuiEvent.Init/Render/Tooltip` 与命名按钮映射；使用 1.7.10 `GuiButton`，初始化事件为附属按钮分配唯一 ID，
并可登记点击回调。渲染事件提供屏幕坐标、鼠标坐标和 partial ticks；上游 `GuiGraphics` 改为旧版即时绘制环境。
真实 `GuiMaid` 的初始化、连续帧事件、按钮列表与点击回调经精简客户端验收，见 `TESTING.md` 第190节。
为对应上游可聚焦的侧栏 `Button`，主界面现支持 Tab / Shift+Tab 轮转按钮、Enter / 小键盘 Enter / Space 激活和可见焦点框。
2026-12-06 按交互要求调整：焦点框只在 Tab / Shift+Tab 导航时显示，鼠标点击隐藏轮廓并保留逻辑焦点。
1.7.10 的 `GuiScreen.keyTyped` 默认只处理 Escape，`GuiButton` 没有键盘焦点 API；按钮激活直接调用旧版 `mousePressed` 并发布 Forge `ActionPerformedEvent`，
避免经 `GuiContainer` 的鼠标槽位处理或键盘快捷栏处理误操作物品。攻击任务配置输入框保留文本与 Enter 处理，Tab 清除输入焦点后进入按钮循环。
原生专项覆盖焦点顺序、输入框交接、Enter / Space 激活、按钮事件和焦点框像素，见 `TESTING.md` 第192节。
YSM 存储模型 tooltip 属于明确排除的集成，不计入剩余 UI 缺口；本端按范围继续使用 GeckoLib 模型包预览。

证据：L `gui/AbstractMaidContainerGui.java:445`/`:461`/`:593`、`gui/widget/MaidSideTabButton.java:19`；
U `client/gui/entity/maid/MaidSideTabs.java:21`/`:58`/`:63`、`client/gui/widget/button/MaidSideTabButton.java:30`、
`client/gui/entity/maid/AbstractMaidContainerGui.java:735`/`:743`、
`api/event/client/MaidContainerGuiEvent.java:13`。

## HUD 与物品悬停预览

| UI | 结论及证据 |
|---|---|
| 女仆交互提示 | 基本布局对应：准星右侧物品+图标+换行文本，九类配置及特殊提示已有实现；旧版无调试棒/旁观模式，KubeJS 排除。L `client/overlay/MaidTipsOverlay.java:48`/`:61`/`:77`；U 同路径 `:49`/`:98`。 |
| P 点 HUD | 基本对齐：手持御币时在(5,5)画图标，(20,10)画两位小数数值。L `client/event/ShowPowerEvent.java:25`；U 同路径 `:27`。 |
| 扫帚无法飞行提示（UI-11，P4） | 已实现：玩家单骑且没有女仆乘客时，在十字准星上方绘制独立警告图标及 150px 居中文案；GUI 隐藏时不显示。1.7.10 通过 `RenderGameOverlayEvent.Post` 实现；Native rider-only / 共乘画面见 `TESTING.md` 第187节。U `client/overlay/BroomTipsOverlay.java:34`；L `client/overlay/BroomTipsOverlay.java`。 |
| 抱起女仆提示 | actionbar 文案及触发已有对应；旧版无 Narrator。L `client/event/MaidCarryHint.java:21`；U `event/maid/SaddleMaidEvent.java:49`。 |
| 棋谱预览 | 五子棋/象棋/国际象棋的 Shift 图形预览通过 GTNHLib tooltip 事件实现；将棋排除。L `client/event/BoardStateTooltip.java:27`/`:54`；U `client/tooltip/ClientBoardStateTooltip.java:58`。 |
| 照片/魂符的女仆图形预览（UI-12，中，P4/P5） | 已实现标准及自定义模型包：模型名 / 自定义名和旋转女仆图形，按上游 70px 组件与模型 item scale 布局；空数据及未知模型不替换普通 tooltip。使用 GTNHLib hook 与 Forge 1.7.10 `RenderManager`，详见 `TESTING.md` 第189节。YSM 存储模型路径依赖范围排除的专用集成，不计入 UI 缺口。L `client/tooltip/ClientStoredMaidTooltip.java`、`item/AbstractStoreMaidItem.java`；U `item/AbstractStoreMaidItem.java:56`、`client/tooltip/ClientMaidTooltip.java:63`/`:73`。 |
| 野餐篮内容预览（UI-12，P4） | 已实现：真实悬停提示在名称、数量和说明间显示保存物品图标及数量覆盖层；空篮显示本地化空态。使用 GTNHLib tooltip hook 和 1.7.10 `RenderItem`，不写入篮子 NBT。精简原生客户端及屏幕边界验收见 `TESTING.md` 第188节。L `client/tooltip/ClientItemContainerTooltip.java`、`item/ItemPicnicBasket.java:161`；U `item/ItemPicnicBasket.java:69`、`client/tooltip/ClientItemContainerTooltip.java:52`。 |

## 已有适配边界和排除项

- Cloth：使用内置 v11 适配层，不要求安装独立 Cloth；上游缺依赖的 `client/gui/mod/ClothConfigScreen` 警告页无需复刻。
  远程服只读，部分配置重启生效；Curios、弩、三叉戟、枪械和 AI 等不可用项目显示禁用占位，不是功能完成证明。
  L `compat/cloth/MenuIntegration.java:39`/`:203`、`compat/cloth/GlobalAIIntegration.java:20`、`clothconfig2/gui/ClothConfigScreen.java:1281`。
- 手册：内置阅读器取代独立 Patchouli，缺依赖 `PatchouliWarningScreen` 无需复刻。
  2026-12-06 的阅读器图集、布局和交互切片见本文手册专节；L `patchouli/client/book/gui/GuiBook.java`、`BookPages.java`。
  配方 / 物品 ID 按本端改写，世界投影、进度锁、编辑器、通用第三方书籍 API 及运行时边界见 `PATCHOULI.md`。
- `entity/maid/ai/` 的聊天、历史、设定、LLM/TTS/STT 设置中心、服务站点编辑及配置页遵守 PLAN 非目标，不另列待实现 UI。
- `entity/ModelDownloadGui` 及在线目录 / 服务端 URL 下载按2026-12-01用户决定放弃；下载页 UI-07 不另列待实现 UI。
- `compat/curios/client/CuriosContainerScreen`、YSM 专用模型入口与现代模组集成按 PLAN 排除；独立女仆饰品页已单独审计。
- `mod/OptifineScreen` 没有移植，目标渲染栈使用 Angelica；这是兼容提示差异，不要求为视觉对齐引入 OptiFine。
- 1.20 声音字幕、旁白和文本组件/渲染 API 的差异属于平台边界；1.7.10 的等价消息、容器、声音路径不能按类名缺失计为功能缺失。

## 资源与验证范围

实施前对 `assets/touhou_little_maid/textures/gui/` 全目录做同路径 SHA-256 比较：

| 项目 | 数量/结果 |
|---|---:|
| 上游纹理文件 | 49 |
| 本端同路径文件 | 21，全部字节一致 |
| 上游存在、本端无同路径文件 | 28 |
| 同路径但内容不同 | 0 |
| 本端额外文件 | 2（`maid_model_pack_icon.png`、`patchouli/book_brown.png`） |

28个缺路径中，20个属于 AI 图集/聊天页或 Curios；其余为
`altar_icon.png`、`download_background.png`、`maid_crafting_table.png`、`maid_ender_chest.png`、
`maid_furnace.png`、`maid_tank.png`、`model_switcher.png`、`skin_detail.png`。
数量不等于缺失界面数量；纹理一致也不意味着绘制坐标、入口或交互一致。

首个实施切片增加四张原始 GUI 纹理后，同路径文件为25个且全部一致，缺24个，其中20个仍为 AI / Curios；
其余缺路径为 `altar_icon.png`、`download_background.png`、`model_switcher.png`、`skin_detail.png`。
另外增加两张原始储罐槽图标，六张新增资源均逐一核对 SHA-256。
2026-12-01下载功能退出范围后，历史清单中的 `download_background.png` 不再作为待补资源。

本轮验证：逐屏静态对照、主要消息和容器链复核、资源哈希核对；JDK 25 执行
`gradlew.bat build --offline --no-problems-report --no-configuration-cache`，
`BUILD SUCCESSFUL in 1m 49s`，Spotless / Checkstyle 通过，`git diff --check` 通过。
构建日志在本地 `_work/ui-alignment-build.log`；API JAR 降级阶段仍输出部分实现类找不到的诊断，
最终任务成功，本轮没有更改或验收该构建路径。测试任务为 `NO-SOURCE`，不表示新增运行测试通过。
没有启动两套游戏做同分辨率截图对比，也没有新增全屏幕真实点击或多人运行验收。
当前 `src/smoke/.../MaidClientSmoke.java:270` 只直接打开主界面、女仆配置、模型和声音四屏，
检查当前 screen 对象并截图；该结果不能扩大为所有页面、正常入口和像素对齐通过。

本轮 UI-03/04/05/09 已补生产实现，并通过第177节本地原生客户端专项及相应截图复核；UI-05 主体外观另已通过第182节。
狐卷轴另已通过第183节；下一切片从模型 → HUD/tooltip/扩展事件继续拆为可编译切片，在线下载已退出范围。
运行验收应覆盖实际道具/实体入口、返回链、resize 草稿、GUI 比例、长文本、资源重载及服务端往返。
