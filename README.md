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
| P0 | 构建链、依赖、主类、文档、CI | 完成（GTNH 完整包加载待验） |
| P1 | 垂直切片：女仆实体 + Gecko 渲染 + 主 GUI + 跟随/坐下 | 完成（多人同步待验） |
| P2 | 物品、方块、祭坛、背包、墓碑 | 43 条内置祭坛配方，可用 CraftTweaker 增删或替换。整包内容待验收 |
| P3 | AI、日程与工作模式 | 18 个可选模式，含耕作、战斗、钓鱼等。跟随和拾取为常驻行为，弩、三叉戟、采蜜待适配 |
| P4 | GUI 与网络同步 | 女仆容器、任务与单女仆配置、模型/语音选择、Cloth Config 全局设置已接入。双客户端同步待验 |
| P5 | 模型包、皮肤、音效包 | 五套内置皮肤、外部 Gecko 模型包和两套内置语音已接入。模型包浏览功能待补齐 |
| P6 | 兼容层、性能、多人、回归 | 可选 NEI 祭坛查询和 Backhand 副手已接入。Waila、饰品兼容、完整包和性能验收待做 |

已验证的场景和测试范围见 [docs/TESTING.md](docs/TESTING.md)，1.7.10 API 差异记录在
[docs/PORTING_TODO.md](docs/PORTING_TODO.md)。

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

如需 HTTP 代理，给 Gradle 传系统属性（不要提交到仓库）：

```powershell
$env:GRADLE_OPTS = "-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=10808 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=10808"
```

## CraftTweaker 祭坛配方

安装 CraftTweaker 3.4.8 后，在整合包的 `scripts/` 目录放入 `.zs` 文件。
每个祭坛柱顶消耗一件物品，原料顺序不限。P 点消耗范围为 0–5。

```zenscript
import mods.touhoulittlemaid.Altar;

Altar.addRecipe("pack:gold_wool", <minecraft:golden_apple>, 0.5, [<minecraft:wool:14>, <ore:ingotGold>]);
Altar.removeRecipe("spawn_lightning_bolt");
```

用同一个 ID 调用 `addRecipe` 会替换原配方。内置 ID 见
[`AltarRecipes`](src/main/java/com/github/tartaricacid/touhoulittlemaid/crafting/AltarRecipes.java)。
运行 `/mt reload` 时，CraftTweaker 先撤销旧脚本的编辑，再应用新脚本。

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
