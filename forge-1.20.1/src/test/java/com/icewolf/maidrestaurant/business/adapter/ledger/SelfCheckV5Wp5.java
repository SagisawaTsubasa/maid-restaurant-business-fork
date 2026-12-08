package com.icewolf.maidrestaurant.business.adapter.ledger;

import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/**
 * V5forge-WP5 结算面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp5} 任务跑；
 * 形态沿 SelfCheckV5Wp1..Wp4 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件与
 * 构建产物零接触；判别力纪律=R25 每钉可命名变异〔删行为留串必红——钉面锚行为调用行非注释串〕）。
 *
 * <p>防护面（R21 如实声明）：①行为面（headless 直调）=ShopLedger 两自检全链
 * （selfCheck 正向+selfCheckNegativeProbes 负向各返空）+SettlementGateway.SOURCE_OTC 直记
 * 来源标签常量单源（反射读防常量折叠）+PlayerOrderPayment 完单终态化（WP5-R1 T2：
 * markCompleted ORDER/PACKED 两臂→SETTLED、nextAction CLEAR 竞态向量、isRefundPending
 * 排斥）；②源钉（文本面，锚行为调用行）=三截断（TakeoutBagItemMixin 三 @WrapOperation+
 * 回退臂/SettlementGateway 直记+标脏+不可路由分流〔T3 escrow 吞付/原生回退〕+托管盖章
 * 排斥）；②源钉（文本面，锚行为调用行；极性格锚含否定算子/分支归属=WP5-R2 T-B 判别升级）
 * =三截断（TakeoutBagItemMixin 三 @WrapOperation+回退臂/SettlementGateway 直记 ! 门+
 * 标脏+不可路由分流〔T3 escrow 吞付/原生回退+WP5-R2 T-B 归属序/return 极性〕+托管盖章
 * 读写面〔读侧载体键判型 WP5-R2 T-B〕+纸面机址直查〔F-9110+WP5-R2 T-B isLoaded 前缀/
 * 身份校验含死臂形态〕）、铃单改道（useOn HEAD 拦截+SUCCESS 短路/产单调用/FoodList 覆写/
 * targets 五字段+Prestige 重算/机线盖章三键/escrowOrder 接线+ExpiryTick 两臂〔F-9117 漂移
 * 响面〕/捕获直呼+失败响面+序断言+护栏〔T4+WP5-R2 T-A〕/entries 读回哨兵〔T7〕/
 * menuKey 早退/键匹配门/TAG_OTC_PAIRED 总开关门/槽 0 判据〔T6 门钉+WP5-R2 T-B 极性整行锚〕）、
 * 收款栏网络（SimpleChannel wire v12 装配+三载荷双向声明/owner 三态/店账不可用文案单源+
 * 三失败臂 respond 位置+catch 兜底臂回包〔T9+WP5-R2 T-D〕/instanceof 门 !( 极性
 * 〔WP5-R2 T-B〕/超领拒/long 拆币/pending 重置）、接线（主类 commonSetup/PACKED 臂
 * markPacked/ORDER_COMPLETED 臂 markCompleted+位置〔T2〕/entryGuard F-9092 文案/
 * escrowOrder put-once 回滚臂/全退臂三额对照/幂等拒 DEBUG 分支+分支配对序〔T5+WP5-R2 T-B〕/
 * 挪钉面）、声明面（mixins.json 五 common+两 client+refmap 双段各恰 1 owner=宿主本体
 * 〔T1 升级〕）、资源面（lang 两键×两文件〔T8〕）。
 * （残余）：生产面 mixin apply（三截断/useOn/init/containerTick/invoker SRG 别名真实解析
 * ——防线=refmap 键值对拍钉〔静态面〕+生产 jar 服务器实测〔WP8 真机清单：Mixing apply
 * grep 冒烟〕；dev runServer 不装配本模组 mixin 不作防线宣称——WP0 裁定对齐）、网络通道
 * 真实握手与载荷往返（build 门+runServer 面）、铃单改道端到端（产单→捕获→烹饪→装袋→
 * 截断→COMPLETED 结算；盖章存活=delivery_pos 子键 javap 装袋链复证在案，真机残余=袋 NBT
 * 含 mrb_escrow 子键 grep）、收款栏 GUI 观感（client）。
 *
 * <p>红变异逐钉命名（WP5 红拍 harness 谱=首发 M29..M45+MJ1/MJ2 保持〔既有谱=wp4 复拍
 * M1..M28〕+R1-fix 新谱 M46 起）：M46 refmap init 条目 owner 回潮父类=钉REFMAP-KV-WP5；
 * M47 副本删 data.searge containerTick 条目=钉REFMAP-KV-WP5 双段判据；M48 markCompleted
 * 判据删 STATE_PACKED 臂=钉PAY-T2（行为轮 javac 前置遮蔽）；M49 删 Router markCompleted
 * 调用行=钉ROUTER-T2；M50 删 BellOrderReroute 盖章行=钉BELL-REROUTE 盖章写面；M51 网关
 * 常量值漂移=钉SETTLE-GATEWAY 常量值面；M52 删 levelByDim 解析行=钉SETTLE-GATEWAY 纸面
 * 直查；M53 删 escrow DEBUG 臂=钉SETTLE-GATEWAY 分流臂；M54 删捕获直呼行=钉BELL-REROUTE
 * 捕获直呼（R3-fix 锚随 T-A try 包裹同步更新=M32 先例）；M55 删捕获失败 ERROR 块=
 * 钉BELL-REROUTE 捕获失败响面；M56 删幂等拒 DEBUG 分支=钉SHOP-T5（WP5-R1 T5）；M57 init
 * 注解 TAIL→HEAD=钉SCREEN-CLIENT（升级判据）；M58 删 TAG_OTC_PAIRED
 * 门行=钉BELL-KEYMATCH 总开关门；M59 删槽 0 判据行=钉BELL-COUNTER；M60 删 lang 键=钉
 * LANG-WP5（资源轮）；M61 删 ownerName 臂 respond=钉COLLECT-NET T9 位置；M62 删 ExpiryTick
 * ERROR 臂=钉BELL-REROUTE 漂移响面；M63 删「缺 pos_long」臂=钉DIM-SPLIT（Wp4 钉谱）；
 * M64 ForkOrderPaper readFoods 否定算子反转=钉FLOAT-TAG（Wp4 钉谱，F-9105 清偿变异；〔WP10：该钉随载体退役撤——历史注记〕）；
 * M65 删 menuKey 早退行=钉BELL-REROUTE 早退门；R3-fix 新谱：M66 捕获段调序还原（setChanged
 * 挪回直呼前）=钉BELL-REROUTE 序断言；M67 删 try(Throwable) 护栏=钉BELL-REROUTE 捕获护栏；
 * M68 unroutable if(escrowFunded) 取反=钉SETTLE-GATEWAY 归属序；M69 return escrowFunded
 * 取反=钉SETTLE-GATEWAY return 极性；M70 读键 delivery_pos typo=钉SETTLE-GATEWAY 载体键；
 * M71 键匹配门删 !=钉BELL-KEYMATCH；M72 总开关门删 !=钉BELL-KEYMATCH；M73 槽 0 判据删 !=
 * 钉BELL-COUNTER；M74 ShopLedger 分支体对调=钉SHOP-T5 分支配对序；M75 recordOrderIncome
 * 门删 !=钉SETTLE-GATEWAY 直记门；M76 instanceof 门删 !(=钉COLLECT-NET 写口重验；M77
 * isLoaded 前置 !=钉SETTLE-GATEWAY isLoaded 闸；M78 OrderTranslator DIM-TYPE if 翻转=
 * 钉DIM-TYPE（Wp4 钉谱）；M79 身份校验行回退死臂版〔tsv 第 14 行直录：direct.getMachineId() <= 0 → machineId <= 0，替换操作数形〕=钉SETTLE-GATEWAY 身份校验（兼 T-C
 * 回归钉）；M80 删 catch 臂 respond=钉COLLECT-NET catch 兜底臂回包；R4-fix 新谱：M81 删
 * 非店主判据 ! =钉COLLECT-NET P-E11（F-9123 判据行完全无锚格本体·资金面）；M82 ④b/④c 臂
 * 体对调=钉COLLECT-NET P-E12 归属序〔M81 连响 P-E12=序锚失配同面双钉〕；M83 escrowFunded
 * 合取 &&→|| =钉SETTLE-GATEWAY P-E1（F-9124 连接算子格）；M84 删 ledger==null 臂 return=
 * 钉SETTLE-GATEWAY P-E2 臂计数（F-9125 臂计数格；删整臂=if 锚连带红）；M85 捕获直呼提
 * try 外+try 改包 setChanged=钉BELL-REROUTE P-E5 try 块包裹锚（F-9126 块包裹格；M66 序
 * 断言/M67 护栏钉面仍绿为预期）；M86 删捕获失败判定 ! =钉BELL-REROUTE P-E6；M87 删扣款
 * 拒绝 ! =钉BELL-REROUTE P-E7（白拿 F-9090 复活资金面）；M88 查询/收款分口翻转=钉
 * COLLECT-NET P-E14；M89 无主判据 isEmpty 翻转=钉COLLECT-NET P-E13；M90 路由守卫 ||→&&
 * =钉SETTLE-GATEWAY P-E3；M91 BE 守卫 ==→!= =钉SETTLE-GATEWAY P-E4；M92 escrowOrder 提
 * try 外=钉BELL-REROUTE P-E8 try 块包裹锚；M93 删读回哨兵 ! =钉BELL-REROUTE P-E10；M94
 * tag null 守卫 !=→== =钉BELL-REROUTE P-E9；M95 删一腿截断合取第二操作数=钉SETTLE-MIXIN
 * P-E17〔&&→|| 在此非编译变异空间=Java 模式变量 definite assignment，红变异取删操作数
 * 形〕；M96 一腿 giveCoins @At target 漂移=钉SETTLE-MIXIN P-E16；M97 删一腿 original.call
 * =钉SETTLE-MIXIN P-E18（不可路由吞钱面）；M98 一载荷方向翻转=钉COLLECT-NET P-E15（既有
 * 双向声明钉仍绿=方向计数唯一守卫）。变异总表真源=wp5-redpin-v50forge\*.mutations.tsv+
 * 钉消息内嵌 M 编号；本清单为索引非真源。</p>
 *
 * <p>用法：gradlew selfCheckV5Wp5；args[0]=src/main/java 根（红拍副本树传副本根，缺参=
 * 接线钉记红）；args[1]=maid_restaurant_business.mixins.json 路径；args[2]=
 * maid_restaurant_business.refmap.json 手写资源真源路径；args[3]=lang 资源真源目录
 * （WP5-R1 T8 资源钉，红拍轮传变异副本目录）。</p>
 */
