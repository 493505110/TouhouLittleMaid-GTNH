# Touhou Little Maid — GTNH 1.7.10 Port

> **非官方移植。** 本项目与 TartaricAcid、上游 Touhou Little Maid 作者及 GTNH 团队无隶属关系。
> 上游代码与美术资源各自保留其原始许可，详见 [NOTICE.md](NOTICE.md)。

将 [Touhou Little Maid](https://github.com/TartaricAcid/TouhouLittleMaid) 的
`1.20` 分支参考版本 `1.5.3-forge+mc1.20.1` 移植到 **Minecraft 1.7.10 / Forge 10.13.4.1614 /
GT New Horizons 2.9.0** 环境。

## 当前状态

可玩的垂直切片已经打通：召唤/驯服女仆 → 跟随、坐下/站起 → 右键打开
女仆界面（状态、任务、背包、玩家背包）→ 切换任务。任务与状态通过
DataWatcher 同步，NBT 保存主人/坐姿/任务/背包。路线与验收标准见
[docs/PLAN.md](docs/PLAN.md)。

| 里程碑 | 内容 | 状态 |
|---|---|---|
| P0 | 构建链、依赖、主类、文档、CI | 已通过官方 GTNH 2.9.0 客户端和独立服务端加载 |
| P1 | 垂直切片：女仆实体 + Gecko 渲染 + 主 GUI + 跟随/坐下 | 精简实例已通过基础玩法和双客户端回归 |
| P2 | 物品、方块、祭坛、背包、墓碑 | 43 条内置祭坛配方，可用 CraftTweaker 增删或替换。官方独立服务端验证脚本注册 |
| P3 | AI、日程与工作模式 | 18 个可选模式，含耕作、战斗、钓鱼等。支持地面、骑乘、逃险和自愈日程 |
| P4 | GUI 与网络同步 | 女仆配置、模型和语音选择、Cloth Config 全局设置。精简双客户端验证重连和跨维度 |
| P5 | 模型包、皮肤、音效包 | 支持 Gecko 和旧版女仆模型、本地模型包、内置坐垫动画、两套内置语音及外部语音包 |
| P6 | 兼容层、性能、多人、回归 | 接入 NEI、CraftTweaker、Backhand、Waila 和 BaublesExpanded。官方 2.9.0 客户端和独立服务端已通过定向回归 |

已验证的场景和测试范围见 [docs/TESTING.md](docs/TESTING.md)，1.7.10 API 差异记录在
[docs/PORTING_TODO.md](docs/PORTING_TODO.md)。安装范围和本轮改动见 [发布说明](docs/RELEASE_NOTES.md)。

## 环境要求

- **构建：** JDK 25，仓库提供 Gradle Wrapper
- **运行：** GTNH 2.9.0（Java 17–25，lwjgl3ify 3.0.42）
- **运行时依赖：** GTNHLib 0.11.54（GTNH 2.9.0 自带）

```powershell
# Windows
.\gradlew.bat build

# 开发运行
.\gradlew.bat runClient
```

允许使用 Gradle configuration cache。常规 `build`、`spotlessApply` 和 `spotlessCheck`
遵循 `gradle.properties` 中已开启的 `org.gradle.configuration-cache=true`，无需固定添加
`--no-configuration-cache`。专项冒烟或 init 脚本只有在实际出现配置缓存不兼容时，
才为该次运行局部禁用，并在 [测试记录](docs/TESTING.md) 中注明脚本、命令及具体错误。
各冒烟脚本的兼容性仍须分别验证；历史验收命令保留当时的实际执行方式。

在线资源包下载功能已放弃。外部模型、坐垫和语音包请以兼容的文件夹或 ZIP 手动放入
游戏目录的 `tlm_custom_pack/`；模型和坐垫包在重启客户端后加载，语音包也可按 `F3+T` 重载。

如需 HTTP 代理，给 Gradle 传系统属性（不要提交到仓库）：

```powershell
$env:GRADLE_OPTS = "-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=10808 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=10808"
```

## 女仆自动备份与恢复

服务端会为已归属玩家且已加载的女仆自动保存完整 NBT 快照，默认每 180 秒一次、每名女仆保留 3 份。
间隔按服务端游戏 tick 计算，卸载区块中的女仆不会新增快照。配置文件 `backup` 分类中的
`MaidBackupIntervalSeconds`（最少 5 秒）和 `MaidBackupMaxCount`（1–64）控制间隔及份数。
文件保存在世界目录的 `data/maid_backups/<主人UUID>/<女仆UUID>/`，随世界一起备份。

管理员（权限等级 2）可为在线目标玩家查询备份、选择时间点并交付恢复照片：

```text
/tlm backup get <玩家>
/tlm backup get <玩家> <女仆UUID>
/tlm backup get <玩家> <女仆UUID> <备份文件名>
```

玩家聊天中的列表可以点击。恢复照片保留主人、UUID、装备、背包与任务，关闭家园模式，按照片放置位置释放女仆。
背包满时在目标玩家附近掉落照片。原女仆仍存在时拒绝放置，并保留照片；检查会加载持久索引记录的原区块，
避免因原女仆暂时卸载而复制库存。恢复是管理员灾难恢复工具，不能替代世界级备份。

## CraftTweaker 祭坛配方

安装 CraftTweaker 3.4.8 后，在整合包的 `scripts/` 目录放入 `.zs` 文件。
每个祭坛柱顶消耗一件物品，原料顺序不限。P 点消耗范围为 0–5。

```zenscript
import mods.touhoulittlemaid.Altar;

Altar.addRecipe("pack:gold_wool", <minecraft:golden_apple>, 0.5, [<minecraft:wool:14>, <ore:ingotGold>]);
Altar.addEntityRecipe("pack:saddled_pig", "Pig", {Saddle: true}, 0.5, [<minecraft:carrot>, <minecraft:saddle>]);
// 最后两参数为复制来源原料与其NBT子标签；空字符串表示复制整个根标签。
Altar.addEntityRecipe("pack:tagged_pig", "Pig", {}, 0.5, [<minecraft:carrot>], <minecraft:carrot>, "EntityData");
Altar.removeRecipe("spawn_lightning_bolt");
```

用同一个 ID 调用 `addRecipe` 会替换原配方。内置 ID 见
[`AltarRecipes`](src/main/java/com/github/tartaricacid/touhoulittlemaid/crafting/AltarRecipes.java)。
运行 `/mt reload` 时，CraftTweaker 先撤销旧脚本的编辑，再应用新脚本。

`addEntityRecipe` 接受精确的 **1.7.10 `EntityList` 注册名**（例如 `Pig`、`Item`、
`touhou_little_maid.maid`），不把 1.20 实体名或存档格式当作兼容输入。
附加 NBT 先合并到新实体默认数据，再复制所选原料标签；不修改输入 NBT。
新实体 UUID、祭坛位置与维度受到保护，不从原料复制骑乘链。
碰撞、无效 NBT 或 Forge 取消生成时不扣祭坛材料和 P 点。具体适配边界见 `docs/PORTING_TODO.md`。
自定义实体不通用执行刷怪蛋 / 自然生成的随机初始化，所需变种、装备等通过 NBT 明确指定。
挂画、物品框和绳结按产出位置的支持方块锚点及原版表面规则放置；没有有效表面时失败。

## 外部语音包

支持上游文件夹和 ZIP 语音包格式。文件夹放在游戏目录的 `tlm_custom_pack/` 中：

```text
tlm_custom_pack/my_voice_pack/
  assets/my_voice/maid_sound.json
  assets/my_voice/sounds/maid/mode/idle0.ogg
  assets/my_voice/sounds/maid/ai/hurt0.ogg
  assets/my_voice/sounds/maid/environment/morning0.ogg
```

`maid_sound.json` 至少包含包名，例如：

```json
{
  "pack_name": "我的语音包",
  "author": ["资源包作者"],
  "description": "语音包说明"
}
```

`my_voice` 是语音包 ID，使用 1–64 个小写英文字母、数字、下划线、连字符或点。
声音文件名使用上游事件名，可不带编号或追加数字，如 `idle.ogg`、`idle0.ogg`、`idle1.ogg`。
工作语音等缺省声音沿用上游的复用规则。ZIP 的根目录直接放置 `assets/`。

启动游戏或按 `F3+T` 重载资源后，在女仆语音页浏览和试听，再点击「应用语音包」保存选择。
页面显示包信息、动态图标和全部声音的分页试听，资源重载后会更新已打开的页面。语音包由每个客户端安装，
专用服务端保存并同步所选 ID；没有安装对应包的客户端保持静音。

附属模组的注解发现、注册回调及 Brain 适配接口见 [扩展入口文档](docs/EXTENSIONS.md)。

## 上游参考源码

上游源码不在本仓库中（体积与许可证原因）。用脚本拉取到 `ref/`（已 gitignore）：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/fetch-upstream.ps1
```

锁定版本见 [docs/UPSTREAM.md](docs/UPSTREAM.md)。

## 目录结构

```
src/main/java/com/github/tartaricacid/touhoulittlemaid/   # 本移植实现
src/main/resources/                                       # mcmod.info、语言文件、后续资源
docs/                                                     # 计划、架构、移植清单、测试
scripts/                                                  # 上游拉取等辅助脚本
ref/                                                      # 上游 1.20 只读参考（gitignore）
_work/                                                    # 本地分析产物（gitignore）
```

## 许可

- 本项目新增代码：**MIT**，见 [LICENSE-MIT](LICENSE-MIT)
- Touhou Little Maid 上游原创代码：**MIT**
- 上游美术资源：**CC BY-NC-SA 4.0**，见 [LICENSE-CC](LICENSE-CC)
- 第三方代码保留各自的原始许可，具体组件及署名见 [NOTICE.md](NOTICE.md)。
