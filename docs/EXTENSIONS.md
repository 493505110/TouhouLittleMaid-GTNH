# 附属模组扩展入口

本端按 `docs/UPSTREAM.md` 锁定的上游提供 `api.ILittleMaid` 和 `api.LittleMaidExtension`。
扩展类必须为公开、非抽象类，具有公开无参构造器，并标注 `@LittleMaidExtension`。
附属模组仍需使用本端及 Forge 1.7.10 的类型编译；此入口不提供 1.20 二进制兼容。

## 发现与生命周期

- `preInit` 只读取 FML `ASMDataTable` 的类名，不实例化扩展。
- 本模组 `postInit` 在内置注册及所有模组的 `init` 完成后实例化扩展。
  FML 1.7.10 的扫描结果没有稳定顺序，本端按完整类名排序并去重。
- 按注册器依次调用全部扩展，然后处理下一注册器，保持上游的注册器顺序。
  每个扩展只实例化一次，重复初始化不会重复注册。
- 不合法类型、无公开无参构造器、构造失败或缺少依赖的扩展会记录错误并跳过。
  已加载扩展的注册回调报错时中止启动，避免把部分注册误报为成功。
- 客户端提示回调在共同注册之后执行，收到实际已注册的 `MaidTipsOverlay`。
  共同扩展类覆盖客户端回调时，须同样加上 `@SideOnly(Side.CLIENT)`。

## 当前可用回调

| 回调 | 本端注册方法 |
| --- | --- |
| `addExtraMaidBrain` | `manager.addExtraMaidBrain(IExtraMaidBrain)` |
| `addMaidTask` | `manager.add(IMaidTask)`，任务注册器仍为 `task.MaidTaskManager` |
| `addMaidBackpack` | `BackpackManager.add(IMaidBackpack)` |
| `bindMaidBauble` | `api.bauble.BaubleManager.bind(Item, IMaidBauble)` |
| `addMultiBlock` | `manager.add(IMultiBlock)` |
| `addChestType` | `ChestManager.add(IChestType)` |
| `addMaidVehicle` | `VehicleManager.add(IMaidVehicle)`（本端扩展） |
| `addMaidMeal` | `manager.addMaidMeal(MaidMealType, IMaidMeal)` |
| `registerTaskData` | `TaskDataRegister.register(TaskDataKey)` |
| `registerChatBubble` | `ChatBubbleRegister.register(IMaidChatBubble)` |
| `registerBroomControl` | `BroomControlManager.register(IBroomControl.Factory)` |
| `registerSpecialCropHandler` | `SpecialCropManager.add/addSeed/addCrop` |
| `registerMaidEdibleBlock` | `manager.add(IMaidEdibleBlock)` |
| `addMaidTips`（仅客户端） | `MaidTipsOverlay.addTips/addSpecialTips` |
| `addAdditionMaidLayer`（仅客户端） | `RenderMaid.addLayer(IMaidRenderLayer)` |
| `addHardcodeAnimation`（仅客户端） | `AnimationManager.register(AnimationState)` |

原有直接静态注册接口继续可用，回调与直接注册写入同一份注册器。
钓鱼类型仍通过 `FishingTypeManager.addFishingType` 注册；锁定版本上游的 `ILittleMaid` 没有对应回调。
`IFishingType.suitableFishingHook` 同时检查可投放位置与已存在鱼钩的有效位置；自定义类型默认不接受短暂离水宽限，
可覆写 `allowsTemporaryOutOfWater()` 显式启用。默认原版钓鱼类型已启用该宽限。

## 第三方功能背包

通过 `addMaidBackpack` 注册 `api/backpack/IMaidBackpack`。原有 ID、物品、容量与穿脱回调保持可用，
新增入口均有默认实现，原有简单背包无需补实现。七种内置背包及旧熔炉 / 储罐 NBT 保持原路径。

- `getTakeOffItemStack` 返回自定义卸下物品，可将数据写入产物 NBT；死亡时玩家与替换物品参数可为空。
- 死亡时先生成 `getTakeOffItemStack` 快照，再在数据分离前调用 `onSpawnTombstone`；
  无实际墓碑的死亡路径也先执行收集再散落。此顺序与锁定上游一致。
  专用库存应只由卸下物品 NBT 或墓碑中的一处持有；可根据 `player == null` 区分死亡快照。
  墓碑回调随后清空库存不会修改已生成的物品快照，扩展须避免两处重复保存同一批物品。
