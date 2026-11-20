# Touhou Little Maid — GTNH 1.7.10 Port

> **非官方移植。** 本项目与 TartaricAcid、上游 Touhou Little Maid 作者及 GTNH 团队无隶属关系。
> 上游代码与美术资源各自保留其原始许可，详见 [NOTICE.md](NOTICE.md)。

将 [Touhou Little Maid](https://github.com/TartaricAcid/TouhouLittleMaid) 的最新版
（`1.20` 分支，`1.5.3-forge+mc1.20.1`）移植到 **Minecraft 1.7.10 / Forge 10.13.4.1614 /
GT New Horizons 2.9.0** 环境。

## 当前状态

**P0 — 工程脚手架。** 目前只有可编译的 RFG 工程、`@Mod` 主类、代理与配置骨架，
没有任何游戏内容。路线与验收标准见 [docs/PLAN.md](docs/PLAN.md)。

| 里程碑 | 内容 | 状态 |
|---|---|---|
| P0 | 构建链、依赖、主类、文档、CI | 进行中 |
| P1 | 垂直切片：女仆实体 + Gecko 渲染 + 主 GUI + 一个任务 | 未开始 |
| P2 | 注册与内容：物品、方块、祭坛、背包、墓碑 | 未开始 |
| P3 | AI / Brain 运行时与任务 | 未开始 |
| P4 | ModularUI2 GUI 与网络同步 | 未开始 |
| P5 | 模型包、皮肤、音效包 | 未开始 |
| P6 | 兼容层、性能、多人、回归 | 未开始 |

## 环境要求

- **构建：** JDK 25（`.java-version`），Gradle wrapper 自带
- **运行：** GTNH 2.9.0（Java 17–25，lwjgl3ify 3.0.42）
- **运行时依赖：** GTNHLib 0.11.54（GTNH 2.9.0 自带）

```bash
# Windows
gradlew.bat build

# 开发运行
gradlew.bat runClient
```

如需 HTTP 代理，给 Gradle 传系统属性（不要提交到仓库）：

```bash
export GRADLE_OPTS="-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=10808 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=10808"
```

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
- 上游代码（被引用/改写部分）：**MIT**
- 上游美术资源：**CC BY-NC-SA 4.0**，见 [LICENSE-CC](LICENSE-CC)
- 第三方兼容代码保留其原始许可，将记录在 `THIRD_PARTY_NOTICES.md`
