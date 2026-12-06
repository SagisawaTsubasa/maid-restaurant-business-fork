package com.icewolf.maidrestaurant.business.adapter.ledger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.nbt.CompoundTag;

/**
 * V5neo-WP5 结算面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp5} 任务跑）。
 * 形态沿 SelfCheckV5Wp1-Wp4 方法学；红拍纪律=R23 副本制（变异只落临时副本，源文件与构建
 * 产物零接触）。args[0]=src/main/java 根、args[1]=maid_restaurant_business.mixins.json、
 * args[2]=lang 目录、args[3]=OTC 交付 jar（F1 jar 漂移钉——ZipFile 常量池字节级）。
 *
 * <p>防护面如实声明（R21，R1-fix G 主题升级后逐钉口径）：本钉覆盖 ①F-9090 修复面=
 * <b>行为钉</b>（ShopLedger.escrowEarnings put-once：首挂成真/二挂拒/二挂不叠账）+<b>源钉</b>
 * （escrowOrder 捕获臂行序+J1 createOrder 双臂序）；②托管活动门行为钉（R3-fix T1×T6/F-8247
 * 缺口①重构：<b>hasEscrowEntry 全态矩阵</b> F-8241——ORDER/PACKED/pending+维配真/无单假/
 * 维不配假/settle 后假+<b>isActivePackage 活动态矩阵</b> A5/F-8228 补三格：PACKED 真/pending
 * 假/settle(pending)==null 拒收——删态判据全钉仍绿病灶除根；machineDimOf 维度读取；canUnpack
 * 形态 B 源钉+scanExpired 条目维钟接线 T5/F-8246）；③三截断网关源钉（truncateOtcPayout
 * 直吞臂先行+幂等表直记+标脏+<b>P3b/P3c 序断言极性钉死</b> G1/F-8234：unroutable↔record
 * 区间首个 return false 且无 return true、同单重复拒后 return true——两反向臂互换/取反即红；
 * machineByNbt 精确 TAG_LONG+负向禁形 TAG_ANY_NUMERIC+身份核序 H1/F-8238）；④三截断宿主源钉
 * （三 @WrapOperation 计数+<b>三锚抑制存在与识别序</b> B1/F-8229：trySubmitDelivery 注解行
 * 计数=2〔Wrap+Inject〕/锚二锚三注解行=1/suppress helper isActivePackage 门行&lt;命中行=
 * 「无条件 cancel」禁形；锚二显式 PASS）+铃单拆包双入口+<b>护栏 catch 计数与保币臂序</b>
 * E1/F-8232（Bag catch=6〔F-9361 按钉P4i 现值恰 6 改述〕/Box≥1/Bell≥1/Screen≥2；wrap helper catch 内 original.call）；⑤袋增补
 * 源钉（isActivePackage 门→foodsOk 判型门→标记写序断言 D1/F-8231——「标记无条件写」变异即红；
 * bell-pack-no-foods WARN 观测腿）；⑥铃单改道源钉（产单直调+两处订正+机字段盖章+escrowOrder
 * 扣款+<b>拆包八点序</b>：isActivePackage→canUnpack→machineDimOf→dim_mismatch→package_corrupt
 * →settle→emit(shopLevel)→shrink——A3/A4/D2/F-8228/F-8231 拒拆臂全部 settle 前置；emit 对空
 * stack 早退防回归）+<b>C1 非订单铃门序</b>（instanceof OrderBellBlockEntity 行&lt;resolvePairedMachine
 * 行）+<b>extractFoods 两跳过 WARN 文案锚</b> D3/F-8235；⑦Router PACKED 接线源钉+<b>COMPLETED
 * 托管门序</b> B2/F-8229（completed-gate 行&lt;COMPLETED/EXPIRED 分流行+门内 return 存在=
 * continue-through 变异即红）；⑧注册面（wire v13+三载荷行+主类 addListener+<b>mixins.json Gson
 * 结构钉</b> G2/F-8234：required==true/defaultRequire==1/client 精确四件（钉P8g——T8/F-9249
 * 头注诚实化沿革：旧「八件/两件」为 WP4 时点失真句；055 批 A-4 各增一件=WaiterLicenseItemZoneMixin/
 * WaiterLicenseScreenZoneMixin；工作区批 C-1 再增两件=ZoneSelectionSlotForceMixin/
 * ChefLicenseBaubleSnapshotMixin，其快照件随厨师三段回归批 2026-12-06 退役〔mixins 节
 * 现 16 件〕）；mixins 件数精确集钉 P8f2 已退役（055d 用户裁砍钉
 * 2026-12-05——点检查不新增不维护，mixin 完整性改由 runServer distinct Mixing 门承担，
 * 禁新钉替代）
 * package 现值——「绿而坏」三类变异全红+P8h/P8i 整行锚+S2C 反射桥四参 I1/F-8236+收款补偿
 * uncollectEarnings 行 J2/F-8239）；⑨lang 双文件键面（钉P9 现值 16 键——F-9361 改述 G5/I2）+<b>CollectNetwork
 * 中文消息字面量负向禁形</b>；⑩F1 jar 漂移钉（交付 jar 内 OrderMachineScreen.class 常量池
 * 字节含 init/containerTick/OrderMachineScreenHandler——OTC 换版删方法漂移即红）。
 * <b>不可静态钉面</b>（残余，防线=runServer 集成门/真机清单）：mixin 生产形态 apply（common
 * 十六件 apply=ServerStarted 双证据线强制加载保证〔055d +1 ChefCookStepYieldMixin；厨师三段回归批 2026-12-06 -1 退役 ChefLicenseBaubleSnapshotMixin；件数以 runServer distinct Mixing 门为准——钉P8f2 退役〕
 * ——LedgerEventRouter 补货卡接线+画区接线+厨师完工让位接线三自检线（RestockOrderProcessor
 * +ZoneSelectionHandler+MaidExecuteCookStepTask 三 forName 强载——补货卡腿钉055-APPLY-EVIDENCE
 * 码面锚，Wp4；画区/让位两腿=T5/055d 先例锚零随动、宣称面=类加载在位，apply 面由 runServer
 * Mixing 日志行承担）+runServer 16/16 日志面双锚〔055d 起口径 17/17（16/16 史值），
 * 厨师三段回归批 2026-12-06 退役 ChefLicenseBaubleSnapshotMixin 回归 16/16——
 * v5-inject-055c R1-fix T5 5a 补画区接线强载线——force 腿（ZoneSelectionSlotForceMixin）
 * apply 自此有 runServer 日志面，「16/16」宣称变真；v5-inject-055 R1-fix「runServer 只证」
 * 旧句与 force=False 证据缺口一并闭合〕；client 节四件专用服不 apply
 * =dedicated 服正确形态；client apply 运行证据=OrderMachineScreenMixin F2 INFO 行真机留证
 * 照旧）、OTC giveCoins 真截断
 * 端到端、铃单真机全链（点单→扣款→机线→打包→送达→跨维拆包到账）、收款栏真 GUI 点击、
 * collectEarnings→拆币发放端到端、护栏异常放行的运行期证明、jar 字节包含≠方法表语义解析
 * （防同名字段混淆不足——残余=审查轮反编译语义核）。</p>
 *
 * <p>红变异逐钉命名（R20；R23 副本制）：P1m=escrow put-once 退回 merge-sum；P2m=entryInDim
 * 删维腿（维不配格红）；P2n=hasEscrowEntry 误复用活动态判据（pending 真格红）；P2m4=
 * isActivePackage 删态判据（PACKED/pending 格红——F-8247 缺口①）；P3m=直吞臂挪后/删标脏/删配对门；
 * P3n=P3b 区间 return false→true（不可路由变吞付）/P3o=同单重复拒 return true→false/
 * P3p=两臂互换；P3q=TAG_LONG 退回 ANY_NUMERIC/P3r=删身份核行；P3s=giveCoinsLongSafe 退 void；
 * P4m=删任一 @WrapOperation/回植 finishUsingItem；P4n=删任一抑制锚（注解计数失守）/
 * P4o=suppress helper 门行下沉至命中行后（无条件 cancel 形）；P4p=删一处 catch（计数≠3）/
 * P4q=wrap catch 内 original.call 换 return（不保币）；P5m=augment 换密 tryPlateOrder 锚/
 * 删门行/P5n=标记写挪出 foodsOk 门（序红）/P5o=删 bell-pack-no-foods WARN；P6m=shrink 挪回
 * emit 前/删盖章行/P6n=emit 回植 level（A4 回退）/P6o=dim_mismatch 或 package_corrupt 挪到
 * settle 后（拒拆臂时序破坏）/P6p=删 C1 铃门（序红）/P6q=删任一 extract-skip WARN 文案；
 * P7m=删 markPacked 接线行/P7n=删 completed-gate 门行或门内 return（序红）；P8m=WireVersion
 * 改串（mixins.json 删新件变异自 055d 起无静态钉=P8f2 退役残余，防线=runServer distinct
 * Mixing 门——R21②登记）/P8n=common 移 client（P8g client 四件精确集红）/P8o=required:false 或
 * defaultRequire:0/P8p=删 uncollectEarnings 行或反射退三参；P9m=lang 删键/P9n=回植中文字面量
 * （负向禁形红）；F1m=args[3] 换缺失 jar 或删 OrderMachineScreen.class 条目。负向探针
 * （坏档注入类）零新增——本钉全为正向不变量+源锚，R22 合规（生产 ServerStarted 自检面
 * 不挂本类）。</p>
 *
 * <p>判断书-R1-fix 钉面增补（2026-12-04 v5-inject-055 修复轮，两钉落 pin055A4ClientFace）：
 * 钉055-A4-MIXIN-FILES（两个新 mixin 类文件存在性钉——M-R1e 副本树删任一类文件而 JSON 条目
 * 保留即红；与钉P8g client JSON 集合钉构成「名字+类文件在位」配对——mixins 节集合钉
 * P8f2 已退役=055d，同型缺口防线=runServer distinct Mixing 门）/钉055-FROMTO-PLUS1
 * （fromTo max 三分量尾随 +1 整行各恰 1——M-R2a 删 z 分量 +1/M-R2b x 分量 +1 改 +2 即红；
 * block 坐标含 max 块 AABB 须到 max+1）。锚现值=修后码面实取（「以实取订正窗口」条款——
 * z 分量行 fork 形态尾=+1);，判断书预标逗号形按实取订正）。宣称面（R21①）=存在性钉+源文本
 * 在位性钉。</p>
 */