- `hasBackpackData` / `getBackpackData` 创建 `IBackpackData`。实例按女仆和当前背包缓存，
  通过 `EntityMaid#getBackpackData` 读取，不要重复调用工厂。`load` / `save` 对应实体的
  `MaidBackpackData` 标签，`serverTick` 只在当前包装备期间运行；旧存档缺标签时保留工厂默认值。
- `createContainer` / `createClientGui` 提供配对的原生 1.7.10 容器与界面；空值回退标准背包页。
  客户端回调返回 `Object` 并标注 `@SideOnly(CLIENT)`，避免公共接口描述符加载客户端 GUI 类。
  入口检查归属、距离和当前背包；自定义容器仍应在 `canInteractWith` 中持续检查权限和包 ID。
- 标准 `MaidBackpackContainer` 将 `IBackpackData` 最多 256 个字段通过原版 progress 包同步，
  编号从 16 开始，值为有符号 16 位。自定义容器可定义自己的同步协议；此接口不自动同步整个 NBT。
- `getBackpackModel` / `getBackpackTexture` 返回本端 Bedrock JSON 和纹理的 `ResourceLocation`，
  替代上游烘焙模型类型；空模型不绘制包体。客户端 `offsetBackpackItem` 在保护的 GL 矩阵内
  调整背部展示物，保留现有定位骨骼、隐藏与动画规则。

这些是本端 1.7.10 扩展契约，不提供上游 1.20 的二进制兼容。新增数据只按当前已注册背包保存，
卸载提供该背包的附属模组前应先备份并取下背包，避免失去扩展专用数据。

独立附属 JAR 的自动发现及双端契约已由本仓库夹具验证，复现命令和范围见 `TESTING.md` 第 250 节。
夹具经 `mods/` 扫描与 `@LittleMaidExtension` 注册，覆盖专用服存档 / 穿脱 / 死亡、客户端模型及原生 GUI
字段同步；这不表示任意已发布第三方附属或完整 GTNH 整包已验收。

## 匠魂工具作业

在服务端直接移除方块的采矿、伐木等任务可以复用
`compat.tconstruct.TConstructHarvestCompat`。用 `canUse(stack, block, meta)` 判断工具是否适用。
任务自身仍须检查工作范围、方块保护、采掘等级和掉落资格。保存原主手物品引用、方块和
元数据，成功移除后调用一次 `afterHarvest(maid, stack, block, meta, x, y, z)`。
此方法处理匠魂耐久和可选的 Iguana Tweaks 经验。调用者不要另扣耐久或添加经验。

通过玩家破坏流程处理的方块不要再调用此接口。使用 `EntityAIMaidFarm` 的收获回调由
农务 AI 在收获后、补种前统一处理，作物处理器也无需重复调用。

## 女仆任务数据

扩展在 `registerTaskData` 中注册带命名空间的 `TaskDataKey`。键通过 `writeSaveData` / `readSaveData`
定义存档格式，可另行覆盖 `writeSyncData` / `readSyncData` 控制客户端可见内容。`EntityMaid#setData`
仅更新服务端值，`setAndSyncData` 会向追踪该女仆的客户端发送更新。新开始追踪的客户端会收到完整同步快照。
数据在实体 NBT 中按键名保存，未安装对应扩展的客户端会忽略未知键。

注册器在 `postInit` 回调结束后关闭。扩展应在此之前完成全部任务数据键注册。

## 容器适配

`IChestType` 允许扩展将 TileEntity 映射到 1.7.10 `IInventory`，或提供自定义库存包装器。
普通实现 `IInventory` 的 TileEntity 已由本端默认适配器覆盖。后注册的扩展类型优先匹配，
所以扩展可以为已有库存提供访问权限和打开计数规则。无线 IO 绑定会调用 `canOpenByPlayer`，
自动传输会检查 `getOpenCount` 并使用 `getInventory` 返回的库存对象。

