# 移植待办（canonical backlog）

规则：任何发现的 API 降级、依赖缺失、行为差异都记录在这里，并标注阶段。
完成的条目不删除，改为 `[x]` 并备注验证方式。

## 上游差距复核（2026-11-29）

基准为 `UPSTREAM.md` 锁定的 1.5.3 / `8a3ac5e9`。以下新增状态来自当前源码与
`ref/upstream-1.20/` 的静态对照；后续实现和新增运行验证单独注明。历史 `[x]` 只表示该条描述的
适配或验证已经完成，不表示整个系统与上游完全等价；后续功能差距按本节未勾选项跟踪。

### 可继续补齐的功能与行为

- [x] P6：自动女仆备份与恢复。上游 `world/backups/MaidBackupsManager`、
      `EntityMaid#tick` 和 `command/subcommand/BackupCommand` 提供定期 NBT 备份、
      旧备份轮换及 `/tlm backup` 查询 / 恢复照片，默认间隔 180 秒、保留 3 份。
      已接入服务端 UUID 错峰、独立压缩 NBT 文件、主人索引及等级 2 管理员命令；
      默认间隔和份数与上游一致。两个独立 JVM 已验证轮换、重启读取、归属 / 权限、
      照片 NBT、实际放置及未加载原实体的重复 UUID 保护，见 `TESTING.md` 第 170 节。
      P6 降级：通过主世界 `ISaveHandler` 定位 `data/maid_backups`，使用 1.7.10
      `writeMountToNBT` / `CompressedStreamTools`，维度为数字、名称为普通文本；不把 1.20 实体 NBT 当作兼容格式。
      主线程深复制快照后单线程异步写盘，临时文件提交成功后才更新索引，正常停服等待队列。
      文件名增加毫秒与进程内单调时间，避免同秒覆盖；损坏索引保留原样且不阻止轮换，须管理员修复索引后恢复列表。
      照片放置显式使用目标维度；先从持久索引加载原区块查重，不可用维度按保守策略拒绝恢复。
      验证为精简开发专用服，不覆盖完整 GTNH 整包、真实客户端点击和断电时的存储设备持久性。
- [ ] P4 / P5：在线资源包完整管理。本端 `client/resource/MaidPackDownloads` 仅接收
      含 `maid` 类型且具有 `maid_model.json` 的 ZIP，目标同名文件已存在时拒绝安装；
      `GuiMaidPackDownloads` 尚无上游 `ModelDownloadGui` 的坐垫 / 音效分类、搜索、
      更新检测、更新和删除。已有本地坐垫 / 音效包加载不受此项影响。
- [ ] P4 / P5 / P6：服务端指定资源包下载。上游 `ServerConfig.CLIENT_PACK_DOWNLOAD_URLS`、
      `ClientPackDownloadEvent` 和 `ClientPackDownloadManager` 会在读取服务端配置时
      按 URL 下载客户端包。本端尚无对应配置同步与下载入口，现有固定目录下载器不覆盖此流程。
- [ ] P2 / P5：召唤箱专用模型与展开动画。本端 `RenderEntityBox` 仍以染色陶瓦拼接箱体，
      折叠阶段直接切换为平板；尚未接入上游 `EntityBoxRender` / `EntityBoxModel` 的
      `cake_box` 模型、独立贴图和侧板渐进展开动画。现有召唤、两步开箱和掉落逻辑已实现。
- [ ] P3 / P5：家庭餐 / 野餐完整进食流程。本端 `EntityAIMaidHome#eat` 按库存顺序选择，
      直接取出食物并以 `NO_HAND` 即时消费；上游 `MaidHomeMealTask` 随机选择候选食物，
      检查双手与背包空间、暂存原持物并换入食物，再由 `DefaultMaidHomeMeal` 开始用物。
      尚需对齐手持食物、完整进食、原物恢复及无空间时的中止反馈。
- [ ] P3：游泳碰撞箱与通行能力。本端 `EntityMaid` 保持 `0.6 × 1.8` 的站立尺寸，
      `MaidSwimPathFinder` 按当前碰撞箱检查路径；上游 `MaidSwimManager` 在游泳时使用
      `0.6 × 0.6`。已有游泳姿态及水下寻路仍不能通过同样的低矮水道，须补尺寸切换与离水恢复验证。
- [ ] P2 / P6：补齐第三方功能背包契约。本端 `api/backpack/IMaidBackpack` 目前提供 ID、
      物品、容量和穿脱回调；上游另有自定义卸下物品、墓碑处理、专用持久化数据、GUI、
      模型 / 纹理和物品偏移钩子。本端 GUI 及特殊数据仍按内置 ID 分派。
      七种内置背包已经实现；待补的是第三方完整功能背包的等价扩展能力，见 `EXTENSIONS.md`。
- [ ] P2 / P6：祭坛自定义实体 / NBT 产出。本端 `AltarTweaker.addRecipe` 只允许物品产出，
      `AltarRecipe.Output` 限定 ITEM / BOX / MAID / LIGHTNING，复制标签固定为 `MaidInfo`。
      上游 `AltarRecipeSerializer` / `AltarRecipe` 支持任意实体及附加 NBT、`copyInput` 和
      可配置 `copyTag`。43 条内置配方已有实现，待补的是自定义配方表达能力与对应脚本接口。

建议按自动备份、资源包管理与服务端下载、召唤箱外观、进食 / 游泳行为、扩展契约的顺序拆成可编译切片。

### 已知适配边界与范围排除

- P3：钓鱼采用 1.7.10 Forge 鱼获池和简化状态机，没有上游 1.20 的开阔水域判定；
  水下寻路已有三维搜索与上岸切换，但仍限制为 16 格、24 步、1024 个搜索节点。
- P3 / P6：普通食物效果、金苹果、药水和用餐扩展入口已接入；要求 `EntityPlayer` 的
  任意模组食用钩子不能通用执行，须经 `IMaidMeal` 等入口专门适配。
- P5：旧 JS 动画使用受限桥接及指令预算，基本动作已支持，不提供任意 Java 类访问或完整 Nashorn 兼容。
- P4 / P5：内置手册已可阅读，祭坛使用二维分层图；Patchouli 的世界投影、进度锁、编辑器及
  通用第三方图书注册 API 未移植。1.7.10 也没有上游的原版声音字幕系统。
- P2 / P6：现代结构战利品来源缺少对应目标；通用 P 点只覆盖现有原版填箱 / 发射器入口，
  模组直接写库存的独立生成器需要专门适配，详见 `COMPATIBILITY_AUDIT.md`。
- 弩、三叉戟、采蜜、LLM / TTS / STT、将棋、自定义弹幕 / 符卡脚本及缺失现代模组的集成继续按
  `PLAN.md` 和任务系统条目处理，不因本次复核自动扩大移植范围。NEI、Waila 和饰品槽的既有替代实现保留。

### 性能待优化

- [ ] P6：改善大量活动女仆同屏时的客户端帧率与 tick 尖峰。已有完整包同配置记录中，
      1 / 50 名活动女仆分别为 57.18 / 8.73 FPS，平均 tick 为 11.501 / 20.723 ms。
      详见 `TESTING.md` 第 162 节；该项表示现存性能限制，没有上游同场景对照，不能据此量化相对上游的退化。

## P5 — 内置与模型包同名模型外观（2026-11-29）

- [x] 五款内置酒狐与随附 Gecko 包对应条目的几何、贴图、动画及缩放一致；JSON 字节差异仅为换行。
      外观差异来自目录 / ZIP 纹理上传误开 blur：内置实际为 GL_NEAREST，模型包为 GL_LINEAR。
      FilePackTexture 与 ByteArrayTexture 恢复上游的 blur=false、clamp=false，也覆盖自定义坐垫。
      原生客户端五组固定姿态像素对照全部一致，ZIP 采样检查及 JDK 25 完整构建通过，见 TESTING.md 第 169 节。
- [x] 手办 / 雕像的成熟版、JK 辅助骨骼隐藏规则改按基础模型缓存键匹配，同时覆盖内置短 ID、
      对应 geckolib 命名空间条目及复用几何的纹理变体；保留其他命名空间的自定义模型行为。
      不修改模型资源、模型 ID 或存档。五组静态渲染对照包含这两款，验证见第 169 节。

## P5 / P6 — 附件与第三方兼容收尾（2026-11-29）

- [x] P5：头饰按每个模型 Head 的主要实体网格计算中心、尺寸和顶面，替代统一高度。
      骷髅头沿用 1.7.10 原生皮肤 / SkullOwner 渲染，修正重复 Y 翻转；头顶展示方块跟随实际顶面，
      植物使用原生交叉面方块几何，避免手持图标旋转导致悬空。无实体头部网格时保留标准半格头部回退。
      保留 show_custom_head、模型动画及纹理变体。259 个注册模型（含变体）逐个检查，257 个允许头饰；
      真实客户端渲染、17 页前后视图和七种背包检查见 TESTING.md 第 167 节。
- [x] P5：旧 Bedrock 的 backpackPositioningBone 映射为 BackpackLocator；缺少定位点的旧人形模型
      在颈部下方 3 模型像素建立躯干子定位骨骼，随躯干姿态移动。修复旧模型不绘制背包、背部物品落在根部的问题。
      已有 Gecko 定位点及旧包显式定位点优先；不改变资源文件、模型 ID 和存档。
      背部物品三轴位移、隐藏、七种背包矩阵恢复与 Et Futurum 两种底色的真实图案横幅通过，见第 167 节。
- [x] P6：新增可选 Storage Drawers 2.2.31 控制器 / 从属控制器 / 抽屉适配，读取真实缓存组件，
      无效或未加载组件暂停；GUI 包装器通过 IChestType.getInventoryIdentity 还原到原抽屉身份。
      InventoryStorage 含客户端 RenderItem 字段，普通 getDeclaredField 会连带解析客户端类；
      使用定向 MethodHandle getter 避免专用服类加载错误。真实模组专项见第 168 节。
- [x] P6：新增可选 EnderStorage 1.8.9 共享频率库存适配。绑定箱、远端同频箱和末影袋使用共同身份，
      读取服务端共享打开计数，任意同频查看者打开时暂停，异频不阻止传输。无新增硬依赖，见第 168 节。
- [x] P6：载具跟随、Brain 骑乘活动和客户端提示改用 IMaidVehicle / VehicleManager 共同入口，
      通过 ILittleMaid.addMaidVehicle 注册原生载具 / 座位映射。内置保留真实 Et Futurum 双人船适配，
      本端扫帚继续使用专用副座。扩展注册、满座拒绝、下船及单座箱船边界见第 168 节。
      范围为 GTNH 2.9.0 已核对模组和显式注册的扩展，不把单座交通工具增加为多人载具，
      也不反射猜测未知模组的乘客或库存字段。第三方新增版本仍需按接口接入和验证。

## P5 — 动画定位附件（2026-11-29）

- [x] 修正 `RenderMaid` 在骨骼层绘制附件时重复叠加骨骼动画位移的问题。
      骨骼递归已应用 position，附件只需移回 pivot；双手物品、头饰和背部附件共用该矩阵入口。
      原生客户端矩阵夹具先复现右手附件应移动 0.5 格却移动约 1.082 格的故障，修复后双手和头饰的
      15 组检查通过，包含父骨骼变换、隐藏和矩阵栈恢复。JDK 25 完整构建及既有客户端回归通过，见 `TESTING.md` 第 166 节。
      该修复处理通用坐标偏差，不替代逐模型的头饰高度校准或背部附件专项。
- [x] 核对锁定上游的额外手部定位边界：`ILocationModel.extraLeftHandBones/extraRightHandBones`
      默认返回空列表，`AnimatedGeoModel` 没有覆盖实现；仅 `GeckoLayerMaidHeld` 预留读取入口。
      不把额外命名骨骼视作锁定上游自带功能，也不自行约定数字后缀；第三方专用模型实现需要单独对接。

## P6 — 无线 IO 复合库存保护（2026-11-29）

- [x] 为 `IChestType` 增加默认方法 `getInventoryParts`，让包装 / 复合库存适配器提供真实底层库存身份。
      自动传输在事件发布前检查各组件的打开人数、GUI 槽位引用及与女仆自身库存的重叠；
      任一组件打开或组件集合暂不可用时暂停，关闭或恢复后继续。搬运仍通过原库存视图，保留侧面权限和过滤规则。
      原有单库存适配器默认返回自身，无须修改。契约与第三方接入要求见 `EXTENSIONS.md`。
      新增场景先复现旧实现漏检打开组件的问题；修复后 JDK 25.0.5.1 完整构建及 39 组专用服检查通过，
      包括物品守恒、NBT、取消事件、双向暂停 / 恢复、无关 GUI 和自身库存重叠拒绝，见 `TESTING.md` 第 165 节。
      此项完成通用扩展契约和夹具验证，不表示所有第三方复合库存均已接入；本轮未重跑真实 IronChest 或完整包。

## P2 — 注册与内容收尾（2026-11-29）

- [x] 复核锁定上游 `init/InitItems`、`init/InitBlocks` 与本端 `ModItems`、`ModBlocks`：
      73 个上游物品 ID、16 个方块 ID 和 15 类 TileEntity ID 均有对应注册，没有清单缺项。
      本端另外保留内置手册及祭坛、雕像的隐藏 ItemBlock；野餐篮使用 `picnic_basket` 物品 ID，
      方块使用 `picnic_mat` ID。`PLAN.md` 的 P2 物品、方块总项据此及既有核心行为专项改为完成。
      本次源码清点与既有运行验证的区别见 `TESTING.md` 第 164 节；平台差异继续保留在本页。
- [x] 按当前调用路径更新战利品独立追加、棋盘客户端异步计算和祭坛失败保留材料的描述。
      历史测试结果保留原日期；已缺失的本地证据不作为本次复验通过，证据状态见 `TESTING.md` 第 164 节。

## P5 / P6 — 视觉对齐（2026-11-29）

- [x] P5：女仆主手原版鱼竿按真实鱼钩状态切换抛竿贴图，收竿或切换任务后恢复。
      1.7.10 用 `EntityLivingBase#getItemIcon` 和 `ItemFishingRod#func_94597_g` 替代上游
      `ItemPropertiesMixin`；鱼钩通过已有的主人 DataWatcher 在两端关联女仆，不增加同步包或存档字段。
      副手和展示副本继续使用未抛竿贴图。完整构建与真实钓鱼 AI / 客户端同步专项通过，见 `TESTING.md` 第 163 节。
- [x] P5 / P6：背负女仆时，对齐上游 `HumanoidModelMixin` 的双臂姿势。
      1.7.10 在 `ModelBiped#setRotationAngles` 末尾设置双臂俯仰 -65°、左右偏航 +10° / -10°，
      同时覆盖原版护甲模型。下车后复用模型会恢复，非女仆乘客与非玩家载体不受影响。
      完整构建、原生模型角度及骑乘同步专项通过，见 `TESTING.md` 第 163 节。
- [x] P5 / P6：酒狐挂画接入原版挂画的随机选择、2×3 格尺寸、四向表面检查、NBT、生成包和原版挂画掉落。
      1.7.10 使用 Forge `EnumHelper.addArt` 替代 `PaintingVariant`；内部画名为 `tlm_wine_fox`，
      避免超过原版生成包的 13 字符限制，不新增物品、实体类型或网络消息。
      上游图片保持原始 64×96 像素与 CC BY-NC-SA 4.0 署名，渲染按 32×48 逻辑像素生成至少 512×512 图集，
      保留原图分辨率；画背和边缘来自当前资源包的原版图集，资源重载时重建，其他画作沿用原渲染。
      完整构建、四向同步 / NBT、6144 像素逐点检查、资源重载和实际画面检查通过，见 `TESTING.md` 第 163 节。

## 上游对齐收尾（2026-11-27）

参照 `docs/UPSTREAM.md` 锁定的 1.5.3 / `8a3ac5e9`，沿用 `docs/PLAN.md` 的范围。
本节将历史总项拆成可验证切片；标记完成必须附构建和专项验证结果。

- [x] P3：矿井、地牢和要塞走廊背包改为独立追加抽取，保持原版奖池及已有物品不变。
      矿井小 / 中 / 大 / 空结果权重为 3 / 9 / 4 / 50；地牢熔炉 / 工作台 / 空为 1 / 1 / 8；
      要塞走廊末影背包 / 空为 1 / 4。JDK 25 完整构建及精简集成客户端专项通过，
      覆盖全部 66 / 10 / 5 种结果、同种子原有槽位和满箱保护，见 `TESTING.md` 第 142 节。
- [x] P3：箱子和钓鱼 P 点改为独立附加奖励，明确 1.7.10 可覆盖的生成入口，避免重复奖励。
      1.7.10 的通用入口为 `WeightedRandomChestContent` 两个填充方法；原版玩家鱼钩返回单个物品，
      需要在保留原掉落的同时单独生成额外物品。女仆鱼获列表在 `MaidFishedEvent` 前追加，以保留取消语义。
      宝箱 / 发射器每次填充有 1/3 概率追加 1–2 个 P 点；钓鱼只在垃圾类别独立以 1/10 概率追加一个。
      出生奖励箱保留固定 3–9 个奖励，通用追加只执行一次。模组直接写库存、完全替换原版玩家钓鱼回收方法
      或独立实现鱼钩的路径需要由对应扩展适配，不强行拦截任意库存或实体生成。
      JDK 25 完整构建和精简集成客户端专项通过，含实际原版玩家鱼钩回收，见 `TESTING.md` 第 143 节。
- [x] P5：外部语音包加载、资源重载、选择与试听，以及服务端语音包 ID 校验。
      适配 `assets/<namespace>/maid_sound.json` 和 `sounds/maid/<category>/<event><number>.ogg`，
      用原生资源包提供音频流及生成的声音事件，保持上游的语音复用规则。
      服务端只校验 1–64 字符的合法命名空间，不要求安装客户端音频包；缺失的客户端包保持上游静音行为。
      P5 API 差异：1.7.10 `SoundHandler` 注册时仅调用 `getResource` 检查存在性，不读取或关闭流。
      自定义资源包因此延迟到首次读取才打开文件，避免 Windows 下 ZIP 被存在性检查长时间占用。
      原生声音引擎会对空事件和未知包报警：空事件使用内置静音 OGG，未安装包在客户端播放事件中静音，
      保留上游缺失语音缓冲区时的表现，并避免重复告警。分类字符串 neutral 在 1.7.10 对应 SoundCategory.ANIMALS。
      JDK 25 完整构建和文件夹 / ZIP 精简客户端专项通过，含原生事件复用、选择消息、NBT 与重载，
      见 `TESTING.md` 第 144 节。基础语音不依赖独立音频解码库。
- [x] P4 / P5：声音页对齐 31 个事件的 13 / 13 / 5 分页，沿用上游四包两栏布局。
      浏览和试听不修改女仆，点击应用才发送选择；分别显示浏览选中边框和当前使用标记。
      包名、作者、版本、日期、说明与竖排动态图标已接入，JSON 元数据翻译随资源重载更新。
      网址按钮经原生确认界面打开，只允许 HTTP(S)；制作人员按钮试听浏览中的包。
      界面保持打开时移除包会清除失效选择、控件和越界页，恢复包不自动选择或应用。
      P5 API 差异：1.7.10 TextureManager 删除 GL 纹理后仍保留缓存条目，需另移除已失效语音图标的
      SimpleTexture 条目；不处理图集或动态纹理。内置事件从原文件名恢复原始样本后再套用上游复用规则，
      缺失声音计数为 0，静音占位不计入可用数量。历史生成脚本的额外 EMPTY_FALLBACKS 不再参与运行时。
      JDK 25 完整构建和精简原生客户端专项通过，已检查两张实际界面截图，见 TESTING.md 第 145 节。
- [x] P5：清理 sounds.json 生成器的历史 EMPTY_FALLBACKS，使静态资源和当前上游静音行为一致。
      62 个内置事件现含 1786 个有效样本引用和 10 个静音占位，8 个共享音效保持不变；
      重复生成内容一致。运行时重建语音池时保留原 JSON 样本对象，保留 31 项长音频的流式标记。
      JDK 25 完整构建和原生声音池逐样本检查通过，语音 GUI 与重载回归通过，见 TESTING.md 第 146 节。
- [x] P3 / P6：接入 ILittleMaid / LittleMaidExtension 的 FML 注解发现和已有注册器生命周期。
      preInit 仅收集类名，按类名排序去重；postInit 在内置和其他模组 init 完成后实例化一次，
      按上游注册器顺序调用九组共同回调，客户端另外接入实际提示覆盖层。
      原有静态注册 API 保留，开放背包注册。无效扩展逐项记录并跳过，已加载扩展的回调失败仍中止启动。
      P3 API 差异：1.7.10 无上游 Brain 类型，IExtraMaidBrain 改为在每只女仆首次服务端 AI tick 的
      setup 中注册独立 EntityAIBase、传感器和运行时记忆；保留已有 MaidBrainSetupEvent 入口。
      已核对 FMLPreInitializationEvent#getAsmData 和 ASMDataTable 的实际源代码。
      JDK 25 完整构建、精简集成客户端及独立 Temurin 25 专用服专项通过，见 TESTING.md 第 147 节，
      接口用法和生命周期差异见 EXTENSIONS.md。
- [x] P3 / P6：补齐扩展任务数据、气泡、容器及客户端渲染 / 动画回调。
      TaskDataKey 支持 NBT 往返、专用同步序列化和新追踪玩家快照；IChestType 接入无线 IO，
      IMaidChatBubble 在 DataWatcher 中同步带类型的 payload；客户端扩展接入模型层和 Gecko 动画状态。
      `MaidTypeNameEvent` 及可取消的 `RenderMaidEvent` 已发布。JDK 25 完整构建通过；
      精简客户端验证 task data NBT / 同步、事件和类型气泡回调，独立专用服验证共同注册和服务端类加载，
      见 `TESTING.md` 第 152 节。容器 adapter 注册优先级已由回调夹具覆盖，实际无线 IO 搬运整合验证见第 158 节。
- [x] P3 / P6：移植 `MaidTickEvent` 和 `MaidTombstoneEvent`，保留 Forge 取消语义；
      tick 取消跳过女仆实体更新但不阻止 World 递增 `ticksExisted`。墓碑事件在内容收集后、
      生成前发布；取消时由监听器接管物品，Forge 实体加入被拒时仍回退掉落并清理索引。
      客户端、集成服与独立专用服专项通过，见 `TESTING.md` 第 148 节。
- [x] P3 / P6：移植非取消的 `MaidAfterEatEvent`，在食物效果处理后发布单件食物副本。
      覆盖定时进食、居家即时餐和主人喂金苹果；1.7.10 食物完成钩子要求玩家，故由女仆的实际消费路径发布。
      即时居家餐补齐 `ItemFood` 的附加效果。集成客户端专项通过，见 `TESTING.md` 第 149 节。