public final class SelfCheckV5Wp5 {

    private static final List<String> VIOLATIONS = new ArrayList<>();

    private static final UUID TEST_BUYER = UUID.fromString("5f2e4c9a-1111-4222-8333-444455556666");

    public static void main(String[] args) throws Exception {
        Path srcRoot = Path.of(args[0]);
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;
        Path langDir = args.length > 2 ? Path.of(args[2]) : null;
        Path otcJar = args.length > 3 ? Path.of(args[3]) : null;

        Path gateway = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/ledger/SettlementGateway.java");
        Path redirect = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/compat/otc/BellOrderRedirect.java");
        Path bagMixin = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/TakeoutBagItemMixin.java");
        Path boxMixin = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/TakeoutBoxBlockEntityMixin.java");
        Path bellMixin = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/BellMenuItemMixin.java");
        Path screenMixin = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/OrderMachineScreenMixin.java");
        Path invoker = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/ScreenWidgetInvoker.java");
        Path router = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/ledger/LedgerEventRouter.java");
        Path payment = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/ledger/PlayerOrderPayment.java");
        Path earning = srcRoot.resolve("com/icewolf/maidrestaurant/business/domain/ledger/EarningLedger.java");
        Path wire = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/network/WireVersion.java");
        Path collectNet = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/network/CollectNetwork.java");
        Path bridge = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/network/CollectBarBridge.java");
        Path mainCls = srcRoot.resolve("com/icewolf/maidrestaurant/business/MaidRestaurantBusiness.java");
        Path collectClient = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/client/CollectBarClient.java");

        pinF9090Behavior(earning, payment);
        pinActiveGate(payment);
        pinGateway(gateway);
        pinBagMixin(bagMixin);
        pinBoxMixin(boxMixin);
        pinRedirect(redirect, bellMixin);
        pinRouterPacked(router);
        pinRefunds(srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/ledger/PlayerRefunds.java"), payment);
        pinRegistration(wire, collectNet, bridge, mainCls, mixinsJson, screenMixin, invoker, collectClient);
        pinLang(langDir, collectNet);
        pinOtcJar(otcJar);
        pin055A4ClientFace(srcRoot);

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp5 GREEN (0 violations) —— WP5 结算面判别钉全过");
            return;
        }
        System.out.println("SelfCheckV5Wp5 RED (" + VIOLATIONS.size() + " violations):");
        for (String v : VIOLATIONS) {
            System.out.println("  - " + v);
        }
        System.exit(1);
    }

    // ============ 钉P1：F-9090 put-once 行为+捕获臂源钉 ============

    /** P1m 变异：escrow put-once 退回 merge-sum → 二挂返 true/叠账 → 本钉红。 */
    private static void pinF9090Behavior(Path earning, Path payment) throws IOException {
        ShopLedger s = new ShopLedger();
        if (!s.escrowEarnings("wp5-po", 10L)) {
            VIOLATIONS.add("钉P1a escrow 首挂被拒（put-once 形态失守）");
        }
        if (s.escrowEarnings("wp5-po", 5L)) {
            VIOLATIONS.add("钉P1b escrow 同单二挂未拒（put-once 缺失——F-9090 回归）");
        }
        // 二挂不叠账观测面：挂账行值=首挂 10（merge-sum 叠加形态=15 即红；escrow 不入 earned
        // ——available 恒 0，可用余额断言无区分力，refundEscrow 行值=唯一观测口）
        if (s.refundEscrow("wp5-po") != 10L) {
            VIOLATIONS.add("钉P1c escrow 二挂叠账（挂账行值≠10——R13 守恒）");
        }
        // 捕获臂源钉（调用侧回退腿——行为面不可 headless 钉，源锚登记 R21 残余）
        List<String> escrowBody = methodBody(payment,
                "public static boolean escrowOrder(ServerLevel level, net.minecraft.server.level.ServerPlayer buyer,");
        if (escrowBody == null) {
            VIOLATIONS.add("钉P1d escrowOrder 方法体定位失败（签名漂移）");
        } else {
            int guard = indexOfFragment(escrowBody, "entries.containsKey(orderId)");
            int consume = indexOfFragment(escrowBody, "tryConsumeWithChange");
            int capture = indexOfFragment(escrowBody, "if (!ledger.escrowEarnings(orderId, amount))");
            int refund = indexOfFragment(escrowBody, "CoinUtils.giveCoins(buyer, amount)");
            int create = indexOfFragment(escrowBody, "if (!escrow.createOrder(orderId, amount, tipAmount, buyer.getUUID(),");
            int createRefund = indexOfFragment(escrowBody, "ledger.refundEscrow(orderId)");
            check("钉P1d escrowOrder 捕获臂序失守（拒重→扣款→挂账捕获→giveCoins 回退→createOrder 捕获→refundEscrow——J1/F-8237 两回退腿缺一不可）",
                    guard >= 0 && consume >= 0 && capture >= 0 && refund >= 0 && create >= 0 && createRefund >= 0
                            && guard < consume && consume < capture && capture < refund && refund < create
                            && create < createRefund);
        }
        check("钉P1e EarningLedger put-once 拒臂缺失（containsKey 拒+WARN 行）",
                hasExactLine(earning, "if (escrow.containsKey(orderId)) {")
                        && fileContains(earning, "put-once，同单已有挂账行"));
    }

    // ============ 钉P2：hasActiveOrder/isActivePackage 活动门行为 ============

