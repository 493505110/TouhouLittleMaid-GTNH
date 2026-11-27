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
| `addMaidMeal` | `manager.addMaidMeal(MaidMealType, IMaidMeal)` |
| `registerBroomControl` | `BroomControlManager.register(IBroomControl.Factory)` |
| `registerSpecialCropHandler` | `SpecialCropManager.add/addSeed/addCrop` |
| `registerMaidEdibleBlock` | `manager.add(IMaidEdibleBlock)` |
| `addMaidTips`（仅客户端） | `MaidTipsOverlay.addTips/addSpecialTips` |

原有直接静态注册接口继续可用，回调与直接注册写入同一份注册器。
钓鱼类型仍通过 `FishingTypeManager.addFishingType` 注册；锁定版本上游的 `ILittleMaid` 没有对应回调。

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
- `MaidAfterEatEvent` 在服务端应用食物效果后发布，不可取消。`getFoodAfterEat()` 返回一件已吃食物的
  独立副本，覆盖定时进食、居家即时餐及主人喂金苹果；修改该副本不会改写玩家或女仆的剩余库存。
- `MaidTickEvent` 在客户端和服务端的女仆 `onUpdate` 入口发布，可取消。
  取消后跳过原生实体更新、Brain、物品使用及饰品 tick；取消解除后继续更新。
  1.7.10 的 `World` 在调用实体前递增 `ticksExisted`，这个世界级年龄计数仍会增长。
- `MaidTombstoneEvent` 在服务端收集装备、背包物品、饰品及胶片之后、生成墓碑之前发布。
  监听器可以通过墓碑对象修改内容和名称。取消时由监听器接管这些内容，不生成墓碑或回退掉落。
  如果此事件允许生成，但 Forge 的实体加入事件拒绝生成，仍按本端既有规则回退为物品掉落，
  同时清除拒绝实体可能提前写入的索引。

## 后续对齐

任务数据、气泡类型、容器类型、渲染层与动画回调仍按 `PORTING_TODO.md` 逐项补齐。
聊天 AI、TTS、STT 和缺失现代模组的集成回调继续遵守 `PLAN.md` 的范围排除。