- [x] P3 / P6：移植 `MaidBackpackChangeEvent.PutOn` / `TakeOff`，覆盖玩家操作基础及扩展存储槽。
      Forge 1.7.10 注册监听器会反射实例化事件，父事件须保留为非抽象类，父类型订阅才能收到子事件。
      Shift 取出避免发布原地减空的堆叠或重复回调，使用实际转移数量并保留 NBT；数量合并不发布放入事件。
      装备、玩家末影箱、背包专用功能槽及直接库存操作保持各自入口；专项见 `TESTING.md` 第 150 节。
- [x] P3 / P6：移植非取消的 `MaidEquipEvent`，服务端六个女仆装备槽通过
      `MaidInventory` 的整数索引报告变化；1.7.10 没有上游 `EquipmentSlot` 类型。
      覆盖直接设置、部分取出和关闭取出，背包格排除；NBT 恢复静默加载。
      已验证原版钓鱼附魔查询、六槽同步消息编解码、带附魔物品 NBT 往返及完整 Brain 回归，
      见 `TESTING.md` 第 151 节。
- [x] P3 / P6：移植 `MaidTypeNameEvent` 和客户端 `RenderMaidEvent` 的取消 / 名称语义。
      前者参与无自定义名称时的 `getCommandSenderName` 解析；后者取消时跳过本端模型、名称标签和气泡绘制。
      客户端事件路径及服务端名称覆盖专项见 `TESTING.md` 第 152 节。
      `ConvertMaidEvent` 见下方 P4 / P5 外观条目。`AddJadeInfoEvent`、`AddTopInfoEvent`
      和 `RegisterKubeJSEvent` 属于 `PLAN.md` 的范围排除。
- [x] P3 / P6：将原生装备的主手和四个盔甲槽接入 `MaidInventory`。
      原版按主手、靴、腿、胸、头排列，副手仍走女仆六槽同步。原版盔甲查询读取实际装备。
      服务端装备变化立即更新属性。原版 tick 按同一修饰符 UUID 更新，近战伤害直接读取属性值。
      存档统一写 `MaidInventory`，读取旧 `Equipment` 时用来补充未占用的原版槽。
      JDK 25 完整构建与精简集成客户端通过，见 `TESTING.md` 第 153 节。
- [x] P4 / P5：气泡全局显示、表情检查间隔与权重、原版外观、新妖精模型和无敌粒子接入 Forge 配置。
      服务端按日程和伤害事件触发颜文字，叠加两种权重时允许同时为零。客户端同步一个气泡，
      可以从启用的文件夹或 ZIP 资源包加载 PNG / GIF，资源重载时释放 GIF 纹理。
      1.7.10 没有上游数据包系统，颜文字表从模组资源读取。原版史莱姆、岩浆怪和经验球使用客户端渲染器，
      经验瓶和 Et Futurum 图腾使用原生物品图集。新妖精模型覆盖成年与幼年，支持切回旧模型。
      无敌标记沿用旧存档的 `MaidInvulnerable` 键，并同步给客户端以绘制原版 portal 粒子。
      `ConvertMaidEvent` / `IMaid.convert` 与外部渲染器已接入，适配方式见 `EXTENSIONS.md`。
      其余只读项对应 Curios、未移植的弩 / 三叉戟 / TaCZ 枪械、悦灵的掠夺者前哨生成、
      上游 OptiFine 警告和全局 AI 服务。验证见 `TESTING.md` 第 155 节。
- [x] P5：载具及乘客支持 `vehicle#` / `passenger#` 动画条件，优先匹配显式实体 ID。
      1.7.10 通过资源包 `assets/<namespace>/tags/entity_types/` 读取标签，兼容旧版实体名和 Forge 注册 ID。
      饥饿值为默认 20 的同步属性，`ysm.food_level` 读取其整数值。
      从锁定上游生成 15 份附加 `.lang`，保留 1.7.10 名称、既有中英文及英语回退。
      验证见 `TESTING.md` 第 155 节。
- [x] P6：容器类型扩展和多乘客载具适配边界，核对 GTNH 实际依赖 API。
      容器扩展以 Forge 1.7.10 `TileEntity` / `IInventory` 为契约，非 `IInventory` 容器须由扩展提供包装；
      普通 GTNH 库存没有额外的容器屏幕 API 依赖。Et Futurum 2.6.65 的双人船通过反射适配，
      已核对 `EntityNewBoat#getPassengers/hasSeat/addToBoat` 和 `EntityNewBoatSeat#getBoat`，并实测
      主副座共乘、满座拒绝及主人下船后的女仆离座。扫帚使用本端专用副座，其他多座载具通过后续 IMaidVehicle 入口扩展。
      容器注册优先级由扩展夹具覆盖；IronChest 6.1.13 可选适配与实际库存搬运已通过第 158 节专用服专项。
      后续已接入 IMaidVehicle 注册器并核对目标包的单座 / 多座边界，见 `TESTING.md` 第 168 节。
- [x] P6：完成 JSON、兼容类、Mixin 与历史差异复核，区分已适配、范围外和真实缺项。
      2026-11-29 记录见 `docs/COMPATIBILITY_AUDIT.md`；视觉对齐与实体组件拆分的后续完成情况分别见本页对应条目。
- [x] P3 / P6：建立仓库内可重复的 Brain 串行回归并完成运行。
      同一实体完成工作餐、WORK / REST / IDLE / PANIC、水下脱险、第 650 tick 真实近战、保存、
      18 个任务切出及坐姿 / 骑船流程。原始伤害和攻击属性为 8，僵尸护甲后伤害为 7.36。
      种子 0 / 1 的主流程及最终种子 2（另含四种死亡物品守恒）通过；最终记录 CORE 1280 tick、WORK 重置 21 次。
      历史 tick 550 / 650 失败仍保留在 `TESTING.md` 第 30 节，新夹具不声称找到了已缺失旧夹具的具体根因，
      也不把无材料的任务切出检查等同于各任务完成工作。覆盖与脚本见第 160 节。
- [x] P3：水下脱险错位出口场景完成多种子重复验证。
      JDK 25.0.4 专用服使用仓库内夹具，以不同种子和起始位置运行真实女仆 AI；3 次均穿过隔墙和错位出口，
      在 75 / 90 / 85 tick 内恢复至 300 空气，最低氧气为 6 / -9 / -4，生命值均保持 20，且早于原版 -20 溺水伤害阈值。
      脚本与复跑结果见 `TESTING.md` 第 159 节；该场景不替代完整 Brain 串行回归。
- [x] P6：完成无线 IO 的实际库存搬运专项，包含 IronChest 6.1.13 可选适配。
      JDK 25.0.4 专用服无 IronChest 的 24 组、有真实 6.1.13 JAR 的 31 组检查通过。
      覆盖原版单 / 双箱、非 IInventory 扩展容器、原生 100 tick 搬运、满箱与部分合并、NBT、
      双向取消、物品守恒、容器 / 女仆界面打开时暂停及关闭恢复、侧面权限、距离和未加载区块。
      真实 IronChest 还验证适配器优先级、玩家距离权限及原生开箱人数；脚本和夹具已纳入仓库。
      P6 运行差异：RFG 2.0.5 的本地 JAR 反混淆使用 `modUtils.deobfuscate`，非历史示例的 `rfg.deobf`；
      IronChest 仅由专项 init 脚本加载，未加入生产依赖。见 `COMPATIBILITY_AUDIT.md` 和 `TESTING.md` 第 158 节。
- [x] P6：完成存档、双客户端同步及完整 GTNH 包下活动女仆性能与客户端帧率回归测量。
      2026-11-29 当前 / 旧装备格式跨进程 Anvil 迁移、双客户端权限 / 同步及断线重连通过，见 `TESTING.md` 第 161 节。
      完整本地 GTNH 实例的隔离副本保留 243 个生产 JAR，另加测试 JAR；相同配置顺序测量 1 / 50 名活动女仆，
      平均 tick 为 11.501 / 20.723 ms、峰值 311.613 / 614.837 ms，客户端为 57.18 / 8.73 FPS。
      50 名全部移动，82.1% 采样帧实际绘制女仆，每帧平均 34.58 次女仆渲染调用。
      完成标记表示回归与测量已完成，不表示大量女仆同时显示时性能达标；低帧率与尖峰仍是已知限制。
      配置、原始指标、清单及复跑入口见第 162 节；第 156 节的精简实例历史数据继续保留。

## 开发运行环境

- [x] P0：`setupCIWorkspace` 的三项 Scala 2.11 旧坐标限定从 Forge 官方 Maven 解析，
      避开 OvermindDL1 镜像连接超时。沿用 RetroFuturaGradle 的 `forge` 仓库和 JAR 回退，
      保留原依赖坐标、版本与 JAR 内容。

- [x] P0 / P6：`runClient` 从 Java 8 / LWJGL2 切换到 Java 25 / RFB /
      lwjgl3ify 3.0.42 / LWJGL 3.4.3，并加载 Angelica 2.2.43（版本对齐 GTNH 2.9.0）。
      复用 GTNHGradle 的现代 Java classpath 与 JVM 开放参数，forgePatches 与
      lwjgl3ify 主 jar 使用同一版本；Angelica 仅用于客户端开发，不增加发布依赖。
      `runServer` 保留原配置；显式现代 Java 客户端任务也加载 Angelica。
      独立 Angelica 配置必须排除其传递 GTNHLib，复用主 runtime 的 0.11.54，
      否则两个配置分别解析出不同版本并触发 FML duplicate-mod 页面。
      验证：`gradlew.bat spotlessApply build` 通过；普通 `runClient` 完成模组加载，
      Angelica 报告启动耗时 55.466 秒；日志确认 Java 25.0.4、LWJGL 3.4.3
      和 Angelica 的 LWJGL3 后端，不再出现 duplicate-mod 错误。
      本地日志：`_work/renderer-build-final.log`、`_work/renderer-run-client.log`。
- [x] P0 / P6：本机 Intel UHD Graphics P630 上，Angelica 2.2.43 默认
      `multi_draw_mode=INDIRECT` 进入世界后反复触发 `GL_INVALID_OPERATION`。
      `-PlwjglDebug=true` 将调用定位到 `MultiDrawElementsIndirect`；本地开发实例改用
      `DIRECT` 后复测通过。该设置仅在被忽略的 `run/client/config` 中验证，
      Intel P630 的完整 GTNH 包渲染尚无专项结论；后续 NVIDIA P106-100 完整包测量见
      `docs/TESTING.md` 第 162 节，不替代该硬件组合的验收。DIRECT 设置细节见第 2 节。

## 任务系统

- [x] P3 / P4 工作模式对齐（2026-11-22）：按上游 `entity/task/TaskManager` 的顺序注册，
      补齐弓兵、清雪、繁殖动物、钓鱼和游戏；拾取仍为 CORE 行为，旧 `pickup` ID 保留兼容，
      从切换列表隐藏。`IMaidTask#isHidden` 只控制显示，新增 `isAvailable` 控制运行时是否有实现，
      客户端列表过滤不可用模式，服务端切换拒绝不可用模式，相关旧 NBT 回退到 idle。
      弓箭使用 1.7.10 `EntityArrow`，消耗箭和耐久，保留力量 / 冲击 / 火矢 / 无限；
      `bowRange` 默认 48。清雪主手持 `ItemSpade` 才产出雪球并消耗耐久，空手仅清除。
      繁殖使用 `EntityAnimal#isBreedingItem` / `func_146082_f`，数量上限默认 50；
      接近上限时持攻击属性物品会清理可繁殖的成年动物，候选条件见下文繁殖任务记录。
      游戏模式通过已加载 `TileEntityBoard` 替代 POI，寻路到棋盘空位后落座，切换模式或离开
      WORK 日程后离座。按上游规则，玩家在女仆自行入座后才能正常对弈。
      钓鱼寻找椅子 / 船上的工作点，主手鱼竿在附近水面生成钓钩，收杆消耗耐久并产生物品和经验；
      P3 钓鱼扩展对应上游 `IFishingType`。注册项依次覆盖默认鱼竿判断，可自定义落点和鱼钩；
      任务提示、搜索、下钩和钓钩生命周期共用该接口。默认落点使用 1.7.10 水材质和上方空气，
      仍由 Forge `FishingHooks` 生成钓获。
      1.20 LootTable 改用 Forge `FishingHooks`，保留其他 1.7.10 模组加入的鱼获；
      等待 / 接近 / 咬钩为简化状态机，支持饵钓、海之眷顾、雨天和遮天影响，不含 1.20 开阔水域判定。
      钓钩不存档，模式 / 日程 / 主手鱼竿变化、离座或失去水面后清理；渲染复用原版粒子图集和 GL11 鱼线。
      未骑乘找座位的检查间隔对齐上游为 12–23 tick，骑乘后寻找水面的间隔为 100–199 tick；登船后保留 5 tick 过渡等待。
      验证：完整构建通过；Java 25 精简开发客户端真实 world tick 覆盖 18 个可见模式顺序、
      不可用任务拒绝 / NBT 回退、旧 pickup 存档兼容，以及新增五种模式的实际行为和离座清理。
      本地日志 `_work/task-smoke/run4.log` 输出 `TASK_SMOKE_PASS ALL CHECKS`；
      复跑方式及整包验收边界见 `docs/TESTING.md` 的工作模式回归章节。
- P3 范围外：弩、三叉戟、采蜜保留不可用任务 ID。核对本机
      `GT_New_Horizons_2.9.0_Java_17-26.zip`（242 个 jar）：
      匠魂 `TConstruct-1.14.123-GTNH` 和 `adventurebackpack-1.4.28-GTNH` 都有弩，
      但射击接口依赖 `EntityPlayer`，不能直接给女仆套用原版弩 AI；242 个 jar 的类名和中英文语言资源
      未发现三叉戟。`etfuturum-2.6.65-GTNH` 有原版式蜂箱 / 蜂巢，但整包 `enableBees=false`，
      `enableHoney=true` 仅启用蜂蜜物品 / 方块；Forestry 4.11.40 养蜂是另一套系统，
      不能把“有 Forestry”视为上游采蜜机制可用。

- [x] P1 骨架：`api/task/IMaidTask`（1.7.10 返回 `EntityAIBase`）、
      `task/MaidTaskManager`，任务 ID 存 NBT（`MaidTask`），通过 DataWatcher 18
      同步并在 GUI 中切换。早期 follow_owner / idle 跟随切换冒烟见测试记录，
      当前跟随为常驻 AI，旧 follow_owner 回退为待机。
- [x] 上游 `TaskManager` 的任务索引入口：1.7.10 `MaidTaskManager` 提供
      `getIdleTask`、`findTask`、`getTaskMap` 和有序 `getTaskIndex`；任务图标、
      可用性与隐藏状态已由 `IMaidTask` 保留。当前上游版本没有独立的归属或等级字段。
- [x] P3 待机模式雪球互动：用 `EntityAIBase` 适配上游 `TaskIdle` 的目标查找和掷雪球行为。
      WORK 日程内站在寒冷生物群系的雪层上，且至少一只手空着或握有雪球时，
      会向视线内的主人或同主女仆投掷。讨食优先于雪球互动，坐下或切出待机时清除动作。
      虚拟雪球仅用于手部渲染与动画，不写入装备槽或存档。雪球无归属且不调用实体的伤害处理，
      避免 1.7.10 原版零伤害命中触发受击、逃跑或磨损防护饰品。
      拾雪按 35 个游戏 tick 播放，投掷间隔为 50–99 tick；首发先播拾雪动画，
      以游戏 tick 替代上游依赖系统时间的动画计时，并省去每 tick 的随机中断。
      精简 Java 25 客户端和集成服冒烟见 `TESTING.md` 第 18 节。
- [x] 拾取早期以 `touhou_little_maid:pickup` 实现（自动冒烟：苹果 x3 入包）。
      现为常驻行为，此 ID 保留读取旧存档。
- [x] P3 拾取修复（2026-11-22）：上游 `MaidBrain#registerCoreGoals` 把拾取注册在 CORE，
      `EntityMaid#pushEntities` 独立处理身边掉落物。移植改为常驻的寻路拾取，
      让跟随、逃跑、家园和工作任务优先；待机及 WORK / IDLE / REST 均可拾取。
      身边拾取不依赖任务或坐下状态，统一校验驯服、存活、拾取开关、拾取类型、延迟和容量。
      背包部分入库后必须用 `EntityItem#setEntityItemStack` 写回余量；磁铁饰品复用同一入口，
      避免反复复制地面剩余物品。1.7.10 的收取动画包会移除整个客户端实体，只在完全收取时发送。
- [x] P3 / P4 背包容量修复（2026-11-22）：上游 `BackpackLevel` 的 6 / 12 / 24 / 36
      是储物格数，不含装备；本项目库存前 6 格是装备，容量终止索引必须加上该偏移。
      原换算使未装背包时可用储物格为 0。基础 / 小 / 中 / 大为 6 / 12 / 24 / 36 格，
      工作台 / 熔炉 / 水箱为 18 格。2026-11-23 的物品对齐将大背包从 27 格扩至 36 格。
      背包页面保留最上方 6 个基础格，其余储物格从下一行开始，避免功能槽与储物格重叠；
      末影背包继续单独访问主人的末影箱。卸下背包保留基础 6 格，仅掉出超出容量的物品。
      验证：完整构建通过；精简客户端真实 world tick 覆盖基础拾取、三种日程、工作任务回退、
      开关 / 类型 / 延迟、满包与部分拾取守恒、磁铁、未驯服拒绝、全部背包容器与卸包 / NBT。
      本地脚本和结果位于 `_work/pickup-smoke/`，复跑方式见 `docs/TESTING.md`。
- [x] 火把任务 `touhou_little_maid:torch`：按活动任务 `searchRadius` 与 home 限制中心扫描，
      用 1.7.10 的原始光照值判断上游 `<9` 阈值，找不到目标时检查延迟为 `120 + random(120)` tick。
      成功找到目标后将下一次检查延迟设为 5 tick，家园模式优先从仍在范围内的最近工作点搜索。
      用 1.7.10 导航验证路径终点，跳过走不到的暗处。跟随模式限制在主人 8 格内，主人走远或路径丢失时取消。
      可替换的非液体方块允许放置，火把用原版直立 metadata 与放置音效，消耗实际来源槽的火把。
- [x] 战斗任务 `touhou_little_maid:attack`：按上游任务搜索范围和限制中心寻找最近可见目标，
      追至 2 格内每 20 tick 攻击。非家园模式沿用 8 格默认搜索半径；家园模式按当前活动的
      家园半径及中心搜索（工作范围默认 12 格），并继续限制目标在家园边界内。
- [x] P3 近战主动索敌：用 1.7.10 的 `EntitySenses` 和 `PathNavigate` 对应上游
      `TaskAttack` / `MaidMeleeAttack` 的可见目标与追击行为。候选目标须可见，远于攻击距离时
      路径终点须能进入近战范围，避免隔墙或高处的目标阻塞索敌；无主手近战武器时不启动攻击。
      主手攻击伤害属性修饰符按 1.7.10 属性运算顺序叠加到女仆基础伤害。
      近战冷却按上游 20 / attackSpeed 换算，1.7.10 常见原版武器按类别及锄头材质适配基础攻速，
      扩展武器可通过 `generic.attackSpeed` 属性修饰符提供攻速。
      近战优先于普通跟随，
      跟随模式沿用 10 格传送阈值限制战斗范围，家园模式沿用家园边界。
      工作日程、坐下和切换任务继续控制近战 AI 的启停。
      完整构建通过。精简开发服的真实 world tick 复现了跟随抢占和隔墙目标阻塞，
      修复后 11 项断言通过，包含主动追击、跳过不可达目标、坐下与切换模式、
      白班与全天的夜间行为、远离主人时返回，以及家园范围。后续新增家园区域外沿索敌检查，
      原主动索敌日志位于 `_work/attack-smoke/verified.log`，范围回归见
      `docs/TESTING.md` 第 30 节；空手拒绝索敌与 Brain 共享目标记忆复测见同节。
- [x] P3 好感度等级效果：对齐 `FavorabilityManager` 的 384 点上限和 20 / 30 / 40 / 80
      基础生命、2 / 3 / 4 / 6 基础攻击。1.7.10 没有 Forge 的 `ENTITY_REACH` 属性，
      沿用原移植的 2 格基础近战距离，再按等级加 0 / 1 / 3 / 5 格，路径可达性使用相同阈值。
      上游横扫之刃仍依赖 1.7.10 缺少的附魔。
      正常雷击且存活后永久增加 20 基础生命，标记随存档和胶片保存，
      客户端提示显示红花。升级扩展生命上限，降级将现有生命夹在新上限内。
      旧存档首次读取时重建分级属性。死亡扣 2 点且保留最低等级点数，
      12000 个女仆 tick 的冷却随胶片保留。绀珠之药救回时仍维持当前好感。
      精简 Java 25 客户端与集成服验证见 `TESTING.md` 第 19 节。
- [x] P3 好感冷却按已加载的女仆 tick 递减并写入 NBT，卸载区块或进入胶片期间暂停。
      旧存档的世界时间到期值按读档时的剩余时间迁移，旧版死亡冷却直接迁移。
      正向好感奖励和加分道具复用 1.7.10 驯服爱心状态，等级事件在属性更新后触发。
- [x] P3 女仆成功上床时恢复生命并尝试增加好感。好感升级、满级、雷击存活、
      100 点最大生命、睡眠、野餐和三种棋局胜利接入 Forge 成就页。
      这些成就在 1.7.10 独立解锁，避免新版进度的父子展示关系变成旧版的解锁前置条件。
- [x] P3 任务与日程成就：在 `MaidTaskMessageHandler` 成功接受非待机任务时触发 `SWITCH_TASK`，
      在 `MaidConfigMessageHandler` 确认日程不同并更新后触发 `SWITCH_SCHEDULE`。沿用服务端归属和距离检查。
      使用羽毛和钟作为 1.7.10 成就图标，两个成就独立解锁。
- [x] P3 主人潜行右键喂药：移植 `event/maid/ApplyPotionEffectEvent`，在坐下切换前处理可饮用药水与奶桶。
      1.7.10 的 `ItemPotion#onEaten` 要求玩家，故复用女仆自主喝药的即时与持续效果处理；喷溅药水继续使用原版途径。
      牛奶由 Forge `curePotionEffects` 处理，并授予玩家 `CLEAR_MAID_EFFECTS`。生存消耗一份并返还容器，创造保留原物品。
- [x] P3 主人潜行右键喂金苹果：移植 `ApplyGoldenAppleEvent`。1.7.10 通过物品元数据区分普通与附魔金苹果，
      女仆使用 1.20 的药效时长和等级，喂食与女仆自主进食复用药效逻辑。每次消耗一个，创造模式同样消耗。
      附魔金苹果授予 `EAT_ENCHANTED_GOLDEN_APPLE`。补偿 1.7.10 合并药效时使用新等级移除旧伤害吸收的问题。
