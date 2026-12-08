package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.RefrigeratorBlockEntity;
import cn.breezeth.ordertocook.core.ModConstants;
import cn.breezeth.ordertocook.core.OrderNpcManager;
import cn.breezeth.ordertocook.core.OrderNpcRegistry;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.maid.ChefScheduler;
import com.mastermarisa.maid_restaurant.maid.WaiterScheduler;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 方块实体寻址面（结构树 v3「OtcFaces 按机器编号找 OTC 方块实体；未公开接口集中一处
 * 反射探，失败要响」——V5-WP4 Forge 线首发实现）：①machineId→打单机 BE 六出口解析单源
 * （WP3 Router 内联体按 R18 对拍点迁移至本类——Router 只保留「retryable 臂入队」账本策略，
 * WARN/节流/身份校验全收本类）；②店归属解析面=位置→最近配对店机（入口 1/2 业务方块账面
 * 归属——zone 施工定未落的过渡裁决：同维最近配对机，平局取小 posLong，见
 * nearestPairedMachine javadoc）；③反射单点探针=冰箱双库存私有字段（OTC 无公开全槽 API
 * ——1.3.6 反编译实证 countItem 截断语义不可用，upperInventory(27)/lowerInventory(54)
 * 私有 NonNullList，Forge jar javap 字段名实证同串）。
 *
 * <p>直迁源流：V4.1 OtcBridge.machineById（6b26e71）/fridgeInventories 语义逐出口保形迁移，
 * 节流键/出口语义零变化（B1 钱面判据=matchesDrain 不动）；差异=瞬态出口不再「直接 return」
 * 而以 {@link MachineResolve}（retryable+挂起维）上报，由账本路由面决定入队——六出口
 * 瞬态/永久分类（①候选空=retryable+dim=null；②同维冲突=永久；③维度键坏=永久；
 * ④不在载=retryable+候选维；⑤BE 不在位=retryable+候选维〔删陈旧自报〕；⑥身份漂移=
 * retryable+候选维〔删陈旧自报〕）与 R1-fix B1 处置账逐条一致。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，本批）：ResourceLocation 公开构造器（1.20.1）vs
 * Neo 静态工厂；其余零 loader 类型引用（纯 vanilla+OTC 公开 API+RuntimeState 表 3）。</p>
 */
public final class OtcFaces {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcFaces");

    /**
     * 侍者工作圈水平半径（055批B B-2 站闸半径单源——Neo OtcFaces 同名常量直迁保形；
     * D-13 拍板「用 OTC 已有的变量去定义」直引 {@link ModConstants#CHAIR_SCAN_RADIUS}(24)
     * 唯一权威禁改值；STATION_SCAN_RADIUS 家族 R18 禁字面量——两消费点禁自造常量；
     * R1-fix [4] 命名诚实化：消费点=deliveryStationGate 站闸+shopZoneOf 店界圆构造
     * 同读本名，WaiterPackTask 私有别名=同源登记面禁公共化）。
     */
    public static final int WAITER_ZONE_RADIUS = ModConstants.CHAIR_SCAN_RADIUS;

    /**
     * 侍者工作圈垂直半径（055-1201 宿主升版随批补常量——T5 丙 扫描预算算式输入：
     * {@link #WAITER_ZONE_SCAN_BUDGET}=(2R+1)(2V+1)(2R+1) 三元组与 Neo 同构（R=D-13 直引
     * {@link ModConstants#CHAIR_SCAN_RADIUS}，V=SCAN_VERTICAL 同引=「用 OTC 已有的变量」
     * 同款拍板面）。侍者线 zone-oversize 降级盒臂=055c 未迁面申报不变（本常量本批唯一
     * 消费面=prep 区并集扫描预算闸）。
     */
    public static final int WAITER_ZONE_VERTICAL = ModConstants.SCAN_VERTICAL;

    /**
     * 区扫描预算上界（T5 丙——scanChefPrepZoneContainers prep-zone-oversize 闸单源：
     * (2*24+1)*(2*8+1)*(2*24+1)=40817，公式形态与 Neo OtcFaces 同构直迁。超预算区=该厨师
     * 备菜区本圈跳过（知情降级 WARN）。侍者/厨师 zone 读侧 oversize 臂=055c 未迁面照旧
     * 申报——本预算本批仅承载 prep 并集扫描腿）。
     */
    public static final int WAITER_ZONE_SCAN_BUDGET =
            (2 * WAITER_ZONE_RADIUS + 1) * (2 * WAITER_ZONE_VERTICAL + 1) * (2 * WAITER_ZONE_RADIUS + 1);