public final class SelfCheckV5Wp5 {

    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();

    private static final String PKG = "com/icewolf/maidrestaurant/business";
    private static final String SETTLE_REL = PKG + "/adapter/ledger/SettlementGateway.java";
    private static final String TAKEOUT_REL = PKG + "/adapter/mixin/TakeoutBagItemMixin.java";
    private static final String BELL_MIXIN_REL = PKG + "/adapter/mixin/BellMenuItemMixin.java";
    private static final String SCREEN_MIXIN_REL = PKG + "/adapter/mixin/OrderMachineScreenMixin.java";
    private static final String INVOKER_REL = PKG + "/adapter/mixin/ScreenWidgetInvoker.java";
    private static final String REROUTE_REL = PKG + "/adapter/compat/otc/BellOrderReroute.java";
    private static final String COLLECT_NET_REL = PKG + "/adapter/network/CollectNetwork.java";
    private static final String COLLECT_CLIENT_REL = PKG + "/adapter/client/CollectBarClient.java";
    private static final String WIRE_REL = PKG + "/adapter/network/WireVersion.java";
    private static final String PAYMENT_REL = PKG + "/adapter/ledger/PlayerOrderPayment.java";
    private static final String ROUTER_REL = PKG + "/adapter/ledger/LedgerEventRouter.java";
    private static final String SHOP_LEDGER_REL = PKG + "/domain/ledger/ShopLedger.java";
    private static final String MAIN_REL = PKG + "/MaidRestaurantBusiness.java";

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;
        Path refmap = args.length > 2 ? Path.of(args[2]) : null;
        Path langDir = args.length > 3 ? Path.of(args[3]) : null;

        pinLedgerBehavior();
        pinPaymentCompleted();
        pinSettleGateway(srcRoot);
        pinTakeoutMixin(srcRoot);
        pinBellMixin(srcRoot);
        pinBellReroute(srcRoot);
        pinCollectNetwork(srcRoot);
        pinCollectClient(srcRoot);
        pinScreenClient(srcRoot);
        pinPaymentFixes(srcRoot);
        pinRouterAndClamp(srcRoot);
        pinWire(srcRoot);
        pinMainWire(srcRoot);
        pinMixinJson(mixinsJson);
        pinRefmap(refmap);
        pinLang(langDir);