- [x] P4 `MaidTipsOverlay`：移植当前可用交互的准星提示。用 Forge 1.7.10 准星渲染事件绘制手持物品、上游提示图标和本地化文字。
      金苹果、鞍、药水、奶桶、玻璃瓶、命名牌、拴绳和剪刀的开关接入 `render` 配置，可即时生效。
      喷溅药水不提示。空白和已命名的命名牌均显示提示，已命名的命名牌交给原版交互。
      转换工具仅对非自己的女仆提示，剪刀仅对有背包的自家女仆提示。共享扫帚或船时隐藏提示。
      客户端 API 提供按物品和按条件注册提示的扩展点，不依赖上游 KubeJS 注册器或 1.7.10 不存在的调试棒。
- [x] P4 普通指南针显示任务区域：主人右击女仆后，`MaidAreaClickEvent` 通过 SimpleImpl 单独同步工作、休息和睡觉位置。
      1.7.10 使用整数维度和可空坐标，原点仍可作为工作位置，半径采用服务端配置。客户端用 `RenderWorldLastEvent`
      绘制三色范围、位置标签和连线，持续 30 秒，并在目标消失、换世界或归属变更后清理。指南针 HUD 开关即时生效。
- [x] P4 空白命名牌：移植 `UseNameTagEvent`、`NameTagGui` 和 `SendNameTagMessage`。
      主人右击打开 1.7.10 文本输入界面，确认时通过服务端任务队列校验归属、距离、手持空白命名牌和名称。
      名称最多 32 个 UTF-16 字符，空白确认与取消均不消耗。生存消耗一张，创造保留。
      名称及始终显示选项通过原版 DataWatcher 和 NBT 同步，女仆渲染器使用原版名称标签流程。
- [x] P3 背包交互对齐 `event/maid/HandleBackpackEvent`。成功装备、更换或剪除后，女仆共用 20 tick 冷却。
      1.7.10 用玩家 NBT 的世界 tick 到期值管理全部背包物品的共用冷却和各类剪刀的独立冷却，客户端缺少原版物品冷却遮罩。
      生存和创造均消耗一个背包，成功装备授予 `MAID_BACKPACK`，剪除使用原版耐久规则。
      精简集成服验证归属、冷却边界、容量溢出掉落、玩家物品栏满时的背包返还及水箱液体往返。
- [x] P3 背包换装通过 `World#spawnEntityInWorld` 确认掉落结果，只清理已交付的物品。
      玩家物品栏仅接收部分时将余量掉落。Forge 拒绝掉落时，余量仍留在女仆原槽，旧背包与液体也仍保留，
      玩家可立即重试。新背包、剪刀耐久和玩家冷却在换装成功后处理。
- [x] P3 女仆经验装瓶：移植 `event/maid/GetExpBottleEvent`。主人用玻璃瓶右键提取一瓶，潜行时按剩余经验和手持瓶数批量转换，
      生存与创造均每瓶消耗 12 点女仆经验及一个空瓶。1.7.10 通过 `World#spawnEntityInWorld` 在玩家脚边生成附魔之瓶，
      成功后才扣资源并触发 `TAKE_MAID_XP`。经验不足时继续普通交互。
- [x] P3 鞍抱女仆：移植 `SaddleMaidEvent`、`CancelSaddleMaidEvent` 和 `PICKUP_MAID` 成就。使用
      1.7.10 的单乘客槽和原版骑乘同步，遵守女仆的骑乘开关。抱起时关闭家园模式，鞍可反复使用。再次用鞍点女仆或右键空气可放下，
      放下时优先使用同维度玩家的脚边位置，玩家跨维度时解除骑乘并保留女仆在原维度。
      女仆随玩家身体朝向定位，旧版模型应用上游抱姿。客户端收到骑乘状态后显示上方提示，1.7.10 无原版旁白接口。
- [x] P3 主人潜行右键解除骑乘：对齐 `DismountMaidEvent`。道具事件和背包交互优先，河童罗盘继续操作日程。
      女仆下车并放下单个乘客，保留坐姿状态。无骑乘关系时，潜行右键切换坐姿。
      1.7.10 通过 `mountEntity(null)` 同步分离，并在女仆端用 60 个世界 tick 的冷却防止重新登上扫帚、船、椅子或活动座位。
- [x] P3 对齐 `MaidMountEvent` 的骑乘开关：集中限制 `EntityMaid#mountEntity`，覆盖鞍抱及自动登骑乘实体；
      上游活动使用的 `EntitySit` 在禁用普通骑乘时仍可正常乘坐。验证扫帚座、椅子、船的拒绝和允许登座例外。
- [x] P3 核对 Et Futurum 2.6.65-GTNH 的双人船 API 后，将上游空椅子优先分支记为不可移植差异：
      上游 `MaidMountEvent` 检查的 `EntityChair` 是普通 `Entity`；Et Futurum 1.7.10 的
      `EntityNewBoat#getPassengers` 只收集 `EntityLivingBase`，`addToBoat` 也拒绝其他实体，
      因而椅子不能成为这艘船的主乘客。现有适配继续支持玩家与女仆共乘两个 living passenger 座位。
      本地 Et Futurum JAR 的 `javap` 核对确认了上述参数和分支。
- [x] P3 好感度道具右键入口：移植 `UseFavorabilityToolEvent`，复用项目的 `InteractMaidEvent`，在界面、坐姿和解除骑乘前处理。
      普通与潜行右键加减 64 和 1 点，减分可降级并最低归零，满好感道具设为 384 点。
      服务端通过现有好感度接口同步点数、刷新属性并触发成就。道具可重复使用，反馈沿用上游升级音效。
- [x] P3 野餐好感：按上游 `DefaultMaidHomeMeal` 的饱食量与饱和度计算加分，60 秒独立冷却随女仆 NBT 保存。
      保留 1.7.10 野餐席的即时消耗和回血。实机验证消耗一份熟牛肉、增加好感以及冷却的 NBT 往返。
- [x] P3 自愈餐：采用 `DefaultMaidHealSelfMeal` 的饱食量与饱和度公式，遵守任务的进食许可。
      以实体 tick 计算上游 `50 + random(50)` 检查间隔，避免女仆同刻扫描。实机验证禁食时保留原食物，
      恢复进食后消耗一份熟牛肉并回复 4.16 点生命。
      回血在开始用餐时生效，红色药水粒子延迟一个使用时长并用 1.7.10 实体状态包通知追踪者。
      中断进食仍保留已回复的生命。工作餐只结算好感，食物在正常完成使用时才扣除。
- [x] P3 工作餐奖励：对齐 `DefaultMaidWorkMeal#onMaidEat`，成功开始食用时立即抽取好感并启动冷却；
      若得分则延迟一个食用时长播放爱心粒子。进食中断仍不消耗食物，但奖励和冷却会保留。
      精简客户端 Brain 冒烟验证中断后的状态。
- [x] P3 使用物品速度：移植上游 `maid_use_item_speed`，作为 1.7.10 可存档、同步的实体属性。
      食物、药水、自定义用餐和远程蓄力每个服务端刻按属性整数值推进，默认值为 1。
      0 暂停使用，负值增加剩余时间并限制在 DataWatcher 的编码范围内。蓄力完成后由目标 AI 发射，
      客户端动画按独立的动作标记识别同一手连续使用。
- [x] P6 女仆用餐返还容器：配置行按上游 `食物注册名,容器注册名` 编辑，食物原生容器优先，
      未定义时沿用本端汤碗 / 药水瓶回退；自定义容器进入女仆可用背包或按原有规则掉落。
- [x] 剪毛任务 `touhou_little_maid:shears`：复用 Brain 当前工作范围内的可见实体快照，
      支持 Forge `IShearable` 实体而不局限于羊；按上游从主手读取剪刀，同时保留 1.7.10 副手兼容，
      剪毛掉落由目标实体生成，消耗剪刀耐久；扫描间隔对齐上游 `12 + random(12)` tick。
- [x] P3 钓鱼任务检查节奏：找座位使用上游 `12 + random(12)` tick，骑乘后找水使用
      `100 + random(100)` tick；保留登船后的 5 tick 过渡等待。完整构建通过。
- [x] 挤奶任务 `touhou_little_maid:milk`：从 Brain 当前工作范围的可见实体中选择成年牛；
      持有空桶且有可用输出槽时才启动，消耗空桶并把牛奶桶放回女仆库存。
      输出先合并背包，背包无空间时放入空手；仅当所有可用槽均已满才掉落。
- [x] P3 灭火任务：上游 `EntityExtinguishingAgent` 移植为服务端追踪实体，投放后第 5 tick
      清除 5×3×5 范围火焰并熄灭周边实体，存活 60 tick，每 5 tick 对耐火怪物造成魔法伤害；
      发射成功后消耗一格灭火器耐久。主人目标启动和追踪期间均受 home 范围限制；附近着火的 `EntityTameable`
      与上游 `TamableAnimal` 查询一致，不要求已驯服且不受 home 范围筛选。
- [x] P3 `IAttackTask` 扩展契约：补齐目标过滤、攻击武器判断、附加攻击钩子和基于共享 Brain 记忆的
      首个可见目标查询。近战、弓箭和弹幕索敌调用当前任务的筛选规则。近战攻击分派任务附加攻击，
      副手灭火器可对耐火目标投放灭火剂，已有灭火剂时跳过重复投放。
- [x] P3 `IRangedAttackTask` 扩展契约：弓箭和弹幕 AI 通过当前任务判定射程及可见性，
      优先选取 1.7.10 的仇恨目标，再从 Brain 附近生物记忆选取目标。女仆在服务端把发射动作交给当前任务。
      弹幕支持移植版的副手御币。
- [x] P3 `MaidShootTargetTask` 蓄力与冷却：弓和御币使用现有 DataWatcher 物品使用状态同步蓄力手，
      连续蓄力 20 tick 后发射，下一次蓄力受 `maid_shoot_cooldown` 属性控制，默认 2 tick。
      失去射击条件、武器改变或任务停止时取消蓄力。快速装填缩短御币蓄力，仍按满蓄力发射。
- [x] P3 `MaidRangedWalkToTarget`：站立的弓手和御币女仆在目标被遮挡，或者目标离家园中心或主人
      超过 4 格且仍处于限制半径减 2 格以内时，用 1.7.10 导航追踪。骑乘时停止寻路，仍可蓄力射击。
      弹幕按配置射程和视线发射，移除移植版额外的 10 格限制。
- [x] P3 `MaidAttackStrafingTask`：弓和御币女仆在无需追踪可见目标时横移，面向目标，
      3 格内后撤，超过 7.5 格向前，每 20 tick 有机会换向。1.7.10 用实体行进输入和原版碰撞判断。
      骑乘或跟随女仆与主人超过跟随半径时不横移。弓和御币按射程索敌，可从家园内射击家园外可见目标，
      近战仍使用家园限制。
- [x] P3 御币弹幕基础弹道：单发、八发和三十二发按上游系数读取女仆的基础攻击力，
      速度受蓄力、急速附魔与距离影响，散布随距离减小。1.7.10 复用 `EntityThrowable` 无重力飞行，
      弹幕在第 201 tick 消失，保留移植版的碰撞及存档格式。
- [x] P3 弓箭弹道与伤害：按上游瞄准目标眼睛，按距离计算初速与散布，伤害随蓄力和女仆的基础攻击力变化。
      1.7.10 使用原版箭的蓄力、难度与附魔公式。女仆专用箭在前 60 tick 抵消原版飞行重力，之后恢复下坠，
      沿用碰撞、嵌入和渲染。普通箭消耗弹药且可拾取，无限附魔发射的箭不可拾取。
      2026-11-29：新增前 60 / 第 61 tick 重力边界冒烟；弓箭标记通过，完整 Brain 回归随后在独立近战断言处失败。
- [x] P5 弹幕外观：对齐上游四种形状和十三种颜色。每轮齐射随机选取一组外观，女仆和妖精共用。
      1.7.10 用 DataWatcher 同步，用 Tessellator 绘制面向视角的图集贴片，旧弹幕存档默认红色点弹。
- [x] P3 御币附魔：1.7.10 缺少上游使用的原版附魔，多重射击和快速装填注册为可配置数字 ID
      的御币专用附魔，默认分别为 243 和 244，通过附魔台或铁砧应用。多重射击在单目标时
      发射 15 度扇形三发弹幕，快速装填每级缩短 5 tick 蓄力。副手御币读取自身附魔。
- [x] P3 远程战斗饰品扩展：附属模组在共同初始化时用 `BaubleManager.bind(Item, IMaidBauble)`
      注册，1.7.10 使用 `Item` 实例。弓和御币通过同一入口在服务端发射前依次通知已解锁槽位内的注册饰品，
      回调收到实际装备和当前 `IRangedAttackTask`。
- [x] P3 饰品更新与行为回调：服务端每 tick 更新已解锁槽位中的饰品，近战伤害结算前通知饰品。
      好感等级跨档时，属性和槽位更新后、Forge 好感事件前通知饰品。
- [x] P3 饰品装备与卸下：服务端饰品容器对普通点击和 Shift 转移比较操作前后的槽位内容，
      已注册饰品先执行回调，内置与扩展饰品均发布对应 Forge 事件。1.7.10 的 Shift 转移会原地减小物品堆，
      卸下回调收到操作前的装备副本，装备回调收到当前槽内的实际物品。存档恢复不触发玩家操作事件。
      1.7.10 Forge 会实例化订阅的事件类型，事件基类可实例化以支持同时监听装备和卸下事件。
- [x] P3 饰品受伤与死亡：1.7.10 缺少 `LivingDamageEvent`，女仆在 Forge 受伤事件和护甲、
      药水、伤害吸收结算之后，把剩余伤害交给饰品修改或取消。死亡回调可在好感扣分和生成墓碑前取消死亡。
      内置防护饰品继续使用原有触发时机。上游 `ItemBreakMessage` 以 192 格范围同步已损坏饰品的
      `iconcrack` 效果；1.7.10 经客户端代理调度 `renderBrokenItemStack`。
- [x] P3 女仆受伤：主人及同队玩家（含其投射物）的伤害在护甲前降为五分之一，封顶 2 点。
      服务端开放上游的 `MaidAttackEvent`、`MaidHurtEvent`、`MaidDamageEvent`。
      第一阶段收到原始伤害，可在友伤和格挡前取消。第二阶段由 Forge 1.7.10 的
      `LivingHurtEvent` 转发，可取消或调整护甲前伤害。第三阶段在吸收和饰品结算后、
      扣血前触发，替代 1.7.10 缺少的 `LivingDamageEvent`。
- [x] P3 近战命中与死亡事件：`MaidHurtTarget.Pre` 可在挥手和饰品回调前取消。
      成功命中生物后由 1.7.10 的 `Item#hitEntity` 执行武器效果及耐久损耗，
      `MaidHurtTarget.Post` 报告主攻击结果，然后执行任务的额外攻击。
      `MaidDeathEvent` 在饰品救命判定后发布。女仆事件或 Forge 死亡事件取消后，
      最低恢复至 1 点生命并保留好感与物品。确认死亡才清除火焰和药水、扣好感和生成墓碑，
      将装备与其他物品一次性收集。上游的冻结状态在 1.7.10 无对应字段。
- [x] P3 击杀记录：每位女仆独立保存总击杀、史莱姆（含岩浆怪）、凋灵和末影龙计数。
      1.7.10 使用死亡通过 Forge 检查后的击杀回调，并保留穿末影弹幕通过原版龙部件检查时的女仆归属。
      `KillRecord.TotalCount` 可读取上游 1.5.3 写入的旧总数字段 `KillRecord.KillRecord`。
      在线主人按女仆计数解锁首次击杀、100 次击杀、300 只史莱姆和两个首领成就。
      两个计数挑战首次解锁各奖励 50 经验，成就与其他已移植条目一样独立解锁。
- [x] P3 女仆钓鱼结算：继续用 1.7.10 的 Forge `FishingHooks` 抽取战利品，
      自定义鱼钩可覆盖抽取、附加掉落和收杆后的回调。移植 `MaidFishedEvent`，让事件实际使用
      监听器调整的掉落列表，并支持上游收杆代码预期的取消分支。取消时保留事件指定的耐久损耗，
      跳过掉落、经验和收杆成就。在线主人可解锁钓鱼及钓到附魔书成就。
- [x] P3 饰品进食回调：工作餐和自愈餐在开始使用手中食物前通知，家庭餐在从零食柜或野餐垫
      取出一份食物后、应用效果前通知。1.7.10 家庭餐沿用即时消费，回调收到实际用餐类型和食物。
- [x] P3 饰品扩展：移植上游 `IMaidBauble#syncClient` 和 `SyncBaubleMessage`。
      1.7.10 通过 Forge 开始追踪事件与 SimpleImpl 向女仆的追踪者同步已解锁且主动公开的饰品。
      客户端显示槽与容器槽分开。每个变化发送一份 30 槽快照，覆盖原地修改 NBT、
      卸下、更换及好感降级后的清除。
- [x] P3 弹幕命中规则：女仆弹幕命中玩家、同主宠物、同队实体或全局命中名单中的实体时消失，
      目标免受伤害和阻滞效果。1.7.10 用主人的 UUID 字符串和计分板队伍判断，
      `maidRangedAttackIgnore` 使用实体 ID 复制器的注册名，并接入全局设置。
      弹幕穿过无碰撞体积的方块，命中名单与主动索敌名单分别生效。
- [x] P3 弹幕碰撞：1.7.10 `EntityThrowable` 的射线碰到草等无碰撞体积方块时，
      用同一 tick 的完整位移重新检测，实体检测截至首个有碰撞体积的方块。
- [x] 喂食任务 `touhou_little_maid:feed_owner`：先追近并注视同限制范围内的主人，抵达后按需请求补给，
      按上游的主手、副手、背包顺序取首个合格物品，投喂一次后等待 5 tick 再检查。
      牛奶只用于可被牛奶治疗且剩余超过 60 tick 的负面效果，金苹果按低于半血判断，其他食物按营养值和饥饿缺口分级。
      拒绝河豚和通过 `ItemFood#setPotionEffect` 声明负面效果的食物。模组自定义食用钩子里的副作用由扩展
      `IFeedTask` 提供筛选。投喂使用原版食用逻辑处理容器及效果，并用独立的 1.7.10 成就对应上游 `MAID_FEED_PLAYER`。
- [x] P3 繁殖动物任务：设置目标前验证 1.7.10 导航路径终点能进入 2 格喂食距离，跳过
      可见但不可达的动物，并复用已验证路径开始移动；保留达到人口阈值时持武器的数量控制行为，
      与上游一致允许可驯服动物作为超量攻击目标。目标和数量计数复用 Brain 可见实体快照及当前
      工作任务搜索范围，避免固定 8 格扫描漏掉大半径家园里的动物或把遮挡动物计入数量；扫描间隔
      按上游 `12 + random(12)` tick 退避。
- [x] P3 `MaidFeedAnimalTask` 投喂按上游顺序检查可用背包，再查主手和副手。动物进入繁殖状态时赋予
      主人独立的 `MAID_FEED_ANIMAL` 成就。种群控制攻击沿用战斗逻辑。
- [x] P3 繁殖数量控制与上限提示：`TaskFeedAnimal` 在 WORK 中按优先级 5 注册投喂、按 6 注册种群控制。
      可见动物数量低于上限时，已就绪的投喂优先；持武器达到上限减 2 时可启动种群控制，8 格外结束追击。
      达到上限时停喂，并向客户端同步 15 秒的可翻译气泡。Forge 1.7.10 用 `EntityAITasks` 注册工作行为，
      用单个 `DataWatcher` 字符串显示气泡，每条气泡结束后才显示下一条。
