package com.icewolf.maidrestaurant.business.adapter.ledger;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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

    /**
     * 退款：买家在线直接发放并提示；不在线则累计待领。发放腿=R26 对称收口（R3-fix
     * T8/F-8250）：实发数经 {@link SettlementGateway#giveCoinsLongSafe}（单块抛=分块续发+
     * catch 落实发数——直调 void giveCoins 的双退/少收病灶除根），差额挂 pending 台账
     * （离线腿同机制、登录自动补发、load/save 围栏在位——资金不丢）；消息按实发数
     *（given&lt;=0 不发消息——禁谎报已退）。
     *
     * @return 实发数（差额已挂 pending——调用方观测腿 given&lt;amount WARN 用）
     */
    public long refund(MinecraftServer server, UUID buyer, String buyerName, int amount) {
        if (amount <= 0 || buyer == null) {
            return 0L;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(buyer);
        if (online != null) {
            long given = SettlementGateway.giveCoinsLongSafe(online, amount);
            if (given < amount) {
                // 差额挂 pending（发放台账兜底——登录自动补发；int 收窄安全：amount 本身 int，
                // given≤amount≤int 上界）
                pending.merge(buyer, (int) (amount - given), Integer::sum);
                setDirty();
                LOGGER.warn("[mrb] 退款在线发放差额挂账（giveCoinsLongSafe 实发<应付——pending 登录补发兜底）：buyer={} amount={} given={}",
                        buyer, amount, given);
            }
            if (given > 0) {
                online.displayClientMessage(
                        Component.translatable("message.business.order.refunded", given)
                                .withStyle(ChatFormatting.GOLD),
                        false);
            }
            return given;
        }
        pending.merge(buyer, amount, Integer::sum);
        setDirty();
        return 0L;
    }

    /**
     * 玩家登录：发放其待领退款。v≤0 守卫为防御深度（R1-fix 主题 E 围栏后不可达：
     * {@link #load} 只入 &gt;0 值、{@link #refund} 拒 ≤0——保留零成本防外部改档）。
     * R3-fix T8/F-8250 镜像分支同判据（R26）：先 get 后发（原先删后发=发放中异常/少发
     * 即买家已删待领额丢单的病灶除根）——given&gt;=v 才 remove，差额 put 回留待领台账
     * 下次登录补发。
     */
    public void grantOnLogin(ServerPlayer player) {
        Integer v = pending.get(player.getUUID());
        if (v != null && v > 0) {
            long given = SettlementGateway.giveCoinsLongSafe(player, v);
            if (given >= v) {
                pending.remove(player.getUUID());
            } else {
                // 差额回存（int 收窄安全：v 本身 int，given≤v≤int 上界）
                pending.put(player.getUUID(), (int) (v - given));
                LOGGER.warn("[mrb] 登录退款发放差额回存（giveCoinsLongSafe 实发<应付——剩余额留待领台账下次登录补发）：player={} 应发={} 实发={}",
                        player.getUUID(), v, given);
            }
            if (given > 0) {
                player.displayClientMessage(
                        Component.translatable("message.business.order.refunded", given)
                                .withStyle(ChatFormatting.GOLD),
                        false);
            }
            setDirty();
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
    static PlayerRefunds load(CompoundTag tag, HolderLookup.Provider provider) {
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
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag p = new CompoundTag();
        for (Map.Entry<UUID, Integer> e : pending.entrySet()) {
            p.putInt(e.getKey().toString(), e.getValue());
        }
        tag.put("pending", p);
        return tag;
    }
}
