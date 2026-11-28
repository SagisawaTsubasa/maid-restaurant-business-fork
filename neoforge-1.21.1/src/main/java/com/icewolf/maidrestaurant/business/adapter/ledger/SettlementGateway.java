package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 结算网关（WP5——机制 5「经济结算与收款」；V4.1 SettlementGateway 直迁裁形：只保留 OTC
 * 发钱截断面与 long 拆币发放面。V4.1 的 V4 玩家单完单/退款两面随托管链退役不迁——V5 付费
 * 线=PlayerOrderPayment（escrow/settle/refund 自持）+LedgerEventRouter 入口 3 收益化）。
 * 只翻译不决策：幂等/守恒/量纲在域内 {@link ShopLedger}，本类做机路由+截断回退+拆币。
 *
 * <p>三截断点（OTC 1.3.6 反编译实证：TakeoutBagItem 三处 {@code CoinUtils.giveCoins} 调用
 * 点，宿主=adapter.mixin.TakeoutBagItemMixin 三 @WrapOperation 逐点 wrap）：铃单买家
 * 无 NPC 恒不走原生完成路径（use=trySubmitDelivery 需 NPC 匹配，PASS 实证）——本网关实际
 * 承接面=OTC 原生订单（NPC 堂食/外卖经玩家提交）的「直接发钱」改记账：语义 4 全部记账
 * 不发钱，店主收款=收款栏累计整除拆大面额（CollectNetwork）。giveCoins 全 jar 5 调用点
 * 另含 boom 奖励×2+找零回流×1 非订单结算面——禁整类拦截，逐点 wrap。</p>
 *
 * <p>机址面（R16 维度跨域）：袋 NBT {@code order_machine.dimension}/{@code order_machine.pos_long}
 *（1.3.6 三个完成路径产出面=接单槽 onTake/walk-in 接待/fork 铃单改道三盖章点）自带维度——
 * 解析恒按袋面维度取 Level，禁用事件/宿主维直查他维机器。配对门=core otc_paired（全桥
 * 总开关：未配对店=纯前置店，截断不生效回退原发钱）。不可路由回退 original=币守恒
 * （截断失败≠吞钱）；幂等表拒=吞付不双发（首付已入账，同单双得防线）。</p>
 */
public final class SettlementGateway {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/SettlementGateway");

    /** 流水来源标签：OTC 三截断点直记（EarningLedger 流水 source 面——粒度开关开时可见）。 */
    public static final String SOURCE_OTC = "otc";

    private SettlementGateway() {
    }

    /**
     * OTC 发钱截断（语义 4：全部结算途径不再直接给钱→记账打单机累计账）。返回 true=已
     * 截断（mixin 跳过原发钱）；false=不可安全截断——回退原发钱保币守恒（截断失败≠吞钱）。
     *
     * <p>amount&le;0：OTC giveCoins 自身 no-op，直吞（无从记账也不发钱）。</p>
     */
    public static boolean truncateOtcPayout(ServerLevel world, ServerPlayer player, int amount,
                                            ItemStack stack, CompoundTag nbt) {
        if (amount <= 0) {
            return true; // OTC giveCoins(0) 本即 no-op——直吞免空记账
        }
        String orderId = nbt.getString("OrderId");
        OrderMachineBlockEntity machine = machineByNbt(world.getServer(), nbt);
        if (machine == null || machine.getLevel() == null || orderId == null || orderId.isEmpty()) {
            // 不可路由（判据⑤补拷前遗留袋/机器已拆/维度不可载/坏档无单号）——回退原发钱
            // （钱不消失），节流 WARN 留观测面（键=维度级，无 orderId 防 throttleAt 无淘汰面
            // 随订单数线性增长——F-7988 键纪律）
            if (RuntimeState.get().shouldLog(world.dimension().location() + "|mrb|settle-unroutable",
                    world.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] OTC 结算截断不可路由（回退原发钱保币）：orderId={} dim={}",
                        orderId, world.dimension().location());
            }
            return false;
        }
        if (!(machine.getLevel() instanceof ServerLevel machineLevel)) {
            // 防御面（machineByNbt 已按 ServerLevel 解析在位——BE level 理论恒服务端）
            LOGGER.warn("[mrb] OTC 结算截断机 level 非服务端（回退原发钱保币）：orderId={}", orderId);
            return false;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        boolean recorded = ledger.recordOrderIncome(orderId, amount, SOURCE_OTC);
        if (!recorded) {
            // 域门面已 WARN（订单级幂等表拒：同单二付/异态/挂账在途）——截断侧吞付不双发
            // （回退原发钱=玩家对同单双得；首付已入账；铃单挂账在途单同归本臂=资金恒走
            // escrow 管道）。本分支不可达「机器缺位」（上方已解析）。
            LOGGER.warn("[mrb] OTC 结算同单重复拒（截断吞付不双发）：orderId={} amount={} machine={}",
                    orderId, amount, machine.getBlockPos().toShortString());
            return true;
        }
        machine.setChanged(); // 附件标脏纪律（earnedTotal 变更必配——F-7973/F-7985 同族）
        LOGGER.info("[mrb] OTC 结算截断记账：orderId={} amount={} machine={}",
                orderId, amount, machine.getBlockPos().toShortString());
        return true;
    }

    /**
     * 收款/退款发币（判据⑥ long 量纲拆币禁 int 强转）：OTC giveCoins 参数面=int（面额
     * 整除拆大面额在 OTC 单源），long 全额分块循环发放——不截断不溢出。
     */
    public static void giveCoinsLongSafe(ServerPlayer player, long amount) {
        long remaining = amount;
        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            CoinUtils.giveCoins(player, chunk);
            remaining -= chunk;
        }
    }

    /**
     * 袋 NBT 机址解析（V4.1 OtcBridge.machineByNbt 直迁裁形——pos+dim 直查替代 machineId
     * 六出口解析：袋面三字段=盖章面原样拷贝，pos_long+dimension 恒成对在）。解析链：维度
     * 键→Level→isLoaded 纯查询闸（F-7977）→BE instanceof→配对门（core otc_paired——全桥
     * 总开关，未配对=null 回退原发钱=纯前置店原样）。任何失败=null（调用方回退臂）。
     */
    @Nullable
    private static OrderMachineBlockEntity machineByNbt(@Nullable MinecraftServer server, CompoundTag nbt) {
        if (server == null || !nbt.contains("order_machine.dimension")
                || !nbt.contains("order_machine.pos_long", CompoundTag.TAG_ANY_NUMERIC)) {
            return null;
        }
        ServerLevel level;
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.parse(nbt.getString("order_machine.dimension")));
            level = server.getLevel(dimKey);
        } catch (RuntimeException e) {
            return null; // 维度键坏=永久损坏（与 Router 主题 D 同纪律——回退原发钱不重试）
        }
        if (level == null) {
            return null;
        }
        BlockPos pos = BlockPos.of(nbt.getLong("order_machine.pos_long"));
        if (!level.isLoaded(pos)
                || !(level.getBlockEntity(pos) instanceof OrderMachineBlockEntity machine)) {
            return null;
        }
        if (!(level.getBlockEntity(OtcPairing.corePosOf(machine.getBlockPos()))
                instanceof RestaurantCoreBlockEntity core)
                || !core.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED)) {
            return null; // 未配对=全桥总开关门外（截断不生效——纯前置店原样发钱）
        }
        return machine;
    }
}