- [x] P3 农场任务族：`api/task/IFarmTask`（1.7.10 用作物高度的原始坐标替代上游
      `BlockPos`/`BlockState`，可可播种使用同高度的支撑原木）+ 通用
      `EntityAIMaidFarm`（任务范围水平扫描、±2 垂直、寻路、产物入背包）。跟随模式从女仆所在位置搜索，
      地块底座距主人须小于 8 格。
      - [x] P3 到达地块后按 `MaidFarmPlantTask` 先收割，再检查同一位置能否补种；扫地块时看全部可用种子，
            实际播种按主手、副手、可用背包选择第一份适用种子。收割在目标选择及执行时检查 Forge 1.7.10
            `Block#canEntityDestroy`，该版本没有上游的 `EntityDestroyBlockEvent`。成功收割或播种解锁独立的
            `MAID_FARM` 成就。
      - [x] P3 `MaidFarmMoveTask` 先按高度再按水平环选择首个可工作的地块，家园模式复用限制内的最近工作点。
            以地块底座中心作交互距离判断，检查作物上方碰撞并保留可可例外。只在已有路径能到达交互范围时追踪远处地块，
            路径丢失且未到达时释放目标。选点后在目标释放起至少等待 5 tick，找不到地块时等待 120–239 tick，
            到期后由 1.7.10 调度器启动下一次扫描。
      - [x] P3 可可和瓜类的周边寻路：直达路线和正面接近点均无法进入交互范围时，按 `MaidFarmSurroundingMoveTask`
            查询地块周边 3×3 区域，从底座到作物上方一格。只有路径终点落在交互距离和家园限制内才采用该路线，
            工作动作仍针对原地块。1.7.10 使用逐个候选点的 `PathNavigate` 查询，上游使用一次搜索内共享的 BFS 节点。
      - [x] 普通耕作 `farm`（`TaskNormalFarm`）：成熟 `BlockCrops`（meta 7）
             收获后 age 归零；主手持锄头时切换为毁灭模式（整株移除）。
             早期自动冒烟：再生模式小麦 → age 0 且入包；毁灭
            模式方块移除且小麦 +1
      - [x] P3 普通作物和内置下界疣允许在可替换的非液体方块处播种，仍要求对应底座。
            普通种子通过 1.7.10 的 `IPlantable` 获取作物和初始 metadata；内置播种确认方块放置成功后播放音效并扣种。
            特殊作物处理器可返回实际种子成本，旧 `plant` 回调继续通过默认方法接入。
      - [x] P3 对齐上游 `MaidFarmlandTrample`：Forge 1.7.10 没有可取消的耕地踩踏事件，
            女仆覆写 `EntityLivingBase#updateFallState`，在保留水中移动、跌落伤害和落地粒子的同时跳过
            `Blocks.farmland#onFallenUpon`。普通实体继续使用原版踩踏规则。
      - [x] 甘蔗 `sugar_cane`（`TaskSugarCane`）：要求两格甘蔗 + 草/泥土/沙
            底座；种植要求底座同层相邻有水（上游 tag/fluid 检查改用显式
            `Material.water`）。自动冒烟：收获 1 个、补种成功
      - [x] P3 甘蔗放置按 `Block#isReplaceable` 接受可替换的非液体方块。放置成功后播放原版甘蔗放置音效，
            从选中的种子槽扣一根。收割保留底部甘蔗。
      - [x] P3 Et Futurum 霜冰灌溉：甘蔗种植任务按 `etfuturum:frosted_ice` 注册名识别邻接霜冰；
            `BlockReed#canBlockStay` 在原判定失败后，仅为草/泥土/沙底座补充同层水平邻接霜冰的存活条件。
            Et Futurum 2.6.65-GTNH 的 `BlockFrostedIce` 继承 `BlockIce` 且材料为 `Material.ice`，
            因此原版水材质判断不能覆盖。Mix-in 由 RFG 生成配置并在 Et Futurum 缺席时不改变行为。
            自动冒烟覆盖水源、霜冰和非水源；完整构建通过，详见 `docs/TESTING.md`。
      - [x] 西瓜/南瓜 `melon`（`TaskMelon`）：相邻 `BlockStem` metadata 7
            视为成熟；主手带丝触时掉瓜方块本身。自动冒烟：西瓜 → 西瓜片
      - [x] P3 西瓜丝绸之触仅检查主手，成功移除瓜后按上游损耗 1 点工具耐久，损坏时清空对应槽位。
            整颗西瓜作为带拾取延迟的世界掉落，遵守 `doTileDrops`。普通西瓜和南瓜沿用农场收割的背包入库逻辑。
      - [x] P3 清雪仅处理雪层。成功移除后，两种工具状态均播放破碎效果。主手 `ItemSpade` 收集 Forge 雪层掉落并扣
            1 点耐久，工具损坏时清空主手。通过 1.7.10 `World#setBlockToAir` 的返回值确认移除，再发放掉落和扣耐久。
      - [x] 可可 `cocoa`（`TaskCocoa`）：metadata 为 `age << 2 | facing`，
            age >= 2 成熟；种植要求相邻丛林木（`Blocks.log` variant 3），
            朝向 metadata 指向木头。自动冒烟：收获可可豆、种下新可可
      - [x] P3 可可补种范围：以丛林原木为播种目标，按北、东、南、西检查可替换面，播种时播放放置音效并按
            实际成功的数量从首个合适的种子堆栈扣除。1.7.10 用 `Block#isReplaceable` 与原木 metadata 替代上游
            方块状态和丛林原木标签。已成熟的果荚仍单独收割。旧的单作物接口保留，以默认方法接入工作点播种。
      - [x] 花草 `grass`（`TaskGrass`）：`tallgrass`（排除 meta 0 枯灌木）、
            `BlockFlower`、`double_plant` 的任一半。
      - [x] P3 双格植物用 1.7.10 `BlockDoublePlant` 的 metadata 区分两半，配对后从下半取一次掉落，
            通过邻居更新清除上半。孤立上半无掉落，清理残缺植物时保留对应位置的其他方块。
            自动冒烟：三类植物全部清空
      `ISpecialCropHandler` / `SpecialCropManager` 已接入普通耕作，包含上游默认下界疣规则，
      并允许扩展覆盖种子识别、成熟判定、收获和种植。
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
- [x] P3 家园活动范围：开启未配置的 home 时记录当前位置，罗盘配置后按 WORK / IDLE / REST
      切换活动中心，默认半径分别为 12 / 6 / 6，配置项为 `maidWorkRange`、`maidIdleRange`、
      `maidSleepRange`。使用 1.7.10 `EntityCreature#setHomeArea` 约束随机游走；任务扫描及持续追踪
      校验范围，越界时优先返回中心，远离半径 +4 格后尝试传送到已加载且无碰撞的落脚点。
      坐下、骑乘和 PANIC 不触发返回，关闭 home 解除限制并恢复跟随；中心经实体 NBT 保存。
      配置了罗盘时，开启 home 要求同维度且距任一日程点不超过 32 格；GUI 配置消息转到服务端 tick，
      拒绝后强制同步状态，纠正客户端的预测按钮。
      **降级**：不强行加载家园区块、不跨维度返回；非 home 的移动范围继续由现有跟随 AI 控制。
- [x] P3 家园日程切换：移植 `MaidUpdateActivityFromSchedule` 的移动和注视请求。WORK / IDLE / REST
      切换后，即使女仆已经在新活动范围内，也优先以 0.7 的寻路速度倍率前往新中心，按方块坐标的
      曼哈顿距离 3 格判定到达。暂时无法移动时保留最新的日程请求，关闭 home 或失去活动范围时清除。
      **适配**：由 1.7.10 家园返回目标持有路径。目标区块已加载且路径终点能进入到达范围时才接管移动，
      失败后间隔 20 tick 重试。越界返回和远距离安全传送继续使用现有家园规则。


发现（P3）：

- [x] `EntityCreature` 不注册 `attackDamage` 属性，`getEntityAttribute`
      返回 null 会 NPE；需先 `getAttributeMap().registerAttribute(...)`。
- [x] **`EntityLivingBase.attackEntityAsMob` 在 1.7.10 是空实现**
      （`setLastAttacker` 后直接 `return false`），真正伤害逻辑在
      `EntityMob`。非 `EntityMob` 的生物必须自己重写。
- [x] P3 普通耕作直接使用 Forge `BlockCrops#getDrops`。成熟作物的主掉落已由
      `super.getDrops` 调用 `getItemDropped` 提供，子类还可增加其他掉落。
      `TaskNormalFarm` 去掉手动追加的一份小麦、胡萝卜或马铃薯。
      精简独立服务端覆盖小麦再生和毁灭模式，以及胡萝卜、马铃薯的产物数量，
      见 `docs/TESTING.md` 第 13 节。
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
- [x] 集成服务器冒烟的三个前置条件：`WorldServer#updateEntities` 在该维度连续
      1200 tick 无玩家且无强制加载区块后跳过实体 tick；`World#updateEntity` 要求实体周围
      32 格 chunk 已加载；`Minecraft#launchIntegratedServer` 传入
      `null` `WorldSettings` 会 NPE。测试场景必须建在玩家附近并等待玩家加入。

## P0 — 脚手架

- [x] 构建通过：`gradlew.bat build`（本轮离线构建通过，见 `docs/TESTING.md`）。
- [x] GTNH 2.9.0 定向加载：发布包在隔离副本中执行 `preInit`。本次启动后的世界验收见 P6。
- [x] GTNHLib 0.11.54 提供 `com.gtnewhorizon.gtnhlib.blockpos.BlockPos`
- [x] 检查 JvmDowngrader 产物：主类为 Java 8 字节码，包含 MR 21 覆盖类。
      Gradle 的目标级别默认包括 21 和 25，当前产物没有 MR 25 覆盖类
- [x] 精简开发客户端、独立服务端已用于多轮冒烟，见 `docs/TESTING.md`

## 资源与依赖

- [x] `compat/` 上游源码逐包分类：锁定 SHA 下共 152 个 Java 源文件（148 个实现类、4 个
      `package-info.java`），对应目标端改写、替代、删除或范围外的结论见 `COMPATIBILITY_AUDIT.md`。
- [x] 上游 Mixin 目标复核：锁定源码实际有 24 个 `@Mixin` 目标，另有 1 个插件与 3 个 API 接口；
      逐项映射至 1.7.10 实现、无对应目标或明确视觉 / API 差异，见 `COMPATIBILITY_AUDIT.md`。
- [x] 上游资源中的两个模型 JS（`authors_and_credits/animation/arm.js` 与 `float.js`）实机通过。
      脚本随原版资源包加载，移植端提供执行引擎和动画桥接。
- [x] P5 共享音效接入（2026-11-22）：445 个 ogg 全部入包并由
      `scripts/gen-sounds-json.py` 生成 1.7.10 `sounds.json`。
      2026-11-27 按上游复用规则复核并清除旧额外回退后，两个语音包有 52 个非空事件、
      1786 个样本引用；另外 10 个缺失语音事件注册到上游 `maid/empty.ogg`，避免播放未注册名。
      新增 8 个共享事件（祭坛音效有两个变体），共 70 个事件。
      `init/InitSounds` 降为字符串常量；相机、祭坛合成、召唤箱、河童罗盘、
      三种棋盘落子/选子/重置及残局导入已使用上游音效。
      **1.7.10 差异**：没有 `voice` 声音分类及字幕，将相机/罗盘映射到 `player`、
      祭坛/棋盘映射到 `block`、召唤箱映射到 `neutral`、录音提示映射到 `master`；
      保留相机的流式播放。棋盘 AI 在客户端后台线程异步计算，结果由服务端校验后落子；
      每回合共用一次落子音，避免同 tick 叠音。
      `ui.recording_start/end` 仅注册资源；对应 STT 录音功能不在移植范围内。
      验证：`gradlew.bat spotlessApply build` 通过；后续原生语音池、播放事件和界面验证见
      `TESTING.md` 第 144–146 节。共享音效的实际听感未在本项验证，后续语音专项也未覆盖有输出设备的人工听测。
- [x] 语音包运行时切换：`DATA_SOUND_PACK` DataWatcher 同步 + NBT、`MaidSoundPackMessage`
      服务端校验、`GuiMaidSound` 选择与试听
- [x] 声音频率生效：服务端 `EntityMaid.playSound` 按单女仆 `soundFrequency`
      × 全局 `globalMaidSoundFrequency` 概率丢弃
- [x] `SoundUtil` 环境/战斗音效：morning/night/rain/snow/cold/hot/find_target
      （缺失事件按上游保持静音；原生池中的静音占位避免 1.7.10 未注册名刷日志）
- [x] P5 拾取与棋局语音：每第五次成功拾取物品或 P 点播放当前语音包的 `ai.item_get`，
      胜负语音也读取当前语音包。环境、受伤、死亡和拾取语音接入可取消的 1.7.10
      Forge `MaidPlaySoundEvent`。受伤和死亡语音由服务端广播，客户端状态包仍驱动动画。
- [x] 语音包说明 `other.credit`：声音页加入制作人员预览，复用当前语音包的
      `other.credit` 事件和 1.7.10 原版声音播放路径。
- [x] 原版经验球和箭矢拾取：1.7.10 用 `EntityXPOrb.xpValue`、`xpOrbAge` 和
      `EntityArrow.canBePickedUp` 对齐上游拾取；物品、经验球、箭矢和 P 点共用
      第五次拾取语音计数，并新增可取消的 `MaidPickupEvent`。精简集成客户端冒烟覆盖
      拾取类型拒绝、物品数量守恒、事件取消和女仆经验转移。
- [x] 驯服扩展事件：新增不可取消的 `MaidTamedEvent`，在蛋糕驯服和主人转换工具
      两条服务端路径中均携带女仆、玩家及转换标记触发。
- [x] 主人交互扩展事件：新增可取消的 `InteractMaidEvent`，客户端和服务端在
      背包交互、坐下切换及打开 GUI 之前触发，并携带当前主手物品。
- [x] 任务启用扩展事件：新增 `MaidTaskEnableEvent`，事件取消、任务自身条件、
      条件提示和服务端切换校验使用同一顺序；状态包把事件追加的条件同步到 GUI。
- [x] Waila 兼容：通过可选运行时反射代理注册女仆实体信息，展示任务、当前日程、
      好感度、无敌状态和已装备 BaublesExpanded 饰品；Waila 未安装时不加载其 API，
      也不增加发布依赖。GTNH 2.9.0 整包日志已确认注册成功。
- [x] Gecko/MoLang `query.position_delta(axis)`：补齐 1.7.10 `prevPos` / `pos` 的
      partial-tick 插值，消除 winefox 动画资源加载时的未注册查询错误。
- [x] Gecko/MoLang 上游绑定：补齐 YSM 骨骼旋转、一阶/二阶平滑、食物值和第一人称
      隐藏变量，恢复 `tlm` / `ctrl` 命名空间，并移植头部旋转、潮湿/潜行和物品名查询。
      50 女仆性能冒烟已不再出现这些绑定的解析错误。女仆饥饿属性现已接入，
      `ysm.food_level` 对未注册该属性的实体回退为 20。未安装 Immersive Melodies 时
      `ctrl.im_*` 绑定按上游兼容层返回零值。
- [x] P5 Gecko 模型包：骨骼旋转、位置和缩放返回可读取 `.x/.y/.z` 的运行时结构。
      补齐世界位置插值、相对移动方向和护甲查询，`tlm.has_backpack` 按背包类型判定，
      空背包自带的储物格不算已装备。1.7.10 没有原版鞘翅，`ysm.has_elytra` 返回 false。
- [x] 好感度等级扩展事件：新增 `MaidFavorabilityLevelChangeEvent`，在客户端和服务端
      的等级升降时携带旧等级与新等级发布，属性更新和降级饰品掉落仍只在服务端执行。
- [x] 上游 848 份 JSON 的整体资源复核。与本端 634 份 JSON 比对：578 同路径、94 同路径内容有改写、
      270 上游专属路径、56 本端专属路径；本端 JSON 均可解析。路径迁移及逐类处理见 `COMPATIBILITY_AUDIT.md`。

## 实体 / AI

- [x] `EntityMaid` 主类拆分交互、背包、用物状态与死亡物品收集。
      2026-11-29 提取 `MaidInteraction`、`MaidBackpackInteraction`、`MaidUseItemState` 和 `MaidDeathInventory`，
      主类由 125,351 bytes 缩至 105,526 bytes。实体继承、watcher 编号、NBT 和公开 API 继续由主类持有，
      组件通过包内桥接访问实体状态。实际主人背包装卸、工作餐、近战、死亡物品及存档验证见 `TESTING.md` 第 160–162 节。
- [x] `DataWatcher` 同步已移植的女仆实体状态
- [x] `EntityMaid` 使用 1.7.10 `EntityTameable` 和 `EntityCreature` 的寻路接口
- [x] 轻量 Brain：`entity/ai/brain/MaidBrain` 按 `MaidSchedule` 在
      WORK / IDLE / REST 间切换，工作日历对齐上游（DAY 0–12000 工作、
      12000–16000 娱乐、16000–24000 休息；NIGHT 与 ALL 同上游）。任务 AI
      只在 WORK activity 注册，切出时 `removeTask`。自动冒烟通过：
      WORK 捡苹果 → REST 不捡 → 回 WORK 继续捡（历史行为；2026-11-22 拾取移入 CORE 后，
      REST 也能拾取，工作任务本身仍仅在 WORK 注册）。
- [x] PANIC：受伤后 100 tick 内切 `PANIC`，只有 `NEAREST_HOSTILE`（当前为近处可见苦力怕）
      记忆存在时才启动远离目标的行为；受伤来源本身不作为 `NEAREST_HOSTILE` 的替代目标。
      `IMaidTask#enablePanic` 默认 true。自动冒烟覆盖可见苦力怕逃离，以及无 hostile 记忆时
      保持 PANIC activity 但不启动逃跑行为。
- [x] P3 Brain 行为移植：服务端先计算日程再运行当 tick 的目标。每 20 tick 感知
      8 格内可见苦力怕，支持任务关闭恐慌。地面及骑乘按日程选择张望、走动或等待，
      随机闲逛、PANIC、工作目标与跟随均换算实际有效移速，休息时停止讨食；低氧脱险设置 `GOING_TO_BREATH` 记忆期间暂停 IDLE/WORK 的日常张望/随机走动，
      有有效 `NEAREST_HOSTILE` 时解除待命姿势与非玩家操控的载具乘坐状态，使逃跑目标可运行；
      无逃跑目标时保留坐姿；与玩家共乘的扫帚或
      Et Futurum 船保留乘坐。REST 与骑乘张望保持上游行为，路径结束或清理后移除记忆。扩展可通过
      `MaidBrainSetupEvent` 为 CORE 或指定活动添加 1.7.10 AI。
- [x] P3 PANIC 逃跑落点：用 1.7.10 `RandomPositionGenerator.findRandomTargetBlockAwayFrom` 在
      当前跟随或家园限制半径内采样远离威胁的位置，并由寻路器检查可达性；替代直线推算固定距离的目标，
      对齐上游 `LandRandomPos.getPosAway` 的地形采样策略。
- [x] P3 脱险与工作餐：低氧时优先使用带水下呼吸效果的普通药水或 `ItemFood`，也会寻找附近可上浮的水柱；
      标准 `ItemFood#setPotionEffect` 字段通过 Forge `ObfuscationReflectionHelper` 重映射读取，女仆食用完成时按原概率应用效果。
      依赖自定义 `onFoodEaten` 实现的模组食物无法通用推断效果；工作及骑乘工作仍可消耗合适食物增加好感，
      完成或中断后归还原手持物品。Brain 冒烟验证水下呼吸食物效果识别、时长、等级与应用。
- [x] P3 水下脱险寻路：直线上浮受阻时，在已加载区块内沿三个轴搜索可呼吸点，
      按女仆碰撞箱检查转角和通道。搜索限于 16 格半径、24 步与 1024 个节点，
      使用独立脱险路径来适配 1.7.10 的陆地导航。
- [x] P3 脱险时跟随干燥主人：上游在女仆已前往呼吸点、主人不在水下时优先传送救援。
      1.7.10 的互斥 AI 目标会阻止低优先级跟随目标与呼吸目标并行，因此在呼吸 AI
      找到可达空气路径后执行同一救援传送；传送失败时继续原有水下路径。
- [x] P3 日常水下导航：近距离的水下目标使用三维路径，航点到达后停止路径施加的动量；
      有可达的岸上目标时，触地后接回原版陆地导航。导航继续使用 1.7.10 碰撞体和移动物理，
      水下搜索复用脱险路径的距离和节点上限，范围外沿用原版路径。
- [x] P3 游泳姿势：三维导航与低氧上浮同步游泳状态及朝向，客户端在游泳、直立踩水和
      上岸姿势之间插值。女仆继续使用站姿碰撞箱。`MaidFlags` 仍以原有 NBT 字节格式保存，
      DataWatcher 的运行时字段改为整型以容纳游泳标志。精简实例验证客户端播放 swim，
      上岸后恢复 walk 与 idle。
- [x] P3 工作及待机食用方块食物：`IMaidEdibleBlock` 和 `MaidEdibleBlockManager`
      对齐上游的可扩展方块食物注册能力，默认蛋糕实现用 1.7.10 metadata 记录六口，
      并保留原有 `mobGriefing` 限制。`EntityAIMaidEdible` 在 IDLE/WORK 搜索家园内目标，
      支持放置背包食物、接续食用、寻路和好感冷却；集成冒烟验证自定义实现注册、寻路、消费回调、
      冷却及蛋糕放置后食用。
- [x] P3 Brain 记忆和扩展传感器：每只女仆有独立的类型化运行时记忆，扩展通过
      `MaidBrainSetupEvent` 注册定期传感器，先更新记忆再运行 AI。附近生物快照供恐慌和张望共用，
      视线沿用 1.7.10 的判定。冒烟覆盖传感器周期、目标读取、女仆间隔离和清除记忆。
- [x] P3 关闭任务设置时重新读取任务配置：上游 `RefreshMaidBrainMessage` 由
      1.7.10 服务端容器关闭回调替代。旧工作目标执行清理，新目标读取当前配置并按日程注册；
      CORE 行为及运行时记忆继续使用原 Brain。关闭页面和切换页签均走同一入口。
- [x] P3 Brain 外部补给扩展：移植上游 `MaidRequestItemEvent` 和 `ItemsUtil.findStackSlot`
      的补给路径。1.7.10 用 `MaidInventory.findItemOrRequest` 查询双手和已解锁背包槽，
      由监听器实际转移物品，再按当前库存重新核对。工作餐、自愈、水下药水、主人喂食和弓箭弹药
      接入服务端请求，任务界面的物品检查仍为只读。扩展通过 Forge 事件提供外部存储。
- [x] P3 自定义用餐规则：移植上游 `IMaidMeal` / `MaidMealManager`，扩展在初始化时
      直接注册。每个餐型先匹配默认规则，再按注册顺序匹配扩展。工作餐和自愈餐
      使用主副手槽号，支持背包补给，并提供 1.7.10 的非玩家使用完成回调。
      家庭餐沿用零食柜和野餐垫的即时消费，回调收到一份已取出的食物及 `NO_HAND`。
      默认家庭餐复用通用容器返还规则，野餐继续按默认营养计算好感。野餐寻路按上游的中心方块
      距离 2.83 格触发入座，与木门、座位位置的交互半径分开处理。
      娱乐点和床均按中心位置的 2 格阈值寻路，分别调用 `BlockJoy.trySit` 与床入座逻辑；占床同时检查方块占用状态和座位实体。
      候选顺序保持上游家庭餐优先于娱乐点；床、娱乐和家庭餐寻路速度为上游的 0.6。
      P3：`FavorabilityAdvancement` 的 `maid_sit_joy` 在娱乐方块或棋盘的座位实际落座后授予在线主人，
      两条路径共用一次 50 点经验奖励。Forge 1.7.10 通过 `EntitySit` 检查落座。
      无候选时以五轮 1.7.10 AI 检查重试（约 15 tick），对齐上游 10–19 tick 的检查间隔。
      开启 home 时按限制中心和实际活动半径扫描已加载区块的目标实体，不受 12 格局部扫描上限约束。
      **速度换算**：1.20 女仆基础移速为 0.7，1.7.10 移植基础值为 0.35；路径 modifier 按比例换算。
      上游 0.3 / 0.5 / 0.6 / 0.7 分别使用移植值 0.6 / 1.0 / 1.2 / 1.4。
- [x] P3 Brain 任务搜索区域：`IMaidTask.searchRadius/searchDimension` 对齐上游任务搜索范围，
      附近生物记忆按当前 WORK 任务或 IDLE 默认任务生成；弓箭与弹幕武器可用时使用各自配置射程，
      无武器时回退到默认限制范围。近战、弓箭和弹幕 AI 均从附近实体记忆选取目标，弹幕齐射计数也按
      同一快照中的同类型、可攻击且可见目标计算，不再对目标附近另行扫描世界。
- [x] P3 拾取传感器：每 30 tick 按活动范围、视线和拾取设置更新候选；沿用 1.7.10
      寻路检查终点能否进入拾取距离，再追踪物品、箭、经验球或灵力点。冒烟验证跳过
      可见但走不到的物品，拾取更远的可达物品，以及原有拾取事件和类型过滤。
- [x] P3 拾取范围属性：移植上游 `maid_pickup_range`，按属性值扩大女仆碰撞箱各轴的
      就地拾取范围，默认 0.5 格。属性随存档保存并同步客户端。超过 64 格时遍历当前已加载实体，
      规避 1.7.10 的空区块坐标枚举，仍按实际碰撞箱过滤。寻路拾取和磁铁保留各自的规则。
