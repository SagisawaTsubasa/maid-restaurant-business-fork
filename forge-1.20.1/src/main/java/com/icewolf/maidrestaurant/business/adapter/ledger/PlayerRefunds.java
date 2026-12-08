package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家退款待领台账（V4.1 PlayerRefunds 直迁，Forge 1.20.1 SavedData 单参形态；PlayerOrderPayment 失败/超时
 * 退款腿配套——买家不在线时按 UUID 累计，登录自动发放）。绑定在主世界存储，随世界持久化。
 *
 * <p>消息键 {@code message.business.order.refunded} 沿用 V4.1 lang 键面（V5 lang 资产随
 * 呈现面 WP 落位，缺失键=原样键串渲染，非静默错误）。</p>
 */
@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerRefunds extends SavedData {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + PlayerRefunds.class.getSimpleName());

    private static final String NAME = "maid_restaurant_business_player_refunds";

    private final Map<UUID, Integer> pending = new HashMap<>();

    public static PlayerRefunds get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                PlayerRefunds::load, PlayerRefunds::new, NAME);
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

    /**
     * 玩家登录：发放其待领退款。v≤0 守卫为防御深度（R1-fix 主题 E 围栏后不可达：
     * {@link #load} 只入 &gt;0 值、{@link #refund} 拒 ≤0——保留零成本防外部改档）。
     * 次序=先动作后删（R2-fixb 主题八：peek→giveCoins→remove→setDirty→消息殿后——
     * 发放异常时条目仍在册=钱面无副作用，onPlayerLoggedIn catch ERROR 留痕后下次登录
     * 重试；消息抛（纯展示面）时钱面已闭环不重复发放——remove 若在消息后则消息抛=
     * 复制面比缺提示面重）。
     */
    public void grantOnLogin(ServerPlayer player) {
        Integer v = pending.get(player.getUUID());
        if (v != null && v > 0) {
            CoinUtils.giveCoins(player, v);
            pending.remove(player.getUUID());
            setDirty();
            player.displayClientMessage(
                    Component.translatable("message.business.order.refunded", v)
                            .withStyle(ChatFormatting.GOLD),
                    false);
        }
    }

    /**
     * 登录事件入口（R1-fix 主题 A：F-7974 兜底——登录事件面异常禁沿宿主分发链上抛，
     * try/catch Throwable+ERROR 全量留痕不吞静默；低频事件不套 entryGuard
     * （无自然 level+pos 节流键，全量留痕即可））。
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        try {
            PlayerRefunds.get(player.getServer()).grantOnLogin(player);
        } catch (Throwable t) {
            LOGGER.error("[mrb] 登录退款发放异常拦截（F-7974 兜底——不吞静默）：player={}", player, t);
        }
    }

    // ===== 持久化（V4.1 键面原样；R1-fix 主题 E 装载围栏+R2-fix C 精确判型）=====

    /**
     * 装载（R1-fix 主题 E F-7990 口径与四账同源；R2-fix C 精确判型：值语义=int 累计，
     * 写入面恒 putInt 强型=零误杀，浮点跨型（DoubleTag 100.9→getInt 截 100）=静默改值
     * 病灶，非精确 TAG_INT 一律拒收留痕不装默认；package-private static=同包行为钉直调，
     * SelfCheckV5Wp3 钉E）。拒收面=键非合法 UUID / 值非精确 TAG_INT 或 ≤0（拒优于降级：
     * 负值静默半退/零 UUID 滞留/浮点截断改值即本条病灶）。
     */
    static PlayerRefunds load(CompoundTag tag) {
        PlayerRefunds data = new PlayerRefunds();
        CompoundTag p = ShopLedger.compoundOrEmpty(tag, "pending", "player-refunds");
        for (String k : p.getAllKeys()) {
            UUID buyer;
            try {
                buyer = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                // 错误必须响（V4.1 直迁订正+主题 E 围栏：坏键=外部改档信号，留痕后整条跳过）
                LOGGER.warn("[mrb] 退款待领条目 UUID 损坏跳过 key={}：存档损坏或外部改档", k);
                continue;
            }
            if (!p.contains(k, Tag.TAG_INT) || p.getInt(k) <= 0) {
                LOGGER.warn("[mrb] 退款待领条目型别/值域非法拒收（F-7990 口径+R2-fix C 精确判型：不装默认）：key={} value={}",
                        k, p.get(k));
                continue;
            }
            data.pending.put(buyer, p.getInt(k));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag p = new CompoundTag();
        for (Map.Entry<UUID, Integer> e : pending.entrySet()) {
            p.putInt(e.getKey().toString(), e.getValue());
        }
        tag.put("pending", p);
        return tag;
    }
}
