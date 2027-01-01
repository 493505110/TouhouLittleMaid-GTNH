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
游戏目录的 `tlm_custom_pack/`；启动客户端或按 `F3+T` 重载资源后加载。

如需 HTTP 代理，给 Gradle 传系统属性（不要提交到仓库）：

```powershell
$env:GRADLE_OPTS = "-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=10808 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=10808"
```

## 使用指南

- [女仆自动备份与恢复](docs/BACKUP.md)
- [CraftTweaker 祭坛配方](docs/CRAFTTWEAKER.md)
- [本地资源包与外部语音包](docs/CUSTOM_PACKS.md)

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
