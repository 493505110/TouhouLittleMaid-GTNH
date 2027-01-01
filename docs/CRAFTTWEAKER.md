# CraftTweaker 祭坛配方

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
[`AltarRecipes`](../src/main/java/com/github/tartaricacid/touhoulittlemaid/crafting/AltarRecipes.java)。
运行 `/mt reload` 时，CraftTweaker 先撤销旧脚本的编辑，再应用新脚本。

`addEntityRecipe` 接受精确的 **1.7.10 `EntityList` 注册名**（例如 `Pig`、`Item`、
`touhou_little_maid.maid`），不把 1.20 实体名或存档格式当作兼容输入。
附加 NBT 先合并到新实体默认数据，再复制所选原料标签；不修改输入 NBT。
新实体 UUID、祭坛位置与维度受到保护，不从原料复制骑乘链。
碰撞、无效 NBT 或 Forge 取消生成时不扣祭坛材料和 P 点。具体适配边界见 [移植差异记录](PORTING_TODO.md)。
自定义实体不通用执行刷怪蛋 / 自然生成的随机初始化，所需变种、装备等通过 NBT 明确指定。
挂画、物品框和绳结按产出位置的支持方块锚点及原版表面规则放置；没有有效表面时失败。
