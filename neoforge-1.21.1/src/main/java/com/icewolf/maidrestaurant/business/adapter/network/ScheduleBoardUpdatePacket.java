package com.icewolf.maidrestaurant.business.adapter.network;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.menu.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ShopRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表更新网络包（V5-WP10 主题④排班表恢复——0.3.0 同名类直迁裁形：TYPE_MIN_PLATES 裁除
 * 〔两阈值载体=打单机附件，V5 裁定 2026-11-10 R3#10 在案，GUI 无阈值行〕；TYPE_AUTO_ACCEPT
 * 保留〔V5 BE 开关组含 autoAccept〕。现状订正（判断书-R1 T8/[7]——F-9262/D-2 复活）：
 * TYPE_MIN_PLATES=7 在役（阈值行已恢复——上句裁除口径为沿革记录））。注册=ScheduleBoardNetwork
 * （playToServer，主线程 enqueueWork 防御深度同 CollectNetwork 口径）。
 *
 * <p>T1a/F-9197 C2S 鉴权腿（0.3.0 原件无网络威胁模型，V5 补齐）：handle 三闸=①菜单闸
 * （containerMenu instanceof ScheduleBoardMenu+菜单 pos 与包 pos 绑定——CollectNetwork
 * 菜单闸同族，GUI 隐藏≠入口不存在）→②isLoaded 纯查询闸（F-7977 家族——禁主线程同步
 * 载区块 DoS）→③BE 判型。恶意包/越权写/DoS 动态面实测归 WP8 真机清单。</p>
 */
