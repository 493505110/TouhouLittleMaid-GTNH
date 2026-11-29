# UI 上游对齐审计（2026-11-29）

基准：本端审计时 HEAD 为 `5153a82`，上游为 `ref/upstream-1.20/` 的
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`（1.5.3 / Minecraft 1.20.1），已核对实际 Git revision。
本报告检查界面布局、控件、入口、提交及容器同步，并补查 HUD 和图形 tooltip。
“基本对齐”指静态源码中的主要结构和操作对应，不表示像素、运行效果或多人交互已经验收。
静态审计本身不修改生产代码；发现的差距在 `PORTING_TODO.md` 的 GUI / 网络节跟踪。
同日后续女仆包管理子切片已补充到 UI-07，其余结论保留审计时的范围。

## 结论

主界面框架、女仆配置、默认任务页、攻击配置、语音包、隙间、庭灯、野餐篮和命名牌的主要布局与操作已有对应实现。
**功能背包的正常打开入口存在断链**，优先于外观补齐；此外还有末影箱基础槽缺失、编辑草稿丢失和提示格式错误。
功能背包、模型详情、坐垫、模型切换器、下载和狐卷轴的外观或交互仍有明显差距，不能整体标为“完全对齐”。
AI / Curios / YSM 等范围排除，以及内置 Cloth / 手册替代缺依赖警告页，单独说明，不计入应补齐的 UI 缺陷。

以下路径缩写均相对 `com/github/tartaricacid/touhoulittlemaid/`：

- **L**：`src/main/java/`。
- **U**：`ref/upstream-1.20/src/main/java/`；表中的上游路径默认位于 `client/gui/`。
- 本端 `gui/GuiMaid` 用不同 Container 合并承载空背包、功能背包和饰品屏幕；类合并本身不构成缺失。

## 逐屏清单

| 上游界面 | 本端对应 | 状态与具体边界 |
|---|---|---|
| `entity/maid/AbstractMaidContainerGui` | `gui/AbstractMaidContainerGui` | 基本框架对齐：256×256 底板、人物预览、四状态条、12 项任务分页、家园/拾取/骑乘、日程、顶部三页签；侧栏、下载入口和扩展钩子有差距，见 UI-03、UI-10。 |
| `backpack/EmptyBackpackContainerScreen` | 普通 `GuiMaid` + `MaidContainer` | 基本对齐：165×128 背包分区、三组锁定区和六个基础储物槽。这里的 backpack 路径属于 `entity/maid/`。 |
| `backpack/SmallBackpackContainerScreen` | `GuiMaid` + `MaidBackpackContainer` | 实现存在但正常入口断链；扩展行 y=57，上游 y=59；余区锁定遮罩缺失。 |
| `backpack/MiddleBackpackContainerScreen` | 同上 | 入口断链；本端行 y=57/75/93，上游 59/82/100，分区与锁定遮罩未复刻。 |
| `backpack/BigBackpackContainerScreen` | 同上 | 入口断链；本端行 y=57/75/93/111/129，上游 59/82/100/123/141。 |
| `backpack/CraftingTableBackpackContainerScreen` | 同上 | 入口断链；工作台九格和结果格坐标对应，但专用底图缺失，箭头用文字 `>` 替代。 |
| `backpack/FurnaceBackpackContainerScreen` | 同上 | 入口断链；机器槽和窗口进度同步已有实现，专用底图、火焰与箭头改成色块。 |
| `backpack/TankBackpackContainerScreen` | 同上 | 入口断链；机器槽存在，缺专用底图、垂直流体图、输入输出轮廓和容量悬停提示，改为横条/名称/mB 文本。 |
| `backpack/EnderChestBackpackContainerScreen` | 同上 | 入口断链；27 格改为六列规则网格，缺专用底图；另漏掉女仆自身六个基础格，见 UI-02。 |
| `backpack/BaubleContainerScreen` | `GuiMaid` + `MaidBaubleContainer` | 基本对齐：5×2/4/6 格、好感度解锁、遮罩、开关箱按钮；关闭回 MAIN 的问题同 UI-01。Curios 专页另列排除。 |
| `entity/maid/config/MaidConfigContainerGui` | `gui/GuiMaidConfig` | 基本对齐：八项顺序、(86,52) 起点、13px 行距、左右操作、声音频率/拾取类型配色。 |
| `entity/maid/task/DefaultMaidTaskConfigGui` | `gui/GuiMaidTaskConfig` | 基本对齐：底图 (80,28)、说明 (88,38)、160px 换行区域。任务页基类合入共用界面。 |
| `entity/maid/task/AttackTaskConfigGui` | `gui/GuiMaidAttackConfig` | 基本对齐：每页七条、添加、删除、三态、翻页；本端按操作立即提交，使用 1.7.10 实体注册名，属于交互/数据适配。 |
| `entity/maid/other/CheckSchedulePosGui` | `gui/GuiSchedulePosWarning` | 基本对齐：300px 换行、返回按钮及父页面返回；服务端警告消息链存在。 |
| `entity/model/AbstractModelGui`、`MaidModelGui` | `gui/GuiMaidSkin` | 主要布局对齐：七包页签、11×5 网格、逐行滚动、搜索、Shift 详情、模型关联声音；缺滑块和常驻包信息，见 UI-06。 |
| `entity/detail/AbstractModelDetailsGui`、`MaidModelDetailsGui` | `gui/GuiMaidModelDetails` | 预览动作和相机操作已有实现；控件位置、信息栏、默认视角均不同，见 UI-06。 |
| `entity/model/ChairModelGui` | `client/gui/GuiChair` 浏览模式 | 功能适配：深色自适应面板、112px 侧栏、分页网格；未复刻模型选择页外观。 |
| `entity/detail/ChairModelDetailsGui` | `GuiChair` 详情模式 | 合并在同一个 Forge 窗口内；具备旋转/平移/缩放/地板/乘客及应用按钮；默认关闭地板，上游默认开启。 |
| `entity/cache/CacheScreen`、`CacheIconManager` | `client/gui/entity/cache/MaidThumbnailCache` | 有意改写为可见女仆图标后台缓存，每帧最多五张、最多192张，FBO 不可用时实时渲染；无独立进度页，坐垫未接缓存。 |
| `entity/ModelDownloadGui` | `gui/GuiMaidPackDownloads` | 已补女仆包搜索、安装状态、更新/删除及网站/目录入口；完整类型分类、详情卡片和进度仍缺，见 UI-07。 |
| `sound/MaidSoundPackGui` | `gui/GuiMaidSound` | 基本对齐：400×220 双栏、四包/页、13音效/页、应用、网站确认、试听、作者/版本/日期及动画图标。 |
| `block/ModelSwitcherGui` | `client/gui/GuiModelSwitcher` | 部分对齐：预设编辑/捕获/删除/应用存在，布局重绘；缺新增空预设和关闭自动提交，见 UI-05。 |
| `block/ModelSwitcherModelGui` | `GuiMaidSkin` 的回调模式 | 复用模型浏览、详情和返回；只改切换器草稿，不直接切换真实女仆。 |
| `item/WirelessIOContainerGui` | `client/gui/GuiWirelessIO` 主模式 | 基本对齐：176×166、三按钮、传输方向、名单模式、过滤蒙层；过滤物品校验见 UI-09。 |
| `item/WirelessIOConfigSlotGui` | `GuiWirelessIO` 内页 | 155×160、六列六行和双手两个配置项、完成/取消对应；同一 Forge 容器内切页代替上游服务端重开窗口，ESC 放弃草稿。 |
| `block/MaidBeaconGui` | `client/gui/GuiMaidBeacon` | 基本对齐：300×113、五效果、P 点条/数值、小时消耗、存取一点和溢出开关；用1.7.10药水图集与窗口属性同步。 |
| `item/PicnicBasketContainerScreen` | `client/gui/GuiPicnicBasket` | 基本对齐：176×132、九食物槽、原版箱子纹理拼接、玩家槽和当前热栏锁定。 |
| 原版三行箱子菜单 | `MaidGuiHandler` 的 `ContainerChest/GuiChest` | 零食柜采用两端各自原版三行箱子界面，属于等价适配。 |
| `item/NameTagGui` | `client/gui/item/NameTagGui` | 主要布局/输入/提交对齐，保留 resize 草稿、聚焦、非空提交和始终显示按钮；图标由旧版原版图集替代。 |
| `item/ServantBellSetScreen` | `gui/GuiServantBellSet` | 部分对齐：绑定提交存在；缺 UUID/空输入提示，聚焦及草稿保留有差距，见 UI-04。 |
| `item/FoxScrollScreen` | `client/gui/GuiFoxScroll` | 追踪功能存在，界面明显简化：跨维度七条单行按钮，缺维度栏/距离/五卡片布局，见 UI-08。 |
| `compat/cloth/MenuIntegration` 打开的 Cloth 配置页 | `compat/cloth/MenuIntegration` + 内置 `clothconfig2/gui/ClothConfigScreen` | 六分类与 AI 子分类、Globalized 目录、搜索、滚动、重置/校验/保存确认已适配；远程服只读，Forge cfg/重启策略及禁用占位项不等于上游功能均已实现。 |
| `compat/patchouli` 打开的手册 | 内置 `patchouli/client/book/gui/GuiBook` | 双页、分类、搜索、历史返回、锚点、图文/物品/实体/配方可用；祭坛二维分层，缺世界投影/进度锁/编辑器/通用书籍 API，属于已记录边界。 |

## 应优先处理的缺陷

下面的“高/中/低”是本次审计的处理优先级；`P4/P5` 是项目里程碑，两者含义不同。

### UI-01（高，P4/P5）：功能背包入口未接到正常交互

装备任一种功能背包，正常右击自家女仆，或从配置/饰品返回主界面，仍走普通空背包主界面。
`EntityMaid.openMaidGui` 固定打开 MAIN，`MaidGuiHandler` 的 MAIN 固定构造普通容器，
而 `GuiMaid` 只有饰品切换按钮。全生产源码中 `MaidGuiHandler.BACKPACK` 仅出现在页类型判断和接收端，
没有发送/打开调用。上游 MAIN 的默认分派使用当前背包的 `getGuiProvider`。
因此已有扩容、工作台、熔炉、储罐、末影箱及扩展背包界面不能据“类存在”判为玩家可达。

证据：L `entity/passive/EntityMaid.java:1193`、`gui/MaidGuiHandler.java:105`/`:170`、
`gui/GuiMaid.java:75`、`network/MaidToggleTabMessageHandler.java:40`；U `entity/passive/EntityMaid.java:1520`。
既有 `_work/ui-smoke`、`_work/pickup-smoke` 的相关检查直接 `new GuiMaid(..., backpack)`，绕过了入口。
后续验收应从实际右击进入，并覆盖主界面页签和饰品页返回。

### UI-02（中，P4）：末影箱背包少了女仆基础六格

本端末影箱容器向父类传 `quickSlots=false`，删除女仆自身基础六格；上游末影箱只替换扩展区域，
父类仍执行 `addMainDefaultInv()`。修复入口后，该页仍会少一组可访问的女仆库存；这里不主张物品已丢失。

证据：L `gui/MaidBackpackContainer.java:38`、`gui/MaidContainer.java:43`；
U `inventory/container/MaidMainContainer.java:43`、`inventory/container/backpack/EnderChestBackpackContainer.java:18`。

### UI-03（中，P4）：女仆信息悬停提示泄露格式占位符

`maidInfoLine("game_skill.gomoku", formatted)` 又将同一格式串当标签无参数翻译，
中文会生成形如 `输：%d次，段位：%d: 输：0次，段位：0`，英语也暴露 `%d`。
上游以“五子棋”方块名作标签，再追加格式化记录。

证据：L `gui/AbstractMaidContainerGui.java:481`/`:492`、语言表 `zh_CN.lang:86`/`en_US.lang:86`；
U `client/gui/entity/maid/AbstractMaidContainerGui.java:541`。

### UI-04（中，P4）：仆人铃 resize 丢失名称草稿

`GuiServantBellSet.initGui` 每次重建字段并填入初始名字；编辑后改变窗口尺寸会覆盖未提交文本。
上游 resize 明确保留旧文本。本端还缺默认聚焦、光标计时/按键重复、UUID 行与空输入提示。

证据：L `gui/GuiServantBellSet.java:28`/`:71`；U `client/gui/item/ServantBellSetScreen.java:35`/`:44`/`:56`。

### UI-05（中，P4/P5）：模型切换器新增及提交流程不同

上游有新增空预设，并在关闭时提交全部草稿。本端只有保存/捕获/删除/应用/前后项/朝向，
保存只更新当前索引，新增主要依赖捕获已加载的绑定女仆。因此女仆未加载且已有预设时，无法离线新增另一条任意预设。
关闭或切换条目前没有显式保存的文本会被放弃；这是可确认的行为差异，不推断为数据已损坏。

证据：L `client/gui/GuiModelSwitcher.java:44`/`:88`、`network/ModelSwitcherMessage.java:56`、
`tileentity/TileEntityModelSwitcher.java:75`；U `client/gui/block/ModelSwitcherGui.java:131`/`:223`。

## 外观、信息和扩展差距

### UI-06（中，P4/P5）：背包和模型预览未复刻完整布局

- 所有功能背包只绘制通用背包图的54×58区域，再用原版格框补槽；小中大统一18px行距，
  缺上游分区。工作台/熔炉/储罐/末影箱四张专用图未引入。证据：L `gui/GuiMaid.java:101`、`:206`、`:213`，
  `gui/MaidBackpackContainer.java:49`；对应 U `client/gui/entity/maid/backpack/*ContainerScreen`。
- 女仆模型选择缺滚动条滑块、常驻包名/作者/版本/日期/说明和包页码；包信息改成悬停。
  页内缓存复选框移至全局配置；模型 tooltip 少声音包 ID。证据：L `gui/GuiMaidSkin.java:480`/`:504`、
  `compat/cloth/MenuIntegration.java:172`；U `client/gui/entity/model/AbstractModelGui.java:156`/`:373`/`:489`、`MaidModelGui.java:80`。
- 女仆详情改为左上返回/重置及双列原版按钮，缺上游右上图标、底部 FPS/缩放百分比/模型名和右下三轴。
  默认 yaw/pitch 为0/-12，上游145/0；逻辑缩放参数上限240，上游360；副手预览铁剑替代盾牌是旧版物品适配。
  证据：L `gui/GuiMaidModelDetails.java:53`/`:69`/`:89`/`:223`/`:243`；
  U `client/gui/entity/detail/AbstractModelDetailsGui.java:36`/`:55`/`:95`/`:133`/`:141`、`MaidModelDetailsGui.java:24`。
- 坐垫选择与详情合并为自适应深色面板，实时渲染图标，不使用上游缓存；缓存本身的后台/LRU改写已有记录。
  证据：L `client/gui/GuiChair.java:124`/`:140`/`:470`、`client/gui/entity/cache/MaidThumbnailCache.java:36`；
  U `client/gui/entity/model/ChairModelGui.java:38`、`client/gui/entity/cache/CacheScreen.java:72`/`:99`。

### UI-07（中，P5）：下载页管理与布局尚未完整对齐

上游为420×240、四卡片/页、详情区、搜索、全部/女仆/坐垫/声音/更新分类，以及网站、更新/删除和打开目录。
本端保留六条文字按钮和最多两行说明。接续子切片已补齐 ALL/MAID/CHAIR/SOUND/UPDATE 分类，
名称/说明/文件名/keyword 搜索，以及三类包共享的当前/旧版 CRC 状态、校验后更新、删除、网站和打开目录。
改名或多份旧 ZIP 统一关联，当前 CRC 优先；同名未知文件显示冲突并禁用覆盖/删除。
状态扫描和文件操作在后台执行，界面缓存结果，成功或失败后重扫；第二页资源行与分类按钮 ID 分离。
仍缺四卡片布局、数值进度和完整详情；下载时不能返回，已有全页下载状态提示。
三类安装、更新和删除均须重启客户端加载，成功提示已注明此适配边界；功能专项见 `TESTING.md` 第175节。
完整管理及服务端指定资源包仍由既有总待办跟踪，不能标记全页完成。

证据：L `gui/GuiMaidPackDownloads.java`、`client/resource/MaidPackDownloads.java`；
U `client/gui/entity/ModelDownloadGui.java:62`/`:80`/`:92`/`:142`。

### UI-08（中，P4）：狐卷轴缺维度分组与距离信息

上游400×208，维度侧栏、每维度五卡片、同维度距离/跨维度提示及独立追踪按钮；
本端跨维度平铺七条名字/坐标/数字维度按钮，点条目立即追踪并关闭。
数字维度是平台适配，但不要求同时去掉分组和距离信息。追踪消息的归属、手持卷轴和 UUID 校验已有实现。

证据：L `client/gui/GuiFoxScroll.java:29`/`:67`、`network/FoxScrollListMessage.java:20`；
U `client/gui/item/FoxScrollScreen.java:19`/`:73`/`:103`。

### UI-09（低，P4）：隙间过滤物品槽的接收规则较宽

上游过滤槽 `mayPlace` 调 `EntityMaid.canInsertItem`；本端 `WirelessIOInventory.isItemValidForSlot` 恒为 true，
容器使用普通 Slot，因此界面可放入上游拒绝的女仆背包黑名单物品。
这是过滤物品槽校验差距，不能据此声称实际传输已经绕过全局黑名单。

证据：L `gui/WirelessIOInventory.java:103`、`gui/WirelessIOContainer.java:29`；
U `inventory/container/other/WirelessIOContainer.java:108`。

### UI-10（中，P4/P5）：主界面侧栏和扩展事件

手册/全局设置从上游(+251,+37)起的26×24侧页签改成(+258,+4)/(+258,+29)的16×16图标，
不画侧栏底板，窄屏时直接不添加。下载入口已明确搬到模型浏览器。
上游 `MaidContainerGuiEvent.Init/Render/Tooltip` 及按钮映射在本端没有对应 API/事件发布，影响附属扩展。

证据：L `gui/AbstractMaidContainerGui.java:410`/`:435`；
U `client/gui/entity/maid/AbstractMaidContainerGui.java:136`/`:176`/`:180`/`:484`/`:735`/`:744`、
`api/event/client/MaidContainerGuiEvent.java:13`。

## HUD 与物品悬停预览

| UI | 结论及证据 |
|---|---|
| 女仆交互提示 | 基本布局对应：准星右侧物品+图标+换行文本，九类配置及特殊提示已有实现；旧版无调试棒/旁观模式，KubeJS 排除。L `client/overlay/MaidTipsOverlay.java:48`/`:61`/`:77`；U 同路径 `:49`/`:98`。 |
| P 点 HUD | 基本对齐：手持御币时在(5,5)画图标，(20,10)画两位小数数值。L `client/event/ShowPowerEvent.java:25`；U 同路径 `:27`。 |
| 扫帚无法飞行提示（UI-11，中，P4） | 缺失上游无女仆乘客时的中央图标+150px提示。U `client/overlay/BroomTipsOverlay.java:34`；L 无对应实现，`ClientProxy.java:322` 注册的背包键/下车键/携带提示不能替代该 HUD。 |
| 抱起女仆提示 | actionbar 文案及触发已有对应；旧版无 Narrator。L `client/event/MaidCarryHint.java:21`；U `event/maid/SaddleMaidEvent.java:49`。 |
| 棋谱预览 | 五子棋/象棋/国际象棋的 Shift 图形预览通过 GTNHLib tooltip 事件实现；将棋排除。L `client/event/BoardStateTooltip.java:27`/`:54`；U `client/tooltip/ClientBoardStateTooltip.java:58`。 |
| 照片/魂符的女仆图形预览（UI-12，中，P4/P5） | 本端未接上游70px人物模型+名称图形 tooltip，照片主要保留空数据提示、魂符保留文本。L `item/ItemPhoto.java:71`、`item/ItemSmartSlab.java:197`、`item/AbstractStoreMaidItem`；U `item/AbstractStoreMaidItem.java:56`、`client/tooltip/ClientMaidTooltip.java:63`/`:73`。 |
| 野餐篮内容预览（UI-12） | 上游横向显示已存物品图标，本端仅显示食物格数和说明。L `item/ItemPicnicBasket.java:161`；U `item/ItemPicnicBasket.java:69`、`client/tooltip/ClientItemContainerTooltip.java:52`。 |

## 已有适配边界和排除项

- Cloth：使用内置 v11 适配层，不要求安装独立 Cloth；上游缺依赖的 `client/gui/mod/ClothConfigScreen` 警告页无需复刻。
  远程服只读，部分配置重启生效；Curios、弩、三叉戟、枪械和 AI 等不可用项目显示禁用占位，不是功能完成证明。
  L `compat/cloth/MenuIntegration.java:39`/`:203`、`compat/cloth/GlobalAIIntegration.java:20`、`clothconfig2/gui/ClothConfigScreen.java:1281`。
- 手册：内置阅读器取代独立 Patchouli，缺依赖 `PatchouliWarningScreen` 无需复刻。
  L `patchouli/client/book/gui/GuiBook.java:41`/`:73`/`:171`、`BookPages.java:85`/`:178`；
  配方/物品 ID 按本端改写，世界投影、进度锁、编辑器、通用第三方书籍 API 已在待办说明。
- `entity/maid/ai/` 的聊天、历史、设定、LLM/TTS/STT 设置中心、服务站点编辑及配置页遵守 PLAN 非目标，不另列待实现 UI。
- `compat/curios/client/CuriosContainerScreen`、YSM 专用模型入口与现代模组集成按 PLAN 排除；独立女仆饰品页已单独审计。
- `mod/OptifineScreen` 没有移植，目标渲染栈使用 Angelica；这是兼容提示差异，不要求为视觉对齐引入 OptiFine。
- 1.20 声音字幕、旁白和文本组件/渲染 API 的差异属于平台边界；1.7.10 的等价消息、容器、声音路径不能按类名缺失计为功能缺失。

## 资源与验证范围

对 `assets/touhou_little_maid/textures/gui/` 全目录做同路径 SHA-256 比较：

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

本轮验证：逐屏静态对照、主要消息和容器链复核、资源哈希核对；JDK 25 执行
`gradlew.bat build --offline --no-problems-report --no-configuration-cache`，
`BUILD SUCCESSFUL in 1m 49s`，Spotless / Checkstyle 通过，`git diff --check` 通过。
构建日志在本地 `_work/ui-alignment-build.log`；API JAR 降级阶段仍输出部分实现类找不到的诊断，
最终任务成功，本轮没有更改或验收该构建路径。测试任务为 `NO-SOURCE`，不表示新增运行测试通过。
没有启动两套游戏做同分辨率截图对比，也没有新增全屏幕真实点击或多人运行验收。
当前 `src/smoke/.../MaidClientSmoke.java:270` 只直接打开主界面、女仆配置、模型和声音四屏，
检查当前 screen 对象并截图；该结果不能扩大为所有页面、正常入口和像素对齐通过。

建议后续按 UI-01 → UI-02/03/04/05 → 背包布局 → 模型/下载/狐卷轴 → HUD/tooltip/扩展事件拆为可编译切片。
运行验收应覆盖实际道具/实体入口、返回链、resize 草稿、GUI 比例、长文本、资源重载及服务端往返。
