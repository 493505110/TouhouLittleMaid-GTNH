# Touhou Little Maid — GTNH 1.7.10 Port

> **非官方移植。** 本项目与 TartaricAcid、上游 Touhou Little Maid 作者及 GTNH 团队无隶属关系。
> 上游代码与美术资源各自保留其原始许可，详见 [NOTICE.md](NOTICE.md)。

将 [Touhou Little Maid](https://github.com/TartaricAcid/TouhouLittleMaid) 的最新版
（`1.20` 分支，`1.5.3-forge+mc1.20.1`）移植到 **Minecraft 1.7.10 / Forge 10.13.4.1614 /
GT New Horizons 2.9.0** 环境。

## 当前状态

可玩的垂直切片已经打通：召唤/驯服女仆 → 跟随、坐下/站起 → 右键打开
ModularUI2 面板（状态、任务、背包、玩家背包）→ 切换任务。任务与状态通过
DataWatcher 同步，NBT 保存主人/坐姿/任务/背包。路线与验收标准见
[docs/PLAN.md](docs/PLAN.md)。

| 里程碑 | 内容 | 状态 |
|---|---|---|
| P0 | 构建链、依赖、主类、文档、CI | 完成（GTNH 完整包加载待验） |
| P1 | 垂直切片：女仆实体 + Gecko 渲染 + 主 GUI + 跟随/坐下 | 完成（多人同步待验） |
| P2 | 注册与内容：物品、方块、祭坛、背包、墓碑 | 进行中：御币、刷怪蛋、背包、配方已做；方块/祭坛待做 |
| P3 | AI / Brain 运行时与任务 | 进行中：8 个任务（跟随、待机、拾取、火把、战斗、剪毛、挤奶、喂食）；耕作/等级待做 |
| P4 | ModularUI2 GUI 与网络同步 | 进行中：主面板 + 背包槽位已做；网络消息待做 |
| P5 | 模型包、皮肤、音效包 | 进行中：winefox 模型 + idle 动画 + 少量语音；皮肤/语音包待做 |
| P6 | 兼容层、性能、多人、回归 | 未开始 |

每个已实现的任务都有自动冒烟记录（见
[docs/TESTING.md](docs/TESTING.md) 5.1 节），1.7.10 API 差异记录在
[docs/PORTING_TODO.md](docs/PORTING_TODO.md)。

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