- [x] Brain 兼容差异：上游 `NEAREST_LIVING_ENTITIES` / `NEAREST_VISIBLE_LIVING_ENTITIES` 在移植中由
      `MaidBrain.NEARBY_LIVING` 和 `EntitySenses` 判定，并按 WORK 任务的 `searchDimension` 或
      IDLE 默认任务限制候选区域；`NEAREST_HOSTILE` 保留为类型化运行时记忆；
      `PATH` / `WALK_TARGET` / `CANT_REACH_WALK_TARGET_SINCE` 由 `MaidNavigate` 与目标 AI 的
      `PathEntity`、重试计数持有，`DOORS_TO_CLOSE` 由导航记录已打开门，`LOOK_TARGET` 使用
      `EntityLookHelper`；伤害音效读取 `lastDamageSource`，攻击目标和冷却由战斗 AI 与原版攻击目标字段持有，
      受伤触发的 PANIC 窗口由 `panicTicks` 表示，逃跑目标只来自 `NEAREST_HOSTILE`；
      `TARGET_POS` 由耕作、火把等任务的坐标字段持有，方块食物行为由
      `EntityAIMaidEdible` 状态、注册扩展和蛋糕 metadata 表示。扩展传感器和自定义记忆由 `MaidBrainSetupEvent`
      提供。上游 `GOING_TO_BREATH` 由寻路期间存在的布尔记忆表示，并用于阻止日常活动争用导航。
      原版 1.7.10 没有鹦鹉；注视行为也通过 `EntityList` 注册名识别兼容模组的鹦鹉实体。
      P3 可选 Et Futurum 2.6.65 适配支持主人与女仆同乘 `EntityNewBoat` 主 / 副座，
      通过反射隔离可选 API。精简发布客户端实测同乘、满座判定和女仆离座，见 `docs/TESTING.md` 第 30 节。
      扫帚使用专用 `EntityBroomSeat` 副座，其他多座载具通过 IMaidVehicle 显式扩展，见第 168 节。兼容状态于 2026-11-29 复核，
      差异边界和对应实现位置见 `docs/COMPATIBILITY_AUDIT.md`。
- [x] P3 Brain 随机注视权重：上游 `RunOne` 对候选行为做加权选择，并继续尝试其他行为，
      直到有条件满足的候选启动。移植版保留五种固定注视类型、一份随机行走和两份 wait 权重；
      不可用候选移除后继续抽取，步行候选需生成可达路径。通过注册名识别兼容模组的鹦鹉实体。
- [x] P3 Brain 鹦鹉注视兼容：从 `EntityList#getEntityString` 提取末段注册名，接受 `Parrot`
      与 `EntityParrot`，兼容未命名空间化及 `modid:Parrot` / `modid.Parrot` 格式，不引入可选模组硬依赖。
- [x] P3 区块卸载前防掉队：最后一名玩家停止追踪区块后，服务端在原区块
      卸载前把可跟随的女仆移到同维度在线主人身边，并更新同一实体的区块归属。
      只使用已加载且仍被追踪的目的区块。覆盖玩家追踪触发的卸载，
      其他模组直接触发卸载的路径仍沿用 Forge 存档。
- [x] 骑乘日程：坐下或乘车进入 RIDE_IDLE / RIDE_WORK / RIDE_REST。钓鱼和三种战斗
      任务支持骑乘工作，战斗只在当前位置索敌，不主动寻路。钓鱼离开工作时段时解除
      工作坐骑，床、娱乐和棋局座位继续由 `EntitySit` 管理。骑乘待机可朝向持诱导物的主人讨食，
      与上游 `MaidRideBegTask` 一致；骑乘工作不讨食。1.7.10 的命令坐下仍由坐下 AI 阻止工作移动。
- [x] P3 `MaidSchedule` 家园位置与活动范围限制（见任务系统条目）。
- [x] P3 女仆导航接入木门、栅栏门和主动爬梯开关。1.7.10 使用
      `PathNavigate` 的原版路径，原版未到达目标时使用有界的地面／梯子搜索。
      女仆只开启路径上可手动开启的门，经过后在门口无生物且未被红石供电时关门；
      同类女仆在门附近且有效路径经过该门时会保持门开启，即使该路径的路径点没有经过门方块，
      取消路径或同伴离开后再关闭。
- [x] 日常跟随限于同一维度，与上游 `MaidFollowOwnerTask` 和区块卸载跟随规则一致。
- [x] 女仆背包数据层：`MaidInventory implements IInventory`，6 装备槽
      （主手/副手/头/胸/腿/脚）+ 27 背包格，NBT 往返，死亡掉落
- [x] 背包 GUI 槽位通过原版 `Container` 与 `Slot` 接入女仆及玩家库存。
      女仆可用储物格取决于背包等级，功能背包另有专用槽位。
- [x] 装备渲染（P5）：主副手、头部物品和模型包护甲动画已接入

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
- [x] P1：上游 `event/maid/SwitchSittingEvent` 在 1.7.10 由 `EntityMaid.interact`
      处理。主人潜行右击切换坐下/站起，服务端写入 DataWatcher；手持河童罗盘时
      交给物品处理清除日程。坐下时清除当前路径和攻击目标。
- [x] 1.7.10 `EntityAITasks` 每 3 tick 才检查新任务（`tickRate = 3`），
      任务切换最多有 2 tick 延迟，属正常行为。
- [x] 1.7.10 `PathNavigate` 在无路径时不会自动重算；follow 任务必须在
      `noPath()` 时主动 `tryMoveToEntityLiving`。

## 渲染 / 模型

- [x] P5 内置换装模型修复：此前五套皮肤全都使用 `winefox` 几何与动画，
      只有原版和蓝色版可共用几何，成熟版 / JK / 汉服会出现 UV 错位。
      按上游 `geckolib/maid_model.json` 分别绑定几何与有序动画列表，
      后载入 clip 覆盖前者，最后补默认动画；蓝色版单独保存动画覆盖，
      成熟版使用上游 0.7 缩放，其余保持 0.65。保留现有皮肤 ID 与存档。
      同几何的原版 / 蓝色版互切时重建动画骨骼队列，避免继续使用上一套 clip。
      静态手办 / 雕像按这些内置模型的默认并行动画隐藏辅助特效、
      表情、坐具、雨伞手臂与 JK 背景，避免未执行动画时露出多余部件。
      静态渲染器将 Gecko 骨骼的弧度转换成 GL11 所需的角度，
      修正默认骨骼姿态（例如 JK 的面部饰件与肢体）几乎未旋转的问题。
      新增资源保持上游原文件及 CC BY-NC-SA 4.0 许可，署名见 `NOTICE.md`。
      验证：完整 `build`；Java 25 + LWJGL3 + Angelica 开发客户端加载
      4 套独立几何与 5 套动画，五套站立 / 坐下及静态预览截图通过，
      连续换装的主动画与骨骼队列归属断言通过，家具与三种棋盘截图回归通过。

- [x] **动画运行时改为上游 GeckoLib 4（vendored）**：从
      `ref/upstream-1.20` 复制 `geckolib3`（178 文件）、`molang/runtime`
      （36 文件）与 `client/animation/gecko/molang`；包名改为
      `com.github.tartaricacid.touhoulittlemaid.geckolib4`。3.x 的
      `com.eliotlash` / `net.geckominecraft` / `GeckoLibConfig` 已删除。
- [x] 1.7.10 兼容层：`Mth`、`Direction`、`Vec3`、`PoseStack`（JOML 矩阵
      栈）；实体渲染用 GL11 + Tessellator。Jackson 随模组打包。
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
        `sleep` 按女仆床座位类型触发，`swim` 用 `isInWater() && isSprinting()` 近似。
      - **降级**：1.7.10 只有 `EntityPlayer` 有原生 item-in-use 状态；
        P6 已为女仆补充 DataWatcher 使用手/剩余时间及手别挥动实体状态，
        驱动 `use_mainhand` / `use_offhand` 和对应条件动画。
        棋局状态已驱动 `game_win` / `game_lost`。雪球互动的客户端状态与挥手共用原有同步机制，
        杂项控制器播放 `pick_up_snowball` 和 `beg`，并保留上游的优先级。
        1.7.10 讨食任务启停时更新 DataWatcher 的临时标记，客户端据此循环播放 `beg`。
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
      - Gecko 模型使用包内动画，旧版模型转换后使用默认 Gecko 动画并读取已适配的动作；
      - P5 读取包名、作者、描述、日期、版本、动画图标、模型预览比例和推荐音效包。
        `extra_textures` 的 ID 沿用上游按纹理路径生成的 MD5 后缀，共享几何与动画。
        目录和 ZIP 的 `assets/<domain>/lang/` 支持现代 JSON 和旧式 `.lang`，语言代码忽略大小写。
        包名、模型名和描述依次查外部当前语言、外部英语、1.7.10 语言表。
        1.7.10 只在模型元数据入口解析这些译文，无需注入全局语言表。
      - P5 内置模型及其原 ID 优先注册，外部目录、ZIP 和包描述文件按名称排序，
        同 ID 首个成功加载的条目生效。内置贴图继续走原版资源管理器的叠放顺序；
        外部包贴图从同一目录或 ZIP 上传。
      - P5 手办创造栏通过客户端代理读取模型注册表，列出内置模型和已载入目录 / ZIP 模型包的全部 ID；
        专用服务器保持只依赖内置模型清单。
- [x] P5 随模组发布并优先安装上游默认模型包：导入 808 个模型资源文件，包含 234 个女仆模型条目
      和 63 个椅子模型条目；不重复打包项目已独立收录的 OGG 语音。`BundledMaidModelPack`
      支持开发目录与正式 JAR 两种资源 URL，启动时覆盖安装到 `<gameDir>/tlm_custom_pack/`
      并在外部用户包前加载。文件目录和 JAR 类加载器专项都解出 808 个文件，清单计数均为 234 / 63；
      上游美术继续遵守 CC BY-NC-SA 4.0，模型清单、作者页和语言资源保留贡献者署名。
- [x] 手持物品 / 头部 layer：`RenderMaid` 在骨骼矩阵内绘制主/副手物品
      （`RightHandLocator` / `LeftHandLocator`，`ItemRenderer`）与 head 槽
      方块（`ItemSkull` 走 `TileEntitySkullRenderer`，`ItemBlock` 走
      `ItemRenderer`，等价上游 `GeckoLayerMaidBipedHead`）。
      **上游 Gecko layer 本身不渲染普通头盔/胸甲/腿甲**，可见护甲由模型包的
      条件动画（如 `head:default`）表达；移植遵循这一点。
      - 冒烟：骷髅头与铁剑均正确显示在头/右手；骷髅头按 Gecko 头部 pivot
        上移 0.3 格校准。
      - P5：玩家头颅读取 `SkullOwner` 的 1.7.10 复合资料和旧式字符串，交由原版头颅渲染器
        选择皮肤。缺少有效资料时由原版使用默认皮肤，`show_custom_head` 也控制头颅显示。
      - P5 手持方块尺寸修复（2026-11-22）：上游 `GeckoLayerMaidHeld` 依赖
        `THIRD_PERSON_*_HAND` 的物品显示变换；1.7.10 `ItemRenderer` 不会自动缩小方块，
        需由调用方提供 `RenderBiped` 的 `0.5 × 0.75 = 0.375` 缩放。
        主/副手共用修复，识别原版 3D 方块及 Forge `BLOCK_3D` helper，
        平面方块图标和其他物品保持原渲染路径。
        验证：`gradlew.bat spotlessApply build --offline --no-problems-report` 通过；
        Java 25 / Angelica 开发客户端渲染草方块、石头、玻璃双持及坐姿草方块，
        对照花和铁剑，连续 30 帧无 OpenGL 错误。截图与日志位于
        `_work/held-block-smoke/client/screenshots/held-blocks.png` 和
        `_work/held-block-smoke/client.log`；临时测试独立 source set，不进入发布 jar。
      - P5 普通手持物品尺寸修复（2026-11-22）：上一轮只覆盖立体方块，
        花、食物、工具和武器仍缺少调用方的第三人称缩放。补齐 `RenderBiped` 的
        普通图标 `0.375`、`isFull3D()` 工具/武器及原版弓 `0.625` 缩放，
        主/副手共用；立体方块仍为 `0.375`。
        验证：`spotlessApply build --offline --no-problems-report` 通过；开发客户端
        对照草方块、花、铁剑、铁镐、弓、苹果、木棍及坐姿持剑，31 帧无 OpenGL 错误。
        截图 `_work/held-block-smoke/client/screenshots/held-items.png`，
        日志 `_work/held-block-smoke/items-client.log`。
      - P5：背部横幅复用上游 `maid_banner` 网格、贴图和 `BackpackLocator`。
        在 GTNH 2.9.0 通过 Et Futurum 2.6.65 现有的横幅纹理缓存取得底色和叠加图案，
        以反射隔离可选客户端依赖。模型清单的 `show_backpack` 对背包、背部物品和横幅生效，
        换色变体继承该设置。女仆睡眠、隐身、关闭背部物品或模型缺少横幅所需定位骨骼时隐藏横幅。
      - P5：模型清单的 `show_custom_head` 默认开启，换色变体继承该设置。女仆储物区第六格同步一份
        展示副本，方块通过 1.7.10 装备渲染器显示在头部定位骨骼上方，随头部转动。
        `show_custom_head` 同时控制头部装备和展示格方块。耐久物品和 Et Futurum 横幅使用背部渲染路径。
      - P5 收尾：原先统一头部高度已由逐模型网格校准取代，头饰和背部附件专项见第 167 节；
        附件重复动画位移的历史修复见第 166 节。
        锁定上游的额外手部列表默认为空且无内置实现，第三方额外手部模型仍需专用对接。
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
      - 载具坐姿：渲染坐姿合并女仆命令坐下状态与 `ridingEntity.shouldRiderSit()`；
        1.7.10 `Entity#shouldRiderSit` 默认为 true，载具可覆写。扫帚等座位实体维持的
        `rotationYawHead` 仍作为头部朝向输入。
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
- [x] P5 皮肤格实时预览、模型包图标及纵向序列帧动画
- [x] P5 旧版 Bedrock 模型：模型浏览器可加载旧包，复用 Bedrock 几何转换器
      和默认 Gecko 动画。标准头、躯干和四肢映射到动画骨骼。旧模型重复骨名以
      最后一个定义为准，适配钓瓶落等内置模型；无法解析父骨时跳过该模型。
- [x] P5 旧版模型按清单加载赫卡提亚维度外观、若鹭姬坐姿，以及饰件浮动、旋转和往复转动。
      使用 Gecko 骨骼坐标，纹理变体沿用同一组动作。原版模型包 234 个 ID 注册通过，
      实机验证了维度饰件、头盔覆盖和坐姿手臂动画。
- [x] P5 旧版 JS 动画：目录和 ZIP 模型包的 legacy `animation` 清单按顺序加载动作，
      使用随发布包分发的 Rhino。脚本使用旧版女仆状态、骨骼接口与 `GlWrapper` 变换，
      由白名单桥接到 1.7.10，任意 Java 类访问不受支持。脚本错误记录在客户端日志，
      模型仍可用 Gecko 动画显示。原版 `authors_and_credits` 的两个脚本通过实机验证。
- [x] P5 旧版通用造型动作：恢复眨眼、讨食、受伤、耳朵、尾巴、翅膀、裙摆、睡眠、护甲与低血量骨骼。
      省略动作列表的旧版模型沿用基本动作组。实机验证灵梦眨眼的开合及坐姿裙摆。
- [x] P5 按任务切换旧版饰件：映射 `MaidTaskAnimation` 的任务条件与 Show/Hidden 骨骼，
      1.7.10 的喂食任务沿用当前 `feed_owner` ID。实机验证 Cyra 切换近战任务后显示饰件。
- [x] P5 旧版基础姿势：按清单顺序执行上游转头、步态、挥手、双手使用、坐姿和备用手臂骨骼动作。
      默认动作组和 `animation/maid.default.js` 共用上游顺序。精简客户端验证灵梦步态、转头与坐姿，
      若鹭姬继续依照显式动作列表。上游已停用的便携音频动作对应空操作。
- [x] P5 旧版实体基础动作：解析 `EntityBaseAnimation` 的三轴三档旋转、钟摆、浮动、随机骨骼、
      主世界/下界/末地变体、游戏昼夜和两种时钟。昼夜每 24,000 tick 循环，下界显示骨骼
      按下界维度 ID 判断，补正上游对累计时间和下界维度的检查。
- [x] P5 旧版女仆外观：额外的头部、手臂和腿部骨骼，垂直腿部、反向眨眼、头发、马尾、
      讨食耳朵、生命值阈值和指针、背包与护甲变体。护甲根据原版 1.7.10 生物群系基础温度、
      天气和女仆所穿护甲计分。1.7.10 自带的 ICU 裁剪版缺少农历数据，节日动作使用随包分发的
      lunar-java（MIT）。背包等级和靠旗沿用上游弃用接口的表现。
- [x] P3 所穿护甲接入 1.7.10 Forge `ArmorProperties`。女仆自身的四个装备槽提供护甲值、
      减伤和耐久，损坏的装备从原槽移除，手持的护甲不参与。效果也同步至旧版模型及 JS 查询。
      `ChallengeAdvancement` 的护甲挑战由 `MaidInventory` 监听有效换装，初始装备与存档加载不触发。
      任意合适的护甲解锁「整装待发」。Forge 1.7.10 无原版下界合金，使用 GTNH 的 Et Futurum
      四件注册护甲判定全套挑战，首次奖励 50 点经验。未安装该模组或禁用该套装时无法触发全套挑战。
- [x] P5 玩家外观命名彩蛋：自定义名 `=>玩家名` 触发上游 `SpecialMaidRenderEvent` 的玩家外观，
      之后改成普通名字即恢复所选模型。宽臂和细臂几何沿用上游文件，定位骨骼接入 Gecko 手持物和背包层。
      玩家皮肤在客户端后台查询，读取皮肤的细臂标记并保留 64×64 皮肤外层。64×32 皮肤通过镜像补足左侧肢体。
      皮肤加载期间或查找失败时显示 1.7.10 默认 Steve。移动、物品使用、坐下和骑乘沿用上游的玩家外观动作。
- [x] P5 模型包命名彩蛋：目录与 ZIP 包的 `maid_model.json` 支持 `easter_egg` 明文和 SHA-1 名称匹配，
      与上游一样依次解析 `=>玩家名`、SHA-1、明文。命名只改变渲染外观。模型浏览器及模型切换器
      共用上游彩蛋占位图，保留说明提示，禁止从占位条目选用真实模型或打开详情。
      精简客户端验证上游 `moesumika`、即时注册 ZIP、贴图变体、名称优先级和浏览器选择。
- [x] P5 坐垫物品栏预览复用 `RenderEntityChair` 的旧版脚本与 Gecko 动画。Forge 1.7.10 按模型缓存
      离体坐垫，以客户端世界 tick 和帧间插值推进动画，卸载世界时清理。无世界时显示静态几何。
- [x] P5 掉落物和展示框内的坐垫复用同一动画预览。Forge 1.7.10 的两种场景都通过 `ENTITY` 渲染，
      以 `RenderItem.renderInFrame` 区分。地上的模型保留旋转和浮动，展示框使用固定变换并沿框面向外偏移。
- [x] P5 手持坐垫通过 Forge 的 `EQUIPPED_FIRST_PERSON` 和 `EQUIPPED` 复用该动画预览，使用上游
      `models/item/chair.json` 各自的第一、第三人称模型变换。1.7.10 的原版头部装备渲染仅接收方块物品
      和头颅，坐垫作为普通物品没有 `head` 入口。

## GUI / 网络

- [x] 使用 Forge 1.7.10 自带 `SimpleNetworkWrapper`，在 `CommonProxy` 注册消息
- [x] 上游功能消息逐项映射：`CheckSchedulePosMessage` 使用 `HomeModeWarningMessage`；
      `ServantBellSetMessage` 由同名 SimpleNetworkWrapper 消息承接；女仆配置的
      `MaidSubConfigMessage` 合入 `MaidConfigMessage`，任务页关闭时由服务端容器刷新 Brain。
      打开方块/实体界面通过 `IGuiHandler`，信标设置通过 `MaidBeaconContainer.enchantItem`
      与窗口属性同步，避免为 1.7.10 原版容器再复制上游专用消息。
      其余已移植功能由对应 1.7.10 消息、容器同步或原版实体/声音同步承接；YSM、Curios
      与 AI/LLM 专用消息因目标环境缺失依赖或超出本轮范围而不注册。
- [x] `MenuProvider` → `IGuiHandler` + `Container`
- [x] **GUI 改用 1.7.10 原版 `GuiContainer` + `Container` + `IGuiHandler`**：
      ModularUI2 的 `ModularPanel` 主题底板无法可靠关闭（`disableThemeBackground`
      需配合 `disableHoverThemeBackground`，且仍会画默认面板），自定义纹理被
      整块 `#C6C6C6` 覆盖。原版 `drawTexturedModalRect` 与上游 1.20 的
      `blit` 等价，背景与槽位位置可直接照搬。
- [x] P4 移除 ModularUI2 的 Gradle 与 Forge 依赖声明。开发运行时直接加载
      NEI `2.8.143-GTNH` 和 Baubles Expanded `2.2.24-GTNH`。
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
- [x] P3 接入背部物品和聊天气泡。与上游一致，从女仆储物区第六格取展示物品，
      1.7.10 以有耐久的物品替代 `Vanishable`，在 Gecko 背包定位骨骼上用装备渲染器绘制。
      气泡以同步的单条短时颜文字显示日常、睡眠和受伤反馈，也可同步繁殖任务文字的翻译键。
      1.7.10 使用原版字体和 GL11 绘制气泡，客户端按语言表换行显示。
- [x] P3 配置页按上游绘制黄色声音频率、深红色拾取类型及带阴影标题。
      Shift 点击仅在玩家主背包和快捷栏两组槽位间转移。
- [x] P3 共用界面显示药水状态、日程时间段、模型显示名称及任务条件。
      1.7.10 对已被追踪的生物不会持续同步完整药水列表，改由打开的女仆容器
      每 20 tick 向查看者发送药水持续时间和任务条件结果。药水按原版
      `Potion#isBadEffect` 分有害和其他两类，持续时间按 1.7.10 的 tick 计数显示。
      御币、灭火器和弓箭提示遵循移植版实际支持的装备槽位。女仆受雷击后的好感度信息
      提示显示上游红花标记。近战模式提示副手灭火器可对耐火目标追加攻击；五子棋胜场数和对应段位接入女仆信息提示。
      模型包的 `{翻译键}` 通过 1.7.10 语言表解析，缺少译文时显示模型 ID。
- [x] 任务配置页：上游 `DefaultMaidTaskConfigGui` 的 `default_task_config.png`
      + 提示文本；点击任务后服务端按上游行为切到该页
- [x] P4 战斗任务目标配置：移植 `AttackTaskConfigGui` 和 `AttackListData`。近战、弓箭和弹幕
      共用每名女仆的敌对 / 中立 / 友好名单。1.7.10 使用实际的实体注册名（如 `Zombie`），
      保留上游每页七条、添加、删除和状态切换。女仆 NBT 保留已暂时卸载的模组条目。
      服务端校验当前窗口、女仆、主人与距离，并在列表变化时同步。配置页 Shift 点击只在背包与快捷栏间转移。
      默认敌对为 `IMob` 与末影龙，友好为驯服类生物和 NPC。中立判断使用 1.7.10 的复仇与最近命中目标，
      玩家、有主宠物、`MaidNoAttack` 命名和全局忽略名单优先从索敌候选中排除。
      女仆弹幕命中使用独立的命中保护，弓箭沿用原版 1.7.10 射弹碰撞。
      上游已废弃的 `ItemMonsterList` 保留提示物品。
      精简 Java 25 客户端和集成服验证见 `TESTING.md` 第 20 节。
