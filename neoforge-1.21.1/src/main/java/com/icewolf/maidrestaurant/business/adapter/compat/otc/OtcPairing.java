package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.mastermarisa.maid_restaurant.block.RestaurantCoreBlock;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 打单机 × RestaurantCore 配对识别（机制 1，wiki 0.5.4——WP9 水平排列绑定：打单机与核心
 * <b>左右紧邻</b>（核心 FACING 的 getClockWise/getCounterClockWise 两翼位）即候选，三判据全过
 * 才置 otc_paired=true=女仆营业模式全桥总开关；先到先得锁机位=配对成功即写
 * {@link #TAG_PAIRED_MACHINE}（posLong），两翼同 valid 时顺时针翼优先，服务端 tick 串行
 * 无竞态（计划书 §3b a 节 2026-12-01 用户裁，「叠放」术语废止）。宿主挂点=mixin 注入
 * （见 adapter/mixin/RestaurantCoreTickMixin）。参照系实证=核心自带水平朝向
 * HorizontalDirectionalOnlyBlock（0.5.3 反编译 RestaurantCoreBlock.java:23 extends
 * HorizontalDirectionalOnlyBlock、createBlockStateDefinition add FACING——WP9 重取证）。
 *
 * <p>判据单源（R18）：翼几何（{@link #isWingNeighbor}）、机器→核心反查（{@link #wingCoreOf}
 * ——锁定核优先，无锁=几何先见；禁在消费点展开 relative/getClockWise 组合）、锁机位读取
 * （{@link #pairedMachinePos}/{@link #pairedMachineOf}）、识别（instanceof
 * OrderMachineBlockEntity，OTC 1.3.6 反编译 :68 public class）、owner 比对
 * （{@link #ownerMatches}）全收本类。owner 读取通道=OTC 公开 API
 * {@code snapshotStats().owner()}（OTC 1.3.6 未换版）；核心侧 0.5.3 owner=BE
 * {@code getOwner()} UUID 字段（0.5.3 RestaurantCoreBlockEntity.java:39 private UUID owner
 * /:77 getOwner 实证——setRestaurant(key, owner) 双写），经 GameProfileCache.get(UUID)
 * 解析玩家名后与 OTC 侧名字串直比（NeoForge 21.1.251 joined jar javap 实证 getProfileCache()
 * 直返 GameProfileCache、get(UUID) 返 Optional）；RestaurantKey.ownerName 降级为执照缓存
 * 显示名（0.5.3 getOwnerName :53，真身份=uuid，宿主 syncDisplay :175-198 自动刷新缓存）。</p>
 *
 * <p>先到先得与互斥（WP9）：锁载体=核心 persistentData（{@link #TAG_OTC_PAIRED} 布尔+
 * {@link #TAG_PAIRED_MACHINE} posLong；旧档只有布尔无机位键=回退纯前置店待重锁自愈，
 * 存档不兼容已裁定无迁移负担）。evaluate 稳定校验=锁定位机器在位+owner 合+仍在翼位；
 * 失守（核心被旋转→左右换边/机位移置）→两翼重扫（另一翼自动重配=自愈写入清理链：重扫
 * 失败即 otc_paired 翻 false+机位键清除=mixin 清链写面，心跳门停+下游消费面闸断，重配
 * 成功后心跳复行撤纸自愈）。互斥=候选机位四邻已有他核锁定（TAG 布尔+锁机位=本机位）即拒
 * （防同机双核配对——wingCoreOf 锁定优先与 SettlementGateway 归属反查的 determinism 前提）。
 * shortcut: wingCoreOf「无锁双翼邻核」病态布局（两核同翼邻一机且皆未配对）取几何先见，
 * 何时升级=真机出现该布局歧义告警再改双核消解。</p>
 *
 * <p>状态语义（R17/R14）：evaluate 返回本次锁定的机位（null=未配对，布尔态由调用方从
 * 返回值导出持久化）。迁移事件（曾配对→机器消失/失联/易主、未配对→配对成功）即时日志
 * 不节流（一次性事件）；机器在位但持续失配的稳态拒绝 WARN 全局节流 200 tick（shortcut:
 * 节流跨所有核心共享，若真机多店密度使诊断混淆再拆每核心）。lastRejectionWarnGameTime=
 * 静态可变时间戳（R14 豁免：自限时间戳非状态缓存，陈旧无害，重启归零最坏多一条 WARN）。
 * 节流判定纯函数化={@link #shouldWarn}（F-8185 哨兵减法溢出修复：旧减法形态在哨兵初值下
 * 恒回绕为负=WARN 从首条起全吞；四形态钉=SelfCheckV5Wp2 钉P6/SelfCheckV5Wp3 钉Q2）。</p>
 *
 * <p>LOADED 门=OtcCompat.LOADED 静态定值（WP1 复审形态：resolveLoaded try/catch 裸 JVM
 * 防御，类初始化触碰 ModList 的 headless 场景安全）。evaluate 在 instanceof 触碰 OTC BE
 * 类之前先查门，OTC 缺席恒 null=纯前置店原样（全桥总开关门外零扩展生效）。</p>
 *
 * <p>WP9 边界：配对=纯拓扑+owner 判据，不读机器激活态（isActive 属 OTC 自身订单生成
 * 语义）；otc_paired 不进 getUpdateTag（消费面全在服务端，客户端无消费点）。清理链
 * （机制 1/处置账 #7）：配对解除与拆机两场景=evaluate 迁移语义自然复位（机器消失/失联/
 * 失配→null+迁移日志，禁反向顺序=无 OTC 消单映射可悬空）；拆店核心=BE 随亡、
 * persistentData 同亡。fork 侧深清理腿（撤在途 cancel/清锁定槽翻译记录/清事件对账记录）
 * 随 WP3/WP4 载体清理点扩展（触发源=本类迁移语义与 BE 销毁点）。</p>
 */
public final class OtcPairing {
    private static final Logger LOGGER = LoggerFactory.getLogger("MaidRestaurantBusiness/OtcPairing");
    private static final long REJECTION_WARN_INTERVAL_TICKS = 200L;
    private static long lastRejectionWarnGameTime = Long.MIN_VALUE;

    /** otc_paired NBT 键单源（R18 键面）：mixin 写面+WP3+ 读面共用；核心 BE persistentData。 */
    public static final String TAG_OTC_PAIRED = "otc_paired";

    /** 先到先得锁机位 NBT 键单源（WP9，R18 键面）：posLong；写面=mixin 配对职，读面全收本类。 */
    public static final String TAG_PAIRED_MACHINE = "otc_paired_machine";

    private OtcPairing() {
    }

    /**
     * 翼几何单源（R18 键面；WP9 钉P2 纯数学可钉面）：machinePos 是否落在 corePos（FACING=
     * coreFacing）左右翼位——顺时针翼=getClockWise、逆时针翼=getCounterClockWise。几何只住
     * 本类，消费点禁散写 relative/getClockWise 组合（钉PAIRING-NOCOMPOSE 族禁形）。
     */
    public static boolean isWingNeighbor(BlockPos corePos, Direction coreFacing, BlockPos machinePos) {
        return machinePos.equals(corePos.relative(coreFacing.getClockWise()))
                || machinePos.equals(corePos.relative(coreFacing.getCounterClockWise()));
    }

    /**
     * 锁机位读取单源（WP9）：核心 persistentData 的 otc_paired 布尔+otc_paired_machine
     * posLong。布尔 true 而无机位键（旧档回退形态）=null——调用方按未配对面处理，配对职
     * 两翼重扫自愈重锁。
     */
    @Nullable
    public static BlockPos pairedMachinePos(RestaurantCoreBlockEntity core) {
        CompoundTag data = core.getPersistentData();
        if (!data.getBoolean(TAG_OTC_PAIRED)
                || !data.contains(TAG_PAIRED_MACHINE, CompoundTag.TAG_LONG)) {
            return null;
        }
        return BlockPos.of(data.getLong(TAG_PAIRED_MACHINE));
    }

    /**
     * 机器→核心反查锁定判据谓词（WP9-fix T-A/F-8314 判据收紧单源）：core 非空且「锁机位=
     * 本机位」判等——pairedMachinePos 单源组合（布尔+TAG_LONG 双键校验在其内），谓词零
     * 新增状态。消费面=六点——四机器→核心反查点（OtcFaces 归属/SettlementGateway 截断门/
     * OrderTranslator 捕获/BellOrderRedirect matches 臂）+同文件两点（wingCoreOf 锁定优先
     * 臂/claimedByOtherCore 互斥闸，R2-fix T2/F-8323 收编——R18 禁判据表达式复制）；
     * 旧档布尔 true 无机位键（pairedMachinePos null）=不判等，防任意翼邻机冒充锁定机；
     * 判据收紧后误配对面从「误 match」变「不 match」，不 match 去向各消费点既有响面承接。
     */
    public static boolean isLockedPairing(@Nullable RestaurantCoreBlockEntity core, BlockPos machinePos) {
        return core != null && machinePos.equals(pairedMachinePos(core));
    }

    /**
     * 锁定店机解析单源（WP9；核心→机器方向，LedgerReconciler 校对/HeartbeatAuditor 心跳
     * /RestockOrderProcessor process（B 方案前置白拿）三消费点共用）：锁机位 BE 判型，锁缺/机不在位=null
     * （观测面各消费点自留「机器缺席」节流腿——配对评估 20t 翻新中）。机器与核心左右
     * 紧邻，核心 tick 中即已加载——无 isLoaded 闸必要。
     */
    @Nullable
    public static OrderMachineBlockEntity pairedMachineOf(ServerLevel level, RestaurantCoreBlockEntity core) {
        BlockPos machinePos = pairedMachinePos(core);
        if (machinePos == null) {
            return null;
        }
        return level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine ? machine : null;
    }

    /**
     * 机器→核心反查单源（R18 键面对称腿，WP9 左右紧邻重绑定——R3-fix 主题 I corePosOf
     * 后继）：机器四邻中翼几何匹配的 RestaurantCoreBlockEntity（各候选核参照系=自身
     * FACING）。锁定核优先（otc_paired+锁机位=本机位者唯一胜出——结算归属反查正确性
     * 前提）；无锁定核=几何先见（配对翻新窗/未配对计票面——BellOrderRedirect
     * 「无论 otc_paired」候选计票语义保持）。消费面=OrderTranslator 捕获/撤纸、OtcFaces
     * 归属校对、SettlementGateway 截断门、LedgerReconciler 巡检反查、BellOrderRedirect
     * 店机解析——禁在消费点再展开 relative/getClockWise 组合（钉PAIRING-NOCOMPOSE 族）。
     */
    @Nullable
    public static RestaurantCoreBlockEntity wingCoreOf(ServerLevel level, BlockPos machinePos) {
        RestaurantCoreBlockEntity locked = null;
        RestaurantCoreBlockEntity any = null;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos corePos = machinePos.relative(dir);
            if (!(level.getBlockEntity(corePos) instanceof RestaurantCoreBlockEntity core)) {
                continue;
            }
            Direction facing = coreFacing(level, corePos);
            if (facing == null || !isWingNeighbor(corePos, facing, machinePos)) {
                continue;
            }
            if (any == null) {
                any = core;
            }
            if (locked == null && isLockedPairing(core, machinePos)) {
                locked = core;
            }
        }
        return locked != null ? locked : any;
    }

    /**
     * 一次配对检查：返回本次锁定的机位（null=未配对）。previousPaired=前态（迁移日志判据用）。
     * OTC 缺席恒 null（缺席时永不可能曾配对，不迁移日志；本检查同时保 instanceof 不触发
     * OTC 类加载——LOADED 门在前）；核心无 owner/名字解析失败/owner 不一致一律拒绝配对
     * （拒绝原因节流可见，禁静默回落装正常）。稳定锁（前态已配对+锁定位机器在位+owner 合
     * +仍在翼位）直接复用=锁不翻转；失守走两翼重扫（先到先得=顺时针翼优先，互斥闸见类注）。
     */
    @Nullable
    public static BlockPos evaluate(ServerLevel level, RestaurantCoreBlockEntity core, boolean previousPaired) {
        if (!OtcCompat.LOADED) {
            return null;
        }
        BlockPos corePos = core.getBlockPos();
        Direction coreFacing = coreFacing(level, corePos);
        if (coreFacing == null) {
            warnThrottled(level.getGameTime(),
                    "Restaurant core block state mismatch at {} (not RestaurantCoreBlock), pairing skipped", corePos);
            return null;
        }
        RestaurantKey restaurant = core.getRestaurant();
        UUID coreOwnerUuid = core.getOwner();
        String coreOwnerName = resolveCoreOwnerName(level, restaurant, coreOwnerUuid);
        String rejection = null;
        BlockPos stored = pairedMachinePos(core);
        if (previousPaired && stored != null
                && level.getBlockEntity(stored) instanceof OrderMachineBlockEntity stableMachine
                && ownerMatches(coreOwnerName, stableMachine.snapshotStats().owner())
                && isWingNeighbor(corePos, coreFacing, stored)) {
            return stored;
        }
        if (previousPaired) {
            rejection = "stored machine lost (core rotated left/right rebinding or machine moved)";
        }
        for (Direction wingSide : new Direction[]{coreFacing.getClockWise(), coreFacing.getCounterClockWise()}) {
            BlockPos wingPos = corePos.relative(wingSide);
            if (!(level.getBlockEntity(wingPos) instanceof OrderMachineBlockEntity machine)) {
                continue;
            }
            String machineOwnerName = machine.snapshotStats().owner();
            if (!ownerMatches(coreOwnerName, machineOwnerName)) {
                rejection = ownerRejection(restaurant, coreOwnerUuid, coreOwnerName, machineOwnerName);
                continue;
            }
            if (claimedByOtherCore(level, corePos, wingPos)) {
                rejection = "machine at " + wingPos + " already paired with another core (first-come-first-served lock)";
                continue;
            }
            if (previousPaired) {
                LOGGER.info("Order machine re-paired with restaurant core at {}: wing {} -> {} (owner '{}', left/right self-heal)",
                        corePos, stored, wingPos, machineOwnerName);
            } else {
                LOGGER.info("Order machine paired with restaurant core at {}: owner '{}' (restaurant '{}') wing {}",
                        corePos, machineOwnerName, restaurant == null ? "" : restaurant.name(), wingPos);
            }
            return wingPos;
        }
        if (previousPaired) {
            LOGGER.warn("Order machine unpaired from restaurant core at {}: {}", corePos,
                    rejection != null ? rejection : "no order machine on either wing (left/right binding window)");
        } else if (rejection != null) {
            warnThrottled(level.getGameTime(), "Order machine pairing rejected at {}: {}", corePos, rejection);
        }
        return null;
    }

    /**
     * 配对状态对话框通知（WP10 日志清单 2026-12-02 用户裁「配对状态对话框通知」——配对成功/
     * 解除/换边自愈向所有者发聊天可见消息，恒开不依赖 verbose 开关；R1-fix T6/F-9218 lang 化=
     * message.business.pairing.paired/unpaired/reassigned 三键 translatable，literal 硬编码退役）：调用点=RestaurantCoreTickMixin
     * 配对职（changed 或机位换边时——previous/newMachine 双件来自职内现算变量，零重算）。所有者
     * 离线=跳过（一次性语义不排队——上线后配对职 20t 翻新对稳态零迁移=不再触发，登记遗留）。
     */
    public static void notifyPairingChange(ServerLevel level, RestaurantCoreBlockEntity core,
                                           boolean previousPaired, boolean paired,
                                           @Nullable BlockPos previousMachine, @Nullable BlockPos newMachine) {
        UUID owner = core.getOwner();
        if (owner == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null) {
            return; // 所有者离线——一次性语义不排队
        }
        if (paired && !previousPaired) {
            player.sendSystemMessage(Component.translatable(
                    "message.business.pairing.paired").withStyle(ChatFormatting.GREEN));
        } else if (!paired && previousPaired) {
            player.sendSystemMessage(Component.translatable(
                    "message.business.pairing.unpaired").withStyle(ChatFormatting.YELLOW));
        } else if (paired && previousPaired && newMachine != null && !newMachine.equals(previousMachine)) {
            player.sendSystemMessage(Component.translatable(
                    "message.business.pairing.reassigned",
                    previousMachine == null ? "?" : previousMachine.toShortString(),
                    newMachine.toShortString()).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** owner 判据单源（R18）：两侧名字串直比；核心侧 null/空串（无 owner/解析失败）一律 false。
     * T2/F-9353 放宽 public：C2S 归属闸（排班表绑机/写闸）与本类配对职共用单源（禁复制表达式）。 */
    public static boolean ownerMatches(@Nullable String coreOwnerName, @Nullable String machineOwnerName) {
        return coreOwnerName != null && !coreOwnerName.isEmpty() && coreOwnerName.equals(machineOwnerName);
    }

    /**
     * 店键 uuid 判据单源（T2/F-9351——「是否同一家店」各消费者内联表达式收敛）：按 uuid 身份判，
     * 不含 name——店改名后核心存量 key 与执照/铃单新 key 名异键同（RestaurantKey 是 record，
     * equals 含 uuid+name=前置 RestaurantKey.java:15，改名漂移面消解）；任一侧 null/空店一律
     * false（空店=前置 EMPTY 哨兵 uuid NONE，coreKey 判空与 isEmpty 写法同 OtcFaces:330 口径）。
     */
    public static boolean restaurantKeyMatches(@Nullable RestaurantKey coreKey, @Nullable RestaurantKey otherKey) {
        return coreKey != null && !coreKey.isEmpty()
                && otherKey != null && !otherKey.isEmpty()
                && coreKey.uuid().equals(otherKey.uuid());
    }

    /** 拒绝原因文案单源（WP9 四分支：店空/owner uuid 缺/名解析失败/直比不等）。 */
    private static String ownerRejection(@Nullable RestaurantKey restaurant, @Nullable UUID coreOwnerUuid,
                                         @Nullable String coreOwnerName, @Nullable String machineOwnerName) {
        if (restaurant == null || restaurant.isEmpty()) {
            return "restaurant core has no owner";
        }
        if (coreOwnerUuid == null) {
            return "restaurant core owner uuid missing (0.5.3 setRestaurant(key, owner) face)";
        }
        if (coreOwnerName == null) {
            return "restaurant owner name unresolvable from profile cache";
        }
        return "owner mismatch (machine owner '" + machineOwnerName + "', restaurant owner '" + coreOwnerName + "')";
    }

    /**
     * 核心侧 owner 名解析（WP9 重接线——0.5.3 owner 权威=BE getOwner() UUID，执照
     * ownerName 降级缓存）：restaurant 空/owner 缺/解析失败=null（调用方拒配对可见）。
     */
    @Nullable
    private static String resolveCoreOwnerName(ServerLevel level, @Nullable RestaurantKey restaurant,
                                               @Nullable UUID coreOwnerUuid) {
        if (restaurant == null || restaurant.isEmpty() || coreOwnerUuid == null) {
            return null;
        }
        Optional<GameProfile> profile = level.getServer().getProfileCache().get(coreOwnerUuid);
        return profile.map(GameProfile::getName).orElse(null);
    }

    /**
     * 核心朝向读取（0.5.3 参照系=RestaurantCoreBlock 自带水平 FACING，参照系实证见类注）：
     * 非核心块=null（病态面——调用方节流 WARN 可见，禁静默装默认朝向）。
     */
    @Nullable
    private static Direction coreFacing(ServerLevel level, BlockPos corePos) {
        BlockState state = level.getBlockState(corePos);
        if (!(state.getBlock() instanceof RestaurantCoreBlock)) {
            return null;
        }
        return state.getValue(HorizontalDirectionalBlock.FACING);
    }

    /**
     * 互斥闸（WP9 先到先得）：候选机位四邻存在他核（≠本核）已锁定本机位=拒（防同机双核
     * 配对——锁唯一性是 wingCoreOf 锁定优先与结算归属 determinism 前提）。服务端 tick
     * 串行（配对职=核心 serverTick HEAD 注入同相），scan-and-lock 无竞态。
     */
    private static boolean claimedByOtherCore(ServerLevel level, BlockPos corePos, BlockPos machinePos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = machinePos.relative(dir);
            if (neighbor.equals(corePos)) {
                continue;
            }
            if (level.getBlockEntity(neighbor) instanceof RestaurantCoreBlockEntity other
                    && isLockedPairing(other, machinePos)) {
                return true;
            }
        }
        return false;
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
