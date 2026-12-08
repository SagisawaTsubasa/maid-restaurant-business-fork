package com.icewolf.maidrestaurant.business.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 运行时状态根——跨存档必清的运行时表唯一聚居地（R14；判据①教训 F-7958）。
 *
 * <p>纪律：一切跨 tick 存活的运行时表只准落在本类实例字段上，禁止散落各路由器的
 * 类级静态集合——{@link #clearRuntimeState()} 整体换新实例即全表清理，「定义了却没挂
 * 清理」由结构排除。清理点=LedgerEventRouter 的 ServerStarted/ServerStopped 各一次
 * （幂等：切换存档/开关服无残留）。挂接全枚举见 {@link #circles}、{@link #throttleAt}、
 * {@link #machinesByDim}、{@link #reconcileFailCircles}、{@link #pendingOrderActions}、
 * {@link #taskClaims}
 * 六条字段（当前全部在册表——V5 WP3 账本面消费；后批增表必须一比一挂接本枚举，
 * 判据① F-7958；R1-fix B1 新增第五表，钉Q7 五表在册同查，R2-fix F 补齐
 * throttleAt/reconcileFailCircles 两表声明钉）。</p>
 *
 * <p>V4.1 表裁账（6b26e71 直迁瘦身）：表 4 orderRefByRequest/表 5 shopDispatchStates/
 * 表 6 maidTaskQueues/表 7 shopRemovalFacts（编排五件退役）/表 9 expressStationsByDim
 * （WP7 速递站落位时随批回植）/表 10 maidAbsentBeats（WP6 行为面落位时随批回植）——
 * 退役不是删除记录，回植时走本类原形态。B1 重投队列沿用「表 5」序号位（旧表 5 已退役，
 * 新表按 R1-fix 判断书称「在册表 5」）。</p>
 *
 * <p>明确<b>不在</b> RuntimeState 治理面、且禁止挂清理的类级静态（JVM 单次守卫/装配面，
 * 非跨存档状态）：①LedgerEventRouter 的订单生命周期订阅标志 lifecycleRegistered——
 * OrderLifecycleApi 同 id 重复注册抛 IllegalArgumentException，订阅是进程级一次性动作，
 * 清了它反而制造重复注册崩溃；②CollectNetwork 的 wire 通道引用 channel 与注册守卫
 * registered（WP5——NetworkRegistry 通道=JVM 单次装配，进程级重装配=通道重复注册异常，
 * 同①纪律）+adapter.client.CollectBarClient 的 client UI 缓存 available（F-9333 迁位
 * 随批改述；client 侧瞬态
 * 显示面，S2C 每次回推覆写——无跨存档语义）；WP10 排班恢复批新增同族=ScheduleBoardNetwork
 * 的 channel/registered（同②通道装配纪律——独立 schedule_board_channel 施工定）+
 * ScheduleBoardBlockEntity 的 activeField/reflectionInitialized（0.3.x 直迁反射缓存——
 * JVM 单次初始化只试一次，无跨存档语义）。同类豁免（R14 登记制，2026-12-08 T5 增补=Neo
 * 51c766d 同面直迁）：RestockCardBridge.PREP_ZONE_CACHE——厨师备菜区并集暂态派生缓存
 * （店键→区面指纹+容器点位，丢失=一次全扫重建非跨存档状态；失效写口=
 * invalidateChefPrepZoneCache 画区完成钩子单点〔T1 ZoneSelectionSlotForceMixin 接线〕，
 * 读口=chefPrepZoneContainers 指纹+1200t 双闸+gameTime 倒退守卫自愈；clearRuntimeState
 * 换实例自动整清=「RuntimeState clear 承载」面）。除此以外新增任何静态可变集合即违判据①
 * （F-7958 复发）。</p>
 */
public final class RuntimeState {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + RuntimeState.class.getSimpleName());

    private static RuntimeState instance = new RuntimeState();

    private RuntimeState() {
    }

    /** 店键格式：维度串 + '|' + 打单机 posLong（节流键同族纪律：键必带维度+店坐标，判据⑥）。 */
    public static String shopKey(String dimension, long machinePosLong) {
        return dimension + '|' + machinePosLong;
    }

    /** 在册表 1：600t 校对圈状态（店键→圈态；LedgerReconciler 写读）。 */
    private final Map<String, CircleState> circles = new HashMap<>();

    /** 在册表 2：节流日志时刻表（节流键→上次放行 gameTime；各 WARN 节流面写读）。 */
    private final Map<String, Long> throttleAt = new HashMap<>();

    /**
     * 在册表 3：店机自报表（维度→posLong→machineId；LedgerReconciler 心跳写入，
     * LedgerEventRouter 订单事件路由读）。不自建则依赖 OTC 在册表——其重启后懒回填
     * （仅玩家交互路径重注册），事件账面会停摆到首个交互，故 fork 侧自持（心跳=任何
     * 在载配对机器即时回填）。清理配对（R18）：整清=clearRuntimeState 换实例；单点删=
     * {@link #removeMachine}——BE 取回失败（拆机）或身份漂移（同位换新机）时删，心跳
     * 每拍回填自愈，误删代价为零（F-7977：陈旧 ref 的 getBlockEntity 非纯查询会同步
     * 加载区块——读面已加 isLoaded 纯查询闸）。id 路由面（machinesWithId）跳过非正 id：
     * machineId=0=未赋值（OTC ensureMachineId 先例），不参与订单路由。
     */
    private final Map<String, Map<Long, Integer>> machinesByDim = new HashMap<>();

    /** 在册表 8：校对连续失败圈计数（F-7998 圈级口径：单点毒块每圈仅 1 拍失败也逐圈累积；LedgerReconciler 圈末写读）。 */
    private final Map<String, Integer> reconcileFailCircles = new HashMap<>();

    /**
     * 在册表 5（R1-fix B1）：待补订单动作有界队列——店不可达（区块未载/心跳未回填/
     * BE 暂缺/身份漂移）时订单事件腿的店账动作挂起待补（禁静默放弃，响性留痕）。
     * LedgerEventRouter resolveMachine 瞬态失败出口入队；LedgerReconciler tickShop
     * 心跳自报后 drain（drain 匹配=「machineId 相等且（记录维已知→本机维相同且同维
     * 唯一；记录维 null=目标机未知→该 id 全局唯一）」——同 id 跨维禁误写他店账、归属
     * 歧义留队，匹配单点在 Router.matchesDrain，重放经 applyOrderAction 动作执行单源，
     * R2-fix A 归属唯一门）。有界=容量 {@link #PENDING_ACTION_MAX} 淘汰最老+WARN
     * （EarningLedger FLOW_MAX=1024 同款先例）；清理配对（R14）=clearRuntimeState 换
     * 实例自动整清，零新增清理点。
     *
     * <p>shortcut: 队列为 JVM 内态，跨重启丢失窗口=「事件 fired 时店区块未载」且「停服
     * 前未回载」双重罕见交叠——事件必达保证缩为 JVM 内必达。〔B1 复评结论 @ WP4（本批
     * 落账，原「持久化/age-out 裁决挂 WP4 圈末巡检职落位复评」兑现）：维持 JVM 内必达，
     * 不持久化不 age-out——①OTC 事件面本身 JVM 瞬态（OrderLifecycleApi LISTENERS 内存态、
     * 1.3.6 全 jar 无 clear/remove+无事件重放面实证），fork 侧持久化队列无法回收 OTC 重启
     * 后不再重发的动作，权威恢复源=OTC 纸面/订单状态经捕获与撤纸锚对账；②丢失后果有界=
     * 孤儿配对纸占一核心槽+一次性有界余产（gap=需求−已满足−在途 三项钳制），资金面不受涉
     * （托管台账=PlayerOrderPayment SavedData 持久态非本队列）；③持久化=新增载体+跨重启
     * 重放幂等面扩大，违最小化梯子。升级条件=真机观察到滞留堆积或孤儿纸积压（WP8 清单）。
     * 综合判断书-R1 §4.3 残余登记就此销账。〕</p>
     */
    private final ArrayDeque<PendingOrderAction> pendingOrderActions = new ArrayDeque<>();

    // —— 在册表 11：侍者任务认领表（T3 认领互斥批 M0 同面直迁，Neo e183650 单源）——

    /**
     * 在册表 11：侍者任务认领表——「维度|域|目标id」键→认领条目；
     * {@link com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge}
     * 写读（四任务发现面谓词/认领消费、stop 全出口 releaseAll 消费）。载体=JVM 内存态
     * （目标=BlockPos/orderId 无实体 tag 载体——桥类注裁定），重启丢态窗=认领清零重选
     * 与 TTL 失效同族自愈语义；过期懒删（谓词读时删）+releaseAll 按认领者全删防膨胀；
     * 清理配对（R14）=clearRuntimeState 换实例自动整清，零新增清理点。
     */
    private final Map<String, TaskClaim> taskClaims = new HashMap<>();

    /** 取认领条目（无=null——谓词「无认领=false」语义载体）。 */
    public TaskClaim getTaskClaim(String key) {
        return taskClaims.get(key);
    }

    /** 写/刷新认领条目（幂等续认领=put 覆盖——expireAt/firstClaimAt 语义在桥单源）。 */
    public void putTaskClaim(String key, TaskClaim entry) {
        taskClaims.put(key, entry);
    }

    /** 删单条认领（过期懒删面）。 */
    public void removeTaskClaim(String key) {
        taskClaims.remove(key);
    }

    /** 按认领者全删（stop 全出口释放单点——releaseAll 消费；侍者行为 TARGET_POS 锁互斥=同女仆 stop 时名下认领均属本行为链残留，全清无误删面）。 */
    public void removeTaskClaimsOf(UUID maidUuid) {
        taskClaims.values().removeIf(entry -> entry.claimer().equals(maidUuid));
    }

    /** 认领条目（M0 同面直迁——claimer/expireAt/firstClaimAt 三态与 GreetBridge.ClaimInfo 同构；domain 纯 record 零外部类型依赖）。 */
    public record TaskClaim(UUID claimer, long expireAt, long firstClaimAt) {
    }

    /** 待补订单动作队列容量上限（满则淘汰最老+WARN；FLOW_MAX 同款先例）。 */
    public static final int PENDING_ACTION_MAX = 1024;

    public static RuntimeState get() {
        return instance;
    }

    /** 跨存档清理入口（ServerStarted/ServerStopped 各调一次，幂等）。 */
    public static void clearRuntimeState() {
        instance = new RuntimeState();
    }

    /** 取/建店的校对圈状态。 */
    public CircleState circle(String shopKey) {
        return circles.computeIfAbsent(shopKey, k -> new CircleState());
    }

    /** 圈末弃圈（下一拍从 0 重开新圈）。 */
    public void dropCircle(String shopKey) {
        circles.remove(shopKey);
    }

    /** 店机心跳自报（幂等 put；LedgerReconciler 每拍调用——在载机器即时在册）。 */
    public void reportMachine(String dimension, long machinePosLong, int machineId) {
        machinesByDim.computeIfAbsent(dimension, k -> new HashMap<>()).put(machinePosLong, machineId);
    }

    /**
     * 同 id 候选集（跨维全枚举、无序；订单生命周期路由消费）。machineId 按维度独立分配
     * （OTC MachineRankingState=per-level SavedData，1.3.6 反编译实证；V4.1 F-7975 同判）
     * ——多维同 id 并存真实存在，维度优先选择归路由面。非正 id 直接空集（未赋值机器
     * 不参与订单路由）。
     */
    public List<MachineRef> machinesWithId(int machineId) {
        if (machineId <= 0) {
            return List.of();
        }
        List<MachineRef> refs = new ArrayList<>(2);
        for (Map.Entry<String, Map<Long, Integer>> dimEntry : machinesByDim.entrySet()) {
            for (Map.Entry<Long, Integer> machine : dimEntry.getValue().entrySet()) {
                if (machine.getValue() == machineId) {
                    refs.add(new MachineRef(dimEntry.getKey(), machine.getKey(), machineId));
                }
            }
        }
        return refs;
    }

    /** 删店机自报条目（BE 取回失败/身份漂移时；心跳每拍回填自愈——R18 配对，F-7977）。 */
    public void removeMachine(String dimension, long machinePosLong) {
        Map<Long, Integer> machines = machinesByDim.get(dimension);
        if (machines == null) {
            return;
        }
        machines.remove(machinePosLong);
        if (machines.isEmpty()) {
            machinesByDim.remove(dimension);
        }
    }

    /**
     * 同维在册机位集（活视图——表 3 同维枚举读面；WP4 OtcFaces.nearestPairedMachine 店归属
     * 解析消费，V4.1 machinePositionsIn 直迁形）：拷贝返回调用方自管；在载性/BE 在位/
     * 配对态校验归调用方（isLoaded 纯查询闸 F-7977 同族）。
     */
    public List<Long> machinePositionsIn(String dimension) {
        Map<Long, Integer> machines = machinesByDim.get(dimension);
        return machines == null ? List.of() : new ArrayList<>(machines.keySet());
    }

    /** 店机定位结果（维度+posLong+machineId 纯数据）。 */
    public record MachineRef(String dimension, long posLong, int machineId) {
    }

    // —— 在册表 5：待补订单动作重投队列（R1-fix B1）——

    /**
     * 待补订单动作入队（LedgerEventRouter resolveMachine 瞬态失败出口①④⑤⑥调用）：
     * machineId≤0 拒收+WARN（R2-fix A 入队守卫——未赋值机不参与订单路由
     * （{@link #machinesWithId} ≤0 空集先例），入队必被他店同 id 心跳误消费或永滞；
     * 四入队点全经 Router 私有包装到此处=单点全覆盖，仅出口①在事件携无效 id 时可达
     * （GENERATED 无 machineId 早已早退），频率=罕见畸形事件，不节流）；满容量先淘汰
     * 最老并 WARN（响——淘汰即店账动作丢失信号，禁静默），后入队。
     */
    public void enqueuePendingOrderAction(PendingOrderAction action) {
        if (action.machineId() <= 0) {
            LOGGER.warn("[mrb] 待补订单动作拒收（machineId 非正=未赋值机不参与订单路由）：machineId={} dim={} kind={} orderId={}",
                    action.machineId(), action.dim(), action.kind(), action.orderId());
            return;
        }
        while (pendingOrderActions.size() >= PENDING_ACTION_MAX) {
            PendingOrderAction dropped = pendingOrderActions.poll();
            LOGGER.warn("[mrb] 待补订单动作队列满（上限 {}），淘汰最老（有界丢最老）：machineId={} dim={} kind={} orderId={}",
                    PENDING_ACTION_MAX, dropped.machineId(), dropped.dim(), dropped.kind(), dropped.orderId());
        }
        pendingOrderActions.addLast(action);
    }

    /** 待补动作活快照（拷贝防迭代并发修改；drain 匹配+动作执行在 Router）。 */
    public List<PendingOrderAction> pendingOrderActionsSnapshot() {
        return new ArrayList<>(pendingOrderActions);
    }

    /** 出队一条待补动作（drain 重放成功后调用；record equals 删首个命中）。 */
    public void removePendingOrderAction(PendingOrderAction action) {
        pendingOrderActions.remove(action);
    }

    /**
     * 待补订单动作（B1 队列元素；domain 纯 record 禁引 OTC 类型——动作种为 domain 自有
     * 枚举，OTC Type→本种映射在 Router 入口做，账房禁碰 OTC 依赖）。dim=目标机器维度，
     * 两态归属（R2-fix A）：已知=候选自身维度（④⑤⑥），drain 对已知记录要求「记录维
     * =本机维且同维候选唯一」；<b>null=目标机未知（出口①——候选集空时事件维≠目标维
     * 的伪归因已废）</b>，drain 对 null 记录要求「该 id 全局唯一」，归属歧义记录留队至
     * 容量淘汰（WARN 在位，宁丢不误写——同 id 跨维禁误写他店账，F-7975 per-level 分配
     * 多维同 id 真实存在）。
     */
    public record PendingOrderAction(int machineId, String dim, PendingOrderActionKind kind,
                                     String orderId, String customerName) {
    }

    /** 待补订单动作种（domain 自有枚举）。 */
    public enum PendingOrderActionKind {
        /** 堂食单接单刷客（OTC ACCEPTED 映射）。 */
        GUEST_ARRIVE,
        /** 完单挂账转收益（OTC COMPLETED 映射）。 */
        ORDER_COMPLETED,
        /** 过期属性/客位清账（OTC EXPIRED 映射）。 */
        ORDER_EXPIRED
    }

    // —— 校对圈级失败计数（F-7998）——

    /** 失败圈 +1 并返回连续累计（LedgerReconciler 圈末 snapshotFailed&gt;0 时调用）。 */
    public int circleFailed(String shopKey) {
        return reconcileFailCircles.merge(shopKey, 1, Integer::sum);
    }

    /** 净圈清零（本圈无位置级/读取级异常）。 */
    public void circleClean(String shopKey) {
        reconcileFailCircles.remove(shopKey);
    }

    /**
     * 节流判定：距上次放行不足 {@code interval}（gameTime）则拒。节流键调用方必带
     * 维度+店坐标（判据⑥）；配置面等无店坐标节流键须在调用处注明族别。
     */
    public boolean shouldLog(String throttleKey, long now, long interval) {
        Long last = throttleAt.get(throttleKey);
        if (last != null && now - last < interval) {
            return false;
        }
        throttleAt.put(throttleKey, now);
        return true;
    }

    /**
     * 单店 600t 校对圈累计态（判据⑧：整圈累计+分列发现/纠正+degraded 分档）。
     * 圈结构=20 拍×30t 周期=600t 一圈（V4.1 直迁形态；V5 扫描宇宙=账本在册条目，
     * 见 LedgerReconciler 类注「V5 校对面重裁」）。
     */
    public static final class CircleState {

        /** 下一拍序号（0~19）。 */
        public int beat;

        /** 发现数：整圈累计的账实不符检出（含消失容器）。 */
        public long found;

        /** 纠正数：实际改写账本的发现（读失败不可纠的只进 degraded 档）。 */
        public long corrected;

        /** 快照不可读/位级异常数——degraded 档：发现路径断在读取，不动旧账。 */
        public long snapshotFailed;

        /** 未加载块跳过数（拍内 chunk 未加载）——degraded 档。 */
        public long degradedBlocks;
    }
}
