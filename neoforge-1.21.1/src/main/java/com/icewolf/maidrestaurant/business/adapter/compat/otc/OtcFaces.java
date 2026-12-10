package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.RefrigeratorBlockEntity;
import cn.breezeth.ordertocook.core.ModConstants;
import cn.breezeth.ordertocook.core.OrderNpcManager;
import cn.breezeth.ordertocook.core.OrderNpcRegistry;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.CuboidZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.maid.ChefScheduler;
import com.mastermarisa.maid_restaurant.maid.WaiterScheduler;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 方块实体寻址面（结构树 v3「OtcFaces 按机器编号找 OTC 方块实体；未公开接口集中一处
 * 反射探，失败要响」★WP4 落位）：①machineId→打单机 BE 六出口解析单源（WP3 Router 内联体
 * 按 R18 对拍点迁移至本类——Router 只保留「retryable 臂入队」账本策略，WARN/节流/身份校验
 * 全收本类）；②店归属解析面=位置→最近配对店机（入口 1/2 业务方块账面归属——zone 施工定
 * 未落的过渡裁决：同维最近配对机，平局取小 posLong，见 nearestPairedMachine javadoc）；
 * ③反射单点探针=冰箱双库存私有字段（OTC 无公开全槽 API——1.3.6 反编译实证
 * countItem 截断语义不可用，upperInventory(27)/lowerInventory(54) 私有 NonNullList）。
 *
 * <p>直迁源流：V4.1 OtcBridge.machineById（6b26e71）/fridgeInventories 语义逐出口保形迁移，
 * 节流键/出口语义零变化（B1 钱面判据=matchesDrain 不动）；差异=瞬态出口不再「直接 return」
 * 而以 {@link MachineResolve}（retryable+挂起维）上报，由账本路由面决定入队——六出口
 * 瞬态/永久分类（①候选空=retryable+dim=null；②同维冲突=永久；③维度键坏=永久；
 * ④不在载=retryable+候选维；⑤BE 不在位=retryable+候选维〔删陈旧自报〕；⑥身份漂移=
 * retryable+候选维〔删陈旧自报〕）与 R1-fix B1 处置账逐条一致。</p>
 */
public final class OtcFaces {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcFaces");

    /**
     * 侍者工作圈水平半径（F-9221 语义=打单机范围即 zone，2026-12-03 用户裁；D-13 拍板
     * 2026-12-03「用 OTC 已有的变量去定义，别再额外造轮子」——直引 OTC 公开常量
     * {@link ModConstants#CHAIR_SCAN_RADIUS}(24)=客椅活动圈正主（ModConstants.java:45
     * 实读）；原 16 格自有归属界常量同批退役（zone 归属取代卫生界
     * ——原 shortcut 兑现；多店相邻=waiterPairedMachine 绑店链 uuid 过滤兜底）。
     */
    public static final int WAITER_ZONE_RADIUS = ModConstants.CHAIR_SCAN_RADIUS;

    /** 侍者工作圈垂直半径（D-13 拍板直引 OTC {@link ModConstants#SCAN_VERTICAL}(8)——ModConstants.java:46 实读）。 */
    public static final int WAITER_ZONE_VERTICAL = ModConstants.SCAN_VERTICAL;

    /** 工作圈平方值（原 16 格退役常量同形单源派生——谓词/两参归属默认/超距诊断三消费面共用，禁字面复制 R18）。 */
    public static final int WAITER_ZONE_RADIUS_SQR = WAITER_ZONE_RADIUS * WAITER_ZONE_RADIUS;