复合或包装库存应覆盖 `getInventoryParts(TileEntity, IInventory)`，返回实际参与传输的所有底层
`IInventory` 对象，包含可独立打开的组件和 GUI 槽位使用的库存对象；嵌套包装须由适配器展开。
默认返回传输库存本身，原有单库存适配器无需修改。返回值每次传输重新取得，不缓存组件关系。
任一组件正在打开，或通过原版双箱与正在打开的库存共享组件时，本次传输在发布
`MaidWirelessIOEvent` 前暂停；关闭后可恢复。组件是 TileEntity 时，也检查其匹配适配器的打开人数。
组件包含女仆自己的库存时拒绝传输，避免同一库存通过不同视图互相搬运。

适配器仅可解析已加载的组件；暂时无法取得完整集合时返回 `null`、空列表或包含 `null` 的列表，
本次传输将暂停。组件清单仅用于保护判定，实际搬运仍通过 `getInventory` 的原视图，
因此过滤器、槽位映射和 `ISidedInventory` 权限仍由该视图约束。不能通过新建库存副本代替实际对象身份。
第三方自定义 GUI 若也使用独立包装器，需要一并提供其身份，或通过 `getOpenCount` 汇总所有组件的打开人数。
可覆盖 `getInventoryIdentity(IInventory)`，将已知 GUI 包装器还原为同一底层库存，未知视图原样返回。
此方法只用于共享身份判断，不替换搬运视图，也不能返回库存副本。
内置可选适配包含 IronChest 6.1.13、Storage Drawers 2.2.31 控制器网络和 EnderStorage 1.8.9 同频库存。
专项验证和当前覆盖边界见 `TESTING.md` 第 165、168 节。

## 多座载具

`IMaidVehicle` 是本端针对 1.7.10 单乘客实体关系增加的接口。扩展在 `addMaidVehicle` 中注册适配器，
共同 postInit 结束后关闭注册；后注册的适配器优先。共同代码须在客户端和服务端都能加载。
`getVehicle` 对载具本身及其座位返回同一个存活的主体实体，对其他实体返回 null。
`canAddMaid` 读取原生空座状态，`addMaid` 使用模组实际登乘方法并报告成功与否，
不能抢占已有乘客、直接改写其他乘客字段或为单座实体虚构第二个座位。
`hasPlayerPassenger` 读取整个载具的玩家乘客，供骑乘 Brain 活动使用。

跟随、满座拒绝、主人下船、骑乘 Brain 和客户端共享载具提示共用该注册器。
登乘仅在服务端执行，检查世界、存活、骑乘开关、冷却和已有骑乘状态，并核对最终座位身份。
内置对接 Et Futurum 2.6.65 双人船；其箱船原生只有单座，不能共乘。本端扫帚仍由专用副座处理。
Galacticraft 月球车、Adventure Backpack 充气船和 Steve's Carts 座位等候选保留其原生单乘客规则。
这不是对任意模组名称的自动兼容；新多座模组应提供自己的适配器。真实模组及扩展夹具见第 168 节。

## 气泡、渲染层与动画

扩展气泡类型通过 `IMaidChatBubble` 声明稳定 ID、尺寸和客户端绘制逻辑。服务端调用
`EntityMaid#showChatBubble(typeId, payload, durationTicks)` 后，类型 ID 与 payload 随实体状态同步。
旧版 `showChatBubble(text, durationTicks)` 仍绘制内置文本气泡。

`IMaidRenderLayer` 在女仆 Gecko 骨骼绘制完成后执行，当前 GL 矩阵处于女仆模型坐标中。
回调需自行管理贴图、混合和其他 GL 状态，并使用 `GL11` 或本端渲染工具。
`addHardcodeAnimation` 收到已包含内置优先级状态的 `AnimationManager`，可追加本端
`AnimationState`，其谓词使用 1.7.10 `EntityMaid` 和 Gecko 4 事件类型。

内置附件定位使用 `RightHandLocator`、`LeftHandLocator`、`Head` 和 `BackpackLocator`。
渲染到对应骨骼时已包含祖先及本骨骼的动画位移、旋转和缩放，附件只需移到该骨骼 pivot，不能再次叠加 position。
锁定上游的 `extraLeftHandBones` / `extraRightHandBones` 仅有返回空列表的默认接口，内置模型未提供实现；
本端不将任意数字后缀解释为额外手部定位点。第三方若需要多手模型，应另行提供专用模型 / 渲染层适配。
原生客户端的定位矩阵验证见 `TESTING.md` 第 166 节。