    /** 冰箱双库存反射字段缓存（单点探针——漂移 WARN 节流后返回 null 禁静默装空账）。 */
    private static volatile Field fridgeUpper;
    private static volatile Field fridgeLower;

    private OtcFaces() {
    }

    /**
     * machineId 解析结果（V4.1 machineById 六出口的上报形态）：machine=解析成功目标机；
     * machine==null 时 retryable=true=瞬态失败（账本路由面入队待补——dim=挂起维，
     * 候选空出口=dim null 目标机未知）；retryable=false=永久性歧义（入队会死循环/再败，
     * 弃事件防错店=数据完整性决策，WARN 已在本类响过）。
     */
    public record MachineResolve(@Nullable OrderMachineBlockEntity machine, boolean retryable,
                                 @Nullable String dim) {
    }

    /**
     * machineId→打单机 BE（订单生命周期路由与撤纸寻址单源；V4.1 machineById 六出口保形）：
     * 候选集维度优先（F-7975：machineId 按 OTC MachineRankingState per-level 分配，多维同
     * id 并存真实存在）；isLoaded 纯查询闸（F-7977）；解析成功校验 getMachineId 一致
     * （同位换新机=身份漂移按失踪处理并删陈旧自报——心跳回填自愈）。
     */
    public static MachineResolve resolveMachine(MinecraftServer server, ServerLevel eventWorld,
                                                int machineId) {
        String eventDimension = eventWorld.dimension().location().toString();
        List<RuntimeState.MachineRef> candidates = RuntimeState.get().machinesWithId(machineId);
        if (candidates.isEmpty()) {
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-unresolved";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机解析失败（未自报在册=不在载，或 machineId={} 无效）", machineId);
            }
            return new MachineResolve(null, true, null);
        }
        RuntimeState.MachineRef ref = null;
        int sameDim = 0;
        for (RuntimeState.MachineRef candidate : candidates) {
            if (candidate.dimension().equals(eventDimension)) {
                sameDim++;
                ref = candidate;
            }
        }
        if (sameDim > 1) {
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-id-conflict";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件 machineId 同维 {} 台在册冲突，弃事件防错店：machineId={} dim={}",
                        sameDim, machineId, eventDimension);
            }
            return new MachineResolve(null, false, null);
        }
        if (ref == null) {
            ref = candidates.get(0);
        }
        ServerLevel machineLevel;
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION,
                    new ResourceLocation(ref.dimension()));
            machineLevel = server.getLevel(dimKey);
        } catch (RuntimeException e) {
            String key = RuntimeState.shopKey(ref.dimension(), machineId) + "|machine-bad-dim";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件维度键解析失败：machineId={} dim={}", machineId, ref.dimension(), e);
            }
            return new MachineResolve(null, false, null);
        }
        BlockPos machinePos = BlockPos.of(ref.posLong());
        if (machineLevel == null || !machineLevel.isLoaded(machinePos)) {
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机不在载（维度缺失或区块未载，账本附件不可写）：machineId={} dim={} posLong={}",
                        machineId, ref.dimension(), ref.posLong());
            }
            return new MachineResolve(null, true, ref.dimension());
        }
        if (!(machineLevel.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
            RuntimeState.get().removeMachine(ref.dimension(), ref.posLong());
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机 BE 不在位，删陈旧自报待心跳回填：cause=block-changed machineId={} dim={} posLong={}",
                        machineId, ref.dimension(), ref.posLong());
            }
            return new MachineResolve(null, true, ref.dimension());
        }
        if (machineId > 0 && machine.getMachineId() > 0 && machineId != machine.getMachineId()) {
            // 判据④ F-7821 简形（recorded≤0 瞬态不可判；已立身份后不等=同位换新机）
            RuntimeState.get().removeMachine(ref.dimension(), ref.posLong());
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机身份漂移（同位换新机），删陈旧自报待心跳回填：cause=id-drifted machineId={} currentId={} dim={} posLong={}",
                        machineId, machine.getMachineId(), ref.dimension(), ref.posLong());
            }
            return new MachineResolve(null, true, ref.dimension());
        }
        return new MachineResolve(machine, false, null);
    }

    /**
     * 位置→最近配对店机（入口 1/2 业务方块账面归属；施工定项过渡裁决——zone 多女仆并集
     * 语义【施工定】未落，本裁决=同维在册机中「左右翼紧邻（wingCoreOf 锁定优先）且核心
     * 已配对（isLockedPairing 锁定判据，WP9a）」者取欧氏最近，平局取小 posLong；配对职
     * 每 20t 翻新锁机位，未配对店不入账=全桥总
     * 开关语义）。无配对机返回 null（范围过滤非吞错）；BE 取回失败=陈旧自报就地删
     * （tick 心跳回填自愈）。isLoaded 纯查询闸（F-7977）。
     */
    @Nullable
    public static OrderMachineBlockEntity nearestPairedMachine(ServerLevel level, BlockPos pos) {
        return nearestPairedMachine(level, pos, null);
    }

    /**
     * 绑店键过滤内核（R2-fix 主题 F——[7] 否定式判据翻正：原「先取物理最近再 uuid 否定」
     * 在多店相邻且女仆物理更近邻店机时恒 null=纯侍者全行为静默停摆〔F-9221 目标场景失效〕；
     * 过滤器内含 uuid 匹配=命中即本店机，宁丢不误写保持——uuid 不符机不入候选非事后丢弃）。
     * boundShop=null=无过滤（归属过渡裁决语义恒等——Greet 找客面/OrderTranslator 捕获兜底
     * 三调用点经 public 委托零改；单店场景过滤不改变排序只收窄候选集=结果恒等）。
     */
    private static OrderMachineBlockEntity nearestPairedMachine(ServerLevel level, BlockPos pos,
            @Nullable RestaurantKey boundShop) {
        String dimension = level.dimension().location().toString();
        OrderMachineBlockEntity best = null;
        long bestPosLong = Long.MAX_VALUE;
        double bestDist = Double.MAX_VALUE;
        for (Long machinePosLong : RuntimeState.get().machinePositionsIn(dimension)) {
            BlockPos machinePos = BlockPos.of(machinePosLong);
            if (!level.isLoaded(machinePos)) {
                continue;
            }
            if (!(level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
                RuntimeState.get().removeMachine(dimension, machinePosLong);
                continue;
            }
            // T2 批B-2/T5(c) 同面直迁（Neo b7d14f3 单源）：距离纯算术前置——先算 dist 再付
            // 配对几何查锁成本（本线无界形态=选择语义恒等重排；Neo 有界四参版〔超界出局+
            // 24/8 圆柱默认〕属 055c 归属域批=未迁面不随批，宿主差申报）
            double dist = machinePos.distSqr(pos);
            if (!isPairedShopMachine(level, machine)) {
                continue;
            }
            if (boundShop != null && !isOwnShopPairing(level, machine, boundShop)) {
                continue;
            }
            if (dist < bestDist || (dist == bestDist && machinePosLong < bestPosLong)) {
                best = machine;
                bestDist = dist;
                bestPosLong = machinePosLong;
            }
        }
        return best;
    }

    /**
     * 本店配对身份判据单源（T4 [4]——R18 键面：uuid 过滤表达式原 nearestPairedMachine
     * 内联体收编，锚机解析与 zone 扫机两腿共用；语义恒等=同表达式逐字迁入）。core=本机
     * 翼核（wingCoreOf 单源）；锁定核心的在营店 uuid=boundShop 即本店机。
     */
    private static boolean isOwnShopPairing(ServerLevel level, OrderMachineBlockEntity machine,
                                            RestaurantKey boundShop) {
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        return core != null && core.getRestaurant() != null
                && boundShop.uuid().equals(core.getRestaurant().uuid());
    }

    /**
     * 配对店机判据（F-9199——nearestPairedMachine 原内联体收编单源，R18 键面：消费面=本类
     * 两寻址出口，禁第三处复制；WP9a 换形=wingCoreOf 反查+isLockedPairing 锁定判据
     * 〔WP9-fix T-A/F-8314——锁定核=本机位者胜出，重锁双机 BLOCKED/账本分裂/旧档冒充三症
     * 消，Neo 5cb2e03 同面〕）。
     */
    public static boolean isPairedShopMachine(ServerLevel level, OrderMachineBlockEntity machine) {
        return OtcPairing.isLockedPairing(OtcPairing.wingCoreOf(level, machine.getBlockPos()),
                machine.getBlockPos());
    }

    /**
     * zone 限定的最近配对店机（F-9199——DisposeOrder 机器源店归属界定）：prep/storage 并查
     * （isLoaded 纯查询闸=F-7977 同族），配对判据同源 {@link #isPairedShopMachine}，取欧氏
     * 最近（平局取小 posLong=nearestPairedMachine 同口径）。zone 无配对机=null。
     *
     * <p>T4 [4] 绑店过滤补齐（D-13「uuid 兜底」两腿对称收口 R26）：boundShop!=null 时仅
     * 取本店机（{@link #isOwnShopPairing} 单源——多店相邻且邻店机落入本站 zone 时逐距择近
     * 不再误取邻店机〔跨店取纸投本站桶面消〕）；<b>null=无过滤现状保形</b>（厨执照女仆
     * prep/storage 回 ChefScheduler 画区——无店界身份可锚，过滤无从谈起；javadoc :169-170
     * null=无过滤约定先例）。性能：候选机数=zone 内配对机数（个位级），wingCoreOf 双调
     * （isPairedShopMachine+isOwnShopPairing）与 nearestPairedMachine 既有形态同构。
     * shortcut: zone 外打单机的过期纸不处置，&lt;何时升级&gt;=施工定⑪ zone 多女仆并集/店归属
     * 语义落地批。</p>
     */
    @Nullable
    public static OrderMachineBlockEntity nearestZonedPairedMachine(ServerLevel level, BlockPos anchor,
            @Nullable AbstractZone prep, @Nullable AbstractZone storage, @Nullable RestaurantKey boundShop) {
        // R2-fix 主题 E：双语义位等值折叠（CuboidZone.equals=min/max 判据单源——绑店面
        // prep/storage 同圈时只扫一遍，未来调用方继承本折叠）
        if (storage != null && storage.equals(prep)) {
            storage = null;
        }
        OrderMachineBlockEntity best = null;
        long bestPosLong = Long.MAX_VALUE;
        double bestDist = Double.MAX_VALUE;
        if (prep != null) {
            for (BlockPos pos : prep) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                double dist = pos.distSqr(anchor);
                if (level.getBlockEntity(pos) instanceof OrderMachineBlockEntity machine
                        && isPairedShopMachine(level, machine)
                        && (boundShop == null || isOwnShopPairing(level, machine, boundShop))
                        && (dist < bestDist || (dist == bestDist && pos.asLong() < bestPosLong))) {
                    best = machine;
                    bestDist = dist;
                    bestPosLong = pos.asLong();
                }
            }
        }
        if (storage != null) {
            for (BlockPos pos : storage) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                double dist = pos.distSqr(anchor);
                if (level.getBlockEntity(pos) instanceof OrderMachineBlockEntity machine
                        && isPairedShopMachine(level, machine)
                        && (boundShop == null || isOwnShopPairing(level, machine, boundShop))
                        && (dist < bestDist || (dist == bestDist && pos.asLong() < bestPosLong))) {
                    best = machine;
                    bestDist = dist;
                    bestPosLong = pos.asLong();
                }
            }
        }
        return best;
    }

    /**
     * 冰箱双库存物理视图（OtcStorage 读写面消费——V4.1 fridgeInventories 直迁）：未加载
     * （F-7977 isLoaded 纯查询闸）/BE 缺位/类型不符/反射漂移返回 null（调用方 degraded
     * 处理，禁静默装空账；物理动作调用方恒立于冰箱旁〔区块已载〕，null 面主要为陈旧
     * ref 远读）；BE 在位即返回 [upper(27), lower(54)] 引用（调用方写后须 fridge.setChanged()
     * ——事件钩子入账）。
     */
    @Nullable
    public static List<NonNullList<ItemStack>> fridgeInventories(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return null; // F-7977：未加载纯查询拒
        }
        if (!(level.getBlockEntity(pos) instanceof RefrigeratorBlockEntity fridge)) {
            return null;
        }
        try {
            Field upper = fridgeUpper;
            Field lower = fridgeLower;
            if (upper == null || lower == null) {
                upper = RefrigeratorBlockEntity.class.getDeclaredField("upperInventory");
                upper.setAccessible(true);
                lower = RefrigeratorBlockEntity.class.getDeclaredField("lowerInventory");
                lower.setAccessible(true);
                fridgeUpper = upper;
                fridgeLower = lower;
            }
            List<NonNullList<ItemStack>> invs = new ArrayList<>(2);
            invs.add((NonNullList<ItemStack>) upper.get(fridge));
            invs.add((NonNullList<ItemStack>) lower.get(fridge));
            return invs;
        } catch (Throwable t) {
            String key = RuntimeState.shopKey(level.dimension().location().toString(), pos.asLong()) + "|fridge-drift";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 冰箱双库存反射漂移（OTC 私有字段 upperInventory/lowerInventory 不可读），"
                        + "该冰箱物理读写跳过 dim={} pos={}", level.dimension().location(), pos.toShortString(), t);
            }
            return null;
        }
    }

    /**
     * 侍者绑店配对机解析（WaiterServeTask 送餐线发现面消费——回植自 Neo 同名件 @ 3b05d0d
     * 的本线同构件，真机debug修复批 2026-12-04）：{@link #waiterShopZone} 机腿复用件=R18
     * 单源（shopKey null 门+nearestPairedMachine 过滤形组合与 waiterShopZone 逐字同链，
     * 零新判据；Neo 面 waiterPairedMachine 自带在册机枚举+wingCoreOf 反查全序，本线同语义
     * 由 3 参 nearestPairedMachine 内核承载〔isLockedPairing 锁定判据+isOwnShopPairing 绑店
     * uuid 匹配内含——R2-fix 主题 F 宁丢不误写形态同源〕）。无执照/未绑店/店未配对机=null
     * （纯前置店/配对窗常态——消费面自留暂缓观测面，本面零 WARN）。
     */
    @Nullable
    public static OrderMachineBlockEntity waiterPairedMachine(ServerLevel level, EntityMaid maid) {
        RestaurantKey shopKey = WaiterScheduler.getRestaurantKey(maid);
        if (shopKey == null) {
            return null;
        }
        return nearestPairedMachine(level, maid.blockPosition(), shopKey);
    }

    /**
     * OTC 顾客实体身份 tag 字面（2026-12-07 顾客排除与备菜单回归合并批 甲——T5 同面直迁；
     * 1.3.6 OrderNpcManager TAG_NPC 私有 :61 无公开常量——tagNpc :1123 addTag("otc_npc")
     * 写入点实证；GreetBridge TAG_WALKIN_INTERACTED 同款字面收口先例。DeliveryBridge :62
     * 同字面死常量（零消费点）不在本判据配对面）。 */
    public static final String OTC_TAG_NPC = "otc_npc";

    /**
     * OTC 顾客实体判据单源（本批 甲——R18；消费点=TaskWaiterMixin/TaskChefMixin 两挂载面
     * 追加段，禁复制判据表达式）。背景：OTC TLM 兼容模式顾客 NPC=真 EntityMaid 实例
     * （TouhouLittleMaidCustomerCompat.createMaid :36-70 EntityType.create 实证），与真女仆
     * 同类同外观——挂载面 mixin 收到时无法靠类型区分，须按 OTC 顾客身份标记判定。
     *
     * <p>判据四源（OTC 1.3.6 forge jar javap 实证，覆盖三类顾客×两窗口）：
     * ①{@link OrderNpcRegistry#isNpc} 在册查询——spawnPreparedNpc 每顾客生成栈内即登记
     * （OrderNpcManager :1318/:1337 坐席/站立两分支各自 register，CustomerEntity/车万女仆
     * 全覆盖）；②-④持久 tag 兜底（跨重启窗：registry=内存表重启清空，持久顾客靠 OTC 自身
     * 恢复扫描回填〔checkOrderNpcDespawn :139-144/WalkInNpcManager.checkDespawn :79-80〕，
     * 回填前的脑重建窗靠 tag 判）：otc_walkin（{@link OrderNpcManager#TAG_WALKIN} public
     * javap 实证；WalkInNpcManager.spawn :44 生成即带）／otc_chair_customer（
     * {@link OrderNpcManager#TAG_CHAIR_CUSTOMER} public javap 实证；spawnPreparedNpc :1282
     * 坐席顾客生成即带）／{@link #OTC_TAG_NPC}（tagNpc :1123 订单生成流写入〔createNpc
     * :352→tagNpc :357 同栈〕，完成时 clearCompletionTags :1177 摘除）。计划书原判据族实证
     * 否定记录：otc_chair_seat 族=SeatEntity/ArmorStand 座位实体专属（OrderNpcManager
     * :1282/:14180 实读），顾客本体恒不带；otc_touhou_spawn_seated=生成动画瞬态 tag
     * （tickPendingTouhouSpawns :583 12 拍后 clearTouhouSpawnTags 清除）——两族均不可作
     * 持久判据，按计划书兜底条款走 Registry+持久 tag 双面。</p>
     *
     * <p>真女仆零误伤论证：OTC 全部登记/写 tag 点只触达自家生成的顾客实体（createNpc/
     * tagNpc/spawnPreparedNpc 族），真营业女仆无 otc_* tag 亦不入 registry——判据恒 false。
     * 禁触碰面申报：本判据只读（getTags/isNpc 纯查询），OTC 顾客自身 AI（点单/吃/结算面
     * CustomerEntity/OrderNpcManager）零触碰。</p>
     */
    public static boolean isOtcCustomer(EntityMaid maid) {
        return OrderNpcRegistry.isNpc(maid.getUUID())
                || maid.getTags().contains(OrderNpcManager.TAG_WALKIN)
                || maid.getTags().contains(OrderNpcManager.TAG_CHAIR_CUSTOMER)
                || maid.getTags().contains(OTC_TAG_NPC);
    }

    /**
     * 绑店厨师执照女仆查找·全集（2026-12-07 备菜单回归批(丙)——T5 同面直迁；区域源消费=
     * RestockCardBridge.chefPrepZoneContainers。发现域=本维全实体枚举（
     * {@link ServerLevel#getAllEntities}——1.20.1 mapped jar javap 实证 Iterable&lt;Entity&gt;
     * 47.4.9/47.4.10 双在役=丙前置闸自证通过）×执照绑店筛，位置无关。旧实现=打单机
     * 24/±8 圈盒 getEntitiesOfClass 取样：盒外恒空→并集空→prepZoneUsable=false→产单永久
     * 跳过（覆盖收窄=功能回归候选），盒边界走位→指纹变→撤卡+cancel 取消在途（并集抖动），
     * 两半均随换源消除〔R1 [2]〕；绑店判据=ChefScheduler.getRestaurantKey 执照面
     * （0.5.5-1.20.1 官方 jar javap 实证——执照 ItemStack RestaurantKey.get，空执照/未绑店
     * =null）比对 core.getRestaurant()，谓词单源 {@link OtcPairing#restaurantKeyMatches}
     * （F-9351）原样复用。多厨师=全集返回（槽 1 决策 a=并集，2026-12-07 拍板）；无店/无绑店
     * 厨师=空表（调用方空集拒绝臂节流 WARN）。顾客实体在此面天然排除（无执照→
     * getRestaurantKey null→restaurantKeyMatches false）。成本知情申报=全实体枚举
     * O(已载实体)/每圈每店（precookAudit 600t 巡检低频面）；返回序=实体枚举序（非稳定序——
     * 消费面 chefPrepZoneContainers 指纹含全集逐项，序变/成员变动=一次重建方向性无害：
     * 成员变动现仅剩实体加载边界与执照生命周期语义，位置走位不再触发；禁碰项知情申报）。
     * machine 参数已随圈盒枚举退役收敛（删除优于闲置死参数）。
     */
    public static List<EntityMaid> findBoundChefs(ServerLevel level,
            RestaurantCoreBlockEntity core) {
        RestaurantKey shopKey = core.getRestaurant();
        if (shopKey == null) {
            return List.of();
        }
        List<EntityMaid> chefs = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof EntityMaid maid && maid.isAlive()
                    && OtcPairing.restaurantKeyMatches(shopKey, ChefScheduler.getRestaurantKey(maid))) {
                chefs.add(maid);
            }
        }
        return chefs;
    }

    // ==== 侍者执照工作区 zone 面（W1 换段 2026-12-08——T1 A-4/W1 同面直迁 Neo 055e
    // bbf0e44 终态：原 waiterShopZone 自动圈（T-F9221 店界圆）整臂废弃=用户拍板 2026-12-07
    // 「W1=回植 Neo 手绘 WORK 分段形态（自动圈 waiterShopZone 废弃）」；老区在 PREP 键下
    // 失效需重画一次=玩家可见破坏面（发布注记义务在 README）；写读配对 R18 五面=
    // WaiterLicenseItemZoneMixin zoneSlots/ZoneSelectionSlotForceMixin 强制段/本读源/
    // WaiterLicenseScreenZoneMixin MRB$SLOTS/WaiterZoneOverlayRenderer SLOTS）====

    /**
     * 侍者执照工作区读侧单源（T1 A-4/W1 五配对面之三——工作区批 C-2 单源形态+0.5.5-W1
     * 真 WORK 段批换段：读源=ZoneStorage.get(waiterLicense, ZoneSlot.WORK)〔0.5.5-1.20.1
     * 官方 jar javap get(ItemStack,ZoneSlot) 实证〕；写侧强制段=ZoneSelectionSlotForceMixin
     * 画区屏点哪行都落 WORK。无侍者执照=zone=null 不借厨师执照区（厨师三段回归批拍板
     * 「没区没执照那就是没有，不要有什么回退」——原厨师执照 fallback 臂 forge 本无=C-2
     * 直迁形）；「无区不干活」gate return null 形态保持。消费面=DisposeOrder 处置单区+
     * 五侍者任务发现域+夹卡区（经 findBoundWaiter 两步解析）+OrderTranslator.findEmptyClip
     * +RestockCardBridge.clipPositions（W1 换段批量换源申报面）；连带行为变化（拍板语义内
     * 后果非缺陷）=纯厨师执照女仆仅 zone 扫描面失效（操作台/挂单夹过期纸发现与送桶扫描
     * 面，waiterWorkZone=null 所致）；仅自包过期纸 DROP 落地清包腿仍活（自包腿不经 zone）；
     * 打单机槽 MACHINE 取纸腿与送桶腿同随 zone 扫描面失效——机器源 nearestZonedPairedMachine
     * 亦 zone 限定，纯厨师 licenseZone=null 恒 null 机（R1-fix 2026-12-08 申报订正：原
     * 「MACHINE 取纸腿仍活」系三腿结构直觉错判，行为=2026-12-06 拍板语义内无变化），需要
     * zone 扫描职能即配侍者执照。
     *
     * <p>中央观测单点（Neo R1-fix T2 同面）：①无区=节流观测按成因分键分警级（侍者执照在
     * 而 WORK 段未画=WARN no-work-zone／无侍者执照=INFO no-waiter-license——分键分警级
     * 在 warnWorkZoneThrottled 单点内收口，与 chefWorkZone 同规则 R26 镜像）；②
     * zone-oversize 扫描预算+降级盒臂=055c 单源制批面——本线未迁（宿主差照旧申报，
     * {@link #WAITER_ZONE_SCAN_BUDGET} 本批唯一消费面=prep 区并集扫描腿）；厨师执照发现
     * 路=另一条读链，单点={@link #chefWorkZone}（R2-fix T-A——禁借本方法=侍者执照 WORK 段
     * 优先会打穿角色边界，判书 T-A 否决记录）。</p>
     */
    @Nullable
    public static AbstractZone waiterWorkZone(EntityMaid maid) {
        ItemStack waiter = WaiterScheduler.getWaiterLicense(maid);
        AbstractZone zone;
        if (!waiter.isEmpty()) {
            zone = ZoneStorage.get(waiter, ZoneSlot.WORK);
            if (zone == null) {
                warnWorkZoneThrottled(maid, "no-work-zone",
                        "侍者执照在而执照工作区（WORK 段）未画——无区不干活（B 类拍板 gate 前置常态观测，手持执照开屏画区一次全店生效；W1 换段后老区 PREP 键失效需重画一次）：maid={}",
                        maid.getUUID());
            }
        } else {
            // 无侍者执照=没有区，不借厨师执照区（厨师三段回归批拍板：厨师就是厨师侍者就是
            // 侍者，没区没执照=没有，无回退）——设计内常态 gate→INFO（独立键与「执照在而
            // 未画」WARN 分键，警级降档在 warnWorkZoneThrottled 单点内收口）
            zone = null;
            warnWorkZoneThrottled(maid, "no-waiter-license",
                    "无侍者执照——不借厨师执照区，没有区=不干活（拍板 2026-12-06）：maid={}",
                    maid.getUUID());
        }
        return zone;
    }

    /**
     * 绑店侍者查找·首个在载者（T1 工作区批 C-4/R1-fix T1 1c 两步拆分直迁——调用方=
     * OrderTranslator.findEmptyClip 夹回落臂+RestockCardBridge.reinvestAudit 重投夹腿
     * 〔原店界圆 shopZoneOf 机锚扫描随自动圈废弃换源申报〕：本机→core 锁定配对核
     * （wingCoreOf+isLockedPairing 谓词单源）→店界圈盒 getEntitiesOfClass 枚举在载侍者
     * →绑店 key uuid 比对（restaurantKeyMatches 单源 F-9351）→首个命中返回。无配对店/
     * 无绑店在载侍者=null（调用方拒绝臂节流 WARN）。落本类不落消费方=Wp4 钉REINJECT-CLIP
     * 计数锚消费面零随动保持）。
     */
    @Nullable
    public static EntityMaid findBoundWaiter(ServerLevel level, OrderMachineBlockEntity machine) {
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null || core.getRestaurant() == null
                || !OtcPairing.isLockedPairing(core, machine.getBlockPos())) {
            return null;
        }
        BlockPos center = machine.getBlockPos();
        AABB box = new AABB(center).inflate(WAITER_ZONE_RADIUS, WAITER_ZONE_VERTICAL, WAITER_ZONE_RADIUS);
        for (EntityMaid maid : level.getEntitiesOfClass(EntityMaid.class, box, m -> m.isAlive())) {
            RestaurantKey boundKey = WaiterScheduler.getRestaurantKey(maid);
            // F-9351：店键 uuid 判据单源（店改名漂移面消解）
            if (!OtcPairing.restaurantKeyMatches(core.getRestaurant(), boundKey)) {
                continue;
            }
            return maid;
        }
        return null;
    }

    // 侍者店界圆 zone（WaiterShopCircleZone 运行时构造件）与 shopZoneOf 几何单源已随 W1
    // 换段（2026-12-08）整臂退役——自动圈废弃=用户拍板面；消费点全部换源 waiterWorkZone/
    // findBoundWaiter（区源=执照 WORK 段 NBT 直存，宿主 zone 族现成件承载）。

    /**
     * 厨师执照工作区读侧单点（T6 同面直迁，Neo 9efca53①+08b4c8c R1-fix 终态）：读源=
     * ChefScheduler.getWorkZone 原生三段之工作区段（0.5.3 forge jar javap 实证在役
     * AbstractZone 返回——OTC 方块〔操作台+挂单夹+打单机〕由工作区识别=用户拍板
     * 2026-12-06；换源前 ChefTakeOrderTask 两点 getPrepZone 直读=口径偏移事故读源）；
     * 无厨师执照→null（「无区不干活」gate 面保持）；null 观测按成因二分句（无执照=INFO
     * no-chef-license／执照在而未画=WARN no-work-zone——warnWorkZoneThrottled 单点按
     * cause 定警级 1200t 节流）；禁借 waiterWorkZone（侍者执照 WORK 段优先=角色边界
     * 打穿，判书 T-A 否决记录）。宿主差申报：Neo 终态含 zone-oversize 扫描预算+降级盒
     * 臂（055c 单源制批面）——本线未迁无尺寸闸，超大区全量迭代=宿主差如实登记。
     */
    @Nullable
    public static AbstractZone chefWorkZone(EntityMaid maid) {
        if (ChefScheduler.getChefLicense(maid).isEmpty()) {
            // 无执照=设计内常态 gate→INFO（二分句——判据前置只为分键分警级；gate return null 形态不动）
            warnWorkZoneThrottled(maid, "no-chef-license",
                    "无厨师执照——厨师工作没有执照工作区（厨师执照即钥匙，佩戴后按其工作区行干活）：maid={}",
                    maid.getUUID());
            return null;
        }
        AbstractZone zone = ChefScheduler.getWorkZone(maid);
        if (zone == null) {
            warnWorkZoneThrottled(maid, "no-work-zone",
                    "厨师执照在而执照工作区（WORK 段）未画——无区不干活（手持执照开屏画区：工作区行圈操作台+挂单夹+打单机+烹饪设备）：maid={}",
                    maid.getUUID());
            return null;
        }
        return zone;
    }

    /**
     * 工作区单源观测节流腿（T6/08b4c8c R1-fix 同面直迁——键族=维度|behavior|
     * waiter-work-zone|<maid UUID>|cause，1200t 节流；警级按 cause 键定：无执照两键=
     * 设计内常态 INFO 降档不消音，其余真配置缺口 WARN——ChefTakeOrderTask
     * station-absent 单键选择先例同款）。
     */
    private static void warnWorkZoneThrottled(EntityMaid maid, String cause, String format,
            Object... args) {
        String key = maid.level().dimension().location() + "|behavior|waiter-work-zone|"
                + maid.getUUID() + "|" + cause;
        if (RuntimeState.get().shouldLog(key,
                maid.level() instanceof ServerLevel sl ? sl.getGameTime() : 0L, 1200L)) {
            if ("no-waiter-license".equals(cause) || "no-chef-license".equals(cause)) {
                LOGGER.info("[mrb] " + format, args);
            } else {
                LOGGER.warn("[mrb] " + format, args);
            }
        }
    }

    // 侍者 prep/storage 语义位（prepZoneOf/storageZoneOf 别名件）已随 W1 换段（2026-12-08）
    // 退役——五侍者任务+Dispose+OrderTranslator 夹臂消费点批量换源 waiterWorkZone(maid)
    // 单区单源（Neo C-2/C-3 单区化同面；双区合一等值折叠臂随别名件退役消亡）。
}
