package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家铃单资金托管台账（机制 5 乙方案付费线；V4.1 PlayerOrderEscrow 直迁瘦身——
 * forge 树 6b26e71 core/PlayerOrderEscrow+PlayerOrderManager 资金面 :257-277/:470-513/:516-525）。
 *
 * <p>乙方案三腿：下单扣款（{@link #escrowOrder}，OTC CoinUtils 直迁+双账登记）→买家拆包
 * 确认（{@link #canUnpack} 门+{@link #settle} 幂等收口；店账收益化=OTC COMPLETED 事件经
 * LedgerEventRouter 入口 3 统一驱动，本面只管托管台账）→失败退款（{@link #reportDeliveryFailure}
 * ：未打包全退/已打包半退——V4.1 :516-525 直迁）。超时扫描（{@link #onServerTick}，
 * V4.1 主类 tick 驱动形态直迁）=过期记录全/半退。</p>
 *
 * <p>绑定在主世界存储、按 orderId 索引，全局唯一且结算幂等：即使订单/包裹卡在女仆
 * 背包、方块、掉落物中，或被销毁、复制，到期退款与收款都只发生一次（V4.1 javadoc
 * 契约原样）。店账联动面：扣款=店账本挂账（收益账三态第一态）；退款=店账本回滚
 * （{@code refundEscrow}）/半退拆分（{@code refundEscrowSplit}）；店账本不可达（拆机=
 * 账随机器失 R9#11，或区块未载）不阻断买家退款（托管金条目仍在本台账）——节流 WARN 留痕。</p>
 *
 * <p>资金量纲说明：买家下单支付额=含小费总额（V4.1 computeTotalPrice=timePrice+tipPrice
 * 一次扣款， forge 树 :94-102 实证）；托管 amount=该总额，tipAmount 仅作到账消息展示
 * 分解。退款各腿（全退/半退）按 amount 计——账面守恒与 V4.1 一致（1.21.1 SavedData
 * API=OTC OtcRuntimeIdState.java:11-40 同形态：Factory+DataFixTypes，read/save 双参
 * HolderLookup.Provider）。</p>
 *
 * <p>V4.1 直迁订正（带病面清偿）：超时/失败移除条目补 {@code setDirty()}——V4.1 tick
 * 移除面无标脏（1.20.1 显式 dirty 语义下移除可复活→重复退款面）；PlayerRefunds 坏
 * UUID 围栏由静默吞改为 WARN 留痕（错误必须响）。</p>
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)
public final class PlayerOrderPayment extends SavedData {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + PlayerOrderPayment.class.getSimpleName());

    private static final String NAME = "maid_restaurant_business_order_escrow";

    public static final int STATE_ORDER = 0;   // 订单期，尚未打包
    public static final int STATE_PACKED = 1;  // 已打包，待送达 / 拆包
    public static final int STATE_SETTLED = 2; // 已结算（保留态，扫描时清除）

    private final Map<String, Entry> entries = new java.util.HashMap<>();

    public static PlayerOrderPayment get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlayerOrderPayment::new, PlayerOrderPayment::load,
                        DataFixTypes.SAVED_DATA_COMMAND_STORAGE),
                NAME);
    }

    // ============ 腿 1：下单扣款（WP5 铃单改道接线）============

    /**
     * 下单扣款腿（V4.1 submitOrder :257-277 资金面直迁）：买家扣款（OTC CoinUtils）→
     * 店账本挂账（收益账三态第一态）+本台账 entry 登记。false=拒绝（参数无效/余额不足/
     * 机器无效）——响面（余额提示消息）在调用方（WP5 接线），本面静默返 false=契约返回
     * 非吞错。过期时刻统一用主世界时钟（V4.1 F-448：各维度可单独休眠错位——调用方
     * 传 overworld gameTime 基准）。
     *
     * @param level     交易发生维度（ buyer 所在维）
     * @param buyer     买家（扣款对象）
     * @param orderId   OTC 订单号（OtcRuntimeIdState 分配，调用方自订单纸 NBT 取）
     * @param amount    扣款总额（含小费）
     * @param tipAmount 小费分解（展示面）
     * @param machine   本单打单机 BE（店账本载体+entry 店坐标源）
     * @param expiryTick 过期时刻（主世界 gameTime）
     * @return true=扣款并双账登记成真
     */
    public static boolean escrowOrder(ServerLevel level, net.minecraft.server.level.ServerPlayer buyer,
                                      String orderId, int amount, int tipAmount,
                                      OrderMachineBlockEntity machine, long expiryTick) {
        if (orderId == null || orderId.isEmpty() || amount <= 0 || machine == null) {
            return false;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        if (!CoinUtils.tryConsumeWithChange(buyer, amount)) {
            return false;
        }
        ledger.escrowEarnings(orderId, amount);
        machine.setChanged();
        String machineDim = machine.getLevel() != null
                ? machine.getLevel().dimension().location().toString()
                : level.dimension().location().toString();
        get(level.getServer()).createOrder(orderId, amount, tipAmount, buyer.getUUID(),
                buyer.getName().getString(), machine.getBlockPos().asLong(), machineDim, expiryTick);
        return true;
    }

    /** 下单：登记一笔冻结资金（V4.1 直迁；orderId 空/金额非正拒入）。 */
    public void createOrder(String orderId, int amount, int tipAmount, UUID buyerUuid, String buyerName,
                            long machinePos, String machineDim, long expiryTick) {
        if (orderId == null || orderId.isEmpty() || amount <= 0) {
            return;
        }
        entries.put(orderId, new Entry(amount, tipAmount, buyerUuid, buyerName, machinePos, machineDim,
                STATE_ORDER, expiryTick));
        setDirty();
    }

    // ============ 腿 2：打包标记 / 拆包门 / 拆包确认 ============

    /** 打包完成：订单期→已打包（WP6 打包线接线；拆包门与失败半退语义的状态前提）。 */
    public void markPacked(String orderId) {
        Entry e = entries.get(orderId);
        if (e != null && e.state == STATE_ORDER) {
            e.state = STATE_PACKED;
            setDirty();
        }
    }

    /** 拆包门（WP5/WP6 拆包拦截接线）：记录存在、已打包、未结算、未过期。 */
    public boolean canUnpack(String orderId, long nowGameTime) {
        Entry e = entries.get(orderId);
        return e != null && e.state == STATE_PACKED && nowGameTime < e.expiryTick;
    }

    /**
     * 拆包确认收货：移除并返回条目（幂等：已确认/不存在返回 null）。店账收益化（挂账转
     * 收益）由 OTC COMPLETED 事件→LedgerEventRouter 入口 3 统一驱动——双口幂等互不重复
     * 计账（settle 只删托管条目，收益账 settle 有 settled 防双结算闸）。
     */
    public Entry settle(String orderId) {
        Entry e = entries.remove(orderId);
        if (e != null) {
            setDirty();
        }
        return e;
    }

    // ============ 腿 3：送达失败退款（WP6 送包裹腿失败面接线；V4.1 :516-525 直迁）============

    /** 送达失败（非超时，如送餐点被占 / 容器满 / 找不到送餐点）：未打包全退，已打包半退。 */
    public static void reportDeliveryFailure(ServerLevel level, String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return;
        }
        PlayerOrderPayment escrow = get(level.getServer());
        Entry e = escrow.entries.get(orderId);
        if (e == null || e.state == STATE_SETTLED) {
            return;
        }
        doRefund(level.getServer(), escrow, orderId, e, e.state == STATE_ORDER);
    }

    /** 退款执行：店账联动（全退=挂账回滚；半退=拆分）+买家退款（在线直发/离线待领）+条目终结。 */
    private static void doRefund(MinecraftServer server, PlayerOrderPayment escrow, String orderId, Entry e, boolean full) {
        int buyerPart;
        int shopPart;
        if (full) {
            buyerPart = e.amount;
            shopPart = 0;
        } else {
            buyerPart = e.amount / 2;          // 向下取整退买家
            shopPart = e.amount - buyerPart;   // 向上取整归店
        }
        // 店账联动（best-effort）：拆机=账随机器失（R9#11）——不可达不阻断买家退款，节流 WARN
        creditLedgerOnRefund(server, orderId, e, full, shopPart);
        if (buyerPart > 0) {
            PlayerRefunds.get(server).refund(server, e.buyerUuid, e.buyerName, buyerPart);
        }
        escrow.entries.remove(orderId);
        escrow.setDirty();
    }

    /** 店账本退款联动（全退=refundEscrow；半退=refundEscrowSplit；不可达=节流 WARN 不阻断）。 */
    private static void creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {
        ServerLevel shopLevel = levelByDim(server, e.machineDim);
        BlockPos machinePos = BlockPos.of(e.machinePos);
        if (shopLevel == null || !shopLevel.isLoaded(machinePos)
                || !(shopLevel.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-ledger-unreachable";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账本不可达（拆机或区块未载——挂账随打单机 BE 失亡，买家退款不阻断）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        if (full) {
            ledger.refundEscrow(orderId);
        } else {
            ledger.refundEscrowSplit(orderId, shopPart);
        }
        machine.setChanged();
    }

    private static ServerLevel levelByDim(MinecraftServer server, String dim) {
        if (dim == null) {
            return null;
        }
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dim));
            return server.getLevel(dimKey);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ============ 超时扫描（V4.1 主类 tick 驱动形态直迁——ServerTickEvent.Post）============

    /**
     * 全局托管台账超时扫描（每 server tick；台账小表空表早退零成本）。过期记录：未打包
     * 全退、已打包半退。驱动形态=V4.1 forge 主类 onServerTick（TickEvent.ServerTickEvent
     * Phase.END）直迁为 NeoForge ServerTickEvent.Post（0.5.2/1.3.6 反编译同款事件形态
     * 实证）——全局台账扫描非核心三职（配对/校对/巡检），不违 RestaurantCoreTickMixin
     * 单钩纪律。
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        PlayerOrderPayment escrow = get(server);
        if (escrow.entries.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        boolean changed = false;
        Iterator<Map.Entry<String, Entry>> it = escrow.entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Entry> kv = it.next();
            Entry e = kv.getValue();
            if (e.state == STATE_SETTLED) {
                it.remove();
                changed = true;
                continue;
            }
            if (now < e.expiryTick) {
                continue;
            }
            doRefund(server, escrow, kv.getKey(), e, e.state == STATE_ORDER);
            it.remove();
            changed = true;
        }
        if (changed) {
            escrow.setDirty(); // V4.1 直迁订正：移除面标脏（防 1.20.1 显式 dirty 语义下条目复活→重复退款）
        }
    }

    // ===== 持久化（V4.1 键面原样；1.21.1 SavedData 双参签名）=====

    private static PlayerOrderPayment load(CompoundTag tag, HolderLookup.Provider provider) {
        PlayerOrderPayment data = new PlayerOrderPayment();
        CompoundTag all = tag.getCompound("entries");
        for (String orderId : all.getAllKeys()) {
            CompoundTag e = all.getCompound(orderId);
            data.entries.put(orderId, new Entry(
                    e.getInt("amount"),
                    e.getInt("tip"),
                    e.hasUUID("buyer") ? e.getUUID("buyer") : new UUID(0L, 0L),
                    e.getString("buyerName"),
                    e.getLong("machinePos"),
                    e.getString("machineDim"),
                    e.getInt("state"),
                    e.getLong("expiry")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        for (Map.Entry<String, Entry> kv : entries.entrySet()) {
            Entry e = kv.getValue();
            CompoundTag ec = new CompoundTag();
            ec.putInt("amount", e.amount);
            ec.putInt("tip", e.tipAmount);
            ec.putUUID("buyer", e.buyerUuid);
            ec.putString("buyerName", e.buyerName);
            ec.putLong("machinePos", e.machinePos);
            ec.putString("machineDim", e.machineDim);
            ec.putInt("state", e.state);
            ec.putLong("expiry", e.expiryTick);
            all.put(kv.getKey(), ec);
        }
        tag.put("entries", all);
        return tag;
    }

    /** 一条托管记录（V4.1 字段面原样；state 可变=打包标记推进）。 */
    public static final class Entry {
        public final int amount;
        public final int tipAmount;
        public final UUID buyerUuid;
        public final String buyerName;
        public final long machinePos;
        public final String machineDim;
        public int state;
        public final long expiryTick;

        Entry(int amount, int tipAmount, UUID buyerUuid, String buyerName, long machinePos, String machineDim,
              int state, long expiryTick) {
            this.amount = amount;
            this.tipAmount = tipAmount;
            this.buyerUuid = buyerUuid;
            this.buyerName = buyerName;
            this.machinePos = machinePos;
            this.machineDim = machineDim;
            this.state = state;
            this.expiryTick = expiryTick;
        }
    }
}
