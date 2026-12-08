package com.icewolf.maidrestaurant.business.adapter.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.network.ScheduleBoardUpdatePacket;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表网络面（V5 WP10 排班恢复批——形态沿 CollectNetwork 先例）：C2S 单载荷
 * （{@link ScheduleBoardUpdatePacket} 11 TYPE 设值器）。独立新通道=施工定申报
 * （2026-12-02，落门）：collect_channel=收款栏专用三载荷（V4.1 6b26e71 直迁契约面）
 * 不混装排班载荷；WireVersion.IMPLEMENTATION 语义=收款栏 wire 版本串（类注自证消费点
 * 三处全在 CollectNetwork），不联动排班面——本通道版本谓词恒等 {@code "1"}（混版拒连
 * 同款形态，双端同 jar 恒等）。id 分配=0（单载荷）。S2C 无载荷：BE 配置回推走
 * getUpdatePacket/getUpdateTag（sendBlockUpdated——0.3.x 同款 BE data 面，syncToClient）。
 *
 * <p>线程面：Forge SimpleChannel handler 恒网络线程——C2S enqueueWork 主线程设值
 * （载荷 handle 自带，CollectNetwork 同款）；setPacketHandled(true) 标记消费。
 *
 * <p>R14 豁免登记：{@link #channel}/{@link #registered}=JVM 单次装配静态（RuntimeState
 * 类注豁免清单同步），注册口=组合根 commonSetup 单次调用（幂等守卫 reuseLifecycle
 * CollectNetwork 同款——重复调用 WARN 返）。
 */
public final class ScheduleBoardNetwork {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoardNetwork");

    /** 排班通道 wire 版本串（独立于 WireVersion——类注施工定申报）。 */
    private static final String SCHEDULE_WIRE_VERSION = "1";

    /** schedule_board_channel（JVM 单次装配——R14 豁免清单登记面）。 */
    private static volatile SimpleChannel channel;

    /** 注册幂等守卫（CollectNetwork.registered 同款 JVM 单次形态）。 */
    private static boolean registered;

    private ScheduleBoardNetwork() {
    }

    /**
     * 通道装配+单载荷注册（组合根 commonSetup 单次调入；enqueueWork 上下文由调用方
     * FMLCommonSetupEvent#enqueueWork 提供——本面只做注册，零 tick 面）。
     */
    public static void register() {
        if (registered) {
            LOGGER.warn("[mrb] ScheduleBoardNetwork 重复注册拒绝（JVM 单次装配面）");
            return;
        }
        registered = true;
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "schedule_board_channel"),
                () -> SCHEDULE_WIRE_VERSION,
                SCHEDULE_WIRE_VERSION::equals,
                SCHEDULE_WIRE_VERSION::equals);
        channel.registerMessage(0, ScheduleBoardUpdatePacket.class,
                ScheduleBoardUpdatePacket::encode, ScheduleBoardUpdatePacket::decode,
                ScheduleBoardUpdatePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        LOGGER.info("[mrb] 排班表网络通道已注册（schedule_board_channel wire 1：update C2S 单载荷）");
    }

    /** GUI 设值发送口（presentation ScheduleBoardScreen 消费——通道单源，禁摸 channel 字段）。 */
    public static void sendUpdate(ScheduleBoardUpdatePacket msg) {
        channel.sendToServer(msg);
    }
}
