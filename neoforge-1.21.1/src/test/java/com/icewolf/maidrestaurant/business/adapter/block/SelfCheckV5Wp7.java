package com.icewolf.maidrestaurant.business.adapter.block;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * V5-WP7 block 面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp7} 任务跑；
 * 形态沿 SelfCheckV5Wp1..Wp6 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件与
 * 构建产物零接触；新钉判别力=R25 修订版守卫钉先红后绿变异自检·每主题 2-3 枚代表钉）。
 *
 * <p>本批主题面（WP7=速递站/排班表/挂单夹三 block+BE+注册面；公示栏缓建不建〔⑯〕；
 * 本件=Forge 线 WP7 81f4d14 同源移植+其首审 11 发现修复后形态——修法单源=
 * 综合判断书-WP7-R1-20261130.md，钉面按 T7 收紧设计落码，不复制缺陷形态）：
 * ①主题 1 注册面=ModBlocks/ModItems/ModBlockEntities/ModCreativeTabs 四管条目锚（含
 * T7(d) 注册名锚）；②主题 2 R19 骨架/注册面契约对拍钉（server-only 门盲区——blockstate
 * 失配 build 门拦不住，F-7966/F-7971 先例）：注册属性集（createBlockStateDefinition 源锚）
 * ×blockstate variants（资源 JSON 键集）交叉一致（variant_crosscheck：facing 4/4、
 * facing×has_order 8、属性名交叉共现+T7(c) facing→y 映射逐行锚+filled 模型存在臂）；
 * ③主题 3 V5 桥接缝=captureAtClip 路③直呼（T3 修后形态：捕获先于提交+护栏）+绑机链
 * （T6 chunk 级扫）+速递站 ticker（T7(a) 三元臂锚）；④主题 4 配置换形=GlobalConfig
 * takeout 8 键 define 各恰 1+BE 消费行（含 T7(e) fee 三键消费锚）；⑤主题 5 修复钉=
 * T1 双掉落单源化（钉CLIP-DROP-SINGLE）/T2 写口收紧+退袋（钉STATION-WRITE·NOLOSS）/
 * T4 NBT 判型族（钉STATION-NBT·BOARD-NBT·CLIP-NBT）；⑥主题 6 T8 lang 化（钉BOARD-MSG：
 * translatable+Component.literal 负臂+lang 双文件键面）；⑦主题 7 裁除面负向钉=
 * LEGACY-NEG（六裁除腿+T5 六串残留零回流）；⑧R2-fix 新六钉=STATION-PAY（F-8276/F-8277
 * 结算腿护栏双源）/USE-WIRE（F-8280b 交互装配腿+BE 换型）/ASSET-FULL（F-8280c 资产
 * 存在性）/LANG-SET（F-8280d lang 29 键键集等值）/CLIP-USE（F-8281 取回资格）/
 * CLIP-WRITE（F-8282 写口判据单源）。</p>
 *
 * <p>残余声明（RESIDUALS）：GUI/menu 面+BER 渲染面+network packet=呈现批缓建（block
 * 右键 GUI 腿裁除=shortcut 在码面）；WaiterPackTask 塞站腿（findNearbyStation 消费点）
 * =断点后续批（本批仅落 block 面，消费侧接线挂断点清单）；completeDelivery 收益直发面
 * （配送费结算给女仆主人，wiki 0.5.8⑧ 差异面，不经店账本三截断）=规格申报项归主会话；
 * blockstate/model 客户端解析=server-only 门盲区（runServer 不解析资源），真机核=WP8
 * （R19 教训面）；schedule_board 配方 M 键=maid_restaurant:order_menu 在前置 0.5.2 已
 * 退役（0.5.2 jar+反编译树双 grep 零命中）=0.3 同源死配方——<b>已删</b>（7cd13fd，
 * runServer ERROR 基线 3→2 复跑实证），配方恢复见该提交（F-8283 改述：完成的删除
 * 不入残余清单）；两阈值编辑视图（PrecookTargets 写口）与洗碗下限载体=D 档行为批/
 * 呈现批落位（本批排班表 BE 已按载体拆分裁除字段）；T1 修复后挂单夹创造破坏=零块
 * 本体掉落（内容 onRemove 弹+loot 表生存路径——fork10 形态对齐申报，非缺陷）。</p>
 *
 * <p>红变异逐钉命名（R25 修订版每主题 2-3 枚代表钉，R23 副本制；全谱累积复拍=R23 废止
 * 禁再起）——谱 M1..M26：M1 ModBlocks order_clip 行删=钉REG-BLOCKS 红；M2 ModItems
 * jiuhu 注册行删=钉REG-ITEMS 红；M3 ModBlockEntities order_clip builder 行删=钉REG-BES
 * 红；M4 ModCreativeTabs accept(SCHEDULE_BOARD) 行删=钉REG-TAB 红；M5 blockstates/
 * order_clip.json 副本删 has_order=true 四行=钉PROP-CLIP 红（R19 交叉对拍判别力·资源侧）；
 * M6 OrderClipBlock add(FACING, HAS_ORDER) 副本改 add(FACING)=钉PROP-CLIP 红（属性侧
 * 失配向，F-7966 同型）；M7 OrderClipBlockEntity captureAtClip 调用行删=钉CAPTURE-CLIP
 * 红；M8 ScheduleBoardBlock tryBindNearestMachine 调用行删=钉BEH-BIND 红；M9
 * JiuhuStationBlock getTicker 三元臂删=钉STATION-TICK 红（T7(a) M-new⑭ 同型）；M10
 * GlobalConfig maxUpgradeLevel define 行删=钉TAKEOUT-CFG 红；M11 OrderClipBlock 副本
 * 回填 onRemove 弹块行=钉CLIP-DROP-SINGLE 红（T1 回退面）；M12 loot json 副本删条目=
 * 钉CLIP-DROP-SINGLE 红（T1 资源腿）；M13 station BE 副本删 canPlaceItem 覆写=钉
 * STATION-WRITE 红（T2）；M14 副本 setItem 回写 items[slot]=stack=钉STATION-WRITE 红
 * （T2 纵深防御面）；M15 副本删退袋 popResource 行=钉STATION-NOLOSS 红（T2）；M16 clip
 * BE 副本捕获移回提交后（copy 提前）=钉CLIP-GUARD 红（T3 时序倒置回退面）；M17 副本删
 * catch 臂=钉CLIP-GUARD 红（T3 护栏面）；M18 OrderTranslator 副本 isOtcOrderPaper 撤
 * instanceof=钉OTC-TYPE 红（T3 判据单源面）；M19 station BE 副本 Prestige 回裸 getInt=
 * 钉STATION-NBT 红（T4）；M20 board BE 副本绑机坐标回裸 getInt=钉BOARD-NBT 红（T4）；
 * M21 clip BE 副本撤 TAG_ORDER 闸=钉CLIP-NBT 红（T4）；M22 board BE 副本回填
 * betweenClosed 扫描=钉BIND-SCAN 红（T6 回退面）；M23 lang 副本删 board.bound 键=
 * 钉BOARD-MSG 红（T8 资源腿）；M24 boardBlock 副本回填 Component.literal=钉BOARD-MSG
 * 红（T8 负臂）；M25 board BE 副本回填 bellEnabled 字段=钉LEGACY-NEG 红（T5 回退面）；
 * M26 build.gradle 副本删 check.dependsOn 行=钉GRADLE 红。WP6 面四枚（F-8272..8275
 * 清偿变异）=wp6 侧执行器另拍（本件零涉）。<b>R2-fix 续编 M-r1①..M-r5②</b>（判断书
 * NeoWP7-R1 §U3/§4，副本制先红后绿）：M-r1① station BE 副本离线臂换回 FakePlayerFactory
 * +giveCoins=钉STATION-PAY 红；M-r1② 副本 giveCoinsLongSafe 换回裸 giveCoins=钉
 * STATION-PAY 红；M-r1③ 副本差额补偿腿条件 given&lt;profit 翻成 given&gt;profit（条件
 * 翻转型）=STATION-PAY 差额 WARN 行锚红；M-r2① 副本 Prestige 闸回 TAG_ANY_NUMERIC=钉
 * STATION-NBT 红；M-r2② 副本删钳制 if 块=STATION-NBT 越界观测行红；M-r2③ 副本钳制
 * min/max 互换（条件翻转型）=Prestige 越界行锚红；M-r3① order_clip.json 副本
 * south y:180→90（互换型）=钉PROP-CLIP 归一化行锚红；M-r3② jiuhu_station.json 副本
 * west y:270→90（方向翻转型）=钉PROP-FACING 红；M-r3③ 副本注释化 JBE 退袋 popResource
 * 行=钉STATION-NOLOSS hasExactLine 红；M-r3④ 副本删 tryUpgrade 调用行=钉USE-WIRE 红；
 * M-r3⑤ 副本树删一枚纹理文件=钉ASSET-FULL 红；M-r4① 副本撤双手纸资格 if 块（恢复旧
 * 「只拦非订单物」）=钉CLIP-USE 红；M-r4② 副本资格行删 offhand 一腿（条件翻转型）=
 * 钉CLIP-USE 红；M-r5① 副本写口回填旧键存在判据=钉CLIP-WRITE 红；M-r5② 副本谓词
 * readFoodList 非空判翻转（条件翻转型）=钉CLIP-WRITE 红。</p>
 *
 * <p>钉数口径：REG-BLOCKS/REG-ITEMS/REG-BES/REG-TAB/PROP-CLIP/PROP-FACING/CAPTURE-CLIP/
 * CLIP-GUARD/OTC-TYPE/BEH-BIND/STATION-TICK/TAKEOUT-CFG/TAKEOUT-USE/CLIP-DROP-SINGLE/
 * STATION-WRITE/STATION-NOLOSS/STATION-NBT/BOARD-NBT/CLIP-NBT/BIND-SCAN/BOARD-MSG/
 * LEGACY-NEG/GRADLE+R2-fix 新六钉 STATION-PAY/USE-WIRE/ASSET-FULL/LANG-SET/CLIP-USE/
 * CLIP-WRITE=29 枚（检查点=check() 调用数 29，逐枚实数非宣称——R21①）。R2-fix 判别力
 * 收紧：行为行锚=hasExactLine 整行 trim 等值（注释化/行内改写即失配——F-8280a）；
 * y 映射=归一化整行锚 facing+has_order+model+y 四元组同串恰 1（互换任一即该串计数 0
 * ——取代「离散计数互不耦合」假绿，F-8279）；GRADLE=inputs.file 接线自锚第三子句
 * （删接线行→29 钉静默停摆即红，F-9173 同型）；lang=双文件 29 键键集等值（R21① 口径）。
 * 绿拍输出行「SelfCheckV5Wp7 GREEN: 0 项违规（N 项残余声明）」格式不动（下游对账依赖）。</p>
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

        RESIDUALS.add("GUI/menu 面+BER 渲染面+network packet=呈现批缓建（block 右键 GUI 腿裁除=shortcut 在码面）");
        RESIDUALS.add("WaiterPackTask 塞站腿（findNearbyStation 消费点）=断点后续批（本批仅落 block 面，消费侧接线挂断点清单）");
        RESIDUALS.add("completeDelivery 收益直发面（配送费结算给女仆主人，wiki 0.5.8⑧ 差异面，不经店账本三截断）=规格申报项归主会话裁决");
        RESIDUALS.add("blockstate/model 客户端解析=server-only 门盲区（runServer 不解析资源），真机核=WP8（R19 教训面）");
        RESIDUALS.add("两阈值编辑视图（PrecookTargets 写口）与洗碗下限载体=D 档行为批/呈现批落位（本批排班表 BE 已按载体拆分裁除字段）");
        RESIDUALS.add("T1 修复后挂单夹创造破坏=零块本体掉落（内容 onRemove 弹+loot 表生存路径——fork10 形态对齐申报，非缺陷）");

        // ---- 主题 1：注册面四管条目（静态注册清单+T7(d) 注册名锚） ----
        String modBlocks = read(srcRoot, "adapter/registry/ModBlocks.java");
        String modItems = read(srcRoot, "adapter/registry/ModItems.java");
        String modBEs = read(srcRoot, "adapter/registry/ModBlockEntities.java");
        String modTabs = read(srcRoot, "adapter/registry/ModCreativeTabs.java");
        String langZh = readResource(resRoot, "lang/zh_cn.json");
        String langEn = readResource(resRoot, "lang/en_us.json");
        check("钉REG-BLOCKS 三 block 注册条目失守（注册名锚三件各恰 1+注册行整行锚三件（注释化/改写即红——F-8280a）",
                hasExactLine(modBlocks, "public static final DeferredBlock<ScheduleBoardBlock> SCHEDULE_BOARD = BLOCKS.register(\"schedule_board\", ScheduleBoardBlock::new);")
                        && hasExactLine(modBlocks, "public static final DeferredBlock<JiuhuStationBlock> JIUHU_STATION = BLOCKS.register(\"jiuhu_station\", JiuhuStationBlock::new);")
                        && hasExactLine(modBlocks, "public static final DeferredBlock<OrderClipBlock> ORDER_CLIP = BLOCKS.register(\"order_clip\", OrderClipBlock::new);")
                        && count(modBlocks, "BLOCKS.register(\"jiuhu_station\", JiuhuStationBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"schedule_board\", ScheduleBoardBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"order_clip\", OrderClipBlock::new)") == 1);
        check("钉REG-ITEMS 三 BlockItem 注册条目失守（registerItem 名锚三件各恰 1+tooltip 键各恰 1+FORK_ORDER_PAPER 现存不受扰）",
                count(modItems, "ITEMS.registerItem(\"jiuhu_station\"") == 1
                        && count(modItems, "ITEMS.registerItem(\"schedule_board\"") == 1
                        && count(modItems, "ITEMS.registerItem(\"order_clip\"") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.jiuhu_station") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(modItems, "\"fork_order_paper\"") == 1);
        check("钉REG-BES 三 BE builder 条目失守（注册名锚三件各恰 1+Builder.of 三行各恰 1）",
                count(modBEs, "BLOCK_ENTITIES.register(\"schedule_board\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"jiuhu_station\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"order_clip\"") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(JiuhuStationBlockEntity::new") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(ScheduleBoardBlockEntity::new") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(OrderClipBlockEntity::new") == 1);
        check("钉REG-TAB 页签条目失守（注册名锚+icon 行+displayItems 三 accept 行整行锚各恰 1+FORK_ORDER_PAPER 不入页签=负臂+itemGroup lang 键双文件）",
                count(modTabs, "CREATIVE_TABS.register(\"maid_restaurant_business\"") == 1
                        && count(modTabs, ".icon(() -> new ItemStack(ModItems.JIUHU_STATION.get()))") == 1
                        && hasExactLine(modTabs, "output.accept(ModItems.JIUHU_STATION.get());")
                        && hasExactLine(modTabs, "output.accept(ModItems.SCHEDULE_BOARD.get());")
                        && hasExactLine(modTabs, "output.accept(ModItems.ORDER_CLIP.get());")
                        && !modTabs.contains("FORK_ORDER_PAPER")
                        && count(langZh, "itemGroup.maid_restaurant_business") == 1
                        && count(langEn, "itemGroup.maid_restaurant_business") == 1);

        // ---- 主题 2：R19 骨架/注册面契约对拍（variant_crosscheck——源属性集×资源 variant 集+T7(c) y 映射归一化整行锚） ----
        String clipBlock = read(srcRoot, "adapter/block/OrderClipBlock.java");
        String stationBlock = read(srcRoot, "adapter/block/JiuhuStationBlock.java");
        String boardBlock = read(srcRoot, "adapter/block/ScheduleBoardBlock.java");
        String clipBE = read(srcRoot, "adapter/block/OrderClipBlockEntity.java");
        String boardBE = read(srcRoot, "adapter/block/ScheduleBoardBlockEntity.java");
        String stationBE = read(srcRoot, "adapter/block/JiuhuStationBlockEntity.java");
        String clipBstate = readResource(resRoot, "blockstates/order_clip.json");
        String stationBstate = readResource(resRoot, "blockstates/jiuhu_station.json");
        String boardBstate = readResource(resRoot, "blockstates/schedule_board.json");
        String filledModel = readResource(resRoot, "models/block/order_clip_filled.json");
        String clipNorm = clipBstate.replace(" ", "");
        String stationNorm = stationBstate.replace(" ", "");
        String boardNorm = boardBstate.replace(" ", "");
        check("钉PROP-CLIP 挂单夹属性×variant 交叉对拍失守（源 add(FACING, HAS_ORDER) 恰 1/HAS_ORDER 定义串恰 1×资源 has_order=false/true 各恰 4+facing 四值各恰 2+filled 计 4+y 映射归一化整行锚八腿（facing+has_order+model+y 四元组同串恰 1——互换 y/换模型/改 facing 键任一即该串计数 0，F-8279 收紧）+filled 模型存在臂非空）",
                count(clipBlock, "builder.add(FACING, HAS_ORDER);") == 1
                        && count(clipBlock, "BooleanProperty.create(\"has_order\")") == 1
                        && count(clipBstate, "has_order=false") == 4
                        && count(clipBstate, "has_order=true") == 4
                        && count(clipBstate, "facing=north") == 2
                        && count(clipBstate, "facing=south") == 2
                        && count(clipBstate, "facing=east") == 2
                        && count(clipBstate, "facing=west") == 2
                        && count(clipBstate, "order_clip_filled") == 4
                        && count(clipNorm, "\"facing=north,has_order=false\":{\"model\":\"maid_restaurant_business:block/order_clip\"}") == 1
                        && count(clipNorm, "\"facing=north,has_order=true\":{\"model\":\"maid_restaurant_business:block/order_clip_filled\"}") == 1
                        && count(clipNorm, "\"facing=south,has_order=false\":{\"model\":\"maid_restaurant_business:block/order_clip\",\"y\":180}") == 1
                        && count(clipNorm, "\"facing=south,has_order=true\":{\"model\":\"maid_restaurant_business:block/order_clip_filled\",\"y\":180}") == 1
                        && count(clipNorm, "\"facing=east,has_order=false\":{\"model\":\"maid_restaurant_business:block/order_clip\",\"y\":90}") == 1
                        && count(clipNorm, "\"facing=east,has_order=true\":{\"model\":\"maid_restaurant_business:block/order_clip_filled\",\"y\":90}") == 1
                        && count(clipNorm, "\"facing=west,has_order=false\":{\"model\":\"maid_restaurant_business:block/order_clip\",\"y\":270}") == 1
                        && count(clipNorm, "\"facing=west,has_order=true\":{\"model\":\"maid_restaurant_business:block/order_clip_filled\",\"y\":270}") == 1
                        && !filledModel.isEmpty());
        check("钉PROP-FACING 速递站/排班表属性×variant 交叉对拍失守（源 add(FACING) 各恰 1×资源 facing 四值各恰 1+y 映射归一化整行锚各四腿（facing+model+y 同串恰 1——方向互换即红，F-8279 收紧））",
                count(stationBlock, "builder.add(FACING);") == 1
                        && count(boardBlock, "builder.add(FACING);") == 1
                        && count(stationBstate, "facing=north") == 1
                        && count(stationBstate, "facing=south") == 1
                        && count(stationBstate, "facing=east") == 1
                        && count(stationBstate, "facing=west") == 1
                        && count(stationNorm, "\"facing=north\":{\"model\":\"maid_restaurant_business:block/jiuhu_station\"}") == 1
                        && count(stationNorm, "\"facing=south\":{\"model\":\"maid_restaurant_business:block/jiuhu_station\",\"y\":180}") == 1
                        && count(stationNorm, "\"facing=east\":{\"model\":\"maid_restaurant_business:block/jiuhu_station\",\"y\":90}") == 1
                        && count(stationNorm, "\"facing=west\":{\"model\":\"maid_restaurant_business:block/jiuhu_station\",\"y\":270}") == 1
                        && count(boardBstate, "facing=north") == 1
                        && count(boardBstate, "facing=south") == 1
                        && count(boardBstate, "facing=east") == 1
                        && count(boardBstate, "facing=west") == 1
                        && count(boardNorm, "\"facing=north\":{\"model\":\"maid_restaurant_business:block/schedule_board\"}") == 1
                        && count(boardNorm, "\"facing=south\":{\"model\":\"maid_restaurant_business:block/schedule_board\",\"y\":180}") == 1
                        && count(boardNorm, "\"facing=east\":{\"model\":\"maid_restaurant_business:block/schedule_board\",\"y\":90}") == 1
                        && count(boardNorm, "\"facing=west\":{\"model\":\"maid_restaurant_business:block/schedule_board\",\"y\":270}") == 1);

        // ---- 主题 3：V5 桥接缝（捕获路③+护栏/绑机链/速递站 ticker——T3/T6/T7 修后形态） ----
        String translator = read(srcRoot, "adapter/compat/otc/OrderTranslator.java");
        check("钉CAPTURE-CLIP 捕获路③接线失守（storeOne 内 captureAtClip 直呼整行锚恰 1（注释化/改写即红）+序断言：调用在 storeOne 体内、takeOne 之前（T7(b) containment 收紧——移入 takeOne 即红））",
                hasExactLine(clipBE, "OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                > clipBE.indexOf("public boolean storeOne(")
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                < clipBE.indexOf("public ItemStack takeOne("));
        check("钉CLIP-GUARD 捕获护栏失守（catch 行+中止文案行整行锚（注释化护栏即红）+捕获先于状态提交序锚（order=copy 在 captureAtClip 之后——T3/F-9167 时序倒置回退即红））",
                hasExactLine(clipBE, "} catch (Throwable t) {")
                        && hasExactLine(clipBE, "LOGGER.error(\"[mrb] 挂单夹捕获链异常，存入中止（玩家纸未扣）\", t);")
                        && clipBE.indexOf("order = stack.copy();")
                                > clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);"));
        check("钉OTC-TYPE 类型判据单源失守（translator 内 instanceof OrderItem 全文件恰 1=单源定义+isOtcOrderPaper/isCapturablePaper 定义各恰 1+clipBlock isCapturablePaper 委托恰 1——R2-fix U5 写口收口后判据随委托链更新，回退即红）",
                count(translator, "instanceof OrderItem") == 1
                        && count(translator, "public static boolean isOtcOrderPaper(") == 1
                        && count(translator, "public static boolean isCapturablePaper(") == 1
                        && count(clipBlock, "OrderTranslator.isCapturablePaper(stack)") == 1);
        check("钉BEH-BIND 排班表绑机链失守（tryBind 行/instanceof 行/boundMachinePos 写行整行锚各恰 1+绑定成功 lang 键行恰 1）",
                hasExactLine(boardBlock, "if (board.tryBindNearestMachine(level)) {")
                        && hasExactLine(boardBE, "if (be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity) { // F-471：instanceof 稳定契约")
                        && hasExactLine(boardBE, "this.boundMachinePos = machinePos;")
                        && count(boardBlock, "message.business.board.bound") == 1);
        check("钉STATION-TICK 速递站计时链失守（getTicker 三元臂整行锚（T7(a)）/BE tick 定义行/结算调用行/5t 同步行整行锚各恰 1——注释化计时腿即红）",
                hasExactLine(stationBlock, "return level.isClientSide ? null : (lvl, pos, st, blockEntity) -> JiuhuStationBlockEntity.tick(lvl, pos, st, blockEntity);")
                        && hasExactLine(stationBE, "public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T blockEntity) {")
                        && hasExactLine(stationBE, "station.completeDelivery(i); // 内部已 setChanged()")
                        && hasExactLine(stationBE, "private static final long SYNC_INTERVAL = 5L;"));

        // ---- 主题 4：配置换形（TakeoutConfig→GlobalConfig takeout 节+T7(e) 消费锚） ----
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
        check("钉TAKEOUT-USE 速递站配置消费面失守（BE 侧 ConfigValue 按次读 8 键全锚（TAKEOUT_MAX_UPGRADE_LEVEL 三消费=tryUpgrade+R2-fix U2 load 越界钳制+钳制 WARN；含 T7(e) fee 三键各恰 1）+满级 lang 键行任一缺）",
                count(stationBE, "GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get()") == 3
                        && count(stationBE, "GlobalConfig.TAKEOUT_BASE_DELIVERY_SPEED.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_SPEED_PER_LEVEL.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_MIN_DELIVERY_SECONDS.get()") == 3
                        && count(stationBE, "GlobalConfig.TAKEOUT_MAX_DELIVERY_SECONDS.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_MIN_FEE.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_BASE_FEE.get()") == 1
                        && count(stationBE, "GlobalConfig.TAKEOUT_FEE_PER_LEVEL.get()") == 1
                        && count(stationBE, "message.business.jiuhu.max_level") == 1);

        // ---- 主题 5：修复钉（T1 双掉落单源/T2 写口+退袋/T4 NBT 判型族/T6 扫描面） ----
        String lootJson = readData(resRoot, "loot_table/blocks/order_clip.json");
        check("钉CLIP-DROP-SINGLE 挂单夹掉落单源失守（onRemove 弹块行=0（T1/F-9157 双掉落回退即红）+内容弹行整行锚恰 1（注释化即红）+loot 表 order_clip 条目恰 1+survives_explosion 条件恰 1）",
                count(clipBlock, "popResource(level, pos, new ItemStack(ModItems.ORDER_CLIP.get())") == 0
                        && hasExactLine(clipBlock, "Block.popResource(level, pos, content);")
                        && count(lootJson, "maid_restaurant_business:order_clip") == 1
                        && count(lootJson, "survives_explosion") == 1);
        check("钉STATION-WRITE 速递站写口失守（canPlaceItem 覆写整行锚恰 1（T2/F-9158 漏斗闸——删覆写/注释化即红）+setItem 写行=0（纵深防御回退即红））",
                hasExactLine(stationBE, "public boolean canPlaceItem(int slot, ItemStack stack) {")
                        && count(stationBE, "items[slot] = stack;") == 0);
        check("钉STATION-NOLOSS 无主退袋腿失守（popResource 行+退袋文案行整行锚各恰 1（注释化即红——M-r3③）+先弹后清序锚——T2/F-9158 静默清格回退即红）",
                hasExactLine(stationBE, "Block.popResource(level, this.worldPosition, stack);")
                        && hasExactLine(stationBE, "LOGGER.warn(\"酒狐速递站: 槽位 {} 的外卖袋无主人归属，收益 {} 未发放，外卖袋退回\", slot, profit);")
                        && stationBE.indexOf("Block.popResource(level, this.worldPosition, stack)")
                                < stationBE.indexOf("clearDeliverySlot(slot);"));
        check("钉STATION-NBT 速递站判型族失守（Prestige 精确 TAG_INT 闸行+UpgradeLevel 精确 TAG_INT 闸行整行锚各恰 1（R2-fix U2/F-8278——回 TAG_ANY_NUMERIC 即红，M-r2①）+Prestige 越界钳制观测行恰 1（删钳制即红，M-r2②③）+delivery_pos TAG_COMPOUND 外层闸恰 1+x/z TAG_INT 内层双判恰 1+load 尾重初始化臂恰 1）",
                hasExactLine(stationBE, "if (tag.contains(\"Prestige\", Tag.TAG_INT)) {")
                        && hasExactLine(stationBE, "if (tag.contains(TAG_UPGRADE_LEVEL, Tag.TAG_INT)) {")
                        && hasExactLine(stationBE, "LOGGER.warn(\"酒狐速递站: 外卖袋 Prestige 越界（钳制 0..10000）：{}（slot={}）\", profit, slot);")
                        && hasExactLine(stationBE, "profit = Math.max(0, Math.min(10000, profit));")
                        && count(stationBE, "tag.contains(\"Prestige\", Tag.TAG_ANY_NUMERIC)") == 0
                        && count(stationBE, "delivery_pos\", Tag.TAG_COMPOUND") == 1
                        && count(stationBE, "posTag.contains(\"x\", Tag.TAG_INT) && posTag.contains(\"z\", Tag.TAG_INT)") == 1
                        && count(stationBE, "initDelivery(i, items[i], machinePositions[i]);") == 1);
        check("钉BOARD-NBT 排班表绑机坐标判型失守（TAG_INT 三连闸行整行锚各恰 1（跨行闸逐行锚——R2-fix hasExactLine 收紧）+幽灵绑定 WARN 恰 1——T4/F-9160 回退即红）",
                hasExactLine(boardBE, "if (tag.contains(TAG_MACHINE_X, Tag.TAG_INT)")
                        && hasExactLine(boardBE, "&& tag.contains(TAG_MACHINE_Y, Tag.TAG_INT)")
                        && hasExactLine(boardBE, "&& tag.contains(TAG_MACHINE_Z, Tag.TAG_INT)) {")
                        && count(boardBE, "幽灵绑定") == 1);
        check("钉CLIP-NBT 挂单夹订单判型失守（TAG_ORDER TAG_COMPOUND 闸行整行锚恰 1（注释化即红）——T4/F-9160 回退即红）",
                hasExactLine(clipBE, "if (tag.contains(TAG_ORDER, Tag.TAG_COMPOUND)) {"));
        check("钉BIND-SCAN 绑机扫描形态失守（betweenClosed=0（T6/F-9162 嵌套全扫回流即红）+getBlockEntities 走查≥1+getChunkNow 恰 1+isMachineBoundByOtherBoard=0）",
                count(boardBE, "betweenClosed") == 0
                        && count(boardBE, "getBlockEntities()") >= 1
                        && count(boardBE, "getChunkNow") == 1
                        && count(boardBE, "isMachineBoundByOtherBoard") == 0);

        // ---- 主题 5'（R2-fix）：U1 结算腿护栏双源+U4/U5 判据单源+交互装配腿 ----
        check("钉STATION-PAY 结算腿护栏双源失守（giveCoinsLongSafe(online, profit) 恰 1（裸 giveCoins 回归即红，M-r1②）+PlayerRefunds refund 双臂恰 2（离线挂账+差额补偿腿——删任一臂即红，M-r1①）+FakePlayerFactory=0（假人腿回流即红）+离线挂账 INFO 行+差额 WARN 行整行锚各恰 1（观测面本体锚——条件翻转 M-r1③ 即红））",
                count(stationBE, "giveCoinsLongSafe(online, profit)") == 1
                        && count(stationBE, "PlayerRefunds.get(level.getServer()).refund(") == 2
                        && count(stationBE, "FakePlayerFactory") == 0
                        && hasExactLine(stationBE, "LOGGER.info(\"酒狐速递站: 主人 {} 离线，配送费 {} 挂待领台账（登录自动到账）\", owner, profit);")
                        && hasExactLine(stationBE, "LOGGER.warn(\"酒狐速递站: 在线主人发放差额挂待领台账：owner={} 应发={} 实发={}\", owner, profit, given);")
                        && hasExactLine(stationBE, "if (given < profit) {"));
        check("钉USE-WIRE 交互装配腿失守（tryUpgrade 调用行/storeOne 调用行/takeOne 调用行/bindInteraction 双口/newBlockEntity 三换型行整行锚各恰 1——删腿/换型即红（F-8280b：三 newBlockEntity 删腿有编译门承接，换型不触发编译门=锚增量面））",
                hasExactLine(stationBlock, "station.tryUpgrade(player, hand);")
                        && hasExactLine(clipBlock, "if (clip.storeOne(stack.copyWithCount(1))) {")
                        && hasExactLine(clipBlock, "ItemStack taken = clip.takeOne();")
                        && hasExactLine(boardBlock, "return switch (bindInteraction(level, pos, player)) {")
                        && hasExactLine(boardBlock, "return bindInteraction(level, pos, player);")
                        && hasExactLine(clipBlock, "return new OrderClipBlockEntity(pos, state);")
                        && hasExactLine(stationBlock, "return new JiuhuStationBlockEntity(pos, state);")
                        && hasExactLine(boardBlock, "return new ScheduleBoardBlockEntity(pos, state);")
                        && count(boardBlock, "bindInteraction(level, pos, player)") == 2);
        check("钉CLIP-USE 取回资格判据失守（主手纸资格行+offhand 资格判据恰 1（R2-fix U4/F-8281——撤资格块 M-r4①/删 offhand 腿 M-r4② 即红）+takeOne 调用行恰 1（与钉USE-WIRE 交叉双保险））",
                count(clipBlock, "isOrderItem(player.getOffhandItem())") == 1
                        && count(clipBlock, "if (isOrderItem(held) || isOrderItem(player.getOffhandItem())) {") == 1
                        && count(clipBlock, "clip.takeOne(") == 1);
        check("钉CLIP-WRITE 写口判据单源失守（translator isCapturablePaper 定义恰 1+谓词 readFoodList 非空判恰 1（表达式复制回写口即计数漂移——M-r5② 翻转即语义位失守）+clipBlock 委托恰 1+写口旧键存在判据=0（M-r5① 回流即红））",
                count(translator, "public static boolean isCapturablePaper(") == 1
                        && count(translator, "!readFoodList(nbt).isEmpty()") == 1
                        && count(clipBlock, "OrderTranslator.isCapturablePaper(stack)") == 1
                        && count(clipBlock, "tag.contains(\"FoodList\")") == 0);

        // ---- 主题 5''（R2-fix）：资产面+lang 键集（F-8280c/d） ----
        String[] blockModelNames = {"jiuhu_station", "order_clip", "order_clip_filled", "schedule_board"};
        String[] itemModelNames = {"jiuhu_station", "order_clip", "schedule_board"};
        String[] textureNames = {"jiuhu_station_back", "jiuhu_station_bottom", "jiuhu_station_front",
                "jiuhu_station_side", "jiuhu_station_top", "order_clip_cap", "order_clip_clip",
                "order_clip_paper", "sakefox_station", "schedule_board"};
        boolean assetsOk = !readResource(resRoot, "models/block/jiuhu_station.json").isEmpty()
                && !readResource(resRoot, "models/block/order_clip.json").isEmpty()
                && !readResource(resRoot, "models/block/order_clip_filled.json").isEmpty()
                && !readResource(resRoot, "models/block/schedule_board.json").isEmpty()
                && !readResource(resRoot, "models/item/jiuhu_station.json").isEmpty()
                && !readResource(resRoot, "models/item/order_clip.json").isEmpty()
                && !readResource(resRoot, "models/item/schedule_board.json").isEmpty();
        for (String t : textureNames) {
            if (!Files.exists(resRoot.resolve("assets/maid_restaurant_business/textures/block/" + t + ".png"))) {
                assetsOk = false;
            }
        }
        check("钉ASSET-FULL 资产面失守（7 模型（block 4+item 3）readResource 非空+10 纹理逐枚 Files.exists——文件删/改名即红（F-8280c；模型→纹理引用闭包=y 映射锚含模型名已覆盖，不重复断言））", assetsOk);
        String[] langKeys = {
                "item.maid_restaurant_business.fork_order_paper",
                "gui.maid_restaurant_business.collect_bar",
                "gui.maid_restaurant_business.collect_bar_loading",
                "message.business.order.placed",
                "message.business.order.not_enough_money",
                "message.business.order.machine_full",
                "message.business.order.package_invalid",
                "message.business.order.price_fail",
                "message.business.order.unpacked",
                "message.business.order.refunded",
                "message.business.order.dim_mismatch",
                "message.business.order.package_corrupt",
                "message.business.order.machine_unreachable",
                "message.business.collect.not_owner",
                "message.business.collect.no_balance",
                "message.business.collect.collect_failed",
                "message.business.collect.collected",
                "block.maid_restaurant_business.jiuhu_station",
                "block.maid_restaurant_business.schedule_board",
                "block.maid_restaurant_business.order_clip",
                "itemGroup.maid_restaurant_business",
                "tooltips.maid_restaurant_business.shift_hint",
                "tooltips.maid_restaurant_business.jiuhu_station",
                "tooltips.maid_restaurant_business.schedule_board",
                "tooltips.maid_restaurant_business.order_clip",
                "message.business.jiuhu.max_level",
                "message.business.jiuhu.upgraded",
                "message.business.board.bound",
                "message.business.board.bind_fail"
        };
        boolean langOk = langKeys.length == 29;
        for (String k : langKeys) {
            if (count(langZh, "\"" + k + "\"") != 1 || count(langEn, "\"" + k + "\"") != 1) {
                langOk = false;
            }
        }
        check("钉LANG-SET lang 双文件 29 键键集等值失守（29 键×zh/en 各恰 1——键缺失/改名/漂移即红；加键必须过本钉。键数=29 实数非宣称（F-8280d；R21① 口径=键集在位，不写语义等值））", langOk);

        // ---- 主题 6：T8 lang 化（钉BOARD-MSG——文案承诺与行为对齐） ----
        check("钉BOARD-MSG 绑机消息失守（boardBlock bound/bind_fail lang 键各恰 1+Component.literal=0（硬编码中文回归即红——T8/F-9165）+lang 双文件 board 两键+tooltip 三键各恰 1）",
                count(boardBlock, "message.business.board.bound") == 1
                        && count(boardBlock, "message.business.board.bind_fail") == 1
                        && count(boardBlock, "Component.literal") == 0
                        && count(langZh, "message.business.board.bound") == 1
                        && count(langZh, "message.business.board.bind_fail") == 1
                        && count(langEn, "message.business.board.bound") == 1
                        && count(langEn, "message.business.board.bind_fail") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(langZh, "tooltips.maid_restaurant_business.jiuhu_station") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(langEn, "tooltips.maid_restaurant_business.jiuhu_station") == 1);

        // ---- 主题 7：V4.1 裁除腿+T5 裁除残留零回流（负向钉——T5 六串+六裁除腿） ----
        String clipBlockAll = clipBlock + clipBE + stationBlock + stationBE + boardBlock + boardBE;
        check("钉LEGACY-NEG V4.1 裁除腿零回流（OrderExpiryScheduler/反射 CoinUtils Class.forName/MenuProvider 面/MaidPayout/RestockBridge/ActivationCache 六串+T5 裁除残留 workSchedule/WorkSchedule/bellEnabled/getScheduleName/SCHEDULE_DAY/SCHEDULE_CLOSED 六串——六 block/BE 文件全零命中，回流即红；实然范围非全源=CollectBarBridge S2C 反射桥/注册名 SCHEDULE_BOARD 撞车面已排除）",
                !clipBlockAll.contains("OrderExpiryScheduler")
                        && !clipBlockAll.contains("Class.forName")
                        && !clipBlockAll.contains("MenuProvider")
                        && !clipBlockAll.contains("MaidPayout")
                        && !clipBlockAll.contains("RestockBridge")
                        && !clipBlockAll.contains("ActivationCache")
                        && !clipBlockAll.contains("workSchedule")
                        && !clipBlockAll.contains("WorkSchedule")
                        && !clipBlockAll.contains("bellEnabled")
                        && !clipBlockAll.contains("getScheduleName")
                        && !clipBlockAll.contains("SCHEDULE_DAY")
                        && !clipBlockAll.contains("SCHEDULE_CLOSED"));

        // ---- 接线钉 ----
        check("钉GRADLE 接线面失守（check.dependsOn 行/任务块注册行各恰 1+inputs.file build.gradle 自引用恰 1 且序在 selfCheckV5Wp7 任务块内（第三子句=接线自锚——删 inputs.file 行→本钉停摆即红，F-9173 同型；Forge 四子句同源参照））",
                count(buildGradle, "check.dependsOn 'selfCheckV5Wp7'") == 1
                        && count(buildGradle, "tasks.register('selfCheckV5Wp7'") == 1
                        && count(buildGradle, "inputs.file \"$rootDir/build.gradle\"") == 1
                        && buildGradle.indexOf("inputs.file \"$rootDir/build.gradle\"")
                                > buildGradle.indexOf("tasks.register('selfCheckV5Wp7'")
                        && buildGradle.indexOf("inputs.file \"$rootDir/build.gradle\"")
                                < buildGradle.indexOf("check.dependsOn 'selfCheckV5Wp7'"));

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

    private static int count(String text, String needle) {
        int n = 0;
        int idx = 0;
        while ((idx = text.indexOf(needle, idx)) >= 0) {
            n++;
            idx += needle.length();
        }
        return n;
    }

    /** Wp6 pinLine 形态移植（布尔变体）：split 逐行 trim 等值——注释化/缩进漂移/行内改写即失配（F-8280a）。 */
    private static boolean hasExactLine(String body, String line) {
        for (String raw : body.split("\\r?\\n")) {
            if (raw.trim().equals(line)) {
                return true;
            }
        }
        return false;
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

    /** 数据包读取（loot table 面——相对 data/maid_restaurant_business/ 资源根；1.21.1 目录单数形）。 */
    private static String readData(Path resRoot, String relative) throws IOException {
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
