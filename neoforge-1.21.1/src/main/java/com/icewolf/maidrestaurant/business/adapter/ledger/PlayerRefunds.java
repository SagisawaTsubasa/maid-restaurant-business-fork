package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家退款待领台账（V4.1 PlayerRefunds 直迁 1.21.1 形态；PlayerOrderPayment 失败/超时
 * 退款腿配套——买家不在线时按 UUID 累计，登录自动发放）。绑定在主世界存储，随世界持久化。
 *
 * <p>消息键 {@code message.business.order.refunded} 沿用 V4.1 lang 键面（V5 lang 资产随
 * 呈现面 WP 落位，缺失键=原样键串渲染，非静默错误）。</p>
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)
public final class PlayerRefunds extends SavedData {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + PlayerRefunds.class.getSimpleName());

    private static final String NAME = "maid_restaurant_business_player_refunds";

    private final Map<UUID, Integer> pending = new HashMap<>();

    public static PlayerRefunds get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlayerRefunds::new, PlayerRefunds::load,
                        DataFixTypes.SAVED_DATA_COMMAND_STORAGE),
                NAME);
    }

    /** 退款：买家在线直接发放并提示；不在线则累计待领。 */
    public void refund(MinecraftServer server, UUID buyer, String buyerName, int amount) {
        if (amount <= 0 || buyer == null) {
            return;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(buyer);
        if (online != null) {
            CoinUtils.giveCoins(online, amount);
            online.displayClientMessage(
                    Component.translatable("message.business.order.refunded", amount)
                            .withStyle(ChatFormatting.GOLD),
                    false);
        } else {
            pending.merge(buyer, amount, Integer::sum);
            setDirty();
        }
    }

    /** 玩家登录：发放其待领退款。 */
    public void grantOnLogin(ServerPlayer player) {
        Integer v = pending.remove(player.getUUID());
        if (v != null && v > 0) {
            CoinUtils.giveCoins(player, v);
            player.displayClientMessage(
                    Component.translatable("message.business.order.refunded", v)
                            .withStyle(ChatFormatting.GOLD),
                    false);
            setDirty();
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerRefunds refunds = PlayerRefunds.get(player.getServer());
            refunds.grantOnLogin(player);
        }
    }

    // ===== 持久化（V4.1 键面原样；坏 UUID 围栏直迁订正：静默吞→WARN 留痕）=====

    private static PlayerRefunds load(CompoundTag tag, HolderLookup.Provider provider) {
        PlayerRefunds data = new PlayerRefunds();
        CompoundTag p = tag.getCompound("pending");
        for (String k : p.getAllKeys()) {
            try {
                data.pending.put(UUID.fromString(k), p.getInt(k));
            } catch (IllegalArgumentException e) {
                // 错误必须响（V4.1 直迁订正：原形态静默吞——坏键=外部改档信号，留痕后跳过）
                LOGGER.warn("[mrb] 退款待领条目 UUID 损坏跳过 key={}：存档损坏或外部改档", k);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag p = new CompoundTag();
        for (Map.Entry<UUID, Integer> e : pending.entrySet()) {
            p.putInt(e.getKey().toString(), e.getValue());
        }
        tag.put("pending", p);
        return tag;
    }
}
