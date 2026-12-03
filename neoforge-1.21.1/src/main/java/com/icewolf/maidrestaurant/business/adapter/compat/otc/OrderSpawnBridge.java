package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.core.NormalOrderNpcManager;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 接单顾客生成桥（T-F9264——0.3.12 {@code OrderBridge.spawnCustomerForOrder} 直迁改形，
 * 对照树=maid-restaurant-business-fork-forge @ 458d8da neoforge-1.21.1 OrderBridge.java:489-513；
 * 调用点形态=0.3.12 OrderFetchBridge.java:525/V2FetchOrderBehavior.java:268「落台成功即调」）。
 *
 * <p>修法（用户拍板 2026-12-03）：女仆接单堂食单生成顾客 NPC——原生 GUI 手接三件套
 * （OrderMachineScreenHandler.java:194/:201/:204 emit ACCEPTED+spawn+recordAcceptedOrder）中
 * 女仆接单链缺第二件 spawn；第一件 ACCEPTED emit 在消费侧（ChefTakeOrderTask SUCCESS 臂）
 * 补发（fact-check FC-3：监听面=LedgerEventRouter GUEST_ARRIVE 幂等入账，女仆接单链当前
 * 零触发）；第三件 recordAcceptedOrder=OTC 1.3.6 实现仅 setChanged 无状态记录
 * （OrderMachineBlockEntity.java:919-921）不补无损。本桥=第二件。</p>
 *
 * <p>直 import 实证（fact-check FC-1/FC-2）：NormalOrderNpcManager.spawn public static 八参
 * （1.3.6 反编译 NormalOrderNpcManager.java:16-18）；FakePlayerFactory.get(ServerLevel,GameProfile)
 * （NeoForge 21.1.251 sources FakePlayerFactory.java:32）+FakePlayer extends ServerPlayer
 * （FakePlayer.java:97——player 形参仅作 tagNpc devMode 消息/addMapping 不消费位置，
 * OrderNpcManager.java:1117-1143/:1786 实读）。0.3.12 反射=防御式，本批施工定直 import
 * 【OTC 硬前置，fork 既定形态——OtcFaces.java:3-5 同款】。</p>
 *
 * <p>直迁改形三笔（对照 0.3.12 逐笔申报）：①签名 machinePos→counterPos——0.3.12 调用侧
 * 持有纸来源机引用，V5 落台 SUCCESS 臂持纸臂无 pick 引用，spawn 锚单点解析归桥
 * （{@link OtcFaces#nearestPairedMachine} 纯查询，null 臂 WARN+回落 counterPos 锚可见非静默
 * ——findSpawnPosNormal 搜索圈=锚 ±24 圆径向找椅，OrderNpcManager.java:1618-1659，
 * 圈内椅集在店界内基本同集，锚偏差仅生成位微移）；②反射→直 import（见上）；③spawn 成功
 * 加一行 INFO 观测面（0.3.12 无日志——真机验证需此行证明腿跑过；频度=每堂食单一行，
 * 与接单落台 INFO 同频）。其余语义逐字保形：delivery=true 跳过（外卖②线天然衔接）、
 * orderId 空 WARN、expiryTick/expirySys 缺省 -1、FakePlayer 临时对象不持币不入账
 * （JiuhuStationBlockEntity.java:51 教训面不在本桥适用域——OTC 内部仅作归属记录）。</p>
 */
public final class OrderSpawnBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderSpawnBridge");

    /** 顾客归属假人身份名（0.3.12 同值——仅 tagNpc/addMapping 归属记录用）。 */
    private static final String SPAWN_PROFILE_NAME = "MaidAutoOrder";

    private OrderSpawnBridge() {
    }

    /**
     * 堂食单落台成功后生成顾客 NPC（外卖单不生成——delivery=true 直接返回）。
     *
     * @param level      服务端世界
     * @param counterPos 落台操作台位（spawn 锚解析起点——见类注改形①）
     * @param nbt        订单纸面 NBT（DataCompat.copy 产物；null 臂 WARN 可见）
     */
    public static void spawnCustomerForOrder(ServerLevel level, BlockPos counterPos, CompoundTag nbt) {
        if (nbt == null) {
            LOGGER.warn("[mrb] 订单纸面 NBT 缺失，无法生成顾客（counter={}）", counterPos.toShortString());
            return;
        }
        boolean delivery = nbt.getBoolean("Delivery");
        if (delivery) {
            return;
        }
        String orderId = nbt.getString("OrderId");
        String customerName = nbt.getString("CustomerName");
        long expiryTick = nbt.contains("ExpiryTick") ? nbt.getLong("ExpiryTick") : -1L;
        long expirySys = nbt.contains("ExpiryTime") ? nbt.getLong("ExpiryTime") : -1L;
        if (orderId.isEmpty()) {
            LOGGER.warn("[mrb] 订单ID为空，无法生成顾客（counter={}）", counterPos.toShortString());
            return;
        }
        try {
            BlockPos anchorPos = spawnAnchor(level, counterPos);
            FakePlayer fakePlayer = FakePlayerFactory.get(level,
                    new GameProfile(UUID.randomUUID(), SPAWN_PROFILE_NAME));
            fakePlayer.moveTo((double) anchorPos.getX() + 0.5, (double) anchorPos.getY(),
                    (double) anchorPos.getZ() + 0.5, 0.0F, 0.0F);
            NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,
                    expiryTick, expirySys, nbt);
            LOGGER.info("[mrb] 接单顾客生成：orderId={} customer={} anchor={}",
                    orderId, customerName, anchorPos.toShortString());
        } catch (Throwable t) {
            LOGGER.error("[mrb] 自动接单生成顾客失败: orderId={} counter={}", orderId,
                    counterPos.toShortString(), t);
        }
    }

    /**
     * spawn 锚解析（改形①单点）：zone 内最近配对打单机位优先（0.3.12 语义=纸来源机位），
     * 解析失败 WARN+回落 counterPos 锚（观测可见非静默——瞬态配对窗内落台不应断顾客腿，
     * 锚偏差仅生成位微移见类注）。
     */
    private static BlockPos spawnAnchor(ServerLevel level, BlockPos counterPos) {
        OrderMachineBlockEntity anchor = OtcFaces.nearestPairedMachine(level, counterPos);
        if (anchor == null) {
            LOGGER.warn("[mrb] spawn 锚解析失败（zone 内无配对机），顾客生成锚回落操作台位：counter={}",
                    counterPos.toShortString());
            return counterPos;
        }
        return anchor.getBlockPos();
    }
}
