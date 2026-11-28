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
 * V5neo-WP5 结算面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp5} 任务跑）。
 * 形态沿 SelfCheckV5Wp1-Wp4 方法学；红拍纪律=R23 副本制（变异只落临时副本，源文件与构建
 * 产物零接触）。args[0]=src/main/java 根、args[1]=maid_restaurant_business.mixins.json、
 * args[2]=lang 目录。
 *
 * <p>防护面如实声明（R21）：本钉覆盖 ①F-9090 修复面=<b>行为钉</b>（ShopLedger.escrowEarnings
 * put-once：首挂成真/二挂拒/二挂不叠账——调用侧 escrowOrder 捕获回退腿为静态不可达面，以
 * 源钉锚 giveCoins 回退行登记残余，防线=审查面+真机铃单面）+<b>源钉</b>（PlayerOrderPayment
 * 捕获臂行序：containsKey 拒重先于扣款先于挂账捕获——钉D 序钉扩展）；②托管活动门行为钉
 * （hasActiveOrder 四态矩阵：ORDER/PACKED 真、无单/已结算假——canUnpack/settle 联动）；
 * ③三截断网关源钉（truncateOtcPayout 直吞臂先行+幂等表直记+标脏+回退臂；machineByNbt
 * 袋面维度解析 R16+otc_paired 配对门）；④三截断宿主源钉（三 @WrapOperation 计数钉=恰 3+
 * boom/找零/finishUsingItem 负向禁形=V4 双入口退役不迁）+铃单拆包双入口；⑤袋增补源钉
 * （tryPackOrder 单点+hasActiveOrder 门+FoodList 拷贝+标记写入；tryPlateOrder 负向禁形）
 * ；⑥铃单改道源钉（generateWalkInOrder 直调+两处订正五行+机字段三件盖章+escrowOrder
 * 扣款+emit 先于 shrink 行序钉——emit 对空 stack 早退防回归）；⑦Router PACKED 接线源钉
 * （markPacked 行+withdraw 行序）；⑧注册面（wire v12+三载荷行+主类 addListener+
 * mixins.json 六 mixin+client 两件）；⑨lang 双文件键面（九键双语）。<b>不可静态钉面</b>
 * （残余，防线=runServer 集成门/真机清单）：mixin 生产形态 apply、OTC giveCoins 真截断
 * 端到端、铃单真机全链（点单→扣款→机线→打包→送达→拆包到账）、收款栏真 GUI 点击、
 * collectEarnings→拆币发放端到端。</p>
 *
 * <p>红变异逐钉命名（R20；R23 副本制）：P1m=escrow put-once 退回 merge-sum（二挂返 true
 * 即红）；P2m=hasActiveOrder 删态判据（恒 true/false 即红）；P3m=truncate 直吞臂挪后/删
 * 标脏行/删配对门行（源钉锚漂移即红）；P4m=删任一 @WrapOperation（计数≠3 即红）/回植
 * finishUsingItem（负向禁形即红）；P5m=augment 换密 tryPlateOrder 锚/删门行（即红）；
 * P6m=shrink 挪回 emit 前（行序钉红）/删盖章行（即红）；P7m=删 markPacked 接线行（即红）
 * ；P8m=mixins.json 删新件/WireVersion 改串（即红）；P9m=lang 删键（即红）。负向探针
 * （坏档注入类）零新增——本钉全为正向不变量+源锚，R22 合规（生产 ServerStarted 自检面
 * 不挂本类）。</p>
 */
public final class SelfCheckV5Wp5 {

    private static final List<String> VIOLATIONS = new ArrayList<>();

    private static final UUID TEST_BUYER = UUID.fromString("5f2e4c9a-1111-4222-8333-444455556666");

