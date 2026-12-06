# 女仆餐厅：营业中 · Maid Restaurant: Business

> 车万女仆 × 女仆餐厅 × 下单了 三方联动附属。让女仆真正经营一家装备了「下单了」设备的餐厅：迎客、接单、烹饪、装盘、端送、收盘、洗碗、补货一条龙，堂食和外卖都走真实的订单与结算。

A Touhou Little Maid × Maid Restaurant × Order To Cook bridge addon: maids run a restaurant equipped with Order To Cook machines — greeting customers, taking orders, cooking, plating, serving, bussing, washing and restocking.

> **当前状态：开发中，尚未发布正式版。** 功能与存档格式仍可能调整，请勿用于重要的长期存档。

## 致谢

本模组依赖以下作品，谨向各位作者致谢：

- **[女仆餐厅：营业中](https://github.com/IceWolfBG/maid-restaurant-business)**（IceWolf）——本仓库由这条主线 fork 而来，贴图、模型、音效等美术资源沿用自主线。
- **[女仆餐厅 Maid Restaurant](https://www.mcmod.cn/class/24640.html)**（MasterMarisa、ysbbbbbb、ABraHam_0624）——女仆经营餐厅的本体，本模组是它的扩展。
- **[下单了 Order To Cook](https://www.modrinth.com/mod/order-to-cook)**（微风breezeth）——打单机、操作台、顾客与配送体系。
- **[车万女仆 Touhou Little Maid](https://www.curseforge.com/minecraft/mc-mods/touhou-little-maid)**（TartaricAcid 等）——女仆本体。
- **森罗物语：厨房 Kaleidoscope Cookery**（ysbbbbbb、tartaric_acid、Azumic）与 **GeckoLib**——上述前置所依赖的作品。

## 环境要求

| 组件 | 版本 |
|---|---|
| Minecraft Java 版 | 1.21.1 |
| NeoForge | 21.1（开发与验证基于 21.1.251） |
| 女仆餐厅 Maid Restaurant | 0.5.5 及以上 |
| 下单了 Order To Cook | 1.3.6 及以上 |
| 车万女仆 Touhou Little Maid | 1.5.3 及以上 |

三个前置各自要求的依赖（如 GeckoLib）请一并安装。

## 怎么开始

**1. 安装**：把本模组的 jar 放进 `mods` 文件夹。

**2. 开店**：按《女仆餐厅》的玩法放置餐厅核心开店，给女仆办理厨师执照或侍者执照。

**3. 配对打单机**：把《下单了》的打单机紧贴在餐厅核心的左侧或右侧（以核心正面朝向为准），两者须属于同一位玩家。配对成功时聊天栏会提示「打单机已与餐厅核心配对，女仆营业模式开启」——此后到店的订单才会交给女仆处理。

**4. 摆好设备**：在厨房里备齐操作台、冰箱、餐盘架、包装架、洗碗机，并放入食材、餐盘和打包袋。

**5. 放置排班表**：排班表（配方需要一本《烹饪指南》）右键即自动绑定最近的打单机。打开它可以设置营业时间（白天 / 黑天 / 全天 / 歇业）和各项功能开关：自动接单、烹饪、装盘、配送、收盘、洗碗。

另外两件方块都能合成：

- **挂单夹**：夹住一份订单，让厨房提前开工；空手右键可以取回。
- **酒狐速递站**：女仆把打包好的外卖袋放进去后自动配送并结算，最多容纳五份，手持升级装置右键可以升级。

## 怎么玩

**堂食**：顾客到店后侍者会上前迎接，顾客点单，打单机打出订单。厨师从打单机取单，按性价比挑先做哪张，取料烹饪，把成品送进操作台。侍者在操作台装盘、端到顾客桌上。顾客吃完，侍者收盘、把脏餐盘送进洗碗机，洗完的空盘归回餐盘架。

**外卖**：外卖订单备齐后由侍者打包，送进酒狐速递站自动配送。

**自己点单**：手持点餐铃菜单选好想吃的菜，再对点餐铃使用，即可下单付款。女仆按同样的流程制作并打包，把包裹送到点餐铃指定的位置；你拆包收货，餐费记入店账。订单失败或过期会自动退款。

**收钱**：顾客的消费不直接发到谁手里，而是记入店账。店主打开打单机界面，在收款栏领取累计的餐费。

**预烹饪（开发中）**：排班表里已有开关，但设定常备菜的界面尚未接入，当前版本开启后不会生效。

## 从源码构建

需要 JDK 21。依赖的前置模组不在任何 Maven 仓库里，请先把下列 jar 放进 `neoforge-1.21.1/libs/`（文件名须与此处一致）：

| 文件名 | 取自 |
|---|---|
| `maid_restaurant-0.5.5-1.21.1.jar` | 女仆餐厅 Maid Restaurant 0.5.5 |
| `ordertocook-1.3.6-neoforge1.21.1.jar` | 下单了 Order To Cook 1.3.6 |
| `touhoulittlemaid-1.5.3-neoforge+mc1.21.1.jar` | 车万女仆 Touhou Little Maid 1.5.3 |
| `geckolib-neoforge-1.21.1-4.9.3.jar` | GeckoLib 4.9.3 |
| `[森罗物语：厨房] kaleidoscopecookery-1.7.0-neoforge+mc1.21.1.jar` | 森罗物语：厨房 1.7.0 |

然后在 `neoforge-1.21.1/` 目录下执行：

```bash
./gradlew build        # Windows 用 gradlew.bat build
```

构建会顺带运行内置自检，产物在 `neoforge-1.21.1/build/libs/`。

## 协议

本模组的自有代码以 **MIT 协议**发布，全文见 [LICENSE](LICENSE)；沿用自主线的美术资源同样遵循原作的 MIT 协议。

各前置模组归其作者所有，遵循各自的协议。本模组以 API 调用和 Mixin 的方式与它们联动，不包含也不分发它们的任何代码或文件。