        RESIDUALS.add("生产面 mixin apply（三截断 @WrapOperation/useOn m_6225_/init m_7856_/"
                + "containerTick m_181908_/invoker m_142416_ SRG 别名真实解析〔WP5-R1 T1 owner="
                + "宿主修正后〕）与网络通道真实握手载荷往返/铃单改道端到端（产单→捕获→烹饪→装袋"
                + "→截断→COMPLETED 结算；盖章存活=delivery_pos 子键 javap 装袋链复证在案，真机"
                + "残余=袋 NBT 含 mrb_escrow 子键 grep）与收款栏 GUI 观感：headless 不可静态证"
                + "——防线=refmap 键值对拍钉（静态面）+生产 jar 服务器实测（WP8 真机清单："
                + "Mixing apply grep 冒烟，apply 失败即 RED；dev runServer 不装配本模组 mixin"
                + " 不作防线宣称——WP0 裁定对齐）；build 门含五 selfCheck 全谱 GREEN");

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp5 GREEN: 0 项违规（" + RESIDUALS.size() + " 项残余声明）");
        } else {
            for (String v : VIOLATIONS) {
                System.out.println("  [RED] " + v);
            }
            System.out.println("SelfCheckV5Wp5 RED: " + VIOLATIONS.size() + " 项违规");
        }
        for (String r : RESIDUALS) {
            System.out.println("  [RESIDUAL] " + r);
        }
        if (!VIOLATIONS.isEmpty()) {
            System.exit(1);
        }
    }

    // ============ 行为面（headless 直调）============

    /** 钉Q-WP5：ShopLedger 两自检全链各返空（wp3-rs2 越界钉挪入负向面语义等价直证——R22 假警消解验收；生产 selfCheck 面零 clamp WARN 的钉面兑现）。 */
    private static void pinLedgerBehavior() {
        try {
            List<String> pos = ShopLedger.selfCheck();
            check("钉Q-WP5 正向自检非空（ShopLedger.selfCheck 挪钉后行为面漂移）", pos.isEmpty());
            List<String> neg = ShopLedger.selfCheckNegativeProbes();
            check("钉Q-WP5 负向探针非空（wp3-rs2 越界臂随挪钉迁入负向面后判别力失守）", neg.isEmpty());
        } catch (Throwable t) {
            VIOLATIONS.add("钉Q-WP5 ShopLedger 两自检异常中断（纯逻辑自检不允抛）：" + t);
        }
        try {
            // 反射读（R25 判别力：final String 常量在编译期被内联进本类常量池——直比
            // "otc".equals(SOURCE_OTC) 对变异类遮蔽恒绿【MJ2 首轮假绿根因】；反射读实际
            // 加载类的字段值，变异类前置遮蔽才可判别）
            Object v = Class.forName("com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway")
                    .getField("SOURCE_OTC").get(null);
            check("钉SOURCE-OTC 直记来源标签漂移（流水分面判别前提——wp3-rs 行为钉同串；反射读防常量折叠假绿）",
                    "otc".equals(v));
        } catch (ReflectiveOperationException e) {
            VIOLATIONS.add("钉SOURCE-OTC 反射读取失败（字段漂移）： " + e);
        }
    }

    /** 钉PAY-T2：完单终态化行为钉（WP5-R1 T2 守卫——headless 直调；M48 删 PACKED 臂必红）。 */
    private static void pinPaymentCompleted() {
        try {
            UUID uuid = UUID.randomUUID();
            PlayerOrderPayment packed = new PlayerOrderPayment();
            packed.createOrder("wp5-t2-p", 100, 0, uuid, "buyer", 1L, "minecraft:overworld", 50L);
            packed.markPacked("wp5-t2-p");
            packed.markCompleted("wp5-t2-p");
            CompoundTag saved = packed.save(new CompoundTag());
            check("钉PAY-T2 PACKED 臂终态化缺失（M48——markCompleted 判据删 STATE_PACKED 臂后本钉必红）",
                    saved.getCompound("entries").getCompound("wp5-t2-p").getInt("state")
                            == PlayerOrderPayment.STATE_SETTLED);
            PlayerOrderPayment ordered = new PlayerOrderPayment();
            ordered.createOrder("wp5-t2-o", 100, 0, uuid, "buyer", 1L, "minecraft:overworld", 50L);
            ordered.markCompleted("wp5-t2-o");
            CompoundTag saved2 = ordered.save(new CompoundTag());
            check("钉PAY-T2 ORDER 臂终态化缺失（COMPLETED 直达未打包单同 terminalize 面）",
                    saved2.getCompound("entries").getCompound("wp5-t2-o").getInt("state")
                            == PlayerOrderPayment.STATE_SETTLED);
            PlayerOrderPayment.Entry settled = new PlayerOrderPayment.Entry(100, 0, uuid, "buyer", 1L,
                    "minecraft:overworld", PlayerOrderPayment.STATE_SETTLED, 50L);
            check("钉PAY-T2 SETTLED 同拍过期竞态向量失守（nextAction 非 CLEAR——扫描清除面断链）",
                    PlayerOrderPayment.nextAction(settled, 60L) == PlayerOrderPayment.ACTION_CLEAR);
            check("钉PAY-T2 终态条目误判退款 pending（isRefundPending 恒 false——peek 互斥闸不受扰面）",
                    !packed.isRefundPending("wp5-t2-p"));
        } catch (Throwable t) {
            VIOLATIONS.add("钉PAY-T2 行为钉异常中断：" + t);
        }
    }

    // ============ 三截断面 ============

    private static void pinSettleGateway(Path srcRoot) {
        String src = readOrNull(srcRoot, SETTLE_REL, "钉SETTLE-GATEWAY");
        if (src == null) {
            return;
        }
        List<String> body = methodBody(src, "public static boolean truncateOtcPayout(ServerLevel world, ServerPlayer player, int amount,");
        if (body == null) {
            VIOLATIONS.add("钉SETTLE-GATEWAY truncateOtcPayout 方法体定位失败（签名漂移）");
            return;
        }
        check("钉SETTLE-GATEWAY amount≤0 直吞臂缺失（OTC giveCoins no-op 面——非正额记账=空账噪声）",
                containsFragment(body, "if (amount <= 0) {"));
        check("钉SETTLE-GATEWAY 直记收益调用缺失/门极性失守（语义 4 本体——发钱截断不记账=吞钱；WP5-R2 T-B 同族候选=拒绝门含 ! 整行锚，删 !=拒绝臂与记账成功臂互换假 INFO 面；M75 删 ! 必红）",
                containsFragment(body, "if (!ledger.recordOrderIncome(orderId, amount, SOURCE_OTC))"));
        check("钉SETTLE-GATEWAY 读侧载体键判型缺失（WP5-R2 T-B——delivery_pos TAG_COMPOUND 精确判型入锚，读键 typo/漂移=escrow 判定恒 false 吞付方向漂移面；M70 读键 typo 必红）",
                containsFragment(body, "nbt.contains(\"delivery_pos\", CompoundTag.TAG_COMPOUND)"));
        check("钉SETTLE-GATEWAY 资金动作标脏缺失（F-7973——收益直记变更不落盘=重启回滚吞收益）",
                containsFragment(body, "machine.setChanged()"));
        check("钉SETTLE-GATEWAY 不可路由分流臂缺失（WP5-R1 T3——escrowFunded 分流：escrow 吞付 true/原生回退 false；M53 删 DEBUG 臂必红）",
                containsFragment(body, "return unroutable(world, orderId, machineId, escrowFunded);"));
        check("钉SETTLE-GATEWAY 托管盖章读面缺失（WP5-R1 T3——delivery_pos 子键载体 javap 装袋链复证注记）",
                containsFragment(body, "getBoolean(NBT_ESCROW_STAMP)"));
        check("钉SETTLE-GATEWAY 托管盖章常量值漂移（读侧常量单源=键值唯一真源；M51 值变异必红）",
                src.contains("public static final String NBT_ESCROW_STAMP = \"mrb_escrow\";"));
        check("钉SETTLE-GATEWAY long 分块拆币缺失（判据⑥——long 强转 int=截断溢出）",
                src.contains("public static void giveCoinsLongSafe(ServerPlayer player, long amount)"));
        List<String> resolve = methodBody(src, "private static OrderMachineBlockEntity resolvePayoutMachine(ServerLevel world, CompoundTag nbt,");
        if (resolve == null) {
            VIOLATIONS.add("钉SETTLE-GATEWAY resolvePayoutMachine 方法体定位失败（签名漂移——F-9110 纸面直查面失守）");
            return;
        }
        check("钉SETTLE-GATEWAY 纸面机址直查缺失（F-9110——袋面 dimension/pos_long 装袋白名单存活 javap 实证，跨维同 id 代位错账；M52 删解析行必红）",
                containsFragment(resolve, "order_machine.dimension\"")
                        && containsFragment(resolve, "order_machine.pos_long\"")
                        && containsFragment(resolve, "PlayerOrderPayment.levelByDim(world.getServer(), paperDim)"));
        check("钉SETTLE-GATEWAY 直查 isLoaded 闸缺失/前置空判失守（F-7977/F-9103 教训防复发——裸 getBlockEntity 面；WP5-R2 T-B 同族候选=锚含 paperLevel != null && 前缀，闸反用=直查退化代位错账面；M77 前置 ! 必红）",
                containsFragment(resolve, "paperLevel != null && paperLevel.isLoaded(BlockPos.of(paperPos))"));
        check("钉SETTLE-GATEWAY 直查身份校验缺失/死臂回潮（OtcFaces :130 同构等价形式=双立且不等拒/缺席接受自证——WP5-R2 T-C 判据行片段逐字符同源；M79 直查判据回退死臂版（tsv 第 14 行直录：direct.getMachineId() <= 0 → machineId <= 0，替换操作数形——:102 前置 machineId<=0 拦截使替换臂恒假成死臂；非删除形）必红）",
                containsFragment(resolve, "direct.getMachineId() <= 0 || direct.getMachineId() == machineId"));
        check("钉SETTLE-GATEWAY 代位兜底缺失（六出口单源不动——直查未命中回落面）",
                containsFragment(resolve, "OtcFaces.resolveMachine(world.getServer(), world, machineId).machine()"));
        List<String> unr = methodBody(src, "private static boolean unroutable(ServerLevel world, String orderId, int machineId,");
        check("钉SETTLE-GATEWAY 不可路由两臂缺失（WP5-R1 T3——escrow DEBUG 臂〔settle-unroutable-escrow 键+盖章单吞付文案〕+原生 WARN 臂〔回退原发钱保币文案〕；M53 删 DEBUG 臂必红）",
                unr != null && containsFragment(unr, "settle-unroutable-escrow")
                        && containsFragment(unr, "escrow 盖章单吞付")
                        && containsFragment(unr, "回退原发钱保币"));
        String unrJoined = unr == null ? "" : String.join("\n", unr);
        check("钉SETTLE-GATEWAY unroutable 归属序失守（WP5-R2 T-B——if(escrowFunded) 极性+DEBUG/WARN 文案归属序：真值臂=吞付 DEBUG/else=回退 WARN，分支体对调后双串仍在序翻红；M68 if 取反失配红）",
                unr != null && unrJoined.indexOf("if (escrowFunded)") >= 0
                        && unrJoined.indexOf("if (escrowFunded)") < unrJoined.indexOf("escrow 盖章单吞付")
                        && unrJoined.indexOf("escrow 盖章单吞付") < unrJoined.indexOf("回退原发钱保币"));
        check("钉SETTLE-GATEWAY unroutable return 极性失守（WP5-R2 T-B——return escrowFunded=分流语义本体，取反=escrow 单回退原发钱/原生单吞币互换；M69 必红）",
                unr != null && containsFragment(unr, "return escrowFunded;"));
        check("钉SETTLE-GATEWAY P-E1 托管盖章合取算子缺失（F-9124 连接算子格——escrowFunded 合取式两操作数各有锚而 && 在锚外，&&→|| 对所有装袋单恒真=原生单走吞付 DEBUG 臂无 WARN〔F-9109 反向〕；M83 算子互换必红）",
                containsFragment(body, "&& nbt.getCompound(\"delivery_pos\").getBoolean(NBT_ESCROW_STAMP)"));
        check("钉SETTLE-GATEWAY P-E2 不可路由臂计数失守（F-9125 臂计数格——三臂同串存在性钉只判 ≥1，删 ledger==null 臂 return 落穿对 null 记账 NPE 直穿 OTC 拆包/结账链〔宿主三结算方法无 try 包裹验真在案〕；M84 删任一臂 return 计数 3→2 必红/删整臂 if 锚连带红）",
                countOcc(String.join("\n", body), "return unroutable(world, orderId, machineId, escrowFunded);") == 3
                        && containsFragment(body, "if (ledger == null) {"));
        check("钉SETTLE-GATEWAY P-E3 路由守卫行整行锚缺失（R4 同族扫描 S5 判据行完全无锚格——||→&& 空 orderId 单落 recordOrderIncome 幂等表空键污染面；M90 算子互换必红）",
                containsFragment(body, "if (orderId.isEmpty() || machineId <= 0) {"));
        check("钉SETTLE-GATEWAY P-E4 BE 守卫极性缺失（R4 同族扫描 S6——==→!= null BE 落穿 ledgerOf(null) NPE 同炸链面；M91 必红）",
                containsFragment(body, "if (machine == null) {"));
    }

    private static void pinTakeoutMixin(Path srcRoot) {
        String src = readOrNull(srcRoot, TAKEOUT_REL, "钉SETTLE-MIXIN");
        if (src == null) {
            return;
        }
        for (String leg : new String[]{"trySubmitDelivery", "completeDelivery", "settleDirectly"}) {
            check("钉SETTLE-MIXIN 截断腿缺失：" + leg + "（D2 锚=Forge jar 源 383/438/484 三点逐点 wrap，缺任一=该点发钱旁路）",
                    src.contains("method = \"" + leg + "\""));
        }
        check("钉SETTLE-MIXIN giveCoins @At 目标漂移（截断锚面——OTC 升版改名须随批重锚）",
                src.contains("Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"));
        check("钉SETTLE-MIXIN 不可路由回退臂缺失（original.call=币守恒——删除=不可路由吞钱）",
                src.contains("original.call(player, amount)"));
        check("钉SETTLE-MIXIN V4 托管双入口回潮（V5 决策⑤托管退役——use/finishUsingItem 完单面禁迁，"
                        + "按注入面判非注释词面：本类应零 @Inject）",
                !src.contains("@Inject"));
        check("钉SETTLE-MIXIN P-E16 giveCoins @At 目标计数失守（R4 同族扫描 S10——三腿同串存在性锚只判 ≥1，一腿 target 漂移=该腿截断死吞钱；M96 必红）",
                countOcc(src, "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V") == 3);
        check("钉SETTLE-MIXIN P-E17 截断合取第二操作数计数失守（R4 同族扫描 S10——三腿 && truncateOtcPayout 合取存在性锚，删任一腿第二操作数=不可路由吞钱；&&→|| 在此非编译变异空间〔Java 模式变量 definite assignment〕故红变异取删操作数形；M95 必红）",
                countOcc(src, "&& SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)") == 3);
        check("钉SETTLE-MIXIN P-E18 回退臂计数失守（R4 同族扫描 S10——original.call 存在性锚升三腿计数，删一腿=不可路由吞钱；M97 必红）",
                countOcc(src, "original.call(player, amount)") == 3);
    }

    // ============ 铃单改道面 ============

    private static void pinBellMixin(Path srcRoot) {
        String src = readOrNull(srcRoot, BELL_MIXIN_REL, "钉BELL-MIXIN");
        if (src == null) {
            return;
        }
        check("钉BELL-MIXIN useOn HEAD 可取消拦截缺失（铃单改道唯一入口——漂移=改道全链死）",
                src.contains("method = \"useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;\"")
                        && src.contains("@At(\"HEAD\")") && src.contains("cancellable = true"));
        check("钉BELL-MIXIN SUCCESS 短路臂缺失（改道成=取消前置免费入队线——缺失=双线并行重复做餐）",
                src.contains("cir.setReturnValue(InteractionResult.SUCCESS)"));
    }

    private static void pinBellReroute(Path srcRoot) {
        String src = readOrNull(srcRoot, REROUTE_REL, "钉BELL-REROUTE");
        if (src == null) {
            return;
        }
        List<String> body = methodBody(src, "public static boolean tryReroute(ServerLevel level, ServerPlayer player, ItemStack menuStack,");
        if (body == null) {
            VIOLATIONS.add("钉BELL-REROUTE tryReroute 方法体定位失败（签名漂移）");
            return;
        }
        check("钉BELL-REROUTE 产单调用缺失（调用≠复刻——OrderGenerator.generateWalkInOrder 直调）",
                containsFragment(body, "OrderGenerator.generateWalkInOrder"));
        check("钉BELL-REROUTE FoodList 玩家所选覆写缺失（两处订正之一——随机裁剪面照跑=菜不对版）",
                containsFragment(body, "foodList.forEach(foodTag::putInt)"));
        check("钉BELL-REROUTE Delivery 覆写缺失（外卖单语义前提）", containsFragment(body, "nbt.putBoolean(\"Delivery\", true)"));
        check("钉BELL-REROUTE targets 字段覆写缺失（delivery_pos/dist/Order_Type——OTC 配送链寻址前提）",
                containsFragment(body, "nbt.put(\"delivery_pos\", deliveryPos)")
                        && containsFragment(body, "nbt.putInt(\"delivery_dist\", deliveryDist)")
                        && containsFragment(body, "nbt.putInt(\"Order_Type\", deliveryDist)"));
        check("钉BELL-REROUTE Prestige 重算缺失（两处订正之二——Delivery 改价乘数后价格漂移）",
                containsFragment(body, "OrderGenerator.recalcPrestigeFromNbt(nbt, statsLevel)"));
        check("钉BELL-REROUTE 机线盖章缺失（order_machine 三键——captureExec 定位链直查前提；原三键内联锚=T-D2 收编单源后机械重锚——2026-12-04 真机debug修复批三键盖章收编 OrderTranslator.stampOtcMachineFields 单源，内联三行退役；钉语义「机字段盖章在位」不变，写入面判别力=Wp4 钉STAMP-SINGLE 承接〔helper 定义行+id 键写点恰 1+三写点改调行各恰 1——任一写点恢复内联三行即红〕）",
                containsFragment(body, "OrderTranslator.stampOtcMachineFields(level, machine, machine.getBlockPos(), nbt)"));
        check("钉BELL-REROUTE 托管盖章写面缺失（WP5-R1 T3——delivery_pos 子键载体，读面=网关同常量 R18 编译期绑定；M50 删盖章行必红）",
                containsFragment(body, "deliveryPos.putBoolean(SettlementGateway.NBT_ESCROW_STAMP, true)"));
        check("钉BELL-REROUTE 下单扣款腿接线缺失（F-9090 调用侧——无扣款=白拿漏洞根治面缺失）",
                containsFragment(body, "PlayerOrderPayment.escrowOrder(level, player, nbt.getString(\"OrderId\"), amount"));
        check("钉BELL-REROUTE 扣款拒响面缺失（契约=响面在调用方——静默 false=玩家不知未下单）",
                containsFragment(body, "下单失败（余额不足"));
        check("钉BELL-REROUTE 过期对齐取值臂缺失（WP3 判断书挂账——含键取值行为不变面）",
                containsFragment(body, "if (nbt.contains(\"ExpiryTick\")) {")
                        && containsFragment(body, "expiryTick = nbt.getLong(\"ExpiryTick\");"));
        check("钉BELL-REROUTE 缺 ExpiryTick 漂移响面缺失（F-9117——回落静默+钉把回落钉成正确行为两残余清偿；M62 删 ERROR 臂必红；锚=LOGGER 消息体非注释词面）",
                containsFragment(body, "订单纸缺 ExpiryTick（行为漂移信号"));
        check("钉BELL-REROUTE 捕获直呼缺失（WP5-R1 T4 路①动作点直呼形态——钩面弃返回值+槽满静默窗清偿；M54 删直呼行必红）",
                containsFragment(body, "OrderTranslator.captureAtCounter(level, counter.getBlockPos())"));
        check("钉BELL-REROUTE 捕获失败响面缺失（T4 错误必须响——扣款后玩家无感知+纸占槽面；M55 删 ERROR 块必红）",
                containsFragment(body, "已扣款但捕获失败"));
        check("钉BELL-REROUTE menuKey 早退门缺失（T6 门钉——未绑店免费线语义前提；M65 删早退行必红）",
                containsFragment(body, "menuKey == null || menuKey.isEmpty()"));
        String joinedBody = String.join("\n", body);
        int rmIdx = joinedBody.indexOf("tag.remove(\"order_entries\")");
        int rbIdx = joinedBody.indexOf("getOrderEntries(menuStack).isEmpty()");
        check("钉BELL-REROUTE entries 读回哨兵缺失（WP5-R1 T7——remove 行后须读回校验，前置键面漂移静默面）",
                rmIdx >= 0 && rbIdx > rmIdx && joinedBody.contains("order_entries 键面漂移信号"));
        check("钉BELL-REROUTE 操作台插纸缺失（捕获路②触发面——纸不落台=捕获链死）",
                containsFragment(body, "counter.getItems().set(0, order)") && containsFragment(body, "counter.setChanged()"));
        int callIdx = joinedBody.indexOf("OrderTranslator.captureAtCounter(level, counter.getBlockPos())");
        int setChangedIdx = joinedBody.indexOf("counter.setChanged()");
        int guardIdx = joinedBody.indexOf("catch (Throwable t)");
        check("钉BELL-REROUTE 捕获序断言失守（WP5-R2 T-A——直呼 indexOf < setChanged indexOf：captureExec 幂等臂契约=直呼在先钩在后，生产钩同步先行时直呼落幂等臂返 false 假 ERROR 面；M66 调序还原必红/M54 删直呼行连带红）",
                callIdx >= 0 && setChangedIdx > callIdx);
        check("钉BELL-REROUTE 捕获护栏缺失（WP5-R2 T-A——第三方 OTC 抛面本地 try(Throwable) 隔离禁沿 useOn 链上抛〔BellMenuItemMixin HEAD 裸调先例，entryGuard/escrowOrder 本地 try 两先例同构〕；M67 删护栏必红）",
                callIdx >= 0 && guardIdx > callIdx);
        check("钉BELL-REROUTE 菜单栈清 entries 缺失（改道后残留 entries=前置 use 误告警+锡箔显示假象）",
                containsFragment(body, "tag.remove(\"order_entries\")"));
        check("钉BELL-REROUTE P-E5 捕获直呼 try 块包裹锚缺失（F-9126 块包裹格——序断言只证相对次序不证「行在 try 体内」，直呼提 try 外=第三方抛面沿 useOn 链上抛炸前置；M85 直呼提 try 外+try 改包 setChanged 必红）",
                containsFragment(body, "try {\n            captured = OrderTranslator.captureAtCounter(level, counter.getBlockPos());"));
        check("钉BELL-REROUTE P-E6 捕获失败判定极性缺失（F-9126——if(!captured) 极性无锚，删 !=真失败静默+假 ERROR 原病 F-9118 回归；M86 删 ! 必红）",
                containsFragment(body, "if (!captured) {"));
        check("钉BELL-REROUTE P-E7 扣款拒绝极性缺失（R4 同族扫描 S7 资金面——删 !=扣款成功被拒+扣款失败照常出单=白拿 F-9090 复活；M87 删 ! 必红）",
                containsFragment(body, "if (!escrowed) {"));
        check("钉BELL-REROUTE P-E8 扣款腿 try 块包裹锚缺失（R4 同族扫描 S8——调用串锚不证明在 try 内，提 try 外=capability 缺席 IllegalStateException 沿 useOn 链上抛〔T-A 同族既有结论〕；M92 提 try 外必红）",
                containsFragment(body, "try {\n            escrowed = PlayerOrderPayment.escrowOrder(level, player, nbt.getString(\"OrderId\"), amount"));
        check("钉BELL-REROUTE P-E9 tag null 守卫极性缺失（R4 同族扫描 S10——!=→==正常单跳过 entries 清除=可重复提交面+null 面 NPE 穿 useOn；M94 必红）",
                containsFragment(body, "if (tag != null) {"));
        check("钉BELL-REROUTE P-E10 读回哨兵极性缺失（R4 同族扫描 S10——删 !=清空成功报漂移 ERROR/真漂移静默哨兵反向；M93 删 ! 必红）",
                containsFragment(body, "if (!BellMenuItem.getOrderEntries(menuStack).isEmpty())"));
        // T-F9259 随批：resolveShopMachine public 化（打包线店机解析同面复用回植=R18 零复制——
        // 方法体判据面零变，签名随批更新）
        List<String> gate = methodBody(src, "public static OrderMachineBlockEntity resolveShopMachine(ServerLevel level, RestaurantKey menuKey) {");
        if (gate == null) {
            VIOLATIONS.add("钉BELL-KEYMATCH resolveShopMachine 方法体定位失败（签名漂移）");
            return;
        }
        check("钉BELL-KEYMATCH 键匹配门缺失/极性失守（钱面正确性判据——菜单栈键=资金归属，物理最近裁决错配重叠店；WP5-R2 T-B=锚含否定算子，删 !=同店异键互换钱面错店；M71 必红）",
                containsFragment(gate, "!shopKey.equals(menuKey)"));
        check("钉BELL-KEYMATCH 歧义拒改道臂缺失（matches>1 宁免费不错账——错店托管=钱面硬伤）",
                containsFragment(gate, "matches > 1"));
        check("钉BELL-KEYMATCH TAG_OTC_PAIRED 总开关门缺失/极性失守（WP5-R1 T6 门钉——未配对店开始收钱面必须红；M58 删门行必红/M72 删 !=锚失配红）",
                containsFragment(gate, "!OtcPairing.isLockedPairing(core, machinePos)"));
        List<String> counterBody = methodBody(src, "private static TakeoutBoxBlockEntity resolveCounter(ServerLevel level, OrderMachineBlockEntity machine,");
        check("钉BELL-COUNTER 槽 0 判据缺失/极性失守（WP5-R1 T6 门钉——OTC 纸专槽被占=插纸失败捕获死；M59 删判据行必红/M73 删 !=锚失配红）",
                counterBody != null && containsFragment(counterBody, "!counter.getItems().get(0).isEmpty()"));
    }

    // ============ 收款栏网络面 ============

    private static void pinCollectNetwork(Path srcRoot) {
        String src = readOrNull(srcRoot, COLLECT_NET_REL, "钉COLLECT-NET");
        if (src == null) {
            return;
        }
        check("钉COLLECT-NET 三载荷注册缺失（查询/收款 C2S+状态 S2C——收款栏通道本体）",
                src.contains("channel.registerMessage(0, CollectQueryC2S.class")
                        && src.contains("channel.registerMessage(1, CollectActionC2S.class")
                        && src.contains("channel.registerMessage(2, CollectStateS2C.class"));
        check("钉COLLECT-NET 双向显式声明缺失（NetworkDirection——载荷串道面）",
                src.contains("Optional.of(NetworkDirection.PLAY_TO_SERVER)")
                        && src.contains("Optional.of(NetworkDirection.PLAY_TO_CLIENT)"));
        check("钉COLLECT-NET wire 版本谓词缺失（混版拒连契约——版本供给器+双端谓词三处消费单源）",
                src.split("WireVersion.IMPLEMENTATION", -1).length - 1 >= 3);
        List<String> handle = methodBody(src, "private static void handle(ServerPlayer player, boolean collect) {");
        if (handle == null) {
            VIOLATIONS.add("钉COLLECT-NET handle 方法体定位失败（签名漂移）");
            return;
        }
        check("钉COLLECT-NET 菜单开写口重验缺失/门极性失守（GUI 隐藏≠入口不存在口径的可达子集；WP5-R2 T-B 同族候选=锚含 !( 前缀整行，删 ! =菜单未开继续走 NPE 落 catch 弱异常面；M76 必红）",
                containsFragment(handle, "if (!(player.containerMenu instanceof OrderMachineScreenHandler handler)) {"));
        check("钉COLLECT-NET 无主查询臂缺失（F-8161——查询副作用领店=路过玩家占店领收益）",
                containsFragment(handle, "ownerName.isEmpty() && !collect"));
        check("钉COLLECT-NET 首收领店臂缺失（判据④b——setOwnerIfEmpty OTC tryRename 同型）",
                containsFragment(handle, "machine.setOwnerIfEmpty(player)"));
        check("钉COLLECT-NET 非店主拒臂缺失（判据④c——你不是店主）",
                containsFragment(handle, "你不是店主"));
        check("钉COLLECT-NET 超领拒臂缺失（判据③——并发二次包重复发币）",
                containsFragment(handle, "!ledger.collectEarnings(amount)"));
        check("钉COLLECT-NET long 拆币发币缺失（判据⑥单源——SettlementGateway.giveCoinsLongSafe）",
                containsFragment(handle, "SettlementGateway.giveCoinsLongSafe(player, amount)"));
        check("钉COLLECT-NET 领取标脏缺失（F-7973——collectedTotal 变更不落盘）",
                containsFragment(handle, "machine.setChanged()"));
        check("钉COLLECT-NET 店账不可用文案单源缺失（WP5-R1 T9——声明+三引用，字面复制=漂移面）",
                src.contains("private static final String MSG_LEDGER_UNAVAILABLE = \"店账暂不可用\";")
                        && countOcc(src, "MSG_LEDGER_UNAVAILABLE") >= 4);
        String handleJoined = String.join("\n", handle);
        int r1 = handleJoined.indexOf("respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);");
        int r2 = r1 < 0 ? -1 : handleJoined.indexOf("respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);", r1 + 1);
        int r3 = r2 < 0 ? -1 : handleJoined.indexOf("respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);", r2 + 1);
        int ownerRead = handleJoined.indexOf("machine.snapshotStats().owner()");
        check("钉COLLECT-NET T9 补臂位置失守（机器读取失败臂 respond < ownerName 读行 < ownerName 臂 respond——两 pending 卡死臂补齐；M61 删 ownerName 臂 respond 必红）",
                r1 >= 0 && ownerRead > r1 && r3 > ownerRead);
        int r4 = handleJoined.indexOf("respond(player, 0L, false, \"收款处理异常（详见服务器日志）\");");
        check("钉COLLECT-NET catch 兜底臂回包缺失/位置失守（WP5-R2 T-D——客户端 pending 唯一解除面=S2C 与开屏重置，异常不回包=按钮恒「查询中」直到重开屏；M80 删 respond 必红）",
                r4 >= 0 && r3 >= 0 && r4 > r3);
        check("钉COLLECT-NET P-E11 非店主判据否定算子缺失（F-9123 判据行完全无锚格本体——文案锚不锚判据，删 !非店主穿臂领走店收益资金面〔台账备注=P0 级回归面本钉唯一静态守卫〕；M81 删 ! 必红）",
                containsFragment(handle, "!ownerName.equals(player.getName().getString())"));
        check("钉COLLECT-NET P-E12 领店臂/非店主臂归属序失守（R4 同族扫描 S2 资金面——④b 臂体须在④c 臂前，对调=非店主经 setOwnerIfEmpty 守卫 no-op 后本地重赋值以 owner=true+真实余额走查询/collect 臂；M82 臂体对调必红/M81 删 ! 连响=序锚失配同面）",
                handleJoined.indexOf("machine.setOwnerIfEmpty(player)") >= 0
                        && handleJoined.indexOf("machine.setOwnerIfEmpty(player)")
                                < handleJoined.indexOf("!ownerName.equals(player.getName().getString())"));
        check("钉COLLECT-NET P-E13 无主判据整行锚缺失（R4 同族扫描 S2——:154 带 && !collect 后缀故不误匹配；isEmpty 翻转=判据反向面；M89 必红）",
                containsFragment(handle, "if (ownerName.isEmpty()) {"));
        check("钉COLLECT-NET P-E14 查询/收款分口极性缺失（R4 同族扫描 S10——翻转=查询包自动收款资金面；M88 必红）",
                containsFragment(handle, "if (!collect) {"));
        check("钉COLLECT-NET P-E15 网络方向声明计数失守（R4 同族扫描 S10——PLAY_TO_SERVER×2/PLAY_TO_CLIENT×1 实数〔register 三载荷 :78/:81/:84〕，一载荷方向翻转=通道死；M98 必红）",
                countOcc(src, "Optional.of(NetworkDirection.PLAY_TO_SERVER)") == 2
                        && countOcc(src, "Optional.of(NetworkDirection.PLAY_TO_CLIENT)") == 1);
    }

    private static void pinCollectClient(Path srcRoot) {
        String src = readOrNull(srcRoot, COLLECT_CLIENT_REL, "钉COLLECT-CLIENT");
        if (src == null) {
            return;
        }
        check("钉COLLECT-CLIENT S2C 消费签名漂移（CollectBarBridge 反射契约=handleState(long,boolean,String)）",
                src.contains("public static void handleState(long stateAvailable, boolean stateOwner, String message)"));
        check("钉COLLECT-CLIENT 开屏重置缺失（F-8169 pending 生命周期起点——切店显上一店余额）",
                src.contains("public static void resetForScreenInit()"));
        check("钉COLLECT-CLIENT 发送口单源缺失（channel 不外泄——presentation 摸 channel=层违）",
                src.contains("CollectNetwork.sendQuery()") && src.contains("CollectNetwork.sendCollect()")
                        && !src.contains("channel."));
        check("钉COLLECT-CLIENT lang 声明缺失（WP5-R1 T8 文书——类注资产指针对齐 PlayerRefunds 先例）",
                src.contains("assets/maid_restaurant_business/lang"));
    }

    private static void pinScreenClient(Path srcRoot) {
        String src = readOrNull(srcRoot, SCREEN_MIXIN_REL, "钉SCREEN-CLIENT");
        if (src == null) {
            return;
        }
        check("钉SCREEN-CLIENT init TAIL 注入缺失/注解归属漂移（WP5-R1 T6 判据升级——注解整行恰 1 且先于处理器签名〔file-wide 判据退役：TAIL 全文件两现对 init 漂移恒绿=假绿〕；M57 TAIL→HEAD 必红）",
                countOcc(src, "@Inject(method = \"init()V\", at = @At(\"TAIL\"))") == 1
                        && src.indexOf("@Inject(method = \"init()V\", at = @At(\"TAIL\"))")
                                < src.indexOf("private void mrb$addCollectBar(CallbackInfo ci)"));
        check("钉SCREEN-CLIENT containerTick TAIL 注入缺失（标签刷新面）",
                src.contains("method = \"containerTick()V\""));
        check("钉SCREEN-CLIENT 开屏重置先于快照缺失（F-8169/F-8176①——首帧显上一店余额）",
                src.contains("CollectBarClient.resetForScreenInit()")
                        && src.indexOf("CollectBarClient.resetForScreenInit()")
                        < src.indexOf("CollectBarClient.buttonLabel()"));
        check("钉SCREEN-CLIENT Invoker 强转缺失（addRenderableWidget=protected 继承——@Shadow 不解析继承方法教训）",
                src.contains("((ScreenWidgetInvoker) (Object) this).mrb$invokeAddRenderableWidget"));
        check("钉SCREEN-CLIENT 开屏查询缺失（S2C 回推标签首刷）", src.contains("CollectBarClient.sendQuery()"));
        String inv = readOrNull(srcRoot, INVOKER_REL, "钉SCREEN-CLIENT");
        if (inv != null) {
            check("钉SCREEN-CLIENT Invoker 归宿漂移（@Invoker(\"addRenderableWidget\")∈Screen 宿主）",
                    inv.contains("@Invoker(\"addRenderableWidget\")")
                            && inv.contains("@Mixin(net.minecraft.client.gui.screens.Screen.class)"));
        }
    }

    // ============ 托管接线与随批清偿面 ============

    private static void pinPaymentFixes(Path srcRoot) {
        String src = readOrNull(srcRoot, PAYMENT_REL, "钉PAY-F9090");
        if (src == null) {
            return;
        }
        List<String> escrow = methodBody(src, "public static boolean escrowOrder(ServerLevel level, net.minecraft.server.level.ServerPlayer buyer,");
        if (escrow == null) {
            VIOLATIONS.add("钉PAY-F9090 escrowOrder 方法体定位失败（签名漂移）");
        } else {
            check("钉PAY-F9090 put-once 捕获臂缺失（F-9090——弃返回值=买家已扣款 entry 照建吞钱）",
                    containsFragment(escrow, "if (!ledger.escrowEarnings(orderId, amount)) {"));
            check("钉PAY-F9090 扣款回滚臂缺失（F-9090 修法本体——挂账拒=买家全额退回）",
                    containsFragment(escrow, "CoinUtils.giveCoins(buyer, amount)"));
        }
        List<String> credit = methodBody(src, "private static int creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {");
        if (credit == null) {
            VIOLATIONS.add("钉PAY-F9091 creditLedgerOnRefund 方法体定位失败（签名漂移）");
        } else {
            check("钉PAY-F9091 全退臂行额对照缺失（F-9091——镜像判据缺位=全退错配静默）",
                    containsFragment(credit, "refunded != e.amount"));
        }
        check("钉PAY-T2 markCompleted 写方缺失（WP5-R1 T2——STATE_SETTLED 唯一写方本体）",
                src.contains("public void markCompleted(String orderId) {"));
        check("钉PAY-T2 levelByDim 包内可见缺失（WP5-R1 T3 复用放宽——private 收紧回潮=网关直查断链）",
                src.contains("static ServerLevel levelByDim(MinecraftServer server, String dim) {"));
    }

    private static void pinRouterAndClamp(Path srcRoot) {
        String src = readOrNull(srcRoot, ROUTER_REL, "钉ROUTER-PACKED");
        if (src == null) {
            return;
        }
        check("钉ROUTER-PACKED markPacked 接线缺失（WP5 铃单乙——ORDER→PACKED 半退语义状态前提）",
                src.contains("PlayerOrderPayment.get(event.world().getServer()).markPacked(order.orderId())"));
        check("钉ROUTER-T2 markCompleted 接线缺失（WP5-R1 T2——完单不终态化=到期扫描对已完单退款铸币面；M49 删调用行必红）",
                src.contains("PlayerOrderPayment.get(paymentLevel.getServer()).markCompleted(orderId);"));
        int peekIdx = src.indexOf("isRefundPending(orderId)");
        int mcIdx = src.indexOf(".markCompleted(orderId);");
        check("钉ROUTER-T2 markCompleted 位置失守（须在 peek 拒结闸后——pending 生命周期原样面）",
                peekIdx >= 0 && mcIdx > peekIdx);
        check("钉ENTRYGUARD-F9092 旧失实文案残留（订单动作已入待补队列重试——逃逸到护栏的异常未经重投）",
                !src.contains("订单动作已入待补队列重试）"));
        check("钉ENTRYGUARD-F9092 新真值文案缺失（按消费点分句——Wp3 钉R2fixb-T3 兼容面）",
                src.contains("本护栏只隔离不重投") && !src.contains("600t 校对兜底"));
        String shop = readOrNull(srcRoot, SHOP_LEDGER_REL, "钉SHOP-CLAMP");
        if (shop == null) {
            return;
        }
        List<String> posBody = methodBody(shop, "public static List<String> selfCheck() {");
        check("钉SHOP-CLAMP 越界臂回潮生产面（R22 假警——999 超额注入钉禁挂生产 selfCheck）",
                posBody == null || !containsFragment(posBody, "999L"));
        List<String> negBody = methodBody(shop, "public static List<String> selfCheckNegativeProbes() {");
        check("钉SHOP-CLAMP 负向面越界钉缺失（挪入负向面后判别力保持——rsClamp 块在位）",
                negBody != null && containsFragment(negBody, "rsClamp.refundEscrowSplit(\"wp3-rs2\", 999L)"));
        List<String> roi = methodBody(shop, "public boolean recordOrderIncome(String orderId, long amount, String source) {");
        check("钉SHOP-T5 幂等拒 DEBUG 分支缺失（WP5-R1 T5——设计内高频拒绝占 WARN 通道面〔铃单拆包每单必现〕；M56 删分支退回一律 WARN 必红）",
                roi != null && containsFragment(roi, "IncomeOutcome.DUPLICATE_REJECTED")
                        && containsFragment(roi, "LOGGER.debug"));
        String roiJoined = roi == null ? "" : String.join("\n", roi);
        check("钉SHOP-T5 分支配对序失守（WP5-R2 T-B——DUPLICATE_REJECTED 判据行<幂等拒 DEBUG 文案<兜底 WARN 文案归属序，分支体对调后双串仍在序翻红；M74 必红）",
                roi != null && roiJoined.indexOf("IncomeOutcome.DUPLICATE_REJECTED") >= 0
                        && roiJoined.indexOf("IncomeOutcome.DUPLICATE_REJECTED") < roiJoined.indexOf("设计内在途闸")
                        && roiJoined.indexOf("设计内在途闸") < roiJoined.indexOf("直记收益被拒"));
    }

    private static void pinWire(Path srcRoot) {
        String src = readOrNull(srcRoot, WIRE_REL, "钉WIRE");
        if (src == null) {
            return;
        }
        check("钉WIRE 版本串漂移（wire v12——载荷结构变更须同批升版，混版握手契约）",
                src.contains("public static final String IMPLEMENTATION = \"12\";"));
    }

    private static void pinMainWire(Path srcRoot) {
        String src = readOrNull(srcRoot, MAIN_REL, "钉MAIN-WIRE");
        if (src == null) {
            return;
        }
        check("钉MAIN-WIRE 通道装配接线缺失（commonSetup enqueueWork——通道未注册=收款栏全死）",
                src.contains("event.enqueueWork(CollectNetwork::register)"));
    }

    // ============ 声明面与资源面 ============

    private static void pinMixinJson(Path mixinsJson) {
        if (mixinsJson == null) {
            VIOLATIONS.add("钉MIXIN-JSON mixins.json 路径缺失（args[1]）");
            return;
        }
        String src = readOrNull(mixinsJson, null, "钉MIXIN-JSON");
        if (src == null) {
            return;
        }
        for (String m : new String[]{"TakeoutBagItemMixin", "BellMenuItemMixin"}) {
            check("钉MIXIN-JSON common 条目缺失：" + m + "（声明面漂移=apply 全跳）",
                    src.contains("\"" + m + "\""));
        }
        check("钉MIXIN-JSON client 数组缺失（OrderMachineScreenMixin/ScreenWidgetInvoker——专用服触 client 类=服崩）",
                src.contains("\"client\"") && src.contains("\"OrderMachineScreenMixin\"")
                        && src.contains("\"ScreenWidgetInvoker\""));
    }

    private static void pinRefmap(Path refmap) {
        if (refmap == null) {
            VIOLATIONS.add("钉REFMAP-KV-WP5 refmap 路径缺失（args[2]）");
            return;
        }
        String src = readOrNull(refmap, null, "钉REFMAP-KV-WP5");
        if (src == null) {
            return;
        }
        String[][] anchors = {
                {PKG + "/adapter/mixin/BellMenuItemMixin",
                        "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
                        "Lcom/mastermarisa/maid_restaurant/item/BellMenuItem;m_6225_(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"},
                {PKG + "/adapter/mixin/OrderMachineScreenMixin", "init()V",
                        "Lcn/breezeth/ordertocook/screen/OrderMachineScreen;m_7856_()V"},
                {PKG + "/adapter/mixin/OrderMachineScreenMixin", "containerTick()V",
                        "Lcn/breezeth/ordertocook/screen/OrderMachineScreen;m_181908_()V"},
                {PKG + "/adapter/mixin/ScreenWidgetInvoker", "addRenderableWidget",
                        "Lnet/minecraft/client/gui/screens/Screen;m_142416_(Lnet/minecraft/client/gui/components/events/GuiEventListener;)Lnet/minecraft/client/gui/components/events/GuiEventListener;"},
        };
        String[] sections = src.split("\"data\"");
        check("钉REFMAP-KV-WP5 段结构漂移（mappings+data 双段切分面——恰 2 段）", sections.length == 2);
        for (String[] a : anchors) {
            String entry = "\"" + a[1] + "\": \"" + a[2] + "\"";
            int inMappings = sections.length > 0 ? countOcc(sections[0], entry) : 0;
            int inData = sections.length > 1 ? countOcc(sections[1], entry) : 0;
            check("钉REFMAP-KV-WP5 锚缺失/错别名/owner 漂移/双段不同构：" + a[1]
                    + "（mappings+data.searge 双段各恰 1——WP5-R1 T1 owner=宿主类本体，MemberInfo.attach 生产铁律；M46 owner 回潮/M47 删 data 段条目必红）",
                    inMappings == 1 && inData == 1);
        }
    }

    /** 钉LANG-WP5：收款栏 lang 资源钉（WP5-R1 T8——两键×两文件 string-contains；M60 删任一键必红）。 */
    private static void pinLang(Path langDir) {
        if (langDir == null) {
            VIOLATIONS.add("钉LANG-WP5 lang 目录缺失（args[3]——收款栏键面钉全谱记红）");
            return;
        }
        for (String file : new String[]{"en_us.json", "zh_cn.json"}) {
            String src = readOrNull(langDir.resolve(file), null, "钉LANG-WP5");
            if (src == null) {
                continue;
            }
            check("钉LANG-WP5 键缺失：" + file + "（collect_bar_loading/collect_bar——CollectBarClient 键面逐字对拍，缺键渲染键串金额不可见）",
                    src.contains("\"gui.maid_restaurant_business.collect_bar_loading\"")
                            && src.contains("\"gui.maid_restaurant_business.collect_bar\""));
        }
    }

    // ============ 基础设施 ============

    private static void check(String name, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(name);
        }
    }

    private static String readOrNull(Path root, String rel, String pin) {
        if (root == null) {
            VIOLATIONS.add(pin + " src 根缺失（args[0]——接线钉全谱记红）");
            return null;
        }
        Path p = rel == null ? root : root.resolve(rel);
        try {
            return Files.readString(p);
        } catch (IOException e) {
            VIOLATIONS.add(pin + " 文件读取失败：" + p);
            return null;
        }
    }

    /**
     * 片段包含断言（T9 注释滤层对齐 F-9224 同族——注释行剔除后 join contains：片段语义保留，
     * 注释化关键行不再骗绿=R8/R20 假绿源族；行注释整行剔/行中段不剥=字符串字面量安全面）。
     */
    private static boolean containsFragment(List<String> body, String fragment) {
        return String.join("\n", commentFilteredLines(String.join("\n", body))).contains(fragment);
    }

    /**
     * 子串出现计数（T9 注释滤层对齐——原 Wp4 countLines 同源形态；refmap 双段判据等 JSON 面
     * 零注释=行为不变，Java 面注释化行不再计入）。
     */
    private static int countOcc(String src, String fragment) {
        int n = 0;
        for (String l : commentFilteredLines(src)) {
            int idx = 0;
            while ((idx = l.indexOf(fragment, idx)) >= 0) {
                n++;
                idx += fragment.length();
            }
        }
        return n;
    }

    /**
     * 块注释状态机行滤（Wp1/Wp4 同款状态机——selfCheck 独立 main 各持私有副本先例；
     * R2-fix F-9234：状态机直接作用于 raw 不预 trim，剥注后保原缩进行回填〔out.add(line)
     * 替代原 out.add(raw)〕——多行片段锚 face 缩进保持+行内块注释剥净两目标同时成立；
     * 整行注释/剥空判定用 trim 后值。Wp4 trim 等值面各自独立）。
     */
    private static List<String> commentFilteredLines(String src) {
        List<String> out = new ArrayList<>();
        boolean inBlockComment = false;
        for (String raw : src.split("\n", -1)) {
            String line = raw; // 不预 trim——块注释剥除按原位，保留前导缩进
            if (inBlockComment) {
                int end = line.indexOf("*/");
                if (end < 0) {
                    continue;
                }
                inBlockComment = false;
                line = line.substring(end + 2);
            }
            while (true) {
                int start = line.indexOf("/*");
                if (start < 0) {
                    break;
                }
                int end = line.indexOf("*/", start + 2);
                if (end >= 0) {
                    line = line.substring(0, start) + line.substring(end + 2);
                } else {
                    line = line.substring(0, start);
                    inBlockComment = true;
                    break;
                }
            }
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("//")) {
                continue;
            }
            out.add(line); // 剥注后保原缩进行（多行片段锚 face 缩进保持+行内块注释剥净——R2-fix F-9234）
        }
        return out;
    }

    /** 花括号深度法方法体提取（Wp3/Wp4 同源形态——签名行起，深度归零止）。 */
    private static List<String> methodBody(String src, String signature) {
        List<String> lines = src.lines().toList();
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(signature)) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean opened = false;
        List<String> body = new ArrayList<>();
        for (int i = start; i < lines.size(); i++) {
            String line = lines.get(i);
            body.add(line);
            for (char c : line.toCharArray()) {
                if (c == '{') {
                    depth++;
                    opened = true;
                } else if (c == '}') {
                    depth--;
                }
            }
            if (opened && depth <= 0) {
                return body;
            }
        }
        return body;
    }
}