- [x] 皮肤页：`skin_select.png` / `skin_select_side.png`，左侧鼠标跟随预览、
      15×24 皮肤格（20/30 间距）、关闭按钮；五套内置 winefox 皮肤可切换
      及外部 Gecko 模型包
- [x] 音效页：上游两栏深色布局、内置及外部语音包列表，外部音频复用原版声音引擎。
- [x] P3：模型和音效选择在服务端 tick 应用并授予对应上游成就。保留距离、归属和模型切换配置校验，
      语音选择校验 ID 字符和长度，模型选择继续支持客户端模型包 ID；服务端不要求安装客户端资源。
- [x] P4：全局配置侧边按钮和 Forge Mods 菜单接入内置 Cloth Config v11
      （`shedaniel/cloth-config@3f08c07ad8ac425b34b9ddda0173850e9f4f2b52`）。
      Forge `ConfigScreenFactory` 改用 FML `IModGuiFactory`；界面用
      `GuiScreen`、`IChatComponent`、`GuiTextField`、GL11 和 Forge 滑块。
      分类、搜索、列表、下拉选择、默认值、校验和保存确认均在客户端运行。
      仍写本地 `touhou_little_maid.cfg`，重启后应用。连接远程服务端时为
      只读，服务端配置由管理员管理。开启全局配置时原女仆容器会正常关闭。
- [x] P4：AutoConfig 改用 1.7.10 FML 配置目录，保留 POJO 注册、自定义 GUI
      提供器、监听器、分区和 JSON/JSON5/TOML/YAML。SnakeYAML 升级到 2.x，
      YAML 以普通映射输出，读入时只允许配置类根标签。Jankson、toml4j、
      SnakeYAML 随模组 relocate。Forge/Fabric 独立入口和 1.20.1 渲染层
      不适用于本端口。上游语言文件的在用键转换为 `.lang`。
- [x] P4：配置页按 Cloth Config v11 的标签栏、滚动搜索、深色列表、
      右侧重置列、内联下拉框和底部保存栏布局呈现。箭头和列表控件沿用上游 GUI 图集。
      1.7.10 的滚轮使用像素平滑滚动，列表和标签通过 GL 裁剪。
- [x] P4：女仆全局配置使用上游 `MenuIntegration` 选择的 Globalized 布局。
      左侧目录可折叠，并定位到同一列表中的分类标题；搜索覆盖所有分类。
      默认展开目录，对齐参考截图。
      语音频率及家园范围等有界设置按上游改用滑块。
- [x] P4：全局配置补齐诱导物品、跟随范围、弹幕索敌范围、女仆模型切换、女仆背包及
      攻击目标黑名单、家园与回血餐点黑名单，以及坐垫模型切换、任意玩家破坏坐垫。
      1.20 物品标签改用 `#OreDictionary 名称`，攻击黑名单使用 1.7.10 实体 ID。
      弹幕索敌和坐垫拆除权限的出厂值与上游一致，分别为 64 格和任意玩家可拆。
      家庭餐和回血餐默认排除毒马铃薯、腐肉、蜘蛛眼；背包和攻击目标黑名单默认为空。
      工作餐、家庭餐和自愈餐额外支持物品注册名完整匹配的正则黑名单，配置可即时刷新。
      持诱导物品可吸引附近女仆，讨食状态驱动 Gecko 与旧版模型动作。
- [x] P6 餐点正则黑名单：工作餐、家庭餐和自愈餐分别使用 Forge `.cfg` 列表配置；
      正则按完整物品注册名匹配，Cloth 保存时校验语法并即时重载。精简 Brain 冒烟验证匹配和非匹配结果。
- [x] P4：杂项接入庭灯 P 点消耗、容量、吸收范围、妖精 P 点掉落及死亡损失。
      沿用主线配置键和数值范围，从独立 Cloth 分支迁移庭灯配置。专用服务端通过两段
      16 位窗口属性同步储量和容量；降容量时保留存档中的余量。
- [x] P4：妖精生成维度黑名单默认使用 GTNH 的维度 ID `-1`、`1`、`7`，
      分别对应下界、末地与暮色森林。旧默认列表自动迁移，自定义列表照常读取。
      自定义暮色森林维度 ID 的实例仍可用 `twilightforest:twilight_forest` 按世界提供器匹配。
- [x] P4：按 1.20.1 的 `MenuIntegration` 和 `GlobalAIIntegration` 对齐六个分类、
      三个 AI 子分类及 76 个设置项的顺序、控件和中英文文案。可用项目仍使用现有 Forge
      配置键和 1.7.10 数值约束。气泡、表情、原版替换、新妖精模型和无敌粒子现在可以编辑。
      Curios 槽等范围外选项继续显示上游默认值。占位列表可展开查看。
      调试日志、零食柜装饰和附魔 ID 为本端额外选项，保留在 `.cfg` 文件中。
- [x] P4：内置 Patchouli 1.20.1 的书籍阅读界面、版式和文本命令，封装在
      `touhoulittlemaid.patchouli`，客户端通过 1.7.10 `GuiScreen` 和资源管理器读取
      《记忆中的幻想乡》，书目在 `book.json` 显式列出。提供双页、分类、搜索、章节跳转、
      中英文及图片、物品和实体预览。`GivePatchouliBook` 默认开启，通过 Forge 持久 NBT
      每玩家发放一次，背包满时在下次登录重试。
      女仆侧栏触发的 `OpenPatchouliBookEvent` 已移植为客户端 Forge 事件，向扩展提供女仆和当前任务；
      若监听器未切换屏幕，则回退打开内置任务手册。通用第三方图书注册 API 仍未移植。
      祭坛结构改用实际模板的六层切片，配方页查询当前祭坛配方与工作台数据，实体产物
      使用本端祭坛占位物品。坐垫与坐垫显示器的手册页直接读取工作台配方。
      此次移植覆盖女仆手册使用的页面类型，进度锁、编辑器、世界投影和通用第三方图书
      注册 API 未移植。保留书籍 CC BY-NC-SA 4.0 及 Patchouli CC BY-NC-SA 3.0 署名。
- [x] P6 上游工作餐返还容器采用逗号分隔的双字符串行，因此复用 1.7.10 Cloth 的字符串列表编辑器，
      不依赖新版本配置对象类型。
- [x] P4 Cloth Config v11 组合按键字段 `startModifierKeyCodeField`。支持 Alt、Ctrl、Shift
      配合键盘或鼠标按键，录入后按完整修饰键状态匹配。使用不可变值、1.7.10 键号和
      负数鼠标键号。原版 `KeyBinding` 仍只存单键，组合键由扩展通过保存回调管理。
- [x] P4 Cloth Config v11 的嵌套对象列表。扩展可用 `NestedListListEntry` 和
      `MultiElementListEntry` 为对象提供多个子控件，并从草稿组装类型化结果交给列表保存回调。
      1.7.10 界面复用展开、增删、重置与校验，选中条目后按 Alt + 上下方向键调整顺序。
- [x] P5 模型浏览器可异步浏览上游 HTTPS 目录并下载女仆模型 ZIP。采用上游大小和 CRC32 校验，
      由现有 ZIP 模型加载器在客户端注册，无需重启。流程仅发送普通 HTTPS 请求，省去旧目录的
      HTTP 备用线路及玩家身份请求头。精简客户端从线上下载 `inu_sakuya-1.0.0.zip` 并显示新增模型。
- [x] 功能背包页已由 `MaidBackpackContainer` 提供，背包物品决定容量及机器槽位，
      GUI 显示现有容器的实际槽位；背包页可通过顶部主界面页签返回。
- [x] 女仆槽位底图：1.7.10 的 `Slot` 不画底，改用原版 `generic_54.png`
      的 18×18 格；最后一格背包槽画 `empty_back_show_slot.png` 箭头
- [x] P4 空槽轮廓：核对 1.7.10 原版 jar 后，护甲槽使用现有
      `textures/items/empty_armor_slot_{helmet,chestplate,leggings,boots}.png`；
      主副手缺少上游 sword/shield 空槽资源，改用本项目绘制的像素轮廓，
      不引入新版本 Minecraft 资产。仅空槽显示轮廓。
- [x] P4 主界面补齐上游 `EmptyBackpackContainerScreen` 的背包分区和三组
      锁定遮罩；遮罩仅为装饰，不创建虚假的可操作槽位。现有功能背包仍使用
      服务端容器的实际坐标。
      截图中的大箱子是上游饰品页按钮。P4 饰品页已接入此位置（85,97 / 54×63），
      使用上游开箱、关箱图案和独立饰品页贴图。
- [x] P4 女仆饰品页：独立 `IInventory` 保存 30 格，按好感度开放 10 / 20 / 30 格。
      重用页签消息，服务端校验主人、距离及槽位数，容器负责同步物品。
      好感度跨过解锁阈值时关闭已打开的页面，降级时掉落超出范围的饰品。
      Forge 拒绝生成掉落物时将物品保留在锁定槽内，重新解锁后可取出。
      旧存档首次读取时从可用背包格迁移每种饰品的第一件，直至槽位用完，保留其耐久和 NBT。
      相机和魂符保留饰品，死亡墓碑收纳饰品，复活胶片剔除饰品数据以防复制。
      绀珠之药在减伤后确实致死时触发，第六次消耗后破损，虚空伤害可绕过保护。
      女仆独立槽不依赖玩家的 BaublesExpanded。1.7.10 通过可选 Et Futurum 提供不死图腾，
      上游 Curios 页和依赖 Curios 的第三方饰品挂钩按 `PLAN.md` 排除，不作为本轮待适配项。
      Java 25 精简开发客户端与集成服务器验证见 `TESTING.md` 第 17 节。
      模型下载入口位于模型浏览器，全局配置按钮已接入内置 Cloth Config。
- [x] P4 状态数值修复：`drawGuiContainerBackgroundLayer` 使用屏幕绝对坐标，
      原有数值却使用相对坐标，导致显示在界面之外。移到 foreground 绘制，
      与原版容器的坐标平移及深度一致。任务列表首尾翻页按钮禁用并变暗，长任务名按行宽裁剪。
- [x] P4 GUI 比例遵循玩家设置：移除打开时自动降低比例与关闭时恢复比例的逻辑，
      不修改 `gameSettings.guiScale`。界面与预览裁剪按原版 `ScaledResolution` 读取当前比例。
- [x] P5 模型浏览：每页最多七个模型包，网格 11×5 并逐行滚动，跨包搜索匹配模型名、
      描述及 ID。选中模型通过现有服务端消息生效，模型配置了已知的语音包时一并切换。
      按 Shift 点击进入独立预览，可旋转、平移、缩放及试穿装备、切换行走和坐姿。
      返回保留浏览状态。验证见 `TESTING.md` 第 21 节。
- [x] P5 详情页支持讨食、骑乘低凳及上游网格地板。1.7.10 通过原有实体渲染器及 GL11
      在同一相机中绘制离体女仆、低凳和地板。坐姿与骑乘排除不兼容的预览动作。
- [x] P5 女仆浏览器缩略图缓存，按上游默认关闭。1.7.10 使用单个离屏帧缓冲，
      每帧最多生成五个当前可见的静态缩略图，最多保留 192 个，资源重载时释放并重建。
      缩略图未就绪、关闭缓存或缺少 FBO 时显示实时模型。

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
- [x] 早期 ModularUI2 2.4.1 实现：实体实现 `IGuiHolder<EntityGuiData>`，
      `EntityGuiFactory.INSTANCE.open` 打开面板；服务端动作走
      `InteractionSyncHandler`。P4 改用 1.7.10 原版容器。

## 方块 / 物品

- [x] P2：按锁定的上游 1.5.3 核对注册名，73 个物品、16 个方块和 15 类 TileEntity 均已覆盖。
      内置手册是本端额外物品；祭坛和雕像保留隐藏的旧版方块物品映射。
      `picnic_mat` 方块对应 `picnic_basket` 物品，保留旧存档别名。
- [x] P2：按 1.7.10 的资源入口核对方块状态与配方。
      上游 16 份方块状态由 metadata、TileEntity 和客户端渲染接管。庭灯另有 GTNHLib 方块状态模型。
      六条工作台配方由 `GameRegistry` 注册，43 条祭坛配方由 `AltarRecipes` 注册，
      1.20 配方标签按原版方块、物品或矿辞适配。验证见 `TESTING.md` 第 7 和 15 节。
- [x] P2：接入登录奖励战利品表的初始魂符。默认开启的 `GiveSoulSpell` 绑定领取玩家 UUID，
      与原有内置手册使用各自的 Forge 持久标记。满背包时生成有拾取归属的掉落实体，
      生成被 Forge 取消则下次登录重试。既有玩家在启用后首次登录同样可以领取。
- [x] P2：修正女仆床与庭灯在正常破坏入口丢失状态。1.7.10 在移除方块后调用 `harvestBlock`，
      女仆床延迟移除以便按床头的 TileEntity 读取染料，两半中键选取均保留颜色。
      庭灯由上半方块移除时一次性发放带完整设置的物品，两半均阻挡活塞。
      登录奖励和方块破坏均通过 JDK 25 构建与精简集成客户端专项，见 `TESTING.md` 第 154 节。
- [x] P5：`point_item` 和 `life_point` 随原版外观切换用于经验瓶和 Et Futurum 不死图腾，
      由 1.7.10 物品图集读取，可用玩家资源包覆盖。
- [x] P6：复核其余跨版本标签、挂画变体和暮色森林巫妖护盾适配。
      猪灵、TaCZ、Spawn Animations 标签对应目标包缺失的实体 / 模组；载具标签由本端资源包读取器处理。
      酒狐画作已在后续视觉对齐中接入原版挂画与独立图集，验证见 `TESTING.md` 第 163 节；暮色森林巫妖护盾已按
      GTNH TwilightForest 2.7.45 的 1.7.10 投射物伤害规则与 `EntityDanmaku` 实际伤害源核对，详见 `COMPATIBILITY_AUDIT.md`。

- [x] 物品 A 组：`sanae_gohei`、`extinguisher`、`favorability_tool_add/reduce/full`、
      `kappa_compass`、`monster_list`、`entity_id_copy`、`owner_conversion_tool`
      - `kappa_compass`：1.7.10 无 `Activity`，点位键改为 `work`/`idle`/`rest`，
        维度由 `ResourceLocation` 降为 `int`；写入女仆依赖新增的
        `EntityMaid` 日程坐标（NBT `MaidSchedulePos`）
      - `entity_id_copy`：使用 Forge `EntityInteractEvent` 拦截交互，客户端复制 1.7.10
        实体注册名并在聊天栏确认。
      - `owner_conversion_tool`：上游 `tameMaid` 的 NTR 分支移到
        `EntityMaid#interact`（非主人右键转让）
      - 音效：P5 已接入上游 `InitSounds.COMPASS_POINT`（`item.compass`）。
- [x] 背包 C 组：`maid_backpack_small/middle/big`、`crafting_table_backpack`、
      `ender_chest_backpack`、`furnace_backpack`、`tank_backpack`
      - `api/backpack/IMaidBackpack` + `entity/backpack/BackpackManager` +
        `item/BackpackLevel`；右键女仆装备、剪刀取下，换背包时归还旧背包
      - 女仆物品栏总计 42 槽（6 装备 + 36 储物）；容量按背包类型限制。
        超出容量的物品在换/取背包时掉落
      - P3 补齐展开页。普通背包可访问全部储物格，功能背包复用 1.7.10 的
        合成配方、末影箱和熔炉槽。炉内物品与进度存入女仆 NBT，取下时返还炉内物品。
      - 储罐容量 10000 mB，通过 Forge 1.7.10 流体容器在两个槽内收放流体。
        取下后液体存入背包物品，装备后恢复。死亡时背包及内容归入墓碑或掉落。
      - P5：`BackpackLocator` 使用上游七种独立 Bedrock 背包模型和贴图。空背包、睡眠、隐身、
        女仆关闭背包显示或模型清单关闭 `show_backpack` 时隐藏。
- [x] 物品 B 组（纯物品）：`chair_show`、`substitute_jizo`、`trumpet`
      - 1.7.10 `Entity` 没有 `setEntityInvulnerable`；`EntityMaid` 增加
        `maidInvulnerable` 标志并覆盖 `isEntityInvulnerable`
      - P3 `trumpet`：召回同维度已加载的自家女仆，持久索引报告其余数量；
        以玩家 NBT 的世界时间戳实现 200 tick 冷却（1.7.10 无物品冷却 API）。
      - P3：使用 `EnumAction.bow` 对齐上游小号持用姿势，松开时剩余至少 20 tick 即可触发。
        有效使用解锁独立成就「ZUN号」，即使当前维度没有可召回的女仆。召回提示使用 1.7.10 聊天支持的 `%s`，
        未召回的索引记录包括其他维度的女仆，统一提示使用红狐卷轴查找。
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
        （`IItemRenderer`）绘制实际 `textures/blocks/<name>.png` 或 `textures/items/<name>.png` 2D 图标，
        不再依赖方块本体模型
      - 旧格式：`LegacyGeoConverter` 把 `format_version 1.10.0`
        （`geometry.model`）转换为 1.12 结构，供 chair 模型包使用
      - P3：女仆空闲时寻路使用键盘、书架和电脑，工作/休息、受伤、拆块时离座。
        玩家与女仆共用占座校验；运行期实体 ID 不再写入方块存档，重载后以座位坐标查重。
      - 好感按类型保存 24000 个女仆 tick 的冷却，坐下不能重复刷取。旧 `ForgeData` 冷却会迁移。
- [x] `chair`（椅子，实体 + 物品）
      - `ItemChair` 右击方块放置 `EntityChair`，朝向按 45° 取整。普通右击乘坐，
        潜行右击配置。玩家攻击可拆下坐垫，默认任何玩家可拆；关闭
        `chairCanDestroyedByAnyone` 后限主人或无主坐垫
      - 实体数据经 1.7.10 dataWatcher 同步：模型 ID、坐高、可骑乘、无重力、
        owner；NBT 持久化
      - 渲染：`ChairModelLoader` 读取内置 `maid_chair.json`（33 个模型），
        按 modelId 加载 `models/entity/<id>.json` 与 `textures/entity/<id>.png`；
        `mounted_height` 按上游 `(v-3)*0.0625` 转换
      - P5：目录和 ZIP 的 `assets/<域>/maid_chair.json` 接入选择界面、创造栏及世界渲染，
        复用通用 Bedrock 几何和贴图读取。支持 `extra_textures` 的上游变体 ID、内置旧式动作和
        Gecko `parallel0`–`parallel7` 动画。缺少对应包的客户端显示默认坐垫，服务端应用选择包传来的座椅参数。
        旧版外部坐垫脚本按清单顺序与内置动作一起运行，复用 Rhino 的骨骼和 `GlWrapper` 桥接。
        脚本可读乘客、朝向、种子、维度、时间和天气。昼夜判断按 24000 tick 循环。
        客户端显示包图标、作者与说明，并使用外部语言文件解析包名、模型名和描述。
      - P5：世界中的坐垫读取清单内的通用动作及乘客显隐、俯仰和偏航动作。水车旋转，
        大型招财猫摇动前爪并显示系统时间。缓存骨骼姿势且共享静态几何和贴图。
      - P5：潜行右击打开 `GuiChair`，按包浏览、搜索及翻页。普通点击应用，Shift 点击或右键打开详情，
        详情支持旋转、平移、缩放、地面和按座高显示乘客。1.7.10 在同一个无库存槽的 Forge 窗口内切换页面。
        点击应用发送 `ChairModelMessage`（网络 id 6，SERVER）；服务端校验 owner/距离后
        在服务端 tick 写入模型 ID、座高、跟宠骑乘和重力设置。切到禁骑模型时当前乘客立即离座。
        旧版只带模型 ID 的包仍沿用原先的切换行为。
      - P3：将 `BaseAdvancement.generateChair` 的制作及更换坐垫模型移植为可独立解锁的 Forge 成就。
        1.7.10 的制作事件没有配方 ID，按工作台匹配顺序识别随模组注册的普通坐垫配方。
        服务端接受完整或旧格式的换装请求后授予换装成就。
      - 创造栏按内置 `maid_chair.json` 填充全部 33 个椅子模型
        （`ItemChair#getSubItems` 从 jar 内 manifest 读取，服务端同样可用）
      - P3：坐垫物品栏预览用 Forge 1.7.10 的 `IItemRenderer` 代替上游
        `BlockEntityWithoutLevelRenderer`，按物品的模型 ID 和 `render_item_scale` 绘制立体图标。
      - P3：附近驯服生物自动落座，核对主人和可骑乘开关；女仆按空闲日程落座/离座。
        无重力开关实际控制下落，坐高拒绝 NaN。手持坐垫显示器显示座位高度标记。
- [x] `scarecrow`（麻石狐像，双格方块）
      - metadata 编码：bit 3 = 上半，低 2 位 = 朝向；放置时一起放上半，
        空间不足则回退并掉落；破坏任一半移除另一半且不重复掉落
      - P3 在含僵尸的生物群系加入自然生成。1.7.10 用已加载区块的狐像索引代替
        `PoiManager`，默认沿每轴保护 48 格。配置可调整权重、范围和禁用维度。
      - 使用现有方块纹理渲染底座、身体、尾巴和头部；上半碰撞箱随朝向旋转。
- [x] `maid_bed`（女仆床）
      - 双格方块，metadata 编码：bit 3 = 头，bit 2 = 占用，低 2 位 = 朝向；
        放置时生成头部，空间不足回退并掉落
      - 染料右键改色（白/黑/黄/蓝/绿/紫/粉），颜色存于 `TileEntityMaidBed`
        的 `BedColor`（上游 `DyeColor` → 1.7.10 染料 metadata）
      - 掉落物通过 `dropBlockAsItemWithChance` 写入颜色 NBT，物品 tooltip 显示颜色
      - 渲染：TESR 按颜色加载 `maid_bed/<color>` bedrock 模型与纹理
        （白/黑/黄/蓝/绿/紫/粉），复刻上游变换
      - P3：REST 寻床并通过专用 EntitySit 占床、渲染睡姿；日程切换、受伤、拆床时释放占用，床颜色同步。
- [x] `snack_cabinet`（零食柜）
      - `BlockContainer` + `TileEntitySnackCabinet`（`IInventory`，27 槽）；
        上游用 `ChestMenu.threeRows`，本移植直接复用原版 `ContainerChest` /
        `GuiChest`，GUI id 为 `MaidGuiHandler.SNACK_CABINET`
      - 朝向存 metadata；在上表面手持方块物品时不打开 GUI；破坏时掉落内容物；
        支持铁砧自定义名称
      - P3：女仆受伤时可寻路取食，消耗食物并保留容器返还物，进食有冷却。
        根据上方方块切换 `full`/`half` 顶饰，移走食物恢复无顶饰。
        1.20 可选食物模组 tag 改为 `snackCabinetFullBlocks`/`snackCabinetHalfBlocks` 注册名配置，
        原版蛋糕默认启用 full；不为 1.7.10 添加不存在的食物模组依赖。
