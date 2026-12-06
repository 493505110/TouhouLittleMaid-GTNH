# 内置 Patchouli 手册

本端将 Patchouli 的书籍功能适配到 Forge 1.7.10，包名为
`com.github.tartaricacid.touhoulittlemaid.patchouli`。无需安装外部 Patchouli。
现代 Patchouli 的二进制插件不能直接加载；扩展应针对本文的端口接口编译。

## 书籍与资源

内置《记忆中的幻想乡》的 ID 是 `touhou_little_maid:memorizable_gensokyo`。
第三方书籍使用以下任一目录：

- 模组 JAR 或启用的资源包：`assets/<namespace>/patchouli_books/<book>/`。
- 游戏目录：`patchouli_books/<book>/`，ID 为 `patchouli:<book>`，与上游外置书布局一致。
- 游戏目录：`patchouli_books/<namespace>/<book>/`。
- 配置覆盖：`config/patchouli_books/<namespace>/<book>/`。

书籍根目录包含 `book.json`；分类、章节和模板分别位于
`en_us/categories/`、`en_us/entries/`、`en_us/templates/`。
当前语言目录可替换对应的整份 JSON，缺少的文件回退到 `en_us`。
显式设置 `i18n` 为 true 时，文本也可填写语言键。本端旧女仆手册继续支持语言键。
`book.json` 可用 `categories`、`entries` 数组显式列目录，也可自动发现 JSON 文件。
资源包可对同一本书追加或覆盖内容；1.20 上游已移除的 `extend` 不作为新的扩展语法。

最小示例：

```json
{"name":"Example guide","landing_text":"Welcome","version":1,"i18n":false}
```

```json
{"name":"Basics","description":"Getting started","icon":"minecraft:book"}
```

```json
{
  "name":"First steps",
  "category":"example:basics",
  "icon":"minecraft:crafting_table",
  "pages":[
    {"type":"patchouli:text","text":"$(l)Heading$()$(br2)Body text."},
    {"type":"patchouli:crafting","recipe":"minecraft:crafting_table"}
  ]
}
```

分类 `parent`、`sortnum`，章节 `priority`、`sortnum`、`secret` 和
`read_by_default`，页面 `anchor`、`flag`、`advancement` 均有对应处理。
F3+T 或书内 R 按钮可重载；资源重载会撤销正在显示的旧结构投影。

书籍物品按 `book.json` 的 `name` 显示名称，遵守 `i18n`；第三方书籍缺省按字面文本处理，
旧内置手册保留语言键兼容。`version` 为整数时显示版次，`version=0` 时改为显示自定义
`subtitle`，非数字版本显示开发版；首页与物品 tooltip 共用这套规则。
高级物品提示额外显示书籍 ID。物品展示仅缓存 `book.json` 的原始字段，
不为每次名称或 tooltip 查询读取整本书；资源重载清缓存，语言重载后按当前语言重新翻译。

`book_texture` 可替换书本界面图集，`crafting_texture` 可替换配方背景，
`filler_texture` 可替换空白填充页背景；均使用资源位置，例如 `example:textures/gui/crafting.png`。
配方背景沿用 128×256 贴图布局，填充页使用 128×128 贴图。

## 阅读、编辑与进度

手册提供分类、全文目录、标题搜索、双页阅读、滚动正文、章节链接、返回历史、书架、
最近阅读与书签。书签保存章节及双页位置，重开手册恢复上次章节和位置。
阅读、书签和手动任务状态按玩家以及世界/服务器隔离，保存在
`config/tlm-patchouli/`；它们不授予服务端成就。

生存背包界面在持有手册时提供开书按钮。快捷栏中放有相应书籍时，
悬停具有章节映射的物品并持续按住 Ctrl 或 Shift 0.5 秒可直接打开对应页面；
锁定章节不会成为快捷查书目标。`pamphlet=true` 的手册首页直接列出可见章节，
无需先经过分类目录。

底栏 H 为首页，B 为书架，星号为书签，T 为最近阅读，R 为重载，
加减号为添加/移除当前书签。创作模式下 E 打开文本实时预览编辑器；
支持模拟标题开关和粘贴文本，换行可使用 `$(br)` / `$(br2)`。
PageUp/PageDown 或左右方向键翻页，Backspace 返回；输入框获得焦点时优先处理编辑按键。

`text_overflow_mode` 可选择 `OVERFLOW`（允许正文越过页内剩余高度）、
`TRUNCATE`（只显示页内可容纳的行）或 `RESIZE`（缩小并重新排版以适应正文区域）。
本端缺省采用 `SCROLL`，即保持字号并滚动阅读长正文；这是端口的默认交互选择，
并非 1.7.10 无法提供上游的三种模式。

`advancement` / `achievement` 使用同步后的 1.7.10 原生成就，
现代组织路径可通过 `PatchouliAPI.registerUnlockCondition` 映射到本端条件。
未知进度保持锁定，不会自动完成。`flag` 支持配置旗标、`mod:<modid>`、
非 `!`、逗号列表与 `&` / `|` 前缀；父分类条件同样约束全部目录及直接链接。
手动 `quest` 勾选保存在本地，有 `trigger` 的任务由真实进度条件决定。
`show_toasts` 缺省开启：原生成就统计包完成客户端同步后，书籍中新解锁的章节或页面
通过独立提示显示；每次连接的首份统计同步只建立基线，避免把已有进度当作新解锁。
设置为 false 可关闭该书提示。提示仅读取已同步的进度，不授予成就，也不替代原生成就提示。

