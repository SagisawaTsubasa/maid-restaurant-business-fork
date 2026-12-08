package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 结算网关（机制 5 wiki 0.5.4 语义 4——V5-WP5 Forge 线首发实现；WP5-R1 R1-fix 截断路由面
 * 重写 T3）。只承载 OTC 发钱截断单腿：「全部结算途径不再直接给钱→记账打单机累计账，店主
 * 领取才真发」。设计权威=wiki 0.5 机制 5；V4.1 SettlementGateway（6b26e71）为骨架参考<b>
 * 非逐字节直迁</b>——V4 托管面（tryCompleteV4 托管完单/refund 面/CookActionPort/OtcBridge/
 * ModAttachments）已随 V5 决策⑤（玩家托管链退役）与 D5 换形退役：V5 退款/到账腿=
 * PlayerOrderPayment（WP3 直迁），托管条目生命周期=完单终态化 markCompleted（WP5-R1 T2）
 * +拆包确认 settle（WP6 送包裹腿接线，防御深度空转）；收款领取发币面=CollectNetwork
 * （本类 giveCoinsLongSafe 单源）。
 *
 * <p>三截断点（D2 锚全量重取——Forge OTC 1.3.6 jar javap 字节码+LineNumberTable 实证，
 * wiki 近似值 ~501 实取 <b>484</b>）：TakeoutBagItem.trySubmitDelivery giveCoins=源 383
 * （bytecode 348）/completeDelivery=438（237）/settleDirectly=484（185）。giveCoins 全 jar
 * 外部调用点 5=截断 3+boom 2 禁拦（CustomerEntity pendingBoomBonusCoin/OrderNpcManager
 * grantPendingTouhouBoomBonus——反编译实证两处均为进餐动画奖励，非订单结算面）+找零 1
 * （CoinUtils 内部回流）——禁整类拦截，mixin 逐点 wrap（TakeoutBagItemMixin 三
 * @WrapOperation，D4=jarjar 嵌 mixinextras-forge 0.5.5 已实装）。</p>
 *
 * <p>铃单（乙方案）资金流在本网关的收口：买家下单已扣款（escrow 挂账+托管条目），拆包
 * 时 OTC 原生链 completeDelivery 会向拆包者（=买家）发 coin——截断点吞付（recordOrderIncome
 * 撞 escrow 在途幂等表=DUPLICATE_REJECTED）+COMPLETED emit 走 Router 入口 3 结算挂账→
 * 收益，双管道不双记（EarningLedger recordOrderIncome/settle 两幂等表分立实证）。OTC
 * NPC 单（无 escrow）=截断点直记收益（堂食/外卖全途径）。</p>
 *
 * <p>WP5-R1 T3 截断路由面重写（F-9109+F-9110）：①托管归属判定=NBT_ESCROW_STAMP 盖章——
 * <b>载体=delivery_pos 子键</b>（javap 装袋链复证：TakeoutBoxBlockEntity.tryPackOrder 袋
 * NBT=15 键白名单逐键复制〔Prestige/OrderId/CustomerName/Type/Delivery/Urgent/
 * IsLongDistance/delivery_pos/order_machine.id/pos_long/dimension/delivery_dist/Order_Type/
 * ExpiryTime/ExpiryTick，bytecode 261-668 逐键 contains 条件复制〕——顶层自定义键<b>不</b>
 * 存活；delivery_pos=整 Tag put〔getCompound→m_128365_，bytecode 433-458〕子键随 CompoundTag
 * 序列化整体存活——判断书 T3 修法 1 载体适配，常量/写点/读点同面）。②机址解析=纸面
 * order_machine.dimension+pos_long 直查优先（两键在袋白名单=装袋存活 javap 实证；跨维袋
 * 直查目标店维——machineId per-level 分配跨维同 id 代位解析错账面 F-9110 消除）→machineId
 * 代位兜底（OtcFaces 六出口单源不动）。③不可路由臂按托管标记分流：escrow 盖章单=设计内
 * 吞付（钱在托管管道，COMPLETED 经待补队列回补店账——LedgerEventRouter 既有机制；节流
 * DEBUG 键 |settle-unroutable-escrow，ERROR 化违 F-7989 设计内路径纪律）——F-9109 重复
 * 付款面（买家拆包店区块未载=拆包常态触发）根治；原生单=WARN+回退原发钱保币守恒（语义
 * 不动）。盖章缺失=原生单语义（退化方向=修复前现状，不劣化不告警）。</p>
 *
 * <p>不可路由（机器缺席/载体缺席/坏档无单号）=escrow 盖章单吞付（上段）或原生单回退原发
 * 钱保币守恒（截断失败≠吞钱）+节流留观测面（F-7988 键纪律：维度级键无 orderId——orderId
 * 只进消息体自证）。</p>
 */
