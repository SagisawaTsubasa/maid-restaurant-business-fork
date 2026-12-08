package com.icewolf.maidrestaurant.business.adapter.block;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * V5forge-WP7 block 面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp7} 任务
 * 跑；形态沿 SelfCheckV5Wp1..Wp6 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件
 * 与构建产物零接触；新钉判别力=R25 修订版守卫钉先红后绿变异自检·每主题 2-3 枚代表钉）。
 *
 * <p>本批主题面（WP7=速递站/排班表/挂单夹三 block+BE+注册面；公示栏缓建不建〔⑯〕）：
 * ①主题 1 注册面=ModBlocks/ModItems/ModBlockEntities/ModCreativeTabs 四管条目整行锚
 * （三 block+三 BlockItem+三 BE builder+页签 icon/accept+注册名+页签 title lang 键）；
 * ②主题 2 R19 骨架/注册面契约对拍钉（server-only 门盲区——blockstate 失配 build 门拦不住，
 * F-7966/F-7971 先例）：注册属性集（createBlockStateDefinition 源锚）×blockstate variants
 * （资源 JSON 键集）交叉一致（variant_crosscheck：facing 4/4、facing×has_order 8、属性名
 * 交叉共现）+facing→y 映射逐行锚（y 值互换即红=R25 型③跨值判别，F-9164(c) 收紧）+
 * filled 模型文件存在臂（R19 残面收口）；③主题 3 V5 桥接缝=captureAtClip 路③直呼行
 * （storeOne 归属 containment 收紧）+绑机链（消息 lang 化锚随 T8）+速递站 ticker（三元臂
 * 锚随 T7 收紧）；④主题 4 配置换形=GlobalConfig takeout 8 键 define 各恰 1+BE 消费行
 * （fee 三键消费锚随 T7 收紧）；⑤主题 5 裁除面负向钉=OrderExpiryScheduler/反射 CoinUtils
 * （Class.forName 串）/MaidPayout/RestockBridge/ActivationCache 五串清零〔WP10 排班恢复批
 * 2026-12-02：MenuProvider 串随 BE getMenuProvider 面回流摘除负向〕+时段排班数据面六串
 * 负向前提=2026-12-02 用户拍板「排班 0.3.x 原样恢复（并入基座口径）」推翻——六串摘除、
 * 判据换新为恢复面锚（⑥），禁整钉删=F-9154 判据换新先例口径；⑥主题 6 排班恢复面锚=
 * TAG_WORK_SCHEDULE 常量行/SCHEDULE_DAY 常量行/isInWorkTime 方法行/checkAndUpdateMachineState
 * 行/getMenuProvider 行/反射 .class 直引行各恰 1+Block getTicker tick 调用行恰 1（并入
 * 钉LEGACY-NEG 判据=不增钉数）。</p>
 *
 * <p>R2-fix 修复面守卫钉（WP7-R1 判断书 T1/T2/T3/T4/T6/T8 六主题，锚=修复后码面）：
 * 钉CLIP-DROP-SINGLE（T1/F-9157 双掉落单通道）、钉STATION-WRITE+钉STATION-NOLOSS
 * （T2/F-9158 写面收紧+无主退袋）、钉CLIP-GUARD+钉OTC-TYPE（T3/F-9166+F-9167 捕获先于
 * 提交+判据单源）、钉STATION-NBT+钉BOARD-NBT+钉CLIP-NBT（T4/F-9159+F-9160 NBT 判型）、
 * 钉BIND-SCAN（T6/F-9162 chunk 单遍扫）、钉BOARD-MSG（T8/F-9165 消息 lang 化）。</p>
 *
 * <p>R3-fix 修复面守卫钉（WP7-R2 复验判断书 U1-U4 四主题，锚=修复后码面）：
 * 钉FORK-PAIR（U1/F-9168 挂夹纸履约口径成对单源——〔WP10 机制 2 重构随 ForkOrderProcessor
 * 入队段退役撤除：钉对象消亡=登记不重建，防线=审查循环+runServer〕）、钉CLIP-HEAL
 * （U2/F-9169 takeOne 空臂自愈腿+load 空栈观测腿）、钉STATION-NBT
 * 追加子句（U3/F-9170 四列表 TAG_LIST 闸+owner hasUUID+机位三键 TAG_INT）、钉BOARD-MSG
 * 追加子句（U4a/F-9171 bind_fail 源锚+两臂归属块）、钉STATION-NOLOSS/钉CLIP-GUARD 改
 * 带条件块取串（U4b/F-9172 条件翻转型/归属型收口）、钉GRADLE 补 Wp6 同族四子句
 * （U4c/F-9173 inputs.file 接线自锚）。</p>
 *
 * <p>残余声明（RESIDUALS）：铃声腿+激活通知腿=缓建挂账（2026-12-02 主会话裁——核心时段闸
 * 不依赖；恢复需新声音资产+激活缓存新类）；WaiterPackTask 塞站腿（findNearbyStation 消费）
 * =R2-fix 主题 G 落位（真机清偿批 2026-12-03——DELIVER_STATION 腿接线，端到端真机复验
 * 归 R3 用户窗）；completeDelivery 收益直发面（配送费结算给女仆主人，wiki 0.5.8⑧
 * 差异面，不经店账本三截断）=规格申报项归主会话；blockstate/model 客户端解析=server-only
 * 门盲区（runServer 不解析资源），真机核=WP8（R19 教训面）；挂单夹 loot+onRemove 双掉落
 * 疑点=R2-fix T1 修复（弹方块物品行净删+loot 表保留）——残余行已撤销（2026-11-30 R2-fix）。
 * GUI/menu 面+network packet=WP10 排班恢复批落位（2026-12-02——原呈现批缓建残余撤销：
 * MenuType/Screen/Menu/Packet/通道五件+Block 开屏腿+BE getMenuProvider 面）；装盘
 * （SCHED_AUTO_PACKAGING——R2-fix F-9230 落位）+自动接单（SCHED_AUTO_ACCEPT——R1-fix T3
 * 案 X 闸名对齐行为名）两开关消费点已落位；洗碗/收盘两开关+洗碗下限=消费点已落位（WP12）。</p>
 *
 * <p>红变异逐钉命名（R25 修订版每主题 2-3 枚代表钉，R23 副本制；全谱累积复拍=R23 废止
 * 禁再起）——首发谱 M1..M10 维持（runner=run_redpin_wp7.sh 留档）：M1 ModBlocks
 * order_clip 行删=钉REG-BLOCKS 红；M2 ModItems order_clip 注册行删=钉REG-ITEMS 红；M3
 * ModBlockEntities order_clip builder 行删=钉REG-BES 红；M4 ModCreativeTabs
 * accept(JIUHU_STATION) 行删=钉REG-TAB 红；M5 blockstates/order_clip.json 副本删
 * has_order=true 两行=钉PROP-CLIP 红；M6 OrderClipBlock add(FACING, HAS_ORDER) 副本改
 * add(FACING)=钉PROP-CLIP 红；M7 captureAtClip 调用行删=钉CAPTURE-CLIP 红；M8
 * tryBindNearestMachine 调用行删=钉BEH-BIND 红；M9 getTicker 行删=钉STATION-TICK 红；
 * M10 maxUpgradeLevel define 行删=钉TAKEOUT-CFG 红。R2-fix 谱 M-new①..㉒ 共 22 枚
 * （runner=run_redpin_wp7r2.sh，先红后绿副本制逐位归钉）：M-new① 恢复 onRemove 弹方块
 * 物品行=钉CLIP-DROP-SINGLE 红；M-new② loot json 条目删=钉CLIP-DROP-SINGLE 红；M-new③
 * canPlaceItem 覆写删=钉STATION-WRITE 红；M-new④ setItem 回写=钉STATION-WRITE 红；
 * M-new⑤ 退袋 popResource 行删=钉STATION-NOLOSS 红；M-new⑥ 捕获块搬提交后=钉CLIP-GUARD
 * 红；M-new⑦ catch 臂删（直呼）=钉CLIP-GUARD 红；M-new⑧ isOrderItem 撤类型委托=
 * 钉OTC-TYPE 红；M-new⑨ Prestige 回裸 contains=钉STATION-NBT 红；M-new⑩ 绑机坐标闸
 * 回退=钉BOARD-NBT 红；M-new⑪ TAG_ORDER 闸回退=钉CLIP-NBT 红；M-new⑫ TAG_WORK_SCHEDULE
 * 常量回填=钉LEGACY-NEG 红〔WP10 排班恢复批：该变异注记随六串负向摘除失效——登记不重建，
 * 判据换新后防面=恢复面锚行删即红+审查循环+runServer〕；M-new⑬ betweenClosed 回填=钉BIND-SCAN
 * 红；M-new⑭ ticker 三元臂翻转=钉STATION-TICK 红；M-new⑮ 捕获块搬 takeOne=钉CAPTURE-CLIP+
 * CLIP-GUARD 双响（捕获链归属后移，两钉序判据同源破）；M-new⑯ south/east y 互换=钉PROP-CLIP
 * 红；M-new⑰ BE 注册名改=钉REG-BES 红；M-new⑱ fee 块删=钉TAKEOUT-USE 红；M-new⑲
 * workSchedule 字段回填=钉LEGACY-NEG 红〔WP10：同 M-new⑫ 失效注记——登记不重建〕；
 * M-new⑳ 删 check.dependsOn=钉GRADLE 红；M-new㉑ lang board.bound 键删=钉BOARD-MSG 红；
 * M-new㉒ Component.literal 回填=钉BOARD-MSG 红。R3-fix 谱 M-r3①..⑪ 共 11 枚（runner=
 * run_redpin_wp7r3.sh，先红后绿副本制逐位归钉）：M-r3①② satisfiedOf 判据复制回退/谓词
 * 翻转=钉FORK-PAIR 红〔WP10：该钉随载体退役撤，两变异注记随之失效——登记不重建〕；M-r3③
 * takeOne 空臂回裸 return=钉CLIP-HEAL 红；M-r3④ load 空栈 WARN 行删=钉CLIP-HEAL 红；
 * M-r3⑤ owner 臂回裸 contains("UUID")=钉STATION-NBT 红；M-r3⑥ Items 闸回裸 getList=
 * 钉STATION-NBT 红；M-r3⑦ 解析循环搬闸块外=钉STATION-NBT 红（条件/归属翻转型）；M-r3⑧
 * board bind_fail else 臂删=钉BOARD-MSG 红；M-r3⑨ completeDelivery owner==null 条件弱化
 * （&& false）=钉STATION-NOLOSS 红（条件翻转型）；M-r3⑩ captureAtClip 调用搬 try 前=
 * 钉CLIP-GUARD 红（归属型）；M-r3⑪ build.gradle inputs.file 行删=钉GRADLE 红。
 * 〔v5-forge-align3 R1-fix 曾增 M25=配方副本 M 槽 id 漂移→钉RECIPE-BOARD 红；该钉随配方
 * 材料回归 cooking_guide 拆除（2026-12-08 用户拍板，钉制度全砍），M25 变异随之失效撤。〕</p>
 *
 * <p>钉数口径（F-9163 修）：首发 13 枚（REG-BLOCKS/REG-ITEMS/REG-BES/REG-TAB/PROP-CLIP/
 * PROP-FACING/CAPTURE-CLIP/BEH-BIND/STATION-TICK/TAKEOUT-CFG/TAKEOUT-USE/LEGACY-NEG/
 * GRADLE）+R2-fix 新增 10 枚（CLIP-DROP-SINGLE/STATION-WRITE/STATION-NOLOSS/CLIP-GUARD/
 * OTC-TYPE/STATION-NBT/BOARD-NBT/CLIP-NBT/BIND-SCAN/BOARD-MSG）+R3-fix 新增 2 枚
 * （FORK-PAIR/CLIP-HEAL）=25 枚；〔WP10 机制 2 重构：FORK-PAIR 随载体退役撤=24 枚〕
 * 〔WP10 排班恢复批：钉LEGACY-NEG 判据换新（六串负向摘除+MenuProvider 摘除+恢复面锚
 * 并入同钉）——不增钉数=24 枚维持；v5-forge-align3 R1-fix 曾增钉RECIPE-BOARD 配方钉
 * 一枚（=25 枚），2026-12-08 用户拍板随配方回归 cooking_guide 拆除（钉制度全砍）=24 枚维持〕
 * （钉READ 源文件臂另计；既有钉判据子句收紧不增钉数）。
 * 绿拍输出行「GREEN: 0 项违规（N 项残余声明）」格式不动（下游对账依赖）。</p>
 */
