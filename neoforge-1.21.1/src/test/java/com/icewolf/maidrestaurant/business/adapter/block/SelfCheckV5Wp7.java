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
 * LEGACY-NEG（六裁除腿+T5 六串残留零回流）。</p>
 *
 * <p>残余声明（RESIDUALS）：速递站/挂单夹 GUI 与 BER 渲染面=呈现批缓建（两 Block 无
 * openMenu 腿在案）；排班表 GUI/menu/network 已由 WP10 主题④恢复（openMenu 腿+Menu/
 * Screen 在位+network playToServer 注册在役）；〔判断书-R1 T4 随批订正：WaiterPackTask 塞站腿
 * （findNearbyStation 消费点）=真机清偿批 F-9259 ②线已接线且圆心=绑店机位店界语义完整
 * （判断书-R1 T4/[5] 修复），消费面钉=SelfCheckV5Wp6 PIN-DELIVERY-FACE——原「断点后续批」
 * 句自残余清单移除〕；completeDelivery 收益直发面
 * （配送费结算给女仆主人，wiki 0.5.8⑧ 差异面，不经店账本三截断）=规格申报项归主会话；
 * blockstate/model 客户端解析=server-only 门盲区（runServer 不解析资源），真机核=WP8
 * （R19 教训面）；schedule_board 配方已按 2026-12-06 用户裁补回（新建 recipe/
 * schedule_board.json=0.3.12 结构照搬、中心物换 maid_restaurant:cooking_guide——57ce019
 * 旧版中心物 order_menu 前置已退役不可取回，7cd13fd 删除动机保持），非残余勿再重开；
 * 两阈值编辑视图（PrecookTargets 写口）=D 档行为批/呈现批落位（rg 仅 domain/registry
 * 三文件、无 GUI 消费点）；洗碗下限编辑视图与载体已落（批 A：阈值行在屏、载体=打单机
 * 附件 ShopRules、写=TYPE_MIN_PLATES）；T1 修复后挂单夹创造破坏=零块本体掉落（内容 onRemove 弹+
 * loot 表生存路径——fork10 形态对齐申报，非缺陷）。</p>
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
 * 清偿变异）=wp6 侧执行器另拍（本件零涉）。</p>
 *
 * <p>钉数口径：REG-BLOCKS/REG-ITEMS/REG-BES/REG-TAB/PROP-CLIP/PROP-FACING/CAPTURE-CLIP/
 * CLIP-GUARD/OTC-TYPE/BEH-BIND/STATION-TICK/TAKEOUT-CFG/TAKEOUT-USE/CLIP-DROP-SINGLE/
 * STATION-WRITE/STATION-NOLOSS/STATION-NBT/BOARD-NBT/CLIP-NBT/BIND-SCAN/BOARD-MSG/
 * LEGACY-NEG/GRADLE=23 枚（检查点=check() 调用数 23，逐枚实数非宣称——R21①）。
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

        RESIDUALS.add("速递站/挂单夹 GUI 与 BER 渲染面=呈现批缓建（两 Block 无 openMenu 腿在案）；排班表 GUI/menu/network 已由 WP10 主题④恢复（openMenu 腿+Menu/Screen 在位+network playToServer 注册在役）");
        // 判断书-R1 T4 随批订正：原「WaiterPackTask 塞站腿=断点后续批」残留句移除——真机清偿批
        // F-9259 ②线已接线（DELIVER_STATION 腿）+圆心=绑店机位语义完整，消费面钉=Wp6 PIN-DELIVERY-FACE
        RESIDUALS.add("completeDelivery 收益直发面（配送费结算给女仆主人，wiki 0.5.8⑧ 差异面，不经店账本三截断）=规格申报项归主会话裁决");
        RESIDUALS.add("blockstate/model 客户端解析=server-only 门盲区（runServer 不解析资源），真机核=WP8（R19 教训面）");
        RESIDUALS.add("schedule_board 配方已按 2026-12-06 用户裁补回（新建 recipe/schedule_board.json=0.3.12 结构照搬、中心物换 maid_restaurant:cooking_guide——57ce019 旧版中心物 order_menu 前置已退役不可取回，7cd13fd 删除动机保持），非残余勿再重开");
        RESIDUALS.add("两阈值编辑视图（PrecookTargets 写口）=D 档行为批/呈现批落位（rg 仅 domain/registry 三文件、无 GUI 消费点）；洗碗下限编辑视图与载体已落（批 A：阈值行在屏、载体=打单机附件 ShopRules、写=TYPE_MIN_PLATES）");
        RESIDUALS.add("T1 修复后挂单夹创造破坏=零块本体掉落（内容 onRemove 弹+loot 表生存路径——fork10 形态对齐申报，非缺陷）");

        // ---- 主题 1：注册面四管条目（静态注册清单+T7(d) 注册名锚） ----
        String modBlocks = read(srcRoot, "adapter/registry/ModBlocks.java");
        String modItems = read(srcRoot, "adapter/registry/ModItems.java");
        String modBEs = read(srcRoot, "adapter/registry/ModBlockEntities.java");
        String modTabs = read(srcRoot, "adapter/registry/ModCreativeTabs.java");
        String langZh = readResource(resRoot, "lang/zh_cn.json");
        String langEn = readResource(resRoot, "lang/en_us.json");
        check("钉REG-BLOCKS 三 block 注册条目失守（jiuhu_station/schedule_board/order_clip 注册名锚各恰 1——条目删/改名变异面）",
                count(modBlocks, "BLOCKS.register(\"jiuhu_station\", JiuhuStationBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"schedule_board\", ScheduleBoardBlock::new)") == 1
                        && count(modBlocks, "BLOCKS.register(\"order_clip\", OrderClipBlock::new)") == 1);
        check("钉REG-ITEMS 三 BlockItem 注册条目失守（registerItem 名锚三件各恰 1+tooltip 键各恰 1+fork_order_paper 退役面零回流〔WP10 B 方案〕）",
                count(modItems, "ITEMS.registerItem(\"jiuhu_station\"") == 1
                        && count(modItems, "ITEMS.registerItem(\"schedule_board\"") == 1
                        && count(modItems, "ITEMS.registerItem(\"order_clip\"") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.jiuhu_station") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.schedule_board") == 1
                        && count(modItems, "tooltips.maid_restaurant_business.order_clip") == 1
                        && count(modItems, "ITEMS.registerItem(\"fork_order_paper\"") == 0);
        check("钉REG-BES 三 BE builder 条目失守（注册名锚三件各恰 1+Builder.of 三行各恰 1）",
                count(modBEs, "BLOCK_ENTITIES.register(\"schedule_board\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"jiuhu_station\"") == 1
                        && count(modBEs, "BLOCK_ENTITIES.register(\"order_clip\"") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(JiuhuStationBlockEntity::new") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(ScheduleBoardBlockEntity::new") == 1
                        && count(modBEs, "BlockEntityType.Builder.of(OrderClipBlockEntity::new") == 1);
        check("钉REG-TAB 页签条目失守（注册名锚+icon=JIHU_STATION 行+displayItems 三 accept 行各恰 1+FORK_ORDER_PAPER 不入页签=负臂+itemGroup lang 键双文件）",
                count(modTabs, "CREATIVE_TABS.register(\"maid_restaurant_business\"") == 1
                        && count(modTabs, ".icon(() -> new ItemStack(ModItems.JIUHU_STATION.get()))") == 1
                        && count(modTabs, "output.accept(ModItems.JIUHU_STATION.get());") == 1
                        && count(modTabs, "output.accept(ModItems.SCHEDULE_BOARD.get());") == 1
                        && count(modTabs, "output.accept(ModItems.ORDER_CLIP.get());") == 1
                        && !modTabs.contains("FORK_ORDER_PAPER")
                        && count(langZh, "itemGroup.maid_restaurant_business") == 1
                        && count(langEn, "itemGroup.maid_restaurant_business") == 1);

        // ---- 主题 2：R19 骨架/注册面契约对拍（variant_crosscheck——源属性集×资源 variant 集+T7(c) y 映射逐行） ----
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
        check("钉PROP-CLIP 挂单夹属性×variant 交叉对拍失守（源 add(FACING, HAS_ORDER) 恰 1/HAS_ORDER 定义串恰 1×资源 has_order=false/true 各恰 4+facing 四值各恰 2+y 映射六腿（T7(c)：south=180/east=90/west=270 各含 empty+filled 两行——y/facing 为独立计数，互换腿不覆盖（登记不修=钉制度全砍 2026-11-30）；真机核=WP8）+filled 模型存在臂非空——属性集与 variants 键集失配（F-7966 同型）必红；server-only 门盲区=R19 钉先行）",
                count(clipBlock, "builder.add(FACING, HAS_ORDER);") == 1
                        && count(clipBlock, "BooleanProperty.create(\"has_order\")") == 1
                        && count(clipBstate, "has_order=false") == 4
                        && count(clipBstate, "has_order=true") == 4
                        && count(clipBstate, "facing=north") == 2
                        && count(clipBstate, "facing=south") == 2
                        && count(clipBstate, "facing=east") == 2
                        && count(clipBstate, "facing=west") == 2
                        && count(clipBstate, "order_clip_filled") == 4
                        && count(clipBstate, "order_clip_filled\", \"y\": 180") == 1
                        && count(clipBstate, "order_clip_filled\", \"y\": 90") == 1
                        && count(clipBstate, "order_clip_filled\", \"y\": 270") == 1
                        && count(clipBstate, "block/order_clip\", \"y\": 180") == 1
                        && count(clipBstate, "block/order_clip\", \"y\": 90") == 1
                        && count(clipBstate, "block/order_clip\", \"y\": 270") == 1
                        && !filledModel.isEmpty());
        check("钉PROP-FACING 速递站/排班表属性×variant 交叉对拍失守（源 add(FACING) 各恰 1×资源 facing 四值各恰 1+y 映射独立计数（互换腿不覆盖——登记不修；north 无 y/south=180/east=90/west=270——T7(c)））",
                count(stationBlock, "builder.add(FACING);") == 1
                        && count(boardBlock, "builder.add(FACING);") == 1
                        && count(stationBstate, "facing=north") == 1
                        && count(stationBstate, "facing=south") == 1
                        && count(stationBstate, "facing=east") == 1
                        && count(stationBstate, "facing=west") == 1
                        && count(stationBstate, "jiuhu_station\" }") == 1
                        && count(stationBstate, "jiuhu_station\", \"y\": 180") == 1
                        && count(stationBstate, "jiuhu_station\", \"y\": 90") == 1
                        && count(stationBstate, "jiuhu_station\", \"y\": 270") == 1
                        && count(boardBstate, "facing=north") == 1
                        && count(boardBstate, "facing=south") == 1
                        && count(boardBstate, "facing=east") == 1
                        && count(boardBstate, "facing=west") == 1
                        && count(boardBstate, "schedule_board\" }") == 1
                        && count(boardBstate, "schedule_board\", \"y\": 180") == 1
                        && count(boardBstate, "schedule_board\", \"y\": 90") == 1
                        && count(boardBstate, "schedule_board\", \"y\": 270") == 1);

        // ---- 主题 3：V5 桥接缝（捕获路③+护栏/绑机链/速递站 ticker——T3/T6/T7 修后形态） ----
        String translator = read(srcRoot, "adapter/compat/otc/OrderTranslator.java");
        check("钉CAPTURE-CLIP 捕获路③接线失守（storeOne 内 captureAtClip 直呼行恰 1+序断言：调用在 storeOne 体内、takeOne 之前（T7(b) containment 收紧——移入 takeOne 即红））",
                count(clipBE, "OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);") == 1
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                > clipBE.indexOf("public boolean storeOne(")
                        && clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);")
                                < clipBE.indexOf("public ItemStack takeOne("));
        check("钉CLIP-GUARD 捕获护栏失守（catch(Throwable)+中止文案整行锚+捕获先于状态提交序锚（order=copy 在 captureAtClip 之后——T3/F-9167 时序倒置回退即红））",
                count(clipBE, "catch (Throwable t)") == 1
                        && count(clipBE, "挂单夹捕获链异常，存入中止（玩家纸未扣）") == 1
                        && clipBE.indexOf("order = stack.copy();")
                                > clipBE.indexOf("OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);"));
        check("钉OTC-TYPE 类型判据单源失守（translator 内 instanceof OrderItem 全文件恰 1=单源定义+clipBlock isOtcOrderPaper 委托恰 1——T3/F-9166 双源漂移回退即红）",
                count(translator, "instanceof OrderItem") == 1
                        && count(translator, "public static boolean isOtcOrderPaper(") == 1
                        && count(clipBlock, "OrderTranslator.isOtcOrderPaper(stack)") == 1);
        check("钉BEH-BIND 排班表绑机链失守（tryBindNearestMachine 调用行/OTC 打单机 instanceof 行/绑定成功 lang 键行（T8 换锚）/绑机写行各恰 1）",
                count(boardBlock, "board.tryBindNearestMachine(level, player)") == 1
                        && count(boardBE, "be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity") == 1
                        && count(boardBlock, "message.business.board.bound") == 1
                        && count(boardBE, "this.boundMachinePos = machinePos;") == 1);
        check("钉STATION-TICK 速递站计时链失守（Block getTicker 服务端三元臂行（T7(a)）/BE static tick 行/结算调用行/5t 同步行各恰 1）",
                count(stationBlock, "level.isClientSide ? null :") == 1
                        && count(stationBlock, "JiuhuStationBlockEntity.tick(lvl, pos, st, blockEntity)") == 1
                        && count(stationBE, "public static <T extends BlockEntity> void tick(") == 1
                        && count(stationBE, "station.completeDelivery(i);") == 1
                        && count(stationBE, "private static final long SYNC_INTERVAL = 5L;") == 1);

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
        check("钉TAKEOUT-USE 速递站配置消费面失守（BE 侧 ConfigValue 按次读 8 键全锚（含 T7(e) fee 三键各恰 1）+满级 lang 键行任一缺）",
                count(stationBE, "GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get()") == 2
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
        check("钉CLIP-DROP-SINGLE 挂单夹掉落单源失守（onRemove 弹块行=0（T1/F-9157 双掉落回退即红）+内容弹行恰 1+loot 表 order_clip 条目恰 1+survives_explosion 条件恰 1）",
                count(clipBlock, "popResource(level, pos, new ItemStack(ModItems.ORDER_CLIP.get())") == 0
                        && count(clipBlock, "Block.popResource(level, pos, content)") == 1
                        && count(lootJson, "maid_restaurant_business:order_clip") == 1
                        && count(lootJson, "survives_explosion") == 1);
        check("钉STATION-WRITE 速递站写口失守（canPlaceItem 覆写恰 1（T2/F-9158 漏斗闸——删覆写即红）+setItem 写行=0（纵深防御回退即红））",
                count(stationBE, "public boolean canPlaceItem(int slot, ItemStack stack)") == 1
                        && count(stationBE, "items[slot] = stack;") == 0);
        check("钉STATION-NOLOSS 无主退袋腿失守（退袋 popResource 恰 2+退袋文案恰 2+先弹后清序锚——T2/F-9158 静默清格回退即红；恰 1→恰 2=F-8294 补 server 不可达臂随批对齐〔两退袋臂同形 R26〕，WP4p-fix）",
                count(stationBE, "Block.popResource(level, this.worldPosition, stack)") == 2
                        && count(stationBE, "外卖袋退回") == 2
                        && stationBE.indexOf("Block.popResource(level, this.worldPosition, stack)")
                                < stationBE.indexOf("clearDeliverySlot(slot);"));
        check("钉STATION-NBT 速递站判型族失守（Prestige 精确 TAG_INT 闸恰 1+delivery_pos TAG_COMPOUND 外层闸恰 1+x/z TAG_INT 内层双判恰 1+load 尾重初始化臂恰 1——T4/F-9159+F-9160+F-8278 回退即红）",
                count(stationBE, "tag.contains(\"Prestige\", Tag.TAG_INT)") == 1
                        && count(stationBE, "delivery_pos\", Tag.TAG_COMPOUND") == 1
                        && count(stationBE, "posTag.contains(\"x\", Tag.TAG_INT) && posTag.contains(\"z\", Tag.TAG_INT)") == 1
                        && count(stationBE, "initDelivery(i, items[i], machinePositions[i]);") == 1);
        check("钉BOARD-NBT 排班表绑机坐标判型失守（TAG_INT 三连闸各恰 1+幽灵绑定 WARN 恰 1——T4/F-9160 回退即红）",
                count(boardBE, "contains(TAG_MACHINE_X, Tag.TAG_INT)") == 1
                        && count(boardBE, "contains(TAG_MACHINE_Y, Tag.TAG_INT)") == 1
                        && count(boardBE, "contains(TAG_MACHINE_Z, Tag.TAG_INT)") == 1
                        && count(boardBE, "幽灵绑定") == 1);
        check("钉CLIP-NBT 挂单夹订单判型失守（TAG_ORDER TAG_COMPOUND 闸恰 1——T4/F-9160 回退即红）",
                count(clipBE, "TAG_ORDER, Tag.TAG_COMPOUND") == 1);
        check("钉BIND-SCAN 绑机扫描形态失守（betweenClosed=0（T6/F-9162 嵌套全扫回流即红）+getBlockEntities 走查≥1+getChunkNow 恰 2（WP11 分线闸家族 getNearbyScheduleBoard 第二处=forge 同族直迁，机械重锚）+isMachineBoundByOtherBoard=0）",
                count(boardBE, "betweenClosed") == 0
                        && count(boardBE, "getBlockEntities()") >= 1
                        && count(boardBE, "getChunkNow") == 2
                        && count(boardBE, "isMachineBoundByOtherBoard") == 0);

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

        // ---- 主题 7：V4.1 裁除腿+T5 裁除残留零回流（WP10 主题④排班表恢复重锚：时段排班六串与
        // MenuProvider/Class.forName 在排班表两文件=恢复合法面〔用户裁「0.3.x UI+功能抽回」〕——
        // 负臂收窄=四裁除腿六文件全零+其余七串 clip·station 四文件全零+恢复面正向两锚） ----
        String clipBlockAll = clipBlock + clipBE + stationBlock + stationBE;
        String boardAll = boardBlock + boardBE;
        check("钉LEGACY-NEG V4.1 裁除腿零回流（WP10 重锚版——OrderExpiryScheduler/MaidPayout/RestockBridge/ActivationCache 四串六文件全零+Class.forName/MenuProvider/T5 六串 clip·station 四文件全零〔排班表两文件=主题④恢复合法面：GUI 供给/时段机反射/时段数据〕，回流即红）",
                !clipBlockAll.contains("OrderExpiryScheduler")
                        && !clipBlockAll.contains("Class.forName")
                        && !clipBlockAll.contains("MenuProvider")
                        && !clipBlockAll.contains("MaidPayout")
                        && !clipBlockAll.contains("RestockBridge")
                        && !clipBlockAll.contains("ActivationCache")
                        && !(boardBlock + boardBE).contains("OrderExpiryScheduler")
                        && !(boardBlock + boardBE).contains("MaidPayout")
                        && !(boardBlock + boardBE).contains("RestockBridge")
                        && !(boardBlock + boardBE).contains("ActivationCache")
                        && !clipBlockAll.contains("workSchedule")
                        && !clipBlockAll.contains("WorkSchedule")
                        && !clipBlockAll.contains("bellEnabled")
                        && !clipBlockAll.contains("getScheduleName")
                        && !clipBlockAll.contains("SCHEDULE_DAY")
                        && !clipBlockAll.contains("SCHEDULE_CLOSED")
                        && boardAll.contains("checkAndUpdateMachineState")
                        && boardAll.contains("getMenuProvider"));

        // ---- 接线钉 ----
        check("钉GRADLE 接线面失守（check.dependsOn 行/任务块注册行任一缺——WP1 先例形态）",
                count(buildGradle, "check.dependsOn 'selfCheckV5Wp7'") == 1
                        && count(buildGradle, "tasks.register('selfCheckV5Wp7'") == 1);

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