    /**
     * R3-fix T1×T6 重构（F-8241+F-8247 缺口①）：hasActiveOrder 删除后矩阵迁移——hasEscrowEntry
     * 全态矩阵+isActivePackage 活动态矩阵补三格（PACKED 真/pending 假/settle(pending)==null）
     * ——删 isActivePackage 态判据全钉仍绿病灶除根。P2m 变异=entryInDim 删维腿→维不配格红；
     * P2n 变异=hasEscrowEntry 误复用活动态判据→pending 真格红；P2m4 变异=isActivePackage 删
     * 态判据→PACKED/pending 格红；P2q 变异=scanExpired 退回全局 now→序红。
     */
    private static void pinActiveGate(Path payment) throws IOException {
        PlayerOrderPayment escrow = new PlayerOrderPayment();
        escrow.createOrder("wp5-ao", 100, 0, TEST_BUYER, "Alice", 123L, "minecraft:overworld", 500L);
        // hasEscrowEntry 全态矩阵（T1/F-8241——存在+维配，含 pending；P2a/P2b/P2c）
        if (!escrow.hasEscrowEntry("wp5-ao", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2a hasEscrowEntry ORDER+维配未识别（全态判据失守）");
        }
        if (escrow.hasEscrowEntry("wp5-none", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2b hasEscrowEntry 无单误真");
        }
        if (escrow.hasEscrowEntry("wp5-ao", "minecraft:the_nether")) {
            VIOLATIONS.add("钉P2c hasEscrowEntry 维不配误真（T1/F-8245 维度门失守——entryInDim 维腿删除变异即红）");
        }
        // isActivePackage 活动态矩阵（A5/F-8228 保持——跨维撞键误认领防线；P2i/P2j/P2k）
        if (!escrow.isActivePackage("wp5-ao", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2i isActivePackage ORDER+维配未识别");
        }
        if (escrow.isActivePackage("wp5-ao", "minecraft:the_nether")) {
            VIOLATIONS.add("钉P2j isActivePackage 维不配误真（袋面维度匹配门失守——跨维撞键误认领复活）");
        }
        if (escrow.isActivePackage("wp5-none", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2k isActivePackage 无单误真");
        }
        // machineDimOf 维度读取（A2/F-8228 settle 前置读取出口；P2l/P2m2）
        if (!"minecraft:overworld".equals(escrow.machineDimOf("wp5-ao"))) {
            VIOLATIONS.add("钉P2l machineDimOf 维度读取失守（条目 machineDim 未达）");
        }
        if (escrow.machineDimOf("wp5-none") != null) {
            VIOLATIONS.add("钉P2m2 machineDimOf 无单非 null（A3 拒拆臂前置读取面失守）");
        }
        // PACKED 真/pending 假两格（T6 缺口①——原 P2h 只锚 machineDim.equals，删态判据全钉仍绿病灶除根）
        escrow.markPacked("wp5-ao", "minecraft:overworld");
        if (!escrow.isActivePackage("wp5-ao", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2c2 isActivePackage PACKED 态未识别（活动态判据判别力缺口——F-8247①）");
        }
        // 源钉+行为格：canUnpack 形态 B（T5/F-8246——STATE_PACKED 门+levelByDim 条目维；
        // server=null→维度不在册让位臂=true=「PACKED 才让位」状态门可测；ORDER 态=状态门 false；
        // 须在 settle 前调——settle 删全局条目后 canUnpack 恒 false）
        check("钉P2d canUnpack 方法体失守（T5 形态 B——STATE_PACKED 门+levelByDim 条目维取钟）",
                containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean canUnpack(String orderId, MinecraftServer server) {"), "STATE_PACKED")
                        && containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean canUnpack(String orderId, MinecraftServer server) {"), "levelByDim(server, e.machineDim)"));
        PlayerOrderPayment orderEntry = new PlayerOrderPayment();
        orderEntry.createOrder("wp5-cu", 50, 0, TEST_BUYER, "Alice", 123L, "minecraft:overworld", 500L);
        if (orderEntry.canUnpack("wp5-cu", null)) {
            VIOLATIONS.add("钉P2d2 canUnpack ORDER 态误真（状态门失守——PACKED 才可拆/让位）");
        }
        if (!escrow.canUnpack("wp5-ao", null)) {
            VIOLATIONS.add("钉P2d3 canUnpack PACKED+维度不在册未让位（A3 dim_mismatch 终结臂前提失守）");
        }
        // pending 格：load 路径构造 STATE_REFUND_FULL_PENDING 条目（退款待联动期不可拆不可再入账）
        CompoundTag pendingRoot = new CompoundTag();
        CompoundTag pendingAll = new CompoundTag();
        CompoundTag pe = new CompoundTag();
        pe.putInt("amount", 30);
        pe.putUUID("buyer", TEST_BUYER);
        pe.putInt("state", PlayerOrderPayment.STATE_REFUND_FULL_PENDING);
        pe.putString("machineDim", "minecraft:overworld");
        pe.putLong("expiry", 900L);
        pendingAll.put("wp5-pend", pe);
        pendingRoot.put("entries", pendingAll);
        PlayerOrderPayment loadedPending = PlayerOrderPayment.load(pendingRoot, null);
        if (loadedPending.isActivePackage("wp5-pend", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2n2 isActivePackage pending 态误真（活动态判据缺口——F-8247①）");
        }
        if (!loadedPending.hasEscrowEntry("wp5-pend", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2h2 hasEscrowEntry pending 态未识别（全态判据失守——F-8241 托管门前提；误复用活动态判据变异即红）");
        }
        // settle(pending)==null 格（T6 缺口①第三格——pending 条目被结算吞店账 escrow 行防线）
        if (loadedPending.settle("wp5-pend") != null) {
            VIOLATIONS.add("钉P2n3 settle(pending) 非拒收（pending 条目被结算吞店账 escrow 行——R2-fix E 布防失守）");
        }
        // settle 正常格+settle 后假格（防误拆面保持；P2e/P2f/P2f2）
        if (escrow.settle("wp5-ao") == null) {
            VIOLATIONS.add("钉P2e settle 拆包确认未返条目");
        }
        if (escrow.hasEscrowEntry("wp5-ao", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2f settle 后 hasEscrowEntry 误真（B2 托管门「拆包后门不过」前提失守）");
        }
        if (escrow.isActivePackage("wp5-ao", "minecraft:overworld")) {
            VIOLATIONS.add("钉P2f2 settle 后 isActivePackage 误真（B2 托管门「拆包后门不过」前提失守）");
        }
        // 源钉：entryInDim 维腿单源（P2m 变异=删维腿→P2c 维不配格红）
        check("钉P2g entryInDim 方法体维匹配判据缺失（machineDim.equals(dim) 行——T1/F-8245 单源判据）",
                containsFragment(methodBodyOrEmpty(payment,
                        "    private Entry entryInDim(String orderId, String dim) {"), "machineDim.equals(dim)"));
        // 源钉：isActivePackage 活动态判据（P2m4 变异=删态判据→PACKED/pending 格红——F-8247① 判别力）
        check("钉P2h isActivePackage 方法体活动态判据缺失（STATE_ORDER/STATE_PACKED 两态行——A5/F-8228）",
                containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean isActivePackage(String orderId, String bagDim) {"), "STATE_ORDER")
                        && containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean isActivePackage(String orderId, String bagDim) {"), "STATE_PACKED"));
        // 源钉：scanExpired 条目维钟接线（T5/F-8246——P2q 变异=退回全局 now→序红）
        List<String> scanBody = methodBody(payment, "    private static void scanExpired(MinecraftServer server) {");
        int entryNow = scanBody == null ? -1 : indexOfFragment(scanBody, "levelByDim(server, e.machineDim)");
        int nextActionCall = scanBody == null ? -1 : indexOfFragment(scanBody, "nextAction(e, entryNow)");
        check("钉P2q 扫描条目维钟接线失守（T5/F-8246——levelByDim(条目维) 在 nextAction(e, entryNow) 之前；维度钟差漂移面回归禁形）",
                entryNow >= 0 && nextActionCall >= 0 && entryNow < nextActionCall);
    }

    // ============ 钉P3：结算网关源钉 ============

    /** P3m 变异：直吞臂挪后/删标脏/删配对门 → 源锚漂移即红；P3n/P3o/P3p=P3b/P3c 极性与互换。 */
    private static void pinGateway(Path gateway) throws IOException {
        List<String> body = methodBody(gateway,
                "    public static boolean truncateOtcPayout(ServerLevel world, ServerPlayer player, int amount,");
        if (body == null) {
            VIOLATIONS.add("钉P3a truncateOtcPayout 方法体定位失败（签名漂移）");
        } else {
            int zero = indexOfFragment(body, "amount <= 0");
            int record = indexOfFragment(body, "recordOrderIncome(orderId, amount, SOURCE_OTC)");
            int dirty = indexOfFragment(body, "machine.setChanged()");
            check("钉P3a 截断序失守（直吞臂先行→幂等表直记→标脏）",
                    zero >= 0 && record >= 0 && dirty >= 0 && zero < record && record < dirty);
            // G1/F-8234 P3b 升序断言：unroutable 臂（settle-unroutable）与幂等表直记（record）
            // 之间首个 return false 存在（不可路由=保币极性钉死）；同区间无 return true（负向
            // ——两臂互换/取反即红）
            int unroutable = indexOfFragment(body, "settle-unroutable");
            boolean p3b = false;
            boolean p3bNeg = true;
            if (unroutable >= 0 && record >= 0) {
                // 红拍实证校正（M48 轮）：区间含 machineLevel 防御臂 return false——「存在 return
                // false」判定对不可路由臂取反恒绿假绿。改首个 return 行极性（不可路由臂=区间内
                // 首个 return 行，防御臂在其后不触）：P3b=首行极性 return false；P3b2=区间无
                // return true（负向独立扫描——变异后区间含 return true 即红）
                for (int i = unroutable; i < record && i < body.size(); i++) {
                    String t = body.get(i).trim();
                    if (t.startsWith("return")) {
                        p3b = t.equals("return false;");
                        break;
                    }
                }
                for (int i = unroutable; i < record && i < body.size(); i++) {
                    if (body.get(i).trim().equals("return true;")) {
                        p3bNeg = false;
                        break;
                    }
                }
            }
            check("钉P3b 不可路由臂极性失守（settle-unroutable 与 recordOrderIncome 之间首个 return false——保币极性）", p3b);
            check("钉P3b2 不可路由区间负向失守（同区间出现 return true=吞付形——两臂互换/取反禁形）", p3bNeg);
            // G1/F-8234 P3c 升序断言：幂等拒吞付臂（同单重复拒文案）之后存在 return true
            int dup = indexOfFragment(body, "同单重复拒");
            boolean p3c = false;
            if (dup >= 0) {
                // 红拍实证校正（M49 轮）：dup 后扫描至方法尾会命中截断记账成功臂 return true——
                // 「存在 return true」判定对幂等拒臂取反恒绿假绿。改首个 return 行极性（幂等拒
                // 臂=dup 后首个 return 行，成功臂在其后不触）
                for (int i = dup; i < body.size(); i++) {
                    String t = body.get(i).trim();
                    if (t.startsWith("return")) {
                        p3c = t.equals("return true;");
                        break;
                    }
                }
            }
            check("钉P3c 幂等拒吞付臂极性失守（同单重复拒后 return true——不双发）", p3c);
        }
        List<String> nbtBody = methodBody(gateway,
                "    private static OrderMachineBlockEntity machineByNbt(@Nullable MinecraftServer server, CompoundTag nbt) {");
        if (nbtBody == null) {
            VIOLATIONS.add("钉P3d machineByNbt 方法体定位失败（签名漂移）");
        } else {
            int dim = indexOfFragment(nbtBody, "order_machine.dimension");
            int loaded = indexOfFragment(nbtBody, "isLoaded");
            int instance = indexOfFragment(nbtBody, "instanceof OrderMachineBlockEntity machine");
            int identity = indexOfFragment(nbtBody, "nbtId != machine.getMachineId()");
            int paired = indexOfFragment(nbtBody, "isLockedPairing");
            check("钉P3d 机址解析序失守（袋面维度→isLoaded 纯查询→instanceof→身份核→isLockedPairing 锁定配对门——R16/H1·F-8238）",
                    dim >= 0 && loaded >= 0 && instance >= 0 && identity >= 0 && paired >= 0
                            && dim < loaded && loaded < instance && instance < identity && identity < paired);
            // H1/F-8238 判型精度（P3q 变异=TAG_LONG 退回 ANY_NUMERIC 即红——负向禁形）
            check("钉P3g 机址判型精度失守（精确 TAG_LONG 在+TAG_ANY_NUMERIC 禁形——静默截断装正常病灶）",
                    containsFragment(nbtBody, "CompoundTag.TAG_LONG")
                            && !containsFragment(nbtBody, "CompoundTag.TAG_ANY_NUMERIC"));
        }
        check("钉P3e SOURCE_OTC 单源常量缺失", fileContains(gateway, "public static final String SOURCE_OTC"));
        // J2/F-8239 契约收紧钉（P3s 变异=退 void 即红）
        check("钉P3f giveCoinsLongSafe 拆币面缺失（判据⑥ long 分块+返回实发数额——F-8239 契约收紧）",
                fileContains(gateway, "public static long giveCoinsLongSafe(ServerPlayer player, long amount)"));
    }

    // ============ 钉P4：三截断宿主+三锚抑制+护栏源钉 ============

    /**
     * P4m 变异：删任一 @WrapOperation（计数≠3）/回植 finishUsingItem → 红；P4n=删抑制锚；
     * P4o=suppress 门行下沉；P4p=删 catch；P4q=catch 内 original.call 换 return。
     */
    private static void pinBagMixin(Path bagMixin) throws IOException {
        // R3-fix T6/F-8247 缺口②：补 @WrapOperation 注解计数（新增第 4 个 wrap 变异即红；
        // 原实现只查方法名=标签宣称「恰 3」与实现脱节的病灶除根）
        check("钉P4a 三截断 @WrapOperation 计数失守（恰 3——boom×2+找零禁拦=逐点 wrap 纪律+T6 注解计数；抑制锚=单行 @Inject 形态由钉P4g 计数）",
                fileContains(bagMixin, "method = \"completeDelivery\"")
                        && fileContains(bagMixin, "method = \"settleDirectly\"")
                        && fileContains(bagMixin, "SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)")
                        && hasExactLineCount(bagMixin, "method = \"trySubmitDelivery\",", 1)
                        && hasExactLineCount(bagMixin, "method = \"completeDelivery\",", 1)
                        && hasExactLineCount(bagMixin, "method = \"settleDirectly\",", 1)
                        && countFragment(bagMixin, "@WrapOperation(") == 3);
        check("钉P4b V4 双入口退役禁形（完单面随托管链退役不迁——注解锚级负向，javadoc 引名不触）",
                !fileContains(bagMixin, "method = \"finishUsingItem\""));
        check("钉P4c 回退臂缺失（不可路由 original 保币）",
                fileContains(bagMixin, "original.call(player, amount)"));
        check("钉P4d 拆包双入口缺失（use/interactLivingEntity HEAD——潜行+铃单袋）",
                hasExactLineCount(bagMixin, "@Inject(method = \"use\", at = @At(\"HEAD\"), cancellable = true)", 1)
                        && hasExactLineCount(bagMixin, "@Inject(method = \"interactLivingEntity\", at = @At(\"HEAD\"), cancellable = true)", 1)
                        && fileContains(bagMixin, "BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)"));
        // R3-fix T2×T6：P4e 语义收窄=客户端识别面（服务端臂标记门已内移）；P4f 锚随 T2 修法
        // 文本同步（识别单源内移——服务端臂无标记门，entry 权威在 tryUnpackBellPackage）
        check("钉P4e 客户端识别面缺失（TAG_BELL_PACKAGE 标记读——T2 识别内移后客户端预测臂唯一读点）",
                fileContains(bagMixin, "BellOrderRedirect.TAG_BELL_PACKAGE"));
        // 判别力补强：单锚注释不阻「回植标记门」变异（注释仍在=假绿）——补行级计数腿：
        // 两入口服务端臂=纯 sneak 门恰 2（回植 `|| !mrb$isBellPackage(stack)` 复合门即行变红）
        check("钉P4f 服务端识别单源缺失（T2/F-8242 识别内移——服务端臂无标记门，entry 权威在 tryUnpackBellPackage）",
                fileContains(bagMixin, "服务端识别=tryUnpackBellPackage 内 isActivePackage 权威单源")
                && hasExactLineCount(bagMixin, "if (!user.isShiftKeyDown()) {", 2));
        // B1/F-8229 三锚抑制存在钉（P4n 变异=删任一抑制锚 → 注解计数红）
        check("钉P4g 三锚抑制存在失守（trySubmitDeliveryFromEntityUse/trySpawnDeliveryWhenNearby HEAD cancellable 各恰 1——原生完成路径封锁面）",
                hasExactLineCount(bagMixin, "@Inject(method = \"trySubmitDelivery\", at = @At(\"HEAD\"), cancellable = true)", 1)
                        && hasExactLineCount(bagMixin, "@Inject(method = \"trySubmitDeliveryFromEntityUse\", at = @At(\"HEAD\"), cancellable = true)", 1)
                        && hasExactLineCount(bagMixin, "@Inject(method = \"trySpawnDeliveryWhenNearby\", at = @At(\"HEAD\"), cancellable = true)", 1)
                        && hasExactLineCount(bagMixin, "if (mrb$suppressNativeComplete(world, player, stack)) {", 3));
        check("钉P4g2 锚二显式 PASS 缺失（cir.cancel 对引用返回类型=null 外溢禁形——宿主调用方 return result 面）",
                fileContains(bagMixin, "cir.setReturnValue(InteractionResult.PASS);"));
        // B1/F-8229 识别序钉（P4o 变异=门行下沉到命中行后 → 序红=「无条件 cancel」禁形）
        List<String> suppBody = methodBody(bagMixin,
                "    private static boolean mrb$suppressNativeComplete(Level world, Player player, ItemStack stack) {");
        if (suppBody == null) {
            VIOLATIONS.add("钉P4h suppress helper 方法体定位失败（签名漂移）");
        } else {
            int serverGate = indexOfFragment(suppBody, "instanceof ServerLevel serverLevel");
            int gate = indexOfFragment(suppBody, "hasEscrowEntry(orderId, bagDim)");
            int hit = indexOfFragment(suppBody, "return true");
            check("钉P4h 抑制识别序失守（服务端门→hasEscrowEntry 全态门→命中 return true——「无条件 cancel」禁形；T1/F-8241 锚随判据同步）",
                    serverGate >= 0 && gate >= 0 && hit >= 0 && serverGate < gate && gate < hit);
        }
        // E1/F-8232+R3-fix T3/F-8243 护栏钉（P4p 变异=删一处 catch → 计数红；P4q=catch 内
        // original.call 换 return → 臂序红；T3 三锚兜底落位后 catch 恰 6=wrap 1+拆包 2+三锚 3）
        check("钉P4i Bag 护栏 catch 计数失守（E1/F-8232+T3/F-8243——wrap helper+两拆包+三锚=catch (Throwable 恰 6）",
                hasExactLineCount(bagMixin, "} catch (Throwable t) {", 6));
        // T3 三锚兜底观测腿成对钉（P4i2 变异=catch 体掏空留壳 → guardLog 计数失守；
        // 计数=6 调用点+1 方法定义=7——「mrb$guardLog(」片段含定义行）
        check("钉P4i2 Bag 护栏观测腿成对失守（T3/F-8243——guardLog 调用 6 处+定义 1 处恰 7）",
                countFragment(bagMixin, "mrb$guardLog(") == 7);
        List<String> wrapBody = methodBody(bagMixin,
                "    private static void mrb$wrapPayoutGuard(String cbName, Player player, int amount,");
        if (wrapBody == null) {
            VIOLATIONS.add("钉P4j wrap helper 方法体定位失败（签名漂移）");
        } else {
            int catchIdx = indexOfFragment(wrapBody, "catch (Throwable t)");
            int catchCall = -1;
            if (catchIdx >= 0) {
                for (int i = catchIdx + 1; i < wrapBody.size(); i++) {
                    if (wrapBody.get(i).contains("original.call(player, amount)")) {
                        catchCall = i;
                        break;
                    }
                }
            }
            check("钉P4j Wrap 护栏保币臂序失守（catch 行 < catch 内 original.call——「catch 内不保币」变异即红）",
                    catchIdx >= 0 && catchCall > catchIdx);
        }
    }

    // ============ 钉P5：袋增补源钉 ============

    /** P5m 变异：augment 换密 tryPlateOrder/删门行 → 红；P5n=标记写挪出 foodsOk 门；P5o=删 WARN。 */
    private static void pinBoxMixin(Path boxMixin) throws IOException {
        check("钉P5a augment 单点失守（tryPackOrder DataCompat.set @WrapOperation）",
                fileContains(boxMixin, "method = \"tryPackOrder\"")
                        && fileContains(boxMixin, "Lcn/breezeth/ordertocook/util/DataCompat;set(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)V"));
        check("钉P5b 装盘路径禁形（注解锚级负向——delivery 单原生被 DELIVERY_REQUIRES_PACKAGING 挡在 plate 面；javadoc 引名不触）",
                !fileContains(boxMixin, "method = \"tryPlateOrder\""));
        check("钉P5d 原样放行臂缺失（原生袋零改动——original.call 恒达）",
                fileContains(boxMixin, "original.call(bag, bagNbt)"));
        check("钉P5c2 袋面识别门缺失（isActivePackage 权威——A5/F-8228 袋面维度匹配）",
                fileContains(boxMixin, "isActivePackage(orderId,"));
        // D1/F-8231 序断言（P5n 变异=标记写挪出 foodsOk 门 → 序红）
        List<String> augBody = methodBody(boxMixin,
                "    private void mrb$augmentBellBag(ItemStack bag, CompoundTag bagNbt, Operation<Void> original) {");
        if (augBody == null) {
            VIOLATIONS.add("钉P5c augment 方法体定位失败（签名漂移）");
        } else {
            int gate = indexOfFragment(augBody, "isActivePackage(orderId,");
            int foodsOk = indexOfFragment(augBody, "boolean foodsOk");
            int copy = indexOfFragment(augBody, "bagNbt.put(\"FoodList\", paperNbt.getCompound(\"FoodList\").copy())");
            int mark = indexOfFragment(augBody, "bagNbt.putBoolean(BellOrderRedirect.TAG_BELL_PACKAGE, true)");
            int warn = indexOfFragment(augBody, "bell-pack-no-foods");
            check("钉P5c 增补序失守（isActivePackage 门→foodsOk 判型门→FoodList 拷贝→标记写——「标记无条件写」变异即红）",
                    gate >= 0 && foodsOk >= 0 && copy >= 0 && mark >= 0
                            && gate < foodsOk && foodsOk < copy && copy < mark);
            // R3-fix T6/F-8247 缺口③（R25② 第 2 召落地）：锚 WARN 文案本体（删 warn 留键行
            // 变异即红），键行 bell-pack-no-foods（warn 变量）降为位置副锚
            check("钉P5e 拷贝失败观测腿缺失（bell-pack-no-foods 节流 WARN——D1/F-8231；T6 锚文案本体删 warn 留键即红）",
                    warn >= 0
                            && containsFragment(augBody, "MRB$LOGGER.warn(\"[mrb] 铃单袋打包 FoodList 缺失/非节/空键"));
        }
        check("钉P5f Box 护栏 catch 缺失（E1/F-8232——augment 抛=original.call 放行）",
                hasExactLineCount(boxMixin, "} catch (Throwable t) {", 1)
                        && countFragment(boxMixin, "original.call(bag, bagNbt);") >= 2);
    }

    // ============ 钉P6：铃单改道源钉 ============

    /**
     * P6m 变异：shrink 挪回 emit 前（行序钉红）/删盖章行 → 红；P6n=emit 回植 level；
     * P6o=拒拆臂挪到 settle 后；P6p=删 C1 铃门；P6q=删 extract-skip WARN。
     */
    private static void pinRedirect(Path redirect, Path bellMixin) throws IOException {
        check("钉P6a 产单直调缺失（调用≠复刻——OrderGenerator.generateWalkInOrder）",
                fileContains(redirect, "OrderGenerator.generateWalkInOrder(level, machine.getBlockPos(),"));
        check("钉P6b 两处订正面缺失（FoodList 覆写+targets 五字段）",
                fileContains(redirect, "nbt.put(\"FoodList\", foodTag)")
                        && fileContains(redirect, "nbt.putBoolean(\"Delivery\", true)")
                        && fileContains(redirect, "nbt.put(\"delivery_pos\", dpTag)")
                        && fileContains(redirect, "nbt.putInt(\"delivery_dist\", dist)")
                        && fileContains(redirect, "nbt.putInt(\"Order_Type\", dist)")
                        && fileContains(redirect, "OrderGenerator.recalcPrestigeFromNbt(nbt, machineLevel)"));
        // R3-fix T6/F-8247 缺口④：机字段盖章锚（原 id 键整行锚=T-D2 收编单源后机械重锚——
        // 2026-12-03 真机debug修复批三键盖章收编 OrderTranslator.stampOtcMachineFields 单源，
        // 内联三行退役；钉语义「机字段盖章在位」不变，写入面判别力=Wp4 钉STAMP-SINGLE 承接
        // 〔helper 定义行+id 键写点恰 1+三写点改调行各恰 1——任一写点恢复内联三行即红〕）
        check("钉P6c 机字段盖章缺失（镜像 onTake——fork 直插缺章=袋面机址失传；T-D2 收编单源改调行锚）",
                hasExactLine(redirect, "OrderTranslator.stampOtcMachineFields(level, machine, machine.getBlockPos(), nbt);"));
        check("钉P6d 扣款托管接线缺失（escrowOrder 腿 1）",
                fileContains(redirect, "PlayerOrderPayment.escrowOrder(level, buyer, orderId, price, 0, machine, expiry)"));
        check("钉P6e 纸进打单机缺失（空位预检+setChanged）",
                fileContains(redirect, "int freeSlot = firstEmptyPaperSlot(machine)")
                        && fileContains(redirect, "machine.getItems().set(freeSlot, order)")
                        && fileContains(redirect, "machine.setChanged()"));
        List<String> unpackBody = methodBody(redirect,
                "    public static boolean tryUnpackBellPackage(ServerLevel level, ServerPlayer buyer, ItemStack bag) {");
        if (unpackBody == null) {
            VIOLATIONS.add("钉P6f tryUnpackBellPackage 方法体定位失败（签名漂移）");
        } else {
            int ident = indexOfFragment(unpackBody, "escrow.isActivePackage(orderId, bagDim)");
            int gate = indexOfFragment(unpackBody, "canUnpack(orderId, level.getServer())");
            int dimOf = indexOfFragment(unpackBody, "escrow.machineDimOf(orderId)");
            int dimMismatch = indexOfFragment(unpackBody, "message.business.order.dim_mismatch");
            int corrupt = indexOfFragment(unpackBody, "message.business.order.package_corrupt");
            int settle = indexOfFragment(unpackBody, "escrow.settle(orderId)");
            int emit = indexOfFragment(unpackBody, "OrderLifecycleApi.emit(OrderLifecycleApi.Type.COMPLETED, shopLevel, buyer, bag)");
            int shrink = indexOfFragment(unpackBody, "bag.shrink(1)");
            check("钉P6f 拆包资金序失守（识别→canUnpack→machineDimOf→dim_mismatch→package_corrupt→settle→emit→shrink——两拒拆臂 settle 前置+emit 对空 stack 早退必先于吞袋）",
                    ident >= 0 && gate >= 0 && dimOf >= 0 && dimMismatch >= 0 && corrupt >= 0
                            && settle >= 0 && emit >= 0 && shrink >= 0
                            && ident < gate && gate < dimOf && dimOf < dimMismatch && dimMismatch < corrupt
                            && corrupt < settle && settle < emit && emit < shrink);
            check("钉P6g 原生袋放行臂缺失（isActivePackage 否→false 不拦——A5/F-8228 袋面维匹配单源判据）",
                    ident >= 0);
            // R3-fix T2/F-8242 交付表构建 settle 前置（序断言 R25① 形态——表构建挪到 settle 后
            // 变异即红：校验晚于结算=扣款已发生才发现坏档禁形）
            int tableBuild = indexOfFragment(unpackBody, "contains(key, CompoundTag.TAG_INT)");
            check("钉P6l 交付表构建 settle 前置缺失（T2/F-8242——精确 TAG_INT 校验先行于 escrow.settle）",
                    tableBuild >= 0 && settle >= 0 && tableBuild < settle);
        }
        // C1/F-8230 非订单铃门（P6p 变异=删门行或门挪 redirect 后 → 序红）
        List<String> useOnBody = methodBody(redirect,
                "    public static InteractionResult handleUseOn(UseOnContext context) {");
        if (useOnBody == null) {
            VIOLATIONS.add("钉P6i handleUseOn 方法体定位失败（签名漂移）");
        } else {
            int bellGate = indexOfFragment(useOnBody, "instanceof OrderBellBlockEntity");
            int resolve = indexOfFragment(useOnBody, "resolvePairedMachine");
            check("钉P6i 非订单铃门缺失或次序颠倒（C1/F-8230——门先于配对机解析；任意方块右击产单禁形）",
                    bellGate >= 0 && resolve >= 0 && bellGate < resolve);
            // R3-fix T4/F-8244 解析三态分支（P6m 变异=BLOCKED 臂退 return null → 提示键行删除/移位即红；
            // FAIL 臂提示键必须在 resolve 之后、redirect 之前）
            int resolveCall = indexOfFragment(useOnBody, "resolvePairedMachine((ServerLevel) level, restaurant)");
            int blockedKey = indexOfFragment(useOnBody, "message.business.order.machine_unreachable");
            int redirectCall = indexOfFragment(useOnBody, "redirect((ServerLevel) level, buyer, stack, resolution.machine()");
            check("钉P6m 解析三态分支失守（T4/F-8244——BLOCKED FAIL 臂提示键在 resolve 之后 redirect 之前；退 return null=静默免单禁形）",
                    resolveCall >= 0 && blockedKey >= 0 && redirectCall >= 0
                            && resolveCall < blockedKey && blockedKey < redirectCall);
        }
        // R3-fix T4/F-8244 关联候选计票前置（P6n 变异=计票行删/挪 matches 判定后 → 序红——
        // 窗口三配对翻新免单禁形）
        List<String> resolveBody = methodBody(redirect,
                "    public static MachineResolution resolvePairedMachine(ServerLevel level, RestaurantKey restaurant) {");
        if (resolveBody == null) {
            VIOLATIONS.add("钉P6n resolvePairedMachine 方法体定位失败（签名漂移——T4 三态化）");
        } else {
            int tally = indexOfFragment(resolveBody, "candidates++");
            int multiMatch = indexOfFragment(resolveBody, "if (matches > 1)");
            int unpaired = indexOfFragment(resolveBody, "Resolution.UNPAIRED");
            check("钉P6n 店键关联候选计票前置失守（T4/F-8244——candidates++ 在 matches 歧义判定前+UNPAIRED 出口在案）",
                    tally >= 0 && multiMatch >= 0 && unpaired >= 0 && tally < multiMatch);
        }
        // D3/F-8235 观测腿（P6q 变异=删任一 WARN → 文案锚计数红——R25② 锚日志文案本体）
        check("钉P6j 选菜条目跳过观测腿缺失（D3/F-8235——两处 WARN 文案锚）",
                countFragment(redirect, "铃单选菜条目无效跳过") >= 1
                        && countFragment(redirect, "铃单选菜条目无成品跳过") >= 1);
        check("钉P6h 改道宿主接线缺失（BellMenuItemMixin useOn HEAD→handleUseOn null 放行面）",
                fileContains(bellMixin, "@Inject(method = \"useOn\", at = @At(\"HEAD\"), cancellable = true)")
                        && fileContains(bellMixin, "BellOrderRedirect.handleUseOn(context)")
                        && fileContains(bellMixin, "if (result != null)"));
        // E1/F-8232 Bell 护栏
        check("钉P6k Bell 护栏 catch 缺失（E1/F-8232——reroute 抛=cir 不动放行原生）",
                hasExactLineCount(bellMixin, "} catch (Throwable t) {", 1));
        // R3-fix T5/F-8246 托管过期纸面同源（P6o 变异=expiry 退回 overworld().getGameTime()+12000 →
        // ExpiryTick 读行消失/序变即红；读行必须先于 escrowOrder 扣款调用）
        List<String> redirectBody = methodBody(redirect,
                "    private static InteractionResult redirect(ServerLevel level, ServerPlayer buyer, ItemStack stack,");
        if (redirectBody == null) {
            VIOLATIONS.add("钉P6o redirect 方法体定位失败（签名漂移）");
        } else {
            int expiryRead = indexOfFragment(redirectBody, "nbt.getLong(\"ExpiryTick\")");
            int escrowCall = indexOfFragment(redirectBody, "PlayerOrderPayment.escrowOrder(level, buyer, orderId, price, 0, machine, expiry)");
            check("钉P6o 托管过期纸面同源失守（T5/F-8246——ExpiryTick 读行在 escrowOrder 之前；overworld+12000 漂移源回归禁形）",
                    expiryRead >= 0 && escrowCall >= 0 && expiryRead < escrowCall);
        }
        // R3-fix T5/F-8246 常量删净禁形（P6o2 变异=ORDER_DURATION_TICKS 回植 → 红——半吊子回落防）
        check("钉P6o2 ORDER_DURATION_TICKS 残留禁形（T5/F-8246——常量删净，回植=overworld 旧基准复活面）",
                !fileContains(redirect, "ORDER_DURATION_TICKS"));
    }

    // ============ 钉P7：Router PACKED 接线+COMPLETED 托管门源钉 ============

    /** P7m 变异：删 markPacked 接线行 → 红；P7n=删 completed-gate 门行或门内 return → 序红。 */
    private static void pinRouterPacked(Path router) throws IOException {
        List<String> body = methodBody(router, "    private static void handleOrderEvent(OrderLifecycleApi.Event event) {");
        if (body == null) {
            VIOLATIONS.add("钉P7a handleOrderEvent 方法体定位失败（签名漂移）");
            return;
        }
        int withdraw = indexOfFragment(body, "OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId())");
        int packed = indexOfFragment(body, "PlayerOrderPayment.get(event.world().getServer()).markPacked(order.orderId(), eventDim)");
        check("钉P7a PACKED 臂 markPacked 接线缺失或次序颠倒（先毁 fork 侧撤纸→托管态推进）",
                withdraw >= 0 && packed >= 0 && withdraw < packed);
        // B2/F-8229 托管门序钉（P7n 变异=删门行/门内 return 删掉=continue-through → 序红）
        int gate = indexOfFragment(body, "|completed-gate");
        int completedLine = indexOfFragment(body, "event.type() != OrderLifecycleApi.Type.COMPLETED");
        boolean gateReturn = false;
        if (gate >= 0 && completedLine >= 0) {
            for (int i = gate; i < completedLine && i < body.size(); i++) {
                if (body.get(i).trim().equals("return;")) {
                    gateReturn = true;
                    break;
                }
            }
        }
        check("钉P7b COMPLETED 托管门缺失或次序颠倒（gate 行<COMPLETED/EXPIRED 分流行+门内 return 存在——抑制漏网兜底腿；continue-through 变异即红）",
                gate >= 0 && completedLine >= 0 && gate < completedLine && gateReturn);
    }

    // ============ 钉P8k：退款发放腿实发数（R3-fix T8/F-8250——R26 多腿对称收口）============

    /** P8r 变异：refund 退 void 直调 giveCoins→锚红；grantOnLogin 恢复先删后发→putBack 锚红。 */
    private static void pinRefunds(Path refunds, Path payment) throws IOException {
        // 发放腿实发数+差额挂 pending（refund 退 void/直调 giveCoins 变异即红——双退/少收禁形）
        check("钉P8k 退款发放腿实发数失守（T8/F-8250——refund 腿 giveCoinsLongSafe+差额 merge 挂 pending）",
                fileContains(refunds, "long given = SettlementGateway.giveCoinsLongSafe(online, amount);")
                        && fileContains(refunds, "pending.merge(buyer, (int) (amount - given), Integer::sum);"));
        // 镜像分支同判据（grantOnLogin 先删后发恢复变异→putBack 行删除即红——R26 失败信号对称）
        check("钉P8k2 登录发放先删后发禁形失守（T8/F-8250——grantOnLogin 先 get 后发，差额 putBack 留台账）",
                fileContains(refunds, "Integer v = pending.get(player.getUUID());")
                        && fileContains(refunds, "pending.put(player.getUUID(), (int) (v - given));"));
        // 调用方观测腿（doRefund 捕获 given&lt;buyerPart 节流 WARN——失败信号调用方拿得到）
        List<String> doRefundBody = methodBody(payment,
                "    private static void doRefund(MinecraftServer server, PlayerOrderPayment escrow, String orderId, Entry e, boolean full) {");
        int refundCall = doRefundBody == null ? -1 : indexOfFragment(doRefundBody, "long given = PlayerRefunds.get(server).refund(server, e.buyerUuid, e.buyerName, buyerPart)");
        int warnKey = doRefundBody == null ? -1 : indexOfFragment(doRefundBody, "|refund-given-short");
        check("钉P8k3 退款实发数观测腿失守（T8/F-8250——doRefund 捕获 given+given&lt;buyerPart 节流 WARN）",
                refundCall >= 0 && warnKey > refundCall);
    }

    // ============ 钉P8：注册面（G2 结构钉+I1 契约）============

    /** P8m 变异：WireVersion 改串 → 红（mixins.json 删新件变异自 055d 起无静态钉=P8f2 退役残余，防线=runServer distinct Mixing 门）；P8n=common 移 client（P8g 红）；P8o=required:false。 */
    private static void pinRegistration(Path wire, Path collectNet, Path bridge, Path mainCls,
                                        Path mixinsJson, Path screenMixin, Path invoker,
                                        Path collectClient) throws IOException {
        check("钉P8a wire 实现串失守（\"13\"——S2C 契约扩展同批 bump，混版握手契约）",
                hasExactLine(wire, "public static final String IMPLEMENTATION = \"13\";"));
        check("钉P8b 三载荷注册缺失（query/action C2S+state S2C）",
                fileContains(collectNet, "registrar.playToServer(CollectQueryC2S.TYPE, CollectQueryC2S.CODEC,")
                        && fileContains(collectNet, "registrar.playToServer(CollectActionC2S.TYPE, CollectActionC2S.CODEC,")
                        && fileContains(collectNet, "registrar.playToClient(CollectStateS2C.TYPE, CollectStateS2C.CODEC, CollectBarBridge::handleState)"));
        check("钉P8c 收款领取面缺失（超领拒+拆币发放+标脏+J2 补偿回冲——F-8239）",
                fileContains(collectNet, "ledger.collectEarnings(amount)")
                        && fileContains(collectNet, "SettlementGateway.giveCoinsLongSafe(player, amount)")
                        && fileContains(collectNet, "ledger.uncollectEarnings(amount - given)")
                        && fileContains(collectNet, "machine.setChanged()"));
        check("钉P8d S2C 反射桥缺失（专用服不触 client 类——I1 四参签名）",
                fileContains(bridge, "com.icewolf.maidrestaurant.business.adapter.client.CollectBarClient")
                        && fileContains(bridge, "FMLEnvironment.dist.isClient()")
                        && fileContains(bridge, "handleState\", long.class, boolean.class, String.class, long.class)"));
        check("钉P8e 主类网络接线缺失（RegisterPayloadHandlersEvent addListener）",
                hasExactLine(mainCls, "modEventBus.addListener(com.icewolf.maidrestaurant.business.adapter.network.CollectNetwork::register);"));
        if (mixinsJson == null || !Files.exists(mixinsJson)) {
            VIOLATIONS.add("钉P8f mixins.json 缺参或缺失（args[1]）");
        } else {
            // G2/F-8234 Gson 结构钉（P8n/P8o 变异=「绿而坏」三类全红——原名字级钉零区分力病灶除根）
            try {
                JsonObject json = JsonParser.parseString(Files.readString(mixinsJson)).getAsJsonObject();
                JsonArray client = json.getAsJsonArray("client");
                check("钉P8f mixins.json 结构失守（required==true+defaultRequire==1+package 现值）",
                        json.get("required").getAsBoolean()
                                && json.getAsJsonObject("injectors").get("defaultRequire").getAsInt() == 1
                                && "com.icewolf.maidrestaurant.business.adapter.mixin".equals(
                                        json.get("package").getAsString()));
                // 钉P8f2 mixins 数组精确集已退役（055d 用户裁砍钉口径 2026-12-05：点检查
                // 不新增不维护，禁新钉替代——mixin 完整性由 runServer distinct Mixing 16/16
                // 门承担〔厨师三段回归批 2026-12-06 退役 ChefLicenseBaubleSnapshotMixin，
                // 055d 时点 17/17〕；历史账=git 055d 前版本：恰十六件 WP6/WP4-prime/WP10×3/WP11/WP12/
                // 055 A-4/C-1×2 逐批添注）。055d +1=ChefCookStepYieldMixin（厨师完工让位）。
                check("钉P8g client 节精确集失守（恰四件——收款栏屏混入+Invoker+WP10 立牌成品渲染屏+055 批 A-4 侍者执照划区屏，专用服免载）",
                        client != null && client.size() == 4 && arrayContainsAll(client, List.of(
                                "OrderMachineScreenMixin", "ScreenWidgetInvoker", "BoardScreenMixin", "WaiterLicenseScreenZoneMixin")));
            } catch (Exception parse) {
                VIOLATIONS.add("钉P8f mixins.json 解析失败（非法 JSON——结构钉本体失效）");
            }
        }
        check("钉P8h 收款栏注入面缺失（init TAIL+oc$ 基准+containerTick 刷——整行锚）",
                hasExactLine(screenMixin, "@Inject(method = \"init\", at = @At(\"TAIL\"))")
                        && fileContains(screenMixin, "self.oc$getGuiLeft()")
                        && hasExactLine(screenMixin, "@Inject(method = \"containerTick\", at = @At(\"TAIL\"))"));
        check("钉P8h2 client apply 留痕缺失（F2/F-8233——init 首次执行 INFO 证据载体，说人话批改玩家可读文案=机械重锚）",
                fileContains(screenMixin, "收款栏已加载"));
        check("钉P8h3 Screen 护栏 catch 计数失守（E2/F-8232——两回调 catch (Throwable 恰 2）",
                hasExactLineCount(screenMixin, "} catch (Throwable t) {", 2));
        check("钉P8i Invoker 暴露口缺失（Screen 宿主 addRenderableWidget——整行锚）",
                hasExactLine(invoker, "@Mixin(Screen.class)") && hasExactLine(invoker, "@Invoker(\"addRenderableWidget\")"));
        check("钉P8j 呈现面契约缺失（pending 键控+C2S 发送口+键参数线渲染——I1/F-8236）",
                fileContains(collectClient, "resetForScreenInit()")
                        && fileContains(collectClient, "PacketDistributor.sendToServer(CollectQueryC2S.INSTANCE)")
                        && fileContains(collectClient, "PacketDistributor.sendToServer(CollectActionC2S.INSTANCE)")
                        && fileContains(collectClient, "Component.translatable(messageKey, messageArg)"));
    }

    // ============ 钉P9：lang 键面+中文禁形 ============

    /** P9m 变异：lang 删任一键 → 红；P9n=回植中文字面量 → 负向禁形红。 */
    private static void pinLang(Path langDir, Path collectNet) throws IOException {
        if (langDir == null || !Files.isDirectory(langDir)) {
            VIOLATIONS.add("钉P9 lang 目录缺参或缺失（args[2]）");
            return;
        }
        String[] keys = {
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
        };
        for (String file : new String[]{"en_us.json", "zh_cn.json"}) {
            Path f = langDir.resolve(file);
            if (!Files.exists(f)) {
                VIOLATIONS.add("钉P9 " + file + " 缺失");
                continue;
            }
            String content = Files.readString(f);
            for (String key : keys) {
                if (!content.contains("\"" + key + "\"")) {
                    VIOLATIONS.add("钉P9 " + file + " 缺键 " + key);
                }
            }
        }
        // I1/F-8236 负向禁形（P9n 变异=回植中文字面量 → 红）
        check("钉P9b CollectNetwork 中文消息字面量禁形（消息=键+参数线——服务端硬编码裸 String 线退役）",
                !fileContains(collectNet, "你不是店主")
                        && !fileContains(collectNet, "暂无可领余额")
                        && !fileContains(collectNet, "领取失败（余额已变化）")
                        && !fileContains(collectNet, "已领取 "));
    }

    // ============ 钉F1：OTC 交付 jar 漂移钉 ============

    /** F1m 变异：args[3] 换缺失 jar / jar 内删 OrderMachineScreen.class / 方法改名 → 红。 */
    private static void pinOtcJar(Path jar) throws IOException {
        if (jar == null || !Files.exists(jar)) {
            VIOLATIONS.add("钉F1 OTC jar 缺参或缺失（args[3]——交付 jar 漂移钉）");
            return;
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry("cn/breezeth/ordertocook/screen/OrderMachineScreen.class");
            if (entry == null) {
                VIOLATIONS.add("钉F1 OrderMachineScreen.class 缺失（OTC 换版漂移）");
                return;
            }
            String bytes = new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.ISO_8859_1);
            if (!bytes.contains("init") || !bytes.contains("containerTick")
                    || !bytes.contains("OrderMachineScreenHandler")) {
                VIOLATIONS.add("钉F1 目标方法/引用面缺失（init/containerTick/OrderMachineScreenHandler——注解锚漂移）");
            }
        }
    }

    // ============ 钉055：055 批 A-4 客户端面（R1-fix 判断书——存在性钉+fromTo +1 源钉）============

    /**
     * 判断书-R1-fix（v5-inject-055 修复轮）两钉：钉055-A4-MIXIN-FILES=两个新 mixin 类文件
     * 存在性（钉P8g client JSON 集合钉只钉名字——类文件被删而 JSON 条目保留的「client 启动
     * 才炸」缺口由本存在性钉补；mixins 节集合钉 P8f2 已退役=055d，同型缺口防线=runServer
     * distinct Mixing 门）；钉055-FROMTO-PLUS1=fromTo max 三分量尾随 +1（[2]——漏迁/改值
     * 任一即红）。变异账面=M-R1e/M-R2a/M-R2b。宣称面（R21①）=存在性钉+源文本在位性钉。
     */
    private static void pin055A4ClientFace(Path srcRoot) throws IOException {
        Path itemZone = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/WaiterLicenseItemZoneMixin.java");
        Path screenZone = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/mixin/WaiterLicenseScreenZoneMixin.java");
        Path renderer = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/client/WaiterZoneOverlayRenderer.java");
        check("钉055-A4-MIXIN-FILES 两个新 mixin 类文件在位失守（[4] 变异⑤——删任一类文件而 JSON 条目保留即红）",
                Files.isRegularFile(itemZone) && Files.isRegularFile(screenZone));
        check("钉055-FROMTO-PLUS1 渲染器文件缺失", Files.isRegularFile(renderer));
        if (!Files.isRegularFile(renderer)) {
            return;
        }
        check("钉055-FROMTO-PLUS1 fromTo max 三分量尾随 +1 失守（[2]——block 坐标含 max 块 AABB 须到 max+1，漏迁/改值任一即红）",
                hasExactLineCount(renderer, "Math.max(from.getX(), to.getX()) + 1,", 1)
                        && hasExactLineCount(renderer, "Math.max(from.getY(), to.getY()) + 1,", 1)
                        && hasExactLineCount(renderer, "Math.max(from.getZ(), to.getZ()) + 1);", 1));
    }

    // ============ helpers（Wp3 同款；整行口径 F-9048）============

    private static void check(String label, boolean condition) {
        if (!condition) {
            VIOLATIONS.add(label);
        }
    }

    private static boolean hasExactLine(Path file, String expected) throws IOException {
        for (String line : Files.readAllLines(file)) {
            if (line.trim().equals(expected)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasExactLineCount(Path file, String expected, int want) throws IOException {
        int n = 0;
        for (String line : Files.readAllLines(file)) {
            if (line.trim().equals(expected)) {
                n++;
            }
        }
        return n == want;
    }

    private static boolean fileContains(Path file, String fragment) throws IOException {
        return Files.readString(file).contains(fragment);
    }

    private static int countFragment(Path file, String fragment) throws IOException {
        int n = 0;
        int idx = 0;
        String s = Files.readString(file);
        while ((idx = s.indexOf(fragment, idx)) >= 0) {
            n++;
            idx += fragment.length();
        }
        return n;
    }

    private static boolean arrayContainsAll(JsonArray array, List<String> expected) {
        for (String e : expected) {
            boolean found = false;
            for (int i = 0; i < array.size(); i++) {
                if (e.equals(array.get(i).getAsString())) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static List<String> methodBody(Path file, String signatureLine) throws IOException {
        List<String> lines = Files.readAllLines(file);
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(signatureLine.trim())) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return null;
        }
        List<String> body = new ArrayList<>();
        for (int i = start + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.equals("    }")) {
                return body;
            }
            body.add(line);
        }
        return null;
    }

    private static List<String> methodBodyOrEmpty(Path file, String signatureLine) throws IOException {
        List<String> body = methodBody(file, signatureLine);
        return body == null ? new ArrayList<>() : body;
    }

    private static boolean containsFragment(List<String> body, String fragment) {
        return body.stream().anyMatch(line -> line.contains(fragment));
    }

    private static int indexOfFragment(List<String> body, String fragment) {
        for (int i = 0; i < body.size(); i++) {
            if (body.get(i).contains(fragment)) {
                return i;
            }
        }
        return -1;
    }
}
