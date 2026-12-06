package com.icewolf.maidrestaurant.business.adapter.network;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.menu.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ShopRules;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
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
 * <p>T1a/F-9197 C2S 鉴权腿（0.3.0 原件无网络威胁模型，V5 补齐）：handle 四闸=①菜单闸
 * （containerMenu instanceof ScheduleBoardMenu+菜单 pos 与包 pos 绑定——CollectNetwork
 * 菜单闸同族，GUI 隐藏≠入口不存在）→②isLoaded 纯查询闸（F-7977 家族——禁主线程同步
 * 载区块 DoS）→③BE 判型→④归属闸（T2/F-9353——归属闸在位：板已绑机则绑定机 owner 判
 * 越权，归属不可判定拒写+节流 WARN）。DoS 动态面实测归 WP8 真机清单。</p>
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
    /** 备菜阈值写（V5.0 备菜阈值批 S3——D-新⑥ 照 TYPE_MIN_PLATES 案 B 载体同构）。 */
    public static final int TYPE_STOCK_THRESHOLD = 11;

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
            // T2/F-9353 闸④归属闸（板归属权威=绑定机 owner；三知情默认 2026-12-06：无主机放行
            // =收款栏「无主首收领店」同口径/不做距离闸/不追溯清理存量抢绑）：板已绑机则机主=玩家
            // 名才放行（OtcPairing.ownerMatches 单源 R18）；机未载/缺位/owner 读到 null=归属不可
            // 判定拒写+节流 WARN（禁静默回落）。无绑机板不设闸（0.3.x 无归属面，bind 同口径）。
            if (board.hasBoundMachine() && board.getBoundMachinePos() != null) {
                BlockPos machinePos = board.getBoundMachinePos();
                String denyReason;
                if (!player.level().isLoaded(machinePos)) {
                    denyReason = "machine-unloaded";
                } else if (!(player.level().getBlockEntity(machinePos)
                        instanceof OrderMachineBlockEntity boundMachine)) {
                    denyReason = "machine-missing";
                } else {
                    String machineOwnerName = boundMachine.snapshotStats().owner();
                    if (machineOwnerName == null) {
                        denyReason = "owner-null";
                    } else if (!machineOwnerName.isEmpty()
                            && !OtcPairing.ownerMatches(machineOwnerName,
                                    player.getGameProfile().getName())) {
                        denyReason = "not-owner";
                    } else {
                        denyReason = null;
                    }
                }
                if (denyReason != null) {
                    String denyKey = player.level().dimension().location()
                            + "|schedule-board-packet|" + this.pos.asLong() + "|ownership|" + denyReason;
                    if (RuntimeState.get().shouldLog(denyKey,
                            player.level().getGameTime(), 1200L)) {
                        LOGGER.warn("[mrb] 排班表更新包拒绝（归属闸）：board={} machine={} reason={} player={}",
                                this.pos.toShortString(), machinePos.toShortString(),
                                denyReason, player.getGameProfile().getName());
                    }
                    if ("not-owner".equals(denyReason)) {
                        // 越权写=玩家可见提示（复用既有键 message.business.collect.not_owner，不新增键）
                        player.displayClientMessage(Component.translatable(
                                "message.business.collect.not_owner").withStyle(ChatFormatting.RED), false);
                    } else if ("machine-unloaded".equals(denyReason) || "machine-missing".equals(denyReason)) {
                        // F-9362 机未载/缺位两臂=归属不可判定一键双臂（原仅节流 WARN 对玩家静默；owner-null 死臂不可达不加提示；闸语义不变只让拒绝可见）
                        player.displayClientMessage(Component.translatable(
                                "message.business.board.machine_unreachable").withStyle(ChatFormatting.RED), false);
                    }
                    return;
                }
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
                // 写通道单源=writeShopRule（V5.0 备菜阈值批 R18 收口：两阈值 case 同构面
                // 禁复制；写口值域闸在 ShopRules.set* 域外拒写 WARN；变更后 setChanged）。
                case TYPE_MIN_PLATES -> writeShopRule(player, board, "min-plates-no-machine",
                        rules -> rules.setMinPlatesToWash(this.intValue), this.intValue);
                case TYPE_STOCK_THRESHOLD -> writeShopRule(player, board, "stock-threshold-no-machine",
                        rules -> rules.setStockThreshold(this.intValue), this.intValue);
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

    /**
     * 阈值写通道单源（TYPE_MIN_PLATES/TYPE_STOCK_THRESHOLD 两 case 同构面 R18 收口）：
     * 绑定机 ShopRules 附件写口（值域闸在 ShopRules.set*——域外拒写 WARN；拒写返回
     * false 不标脏）；写成功后 machine.setChanged() 标脏（BE 附件持久化纪律）；无机臂
     * 节流 WARN 键按 cause 参数分面（同族两键互不吞节流窗）+玩家红字提示（055h R1-fix
     * F-9386+F-9366 清偿——F-9362 归属闸拒绝臂先例同型「拒绝必须玩家可见」；未绑定=
     * machine_unbound 新键、写腿时不可达=复用 machine_unreachable，R26 文案按消费点
     * 分句；红字不回滚 GUI 数字——DataSlot 显示旧值=真值）。
     */
    private static void writeShopRule(ServerPlayer player, ScheduleBoardBlockEntity board,
                                      String warnCause, Predicate<ShopRules> writer, int value) {
        if (board.hasBoundMachine() && board.getBoundMachinePos() != null
                && player.level().isLoaded(board.getBoundMachinePos())
                && player.level().getBlockEntity(board.getBoundMachinePos())
                        instanceof OrderMachineBlockEntity machine) {
            if (writer.test(machine.getData(ModAttachments.SHOP_RULES))) {
                machine.setChanged();
            }
        } else {
            String noMachineKey = player.level().dimension().location()
                    + "|schedule-board-packet|" + board.getBlockPos().asLong() + "|" + warnCause;
            if (RuntimeState.get().shouldLog(noMachineKey,
                    player.level().getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 阈值写跳过（排班表无绑定机或机缺位）：board={} cause={} v={}",
                        board.getBlockPos().toShortString(), warnCause, value);
            }
            // F-9386+F-9366 清偿：无机臂玩家知情（F-9362 先例同型红字；未绑定/写腿不可达
            // 分键——R26 文案按消费点分句）
            player.displayClientMessage(Component.translatable(
                    board.hasBoundMachine() && board.getBoundMachinePos() != null
                            ? "message.business.board.machine_unreachable"
                            : "message.business.board.machine_unbound")
                    .withStyle(ChatFormatting.RED), false);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