头饰由 `HeadwearPlacement` 按 Head 上体积最大的实体方块测量，排除子骨骼上的头发、耳朵和帽子。
头部没有实体网格时使用标准半格回退。头颅和头顶方块随骨骼变换，缓存按 GeoBone 身份保存，重新加载几何后重新测量。
旧 Bedrock 的 `backpackPositioningBone` 作为显式背部定位点；没有显式点的旧人形模型使用随 Body 动作的默认点。
第三方可通过现有 Head 几何及显式背部定位骨骼定义自己的位置，不修改上游资源格式。画面验证见第 167 节。

`MaidTypeNameEvent` 在未设置自定义名称时参与 `EntityMaid#getCommandSenderName` 的默认名称解析。
客户端 `RenderMaidEvent` 在原生模型绘制前发布，取消事件会跳过模型、名称标签和气泡绘制，
监听器可在自身渲染处理中提供替代外观。

## 外部实体外观

`IMaid.convert(EntityLiving)` 对原生女仆直接返回接口。其他生物会在 Forge 事件总线上发布
`ConvertMaidEvent`，监听器可通过 `setMaid` 提供模型 ID、任务、坐姿、讨食和手持物状态。
`convertToMaid` 返回可作为原生女仆使用的实体，外部实体通常只提供渲染接口。

模组在客户端用 `RenderingRegistry.registerEntityRenderingHandler` 为目标类型登记
`new RenderConvertedMaid(originalRenderer, shadowSize)`。转换后的模型使用本端女仆动画和装备绘制，
保留原生物的世界实体、AI、存档、名称标签和牵引效果。没有适配、模型未注册或实体隐形时，
由传入的原渲染器绘制。每个生物的客户端动画状态存在 Forge 扩展属性中。

模型动画可用 `vehicle#namespace:tag` 和 `passenger#namespace:tag`。在 1.7.10 资源包中，
标签 `namespace:tag` 放在 `assets/namespace/tags/entity_types/tag.json`，例如
`{"values":["minecraft:boat","#namespace:other_rides"]}`。支持原生实体名、Forge 注册 ID、
嵌套标签、资源包叠加和 `"replace": true`。同一实体命中 ID 与标签时优先使用 ID 动画。
资源重载会重新读取标签。

## Brain 的 1.7.10 适配

1.7.10 没有上游的 `MemoryModuleType`、`SensorType` 或 `BehaviorControl`。
`IExtraMaidBrain` 因此改为每名女仆首次服务端 AI tick 的 `setup(MaidBrainSetupEvent)`，
在存档读取完成后配置本端类型化记忆、传感器和原生 `EntityAIBase`。

```java
@LittleMaidExtension
public final class ExampleExtension implements ILittleMaid {
    private static final MaidBrain.MemoryKey<Integer> CHECKS = new MaidBrain.MemoryKey<>();

    @Override
    public void addExtraMaidBrain(ExtraMaidBrainManager manager) {
        manager.addExtraMaidBrain(event -> {
            event.getMaid().getBrain().setMemory(CHECKS, 0);
            event.addSensor(40, maid -> maid.getBrain().setMemory(
                CHECKS, maid.getBrain().getMemory(CHECKS).orElse(0) + 1));
        });
    }
}
```

传感器与记忆属于各自女仆，记忆为运行时数据，不自动写入 NBT。
`event.addBehavior(activity, priority, goal)` 的 goal 必须在 setup 中为该女仆新建，不能跨实体复用。
扩展注册的 setup 先于公开 Forge `MaidBrainSetupEvent` 执行，已有事件式注册同样保留。

## 生命周期事件

- `MaidBackpackChangeEvent.PutOn` / `TakeOff` 在服务端玩家向女仆存储槽放入、取出物品时发布，
  不可取消，覆盖六格基础存储和背包扩展存储。仅向已有堆叠合并数量不会发布 `PutOn`；
  取出部分物品仍发布 `TakeOff`。Shift 取出每次成功转移只发布一次，载荷数量为实际移出的数量，
  保留物品 NBT。装备槽、玩家末影箱、背包专用功能槽及直接库存操作不属于该事件。
  父事件在本端保留为可实例化类，以兼容 Forge 1.7.10 注册父类型监听器时的反射实例化。