    /**
     * 执照工作区发现域扫描预算（R1-fix T2 2b/[6]——发现域自工作区批 C-3 换源为用户绘制区
     * 无上界〔宿主选区对角上限 320 格→CuboidZone 体积上界 ~6.3×10⁶，基线机位圈 ~4×10⁴〕，
     * 热路径逐块扫描护栏：超预算=节流 WARN zone-oversize+降级盒区（侍者臂=有配对机绑店
     * 机位盒/未配对瞬态=暂返原区不降级；厨师线=随行盒〔chefWorkZone 降级臂现役〕
     * ——R3-fix/[1] 文案随结局分句）。派生式=基线
     * 机位圈盒同式 (2R+1)²(2V+1)=40817，与五侍者任务 zone 环扫同族预算，禁字面复制 R18）。
     * shortcut: 超预算工作区的区外远端发现域降级为机位圈盒内（tick 保护——「画一次全店
     * 生效」在病态大区收缩为盒内生效，响面 WARN 知情取舍），<何时升级>=分帧扫描/空间
     * 索引批；正常店域（~3×10³）不受影响。预算与降级盒式为侍者/厨师两读线共用（R2-fix
     * T-A——名称沿用 WAITER_ 前缀系历史，改名将扰动 12+ 消费点与钉锚，不扩批）。
     */
    public static final int WAITER_ZONE_SCAN_BUDGET =
            (2 * WAITER_ZONE_RADIUS + 1) * (2 * WAITER_ZONE_VERTICAL + 1) * (2 * WAITER_ZONE_RADIUS + 1);

    /** 冰箱双库存反射字段缓存（单点探针——漂移 WARN 节流后返回 null 禁静默装空账）。 */
    private static volatile Field fridgeUpper;
    private static volatile Field fridgeLower;

    private OtcFaces() {
    }

    /**
     * OTC 顾客实体身份 tag 字面（1.3.6 OrderNpcManager TAG_NPC 私有 :61 无公开常量——
     * tagNpc :1123 addTag("otc_npc") 写入点实证；GreetBridge TAG_WALKIN_INTERACTED 同款
     * 字面收口先例。DeliveryBridge :62 同字面死常量（零消费点）不在本判据配对面）。 */
    public static final String OTC_TAG_NPC = "otc_npc";

