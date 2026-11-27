package com.icewolf.maidrestaurant.business.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 运行时状态根——跨存档必清的运行时表唯一聚居地（R14；判据①教训 F-7958）。
 *
 * <p>纪律：一切跨 tick 存活的运行时表只准落在本类实例字段上，禁止散落各路由器的
 * 类级静态集合——{@link #clearRuntimeState()} 整体换新实例即全表清理，「定义了却没挂
 * 清理」由结构排除。清理点=LedgerEventRouter 的 ServerStarted/ServerStopped 各一次
 * （幂等：切换存档/开关服无残留）。挂接全枚举见 {@link #circles}、{@link #throttleAt}、
 * {@link #machinesByDim}、{@link #reconcileFailCircles} 四条字段（当前全部在册表——
 * V5 WP3 账本面消费；后批增表必须一比一挂接本枚举，判据① F-7958）。</p>
 *
 * <p>V4.1 表裁账（6b26e71 直迁瘦身）：表 4 orderRefByRequest/表 5 shopDispatchStates/
 * 表 6 maidTaskQueues/表 7 shopRemovalFacts（编排五件退役）/表 9 expressStationsByDim
 * （WP7 速递站落位时随批回植）/表 10 maidAbsentBeats（WP6 行为面落位时随批回植）——
 * 退役不是删除记录，回植时走本类原形态。</p>
 *
 * <p>明确<b>不在</b> RuntimeState 治理面、且禁止挂清理的类级静态（JVM 单次守卫，非跨
 * 存档状态）：LedgerEventRouter 的订单生命周期订阅标志 lifecycleRegistered——
 * OrderLifecycleApi 同 id 重复注册抛 IllegalArgumentException，订阅是进程级一次性动作，
 * 清了它反而制造重复注册崩溃。除此以外新增任何静态可变集合即违判据①（F-7958 复发）。</p>
 */
public final class RuntimeState {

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

    /** 店机定位结果（维度+posLong+machineId 纯数据）。 */
    public record MachineRef(String dimension, long posLong, int machineId) {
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