    public static void main(String[] args) throws Exception {
        Path srcRoot = Path.of(args[0]);
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;
        Path langDir = args.length > 2 ? Path.of(args[2]) : null;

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
        Path collectClient = srcRoot.resolve("com/icewolf/maidrestaurant/business/presentation/CollectBarClient.java");

        pinF9090Behavior(earning, payment);
        pinActiveGate(payment);
        pinGateway(gateway);
        pinBagMixin(bagMixin);
        pinBoxMixin(boxMixin);
        pinRedirect(redirect, bellMixin);
        pinRouterPacked(router);
        pinRegistration(wire, collectNet, bridge, mainCls, mixinsJson, screenMixin, invoker, collectClient);
        pinLang(langDir);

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
            check("钉P1d escrowOrder 捕获臂序失守（拒重→扣款→挂账捕获→giveCoins 回退）",
                    guard >= 0 && consume >= 0 && capture >= 0 && refund >= 0
                            && guard < consume && consume < capture && capture < refund);
        }
        check("钉P1e EarningLedger put-once 拒臂缺失（containsKey 拒+WARN 行）",
                hasExactLine(earning, "if (escrow.containsKey(orderId)) {")
                        && fileContains(earning, "put-once，同单已有挂账行"));
    }

    // ============ 钉P2：hasActiveOrder 活动门行为 ============

    /** P2m 变异：hasActiveOrder 删态判据（恒 true/恒 false）→ 矩阵失守即红。 */
    private static void pinActiveGate(Path payment) throws IOException {
        PlayerOrderPayment escrow = new PlayerOrderPayment();
        escrow.createOrder("wp5-ao", 100, 0, TEST_BUYER, "Alice", 123L, "minecraft:overworld", 500L);
        if (!escrow.hasActiveOrder("wp5-ao")) {
            VIOLATIONS.add("钉P2a hasActiveOrder ORDER 态未识别");
        }
        if (escrow.hasActiveOrder("wp5-none")) {
            VIOLATIONS.add("钉P2b hasActiveOrder 无单误真");
        }
        escrow.markPacked("wp5-ao");
        if (!escrow.hasActiveOrder("wp5-ao")) {
            VIOLATIONS.add("钉P2c hasActiveOrder PACKED 态未识别");
        }
        if (!escrow.canUnpack("wp5-ao", 499L)) {
            VIOLATIONS.add("钉P2d canUnpack 拆包门联动失守（PACKED+未过期应真）");
        }
        PlayerOrderPayment.Entry settled = escrow.settle("wp5-ao");
        if (settled == null) {
            VIOLATIONS.add("钉P2e settle 拆包确认未返条目");
        }
        if (escrow.hasActiveOrder("wp5-ao")) {
            VIOLATIONS.add("钉P2f settle 后标记袋残留误识别（防误拆面失守）");
        }
        check("钉P2g hasActiveOrder 方法体态判据缺失（ORDER/PACKED 两态行）",
                containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean hasActiveOrder(String orderId) {"), "STATE_ORDER")
                        && containsFragment(methodBodyOrEmpty(payment,
                        "    public boolean hasActiveOrder(String orderId) {"), "STATE_PACKED"));

        // 钉P2h（M39 变异区分力前提——R25 同族）：pending 态条目=非活动。load 路径构造
        // STATE_REFUND_FULL_PENDING 条目（e!=null 退化形态在此必红——退款待联动期不可拆）
        CompoundTag pendingRoot = new CompoundTag();
        CompoundTag pendingAll = new CompoundTag();
        CompoundTag pe = new CompoundTag();
        pe.putInt("amount", 30);
        pe.putUUID("buyer", TEST_BUYER);
        pe.putInt("state", PlayerOrderPayment.STATE_REFUND_FULL_PENDING);
        pe.putLong("expiry", 900L);
        pendingAll.put("wp5-pend", pe);
        pendingRoot.put("entries", pendingAll);
        PlayerOrderPayment loadedPending = PlayerOrderPayment.load(pendingRoot, null);
        if (loadedPending.hasActiveOrder("wp5-pend")) {
            VIOLATIONS.add("钉P2h pending 态条目误识别为活动（退款待联动期不应可拆）");
        }
    }

    // ============ 钉P3：结算网关源钉 ============

    /** P3m 变异：直吞臂挪后/删标脏/删配对门 → 源锚漂移即红。 */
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
            check("钉P3b 回退臂缺失（不可路由=return false 保币）",
                    containsFragment(body, "return false"));
            check("钉P3c 幂等拒吞付臂缺失（同单重复=return true 不双发）",
                    containsFragment(body, "return true"));
        }
        List<String> nbtBody = methodBody(gateway,
                "    private static OrderMachineBlockEntity machineByNbt(@Nullable MinecraftServer server, CompoundTag nbt) {");
        if (nbtBody == null) {
            VIOLATIONS.add("钉P3d machineByNbt 方法体定位失败（签名漂移）");
        } else {
            int dim = indexOfFragment(nbtBody, "order_machine.dimension");
            int loaded = indexOfFragment(nbtBody, "isLoaded");
            int paired = indexOfFragment(nbtBody, "TAG_OTC_PAIRED");
            check("钉P3d 机址解析序失守（袋面维度→isLoaded 纯查询→otc_paired 配对门——R16/全桥总开关）",
                    dim >= 0 && loaded >= 0 && paired >= 0 && dim < loaded && loaded < paired);
        }
        check("钉P3e SOURCE_OTC 单源常量缺失", fileContains(gateway, "public static final String SOURCE_OTC"));
        check("钉P3f giveCoinsLongSafe 拆币面缺失（判据⑥ long 分块）",
                fileContains(gateway, "public static void giveCoinsLongSafe(ServerPlayer player, long amount)"));
    }

    // ============ 钉P4：三截断宿主源钉 ============

    /** P4m 变异：删任一 @WrapOperation（计数≠3）/回植 finishUsingItem → 红。 */
    private static void pinBagMixin(Path bagMixin) throws IOException {
        check("钉P4a 三截断 @WrapOperation 计数失守（恰 3——boom×2+找零禁拦=逐点 wrap 纪律）",
                fileContains(bagMixin, "method = \"trySubmitDelivery\"")
                        && fileContains(bagMixin, "method = \"completeDelivery\"")
                        && fileContains(bagMixin, "method = \"settleDirectly\"")
                        && fileContains(bagMixin, "truncateOtcPayout(world, sp, amount, stack, nbt)")
                        && hasExactLineCount(bagMixin, "method = \"trySubmitDelivery\",", 1)
                        && hasExactLineCount(bagMixin, "method = \"completeDelivery\",", 1)
                        && hasExactLineCount(bagMixin, "method = \"settleDirectly\",", 1));
        check("钉P4b V4 双入口退役禁形（完单面随托管链退役不迁——注解锚级负向，javadoc 引名不触）",
                !fileContains(bagMixin, "method = \"finishUsingItem\""));
        check("钉P4c 回退臂缺失（不可路由 original 保币）",
                fileContains(bagMixin, "original.call(player, amount)"));
        check("钉P4d 拆包双入口缺失（use/interactLivingEntity HEAD——潜行+铃单袋）",
                fileContains(bagMixin, "method = \"use\"")
                        && fileContains(bagMixin, "method = \"interactLivingEntity\"")
                        && fileContains(bagMixin, "BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)"));
        check("钉P4e 客户端识别面缺失（TAG_BELL_PACKAGE 标记读——原生袋零拦截）",
                fileContains(bagMixin, "BellOrderRedirect.TAG_BELL_PACKAGE"));
        check("钉P4f 服务端放行臂缺失（非铃单袋落回原生——entry 权威否）",
                fileContains(bagMixin, "            return; // 服务端非铃单袋（entry 权威否）=落回原生路径"));
    }

    // ============ 钉P5：袋增补源钉 ============

    /** P5m 变异：augment 换密 tryPlateOrder/删门行 → 红。 */
    private static void pinBoxMixin(Path boxMixin) throws IOException {
        check("钉P5a augment 单点失守（tryPackOrder DataCompat.set @WrapOperation）",
                fileContains(boxMixin, "method = \"tryPackOrder\"")
                        && fileContains(boxMixin, "Lcn/breezeth/ordertocook/util/DataCompat;set(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)V"));
        check("钉P5b 装盘路径禁形（注解锚级负向——delivery 单原生被 DELIVERY_REQUIRES_PACKAGING 挡在 plate 面；javadoc 引名不触）",
                !fileContains(boxMixin, "method = \"tryPlateOrder\""));
        check("钉P5c 增补面缺失（hasActiveOrder 门+FoodList 拷贝+标记写入）",
                fileContains(boxMixin, "hasActiveOrder(orderId)")
                        && fileContains(boxMixin, "paperNbt.getCompound(\"FoodList\").copy()")
                        && fileContains(boxMixin, "bagNbt.putBoolean(BellOrderRedirect.TAG_BELL_PACKAGE, true)"));
        check("钉P5d 原样放行臂缺失（原生袋零改动——original.call 恒达）",
                fileContains(boxMixin, "original.call(bag, bagNbt)"));
    }

    // ============ 钉P6：铃单改道源钉 ============

    /** P6m 变异：shrink 挪回 emit 前（行序钉红）/删盖章行 → 红。 */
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
        check("钉P6c 机字段盖章缺失（镜像 onTake——fork 直插缺章=袋面机址失传）",
                fileContains(redirect, "machine.ensureMachineId(level)")
                        && fileContains(redirect, "nbt.putLong(\"order_machine.pos_long\", machine.getBlockPos().asLong())")
                        && fileContains(redirect, "nbt.putString(\"order_machine.dimension\", level.dimension().location().toString())"));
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
            int gate = indexOfFragment(unpackBody, "canUnpack(orderId, now)");
            int settle = indexOfFragment(unpackBody, "escrow.settle(orderId)");
            int emit = indexOfFragment(unpackBody, "OrderLifecycleApi.emit(OrderLifecycleApi.Type.COMPLETED, level, buyer, bag)");
            int shrink = indexOfFragment(unpackBody, "bag.shrink(1)");
            check("钉P6f 拆包资金序失守（canUnpack 门→settle→emit→shrink——emit 对空 stack 早退必先于吞袋）",
                    gate >= 0 && settle >= 0 && emit >= 0 && shrink >= 0
                            && gate < settle && settle < emit && emit < shrink);
            check("钉P6g 原生袋放行臂缺失（无托管 entry=hasActiveOrder 否→false 不拦）",
                    containsFragment(unpackBody, "escrow.hasActiveOrder(orderId)"));
        }
        check("钉P6h 改道宿主接线缺失（BellMenuItemMixin useOn HEAD→handleUseOn null 放行面）",
                fileContains(bellMixin, "@Inject(method = \"useOn\", at = @At(\"HEAD\"), cancellable = true)")
                        && fileContains(bellMixin, "BellOrderRedirect.handleUseOn(context)")
                        && fileContains(bellMixin, "if (result != null)"));
    }

    // ============ 钉P7：Router PACKED 接线源钉 ============

    /** P7m 变异：删 markPacked 接线行 → 红。 */
    private static void pinRouterPacked(Path router) throws IOException {
        List<String> body = methodBody(router, "    private static void handleOrderEvent(OrderLifecycleApi.Event event) {");
        if (body == null) {
            VIOLATIONS.add("钉P7a handleOrderEvent 方法体定位失败（签名漂移）");
            return;
        }
        int withdraw = indexOfFragment(body, "OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId())");
        int packed = indexOfFragment(body, "PlayerOrderPayment.get(event.world().getServer()).markPacked(order.orderId())");
        check("钉P7a PACKED 臂 markPacked 接线缺失或次序颠倒（先毁 fork 侧撤纸→托管态推进）",
                withdraw >= 0 && packed >= 0 && withdraw < packed);
    }

    // ============ 钉P8：注册面 ============

    /** P8m 变异：mixins.json 删新件/WireVersion 改串 → 红。 */
    private static void pinRegistration(Path wire, Path collectNet, Path bridge, Path mainCls,
                                        Path mixinsJson, Path screenMixin, Path invoker,
                                        Path collectClient) throws IOException {
        check("钉P8a wire 实现串失守（\"12\"——混版握手契约）",
                hasExactLine(wire, "public static final String IMPLEMENTATION = \"12\";"));
        check("钉P8b 三载荷注册缺失（query/action C2S+state S2C）",
                fileContains(collectNet, "registrar.playToServer(CollectQueryC2S.TYPE, CollectQueryC2S.CODEC,")
                        && fileContains(collectNet, "registrar.playToServer(CollectActionC2S.TYPE, CollectActionC2S.CODEC,")
                        && fileContains(collectNet, "registrar.playToClient(CollectStateS2C.TYPE, CollectStateS2C.CODEC, CollectBarBridge::handleState)"));
        check("钉P8c 收款领取面缺失（超领拒+拆币发放+标脏）",
                fileContains(collectNet, "ledger.collectEarnings(amount)")
                        && fileContains(collectNet, "SettlementGateway.giveCoinsLongSafe(player, amount)")
                        && fileContains(collectNet, "machine.setChanged()"));
        check("钉P8d S2C 反射桥缺失（专用服不触 client 类）",
                fileContains(bridge, "com.icewolf.maidrestaurant.business.presentation.CollectBarClient")
                        && fileContains(bridge, "FMLEnvironment.dist.isClient()"));
        check("钉P8e 主类网络接线缺失（RegisterPayloadHandlersEvent addListener）",
                hasExactLine(mainCls, "modEventBus.addListener(com.icewolf.maidrestaurant.business.adapter.network.CollectNetwork::register);"));
        if (mixinsJson == null || !Files.exists(mixinsJson)) {
            VIOLATIONS.add("钉P8f mixins.json 缺参或缺失（args[1]）");
        } else {
            String json = Files.readString(mixinsJson);
            check("钉P8f mixins.json 新件声明缺失",
                    json.contains("\"BellMenuItemMixin\"") && json.contains("\"TakeoutBagItemMixin\"")
                            && json.contains("\"TakeoutBoxBlockEntityMixin\""));
            check("钉P8g client 节缺失（收款栏屏混入+Invoker——专用服免载）",
                    json.contains("\"client\"") && json.contains("\"OrderMachineScreenMixin\"")
                            && json.contains("\"ScreenWidgetInvoker\""));
        }
        check("钉P8h 收款栏注入面缺失（init TAIL+oc$ 基准+containerTick 刷）",
                fileContains(screenMixin, "@Inject(method = \"init\", at = @At(\"TAIL\"))")
                        && fileContains(screenMixin, "self.oc$getGuiLeft()")
                        && fileContains(screenMixin, "@Inject(method = \"containerTick\", at = @At(\"TAIL\"))"));
        check("钉P8i Invoker 暴露口缺失（Screen 宿主 addRenderableWidget）",
                fileContains(invoker, "@Mixin(Screen.class)") && fileContains(invoker, "@Invoker(\"addRenderableWidget\")"));
        check("钉P8j 呈现面契约缺失（pending 键控+C2S 发送口）",
                fileContains(collectClient, "resetForScreenInit()")
                        && fileContains(collectClient, "PacketDistributor.sendToServer(CollectQueryC2S.INSTANCE)")
                        && fileContains(collectClient, "PacketDistributor.sendToServer(CollectActionC2S.INSTANCE)"));
    }

    // ============ 钉P9：lang 键面 ============

    /** P9m 变异：lang 删任一键 → 红。 */
    private static void pinLang(Path langDir) throws IOException {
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