    /**
     * OTC 顾客实体判据单源（本批 顾客差事排除——R18；消费点=TaskWaiterMixin/TaskChefMixin
     * 两挂载面追加段，禁复制判据表达式）。背景：OTC TLM 兼容模式顾客 NPC=真 EntityMaid
     * 实例（TouhouLittleMaidCustomerCompat.createMaid :36-70 EntityType.create 实证），
     * 与真女仆同类同外观——挂载面 mixin 收到时无法靠类型区分，须按 OTC 顾客身份标记判定。
     *
     * <p>判据四源（1.3.6 反编译实证，覆盖三类顾客×两窗口）：①{@link OrderNpcRegistry#isNpc}
     * 在册查询——spawnPreparedNpc 每顾客生成栈内即登记（OrderNpcManager.java:1318/:1337
     * 坐席/站立两分支各自 register，CustomerEntity/车万女仆全覆盖）；②-④持久 tag 兜底
     * （跨重启窗：registry=内存表重启清空，持久顾客靠 OTC 自身恢复扫描回填
     * 〔checkOrderNpcDespawn :139-144/WalkInNpcManager.checkDespawn :79-80〕，回填前的
     * 脑重建窗靠 tag 判）：otc_walkin（TAG_WALKIN public :83；WalkInNpcManager.spawn :44
     * 生成即带）／otc_chair_customer（TAG_CHAIR_CUSTOMER public :80；spawnPreparedNpc
     * :1282 坐席顾客生成即带）／{@link #OTC_TAG_NPC}（tagNpc :1123 订单生成流写入
     * 〔createNpc :352→tagNpc :357 同栈〕，完成时 clearCompletionTags :1177 摘除）。
     * 计划书原判据族实证否定记录：otc_chair_seat 族=SeatEntity/ArmorStand 座位实体专属
     * （OrderNpcManager :1282/:14180 实读），顾客本体恒不带；otc_touhou_spawn_seated=生成
     * 动画瞬态 tag（tickPendingTouhouSpawns :583 12 拍后 clearTouhouSpawnTags 清除）——
     * 两族均不可作持久判据，按计划书兜底条款走 Registry+持久 tag 双面。</p>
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
        List<RuntimeState.MachineRef> sameDimRefs = new ArrayList<>();
        for (RuntimeState.MachineRef candidate : candidates) {
            if (candidate.dimension().equals(eventDimension)) {
                sameDimRefs.add(candidate);
            }
        }
        if (sameDimRefs.size() == 1) {
            return resolveCandidate(server, eventWorld, machineId, sameDimRefs.get(0));
        }
        if (sameDimRefs.size() > 1) {
            // 逐候选过核（T-B/F-8313 对称化）：陈旧自报在 resolveCandidate 内就地删+WARN 自愈，
            // 存活者裁决——恰 1=真目标；>1=同维真冲突（弃事件防错店）；全数清除=最后一台瞬态
            // 结果上报（retryable+候选维=eventDim，心跳回填自愈窗——挂起维信息不能丢，禁回落
            // 候选空出口 dim=null）
            MachineResolve survivor = null;
            int alive = 0;
            MachineResolve last = null;
            for (RuntimeState.MachineRef ref : sameDimRefs) {
                MachineResolve resolved = resolveCandidate(server, eventWorld, machineId, ref);
                if (resolved.machine() != null) {
                    survivor = resolved;
                    alive++;
                }
                last = resolved;
            }
            if (alive == 1) {
                return survivor;
            }
            if (alive > 1) {
                String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-id-conflict";
                if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                    LOGGER.warn("[mrb] 订单事件 machineId 同维 {} 台存活冲突（陈旧清理后仍多机），弃事件防错店：machineId={} dim={}",
                            alive, machineId, eventDimension);
                }
                return new MachineResolve(null, false, null);
            }
            return last;
        }
        if (candidates.size() > 1) {
            // 无同维信号而他维多候选（T-B/F-8313）：HashMap 任意序任取=跨维误写他店账本病灶，
            // 沿本仓「宁丢不误写」判据永久弃事件（复用 |machine-id-conflict 键族不新增键）
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-id-conflict";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件 machineId 无同维信号而他维 {} 台候选（禁任取防跨维误写他店账），弃事件：machineId={} 事件维={}",
                        candidates.size(), machineId, eventDimension);
            }
            return new MachineResolve(null, false, null);
        }
        return resolveCandidate(server, eventWorld, machineId, candidates.get(0));
    }

    /**
     * 单候选过核（T-B/F-8313 对称化重构——resolveMachine 维度裁决后的逐候选腿，原尾段
     * 文本逐行保形迁移）：维度键解析→isLoaded 纯查询闸（F-7977）→BE 判型→身份核→成功
     * 返回；BE 缺位/身份漂移两臂陈旧自报就地删（removeMachine 与心跳 reportMachine 配对，
     * R18）待心跳回填自愈。eventWorld 仅为节流时钟（WARN 键仍按候选维 shopKey——出口
     * ③④⑤⑥字面保形，Wp4 出口钉不破）。
     */
    private static MachineResolve resolveCandidate(MinecraftServer server, ServerLevel eventWorld,
                                                   int machineId, RuntimeState.MachineRef ref) {
        ServerLevel machineLevel;
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.parse(ref.dimension()));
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
     * 已配对（isLockedPairing 锁定判据——WP9-fix T-A）」者取欧氏最近，平局取小 posLong；
     * 配对职每 20t 翻新配对态，未配对店不入账=全桥总开关语义）。归属界（F-8209，
     * V4.1 迁移丢半径补回；D-13 2026-12-03 拍板 zone 归属=圆柱域——水平 24 圈
     * OTC CHAIR_SCAN_RADIUS+垂直 ±8 SCAN_VERTICAL，原 16 格卫生界退役=zone 归属取代；
     * R1-fix T3 归属域与 inWaiterZone 圆柱量纲统一）：域内取最近（最近=水平最近），
     * 超界=无归属返回 null；BE 取回失败=陈旧自报就地删（tick 心跳回填自愈）。isLoaded
     * 纯查询闸（F-7977）。两参版=zone 圆柱界默认（单行委托四参重载 24/8——
     * DisposeOrder/ChefTakeOrder/OrderTranslator 兜底/LedgerEventRouter 四既有消费者；
     * 行为发现面=WaiterCollectTask 传发现盒双轴派生）。距离判据前置（T5(c)/F-9347——
     * 水平/垂直纯算术先于 wingCoreOf+isLockedPairing，店外机位出局不再付配对几何查锁
     * 成本；isLoaded 与 BE 陈旧自报检查保持在前=陈旧清理语义零变化）。
     */
    @Nullable
    public static OrderMachineBlockEntity nearestPairedMachine(ServerLevel level, BlockPos pos) {
        return nearestPairedMachine(level, pos, WAITER_ZONE_RADIUS_SQR, WAITER_ZONE_VERTICAL);
    }

