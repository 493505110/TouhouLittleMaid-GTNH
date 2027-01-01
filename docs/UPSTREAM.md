# 上游版本锁定

| 项 | 值 |
|---|---|
| 仓库 | https://github.com/TartaricAcid/TouhouLittleMaid |
| 参照分支 | `1.20` |
| 参照 commit | `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6` |
| 参照版本 | `1.5.3-forge+mc1.20.1` |
| 其他上游分支 | `1.21`（NeoForge 1.21.1），不作为本项目参考分支 |
| 代码许可 | 上游原创代码为 MIT，第三方组件见 [NOTICE.md](../NOTICE.md) |
| 资产许可 | CC BY-NC-SA 4.0 |

## 为什么选 1.20 而不是 1.12.2

- 选用 1.5.3 的 Forge 源码作为版本固定的参考。
- 已迁移到 GeckoLib 动画，摆脱了对 Nashorn 的依赖；1.12.2 分支有 81 个
  JS 动画脚本，在 Java 17+ 无法运行。
- `1.12.2` 分支停留在 `1.2.5`（2020 年），功能少、代码旧。

1.20.1 → 1.7.10 的架构差异包括 Forge DeferredRegister、Capability、
Brain 和 MenuProvider。移植按这些模块对照并改写。

## 拉取上游参考

```powershell
powershell -ExecutionPolicy Bypass -File scripts/fetch-upstream.ps1
```

产物在 `ref/upstream-1.20/`，已被 Git 忽略，仅作只读参考。
脚本会跳过已存在的目录。已有副本可用
`git -C ref/upstream-1.20 rev-parse HEAD` 核对参考 commit。

使用 `node scripts/convert-upstream-lang.mjs` 从固定上游重新生成附加语言表。
脚本按本端英语表中的键筛选译文，映射 1.7.10 的物品、方块、实体和成就名称。
英语与简体中文由本端单独维护。其他语言缺少译文或格式参数不兼容时，游戏使用英语条目。

## 同步策略

- 每完成一个里程碑，记录一次上游 SHA，评估是否需要跟进。
- 不自动合并上游；升级版本时先读上游 `CHANGELOG`/release notes，再评估
  受影响模块。
- 上游资源引入前必须核对 CC BY-NC-SA 4.0 的署名与相同方式共享要求。
