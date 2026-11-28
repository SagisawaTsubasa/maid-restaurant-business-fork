package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mojang.authlib.GameProfile;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 打单机 × RestaurantCore 配对识别（机制 1，wiki 0.5.4——打单机叠放核心正上方即候选，
 * 三判据全过才写 otc_paired=true=女仆营业模式全桥总开关）。形态=v5-bridge-neo 旧分支 WP2
 * （9b71981，wiki ★WP2 已验形态）在 v5.0-neo 净基线树重落位；宿主挂点=mixin 注入（见
 * adapter/mixin/RestaurantCoreTickMixin）。
 *
 * <p>判据单源（R18）：配对位（{@link #pairingPos}）与逆算对称腿（{@link #corePosOf}）、识别（instanceof
 * OrderMachineBlockEntity，OTC 1.3.6 反编译 :68 public class）、owner 比对
 * （{@link #ownerMatches}）全收本类。owner 读取通道=OTC 公开 API
 * {@code snapshotStats().owner()}（反编译 :987 + RestaurantStats record :1152-1166 实证
 * restaurantOwner null→空串、无激活态门）；核心侧 owner=UUID（RestaurantKey record，
 * 0.5.2 反编译实证 owner=UUID、isEmpty()=name 空），经 GameProfileCache.get(UUID) 解析
 * 玩家名后与 OTC 侧名字串直比（NeoForge 21.1.251 joined jar javap 实证
 * getProfileCache() 直返 GameProfileCache、get(UUID) 返 Optional——1.21.1 形态）。</p>
 *
 * <p>状态语义（R17/R14）：evaluate 返回本次检查的配对态，调用方比对前态写
 * {@link #TAG_OTC_PAIRED}（核心 BE persistentData，getBoolean 缺省 false=旧存档自愈）。
 * 迁移事件（曾配对→机器消失/失配、未配对→配对成功）即时日志不节流（一次性事件）；
 * 机器在位但持续失配的稳态拒绝 WARN 全局节流 200 tick（shortcut: 节流跨所有核心共享，
 * 若真机多店密度使诊断混淆再拆每核心）。lastRejectionWarnGameTime=静态可变时间戳
 * （R14 豁免：自限时间戳非状态缓存，陈旧无害，重启归零最坏多一条 WARN）。节流判定
 * 纯函数化={@link #shouldWarn}（F-8185 哨兵减法溢出修复：旧减法形态在哨兵初值下恒
 * 回绕为负=WARN 从首条起全吞；四形态钉=SelfCheckV5Wp2 钉P6/SelfCheckV5Wp3 钉Q2）。</p>
 *
 * <p>LOADED 门=OtcCompat.LOADED 静态定值（WP1 复审形态：resolveLoaded try/catch 裸 JVM
 * 防御，类初始化触碰 ModList 的 headless 场景安全——旧分支 WP2 门曾为此临时改 isLoaded()
 * 方法形态，本形态语义等价升级取代）。evaluate 在 instanceof 触碰 OTC BE 类之前先查门，
 * OTC 缺席恒 false=纯前置店原样（全桥总开关门外零扩展生效）。</p>
 *
 * <p>WP2 边界：配对=纯拓扑+owner 判据，不读机器激活态（isActive 属 OTC 自身订单生成
 * 语义，WP3 订单翻译面再议）；otc_paired 不进 getUpdateTag（消费面全在服务端，客户端
 * 无消费点）。清理链（机制 1/处置账 #7）WP2 面：配对解除与拆打单机两场景=本类 evaluate
 * 迁移语义自然复位 otc_paired（机器消失/失配→false+迁移日志，禁反向顺序=无 OTC 消单
 * 映射可悬空）；拆店核心=BE 随亡、persistentData 同亡。shortcut: fork 侧深清理腿（撤
 * 在途 cancel/清锁定槽翻译记录/清事件对账记录）未落，随 WP3/WP4 载体落地时在各自清理点
 * 扩展（先 fork 清理再放行销毁纪律届时落），触发源=本类迁移语义与 BE 销毁点。</p>
 */
public final class OtcPairing {
    private static final Logger LOGGER = LoggerFactory.getLogger("MaidRestaurantBusiness/OtcPairing");
    private static final long REJECTION_WARN_INTERVAL_TICKS = 200L;
    private static long lastRejectionWarnGameTime = Long.MIN_VALUE;

    /** otc_paired NBT 键单源（R18 键面）：mixin 写面+WP3+ 读面共用；核心 BE persistentData。 */
    public static final String TAG_OTC_PAIRED = "otc_paired";

    private OtcPairing() {
    }

    /** 配对位单源（R18 键面）：打单机=RestaurantCore 正上方一格。public=WP3 校对面跨包消费（LedgerReconciler 配对位取点同源，禁复制 above 键面）。 */
    public static BlockPos pairingPos(BlockPos corePos) {
        return corePos.above();
    }

    /**
     * 配对位逆算单源（machine→core；R18 键面对称腿，R3-fix 主题 I）：核心=打单机正下方一格。
     * 消费面=OrderTranslator 捕获/撤纸、OtcFaces 归属校对、LedgerReconciler 巡检反查——
     * 禁在消费点再展开 below/above/pairingPos 组合（负向禁形钉=SelfCheckV5Wp4 钉PAIRING-NOCOMPOSE）。
     */
    public static BlockPos corePosOf(BlockPos machinePos) {
        return machinePos.below();
    }

    /**
     * 一次配对检查：返回本检查的配对态。previousPaired=前态（迁移日志判据用）。
     * OTC 缺席恒 false（缺席时永不可能曾配对，不迁移日志；本检查同时保 instanceof
     * 不触发 OTC 类加载——LOADED 门在前）；核心无 owner/名字解析失败/owner 不一致
     * 一律拒绝配对（拒绝原因节流可见，禁静默回落装正常）。
     */
    public static boolean evaluate(ServerLevel level, BlockPos corePos, @Nullable RestaurantKey restaurant, boolean previousPaired) {
        if (!OtcCompat.LOADED) {
            return false;
        }

        BlockEntity above = level.getBlockEntity(pairingPos(corePos));
        if (!(above instanceof OrderMachineBlockEntity machine)) {
            if (previousPaired) {
                LOGGER.warn("Order machine unpaired from restaurant core at {}: block above is no longer an order machine", corePos);
            }

            return false;
        }

        String coreOwnerName = resolveCoreOwnerName(level, restaurant);
        String machineOwnerName = machine.snapshotStats().owner();
        if (!ownerMatches(coreOwnerName, machineOwnerName)) {
            String rejection;
            if (restaurant == null || restaurant.isEmpty()) {
                rejection = "restaurant core has no owner";
            } else if (coreOwnerName == null) {
                rejection = "restaurant owner name unresolvable from profile cache";
            } else {
                rejection = "owner mismatch (machine owner '" + machineOwnerName + "', restaurant owner '" + coreOwnerName + "')";
            }

            if (previousPaired) {
                LOGGER.warn("Order machine unpaired from restaurant core at {}: {}", corePos, rejection);
            } else {
                warnThrottled(level.getGameTime(), "Order machine pairing rejected at {}: {}", corePos, rejection);
            }

            return false;
        }

        if (!previousPaired) {
            LOGGER.info("Order machine paired with restaurant core at {}: owner '{}' (restaurant '{}')", corePos, machineOwnerName, restaurant.name());
        }

        return true;
    }

    /** owner 判据单源（R18）：两侧名字串直比；核心侧 null/空串（无 owner/解析失败）一律 false。 */
    static boolean ownerMatches(@Nullable String coreOwnerName, @Nullable String machineOwnerName) {
        return coreOwnerName != null && !coreOwnerName.isEmpty() && coreOwnerName.equals(machineOwnerName);
    }

    @Nullable
    private static String resolveCoreOwnerName(ServerLevel level, @Nullable RestaurantKey restaurant) {
        if (restaurant == null || restaurant.isEmpty()) {
            return null;
        }

        Optional<GameProfile> profile = level.getServer().getProfileCache().get(restaurant.owner());
        return profile.map(GameProfile::getName).orElse(null);
    }

    /**
     * 稳态拒绝 WARN 节流判定（F-8185 修复——纯函数可钉面）：首条必响（哨兵不参与减法）、
     * 时钟回退必响（跨存档 gameTime 回跳防长噤）、常规间隔 200t。旧形态
     * {@code gameTime - last >= interval} 在 last=Long.MIN_VALUE 哨兵下恒回绕为负，WARN
     * 从首条起全吞（P2 open，WP3 随批清偿）。
     */
    public static boolean shouldWarn(long gameTime, long last) {
        return last == Long.MIN_VALUE || gameTime < last || gameTime - last >= REJECTION_WARN_INTERVAL_TICKS;
    }

    private static void warnThrottled(long gameTime, String format, Object... args) {
        if (shouldWarn(gameTime, lastRejectionWarnGameTime)) {
            lastRejectionWarnGameTime = gameTime;
            LOGGER.warn(format, args);
        }
    }
}