- [x] P 点系统：`power_point` 物品、`EntityPowerPoint`、`EntityThrowPowerPoint`
      - 1.7.10 无 Forge capability，玩家 P 点存于 `PlayerPersisted` NBT，
        上限 5；服务端同步御币 HUD，支持 `/tlm power`。关闭 keepInventory 时死亡默认扣 1 点。
        吸收比例 value/100，按上游实际行为，触发溢出时以整颗实体的面值按 4P=1XP 换算。
      - `EntityPowerPoint`：6000 tick 寿命、向 8 格内玩家漂移、随地面摩擦减速、
        受困时挤出方块、遇岩浆弹起。拾取使用 1.7.10 原版收集包。
        拾取模式允许经验的女仆可以走向 P 点，将其转换为女仆经验；1.7.10 无原版经验修补。
        value 经 dataWatcher 同步；渲染按 4×3 sprite sheet 取图标，并按原版经验球朝向镜头
      - `EntityThrowPowerPoint`：1.7.10 `EntityThrowable`，重力 0.07，
        命中撒出 30–88 点，使用原版溅射药水效果；用 `RenderSnowball` 绘制 P 点的物品贴图。
      - P2/P3：妖精死亡按照成年 0.16／幼年 0.32 的默认值直接撒出 P 点实体，遵循 doMobLoot。
        P3 对齐收尾将通用宝箱及发射器改为填充后独立追加 P 点，不占用原版抽取，
        也覆盖通过同一 Forge 入口生成的模组奖池。出生奖励箱的固定 3–9 个道具与通用奖励独立，
        不再重复追加。钓鱼保留 Forge 垃圾池的原鱼获，在垃圾类别独立判定额外一个 P 点；
        原版玩家鱼钩和女仆鱼钩均接入，保留附魔对类别和鱼获的影响。
        搭建祭坛与拾取 P 点用 1.7.10 成就替代进度，首次搭建奖励 5 个道具。
      - 1.7.10 的实体追踪距离以方块为单位，将上游的 4/6 区块换算为 64/96 格，
        并同步散落 P 点的初始速度
- [x] `maid_beacon`（神社庭灯）
      - 双格方块：metadata bit 3 = 上半，bit 2 区分 N-S / W-E；上半发光 15
      - P3 模型：GTNHLib 按原有 metadata 烘焙上游上下半模型及 90° 变体。
        内置资源包声明 `pack_format: 4`，满足 GTNHLib 的 blockstates 读取要求。
        1.7.10 用原版物品图集显示背包和展示框图标，手持和掉落时使用上游 3D 物品模型。
      - `TileEntityMaidBeacon`：每 80 tick 给 8 格内女仆施加效果
        （速度/抗火/力量/抗性/再生），消耗存储；默认吸收 6 格内 P 点，上限 100，
        存储值随掉落物保存
      - P3 右键 GUI：沿用上游庭灯贴图与布局，五种效果图标可选中或再次点击关闭，
        显示每小时消耗、庭灯和玩家的 P 点，提供存入一点、取出一点及溢出开关。
        1.7.10 使用原版药水图集、容器按钮包与进度同步，服务端检查方块和距离。
        吸收有云粒子，已由玩家、女仆或其他庭灯吸收的实体不再计入；容量、范围、耗费可配置。
        安装 NEI 时在庭灯界面隐藏物品栏覆盖层。
        存储、效果和溢出开关随掉落保存。
      - **兼容差异**：保留上游武器附加 3 点攻击力；1.7.10 无攻击速度属性。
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
      - 玩家落子后由客户端后台线程异步计算女仆落子，等待时间沿用上游 250–1499 ms；
        服务端核对棋盘快照、当前回合、坐席和落点，拒绝过期或不合法的回复
      - `GomokuWinCount` 保存在女仆 NBT；按上游 2 / 8 / 24 胜场切换 EASY / NORMAL / HARD / HELL，
        主人获胜时增加计数和 8 点好感度（12,000 tick 冷却）
      - 胜负同步驱动女仆 `game_win` / `game_lost` 动画；离座或重置棋盘清理状态
      - **兼容差异**：玩家固定执黑与上游一致。升段时向对局主人发送客户端消息，播放 30 个村民喜悦粒子、
        `random.levelup` 音效和本地化提示；以 1.7.10 可用表现替代上游不死图腾粒子、铃声和标题/副标题。
        胜场由 1.7.10 成就记录。
      - P3：棋盘朝向保存、同步、模型旋转和点击逆变换已接入。三种棋盘都由「游戏」任务的女仆
        自行入座，受伤、拆盘或超时后离座。正常选子和落子需有存活的女仆入座，默认仅限其主人，
        可通过 `general.maidGomokuOwnerLimit` 允许其他玩家对弈。无女仆时仍可重置或加载残局，
        五子棋的木棍摆谱仅限创造模式。残局道具校验后原子替换棋局并清除旧胜负状态。
      - **降级 2**：固定玩家执黑，
        残局仅接受黑白等量、轮到玩家的棋局。五子棋压缩数据校验长度、重叠和末手边界。
- [x] `cchess` / `wchess`（中国象棋 / 国际象棋）
      - 纯 Java 引擎移植：`api/game/xqwlight`（象棋）与 `api/game/chess`
        （国际象棋），并复制开局库 `book/cchess|wchess/BOOK.DAT`
      - 复用 gomoku 的 3×3 多方块、TE、`S35` 同步模式；棋局以 FEN 保存
      - 玩家执红/白；棋手在客户端后台线程搜索 1,000 ms，随后按上游时序回传 AI 走法；
        服务端校验原 FEN、回合和走法后应用状态，避免同步搜索阻塞服务器主线程
      - 和棋：象棋 60 回合自然限着 / 长打；国际象棋 50 回合 / 三次重复
      - P3：每步先判断有无合法走法。有一方无棋可走时，象棋判该方负；国际象棋仅在该方被将军时判负，
        否则判和并保存逼和状态。读取旧棋盘时修正曾误存为将死的逼和局面。
      - 点击换算沿用上游（象棋 0.304、国际象棋 0.25 格距）；TESR 加载
        `cchess`/`wchess` 棋盘与 `*_pieces` 棋子模型，按棋子类型渲染对应 bone
      - P3：与五子棋共用朝向、女仆入座和残局载入；FEN 校验行数、宽度、棋子及双方将/王，
        载入清除选子、重复、限着和将死状态。固定玩家执红/白，仅接受玩家先走的残局。
      - 胜负同步驱动女仆动画；主人获胜时分别增加 4 点好感度，18,000 tick 共用冷却。
      - 胜局触发对应的 1.7.10 成就。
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
      - P3：空闲时女仆选取四个独立空座，面向中心进食并治疗；每位消耗一件食物，
        返还容器物品并设置进食冷却。日程切换、受伤、拆垫或进食完成时离座。
      - **兼容差异**：槽位 UI 复用原版 `generic_54.png`；祭坛材料用甘蔗替代竹子。
- [x] `broom`（魔理沙的扫帚）
      - `ItemBroom`：右击方块在落点生成 `EntityBroom`（1.375×0.5625，
        检查方块和实体碰撞后放置）；右击扫帚进入驾驶位，潜行攻击回收并保留铁砧命名。
      - P3：同主且能自由行动的女仆可自动登上后座，玩家和女仆同时在座时才能飞行。
        1.7.10 每个实体只有一个骑乘者，女仆后座由隐藏的 `EntityBroomSeat` 提供。
        服务端维护乘客关系，客户端通过实体追踪和 DataWatcher 恢复座位绑定。
        存档分别保存扫帚和女仆，临时座位在重载后按登座规则重建。
        失去驾驶者时扫帚下落，潜行右击女仆可让她离座。回收扫帚会清理两个座位。
      - 飞行控制移植自上游 `PlayerBroomControl`：WASD 水平、鼠标俯仰
        （`-(pitch-10)/360`）控制升降、空格上升。保留 1.7.10 原版的潜行键下车；
        速度按玩家移动速度属性缩放（`(speed-0.1)*2.5+0.1`），
        速度以 25%/tick 插值、无输入时 ×0.75 衰减，另有悬浮正弦晃动
      - 缺少任一乘客时施加重力；共乘时增加上方碰撞空间，骑乘时清零 `fallDistance`。
      - 1.7.10 骑乘输入（`C0CPacketInput`）已由客户端每 tick 同步到
        `EntityPlayerMP.moveStrafing/moveForward/isJumping`，
        因此无需自定义网络包；`isJumping` 通过 AT 公开
        （`public net.minecraft.entity.EntityLivingBase field_70703_bu`）
      - 渲染：`models/bedrock/entity/broom.json` + 同名纹理，按实体
        yaw/俯仰（`pitch/10`）绘制
      - P3：驾驶时按原版物品栏绑定（含鼠标绑定），服务端核对驾驶位及后座女仆归属。
        自己的女仆同乘时打开女仆主界面，空座或其他玩家的女仆同乘时打开原版玩家物品栏。
        1.7.10 没有通用的载具物品栏接口，使用 FML 输入事件和双向消息移植上游行为。
      - P3：移植 `IBroomControl` 和 `BroomControlManager`。扩展在模组初始化时直接注册工厂，
        每把扫帚构造时创建自己的控制器。玩家和女仆共乘时，服务端在旋转和飞行回调前分别
        按优先级选择首个匹配的控制器。同级按注册顺序，内置控制器优先级为 0。
        客户端分别插值服务端的位置和显示朝向，避免 1.7.10 的纯位移更新打断转向。
        保留原版潜行键下车，并对齐上游 `DismountBroomKey`：新增默认 C 键、可在控制设置重绑，
        松开时向服务端请求下车；服务端只解除仍由该玩家驾驶的有效扫帚骑乘关系。
- [x] `smart_slab_init/empty/has_maid`（魂符）
      - P2 材质修复：上游初始魂符模型复用 `smart_slab_has_maid` 的 7 帧动画；
        1.7.10 按物品名注册图标，独立的 `smart_slab_init.png` 同样需要
        `.mcmeta`，否则因非正方形且无动画配置而回退到紫黑缺失材质。
        已补齐每帧 2 tick 的动画配置，与已存储女仆魂符保持一致。
        验证：完整构建通过；开发客户端三种魂符图集加载、7 帧动画数据与资源重载检查通过。
      - `AbstractStoreMaidItem` 统一 `MaidInfo` NBT 读写；恢复女仆时走
        `writeToNBT`/`readFromNBT` 往返（1.7.10 无 `EntityType` 反查）
      - `INIT` 生成新女仆并驯服给玩家，`HAS_MAID` 校验 `OwnerUUID` 后释放，
        使用后手中物品替换为 `SMART_SLAB_EMPTY`
      - [x] P3 `SlabClickEvent`：主人用空魂符右键收回女仆，关闭家园并保留 `MaidInfo`。
        捕获时通过 1.7.10 `World#removeEntity` 解除载具及乘客关系，魂符不会保存载具；
        收回和召唤的粒子用服务端原版粒子包广播。20 tick 冷却用玩家 NBT 区分空魂符和已填充魂符，
        1.7.10 无物品冷却进度覆盖层。恢复失败保留原魂符及数据，收回和恢复均不改变累计获取数。
      - [x] P3 `MaidAndItemTransformEvent`：魂符、照片和胶片在服务端保存时发出 `ToItem`，
        魂符、照片和神龛胶片恢复在实体读取 NBT 前发出 `ToMaid`。监听器可修改 1.7.10 的 `NBTTagCompound`；
        恢复使用物品数据副本。事件基类可实例化，支持 Forge 1.7.10 注册通用监听器。
        祭坛配方按上游的配方 NBT 复制流程生成实体。
      - P3：祭坛产出 INIT 魂符时写入操作者 UUID；新召唤/恢复成功后才消耗魂符。
      - P3：`MaidNumCapability` 用 `PlayerPersisted` 保存累计生存获取数，配置 `ownerMaxMaidNum`
        默认无限制；驯服、主人转换与 INIT 魂符成功召唤才计数。创造模式绕过且不计数，
        照片/已存储魂符/胶片恢复不重复计数；死亡不返还额度，与上游累计语义一致。
        `/tlm maid_num <get|set|add|min> <player> [count]` 供管理员查询/调整；整数上限不溢出。
        旧存档的计数从 0 开始，不以已加载女仆数反推历史获取数，可由管理员调整。
      - P3：修复主人离线时 `getOwner() == null` 被当成无主的问题，交互按持久 UUID 判断归属。
        无主女仆消耗蛋糕驯服（配置 `maidTamedItem` 支持注册名或 `#矿辞名`，另兼容 `foodCake`），
        拒绝 FakePlayer 驯服；主人转换同样检查获取上限。
      - P3：蛋糕驯服和主人转换成功时为玩家独立解锁上游 `tamed_maid` 成就，图标为蛋糕。
- [x] `photo` / `film` / `camera`（胶片、照片、文文的相机）
      - 相机右击或视线命中 8 格内自家女仆时拍成照片（`AxisAlignedBB`
        射线检测），女仆移除、掉落带 NBT 的照片；照片右击地面恢复女仆
      - 女仆死亡时生成 `EntityTombstone`，放入全部背包物品与胶片；
        墓碑仅主人或主人转换工具可打开，取完即销毁
      - P3：上游 `isPickable` 对应 1.7.10 客户端射线检测中的 `canBeCollidedWith`；
        墓碑存活时允许客户端准星选中，服务端继续忽略墓碑的碰撞判定。
      - 神龛用 `filmToMaid` 复活，祭坛 `reborn_maid` 配方用同一套胶片数据清理逻辑。
      - P3：祭坛完成 `reborn_maid` 配方后解锁上游同名成就，使用复活配方占位物作图标。
        祭坛只有在成功生成产物时清空材料、扣除灵力并播放完成反馈，生成失败可用原材料重试。
      - P3：胶片清理 `MaidInventory`、背包、经验、状态效果及 1.7.10 特有的 `HealF`；
        修复死亡胶片复活仍为 0 血，旧胶片在复活时同样清理。复活关闭居家模式。
        照片/魂符/胶片恢复检查碰撞、已加载维度内重复 UUID 和 Forge 实体加入事件结果；
        失败时保留物品，神龛仅成功后收取生命代价。
      - P3：相机第一/第三人称手持与地面掉落使用上游 3D 模型。
      - P3：照片成功生成后解锁 `photo_maid`，播放爆炸粒子并进入 20 tick 冷却。冷却由服务端按玩家处理，
        因 1.7.10 无物品冷却 API，客户端没有冷却遮罩。照片掉落被取消时不消耗耐久或冷却。
- [x] `chisel` / `statue` / `garage_kit`（凿子、雕像、手办）
      - 雕像四种尺寸（TINY 1×1×1 / SMALL 1×2×1 / MIDDLE 2×4×2 /
        BIG 3×6×3），普通方块只存 metadata 的 tiny 位，尺寸/朝向/占用格
        列表/女仆数据放在 `TileEntityStatue`，用 S35 同步
      - 凿子：从最大尺寸开始扫描黏土、从最大到最小尝试放置；
        P6 接入可选 Backhand：主手凿子读取副手照片，拒绝副手凿子触发。
        未安装 Backhand 时保留背包照片回退及相应提示。
        P3 按点击面选择雕像朝向和占用格，上下面按北面处理。保留原照片，按尺寸消耗凿子耐久，
        成功后解锁上游 `chisel_statue` 成就。
      - TESR 用 statue_base 底座 + MaidInfo.MaidSkin 指定的模型包静态几何体，
        共享模型包的纹理（含外部 GL 纹理）与缩放；缺失模型 ID 回退默认。
      - 小手办（TINY）下方是火时随机 tick 烘焙为 `garage_kit`；手办渲染
        沿用 `statue_base` + 女仆模型（0.5 缩放；Gecko 的 y-up 几何经
        `StaticGeoModelRenderer.renderBedrock` 适配上游 legacy 坐标）
      - P3 手办通过 IItemRenderer 在物品栏、手持和掉落时显示带底座的 3D 模型。
      - P3：启用雕像随机 tick，只有火上方的微型雕像参与烘烤。Forge 1.7.10 在方块级开启随机 tick，
        尺寸由回调按 metadata 筛选。玩家实际拾取手办时用 FML 拾取事件授予上游 `pickup_garage_kit` 成就。
      - P3：手办 TESR 的北/东/南/西旋转对齐上游的 180°/90°/0°/-90°，
        修复东西方向摆放时朝向反转；仅修正渲染，不改变已保存的朝向数据。
      - P3：原版注册刷怪蛋、女仆和妖精刷怪蛋可右击替换手办实体，不消耗刷怪蛋；
        方块同步、NBT、中键复制与拆除掉落保留实体数据，修复默认掉落导致的重复产物。
        客户端缓存最多 64 个预览，不生成/更新真实实体，异常模型回退默认女仆。
      - 静态预览隐藏 `Mask`、`FOX` 骨骼（对应上游 `MaidRenderState.GARAGE_KIT`）。
      - `skin.touhou_little_maid.*` 中英文名称已补全；`textures/blocks/statue.png`
        改为 16×16 图标，不再误拷 256×256 的 bedrock 贴图。
      - **兼容差异**：展示静态姿态（无动画、无 YSM）；不调用可能生成骑乘生物的
        `onSpawnWithEgg`，普通实体采用构造器默认外观；过大生物缩小以容纳在底座上。
- [x] `wireless_io`（隙间）
      - 物品保存 IO 模式、黑白名单、9 槽过滤列表与绑定坐标；右击任意
        通过本端 `IChestType` / `ChestManager` 适配容器绑定（包括扩展提供的 `IInventory` 包装器），
        右击空气打开 `WirelessIOContainer` + `GuiWirelessIO`
      - 女仆每 100 tick 扫描独立饰品栏中的隙间，按模式与绑定容器双向搬运。
        P3：按上游 `WirelessIOBauble#onTick` 使用女仆当前活动半径，跟随时读取跟随范围，
        家园模式使用工作、休息或睡觉半径。距离从女仆当前位置量到绑定方块坐标，等于半径时仍可传输。
        过滤列表按物品 + 伤害值匹配；过滤列表上限 1 个/槽。
      - P4：主界面恢复上游 `WirelessIOContainerGui` 的传输方向、名单模式和槽位设置图标，
        悬停显示操作及当前模式。槽位设置仍在同一个 Forge 容器界面内切换。打开女仆容器时会暂停已装备隙间的传输。
        1.7.10 的右键包会复制热栏物品堆，隙间在该处理完成后重新核对手持槽与物品数据再开窗。
      - P4：隙间配置采用上游六列储物分组、双手侧栏及禁用图标。编辑保留在草稿中，完成时一次提交并核对
        当前容器与绑定物品，取消或退出页面丢弃草稿。`SlotConfigData` 保留 36 格储物原索引，追加主手和副手。
        旧 27/36 格记录和已有绑定缺少的手部开关默认禁用，原有手持装备保持原行为。新绑定默认允许双手传输。
        P3：双向搬运按当前背包容量、主手、副手的顺序处理，护甲不参与。导入双手同样遵守女仆物品黑名单。
        绑定记录维度和交互面，尊重 `IInventory.isItemValidForSlot` 与 `ISidedInventory`；
        容器打开时暂停传输，未加载区块不强行加载。旧绑定保持同维度/上方访问兼容。
        P3：原版双箱通过 `BlockChest#func_149951_m` 解析为 54 槽 `InventoryLargeChest`，
        绑定任一半均可存取另一半，任一半开箱或容器槽引用双箱时暂停。遵循原版箱盖阻挡规则；
        跨未加载区块边界不解析双箱，保留物品。复合库存可通过 `IChestType#getInventoryParts` 提供底层身份，
        组件打开 / 自身库存重叠保护已通过第 165 节专项；Storage Drawers 控制器网络及 EnderStorage 同频库存
        已完成真实模组适配和验证，见第 168 节。未知包装器继续由对应扩展显式提供身份。
        P3：`MaidWirelessIOEvent` 在双向传输前经 Forge 总线派发，可取消本次搬运。
        1.7.10 用 `IInventory` 提供库存视图，女仆槽位按当前可用储物格、主手、副手排列。
        监听器对过滤器和槽位标记的修改仅影响本次搬运。
        P3：移植 `maid_base/use_wireless_io`。有效箱子进入传输流程后为在线主人解锁「小心地铁隙间」，
        包括事件取消或无物品移入移出的情形。1.7.10 成就页独立解锁。
        修正热栏物品槽位锁定，模式消息转交服务端 tick 并检查当前容器。
- [x] `servant_bell` / `red_fox_scroll` / `white_fox_scroll`
      - 仆人铃：右击自家女仆打开名称编辑页，服务端校验主人、距离与手持铃铛后记录 UUID 和自定义名；
        显示名字用金色下划线。
      - P3 仆人铃：持用时松开且剩余至少 20 tick 时响铃，服务端按玩家冷却 20 tick，授予上游 `use_servant_bell`。
        只召回同维度已加载的绑定女仆。未加载或跨维度时，通过聊天显示坐标和对应指引，不加载区块。
        仆人铃保留 `ServantBellShow` 位置，手持时复用卷轴的同维度距离标记，聊天仍显示坐标。
        召回成功、换绑另一名女仆或查询无结果时清除旧标记。1.7.10 使用数字维度 ID，召回时用村民喜悦粒子替代发光轮廓。
        冷却由服务端控制，1.7.10 客户端没有物品冷却遮罩。
      - P3 红/白狐卷轴：分页界面显示自家女仆或墓碑的最后记录位置，打开时分别解锁使用成就。
        选择条目时按手持卷轴类型、主人与目标 UUID 查询索引，服务端将坐标记录在该卷轴。
        目标区块保持原加载状态，玩家原地开始追踪。手持时在同维度显示距离标记，卷轴提示显示维度和坐标。
        1.7.10 用数字维度 ID 记录位置，并沿用分页列表与原版物品栏同步。
      - `MaidWorldData` 用主世界共享 `WorldSavedData` 持久保存 UUID、主人、名字、维度
        与位置；实体加入、每秒和区块卸载时更新；死亡/拍照/取完墓碑时删除。
      - 修复墓碑空槽每次只装一件导致大背包物品丢失；即使主人离线，死亡仍生成墓碑。
      - **兼容差异**：旧存档未加载过的实体需先加载一次建立索引，不遍历或改写所有区域文件。
