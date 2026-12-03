# NEI Recipe Handlers — 非官方 GTNH 分支

`unofficial/gtnh-support` 分支，fork 自 [CraftedMods/nei-recipe-handlers](https://github.com/CraftedMods/nei-recipe-handlers)。

上游是 NEI 的扩展配方处理器 API。本分支做三件事：

1. **让上游能在当前工具链上编译**（原仓库是 ForgeGradle 1.2 + Gradle 2.0，依赖早已下线的 chickenbones.net maven）；
2. **把 1.1.0-BETA 那个只以二进制形式存在的 GTNH 测试版合并进源码**；
3. **给整合包里没有 NEI 分类的模组补联动**。

上游的代码与文档版权归 CraftedMods，GPL-3.0。

---

## 一、1.1.0-BETA 那个 jar 是什么

CraftedMods 在 issue [#43](https://github.com/CraftedMods/nei-recipe-handlers/issues/43) / [#48](https://github.com/CraftedMods/nei-recipe-handlers/issues/48)
里说，为 GTNH 版 NEI 做了一个测试构建，链接指向 Discord，**源码没有进仓库**。
仓库里 `1.1.0-BETA` 这个 tag 打在 master HEAD 上，但 master 里既没有 `getIcon()`，
也没有 `registerHandlerInfoForGTNH` —— 说明 tag 是事后补的，jar 来自另一条代码线。

这个 jar 就是那个测试版。它的特征是：

- `RecipeHandler` 接口多了 `default Optional<ItemStack> getIcon()`
- `RecipeHandlerManager` 多了 `preLoadHandlers()` 和 `registerHandlerInfoForGTNH()`
- `NEIIntegrationManager` 的 `init(boolean)` 被拆成 `init()` + `postInit(boolean)`
- `PluginRecipeHandler` 多了 `getOverlayIdentifier()`
- 内置的合成台/熔炉 handler 有了图标

`registerHandlerInfoForGTNH` 里 `modId` / `modName` 是**硬编码成 LOTR 模组**的，
说明那是给「指环王」做的定制测试构建，从来没打算发布。

## 二、合并时做了什么改动

除了照搬上面几条，还做了这些：

| 项 | 原因 |
|---|---|
| `modId` / `modName` 改为从图标物品的注册名推导 | 测试版写死 `lotr`，对所有 handler 都是错的 |
| `modRequired` 只在图标确实属于某个已加载模组时为 true | 原版方块注册在 `minecraft` 名下，它不是 mod，写了 true 会被 NEI 丢掉 |
| 限定 `codechicken.nei.recipe` 的 import，不再用通配符 | GTNH 的 NEI 自带 `codechicken.nei.recipe.Recipe`，与 `craftedMods.recipes.api.Recipe` 撞名 |
| `getResourceDomains()` 返回 `Set<String>` | 1.7.10 的 `IResourcePack` 签名如此，上游写的 `Set<?>` 编译不过 |
| `currenthandlers` 取值加显式转型 | GTNH 版是 raw map |
| handler 实例化失败改为 `catch (Throwable)` | 可选联动的目标模组缺失时抛的是 `NoClassDefFoundError`，不是 `Exception` |

## 三、构建

```bash
# JDK 25 跑 Gradle，RFG 另需 Zulu 17/21（路径已写在 gradle.properties）
set JAVA_HOME=C:\Java\zulu-25
gradlew.bat build
```

产物在 `build/libs/`，取不带 `-dev` / `-sources` / `-preshadow` 的那个。

依赖 NEI **2.9.24-GTNH**（与整合包一致），从 GTNH maven 取。
FastClasspathScanner 2.21 会被 shadow 进 jar（不重定位、不裁剪），和上游 `zipTree` 的做法一致。

## 四、补联动的方式

`craftedMods.recipes.addons.<模组名>` 下放一个 `@RegisteredHandler` 的 handler 即可，
`ClassDiscoverer` 会自己扫到。

要求：

- 构造函数里**不要碰目标模组的类**——扫到就会实例化，模组缺失时会炸；
- `getIcon()` / `getDisplayName()` 里先用 `Loader.isModLoaded()` 挡住；
- 目标模组的 jar 放 `libs/`，`dependencies.gradle` 里用 `compileOnly` 引入（不打包、不发布）。

已实现：

| 模组 | handler | 说明 |
|---|---|---|
| Garden Cloche Backport (`gardencloche`) | `gardencloche.cloche` | `GardenClocheRegistry.plantHandlers` 里每一组种子/土壤/产物；该模组从不向 NEI 暴露配方 |

> 内置的 `vanilla.craftingTable` / `vanilla.furnace` 是给**原版 NEI** 用的——原版 NEI 的
> `ShapedRecipeHandler` 没有分类元数据，需要这个模组接管。GTNH 的 NEI 自带这两个分类并自己发
> `registerHandlerInfo`（日志里能看到 `... from NotEnoughItems`），所以配 GTNH 时这两个是重复的，
> 整合包里整类关掉即可（`recipehandlers.vanilla` 的 `Disable all recipe handlers in this category`）。

## 五、分类图标的补全（HandlerInfoFiller）

NEI 的画法：tab 外观来自 `HandlerInfo`，来源只有三个——NEI jar 里的
`assets/nei/csv/handlers.csv`、`registerHandlerInfo` IMC、以及 `NEIRegisterHandlerInfosEvent`。
都没有就退化成纯文字 tab。

整合包里出问题的是两种：

1. **压根没有 HandlerInfo**，比如 `com.teammetallurgy.metallurgy.nei.AlloyerHandler`，
   悬停显示 `Unknown`；
2. **有 HandlerInfo，但图标指向的物品在这个包里不存在**。NEI 自带的 CSV 是给 GTNH 写的，
   例如 Immersive Engineering 电弧炉那一排指向 `terrafirmacraftplus:item.Bronze Ingot`——
   这个包没有 TFC，`setItem` 静默失败，于是有 mod 名、没图标。

`HandlerInfoFiller` 不在 `NEIRegisterHandlerInfosEvent` 里直接干活——那个事件只代表
handler info 表就绪，此时 NEI 的插件线程往往还没跑完（本包里实测晚了 **78 秒**），
只能看到 init 阶段注册的十几个 handler。它改成轮询 `NEIClientConfig.isLoaded()`
（= `mainNEIConfigLoaded && pluginNEIConfigLoaded`），一旦 NEI 真正就绪就在客户端 tick 上补。

图标来源按顺序：

1. **催化剂表**：`RecipeCatalysts` 里登记的机器方块。IE 电弧炉靠这条（`ieArcFurnace` →
   `ImmersiveEngineering:metalMultiblock:8`）；
2. **注册名匹配**：从 handler 的 ID 或类名取词，在方块/物品注册表里找。匹配前两边都**归一化**——
   小写、去掉 modid 前缀、去掉 `block/item/tile/machine` 前缀，所以
   `EnderIOAddonsMagCharger` 和 `blockMagCharger` 都变成 `magcharger`。查找分三级
   （精确 → 后缀 → 反向包含），每级都要求唯一命中；且**先只在 handler 所属 mod 的命名空间里找**
   ——`ganyssurface` 和 `harvestcraft` 都有 `market`，不限定就会判成歧义。

mod 归属先按类的 code source 反查，查不到再从类名里找出现过的注册表命名空间
（`ganymedes01.ganyssurface...MarketSalesHandler` → `ganyssurface`）。

每个决定都写日志，所以补错了能顺着日志查回来。没有图标的不会瞎猜——宁可保持文字 tab。

### 本包的实际结果

109 个 handler：102 个本来就有图标，5 个补上，1 个修正，1 个保持文字。

| handler | 结果 |
|---|---|
| `AlloyerHandler` / `ForgeHandler` | → `Metallurgy:alloyer` / `Metallurgy:forge` |
| `MagChargerRecipeHandler` | → `enderioaddons:blockMagCharger` |
| `OMCYieldHandler` / `MarketSalesHandler` | → `ganyssurface:organicMatterCompressor` / `ganyssurface:market` |
| `NEIArcFurnaceHandlerAlloying` | 修正为 `ImmersiveEngineering:metalMultiblock:8`（原指向 TFC 物品） |
| `TeaserRecipeHandler` | **保持文字，属正常**——它是说明页（`enderioaddons.nei.teaser=Info`），整个 jar 里没有任何 Teaser 方块 |

### 报告开关（默认关闭）

`config/neirecipehandlers.cfg` → `Log handler icon report`，默认 `false`，只在排查图标问题时才需要开。
打开后每次启动打一份：

```
=== NEI handler icon report ===
108 handlers, 88 already had an icon, 12 were filled in, 6 were corrected, 2 still have none
  [filled]    com.teammetallurgy.metallurgy.nei.AlloyerHandler "Alloying" [id metallurgy.alloyer] -> Metallurgy:alloyer
  [corrected] ...NEIArcFurnaceHandlerAlloying "Alloying" -> ImmersiveEngineering:metalMultiblock:8 (its handler info had an unusable icon)
  [EMPTY]     ...MarketSalesHandler "Market" (tried "marketsales")
```

`[EMPTY]` 就是仍然没有图标的 tab，括号里是它试过的名字——照着补一条精确映射即可。
只在结果有变化时才重新打印，所以 F3+T 重载不会刷屏。

## 六、还没补的模组

`mods/` 下 212 个 jar 里，20 个已经自带 NEI 处理器，其余 192 个没有。
其中绝大多数是性能/界面/前置模组，不需要分类。真正「有机器、但 NEI 里看不见」的候选：

| 模组 | 缺什么 |
|---|---|
| HardcoreEnderExpansion | 一堆机器（精华祭坛等），工作量最大、收益也最大 |
| TwilightForest | 解构台（反合成）没有分类 |
| CookingForBlockheads | 烤箱/烹饪台，本质是熔炉+合成，优先级低 |
| StorageDrawers | 抽屉升级配方，旧版有过 `UpgradeItemRecipeHandler`，现版本没了 |
| Avaritiaddons / AvaritiaExpanded | 极端合成台相关 |
| MetallurgyCore | 粉碎机等机器的基类，本体由 Metallurgy 注册 |
| gaiablossom / chiseledbookshelf / fluiddrawers / ezstorage | 内容少，多为纯合成 |
