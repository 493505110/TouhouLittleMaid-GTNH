# 上游差异审计

## 跨文件交互与命令复查 93fd691b

本节对照上游 8a3ac5e9。离线附件 `_work/paths-93fd691b.zip` 中 paths-93fd691b.csv 逐行保存 86 条调用链的两端成员文本及源码位置，包含此前发现的复核项。loot93.csv 附上游全局列表启用的 20 个修改器、完整池、权重和本端入口。altar93.csv 保留 43 条内置祭坛配方的输入、输出、成本和本端注册表达式。各表均不按行数计算新差异。

### 木门与栅栏门通行

- 上游 MaidInteractWithDoor.create 在已开始且未完成的路径上看前一节点和下一节点。前一节点即使门原来开着也记入待关集合，下一节点只记自己打开的门。本端 MaidNavigate.onUpdateNavigation 看当前索引及其后一格，tryOpen 要求距节点底面中心不超过 1.5 格，只记主动打开的门。玩家事先打开的门可能在上游被关上，本端这次经过不会新登记。
- 上游依据前后节点及是否已到下一格决定关门，超过 8 格或跨维度丢弃记录。本端路径结束仍检查，尚有路径且距离不超过 1.5 格时暂缓。方块仍加载且未更换时没有相同的 8 格上限，但检测到门下部或上部供电、栅栏门位置供电会放弃记录。上游该关门函数没有供电检查，实际红石更新另算。
- 上游只考虑感知列表中距门中心不足 2 格、同实体类型、有前一节点且前后节点之一命中门的同行者，命中就删除待关记录。本端任意生物碰撞箱与水平扩展 0.15 格、高两格的门区相交都能留门。附近女仆还检查剩余路径的全部水平投影线段，可能将上下层路线算入。留门时保留记录，等人走后可再次关门。

### 祭坛配方与生成失败

- 对照上游 recipes/altar 全部 43 个文件和 AltarRecipes.init，配方短 ID 集合及逐项灵力成本一致。野餐配方的四竹换成四甘蔗，输出注册为 PICNIC_MAT。弹射防护的四盾换成四铁块，零食柜的桶换成普通箱子。稻草人的两块花岗岩依次选择 GT 红花岗岩元数据 8、Et Futurum 石头元数据 1、原版石头，只匹配第一个可用选项。防溺水的 fishes 换成 listAllfishraw，实际接受哪些鱼取决于整合包注册。标签和矿辞的运行时成员集合未验证。
- 上游补空槽再匹配，本端收集非空栈，要求数量等于输入数并回溯一一匹配。复活注册里两次出现 FILM，第一处指定复制来源，实际只需一张。成功后两端均清空材料槽，清槽函数没有逐件退容器。
- 灵力足够且生成调用正常返回时，上游 BlockAltar.spawnResultEntity 已先扣费，即使实体加载为空或加入世界返回失败也继续清槽、播放效果并触发配方判据。本端 altarCraft 在 spawnOutput 返回 false 时保留灵力和材料，不发成功效果。成功时这里仅为复活、生成纸箱两个 ID 发成就。此处不涵盖抛异常及生成过程中的其他副作用。
- 上游中心取点击点下两层的坐标和分别整除 8，有额外 NBT 的实体直接移到中心上两格的整数坐标。本端以全部结构及点击点的水平边界算 (min+max+1)/2。对称奇数宽结构可相差半格。上游无额外数据走原版 spawn，不能套用整数落点结论。
- spawn_box 上游递归生成带女仆乘客的箱子，第一阶段为可驯服乘客施加隐身。本端先校验碰撞并只生成箱子，首次交互才创建女仆，若有其他障碍或世界拒绝加入则保持关闭，允许再试。上游交互直接推进阶段。
- reborn_maid 上游有空 NBT 对象，先加载女仆，再复制胶片 MaidInfo。缺少该子标签只跳过复制，仍尝试加入世界。本端有祭坛输入时缺数据返回失败，有数据再经 ItemFilm.getRebornData 清理死亡字段。占位物传 null 库存时 findCopyData 直接给空复合标签，不能套用祭坛结论。
- 通用实体配方上游有额外数据时递归处理乘客，根 Mob 在回调及返回后各有一次 finalizeSpawn 调用，具体效果取决于实体实现。原料数据仅向 LivingEntity 或 ItemEntity 调用 readAdditionalSaveData。本端 ENTITY 分支将额外数据及整份或指定子标签递归合并到实体存档，排除根级位置、运动、维度、身份字段及 Riding、Passengers 等，再读回并检查放置条件。
- 占位物点顶面时上游按 ID 找到祭坛配方就尝试生成并减一，最后交给父类返回。本端另查点击格与上方编辑权限，拒绝物品配方，客户端匹配即返回成功，服务端生成成功才减一。物品配方 ID 需单独构造测试，不能据此推断创造栏提供该物品。

### 区块卸载与跨维度定位

- **救援时点。** 上游 PersistentEntitySectionManagerMixin（37、52）在处理卸载前检查隐藏且实体仍加载的区块。本端 MaidFollowChunkEvent（23、44）收到 UnWatch 时收集候选，交给 ServerTasks 在服务端 START 阶段复查。旧版 PlayerManager 在移除最后一名观察者对应的区块实例之前发事件，func_152621_a 查询的是区块实例是否存在。期间若重新有人观察，救援会跳过。没有 UnWatch 的卸载不会触发此入口。
- 两端均要求同世界可用主人和非家模式。本端还排除有乘客的女仆、持久加载区块，以及满足出生区保活条件且区块中心两轴均在出生点 128 格内的区块。目的地必须不同于源区块、已加载且有玩家区块实例。正常跟随的单参数传送没有这层目的地区块过滤。
- **女仆铃。** 上游 EntityMaid（1012、1023）入世时移除位置记录，活着移出世界时添加。上游铃先查当前世界，再查移出记录。本端在加入、卸载及女仆每 20 tick 更新 UUID 索引。铃先在全部已加载世界查主人名下的存活女仆，同世界召回，异世界报告位置，最后查索引。因此已加载在其他维度的女仆，上游可能无记录，本端可以报告实时位置。两端均按剩余使用时间至少 20 tick 判定，并设 20 tick 冷却。
- **狐卷轴。** 上游按维度一次发出记录，选择时提交维度和位置。本端红卷的索引也包含已加载女仆，白卷查墓碑。FoxScrollListMessage（32）每页 5 条，默认优先当前维度，其次为最小数字维度。选择时按 UUID 重新查询，若指定维度还须匹配。列表打开后目标移动并更新了索引时，本端可得到较新位置，若已换维或记录消失也可能返回无结果。
- **存有女仆的平板。** 两端均在实体加入调用后换空平板，未依据加入结果决定是否换空。本端 addMaidToWorld（192）另查 UUID 索引及已加载世界。若有同 UUID 女仆记录且其维度已注销，hasLiveMaid（140）保守返回 true，不尝试生成，调用方仍换空。正常 setDead（3098）会移除记录，此项限定在异常残留或 UUID 冲突等情况，未复现正常存取丢失。胶片走附加数据读取，不据此推断它会沿用旧 UUID。

### 选床与娱乐座位

- **最近的床不可达时。** 上游 MaidPoiManager.BEDS 已排除占用床和床尾，不能因查询参数 ANY 就推断会选占用床。MaidBedTask（36、69）按女仆所在方块选最近床头，未先验证可达性。本端 EntityAIMaidHome（66、155、195、231）先筛已加载区块中的可用方块实体，按优先级、到格心的距离排序。超出操作距离时，若无路径或路径终点任一轴偏离目标超过一格，就继续尝试其他候选。因此两张空床一近一远、近床封闭时，两端第一次选择可能不同。
- 上游入睡和娱乐要求到方块中心距离平方严格小于 4。本端目标为 (x+0.5,y,z+0.5)，距离平方等于 4 也可执行。例如脚部与目标同高且水平正好相距 2 格，上游算 4.25 仍请求走近，本端算 4 可以直接操作。该例假定活动、占用和其他条件均满足。
- 上游调用原生睡眠，之后每 tick 固定位置并设静音。本端以骑乘 MAID_BED 类型的 EntitySit 判断睡眠。实际入睡均回满生命。本端受伤计时为正、床消失或活动不符时离座，座位销毁清占用。两端可染色子集都是白、黑、黄、蓝、绿、紫、粉。本端客户端先返回成功，服务端才检查染料、颜色和是否同色。
- 娱乐座位上游按方块实体记录的 UUID 查询，本端 EntitySit.findSeat（151）查附近未死亡且关联坐标、娱乐类型都匹配的座位。上游调用 startMaidSit 后即尝试触发成就，本端 BlockJoy.trySit（108）确认乘客已骑上新座位才授予。若选位后座位被抢占，成就结果可能不同。

### 消耗容器与使用中断

- **仅剩一件的自定义食物。** 上游 EntityMaid.eat（1663）先执行父类进食，再发事件。DefaultEatenEvent（23）和 BowlFoodEvent（16）都要求事件余栈非空。本端 MaidUseItemState（177–214、244）在扣除前复制一件，扣除后发事件，随后根据副本按物品容器、配置、碗等兜底的顺序选一个返还物。若食物只在配置指定容器，吃完余栈为空且物品自身不另返容器，上游通用监听器跳过，本端仍尝试返还。不能把上游监听器跳过等同于原版所有食物都不返碗。
- **背包已满但手上有空位。** 上游上述事件用 getAvailableInv(false)，先背包再双手。本端通过 MaidInventory.addItemStackToInventory（288）避开装备槽，先检查背包黑名单，再合并或放入空槽，剩余掉落。普通容器返还走 entityDropItem，不走下文的隐藏物重试。
- **女仆自己喝药。** 上游 PotionItemUse（15）末瓶将玻璃瓶作为使用结果栈，仍有药水时另将瓶插入可用库存。完成后还要执行副手归还。本端先从手中取出一瓶并应用药效，再将玻璃瓶作容器兜底，可能被自带或配置的容器覆盖。玩家潜行喂药是另一条路径，生存扣一并返玩家，创造不扣且不返。换气食物上游遍历效果列表，本端从 ItemFood 的单个 potionId 识别。
- **使用中换栈。** 本端 tick（116）允许新旧栈都非空、物品和元数据相同、标签相同的替换继续使用，不要求数量相同。栈失效或女仆死亡则 stop 并返回，不进入正常完成时的副手恢复。切换任务本身不足以证明手中物品失效。
- **扩展接管消费。** 本端只在本次回调新开使用动作时绑定餐食规则。完成回调返回 true、换掉手中对象或清空栈，都会跳过默认扣除。若扩展只把同一栈的数量从 3 改成 2 并返回 false，且它仍是普通 ItemFood，默认逻辑还会再扣到 1。此为扩展边界推演，未发现内置规则这样处理。
- **副手溢出。** 上游 backCurrentHandItemStack（1648）把副手剩余物放回背包，放不下则尝试生成物品实体，随后恢复隐藏物。本端 MaidHandItemMemory（44、79、88、136）在尝试生成前登记待丢栈，生成被拒时可保留重试并写入存档。两端正常完成都处理副手，不能从入口名称推断只恢复本次用餐的那只手。

### 跟随与换气的临界条件

普通跟随，设两端非家模式半径同为 R，主人同世界且存活，女仆可移动，无换气救援，首次启动且无既有步行目标。上游 MaidFollowOwnerTask（39）使用取反的 closerThan，本端 EntityAIMaidFollowOwner（47、91、120）比较平方距离。下表取默认 R=8。

| 距离 | 上游 | 本端 |
|---|---|---|
| 正好 6 格 | 请求步行 | 尚不启动 |
| 超过 6 格但不足 10 格 | 请求步行 | 请求步行 |
| 正好 10 格 | 尝试传送 | 请求步行 |
| 超过 10 格，传送失败 | 仍重置导航，本次不请求步行 | 可在同次更新请求步行 |

一般条件分别为上游距离 ≥ R−2 和 ≥ R+2，本端距离 > max(2,R−2) 和 > R+2。R=3 时距离 1 至 2 格也有启动条件差别，不能据此断言一定发生位移，因为停止距离是 2。已启动的本端跟随在距离大于 2 时可继续。附件 follow93.csv 按公式枚举 R=3…32、距离 0…36 每 0.25 格、传送成功和失败两种假设，共 8,700 行。它验证分支边界，不是游戏运行次数。

- 换气的低气量门槛均为低于 100，恢复门槛为 290。本端 EntityAIMaidBreath（41、133）还要求眼部在水中、不能水下呼吸且不在睡眠中，选药时排除喷溅药水。上游 MaidBreathAirTask（49、174）按 PotionItem 的效果判断，没有同样的喷溅排除条件。
- 找空气的范围参数均为 16。上游检查无流体或气泡柱且碰撞形状为空，退路以海平面加 1 为基准。本端 MaidSwimPathFinder（87、100）检查眼部空气材质，退路取维度平均地面高度加 1，后备搜索总预算 65,536。两个高度不相同的维度中，搜索平面会不同。
- 上游找到目标后写入行走及注视记忆，由跟随行为尝试传回未潜水的主人。本端在重算到非空路线后尝试救援，失败则沿路线游动，速度上限 0.2，重算间隔 16 tick。没有剩余路线且能上浮时把向上速度至少设为 0.18。
- 攀爬上游 MaidClimbTask（20、44）启动时把女仆移到格心，垂直速度设为 ±0.25，下行切潜行，离梯另推向下一节点。本端 MaidNavigate.climb（388）水平偏移平方大于 0.16 时退回普通导航，其余按偏移乘 0.35 纠正水平位置，垂直单次最多 0.24，向上离梯分支设 0.18。比较的是赋值点，最终位移还受碰撞和重力影响。

### 恐慌格挡与妖精追击

- 苦力怕都要求距离小于 8。上游 MaidHostilesSensor 按实体类型表精确匹配，本端 MaidBrain.senseHostile（326）用 instanceof，派生苦力怕也可命中。本端在任务禁用恐慌时清除敌情记忆，通常按实体 ID 错峰每 20 tick 重扫，已死亡、跨世界或越界的旧目标提前移除。
- 上游受击恐慌看 HURT_BY 记忆，本端成功受伤后设 100 tick 倒计时。进入恐慌不等于一定逃跑，两端逃离还依赖敌情目标。上游 SetWalkTargetAwayFrom（38）外层最多尝试 10 次随机选点。本端 EntityAIMaidPanic（74）每轮调用一次随机选点，失败清路径，无路时不等 10 tick 冷却。危险下车时上游看控制乘客，本端另识别扫帚副座和载具管理器中的玩家。
- 主动举盾都要求存活目标距离小于 8。上游使用 SHIELD_BLOCK 动作，本端要求 Battlegear 盾类型，实际格挡还查伤害可阻挡性和盾牌回调。上游武器调用 canDisableShield，本端判 ItemAxe 或工具类别 axe。两端禁用 100 tick，伤害达到 3 时通常扣 1 加向下取整的伤害值。
- 妖精上游 FairyAttackGoal（27、42）先要求能建立路径，目标可见且至少 6 格才重新导航。本端 EntityFairy（81、214）没有同样的建路门槛，追击向量长度小于 40 且目标至少 6 格或不可见时直接加速，撞墙增加向上速度。近距离隔墙时本端仍有追击加速度。两端射击分支都要求小于 6 格且计数超过 20，上游按目标行为 tick 累计，本端按服务端生物更新累计，未把两者等同为相同秒数。
- 幼年妖精上游提升飞行速度属性 20%，本端提升追击加速度 20%。上游先抽 1/20 的 rick 再抽 1/10 幼年，本端次序相反，且本端设置名字时没有同时强制常显。单项概率相同，固定随机序列下结果可不同。两端死亡第 20 tick 均检查生物掉落规则，幼年点数翻倍后取整。
- 另排除两项误报。受伤时随机回血判定概率同为 0.0025，每次 1 点，粒子数量 7–9。自疗餐均要求缺血至少 2 点，检查倒计数重置为 50–99，具体墙钟时间取决于调度频率。

### 按键与界面操作的副作用

- **仅切换拾取也会清路径。** 本端 AbstractMaidContainerGui（237、259、483）拾取和骑乘按钮共用 sendFlags。服务端 MaidConfigMessageHandler.apply（30）调用 EntityMaid.setFlags（996），无论家模式是否变化，均调用 setHomeMode（1012）。同值设置会刷新家范围并清除导航。上游 MaidConfigMessage（50）只对变化的设置调用对应方法，单改拾取只更新同步值。后续 AI 可能重新寻路。日程按钮单独发 schedule 消息，不应套用这个结论。
- **关闭任务设置的刷新范围。** 上游 MaidTaskConfigGui.onClose（15）通知服务端，EntityMaid.refreshBrain（502）停止全部行为、复制无行为的 Brain 再注册。本端 MaidTaskConfigContainer.onContainerClosed（21）在服务端确认仍为当前容器、同世界、女仆存活且属于玩家，随后 refreshTaskAI（2153）移除已注册的工作目标，再按任务和当前活动重建。旧版 EntityPlayerMP 第 890–891 行先调用关闭回调再切回玩家容器，正常关闭可以通过当前容器检查。
- **任务已被移除时。** 上游 MaidTaskMessage（38）查无此任务时切到待机。本端 MaidTaskMessageHandler（29）遇到未知或不可用任务不切换。此处是处理切换请求，与 EntityMaid.getTask 读取失效存档时回退待机不同。
- **操作期间走远。** 本端配置、任务、换页、模型、声音包、命名处理均检查女仆存活、归属和距离平方不大于 64。两端普通命名界面都跳过纯空白。本端提交时重查未命名的命名牌、合法字符和 UTF-16，有效长度至多 32 个代码单元，上游处理处截取前 32 个。声音包标识本端限 1–64 个小写英文字母、数字、下划线、点和连字符。
- **骑扫帚开包。** 两端都优先打开同乘的自有女仆界面。上游检查前两名乘客，回退玩家库存时客户端收到打开操作就显示界面。本端 BroomInventoryMessage.Handler（46）要求当前是玩家库存容器、仍骑同编号扫帚且直接乘客是玩家。回退消息到达 ClientProxy（527）时再次核对连接、坐骑编号、存活及无其他界面。中途换乘或已开其他界面会跳过回退。两端默认松开 C 下车，本端另处理鼠标改绑，且按下修饰键时跳过。
- **扫帚下车键的客户端门槛。** 上游 DismountBroomKey 在匹配无修饰 C 键且没有 overlay、GUI、失焦或未捕获鼠标时，于释放事件发送请求；不要求当前正骑扫帚，服务端仅在载具为扫帚时执行。本端 BroomDismountKey 在发送前要求当前骑乘扫帚、无 GUI、窗口激活且鼠标已捕获，并显式拒绝 Shift、Ctrl、Alt。非扫帚骑乘时上游多发一个服务端空操作，不影响游戏状态；Shift、Ctrl、Alt 门槛对应上游 KeyModifier.NONE。1.7.10 没有独立于 GUI 的 overlay 接口，currentScreen 是本端可用的旧版界面门槛。此次审查未发现需要对齐的可见行为差异，因此保留本端少发无效包及鼠标按钮重绑定的处理，暂不加客户端专项。

### 潜行与驯服的交互顺序

- 主人主手操作时，上游 EntityMaid.mobInteract（656）先发事件，DismountMaidEvent（13）和 SwitchSittingEvent（18）依次在 LOW、LOWEST 处理潜行并取消，河童罗盘除外。本端 MaidInteraction.interact（23）发完事件，服务端处理背包，再调用手持物，最后才执行潜行分支。若没有更早的事件拦截，潜行对自己的存活女仆用相机或女仆铃，上游优先下坐骑或切换坐姿，本端相机先进入右键逻辑，铃先打开设置并返回。河童罗盘本端由物品在服务端清日程，不应用这两个例子的结论。
- 上游切换坐姿后，若有限制中心且可以移动，会重新应用日程限制并设置向中心移动和注视的记忆（速度 0.7，容差 3）。本端坐下清导航和攻击目标，起身分支未直接请求回中心。后续 AI 仍可能自主返回。
- 上游 tameMaid（677）先检查能否增加女仆，再判物品。因此非创造玩家达到上限后，用无关物品进入驯服分支也可能收到上限提示。本端仅在未驯服且物品匹配、或持有转换工具时才调用 checkLimit。两端创造玩家均可绕过数量上限且不计入新增数量。上游另有结构出生驯服触发，本端这个入口只授予普通驯服成就。
- 上游 MaidDropBaubleEvent（15）在新等级低于 3 时逐个锁槽取一件，升至 2 时也会扫描。本端 EntityMaid.setFavorability（543）仅在降级且旧等级至少 2 时调用 dropLockedSlots（118），取整栈，设 10 tick 拾取延迟，生成掉落实体失败则放回。正常锁槽为空时可能看不到差异。
- 上游 MaidMountEvent（14）检查船的控制乘客是否为空椅。本端 EntityMaid.mountEntity（2699）只要船的直接乘客为椅子就拒绝，还检查载具上的空椅。复制实体 ID 时，上游取资源名，本端 ItemEntityIdCopy（31）取旧版 EntityList 字符串。

### 伤害与击杀的回调位置

- 上游 EntityHurtEvent（17）在通用投射物命中事件中取消同主人宠物、盟友和配置忽略目标。本端 ArrowImpactMixin（22）在箭的碰撞候选检查时排除，后方目标仍可能参与本次选取。弹幕另走 EntityDanmaku.onImpact（116），先把龙部件归到龙本体做忽略判断，实际攻击调用仍发给命中的部件。不能把箭的保护逻辑外推到所有模组投射物。
- 上游 EntityDeathEvent（12）在死亡事件中从伤害来源识别女仆。本端 EntityMaid.onKillEntity（2054）在服务端记账。旧版 EntityLivingBase.onDeath（982–993）先处理 Forge 死亡取消，再向伤害来源实体调用 onKillEntity。若其他监听器在上游统计监听器之后才取消死亡，两端的计数时机可能产生差异，尚未用第三方监听器实测。
- 耕地保护仍存在。上游取消 FarmlandTrampleEvent，本端 updateFallState（2843）只在落到原版耕地时绕开普通落地处理，仍调用 fall 结算摔伤。

### 命令目标与反馈

- 上游 RootCommand（13）和本端 CommandTLM（38）均要求权限等级 2。上游注册调试和 AI 聊天分支，本端另有 status、task、spawn。上游虽有 ChatTokensCommand 源文件，但 RootCommand 未挂接，未按缺失命令计。
- 本端 status 和 task 分别查询玩家包围盒向三轴扩张 16 和 32 格的范围，不是球形半径。task 在候选中取距离平方最小者，选择阶段未按主人过滤。spawn 使用水平视线前方两格，水平分量长度小于 0.1 时沿正 Z。命令在生成调用后直接反馈坐标，未依据生成返回值调整反馈。
- maid 的 xp 和 no_ai 由单实体选择器改为发送者当前世界的数字实体 ID。本端 xp 接受负整数但 setter 截到 0，回复保存后的值。上游 setter 原样写入。maid_num 修改后上游汇报目标人数，本端逐个报告玩家、当前值及配置上限。power 修改参数两端均限制在 0 至 5。

### 内置棋谱与奖池验证

- JDK 25 隔离提取本端 ItemBoardState 的 isPlayable、isFen，调用实际 GomokuCodec 及两种 Position。逐条比较两端资源的 data，三类各 5 条一致，本端 15 条均通过。五子棋用仅含坐标、棋色和常量的 Point 替身，未调用 NBT。另独立编译上游两种 Position，10 条 FEN 在两端 fromFen 后再 toFen 的结果逐条相同。中国象棋第三条首行 49 在两端均回写为 9。国际象棋回写四字段，中国象棋回写两字段。不能将回写与输入不同认作移植差异。
- 复核 20 条全局战利品规则中的 13 条对应入口和 7 条未见同名结构池，与前次范围一致。本端 MaidChestLoot.registerBonusPool（70）仅在原池权重为正时添加标记，addBonusLoot（77）只执行首个标记。要塞图书馆先放棋谱，再尝试神龛，仅余一空槽且棋谱可用时神龛无法放入。上游分别注册两个池。棋谱本端只读内置 library 标签且权重为正的记录，上游函数接受配置标签并从数据包记录选择。
- 离线验证未启动 Minecraft，未覆盖实际区块生成、发包、客户端预览或对局 AI。将附件解压至 `_work/` 后，在仓库根目录用 Python 依次运行其中的 board93.py、reference93.py、follow93.py、paths93.py、loot93.py。Windows 下使用 JDK 25，保留附件内的 members.ndjson、java-files.csv、trace-93fd691b.csv。

## 分支核查与调用入口 93fd691b

本轮以 8a3ac5e9 上游和 93fd691b 本端为准。下文行号按上游、本端排列。离线表 `_work/trace-93fd691b.csv` 保留 23,667 组成员的两端路径和行号，910 组变化另附两端成员文本。补查原先剩余的 509 组后，129 组记录分支或数据表示差异，119 组局部一致，433 组记录实现路径，229 组仅比较结构（含 100 个继承或接口声明）。结构分类不保证类型绑定相同。一个方法可能有多处变化，同一行为也可能涉及多个成员。不能用这些数字代替行为总数。单侧、重载和主体相同但调用环境变化的成员不在这 910 组内。

### 事件修改与对局状态

- 钓鱼事件两端都浅复制掉落列表（`MaidFishedEvent` 18 / 23）。`MaidFishingHook.retrieve`（346 / 223）未取消时上游把原 randomItems 传给 spawnLoot，本端传 event.getDrops()。例如监听器只调用 clear()，上游原有条目仍在，本端没有条目；追加或替换元素同样影响本端。直接修改共享栈的数量则可能影响两端。取消时均跳过掉落及 afterFishing，仍使用事件损耗。此前只比较取消分支，表中已改列差异。
- `TileEntityCChess/WChess.setEndgame`（41 / 36、37）上游在现有 Position 上读 FEN，未清方块实体的选子、计数、将死、重复及步数限制标记。本端先 reset 再换入已解析的 Position，国际象棋还清 stalemate。两端都允许将死后导入，本端国际象棋也允许逼和后导入。五子棋 setStateData（136 / 211）上游只替换盘面、回合数和末手，本端先把状态置为进行中并交给玩家走。本端物品入口另调 syncToClients 并播放重置音。
- 神龛正常放入均只复制一件。上游 extractStorageItem 只提取一件，本端 `TileEntityShrine`（31、37、95、105）直接存栈，提取清空整槽，decrStackSize 忽略 count。差异可由外部库存调用或多件存档触发，普通单件交互无法区分。
- 本端 `IChestType.canOpenByPlayer`（47）默认 true，`ItemWirelessIO.onItemUse`（184）绑定时调用，具体实现可覆盖。背包穿脱、墓碑和 tick 等回调由必实现变为默认空操作。任务图标和环境音可默认返回 null。喂养任务不再实现 IAttackTask，但 `EntityAIMaidFeedAnimal.shouldExecute`（62）仍有独立淘汰分支，数量低于配置上限减二时跳过，不能推断淘汰功能消失。

### 模型查询与渲染边界

- `PrimaryBinding` 的 q 和 query 指向同一 QueryBinding。两端都有 normalizeTime，但 `QueryBinding` 构造器（20 / 21）上游用 ((t + 6000) / 24000) % 1，本端直接用 (t % 24000) / 24000。t 为 0、6000、18000 时，上游依次为 0.25、0.5、0，本端为 0、0.25、0.75。依赖 time_of_day 的模型会在不同时间跨过阈值。
- ground_speed 从水平速度向量长度乘 20 改为相邻位置水平差乘 20。位置改变但速度为零时可不同。distance_from_camera 从实际相机坐标改为视点实体位置，第三人称尤其要区分。is_sneaking 不再额外要求着地，is_swimming 限女仆，is_spectator 恒假。睡眠及使用物品查询只识别女仆和玩家。装备数量两端均仅数护甲。CtrlBinding 的五个 im_* 查询恒零，对应上游未安装 Immersive Melodies 的路径。
- `AnimationProcessor.rateLimiter`（40 / 40）从窗口刷新率改为 20。tickAnimation 将调度结果传入控制器，影响指令关键帧执行时机。不能据此断言整个渲染器限制在 20 帧。弹幕颜色枚举去除 RGB 和通道访问器，未据此认定贴图颜色变化。
- 相对方块原点，雕像渲染盒从 (−5,−1,−5)…(5,10,5) 改为 (−3,−1,−3)…(4,8,4)，祭坛正向上界从 (9,5,9) 改为 (10,6,10)，女仆床从有限盒改为无限盒。影响视锥裁剪候选范围，不改变碰撞。祭坛方向字段初值南改北，Direction 从字符串改存整数，正常成型会通过 setForgeData 覆写。
- 上游 EntityFairy 的环境、受伤、死亡事件在 sounds.json 分别指向兔子 idle、hurt 和 bunnymurder。本端（283、288、293）分别为 mob.bat.loop、mob.bat.hurt、mob.bat.death。雕像和手办的方块声音由泥巴改砂砾。画作 wine_fox 改用 tlm_wine_fox，尺寸仍为 32×48。

### 短路条件和数值边界

短路、三元或最值表达式另抽出 40 个成员，并沿库存调用核对 7 个容量常量。两侧没有成员记录的 Java 文件均为 package-info.java（55 / 1）。

- `TileEntityMaidBeacon` 上游 setPotionIndex、setStoragePower（113、122）直接保存并 refresh 通知方块。本端（116、125）索引限制在 −1 到 4，非有限储能归零，有限储能限制在 0 到 max(当前储能, 配置容量)。例如现存 120、容量下调到 100 时，写入 110 仍保留 110，写入 130 只保留 120。两个入口只标脏。打开界面时 `MaidBeaconContainer.detectAndSendChanges`（81）另发索引和拆成两个 16 位值的浮点储能。上下半发光仍为 15 和 0。
- `EntityBroom.canBeCollidedWith`（244 / 327）上游只要求存活，本端还要求无直接乘客；但上游另以 `isPickable` 在玩家乘坐时禁止准星选中。本端 1.7.10 的扫帚直接乘客只有玩家，女仆由独立 `EntityBroomSeat` 承载且该座椅不挂接为扫帚乘客，因此正常玩家乘坐和女仆独自乘坐时的射线选中结果与上游一致。物理碰撞也按不同入口适配：上游在 `EntityMixin` 的 `collide` 调用期间返回加高一格的物理盒，本端只在女仆与玩家同乘时于 `moveEntity` 周围临时加高一格；普通同乘状态的碰撞高度和作用时段对应。非正常两人乘客组合未纳入此静态结论。椅子坐高有限值均限制到 −0.5 至 2.5，本端非有限值改为 0，模型为 null 时换默认值。女仆经验及钓鱼事件设置的损耗不再接受负数。钓钩引用非空还须存活、同世界、归属当前女仆才算有效。
- 本端请求物品事件先排除空栈和非正数量，蛋糕的选点和放置判定都查 mobGriefing。女仆任务查询对已注册但不可用的任务也回退待机。物品损坏消息构造时复制栈，任务消息把 null 标识转为空串。野餐垫越界槽按空处理。以上仅描述入口条件。

### 棋局导入和交互

- `GomokuCodec.decode`（67 / 67）都读两层共 450 字节。本端还要求压缩流完整结束且无尾随数据，每格两层只能各取 0 或 1 且不能同时为 1，回合数 1 至 225，末手两轴 0 至 14。上游重叠时先取黑，坐标越界仍会在访问数组时失败。上游删除 Java 空白字符，本端默认正则空白集合较窄，例如全角空格。
- 上游 `BlockGomoku.use`（237）解码后直接装盘。本端 `ItemBoardState.apply/isPlayable`（63、103）还要求黑白等数、总子数等于回合数且末手为白。例如仅有一枚黑子、回合 1、末手指向该子，解码可通过，物品导入会拒绝。预览直接调用解码，不能据预览成功判断能否装盘。
- 本端 `isFen`（118）要求行数、棋子字符、双方各一个王以及行棋方 w。国际象棋还限制字段数、易位、吃过路兵目标、可选计数和首尾行兵。中国象棋有例外，整行全为数字且相加超过 9 仍可过宽度检查。这里只确认前置检查，未证明后续解析器会接受。
- 核对五子棋九个分区的落点参数、四个棋盒闭区间及盒体坐标，数值对应。本端中心方块实体缺失时形状按轴 0 取值。稻草人下半三盒及上半四向旋转尺寸对应。尚未实机验证射线命中。

### 扩展顺序和任务数据

- 上游 `ChestManager.init`（19）先加入内置类型，`WirelessIOBauble.onTick`（98）顺序查找，首个匹配后返回，箱子打开时也直接退出。本端 `MaidExtensions.init`（42）先注册兼容项再调扩展，`ChestManager.find`（40）倒序首个命中。绑定、传输和打开检查均用 find。两个类型同时匹配且报告不同开启人数时，选择结果可能改变传输。
- `TaskDataRegister.register`（77 / 19）上游同键覆盖，本端拒绝无效键、重复键及完成注册后的写入。`MaidTaskDataMaps.getOrCreateData`（29 / 23）已有值时本端仍先检查默认值非空。两端读档先清旧值并跳过未注册键，本端 readData（65）跳过返回 null 的解码结果，上游用 Optional.of 包装。服务端 `EntityMaid.setAndSyncData`（474 / 2426）从设待同步标志改为直接发送。
- 背包容量须扣除本端前 6 个装备槽。上游 `getAvailableBackpackInv`（2309）从 0 开始，本端 `getAvailableBackpackIndex`（1546）限制上界，`MaidInventory.canInsert`（319）从 6 开始。空、小、中、大及工作台、熔炉、储罐的净容量分别为 6、12、24、36、18、18、18。

### 农务距离与实体交互

- `IFarmTask.getCloseEnoughDist`（73 / 53）默认 1 → 2.5。上游 `MaidFarmPlantTask`（35）按目标追踪点比较平方距离。本端普通农务和草任务明确返回 2.5，`EntityAIMaidFarm`（88、104、146、322、327）选点、继续执行和实际操作都使用距离判定，实际操作要求到 (x+0.5, y−0.5, z+0.5) 的距离平方 ≤ 6.25。可可、瓜类、甘蔗两端分别为 2.5、1.5、2。不同定位点和寻路条件下不能直接推算多收几行。
- `EntityMaid.maybeTeleportTo`（2754 / 3168）成功后上游还清行走、注视、攻击、路径记忆，本端此方法只清导航。单参数入口两端候选偏移均为水平 ±3、垂直 ±1。是否继续攻击取决于后续 AI 更新。
- 灭火剂方块范围同为 5×3×5，本端增加 blockExists。实体扩张同为 (2,1,2)，免火敌人缓存由 Monster 改 EntityMob。金苹果交互由食物属性识别改为原版物品及 metadata，服务端手动扣一个并发进食事件。命名界面文本框命中后本端仍调用父类点击处理。

### 动画暂停与声音入口

- `AnimationManager.predicateParallel`（76 / 271）上游暂停时 STOP，本端按动画存在性决定。`AnimatableEntity.setCustomAnimations`（56 / 56）本端含恒真条件，经过模型更新检查后仍进入计时代码。时钟本身可能停住，不能据此断言画面继续运动。
- `predicateSwing`（186 / 90）上游排除睡眠，进度为零时播放 empty。本端此处只查挥手，进度 ≤ 0 标记重载。`isSameItem`（178 / 319）上游旧栈损坏时只比物品，本端同引用直接通过，异引用走完整栈比较。护甲标签条件改匹配矿辞名。
- `FormatVersion.forValue`（31 / 17）上游从 1.12.0 起判 NEW，本端非空字符串去两端空格后仅 1.10 前缀及精确 1.8.0 走 LEGACY，例如 1.11.0 判为 NEW。骨骼层级一轮无进展时本端抛出带父子名的异常。Molang 字符串新增换行错误和转义处理，不可赋值的左值会抛异常。
- `EntityMaid.playSound`（1766 / 2552）上游按资源路径以 maid 开头分流，本端要求本模组命名空间和 maid. 前缀。`suppressMaidVoice`（2568）在部分发声入口检查客户端、事件取消和静音饰品。客户端声音实例上游检查 isSilent，本端检查 isSleeping。`MaidSoundFreqEvent`（13 / 16）测试音绕过频率抽样，本端睡眠时仍被拦截。

## 模型切换器、雕像与手办复查 93fd691b

### 模型切换与重载

- 两端均在左右任一有信号的合并状态由低变高时触发，两侧同时有信号时左优先。以已绑定为前提，提取上游 BlockModelSwitcher.calculateIndex 和本端 TileEntityModelSwitcher.cyclePreset，替换实际模型应用，枚举 1 至 16 个预设、每个合法初始索引及左右输入，272 例一致。两端都在查找女仆前推进红石触发的索引。空表从 0 开始，左输入均为 0，右输入上游得到 -1，本端保持 0。两端空表都不会应用模型。
- 上游 setMaidData 将女仆移至所在格的 (X+0.5,Y,Z+0.5)，其中 X、Y、Z 是向下取整后的方块坐标。本端 applyPreset 用原始实体坐标调用 setPositionAndUpdate。例如 (2.2,64.75,-0.1) 在上游目标为 (2.5,64,-0.5)，本端不变。上游按非空白文本设置或清除自定义名及其显示标志。本端直接写预设名，没有同处更新始终显示标志。旧版渲染器是否显示须另测。
- 上游 TileEntityModelSwitcher.saveAdditional 和 load 不写读供电状态。本端方块实体 writeToNBT 和 readFromNBT 持久化该标志，拆下的物品则只带 writeSettings 的设置。区块重载前已供电且重载后收到同一高电平通知时，上游新实例的默认 false 可触发切换，本端读回 true 后不再触发。此处以确实收到邻块通知为前提。
- 两端拆下物品都保存绑定 UUID、预设和索引。本端 UUID 用字符串，预设字段为 Model、Name、Facing，读入只检查前 16 条并丢弃无效项，再将索引限制到现存列表。上游用 model_id、text、direction，load 遍历整个列表。两者不是可直接互换的存档格式。
- 本端额外保存 Owner，玩家重新放置时用放置者覆盖。findMaid 对非空 Owner 还要求女仆主人匹配。上游红石路径按 UUID 查当前世界存活女仆。不同玩家接手方块时，本端可能出现索引推进而模型未应用。上游普通使用打开 GUI，本端空手潜行打开，普通使用循环预设，沿用 AUD-23 的既有适配。

### 雕像与手办

- 雕像两端都只允许微型雕像在下方为火时烧制成手办。上游通过 isRandomlyTicking 筛选微型状态，本端 updateTick 检查 metadata。上游额外数据非空才设置手办朝向和数据，本端在取得新手办方块实体后始终调用 setData。空数据时还需检查实际结果。
- 上游 BlockStatue 在玩家破坏与爆炸回调中将其余有雕像方块实体的格子还原为黏土。本端在 breakBlock 遍历关联坐标，只要求剩余格仍为当前方块。两端对普通非创造玩家均有额外一块黏土的掉落路径，上游在 playerWillDestroy、本端在 harvestBlock。应另测非玩家替换、缺失方块实体和不进入收获回调的情形。
- 手办两端放置时从物品恢复数据，中键复制和拆除都尝试从方块实体取得展示数据。右击换展示不消耗刷怪蛋。上游对 Mob 调用 finalizeSpawn 并写入额外数据。本端接受注册过的原版刷怪蛋、女仆蛋和妖精蛋，检查 canPlayerEdit，构造展示实体后直接 writeToNBT，不调用旧版 onSpawnWithEgg。
- 旧版 ItemMonsterPlacer 生成真实实体时调用 onSpawnWithEgg。EntityZombie 的这个回调可能设置幼年、村民、装备等状态，还可能生成并骑乘鸡。不能只为获得随机外观就在真实世界调用完整出生流程。以上仅检查源码，未生成展示实体或实际破坏方块。

## 载具、借餐和标签复查 93fd691b

### 女仆用餐与河豚

上游 MaidConfig 的工作餐、家庭餐、治疗餐默认都排除河豚、有毒马铃薯、腐肉和蜘蛛眼。工作餐和家庭餐另排除紫颂果。本端 GeneralConfig.DEFAULT_MEAL_BLACKLIST 只含后三种旧版独立物品 ID。原版 1.7.10 的河豚是 minecraft:fish 的 metadata 3，鳕鱼、鲑鱼和小丑鱼分别为 0、1、2。将整个 fish 加入名单会连带排除另外三种鱼。

用 JDK 25 提取本端 DefaultMeal.canMaidEat、GeneralConfig.matchesMealBlacklist 和默认配置，以物品注册表和 ItemFood 替身验证 4 种生鱼乘 3 种餐型。对照上游三份默认排除列表，河豚 3 项均为上游拒绝、本端接受，其余 9 项均接受。这里只核对默认候选，不代表一定会选中或吃完。TaskFeedOwner.isFood 已单独拒绝河豚，它不参与女仆自己吃饭的筛选。

本端 finishFoodStack 通过 MaidFoodEffects.apply 适配食物效果。旧版 ItemFishFood 在玩家食用回调里添加中毒、饥饿和反胃，不是普通 ItemFood 的单项药效字段。不能由候选测试推断女仆吃下后会中毒。

### 借餐和离座

- 上游 MaidHomeMealTask 检查 OnHomeMeal 座位、关联野餐垫及 HomeMeal 冷却，检查计数设为 50 至 99。若每 tick 均可检查，下一次在第 51 至 100 次。本端 EntityAIMaidHome 在野餐垫入座成功后直接尝试借餐。EntitySit 在已累计 100 次座位更新且没有使用物品时让女仆离座，受伤、时段错误或野餐垫消失可更早结束。上游 EntitySit 的通用时段判断每 20 tick 运行，未见同一座位时限。两端空座都在连续第 11 次空置更新清理。
- 本端还会为生命未满的女仆搜索有合适食物的零食柜。柜子分支检查 canTakeHomeMeal，未额外检查野餐垫的 IDLE 和 canTakePicnicMeal。成功启动或立即消费后记录 600 个世界 tick 的再次取餐期限，失败后设置 200 个实体 tick 的重试期限。上游 MaidHomeMealTask 没有直接从零食柜借餐的分支。此结论不排除其他容器机制。
- 两端对每个匹配规则各加一次候选槽，抽中后只取 1 份并重新判断。上游复核通过后才记忆原手物。本端先记忆，再调用 EntityMaid.startMeal 复核。用提取的 MaidHomeMeal.start、isActive、reset、EntityMaid.startMeal 和 MaidMealManager.findMeal，配合双手占用、容量足够和单一扩展规则替身，得到下表。观察时点为 start 返回，未推进后续世界 tick。

| 规则 | 启动返回 | 容器余量 | 副手 | 隐藏槽 | 使用中 | 记录取餐期限 |
|---|---|---:|---|---|---|---|
| 正常计时 | true | 1 | 食物 1 | 原副手 | 是 | 是 |
| 立即消耗并清手 | true | 1 | 空 | 原副手 | 否 | 是 |
| 只接受数量大于 1 | false | 1 | 食物 1 | 原副手 | 否 | 否 |

第三例是扩展规则边界，内置默认规则不按数量大于 1 过滤。失败时没有观察到物品总数减少，但原副手没有立即复位。正常定时完成由 MaidUseItemState 调用 finishUsingHandItems，下一次 remember 会尝试丢出已有隐藏物。立即消费和拒绝单份两例应分别检查下一次用物、再次借餐与重载。

### 扫帚与坐垫

提取两端 PlayerBroomControl.travel，使用相同的三角函数查表、向量运算和输入替身。前后及横移各取 -1、-0.0001、0、0.0001、1，偏航每 15 度一档，俯仰取 -90、0、10、45、90，玩家速度取 0.07、0.1、0.14。每组初速度固定为 (0.1,-0.12,0.2)，只比较一次控制更新，容差为 1e-10。

| 输入 | 组合数 | 速度分量超出容差 |
|---|---:|---:|
| 无潜行，不跳或跳跃 | 18,000 | 0 |
| 潜行，不跳 | 9,000 | 9,000 |
| 潜行并跳跃 | 9,000 | 0 |

上游跳跃优先，否则潜行给 -0.2 的垂直输入。本端保留旧版 EntityPlayer 潜行下车和额外下车键。上表最后一行仅比较输入公式，实际潜行可能先下车。单人无女仆时本端空中每 tick 扣 0.04 垂直速度，水平乘 0.9，上游委托父类 travel，未验证轨迹等价。

- 乘客纵向位置在仅女仆时为 -0.5，仅玩家为 0，两人时前后为 0.35 和 -0.35。旧版 EntityBroomSeat 不写独立实体和 Riding 标签，重载依赖附近同主女仆重新登座。没有保证重新匹配原乘客。候选区两端均向正轴扩展，不能按对称范围估算。
- 坐垫两端回收均保留模型、高度、允许骑乘和无重力，回收基类另复制自定义名。普通高度限制为 -0.5 至 2.5，本端非有限值归零。禁用驯服动物骑乘时，两端设置消息均可清退现有乘客。潜行交互上游先调用手持物的实体交互，本端 EntityChair.interactFirst 只显式尝试命名牌后打开设置。需区分 Forge 交互事件和物品自身回调。
- 潜行直接攻击时，两端先清退乘客并播放声音，再判断创造或回收权限。本端另有 canMineBlock 检查。doEntityDrops 不存在时本端按允许掉落处理。

### 标签与跳跃判断

清点上游 27 个 tags JSON，共 126 个声明、125 个不同的文件与值组合。maid_avoid_block 中 alexscaves:primal_magma 出现两次。此处没有展开跨模组标签。零食柜在本端仍用于点心台判定和陆地危险节点。驯服保留蛋糕并兼容 foodCake 矿辞，诱惑物配置独立。经验修补默认忽略绀珠之药。两种可选辣椒的上游用餐标签未在本端默认黑名单中逐项对应。

上游 MaidMoveControl 的普通移动跳跃条件有两个分支：高度差超过步高且水平距离足够近，或当前位置有高于脚底的碰撞形状且不在禁止跳跃标签内。门、栅栏和可攀爬方块标签只约束第二项。本端原版 EntityMoveHelper 比较目标高度与 floor(碰撞箱底 + 0.5)，同时要求水平距离平方小于 1。

将上游步高设为 0.6、宽度小于 1，脚底高度和目标高度各 4 档，水平距离 4 档，碰撞形状及标签各两种状态。256 个谓词组合中，52 个均跳，144 个均不跳，48 个仅上游跳，12 个仅本端跳。组合未约束地形可实现性，不能用作实际发生频率。

## 日程、返家与任务复查 93fd691b

### 日程切换

用 JDK 25 独立运行本端 MaidSchedule.getActivityAt，与上游 InitEntities 三张 ScheduleBuilder 时段表逐 tick 对照。白班在 0、12,000、16,000 切换工作、休闲、休息，夜班在 0、8,000、12,000 切换休息、休闲、工作，全天一直工作。三个完整游戏日共 72,000 个时刻一致。这里只验证时段映射。

- 手动换班时，上游 MaidConfigMessage.handle 在家园模式下重新指定活动中心，以速度参数 0.7、到达距离 3 请求移动和注视。EntityMaid.setSchedule 还会刷新 Brain。本端 MaidConfigMessageHandler.apply 写入日程、触发成就，EntityMaid.updateHomeRestriction 更新中心，MaidBrain.updateHomeScheduleWalk 只在已有阶段与新阶段不同时写 HOME_SCHEDULE_WALK。当前后阶段相同且没有旧请求时，不会新建请求。既有自然换班测试不覆盖该分支。
- 按按钮实际循环，白班转夜班没有同阶段时刻，夜班转全天在 12,000 至 23,999 同为工作，全天转白班在 0 至 11,999 同为工作。各有 12,000 个时刻可触发后一类条件。可将女仆放在工作中心以东 5 格、仍在范围内，排除越界返家和其他移动任务后验证。
- 坐下或骑乘时，上游 MaidUpdateActivityFromSchedule 以距上次更新严格超过 20 tick 为条件，并在切入非工作骑乘活动时检查工作点任务是否需要下座。本端每次有效 tickBrain 都判断，女仆 GUI 打开或 NoAI 时暂停。钓鱼两端均是工作点任务，均排除 EntitySit。本端在非工作时段新骑上的普通载具也可能立即被解除。恐慌分支优先，需单独测试。

### 家园距离与返家

手动开启已配置的同维度家园时，上游 SchedulePos.getNearestPos 和 MaidConfigMessage.handleHome 用女仆所在方块坐标，本端 EntityMaid.getHomeModeError 用实体精确坐标。两边均检查最近活动点，严格超过 32 格才拒绝。返家传送的触发距离也有相同的取整差异，阈值为当前半径加 4。

固定中心在原点，同高，三个活动点重合。对阈值 R，在水平两轴从 -(R+1) 到 R+1 每 0.25 格采样，包含端点。只比较距离谓词，未模拟实际传送。正向偏移 (32.25, 0) 上游允许开家园，本端拒绝。偏移 (-31.75, 1) 上游距离平方 1,025，本端 1,009.0625，结果相反。

| 阈值 | 采样数 | 仅上游判超距 | 仅本端判超距 |
|---|---:|---:|---:|
| 10 格（默认休闲或休息返家） | 7,921 | 176 | 223 |
| 16 格（默认工作返家） | 18,769 | 359 | 258 |
| 32 格（开启家园） | 70,225 | 666 | 577 |

- 上游 SchedulePos.tick 每 40 tick 检查一次，已有指向中心的行走目标时不进入远距离传送。本端 EntityAIMaidReturnHome 越界分支启动后首次更新就检查，连续执行时每 20 次更新重试，不以路径已指向中心为豁免。另有 NoAI、恐慌等任务限制。
- 返家与跟随主人是两条路径。返家最多均尝试 10 次。上游 TeleportHelper.teleportToRestrictCenter 初始水平偏移各为 -3 至 3，垂直为 0 至 3，共 196 个候选。向下探测阻运动方块，交给 randomTeleport，非静音时成功会在起点和终点播放传送声。本端 EntityMaid.teleportToHome 水平各为 -2 至 2，垂直为 -1 至 1，共 75 个候选。检查已加载、家园边界、支撑、碰撞和液体后直接定位并清路径，方法内没有对应音效。两组初始偏移交集 50 个，不能据此推算最终落点成功率。

### 任务切换与扫描

- 上游 MaidTaskMessage.handle 收到未知任务 ID 时回退待机。本端 MaidTaskManager.get 未命中时保留当前任务。MaidTaskMessageHandler 另要求女仆存活、距离平方不超过 64、任务可用。两端有效非待机任务都会检查启用事件。上游换任务会停止并重新注册 Brain 行为，本端 refreshTaskAI 只重建工作目标。
- 上游 AbstractMaidContainer.stillValid 使用 player.canReach(maid, 3)，本端 canInteractWith 采用固定的实体距离平方不超过 64。两端均要求主人、女仆存活且未睡眠。未将上游参数 3 直接解释为最大距离。
- 从本端 shouldExecute 提取固定扫描计数。假设上次扫描无目标、持续满足其他条件、无互斥阻塞，按原版 EntityAITasks.tickRate 为 3 模拟。下表不适用于已经执行中的攻击或灭火动作。

| 目标 | 再次检查所需调用 | 默认调度下经过 tick |
|---|---:|---:|
| 近战 | 4 | 12 |
| 棋局 | 20 | 60 |
| 弹幕 | 10 | 30 |
| 灭火 | 12 | 36 |
| 家园娱乐 | 5 | 15 |

上游 MaidCheckRateTask 在计数大于零时递减并返回 false。每 tick 均满足前置条件时，棋局无目标后第 11 至 20 次可再查，灭火第 13 至 24 次。上游棋局按未占用 POI 选择最近棋盘，再检查限制区域。本端遍历已加载棋盘，选最近前先检查家园内的座位位置和可达性。两端落座距离均严格小于 2 格。本端灭火执行中每 12 次更新复核动作，既有的主人 12 格限制和副手御币支持仍作为已知适配。

### 好感度和属性

- 提取两端等级和进度方法，0 至 384 共 385 个整数逐项一致。四级门槛为 0、64、192、384，基础生命 20、30、40、80，攻击 2、3、4、6，雷击额外生命 20。两种象棋共用 CChessWin 冷却键与上游一致。
- 分别对 1,200、3,600、12,000、18,000 和 24,000 tick 冷却，从初始状态检查至到期后一次，共 58,810 次就绪判断一致。额外边界：上游 Time.isZero 只看剩余值是否非正，本端 FavorabilityCooldowns.isReady 也接受剩余值大于当前时长。把 12,001 作为 12,000 的剩余值，上游未就绪，本端就绪。正常同长度倒计时不会产生此值。
- 上游 InitAttribute 的八个女仆专用属性中，使用物品速度、射击冷却、拾取范围、被动举盾时长和饥饿值在本端有对应注册，默认值依次为 1、2、0.5、100、20，声明上下限一致。弩攻击速度、枪械攻击速度和三叉戟冷却未见对应注册。工作餐随机数小于营养总量时加 0，否则加 1，两边一致。

## 条件分支复查 93fd691b

从 187 组命中控制流关键词的成员中提取两端条件和调用线索。下列结论经对应实现或委托方法复核。关键词消失也可能是拆分方法或调用旧版接口，未据此直接判缺失。

### 受伤取消与拾取回调

- 两端 MaidLivingEntityEvent.onLivingHurt 都以 HIGHEST 优先级派发 MaidHurtEvent。若子事件取消，上游将外层 LivingHurtEvent 的伤害值设为零并继续派发，本端服务端直接取消外层事件。Forge 1.7.10 的 ForgeHooks.onLivingHurt 在外层事件最终保持取消时返回 0，但 ASMEventHandler.invoke 会跳过未声明 receiveCanceled 的后续监听器。两者对第三方模组可观察到的事件不同。
- EntityMaid.pickupItem 两端在前置事件取消时都采用事件返回值。本端只在完整拾取时调用 onItemPickup，部分拾取会更新剩余堆。核对旧版 EntityLivingBase.onItemPickup 和 NetHandlerPlayClient.handleCollectItem，S0DPacketCollectItem 不携带拾取数量，客户端收到后会移除整个掉落实体。直接在部分拾取时发送该包会使余物在客户端消失。
- 上游 ItemResultPost 用插入后的余物类型及拾取数新建物品堆。本端复制原物品堆再设实际数量，保留损伤值和 NBT，也不依赖全量插入后的空余物。上游在拾取后置事件前调用语音计数，本端在事件后。suppressMaidVoice 内仍会派发 MaidPlaySoundEvent。
- 本端箭矢拾取要求已入地、抖动结束、可拾取且有空间。P 点拾取在服务器、实体存活、投掷计时检查之前派发事件。修补时上游调用物品经验修补比例，本端固定每点经验修复 2 耐久，奇数修复量扣经验时均向下取整。

### 消耗和同步

- 潜行使用牛奶或可饮用药水时，本端生存模式扣 1 并经 MaidPotionContainerBridge 返还容器，创造模式不扣也不返。旧版用 metadata 排除喷溅药水。金苹果交互独立处理，本端服务端直接扣 1，不经过药水的创造分支。
- 不死图腾触发后，两端均恢复到 1 生命，给予再生 900 tick、吸收 100 tick、抗火 800 tick，增幅依次为 1、1、0。旧版用 canHarmInCreative 代替伤害类型标签，用 30 个粒子和升级声代替激活动画。未证实模组伤害源分类完全一致。
- 祭坛、模型切换器、雕像的 refresh 及手办的 setData 都调用 markDirty，服务端再 markBlockForUpdate。四类均存在 getDescriptionPacket 和 onDataPacket。未见因缺少上游 sendBlockUpdated 方法名而丢失同步入口，仍需区分原版通知语义和实际多客户端结果。

## 成员、事件和数据复查 93fd691b

沿用下方 Java 清单，按 JDK 25 解析后的成员文本继续检查。结果只描述锁定源码，不代表运行时兼容。

### 重载和未配对成员

36 组存在重载歧义的方法中，32 组忽略声明顺序后方法文本和重复次数均相同。剩余 4 组逐一核对如下。

| 成员 | 查询结果 |
|---|---|
| MaidTaskEnableEvent.addEnableConditionDesc | 上游保存谓词。本端传入谓词时立即对当前女仆求值，另有直接接收布尔值的重载。若后续监听器改变状态，已保存的结果不会变化 |
| EntityThrowPowerPoint 构造器 | 上游实体类型加世界的构造器由本端单参数 World 构造器承接。两端均有世界加投掷者入口，本端显式设宽高 0.25 |
| BaubleManager.bind | 上游接受 RegistryObject 或 Item，旧版直接以非空 Item 注册 |
| BaubleManager.getBauble | 上游有 RegistryObject 和 ItemStack 两个入口，本端由 ItemStack 取 Item 查询，空堆返回 null |

对其余 910 组差异做文本分流。88 组经去除 this. 和压缩空格后相同，41 组首个左花括号后文本相同，38 组是简单返回，187 组命中控制流关键词，余下 556 组含声明或其他变化。按上述顺序互斥分类，未将文本近似换算为语义完成率。两端单侧成员再按长度至少 90 字符、两边各唯一的完全相同方法体匹配，另找到 MolangParser 的构造器、parseExpression 和 parseExpressionUnsafe 三对。

### 交互与客户端显示

- 河童罗盘：上游 CompassRenderEvent 依次检查主副手、数据和维度，绘制工作、休闲、睡眠范围及文字。本端 MaidAreaClickEvent 由主人拿**原版指南针右击女仆**触发，发送 SyncMaidAreaMessage，客户端据此绘制。检查本端客户端源码和 RenderWorldLastEvent 监听器，未找到持河童罗盘读取自身记录并绘制的入口。
- 无线 IO：上游 WirelessIORenderEvent 在主手持物时给绑定方块画红框。本端 ItemWirelessIO 仍显示坐标，WirelessIOHelper 仍读取绑定位置，未找到对应客户端描框入口。两端每 100 tick 检查一次传输，打开女仆界面或目标箱使用中会跳过。本端另校验已记录的维度和容器侧面，原版箱子四邻未加载时跳过。此处未复跑传输测试。
- 跟随传送：两端各尝试最多 10 次，水平偏移 -3 至 3，垂直 -1 至 1，水平两轴与主人距离均小于 2 时跳过。上游检查下方禁用标签、WALKABLE 或 WATER 节点和移动后的实体碰撞箱。本端拒绝下方熔岩、火、仙人掌，要求支撑面及两格空气或可替换方块。深水中下方仍为水的候选会被本端拒绝。上游成功后清除行走、注视、攻击和路径记忆，本端该方法只清导航路径，尚未验证旧版目标是否由其他任务重置。
- 命名牌：本端 UseNameTagEvent 自身没有主人判断，但 MaidInteraction 在派发事件前检查已驯服和主人 UUID。死亡好感度的 -2、12,000 tick 与上游 Type.DEATH 一致。上游耕地踩踏取消、骑乘限制分别转入 EntityMaid.updateFallState 和 mountEntity，不能仅按事件类是否同名判缺失。

### 网络和存档

1. 上游 NetworkHandler.init 注册 56 条消息（服务端接收 32，客户端 24），本端 CommonProxy.preInit 注册 33 条（服务端 16，客户端 17），各自编号无重复。10 个同名消息中 9 个方向一致。上游 FoxScrollMessage 发往客户端，SetScrollData 发往服务端。本端 FoxScrollMessage 发往服务端，列表由 FoxScrollListMessage 回传。神社灯按钮使用 sendEnchantPacket 和 MaidBeaconContainer.enchantItem。
2. 核对本端 33 组 fromBytes 和 toBytes 的直接读写调用顺序。按传输宽度合并有符号与无符号读法，展开 OpenPatchouliBookMessage 的 readString，BroomDismountMessage 双向空载荷。未发现顺序不一致。此检查不验证分支条件、字段含义或多端往返。
3. 排除配置目录，按文件配对提取字面量或同文件字符串常量形式的疑似 NBT 读写键。350 组候选中 73 组访问类型相同、33 组不同、96 组仅上游、148 组仅本端。未做接收者类型解析，会混入同名方法，也会漏掉条件键和跨类访问。
4. 上游 MaidKillRecordManager 在 KillRecord 内写 KillRecord 却读 TotalCount。本端写 TotalCount，读取时兼容嵌套的旧键。EntityBox 用条件表达式选择 Color 或 TextureIndex，实际存在写入。BindingDimension 和 BindingSide 由 ItemWirelessIO 写、WirelessIOHelper 读。以上均不作为缺写或缺读问题。
5. 墓碑和女仆库存由复合标签转为列表，座位关联点、罗盘维度、祭坛方向以及雕像核心位置等改用旧版数组或整数。墓碑满时本端会扩充数组，上游 insertItem 调用未接收剩余物。尚未验证跨版本存档迁移。

### MoLang 查询

对照 QueryBinding 构造器及本端 MolangQueryFunctions.registerQuery。历史静态清点曾记录上游 57 个、本端 51 个，
并将 6 个标签查询列为缺口。当前本端已注册 `biome_has_all_tags`、`biome_has_any_tag`、
`relative_block_has_all_tags`、`relative_block_has_any_tag`、`equipped_item_all_tags` 和
`equipped_item_any_tag`，生产解析器专项已覆盖六种查询、`query` / `q` 别名及普通实体回退，
见 `TESTING.md` 第 321 节和第 497 节。1.7.10 实现使用 BiomeDictionary、OreDictionary 和装备槽映射，
不等同于现代数据包标签注册。动态表达式和外部模型包仍未逐项覆盖。

## 配置和渲染复查 93fd691b

### 配置声明和实际取值

从锁定上游的配置类提取字面量键、布尔默认值和 defineInRange 三元组。对照本端 GeneralConfig 和 MaidTipConfig，忽略键名大小写，单独映射 DanmakuRange 到 maidDanmakuRange、MaidFairySpawnProbability 到 fairySpawnWeight。计数不包含列表、动态键和本端专用配置。

| 上游声明 | 默认值和声明范围一致 | 未直接对应 |
|---|---:|---:|
| 30 个范围配置 | 21 | 9 |
| 31 个布尔配置 | 25 | 6 |

未匹配的范围配置包括 AI 聊天 3 项、弩和三叉戟各 1 项、悦灵替换率和枪械距离 3 项。布尔配置包括 AI 相关 4 项、Curios 和 OptiFine 警告开关。未发现对应项不能单独证明依赖替代方案缺失。

**妖精掉落的上限只在声明中生效。** GeneralConfig.java 第 291 至 293 行读取 MaidFairyPowerPoint。Forge 1.7.10 Configuration.java 第 440 行的重载设置最小、最大值并检查 isDoubleValue。Property.java 第 771、810 行的检查和读取都用 Double.parseDouble，不限制 0 至 5。死亡扣点和神社灯的 readNonnegativeDouble 则检查有限性并截断。

提取本地 build/rfg/minecraft-src 下的两个 Property 方法及两端 EntityPowerPoint.getPowerValue，用 JDK 25 独立运行。模拟 Configuration 的无效值回退和 EntityFairy.onDeathUpdate 的成年妖精换算。两端对 1 至 1,000 每个整数的单次拆分结果相同。下表假设服务端死亡掉落条件满足，仅推算 scatter 调用生成的次数，没有加载世界。大数按每次最多 485 做整除，再拆分余数。

| 手填值 | 成年妖精内部点数 | 预计生成调用次数 |
|---|---:|---:|
| 0.16 或无法解析的文本 | 16 | 4 |
| 5 | 500 | 4 |
| 6 | 600 | 6 |
| -1 | -100 | 0 |
| NaN | 0 | 0 |
| Infinity | 2,147,483,647 | 4,427,805 |

本端默认值正常。未验证完整配置文件加载和第三方配置界面是否会预先改写输入。见[配置待办](PORTING_TODO.md#p3-妖精掉落配置复查本端-93fd691b)。

### 渲染范围和交互反馈

- 上游 9 个方块实体渲染器返回 shouldRenderOffScreen=true。女仆床已有无限渲染包围盒，沿用 AUD-40 验收。祭坛仍使用有限包围盒，野餐垫有中心时使用有限包围盒、无中心时委托父类。书架、电脑、键盘和三种棋盘仍需按各自渲染入口验证。
- 雕像单独比较。TileEntityStatue.getRenderBoundingBox 上游两角为 (-5,-1,-5) 和 (5,10,5)，本端为 (-3,-1,-3) 和 (4,8,4)。本端范围更小，尚无画面证据证明实际裁切。
- 女仆铃传送两端都关闭家园、解除骑乘，在主人水平坐标各轴随机偏移 -1 至 1 格。上游附加 200 tick 发光，本端在落点播放 12 个 happyVillager 粒子，缺少持续轮廓。
- 神社灯每 80 tick 先结算效果再吸收 P 点，效果范围向外扩 8 格、持续 100 tick、增幅 1，溢出删除分支一致。本端额外把效果索引限制为 -1 至 4，并对非有限存量归零。未验证区块重载及多人界面同步。

## 全目录内容复查 93fd691b

上游 HEAD 为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。本节沿用下方全目录清单，范围限于两端 src/main 和上游 src/generated/resources。构建脚本、测试目录、运行时资源包和整包配置不计入。以下均为静态证据。

### Java 成员

JDK 25 JavacTask 解析上游 1,488 个、本端 832 个源文件。优先同路径匹配 279 对，再取两端各自唯一的同名文件作为 194 对候选。余下上游 1,015 个、本端 359 个文件未配对。改名、拆分和旧版替代均可能落入这两组。

以类嵌套名和字段名或方法名加参数个数分组，比较语法树打印结果。类行只比较继承和接口。方法体内的匿名类不单独计数。共 23,667 组，其中 2,728 组文本相同，910 组不同（635 个方法或构造器、170 个字段、105 个类声明），36 组两端均有但存在重载等歧义。仅上游 11,800 组，仅本端 8,193 组。未做类型解析，同名候选和相同文本都不能证明行为等价。

短方法常量返回值检查发现 IFarmTask.getCloseEnoughDist 默认从 1.0 变成 2.5。上游 TaskNormalFarm、TaskGrass、TaskSnow 沿用默认值，本端前两者显式返回 2.5，清雪继承 2.5。MaidFarmPlantTask 和 EntityAIMaidFarm 均包含等号边界。同一目标距离平方为 4 时，上游不通过距离检查，本端通过。本端还用此阈值判断是否需要接近、路径终点是否足够近。可可 2.5、瓜类 1.5、甘蔗 2.0 两边一致。见[待测情形](PORTING_TODO.md#p3-农作操作距离复查本端-93fd691b)。

### 资源数据

- 778 个同路径不同字节文件扣除 279 个 Java 和 empty.ogg，余下 498 个 JSON、mcmeta、JS 和 YML 中，436 个统一换行并去除 UTF-8 BOM 后相同，49 个解析后相同，13 个仍不同。JS 和 YML 只比较规范化文本。JSON 忽略对象键顺序，保留数组顺序。
- 13 个文件中，两个方块和五个手持模型共 14 个贴图字段切换到旧版复数路径，目标文件均存在。另有女仆信标方块状态、根 pack.mcmeta、sounds.json 和三篇英文手册。下载模型包、世界生成各少一张图页，祭坛多出 spawn_lightning_bolt 配方页。未验证游戏内翻页。
- 上游路径独有、且在本端找不到相同字节的 124 张 PNG 中，8 张在本端独有路径中找到相同尺寸和 RGBA 像素，涉及书架、三种棋盘、电脑、女仆床、P 点和零食柜。含内置模型包，不能与仅统计主命名空间的旧计数直接相减。
- sounds.json 上游 43 项、本端 73 项，8 个同名事件的 sounds 数组一致。本端两个女仆音包各有 31 个事件，credit 映射为 other.credit，未找到 ai_chat 对应事件。妖精三种兔子音效改用蝙蝠音效。本端 1,808 次音频路径引用均能在清单中找到，未试听。
- 主命名空间 17 种语言按语种和原键比较，排除模型包内部语言表。6,286 项同值、287 项异值、5,571 项仅上游、2,962 项仅本端。英文和简中各有 534 个仅上游键、516 个仅本端键，涉及成就、物品改名和未移植组件等。抽取 translateToLocal、translateToLocalFormatted、I18n.format、ChatComponentTranslation 直接使用的 149 个不同模组字面量键，英文表均有定义。动态拼接未覆盖。
- 与本端英文比，29 个翻译条目的常用格式参数类型不同，涉及驯服数量上限 11 条、P 点命令 10 条、号角未加载数量 8 条。三处均传整数，译文用 %d，英文用 %s，未发现参数索引差异。

### 宝箱注入

逐条对照 GlobalLootModifier.start 的 18 条宝箱规则及本端 MaidChestLoot、CommonProxy 和宝箱 Mixin。按注入关系计数，同一结构可有多条。

| 上游入口 | 数量 | 本端静态结果 |
|---|---:|---|
| 奖励箱、地牢、矿井、下界要塞、要塞走廊 | 5 | 奖励箱背包权重 3/9/4，另给 3 至 9 个 P 点。功能背包各 1/10，矿井背包权重 3/9/4/50（末项为空），熔岩背包三个档位各 1/15，末影背包 1/5 |
| 沙漠神殿、丛林神庙、要塞图书馆两池 | 4 | 两种神庙各抽 1 至 2 次稀有饰品。图书馆有棋局和 1/10 神社，放入结果受空格限制 |
| 村庄神庙、制图师 | 2 | 依赖 VillageNames 和可用奖池。神庙每次六种饰品各 5/120，其中附魔各 1/120。制图师还要求残局列表非空 |
| 林地府邸两池、远古城市、堡垒遗迹宝藏、末地城、埋藏的宝藏、掠夺者前哨站 | 7 | 本端上述入口未见同名结构挂接。原版 1.7.10 缺这些结构，未查整包第三方结构替代 |

独立公共 P 点池为 1/3 概率给 1 至 2 个。本端 WeightedChestLootMixin 也注入发射器。以上没有验证其他模组修改奖池后的执行顺序、附魔候选集或实际生成频率。

## 全目录复查 93fd691b

沿用 [cc58480e 的扫描范围](#全目录复查-cc58480e)，按相对路径和原始字节 SHA-256 比较。上游主目录 3,537 个文件，生成资源 122 个，映射后无重名。本端主目录 2,604 个文件。

| 范围 | 同路径同内容 | 同路径不同内容 | 仅上游路径 | 仅本端路径 | 合计 |
|---|---:|---:|---:|---:|---:|
| 全部 | 608 | 778 | 2,273 | 1,218 | 4,877 |
| Java | 0 | 279 | 1,209 | 553 | 2,041 |

本端新增路径为 MaidAnimalPath、EntityChairMount、WitherSkullImpactMixin 和 PlayerItemReturn 四个 Java 类。仅上游路径中有 539 条能在本端其他位置找到相同字节，包括 435 个 OGG、75 个 PNG、19 个 mcmeta、8 个 JSON 和 2 个无扩展名文件。这一统计允许多个源文件匹配同一目标，未验证加载入口。

### 插火把和农作的扫描间隔

上游 MaidTorchMoveTask 和 MaidFarmMoveTask 共用 MaidMoveToBlockTask。其父类 MaidCheckRateTask 对正数先递减并返回 false，初值 N 会跳过 N 次符合条件的检查。以下从设置计数的时刻算起，假设上游每 tick 可检查，本端空闲时每 3 tick 调度一次。未计入移动、记忆条件和其他 AI 的阻塞。

- 插火把未找到落点或没有火把时，EntityAIMaidPlaceTorch 在 shouldExecute 中先减再比较。N 为 120 至 239，需再调用 N 次，折合 360 至 717 tick。上游在第 121 至 240 tick 可重扫。找到落点后本端设为 5，执行期间不会在 shouldExecute 中递减。
- 农作搜索失败时，EntityAIMaidFarm 以实体 tick 设置 N 的期限，上游对应 N+1。枚举 120 个 N 值，将两种期限分别向上取整到 3 的倍数，有 40 个值相差一次调度。找到目标后，上游选点时设为 5，本端在持有目标的 resetTask 中才设为当前 tick 加 5。起算点不同，不能直接把实际重试时间判为提前 1 tick。

以上为静态检查和调度推算，待测项见[移植待办](PORTING_TODO.md#p3-扫描间隔复查本端-93fd691b)。

## 68c8da37 复查后的修复结果

本轮 18 项的逐项结论见[移植待办](PORTING_TODO.md)。下文各次审计保留当时的代码位置、抽样计数和修复前结果。

- 钓鱼选点后跳过 5 次更新再复核，保留本端视线和上方空气检查。默认落点离水暂停计时，自定义类型沿用各自判定。畜牧选取目标要求完整路径，扫描冷却按实体 tick 计算，仍受旧版任务调度影响。挤奶和收杆采用旧版替代音效。
- 原版三种成熟作物按上游计算掉落。甘蔗菌丝存活规则也影响玩家种植。统一八处耐久边界，修复创造模式满包返还。临时合成格在外部模组拒绝掉落时仍有遗失风险。
- 修正手办、P 点、雷击及饰品触发条件。核对发布包中的三个新增类、凋灵头颅 Mixin 注册及三个方法映射。
- JDK 25 完整构建通过。另行编译农作时运、钓鱼和剪毛三个冒烟测试类通过。行为检查使用提取的方法和替身，未启动游戏，未验证实际 Mixin 注入、寻路或整包兼容性。

## 钓鱼与畜牧复查 68c8da37

对照锁定上游、1.20.1 官方字节码和 1.7.10 Forge 源码。以下本地检查提取 Java 方法或分支，以世界、导航、随机数和实体替身隔离条件，没有运行游戏。

### 钓鱼

- **抛竿距离**。上游 MaidRideFindWaterTask 找到水点后设置检查计数 5，下一次检查以女仆到水格整数坐标的三维距离平方严格小于 36 为条件。[本端找水](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/ai/EntityAIMaidFishing.java#L138) 当轮即抛竿，缺少此项复核。提取 findFishingSpot 和上游 posCheck，女仆设在 (0,64,0)，无家园限制、全加载、无遮挡，每次只有一个合格点。枚举 X、Z 各 -5 至 5、Y 为 60 至 66，本端选中全部 847 点，176 点未通过上游复核，包括 (4,62,4)。这是位置计数，不是实际误选率。两端在钩存续时的 16 格限制不能替代抛竿检查。
- **离水**。上游 MaidFishingHook 只在水面调用 bitingTick 和 catchingFish。[本端鱼钩](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/projectile/MaidFishingHook.java#L102) 在允许短暂离水时继续推进计时。提取默认空气容忍和计时分支，固定晴天露天，等待 90 tick 时连续离水 10 tick 后剩 80，第 11 tick 清理。另从 biteTicks 等于 1 开始，离水首 tick 调用 retrieve。检查只记录是否进入收杆，未生成真实鱼获。
- **等待与接近**。上游从 100 至 600 等概率取整数，减去饵钓等级乘 100。非正值下次重新抽取，本端最低截到 20。枚举 501 个取值，饵钓 III 上游最终正值均值为 150.5，本端为 98.52，未计重抽开销、天气及抛竿间隔。两端接近阶段初值均为 20 至 80，上游此阶段仍受降雨和天空遮挡影响，本端固定每 tick 减 1。
- **咬钩和重抛**。上游初值 20 至 40，每 tick 先减 1 再与新抽取的 2 至 10 比较，剩余值不大于随机阈值即收杆。按每次独立抽取计算，平均约 22.46 tick。本端直接倒数 2 至 10，平均 6 tick。上游有钩时仍推进找水检查计数，本端有钩时冻结冷却。普通有效鱼获两端每栈产生 1 至 6 经验，物品在女仆上方 0.5 格生成。

### 畜牧和调度

- **挤奶**。上游 MaidMilkTask 执行动作前从可见、成年且可达的牛中重新选择。[本端](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/ai/EntityAIMaidMilk.java#L51) 启动时严格检查路径，但追踪期间仅要求目标存活且在范围内。提取 continueExecuting 和 updateTask，固定目标恰好 2 格、导航始终失败，连续 600 次更新后仍可继续。改为 1.9 格后进入一次扣桶分支，途中未复核视线。未模拟其他高优先级任务打断。
- **动作音效**。上游挤奶从女仆位置播放 COW_MILK。本端从牛位置播放 mob.cow.milk，核查原版 1.7.10 资源索引对应的 sounds.json，仅有 mob.cow.hurt、mob.cow.say 和 mob.cow.step。本端 mode.milk 是任务语音。上游收杆播放 FISHING_BOBBER_RETRIEVE，本端仅挥手。未核对外部资源包。
- **喂动物与剪毛**。上游 MaidFeedAnimalTask 用 closerThan(maid, 2)，[本端](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/ai/EntityAIMaidFeedAnimal.java#L153) 仅在距离平方大于 4 时继续接近。上游喂动物、数量控制选取攻击目标和剪毛均要求 canPathReach。本端允许近处跳过路径检查，远处只要路径终点进入操作范围。剪毛两端实际操作均要求小于 2 格，掉落由目标实体在上方 1 格生成。本端支持副手剪刀，上游只查主手。
- **计数单位**。上游 MaidCheckRateTask 抽到 N 后跳过 N 次符合条件的检查。本端相关 shouldExecute 使用前置递减，默认 EntityAITasks 每 3 tick 检查新任务。以连续空扫、无冲突、每游戏 tick 调度一次为例，剪毛、喂动物和寻座间隔为 36 至 69 tick，挤奶为 120 至 237，喂主人为 60 至 117。实际运行还受任务占用、记忆条件及整包调度修改影响。此推算不适用于在 updateTask 内递减的骑乘找水。

## 农作与采集复查 68c8da37

静态对照上游 TaskNormalFarm、EntityMaid 的掉落调用、Minecraft 1.20.1 原版战利品表和 ApplyBonusCount 字节码，以及本端 [TaskNormalFarm](../src/main/java/com/github/tartaricacid/touhoulittlemaid/task/TaskNormalFarm.java#L96) 与 Forge 1.7.10 BlockCrops.getDrops。下表是每株成熟作物入库和补种前的理论平均掉落量，不含整包修改或扩展处理器。

| 产物 | 上游无时运 | 本端无时运 | 上游时运 III | 本端时运 III |
|---|---:|---:|---:|---:|
| 小麦种子 | 2.71 | 1.60 | 4.43 | 3.20 |
| 胡萝卜或普通马铃薯 | 3.71 | 2.60 | 5.43 | 4.20 |

两端额外抽取次数均为 3 加有效时运等级。上游 wheat、carrots、potatoes 的成熟掉落池从 1 份开始，每次以 0.5714286 的概率再加 1 份。本端 metadata 7 时从 0 份开始，每次命中概率为 8/15。两端另给 1 份小麦、胡萝卜或马铃薯，毒马铃薯概率均为 2%。持锄破坏按无时运处理，时运 III 列仅适用于主手带时运的非破坏收割。若原先没有种子，持锄收割单株成熟小麦时，本端约有 10.16% 的概率得不到补种所需的种子，上游保底 1 粒。

上游 TaskSugarCane 接受 dirt 和 sand 方块标签，1.20.1 的 dirt 包含 mycelium。本端 [TaskSugarCane](../src/main/java/com/github/tartaricacid/touhoulittlemaid/task/TaskSugarCane.java) 仅接受草方块、泥土和沙子。1.7.10 的 Block.canSustainPlant 在 Beach 分支同样排除菌丝，[霜冰兼容](../src/main/java/com/github/tartaricacid/touhoulittlemaid/mixin/BlockReedMixin.java)也有相同限制。单改任务判定不能保证甘蔗存活。

另核对主手持铲清雪，两端 1 至 8 层均对应 1 至 8 个雪球。下界疣走单独处理器，两端非破坏收割均返还 1 个并重置生长阶段。

## 背包与工具复查 68c8da37

静态检查两端调用点、1.20.1 官方映射和字节码、1.7.10 Forge 本地源码。

- **关闭工作台背包**。上游 CraftingTableBackpackContainer.removed 调用 AbstractContainerMenu.clearContainer。在线存活玩家经 Inventory.placeItemBackInInventory 逐次寻找可合并槽或空位，无空间时掉落余量。死亡或断线时直接尝试掉落。本端 [MaidBackpackContainer.onContainerClosed](../src/main/java/com/github/tartaricacid/touhoulittlemaid/gui/MaidBackpackContainer.java#L166) 逐格取出后调用 addItemStackToInventory，未区分死亡和断线。创造模式下，关闭前若已把玩家背包装满，合成格装不下的部分会消失。该结论来自插入分支和关窗代码，未实测界面。
- **拆换背包和喂药**。[背包本体返还](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/passive/MaidBackpackInteraction.java) 先检查是否能全部装入，容量不足时直接尝试掉落，失败可保留原背包。两端喂药和喂牛奶仅在非创造模式返还容器。上述路径不适用创造模式清空插入余量的结论。
- **破损边界**。两版原版剪刀的最大损伤均为 238。无附魔且实际扣损 1 点时，1.20.1 ItemStack.hurt 在 237 → 238 时返回破损，1.7.10 attemptDamageItem 需超过 238。当前 [剪毛测试](../src/smoke/java/com/github/tartaricacid/touhoulittlemaid/smoke/MaidShearToolSmoke.java#L149) 从 238 开始测破损，无法区分两个边界。
- **仍直接调用 damageItem 的八处**。MaidBackpackInteraction、EntityAIMaidShears、TaskMelon、TaskSnow、TaskBowAttack、MaidFishingHook、MaidShield、TaskAttack 均有上游 hurtAndBreak 对应调用。尤其是 TaskAttack 对免火目标使用副手灭火器的额外攻击，损伤从 127 到 128 时仍保留物品。此前 P2 对齐的灭火器常规使用路径不覆盖此处。鱼竿和盾牌可能一次扣多点，只有恰好到达上限才会出现这个边界差异。

## 物品返还复查 68c8da37

上游以下四处使用 Forge [ItemHandlerHelper.giveItemToPlayer](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.1/src/main/java/net/minecraftforge/items/ItemHandlerHelper.java)，通过 PlayerMainInvWrapper 插入主背包，余量在玩家位置上方 0.5 格尝试掉落，拾取延迟 40 tick。此处核对的是 Forge 1.20.1 分支。原版进度奖励走 Player.addItem，创造模式清空余量的行为应单独保留。

| 本端入口 | 创造模式主背包满且无法合并时的结果 |
|---|---|
| [神龛潜行取回](../src/main/java/com/github/tartaricacid/touhoulittlemaid/block/BlockShrine.java#L128) | 先清空神龛，胶片未入包也未掉落 |
| [祭坛潜行取物](../src/main/java/com/github/tartaricacid/touhoulittlemaid/block/BlockAltar.java#L274) | 祭坛取出 1 件，未入包也未掉落 |
| [墓碑潜行强取](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/item/EntityTombstone.java#L126) | 剩余栈被清零，跳过掉落和失败保护，可清空墓碑 |
| [备份照片交付](../src/main/java/com/github/tartaricacid/touhoulittlemaid/item/ItemCamera.java#L181) | 返回成功，BackupCommand 提示成功，未交付照片。普通拍照直接生成掉落物，不受影响 |

本地抽取 1.7.10 InventoryPlayer 的空位查找、不可堆叠插入和返回值分支，使用玩家和物品栈替身验证单件物品。两模式有空位均入包 1 件。满包时生存返回 false、余 1 件，创造返回 true、入包 0 件、余 0 件。四个调用方按源码核对，未运行游戏。野餐垫取回食物要求空手，未计入上述满包路径。

另核对神龛复活。两端非创造玩家均要求生命至少为最大生命的一半加 1，通过后先将生命设为 0.25，再调用胶片复活。调用正常返回就尝试授予成就。胶片缺少女仆数据时本端保留胶片，合法胶片在实体加入被拒时仍消耗。祭坛生成失败保留材料与 P 点、相机掉落被拒时回滚均为本端已有保护。

## 饰品触发复查 68c8da37

静态核对锁定上游、Minecraft 1.20.1 官方字节码和伤害标签、Forge 1.7.10 本地源码。以下比较限于进入相应回调的攻击，未运行游戏。

- **凋灵头颅直击**。1.20.1 的 WitherSkull 有生物射手时造成 8 点基础伤害，使用属于 is_projectile 的 wither_skull。1.7.10 的 EntityWitherSkull.onImpact 使用 causeMobDamage(shootingEntity)，伤害源不保留头颅实体，也不标为投射物。[MaidBaubleHelper](../src/main/java/com/github/tartaricacid/touhoulittlemaid/util/MaidBaubleHelper.java#L136) 的灵巧布和投射物保护均检查 isProjectile()，因而漏掉直击。仅凭攻击者是凋灵无法区分伤害来源。无射手时两版均走 5 点魔法伤害。后续爆炸单独结算。普通和困难难度下，1.7.10 尝试附加凋零效果不检查直击是否成功，1.20.1 检查伤害返回值。
- **无敌与灵巧布**。上游 ItemSubstituteJizo 设置无敌。EntityMaid.hurt 入口先发布 MaidAttackEvent，NimbleFabricBauble 以 HIGH 优先级处理投射物，不检查无敌。本端 [攻击入口](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid.java#L2613) 在事件返回后调用 onInjured，若无敌则跳过灵巧布。正常触发时两端都先尝试扣 1 耐久，最多尝试传送 16 次，仅成功时触发成就，传送失败仍拦截攻击。
- **物品磁铁**。两端均每 60 tick 查询外扩 6 格的范围，要求已驯服并开启拾取。女仆存活且候选列表非空时，处理整批后尝试授予成就，不要求每个候选实际入包。
- **不死饰品**。绀珠之药回复至最大生命。不死图腾消耗 1 个，生命设为 1，清除药效，再给予再生 II、伤害吸收 II、抗火 I，分别持续 900、100、800 tick。两端均在生效后触发不死饰品成就。

## 拾取与交互复查 68c8da37

静态对照上游生成进度、1.20.1 官方映射和字节码、Forge 1.20.1 分支补丁及本端源码。未运行游戏。

- **手办**。上游 `pickup_garage_kit.json` 使用 `minecraft:thrown_item_picked_up_by_player`。`ServerPlayer.onItemPickup` 仅在 `ItemEntity.getOwner()` 非空时触发。该方法按投掷者 UUID 在当前服务端世界找实体，不要求拾取者与投掷者不同。上游 `BlockGarageKit.onRemove` 调用 `Block.popResource`，默认不设置投掷者。本端 [GarageKitPickupEvent](../src/main/java/com/github/tartaricacid/touhoulittlemaid/event/GarageKitPickupEvent.java#L13) 只检查物品类型，直接拾取拆下的手办也能解锁。1.7.10 的 `EntityItem.func_145800_j()` 读取 Thrower 名称，不能完全表达新版实体 UUID。
- **P 点球**。两端从 NBT 的 Value 读取有符号 short。上游 `EntityPowerPoint.playerTouch` 仅对正值进行数值结算。本端 [onCollideWithPlayer](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/item/EntityPowerPoint.java#L167) 直接传给 PowerCapability.add。例如玩家有 1 点时拾取 Value 为 -50 的球会降至 0.5。未发现正常掉落会产生负值。两端均要求投掷等待和玩家经验冷却结束。
- **经验装瓶**。每瓶 12 经验，潜行时按经验和瓶数取较小值。上游先扣资源，再调用 Containers.dropItemStack，未以生成结果作为成就条件。本端 [GetExpBottleEvent](../src/main/java/com/github/tartaricacid/touhoulittlemaid/event/maid/GetExpBottleEvent.java) 在生成失败时不扣资源也不授予成就，保留既有保护。
- **喂食与鞍**。两端均在调用喂食主人逻辑后、成功骑上玩家后分别触发相应成就。喂动物时上游调用 setInLove 后即触发，本端额外检查 isInLove()。此区别仅在调用后未进入求偶状态时影响成就。

## 挑战成就复查 68c8da37

对照锁定上游 1.5.3 与本端的 Java 回调及生成进度，未运行游戏。

- **首次雷击直接致死**。上游 `EntityMaid.thunderHit` 在父类处理后仅检查首次雷击，基础最大生命加 20，并为在线主人触发雷击进度，最大生命达到 100 时再触发健康进度。本端 [EntityMaid.onStruckByLightning](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid.java#L619) 额外要求存活。若满级女仆基础最大生命为 80、当前生命很低且死亡未被取消，主人可能少解锁两项。两端死亡流程都可能在父类雷击回调返回前生成胶片，不能由成就差异推断复活后应保留加成。
- **好感与属性**。两端升级阈值均为 64、192、384。四档基础最大生命为 20、30、40、80，攻击力为 2、3、4、6。升级和首次雷击都检查最大生命。若一次升级同时满足多个条件，上游先触发健康进度，本端先触发好感成就。
- **击杀**。两端按女仆累计，门槛为总击杀 100、史莱姆 300，各奖励 50 经验。上游 `MaidKillRecordManager` 写入 KillRecord.KillRecord 却读取 KillRecord.TotalCount。本端写入 TotalCount，兼容读取旧键，保留读档后的累计进度。
- **护甲**。上游按下界合金材质判断，本端 [MaidInventory](../src/main/java/com/github/tartaricacid/touhoulittlemaid/entity/passive/MaidInventory.java#L231) 逐槽匹配 Et Futurum 四件套，其他模组同材质装备不会自动计入。

## 召唤奖励复查 c0769f93

上游生成的 `spawn_maid` 使用 `loot_tables/advancement/cake.json`，奖励 1 个蛋糕。按两版默认堆叠上限 1、背包无空位、无其他模组拦截分析：

- 1.20.1 官方映射及字节码中，`AdvancementRewards.grant` 经 `Player.addItem` 调用 `Inventory.add`。创造模式下无法插入时清空余量并返回成功，不走掉落分支。Forge [1.20.1 分支的 Inventory 补丁](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.1/patches/minecraft/net/minecraft/world/entity/player/Inventory.java.patch)在该方法仅补充异常报告。未取得 47.2.0 的精确源码包。
- 本端 [MaidAchievements.award](../src/main/java/com/github/tartaricacid/touhoulittlemaid/init/MaidAchievements.java) 在 c0769f93 中先判断空位，满包时直接尝试掉落蛋糕。后续已移除空位预判，改由背包插入结果决定是否掉落，创造模式满包时不再掉落。生存模式满包时两端均尝试掉落。首次搭建祭坛的 P 点奖励走另一条路径，不受此判断影响。

本端已使用红色羊毛和四项挑战特殊边框。下方 cc58480e 的实体追踪表是历史值，当前 [CommonProxy](../src/main/java/com/github/tartaricacid/touhoulittlemaid/proxy/CommonProxy.java) 中女仆、坐垫追踪距离均为 160 格，弹幕为 96 格、更新间隔 10 tick。

## 成就与奖励复查（本端 47a6ea94）

对照[锁定上游](UPSTREAM.md)的生成 JSON、生成器调用链、战利品表和本端注册代码。以下为静态核查，未实测多人同步、背包溢出和客户端显示。

- **数量**：上游生成了 52 项，按目录分为基础 10、挑战 9、好感 8、女仆 25。本端 `MaidAchievements` 有 51 项，另有 `PowerAchievements` 两项。按名称比较，52 项都能对应，本端多一项 `maid_fishing_enchanted_book`。首次登录赠书和赠送智能石板的两份手写 JSON 单独计，不在上述 52 项中。
- **未生成的进度**：上游 `ChallengeAdvancement.generate` 只调用 `generateProtect` 和 `generateKill`。附魔书和前哨站驯服均写在未调用的 `generateOther` 中。两者都有语言键和事件触发代码，锁定版本的生成目录中均无对应 JSON。本端保留附魔书成就，未注册前哨站驯服。
- **条件**：46 项使用同名女仆事件。其余 6 项为制作御币（博丽或早苗任一配方）、制作坐垫、玩家击杀妖精、拾取手办、祭坛召唤箱和祭坛复活。抽查了任务、日程、无线 IO 和钓鱼路径。非待机任务、日程发生变化、有效无线传输尝试均有对应触发点。钓鱼事件的差异见[移植待办](PORTING_TODO.md#p3-成就复查本端-47a6ea94)。
- **奖励**：`craft_gohei`、`all_netherite_equipment`、`kill_100`、`kill_slime_300`、`maid_sit_joy` 各给 50 经验。`build_altar` 的战利品表抽取 5 次 P 点道具，`spawn_maid` 抽取 1 次蛋糕。本端首次解锁的配置数量均对应。
- **显示**：上游 4 个根节点、48 条父子关系，含 37 个普通、11 个目标和 4 个挑战框。本端共用一个成就页，全部独立解锁。1.7.10 的 `StatFileWriter` 会检查父成就是否已解锁，直接复制父子关系会改变解锁条件。
- **语言**：按标题和描述转换键名后，17 个语种中，12 个各有 106 个本端成就键，均只缺上游未生成的前哨站标题和描述。德语、巴西葡语各 1 键，拉丁语、葡萄牙葡语和土耳其语各 0 键，与上游相同。共有键中英文 28 处、简中 18 处文本不同，例如简中保护饰品描述从装备改为实际抵消伤害。西班牙语 `reborn_maid` 的末尾换行在本端写作字面量 `\n`。

## 全目录复查 cc58480e

本轮以本端 `cc58480e` 和 [锁定的 1.20 源码](UPSTREAM.md) 为基线。下表保留修复前的文件清点和专项静态核对结果。11 组差异的处理结果和待测项见 [移植待办](PORTING_TODO.md#p2p6-全目录复查本端-cc58480e)。

### 本轮修复与验证

- 三组改动均通过 JDK 25 构建。下表中追踪距离有差异的九种实体均已按上游折算值注册，弹幕更新间隔改为 10 tick，扫帚辅助座位和新增的坐垫转接实体均为 160 格。
- [召唤箱客户端回归](../scripts/maid-box-smoke.gradle) 在第二组改动后报告 PASS，覆盖开箱召唤、动画同步、32 帧渲染、新旧存档和清理掉落。退出保存阶段控制台出现 `Client Shutdown Thread` 异常提示，无完整堆栈，未验证退出后重开世界。
- [载具服务端回归](../scripts/vehicle-place-cancel-smoke.gradle) 通过 187 项断言，含原有 18 个放置场景和新增的原版船生存、创造、取消生成三例。验证了坐垫配置、消耗、重复交互和骑乘链写入。Et Futurum 新船换座与重载、Backhand 双手交互、GTNH 生存配方和多客户端距离仍待实测。

### 扫描范围

上游 `src/main` 有 3,537 个文件（含 1,488 个 Java 文件），另有 `src/generated/resources` 生成的 122 个 JSON。本端 `src/main` 有 2,600 个文件（含 828 个 Java 文件）。将上游生成资源映射到 `resources/` 后，按相对路径合并并比较原始字节的 SHA-256，共 4,873 条。608 条同路径同内容，778 条同路径不同内容，2,273 条只有上游路径，1,214 条只有本端路径。换行、重命名、拆分类、依赖替换和资源搬迁都会影响统计。未按文件数计算功能完成率。

| 专项 | 核对结果 | 边界 |
|---|---|---|
| 物品、方块、实体 | 上游 73 个物品中 60 个显式同名注册，13 个通过方块注册。16 个方块和 12 种实体均有同名注册 | 已区分野餐垫与野餐篮。辅助座位、女仆雪球和箭是本端额外实体 |
| 任务 | 上游 21 种内置任务，18 种有同名实现，弩、三叉戟、采蜜对应 `UnavailableTask` | 保留旧存档拾取任务。任务类存在不代表 AI 条件和执行时序完全一致 |
| 祭坛 | 43 个 ID、P 点消耗、材料个数均对应，逐位置列出 239 个材料映射。复活配方的胶片复制源不重复计入材料 | 旧版矿辞和现代标签的实际成员依整包而定。另有竹子、盾牌、木桶等既有替代 |
| 进度 | 52 个生成进度的文件名能对应 50 个 `MaidAchievements` 枚举项和 2 个 `PowerAchievements` 条目 | 本端另有附魔书成就，详见[成就与奖励复查](#成就与奖励复查本端-47a6ea94) |
| 棋局 | 上游 `data` 和本端 `assets` 中的三份残局文件移除整行注释后解析，五子棋、中国象棋、国际象棋各 5 条内容一致 | 只核对初始数据 |
| 语言 | 17 个语种均存在。简中和英文各 1,154 键。本端各语言与英文共有键的常用格式占位符数量检查未发现差异 | 未据此判定译文含义、参数顺序或界面宽度。旧版物品、方块、成就键需要改名 |
| 音频与贴图 | 上游 445 个 OGG 文件中 444 个可在本端找到同内容文件，例外是已替换的静音占位 `empty.ogg`。上游 `src/main/resources/assets` 下 628 个 PNG 中 581 个有同内容文件 | 比较跨路径字节内容。另 47 个 PNG 包含未移植模块和重新处理的图像，需结合加载入口判断 |

### 实体追踪注册值

上游取各实体 `clientTrackingRange` 的区块数乘 16，本端取 [CommonProxy.registerEntities](../src/main/java/com/github/tartaricacid/touhoulittlemaid/proxy/CommonProxy.java) 的格数。已核对 1.7.10 `EntityRegistry.tryTrackingEntity`、`EntityTracker.addEntityToTracker` 和 `EntityTrackerEntry`。后者按 X、Z 轴分别比较，还受服务器视距上限及玩家监听区块影响。下表未测量客户端实际显示距离。

| 实体 | 上游折算（格） | 本端（格） |
|---|---:|---:|
| 坐垫、活动座位 | 160 | 10 |
| 灭火剂 | 160 | 32 |
| 召唤箱、妖精 | 160 | 64 |
| 女仆、扫帚、墓碑 | 160 | 80 |
| 弹幕 | 96 | 64 |
| P 点 | 96 | 96 |
| 投掷 P 点、女仆鱼钩 | 64 | 64 |

弹幕更新间隔上游显式设为 10 tick，本端 1 tick。鱼钩和投掷 P 点分别为 5 和 10 tick，P 点为 20 tick，三者均与上游一致。扫帚辅助座位本端为 80 格，修改扫帚距离时要一起复核。

### 尚未覆盖的行为

此次全量范围是源文件和资源清点。对交互事件、配置、命令、掉落、饰品、实体、网络消息及界面入口做了专项比对，未逐方法证明等价。未运行 GTNH 实机、多客户端、系统输入法和真人听测。既有范围约定见 [移植计划](PLAN.md)，保留放弃的在线下载和游泳碰撞箱、暂停的性能优化及其他已注明降级。下文历史验收继续对应各自记录的构建。

## 2026-12-13 续查

本轮已实现 AUD-129–141；r5冻结生产SHA `2531AB5A29F6635F028D87FDC85236E33ABD68158153A1C6D1521F68975A7BFA` 的JDK25构建、结构 / 来源、Java17与Java25完整GTNH正式write/read及完整客户端visual/1自动验收均已通过。双版本专服各自核对220个运行副本、221个源输入及233个必需token；客户端核对243个运行JAR、19个marker和103张截图，runner和独立verifier均以0退出，AUD-136精确summary唯一，见 `TESTING.md` 第468–469、471–473节。103张新图实审已完成且无新增确认缺陷，系统IME及真人听测仍待完成，不据自动验收关闭总目标。旧失败与私有专项按第461、463–468节保留。性能优化继续按用户要求暂缓。

2026-12-12 收尾：AUD-93–100 历史固定生产 SHA `DF38BA768A76FC7EB4A462A77302F8937F9B7E650110A572292EF9B33ABF308B` 的 JDK 25 构建 / 结构、Java 17 / 25 专服 write / read 及完整客户端 visual 均通过；终态及实际截图审阅范围统一见 `TESTING.md` 第 426 节。此前版本阶段记录保留在下文，不用于替代最新输入的结果。
系统IME和真人听测仍开放；r5真实交互窗口已启动，后继成功取得窗口对象但激活 / 捕获失败，未发送游戏输入。Java所在会话实际已断开，默认音频设备失败 / Silent Mode且未取得真人听测反馈；已请用户重连会话并启用输出。不计系统IME成功或功能失败，当前阻塞及历史边界见 `TESTING.md` 第462、470–471、474–475节。大量同屏性能优化按用户要求暂缓，见第428节。
固定包通过后继续审计确认 AUD-101 照片运动 / 落距及石板角度、AUD-102 罗盘额外归属限制、
AUD-103 罗盘清除日程的重置规则；AUD-101 已修复并通过 JDK 25 构建和 Java 17 发布包七场景专项，
AUD-102 / 103 也已修复并通过两项独立负基线、42 场景 / 633 项检查及共享回归。续查另确认 AUD-104 装瓶末瓶绕过原生恢复 / 销毁、
AUD-105 内置祭坛复活误读死亡根身份；AUD-104 已通过 JDK 25 构建及 Java 17 发布八场景专项，
AUD-105 及其复核发现的 AUD-112 胶片 / 祭坛根名称误读均已取得旧发布包精确负基线，
共享附加读取修复已通过 JDK 25 完整构建和 Java 17 发布包两场景 / 130 项检查；
原生完成链续查确认 AUD-106 驯服末件 / 事件时序、AUD-107 金苹果余栈 / 创造恢复、
AUD-108 背包装备主动绕过原生恢复；AUD-106 已修复并通过两项原生专项，
AUD-108 已修复并通过完整构建和原生联合专项；AUD-107 也已完成两个独立旧包负基线，
修复及正式接线通过完整构建、Java17发布包14场景 / 250项检查；
用餐续查的 AUD-109 自主进食余栈事件与 AUD-110 家园普通餐额外回血已修复，
同冻结发布包80场景 / 3,210项检查及正式接线完整构建通过；AUD-111、113–119已分别完成修复及专项，
120装备事件也已修复并通过专项 / 既有回归；121–126、128已完成修复及独立专项；
127及129–135、138–141已随r5完成Java17、Java25正式完整write/read与完整客户端自动回归；136已在最终冻结包客户端通过精确summary核验；103张新截图实审已完成且无新增确认缺陷，独立人工门槛仍待完成；
不能据 AUD-93–100 的包验收宣称全部已知差异关闭。

第十三、十四轮确认的 AUD-61–68 已逐片修复并完成对应构建 / 专项。
第十五轮发现的 P 点独立计时、刷怪蛋实体碰撞面和载具命名牌入口（AUD-69–71）均已修复并通过专项。
续查确认的扫帚换乘、投掷 P 点取消生成消费及载具放置取消生成消费（AUD-72–74）也已修复并通过专项；后续固定发布包整包证据见第 416、426 节。

历史 AUD-93–100 固定生产包 SHA-256 为 `DF38BA768A76FC7EB4A462A77302F8937F9B7E650110A572292EF9B33ABF308B`；JDK 25 完整构建 / 包结构及同 SHA 的 Java 17、Java 25 专服 write / read 均通过。完整 GTNH 客户端 `visual-1-20261212-004351-320` 也已通过，runner 以 0 退出；独立 verifier 核对 243 个运行 JAR、19 个必需 marker 和 103 张截图。该终态对应 DF38 输入，不借用旧 SHA 结果；第 426 节记录运行证据及实际截图审阅范围。

第十二轮在第十一轮修复期间续查网络 / 库存，新增 AUD-59–60：黑名单遗漏手部 / 炉输入，
以及护甲槽拒绝原生头部装备和 Forge hook。两项已修复；AUD-60 也已补齐后续发现的原生热键入口。
完整构建与已测边界见 `TESTING.md` 第 379–380 节。

第十一轮以 `60f0f52` 为本端基线，对照同一锁定上游，新增 AUD-54–58 五项源码确认的差异：
GUI 持续期 Brain 未暂停、庭灯降容量后拆放截断储量、雕像中心偏移、雕像相对四向旋转及扫帚名称显示。
逐片修复及专项状态见本文第十一轮和 `PORTING_TODO.md`，不将初审结论当作新实现已验证。
此前 AUD-01–53 的修复及验收记录继续有效，不代表本轮新发现已完成。

第十轮以 `a17487c` 为本端基线，继续对照同一锁定上游，确认 AUD-48–52 五项未对齐行为：
物品多层渲染 / 染色、睡眠开页限制、开页清路径、坐垫物品名称及坐垫显示器。
AUD-48–52 已全部实现并通过对应专项和完整构建，详见本文末节及 `TESTING.md` 第 368–372 节。
固定包专用服验收另发现 AUD-53：炉背包同步调用客户端专用原版方法，已修复并完成固定发布包重验。

第九轮接续 `133a1ea` 的检查结果，处理 AUD-44–47：御币 / 女仆信标攻速、女仆基础旋转、
零食柜遮挡及容器声音。四项均已修复，构建和原生专项见 `TESTING.md` 第 364–366 节。
当前状态与双端依据见本文末节；不将检查结论当作实现验证。

第八轮以 `604ce97` 为源码基线，新增 AUD-41–43 三项差异；三项均已修复并通过第 355–357 节构建及原生专项，见对应章节。
第七轮的既有修复及验收进度继续保留于对应章节；本轮条目不替代其状态。

第七轮以 `4da67bc` 为记录基线，AUD-34–40 的七项差异及逐片修复状态见本文末节。
AUD-34–40 七项已全部修复，构建与原生 / Angelica 专项见 `TESTING.md` 第 350–354 节。
初审为静态源码 / 原生调用链审计；后续实现的构建和专项结果分别追加，不以初审代替验收。
第六轮以 `4ecc4d0` 为初审基线，新增 AUD-29–33 五项差异。
AUD-29–33 已全部修复、逐片通过完整构建及各自原生专项，见 `TESTING.md` 第 343–347 节。
生产提交 `c222058` 的干净标准构建与发布 JAR 归档检查通过，产物和 SHA-256 见第 348 节。
既有 AUD-01–28 已修复，第五轮两个切片的完整构建、16 个野餐放置场景及 216 项妖精战斗检查通过。
第三轮的 657 项专项证据保留在 `TESTING.md` 第 331–336 节，第四轮 532 项见第 337–339 节，
第五轮见第 340–341 节；不据此声明全系统等价。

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

本节保留初审口径；最新固定生产包的 Java 17 完整 GTNH 运行证据已补齐，见本文末尾收尾记录。

- 明确放弃 / 排除：在线资源包目录与下载、缩小游泳碰撞箱、LLM / TTS / STT、
  将棋、弩 / 三叉戟 / 采蜜、自定义弹幕脚本及缺失现代模组集成。它们不计入上述九项新增缺陷。
- 平台适配：现代 Brain / 网络 / 状态 / 字体 / 进度、Curios / JEI 等分别由本端实现、
  BaublesExpanded / NEI / Waila 等接管；原有钓鱼、JS 沙箱、食用钩子及第三方路径语义边界保留。
- 四项容易误判为缺失的能力已单独复查：玩家食物只经本端 `IMaidMeal` 专用入口执行，
  不通用调用要求 `EntityPlayer` 的任意模组 Hook；流体容器使用 1.7.10 的
  `FluidContainerRegistry` / `IFluidContainerItem`；女仆库存使用本端
  `MaidInventory` / `WirelessMaidInventory`，不伪造现代 `IItemHandler` Capability；
  第三方路径类型依赖 1.7.10 方块属性和碰撞适配，未知现代 Hook 仍按具体方块单列。
  这些是运行时契约边界，不是待补的现代 API 移植项。
- 语言资源已单独核对：本端女仆域提供 17 份 `.lang`，上游 JSON 已按 Forge 1.7.10
  语言加载格式转换。`advancements.*` → `achievement.*`、现代专用界面键和范围外功能键
  会造成逐键清单不同，不能按原始键数判定缺失；非英语文件的缺译按 `en_US` 回退。
- 仍需验证 / 优化：大量活动女仆同屏的 FPS / tick、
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

## 第三轮续查（2026-12-07，4f4685c）

本轮从干净本端 `4f4685c` 对照只读上游 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，
本地参考 HEAD 与锁定值一致。复核注册清单，以及物品 / 方块、实体交互和客户端渲染的部分生产调用链。
初审阶段没有更新 `ref/`、修改生产代码或重跑既有游戏专项；以下缺陷描述和行号保留初审快照，
各项后附后续生产修复与原生专项结果。`ref/` 全程只读。
前两轮修复、`0b98ae5` 棋盘终局提示和 `4f4685c` 女仆红色覆盖仍保留各自原有验证边界。

### 当前状态

- 静态注册清单覆盖上游 73 个物品 ID、16 个方块 ID；这些数量只说明注册覆盖，不代表行为等价。
- 新增确认 7 项：3 项中严重度、4 项低严重度。P 编号表示移植阶段，与严重度分开。
- 既定在线下载、游泳碰撞箱、LLM / TTS / STT、将棋、现代专用任务及模组集成排除不变。
- 性能、当前产物的新增功能完整 GTNH / Java 17 回归、系统 IME 和真人听测仍按 canonical backlog 跟踪。

| 条目 | 差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-16 | 河童罗盘缺少日程点回退，部分记录重写时保留旧点 | 中 | P2 / P3 | 已修复；TESTING 第 333 节 |
| AUD-17 | 零食柜没有比较器库存信号 | 中 | P2 | 已修复；TESTING 第 334 节 |
| AUD-18 | 妖精隐身后身体仍完整显示 | 中 | P5 | 已修复；TESTING 第 335 节 |
| AUD-19 | 妖精没有受击 / 死亡红色覆盖 | 低 | P5 | 已修复；TESTING 第 335 节 |
| AUD-20 | 非主人交互可消耗小麦并使女仆进入求爱状态 | 低 | P3 | 已修复；TESTING 第 332 节 |
| AUD-21 | 未驯服女仆可被玩家套绳 | 低 | P3 | 已修复；TESTING 第 332 节 |
| AUD-22 | 墓碑缺少本地化“女仆之墓”标题行 | 低 | P5 | 已修复；TESTING 第 331 / 335 节 |

### AUD-16：河童罗盘没有上游的缺点回退

- L `item/ItemKappaCompass.java:47–54` 只取精确键，`:185–191` 只向女仆写入存在的点。
  U 同类 `:43–59` 按请求点 → IDLE → WORK 回退，`:109–122` 将回退结果写入三种日程点。
- 实际入口为 L `entity/passive/MaidInteraction.java:28–45` 的主人手持物回调。
  用仅记录新 WORK / IDLE 的罗盘重写已有三点女仆时，本端保留旧 REST；上游 REST 更新到新 IDLE。
  仅记录新 WORK 时，本端也会保留旧 IDLE。没有 REST 的存档在
  L `entity/passive/EntityMaid.java:1028–1035` 又直接回退 WORK，不能补偿上游的 IDLE 优先级。
- 这是活动中心选择差异，不属于已声明的 Activity 字符串 / 数字维度降级。
  后续修复需保留原始记录计数：L `getRecordCount:70–77` 复用 `getPoint`，
  不能直接增加回退后把单点罗盘算作已记录三点。

已拆分原始记录读取与活动点回退，计数只读取实际存在的合法 int[] 点位；物品查询、tooltip 和
写入共用上游回退。57 项真实服务端放点 / 交互 / 家园中心断言及完整构建通过第 333 节。

### AUD-17：零食柜没有比较器库存输出

- U `block/BlockSnackCabinet.java:123–129` 启用模拟输出，并按容器填充程度计算强度。
  L 同类 `:32` 直接继承 `BlockContainer`，全类没有对应覆写，也没有其它生产代码接管比较器。
  实际注册在 L `block/ModBlocks.java:64,81,105`，正常 GUI 库存为 27 格。
- 触发：在柜后放置比较器，向柜内放入 / 取出物品。本端不提供随库存变化的信号；上游非空库存输出 1–15。
- 目标已有等价 API：`build/rfg/minecraft-src/java/net/minecraft/block/BlockChest.java:551–562`
  使用 `hasComparatorInputOverride`、`getComparatorInputOverride` 和 `Container.calcRedstoneFromInventory`；
  `Block.java:1437–1448` 默认返回 false / 0。不是目标平台缺少比较器功能。

已使用上述原生覆写和 `Container.calcRedstoneFromInventory`，缺失库存安全返回 0。
真实原生比较器在 setter、原地修改 + markDirty、提取后自动刷新，51 项断言及完整构建通过第 334 节。

### AUD-18：妖精隐身后仍绘制身体

- L `client/renderer/entity/RenderEntityFairy.java:23–76` 直接继承 `Render`，没有隐身判断；
  `:64` 无条件绘制，`client/model/bedrock/StaticGeoModelRenderer.java:80–82` 将颜色设为白色、不透明。
  L `client/ClientProxy.java:408` 确认这是妖精的实际注册渲染器。
- U `client/renderer/entity/EntityFairyRenderer.java:17`、`NewEntityFairyRenderer.java:16`、
  `EntityBabyFairyRenderer.java:16` 都继承 `MobRenderer`，由原生 `LivingEntityRenderer`
  根据隐身 / 本地可见性选择身体渲染类型。已核对本地官方 1.20.1 客户端 JAR 和 mappings 的
  `isBodyVisible` / `getRenderType` 路径。
- 正常触发可用喷溅隐身药水命中妖精；目标 `EntityPotion.java:141` 添加效果，
  `EntityLivingBase.java:619` 将隐身药水写为原生隐身标志。本端妖精没有豁免此效果。
  影响旧、新成年及新幼年三种外观；本项只确认身体显现，不扩大到名称、影子或现代轮廓功能。
  AUD-14 的女仆修复不经过这个独立渲染器。

已使用目标原生 `isInvisibleToPlayer` 判断身体可见性：完全不可见直接返回，本地可见隐身为
0.15 alpha，并关闭深度写入。静态网格新增保留当前颜色的带骨骼变换重载；四种实际外观、
不可见受击 / 死亡和局部透明像素验证通过，见第 335 节。

### AUD-19：妖精缺少受击和死亡红色覆盖

- L `client/renderer/entity/RenderEntityFairy.java:41–72` 不读取 `hurtTime` / `deathTime`，
  直接绘制静态网格，也没有使用女仆的 `MaidHurtOverlay` 或其它覆盖层。
- U 上述三类共用原生 `LivingEntityRenderer#getOverlayCoords`；本地官方字节码确认
  `hurtTime > 0 || deathTime > 0` 会选用红色覆盖。正常攻击 / 杀死妖精即可进入该状态。
- `4f4685c` 仅补齐女仆身体及功能背包，AUD-12 / 13 仅处理妖精属性和尺寸，均未覆盖此项。
  本项和 AUD-18 共用渲染器，但触发与验收独立；未据静态审查声明具体像素已实测。

已复用 `MaidHurtOverlay`，受击 / 死亡按上游红色权重混色，恢复后撤去覆盖，透明孔和本地可见
隐身 alpha 均保留。实际注册渲染器、四种外观、隔离平面像素及 GL 状态检查通过，见第 335 节；
连同墓碑共 415 项客户端断言和 17 张截图，夹具退出正常。

### AUD-20：女仆继承了普通动物的小麦求爱交互

- L `entity/passive/EntityMaid.java:145` 继承 `EntityTameable`，`:2842–2843` 将默认交互交给
  `MaidInteraction`，其 `:117` 对未被驯服分支处理的非主人交互调用 `super.interact`。
  本端没有覆写 `isBreedingItem`；U `entity/passive/EntityMaid.java:1833–1834` 明确 `isFood=false`。
- 目标 `EntityAnimal.java:358–393` 默认接受小麦，年龄为 0 且未在求爱时减去生存玩家的一份物品，
  然后设置 `inLove=600`。因此默认配置下，真人玩家可对野生或其他玩家的成年女仆触发该原生分支。
  正常主人交互先进入女仆 GUI，不使用这个回退分支。
- 本端 `EntityMaid.java:2880–2881` 的 `createChild` 还返回新女仆，而上游 `:1828–1829` 返回 null；
  但本轮未发现注册配偶 AI，不能据此宣称能自然繁殖。确认范围是错误扣小麦及进入求爱状态。

已覆写 `isBreedingItem=false` 与 `createChild=null`，不影响普通食物 / 驯服 / GUI 交互。
真实玩家生存 / 创造、野生 / 他人 / 主人六组小麦和普通牛对照通过，见第 332 节。

### AUD-21：未驯服女仆可被玩家套绳

- L `EntityMaid` 未覆写 `allowLeashing`；目标 `EntityLiving.java:1130–1158` 的 final `interactFirst`
  先处理拴绳，再进入女仆自定义交互。`:1141–1147` 允许未驯服 `EntityTameable` 被套绳，
  `:1211–1213` 默认只排除已拴绳和 `IMob`。
- U `entity/passive/EntityMaid.java:1838–1839` 要求 `isOwnedBy(player)`，未驯服女仆不满足此条件。
  本端正常玩家手持拴绳右击未驯服女仆即会绑定并消耗物品。
- 已驯服女仆仍受目标原生 `EntityLiving.java:1150–1155` 的主人 UUID 校验保护；
  本项不表述为其他玩家可牵走已有主女仆。文档没有将野生女仆拴绳列为刻意保留的差异。

已在 `allowLeashing` 增加 `isTamed()` 条件；目标 API 没有玩家参数，具体主人检查继续交给
原生 final `interactFirst`，不改变前置解绳分支。完整构建、归属 / 创造 / 解绳及旧野生绳解除通过第 332 节。

### AUD-22：墓碑缺少标题行

- L `client/renderer/entity/RenderEntityTombstone.java:68–70` 只绘制一行金色女仆名。
  U `client/renderer/entity/EntityTombstoneRenderer.java:53–55` 在女仆名之外另绘制
  金色带下划线的本地化 `entity.touhou_little_maid.tombstone.display` 标题。
- 本端中英语言表已有该键，分别为“女仆之墓” / “Maid's Grave”，没有其它渲染入口补齐。
  显示有名墓碑即可触发，属于低优先级信息 / 样式差异，不影响墓碑库存或取回。

修复补齐标题与姓名两行，使用上游 1.6 / 1.85 格高度。目标原生 `Render#func_147906_a`
还会加上 `entity.height + 0.5`，调用前抵消该偏移；保留原生字体 / 名称绘制和 64 格距离门。
标准完整构建通过，见 `TESTING.md` 第 331 节。第 335 节补充中文 / 英文实际生产渲染，
与空名称基线比较确认文字可见；两张截图已人工复核姓名、金色带下划线标题和相对高度。

### 本轮清点与验证

同第一个审计的统计口径（Java / JSON 去 BOM、统一 CRLF / LF）：

| 类型 | 上游 | 本端 | 同路径 | 同路径一致 | 同路径有差异 | 仅上游路径 | 仅本端路径 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Java | 1488 | 801 | 276 | 1 | 275 | 1212 | 525 |
| JSON | 848 | 624 | 581 | 520 | 61 | 267 | 43 |

清点产物 `_work/upstream-status-20261207/inventory.json`。路径差异不等于功能缺失，仍按改写 / 合并的
Brain、GUI、Gecko、语言及配方处理；不计算未经定义的“功能完成百分比”。

Temurin JDK `25.0.5.1+2` 标准 `gradlew.bat build` 通过：`BUILD SUCCESSFUL in 2m 14s`，
30 项任务（16 执行、14 up-to-date），配置缓存成功保存，Spotless / Checkstyle 通过。
日志 `_work/upstream-status-20261207/build.log`，详见 `TESTING.md` 第 330 节。
`test` 为 `NO-SOURCE`；API JAR 降级仍有既有项目实现类查找 ERROR，未导致构建失败。
上述为初审构建记录；随后七项修复与新增原生游戏专项通过，见第 331–335 节。
本轮未验证 API JAR 的外部消费、当前新增功能完整 GTNH / Java 17、系统 IME 或真人听测。

第三轮修复在生产提交 `33811f4` 收尾，七项全部完成。干净提交的标准完整构建通过（2 分 2 秒），
正式产物 `build/libs/touhou_little_maid-33811f4.jar` 的归档、测试文件排除及多版本字节码检查通过。
最终四个专项共 657 项检查通过，产物校验值与具体证据见 `TESTING.md` 第 336 节。
既有独立验收缺口与范围排除继续保留，不扩展为整个移植项目完成证明。

## 第四轮续查（2026-12-07，fbf4d73）

基线为干净本端 `fbf4d73`，只读上游仍为
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`；本轮没有更新 `ref/`。
重点检查模型切换器红石、GUI 骑乘开关及女仆基础 tick，不重复计入 AUD-01–22。

| 条目 | 差异 | 阶段 | 状态 |
|---|---|---|---|
| AUD-23 | 切换器全六侧统一前进，缺少右侧后退及女仆未加载时的索引推进 | P2 / P4 | 已修复；TESTING.md 第 339 节 |
| AUD-24 | GUI 关闭可骑乘没有立即下车 | P3 / P4 | 已修复；TESTING.md 第 338 节 |
| AUD-25 | 缺少受伤后的被动随机回血 | P3 | 已修复；TESTING.md 第 337 节 |

### AUD-23：模型切换器丢失左右红石输入语义

- U `block/BlockModelSwitcher.java:73–102,127–145` 只接收朝向的左右两侧；
  左侧输入前进一项，右侧后退一项，同时输入时左侧优先。持续通电只在上升沿切换。
  先更新索引，再查找绑定女仆；绑定实体暂未加载不阻止索引推进。
- L 同类 `:117–135` 使用 `World.isBlockIndirectlyGettingPowered` 接收全部六侧，
  并统一调用 `cycleSkin`；`tileentity/TileEntityModelSwitcher.java:132–164`
  的 `applyPreset(true)` 只前进，且先查找女仆，找不到就不更新索引。
- 三个预设当前索引为 1 时，右侧脉冲应选 0，本端却选 2；前后和上下输入也会意外切换。
  本端 `Block.canConnectRedstone` 没有覆写，红石线也没有上游的左右连接端口。
- 目标 `World.java:3765–3777` 提供逐侧 `getIndirectPowerLevelTo`；
  `Block.java:2060–2078` 的红石连接 hook 使用水平序号 `0=N,1=E,2=S,3=W,-1=UP`，
  与 `ForgeDirection` 的六侧序号不同，须分别转换。
- 普通右键直接切换、潜行空手编辑已在 `PLAN.md` / `PORTING_TODO.md` 记录，
  本片保留这项既有交互，不将其另计为新缺陷。

已按现有放置 metadata 映射四个水平朝向，只取左右相邻面的原生信号，
红石线连接 hook 使用其独立水平序号。共享上升沿左优先，索引先更新再应用；
索引变化同时递增现有草稿版本，过时 GUI 仍由既有提交保护拒绝。
四朝向真实玩家放置、原生红石块通知 / 接线及女仆状态共 318 项检查和完整构建通过，
见 `TESTING.md` 第 339 节。原有普通右键切换交互继续保留。

### AUD-24：关闭可骑乘后已有乘骑仍然保留

- U `network/message/MaidConfigMessage.java:66–71,89–94` 在可骑乘由开变关时立即
  `stopRiding`，仅保留娱乐用 `EntitySit` 与空中扫帚。
- L `gui/AbstractMaidContainerGui.java:259–270,483–484` 正常按钮可发送该设置，
  `network/MaidConfigMessageHandler.java:36–43` 只调用 `setFlags`；
  L `EntityMaid.java:959–967` 只更新位，没有下车处理。
  `EntityAIMaidFollowOwnerVehicle` 又以 `isRideable` 为入口条件，不能补偿这次关闭。
- 因此女仆已经乘船、坐垫或落地扫帚时关闭开关，仍留在原载具。
  本端扫帚通过 `EntityBroomSeat` 承载女仆，空中例外需要查询其 `getBroom().onGround`。
- 目标 `EntityMaid#dismountByOwner` 已适配下车的 60 tick 登乘冷却；
  本地官方 1.20.1 字节码确认 `Entity#removePassenger` 设置 `boardingCooldown=60`，
  本片复用该原生语义，不能仅清空乘骑字段。

已在真实服务端消息处理的开关变更处调用现有下车 / 冷却入口，保留权限和距离校验。
`EntitySit`、直接空中扫帚及空中扫帚的独立乘客座位均识别；
重复关闭请求和客户端预测不额外下车，也不续期冷却。
完整构建及真实消息队列的 9 场景 / 103 项专用服检查通过，见 `TESTING.md` 第 338 节。
精简实例没有加载 Et Futurum，该可选第二座分支不计入通过范围。

### AUD-25：女仆没有受伤后的被动随机回血

- U `entity/passive/EntityMaid.java:563–580,1250–1254` 每次基础 tick 检查受伤状态，
  当 `random.nextFloat() < 0.0025` 时回复 1 点，并抽取 7–9 个回复粒子；粒子 helper 仅在客户端绘制。
- L `EntityMaid` 此前只有食物、药水和睡床等主动回血来源；没有该基础 tick 回调，
  原生 `EntityAnimal` / `EntityTameable` 继承链也不提供通用随机回血。
- 已在原生 `onEntityUpdate` 的父类调用后补齐，保留双端随机判定、严格 double 阈值，
  不增加驯服、NoAI、坐睡、日程或 `naturalRegeneration` 限制。
  治疗复用目标 `EntityLivingBase.java:795–805` 的 `heal`，保留 Forge 治疗事件、生命上限及死亡不复活。
  7–9 个粒子复用既有客户端 helper，不新增服务端粒子包。
  完整构建及 19 场景 / 111 项专用服检查通过，见 `TESTING.md` 第 337 节。
  本片未新跑客户端画面，沿用本端 `mobSpell` 分布，不声明现代粒子运动轨迹等价。

本轮三项均已完成，逐片完整构建和三个专项合计 532 项原生检查通过。
未新增依赖或导入资产；锁定上游保持只读。全量 GTNH / Java 17、新客户端粒子画面、
Et Futurum 可选双座分支及原有独立验收缺口不由上述精简专项覆盖。

## 第五轮续查（2026-12-07，2be4ac2）

基线为干净本端 `2be4ac2`，只读上游仍为 `8a3ac5e9`，没有更新参考代码。
并行复核实体核心行为、物品 / 方块放置和 GUI / 网络正常调用链；既有 AUD-01–25 不重复计数。
配置、模型 / 音效选择、命名牌、仆人铃、无线 IO 草稿、切换器版本保护、狐卷轴、
庭灯、任务配置和扫帚入口没有确认新增缺陷。本端家园日程由 `updateHomeRestriction`、
`MaidBrain#updateHomeScheduleWalk` 和 `EntityAIMaidReturnHome` 完成导航，
不能仅因消息 handler 没有现代 Brain 调用就推断缺失。
这部分为重点静态复核，未新验实际 socket / GUI 运输，也未穷尽全部消息。

### AUD-26：野餐篮忽略点击面和中心支撑

- P2。U `item/ItemPicnicBasket.java:34` 继承原生 `BlockItem`，沿原生 `BlockPlaceContext`
  在点击格不可替换时按点击面偏移；U `block/BlockPicnicMat.java:172–181` 检查 5×5 足迹，
  `:212–214` 要求中心下方为坚固上表面。现代原生入口同时检查中心放置碰撞。
- L `item/ItemPicnicBasket.java:108–115` 原本在不可替换格上固定 `y++`，
  `block/BlockPicnicMat.java:202–216` 只检查足迹可替换，没有中心支撑、编辑权限或实体碰撞检查。
  正常点击墙侧会错放到墙顶，点击底面会放到上方，直接点击无支撑可替换格也能放置。
  第 273 节既有专项只覆盖顶面、食物守恒及放置取消，没有验证上述语义。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/item/ItemBlock.java:57–134`、
  `World.java:3645–3650`、`Block.java:1021–1048` 和 `EntityPlayer.java:2223–2225`
  提供逐侧解析、编辑、中心碰撞与 `canPlaceBlockAt` 入口。
  Forge `ForgeHooks#onPlaceItemIntoWorld` 继续负责 25 格快照 / 取消回滚，
  `ItemInWorldManager` 负责创造模式数量恢复，无需替换正常玩家放置链。

已改用点击面偏移、原位替换和目标原生放置检查；中心支撑使用 `World#isSideSolid(UP)`，
不额外要求边缘 24 格全部有支撑。真实玩家入口的 16 场景和完整构建通过，
六面、替换格、上下半砖、编辑 / 碰撞及既有食物守恒和取消回归见 `TESTING.md` 第 340 节。

### AUD-27：妖精缺少上游标签目标

- P3。U `entity/monster/EntityFairy.java:97–98` 在玩家目标之外注册优先级 3 的
  `FairyNearestAttackableTargetGoal`；该类 `:20–54` 每次 1/5 随机检查，按 follow-range、
  ±4 格高度和原生战斗目标条件搜索最近的标签实体。
  U `datagen/tag/TagEntity.java:64–70` 的默认标签包括铁傀儡和六个可选模组实体 ID。
- L `entity/monster/EntityFairy.java:53–54` 只注册玩家目标，正常世界中的铁傀儡不会被主动选为目标。
  `PORTING_TODO.md` 的既有手册复核仅把文字改成当时实际行为，没有将此功能排除或完成。
- 目标原生 `EntityAINearestAttackableTarget.java:25–35,60–87` 已提供实体筛选器、
  随机检查间隔和实际目标设置。本片复用该目标任务，玩家保持优先级 1，标签替代任务为 3；
  目标 ID 复用既有注册名归一化，目标范围额外保留上游的球形 follow-range 和队伍保护。
  1.7.10 没有现代服务端数据包实体标签，使用 `general.fairyAttackTargets` 列表替代，
  默认原版 ID 映射为 `VillagerGolem`，六个可选 ID 无对应实体时不匹配，不添加模组依赖。

### AUD-28：妖精射程、蓄力及距离系数偏离上游

- P3。U `entity/monster/EntityFairy.java:91` 给 `FairyAttackGoal` 的距离为 6；
  U `entity/ai/goal/FairyAttackGoal.java:53–70` 在严格 `<6` 格时累计充能，`>20` 后开火，
  距离系数为 `1-distance/6`，已选中的近距离目标不会另被视线条件阻止充能。
  U `EntityFairy.java:145–156` 显式给弹幕 `inaccuracy=0.2`。
- L `EntityFairy.java:75–89` 原本在 `<=10` 格且可见时累计，每 20 tick 发射，
  使用 `1-distance/10` 及默认 `EntityDanmaku#fire` 重载的 `inaccuracy=0.1`；
  `:200` 的飞行接近又停在约 8 格。差异影响正常战斗触发距离、首发 / 连发时机和弹幕参数。
- 本片恢复上游距离、蓄力和发射参数；飞行接近阈值同步到 6 格，避免只缩射程后自然实体停在射程外。
  保留已声明的 1.7.10 转向飞行适配，不声称现代 FlyingPathNavigation 的路径或轨迹完全等价。

AUD-27 / 28 已完成，完整构建和 216 项原生专用服检查通过，见 `TESTING.md` 第 341 节。
默认 / 自定义 / 空目标列表、视线及球形距离筛选、玩家优先、精确充能和真实弹幕伤害 / 速度通过；
普通生产实体自然 tick 中先选铁傀儡、切玩家、释放创造玩家，再逐 tick 验证首发，
最后从 10 格外自行靠近进入射程并开火。配置列表同时进入 Cloth 杂项页，中英手册同步默认目标说明。
夹具固定随机数覆盖瞄准支，没有把扇形或随机误差分布列为本次新验结果；
精简 JDK 25、配置界面未新截图及 Java 17 完整包边界见对应测试记录。

## 第六轮续查（2026-12-07，4ecc4d0）

本端基线 `4ecc4d0b9f00769fb5e75fd1ba31c5138b28ceba`，工作区初始干净；
只读 `ref/upstream-1.20` 的实际 HEAD 仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。
本轮重点抽查实体 / AI、方块碰撞与落地、客户端渲染与位置同步，以及配置 / 网络入口。
下表不重复 AUD-01–28，不重新纳入已经放弃或明确列为平台边界的功能。
严重度与 P0–P6 移植阶段分列；本节行号对应检查时的源码。

| 条目 | 差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-29 | 床、棋盘和稻草人碰撞形状沿用初始或上次查询的 bounds | 中 | P2 / P3 | 已修复；TESTING 第 343 节 |
| AUD-30 | 女仆牵引绳状态同步正常，但没有绘制绳索 | 低 | P5 | 已修复；TESTING 第 347 节 |
| AUD-31 | 坐垫下落后客户端实际位置不更新 | 中 | P3 / P5 | 已修复；TESTING 第 346 节 |
| AUD-32 | 女仆床缺少减半落距和反弹 | 中 | P2 | 已修复；TESTING 第 344 节 |
| AUD-33 | 攀爬后缺少 30 tick 防摔窗口 | 中 | P3 | 已修复；TESTING 第 345 节 |

### AUD-29：多个方块的碰撞入口没有刷新形状

- L `block/BlockMaidBed.java:73–74`、`BlockGomoku.java:70–71`、
  `BlockCChess.java:61–62`、`BlockWChess.java:61–62` 和 `BlockScarecrow.java:113–123`
  只有 `setBlockBoundsBasedOnState`，构造器及注册阶段没有设置初始 bounds，
  也没有覆写原生碰撞入口按当前方块刷新。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/block/Block.java:449–455` 初始化为完整立方体；
  `World.java:1590–1619` 的碰撞扫描直接调用 `Block.java:661–677`，
  后者直接读取共享 `min/max`，不会自动调用上述状态 setter。
- U 床 `block/BlockMaidBed.java:61,69–70` 的形状高度为 9/16；
  `BlockCChess.java:60` / `BlockWChess.java:60` 为 2/16；
  `BlockGomoku.java:69–81,420` 和 `BlockScarecrow.java:35–45,124` 按部件 / 半体与朝向返回形状。
- 正常专用服首次放置 / 加载后的碰撞可以使用完整立方体，使床和棋盘过度阻挡生物；
  后续射线等入口偶然刷新后结果又会变化。稻草人的共享 bounds 还可能来自先前查询的另一半。
  AUD-09 已修复庭灯的同类问题，未覆盖本项五类；初审没有新跑碰撞专项。

2026-12-08 修复：床和两种象棋返回独立的薄 AABB；五子棋按部件与朝向轴恢复上游边角及棋盒，
稻草人恢复三层下半和四朝向偏心上半。复合形状用原生多盒列表和逐面射线适配，
不将盒间内部接缝作为可选择表面，选择外框使用联合包围盒。完整构建和 584 项原生检查通过，
包括真实 World 碰撞扫描、移动 / 站立、四朝向 / 两半交叉查询及世界射线，见 `TESTING.md` 第 343 节。

### AUD-30：女仆牵引绳没有绘制

- L `client/ClientProxy.java:384–385` 注册生产渲染器 `RenderMaid`；
  `client/renderer/entity/RenderMaid.java:67,92–106` 继承 `RendererLivingEntity` 并自行绘制身体、名称和气泡，
  没有画绳调用。目标原生画绳逻辑在 `RenderLiving.java:34–37,45–49`，该继承 / 调用链无法进入。
- U `geckolib3/geo/GeoReplacedEntityRenderer.java:139–144` 在真实 Gecko 绘制入口检查
  `getLeashHolder()` 并显式 `renderLeash`；传统模型的 `EntityMaidRenderer` 继承 `MobRenderer`。
- 本端 `entity/passive/EntityMaid.java:2907–2910` 已允许已驯服女仆拴绳；目标
  `EntityLiving.java:1130–1152,1232–1239` 完成主人检查、绑定、扣除及同步，
  `NetHandlerPlayClient.java:945` 应用客户端绳索持有者。因此主人用绳牵引或绑到栅栏时，
  牵引仍生效，但女仆至主人 / 绳结的绳索不显示。
- 本项与 AUD-21 的野生女仆绑定权限不同；未新增客户端像素复现。

修复：保留 RenderMaid 现有继承与重载，通过局部适配器调用目标原生 RenderLiving 的绳索几何。
身体隐身不隐藏绳索，RenderMaidEvent 取消仍提前返回；保存并恢复原生画绳改变的 GL 状态。
完整构建和 129 项生产渲染器 framebuffer 检查通过，五张截图已实际查看，覆盖玩家 / 绳结端点、
partialTicks 插值、隐身、解绑、事件取消及 GL 状态，见 `TESTING.md` 第 347 节。

### AUD-31：坐垫下落后客户端位置持续失步

- L `entity/item/EntityChair.java:76–89` 的客户端 tick 在父类调用后提前返回，只有服务端施加重力、移动；
  `:176–177` 将 `setPositionAndRotation2` 覆写为空实现。父类 `AbstractEntityFromItem.java:14`
  仅继承原生 `Entity`，没有客户端移动 / 插值补偿。
- `proxy/CommonProxy.java:270` 正常注册每 tick 位置更新、不发送速度；目标原生
  `EntityTrackerEntry.java:170–210` 发送 S14 / S18，`NetHandlerPlayClient.java:546–560,580–594`
  收包后更新 `serverPos` 并调用上述空方法。原生 `Entity.java:1937–1940` 本应应用坐标；
  `RenderManager.java:263–265` 使用实际 `pos` 插值，不读取 `serverPos`。未找到额外客户端坐标补偿入口。
- U `entity/item/EntityChair.java:40` → `AbstractEntityFromItem.java:19` → `LivingEntity`，
  没有屏蔽原生移动 / 插值；`network/message/ChairModelMessage.java:67–70` 正常应用重力开关。
- 正常移除有重力坐垫的支撑，或将空中无重力模型切换为有重力模型后，服务端坐垫下落，
  客户端模型和射线碰撞箱仍留在旧位置，后续相对 / 绝对位置包均无法纠正。
  重新追踪实体或重进世界会恢复；不表示服务端存档位置丢失。本轮未新跑双端游戏专项。

修复：`setPositionAndRotation2` 保存网络角度并安排位置插值，每步更新真实坐标和碰撞箱；
即时定位取消旧插值，避免原生 Entity 回调的碰撞推高。客户端仍由服务端移动包驱动。
完整构建及 29 项原生客户端 / 集成服检查通过，覆盖拆支撑自然下落、悬空绝对移动与角度、
模型配置恢复重力和逐步插值。夹具退出时机修正后进程正常结束，见 `TESTING.md` 第 346 节。

### AUD-32：女仆床缺少软着陆与反弹

- U `block/BlockMaidBed.java:155–156` 将 `fallDistance * 0.5` 交给父类；
  `:160–167` 在没有抑制弹跳时，将下降 Y 速度反转为 `-vy * 0.66`，非生物额外乘 0.8。
  已用本地官方 1.20.1 JAR / mappings 核对父类 `Block#fallOn` 字节码，确认是落距减半后结算，
  不能表述为最终伤害直接减半。
- L `block/BlockMaidBed.java:32–226` 没有落地处理，继承目标原生 `Block.java:1342` 的空
  `onFallenUpon`。`EntityLivingBase.java:191–222` → `Entity.java:1010–1017` 继续按原落距结算，
  `EntityLivingBase.java:1118–1130` 对超过 3 格的距离施加摔伤；`Entity.java:837–839` 将碰撞后的 Y 速度清零。
- 普通生存玩家 / 生物从高处落在女仆床上，会完整摔伤且不反弹；这与 AUD-29 的碰撞形状问题独立。
  目标 1.7.10 没有 `onLanded` / `updateEntityAfterFallOn`，反弹须专门适配原生移动时序。
  现有文档未将此行为排除；初审只确认调用链，没有新跑落床场景。

2026-12-08 修复：`onFallenUpon` 在原生伤害结算前减半落距，局部 Mixin 在碰撞清零 Y 速度处
应用上游反弹。现代官方 ItemEntity 字节码只反射向下地面速度，而 1.7.10 会无条件再反转，
故仅对床面的向上物品速度跳过旧反射，保留摩擦和其它方块行为。Mixin 继承字段及切片的 SRG
映射已核实；完整构建及 35 场景 / 150 项真实原生物理检查通过，见 `TESTING.md` 第 344 节。

### AUD-33：主动攀爬后没有延续防摔保护

- U `entity/passive/EntityMaid.java:2559–2587` 在未完成路径邻近存在竖向节点、并实际位于梯子上时，
  设置 `climbFallDelayTicks=30`；`:571–573` 每个基础 tick 递减并清零落距。
  主动攀爬任务还受 `entity/ai/brain/task/MaidClimbTask.java:31–37` 的 `isActiveClimbing` 门槛控制。
- L `entity/ai/navigation/MaidNavigate.java:153,358–396` 仅在配置开启且存在路径时尝试攀爬，
  `:395` 只清空当前成功 tick 的落距；`EntityMaid.java:2534–2545` 的基础更新没有离梯倒计时，
  未找到对应的 `LivingFallEvent` / `fall` 延续保护。
- 目标原生 `EntityLivingBase.java:1641–1665` 只在当前仍处于梯子时清落距；离梯后
  `Entity.java:1010–1022` 累计下降并在接地时调用 `fall`，`EntityLivingBase.java:1118–1130` 结算摔伤。
  正常开启攀爬的女仆被击退或因路径切换离梯，在 30 tick 内落至下方硬地时，会受到上游窗口内免除的摔伤。
- `util/MaidBaubleHelper.java:118–140,212–213` 的防摔饰品需要装备并消耗耐久，不能代替固有保护。
  本项没有新跑真实攀爬 / 摔落专项，不扩大为全部攀爬失败。

修复：基础 tick 递减运行时 30 tick 倒计时并清落距；主动攀爬、未完成路径邻近有同列竖向节点，
且当前或脚下为原生梯子时续期。续期独立于成功移动，在零 rise 的暂停 tick 也生效。
完整构建和 6 场景 / 955 项检查通过：生产女仆自然攀爬后拆梯，窗口内无伤、到期后正常摔伤，
关闭 / 水平 / 无路径对照不启动保护；暂停续期及新实例 NBT 不恢复均通过，见 `TESTING.md` 第 345 节。

### 本轮验证范围

Temurin JDK `25.0.5.1+2` 的标准 `gradlew.bat build` 通过（4m 42s，30 项任务，11 执行、19 up-to-date），
Spotless / Checkstyle 通过并保存配置缓存；日志 `_work/upstream-audit-round6-20261207/build.log`，
详见 `TESTING.md` 第 342 节。`test` 为 `NO-SOURCE`；API JAR 降级仍有既有实现类查找诊断。
上述第 342 节为只修改文档时的初审基线，不作为后续修复验收；各项实现和专项结果另列。
完整 GTNH / Java 17、客户端画面和实际联网的覆盖范围仍按对应测试记录说明。

## 第七轮续查（2026-12-08，4da67bc）

记录时本端 HEAD 为 `4da67bcb600dae5f5fe5d02d7a4c1475c0008137`，本轮对照的生产 Java 源码
与起始提交 `3aa6771` 一致；其间的 API JAR 类路径修复和构建记录见 `TESTING.md` 第 349 节。
只读参考 HEAD 核实为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，与 `UPSTREAM.md` 一致，未更新参考代码。
重点复核原版生物加入世界后的 AI、箭矢拾取 / 发射时序、物品实体交互、复合方块形状和床 TESR。
不重复 AUD-01–33，不重新纳入已经放弃的系统或既定兼容边界。网络配置、模型 / 坐垫设置、
命名牌和攻击名单的重点抽查没有确认新增缺陷，不代表全部消息或真实联网界面已通过验收。
以下行号对应检查时的源码。

| 条目 | 差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-34 | 箭矢拾取不检查嵌入状态，可能当 tick 回收自己刚射出的普通箭 | 高 | P3 | 已修复；TESTING 第 350 节 |
| AUD-35 | 苦力怕没有上游主动避让女仆的 AI | 中 | P3 | 已修复；TESTING 第 353 节 |
| AUD-36 | 动物不会被女仆双手中的诱导食物吸引 | 中 | P3 | 已修复；TESTING 第 353 节 |
| AUD-37 | 神龛与电脑缺少上游收窄的复合形状 | 中 | P2 | 已修复；TESTING 第 351 节 |
| AUD-38 | 妖精刷怪蛋右击现存妖精不能生成幼体 | 低 | P2 / P3 | 已修复；TESTING 第 354 节 |
| AUD-39 | 蓝色女仆床没有显式启用半透明混色 | 低 | P5 | 已修复；TESTING 第 352 节 |
| AUD-40 | 床 TESR 按床头单格薄碰撞盒做视锥剔除 | 低 | P5 | 已修复；TESTING 第 352 节 |

### AUD-34：飞行中的箭会被拾取，普通弓箭可能刚发射就被回收

- U `entity/passive/EntityMaid.java:857–884` 的 `pickupArrow` 调用 `getArrowFromEntity`；
  后者 `:897–903` 只在箭已嵌入或 `isNoPhysics()` 时返回物品，普通飞行箭返回空。
- L 同类 `:1169–1177` 只检查 `arrowShake <= 0`、`canBePickedUp == 1`、拾取开关 / 类型和库存空间，
  没有嵌入状态检查；`:1180–1196` 随即插入箭物品并删除实体。
  新箭的抖动计时默认就是 0，不能用它代替是否已落地的判断。
- 正常发射链为 `EntityAIMaidBowAttack.java:86` → `MaidRangedShot.java:37` →
  `EntityMaid.java:1897–1900` → `task/TaskBowAttack.java:64–67,95–104`。
  普通箭出生在女仆眼部并设置 `canBePickedUp=1`，成功生成后消耗一支弹药和弓耐久。
  L `EntityMaid.java:2570,2597–2598` 在父类 AI 结束后调用 `pickupNearbyItems`，
  `:1273–1299` 扫描包含新箭位置的拾取盒并回收箭。
- 原生依据：`build/rfg/minecraft-src/java/net/minecraft/entity/EntityLivingBase.java:1980–1983`
  与 `EntityLiving.java:600–613` 执行 AI；`World.java:1505–1508` 在生成时立即将实体加入区块和列表，
  邻近查询因此可在箭首次移动前发现它。`EntityArrow.java:33,514–530` 的原生玩家拾取明确要求私有 `inGround`。
- 触发：开启物品拾取、拾取类型允许物品且库存能容纳箭的女仆使用无无限附魔的普通弓。
  静态顺序可使她在射击当 tick 回收自己的新箭，目标没有机会被该箭命中，弓耐久仍被消耗。
  附近飞过的可回收玩家箭，以及复用同一入口的磁铁 / 拾物传感器也受影响。
  无限附魔箭的 `canBePickedUp=0` 不走这个分支。
- 未新跑自然射击专项。修复应核实原生嵌入状态访问方式，并覆盖普通 / 无限箭、飞行 / 嵌入、
  磁铁和成功命中，不能仅给新箭增加短暂年龄门槛。

修复：用 Mixin accessor 读取原生私有 `inGround`（SRG `field_70254_i`），共享拾取入口只接受嵌入箭。
目标没有现代 `AbstractArrow#isNoPhysics` 契约，不将任意 `Entity.noClip` 自动视为同义例外。
完整构建和 101 项原生专用服检查通过：飞行箭在直接 / 传感器 / 磁铁入口均被拒绝，
真实撞墙并结束抖动的箭仍可回收；普通 / 无限弓均通过生产 AI 自然发射并命中，耗材和弓耐久正确。
验证见 `TESTING.md` 第 350 节；本片为 JDK 25 精简实例，不替代 Java 17 完整包或客户端画面。

### AUD-35：苦力怕没有主动避让女仆

- U `event/EntityJoinWorldEvent.java:18–20` 在苦力怕加入世界时，注册优先级 1、
  距离 6、普通 / 近距离速度 1 / 1.2 的 `AvoidEntityGoal<EntityMaid>`。
- L `proxy/CommonProxy.java:117–159` 没有对应生物 AI 注入监听器；全生产源码和 Mixin 注册表没有
  `EntityAIAvoidEntity` 或其它针对苦力怕的避让补偿。
  `world/data/MaidWorldData.java:235–239` 的加入世界事件只更新索引。
- 原生 `EntityCreeper.java:43–49` 只注册避让 `EntityOcelot` 的任务，不会自动将女仆视为猫。
  `EntityAIAvoidEntity.java:40–48,72–95` 已有按实体类筛选、远离寻路及两档速度入口，
  该行为不需要现代 Brain 或缺失模组。
- 触发：未点燃苦力怕附近 6 格有可见女仆且存在逃离路线。上游会主动逃离，本端继续原本的游走 / 追玩家任务。
  L `EntityAIMaidPanic.java:32–38,70–72` 是女仆逃离危险的逻辑，改变的是另一实体，不能补偿本项。
  已注册服务端事件并复用原生避让任务，重复 join 不叠加；自然世界 tick 逃离及 NBT 重建通过第 353 节。

### AUD-36：女仆持食物不能诱导动物跟随

- U `event/EntityJoinWorldEvent.java:25–32` 为具有 `TemptGoal` 的动物添加同优先级、
  同速度 / 食物条件 / 惊吓设置的 `MaidTemptGoal`。
  U `entity/ai/goal/MaidTemptGoal.java:14,37–48,85–90` 在 10 格内搜索双手持匹配食物的女仆，
  让动物朝她看并靠近，距离小于 2.5 格时停止导航。
- L 没有该动物侧任务或世界加入注入。目标 `EntityAITempt.java:57–66` 仅查找最近玩家并读取玩家手持物，
  不会识别 `EntityMaid`；原生牛 `EntityCow.java:32`、羊 `EntitySheep.java:63` 继续只注册该任务。
- 触发：玩家没有持小麦，牛 / 羊在可达的 10 格内，女仆主手或副手持小麦。
  上游动物会被女仆诱导，本端没有这种跟随目标。
  L `EntityAIMaidFeedAnimal.java:155–180` 是女仆主动寻路接近动物，
  `EntityAIMaidBeg` 是女仆被主人诱导，均不能替代动物侧跟随。
- 上游复用的是动物已有诱导条件，不应将任意 `isBreedingItem` 或仅原版小麦硬编码视为完整契约。
  已用 accessor 读取核实后的四个原生私有参数，保留原玩家任务；主 / 副手自然导航与惊吓 / 重试专项通过第 353 节。
  单 Item 诱导、普通动物头转角及约 100 已加载实体 tick 的目标调度映射见移植记录，不宣称任意现代 Ingredient 等价。

### AUD-37：神龛和电脑的复合形状仍被整盒替代

- U `block/BlockShrine.java:37–39,127–128` 返回三层形状，按 1/16 格坐标为
  `(0,0,0)–(16,5,16)`、`(2,5,2)–(14,10,14)`、`(4,10,4)–(12,16,12)`。
  L 同类 `:24–35` 直接继承 `Block`，全类没有碰撞 / bounds / 射线覆写，保留完整立方体。
- U `block/BlockComputer.java:18–21` 返回四层形状，分别为
  `(0,0,0)–(16,3,16)`、`(6,3,6)–(10,9,10)`、`(1,9,1)–(15,12,15)`、`(0,12,0)–(16,14,16)`。
  L 同类 `:8–17` 将它明确压成高 14/16、整格 X/Z 的单盒；`BlockJoy` 不提供复合碰撞或射线补偿。
- 原生 `Block.java:449–455,661–677,876–886` 按共享 bounds 生成碰撞与射线面，TESR 不会改变它们。
  例如神龛局部 `x=1/16,y=12/16` 沿 Z 穿过外围的射线，上游可穿过收窄部分，本端仍会击中整盒；
  电脑中间支柱外围空隙也会阻挡实体和点击。
- 电脑源码已有“1.7.10 只能单 AABB”的近似说明，但 canonical backlog 未记录这一差距；
  原生 `addCollisionBoxesToList` 和本端已有 `block/BlockCollisionShape` 可提供多盒碰撞及逐面射线，
  因而不将该早期理由升级为新的平台排除。两方块可复用现有形状适配。
  本项是形状本身未移植，区别于 AUD-29 已修复的按状态刷新问题；未新跑碰撞 / 射线专项。

修复：两方块复用现有 `BlockCollisionShape` 保存上游三 / 四层盒；原生碰撞列表和射线采用实际联合形状，
选择和 broad-phase 外框显式返回联合包围盒，不依赖共享 bounds 的先前查询。
完整构建和两方块 × 四朝向的 176 项原生 World 碰撞、射线及移动 / 台阶站立检查通过，
见 `TESTING.md` 第 351 节。客户端专用选框入口未在本次专用服执行，不将源码一致外推为客户端新验。

### AUD-38：妖精刷怪蛋缺少对已有妖精的生成幼体交互

- U `item/ItemFairySpawnEgg.java:22–46` 覆写 `spawnOffspringFromSpawnEgg`，
  对已有妖精正常初始化一个新妖精并强制设为幼年，放到父实体位置；继承蛋名称，生存模式消耗一枚。
- 已核对本地官方 1.20.1 JAR / mappings：`Mob#interact` 在 `mobInteract` 前调用
  `checkAndHandleImportantInteractions`，识别 `SpawnEggItem` 并分派上述 offspring 方法。
  对照为 `_work/placement-1.20.1/client.jar` 的 `bgb.c(byo,bdw)` 字节码偏移 76–125，
  与 `client-mappings.txt` 中 `Mob` 的 1139–1192 行映射相符。这是普通玩家实体右击可达入口。
- L `item/ItemFairySpawnEgg.java:17–60` 只继承 `Item` 并实现方块 `onItemUse`；
  `entity/monster/EntityFairy.java:31` 继承 `EntityMob`，没有对应实体交互覆写或事件补偿。
  原生 `EntityLiving.java:1130–1167` 仅处理牵引绳及默认实体交互，
  `EntityPlayer.java:1261–1288` 后续尝试物品实体交互，但 `Item.java:559–561` 的默认实现仍返回 false。
- 触发：手持妖精刷怪蛋对准成年或幼年妖精右击。本端原先不在目标位置生成必定幼年的妖精，
  方块表面使用蛋时的随机幼年概率不等价于此入口。初审没有新跑玩家交互专项。

修复：新增 `ItemFairySpawnEgg#itemInteractionForEntity`，服务端正常初始化后强制幼年、定位到目标实体并继承蛋名称；
只有实体成功加入世界才扣除生存物品，客户端分支只返回交互成功。完整构建与 8 场景 / 94 项原生检查通过，
成年 / 幼年、生存 / 创造、末枚清槽、名称 / 位置 / 尺寸及正常初始化一次均由真实 `EntityPlayerMP#interactWith` 验证。
错误 / 死亡目标拒绝，两层 Forge 取消均保留数量和 NBT，取消加入的候选不进入世界实体索引。
见 `TESTING.md` 第 354 节；未新验客户端预测或实际 socket，不外推 Java 17 完整包结果。

以上为 AUD-38 当时实现和验证的历史记录；加入取消保留物品及加入前显式命名并非上游规则，
后续 AUD-75 已修复并重新验证，当前行为以该片为准。

### AUD-39：蓝色床的半透明纹理没有启用混色

- U `client/renderer/tileentity/TileEntityMaidBedRenderer.java:47–50` 单独为蓝床选择
  `RenderType.entityTranslucent`，其它颜色使用 cutout。
  L 同类 `:43–47` 只开启 `GL_ALPHA_TEST` 并设阈值 0.1，没有开启 `GL_BLEND` 或设置混色函数。
  `client/model/bedrock/StaticGeoModelRenderer.java:61–84` 与原生
  `TileEntityRendererDispatcher.java:117–141` 均不补齐这个状态。
- 两端 `textures/bedrock/block/maid_bed/blue.png` 的 SHA-256 均为
  `D4F683B7C451E6F144995B78218820625CA46EB64482128A6B9F5A8C63F9DFC4`。
  按 `models/bedrock/block/maid_bed/blue.json` 各模型面的 UV 范围核对，实际使用像素中
  1544 个 alpha=133、576 个 alpha=197，并非只存在未引用的半透明像素。
- 触发：混色关闭时渲染蓝床。这些像素通过 alpha test 后仍以实色绘制，
  与上游半透明效果不同，且本端结果依赖进入 TESR 时的遗留 GL 状态。
  已显式设置标准混色，其它六色关闭混色，并用属性栈 / finally 恢复状态。
  七色四朝向的真实帧缓冲、背景贡献、遮挡及状态检查在原生 / Angelica 均通过，见第 352 节。

### AUD-40：床头离开视锥时，仍在屏内的床尾 / 上部也被剔除

- U `client/renderer/tileentity/TileEntityMaidBedRenderer.java:57–58` 明确返回
  `shouldRenderOffScreen=true`。L `tileentity/TileEntityMaidBed.java:14–58` 没有覆写渲染包围盒。
- 目标原生 `TileEntity.java:399–419` 对此类方块采用碰撞盒；
  L `block/BlockMaidBed.java:80–87` 的碰撞盒是床头单格、高 9/16，且仅床头有 TE。
  原生 `RenderGlobal.java:534–539` 在进入 TESR 前用该盒做视锥检查，失败就跳过整床绘制。
- 实际 TESR 一次绘制整张跨格床。模型 `models/bedrock/block/maid_bed/blue.json:461–464`
  的一块几何为 y=10..18、z=23，整体原始 z 范围为 -18..34，超出床头薄碰撞盒。
  在床尾 / 上部仍位于屏内而床头薄盒已离开视锥的相机位置，会提前剔除整床。
- 已用 Forge 原生无限渲染 AABB 映射上游离屏策略，不扩大碰撞盒；仍保留原生距离限制。
  七色四朝向的 28 个真实原生 RenderGlobal 边缘场景通过，六张原生及四张 Angelica 外观截图已查看。
  Angelica 的区块缓存生命周期与原生 TE 列表不同，外观模式明确不执行视锥场景，不外推该路径新验。

### 本轮验证范围

七项结论来自双端生产源码、Forge 1.7.10 原生源码与必要的官方 1.20.1 字节码 / 模型纹理核对。
初审尚未实施修复，也未新增游戏内复现、网络运输、客户端像素或 Java 17 整包验收。
初审只修改审计、待办和计划文档，按 `AGENTS.md` 文档豁免检查差异空白、链接与一致性。
后续七项均逐片修复并独立构建和验收，见第 350–354 节；第 348–349 节保留为独立产物证据。
本轮采用 JDK 25 精简实例；客户端预测、实际联网及 Java 17 完整 GTNH 的覆盖仍按各片记录，不宣称全系统等价。

## 第八轮续查（2026-12-08，604ce97）

本轮以生产提交 `604ce97` 为源码基线，对照只读锁定上游
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，未更新或修改 `ref/`。
重点核对功能背包的容器 / 进度生命周期及内置保护饰品的正常受伤链。
不重复 AUD-01–40，不将既定范围排除、现代配方 / 流体能力差异或人工验收缺口重新计为缺陷。
以下行号对应本端 `604ce97` 和锁定上游；本节保留修复前快照。

| 条目 | 差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-41 | 熔炉背包更换输入仍继承旧进度，断燃分支直接清零 | 中 | P3 | 已修复；TESTING 第 355 节 |
| AUD-42 | 水箱容器转换结果留在专用槽，未预检女仆可用库存容量 | 中 | P3 | 已修复；TESTING 第 356 节 |
| AUD-43 | 保护饰品缺少附带响应，且提前于实际受伤结算消耗 / 取消 | 中 | P3 | 已修复；TESTING 第 357 节 |

### AUD-41：熔炉背包输入变化与断燃进度生命周期不同

- U `entity/backpack/data/FurnaceBackpackData.java:153–160` 在输入物品或 NBT 身份改变时
  重设烹饪总时间并将进度归零；同物品 / 同 NBT 只变数量时保留进度。
  `:88–148` 在扣减剩余燃烧时间后，仅于既未燃烧、又不具备非空输入和燃料的分支
  按每 tick 2 点下降进度。仍燃烧或输入 / 燃料均非空但配方无法烧成时，进度立即归零。
- L `entity/backpack/BackpackFurnace.java:15–24` 继承原生 `TileEntityFurnace`，没有覆盖输入 setter；
  目标原生 `TileEntityFurnace.java:110–120` 的 `setInventorySlotContents` 仅存栈并限制数量，
  不会清零 `furnaceCookTime`。L 同类 `:24–63` 的 tick 又在所有无法烧成的分支直接归零。
- 正常女仆熔炉菜单可将已有 199 tick 进度的沙子换成铁矿，新输入下一次更新就烧成；
  反之，燃烧耗尽且没有可补充燃料时，上游保留逐 tick 降温的剩余进度，本端立即丢弃。
  L `entity/passive/EntityMaid.java:2611` 由生产女仆 tick 调用该背包更新，不只影响手动直接调用。
- 修复须分别验证 item / NBT 更换、同物品数量变化、其它槽位、清空、NBT 重载及断燃 / 恢复，
  同时保留燃烧 / ready 分支无法烧成时的立即清零，不能把所有失败都改成逐 tick 降温。
  目标仍使用既有 1.7.10 熔炼 / 燃料接口和固定烧制时长；AUD-11 的经验结算不重复计数。

### AUD-42：水箱转换容器未转入女仆可用库存

- U `entity/backpack/data/TankBackpackData.java:49–64` 在输入 / 输出容器槽调用
  `MaidFluidUtil` 并传入 `getAvailableInv(false)`。U `util/MaidFluidUtil.java:33–62`
  先模拟流体转换及结果栈的完整插入；女仆可用库存能接收全部结果才执行真实转移，
  插入空 / 满容器并从专用槽原栈减一。
- L `entity/backpack/BackpackTank.java:46–96` 在注册式与 `IFluidContainerItem` 两条分支中
  都将转换结果写回原专用槽，没有可用库存的插入或容量预检；`EntityMaid.java:2613`
  正常 tick 调用此转换。注册式水桶倒入后空桶留在输入槽，输出满桶也留在输出槽，
  阻止专用槽自动腾空并改变上游结果物品的位置。
  女仆可用库存已满时，本端仍改变罐内流体，上游则保留源容器及罐量。
- 本端已有 `inventory/handler/WirelessMaidInventory.java:14–49,100–102` 映射
  可用储物格及双手，排除护甲和未解锁格并保留背包黑名单，可复用其库存身份。
  转换结果应先完整模拟接收，确认容量后再改变罐量、插入结果和清空已消费的单件专用槽；
  失败不得丢弃容器或部分转移。
- 后续验证需走正常容器槽及生产女仆 tick，覆盖注册式水桶、可变流体容器、双向转移、
  可堆叠空桶、满库存 / 锁定格与双手回退、NBT 和流体 / 物品守恒。
  1.7.10 的 `FluidContainerRegistry` / `IFluidContainerItem` 继续替代现代 capability，
  不将任意第三方容器 hook 或现代流体数据格式纳入本片等价承诺。

### AUD-43：保护饰品的响应缺失且处于错误伤害阶段

- U `event/MaidLivingEntityEvent.java:31–47` 在 `LivingDamageEvent` 中按饰品槽顺序
  调用 `onInjured`，饰品取消或最终伤害非正时停止，再发布 `MaidDamageEvent`。
  U `item/bauble/FireProtectBauble.java:18–28` 除免伤 / 耐久外还添加 300 tick 防火并生成灭火实体；
  `DrownProtectBauble.java:17–26` 回满空气并发气泡，`MagicProtectBauble.java:17–25`
  清除全部药水效果并发响应粒子。`FallProtectBauble.java:17–24` 与
  `ProjectileProtectBauble.java:17–24` 也有粒子反馈，爆炸保护没有这项粒子响应。
- L `util/MaidBaubleHelper.java:118–142,198–225` 通过固定伤害类别顺序查找内置保护饰品，
  只消耗耐久、授予成就并立即取消，没有上述防火、灭火、回气或清药水响应。
  L `entity/passive/EntityMaid.java:2443–2449` 在进入父类 `attackEntityFrom` 前调用它，
  早于 Forge 受伤取消、原生护甲 / 药水减伤和吸收结算。
  `MaidBaubleHelper.java:85–92` 的晚期入口只处理已注册扩展，不能补偿内置保护饰品。
- 触发：装备防火饰品承受火伤后没有防火窗口 / 灭火实体；溺水保护没有补气；魔法保护不清除效果。
  即使伤害之后被取消、免疫或完全吸收，提前执行的内置保护也可能先损耗耐久；
  混合类别来源和多个饰品时还绕过正常槽位优先级。不能把已有免伤视为全部响应已对齐。
- 目标已有 `EntityMaid.java:2472–2491` 的晚期 `damageEntity` 适配，
  可以在 Forge 受伤、护甲、药水与吸收之后统一调用内置 / 扩展饰品，保留正常槽位顺序。
  灵巧布的攻击阶段拦截和不死饰品的死亡阶段继续保留；不扩大为全部饰品阶段重写。
  1.7.10 空气上限按原生 300 适配，粒子使用目标服务器粒子入口；
  清除药水须处理伤害发生在原生药水迭代期间的时序，避免修改正在遍历的映射。

### 本轮验证范围

三项条目保留修复前的双端源码与目标 API 调用链证据；实现状态以上表及后续专项为准。
AUD-41 已通过完整构建和 9 场景 / 38 项原生检查，见 `TESTING.md` 第 355 节。
目标菜单取走末件与 1.20 Slot#tryRemove 的空栈 setter 调用不同，已在熔炉输入槽补齐，避免只修 setter 漏掉移除路径。
AUD-42 已通过完整构建和 13 场景 / 282 项原生检查，见第 356 节；保留本端 tick 转换 / 重试时序边界。
AUD-43 已通过完整构建和 124 项检查，包含自然燃烧 / 灭火、水下补气和混合药效清除，见第 357 节。
本轮没有以历史 AUD-11、流体容量或饰品免伤专项替代新行为验证；三片均保留 JDK 25 精简实例边界，
最终发布包 / Java 17 整包结果另行记录，不能把粒子消息当成画面或真人听测。
本次审计文档本身遵守 `AGENTS.md` 的纯文档豁免，不单独触发 Gradle、Spotless 或游戏。

## 第七、八轮收尾（2026-12-08，生产输入 ceb9d2f）

AUD-34–40 与接续 AUD-41–43 均已逐片修复、通过 JDK 25 完整构建及对应原生专项并提交。
只读上游仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，工作区无改动。
干净 `ceb9d2f` 发布 JAR 的结构、字节码、许可和固定 SHA 见 `TESTING.md` 第 359 节。
同一固定 JAR 的 Java 17 完整 GTNH 专用服 write / read 双 JVM 均 PASS，
包括第七轮箭 / 原版生物任务及第八轮功能背包 / 保护响应的代表性生产接线，见第 360 节。
客户端原 UUID / 装备同步、Gecko、定位矩阵、模型附件 / 缩略图和四页 GUI 通过，
21 张截图已实际查看，243 个运行时副本 / 241 个保留源 JAR 哈希一致，见第 361 节。

客户端曾在默认图形后端下退出，另两次因夹具过早同步断言、过时反射签名失败；第 361 节保留证据和重跑结果。
两次夹具修改均重新完整构建，未更换固定生产输入；没有通过移除原断言或改变生产逻辑绕过失败。
当前已确认的 AUD-01–43 差距均有完成记录，收尾核对见第 363 节；
该结论不代表全系统逐方法等价或所有第三方兼容已验证。
大量同屏性能仍为已知限制，系统 IME / 真人听测未完成，平台边界及用户放弃项按 PLAN / PORTING_TODO 保留。

## 第九轮续查（2026-12-08，133a1ea）

接续“检查与上游差异”会话及“全部对齐”的实现范围，锁定参考仍为
`8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。`ref/` 未改动。
本轮在独立 `codex/upstream-round9` 工作树构建，避免与主目录的 Cloth Config 工作争用输出。

| 条目 | 修复前差异 | 阶段 | 状态 |
|---|---|---|---|
| AUD-44 | 两种御币和女仆信标缺少攻速惩罚，近战回退为 5 tick | P3 | 已修复；TESTING 第 364 节 |
| AUD-45 | 女仆渲染绕过父类死亡翻转和 Dinnerbone / Grumm 倒置 | P5 | 已修复；TESTING 第 365 节 |
| AUD-46 | 零食柜仍按不透明普通方块遮挡邻面 | P2 / P5 | 已修复；TESTING 第 366 节 |
| AUD-47 | 零食柜打开 / 关闭没有首开、末关音效 | P2 | 已修复，保留音色适配；TESTING 第 366 节 |

### AUD-44：御币与女仆信标缺少默认攻速

- U `item/ItemHakureiGohei.java` 构造器定义伤害 `+4`、攻速 `-2`；
  U `item/ItemMaidBeacon.java` 定义伤害 `+3`、攻速 `-3.2F`，均只作用于主手。
- L 对应物品只提供攻击伤害；`EntityMaid#getMeleeAttackCooldownTicks` 在没有攻速修饰符时
  将这两种物品回退到每秒 4 次。生产近战 AI 在命中后用该入口重置攻击间隔。
- Forge 1.7.10 的 `Item#getAttributeModifiers(ItemStack)` / `ItemStack#getAttributeModifiers`
  支持字符串属性；现有女仆入口已消费 `generic.attackSpeed`。原生属性映射忽略未注册键，
  因此不会向玩家或原生实体强行注册现代属性。原版玩家仍保留 1.7.10 的攻击机制。
- 修复保留伤害与上游浮点精度，通过真实注册物品主手、NBT 往返、副手和换回铁剑验证。
  目标端物品提示新增中英文攻速翻译；专项结果另记于 `TESTING.md`。

### AUD-45：女仆基础旋转未经过原生父类

- U legacy `EntityMaidRenderer#setupRotations` 及 Gecko 的
  `GeoReplacedEntityRenderer#setupRotations` 均先调用父类。
- L `RenderMaid#renderAppearance` 只有 `180 - bodyYaw` 的 Y 旋转，绕过死亡与名称倒置。
- 1.7.10 `RendererLivingEntity#rotateCorpse` 已实现死亡随 partial tick 翻转至 90 度，
  并去除名字格式后识别 `Dinnerbone` / `Grumm`，可复用目标原生实现。

### AUD-46 / AUD-47：零食柜遮挡与容器声音

- U `BlockSnackCabinet` 明确 `noOcclusion()`；L 只设置特殊渲染类型。
  1.7.10 `BlockContainer` 未覆写 `Block` 的不透明 / 普通方块默认值，
  `Block#shouldSideBeRendered` 因邻接零食柜的不透明状态拒绝绘制邻面。
- U `TileEntitySnackCabinet` 由 `ContainerOpenersCounter` 管理首次打开、最后关闭及 5 tick 重检；
  L 的 `IInventory#openInventory/closeInventory` 均为空。
- 现代原版 barrel 音频没有随锁定上游分发。目标适配使用 1.7.10 原版
  `random.chestopen` / `random.chestclosed`，保留首末转换、朝向声源、音量及音高范围；
  音色是已记录的平台差异，不增加现代资源下载依赖。

第九轮四项均已逐片完整构建并验证：攻速 24 例；渲染 782 项及六张实际截图；
零食柜服务端 120 项、客户端 112 项，包含四朝向的 24 个原生邻面及石块遮挡对照。
专项边界及发布 JAR 检查见 `TESTING.md` 第 364–366 节；本轮未重跑 Java 17 完整 GTNH，
也没有将箱子音色称为现代木桶音色等价，历史固定包结果不能直接用于此新产物。

## 第十轮续查（2026-12-08，a17487c）

本端初始工作区干净；只读参考仍为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`，
与 `UPSTREAM.md` 一致，没有更新 `ref/` 或以远端最新代码替换移植基线。
本轮并行复核实体 / AI、物品 / 方块、客户端和网络 / 库存的重点生产入口；
既有 AUD-01–47 不重复计入，在线下载等范围排除及已声明的平台边界保持原口径。

| 条目 | 本端与上游的差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-48 | 女仆持物 / 背部展示只绘制 pass 0，且未应用物品染色 | 中 | P5 | 已修复；TESTING 第 371–372 节 |
| AUD-49 | 睡眠中的女仆仍可通过正常主人交互打开库存界面 | 低 | P4 | 已修复；TESTING 第 368 节 |
| AUD-50 | 打开女仆界面时不清除已有导航路径 | 低 | P3 / P4 | 已修复；TESTING 第 368 节 |
| AUD-51 | 各坐垫物品统一显示“椅子”，没有模型名称和坐垫前缀 | 低 | P2 / P5 | 已修复；TESTING 第 369 节 |
| AUD-52 | 坐垫显示器绘制座高标记，未按潜行条件显示实际碰撞箱 | 低 | P5 | 已修复；TESTING 第 370 节 |
| AUD-53 | 炉背包同步调用客户端专用原版方法，专用服开页崩溃 | 高 | P2 / P4 | 已修复；TESTING 第 374–375 节 |

下文 L / U 的根目录沿用本文定义，行号对应 `a17487c` 与锁定上游。

### AUD-48：持物与背部展示缺少物品多层渲染及染色

- L `client/renderer/entity/RenderMaid.java:355–387` 的主 / 副手最终固定调用
  `ItemRenderer#renderItem(maid, stack, 0, EQUIPPED)`，没有逐层读取物品颜色。
  `:395–420` 的背部展示也固定 pass 0，且在 `:418` 明确设置白色。
- U `client/renderer/entity/geckolayer/GeckoLayerMaidHeld.java:63–74`
  交给原生 `ItemInHandRenderer#renderItem`；同目录
  `GeckoLayerMaidBackItem.java:50–68` 交给原生 `ItemRenderer#renderStatic`，由完整物品渲染流程处理模型与颜色。
- 目标原生 `build/rfg/minecraft-src/java/net/minecraft/client/renderer/ItemRenderer.java:69–130`
  在普通图标分支只绘制传入的 pass，不自动循环或设置物品颜色。
  同根 `client/renderer/entity/RenderBiped.java:316–335` 明确由调用者负责
  `requiresMultipleRenderPasses` / `getRenderPasses`、逐层 `getColorFromItemStack` 和颜色设置。
- 正常触发：在女仆 GUI 的主手或副手放入药水。本端只绘制未染色的液体层，缺少瓶身层；
  `net/minecraft/item/ItemPotion.java:211–237,473` 可核对图标、染色与多层声明。
  在背部展示格放染色皮革护甲时也缺少染色及 overlay，依据 `ItemArmor.java:97–117,175–177`。
  自带 `HeldModelItemRenderer` 的专用分支独立，不把问题扩大为所有物品渲染器必然失效。
- 目标已有逐层渲染和染色 API，属于调用契约遗漏；现有文档没有将此项排除。
  本轮未运行客户端帧缓冲或截图复现，后续应使用普通原版物品验证颜色、各层及绘制后状态。

### AUD-49：睡眠女仆缺少开页限制

- L `entity/passive/MaidInteraction.java:82–84` 在主人非潜行交互后调用
  `EntityMaid#openMaidGui`；`EntityMaid.java:1346–1353` 直接选择当前背包 GUI 并打开，没有睡眠判断。
- U `entity/passive/EntityMaid.java:1510–1517` 仅在服务端玩家且 `!isSleeping()` 时打开界面，
  睡眠时仍消费交互但不开页。
- L `EntityMaid.java:1766` 已有床座睡眠状态；`gui/MaidGuiHandler.java:105–125`
  和 `gui/AbstractMaidContainer.java:95–99` 只核对常规容器条件，没有补上睡眠限制。
- 触发：主人空手、非潜行右击正在女仆床睡觉的女仆。本端可以打开并操作库存，上游不开页。
  本项仅针对正常新开页入口，不推导为女仆后来入睡时必须强制关闭已有容器。

### AUD-50：开页没有清除已有导航路径

- L `entity/passive/EntityMaid.java:1346–1353` 缺少清路径操作；
  U 同类 `:1512` 在开页前调用 `navigation.stop()`。
- 已核对 L `gui/MaidGuiHandler`、`MaidContainer` 和 `AbstractMaidContainer` 的创建 / 同步入口，
  没有隐式清理导航。目标原生 `net/minecraft/entity/player/EntityPlayer.java:2499`
  转交 FML，`cpw/mods/fml/common/network/internal/FMLNetworkHandler.java:69` 的开页流程
  创建容器并发包，不操作女仆路径；`net/minecraft/pathfinding/PathNavigate.java:283`
  已有 `clearPathEntity()` 可用于目标适配。
- 触发：女仆持有尚未完成的工作 / 跟随路径时，主人在近处空手右击打开界面。
  本端保留旧路径，上游在开页瞬间清除。该切片只检查瞬间清路；
  当时未检查 GUI 持续期 Brain 暂停，也没有运行持续移动场景；该遗漏现记为 AUD-54。

### AUD-51：坐垫物品没有按模型显示名称

- L `item/ItemChair.java:27–32` 统一使用 `touhou_little_maid.chair`，
  未覆写 `getItemStackDisplayName`；`:36–44` 创造栏的不同模型只写入 `ModelId` 等设置。
  `:110–116` 的普通 tooltip 不显示模型名，仅高级 tooltip 显示模型 ID。
  本端未发现其它按坐垫模型重写名称的事件入口。
- U `item/ItemChair.java:141–154` 的 `getName` 在客户端读取模型信息，返回
  本地化的坐垫前缀与 `ParseI18n.parse(info.getName())`，缺少模型信息才回退普通物品名。
- 触发：在创造栏或物品栏查看不同坐垫模型。未自定义名称的本端物品均显示“椅子”，
  无法像上游按模型名称辨识 / 搜索。目标原生 `net/minecraft/item/Item.java:742–744`
  和 `ItemStack.java:520–522,590` 使用物品显示名，
  `client/gui/inventory/GuiContainerCreative.java:387–410` 根据 tooltip 文本筛选。
  单独坐垫模型选择页的搜索不受本项影响。
  本端已加载模型名称信息，属于显示入口遗漏，不要求引入现代文本 API。

### AUD-52：坐垫显示器没有显示真实碰撞箱

- L `client/renderer/entity/RenderEntityChair.java:43–49` 在手持显示器时直接绘制标记，
  不检查潜行，随后仍绘制模型；`:94–119` 绘制的是 `mountedHeight + 0.25` 高度的
  `0.7 × 0.7` 绿色平面及十字，并关闭深度测试。
- U `client/renderer/entity/EntityChairRenderer.java:42–59` 仅在潜行手持显示器时
  隐藏坐垫模型，改为绘制 `chair.getBoundingBox()` 的完整红色线框。
- L `entity/item/EntityChair.java:56` 的实际实体尺寸为 `0.875 × 0.5`，
  座高标记的范围和高度不能代表实际点击 / 碰撞范围。普通 tooltip 和手册
  `assets/touhou_little_maid/lang/zh_CN.lang:250,932` 仍说明潜行查看碰撞箱。
- `PORTING_TODO.md` 的历史坐垫条目已描述“座位高度标记”，本轮明确其与上游真实碰撞箱的差异；
  该记录没有把碰撞箱显示声明为放弃或平台排除，不将现有标记功能当作上游功能已完成。

### 本轮验证范围

五项均由双端源码和生产调用入口确认，涉及目标 API 时另核对本地 1.7.10 原生来源。
网络 / 库存及其它本轮抽查路径没有确认额外新缺陷，不据此声明其全量等价。
初审仅更新审计和移植待办，按 `AGENTS.md` 执行纯文档检查；初审没有运行 Gradle / Spotless / 游戏专项。
后续逐片实现 / 验收状态见上表，不将初审结论或历史构建当作新修复证据。

AUD-49 / 50 已用共享 `EntityMaid#openMaidGui(player, guiId)` 补齐睡眠拒绝和开页清路，
主界面、功能背包、翻页及任务页重建均接入。第 368 节完整构建和 69 项原生专用服检查通过；
拒绝不改变导航 / 库存，原容器保留，潜行离床交互继续有效。该专项只验证新开页与瞬间清路，
没有覆盖 GUI 持续期 Brain 暂停和已开容器的睡眠失效；这两点见 AUD-54。

AUD-51 已通过客户端代理查询已加载坐垫模型名称；公共端不引用客户端类，缺失模型回退普通名称。
原生铁砧自定义名优先级保留，中英文前缀、内置 / 外部模型名及真实创造搜索通过 103 项检查，
分片与主目录合并完整构建均通过，见 `TESTING.md` 第 369 节。

AUD-52 已以真实实体 AABB 红色线框替换座高标记，只有潜行并持显示器时隐藏模型并画框，
独立预览不受该分支影响。原生 / Angelica 各 125 项实际客户端检查及各八张截图复核通过，
包含非零坐标、非对称 AABB、座高 / yaw 独立性、前景遮挡和 GL 恢复，见第 370 节。

AUD-48 已由共享物品绘制入口补齐逐 pass 染色和绘制，Forge 自定义完整模型只调用一次；
既有御币专用模型分支保留。原生 933 / Angelica 931 项检查及各 14 张截图通过，
覆盖八组普通物品 / 槽位、两手御币、完整模型调用次数与 GL 状态恢复，见第 371 节。
合入后干净源码 `8da61f9` 的完整构建、两端控制器打包及固定发布包结构检查见第 372 节。

### AUD-53：炉背包容器在专用服调用客户端方法

- 发现阶段：第十轮 Java 17 完整包验收，正式包 `8da61f9`；初始静态审计未发现。
- L `gui/MaidBackpackContainer.java:192–193` 在服务端 `detectAndSendChanges` 调用
  `BackpackFurnace` 继承的 `getBurnTimeRemainingScaled` 和 `getCookProgressScaled`。
- 原生 `build/rfg/minecraft-src/java/net/minecraft/tileentity/TileEntityFurnace.java:206–224`
  将两方法标为 `@SideOnly(Side.CLIENT)`；专用服发布运行时没有对应方法。
  已反编译的正式调用分别为 `func_145955_e` / `func_145953_d`，不是自定义字段 API 的名称冲突。
- 实际普通 `EntityPlayerMP#interactWith` → 女仆共享开页 → 原生 FML 注册 handler →
  容器 listener 注册触发 `detectAndSendChanges`，抛出 `NoSuchMethodError`。
  不燃烧时先在烹饪进度调用处失败；燃烧进度调用也必须一并移除。
- 目标 `ContainerFurnace` 同步使用公共的 `furnaceCookTime`、`furnaceBurnTime` 和 `currentItemBurnTime`。
  本端保留既有缩放后同步协议，从这些字段计算，并保留总时长为零时的 200 tick 分母。
- 首次专服 write 未完成、read 未启动，不计为 Java 17 专服验收通过；失败日志见后续测试记录。
- 修复后的固定发布包 `91ac537`（SHA-256 `D6E21BDCB5DBE7B37D9D8BC3C03378BF28F90F530EC6A2F4DFE38B8569AE0911`）
  在新隔离的 Java 17 完整 GTNH 专用服中通过 write / read 双阶段。write 阶段由真实普通玩家和原生 FML 开页
  打印 `DEDICATED_UPSTREAM_ROUND10_WIRING_PASS`，其中 `furnaceProgress=true zeroFuelFallback=true`；
  燃烧 80 / 总时长 160、烹饪 50、零总时长回退和清零断言均通过，write / read 各自打印
  `DEDICATED_ACCEPTANCE_COMPLETE_PASS`。源清单 221 条、运行目录 220 个模组 JAR，见 `TESTING.md` 第 375 节。

## 第十一轮续查（2026-12-09，60f0f52）

本端初始工作区干净，锁定上游 HEAD 再次核对为 `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6`。
本轮并行检查实体 / AI、物品 / 方块、客户端，以及网络 / 库存生产入口；未更新 `ref/`。
下文 L / U 根目录沿用本文定义，L 行号对应本轮基线。既有 AUD-01–53、明确放弃项及平台边界不重复计入。

| 条目 | 本端与上游的差异 | 严重度 | 阶段 | 状态 |
|---|---|---|---|---|
| AUD-54 | 女仆 GUI 打开期间没有暂停 Brain 行为 | 中 | P3 / P4 | 已修复；TESTING 第 377 节 |
| AUD-55 | 庭灯降低容量后拆下重放会截断旧储量 | 中 | P2 / P4 | 已修复；TESTING 第 378 节 |
| AUD-56 | 中 / 大型雕像模型及底座没有按占用体积居中 | 中 | P5 | 已修复；TESTING 第 381 节 |
| AUD-57 | 雕像相对四向旋转顺序与上游相反 | 低 | P5 | 已修复；TESTING 第 381 节 |
| AUD-58 | 已命名扫帚缺少准星悬停名称显示 | 低 | P5 | 已修复；TESTING 第 382 节 |

### AUD-54：GUI 持续期没有暂停 Brain 行为

- U `inventory/container/AbstractMaidContainer.java:15–21` 构造时设置 `maid.guiOpening=true`，
  `:40–44` 在关闭时清零；U `entity/passive/EntityMaid.java:510–515` 据此跳过 `brain.tick`。
- L `gui/AbstractMaidContainer.java:28–31` 仅保存女仆并添加玩家槽，没有对应状态或关闭处理。
  L `entity/passive/EntityMaid.java:395–408,2620–2628` 的原生任务调度及 Brain tick 只检查 NoAI；
  `entity/ai/brain/MaidBrain.java:133–138` 也没有容器条件。
- 真实 `gui/MaidGuiHandler.java:105–138` 创建的主界面、功能背包、饰品、女仆配置及任务配置
  容器均继承该基类。主人打开正在 WORK 的火把任务女仆界面并持续停留时，L
  `entity/ai/EntityAIMaidPlaceTorch.java:45–66,77–103` 仍能重新寻路、放置并消费火把；
  U 的对应 Brain 行为在此期间不继续 tick。开页瞬间清路不能替代持续期控制。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/entity/EntityLiving.java:610–627` 已有原生
  tasks / navigation / control 调度入口，属于运行状态适配遗漏，不要求现代 API。
- 同一容器生命周期另缺睡眠有效性：U `AbstractMaidContainer.java:55` 在睡眠时返回 false，
  L `gui/AbstractMaidContainer.java:95–98` 只核对存活、归属与距离。
  目标 `EntityPlayerMP.java:247–252,888–891` 已会每 tick 校验并关闭失效容器。
  此项暂并入生命周期修复边界，不将与 Brain 缺口相关的自动入睡另计为独立中等缺陷。
- **限定范围：暂停 Brain 行为，不冻结整个实体。** U `EntityMaid.java:617–638` 的导航管理器、
  背包、好感冷却、日程位置和物品冷却在该 guard 外，应分别保留。AUD-49 / 50 的历史专项
  只覆盖新开页睡眠门和瞬间清路；旧说明不能作为上游允许 GUI 期间继续工作的依据。

修复使用主人当前 `openContainer` 及女仆 identity 派生 `isMaidGuiOpen`，避免 1.7.10 FML
先构造新容器、再关闭旧容器的顺序把新开启状态清零，也不会因未实际挂载的容器构造而暂停。
Brain / extra sensors 及原生 behavior selectors 暂停，导航、移动 / 看向 / 跳跃控制和外层背包等继续。
真实 FML 五页、配置页重建、炉持续 tick、睡眠 / 距离自动关闭及关闭后生产火把任务自然恢复通过，
42 项新检查及原有 69 项任务页回归通过，完整构建与边界见 `TESTING.md` 第 377 节。

### AUD-55：庭灯降低容量后拆放丢失旧储量

- 正常场景：容量为 100 时存入 80 P 点，配置容量改成 10；存档重载仍有 80，挖下物品仍有 80，
  但正常重新放置后只剩 10。`config/GeneralConfig.java:308–312` 允许上述非负容量值。
- L `tileentity/TileEntityMaidBeacon.java:105–110` 读档直接保留有限非负旧储量。
  `block/BlockMaidBeacon.java:195–198` → `item/ItemMaidBeacon.java:50–55` 完整写入掉落物。
  重放 `BlockMaidBeacon.java:135–151` 创建新 tile 后调用 `ItemMaidBeacon.loadSettings`，
  `ItemMaidBeacon.java:58–59` 却把旧储量交给普通 setter。
- L `TileEntityMaidBeacon.java:126–129` 用 `max(当前储量, 配置容量)` 作为上限；
  新实例当前储量为 0，因此导入 80 被截成 10。旧存档保护没有覆盖物品导入入口。
- U `item/ItemMaidBeacon.java:49–52` 调用 `loadData`，
  U `tileentity/TileEntityMaidBeacon.java:92–95` 直接恢复旧值，不按当前容量截断。
- 已核对目标 `net/minecraft/item/ItemBlock.java:229–240`：放块后直接调用 `onBlockPlacedBy`，
  不会预先把物品顶层 `StoragePower` 写入 tile；`world/chunk/Chunk.java:912–934`
  缺 tile 时调用 `createTileEntity` 创建新实例。
- 现有 `PORTING_TODO.md` 已明确“降容量时保留存档中的余量”；此为普通拆放的数据损失，
  不是配置容量本身或 1.7.10 的平台排除。

已新增 `restoreStoragePower`，用于 NBT / 物品导入时保留有限非负旧储量；负值、NaN 和无穷值归零。
普通充值仍走容量限制。未修复基线已在真实重放断言失败，修复后容量 10 / 0、上下半原生挖掘、
真实重放、NBT、单次掉落及储量守恒等 196 项通过；主分支合并后完整构建 / 同专项再次通过，
证据与边界见 `TESTING.md` 第 378 节。

### AUD-56：中 / 大型雕像没有居中于转换体积

- L `client/renderer/tileentity/TileEntityStatueRenderer.java:59–69` 的底座矩阵为
  `Scale(s) × Translate(0.5/s,1.5,0.5/s)`，XZ 原点恒为核心块内 `(0.5,0.5)`；
  `:82–83` 的女仆也固定从该点缩放，没有按尺寸 / 朝向平移。
- U 同名 `:126–152` 对中型设置 offset `1/4`、大型 `1/3`，按四向平移 `±offset×size`；
  `:92–120` 的实体绘制也补上相同 offset。
- L `item/ItemChisel.java:118–151` 的真实占用坐标与 U 的四向规则一致。
  北向中型 `x=[-1,0], z=[0,1]` 的格体中心相对核心应为 `(0,1)`，L 偏 `(+0.5,-0.5)`；
  北向大型 `x=[-2,0], z=[0,2]` 应为 `(-0.5,1.5)`，L 偏 `(+1,-1)`。
  其它朝向有相应偏移，普通凿制 2×4×2 / 3×6×3 雕像即可到达该 TESR。
- 此项只针对几何放置；雕像静态姿态、不运行完整实体动画的既定适配边界不扩大为新缺陷。

修复已让底座和女仆共用按尺寸及朝向计算的占用体积中心。真实凿制四尺寸 / 四方向 16 组，
以实际占用格均值构造独立参考，调用已注册生产 TESR 并严格比较 framebuffer；原生 / Angelica
均逐字节相同，完整构建和截图复核见 `TESTING.md` 第 381 节。

### AUD-57：雕像相对四向旋转顺序相反

- L `client/renderer/tileentity/TileEntityStatueRenderer.java:84–85` 使用
  `180 + facing×90`，而保存方向 `0=N/1=E/2=S/3=W`，东 / 西分别为 270° / 90°。
- U 同名 `:103–115` 使用东 90°、西 270°、北 180°、南 0°。
  外层北向到东向的相对变化为 -90°，L 却是 +90°，相对四向旋转顺序反向。
- 普通从黏土东 / 西面凿制有明显正背面的 SMALL 1×2×1 雕像即可隔离此项，
  使用同一照片比较四向，不依赖 AUD-56 的中 / 大型偏移。
  L `item/ItemChisel.java:105–112` 保存点击面的对应方向。
- 绝对画面朝向仍受模型及实体基准影响：U `client/renderer/entity/EntityMaidRenderer.java:180–181`
  调用父类 `setupRotations`；Gecko 的 `geckolib3/geo/GeoReplacedEntityRenderer.java:151,178,238–239`
  也读取 bodyYaw 并继续旋转。U `util/EntityCacheUtil.java:40–54` 不归零该角度；
  L `client/renderer/MaidPreviewRenderer.java:62–82` 没有相同实体基准层。
  固定基准无法消除相对四向顺序的反向，但本轮不据此声称东西绝对姿态均已复现 180° 错误。
- L `client/renderer/tileentity/TileEntityGarageKitRenderer.java:76–77` 已使用
  `180 - facing×90`；现有手办朝向修复记录没有覆盖雕像入口。此项不改变存档方向含义。

雕像已改为相同的相对四向旋转顺序，保存 facing 未变；与 AUD-56 一同完成双后端像素及截图专项，
同一照片在四尺寸 / 四向均通过。不据此声称本端静态预览与上游完整实体姿态逐层等价。

### AUD-58：命名扫帚没有准星悬停名称

- 正常入口：铁砧命名扫帚后放置，再近距离将准星指向它。
  L `item/ItemBroom.java:54` 已复制名称；
  `entity/item/AbstractEntityFromItem.java:21–38,84–93` 通过 DataWatcher / NBT 保存和同步。
- L `client/renderer/entity/RenderEntityBroom.java:21,31–56` 继承裸 `Render`，只绘制模型，
  没有任何名称绘制；`client/ClientProxy.java:404` 正常注册该 renderer。
- U `client/renderer/entity/EntityBroomRender.java:13,20–23` 继承 `LivingEntityRenderer`，
  明确允许准星指向的已命名扫帚显示名称；本端数据完整但缺显示调用。
- 目标 `net/minecraft/client/renderer/entity/Render.java:340–359` 已提供
  `func_147906_a(Entity,String,double,double,double,int)` 名称绘制，
  `RenderManager.java:114` 的 `field_147941_i` 提供准星目标；本端女仆也已使用该字段。
  无需引入现代文本或实体渲染 API，不属于声音 / 输入法 / 驱动验收边界。

已恢复此前完成但未合入的实现 `1a67742`，合入为 `a5e4aa6`。目标原生准星结果
`objectMouseOver.entityHit` 可识别非 Living 扫帚；命名标签使用原生 API，保持 GUI / 可见性 /
乘客和距离限制。原生及 Angelica 各 47 项和截图通过，证据见 `TESTING.md` 第 382 节。

### 本轮检查与验证边界

初审时五项均仅完成双端源码及真实注册 / 调用入口核对；当时尚未修改生产实现或运行新专项，
没有将推导场景描述为游戏内已复现。后续实现及验证按各条目追加。祭坛半透明等证据不足的候选未计入确认项。
初审文档按 `AGENTS.md` 进行差异、链接与一致性检查，没有为纯文档单独启动 Gradle 或游戏。
性能、系统 IME、真人听测、既定放弃项和第三方兼容边界继续保留。

## 第十二轮续查（2026-12-09，1124416）

### AUD-59：背包黑名单遗漏主副手和炉背包输入

- 阶段 P4，严重度中；已修复，完整构建及 46 项原生容器检查通过，见 `TESTING.md` 第 379 节。
- 触发：将 `minecraft:iron_ore` 配入 `maidBackpackBlacklist` 后打开女仆界面。
  储物格拒绝铁矿，但主手、副手及炉背包输入格仍接受；主界面的 Shift 插入还能优先进入空主手。
- L `entity/passive/MaidInventory.java:336–353` 默认分支对手部 `slot < EQUIPMENT_SLOTS`
  放行，只有储物格查黑名单；`gui/MaidContainer.java:35–36,127–128` 创建手槽并委托此方法，
  `:76` 的 Shift 插入沿用相同判断。
- L `gui/MaidBackpackContainer.java:78,94–108` 的炉输入槽只处理末件移除回调，没有黑名单校验；
  经 `MaidSlot` 调到目标 `net/minecraft/tileentity/TileEntityFurnace.java:415–417`，输入槽始终允许。
- U `entity/passive/EntityMaid.java:387–392` 的 `canInsertItem` 核对黑名单；
  U `inventory/handler/MaidHandsInvWrapper.java:16–17` 明确调用它。
  `inventory/container/MaidMainContainer.java:48–59` 与 `EntityMaid.java:1537` 将该 wrapper 接入手槽。
  U `inventory/container/backpack/FurnaceBackpackContainer.java:30–35` 的输入槽也明确调用同一校验。
- 本端已有黑名单配置、储物及拾取入口；这不是缺少现代 `canFitInsideContainerItems` 的平台边界。
  修复只限制新插入，不能因此删除配置变化前的物品或阻止取出；护甲等独立规则应按上游分别保留。
- 本轮另抽查日程消息、坐垫设置、命名牌、音效包消息、模型切换器、攻击名单和无线过滤容器，
  未确认其它独立新缺陷。炉燃料槽空桶差异与 1.7.10 缺少湿海绵有关，未另立功能待办。

修复将主副手与炉输入新插入统一交给既有黑名单；不删除旧物，不拦截取出，也不扩大护甲规则。
真实 `slotClick` / Shift、白名单开烧、旧物提取和 NBT 六场景 46 项通过，已合入主分支。

### AUD-60：护甲槽拒绝南瓜、头颅与 Forge 自定义装备

- 阶段 P4，严重度中；已修复，包含热键后续片，完整构建及 95 项扩展原生检查通过，见 `TESTING.md` 第 380 节。
- 正常入口：女仆主界面把南瓜或玩家头颅放入头槽，本端拒绝；自定义物品即使通过目标 Forge
  的装备 hook 也被拒绝。L `entity/passive/MaidInventory.java:336–350` 原先逐格仅核对
  `ItemArmor` 类型和 `armorType`，`gui/MaidContainer.java:38–42` 使用普通 `MaidSlot`。
- U `inventory/container/MaidMainContainer.java:74–80` 明确 `getMaxStackSize()=1`，并调用
  `stack.canEquip(equipmentSlot, maid)`；这不是纯渲染特性。L `client/renderer/entity/RenderMaid.java`
  已有头颅 / ItemBlock 头部渲染分支，不能将这些物品当作范围排除。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/item/Item.java:1205–1217` 提供
  `isValidArmor(ItemStack,int,Entity)`，默认头槽支持南瓜和头颅；同源 `inventory/ContainerPlayer.java:58–61`
  已使用该 hook。修复以女仆实体及实际 stack / NBT 调用它，并使用单件护甲槽。
- 南瓜 / 头颅可堆叠，不能只替换校验而沿用普通槽 64 上限；须验证实际点击和 Shift 的单件限制、
  错误槽拒绝、剩余数量守恒、四类普通装备及 Forge hook 的 NBT / 实体参数。

已使用 Forge 装备 hook 及四个单件护甲槽，既有转移逻辑尊重槽上限。五场景 67 项真实原生
点击 / Shift 检查覆盖上述规则，旧物提取、NBT 和黑名单独立策略均通过；已合入主分支 `fc8a56b`。
后续独立复核目标原生 `Container#slotClick` mode=2：空槽热键分支直接 `putStack` 整栈，
不检查 `getSlotStackLimit`，可将多个南瓜一次放进护甲槽。首片 67 项未覆盖热键，因此继续补齐实际插入入口。
后续片仅适配 `MaidArmorSlot` 的 mode=2，按单件上限拆分，余量留热键栏，旧装备入包或满包掉落一次；
保留原生拖动中断，普通手部 / 玩家槽不改。未修复基线真实失败，扩展八场景 95 项全部通过，
生产提交 `06b4c12` 已合入为 `470301f`。原生 mode=0 / 1 / 5 已尊重槽上限，mode=3 / 4 / 6 不向槽插入，
未为这些路径增设重复生产拦截；实际左右拖动和双击提取也有回归检查。

## 第十三轮续查（2026-12-09，d140c15）

### AUD-61：女仆和妖精刷怪蛋方块生成丢失铁砧名称

- 阶段 P2 / P3，严重度低；已修复，完整构建与 146 项原生检查通过，见 `TESTING.md` 第 383 节。
- 真实触发：铁砧命名女仆蛋或妖精蛋，对地面使用生成实体。本端方块分支未复制名字，
  与妖精蛋已有实体交互分支的行为也不一致。
- L `item/ItemMaidSpawnEgg.java:57–70` 和 `item/ItemFairySpawnEgg.java:81–99` 创建 / 初始化后
  直接加入世界，不读取 `hasDisplayName`；妖精仅实体交互 `:40–41` 已复制名称。
- U `init/InitItems.java:82` 的女仆蛋注册为 `ForgeSpawnEggItem`；U `item/ItemFairySpawnEgg.java:16`
  继承同类，仅重写 `spawnOffspringFromSpawnEgg`，未重写方块使用入口。
- 精确 Forge `1.20.1-47.2.0` sources 中 `ForgeSpawnEggItem` 不重写 `useOn`，
  对应 `SpawnEggItem` / `EntityType` 补丁不移除命名链。Mojang 官方 1.20.1 client JAR、官方 mappings
  和字节码核对 `SpawnEggItem#useOn:58–94` 将原 stack 交给 `EntityType#spawn`；
  `EntityType#createDefaultStackConfig:368` → `appendCustomNameConfig:375–379` 在有自定义名时
  调用 `entity.setCustomName(stack.getHoverName())`。妖精初始化的 Rick 彩蛋先于默认 stack 配置，
  因此显式蛋名应覆盖随机初始化名。上述外部只读材料保存在 `_work/upstream-round13-audit`，未改 `ref/`。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/item/ItemMonsterPlacer.java:83–85` 同样在方块生成时
  复制蛋名；`entity/EntityLiving.java:1076` 已有 `setCustomNameTag`，`:340,374` 保存 / 读取名称。
  不需引入现代文本 API；修复应在既有初始化完成后、加入世界前复制名称。
- 本轮另核对墓碑容量预检 / 掉落拒绝保护和召唤箱延迟生成，前者已有生产保护，后者属于明确的
  P2 适配边界，未重复计入新缺陷；主人转换及存储恢复未确认独立新差异。

未修复基线已用原生铁砧实际输出及真实方块用物复现缺失名称。修复在初始化完成后、加入世界前
复制显式蛋名，妖精无名时仍保留原生随机 Rick 路径；生存 / 创造、无名 / 命名、侧面 / 上面、
NBT 及 Forge 拒绝 / 碰撞失败守恒 14 场景 146 项通过。独立提交 `e3d43e6` 已合入为 `e78612d`。

### AUD-62：两类刷怪蛋没有发射器生成行为

- 阶段 P2 / P3，严重度中；已修复，完整构建及 30 场景 476 项通过，见 `TESTING.md` 第 384 节。
- 正常场景：将女仆蛋或妖精蛋放入普通发射器，通电。L 没有为两类物品注册发射器行为，
  目标 `BlockDispenser.java:32,169` 查不到对应项即走 `BehaviorDefaultDispenseItem`，只抛出物品。
- U 两类蛋均经 `ForgeSpawnEggItem` 构造加入 `MOD_EGGS`；精确 Forge 1.20.1-47.2.0 sources
  `ForgeSpawnEggItem.java:75–93` 定义 `DEFAULT_DISPENSE_BEHAVIOR`，以原 stack 和 `MobSpawnType.DISPENSER`
  调用 `EntityType#spawn`；`:99–115` 的 `CommonHandler` 为每个 mod egg 注册该行为。
- 本端全 `src/main/java` 没有对这两类蛋的 dispenser 注册；已有战利品填入发射器只关乎容器内容，
  不能替代物品触发时生成行为，也没有将该功能明确排除。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/init/Bootstrap.java:128–150` 已有原生刷怪蛋
  dispenser 行为参考，`BlockDispenser.dispenseBehaviorRegistry` 支持注册自定义物品行为。
  修复应分别核对上游发射器的命名 / 消费 / 失败语义，验证真实 tile 红石脉冲与六方向，
  不将普通玩家用物的取消 / 碰撞规则直接套入发射器。

### AUD-63：两类刷怪蛋没有液体右键生成入口

- 阶段 P2 / P3，严重度低；已修复，完整构建及 28 场景 273 项通过，见 `TESTING.md` 第 385 节。
- 官方 1.20.1 `SpawnEggItem#use:99–128` 用 `SOURCE_ONLY` 射线寻找 `LiquidBlock`，核对权限后
  交 `EntityType#spawn`，原 stack 的名称配置仍生效；Forge 子类没有覆写掉该入口。
- L 两类蛋继承普通 `Item` 且均未覆写 `onItemRightClick`，对液体右键只返回原 stack，不生成实体。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/item/ItemMonsterPlacer.java:100–164` 已提供
  `getMovingObjectPositionFromPlayer(...,true)`、`BlockLiquid`、`canMineBlock` / `canPlayerEdit`、
  名称复制及生成参考。应使用目标原生用物入口验证命中、权限及消费，不引入现代 raycast API。

### AUD-64：两类刷怪蛋不能设置原生刷怪笼

- 阶段 P2 / P3，严重度低；已修复，完整构建及 14 场景 160 项通过，见 `TESTING.md` 第 386 节。
- 官方 1.20.1 `SpawnEggItem#useOn` 的起始刷怪笼分支识别 `Blocks.SPAWNER` / `SpawnerBlockEntity`，
  调用 `setEntityId`，标记与发送方块更新，再消费一枚蛋；该分支由两类 Forge 蛋继承。
- L 两类蛋没有刷怪笼分支，仍按普通方块邻格生成实体；未为目标 tile 写入实体注册名。
- 目标 `build/rfg/minecraft-src/java/net/minecraft/tileentity/TileEntityMobSpawner.java:83` 提供
  `func_145881_a()`，`tileentity/MobSpawnerBaseLogic.java:62` 提供 `setEntityName`。实体名必须来自
  `EntityList` 实际注册，不能把现代 registry ID 或裸类名直接写入目标 NBT。
- 需分别核对现代和目标的外层权限 / 创造模式处理，真实玩家用物、tile NBT / 重载与实际生成
  证明接线，不能只测试 setter；本轮没有把上述继承入口列作代际范围排除。

AUD-62 / 63 / 64 的独立提交 `84a7b24` / `8e5576c` / `3241f81` 已合入主分支。
发射器和液体按精确上游的 Forge 取消语义消费；刷怪笼使用实际目标注册名并保留旧属性 / 候选。
各专项通过不外推为现代 NBT schema 或固定发布包已通过，后续差异单独登记。

## 第十四轮续查（2026-12-09，053993d）

### AUD-65：刷怪蛋遗漏 EntityTag 目标解析与属性配置

- 阶段 P2 / P3，严重度中；已修复，完整构建及 33 场景 133 项通过，见 `TESTING.md` 第 387 节。
- U 两类蛋继承 `ForgeSpawnEggItem#getType`；Forge `1.20.1-47.2.0` 的
  `SpawnEggItem.java.patch` 保留 `EntityTag.id` → `EntityType.byString`，未知值回落默认类型。
  官方 `SpawnEggItem-1.20.1.javap.txt` 的 `a(qr)` 0–61 字节码也确认这一流程。
  该解析共同服务方块、液体、发射器和刷怪笼，不是仅保存无效自定义字段。
- U `EntityType#createDefaultStackConfig` → `appendDefaultStackConfig` 先追加栈名再追加
  `updateCustomEntityTag`，生成初始化后执行配置。官方 `EntityType` 字节码确认完整快照与
  `EntityTag` 递归合并再 load，并按实体 `onlyOpCanSetNbt` 和玩家 OP 身份限制特殊实体配置。
- L 两类方块入口及新增液体 / 发射器固定 `new EntityMaid/EntityFairy`，仅复制栈名；
  `SpawnEggSpawner` 同样只读取蛋的固定 class。没有解析 `EntityTag.id` 或合并实体属性。
- 目标 `EntityList.stringToClassMapping` / `createEntityByName`、`Entity#writeToNBT/readFromNBT`、
  `NBTTagCompound#func_150296_c/getTag/setTag` 均可承担这一契约。注册名及 NBT 字段需使用 1.7.10
  真实格式，不将现代 `minecraft:cow`、JSON 名称或 UUID int[4] 直接视为目标已支持。
- 精确官方 `EntityType` 在 load 前调用 `setUUID(old)`，但官方 `Entity#load` 随后读取输入 UUID，
  实际不能阻止显式 UUID 覆写；不据表面代码宣称 UUID 受保护。本端使用原生 UUID 字段验证。
- U `ItemFairySpawnEgg#spawnOffspringFromSpawnEgg` 先通过 `spawnsEntity` 核对解析类型，
  随后独立创建幼年妖精、仅复制栈名，没有默认 EntityTag 属性配置。该入口只应补解析类型门控，
  不能复用普通生成的属性合并而改变上游行为。

`SpawnEggEntityData` 统一解析实际注册名（含有对应目标注册的 mod 冒号名）、初始化 / 声音和
栈名后递归 NBT 配置。生物、矿车和落沙采用目标可用 API；普通原生名和目标 schema 有效，
没有增加现代字段自动转换。`15d9b7f` 已合入为 `c251413`，四种入口、未知目标回退、属性别名、
权限实体、显式 UUID 与妖精子代类型门控通过专项；地面碰撞 / 偏移 / 取消消费另列 AUD-68。

### AUD-66：照片恢复忽略实际点击点

- 阶段 P2，严重度低；已修复，完整构建和写入 / 重载专项通过，见 `TESTING.md` 第 388 节。
- U `item/ItemPhoto.java:40,73–75` 将 `UseOnContext#getClickLocation` 的绝对 xyz 交给女仆 `setPos`。
  L `item/ItemPhoto.java:28–30,47–50` 已收到原生 hitX / hitY / hitZ，但固定使用方块中心和 y+1。
- 目标 `ItemStack#tryPlaceItemIntoWorld`、`ItemInWorldManager#activateBlockOrUseItem` 原样传入点击点，
  不需要新增坐标类型。宽阔方块上点击边缘即可观察位置不同；碰撞和重复 UUID 保护为独立策略。

独立提交 `1292476` 已合入为 `5dd6a6f`；以原生 `ItemInWorldManager` 验证偏心点击
`42.25/80/32.75`、中心跨维恢复、碰撞及重复 UUID 失败时完整源 NBT / 数量保持。

### AUD-67：手办方块缺少黏土敲击 / 破坏粒子

- 阶段 P5，严重度低；已修复，完整构建及原生 / Angelica 客户端专项通过，见 `TESTING.md` 第 390 节。
- U `block/BlockGarageKit.java:131–149` 的客户端扩展明确以 `Blocks.CLAY` 生成 hit / destroy 粒子。
  L 同类没有相应覆盖；目标 `EffectRenderer#addBlockHitEffects` / `addBlockDestroyEffects`
  回退使用手办方块自身图标。
- 目标 Forge `Block#addHitEffects` / `addDestroyEffects` 已提供 hooks，项目 `BlockAltar` 有实例，
  不属于现代粒子系统缺失导致的不可移植差异。

独立提交 `3004996` 已合入为 `a4f3050`，只增加 `@SideOnly` 客户端 hooks。
六面命中使用完整黏土盒采样和对应纹理，破坏委托原生黏土 4×4×4 碎片；没有改模型 / 材料属性。

### AUD-68：刷怪蛋地面位置与碰撞 / 取消消费偏离原生继承语义

- 阶段 P2 / P3，严重度中；已修复，完整构建及地面 28 场景 246 检查通过，见 `TESTING.md` 第 389 节。
- 官方 1.20.1 `SpawnEggItem#useOn` 按点击块 collision shape 是否为空选原格 / 邻格，
  再交 `EntityType#spawn(...,true,目标不同且点击UP)`。`EntityType#getYOffset` 从 y+1
  向下与方块形状相撞，普通侧面最多下降 1，顶面邻格查询向下延伸、最多下降 2。
- L 原入口以 `Block#isReplaceable` 选格，固定整数 y，并对实体 / 方块碰撞拒绝；
  上游没有上述实体碰撞拒绝。Forge 取消加入后 `spawn` 仍返回已创建实体，调用者仍消费一枚，
  L 此前按 `World#spawnEntityInWorld=false` 回滚数量。
- 目标 `Block#getCollisionBoundingBoxFromPool`、`World#func_147461_a`、
  `AxisAlignedBB#calculateYOffset` 可适配形状偏移，不需要现代碰撞类。
  AUD-61 / 65 已有的“碰撞失败 / join取消保留数量”断言是旧本端规则，须按此精确来源更新，
  不得把旧绿灯用作上游行为证据；历史运行及其当时范围继续保留。

独立提交 `3e372dd` 已合入为 `11d066e`。共享位置入口由地面、液体、发射器分别传入上游对应偏移参数；
地面专项覆盖双蛋上下 / 侧半砖、torch、snow、fence、实体重叠、阻挡目标及 Forge 取消。
`EntityTag` 的旧地面反向断言已更新并重跑，33 场景 133 项通过，独立提交 `223d77d` 已合入为 `eee33f2`。

本轮还检查了“刷怪笼缺少权限门控”候选，但没有立为缺陷。精确官方
`ServerGamePacketListenerImpl#handleUseItemOn` 在进入 `ServerPlayerGameMode#useItemOn` 前检查
`ServerLevel#mayInteract`；Forge 对应 patch 也保留该检查。目标 `NetHandlerPlayServer` 同样在调用前
检查 `isBlockProtected`。只读 `SpawnEggItem#useOn` 本体会遗漏外层保护，故相关试验改动已撤销；
只直调 ItemInWorldManager 的 14 场景 164 项试跑不能用作真实数据包入口绕过权限的证据。

本轮只读续查另覆盖 PowerPoint、Trumpet、ServantBell、Camera、Photo / Film、Broom、Chisel、
FoxScroll，以及 GarageKit / Scarecrow / Bookshelf / Keyboard / Joy 普通交互入口。
对照既有 AUD-01–65 和平台边界后，确认上列两项新普通入口差异；没有据此声明其它领域等价。

## 第十五轮续查（2026-12-09）

### AUD-69：P 点跟随查询时钟被原生世界重复推进

- 阶段 P2，严重度低；已修复，真实 World 更新 7 场景 1207 项和完整构建通过，见 `TESTING.md` 第 392 节。
- U `entity/item/EntityPowerPoint.java:39,143–147,166–192` 使用自己声明的 `tickCount`，
  隐藏父类字段；跟随检查后才增加一次。`followingTime` 比较此时钟减 20 再加实体 id 余数。
- L `entity/item/EntityPowerPoint.java:94–141` 使用 `ticksExisted`，但目标 `World#updateEntityWithOptionalForce`
  在 `onUpdate` 前已经增加该原生字段；实体末尾又增加一次，导致查询周期及首轮相位偏移。
  单独删除末尾增加也会留下首 tick 相位差，应保留上游独立时钟顺序。
- P 点死亡掉落 / 吸引玩家链可达；6000 tick 寿命使用独立 age，不将计时修复扩大为寿命变更。

基线真实 World 更新在实体 id 余数 0 的第 11 tick 提前选中玩家（上游相位应为 22），
`_work/power-point-follow-evidence/baseline.log` / `run-1796816823568/result.txt=FAIL`。
修复引入独立 `followClock`，完整构建 / 专服 `POWER_POINT_FOLLOW_PASS scenarios=7 checks=1207`
通过，`run-1796817461368/result.txt=PASS`；提交 `461b17d` 已合入为 `062b36a`。

### AUD-70：刷怪蛋落点查询遗漏实体碰撞表面

- 阶段 P2 / P3，严重度低；已修复，地面 34 场景 300 项、发射器 34 场景 544 项及完整构建通过，
  见 `TESTING.md` 第 391 节。
- 官方 `EntityType#getYOffset` 调用 `CollisionGetter#getCollisions(null,query)`；精确字节码
  `clw#c` 将实体碰撞与方块形状合并，`EntityGetter cmd#b(null,...)` 使用膨胀 1e-7 的查询和
  `EntitySelector.CAN_BE_COLLIDED_WITH`。Boat `canBeCollidedWith` 为 true，普通 Entity 默认为 false。
- L AUD-68 的 `position` 只调用 `World#func_147461_a` 查方块；目标中可碰撞船的表面应能抬升位置。
  普通生物重叠场景不会暴露此差异，不能拿它排除所有实体碰撞。
- 目标 `Entity#getBoundingBox` 默认为 null，`EntityBoat` 返回实体碰撞盒；已据此适配活实体表面。
  真实原生用物负基线在活船高度处失败，修复后保留普通生物重叠和液体 / 向上发射器不偏移。
  独立提交 `fc8c709` 已合入为 `4c7c6f9`。

### AUD-71：坐垫与扫帚的已命名命名牌无法交互

- 阶段 P2，严重度低；已修复，真实玩家交互 18 场景 139 项及完整构建通过，见 `TESTING.md` 第 393 节。
- U `AbstractEntityFromItem` 继承 LivingEntity；`EntityChair#interact:108–110` 潜行时先调用
  `ItemStack#interactLivingEntity`，消费交互即不打开设置。`EntityBroom#interact:195–205` 在
  非乘坐路径返回父交互，玩家后续物品交互可达。
- 官方 1.20.1 `NameTagItem` 字节码允许已命名栈作用于非玩家 LivingEntity，活体服务端改名 / 扣一枚；
  已死目标仍返回 sidedSuccess，但不改名 / 不扣栈。不能把存活 gate 扩大为整个交互返回 false。
- L 两载具继承普通 Entity；目标 `EntityPlayer#interactWith` 只对 EntityLivingBase 触发后续
  物品交互，`ItemNameTag#itemInteractionForEntity` 还进一步要求 EntityLiving。现有命名物品放置
  复制名称不等于补齐已放置载具命名；目标已有同步名称、NBT 与恢复掉落名可复用。
- 本项适配已确认的原生命名牌行为；不将任意第三方旧式 LivingEntity item callback 宣称为可自动重定向。

独立提交 `bf545f0` 已合入为 `c37dc1a`。名称同步、实体 NBT、恢复物品与实际回收掉落沿用原有机制。
命名只进入坐垫潜行优先分支及扫帚上游真实物品回退分支；普通点击的乘坐优先保留。
已骑其它实体玩家点击空扫帚的换乘条件另列 AUD-72，不通过扩大命名入口掩盖该差异。

### AUD-72：玩家已骑其它实体时不能换乘空扫帚

- 阶段 P2，严重度低；已修复，20 场景 152 项及完整构建通过，见 `TESTING.md` 第 394 节。
- U `EntityBroom#interact` 检查玩家不潜行、扫帚自身不是乘客且控制乘客不是玩家，
  再调用 `Player#startRiding`；没有拒绝已骑其它实体的玩家。
- 精确官方 `Entity#startRiding` 在目标资格、循环和容量检查通过后先停止旧骑乘，再接入新载具。
  目标 `Entity#mountEntity` 同样能清除旧关系并换乘。
- L 原乘坐条件额外要求 `player.ridingEntity == null`，拒绝此普通可达操作。
  本项对齐空扫帚换乘；1.7.10 单乘客平台不据此宣称具备现代多乘客机制。

独立提交 `4fdcb32` 已合入为 `a7ee649`。有效负基线在 18 个旧场景通过后于换乘断言失败；修复沿用目标原生换乘机制。

### AUD-73：P 点投掷被 Forge 取消生成时不消费也不计使用

- 阶段 P2，严重度低；已修复，8 场景 66 项及完整构建通过，见 `TESTING.md` 第 395 节。
- U `ItemPowerPoint#use` 在 `addFreshEntity` 后无条件结算物品使用统计和非创造数量，
  不以加入世界返回值提前退出。
- L `ItemPowerPoint#onItemRightClick` 在 `spawnEntityInWorld` 返回 false 时直接返回原栈，
  Forge `EntityJoinWorldEvent` 取消实际投掷实体可触发此路径。
- 应保留取消后的世界拒绝结果，同时按上游消费生存物品及结算使用；原生玩家负责创造数量恢复和末枚清槽。

精确 Forge 47.2.0 的 `PersistentEntitySectionManager#addEntity` patch 在添加前发出 join 事件，取消返回 false，
由 `ServerLevel#addFreshEntity` 传回；上游物品忽略该返回值。目标 `World#spawnEntityInWorld` 同样有取消返回 false。
独立提交 `8d32abc` 已合入为 `0138ca6`；不改投射物进入世界的否决结果。

### AUD-74：坐垫与扫帚放置被 Forge 取消生成时额外保留物品

- 阶段 P2，严重度低；已修复，18 场景 167 项及完整构建通过，见 `TESTING.md` 第 396 节。
- U `ItemChair#useOn`、`ItemBroom#useOn` 均在成功创建候选后忽略 `addFreshEntity` 返回值，
  播放放置音效、shrink 并返回成功。L 对应 `onItemUse` 在加入取消时提前返回 false。
- 此前“取消保留”的本端保护记录不是上游既有行为；本项补齐消费，保留 Forge 对世界加入的否决。
  方块交互在外层取消时仍不创建候选 / 不消费，不能把两层取消混淆。

独立提交 `14aa1da` 已合入为 `9b85d1c`。有名 / 无名、生存 / 创造、末枚和坐垫模型设置、
源物品与候选 NBT 通过原生方块用物检查；不改变本片以外的碰撞 / 放置位置规则。

### AUD-75：妖精幼体加入取消时额外保留蛋，显式命名时序提前

- 阶段 P2 / P3，严重度低；已修复，16 场景 205 项及完整构建通过，见 `TESTING.md` 第 399 节。
- U `item/ItemFairySpawnEgg.java:39–46` 依次正常初始化 / 强制幼年、加入、显式命名、非创造 shrink，
  返回 `Optional.of`，没有用加入返回值中断。普通 `Mob` 右击的重要交互入口会调用该方法。
- L 同文件原 `:45–50` 先复制名称，再在 `spawnEntityInWorld=false` 时返回 false，导致 join 监听器
  观察到过早的显式名，且取消加入时交互失败并保留生存物品。AUD-38 的旧专项曾断言该差异，不能作为保留依据。
- 精确 Forge 47.2.0 的加入事件取消发生在索引插入前；本端 Forge 同样拒绝世界加入。
  修复保留该否决结果，仍按上游结算后续命名 / 消费 / 成功；外层 `EntityInteractEvent` 取消独立保持不创建 / 不消费。

独立提交 `2f7a0ab` 已合入为 `ed28ba6`。真实 `EntityPlayerMP#interactWith` 验证末枚清槽、
创造副本、正常 / 取消名称快照、候选 NBT 及世界索引；未用内存网络玩家宣称实际 socket 或客户端预测通过。

### AUD-76：坐垫设置额外要求坐垫主人

- 阶段 P2 / P4，严重度低；此处保留初审时的“修复 / 验证中”历史措辞，完成状态见本节末。
- U `entity/item/EntityChair.java:108–117` 潜行物品交互回退后为任意玩家发送开页；
  `network/message/ChairModelMessage.java:51–76` 按实体类型和 chairChangeModel / 创造结算，没有 owner gate。
- L `EntityChair#interactFirst:139` 和 `network/ChairModelMessageHandler.java:38` 的 `canConfigure` 拒绝
  陌生玩家开页与保存。原生 `ChairContainer` 自身只检查存活 / 距离，不存在第三道归属限制。
- 普通复现：A 放置坐垫，B 潜行空手点击并修改设置；上游可达，本端不打开。历史文档描述过 owner 校验，
  没有证明用户要求保留该差异。破坏 / 回收权限是上游独立配置，不随本项扩大。

### AUD-77：普通宠物自动登座多出驯服 / 主人 / 十 tick 限制且扫描范围不符

- 阶段 P2 / P3，严重度低；此处保留初审时的“修复 / 原生专项中”历史措辞，完成状态见本节末。
- U `EntityChair#pushEntities:86–94` 每次 LivingEntity 推挤检查无坐姿、无载具且无乘客的 `TamableAnimal`，
  扫描盒只向上扩 0.5 格；不检查已驯服或坐垫主人。精确原生 startRiding 及 Forge 乘坐事件不增加此归属限制，
  上游 `event/maid/MaidMountEvent` 的 rideable 检查只作用于女仆。
- L `EntityChair#onUpdate:114–128` 每十 tick 扫描，额外要求已驯服 / 同主人，遗漏候选乘客检查；
  `boundingBox.expand(0,0.5,0)` 同时向下扩展。野生狼或 B 主人的狼接触 A 坐垫会被永久拒绝，
  同主宠物瞬时接触还可能错过，而下方候选可能被误抓。
- 本项普通宠物规则可用目标原生 AABB / 单乘客关系适配；女仆额外活动 / 受伤条件的最终日程行为另行核对，
  不把既有 Brain 适配记录当作完全等价证明。

AUD-76 已移除两处配置 owner gate：`EntityChair#interactFirst` 允许陌生玩家打开实际设置容器，
`ChairModelMessageHandler` 保留距离 / 存活 / 格式 / 配置开关 / 创造检查但不再比较主人；回收权限不变。
真实 FML 窗口与服务端队列共 15 场景 98 项通过，详见 `TESTING.md` 第 401 节，提交 `c979f80` 已合入。

AUD-77 已将普通 `EntityTameable` 扫描改为每 tick、仅向上扩 0.5 格，并过滤已有载具或乘客；
野生 / 异主狼首个真实 World 更新可登座，提交 `08b4f26` 已合入。

### AUD-78：女仆坐垫生命周期的坐垫侧额外门控

- 阶段 P2 / P3，严重度低；已修复并通过真实 World 更新专项。
- U `entity/item/EntityChair#pushEntities` 每 tick 只筛除坐姿、已有载具或已有乘客的 `TamableAnimal`；
  坐垫自身不检查女仆的 cadence、驯服状态、坐垫 owner、hurtTime 或 Schedule activity，也不在自身 tick 里因这些条件踢下座。
  `MaidMountEvent` 仍单独阻止不可骑乘女仆；`MaidUpdateActivityFromSchedule` / Brain 负责 RIDE_WORK、Panic 和工作点生命周期。
- L `EntityChair#onUpdate` 原先每十 tick 扫描，女仆还要求已驯服、owner 匹配、无伤且 IDLE，并在坐垫 tick 中重复踢下座；
  这些坐垫侧条件已移除。保留 1.7.10 中为原生 owner-dismount boarding cooldown 提供的本地代理，以及 rideable / 坐姿安全条件。
- 负基线 `_work/chair-pets-smoke/run-1796828520233/result.txt=FAIL` 首个女仆 cadence 场景被旧十 tick 门控拒绝；
  修复后 `_work/chair-pets-smoke/run-1796829911342/result.txt=PASS`，`CHAIR_PETS_PASS scenarios=21 checks=145 nativeWorldUpdates=21`。
  JDK `25.0.5.1+2` 的 `spotlessApply build runServer` 成功，提交 `9a5e73a` 已合入。
- 该专项用真实 World 更新与女仆状态夹具验证坐垫入口；未把人工伤害听测、完整自然 Brain 路径、真实 socket、性能或 Java 17 整包运行写作已验收。

### 接续核对（2026-12-10）：娱乐座位日程与刷怪蛋目标坐标 API

- U `entity/item/EntitySit#tickMaid` 每 20 tick 先结算好感，IDLE 保留任意娱乐座位；WORK 由
  `IMaidTask#canSitInJoy` 决定，默认 false，`entity/task/TaskBoardGames` 对 `Gomoku` 返回 true。
  L 补齐相同扩展点并移除棋局座位上固定要求棋局任务 / WORK 的旧检查；真实专服 marker
  `DEDICATED_JOY_SEAT_LIFECYCLE_PASS cases=3 idleAnyJoy=true workOptIn=true cadence=20` 已通过。
- U `EntityChair#interact` 普通分支明确要求空坐垫且 `!player.isPassenger()`。本端
  `player.ridingEntity == null` 正是目标映射，应保留；原生玩家夹具确认原坐垫乘坐关系保持、目标空坐垫不载人。
  不能把扫帚允许换乘的规则套用到坐垫。
- 目标 `Entity#setPosition` 不自动加 `yOffset`，`setLocationAndAngles` 会自行加一次。
  L `SpawnEggEntityData.position` 的初始碰撞查询已补 `-ySize`，最终调用移除重复 `+yOffset` 并补 `-ySize`。
  已核对目标反编译源，JDK 25 地面专项 34 场景 300 项通过；普通女仆 / 妖精的零偏移不能证明非零分支，
  原生 Boat 非零偏移 probe 在此记录时尚待构建 / 执行。
- Et Futurum join hook 拒绝原生旧船时已自动创建替代船，旧专服夹具又另造一艘且漏清自动船，
  造成下一场景落在 `100.862503` 的船箱顶。本次仅修正夹具复用 / 清理，不改变妖精 resize。

当前正式 dirty JAR 的 Java 17 完整 GTNH 专服 write / read 双阶段均 PASS，
目录 `_work/maid-dedicated-acceptance/java17-20261210-104307-184/`，SHA、命令及 marker 见 `TESTING.md` 第 404 节。
该次运行不含之后新增的非零偏移 probe；当前新客户端尚未通过，不声明本轮固定包双端验收完成。

后续直接证据见 `TESTING.md` 第 405 节：非零 `yOffset` 原生 Boat probe 已重新构建并在
`_work/maid-dedicated-acceptance/java17-20261210-132922-575/` 的 Java 17 完整专服执行，普通地板与下半砖
实际箱底检查均通过，marker 为 `DEDICATED_SPAWN_EGG_Y_OFFSET_PASS nativeBoat=true floor=true lowerSlab=true`；
write / read 均 PASS，生产 SHA 仍为第 404 节的 `8931A782…E4717CF`。

本轮完整客户端首跑停在旧粒子夹具的 dispatcher 总数 64 断言。Et Futurum boundedparticles 注入可与原
dispatcher 重复调用自定义 hook，失败日志没有给出实际数量；夹具已区分单次 hook 的严格 64 与 dispatcher
实际 `n` 次委托的 `64*n` 并重新构建，尚待完整客户端重跑。接续两个上游差异候选仍在修复 / 验证，未登记为已完成。

### AUD-79：载具中键复制额外带上实体自定义名

- 阶段 P2，严重度低；生产已修改，完整构建、20 场景专项及 Java 17 完整专服中的中键 / 回收检查通过；整包整体仍在接续，见 `TESTING.md` 第 406 节。
- U `entity/item/AbstractEntityFromItem.java:141–143` 的 `getPickedResult` 直接返回 `getKilledStack()`；
  `:78–87` 的 `killEntity` 才把实体自定义名写入回收掉落物。坐垫基础栈仍保留模型等设置。
- L `AbstractEntityFromItem#getPickedResult` 原先对 `createDrop()` 结果写入自定义名，
  `attackEntityFrom` 又复用该方法回收；造成中键选取与回收都带名。
- 触发：创造玩家对已命名扫帚 / 坐垫执行正常中键选取。本端旧实现得到命名物品，上游得到基础栈；
  真正潜行攻击回收则两端均应保留名称。现将名称复制限定到回收分支，选取仍保留坐垫设置 NBT。
- 新断言将原生 Forge pick-block 入口、实体 NBT 重载和真实回收分开检查；Java 17 整包首跑已输出
  `DEDICATED_VEHICLE_PICK_RECOVERY_PASS cases=6 nativePick=true unnamedPick=true namedRecovery=true`。

### AUD-80：扫帚自动登座扫描盒由单向扩展误为双端扩大

- 阶段 P2 / P3，严重度低；已修复，完整构建及 Java 17 完整包中的五方向原生登座检查通过，见 `TESTING.md` 第 406 节。
- U `entity/item/EntityBroom.java:128` 的 `getBoundingBox().expandTowards(0.5,0.1,0.5)` 只延伸正方向盒边。
- L `EntityBroom#tickPassenger` 原用 `boundingBox.expand(0.5,0.1,0.5)`，在 1.7.10 中同时减小 min / 增大 max，
  额外扫描负 X / Z 外侧和下方候选。目标原生 `AxisAlignedBB#addCoord` 按分量符号仅延伸一端，才对应上游 API。
- 触发：同主且满足原有登座条件的女仆在扫帚负 X 或负 Z 侧，身体盒位于原扫帚盒外、但落在旧双端扩大区内；
  旧实现会自动登座，上游该次查询不应选中。现改用 `addCoord(0.5,0.1,0.5)`，不改变其它归属 / 生命周期条件。
- 当前控制器补充中心、正 X / Z、负 X / Z 五场景真实 World 更新并核对双向乘客关系。首跑因夹具漏预载 Z=40 区块，
  原生 World 的 32 格更新门控跳过扫帚；仅修正预载后重新完整构建 / 打包通过，整包重跑已输出
  `DEDICATED_BROOM_BOARDING_BOUNDS_PASS cases=5 nativeWorld=true centre=true positiveXZ=true negativeXZ=false`。
  后续既有取消放置场景因同 tick 死亡回收物未移出场地而失败；夹具修正及再次完整构建为当时记录，后续整体 write / read 及客户端通过结果见第 408、416、426 节。

两项是独立于坐垫玩家换乘规则的新差异。上游坐垫仍要求 `!player.isPassenger()`，
本端 `player.ridingEntity == null` 保持；本节没有恢复已撤销的“坐垫应允许已乘坐玩家换乘”判断。

### AUD-81：空白照片凿制被拒绝，缺失实体类型的雕像误绘默认女仆

- 阶段 P2 / P5，严重度低；已修复，JDK 25 完整构建与有 / 无 Backhand 客户端专项通过，见 `TESTING.md` 第 407 节。
- U `item/ItemChisel#useOn` 只要求主手凿子、副手照片和黏土；`genStatueBlocks` 即使读取空 MaidInfo 也创建雕像。
  `client/renderer/tileentity/TileEntityStatueRenderer` 先绘底座，仅 `EntityType.byString(id)` 成功后绘实体。
- L `ItemChisel#onItemUse` 与库存照片回退额外要求非空数据；TESR 原先无类型检查，直接按模型键或默认女仆绘制。
  普通玩家拿新空白照片凿黏土被拒绝，仅删除用物门控又会产生上游没有的默认女仆。
- 已允许空白照片凿制，并以目标原生 `EntityList` 注册 ID 控制女仆渲染。上游相机显式补 ID；
  本端新照片同样保存实际注册名，完整旧快照按 UUID、MaidSkin、MaidFlags、MaidExperience 字段签名补 ID，
  迁移返回副本，不改源照片或 tile NBT。空白、局部、未知 ID 不绘女仆。
- 保留当前相机只接收 EntityMaid 的范围；没有新增通用第三方实体照片系统。16 个原尺寸 / 朝向像素检查与
  四种空白照片原生用物、有效 / 无效 ID、历史照片 / tile 正控均在有 / 无 Backhand 下通过。

### AUD-82：娱乐座位把当前 PANIC 当作日程，棋局另有任意超时

- 阶段 P3，严重度中；已修复，JDK 25 完整构建和 Java 17 完整 GTNH 专服双阶段通过，见 `TESTING.md` 第 408 节。
- U `entity/item/EntitySit.java:83–103,117–122` 每 20 tick 结算好感并读取 `getScheduleDetail`，
  IDLE 保留任意娱乐座位，WORK 按任务 `canSitInJoy` 决定；
  `entity/passive/EntityMaid.java:2233–2246` 的日程细节来自 DAY / NIGHT / ALL 和世界日间时间，与 Brain 活动独立。
- U `MaidPanicTask:31–40` 在 hurt 或 hostile 时激活 PANIC，但 `MaidRunAwayTask:27–33` 的真实离座入口
  继承 `SetWalkTargetAwayFrom:24` 的 `NEAREST_HOSTILE / VALUE_PRESENT` 条件；只有受伤而无 hostile 时不会因此逃跑下座。
  `MaidBoardGameTask` 只负责找棋盘与开始坐下，`MaidGameRecordManager` 仅维护棋局状态，没有坐满 6000 tick 自动离座规则。
- L `EntitySit#tickMaid` 除 20 tick 的 `getBaseActivity` 检查外，普通娱乐座位还有 PANIC / hurt / 坐姿 / 死亡早退，
  棋盘有 hurt 和 `maidSeatTicks++ > 6000` 上限。这些超出上游 seat 职责；普通玩家造成少量伤害且附近无苦力怕时，
  空闲娱乐会被提前打断；ALL 工作日程下持续正常长对局也会被任意超时中断。
- 修复仅将普通娱乐 / 棋盘日程检查改为 `MaidSchedule#getActivityAt(worldTime)`，移除上述额外状态 / 超时门控；
  `MaidBrain#getBaseActivity` 的 PANIC 语义、块 / TE 失效清理、真实 hostile 逃跑处理仍独立保留。
  床通过专用座位映射上游 sleeping、家庭餐用物 / 离座计时是已有目标适配边界，本片未改动。
- 当前控制器保留旧三例并新增真实受伤无 hostile、超过 6000 次原生座位更新、REST 与真实可见苦力怕对照，
  七组 `DEDICATED_JOY_SEAT_LIFECYCLE_PASS` 已在当前发布包实际执行；完整 write / read 均 PASS。
  长对局为同步原生实体更新，不外推为自然五分钟棋局；后续最终合并包的客户端通过结果见第 416、426 节。

### AUD-83：模型推荐的合法缺失音效包被 GUI 额外过滤

- 阶段 P4，严重度低；已修复并通过 JDK 25 完整构建，见 `TESTING.md` 第 409 节。
- U `client/gui/entity/model/MaidModelGui.java:76–81` 在模型带有非空 `use_sound_pack_id` 时发送设置消息，
  不以当前客户端是否已安装该音效包为条件。L `gui/GuiMaidSkin.java:313–318` 原用 `MaidSoundPacks.exists`
  阻断未安装包，导致女仆继续保留旧音效 ID。
- 普通触发：本地模型 JSON 推荐一个合法的未安装包 ID，选择该模型；应保存推荐 ID，并按既有缺失包规则静音。
  现改用现有 `isValidId`，保留空值 / ID 格式边界；消息 handler 和实体 setter 已支持此行为，无需修改。
- 现有模型 UI / 声音专项没有固定断言旧 catalog 门控，本片没有新增独立套件。完整构建为直接执行证据，
  未将正常模型选择的既有结果外推为该未安装包场景已实际发包验证。

### AUD-84：玩家已有载具时不能换乘娱乐方块座位

- 阶段 P2，严重度低；已修复，JDK 25 完整构建与 30 场景 256 项原生专项通过，见 `TESTING.md` 第 411 节。
- U `block/BlockJoy.java:49–64` 的玩家交互只检查手为空、真实娱乐 TE 和旧座位占用，随后调用
  `Player#startRiding(newSitEntity)`；没有 `isPassenger` 拒绝。精确官方 1.20.1 的
  `Entity#startRiding(Entity,boolean):2092–2125` 在资格通过后先解除旧载具再绑定新载具，
  `canRide:2129` 只检查潜行与 boarding cooldown。Forge 47.2.0 的新增乘坐事件没有为普通玩家附加此限制；
  上游 `MaidMountEvent` 仅处理女仆。
- 已核对官方 `ServerGamePacketListenerImpl#handleUseItemOn:1107–1161`、
  `ServerPlayerGameMode#useItemOn:322–368` 与精确 Forge patch：正常空手、范围和权限有效时，
  已骑乘不会阻止方块入口。目标 `NetHandlerPlayServer#processPlayerBlockPlacement` /
  `ItemInWorldManager#activateBlockOrUseItem` 同样没有额外的已有载具拒绝，且原生 `EntityPlayer#mountEntity`
  能正确解除旧载具的 `riddenByEntity` 后换乘。
- L `BlockJoy#onBlockActivated` 与共享 `trySit` 原来各有一处 `ridingEntity != null` 早退。
  玩家乘扫帚 / 坐垫，空手右击空闲键盘、书架或电脑时，上游创建娱乐座位并换乘，本端拒绝。
  现只对玩家放行两处门控，女仆 / 其它生物已有载具以及女仆登座冷却仍按原 AI 入口处理。
- 本项独立于 `EntityChair#interact` 的坐垫玩家门控：上游坐垫自身仍要求 `!player.isPassenger()`，不在本片放开。
  三类娱乐方块的发布包控制器与 runner 必需 marker 已补充，实际完整 GTNH 运行另行记录。
### AUD-85：稻草人放置方向与模型基准互相抵消，碰撞未抵消

- 阶段 P2 / P5，严重度中；已修复，JDK 25 完整构建和原生客户端 135 项专项通过，见 `TESTING.md` 第 412 节。
- U `block/BlockScarecrow.java:84–90` 的 `getStateForPlacement` 使用 `context.getHorizontalDirection()`，
  是玩家水平同向。精确原生 `UseOnContext#getHorizontalDirection` 经 `Entity#getDirection` 读取 yaw；
  yaw 0 / 90 / 180 / 270 对应 SOUTH / WEST / NORTH / EAST。
- L `BlockScarecrow#onBlockPlacedBy` 使用 `{0,3,1,2}`，metadata 的 0 / 1 / 2 / 3 却表示 NORTH / SOUTH / WEST / EAST，
  因而每次保存相反朝向。上半非对称碰撞 / 射线盒按 metadata 选择，普通玩家 yaw 0 放置时，
  旧实现得到 NORTH 的 Z=7.5..13.5，而上游 SOUTH 应为 Z=2.5..8.5（单位 1/16 格）。
- U `blockstates/scarecrow.json` 以 SOUTH 为未旋转模型，NORTH=180、WEST=90、EAST=270；
  L `ScarecrowRenderer#rotateFacing` 却以 NORTH 为未旋转基准且互换东西旋转。
  两处错误在新放置的外观上互相抵消，不能据外观相同认为碰撞一致。
- 修复需同时纠正放置映射与模型基准。法线旋转也必须围绕零原点，不能将顶点的模型坐标 16 单位平移用于法线；
  旧实现因此将部分东西侧面错误着色。现有 metadata 仍表示原保存方向，不按无法恢复的历史玩家 yaw 猜测翻转存档。
  历史已放置稻草人的模型会改为符合其保存朝向和碰撞；新放置按上游同向结算。

### AUD-86：女仆床没有继承上游活塞破坏反应

- 已修复；JDK 25 完整构建、控制器 Java 17 字节码打包及 22 场景 415 项自然世界 tick 专项通过，
  见 `TESTING.md` 第 413 节；最终完整包执行仍另行记录。
- 阶段 P2，严重度低；上游 `block/BlockMaidBed.java:172–175` 的 `getPistonPushReaction` 返回
  `PushReaction.DESTROY`，普通和黏性活塞推出时均应破坏床，而不是移动或被床头 TE 阻挡。
- 目标原生 `BlockPistonBase#canPushBlock` 在 TE 不可推判断之前处理 `getMobilityFlag() == 1`，
  `tryExtend` 对这类方块先调用正常掉落再 `setBlockToAir`。因此本端应覆盖原生 `getMobilityFlag` 返回 1；
  不能因为床头存在 TE 就把上游 DESTROY 降级成 BLOCK，也不需要改活塞或新增依赖。
- L `BlockMaidBed` 未覆盖该方法，床头的 TE 阻挡伸出，床脚又可能被当成普通方块推走。
  本片补齐该原生反应，继续利用已有 `getDrops` 读取床头颜色及 `breakBlock` 移除配对半体。
- 旧生产负基线先通过四朝向未通电和普通 / 黏性黑曜石障碍六组对照，随后首个真正通电的床头场景
  在自然等待 6 tick 后因活塞未伸出失败，见 `TESTING.md` 第 413 节。
  专项从真实生存 ItemBlock 放置开始，以邻接红石方块和自然世界 tick 检查伸出 / 撤电收回，
  不直接调用活塞处理函数或强制写伸出 metadata。
- 共享 `DedicatedBedPistonChecks` 没有 Mod 生命周期或关闭服务器权限；独立专项使用全量 22 场景，
  发布包控制器在 write 阶段按自然 tick 执行床头 / 床脚 × 普通 / 黏性四例，完成后继续原有验收流程。
  控制器及 runner 接线不等于最终 Java 17 完整 GTNH 实际执行通过，最终固定包结果另行记录。

### AUD-87：熔炉背包燃料槽遗漏空桶和物品级限额

- 阶段 P2 / P4，严重度低；已修复，完整 JDK 25 构建、Java 17 addon / 控制器打包和真实 FML 专项通过，见 `TESTING.md` 第 414 节。
- U `inventory/container/backpack/FurnaceBackpackContainer#FurnaceBackpackFuelSlot` 允许燃料或 `Items.BUCKET`，并以 item-aware `getMaxStackSize` 将空桶限制为 1；本端原先沿用 1.7.10 熔炉 inventory 的燃料判断，空桶在专用槽被拒绝，且原生数字键路径不读取入栈限额。
- 触发：玩家在真实炉背包 FML 容器中放入 16 个命名空桶，左 / 右键只能放 1 个并保留 15 个；煤 64、熔岩桶、木棍仍按普通燃料规则，Shift / 数字键 / 拖拽 / 收集不丢失 NBT 或数量。
- L 新 `FurnaceFuelSlot` 接受空桶，覆盖按当前 cursor 的无参限额，并在 `MaidContainer` 的 incoming 限额、armor 既有数字键适配和 `usesLimitedHotbarSwap` 中对燃料槽显式启用；不改变普通储物槽、燃烧状态或目标平台 API。
- 旧生产负基线真实通过四类对照后在首个空桶左键失败；修复后独立运行 marker 为 `MAID_FURNACE_FUEL_SLOT_PASS scenarios=12 checks=53 nativeSlotClick=true bucketLimit=1 coalLimit=64`。合并 armor 与 fuel 的同一 `runServer` 仅因 armor 先关闭共享服务器而无 fuel marker，该次失败未计入修复证据。

### AUD-88：取下熔炉 / 流体背包时错误地把机器专用槽归还给玩家

- 阶段 P2，严重度低；已修复，JDK 25 完整构建、Java 17 专服控制器打包和真实 FML 交互专项通过，见 `TESTING.md` 第 415 节；最终完整包运行另行记录。
- U `entity/backpack/FurnaceBackpack#onTakeOff` 与 `TankBackpack#onTakeOff` 先通过 `ItemsUtil.dropEntityItems(maid, inv)` 将各机器槽逐个作为女仆掉落，再处理因背包容量改变而从女仆主库存溢出的物品。`HandleBackpackEvent` 先将主体背包交还玩家，再调用取下回调，随后切换背包类型。
- L `MaidBackpackInteraction#removeBackpack` 旧逻辑把炉 / 流体背包专用槽当作待收集背包物品，执行 `collect.test` 并交给玩家。真实旧生产负基线在所有普通卸下前置检查通过后，于“专用槽货物不进入主人可用库存”断言失败。
- 修复后先完成主体物品归还；成功后保留原背包 ID 调用取下回调，按槽顺序用原生 `EntityMaid#entityDropItem` 弹出专用槽物品，再清空运行时炉进度 / 流体状态并解除背包。水箱流体写进归还物品；取消主体物品归还时不触碰专用槽、不损耗剪刀且允许重试。死亡仍走 `onSpawnTombstone` 收纳路径，不改成地面掉落。
- 真实生产交互专项 marker：`MAID_BACKPACK_UNLOAD_PASS scenarios=18 checks=579 nativeInteraction=true furnace/tank=true survival/creative=true shears/replacement=true maidDrop=true pickupDelay=10 capture=true joinCancel=true tombstone=true`。第三方背包服务器回归另检查 NBT / GUI / 遗留数据、取消返回的库存守恒 / 重试和三类死亡情景。

### AUD-89：普通饰品遗漏始终显示的附魔光效

- 阶段 P2 / P5，严重度低；已修复并通过 JDK 25 完整构建，见 `TESTING.md` 第 418 节。
- U `item/ItemNormalBauble.java:13–15` 与 `ItemDamageableBauble#isFoil` 均无条件返回 true；
  `init/InitItems.java:38–39` 的磁铁、静音饰品注册为普通类。
  L `ItemMaidBauble#hasEffect` 原返回 `damageable`，两个耐久为 0 的普通饰品因此没有光效。
- 合并类现在统一返回 true，耐久、修复、库存与装备功能不变。
  已读取目标 patched Minecraft 的 `Item#hasEffect(ItemStack,int)`，它委托单参数入口；
  `RenderItem` 的库存 / 掉落以及 `ItemRenderer` 的持物路径通过 `ItemStack#hasEffect(pass)` 使用该决定。
  本片没有另建测试套件，也没有声称实际像素或所有第三方渲染器的光效已验证。

### AUD-91：新生成女仆未从服务端模型包选型

- 阶段 P2 / P5，严重度低；生产实现已修复。JDK 25 `spotlessApply build` 与真实 FML 服务端清单 / 生成专项通过；
  最新 DF38 发布包的 Java 17 / 25 完整专服 write / read 及客户端 visual 均通过，选型与重载控制器结果见第 426 节。
- U `entity/passive/EntityMaid#finalizeSpawn` 从 `ServerCustomPackLoader.SERVER_MAID_MODELS`
  选择模型 ID 并调用 `setModelId`，不调用父类；`item/ItemSmartSlab#spawnNewMaid` 只在新生女仆路径调用该方法，
  取回已存女仆不重新选型。服务端清单展开 `extra_textures` 的 MD5 变体并排除 `easter_egg`。
- L 原先所有新女仆保持默认 `MaidSkin`，没有对应服务端模型清单。现在 `MaidModelSpawnCatalog` 在 common postInit
  只读扫描 `tlm_custom_pack` 文件夹 / ZIP 的 `assets/<domain>/maid_model.json`，严格校验完整清单并生成与上游相同的
  基础 ID / 纹理变体候选。`EntityMaid#onSpawnWithEgg` 保留目标父类原行为后调用选型 helper；Smart Slab 只调用 helper，
  不额外施加 1.7.10 `EntityLiving#onSpawnWithEgg` 的随机 followRange modifier。
- 空清单继续默认模型；已保存 NBT 读取不重抽。真实 FML 服务端专项取得
  `TLM_MODEL_SPAWN_PASS checks=13 folder=true zip=true textureVariants=true easterEggExcluded=true invalidIdExcluded=true emptyFallback=true spawnHook=true dataWatcherSave=true clientClassesLoaded=false`。
  该 marker 验证服务端同步字段和 NBT，不证明真实网络客户端收包或像素渲染。

### AUD-93：娱乐方块与野餐垫的寻路可通行标志缺失

- 阶段 P2 / P3，严重度低；已修复生产实现，JDK 25 构建通过，完整 GTNH 专服 write 阶段已实际执行。
- U `block/BlockJoy#isPathfindable` 与 `block/BlockPicnicMat#isPathfindable` 返回 `true`，而 `BlockComputer#isPathfindable` 明确返回 `false`。
  1.7.10 的对应 API 是 `Block#getBlocksMovement(IBlockAccess,int,int,int)`。
- L 原先这三类方块未覆盖该 API；继承 `Material` 的默认值会使键盘、书架、电脑和野餐垫的寻路语义不完整。
  现 `BlockJoy` 与 `BlockPicnicMat` 返回 `true`，`BlockComputer` 显式覆盖为 `false`，并由发布包专项断言
  `pathfindable=true computerBlocked=true`。
- `_work/maid-dedicated-acceptance/java25-20261211-140156-645/write.stdout.log` 含
  `DEDICATED_JOY_PLAYER_TRANSFER_PASS ... pathfindable=true computerBlocked=true` 与
  `DEDICATED_PICNIC_NATIVE_PASS ... pathfindable=true`。同目录 read 阶段因既有备份夹具的重复 UUID 断言失败，不能将该次运行记作完整双阶段通过。
- 上游同轮还确认 `BlockAltar#isPathfindable`、`BlockMaidBed#isPathfindable` 与 `BlockStatue#isPathfindable` 返回 `false`；目标端对应 `getBlocksMovement=false` 覆盖已存在于三类方块。真实方块 / metadata 专项覆盖 altar、maid bed metadata 0 / 8（foot / head）及 statue，正式 runner 强制 `DEDICATED_PATHFINDABILITY_PASS altar=false maidBedMetadata=0/8:false statue=false`。最新 DF38 的 Java 17 / 25 marker 均通过，见第 426 节。
### AUD-94：照片 / 胶片恢复的加入宽松语义、消费及反馈效果

- 阶段 P2 / P3，严重度低；生产实现已修复。对照上游 `AbstractStoreMaidItem#addMaidToWorld`、`ItemPhoto#useOn` 与 `ItemFilm#useOn`，目标 1.7.10 的 `World#spawnEntity` 会把最终加入判断交给 Forge 事件及世界实体注册；本端此前在加入前额外检查实体 / 方块碰撞，导致照片在可观察的加入事件未取消时被错误保留。
- 现 `AbstractStoreMaidItem.addMaidToWorld` 仅保留 UUID 去重，移除实体 / 方块碰撞预检；`ItemPhoto` 与 `ItemFilm` 对合法数据尝试加入后消费一份，Forge 取消加入也消费；无数据或未知 / 非女仆类型仍保留物品。照片在客户端预测 cloud，胶片只在加入成功时发送粒子消息，胶片另播放 `InitSounds.ALTAR_CRAFT`，照片保留上游点击坐标。`ItemSmartSlab` 同步改为客户端 cloud，保留本端 `random.splash` 声音；粒子专项及当前固定包双端记录见第 426 节。
- 第 423 节旧阶段正式专服输出 `DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=8 ... photoOverlap=true`（35 项检查），只证明当时版本。之后未知 ID、旧胶片迁移、新身份 / 整数位置与子类专项均随 DF38 的 Java 17 / 25 专服通过，marker 汇总见第 426 节。

### AUD-95：拒绝未知照片 / 胶片实体类型，并还原客户端释放粒子

- 阶段 P2 / P3 / P4，严重度中；DF38 的完整构建、Java 17 / 25 正式 GTNH 专服 write / read 及完整客户端 visual 均通过，终态见第 426 节。中间 `8B8B69...` 结果见第 425 节，仅作历史证据。
- 照片与复活胶片保存的是通用实体 NBT；上游恢复入口要求注册表能解析出女仆实体类型，未知注册名或解析为非女仆的实体均应拒绝恢复并保留原物品。本端先前仅检查实体加入结果，可能把未知 / 非女仆数据交给生成逻辑。
- 上游释放特效由客户端发出随机化的 20 个 cloud 粒子；胶片的坐标需经网络消息传给客户端。本端现改用客户端生成，胶片只在成功加入后向 192 格内且订阅对应区块的玩家发送坐标消息，Forge 拒绝加入时不显示胶片粒子；同 SHA 完整包客户端已实际验证集成服务器胶片释放收包。
- 专项 marker `DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=9 ... invalidEntityIds=true legacyFilm=true` 覆盖照片与胶片未知 / 非女仆实体 ID，以及旧胶片缺 ID / 经验数据的迁移。客户端原始粒子输入和实际 EntityCloudFX 分别计数，最终完整 visual 实际输出 `MAID_RELEASE_PARTICLE_NETWORK_PASS clouds=20 coordinates=true motion=true integratedSocket=true`；该路径是单人集成服务器收包，不代表独立真实 socket 客户端验收。
- 同轮补齐 U `command/subcommand/PackCommand#reloadAllPack` 的客户端重载：`/tlm pack reload` 先重载本端服务端 `MaidModelSpawnCatalog`，并经客户端代理在主线程调度 `MaidModelPacks.reload`，独立专服代理不加载客户端类。服务端目录增删、选型与已有实例稳定性继续由 `DEDICATED_MODEL_SPAWN_RELOAD_PASS command=/tlm pack reload added=true selectable=true existingStable=true removed=true` 覆盖；最终 DF38 完整 visual 从集成服控制台执行命令（`commandResult=1`），实际输出 `MAID_PACK_COMMAND_CLIENT_RELOAD_PASS revision=3`，见第 426 节。

### AUD-96：胶片复活误读实体根数据及半格位置偏移

- 阶段 P2 / P3，严重度低；U `item/ItemFilm#filmToMaid` 只调用 `readAdditionalSaveData`，因此复活女仆保留构造时的新 UUID，并使用传入方块整数坐标。L 原先复用照片的完整 `readFromNBT` 并加半格 x/z 偏移，错误恢复死亡实体的根 UUID、维度和 ForgeData。
- 胶片专用入口现改为原生 public `EntityMaid#readEntityFromNBT`，保留 `ToMaid` 先于读取的顺序；照片仍完整加载原身份。生成及粒子中心使用整数坐标，声音按上游 BlockPos 重载使用三轴方块中心。`maidToFilm` 在序列化及 ToItem 事件前关闭女仆本体 home 模式。
- 专服夹具同时修复 chunk 43 未显式加载的问题：该区块超出原预加载范围，完整包 Hodgepodge 节流使隐式放置不能保证载入；2026-12-11 21:47 的旧运行不能作为迁移失败或通过证据。新专项检查新身份、主人 UUID、生命状态及整数位置；DF38 的 Java 17 / 25 专服双阶段均通过，客户端整包结果另见第 426 节。

### AUD-97：创造模式向神龛插入胶片未消费

- 阶段 P2，严重度低；U `block/BlockShrine#use` 成功插入后无条件消费一份；L 原先创造模式跳过消费。现移除该 guard，保留占用时不消费。独立发布控制器检查生存 / 创造的插入、NBT 复制及占用守恒，DF38 Java 17 / 25 专服 write 阶段均通过，见第 426 节。

### AUD-98：相机客户端云粒子及普通物品掉落属性

- 阶段 P2 / P5，严重度低；U `item/ItemCamera` 继承普通 Item，选中目标后调用客户端 `spawnExplosionParticle`；L 继承存储物品基类使相机自身获得无敌 / 虚空悬浮，并仅在服务端生成 explode 粒子。
- 修复范围为普通 Item 初始化与客户端 20 cloud 反馈；上游拍摄在序列化前关闭女仆本体 home，本端同步其顺序。保留本端服务端照片掉落取消保护：先保存原 home mode、work / idle / rest 三类日程点、日程维度及 configured 状态；若 Forge 拒绝照片掉落，则恢复这些状态并保留女仆和相机，不消费耐久、不进入拍摄冷却。这一回滚是本端保护，不称作上游额外行为。
- DF38 的 JDK 25 完整构建、Java 17 / 25 专服取消回滚专项及完整客户端 visual 均通过；后者实际输出相机 `MAID_CAMERA_CLOUD_PASS clouds=20 clientPrediction=true` 和胶片集成服务器收包两个独立 marker，不将相机预测反馈当作网络证据，见第 426 节。
- 接续复核修正取消回滚对缺省日程点的处理：关闭 home 后清空回调可能修改的日程，仅重建原非空点，恢复 home 时临时禁止自动填点，最后恢复 configured。完整三点 / 仅 work 两例通过真实原生玩家相机交互，观察 `ToItem` 前已关闭 home、故意修改日程的回调、取消后的完整快照、原相机栈和立即重试；专项已接线，实际结果见第 426 节。

### AUD-99：照片恢复丢失注册女仆子类，子类死亡胶片类型错误

- 阶段 P2 / P4，严重度中；U `item/ItemPhoto#useOn` 根据存储的实体注册类型先构造，再发布 `ToMaid`、加载完整实体数据，最终允许 `EntityMaid` 子类。L 原先只接受基础女仆 ID，且共享恢复方法固定构造基础类；外部扩展或转换事件指定子类 ID 的照片无法释放。上游相机默认输出基础 ID，不将子类照片误称作其默认产物。
- 照片专用入口现核对注册类继承关系，经 1.7.10 `EntityList.createEntityByName` 构造实际类型，在完整 `readFromNBT` 前发布转换事件，保留原 UUID、主人及子类 NBT，并使用点击位置。未知 / 非女仆 ID 或构造失败不消费；成功构造后的 Forge 加入取消仍按上游消费。
- 胶片与照片采用不同的类型规则：U `ItemFilm#maidToFilm` 明确写基础女仆注册 ID，即使死亡实例是子类；本端同步这一保存规则，复活仍严格接受基础 ID 并构造新的基础女仆，不把照片的子类规则扩散到胶片。
- U `ItemCamera` 的 live / backup 两个照片生成入口同样明确写基础女仆 ID；backup 先按注册类型构造 / 加载，所以 `ToItem` 仍能观察真实子类实例及其专属字段。接续核对修正本端 live 误写实际子类 ID、backup 固定构造基础类两处；不得用照片释放专项替代生成入口证据。
- 独立 addon 注册真实女仆子类并保存专属字段；八场景专项覆盖真实构造、转换事件先于加载、事件修改数据、UUID / 主人 / 点击位置、正常及取消加入消费、构造失败与非法 ID 保留、胶片保存基础 ID 及拒绝篡改子类 ID，以及 live / backup 相机真实子类转换和基础 ID 保存。DF38 Java 17 / 25 专服均实际通过这些 marker，见第 426 节。

### AUD-100：备份查询结果错误地发给命令执行者

- 阶段 P4，严重度低；U `command/subcommand/BackupCommand#handlePlayerMaidIndex`、`handlePlayerMaid` 与 `handlePlayerMaidFile` 均通过解析出的目标 `ServerPlayer#sendSystemMessage` 回复。L 原先把其它在线玩家的备份索引、文件列表及交付结果发给 `ICommandSender`，管理员代查时接收者与上游不同。
- 目标玩家解析成功后的备份列表、文件列表、无记录 / 文件错误及交付成功 / 失败反馈现统一发给目标 `EntityPlayerMP`，保留命令语法 / 权限错误向执行者反馈。真实原生命令入口用管理员查询另一在线玩家，断言目标收到列表而管理员不收到，输出 `DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false`。
- DF38 的 Java 17 / 25 专服 read 均通过 `DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false`，构建及固定输入证据见 `TESTING.md` 第 426 节；控制器收件人断言不等同于真实聊天像素验证。

### AUD-101：照片额外丢弃运动与落距

- 阶段 P2 / P3，严重度低；2026-12-12 已修复并通过 JDK 25 构建，旧相机 writer 及照片 /
  石板 reader 三项独立负基线确认；新包 Java 17 发布七场景 / 100 项检查通过并正常退出，见 `TESTING.md` 第 429 节。
- U `item/ItemCamera` 两个照片生成入口均调用 `saveWithoutId`，`item/ItemPhoto#useOn` 在
  `entity.load` 后只用点击坐标 `setPos`。本地官方 1.20.1 `Entity` 字节码与映射确认
  `saveWithoutId` / `load` 写读 `Motion` 和 `FallDistance`，不是仅凭方法名推断完整保存语义。
- L 原 `item/AbstractStoreMaidItem#writeMaidData` 删除 `Motion`；`restorePhotoMaid` 加载后又将
  `motionX/Y/Z` 和 `fallDistance` 清零。共享 `spawnMaid` 对已存智能石板也清零，需单独核对上游
  `ItemSmartSlab#spawnFromStore` 的完整加载及移动位置规则，避免只修照片留下共享路径差异。
  上游石板 `moveTo(...,0,0)` 同时归零角度，本端现保留加载的角度。通用 `spawnMaid` 还供祭坛使用，
  不能直接移除它的清零而把完整实体根运动引入祭坛产物；后续应拆分已存石板的完整恢复路径。
- 原逻辑来自早期移植，注释说明删除 `Pos` 防止回到拍摄地点，没有记录清除运动 / 落距的明确范围决定。
  `DedicatedBackupChecks` 现有断言反而要求无 `Motion`；DF38 的绿灯不能证明这项对齐。
  后续需覆盖实际相机、备份照片、照片释放及事件改写数据，先用 DF38 取得负基线再修复。
  可重复的官方字节码解析结果与完整修改边界保存在 `_work/photo-motion-audit-20261212/`。
- 当前修复保留共享 writer 的 Motion，照片加载后保持运动 / 落距 / 原角度；石板用独立基础女仆
  完整恢复入口，转换事件后加载数据、覆盖目标维度 / 位置并归零角度。祭坛公共生成及胶片复活规则未改。
  Java 17 固定 DF38 的相机负基线准确失败于 Motion 保留断言，进程正常退出且无场景 PASS；
  不将该旧包缺陷证据记作新包通过。阶段新包 `1DAC58...` 的七场景已独立通过，
  正式控制器接线和 runner 强制 marker 已加入；最终固定输入的双版本 / 客户端整包仍待后续切片完成。

### AUD-102：河童罗盘实体回调额外拒绝非主人

- 阶段 P2 / P3，严重度低；2026-12-12 已修复并通过 JDK 25 构建、独立负基线及 42 场景 / 633 项
  原生玩家联合专项；共享交互和原罗盘 / 比较器回归也通过，见 `TESTING.md` 第 430 节。
- U `item/ItemKappaCompass#interactLivingEntity` 只要求目标为女仆且在服务端，允许写入或潜行清除日程，
  不检查归属。L `ItemKappaCompass#itemInteractionForEntity` 额外 `maid.isOwnedBy(player)` 拒绝。
- 1.7.10 原生 `EntityPlayer#interactWith` 在实体交互未处理时调用物品回调；1.20.1 官方
  `Player#interactOn` 字节码也在实体结果不消费操作时继续调用 `ItemStack#interactLivingEntity`。
  Forge 47.2.0 的 Player 补丁只在此前增加可取消 hook，没有附加归属限制，因此不是不可达代码差异。
- 非主人或野生女仆的常规实体交互未处理后，上游罗盘仍能操作日程，本端拒绝。
  AUD-16 及既有物品交互专项仅由主人操作，不覆盖该分支；本片已补原生玩家入口的写入 / 潜行清除负基线与回归。

### AUD-103：河童罗盘清除日程误删工作中心

- 阶段 P2 / P3，严重度低；2026-12-12 已修复，构建、独立负基线及联合专项通过，见第 430 节。
- U `entity/passive/SchedulePos#clear` 保留 `workPos`，将 `idlePos` 与 `sleepPos` 重置到该工作点，
  设置 `configured=false` 和女仆当前维度，并立即调用 `restrictTo`。
- L `ItemKappaCompass` 的潜行分支调用通用 `EntityMaid#clearSchedulePoints`，把三点置空、维度设为
  `Integer.MIN_VALUE`。home 关闭时原工作点丢失；home 开启时 `updateHomeRestriction` 又把缺省三点
  初始化到女仆当前位置，潜行清除错误地移动原工作中心。
- `MaidItemInteractionSmoke` 现有测试要求 work=null 和维度 MIN，固化了本端差异。需补原工作点远于
  当前位置、三点不同、home 开 / 关及当前维度覆盖的原生玩家交互负基线，并修订该旧断言。
  已增加罗盘专用重置方法，保留相机取消回滚需要的通用三点清空行为，避免破坏 AUD-98。

### AUD-104：创造模式经验装瓶耗尽原栈时绕过数量恢复

- 阶段 P3，严重度低；2026-12-12 已修复并通过 JDK 25 构建及 Java 17 发布包八场景 / 86 项检查，
  旧 DF38 的末瓶销毁事件负基线与新包来源 / SHA、221 个 retained 文件及正常退出核验均通过，见第 431 节。
- 正常触发为创造玩家手持一个空瓶右击有至少 12 经验的自家女仆，或潜行批量装瓶恰好用尽手持瓶。
  U `event/maid/GetExpBottleEvent` 扣经验并对原手持栈 `shrink(count)`，但不替换玩家槽位。
  官方 1.20.1 `Player#interactOn` 字节码及 Forge 47.2.0 patch 确认，实体交互返回成功后，
  创造玩家仍持同一栈且数量减少时会恢复原数量；`Inventory#getSelected` 不因数目暂为零替换原对象。
- L `GetExpBottleEvent.java:50–53` 在数量归零后把当前槽设 null，绕过 1.7.10 原生
  `EntityPlayer#interactWith` 的 `itemstack == getCurrentEquippedItem()` 检查，末瓶未恢复；
  还有剩余瓶时仍由外层恢复，形成正常交互的不一致。提前清槽同时绕过生存末瓶的
  `EntityPlayer#destroyCurrentEquippedItem` / `PlayerDestroyItemEvent`；精确上游 Forge patch 也在
  非创造的空栈分支发送销毁事件。修复应移除手动清槽，让原生玩家外层恢复或销毁，
  不跳过事件内部的上游扣减步骤。
- `TESTING.md` 第 78 节旧专项直调 `EntityMaid.interact`，其“创造也消耗空瓶”断言只观察到内部暂态，
  不能证明真实玩家交互的最终语义。需真实 `player.interactWith` 的普通 / 潜行、末瓶 / 部分瓶及
  生存 / 创造负基线与修复回归，检查经验、空瓶、产物和归属。
  已文档化的 Forge 拒绝产物掉落时保留资源保护继续保留；本项不重新移除该保护。
  三条事件链的审阅及官方字节码输入证据见 `_work/audit-events-20261212/review.md`。

### AUD-105：内置祭坛复活误加载死亡实体根身份

- 阶段 P2 / P3，严重度中；2026-12-12 旧 DF38 发布包的内置六材料配方已精确复现死亡 UUID 恢复，
  新夹具 JDK 25 构建、来源 / SHA 及正常退出核验通过，见第 432 节；共享修复已应用并构建，
  Java 17 两场景 / 130 项发布包专项通过，见第 433 节。这是既有差异，
  不是 AUD-101 拆分石板恢复入口引入的回归。
- U 内置 `recipes/altar/reborn_maid.json` 的 output 为新女仆、`nbt:{}`，从胶片复制 `MaidInfo`。
  `crafting/AltarRecipe#copyIngredientTag` 对女仆只调用 `readAdditionalSaveData`，保留构造的新 UUID，
  不加载死亡实体的根 ForgeData。
- L `AltarRecipes.java:434–444` 注册同一内置 `reborn_maid`；`AltarRecipe#findCopyData` 从胶片取得
  `ItemFilm#getRebornData`，但该清理未删除根 UUID 或 ForgeData。公共 `AbstractStoreMaidItem#spawnMaid`
  仍执行完整 `readFromNBT`，因此祭坛复活恢复旧身份及根附加数据。神龛 `ItemFilm#filmToMaid` 已在
  AUD-96 改用公开 `EntityMaid#readEntityFromNBT`，不能用该入口的通过证明内置祭坛配方也已对齐。
- AUD-101 新专项的自定义 `ofMaid + PHOTO` 场景只为保护现有祭坛运动清零边界，当前以源 UUID 观察加入；
  它没有覆盖内置胶片配方的新身份，应随本片修订，避免继续固化旧根身份契约。
  需通过真实祭坛内置配方验证新 UUID、主人、女仆附加状态、根 ForgeData 不复制及材料 / P 点守恒，
  并检查原始胶片数据不被读取过程改写；不得仅删除胶片的 UUID 数据来掩盖错误加载入口。

### AUD-106：驯服 / 转换提前清槽及驯服事件发布过早

- 阶段 P3，严重度低；2026-12-12 已修复并提交 `50691ea`；JDK 25 完整构建及
  Java 17 发布包两项专项分别通过 130 / 88 项检查，五项旧包独立负基线见 `TESTING.md` 第 434 节。
- U `entity/passive/EntityMaid#tameMaid` 生存只对原栈 `shrink(1)`，完成计数、驯服、清导航 / 目标、
  反馈及成就后才发布 `MaidTamedEvent`。Forge 47.2.0 的 Player patch 保留外层空栈销毁事件。
- L `MaidInteraction` 扣至零后直接清槽，使 1.7.10 原生玩家外层同引用检查失败，漏发末件销毁事件；
  `MaidTamedEvent` 在扣栈、计数、清导航 / 目标、成就前发布，监听器既观察不到完成状态，其修改也可能被随后覆盖。
- 现有驯服专项只检查物品结果，没有观察两类事件。需真实 `EntityPlayerMP#interactWith` 的蛋糕 / 转换、
  生存 / 创造、末件 / 余件和监听器状态验证。当前修复保留原栈供玩家外层完成，
  事件移至扣减、计数、清目标及成就之后；最终合并固定包双版本 / 客户端验收仍待后续切片。

### AUD-107：喂金苹果替换手持栈并误传进食事件

- 阶段 P3，严重度低；2026-12-12 两个独立旧包发布负例已精确复现；修复和正式共享接线的
  JDK25完整构建、Java17精简发布模板14场景 / 250项检查及来源 / SHA / 正常退出核验通过，见第436节。
- U `ApplyGoldenAppleEvent` 调用 `maid.eat(world, stack)`；`EntityMaid#eat` 把 `super.eat` 返回值直接传
  `MaidAfterEatEvent`。官方 1.20.1 `LivingEntity#eat` 对女仆的原参数栈扣一并原样返回；玩家外层再对同一栈恢复创造数量。
- L `ApplyGoldenAppleEvent` 明确复制余栈并替换槽，主动绕过原生创造恢复；生存末枚同样绕过销毁事件。
  事件另固定传数量一的 consumed 副本，上游应看到实际余数，且可修改真实余栈。
- 旧文档“创造也消耗”与旧单件副本契约只是当时实现 / 测试记录，未找到平台原因或范围排除。
  需真实玩家入口的普通 / 附魔、1 / 3 枚、生存 / 创造、真实余栈事件及监听器修改传播专项。
  自主定时餐和居家餐也发布单份副本，其上游消费调用栈另在审计，不把玩家金苹果修复外推到全部用餐入口。

### AUD-108：装备背包主动绕过创造恢复并过早销毁生存空栈

- 阶段 P3，严重度低；2026-12-12 三项独立旧包精确负基线已通过；修复及旧夹具已应用，
  JDK 25 完整构建通过，Java17完整GTNH发布包原生联合专项24场景 / 10组对照 / 386项检查通过，
  来源 / SHA与正常退出核验通过，见 `TESTING.md` 第 434 节。
- U `HandleBackpackEvent` 初装时对原 stack 扣一，执行 `onPutOn`、反馈和成就后才返回玩家外层。
  EMPTY 的返回物为空，`ItemHandlerHelper#giveItemToPlayer` 此时不替换手持引用，创造玩家会恢复原数量。
- L `MaidBackpackInteraction#equipBackpack` 在创造主动复制余栈替槽，末件因此消失；生存则提前
  `destroyCurrentEquippedItem`，导致销毁事件早于背包安装回调。原生完成应在实体交互返回后处理。
  上游 `onPutOn` 还接收实际扣减后原栈，本端传固定单件副本；现有扩展夹具固化了单件断言，
  未找到平台理由或用户范围排除，应在同一切片修订。
- 需覆盖真实初装、数量 1 / 3、生存 / 创造、安装回调与销毁事件顺序，以及换装返回物、液体、冷却和
  取消掉落守恒；保留已记录的掉落保护、液体及冷却规则，修订既有创造消耗与单件回调断言。
- 三项的官方 Code、Forge helper 与精确对照保存在 `_work/audit-next-20261212/review.md`、
  `eat-bytecode.json` 和 `item-helper-source.txt`；仅为静态证据，不计作新包动态验收。

### AUD-109：自主进食完成误传单件副本给进食事件

- 阶段 P3，严重度低；2026-12-12 已修复，旧包精确负例、JDK25完整构建及同控制器72场景 /
  2,896项检查通过；与110联合固定包80场景 / 3,210项检查通过，见 `TESTING.md` 第437节。
- 上游工作、治疗、呼吸和家园餐经真实手持 `finishUsingItem` 调用 `EntityMaid#eat`，其事件接收
  已扣减的原食物余栈，末件可以为数量零的同一对象。汤类在该事件结束后才返回新碗；不能用碗或 null 代替事件食物。
- 本端 `MaidUseItemState` 的普通食物完成与家园完成回调传单份 consumed 副本，监听器无法读取
  实际余数或修改真实余栈。家园餐当前也走定时使用，旧“即时餐”名称不代表现行生命周期。
- 官方完成路径仅在返回物与原使用栈引用不同时覆盖手持；Forge 完成 hook 保留该身份条件。
  普通食物的监听修改和汤类返回新碗须分别适配，不增加上游没有的手持保护。
  1.7.10 任意模组玩家专用进食钩子仍是既有平台边界，单份容器快照可供本端容器 API 使用，不能据此复制事件 payload。
- 完整 Code / 精确 Forge patch 存于 `_work/meal-event-remainder-20261212/`；已补双手、末件 / 余件、
  监听改栈、容器及中断对照。正式write复用同helper并严格核验80例；111最终位置及120装备事件独立处理。

### AUD-110：家园普通餐完成时额外按营养回血

- 阶段 P3，严重度低；2026-12-12 已修复，受伤女仆旧包精确负例、JDK25完整构建及联合固定包
  80场景（含8个健康对照）通过，见 `TESTING.md` 第437节；正式write已接线并构建。
- U `DefaultMaidHomeMeal#onMaidEat` 启动使用、好感及反馈，没有营养回血；
  `DefaultMaidHealSelfMeal` 则显式按自身营养公式治疗。官方 `LivingEntity#eat` 只处理原生食物药效，不自动给非玩家按营养回血。
- L `EntityMaid#consumeDefaultHomeMeal` 在普通餐完成时额外 `heal(food.func_150905_g(meal))`，
  使无药效面包也能在家园餐回血；`MaidHomeMealSmoke` 的旧断言固化了这一差异。
- 应独立移除该额外治疗，保留定时完成、普通药效、好感、容器和治疗餐自身行为；
  用受伤女仆完成无药效普通餐取得负基线，并分别验证治疗餐 / 药效，不能用满血场景证明修复。

### AUD-111：正常用物完成缺少副手整理与持久隐藏槽恢复

- 阶段 P3，严重度低；2026-12-12 strict core已实施，三个独立旧包负例、JDK25完整构建及
  Java17固定发布包all58例 / 3,813项检查通过，见 `TESTING.md` 第438节。
  三个独立新包入口及迁移后109/110 all80回归也已通过；旧HOME / Brain / 呼吸动态及最终整体验收仍待。
- U `EntityMaid#completeUsingItem` 在原生完成后无条件调用 `backCurrentHandItemStack`，把当前
  副手复制并合并到可用背包、余量掉落，再将独立一格 `hideInv` 的内容写回副手。
  `hideInv` 另参与 NBT 保存 / 恢复及死亡库存，不是只存在于任务实例中的临时引用。
  此规则也适用于直接主手完成、药水和没有隐藏原物的情况。
- L `MaidUseItemState` 没有统一收尾；直接副手进食余栈留副手，直接主手完成时也不整理另一只副手。
  `MaidItemUse` 从背包借物后在 reset 按引用条件回原源槽；借入空主手时上游余栈应留主手，
  本端却归回背包。家园 `MaidHomeMeal` 把原手物实际存入可用储物格，替代上游独立隐藏槽，
  使进行中容量、取消和存档生命周期也不同。
- 已有文档明确的玩家专用食用钩子及容器入包边界不能解释这些库存整理差异；没有发现用户排除。
  AUD-109 的事件内余栈身份应独立验证，不能把完成后仍在原手的本端旧契约称为上游最终等价。
  后续需覆盖正常 / 中断 / NBT、双手与借餐、监听换栈、容量满及死亡守恒；
  证据与逐入口对照见 `_work/meal-event-remainder-20261212/hand-audit.md`。

### AUD-112：胶片及祭坛附加恢复误加载根自定义名称

- 阶段 P2 / P3，严重度低；2026-12-12 官方字节码与目标反编译确认，旧 DF38 精确负基线、
  JDK 25 夹具构建及 Java 17 来源 / SHA / 正常退出核验通过，见第 433 节。
  共享修复已应用，JDK 25 完整构建及 Java 17 两场景 / 130 项发布包专项通过。
- U `ItemFilm#filmToMaid` 与 `AltarRecipe#copyIngredientTag` 调用 `readAdditionalSaveData`。
  官方 1.20.1 `Entity#load` 才读取根 `CustomName` / `CustomNameVisible`，其 living / mob /
  tamable 附加读取链及上游女仆的附加读取均不处理这两键，复活不会恢复死亡前根名。
- L `EntityLiving#readEntityFromNBT` 读取这两键，因此 AUD-96 的胶片附加恢复入口仍加载旧名；
  AUD-105 若仅更换同一方法也会保留该差异。祭坛初版夹具的“自定义名保留”断言必须更正，
  不能以目标 API 层次相似就认定语义相同。
- 应对 NBT 副本适配附加读取，不修改原胶片 / 事件 payload，保留事件对当前实体设置的名称与可见性；
  Mob 附加读取的 NoAI 及女仆自行保存的 Invulnerable 仍应恢复，本端分别映射 NoAI / MaidInvulnerable。
  照片及已存石板的完整读取不适用此过滤，须有照片根名 / UUID / ForgeData 保留对照。
  女仆附加读取还会调用 `IBackpackData.load`，上游允许该回调设置当前名称；不能在整个读取
  结束后恢复旧名来适配父类字段归属，须只隔离原生父类读取并保留后续扩展效果。
  官方输入 SHA、映射、完整相关方法 Code 及目标字段归属见
  `_work/altar-reborn-fix-20261212/root-field-ownership.json`。

### AUD-113：长时治疗餐期间屏蔽周期开始回调

- 阶段 P3，严重度低；2026-12-12 已修复。两个旧包精确负例、JDK25完整构建、
  同控制器Java17自然all3 / 3,050检查及旧HOME / Brain / 游泳含BREATH回归通过，见第441节。
  正式write复用自然helper；最终完整GTNH双版本及客户端验收待后续切片完成。
- U `MaidHealSelfTask` 经 `MaidCheckRateTask` 的 50–99 次检查节流后只要求非睡眠、允许吃饭及缺血至少2，
  不拒绝使用中。官方 Behavior 默认 `canStillUse=false`、`stop` 为空，任务结束不停止原生用物；
  默认治疗餐在已有 use 时仍运行饰品和随机营养治疗，原计时保持。
- L `EntityAIMaidHealSelf` 拒绝使用中并持有整段使用，`EntityMaid.startMeal/startDefaultMeal` 又增加门控。
  仅删除单个判断不能对齐，需独立周期启动器及自然 Brain 调度、WORK / 骑乘活动和冷却对照。
  WORK 受好感冷却，不能外推为每次长时工作餐必然重复奖励。
- 证据与候选在 `_work/meal-hand-lifecycle-20261212/remaining-alignment-audit.md` 及
  `_work/meal-periodic-scheduler-20261212/`。未发现平台不可实现理由或用户排除。

### AUD-114：等价新栈引用误取消正在使用的物品

- 阶段 P3，严重度低；2026-12-12 已修复，旧包精确负例、JDK25完整构建及Java17固定包
  四场景 / 27检查 / 38手动实体tick通过；正式write已接线，见 `TESTING.md` 第439节。
- 实际 Forge47.2.0 LivingEntity patch 先调用 `ForgeHooks.canContinueUsing`，允许时重绑当前手；
  默认实现接受非空、同物品 / damage / tags 的新栈，不要求 count 相同。
- L `MaidUseItemState.tick` 仅认原引用，GUI / 扩展等价替栈即取消。1.7.10 的 `isItemEqual` /
  `areItemStackTagsEqual` 可表达默认策略；任意现代 override 另需兼容桥，不豁免默认行为。
  需等价、变数量、改 tag / 物品的真实计时对照，候选及 Forge 证据在上述生命周期目录。

### AUD-115：NoAI setter额外停止既有物品使用

- 阶段 P3，严重度低；2026-12-12 已修复，旧包精确负例、JDK25完整构建、Java17固定包
  直接 / 借餐两场景 / 29检查及114四例、111 all58、109/110 all80回归通过；见 `TESTING.md` 第439节。
  正式write已复用两场景，最终完整包NoAI命令 / 移动 / 被动盾及跨JVM仍待总验收。
- U 管理员命令只调用原生 `Mob#setNoAi`，官方完整方法只更新标志；LivingEntity 用物在 AI 外更新。
- L `EntityMaid.setNoAi` 显式 `stopUsingItem`。旧第277节记录清主动用物，但明确的平台移动边界
  只涉及回家目标暂停，没有证明必须终止既有计时；不将现状记录视作用户批准排除。
  需直接 / 借餐中途切换对照，保持其他 NoAI 物理、主动移动及被动盾边界的回归。

### AUD-116：通用用餐入口附加饰品回调和额外拒绝条件

- 阶段 P3，严重度低；2026-12-12 已实施，六个独立旧包精确负例、JDK25完整构建及
  Java17固定发布包all9 / 60检查 / 16手动实体tick通过，见 `TESTING.md` 第440节。
- U `IMaidMeal` 不要求统一饰品回调，默认治疗 / 工作规则自行按营养快照、饰品、开始使用、结算顺序处理。
  已选中的规则直接执行，不因女仆已使用物品或回调改变手物而由通用入口追加拒绝。
- L `EntityMaid.startMeal` 为所有规则统一先发饰品，再检查使用状态 / 手物引用等条件；
  与扩展回调的可见顺序及调用次数不同。需保留选中规则和原参数，自定义规则自主处理饰品。
- 已采用 `_work/meal-periodic-scheduler-20261212/aud116-after111-production.patch`，
  默认入口保留原参数及回调前营养快照，旧HOME夹具同步饰品次数；正式write复用唯一helper。
  113的周期启动 / 开始结算、117–120及最终完整GTNH验收不由本片证明。

### AUD-117：默认用餐分类额外排除零营养或零时长食物

- 阶段 P3，严重度低；2026-12-12 已实施，两个独立旧包负例、JDK25完整构建及
  Java17固定包两个正例通过，旧HOME 5,221检查及后继all7通过，见第442节。
- U `DefaultMaidHealSelfMeal`、`DefaultMaidWorkMeal`、`DefaultMaidHomeMeal` 只检查可食用与对应黑名单；
  官方 `Item#isEdible` 只检查 FoodProperties 是否存在。L `MaidMealManager.DefaultMeal` 额外要求
  营养和使用时长为正，使合法 ItemFood 无法触发开始饰品与开始效果。
- 上游实际 Forge 47.2.0 在 start hook 后拒绝非正时长，不能据 vanilla start 推断零时长自动完成。
  分类应放行，但用物启动的正时长门保留；零时长仍执行规则开始效果，不消费、不触发食后事件。
  候选及官方 / Forge 证据在 `_work/meal-rule-boundaries-20261212/`，依赖 109 → 111 → 116 → 113。

### AUD-118：非玩家完成适配器的新动作与嵌套归属

- 阶段 P3，严重度低；这是已落地 AUD-116 完成桥的后继适配问题。2026-12-12 已实施，
  restart / nested独立旧包负例、JDK25完整构建及Java17固定包all7 / 50检查 / 33手动tick通过。
- U `IMaidMeal` 没有 `onMaidFinishEating`；该钩子是本端为 1.7.10 非玩家完成提供的适配器。
  116 仅记录 callback 前是否正在使用，并按请求手 / 栈绑定；扩展 stop / restart 后新动作会丢失
  适配器，外层嵌套 startMeal 又可能覆盖内层归属。不能把本端桥的缺陷称为缺失上游同名 API。
- 候选只为实际新开始、仍 active 且未绑定的动作补适配器，保留嵌套内层及无新动作的重评估。
  HOME 适配器遇到饰品实际启动的非食物时返回原分派，避免新增 ItemFood 强转异常。
  restart / nested独立负例及控制组在 `_work/meal-rule-boundaries-20261212/`；正式write共用唯一helper，
  read拒绝重跑，实际runner的36项合成契约通过。首次药水夹具误判decrStackSize末件对象已修正，
  完整构建和真实回归记录见第442节；最终合并包完整GTNH验收仍待完成。

### AUD-119：HOME 开始阶段的营养快照、下座及反馈边界

- 阶段 P3，严重度低；2026-12-12 已修复，五个旧包独立精确负例、JDK25完整构建、
  Java17固定包all5 / 51检查 / 8手动tick及117/118 all7 / 50检查回归通过，见第443节。
- U `DefaultMaidHomeMeal#onMaidEat` 在饰品回调前抓取营养 / 饱和，不在回调后复查座椅；
  仅正余数抽随机，计算点数为正就排程 HEART，不以实际好感增长为条件。
  L 对应 HOME 分支回调后复查座椅、重算营养、无条件抽随机，并以最终好感增长决定反馈，
  在回调下座 / 改 metadata、零余数、好感封顶或回调启动冷却时不同。
- 候选不改变选餐阶段的 HOME 资格、座椅、容量及冷却条件，仅对齐已选规则的开始效果。
  五组独立负例、真实原生粒子包捕获和正式接线证据位于
  `_work/home-meal-start-snapshot-20261212/`；内存 channel 捕获不代表实际 socket 客户端显示。
- 完整GTNH的BugTorch可替换Entity RNG，正式HOME随机夹具此前用 `new Random(seed)` 推导期望，
  与运行时算法可能不同。当前改用女仆实际RNG先采样再恢复相同seed，保留零 / 非正余数不抽样及正余数恰一次抽样断言；
  此为夹具修正，无生产行为改动。首次后继定向在Trumpet卸载失败未执行HOME；自然等待修正后的JDK25完整构建及
  私有完整包Java17定向HOME all5 / 51检查 / 8手动tick通过，正式冻结全套仍待完成，见 `TESTING.md` 第466–468节，既有历史专项结果不改写。

### AUD-120：同引用食物完成额外发布使用手装备事件

- 阶段 P3，严重度低；2026-12-12 已修复，独立旧包精确负例、JDK25完整构建及
  Java17固定包24例 / 2,047检查通过，同SHA的111 all58、109/110 all80回归通过，见第444节。
- 上游 `EntityMaid#setItemSlot` 才发布 `MaidEquipEvent`；官方 / Forge `completeUsingItem`
  仅在返回结果与使用栈引用不同时设置手部。普通食物返回原栈，末件也是同一零数量对象。
- 本端旧 `decrStackSize` 与109候选普通同引用setter均发布额外事件。这是已有差异，109的80例
  没有订阅装备事件，不能证明其已对齐。正常完成后111的最终OFF_HAND恢复仍应发布一次事件。
- 目标空栈需规范为null，可用包内专用方法校验原引用 / 耗尽后静默清槽并更新属性；不得全局静默，
  汤的新碗、药水末件新瓶、监听器显式换手及111恢复各有合法setter事件。
- 证据、官方药水返回值对照与建议负例见
  `_work/meal-event-remainder-20261212/review-current/README.md`；候选拟在111后独立验证。

### AUD-121：呼吸食物分类额外排除零概率水肺效果

- 阶段 P3，严重度低；2026-12-12 已修复；独立旧包精确负例、JDK25完整构建及
  Java17原控制器breath3 / 33检查、后继all5 / 67检查通过，见 `TESTING.md` 第445节。
- U `MaidBreathAirTask#isBreatheFood` 遍历食物效果，仅比较 WATER_BREATHING 类型，不读取效果概率。
  L `EntityAIMaidBreath#isBreathingItem` 委托 `MaidFoodEffects.hasEffect`，后者额外要求概率大于0。
  目标 `ItemFood#setPotionEffect` 合法保存概率0，分类与实际完成时抽样是独立步骤。
- 低氧、不能上浮且只持有零概率水肺食物时，上游会选择并开始使用，本端分类拒绝。
  应仅对齐分类，保留实际应用概率；需真实目标用物选择 / 完成、概率1及非水肺类型对照。
  证据和最小私有候选见 `_work/continued-audit-after115-20261212/README.md`，不与117默认三餐分类混同。

### AUD-122：家园餐候选去重改变扩展规则的抽样权重

- 阶段 P3，严重度低；2026-12-12 已修复；独立旧包精确负例、JDK25完整构建及
  Java17原控制器all5 / 67检查 / 16手动实体tick通过，见 `TESTING.md` 第445节。
- U `MaidHomeMealTask#start` 每槽遍历全部 HOME 规则，每条匹配都追加槽位，不 break；
  L `MaidHomeMeal#start` 每槽调用短路的 `findMeal`，只追加一次。
- 默认规则接受面包和苹果，扩展规则另接受面包时，上游候选为 `[A,A,B]`，本端为 `[A,B]`；
  概率及固定随机选择都不同。选中后上游仍只执行第一条匹配规则，不能靠额外执行回调补偿权重。
  应保留重复项及顺序，并用重叠 / 无重叠规则的确定性真实借餐检查；不需要统计或性能实验。
  证据和最小私有候选见 `_work/continued-audit-after115-20261212/README.md`；113、116–120未覆盖该候选构造。

### AUD-123：拾取候选缺少模拟前事件

- 阶段 P3，严重度低；2026-12-12 静态确认，尚未实施、编译或动态验证。
- U `EntityMaid#canPickup`（1075 / 1078）分别调用物品 / 箭的 `pickup...(entity,true)`；
  `pickupItem`（752）和 `pickupArrow`（857）先发布带simulate的前事件，取消即返回事件canPickup，
  随后才检查实体、延迟和库存。非模拟成功才消费 / 发布后事件。
- L `canPickupItem` / `canPickupArrow`（1122 / 1188）直接检查库存，不发布事件；实际入口先调用
  这些门控，随后仅发布false事件，令满包扩展处理也不可达。真实传感器 `MaidPickupEntitiesSensor`
  与碰撞路径均使用上述入口，不能用仅实际拾取事件的既有验证替代模拟契约。
- 应补模拟无副作用、取消返回决定候选及满包实际前事件对照，保留1.7.10原版箭映射等明确边界。
  续查证据在 `_work/continued-audit-after122-20261212/`。

### AUD-124：经验球拾取等待使用持久化Age

- 阶段 P3，严重度低；2026-12-12 静态确认，尚未实施、编译或动态验证。
- U `EntityMaid#pickupXPOrb`（796）要求 `entityXPOrb.tickCount>2`；L `canPickupExperience`
  （1168）使用 `orb.xpOrbAge>2`。1.7.10 `EntityXPOrb` 的Age读写NBT，用于经验球寿命；
  本次实体存活tick由 `ticksExisted` 表达，不随球Age恢复。
- 保存的旧球重新加载后Age仍可远大于2，本端首tick即可收取；上游仍等本次第3存活tick。
  需实际保存 / 重载、2 / 3边界及经验守恒，迁移仅设置Age的旧夹具，不以直接改字段当跨重载证据。
  原生及官方时钟归属证据在上述续查目录。
- 2026-12-12 接续核对：上游 `canPickup` 对经验球候选不设年龄 / 正经验值门；实际
  `pickupXPOrb` 先发布 `ExperienceResult`，再检查存活tick。本端把年龄和正经验值同时作为
  候选及事件前硬门，使新球错过传感器刷新、低龄球监听器不可达。仅替换时钟字段不够；
  本项还需对齐候选与实际事件顺序，并独立覆盖新生候选、低龄事件及零面值球。
  候选bundle须同步更新，旧14例/5负模式尚不能证明该增补范围。

- 2026-12-12 完成：物品 / 箭候选改用无副作用的模拟拾取并让取消结果决定候选；
  实际拾取的前事件先于实体延迟 / 栈 / 容量检查。经验球候选移除Age与正经验值门，
  实际事件先于存活时钟及死亡检查，时钟改用本次 `ticksExisted>2`。
  四个AUD-123独立旧包负例、四个AUD-124独立旧包负例均准确复现；修复包专项17例、
  139检查及9次真实 `World.updateEntity` 全通过。完整构建和formal接线证据见 `TESTING.md` 第446节。

### AUD-125：附魔金苹果误用普通金苹果的主人投喂优先级

- 阶段 P3，严重度低；2026-12-12 修复并完成独立发布包专项。
- U `entity/task/TaskFeedOwner.java:72–96` 只对普通 `Items.GOLDEN_APPLE` 使用半血特殊规则，
  独立的附魔金苹果走普通食物饥饿优先级。L `task/TaskFeedOwner.java:70–80` 只判断
  `Items.golden_apple`，把目标1.7.10的metadata 1附魔变体一并处理。
- 目标 `ItemAppleGold` 实际区分metadata 0 / 1；官方1.20.1映射和物品静态初始化证实两独立物品。
  健康20 / 饥饿16的主人面对附魔金苹果，上游返回HIGH，本端LOWEST，实际投喂AI因此拒绝。
  修复应限定普通变体，保留目标原生食用药效及其它投喂规则；与AUD107反向玩家喂女仆入口不同。
  独立候选、旧包反例和修复包实际AI证据见 `_work/audit-after124-resume-20261212/` 及 `TESTING.md` 第447节。

- 已修复：特殊低血量优先级只识别1.7.10 `Items.golden_apple` metadata 0；metadata 1回到普通食物
  饥饿优先级。旧冻结包精确复现预期断言，修复包14例 / 175检查通过（8公开priority、6实际AI、
  4次原生食用完成）；JDK25完整构建、Java17 controller/addon隔离及正式runner 24项owner / 29项
  synthetic formal contract通过，证据见 `TESTING.md` 第447节。

### AUD-126：替身地藏在交互事件总线内提前销毁玩家手物

- 阶段 P3，严重度低；2026-12-12 已修复并通过独立原生交互专项；最终整包write/read仍待验收。
- U `item/ItemSubstituteJizo#onEntityInteract` 只缩减原栈并取消交互；L
  `event/maid/UseSubstituteJizoEvent` 在生存末件时主动调用 `destroyCurrentEquippedItem`。
  真实 `MaidInteraction` 尚未结束发布 `InteractMaidEvent`，后续 LOWEST / receiveCanceled
  监听器已见空手和提前的销毁事件；上游此时仍持原零数量引用，销毁尚未发生。
- 目标 `EntityPlayer#interactWith` 在成功实体交互返回后检查原引用并完成耗尽销毁，
  与现代Forge的完成阶段一致。晚监听器补回原栈数量时，原生还能保留它；提前清槽则不能。
  旧第204节只核最终数量，不覆盖该时序，不能作为豁免。
- 真实源码与Forge补丁证据、最小候选在 `_work/audit-after125-resume-20261212/`；
  修复与负例 / 正例证据见 `TESTING.md` 第448节。

### AUD-127：主人喂药末件容器强制占手并绕过原生销毁

- 阶段 P3，严重度低；2026-12-12 已修复，JDK25完整构建及Java17独立发布包专项通过。
- U `event/maid/ApplyPotionEffectEvent` 生存缩减原药水 / 奶桶后调用通用
  `ItemHandlerHelper.giveItemToPlayer`，先合并同类容器再找空槽。L 末件直接替换当前槽。
  currentItem=5且slot0已有玻璃瓶时，上游新增瓶合并slot0，本端占slot5；原引用改变还令
  目标 `EntityPlayer#interactWith` 跳过末件销毁事件。
- 目标 `InventoryPlayer` 只认null为空槽，现代空栈可用；修复须同时处理容器合并 / 满包时的
  耗尽槽位利用和原生引用完成，不能仅删除setter或提前手动销毁。保留目标原生药效与牛奶治愈规则。
- 上游helper和原生交互证据同126目录；需药水 / 牛奶、末件 / 多件、创造、已有容器 / 空位 / 满包
  与晚监听器控制。旧第77节的最终容器数量不证明合并顺序与事件归属。
- `MaidPotionContainerBridge` 在入包期间将耗尽原槽适配为空槽；容器进入其它槽时恢复原引用，
  在玩家成功实体分支原生完成。耗尽槽接收容器或晚监听器切手时，保留新手物并在同一完成位置发布
  原药物销毁事件；晚监听器恢复源数量则不销毁。返还时源尚有余量、监听器随后耗尽并切手也覆盖。
- 目标 Forge 的 `PlayerDestroyItemEvent.original` 是耗尽原引用；现代 Forge 的对应事件传交互前副本。
  本端保留目标原生payload契约，未声称其值 / 引用身份与现代等价；可移植的完成时点、次数、切手和
  容器守恒已修复，不能将切手漏事件混作该API边界。两个旧包独立负例和同控制器39例 / 399检查通过，
  含43次实际 `EntityPlayerMP#interactWith` / 16次销毁，见 `TESTING.md` 第450节。
  正式专服已复用同helper并完成Java17控制器隔离；最终完整GTNH同包验收仍待后续。

### AUD-128：拾取事件回调后未重查目标状态及P点投掷冷却

- 阶段 P3，严重度低；2026-12-12 已修复，JDK25完整构建及Java17独立发布包专项通过。
- U `EntityMaid#pickupItem`、`pickupArrow` 和 `pickupPowerPoint` 先发布实际拾取事件，随后分别检查
  目标 `isAlive()`；P点还要求 `throwTime == 0`。L 对物品、箭、P点先检查一次目标状态再发布事件，
  回调若将目标销毁，方法仍会尝试入包 / 结算；P点入口没有投掷冷却门。
- 该差异不同于AUD-123的 `simulate=true` 候选事件；XP的真实事件后 `isDead` 与 `ticksExisted` 检查
  已由AUD-124对齐，本项不重复覆盖。需在真实服务端监听器内销毁目标，证明物品 / 箭不入包、P点不结算，
  并核对事件取消、冷却边界及目标端 1.7.10 的物品 / 箭映射。
- 完成时实际事件先于目标有效性检查；P点公开 `throwTime` 仅在正值时递减，实际女仆拾取与玩家碰撞
  都要求计时器恰好为零；玩家 `xpCooldown` 对应上游 `takeXpDelay`，也使用严格零值门。
  四个旧包负例精确复现，修复包21例 / 158检查 / 10次真实实体更新通过，含玩家正负冷却边界及
  原AUD-123/124回归，见 `TESTING.md` 第449节。已发现的实际入口重复女仆策略门由后继AUD-130单独跟踪，
  本项不声明该后继范围或最终整包验收已完成。

### AUD-129：妖精闲置女仆注视目标与获取过滤

- 阶段 P3，严重度低；2026-12-12 已应用共享工作树并接入正式专服 write。JDK 25 build 通过；
  r5 Java17、Java25正式完整write/read均通过，十二例 / 75检查 / 44自然tick有实际证据；完整客户端自动验收及103张新截图实审已完成，未发现新增确认缺陷，按所列范围关闭本实现项。
- U `entity/monster/EntityFairy.java:89–96` 注册玩家、女仆、随机张望目标，优先级为 4 / 5 / 6，
  两个注视目标范围均为 8 格；L 原先只有玩家优先级 4 与随机张望优先级 5，没有女仆注视目标。
- 目标 1.7.10 `EntityAIWatchClosest#shouldExecute` 对非玩家只按扩展 AABB 查找，距离门在
  `continueExecuting` 才执行；上游获取时就经 `TargetingConditions` 过滤。候选为普通可视目标补
  获取距离门，防止范围外女仆在首个执行 tick 被短暂注视，并将随机张望移至优先级 6。
- 本地 Mojang 官方 `_work/placement-1.20.1/client.jar` / `client-mappings.txt` 已核对
  `LookAtPlayerGoal=bnd`、`TargetingConditions=bqm`、`EntityGetter=cmd`：构造时使用
  `forNonCombat().range(lookDistance)`；`bqm#test` 仅当距离平方大于有效范围平方时拒绝，
  普通可视目标恰好 8 格包含。证据在 `_work/fairy-maid-look-20261212/upstream-look-targeting-javap.txt`。
- 同一字节码还确认 `canBeSeenByAnyone`、隐身可见率缩距、视线检查，以及按双方脚底距离过滤、按观察者眼位选最近；
  上游非玩家分支的候选 AABB 精确按 `(range, 3, range)` 扩展，因此保留 3 格垂直查询半径；
  `TargetingConditions#test` 的距离门使用双方脚底坐标；`EntityGetter` 仅在已过滤候选中以观察者眼高排序。
  玩家另排除骑在观察者上的乘客链。原生 `EntityAIWatchClosest` 不提供同等获取语义，候选现均补入。
  目标 1.7.10 `isEntityAlive`、`isSneaking` / `isInvisible`、`getEquipmentInSlot(1..4)` 与
  `EntitySenses#canSee` 能表达这些条件；原生没有旁观者模式，创造模式仍合法。
  上游头颅额外缩距只匹配指定原版观察者类型，妖精不匹配，无须凭平台差异省略可移植规则。
  `LivingEntity` / `EntitySelector` 反汇编另在该目录 `upstream-living-javap.txt` / `upstream-selector-javap.txt`。
- 实现位于 `EntityFairy.FairyWatchClosest`，正式控制器 `DedicatedFairyLookChecks` 在真实
  `WorldServer` END tick 观察世界时间与妖精 `ticksExisted` 推进，以十二例检查普通女仆 8 / 8.01 格、
  优先级、无效较近目标、眼位排序、隐身 / 潜行缩距和玩家乘客；第451节保留最初接线状态，
  最新r5 Java17、Java25正式完整通过见 `TESTING.md` 第469、471–473节，完整客户端自动验收及103张新截图实审亦已完成；独立IME和真人听测门槛仍不据此关闭。
- 正式来源合同已接入 helper / 必需生产 owner 的实际 CodeSource 与 SHA、启动前及验收时 mods 全量
  唯一 owner 扫描、冻结注入输入匹配，以及 FAIL / 畸形 / 重复 / read 重跑拒绝；78项实际函数合成
  检查通过，仅是静态合同证据，不能据此提前关闭本项。
- 完整包r2的BOUNDARY超时已定位到BugTorch `replaceRandomInEntity` 使用的Xoshiro RNG与旧固定种子假设不符；
  夹具现仅控制实际watch / idle概率门，保留生产目标筛选、自然tick及优先级检查，并记录真实调用次数。
  更新后的JDK25完整构建及2正例 / 11write反例 / 50read反例合成合同检查通过，实际来源在合成检查中被stub，
  不证明运行行为。随后完整包Java17私有定向发布专项取得PASS，12例 / 75检查 / 44世界及妖精自然tick；
  r3正式控制器亦已在完整包Java17 write实际通过同样十二例 / 75检查 / 44自然tick，但同次运行随后在Trumpet断言失败、read未开始；
  后续r5正式完整Java17、Java25 write/read已通过；完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第464–465、469、471–473节。

### AUD-130：拾取 API 的候选模拟事件与调用方策略边界

- 阶段 P3，严重度低；已实现并接入正式专服 write，JDK 25 build 通过；四个旧包负例及修复包专项通过，r5 Java17、Java25正式完整write/read亦通过52例 / 231检查，客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第469、471–473节。
- 上游 `EntityMaid#canPickup` 对物品 / 箭调用带 `simulate=true` 的拾取入口，模拟前事件可决定候选；实际 `pickupItem`、`pickupArrow`、经验球和 PowerPoint 拾取入口发布真实事件后按目标状态 / 原生时序处理，不重复执行拾取类型、驯服、女仆存活等自动调用方策略门。
- 本端已把模拟事件结果用于候选查询，并将自动拾取策略留在附近查询、磁铁及传感器调用方；实际拾取入口不再重复拒绝策略不满足的目标。`DedicatedPickupApiChecks` 覆盖物品、箭、经验球、P点的直接入口、事件回调、附近策略及取消控制；正式runner要求52个有序case、唯一summary、来源/SHA与read防重。
- `_work/aud130-pickup-direct-api-candidate-20261212/` 的四个 `*-negative-negative-*` 运行均为 `NEGATIVE_BASELINE_CONFIRMED`、Java 17.0.21、退出码0；`release-all-acceptance-20261212-152015-732/verification.json` 为 PASS，52个case、231检查、零FAIL。生产 SHA `1C6CB5D3AA96B01F3D9FB877477536BB5CE7998510E8982698D08859AFE812F1`；此专项不替代新冻结输入的双版本完整专服，完整记录见 `TESTING.md` 第452节。

### AUD-131：拾取批次按完整候选快照处理

- 阶段 P3，严重度低；已实现并接入正式专服 write，JDK 25 build 通过；r5 Java17、Java25正式完整write/read通过，完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷。
- 上游 `EntityMaid#pushEntities` 与 `ItemMagnetBauble#handlePickup` 先取完整范围候选并应用 `canPickup`，再按该候选批次执行实际拾取。本端原先按类别重复查询 / 立即处理，监听器改变后续目标或背包状态时，会影响当前批次范围与顺序；磁铁也独立实现相同循环。
- 本端新增 `EntityMaid#pickupEntitiesInBounds`，先冻结附近实体、完整收集允许候选，再进入真实拾取；普通附近查询与磁铁共用该流程，大范围回退仍只扫描已加载实体。正式 `DedicatedPickupBatchChecks` 经真实服务端入口覆盖 nearby / magnet / large 三类collector，各15个有序情景，并验证真实来源及read防重。
- r5 Java17、Java25完整包实际通过45例 / 908检查，含批次顺序、回调修改、容量 / 取消及目标变化；正式合同和剩余验收边界见 `TESTING.md` 第469、471–473节。

### AUD-132：御币副手不得触发主手鸟居使用

- 阶段 P3，严重度低；已实现并接入正式专服 write，JDK 25 build 通过；r5 Java17、Java25正式完整write/read通过，完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷。
- 上游 `ItemHakureiGohei#useOn` 仅在 `InteractionHand.MAIN_HAND` 进入多方块检查；本端 Backhand 将选中副手映射到原生1.7.10当前槽，使御币副手可能走 `ItemGohei#onItemUse` 并构建祭坛。
- 本端在Backhand已加载且当前操作来自副手时拒绝方块使用；正式夹具经原生玩家方块交互检查副手拒绝、鸟居方块 / metadata / 御币栈 / 成就保持不变，并用主手成功构建作为控制。r5 Java17、Java25完整包两例 / 20检查通过，见 `TESTING.md` 第469、471–473节。

### AUD-133：仆人铃换绑或查询失败清除旧定位

- 阶段 P3，严重度低；已修复并接入正式专服 write，JDK 25 build 通过；r5 Java17、Java25正式完整write/read通过，完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷。
- 上游 `ItemServantBell#recordMaidInfo` 更新铃铛UUID / 提示时保留既有 `ServantBellShow`；释放后未找到女仆时只报告无结果，不清理旧定位。本端此前在换绑和查询失败路径清除此位置，展示的旧定位会被静默丢弃。
- 本端现在保留这两个路径中的旧定位。正式 `DedicatedServantBellParityChecks` 覆盖重绑保留和无结果保留，runner有来源/SHA与read防重合同；r5 Java17、Java25完整包两例 / 7检查通过，见 `TESTING.md` 第469、471–473节。

### AUD-134：Trumpet 召回提示及跨维已加载女仆统计

- 阶段 P3，严重度低；已修复并接入正式专服 write，JDK 25 build 通过；私有定向四例 / 1,233检查及r5正式Java17、Java25完整write/read四例 / 1,311检查均通过，完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷。
- 上游 `ItemTrumpet#releaseUsing` 召回后不发送额外的召回数量聊天，只用主人女仆索引提示待定位数量；同时当前已加载女仆的全服实体查询与索引计数互不重复。本端此前发送额外 `trumpet.recalled`，并仅从本维玩家解析主人，导致已加载的跨维女仆可能被算作未加载。
- 本端移除额外召回消息，`MaidWorldHelper#findAll` 按主人UUID搜索所有已加载维度实体；未加载计数再排除所有已加载主人女仆的UUID，而仅传送当前维度女仆。正式 `DedicatedTrumpetParityChecks` 覆盖零召回无聊天、跨维已加载排除、真实区块卸载后的未加载提示和本维召回，含来源/SHA与read防重。r3后继诊断确认AngerMod加入提示污染；严格分阶段捕获后的首次定向又暴露同步卸载假设。Hodgepodge字节码600tick保护是强解释，未直接观察旧失败瞬间内部状态；改为1200自然server tick上限后，私有定向实际在600tick记录provider / 实体均移除且仍存活，四例及原有索引 / 查询 / 提示检查通过。r5正式Java17、Java25完整write/read随后也通过；Java25本次第639tick才实际观察到chunk / entity均移除，完整客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第465–469、471–473节。

### AUD-135：Joy 方块重载后立即拆除未清理仍载客座椅

- 阶段 P3，严重度低；2026-12-12 续审发现并应用修复。`TileEntityJoy#readFromNBT` 有意清空不持久化的运行时实体 ID；当方块实体和已保存 `EntitySit` 加载后、座椅第一次 tick 回写 ID 前拆块，本端 `BlockJoy#breakBlock` 原先只按 ID 删除，导致载客座椅和玩家遗留。
- 上游 `ref/upstream-1.20/src/main/java/.../block/BlockJoy.java#onRemove` 通过方块实体保存的座椅 UUID 删除实体。本端沿用 1.7.10 运行时 ID，但在 ID 不存在或目标不是 `EntitySit` 时回退 `EntitySit.findSeat(world,x,y,z,type)`，使用座椅 NBT 已保存的关联方块坐标；存在 ID 的通常路径保持不变。
- 新专项已接入正式 `DedicatedBehaviorChecks#joySeatLifecycle`：对真实 joy 方块、真实 WorldServer 座椅和女仆乘客执行 TileEntityJoy NBT write/read，确认 ID 重载后为 -1，再立即调用真实 `BlockJoy#breakBlock`，检查座椅死亡且女仆脱离。JDK25构建及r5 Java17、Java25完整正式write/read已通过，客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第453、469、471–473节。

### AUD-136：祭坛实体占位物缺少按配方选择的名称与图标

- 阶段 P5，严重度低；2026-12-12 静态确认后在当前切片实现。配方名、专属图标、模型纹理回退、动画元数据及 atlas 资源重载均已适配；JDK 25 完整构建 / controller 隔离、Mesa 26客户端专项及r5最终冻结完整客户端自动验收通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第454、472–473节。
- U `item/ItemEntityPlaceholder.java#getName` 按 `RecipeId` 的 namespace 和末段路径选择
  `jei.<namespace>.altar_craft.<basename>.result`；`initializeClient` 注册
  `client/renderer/tileentity/TileEntityEntityPlaceholderRenderer.java`，依次选择配方同名 item 模型、
  配方贴图及通用占位贴图。L 同物品仅有通用名称与图标，没有对应 renderer；三类内置配方
  `spawn_box`、`spawn_lightning_bolt`、`reborn_maid` 的专属显示资源和翻译键也未引入。
- 目标反编译源码已确认 `Item#getItemStackDisplayName(ItemStack)`、Forge `IItemRenderer`、
  `MinecraftForgeClient#registerItemRenderer` 和 `IResourceManager#getResource` 可用于适配；
  现有 `HeldModelItemRenderer` 已使用 GTNHLib JSON 模型及重载接口，不需新增现代依赖。
  但 GTNHLib 0.11.54 不提供这三份上游模型依赖的 `item/generated` 父模型，不能直接复制 JSON；
  `spawn_box` / `reborn_maid` 贴图另带动画元数据，须保留其帧语义并核对资源许可。
- 本端 `ItemEntityPlaceholder` 使用 `RecipeId` 构造与上游一致的翻译键；`ItemEntityPlaceholderRenderer`
  在 1.7.10 以 Forge `IItemRenderer` 将生成式模型 `layer0`、配方贴图和通用图标按序映射至物品 atlas，
  并在资源重载时重建注册。内置三种上游图标和两份动画元数据已保留原许可、帧尺寸与两 tick 帧时长。
- `MaidEntityPlaceholderSmoke` 在 Mesa 26 实际客户端检查三种配方名称 / atlas 图标、addon 嵌套纹理路径、
  未知与非法 ID 回退、生成式模型优先级、动画资源、真实 framebuffer 绘制及资源重载后再次绘制；
  开发实例对应日志和运行目录见 `TESTING.md` 第454节；后续r5最终冻结242模组visual/1已取得唯一精确
  `MAID_ENTITY_PLACEHOLDER_PASS recipes=3 names=true atlas=true model-precedence=true fallback=true animated=2 render=true reload=true`，
  独立占位物及完整客户端报告均为PASS，见第472节。103张新截图实审已完成且无新增确认缺陷，独立人工门槛仍待完成，不据自动核验关闭总目标。

### AUD-137：灭火剂加入世界被取消时仍应消耗工具

- 阶段 P3，严重度低；2026-12-13 对照上游复审确认。本端此前仅在 `spawnEntityInWorld` 返回 true 时才扣灭火器耐久；
  上游 `MaidExtinguishingTask#start` 与 `TaskAttack#doExtraAttack` 都在发起实体加入后无条件扣耐久。
- 上游 `MaidExtinguishingTask.java:48–50,57–59,64–66` 每个独立投放分支均扣耐久并挥手；本端
  `EntityAIMaidExtinguish#launchAt` 曾在 Forge 取消 `EntityJoinWorldEvent` 时提前返回。上游
  `TaskAttack.java:90–98` 也无条件扣副手耐久并报告附加攻击完成；本端原先提前返回 false。
- 现在两处生产代码都不再根据加入世界的布尔结果跳过后续耐久处理；goal 仍按实际工具手挥动，近战附加攻击保持上游没有额外挥手的行为。
  专项要求取消的每次合法投放都消耗耐久，同时由 Forge 阻止灭火剂进入世界；覆盖连续重试和副手近战附加攻击。
- 最终专项、JDK 25 构建及整包验收状态记录于 `TESTING.md` 第455节；本项不以专项通过代替冻结 GTNH 发布包验收。

### AUD-138：Joy 座椅加入被取消时仍应记录并挂载座位

- 阶段 P3，严重度低；对照上游 `BlockJoy#use` 与 `startMaidSit` 确认。本端此前在 `spawnEntityInWorld` 返回 false 时拒绝交互并提前返回，未写入座椅 ID，也未尝试挂载乘客；上游两个路径都忽略实体加入结果，继续记录座椅 UUID 并调用乘客挂载。
- 本端 `BlockJoy#trySit` 是玩家交互和女仆 AI 共用入口。现已忽略实体加入的布尔结果，并保持上游的座位关联及挂载顺序；普通未取消路径不变。
- `DedicatedBehaviorChecks#joySeatCancelledJoin` 通过原生玩家方块交互及女仆 AI 入口，分别取消 `EntitySit` 的真实 Forge 加入事件，检查交互结果、座位 ID 和双向挂载引用；正式 runner 要求包含 `DEDICATED_JOY_SEAT_CANCEL_JOIN_PASS` marker。最终双版本冻结包结果见 `TESTING.md` 第456节。

### AUD-139：普通灭火任务错误地使用副手灭火器

- 阶段 P3，严重度低；2026-12-13 复审发现。上游 `MaidExtinguishingTask#start` 只读取主手，并在主手灭火器损坏后停止后续分支。本端此前使用 `MaidInventory#findHand`，会从副手启动灭火任务，也会在主手消耗后改用副手继续本轮投放。
- `EntityAIMaidExtinguish` 现在只检查主手灭火器，末次耐久损坏后不会转用副手；单次行动的栈引用后续按 AUD-140 进一步修正为同一主手快照。`TaskAttack#doExtraAttack` 明确使用副手，二者入口分开。
- `MaidExtinguishLocalSmoke` 的十三场景矩阵现覆盖“仅副手不启动”及“主手末次耐久后不切副手”；正式专服控制器也检查副手门控并要求 `DEDICATED_EXTINGUISH_MAINHAND_ONLY_PASS`。专项和最终冻结包结果见 `TESTING.md` 第455、457节。

### AUD-140：实体加入回调换手后的灭火工具引用

- 阶段 P3，严重度低；2026-12-13 复审确认，已修复并扩展专项。上游 `entity/ai/brain/task/MaidExtinguishingTask#start` 只捕获一次主手栈，主人、自身及附近三个分支使用同一引用；本端此前每个分支重新读取主手，加入回调替换物品时会跳过后续分支或改扣新工具。
- 上游 `entity/task/TaskAttack#doExtraAttack` 则在加入实体之后读取当前副手并扣耐久；本端此前捕获加入前的副手，扣减对象不同。两条路径在旧栈损坏后直接清槽，还可能删除回调刚放入的替换物。
- 本端现分别按上游取栈时机适配，并在清除耗尽工具时要求槽仍指向该引用。十九场景及加入 AUD-141 后二十场景开发专项均已通过，包含六个新增换手 / 耗尽场景；正式 write 已接六例 / 八次真实 `EntityJoinWorldEvent` 回调及 read 防重。首轮合并包Java17 write在正式夹具加入无Channel主人时失败；补齐Channel后的r2 JDK25完整构建通过，Java17完整包write实际输出六个有序case及唯一PASS。该运行随后妖精BOUNDARY超时、read未开始，局部通过不代替最终整包验收。第455节旧十三场景结果保留为历史范围，新专项及网络证据边界见 `TESTING.md` 第458、460–461、463节。
- 后续r5正式Java17、Java25完整write/read已通过，同冻结输入中六例 / 八次回调和read防重均由正式runner验收；客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第469、471–473节。

### AUD-141：主人灭火投放距离须严格小于两格

- 阶段 P3，严重度低；2026-12-13 续审确认并修复。上游 `entity/ai/brain/task/MaidExtinguishingTask#start` 使用 `maid.closerThan(owner, 2)`；其距离平方严格小于4，恰好两格时只设置导航。本端原先以 `distanceSq > REACH_SQ` 判断追赶，导致恰好两格就投放、扣耐久并挥手。
- `EntityAIMaidExtinguish#updateTask` 现以 `distanceSq >= REACH_SQ` 进入导航分支；距离仍按双方实体位置计算，不改变自身及附近灭火的独立分支。`MaidExtinguishLocalSmoke` 已新增同一主人2.0格拒绝 / 1.9格允许的控制场景，总数扩为20例。
- 新版二十例开发专项已通过，正式专服两例 / 22检查及 runner 唯一summary、有序case和read防重已接线；首次合并运行的无Channel主人夹具已修正，r2 JDK25完整构建通过并冻结四个输入。r2 Java17完整包write实际输出两例及唯一PASS，但同次运行随后妖精BOUNDARY超时、read未开始；当时最终同冻结包双版本专服及完整客户端仍待验收，见 `TESTING.md` 第460–461、463节。
- 后续r5正式Java17、Java25完整write/read已通过，两例 / 22检查和read防重均由正式runner验收；客户端自动验收已通过，103张新截图实审已完成，未发现新增确认缺陷，见 `TESTING.md` 第469、471–473节。