- [x] `model_switcher`（模型切换器）
      - 方块 + TE 保存绑定女仆 UUID；红石上升沿或普通右击循环切换
        内置皮肤；潜行右击（手持模型切换器物品）重新绑定；破坏时保留
        NBT 数据
      - P3：潜行空手打开编辑 GUI，最多 16 组模型 ID/名字/朝向预设，可捕获、编辑、删除、
        选择与应用；右键和红石上升沿依序切换。编辑检查主人、距离与容器，预设随掉落保存。
        无预设的旧存档继续循环内置皮肤。修复破坏时额外生成普通掉落的复制问题。
      - P5：「选择模型」复用女仆模型浏览器，支持外部目录包、ZIP 和详情预览。
        选择只更新预设草稿，保留名字与朝向，保存和应用仍经原有服务端容器校验。
- [x] 女仆饰品 ×10（`ultramarine_orb_elixir`、7 种保护饰品、
      `nimble_fabric`、`item_magnet_bauble`、`mute_bauble`）
      - `ItemMaidBauble`（可耐久/普通两种）装备在独立饰品栏后触发：
        爆炸/火焰/弹射物/魔法/摔落/溺水伤害被对应饰品完全抵消并消耗 1 耐久；
        绀珠之药在致命伤害时满血复活。
      - P3：绀珠之药与 Et Futurum 的不死图腾成功抵消死亡时，为在线主人独立解锁上游 `use_undead_bauble`。
        图腾注册后才能装备，复活时消耗一枚并以 1 点生命醒来，清除原药水效果，施加再生 II、
        伤害吸收 II 和抗火 I。死亡回调按已解锁饰品槽的顺序处理，首个成功的饰品终止回调。
        1.7.10 用升级音效和村民喜悦粒子替代上游的图腾激活反馈，避免依赖 Et Futurum 另行获取的新版声音资源。
        虚空伤害绕过复活。
      - P3：闪避布优先于伤害保护饰品拦截弹射伤害，消耗 1 点耐久并尝试最多 16 个附近落点。
        用 1.7.10 的已加载区块、承重方块、碰撞与液体检查适配上游 `TeleportHelper`，成功后播放传送音效
        并为在线主人解锁「我闪！」。找不到落点时仍抵消弹射伤害。
      - P3：六种伤害保护饰品实际抵消对应伤害时，为在线主人独立解锁上游 `use_protect_bauble` 成就。
        成就描述写明需要抵消一次伤害，与上游实际触发条件一致。
      - P3：物品磁铁每 60 tick 扫描女仆碰撞箱向各轴扩展 6 格的范围，按拾取模式回收掉落物、经验球、
        P 点和可拾取箭。发现可拾取目标时为在线主人解锁「吸尘器运转中……」。禁言饰品让女仆语音静音。
      - **降级**：可损耗饰品通过 Forge `setNoRepair()` 禁止普通耐久合并配方；
        1.7.10 无原版经验修补附魔。
- [x] `fairy_spawn_egg`（女仆妖精）
      - `EntityFairy`：飞行怪物，18 种纹理随机、10% 幼年、5% 名为 `rick`；
        启用 1.7.10 实体 AI，每 20 tick 对视线内玩家发射弹幕，90% 单发、10% 扇形。
        伤害随难度和距离调整；接近后悬停，碰撞时上升。死亡动画结束时散落 P 点，
        成年默认 0.16 P、幼年 0.32 P，遵循 `doMobLoot`。
      - P3：`BaseAdvancement.generateAltar` 的妖精女仆击杀进度移植为独立成就「退治异变」。
        1.7.10 在妖精实体内保留 100 tick 的玩家击杀归属，覆盖玩家箭矢、驯服的狼和女仆主人。
        到达伤害结算的命中可保留击杀归属。Forge 接受实际死亡后解锁。
      - 渲染用 `maid_fairy` bedrock 模型 + `maid_fairy_<n>.png`，翅膀/手臂随时间摆动。
        狐像索引阻止保护范围内自然生成。
      - **兼容差异**：飞行用目标方向转向替代 1.20 FlyingPathNavigation；
        1.7.10 无兔子音效，暂用原版蝙蝠音效。
- [x] `entity_placeholder` / `gomoku|cchess|wchess_board_state`
      - 占位物品与三种残局道具已注册；残局道具支持 `BoardStateData`/
        `Desc`/`Author` NBT 与 tooltip 文本
      - P3：占位物品右键打开可选 NEI 祭坛页，支持产物/原料查询、P 消耗与矿辞替代物。
        compileOnly 对接 GTNH NEI 2.8 API，服务器不要求 NEI；移除临时野餐篮工作台配方。
      - P3：使用 GTNHLib 的物品提示事件按 Shift 展示棋盘图。要塞图书馆从
        上游的三类共 15 个残局抽取，保留描述、作者和权重。原版 1.7.10 没有制图师箱。
        要塞图书馆按上游每箱固定追加一个残局。先等概率选棋种，再按数据文件的权重选残局。
- [x] `shrine`（神龛）
      - 单方块 + `TileEntityShrine`：放入胶片（潜行右击取回），空手右击
        消耗玩家生命到 0.25（需 ≥ 半血）并复活胶片中的女仆
      - TESR 渲染上游默认 `shrine` Bedrock 模型与贴图，保留逐面 UV 旋转。
        P3：按既有放置元数据换算上游朝向，使用 1.7.10 物品图集显示神龛内旋转的胶片。
        上游默认模型的内壁会遮住胶片，旧版外观可从开口看到胶片。
      - P3：要塞图书馆每箱独立以 10% 概率追加神龛。两种奖励通过 Forge 共用池填充后的钩子写入空槽，
        保留原战利品和槽位。神龛使用上游 RARE 稀有度。
        死亡墓碑产出的胶片也可在祭坛 reborn_maid 配方使用。
      - P3：神龛成功复活女仆后独立解锁 `shrine_reborn_maid`，图标为神龛。复活失败时保留胶片和玩家生命，成就不触发。
- [x] 物品清单已对齐上游 `InitItems` 的 73 个 ID，另保留内置手册和旧版专用方块物品。
      - `picnic_basket` 使用独立物品注册名，方块仍为 `picnic_mat`。Forge 1.7.10
        会输出同数值 ID 的方块/物品名称不同的警告。FML 缺失映射将旧存档的
        `picnic_mat` 物品迁移为 `picnic_basket`。
      - 9 个进度图标注册为隐藏物品。TACZ 图标无需 TACZ 依赖，原版进度与 TACZ 集成在 1.7.10 不可用。
      - P3：御币增加上游的 4 点近战伤害加成，御币与灭火器禁用合成修复。
        1.7.10 无攻击速度属性。魂符、替身地藏、好感度道具、主人转换工具及神龛使用上游稀有度。
      - **战利品适配**：矿井普通背包、地牢工作台/熔炉背包和要塞走廊末影背包通过
        `ChestGenHooks` 的零权重标记识别来源，在原版奖池抽取完成后独立追加，不改变原有抽取权重。
        对应权重、空结果和满箱保护验证见 `TESTING.md` 第 142 节。
        掠夺者前哨、林地府邸、远古城市、堡垒和末地城等新版战利品来源在
        1.7.10 没有对应结构或战利品表，保留差异。通用 P 点奖励通过 `WeightedRandomChestContent`
        的箱子和发射器填充入口独立追加；不覆盖模组直接写库存的自定义生成器，范围见第 143 节。
        Et Futurum 2.6.65-GTNH 的末地城模板在 jar 内，未找到实际末地城生成器或末地城宝箱战利品入口。
      - P3 沙漠和丛林神庙宝箱：原有 Forge 战利品抽取后独立抽 1–2 次稀有饰品。
        附魔灵巧织物、普通灵巧织物、磁铁和空结果权重为 1:1:1:6。奖品放入空槽，丛林神庙发射器不参与该池。
      - P3 村庄职业箱：VillageNames 4.5.21-GTNH 提供 `vn_cartographer` 和 `vn_temple`。
        在 Forge 共享池完成后向空槽追加独立奖励。制图师箱等概率选三种棋之一并抽取图书馆残局，
        神殿箱抽 1–3 次，每次有 1/4 概率获得六种防护饰品之一，饰品中 1/5 尝试附魔。
        1.7.10 不含这两种原版战利品表。VillageNames 缺失或职业池未注册时不追加。
      - P3 出生奖励箱：原版生成方法先填充 Forge 共用池，再向空槽追加上游的独立奖励。
        每箱一个普通背包，小、中、大权重为 3:9:4，另有 3–9 个 P 点。
        全箱通用的 1/3 概率仍独立追加 1–2 个 P 点。空槽不足时保留原有战利品。
      - P3 下界要塞箱：1.7.10 的两种要塞转角走廊使用硬编码战利品表，无 `ChestGenHooks` 类别。
        成功生成新箱后额外抽取一次，保留上游 20% 掉率及等权的 3、4、9 桶岩浆。使用空槽，保留原箱内物品，
        储罐背包沿用本端 Forge 流体 NBT。
      - P3 跳过前哨驯服挑战：上游 `StructureTemplateMixin` 替换模板里的悦灵，
        `EntityMaid#finalizeSpawn` 用 `STRUCTURE` 标记来源供 `tamed_maid_in_pillager_outpost` 判定。
        原版 1.7.10 与本机 GTNH 2.9.0 模组包缺少悦灵及对应的前哨站、林地府邸模板。
      - P3：相机、灭火器、两种御币和零食柜已接入上游 3D 模型。
        用 GTNHLib 烘焙 JSON 网格，通过 Forge `IItemRenderer` 匹配第一/第三人称与掉落。
        物品栏和展示框沿用平面图标，女仆双手分别读取上游左右手变换。
- [x] 创造模式物品栏页签（上游 `InitCreativeTabs`）：主体 / 坐垫 / 手办
      - 三个页签依次注册（index 12–14，落在 1.7.10 创造栏第二页），
        标题使用上游 `item_group.touhou_little_maid.*` 翻译键
      - 主体页签由 `ModItems.fillMainTab` 按上游 `MAIN_TAB` 顺序手动填充；
        创意栏包含内置《记忆中的幻想乡》；非物品祭坛配方
        （`reborn_maid`、`spawn_lightning_bolt`）生成配方显示物品；御币的三类满级附魔书加入主栏
      - 坐垫页签列出 `maid_chair.json` 的全部椅子模型；手办页签列出
        `MaidSkins` 的全部皮肤
      - 两版都在创造物品栏上下边沿横向排列页签。1.7.10 原版通过翻页按钮浏览第 12 个
        及之后的页签；三个模组页签索引为 12–14，位于原版第二页。页签划分、标题、图标和物品顺序已对齐。
      - **1.7.10 注意**：`ItemBlock#getCreativeTab()` 返回的是方块页签，
        `Item#setCreativeTab` 对 ItemBlock 无效——方块必须自己
        `setCreativeTab`。手办页曾因 `BlockGarageKit` 未设置而整页为空
- [x] 兼容 shim 包名修正：GeckoLib 4 的 `Direction`/`Mth`/`Vec3` 曾放在
      `net.minecraft.*` 下。jar 打包后 FML/RFB 会把含 `net/minecraft/**`
      类的 mod jar 当作 Minecraft 类提供者，加载真实 minecraft 类
      （如 `BlockContainer`）时从 mod jar 查找失败（`Class bytes are
      null`），preInit 直接标记 `UCE` 崩溃。现已移到
      `geckolib4.compat`。**新代码禁止在 `net.minecraft.*` 下放置任何类**
- [x] 本轮已移植物品/方块的 `IBlockState` → metadata 与 TE 状态，棋盘朝向包含在同步及点击换算中。
- [x] 多方块祭坛（`BlockAltar` + `TileEntityAltar` + `MultiBlockAltar`）
      P2 扩展入口：`MultiBlockManager.register(IMultiBlock)` 接受本端 `Block`/metadata 和网格结构实现，
      与上游 `ILittleMaid#addMultiBlock` 的注册用途相同。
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
        产物在结构中央生成，生成成功后扣除 P 点和材料。P3 通过独立成就 `spawn_maid` 还原上游配方成就，
        首次解锁奖励一块蛋糕，背包已满时将蛋糕掉落给玩家。
      - **P2 降级**：1.7.10 的 `EntityBox` 将开箱阶段存入 DataWatcher 和 NBT，
        右击打开时直接放出未驯服女仆。原版陶瓦纹理绘制箱体，P5 已接入上游开箱音效，
        保留开盖与拆箱两步交互。旧工作台刷怪蛋临时配方已由祭坛配方取代。
      - **P2 兼容**：脚步音效、敲击裂纹和破坏粒子均按 TE 保存的原方块及 metadata 生成。
        合成与召唤箱消失的粒子由服务端发送给附近玩家。
      - P3：召唤箱手动拆除或折叠后自动清理时，按上游实体战利品表掉落一张纸。
        1.7.10 直接生成原版掉落物，沿用折叠后累计 100 tick 的计时。
      - P2 旧版冒烟：在负坐标搭建祭坛，在中央生成召唤箱，开盖释放一名未驯服女仆，
        开盖状态经 NBT 保留。
        拆除后验证其余祭坛格恢复，六份原料和被拆格各掉落一次。
      - P2 独立服务端预初始化修复：装备同步处理器将客户端逻辑交给
        `ClientProxy`，避免服务端加载 `EntityClientPlayerMP`。
        精简开发服务端已完成预初始化、模组加载、三维度生成并到达 `Done`，
        本次未重现 `/tlm` 类加载错误；正常关闭时保存玩家与全部世界。
- [x] P3：工作台注册上游两种御币、实体 ID 复制工具、坐垫、坐垫显示器和手册配方。
      使用 OreDictionary 替代上游标签，白色染料可用骨粉，手册配方产出内置手册。
      两种御币的 `forge:rods/wooden` 对应 Forge 1.7.10 的 `stickWood`。
      `BaseAdvancement` 的 `craft_gohei` 在取出任一原配方产物时解锁，首次奖励 50 点经验。
      Forge 1.7.10 制作事件按工作台匹配顺序识别配方，与坐垫制作成就共用判定。
- [x] 本轮注册的物品/方块图标已检查；TESR 方块图标按实际资源路径选择 `textures/blocks` 或 `textures/items`，
      修复键盘、书架、电脑、零食柜、女仆床、庭灯和狐像物品渲染器引用不存在的 items 路径。
- [x] 剩余原版工作台配方由 `ModItems` 通过 `GameRegistry` 注册
- [x] P2 CraftTweaker 3.4.8 可选对接：1.7.10 使用 ZenScript 扩展上游祭坛数据配方。
      脚本可新增物品配方、按 ID 替换或移除已有配方。替换保留原匹配顺序，
      重载时按逆序撤销各项编辑。新增配方接受一至六个单件物品原料，
      支持物品元数据、NBT 条件和矿辞；祭坛不处理流体原料或合成转换器。
      内置召唤、复活和雷击配方可按 ID 移除，脚本新增产物限物品。

- [x] P3 御币附魔：`speedy` II、`impeding` IV、`enders_ender` I。
      - Java 1.7.10 数值附魔 ID 在配置中设置，默认 240/241/242；附魔台和创造栏附魔书可用。
      - 急速提升弹速；阻碍在命中时施加缓慢，时长/放大级别沿用上游实现；射弹 NBT 保存附魔效果。
      - 末影终结者对末影人使用直接伤害；女仆攻击末影龙时用在线主人的玩家伤害归属，
        避开 1.7.10 末影龙拒绝普通弹射伤害的限制。缺少在线主人时仍受原版限制。
      - 官方 GTNH 2.9.0 独立服务端和完整客户端均使用默认 240/241/242 启动通过。

- [x] P3：静态方块模型坐标适配。Gecko 网格为 Y 向上，不能直接配合上游 ModelPart 的
      `1.5` 位移/翻转绘制；`renderBedrock` 补齐转换，覆盖底座、娱乐方块、
      女仆床、零食柜、野餐垫、棋盘/棋子、祭坛与墓碑，女仆/坐垫实体仍使用原生 Gecko 坐标。
      修复手办底座漂浮、模型在底座下方及雕像底座高度未随尺寸缩放。
      棋子改为逐格使用与点击判定一致的局部坐标，避免累积矩阵方向错误把整排棋子画到盘外；
      象棋/国际象棋补上选中标记。静态模型专用 `BedrockGeoBuilder` 保留上游允许的负膨胀有符号尺寸，
      避免 Gecko 将其夹为 `0.001` 后把象棋字面抬高；不修改 vendored Gecko 代码。
- [x] P3：象棋棋盘模型在局部坐标中绕 Y 轴旋转 180°，让棋盘交点和重置区与棋子和点击判定对齐。
- [x] P3：刷怪蛋、坐垫、扫帚放置检查 Forge 实体生成结果，取消生成时保留物品；
      坐垫消耗只在服务端成功后执行，刷怪蛋沿实际点击面放置。野餐垫补齐有效粒子图标。

- [x] P3 相机捕获安全：先确认照片 `EntityItem` 成功生成，再移除女仆、消耗耐久；
      Forge 取消掉落时保留女仆、home 状态和相机。只选择可见的存活自家女仆，
      不隔墙拍摄、不收起正在睡觉的女仆，照片中关闭 home，恢复后不会立即返回旧家园。
      普通落座女仆成功收起时先解除骑乘。


## P6 — 副手兼容与双手状态（2026-11-22）

- [x] 玩家副手：`compat/backhand/BackhandCompat` 使用 GTNH 2.9.0 的
      Backhand 1.8.18 API，`compileOnly` + FML 可选方法隔离；未安装时不会加载其 API。
      凿子有 Backhand 时仅接受副手照片，无 Backhand 时保留背包搜索回退。
- [x] 女仆继续使用自己的 `MaidInventory` 主/副手槽，不套用玩家的
      `InventoryPlayer` 或 Backhand 切槽。`findHand` / `findItem` 按主手→副手→
      可用背包格搜索，不访问盔甲和锁定的背包格。
- [x] `EntityMaid` 补充显式手别挥动、使用手和剩余时间；挥动通过实体状态同步，
      使用状态通过 DataWatcher 同步。动画只停止正在操作的那只手的 hold，
      分别选择主/副手 swing、use 条件；`ysm.has_offhand` 读取真实副手槽。
      新开始追踪的玩家立即收到六个装备槽快照，客户端在主线程应用。
- [x] 御币、灭火器、剪毛、挤奶、播种、火把和喂主人任务补充副手来源与匹配的挥手。
      御币弹幕显式接收发射武器，附魔、耐久和损坏清槽均对应实际操作的手。
      主手近战规则保持不变，不增加双持连击。
- [x] `EntityAIMaidHealSelf` 对应上游 `MaidHealSelfTask`：受伤时检查双手食物，
      再从可用背包换入食物；开始使用时按上游的营养公式和概率治疗，完整使用时间结束后才消耗一份。
      换物/睡眠/死亡会取消使用。临时换入的食物结束后尝试恢复原手持物，食物容器入背包或掉落，
      原版蘑菇煲单独保留碗。
      **行为差异**：1.7.10 `ItemFood#onEaten` / `Item#onUsingTick` 参数要求
      `EntityPlayer`，不能传入女仆，不调用任意模组的玩家食用钩子。
      治疗时机已与上游一致，不作为待补差距；低氧脱险支持普通水下呼吸药水及标准
      `ItemFood#setPotionEffect` 效果。弓与御币蓄力 AI 已移植，弩仍按本轮范围排除。
- [x] P3 女仆举盾：移植上游 `MaidUseShieldTask` 及投射物触发的被动举盾。
      1.7.10 通过 GTNH 的可选 Battlegear 2 `IShield` 识别副手盾牌。
      近战任务会对 8 格内的目标举盾，骑乘时也能在近战距离外防御。
      被动时长由 `maid_passive_use_shield_tick` 属性控制，默认 100 tick。
      盾牌立即挡下正面可格挡伤害。3 点及以上伤害按上游规则消耗耐久，
      盾牌损坏后清空对应装备槽。通过原版斧类及 Forge 的 axe 工具类别识别破盾，
      同类盾牌停用 100 tick。同步副手使用状态，Gecko 模型可匹配 `shield` 条件。
      无 Battlegear 2 的运行环境继续正常处理伤害。
- [x] 回归：无 Backhand 独立服务端、带 Backhand 1.8.18 的精简集成客户端
      均通过本地冒烟；覆盖凿子照片来源、物品/耐久守恒、食用计时和取消、
      原手持物恢复、客户端动画条件与重新追踪的装备补发。范围与复跑见
      `TESTING.md` 第 11 节；尚未代替完整 GTNH 整包和双客户端联机验收。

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
- [x] P6：Gecko 音效 / 粒子关键帧监听器与旋转重置锚点的精简客户端专项回归。
      原生客户端的真实解析器、控制器和骨骼处理器通过乱序关键帧排序、重复渲染去重、循环 / 重启派发及停止复位检查；
      记录 8 次音效、4 次粒子派发，晚时间停止后旋转归零。保留 vendored 零锚点，未复现旧注释所指故障。
      P6 平台边界：1.7.10 具体音效名、粒子与 locator 渲染仍由监听器实现，没有新增默认播放器。见 `TESTING.md` 第 162 节。
- [x] 方块基础设施：`ModBlocks` 注册方块/ItemBlock/TileEntity，
      `BlockJoy` 建立 metadata 朝向 + 座椅实体模式（本切片 3 个方块）

## 验证

- [x] P3 / P6：将近战与装备属性专项夹具和启动脚本纳入仓库。
      JDK 25.0.4 下种子 0 / 1 / 2 均通过真实 tick、换装、副手隔离、NBT 往返与第 650 tick AI 攻击检查；
      每次记录 45 次原始伤害为 8 的攻击。完整构建、专项 Checkstyle 及测试类未进入发布 JAR 的检查通过。
      P6 测试边界：服务端须保留 `spawn-animals=true`、保持区块加载并正式注册 AI 假目标，见 `TESTING.md` 第 157 节。
- [x] 每个里程碑的代表性冒烟场景脚本化。
      `scripts/run-maid-milestone-smoke.ps1` 统一组织 P0–P6 的 Server / Client / Network / FullPack 场景，
      测试源只在显式 init 脚本中编译，缺少 PASS 即失败；覆盖表、独立专项和边界见 `TESTING.md` 第 160–162 节。
- [x] 本端 1.7.10 存档升级路径及跨进程持久化。
      当前格式与旧 `Equipment` 格式实际写入 Anvil，由第二个独立 JVM 使用生产实体类加载；
      主人、UUID、状态、装备及物品 NBT 保留，失效任务回退待机，下一次保存不重复旧装备。
      好感等级 1 加铁剑的攻击属性保持为 9；备份、替换 JAR 和重进确认步骤见 `TESTING.md` 第 161 节。
- [x] 50 女仆服务器 tick 基线：精简 Java 25 客户端生成 50 名坐下女仆，预热 100 tick
      后采样 200 tick，平均 `18.571 ms/tick`，全部实体保持加载。该历史数据不覆盖完整 GTNH
      包、移动女仆或客户端帧率；完整包 1 / 50 名活动女仆的后续对照已完成，结果与限制见 `TESTING.md` 第 162 节。
