# 上游版本锁定

| 项 | 值 |
|---|---|
| 仓库 | https://github.com/TartaricAcid/TouhouLittleMaid |
| 默认分支 | `1.20` |
| 参照分支 | `1.20` |
| 参照 commit | `8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6` |
| 参照版本 | `1.5.3-forge+mc1.20.1` |
| 另一条线 | `1.21` @ `207647c85740b1d0971de6040d6dd57cea62528c`（NeoForge 1.21.1） |
| 代码许可 | MIT |
| 资产许可 | CC BY-NC-SA 4.0 |

## 为什么选 1.20 而不是 1.12.2

- 默认分支、活跃维护、功能最全（1.5.3）。
- 已迁移到 GeckoLib 动画，摆脱了对 Nashorn 的依赖；1.12.2 分支有 81 个
  JS 动画脚本，在 Java 17+ 无法运行。
- `1.12.2` 分支停留在 `1.2.5`（2020 年），功能少、代码旧。

代价是 1.20 → 1.7.10 的架构跨度更大（Registry、DataComponents、Brain、
MenuProvider 等），因此移植以“重写 + 对照”为主，不做整仓翻译。

## 拉取上游参考

```powershell
powershell -ExecutionPolicy Bypass -File scripts/fetch-upstream.ps1
```

产物在 `ref/upstream-1.20.1/`，已 gitignore，仅作只读参考。

## 同步策略

- 每完成一个里程碑，记录一次上游 SHA，评估是否需要跟新。
- 不自动合并上游；升级版本时先读上游 `CHANGELOG`/release notes，再评估
  受影响模块。
- 上游资源引入前必须核对 CC BY-NC-SA 4.0 的署名与相同方式共享要求。