public final class SettlementGateway {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/SettlementGateway");

    /** 直记收益来源标签（EarningLedger 流水 source 面——wp3-rs 行为钉同串）。 */
    public static final String SOURCE_OTC = "otc";

    /**
     * 托管盖章键（WP5-R1 T3——铃单 escrow 归属判定，读侧=语义消费者故常量落本类；写面=
     * BellOrderReroute 产单盖章同常量引用〔编译期绑定，R18 键面单源〕）。载体=袋 NBT
     * delivery_pos 子键（javap 复证见类注——顶层键不存活）。
     */
    public static final String NBT_ESCROW_STAMP = "mrb_escrow";

    private SettlementGateway() {
    }

    /**
     * OTC 发钱截断（语义 4）。返回 true=已截断（mixin 跳过原发钱；escrow 不可路由臂吞付
     * 同此语义）；false=不可安全截断——回退原发钱保币守恒（仅原生单）。
     *
     * <p>amount&le;0：OTC giveCoins 自身 no-op，直吞（无从记账也不发钱）。</p>
     *
     * @param world  结算发生维度（袋子所在维）
     * @param player 发钱对象（OTC 原生=拆包/结账者——铃单场景即买家，截断后不回款）
     * @param amount OTC 计算的应付 coin（含随机小费面——tip 由 OTC 内部随机生成，非铃单
     *               托管 tipAmount 展示面，两者互不影响）
     * @param stack  袋（OTC 原生链继续持有——本面只读不写）
     * @param nbt    袋内订单 NBT（OrderId+order_machine.* 路由键+NBT_ESCROW_STAMP 托管标记）
     */
    public static boolean truncateOtcPayout(ServerLevel world, ServerPlayer player, int amount,
                                            ItemStack stack, CompoundTag nbt) {
        if (amount <= 0) {
            return true; // OTC giveCoins(0) 本即 no-op——直吞免空记账
        }
        // WP5-R1 T3：托管盖章读面（delivery_pos 子键载体——javap 装袋链复证见类注；缺失=
        // 原生单语义不告警，退化方向=现状）
        boolean escrowFunded = nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)
                && nbt.getCompound("delivery_pos").getBoolean(NBT_ESCROW_STAMP);
        String orderId = nbt.getString("OrderId");
        int machineId = nbt.contains("order_machine.id", CompoundTag.TAG_ANY_NUMERIC)
                ? nbt.getInt("order_machine.id") : 0;
        if (orderId.isEmpty() || machineId <= 0) {
            return unroutable(world, orderId, machineId, escrowFunded);
        }
        OrderMachineBlockEntity machine = resolvePayoutMachine(world, nbt, machineId);
        if (machine == null) {
            return unroutable(world, orderId, machineId, escrowFunded);
        }
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂：capability 载体缺席=截断记账不可落——escrow 单吞付/原生单回退原发钱
            // 保币守恒（响性面：装配异常类瞬态，与 escrowOrder 响性抛不同侧：此处钱已在
            // OTC 流程内，原生单吞钱禁）
            return unroutable(world, orderId, machineId, escrowFunded);
        }
        if (!ledger.recordOrderIncome(orderId, amount, SOURCE_OTC)) {
            // 幂等表拒（同单二付/玩家单 escrow 在途/已登记）——ShopLedger 门面按 outcome
            // 分级留痕（WP5-R1 T5：escrow 在途=DEBUG）。截断侧吞付不双发（回退原发钱=玩家
            // 对同单双得；首付已入账）：铃单资金恒走 escrow 管道，OTC 拆包行赏面在本点被吞。
            return true;
        }
        machine.setChanged(); // 资金动作必标脏（F-7973 纪律——收益直记变更配对）
        LOGGER.info("[mrb] OTC 结算截断记账：orderId={} amount={} machine={}",
                orderId, amount, machine.getBlockPos().toShortString());
        return true;
    }

    /**
     * 机址解析（WP5-R1 T3——F-9110 跨维同 id 错账面）：袋面 order_machine.dimension+
     * pos_long 直查优先（两键在装袋白名单=存活 javap 实证；TAG_STRING/TAG_ANY_NUMERIC
     * 精确判型；isLoaded 闸=F-7977/F-9103 教训防复发）→身份校验（OtcFaces :130-139 同判据
     * 等价形式：id 缺席不可判=接受纸面机位自证，双立且不等=同位换新机拒）→未命中回落
     * machineId 代位（OtcFaces 六出口单源不动——旧袋/坏型静默走代位，观测面=六出口 WARN
     * 既有）。买家跨维拆袋时纸面维即店维，直查目标店维解析仍命中。
     */
    private static OrderMachineBlockEntity resolvePayoutMachine(ServerLevel world, CompoundTag nbt,
                                                                int machineId) {
        if (nbt.contains("order_machine.dimension", CompoundTag.TAG_STRING)
                && nbt.contains("order_machine.pos_long", CompoundTag.TAG_ANY_NUMERIC)) {
            String paperDim = nbt.getString("order_machine.dimension");
            long paperPos = nbt.getLong("order_machine.pos_long");
            if (!paperDim.isEmpty() && paperPos != 0L) {
                ServerLevel paperLevel = PlayerOrderPayment.levelByDim(world.getServer(), paperDim);
                if (paperLevel != null && paperLevel.isLoaded(BlockPos.of(paperPos))
                        && paperLevel.getBlockEntity(BlockPos.of(paperPos))
                                instanceof OrderMachineBlockEntity direct
                        // BE id 未立（ensure 前窗口）=不可判接受自证（OtcFaces 同注记）
                        && (direct.getMachineId() <= 0 || direct.getMachineId() == machineId)) {
                    return direct;
                }
            }
        }
        return OtcFaces.resolveMachine(world.getServer(), world, machineId).machine();
    }

    /**
     * 不可路由分流（WP5-R1 T3——F-9109 托管归属判定臂）：escrow 盖章单=设计内吞付（钱在
     * 托管管道，COMPLETED 经待补队列回补店账——LedgerEventRouter 既有机制；回补成功有既有
     * 日志、失败有 escrow-scan-poison/drain-poison 节流 ERROR 在案，观测面不缺；DEBUG 节流
     * 键=维度级 |settle-unroutable-escrow，F-7988 键纪律无 orderId——每外卖单常态触发，
     * ERROR 化=F-7989「设计内路径禁占异常信号通道」违反+铃单拆包常态噪声复发）；原生单=
     * WARN+return false（回退原发钱保币守恒，语义不动）。返回值=分流结果：true=吞付
     * （mixin 跳过 original.call）；false=回退原发钱。
     */
    private static boolean unroutable(ServerLevel world, String orderId, int machineId,
                                      boolean escrowFunded) {
        String key = RuntimeState.shopKey(world.dimension().location().toString(), 0L)
                + (escrowFunded ? "|settle-unroutable-escrow" : "|settle-unroutable");
        if (RuntimeState.get().shouldLog(key, world.getGameTime(), 1200)) {
            if (escrowFunded) {
                LOGGER.debug("[mrb] OTC 结算截断不可路由（escrow 盖章单吞付——钱在托管管道，"
                        + "完单经待补队列回补店账）：orderId={} machineId={} dim={}",
                        orderId, machineId, world.dimension().location());
            } else {
                LOGGER.warn("[mrb] OTC 结算截断不可路由（回退原发钱保币）：orderId={} machineId={} dim={}",
                        orderId, machineId, world.dimension().location());
            }
        }
        return escrowFunded;
    }

    /**
     * 收款栏领取发币（判据⑥ long 量纲拆币禁 int 强转）：OTC giveCoins 参数面=int（面额
     * 整除拆大面额在 OTC 单源），long 全额分块循环发放——不截断不溢出。消费面=CollectNetwork
     * 收款动作（店主领取）。</p>
     */
    public static void giveCoinsLongSafe(ServerPlayer player, long amount) {
        long remaining = amount;
        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            CoinUtils.giveCoins(player, chunk);
            remaining -= chunk;
        }
    }
}