public class ScheduleBoardUpdatePacket implements CustomPacketPayload {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoardUpdatePacket");
    public static final Type<ScheduleBoardUpdatePacket> TYPE = new Type<>(
            ResourceLocation.tryParse("maid_restaurant_business:schedule_board_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ScheduleBoardUpdatePacket> STREAM_CODEC = StreamCodec.of(
            (buf, msg) -> {
                // 防御性检查：pos 为 null 时使用原点，避免 NPE 导致玩家断开连接（0.3.0 原样）
                BlockPos posToWrite = msg.pos != null ? msg.pos : BlockPos.ZERO;
                buf.writeBlockPos(posToWrite);
                buf.writeInt(msg.type);
                buf.writeBoolean(msg.boolValue);
                buf.writeInt(msg.intValue);
            },
            buf -> new ScheduleBoardUpdatePacket(
                    buf.readBlockPos(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readInt()
            )
    );

    public static final int TYPE_AUTO_ENABLED = 0;
    public static final int TYPE_AUTO_DELIVERY = 1;
    public static final int TYPE_AUTO_PACKAGING = 2;
    public static final int TYPE_AUTO_COOKING = 3;
    public static final int TYPE_AUTO_PRE_COOKING = 4;
    public static final int TYPE_AUTO_COLLECT = 5;
    public static final int TYPE_AUTO_WASH = 6;
    /** 洗碗下限阈值写（F-9262/D-2 复活——0.3.0 裁除空位槽 7 复用；载体=打单机附件 ShopRules 案 B）。 */
    public static final int TYPE_MIN_PLATES = 7;
    public static final int TYPE_WORK_SCHEDULE = 8;
    public static final int TYPE_BELL_ENABLED = 9;
    public static final int TYPE_AUTO_ACCEPT = 10;

    private final BlockPos pos;
    private final int type;
    private final boolean boolValue;
    private final int intValue;

    public ScheduleBoardUpdatePacket(BlockPos pos, int type, boolean boolValue, int intValue) {
        this.pos = pos;
        this.type = type;
        this.boolValue = boolValue;
        this.intValue = intValue;
    }

    /** 开关型便利构造（0.3.0 原样）。 */
    public ScheduleBoardUpdatePacket(BlockPos pos, int type, boolean value) {
        this(pos, type, value, 0);
    }

    /** 数值型便利构造（0.3.0 原样——营业时间循环）。 */
    public ScheduleBoardUpdatePacket(BlockPos pos, int type, int value) {
        this(pos, type, false, value);
    }

    public BlockPos getPos() {
        return pos;
    }

    public int getType() {
        return type;
    }

    public void handle(ServerPlayer player) {
        if (player == null || this.pos == null) {
            return;
        }
        // T1a/F-9197 闸①菜单闸：只处理本屏板会话（CollectNetwork 菜单闸同族——GUI 隐藏≠入口不存在）
        if (!(player.containerMenu instanceof ScheduleBoardMenu menu)
                || !menu.getBlockPos().equals(this.pos)) {
            return;
        }
        // T1a/F-9197 闸②isLoaded 纯查询闸（F-7977 家族）：禁主线程同步载区块
        if (!player.level().isLoaded(this.pos)) {
            return;
        }
        // T7/F-9219 Throwable 护栏（CollectNetwork 家规形——写包处理异常本包跳过不穿网络链；
        // 节流 ERROR=RuntimeState.shouldLog 1200t，键=dim|schedule-board-packet|posLong）
        try {
            BlockEntity be = player.level().getBlockEntity(this.pos);
            if (!(be instanceof ScheduleBoardBlockEntity board)) {
                return;
            }
            switch (this.type) {
                case TYPE_AUTO_ENABLED -> board.setAutoEnabled(this.boolValue);
                case TYPE_AUTO_DELIVERY -> board.setAutoDelivery(this.boolValue);
                case TYPE_AUTO_PACKAGING -> board.setAutoPackaging(this.boolValue);
                case TYPE_AUTO_COOKING -> board.setAutoCooking(this.boolValue);
                case TYPE_AUTO_PRE_COOKING -> board.setAutoPreCooking(this.boolValue);
                case TYPE_AUTO_COLLECT -> board.setAutoCollect(this.boolValue);
                case TYPE_AUTO_WASH -> board.setAutoWash(this.boolValue);
                case TYPE_WORK_SCHEDULE -> board.setWorkSchedule(this.intValue);
                case TYPE_BELL_ENABLED -> board.setBellEnabled(this.boolValue);
                case TYPE_AUTO_ACCEPT -> board.setAutoAccept(this.boolValue);
                // F-9262/D-2（案 B）：阈值载体=打单机附件 ShopRules——排班表 GUI 行经本包
                // 读写绑定机附件值（排班表=编辑视图，消费链 WaiterWashTask 读同一附件值）。
                // 写口值域闸在 ShopRules.setMinPlatesToWash（域外拒写 WARN）；附件变更后
                // machine.setChanged() 标脏（BE 附件持久化纪律）。
                case TYPE_MIN_PLATES -> {
                    if (board.hasBoundMachine() && board.getBoundMachinePos() != null
                            && player.level().isLoaded(board.getBoundMachinePos())
                            && player.level().getBlockEntity(board.getBoundMachinePos())
                                    instanceof OrderMachineBlockEntity machine) {
                        if (machine.getData(ModAttachments.SHOP_RULES)
                                .setMinPlatesToWash(this.intValue)) {
                            machine.setChanged();
                        }
                    } else {
                        String noMachineKey = player.level().dimension().location()
                                + "|schedule-board-packet|" + this.pos.asLong() + "|min-plates-no-machine";
                        if (RuntimeState.get().shouldLog(noMachineKey,
                                player.level().getGameTime(), 1200L)) {
                            LOGGER.warn("[mrb] 阈值写跳过（排班表无绑定机或机缺位）：board={} v={}",
                                    this.pos.toShortString(), this.intValue);
                        }
                    }
                }
                default -> {
                    // 未知型=静默丢包面（旧客户端发新版未知型防御——禁越权写 BE）
                }
            }
        } catch (Throwable t) {
            String key = player.level().dimension().location() + "|schedule-board-packet|" + this.pos.asLong();
            if (RuntimeState.get().shouldLog(key, player.level().getGameTime(), 1200L)) {
                LOGGER.error("[mrb] 排班表更新包处理异常（本包跳过，不穿网络链）：pos={}",
                        this.pos.toShortString(), t);
            }
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