- `MaidAfterEatEvent` 在服务端应用食物效果并扣减数量后发布，不可取消。定时进食、居家餐、
  主人喂金苹果的 `getFoodAfterEat()` 都返回扣减后的原栈，数量可能为零。监听器修改它可能改变库存。
  若要读取独立的一份食物，请使用下文的 `MaidFoodRules`。
- `MaidTickEvent` 在客户端和服务端的女仆 `onUpdate` 入口发布，可取消。
  取消后跳过原生实体更新、Brain、物品使用及饰品 tick；取消解除后继续更新。
  1.7.10 的 `World` 在调用实体前递增 `ticksExisted`，这个世界级年龄计数仍会增长。
- `MaidTombstoneEvent` 在服务端收集装备、背包物品、饰品及胶片之后、生成墓碑之前发布。
  监听器可以通过墓碑对象修改内容和名称。取消时由监听器接管这些内容，不生成墓碑或回退掉落。
  如果此事件允许生成，但 Forge 的实体加入事件拒绝生成，仍按本端既有规则回退为物品掉落，
  同时清除拒绝实体可能提前写入的索引。

## 后续对齐

已接入的任务数据、气泡、容器适配、渲染层、动画状态及事件回调，在精简客户端和专用服完成了专项验证；
第三方功能背包契约及其服务端 / 客户端专项已完成，见 `TESTING.md` 第 173 节；该证据覆盖显式注册的扩展夹具，
不表示任意已发布附属或普通背包模组自动兼容。
扩展容器的实际无线 IO 搬运已通过 `TESTING.md` 第 158 节专用服专项，覆盖非 `IInventory` TileEntity
的库存包装、侧面权限、绑定许可、打开人数、容器槽引用、取消事件和物品守恒；同次验证包含真实 IronChest 6.1.13。
通用完整 GTNH 包与双客户端已有历史验收；新增扩展契约的独立附属、整包及联机场景仍按 `PORTING_TODO.md` 的补充验收逐项记录。
聊天 AI、TTS、STT 和缺失现代模组的集成回调继续遵守 `PLAN.md` 的范围排除。

## 通用寻路与食物规则

在服务端或单人游戏的 `config/touhou_little_maid.cfg` 中编辑已有的 `general` 分类，重启生效。
两项列表默认空白。以下示例把橙色羊毛设为禁行，其他羊毛设为减速。女仆每次吃面包
都会获得 10 秒速度 I，另有 25% 概率解除中毒。示例只演示语法，不随模组启用。

```text
general {
    S:maidPathRules <
        minecraft:wool * SLOW
        minecraft:wool 1 AVOID
    >
    S:maidFoodEffects <
        minecraft:bread * 1 200 0 1
        minecraft:bread * 19 0 0 0.25
    >
}
```

- 路径每行依次写方块注册名、元数据（0–15 或 `*`）、风险。后写的规则覆盖相同状态。
  `AVOID` 禁行，`HOT` 代价 16，`SLOW` 代价 8，`STICKY` 代价 8 且限制从该处向上跨步。
  高温和禁行方块还会影响邻近路线。这些规则只影响寻路判断，不改变方块碰撞箱、移动速度或实际伤害。
- 食物每行依次写 `ItemFood` 注册名、物品损伤值（非负整数或 `*`）、当前实例药水 ID、
  持续 tick、增幅（0–127，0 为 I 级）、概率（0–1）。持续时间 0 表示清除，正数对瞬时效果执行一次。
  每行独立判定，按顺序应用，同种药水沿用游戏合并规则。无效行记录警告后跳过。
- 附属可在初始化时调用 `api.block.MaidPathRules.register(block, meta, risk)`（-1 匹配全部状态），
  或 `api.task.meal.MaidFoodRules.register(food, (maid, portion) -> { ... })`。
  食物回调在默认效果之后、扣减和事件之前执行，每个回调获得单份含 NBT 的独立副本。
  回调只负责附加效果，消耗与容器返还仍由原流程处理。完全接管进食的 `IMaidMeal` 自行决定完成逻辑。
  上述规则不改变选餐顺序和黑名单，也不会调用要求 `EntityPlayer` 的第三方进食方法。