    /**
     * 位置→最近配对店机·归属域参数化（判断书-R1 T1→R1-fix T3 升级）：行为发现面
     * （WaiterCollectTask.findDirtyPlate）传 COLLECT_SCAN_RADIUS/COLLECT_SCAN_VERTICAL
     * 双轴派生——水平+垂直双参数=发现域同构锁定（四参签名漏轴=编译错，语义承接
     * 判断书-R1 T1 派生锁定+判断书-R2 T2 补轴；R18 禁复制字面量），「升圈只改发现
     * 常量被旧归属界原路截回」的失配不可再发。其余语义与两参版一致（锁定判据/陈旧
     * 自报删/平局取小 posLong/isLoaded 纯查询闸）。
     */
    @Nullable
    public static OrderMachineBlockEntity nearestPairedMachine(ServerLevel level, BlockPos pos, double maxRadiusSqr, int maxVertical) {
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
            // T5(c)/F-9347 距离判据前置（原在 wingCoreOf+isLockedPairing 之后）：店外机位
            // 纯算术出局，不再付配对几何查锁成本；isLoaded/BE 陈旧自报检查保持在前=
            // 陈旧清理语义零变化（钉OtcFaces-RADIUS 整行计数锚随上移保持恰 1）
            int dx = machinePos.getX() - pos.getX();
            int dz = machinePos.getZ() - pos.getZ();
            double dist = dx * dx + dz * dz; // 水平项（zone 圆柱量纲——inWaiterZone 同构，D-13 拍板）
            if (dist > maxRadiusSqr) {
                continue; // 超界不选（归属界=zone 圆柱：水平圆+垂直带——D-13 拍板 zone 归属；量纲与 inWaiterZone 单源同构）
            }
            if (Math.abs(machinePos.getY() - pos.getY()) > maxVertical) {
                continue; // 垂直界（zone ±maxVertical——与水平项双轴锁定，漏轴=编译错）
            }
            RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machinePos);
            if (!OtcPairing.isLockedPairing(core, machinePos)) {
                continue; // 锁定判据=T-A/F-8314 谓词单源（非本机锁定=不冒充归属）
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
     * 侍者工作圈谓词单源（F-9221——机 pos 中心店界圈：水平圆判据 dx²+dz²≤
     * WAITER_ZONE_RADIUS²（D-13 拍板 r=OTC CHAIR_SCAN_RADIUS 24——dx²+dz²≤r² 与 OTC
     * findBestBoardPos/countNearbyOrderMachines 同款圆判形态）+垂直 |dy|≤
     * WAITER_ZONE_VERTICAL（OTC SCAN_VERTICAL 8）；消费点禁展开判据表达式复制
     * R18——侍者任务面扫描环共用（Collect 除外——自有 COLLECT_SCAN 同构判据，
     * R1 报告复核项订正）。
     */
    public static boolean inWaiterZone(BlockPos center, BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dz = pos.getZ() - center.getZ();
        return dx * dx + dz * dz <= WAITER_ZONE_RADIUS_SQR
                && Math.abs(pos.getY() - center.getY()) <= WAITER_ZONE_VERTICAL;
    }

    /**
     * 侍者 zone 解析单源（F-9221 修法链——执照绑店→本店核心→锁定配对机，2026-12-03
     * 用户裁「侍者 zone=绑定的餐厅→餐厅核心绑定的 OTC 打单机→打单机的范围就是 zone」）：
     * {@link WaiterScheduler#getRestaurantKey} 执照面（0.5.3 反编译 :17-25 实证）→在册机
     * 枚举（RuntimeState.machinePositionsIn）→wingCoreOf 反查核心→核心店 uuid 比对执照
     * key（RestaurantKey record uuid=identity——前置 CookingRequestBus.claim 同键语义）→
     * isLockedPairing 锁定判据（WP9-fix T-A 谓词单源）。多店相邻防串店=绑店链取机
     * （nearestPairedMachine 位置最近过渡裁决的 F-9221 精化，真机验证增补③）。陈旧自报
     * 就地删=nearestPairedMachine 同族职责（心跳回填自愈 R18 配对）。无执照/未绑店/店未
     * 配对机=null（纯前置店/配对窗常态——消费面自留暂缓观测面，本面零 WARN）。
     */
    @Nullable
    public static OrderMachineBlockEntity waiterPairedMachine(ServerLevel level, EntityMaid maid) {
        RestaurantKey boundKey = WaiterScheduler.getRestaurantKey(maid);
        if (boundKey == null) {
            return null;
        }
        String dimension = level.dimension().location().toString();
        for (Long machinePosLong : RuntimeState.get().machinePositionsIn(dimension)) {
            BlockPos machinePos = BlockPos.of(machinePosLong);
            if (!level.isLoaded(machinePos)) {
                continue;
            }
            if (!(level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
                RuntimeState.get().removeMachine(dimension, machinePosLong);
                continue;
            }
            RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machinePos);
            if (!OtcPairing.isLockedPairing(core, machinePos)) {
                continue;
            }
            RestaurantKey coreKey = core.getRestaurant();
            // F-9351：店键 uuid 判据单源（原内联 null/isEmpty/uuid 三段式收编 OtcPairing.restaurantKeyMatches）
            if (!OtcPairing.restaurantKeyMatches(coreKey, boundKey)) {
                continue; // 非本店（多店相邻防串店判据——F-9221 绑店链语义）
            }
            return machine;
        }
        return null;
    }

    /**
     * 侍者执照工作区读侧单源（工作区批 C-2——「识别面单源工作区」用户拍板 2026-12-04；
     * 0.5.5-W1 真 WORK 段批换段，原 PREP 段退役——用户裁「真 WORK 段非改名」；写侧强制
     * 段=ZoneSelectionSlotForceMixin 画区屏点哪行都落 WORK——ZoneStorage.get 0.5.5 :15-23
     * 实证；钉055-WAITER-FIRST 侍者优先臂锚行迁移于此）。无侍者执照=zone=null 不借厨师
     * 执照区（厨师三段回归批 2026-12-06 拍板：「无执照的女仆做侍者工作的时候，就不应该
     * 能读到什么别人的区。厨师就是厨师，侍者就是侍者，没区没执照那就是没有，不要有什么
     * 回退」——原厨师执照 getPrepZone fallback 读源臂与超预算厨师随行盒死臂同批退役；
     * 「无区不干活」gate return null 形态保持=B 类拍板不动）。消费面=DisposeOrderTask
     * 处置单区+C-3 五侍者任务发现域+C-4 夹卡备货区（经 findBoundWaiter 两步解析——
     * R1-fix T1 1c）；连带行为变化（拍板语义内后果非缺陷）=纯厨师执照女仆仅 zone 扫描面
     * 失效（操作台/挂单夹过期纸发现与送桶扫描面，waiterWorkZone=null 所致）；自包过期纸
     * DROP 落地清包腿与打单机槽 MACHINE 取纸腿仍活（DisposeOrderTask.deriveLeg 三腿结构），
     * 需要 zone 扫描职能即配侍者执照。
     *
     * <p>R1-fix T2 中央观测+护栏单点（v5-inject-055c/[3]+[6]——12 消费点共享 null 契约
     * 的中央观测位：①无区=节流观测按成因分键分警级（侍者执照在而 WORK 段未画=WARN
     * no-work-zone／无侍者执照=INFO no-waiter-license——厨师三段回归批 R1-fix 单源单响
     * 改制；gate return null 形态不动=拍板语义，观测在源头消费点自然继承）；②超
     * {@link #WAITER_ZONE_SCAN_BUDGET}=节流 WARN zone-oversize+降级盒区——结局先定
     * 文案后响，降级措辞与实际行为一致（R21/R26 两结局：有配对机=绑店机位
     * {@link CuboidZone} 盒；未配对瞬态=返原区不降级；原厨师 fallback 随行盒臂随
     * 2026-12-06 拍板退役）。惰性解析仅超预算分支调 waiterPairedMachine；降级区对消费面
     * 零适配——五任务/Dispose 循环只依赖 Iterable+contains 契约，合成盒区天然满足）。
     * 厨师执照发现路=另一条读链，
     * 单点={@link #chefWorkZone}（R2-fix T-A/[1]——同一观测+护栏契约的厨师线收编，
     * 读源=ChefScheduler.getWorkZone 原生三段之工作区段（厨师三段回归批 2026-12-06——
     * OTC 方块由工作区识别拍板①），禁借本方法=侍者执照 WORK 段优先会打穿角色边界）。</p>
     */
    @Nullable
    public static AbstractZone waiterWorkZone(EntityMaid maid) {
        ItemStack waiter = WaiterScheduler.getWaiterLicense(maid);
        AbstractZone zone;
        if (!waiter.isEmpty()) {
            zone = ZoneStorage.get(waiter, ZoneSlot.WORK);
            if (zone == null) {
                warnWorkZoneThrottled(maid, "no-work-zone",
                        "侍者执照在而执照工作区（WORK 段）未画——无区不干活（B 类拍板 gate 前置常态观测，手持执照开屏画区一次全店生效；0.5.5-W1 换段后老区 PREP 键失效需重画一次）：maid={}",
                        maid.getUUID());
            }
        } else {
            // 无侍者执照=没有区，不借厨师执照区（厨师三段回归批 2026-12-06 拍板：厨师就
            // 是厨师侍者就是侍者，没区没执照=没有，无回退——原 getPrepZone fallback 读源臂退役）
            // 设计内常态 gate→INFO（R1-fix T2：独立键 no-waiter-license 与「执照在而未画」
            // WARN 分键，警级降档在 warnWorkZoneThrottled 单点内收口）
            zone = null;
            warnWorkZoneThrottled(maid, "no-waiter-license",
                    "无侍者执照——不借厨师执照区，没有区=不干活（拍板 2026-12-06）：maid={}",
                    maid.getUUID());
        }
        if (zone == null) {
            return null; // gate 不动——拍板「无回退，没区不干活」明文保持（R1-fix 裁点二）
        }
        if (zone.size() > WAITER_ZONE_SCAN_BUDGET) {
            // 惰性解析保持：仅超预算分支内调 waiterPairedMachine（常态区零额外开销）；
            // 结局先定、文案后响——降级措辞与实际行为一致（R3-fix T-A/[1]：原文案对厨师
            // fallback 臂恒不兑现〔结构性无配对机锚〕、对侍者未配对当拍失真=R21/R26）
            OrderMachineBlockEntity paired = null;
            if (maid.level() instanceof ServerLevel sl) {
                paired = waiterPairedMachine(sl, maid);
            }
            if (paired != null) {
                warnWorkZoneThrottled(maid, "zone-oversize",
                        "执照工作区体积 {} 超发现域扫描预算 {}——降级绑店机位盒区（画一次全店生效在超大区收缩为机位圈盒内生效，tick 保护知情取舍）：maid={}",
                        zone.size(), WAITER_ZONE_SCAN_BUDGET, maid.getUUID());
                return degradedScanBox(paired.getBlockPos());
            }
            // 原 if (waiter.isEmpty()) 厨师随行盒死臂随厨师三段回归批 2026-12-06 拍板退役
            // （无侍者执照在上方 gate 已返 null，本分支不可达）——侍者线未配对瞬态=返原区
            // 不降级（R1-fix T2 既有语义保持——配对稳定后下拍走机位盒臂）
            warnWorkZoneThrottled(maid, "zone-oversize",
                    "执照工作区体积 {} 超发现域扫描预算 {}——未配对瞬态暂返原区（配对稳定后降级绑店机位盒区，tick 保护知情取舍）：maid={}",
                    zone.size(), WAITER_ZONE_SCAN_BUDGET, maid.getUUID());
            return zone;
        }
        return zone;
    }

    /**
     * 厨师执照工作区读侧单点（R2-fix T-A/[1]——厨师发现路收编中央观测+尺寸护栏；
     * 读源=ChefScheduler.getWorkZone 原生三段之工作区段（厨师三段回归批 2026-12-06
     * 换源——原 getPrepZone 系口径偏移事故读源，OTC 方块〔操作台+挂单夹+打单机〕由
     * 工作区识别=用户拍板 2026-12-06；无厨师执照→null，厨师任务停摆形态一字未动——
     * B 类拍板「无区不干活」gate 面保持，R1 裁点二同口径）；null 观测按成因二分句
     * （无执照=INFO no-chef-license／执照在而未画=WARN no-work-zone——R1-fix T2，
     * 与侍者线同规则 R26 镜像；节流键族/1200t 形态不变，警级在 warnWorkZoneThrottled
     * 按键定）；
     * 禁借 waiterWorkZone（侍者执照 WORK 段优先〔0.5.5-W1 换段，原 PREP〕=仅佩侍者执照女仆会激活厨师行为，
     * 角色边界打穿，判书 T-A 否决记录）。降级盒=随女仆当前位置 49×17×49（厨师读链
     * 无配对机锚——waiterPairedMachine 依赖侍者执照绑店 key，厨师女仆恒 null；
     * 随行盒在 60t check 重算节律下自然跟随，覆盖不劣于定机盒的「店在盒心」假设）。
     */
    @Nullable
    public static AbstractZone chefWorkZone(EntityMaid maid) {
        if (ChefScheduler.getChefLicense(maid).isEmpty()) {
            // 无执照=设计内常态 gate→INFO（R1-fix T2 二分句——getWorkZone 内部本就先验执照
            // 〔0.5.5 反编译 :41-43〕，判据前置只为分键分警级；gate return null 形态一字不动=B 类拍板）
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
        if (zone.size() > WAITER_ZONE_SCAN_BUDGET) {
            warnWorkZoneThrottled(maid, "zone-oversize",
                    "厨师工作区体积 {} 超发现域扫描预算 {}——降级随行盒区（画一次全店生效在超大区收缩为女仆当前位置盒内生效，tick 保护知情取舍）：maid={}",
                    zone.size(), WAITER_ZONE_SCAN_BUDGET, maid.getUUID());
            return degradedScanBox(maid.blockPosition());
        }
        return zone;
    }

    /** 超预算降级盒构造单源（R18——侍者/厨师两降级臂共用一个盒式；行文本迁入本单源，
     * 钉OtcFaces-RADIUS 与 REINJECT-CLIP RV 计数锚零随动）。 */
    private static CuboidZone degradedScanBox(BlockPos center) {
        return new CuboidZone(
                center.offset(-WAITER_ZONE_RADIUS, -WAITER_ZONE_VERTICAL, -WAITER_ZONE_RADIUS),
                center.offset(WAITER_ZONE_RADIUS, WAITER_ZONE_VERTICAL, WAITER_ZONE_RADIUS));
    }

    /**
     * 工作区单源观测节流腿（R1-fix T2 2a/2b——键族=维度|behavior|waiter-work-zone|
     * &lt;maid UUID&gt;|cause，1200t 节流；时钟=maid.level() ServerLevel 判形
     * 〔TaskWaiterMixin:100 仓内既有用例——无 level 参数即可取时钟，waiterWorkZone
     * 签名零改动 12 消费点零适配〕；警级按 cause 键定：no-waiter-license/no-chef-license=
     * 设计内常态 INFO，其余真配置缺口 WARN——单键选择形态=ChefTakeOrderTask
     * warnThrottled station-absent 先例同款）。
     */
    private static void warnWorkZoneThrottled(EntityMaid maid, String cause, String format,
            Object... args) {
        String key = maid.level().dimension().location() + "|behavior|waiter-work-zone|"
                + maid.getUUID() + "|" + cause;
        if (RuntimeState.get().shouldLog(key,
                maid.level() instanceof ServerLevel sl ? sl.getGameTime() : 0L, 1200L)) {
            // 按键定警级（R1-fix T2：无执照两键=降档不消音——gate/观测行都在只降假警级，
            // 「执照在而未画」真配置缺口保持 WARN）
            if ("no-waiter-license".equals(cause) || "no-chef-license".equals(cause)) {
                LOGGER.info("[mrb] " + format, args);
            } else {
                LOGGER.warn("[mrb] " + format, args);
            }
        }
    }

    /**
     * 绑店侍者查找·首个在载者（工作区批 C-4 夹卡备货区来源——计划书 §3 C-4「来源=
     * 绑店侍者执照工作区首个在册在载者」；R1-fix T1 1c 两步拆分——原 firstWaiterWorkZone
     * 「查侍者+读区」双职责拆为 findBoundWaiter+调用方直呼 {@link #waiterWorkZone}：拆后
     * 「无侍者/无区」两拒绝臂各自分句观测〔R1-[5] WARN 误指消解〕，删除优于新增）：
     * 本机→core 锁定配对核（wingCoreOf+isLockedPairing 谓词单源）→店界圈盒
     * getEntitiesOfClass 枚举在载侍者（先例=WaiterPackTask counterLegCandidate 落地袋圈扫
     * getEntitiesOfClass 形态）→绑店 key uuid 比对（waiterPairedMachine 同款判据）→首个
     * 命中返回。无配对店/无绑店在载侍者=null（调用方拒绝臂节流 WARN——captureExec
     * capture-clip-no-waiter 纸留夹/reinjectionAudit 工作区腿跳过落回既有盒扫）。落本类
     * 不落 OrderTranslator=Wp4 钉REINJECT-CLIP R/V 计数锚（OrderTranslator 内
     * WAITER_ZONE_RADIUS 恰 4/WAITER_ZONE_VERTICAL 恰 2）不破。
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
            // F-9351：店键 uuid 判据单源（原内联 null 判+uuid 直比收编——店改名漂移面消解）
            if (!OtcPairing.restaurantKeyMatches(core.getRestaurant(), boundKey)) {
                continue;
            }
            return maid;
        }
        return null;
    }

    /**
     * 绑店厨师执照女仆查找·全集（本批 备菜单回归批(丙) 区域源消费——R1-fix T2 发现域
     * 换源：本维全实体枚举（{@link ServerLevel#getAllEntities}——NeoForge 1.21.1 patch
     * 方法，仓库首用，javap 实证签名）×执照绑店筛，位置无关。旧实现=打单机
     * 24/±8 圈盒 getEntitiesOfClass 取样：盒外恒空→并集空→prepZoneUsable=false→产单
     * 永久跳过（覆盖收窄=功能回归候选），盒边界走位→指纹变→撤卡+cancelBoth 取消在途
     * （并集抖动），两半均随换源消除〔R1 [2]〕；绑店判据=
     * ChefScheduler.getRestaurantKey 执照面（0.5.5 反编译 :50-58 实证——执照
     * ItemStack RestaurantKey.get，空执照/未绑店=null）比对 core.getRestaurant()，
     * 谓词单源 {@link OtcPairing#restaurantKeyMatches}（F-9351）原样复用。
     * 多厨师=全集返回（槽 1 决策 a=并集，2026-12-07 拍板）；无店/无绑店厨师=空表
     * （调用方空集拒绝臂节流 WARN）。顾客实体在此面天然排除（无执照→getRestaurantKey
     * null→restaurantKeyMatches false）。成本知情申报=全实体枚举 O(已载实体)/每圈每店
     * （precookAudit 600t 巡检低频面）；返回序=实体枚举序（非稳定序——消费面
     * chefPrepZoneContainers 指纹含全集逐项，序变/成员变动=一次重建方向性无害：
     * 成员变动现仅剩实体加载边界与执照生命周期语义，位置走位不再触发；
     * 禁碰项知情申报）。machine 参数已随圈盒枚举退役收敛（删除优于闲置死参数）。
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
                LOGGER.warn("[mrb] 无法读取冰箱内部物品列表（Order To Cook 版本变动？），"
                        + "该冰箱暂不参与女仆取放物，其余功能不受影响：dim={} pos={}", level.dimension().location(), pos.toShortString(), t);
            }
            return null;
        }
    }
}
