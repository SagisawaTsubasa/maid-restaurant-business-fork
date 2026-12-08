package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.mastermarisa.maid_restaurant.block.RestaurantCoreBlock;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 打单机 × RestaurantCore 配对识别（机制 1，wiki 0.5.4+0.5.8⑨——核心 FACING 左右两翼
 * 紧邻即候选（⑨候选转正=WP9 增补批，用户裁 2026-12-01；「叠放」术语全线改「左右紧邻」），
 * 三判据全过才写 otc_paired=true+锁机位=女仆营业模式全桥总开关）。形态=Neo 线 WP9
 * （5cb2e03 实际形态）R10 对拍回植+WP9-fix T-A/R2-T2 同面（isLockedPairing 谓词+同文件
 * 两处收编——5cb2e03 已含，回植即得）；Forge 线换形差异三处（loader 形态豁免面）：①owner
 * 解析通道 1.20.1 API 形态实证（getProfileCache() 直返 GameProfileCache+get(UUID)→
 * Optional&lt;GameProfile&gt;，mapped official 47.4.10 javap；authlib 4.0.43
 * GameProfile.getName() 类形态）；②判据目标锚=前置 Forge jar javap 直读（模组自有成员生产
 * 保原名 D3——serverTick()/phase/getRestaurant() 原名；RestaurantCoreBlock extends
 * HorizontalDirectionalOnlyBlock extends HorizontalDirectionalBlock=FACING 属性继承，
 * javap 2026-12-02 实证=coreFacing 参照系）；③本类零 loader 类型引用（纯 vanilla+前置+OTC
 * 公开 API），双线逻辑逐行同源。
 *
 * <p>WP9a 形态（Neo 5cb2e03 对拍）：evaluate 返回本次锁定的机位（null=未配对）——稳定锁
 * 复用（前态已配对+锁定位机器在位+owner 合+仍在翼位=锁不翻转）→失守走两翼重扫（顺时针翼
 * 优先=先到先得；互斥闸 claimedByOtherCore 拒他核已锁机位）；核心被旋转→左右换边→重扫
 * 另一翼自动重配=自愈（写入清理链语义）。锁机位载体=核心 persistentData 双键
 * {@link #TAG_OTC_PAIRED}+{@link #TAG_PAIRED_MACHINE}（旧档布尔 true 无机位键=未配对面
 * 处理，配对职两翼重扫自愈重锁——存档不兼容已裁定无迁移负担）。机器→核心反查=wingCoreOf
 * 单源（锁定核优先+无锁定核几何先见）；核心→机器=pairedMachineOf 单源；判据收口
 * isLockedPairing 谓词（R18/R26——WP9-fix T-A 六消费点+R2-T2 同文件两点，5cb2e03 形态随
 * 回植即得）。</p>
 *
 * <p>owner 权威（WP9b 兑现——0.5.3 face）：核心侧 owner UUID=core.getOwner()（宿主
 * 0.5.3 setRestaurant(key,owner) 落字段，forge jar javap private UUID owner+getOwner
 * 实证；RestaurantKey.owner() 自 0.5.3 起为随机店 UUID 禁再当玩家身份用——C2 判据
 * 面）。配对判据 ownerMatches 仍为名字串直比（缝③ B 档判定不变）。</p>
 *
 * <p>判据单源（R18）：翼几何（{@link #isWingNeighbor}）、锁机位读取（{@link
 * #pairedMachinePos}）、反查锁定判据（{@link #isLockedPairing}）、锁定店机解析（{@link
 * #pairedMachineOf}）、机器→核心反查（{@link #wingCoreOf}）、owner 比对（{@link
 * #ownerMatches}）全收本类，消费点禁散写 relative/getClockWise 组合。owner 读取通道=OTC
 * 公开 API {@code snapshotStats().owner()}（Forge jar javap 实证返回 RestaurantStats
 * record、owner() String 访问器在）；核心侧 owner 名经 GameProfileCache.get(UUID) 解析后
 * 与 OTC 侧名字串直比。</p>
 *
 * <p>状态语义（R17/R14）：evaluate 返回本次锁定的机位，调用方（mixin 配对职）比对前态写
 * 双键（迁移才 setChanged 标脏+持久化，稳态 tick 零写放大）。迁移事件（曾配对→机器消失/
 * 失联/失配、未配对→配对成功）即时日志不节流（一次性事件）；机器在位但持续失配的稳态拒绝
 * WARN 全局节流 200 tick（shortcut: 节流跨所有核心共享，若真机多店密度使诊断混淆再拆每
 * 核心）。crash 隔离臂（{@link #logCrashThrottled}）与拒收 WARN 共用同一节流窗与时间戳
 * （R2-fix T1 知情取舍：同子系统诊断面，最坏互相挤占一次=诊断延迟 ≤200t，不加第二时间戳
 * 字段）。lastRejectionWarnGameTime=静态可变时间戳（R14 豁免：自限时间戳非状态缓存，陈旧
 * 无害，重启归零最坏多一条 WARN）。Forge mixin 钩级 try/catch(Throwable) 隔离（R2-fix T1
 * Forge 形态——Neo 侧 WP9-fix T-C 为职级 entryGuard，两形态豁免面不同不互植）经本类
 * logCrashThrottled 落日志。</p>
 *
 * <p>LOADED 门=OtcCompat.LOADED 静态定值（WP1 复审形态：resolveLoaded try/catch 裸 JVM
 * 防御，类初始化触碰 ModList 的 headless 场景安全）。evaluate 在 instanceof 触碰 OTC BE
 * 类之前先查门。真值口径（R2-fix T5 订正，审查[9]）：LOADED=false 仅非 FML 上下文（判钉
 * JavaExec/工具 headless 面）可达（OtcCompat resolveLoaded null/catch 双臂记 WARN）；生产
 * FML 下 OTC mandatory=true（mods.toml 依赖块）恒 true——本门=判钉可达面+防御性短路，非
 * 产品容错语义。</p>
 *
 * <p>WP9 边界：配对=纯拓扑+owner 判据，不读机器激活态（isActive 属 OTC 自身订单生成
 * 语义）；otc_paired 不进 getUpdateTag（消费面全在服务端，客户端无消费点）。清理链
 * （机制 1/处置账 #7）：配对解除与拆机两场景=evaluate 迁移语义自然复位（机器失联/失配→
 * null+双键清除+迁移日志，禁反向顺序=无 OTC 消单映射可悬空）；拆店核心=BE 随亡、
 * persistentData 同亡。换边自愈=重扫写入 evaluate（另一翼自动重配）。fork 侧深清理腿
 * （撤在途 cancel/清卡面/清事件对账记录）随载体清理点扩展（触发源=本类迁移语义与 BE 销毁
 * 点）。</p>
 */
public final class OtcPairing {
    private static final Logger LOGGER = LoggerFactory.getLogger("MaidRestaurantBusiness/OtcPairing");
    private static final long REJECTION_WARN_INTERVAL_TICKS = 200L;
    private static long lastRejectionWarnGameTime = Long.MIN_VALUE;

    /** otc_paired NBT 键单源（R18 键面）：mixin 写面+WP3+ 读面共用；核心 BE persistentData。 */
    public static final String TAG_OTC_PAIRED = "otc_paired";

    /** 先到先得锁机位 NBT 键单源（WP9a，R18 键面）：posLong；写面=mixin 配对职，读面全收本类。 */
    public static final String TAG_PAIRED_MACHINE = "otc_paired_machine";

    private OtcPairing() {
    }

    /**
     * 翼几何单源（R18 键面；Wp2 钉P2 纯数学可钉面）：machinePos 是否落在 corePos（FACING=
     * coreFacing）左右翼位——顺时针翼=getClockWise、逆时针翼=getCounterClockWise。几何只住
     * 本类，消费点禁散写 relative/getClockWise 组合。
     */
    public static boolean isWingNeighbor(BlockPos corePos, Direction coreFacing, BlockPos machinePos) {
        return machinePos.equals(corePos.relative(coreFacing.getClockWise()))
                || machinePos.equals(corePos.relative(coreFacing.getCounterClockWise()));
    }

    /**
     * 锁机位读取单源（WP9a）：核心 persistentData 的 otc_paired 布尔+otc_paired_machine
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
     * 新增状态。消费面=六点——四机器→核心反查点（OtcFaces 归属/OrderTranslator 捕获+撤卡/
     * BellOrderReroute matches 臂）+同文件两点（wingCoreOf 锁定优先臂/claimedByOtherCore
     * 互斥闸，R2-fix T2/F-8323 收编——R18 禁判据表达式复制）；旧档布尔 true 无机位键
     * （pairedMachinePos null）=不判等，防任意翼邻机冒充锁定机；判据收紧后误配对面从
     * 「误 match」变「不 match」，不 match 去向各消费点既有响面承接。〔forge 线 SettlementGateway
     * 无 core 反查消费点（机址直查形态）——Neo 四消费点在本线为三，R9 对拍差异如实登记。〕
     */
    public static boolean isLockedPairing(@Nullable RestaurantCoreBlockEntity core, BlockPos machinePos) {
        return core != null && machinePos.equals(pairedMachinePos(core));
    }

    /**
     * 锁定店机解析单源（WP9a；核心→机器方向，LedgerReconciler 校对/HeartbeatAuditor 心跳
     * 两消费点共用）：锁机位 BE 判型，锁缺/机不在位=null（观测面各消费点自留「机器缺席」
     * 节流腿——配对评估 20t 翻新中）。机器与核心左右紧邻，核心 tick 中即已加载——无
     * isLoaded 闸必要。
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
     * 机器→核心反查单源（R18 键面对称腿，WP9a 左右紧邻重绑定——旧 corePosOf 后继）：机器
     * 四邻中翼几何匹配的 RestaurantCoreBlockEntity（各候选核参照系=自身 FACING）。锁定核
     * 优先（otc_paired+锁机位=本机位者唯一胜出——结算归属反查正确性前提）；无锁定核=几何
     * 先见（配对翻新窗/未配对计票面——BellOrderReroute「无论 otc_paired」候选语义保持）。
     * 消费面=OrderTranslator 捕获/撤卡、OtcFaces 归属校对、LedgerReconciler 巡检反查、
     * BellOrderReroute 店机解析——禁在消费点再展开 relative/getClockWise 组合。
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
     * LOADED=false 恒 null（非 FML 上下文=判钉可达形态；生产 FML 恒可配——R2-fix T5 订正；
     * null 臂同时保 instanceof 不触发 OTC 类加载——LOADED 门在前）；核心无 owner/名字解析
     * 失败/owner 不一致一律拒绝配对（拒绝原因节流可见，禁静默回落装正常）。稳定锁（前态
     * 已配对+锁定位机器在位+owner 合+仍在翼位）直接复用=锁不翻转；失守走两翼重扫（先到先得
     * =顺时针翼优先，互斥闸见方法注）。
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
            // T4（F-9219）：重配对文案臂补 stored 判空——bool=true 无机位键旧档形态（javadoc
            // 自承受支持的自愈输入）stored=null 串接 NPE 被钩级 catch 吞=自愈链被自己文案臂阻断；
            // null 落 else 初始配对臂（null-safe 全字段核过）=旧档语义是初次锁定非换边
            if (previousPaired && stored != null) {
                LOGGER.info("Order machine re-paired with restaurant core at {}: wing {} -> {} (owner '{}', left/right self-heal)",
                        corePos, stored, wingPos, machineOwnerName);
                notifyOwner(level, coreOwnerUuid, "[女仆餐厅] 打单机换边自动重配（" + stored.toShortString()
                        + " → " + wingPos.toShortString() + "，店 '" + (restaurant == null ? "" : restaurant.name()) + "'）——营业模式继续");
            } else {
                LOGGER.info("Order machine paired with restaurant core at {}: owner '{}' (restaurant '{}') wing {}",
                        corePos, machineOwnerName, restaurant == null ? "" : restaurant.name(), wingPos);
                notifyOwner(level, coreOwnerUuid, "[女仆餐厅] 打单机已与餐厅核心配对（店 '" + (restaurant == null ? "" : restaurant.name())
                        + "'，机位 " + wingPos.toShortString() + "）——女仆营业模式开启");
            }
            return wingPos;
        }
        if (previousPaired) {
            LOGGER.warn("Order machine unpaired from restaurant core at {}: {}", corePos,
                    rejection != null ? rejection : "no order machine on either wing (left/right binding window)");
            notifyOwner(level, coreOwnerUuid, "[女仆餐厅] 打单机配对解除（"
                    + (rejection != null ? rejection : "两翼无打单机") + "）——女仆营业模式停用，重放配对后自动恢复");
        } else if (rejection != null) {
            warnThrottled(level.getGameTime(), "Order machine pairing rejected at {}: {}", corePos, rejection);
        }
        return null;
    }

    /** owner 判据单源（R18）：两侧名字串直比；核心侧 null/空串（无 owner/解析失败）一律 false。 */
    static boolean ownerMatches(@Nullable String coreOwnerName, @Nullable String machineOwnerName) {
        return coreOwnerName != null && !coreOwnerName.isEmpty() && coreOwnerName.equals(machineOwnerName);
    }

    /**
     * 店键匹配谓词单源（F-9351 同号直迁 Neo OtcPairing.restaurantKeyMatches 同名同形——
     * 0.5.3 RestaurantKey.isEmpty()/uuid() javap 实证在役；消费点=findBoundChefs 执照绑店筛）：
     * 两侧任一 null/空店一律 false，uuid 相等才 true（宁丢不误写同族口径）。
     */
    public static boolean restaurantKeyMatches(@Nullable RestaurantKey coreKey, @Nullable RestaurantKey otherKey) {
        return coreKey != null && !coreKey.isEmpty()
                && otherKey != null && !otherKey.isEmpty()
                && coreKey.uuid().equals(otherKey.uuid());
    }

    /** 拒绝原因文案单源（WP9a 四分支：店空/owner uuid 缺/名解析失败/直比不等）。 */
    private static String ownerRejection(@Nullable RestaurantKey restaurant, @Nullable UUID coreOwnerUuid,
                                         @Nullable String coreOwnerName, @Nullable String machineOwnerName) {
        if (restaurant == null || restaurant.isEmpty()) {
            return "restaurant core has no owner";
        }
        if (coreOwnerUuid == null) {
            return "restaurant core owner uuid missing";
        }
        if (coreOwnerName == null) {
            return "restaurant owner name unresolvable from profile cache";
        }
        return "owner mismatch (machine owner '" + machineOwnerName + "', restaurant owner '" + coreOwnerName + "')";
    }

    /**
     * 核心侧 owner 名解析（WP9b 0.5.3 face=core.getOwner() 玩家 UUID——执照 ownerName
     * 降级缓存语义）：restaurant 空/owner 缺/解析失败=null（调用方拒配对可见）。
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
     * 核心朝向读取（参照系=RestaurantCoreBlock 自带水平 FACING——HorizontalDirectionalOnlyBlock
     * extends HorizontalDirectionalBlock 继承 FACING 属性，forge jar javap 2026-12-02 实证）：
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
     * 互斥闸（WP9a 先到先得）：候选机位四邻存在他核（≠本核）已锁定本机位=拒（防同机双核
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
     * 稳态拒绝 WARN 节流判定（F-8185 修复——纯函数可钉面）：首条必响（哨兵不参与减法——
     * 旧形态 {@code gameTime - last >= interval} 在 last=Long.MIN_VALUE 哨兵下 gameTime−哨兵
     * 数学域 [2^63,2^64) 经 long 环绕回 [−2^63,−1] 恒负，WARN 从首条起全吞=全程静默）、
     * 时钟回退必响（静态时间戳跨存档/跨维度共享，重载更小 gameTime 世界防第二重长噤）、
     * 常规间隔 200t。三句式各自守一面缺一不可。对拍=Neo ★已验形态（F-8185 同源直迁）。
     */
    public static boolean shouldWarn(long gameTime, long last) {
        return last == Long.MIN_VALUE || gameTime < last || gameTime - last >= REJECTION_WARN_INTERVAL_TICKS;
    }

    /**
     * tick 钩隔离臂专用（R2-fix T1 Forge 形态，mixin 跨包调用=public static，与 evaluate 同
     * 暴露级先例；禁 shouldWarn/时间戳字段直曝 mixin——写点溢出 Owning 类=状态配对劣化）。
     * 节流 ERROR（非预期 Throwable 按「错误必须响」取高级别，禁吞成静默——节流非去弃，
     * 200t 窗后同类异常再现必再响）：与拒收 WARN 共用 {@link #shouldWarn} 200t 闸与时间戳
     * 字段。
     */
    public static void logCrashThrottled(long gameTime, BlockPos corePos, Throwable t) {
        if (shouldWarn(gameTime, lastRejectionWarnGameTime)) {
            lastRejectionWarnGameTime = gameTime;
            LOGGER.error("Order machine pairing tick crashed at {}: pairing state left unchanged", corePos, t);
        }
    }

    private static void warnThrottled(long gameTime, String format, Object... args) {
        if (shouldWarn(gameTime, lastRejectionWarnGameTime)) {
            lastRejectionWarnGameTime = gameTime;
            LOGGER.warn(format, args);
        }
    }


    /**
     * 配对状态对话框通知（WP10 用户点名新增条目——打单机×餐厅核心配对成功/换边重配/解除
     * 时向所有者发聊天可见消息；恒开不依赖 verbose 开关）。玩家离线=零动作（登录不补推）。
     */
    private static void notifyOwner(ServerLevel level, @Nullable UUID ownerUuid, String message) {
        if (ownerUuid == null) {
            return;
        }
        net.minecraft.server.level.ServerPlayer player = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (player != null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(message));
        }
    }
}