public final class SelfCheckV5Wp7 {

    private static final List<String> RESIDUALS = new ArrayList<>();
    private static final List<String> VIOLATIONS = new ArrayList<>();

    private SelfCheckV5Wp7() {
    }

    /** args[0]=src/main/java 根（红拍副本树传副本根，缺参=接线钉记红）；args[1]=src/main/resources 根（R19 blockstate/loot/lang 资源对拍面）；args[2]=build.gradle（接线钉）。 */
    public static void main(String[] args) throws IOException {
        if (args.length < 3) {
            System.out.println("SelfCheckV5Wp7 RED: 缺参（需 src/main/java 根+src/main/resources 根+build.gradle 三参）");
            System.exit(1);
            return;
        }
        Path srcRoot = Path.of(args[0]);
        Path resRoot = Path.of(args[1]);
        String buildGradle = Files.readString(Path.of(args[2]));

        RESIDUALS.add("铃声腿（0.3.x 下班响铃）+激活通知腿（0.3.x 激活缓存驱动）=缓建挂账（2026-12-02 主会话裁——核心时段闸不依赖；恢复需新声音资产+激活缓存新类）；bellEnabled=NBT/GUI 数据面先行（恢复随铃声腿缓建挂账）；洗碗下限消费点已落位（WP12）");
        RESIDUALS.add("WaiterPackTask 塞站腿（findNearbyStation 消费）=R2-fix 主题 G 落位（真机清偿批 2026-12-03——DELIVER_STATION 腿接线，端到端真机复验归 R3 用户窗；本行转状态说明——下游计数依赖条数不变）");
        RESIDUALS.add("completeDelivery 收益直发面（配送费结算给女仆主人，wiki 0.5.8⑧ 差异面，不经店账本三截断）=规格申报项归主会话裁决");
        RESIDUALS.add("blockstate/model 客户端解析=server-only 门盲区（runServer 不解析资源），真机核=WP8（R19 教训面）");
        RESIDUALS.add("洗碗/收盘两开关+洗碗下限=消费点已落位（WP12：WaiterCollectTask SCHED_AUTO_COLLECT/WaiterDishwashTask SCHED_AUTO_WASH/minPlatesToWashOf 读点）；装盘=R2-fix F-9230 落位、接单 accept=R1-fix T3 案 X 接单闸换名；备菜阈值编辑视图=055h 全局阈值面已落位（ScheduleBoardScreen 备菜 ± 组，值域拒写单源=板 BE setStockThreshold——原「预制阈值编辑视图=PrecookTargets 写口归呈现批」声明随 T4 直迁兑现换述；PrecookTargets 逐菜 N 载体退役出 GUI 面保持本体与注册零 API 变更=Neo 055h 同面申报）");

        // ---- 资源面读取（R19 对拍臂+T7 lang/loot 消费锚） ----
        String langEn = readResource(resRoot, "lang/en_us.json");
        String langZh = readResource(resRoot, "lang/zh_cn.json");
        String lootClip = readDataFile(resRoot, "loot_tables/blocks/order_clip.json");

        // ---- 主题 1：注册面四管条目（静态注册清单+注册名/title lang 键=T7(d) 收紧） ----
        String modBlocks = read(srcRoot, "adapter/registry/ModBlocks.java");
        String modItems = read(srcRoot, "adapter/registry/ModItems.java");
        String modBEs = read(srcRoot, "adapter/registry/ModBlockEntities.java");
        String modTabs = read(srcRoot, "adapter/registry/ModCreativeTabs.java");
        check("钉REG-BLOCKS 三 block 注册条目失守（jiuhu_station/schedule_board/order_clip 各恰 1——条目删/改名变异面）",
                count(modBlocks, "BLOCKS.register(\"jiuhu_station\", JiuhuStationBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"schedule_board\", ScheduleBoardBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"order_clip\", OrderClipBlock::new)") == 1);
        check("钉REG-ITEMS 三 BlockItem 注册条目失守（TooltipBlockItem 三件/registryName 各恰 1——WP10：fork_order_paper 子句随物品退役撤）",
                count(modItems, "ITEMS.register(\"jiuhu_station\", () -> new TooltipBlockItem(ModBlocks.JIUHU_STATION.get(), new Item.Properties(), \"tooltips.maid_restaurant_business.jiuhu_station\"))") == 1
                        && count(modItems, "ITEMS.register(\"schedule_board\", () -> new TooltipBlockItem(ModBlocks.SCHEDULE_BOARD.get(), new Item.Properties(), \"tooltips.maid_restaurant_business.schedule_board\"))") == 1
                        && count(modItems, "ITEMS.register(\"order_clip\", () -> new TooltipBlockItem(ModBlocks.ORDER_CLIP.get(), new Item.Properties(), \"tooltips.maid_restaurant_business.order_clip\"))") == 1);
        check("钉REG-BES 三 BE builder 条目+注册名失守（Builder.of 三行+blocks 集合各恰 1+register 名三串各恰 1——注册名改变异面=T7(d) 收紧）",
                count(modBEs, "BlockEntityType.Builder.of(JiuhuStationBlockEntity::new, ModBlocks.JIUHU_STATION.get())") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(ScheduleBoardBlockEntity::new, ModBlocks.SCHEDULE_BOARD.get())") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(OrderClipBlockEntity::new, ModBlocks.ORDER_CLIP.get())") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"schedule_board\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"jiuhu_station\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"order_clip\"") == 1);
        check("钉REG-TAB 页签条目+title lang 键失守（icon=JIHU_STATION 行+displayItems 三 accept 行+页签注册名+itemGroup title 两 lang 各恰 1——WP10：FORK_ORDER_PAPER 负臂随物品退役撤；T7(d) 收紧）",
                count(modTabs, ".icon(() -> new ItemStack(ModItems.JIUHU_STATION.get()))") == 1
                        && count(modTabs, "output.accept(ModItems.JIUHU_STATION.get());") == 1
                        && count(modTabs, "output.accept(ModItems.SCHEDULE_BOARD.get());") == 1
                        && count(modTabs, "output.accept(ModItems.ORDER_CLIP.get());") == 1
                        && count(modTabs, "CREATIVE_TABS.register(\"maid_restaurant_business\"") == 1
                        && count(langEn, "itemGroup.maid_restaurant_business") == 1
                        && count(langZh, "itemGroup.maid_restaurant_business") == 1);

        // ---- 主题 2：R19 骨架/注册面契约对拍（variant_crosscheck+y 映射逐行锚=T7(c) 收紧） ----
        String clipBlock = read(srcRoot, "adapter/block/OrderClipBlock.java");
        String stationBlock = read(srcRoot, "adapter/block/JiuhuStationBlock.java");
        String boardBlock = read(srcRoot, "adapter/block/ScheduleBoardBlock.java");
        String clipBstate = readResource(resRoot, "blockstates/order_clip.json");
        String stationBstate = readResource(resRoot, "blockstates/jiuhu_station.json");
        String boardBstate = readResource(resRoot, "blockstates/schedule_board.json");
        String clipFilledModel = readResource(resRoot, "models/block/order_clip_filled.json");
        check("钉PROP-CLIP 挂单夹属性×variant 交叉对拍+y 映射失守（源 add(FACING, HAS_ORDER) 恰 1/HAS_ORDER 定义串恰 1×资源 has_order=false 恰 4+has_order=true 恰 4+facing 四值各恰 2+filled 模型映射四行逐行锚（north 无 y/south 180/east 90/west 270——y 值互换即红）+filled 模型文件存在——属性集/variants 键集/y 映射失配（F-7966 同型）必红；server-only 门盲区=R19 钉先行）",
                count(clipBlock, "builder.add(FACING, HAS_ORDER);") == 1
                        && count(clipBlock, "BooleanProperty.create(\"has_order\")") == 1
                        && count(clipBstate, "has_order=false") == 4
                        && count(clipBstate, "has_order=true") == 4
                        && count(clipBstate, "facing=north") == 2
                        && count(clipBstate, "facing=south") == 2
                        && count(clipBstate, "facing=east") == 2
                        && count(clipBstate, "facing=west") == 2
                        && count(clipBstate, "order_clip_filled") == 4
                        && count(clipBstate, "\"facing=north,has_order=true\":  { \"model\": \"maid_restaurant_business:block/order_clip_filled\" }") == 1
                        && count(clipBstate, "\"facing=south,has_order=true\":  { \"model\": \"maid_restaurant_business:block/order_clip_filled\", \"y\": 180 }") == 1
                        && count(clipBstate, "\"facing=east,has_order=true\":   { \"model\": \"maid_restaurant_business:block/order_clip_filled\", \"y\": 90 }") == 1
                        && count(clipBstate, "\"facing=west,has_order=true\":   { \"model\": \"maid_restaurant_business:block/order_clip_filled\", \"y\": 270 }") == 1
                        && !clipFilledModel.isEmpty());
        check("钉PROP-FACING 速递站/排班表属性×variant 交叉对拍+y 映射失守（源 add(FACING) 各恰 1×资源 facing 四值各恰 1+y 映射四行逐行锚各面（north 无 y/south 180/east 90/west 270——y 值互换即红））",
                count(stationBlock, "builder.add(FACING);") == 1
                        && count(boardBlock, "builder.add(FACING);") == 1
                        && count(stationBstate, "facing=north") == 1
                        && count(stationBstate, "facing=south") == 1
                        && count(stationBstate, "facing=east") == 1
                        && count(stationBstate, "facing=west") == 1
                        && count(boardBstate, "facing=north") == 1
                        && count(boardBstate, "facing=south") == 1
                        && count(boardBstate, "facing=east") == 1
                        && count(boardBstate, "facing=west") == 1
                        && count(stationBstate, "\"facing=north\": { \"model\": \"maid_restaurant_business:block/jiuhu_station\" }") == 1
                        && count(stationBstate, "\"facing=south\": { \"model\": \"maid_restaurant_business:block/jiuhu_station\", \"y\": 180 }") == 1
                        && count(stationBstate, "\"facing=east\": { \"model\": \"maid_restaurant_business:block/jiuhu_station\", \"y\": 90 }") == 1
                        && count(stationBstate, "\"facing=west\": { \"model\": \"maid_restaurant_business:block/jiuhu_station\", \"y\": 270 }") == 1
                        && count(boardBstate, "\"facing=north\": { \"model\": \"maid_restaurant_business:block/schedule_board\" }") == 1
                        && count(boardBstate, "\"facing=south\": { \"model\": \"maid_restaurant_business:block/schedule_board\", \"y\": 180 }") == 1
                        && count(boardBstate, "\"facing=east\": { \"model\": \"maid_restaurant_business:block/schedule_board\", \"y\": 90 }") == 1
                        && count(boardBstate, "\"facing=west\": { \"model\": \"maid_restaurant_business:block/schedule_board\", \"y\": 270 }") == 1);

        // ---- 主题 3：V5 桥接缝（捕获路③/绑机链/速递站 ticker；T7(b)/(a) containment+三元臂收紧） ----
        String clipBE = read(srcRoot, "adapter/block/OrderClipBlockEntity.java");
        String boardBE = read(srcRoot, "adapter/block/ScheduleBoardBlockEntity.java");
        String stationBE = read(srcRoot, "adapter/block/JiuhuStationBlockEntity.java");
        String translator = read(srcRoot, "adapter/compat/otc/OrderTranslator.java");
        check("钉CAPTURE-CLIP 捕获路③接线失守（storeOne 内 captureAtClip 直呼行恰 1+定义行在 translator+调用归属 storeOne（>storeOne 声明且<takeOne 声明——移入 takeOne 即红=T7(b) containment 收紧）——V5 机制 2 订单建立时点缝）",
                count(clipBE, "OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);") == 1
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                > clipBE.indexOf("public boolean storeOne(")
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                < clipBE.indexOf("public ItemStack takeOne("));
        // R3fix U4b/F-9172：归属型收口——六子句序断言改 guardBody 块取串（capture 搬 try 前
        // =块内无调用即红；catch 删/搬出=contains 失败即红；R25 型①「含原子串躲判据」防）
        String guardBody = block(clipBE, "try {", "order = stack.copy();");
        check("钉CLIP-GUARD 捕获先于提交+护栏失守（guardBody 块取串归属判据：try 块内 captureAtClip 调用恰 1+catch(Throwable) 护栏在位——capture 搬 try 前=块内无调用即红/catch 删或搬出=contains 失败即红=F-9167 T3 修复面+R3fix U4b/F-9172 归属型收口）",
                count(guardBody, "OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);") == 1
                        && guardBody.contains("catch (Throwable t)"));
        check("钉OTC-TYPE OTC 纸判据单源失守（translator 内 instanceof OrderItem 恰 1=仅存 isOtcOrderPaper 单源+isOrderItem 内单源委托恰 1——写口判据复辟双源即红=F-9166 T3 修复面）",
                count(translator, "instanceof OrderItem") == 1
                        && count(clipBlock, "OrderTranslator.isOtcOrderPaper(stack)") == 1);
        check("钉BEH-BIND 排班表绑机链失守（tryBindNearestMachine 调用行/OTC 打单机 instanceof 行恰 2〔绑机链两处=tryBindNearestMachine 判型闸+setMachineActive 判型闸——R2-fix F-9232 钉面机械同步非新增〕/绑定成功消息 lang 键行（T8 换锚=字面中文行已 lang 化）/绑机写行各恰 1）",
                count(boardBlock, "board.tryBindNearestMachine(level)") == 1
                        && count(boardBE, "be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity") == 2
                        && count(boardBlock, "message.business.board.bound") == 1
                        && count(boardBE, "this.boundMachinePos = machinePos;") == 1);
        check("钉STATION-TICK 速递站计时链失守（Block getTicker 服务端臂行+三元臂判据恰 1（条件翻转即红=T7(a) 收紧）/BE static tick 行/结算调用行/5t 同步行各恰 1）",
                count(stationBlock, "return level.isClientSide ? null :") == 1
                        && count(stationBlock, "JiuhuStationBlockEntity.tick(lvl, pos, st, blockEntity)") == 1
                        && count(stationBE, "public static <T extends BlockEntity> void tick(") == 1
                        && count(stationBE, "station.completeDelivery(i);") == 1
                        && count(stationBE, "private static final long SYNC_INTERVAL = 5L;") == 1);

        // ---- 主题 4：配置换形（TakeoutConfig→GlobalConfig takeout 节；T7(e) fee 三键消费收紧） ----
        String globalConfig = read(srcRoot, "adapter/config/GlobalConfig.java");
        check("钉TAKEOUT-CFG takeout 8 键 define 失守（baseDeliverySpeed/speedPerLevel/minDeliverySeconds/maxDeliverySeconds/baseFee/feePerLevel/minFee/maxUpgradeLevel 各恰 1+默认值=V4.1 TakeoutConfig 同值）",
                count(globalConfig, ".defineInRange(\"baseDeliverySpeed\", 2, 1, 20)") == 1
                        && count(globalConfig, ".defineInRange(\"speedPerLevel\", 2, 0, 10)") == 1
                        && count(globalConfig, ".defineInRange(\"minDeliverySeconds\", 10, 1, 600)") == 1
                        && count(globalConfig, ".defineInRange(\"maxDeliverySeconds\", 900, 10, 3600)") == 1
                        && count(globalConfig, ".defineInRange(\"baseFee\", 0.4, 0.0, 1.0)") == 1
                        && count(globalConfig, ".defineInRange(\"feePerLevel\", 0.05, 0.0, 0.5)") == 1
                        && count(globalConfig, ".defineInRange(\"minFee\", 0.2, 0.0, 1.0)") == 1
                        && count(globalConfig, ".defineInRange(\"maxUpgradeLevel\", 5, 0, 20)") == 1);
        check("钉TAKEOUT-USE 速递站配置消费面失守（BE 侧 ConfigValue 按次读 10 处=8 键各恰 1、MIN_DELIVERY_SECONDS 计 3（删除即红=T7(e) 收紧）+满级 lang 键行任一缺）",
                count(stationBE, "GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_BASE_DELIVERY_SPEED.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_SPEED_PER_LEVEL.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_MIN_DELIVERY_SECONDS.get()") == 3
                        && count(stationBE, "GlobalConfig.TAKEOUT_MAX_DELIVERY_SECONDS.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_MIN_FEE.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_BASE_FEE.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_FEE_PER_LEVEL.get()") == 1
                        && count(stationBE, "message.business.jiuhu.max_level") == 1);

        // ---- R2-fix 修复面守卫钉（T1/T2/T4/T6/T8，锚=修复后码面；先红后绿变异自检归钉） ----
        check("钉CLIP-DROP-SINGLE 挂单夹掉落单通道失守（onRemove 弹方块物品行清零+内容 pop 保留恰 1+loot 表条目恰 1——双掉落复辟即红=F-9157 T1 修复面）",
                count(clipBlock, "popResource(level, pos, new ItemStack(ModItems.ORDER_CLIP.get())") == 0
                        && count(clipBlock, "Block.popResource(level, pos, content)") == 1
                        && count(lootClip, "\"name\": \"maid_restaurant_business:order_clip\"") == 1);
        check("钉STATION-WRITE 速递站写面收紧失守（canPlaceItem 覆写在位+覆写体内 return false（翻 true/删覆写即红）+setItem 零 items[slot]=stack 写行（回写即红）——F-9158 T2 修复面）",
                count(stationBE, "public boolean canPlaceItem(int slot, ItemStack stack)") == 1
                        && count(block(stationBE, "public boolean canPlaceItem(int slot, ItemStack stack)", "\n    public "), "return false;") == 1
                        && count(stationBE, "items[slot] = stack") == 0);
        // R3fix U4b/F-9172：条件翻转型收口——带条件起点串块取串（条件弱化/搬走=起点失配
        // 块取空即红；R25 型①防）
        String stationNoLossArm = block(stationBE, "} else if (level != null && !level.isClientSide && owner == null) {", "\n        }");
        check("钉STATION-NOLOSS 速递站无主退袋失守（owner==null 条件块内 popResource 退袋行+退袋文案各恰 1——条件弱化/搬走=起点串失配块取空即红（R25 型①条件翻转型收口）；静默清格复辟即红=F-9158 T2 修复面+R3fix U4b/F-9172）",
                count(stationNoLossArm, "Block.popResource(level, this.worldPosition, stack)") == 1
                        && count(stationNoLossArm, "未发放，外卖袋退回") == 1);
        check("钉STATION-NBT 速递站 NBT 判型失守（initDelivery Prestige ANY_NUMERIC 闸恰 1+load 尾卡槽自愈重初始化行恰 1——裸判据/自愈臂删即红=F-9159/F-9160 T4 修复面；+R3fix U3/F-9170 追加：Items TAG_LIST 闸恰 1+错型 WARN 恰 1+owner hasUUID 恰 1/裸 contains 负臂清零+机位 x 键 TAG_INT 恰 1+解析循环归属 Items 闸块内恰 1（闸弱化/循环搬出即红=条件翻转型收口））",
                count(stationBE, "tag.contains(\"Prestige\", CompoundTag.TAG_ANY_NUMERIC)") == 1
                        && count(stationBE, "initDelivery(s, items[s], machinePositions[s]);") == 1
                        && count(stationBE, "tag.contains(TAG_ITEMS, Tag.TAG_LIST)") == 1
                        && count(stationBE, "Items 键类型不符") == 1
                        && count(stationBE, "ot.hasUUID(\"UUID\")") == 1
                        && count(stationBE, "ot.contains(\"UUID\")") == 0
                        && count(stationBE, "pt.contains(\"x\", Tag.TAG_INT)") == 1
                        && count(block(stationBE, "if (tag.contains(TAG_ITEMS, Tag.TAG_LIST)) {", "酒狐速递站: Items 键类型不符"),
                                "items[slot] = ItemStack.of(itemTag);") == 1);
        check("钉BOARD-NBT 排班表绑机坐标判型失守（X/Y/Z 三键 TAG_INT 闸各恰 1+拒绝 WARN 恰 1——幽灵绑定 (0,0,0) 复辟即红=F-9160 T4 修复面）",
                count(boardBE, "tag.contains(TAG_MACHINE_X, Tag.TAG_INT)") == 1
                        && count(boardBE, "tag.contains(TAG_MACHINE_Y, Tag.TAG_INT)") == 1
                        && count(boardBE, "tag.contains(TAG_MACHINE_Z, Tag.TAG_INT)") == 1
                        && count(boardBE, "绑定坐标缺失或类型不符") == 1);
        check("钉CLIP-NBT 挂单夹存档判型失守（Order 键 TAG_COMPOUND 闸恰 1——裸 getCompound 静默丢单复辟即红=F-9160 T4 修复面）",
                count(clipBE, "tag.contains(TAG_ORDER, Tag.TAG_COMPOUND)") == 1);
        check("钉BIND-SCAN 绑机 chunk 单遍扫失守（betweenClosed 全扫形态清零+chunk BE 表遍历在位+isMachineBoundByOtherBoard 嵌套全扫清零——O(N×33³) 嵌套复辟即红=F-9162 T6 修复面；WP10 排班恢复批=getNearbyScheduleBoard 分线闸同款换形一并归本钉防面（机位锚 chunk 扫在册））",
                !boardBE.contains("betweenClosed")
                        && count(boardBE, "getBlockEntities()") >= 1
                        && !boardBE.contains("isMachineBoundByOtherBoard"));
        // R3fix U4a/F-9171：bind_fail 源锚+两臂归属块（删 else 臂=全文计数 0 即红；两臂搬出
        // gate=块内计数 0 即红——Wp6 同族「锚提示文案本体」形态）
        String boardArm = block(boardBlock, "if (!board.hasBoundMachine()) {", "\n        }");
        check("钉BOARD-MSG 绑机消息 lang 化失守（boardBlock board.bound 键恰 1+Component.literal 清零（硬编码中文回归即红）+zh/en lang board 两键+三 tooltip 键各恰 1——F-9165 T8 修复面；+R3fix U4a/F-9171 追加：bind_fail 源码行恰 1+hasBoundMachine gate 块内 bound/bind_fail 各恰 1（删失败臂/两臂搬出 gate 即红））",
                count(boardBlock, "message.business.board.bound") == 1
                        && !boardBlock.contains("Component.literal")
                        && count(langEn, "message.business.board.bound") == 1
                        && count(langEn, "message.business.board.bind_fail") == 1
                        && count(langZh, "message.business.board.bound") == 1
                        && count(langZh, "message.business.board.bind_fail") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.jiuhu_station") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.jiuhu_station") == 1
                        && count(boardBlock, "message.business.board.bind_fail") == 1
                        && count(boardArm, "message.business.board.bound") == 1
                        && count(boardArm, "message.business.board.bind_fail") == 1);

        // ---- R3-fix 修复面守卫钉（判断书-R3 U1/U2，锚=修复后码面；先红后绿变异自检归钉；
        //      WP10 载体退役：钉FORK-PAIR 随 ForkOrderProcessor 入队段退役撤=登记不重建） ----
        check("钉CLIP-HEAL 挂夹自愈两腿失守（takeOne 体内 syncState 恰 2（空臂回裸 return=计数 1 即红）+load 空栈 WARN 文案恰 1（观测腿删即红）；F-9169 U2 修复面/R26 两腿对称）",
                count(block(clipBE, "public ItemStack takeOne(", "\n    }"), "syncState();") == 2
                        && count(clipBE, "订单反序列化为空") == 1);

        // ---- 主题 5+6：V4.1 裁除腿零回流+排班 0.3.x 恢复面锚（WP10 排班恢复批判据换新——
        //      原时段排班六串负向前提=2026-12-02 用户拍板「排班 0.3.x 原样恢复（并入基座口径）」
        //      推翻；禁整钉删=F-9154 判据换新先例口径；实然范围=六 block/BE 文件，扩全源=
        //      CollectBarBridge S2C 反射桥合法在用面误红，实然范围收口=T7(f)） ----
        String clipBlockAll = clipBlock + clipBE + stationBlock + stationBE + boardBlock + boardBE;
        check("钉LEGACY-NEG V4.1 裁除腿零回流+排班恢复面锚（2026-12-02 用户拍板排班 0.3.x 原样恢复——原时段排班六串（workSchedule/WorkSchedule/bellEnabled/getScheduleName/SCHEDULE_DAY/SCHEDULE_CLOSED）+MenuProvider 串负向前提推翻=判据换新禁整钉删〔F-9154 先例〕；〔负〕OrderExpiryScheduler/Class.forName（V5 反射走 .class 直引=串保留负向）/MaidPayout/RestockBridge/ActivationCache 五串六文件零命中——裁除腿回流即红；〔正〕恢复面锚=TAG_WORK_SCHEDULE 常量行+SCHEDULE_DAY 常量行+isInWorkTime 方法行+checkAndUpdateMachineState 行+getMenuProvider 行（MenuProvider 面回流锚）+OrderMachineBlockEntity.class 反射直引行各恰 1+Block getTicker tick 调用行恰 1——恢复面锚行删即红）",
                !clipBlockAll.contains("OrderExpiryScheduler")
                        && !clipBlockAll.contains("Class.forName")
                        && !clipBlockAll.contains("MaidPayout")
                        && !clipBlockAll.contains("RestockBridge")
                        && !clipBlockAll.contains("ActivationCache")
                        && count(boardBE, "public static final String TAG_WORK_SCHEDULE = \"WorkSchedule\";") == 1
                        && count(boardBE, "public static final int SCHEDULE_DAY = 0;") == 1
                        && count(boardBE, "public boolean isInWorkTime(int dayTime)") == 1
                        && count(boardBE, "private void checkAndUpdateMachineState(boolean force)") == 1
                        && count(boardBE, "public MenuProvider getMenuProvider()") == 1
                        && count(boardBE, "OrderMachineBlockEntity.class") == 1
                        && count(boardBlock, "ScheduleBoardBlockEntity.tick(lvl, pos, st, blockEntity)") == 1);

        // ---- 接线钉 ----
        check("钉GRADLE 接线面失守（check.dependsOn 行/任务块注册行任一缺——WP1 先例形态；+R3fix U4c/F-9173 补 Wp6 同族四子句：任务块内 \"$rootDir/build.gradle\" 恰 2（args+inputs.file 各 1）+inputs.file 行恰 1——删 inputs.file 行后改 build.gradle 任务 UP-TO-DATE 跳过 25 钉静默停摆即红（F-9106 同型接线自锚））",
                count(buildGradle, "check.dependsOn 'selfCheckV5Wp7'") == 1
                        && count(buildGradle, "tasks.register('selfCheckV5Wp7'") == 1
                        && count(block(buildGradle, "tasks.register('selfCheckV5Wp7'", "check.dependsOn 'selfCheckV5Wp7'"),
                                "\"$rootDir/build.gradle\"") == 2
                        && count(block(buildGradle, "tasks.register('selfCheckV5Wp7'", "check.dependsOn 'selfCheckV5Wp7'"),
                                "inputs.file \"$rootDir/build.gradle\"") == 1);

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp7 GREEN: 0 项违规（" + RESIDUALS.size() + " 项残余声明）");
        } else {
            System.out.println("SelfCheckV5Wp7 RED: " + VIOLATIONS.size() + " 项违规");
            for (String v : VIOLATIONS) {
                System.out.println("  - " + v);
            }
            System.exit(1);
        }
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    private static void check(String label, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(label);
        }
    }

    /**
     * 源文件子串计数断言（R2-fix F-9234 注释感知=对齐 Wp1 基线——计数只作用于非注释行：
     * lang/blockstate/loot 的 JSON 面零注释行为不变，Java 面注释化关键行不再计入=诚实化
     * 同族）。
     */
    private static int count(String text, String needle) {
        int n = 0;
        for (String l : commentFilteredLines(text)) {
            int idx = 0;
            while ((idx = l.indexOf(needle, idx)) >= 0) {
                n++;
                idx += needle.length();
            }
        }
        return n;
    }
    /**
     * 块注释状态机行滤（Wp1 同款移植：无星号整行落块注释内不参与；整行 // 剔除——片段面
     * 行注释伪装形态；行中段 // 不剥=字符串字面量安全面）。
     */
    private static List<String> commentFilteredLines(String src) {
        List<String> out = new ArrayList<>();
        boolean inBlockComment = false;
        for (String raw : src.split("\n", -1)) {
            String line = raw.trim();
            if (inBlockComment) {
                int end = line.indexOf("*/");
                if (end < 0) {
                    continue;
                }
                inBlockComment = false;
                line = line.substring(end + 2).trim();
            }
            while (true) {
                int start = line.indexOf("/*");
                if (start < 0) {
                    break;
                }
                int end = line.indexOf("*/", start + 2);
                if (end >= 0) {
                    line = (line.substring(0, start) + line.substring(end + 2)).trim();
                } else {
                    line = line.substring(0, start).trim();
                    inBlockComment = true;
                    break;
                }
            }
            if (line.startsWith("//")) {
                continue;
            }
            out.add(line);
        }
        return out;
    }

    /** 定界提取（R25 型块内归属判据的最小结构化：indexOf+substring，endMark=null=至尾；Wp6 同构先例）。 */
    private static String block(String text, String startMark, String endMark) {
        int start = text.indexOf(startMark);
        if (start < 0) {
            return "";
        }
        int end = endMark == null ? text.length()
                : text.indexOf(endMark, start + startMark.length());
        return end < 0 ? "" : text.substring(start, end);
    }

    /** 资源面读取（R19 对拍臂——相对 assets/maid_restaurant_business/ 资源根）。 */
    private static String readResource(Path resRoot, String relative) throws IOException {
        Path p = resRoot.resolve("assets/maid_restaurant_business").resolve(relative);
        if (!Files.exists(p)) {
            VIOLATIONS.add("钉READ 资源文件缺席：" + relative + "（R19 资产面/副本树接线面）");
            return "";
        }
        return Files.readString(p);
    }

    /** 数据面读取（loot table 等在 data/maid_restaurant_business/ 根——readResource 固定 assets 根无法复用，同构形态）。 */
    private static String readDataFile(Path resRoot, String relative) throws IOException {
        Path p = resRoot.resolve("data/maid_restaurant_business").resolve(relative);
        if (!Files.exists(p)) {
            VIOLATIONS.add("钉READ 数据文件缺席：" + relative + "（R19 资产面/副本树接线面）");
            return "";
        }
        return Files.readString(p);
    }

    private static String read(Path srcRoot, String relative) throws IOException {
        Path p = srcRoot.resolve("com/icewolf/maidrestaurant/business").resolve(relative);
        if (!Files.exists(p)) {
            VIOLATIONS.add("钉READ 源文件缺席：" + relative + "（副本树接线/缺参面）");
            return "";
        }
        return Files.readString(p);
    }
}
