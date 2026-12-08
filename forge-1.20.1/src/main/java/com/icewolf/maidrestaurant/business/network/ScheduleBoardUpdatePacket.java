package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.registry.ScheduleBoardMenu;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表设值 C2S 包（V5 WP10 排班恢复批——0.3.12.3 ScheduleBoardUpdatePacket 低换形直迁，
 * 考古件=temp\wb-review\v5-forge-wp10\0312-ScheduleBoardUpdatePacket.java；包位
 * business.network 与 0.3.x 同名=零包移，唯一换形=BE import 落 adapter.block）：11 TYPE
 * 设值器（七开关+洗碗下限+营业时间+铃声+自动接单+备菜阈值〔055h TYPE_STOCK_THRESHOLD=11
 * ——Neo 同值跨线线协议对账锚；T3 案 X 烹饪 TYPE 退役留线协议 int 洞〕）
 * C2S 单载荷，编解码=BlockPos+type+boolValue+
 * intValue 四字段定长面（decode 按 type 判 int/bool 构造——0.3.x 原样）。归属通道=
 * schedule_board_channel（独立新通道施工定申报——见 ScheduleBoardNetwork 类注）；处理=
 * enqueueWork 主线程设值+setPacketHandled（Forge 网络面惯例，CollectNetwork 同款）。
 * 处理契约=R1-fix 三闸+Throwable 兜底（F-9209——0.3.x 单人本地形态直迁缺服务端权威闸消解）：
 * 菜单重验（containerMenu instanceof ScheduleBoardMenu+目标 pos equals）→距离 8 格
 * （distanceToSqr>64.0 拒——与菜单臂静态形态默认阈同基准）→isLoaded 纯查询禁促载
 * （F-7977 家族）→BE 现取；异常=ERROR 落日志本包跳过不穿网络链。权限面=菜单打开即
 * 交互权（板无 owner 语义——BE setter 纯赋值零 owner 字段，0.3.x 公共板契约一致）；
 * BE 侧 set 系自带钳位（洗碗下限/营业时间）+syncToClient 回推，备菜阈值=值域拒写单源
 * （BE setter 域外 WARN 返 false 不落值——055h Neo setStockThreshold 同形；GUI 无回读校验
 * 不变，拒写臂=GUI 数字保持旧值=真值）。
 */
public class ScheduleBoardUpdatePacket {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoardUpdatePacket");

    public static final int TYPE_AUTO_ENABLED = 0;
    public static final int TYPE_AUTO_DELIVERY = 1;
    public static final int TYPE_AUTO_PACKAGING = 2;
    // T3 案 X：TYPE_AUTO_COOKING(3) 退役（线协议 int 洞=旧端类型 3 落 switch 空档安全忽略，
    // 余下 TYPE 字面各自独立不重排）
    public static final int TYPE_AUTO_PRE_COOKING = 4;
    public static final int TYPE_AUTO_COLLECT = 5;
    public static final int TYPE_AUTO_WASH = 6;
    public static final int TYPE_MIN_PLATES = 7;
    public static final int TYPE_WORK_SCHEDULE = 8;
    public static final int TYPE_BELL_ENABLED = 9;
    public static final int TYPE_AUTO_ACCEPT = 10;
    /** 备菜阈值写（055h——Neo TYPE_STOCK_THRESHOLD 同值=11 跨线线协议对账锚；值载体=板 BE 开关组）。 */
    public static final int TYPE_STOCK_THRESHOLD = 11;

    private final BlockPos pos;
    private final int type;
    private final boolean boolValue;
    private final int intValue;

    public ScheduleBoardUpdatePacket(BlockPos pos, int type, boolean value) {
        this.pos = pos;
        this.type = type;
        this.boolValue = value;
        this.intValue = 0;
    }

    public ScheduleBoardUpdatePacket(BlockPos pos, int type, int value) {
        this.pos = pos;
        this.type = type;
        this.boolValue = false;
        this.intValue = value;
    }

    public static void encode(ScheduleBoardUpdatePacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeInt(msg.type);
        buf.writeBoolean(msg.boolValue);
        buf.writeInt(msg.intValue);
    }

    public static ScheduleBoardUpdatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int type = buf.readInt();
        boolean boolValue = buf.readBoolean();
        int intValue = buf.readInt();
        if (type == TYPE_MIN_PLATES || type == TYPE_WORK_SCHEDULE || type == TYPE_STOCK_THRESHOLD) {
            return new ScheduleBoardUpdatePacket(pos, type, intValue);
        }
        return new ScheduleBoardUpdatePacket(pos, type, boolValue);
    }

    public static void handle(ScheduleBoardUpdatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            try {
                // 闸①菜单重验（写口重验——CollectNetwork.java:125 同族形态）：菜单未开/目标不符=拒
                if (!(player.containerMenu instanceof ScheduleBoardMenu menu)
                        || !menu.getBlockPos().equals(msg.pos)) {
                    return;
                }
                // 闸②距离 8 格（64.0 基准=菜单臂静态形态默认阈同值——JiuhuStationBlockEntity 先例同值）
                if (player.distanceToSqr(Vec3.atCenterOf(msg.pos)) > 64.0) {
                    return;
                }
                // 闸③纯查询禁促载（F-7977 家族形态）：区块未载=拒（BE 现取前置）
                if (!player.level().isLoaded(msg.pos)) {
                    return;
                }
                BlockEntity be = player.level().getBlockEntity(msg.pos);
                if (!(be instanceof ScheduleBoardBlockEntity board)) return;
                switch (msg.type) {
                    case TYPE_AUTO_ENABLED: board.setAutoEnabled(msg.boolValue); break;
                    case TYPE_AUTO_DELIVERY: board.setAutoDelivery(msg.boolValue); break;
                    case TYPE_AUTO_PACKAGING: board.setAutoPackaging(msg.boolValue); break;
                    case TYPE_AUTO_PRE_COOKING: board.setAutoPreCooking(msg.boolValue); break;
                    case TYPE_AUTO_COLLECT: board.setAutoCollect(msg.boolValue); break;
                    case TYPE_AUTO_WASH: board.setAutoWash(msg.boolValue); break;
                    case TYPE_MIN_PLATES: board.setMinPlatesToWash(msg.intValue); break;
                    // 备菜阈值写通道（055h——值域闸在 BE setter 域外拒写+WARN 返 false；Neo
                    // writeShopRule 单源+无机臂玩家红字面=附件写失败面 forge 不存在〔写目标=板
                    // 本体，包闸③后 BE 判型非空——宿主差申报 F-9386/F-9366 自然满足〕）
                    case TYPE_STOCK_THRESHOLD: board.setStockThreshold(msg.intValue); break;
                    case TYPE_WORK_SCHEDULE: board.setWorkSchedule(msg.intValue); break;
                    case TYPE_BELL_ENABLED: board.setBellEnabled(msg.boolValue); break;
                    case TYPE_AUTO_ACCEPT: board.setAutoAccept(msg.boolValue); break;
                }
            } catch (Throwable t) {
                LOGGER.error("[mrb] 排班表设值包处理异常（本包跳过，不穿网络链）：player={} pos={} type={}",
                        player.getName().getString(), msg.pos, msg.type, t);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