## 页面、配方和扩展

支持 `text`、`spotlight`、`image`、`link`、`entity`、`multiblock`、
`crafting`、`smelting`、`quest`、`relations`、`empty` 及祭坛配方页。
`patchouli:` 前缀可省略。实体预览使用本端实体注册及 NBT。

1.7.10 的工作台和熔炉没有现代命名配方注册表；本端可按产物注册名查询实时原生配方，
也可为具体 ID 注册命名适配器：

```java
BookRecipeRegistry.registerCrafting(recipeId, nativeRecipe);
BookRecipeRegistry.register(recipeId,
    new BookRecipeRegistry.Recipe(ingredients, gridWidth, output));
```

`ingredients` 是最多九格的 `List<List<ItemStack>>`，每格列表为轮播候选；
`gridWidth` 为 1–3。配方类页面的 `recipe2` 支持第二条配方。
`blasting`、`smoking`、`campfire_cooking`、`stonecutting`、`smithing`
同样使用命名适配器；1.7.10 没有这些原版机器，不能把不存在的现代配方视为已执行或已注册。
模组机器应把真实配方数据交给适配器，或者注册专用页面渲染器。

配方类页面自动把 `recipe` / `recipe2` 的真实产物映射到对应章节/页面；
`spotlight` 页面需显式设置 `link_recipe=true` 才会为其物品候选建立映射。
`extra_recipe_mappings` 和 `PatchouliAPI.registerRecipeMapping` 可提供显式映射，
优先级依次为 API、JSON、页面自动映射。自动映射只考虑当前可见页面及已解锁章节。
这些映射同时用于书内物品槽点击跳转与快捷查书。
metadata 可写作 `namespace:item:2` 或 `namespace:item@2`，
ore 候选使用 `ore:<OreDictionaryName>`；不存在的现代 item/tag 应由资源或扩展显式适配。

客户端扩展入口：

```java
BookPageRegistry.registerPage(typeId, (gui, data, x, y) -> { /* draw */ });
BookPageRegistry.registerComponent(typeId, (gui, data, x, y) -> { /* draw */ });
BookTextParser.registerCommand("example", style -> "replacement");
BookTextParser.registerFunction("example", (argument, style) -> argument);
TemplateEngine.registerProcessor("example:processor", ExampleProcessor::new);
```

模板支持变量、函数链、include/as/using、偏移、group/guard 与处理器；
原生组件包含 text/item/image/header/separator/frame/entity/tooltip/custom。
使用 `GuiBook` 的公开绘制、点击及本地化方法可保留当前书籍上下文。

通用书籍 API 的 `getBookStack` 在普通物品的 `PatchouliBook` NBT 中保存书籍 ID。
`openBookGUI`、`openBookEntry` 提供客户端及指定 `EntityPlayerMP` 的服务端入口，
服务端通过本模组网络包在目标客户端主线程开书。

## 结构与世界投影

多方块页可填写 `multiblock` JSON 或 `multiblock_id`。
内置祭坛 ID 为 `touhou_little_maid:altar`，使用真实 8×6×8 模板。
支持 pattern/mapping、稀疏 block 列表、锚点、偏移、metadata、ore 匹配、ANY 和 AIR。
现代任意方块状态属性不能直接用于 1.7.10；使用 `[meta=N]` / `@N`，
或通过 `BookMultiblock.Matcher` 对第三方方块提供匹配及显示逻辑。

页面上可旋转三维预览、切换层并启动投影。游戏内右键固定位置，R 旋转，
PageUp/PageDown 切换显示层，Delete 取消；按键可在原版控制菜单重绑。
投影显示缺失方块、错误方块及整座结构的完成度；分层只影响显示，完整性始终按全部结构判断。
不会加载未加载区块，不会放置或修改世界方块；切换世界、死亡或重载会清理投影。
原版常见方向 metadata 有四向转换，自定义朝向应由 matcher 适配。

## 平台适配边界

- 现代 advancement 通过同步后的 1.7.10 原生成就或显式自定义条件适配，
  不提供任意现代数据包进度逻辑的自动执行。
- 现代任意 block state 属性通过 metadata 或第三方 matcher 适配；
  现代 item/tag 名称需要对应本端实际注册物品及 OreDictionary。
- 1.7.10 无现代命名配方注册表及上述现代原版加工机器，使用真实本端配方和命名适配器。
- 扩展按本端包名和 1.7.10 接口重新编译；现代 Patchouli 插件二进制不能直接使用。
- 1.7.10 没有上游原版声音字幕系统；书籍文字、版次字幕和独立解锁提示使用本端界面实现。

上游书籍与贴图的署名及许可继续见 `NOTICE.md`、`LICENSE-CC` 和 `LICENSE-PATCHOULI`。
