package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.adapter.registry.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.domain.PrecookTargets;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表方块实体：开关组载体+时段排班机+反射打单机营业态闸+分线闸家族（0.3.x 原样恢复——
 * 2026-12-02 用户拍板「排班表 0.3.x 恢复（并入基座口径）」，推翻 wiki 0.5.8「维持开关粒度
 * 不做时段排班」裁决与 F-9161 数据面裁净前提；并入基座=WP7 显示版 BE 差集补齐，禁推倒）。
 *
 * <p>恢复面（源=主仓 tag 0.3.12.3 ScheduleBoardBlockEntity 低换形直迁，考古件=
 * temp\wb-review\v5-forge-wp10\0312-ScheduleBoardBlockEntity.java）：①差集三字段
 * workSchedule（营业时间 0=白天/1=黑天/2=全天/3=歇业）/bellEnabled（铃声开关）/
 * minPlatesToWash（洗碗下限 1..10 钳，0.3.x 同默认 3）；①a 备菜阈值 stockThreshold
 * （055h 备菜阈值批直迁 Neo ShopRules 语义——D-新⑥ 全局统一阈值，值域
 * 0..{@link PrecookTargets#MAX_N} 域外拒写单源+readBoundedInt 读档围栏；宿主差申报=
 * Neo 载体打单机附件 ShopRules 面 forge 缺席→规则面宿主=本 BE 开关组）；②时段机=SCHEDULE_DAY/NIGHT/
 * ALL/CLOSED 四态+DAY_START 1000/DAY_END 12000/NIGHT_END 23000+tick（100t 检查门+ALL/
 * 未绑机早退）+checkAndUpdateMachineState（时段切换沿检测+force 臂——setWorkSchedule/
 * cycleWorkSchedule 切换即设一次；全天/歇业=切换时设置平时不干预，白天/黑天=日出/日落
 * 沿设一次）；③safeSetMachineActive→setMachineActive=反射 OTC 打单机私有 active 字段
 * 驱动营业态（1.3.6 forge jar javap 实证 private boolean active+isActive() 无公开
 * setter——0.3.x 原样承载；V5 换形=反射取类走 .class 直引〔OTC mandatory 编译期依赖——
 * 类名漂移编译即红，0.3.x 字符串取类不走〕）；T1 落位臂（F-9220）=防抖初值三态化
 * （Boolean null=未知）+tick 100t 门内未确认即 force 使然一次+绑机即落位——重启后
 * 持久化档位应用到机器的使然路径（setMachineActive 返回落位结果信号，防抖值确认后写回）；
 * ④getMenuProvider（GUI 三件之一——Block
 * use 开屏腿消费，排班编辑 GUI）。0.3.x 静默 catch 臂按本仓「错误必须响」纪律加 WARN
 * 观测（语义不变——异常不扩散保持）。恢复面差集字段读档复用 setter 钳位单源（R18），
 * 越界 WARN（F-7990 族——F-9214 读档围栏不对称消解）。
 *
 * <p>分线闸家族（0.3.x MaidUtils.isScheduleBoardEnabled 语义原样，本类=唯一单源 R18）：
 * getNearbyScheduleBoard（机位锚找绑定该机的板，0.3.x 一机一板）+isScheduleBoardEnabled
 * （无板=默认全启用/总闸关=全禁/per-type）+SCHED_AUTO_* 七常量。V5 换形=
 * getNearbyScheduleBoard 33³ 逐点扫改 chunk 单遍扫（F-9162 同款）：等价前提=绑定只经
 * tryBindNearestMachine 发生→匹配板距机 ≤SCAN_RANGE_H/V，±2×SCAN_RANGE chunk 收集面
 * 完备。接线消费点（本批三线+T3 案 X 两线）=接单 ChefTakeOrderTask（SCHED_AUTO_ACCEPT——
 * 原挂 SCHED_AUTO_COOKING 名下，T3 案 X 闸名对齐行为名+autoCooking 链退役）/装盘
 * WaiterPlateTask（SCHED_AUTO_PACKAGING——R2-fix F-9230 落位）/预制巡检
 * RestockCardBridge.precookAudit（SCHED_AUTO_PRE_COOKING）/铃单改道 BellOrderReroute
 * （SCHED_AUTO_DELIVERY）；洗碗/收盘两开关+洗碗下限=消费点已落位（WP12：
 * WaiterCollectTask/WaiterDishwashTask/minPlatesToWashOf 读点——R1-fix F-9250 随批订正）。
 *
 * <p>缓建腿（2026-12-02 主会话裁，随批申报挂账）：铃声腿（0.3.x 进入休息时段下班响铃——
 * V5 无 ModSounds 类与声音资产）与激活通知腿（0.3.x 绑机/总开关/装卸四臂的激活缓存驱动
 * ——V5 无激活缓存类）；核心时段闸不依赖两腿，bellEnabled=NBT/GUI 数据面先行（消费随
 * 铃声腿补建）。V5 既有修复面维持不回退：绑机坐标三键判型闸（F-9160）/chunk 绑机扫
 * （F-9162）/绑机消息 lang 化（F-9165）/预制阈值载体拆分（PrecookTargets=打单机附件，
 * 2026-11-10 R3#10 维持——minPlates 回植系 0.3.x 原样恢复拍板，洗碗下限消费面随洗碗线
 * 读本字段）。
 */
public class ScheduleBoardBlockEntity extends BlockEntity {
    /** WP7-R2fix T4：类内自建 logger（本仓形态先例=JiuhuStationBlockEntity ⑨）——绑机坐标判型臂+时段机响面用。 */
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoardBlockEntity");

    public static final String TAG_MACHINE_X = "BoundMachineX";
    public static final String TAG_MACHINE_Y = "BoundMachineY";
    public static final String TAG_MACHINE_Z = "BoundMachineZ";
    public static final String TAG_HAS_MACHINE = "HasBoundMachine";

    // 自动化开关组（排班开关组存排班表 BE——wiki 0.5.8；消费面=分线闸家族 isScheduleBoardEnabled/编辑视图=本批 GUI）
    public static final String TAG_AUTO_ENABLED = "AutoEnabled";
    public static final String TAG_AUTO_DELIVERY = "AutoDelivery";
    public static final String TAG_AUTO_PACKAGING = "AutoPackaging";
    public static final String TAG_AUTO_PRE_COOKING = "AutoPreCooking";
    public static final String TAG_AUTO_COLLECT = "AutoCollect";
    public static final String TAG_AUTO_WASH = "AutoWash";
    public static final String TAG_AUTO_ACCEPT = "AutoAccept";

    // 恢复面差集三字段 NBT 键（0.3.12.3 直迁）
    public static final String TAG_MIN_PLATES_TO_WASH = "MinPlatesToWash";
    public static final String TAG_WORK_SCHEDULE = "WorkSchedule"; // 0=白天, 1=黑天, 2=全天, 3=歇业
    public static final String TAG_BELL_ENABLED = "BellEnabled";
    // 备菜阈值 NBT 键（055h 备菜阈值批直迁——D-新⑥ 全局统一阈值；宿主差申报：Neo ShopRules
    // TAG_STOCK_THRESHOLD="stockThreshold" 打单机附件键面→本 BE 板侧键独立命名空间）
    public static final String TAG_STOCK_THRESHOLD = "StockThreshold";

    /** 备菜阈值缺省=0（不备菜=装 mod 前行为连续；D-新⑦「全局 N>0」双闸的合法关态——Neo ShopRules 同值）。 */
    public static final int DEFAULT_STOCK_THRESHOLD = 0;
    /** 备菜阈值编辑值域下界（0=关——D-新⑦ 双闸之一 N>0 的合法态——Neo ShopRules 同值）。 */
    public static final int STOCK_THRESHOLD_FLOOR = 0;
    /** 备菜阈值编辑值域上界（PrecookTargets.MAX_N 同族口径——0.3 PreCookUnits int(0-16)——Neo ShopRules 同形）。 */
    public static final int STOCK_THRESHOLD_CEIL = PrecookTargets.MAX_N;

    // 时段机四态+时间节点（Minecraft dayTime——0.3.12.3 原样；NIGHT_END=日出前休息界限，
    // 时段判定只用 DAY 区间布尔，isDay=false 即黑夜侧含 NIGHT_END 前后段）
    public static final int SCHEDULE_DAY = 0;
    public static final int SCHEDULE_NIGHT = 1;
    public static final int SCHEDULE_ALL = 2;
    public static final int SCHEDULE_CLOSED = 3;

    public static final int DAY_START = 1000;    // 日出
    public static final int DAY_END = 12000;     // 日落（白天休息时间）
    public static final int NIGHT_END = 23000;   // 日出前（黑天休息时间）

    /** 水平扫描半径常量（V4.1 PerformanceConfig.scanRangeH 默认值 16；键面随 0.4 配置族退役，shortcut: 若真机出现大店布局需求再议配置键）。 */
    public static final int SCAN_RANGE_H = 16;
    /** 垂直扫描半径常量（V4.1 PerformanceConfig.scanRangeV 默认值 16）。 */
    public static final int SCAN_RANGE_V = 16;

    private boolean hasBoundMachine = false;
    @Nullable
    private BlockPos boundMachinePos = null;

    // 自动化开关配置（默认全部开启）
    private boolean autoEnabled = true;
    private boolean autoDelivery = true;
    private boolean autoPackaging = true;
    private boolean autoPreCooking = true;
    private boolean autoCollect = true;
    private boolean autoWash = true;

    // 自动接单配置（T3 案 X 默认翻转 false→true——保现有效默认：接单此前经 autoCooking=true
    // 默认开，现经 autoAccept=true 同效；老档显式 AutoAccept=false 修后获兑现=诚实化，
    // 老档 AutoCooking 键失忆无害 load 不再读——判断书 §3.3 申报面）
    private boolean autoAccept = true;

    // 恢复面差集三字段（默认值=0.3.x 原样：全天/铃声开/洗碗下限 3）
    private int minPlatesToWash = 3;
    private int workSchedule = SCHEDULE_ALL;
    private boolean bellEnabled = true;

    // 全局备菜阈值（055h D-新⑤⑥——消费面=RestockCardBridge.precookAudit 圈末巡检；缺省 0=
    // 不备菜，旧档缺键=readBoundedInt 缺省臂同值零 WARN=旧档 0 值护栏语义）
    private int stockThreshold = DEFAULT_STOCK_THRESHOLD;

    // 时段机 tick 相关（0.3.x 原样：100t 检查门+时段切换沿+营业态去重）
    private long lastCheckTick = 0;
    private int lastDayPhase = -1; // 上一次的时间段：0=白天, 1=黑夜, -1=未初始化
    // T1 初值诚实化（F-9220）：null=未知（载入/绑机后未确认机器态）——boolean 初值 true 是编的、
    // 假装知道机器在哪态，「机器实为 inactive+重启后首个『开』指令」被防抖短路吞掉；三态化=
    // 现有字段最小语义修正（判据面见 safeSetMachineActive/tick 落位臂注）
    private Boolean lastMachineActive = null;

    // 反射缓存（JVM 单次——RuntimeState 类注豁免清单登记面；activeField 缺席=营业态驱动
    // 停用 WARN 一次，0.3.x「只试一次不重复尝试」语义保持）
    private static java.lang.reflect.Field activeField = null;
    private static boolean reflectionInitialized = false;

    public ScheduleBoardBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SCHEDULE_BOARD.get(), pos, state);
    }

    public boolean hasBoundMachine() {
        return this.hasBoundMachine;
    }

    @Nullable
    public BlockPos getBoundMachinePos() {
        return this.boundMachinePos;
    }

    public void bindMachine(BlockPos machinePos) {
        this.boundMachinePos = machinePos;
        this.hasBoundMachine = true;
        this.setChanged();
        // T1（F-9220）：绑机即落位（「先歇业后绑机」绑机即收档）——守卫形态=setWorkSchedule
        // 既有同款；客户端 BE 无时段机驱动（checkAndUpdateMachineState 自带服务端闸）
        if (this.level != null && !this.level.isClientSide) {
            checkAndUpdateMachineState(true);
        }
    }

    public boolean tryBindNearestMachine(Level level) {
        if (this.hasBoundMachine) return true;
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            // 唯一调用点=ScheduleBoardBlock.use 服务端右键臂（grep 实证），非服务端臂不可达（F-218 注记同源）
            return false;
        }
        // F-9162 chunk 级单遍扫（仓内既有形态=findNearbyStation 区块级遍历）：对与本方相距
        // ±2×SCAN_RANGE 立方相交的已加载 chunk（getChunkNow 不强制加载）遍历 BE 表一遍，
        // 同遍收集 ①本方 ±16 内打单机候选集 ②他表占用集；先全扫后过滤取最近候选∉占用集
        // 绑定（与旧语义等价）。等价前提（码面可验）：绑定只经本方法发生→候选机的一切可能
        // 占用表距本方 ≤SCAN_RANGE_H+SCAN_RANGE_V=32，±2×SCAN_RANGE 收集面完备；复杂度由
        // 候选机数×33³ 次 getBlockEntity 降到约 5×5 chunk 的 BE 表遍历。
        java.util.List<BlockPos> candidates = new java.util.ArrayList<>();
        java.util.Set<BlockPos> boundSet = new java.util.HashSet<>();
        int reach = 2 * SCAN_RANGE_H;
        int reachV = 2 * SCAN_RANGE_V;
        int minCX = (this.worldPosition.getX() - reach) >> 4;
        int maxCX = (this.worldPosition.getX() + reach) >> 4;
        int minCZ = (this.worldPosition.getZ() - reach) >> 4;
        int maxCZ = (this.worldPosition.getZ() + reach) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue; // 未加载，跳过（与旧逐坐标扫在未加载区取不到 BE 一致）
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    int dx = Math.abs(p.getX() - this.worldPosition.getX());
                    int dy = Math.abs(p.getY() - this.worldPosition.getY());
                    int dz = Math.abs(p.getZ() - this.worldPosition.getZ());
                    if (dx > reach || dz > reach || dy > reachV) continue;
                    if (be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity) { // F-471：instanceof 稳定契约
                        if (dx <= SCAN_RANGE_H && dy <= SCAN_RANGE_V && dz <= SCAN_RANGE_H) {
                            candidates.add(p.immutable());
                        }
                    } else if (be instanceof ScheduleBoardBlockEntity otherBoard && otherBoard != this
                            && otherBoard.hasBoundMachine() && otherBoard.getBoundMachinePos() != null) {
                        boundSet.add(otherBoard.getBoundMachinePos());
                    }
                }
            }
        }
        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (BlockPos pos : candidates) {
            if (boundSet.contains(pos)) {
                continue; // 已被其他排班表绑定（占用集同遍收集，过滤在收集完成后=与旧语义等价）
            }
            double dist = pos.distSqr(this.worldPosition);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = pos;
            }
        }
        if (nearest != null) {
            this.bindMachine(nearest);
            return true;
        }
        return false;
    }

    // Getters and setters
    public boolean isAutoEnabled() { return autoEnabled; }
    public void setAutoEnabled(boolean v) { this.autoEnabled = v; syncToClient(); }

    public boolean isAutoDelivery() { return autoDelivery; }
    public void setAutoDelivery(boolean v) { this.autoDelivery = v; syncToClient(); }

    public boolean isAutoPackaging() { return autoPackaging; }
    public void setAutoPackaging(boolean v) { this.autoPackaging = v; syncToClient(); }

    public boolean isAutoPreCooking() { return autoPreCooking; }
    public void setAutoPreCooking(boolean v) { this.autoPreCooking = v; syncToClient(); }

    public boolean isAutoCollect() { return autoCollect; }
    public void setAutoCollect(boolean v) { this.autoCollect = v; syncToClient(); }

    public boolean isAutoWash() { return autoWash; }
    public void setAutoWash(boolean v) { this.autoWash = v; syncToClient(); }

    public boolean isAutoAccept() { return autoAccept; }
    public void setAutoAccept(boolean v) { this.autoAccept = v; syncToClient(); }

    // 恢复面差集三字段 getter/setter（钳位与切换即设语义=0.3.x 原样）
    public int getMinPlatesToWash() { return minPlatesToWash; }
    public void setMinPlatesToWash(int v) { this.minPlatesToWash = clampMinPlates(v); syncToClient(); }

    public int getStockThreshold() { return stockThreshold; }

    /**
     * 备菜阈值写口（TYPE_STOCK_THRESHOLD 唯一写面——055h 直迁 Neo ShopRules.setStockThreshold
     * 形态）：值域 {@link #STOCK_THRESHOLD_FLOOR}~{@link #STOCK_THRESHOLD_CEIL} 外拒写并 WARN
     * 返回 false（值域单源校验禁静默裁剪装正常——Neo 同口径；与 minPlates clamp 家族有意分歧=
     * 新面直迁旧面不动，宿主差申报）。拒写=零状态变更不 syncToClient（GUI 数字保持旧值=真值——
     * Neo 注释同语义）；写成功=置值+syncToClient（BE 全 tag 同步通道回推客户端）。
     */
    public boolean setStockThreshold(int v) {
        if (v < STOCK_THRESHOLD_FLOOR || v > STOCK_THRESHOLD_CEIL) {
            LOGGER.warn("[mrb] 备菜阈值值域外拒写（{}~{}）：v={} board={}",
                    STOCK_THRESHOLD_FLOOR, STOCK_THRESHOLD_CEIL, v, this.worldPosition.toShortString());
            return false;
        }
        this.stockThreshold = v;
        syncToClient();
        return true;
    }

    public int getWorkSchedule() { return workSchedule; }
    public void setWorkSchedule(int v) {
        this.workSchedule = clampWorkSchedule(v);
        syncToClient();
        // 切换模式时立即检查并调整营业状态（force 臂——0.3.x 原样）
        if (this.level != null && !this.level.isClientSide) {
            checkAndUpdateMachineState(true);
        }
    }

    /** 读档/设值共用钳位单源（R18——两消费面 set+load 共用禁复制表达式；F-9214 T5）。 */
    private static int clampMinPlates(int v) { return Math.max(1, Math.min(10, v)); }

    /** 读档/设值共用钳位单源（R18——营业时间 0..3；F-9214 T5）。 */
    private static int clampWorkSchedule(int v) { return Math.max(0, Math.min(3, v)); }

    public void cycleWorkSchedule() {
        this.workSchedule = (this.workSchedule + 1) % 4;
        syncToClient();
        if (this.level != null && !this.level.isClientSide) {
            checkAndUpdateMachineState(true);
        }
    }

    public boolean isBellEnabled() { return bellEnabled; }
    public void setBellEnabled(boolean v) { this.bellEnabled = v; syncToClient(); }

    // 获取营业时间显示名称（0.3.x 原样硬编码——GUI 呈现消费）
    public String getScheduleName() {
        return switch (this.workSchedule) {
            case SCHEDULE_DAY -> "白天";
            case SCHEDULE_NIGHT -> "黑天";
            case SCHEDULE_ALL -> "全天";
            case SCHEDULE_CLOSED -> "歇业";
            default -> "全天";
        };
    }

    // 检查当前是否在工作时间内（0.3.x 原样）
    public boolean isInWorkTime(int dayTime) {
        int time = dayTime % 24000;
        boolean isDay = time >= DAY_START && time < DAY_END;
        return switch (this.workSchedule) {
            case SCHEDULE_DAY -> isDay;
            case SCHEDULE_NIGHT -> !isDay;
            case SCHEDULE_ALL -> true;
            case SCHEDULE_CLOSED -> false;
            default -> true;
        };
    }

    // 获取当前时间段：0=白天, 1=黑夜（0.3.x 原样）
    private int getDayPhase(int dayTime) {
        int time = dayTime % 24000;
        return (time >= DAY_START && time < DAY_END) ? 0 : 1;
    }

    // 安全设置打单机状态，额外包裹异常保护，避免任何异常扩散（0.3.x 原样+WARN 观测——
    // 本仓「错误必须响」纪律：不扩散语义保持，禁完全静默）
    private void safeSetMachineActive(boolean active) {
        try {
            // T1（F-9220）：null=未知不短路；已知且同态才跳过。防抖值只在确认落位后写回
            // （落位失败=保持原值下拍重试——失败信号对称收口 R26）
            if (lastMachineActive != null && active == lastMachineActive) return;
            if (setMachineActive(active)) {
                lastMachineActive = active;
            }
        } catch (Exception e) {
            LOGGER.warn("[mrb] 排班表时段机安全臂异常（不扩散，本拍跳过）: board={} err={}",
                    this.worldPosition.toShortString(), e.toString());
        }
    }

    // 检查并更新打单机营业状态（0.3.x 原样全新时间段比较方案；T-P3 铃声腿接线=时段切换
    // 沿进入休息段响铃〔0.3.12.3 同形〕，bellEnabled 闸）
    // 全天模式：切换时设置为营业，平时不干预
    // 歇业模式：切换时设置为停业，平时不干预
    // 白天/黑天模式：只在时间段切换时（日出/日落）设置一次
    private void checkAndUpdateMachineState(boolean force) {
        if (this.level == null || this.level.isClientSide) return;
        if (!this.hasBoundMachine || this.boundMachinePos == null) return;

        // 全天模式：切换时设置为营业，平时不干预
        if (this.workSchedule == SCHEDULE_ALL) {
            if (force) {
                safeSetMachineActive(true);
            }
            lastDayPhase = -1; // 重置时间段缓存
            return;
        }

        // 歇业模式：切换时设置为停业，平时不干预
        if (this.workSchedule == SCHEDULE_CLOSED) {
            if (force) {
                safeSetMachineActive(false);
            }
            lastDayPhase = -1;
            return;
        }

        // 白天/黑天模式：使用时间段比较检测时间节点
        int dayTime = (int)(this.level.getDayTime() % 24000);
        int currentPhase = getDayPhase(dayTime);

        if (force) {
            // 切换模式时立即设置一次
            boolean inWorkTime = isInWorkTime(dayTime);
            safeSetMachineActive(inWorkTime);
        } else if (lastDayPhase >= 0 && lastDayPhase != currentPhase) {
            // 时间段发生变化（跨过了日出或日落），才设置打单机状态
            boolean inWorkTime = isInWorkTime(dayTime);
            safeSetMachineActive(inWorkTime);
            // T-P3 closing_bell（铃声腿缓建挂账清偿——0.3.12.3 :314 同形：进入休息段响铃，
            // bellEnabled 闸；服务端 BE 持方播=SoundSource.BLOCKS 0.8f/1.0f 0.3.x 同值）
            if (!inWorkTime) {
                playBellSound();
            }
        }

        lastDayPhase = currentPhase;
    }

    /**
     * 下班铃播放（T-P3——0.3.12.3 :361-364 同形直迁；消费点=时段切换沿进入休息段臂，
     * bellEnabled=false 零响）。
     */
    private void playBellSound() {
        if (!this.bellEnabled) return;
        if (this.level == null || this.level.isClientSide) return;
        this.level.playSound(null, this.worldPosition,
                com.icewolf.maidrestaurant.business.adapter.registry.ModSounds.CLOSING_BELL.get(),
                net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1.0f);
    }

    // 初始化反射（0.3.x 原样+换形=反射取类走 .class 直引——OTC mandatory 编译期依赖，
    // 类名漂移编译即红，0.3.x 字符串取类不走；「只试一次」语义保持）
    private void initReflection() {
        if (reflectionInitialized) return;
        try {
            activeField = cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity.class
                    .getDeclaredField("active");
            activeField.setAccessible(true);
        } catch (Exception e) {
            LOGGER.warn("[mrb] 排班表反射面初始化失败（OTC active 字段漂移信号——时段机营业态驱动停用）: {}",
                    e.toString());
        } finally {
            reflectionInitialized = true; // 标记为已尝试，避免重复尝试（0.3.x 原样）
        }
    }

    // 设置打单机营业状态（0.3.x 原样+WARN 观测——反射失败禁完全静默；不扩散语义保持）
    // T1（F-9220）：返回 boolean=落位结果信号（写入成功或机器已在该态=true；机器缺/
    // 反射未就绪/异常=false）——防抖值只在 true 后写回（safeSet 消费），失败对称可见
    private boolean setMachineActive(boolean active) {
        if (!this.hasBoundMachine || this.boundMachinePos == null) return false;
        if (this.level == null || this.level.isClientSide) return false;

        // F-7977 纯查询禁促载闸（Packet :100 先例同款）：未载 chunk 的 getBlockEntity 同步促载
        // （R2 验真 javap 坐实）——未载=机器后载暂态，落位臂 100t 重试自愈，不响不促载
        if (!this.level.isLoaded(this.boundMachinePos)) {
            return false;
        }
        BlockEntity be = this.level.getBlockEntity(this.boundMachinePos);
        if (be == null) {
            return false;
        }
        // F-471 instanceof 稳定契约（:195 先例同款）：异型 BE 占位=反射 getBoolean 必抛，旧码
        // 落异常臂裸 WARN×100t 重试=12 条/分/板风暴（R2-fix F-9232）——判型闸 fast-fail（保持
        // 重试自愈「机器后载」），观测走 shouldLog 节流 WARN（错误必须响，禁全静默）
        if (!(be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity)) {
            if (RuntimeState.get().shouldLog(this.level.dimension().location() + "|scheduleBoard|"
                    + this.worldPosition.asLong() + "|machine-be-mismatch",
                    this.level.getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 排班表绑定机址被非打单机方块占位（落位持续失败，拆绑重绑或移除占位）: board={}",
                        this.worldPosition.toShortString());
            }
            return false;
        }

        initReflection();
        if (activeField == null) return false;

        try {
            boolean current = activeField.getBoolean(be);
            if (current != active) {
                activeField.setBoolean(be, active);
                be.setChanged();
                // 同步到客户端（BE data 面——打单机 GUI 营业态呈现，0.3.x 原样）
                this.level.sendBlockUpdated(this.boundMachinePos, be.getBlockState(), be.getBlockState(), 3);
            }
            return true;
        } catch (Exception e) {
            // 判型闸后此臂只剩「类型对但反射奇态」低频兜底面——同键族节流=防御深度
            // （键尾 cause=|machine-active-reflect，间隔 1200L 与判型闸一致）
            if (RuntimeState.get().shouldLog(this.level.dimension().location() + "|scheduleBoard|"
                    + this.worldPosition.asLong() + "|machine-active-reflect",
                    this.level.getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 排班表设置打单机营业态失败（反射面，本拍跳过）: machine={} err={}",
                        this.boundMachinePos.toShortString(), e.toString());
            }
            return false;
        }
    }

    // tick方法（0.3.x 原样：100t 检查门——日出/日落检测不需要秒级精度；ALL/未绑机完全不
    // 干预早退；最外层保护不扩散+WARN 观测）
    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T blockEntity) {
        if (!(blockEntity instanceof ScheduleBoardBlockEntity board)) return;
        if (level.isClientSide) return;

        try {
            long gameTime = level.getGameTime();
            // 每100tick（5秒）检查一次，日出/日落检测不需要秒级精度
            if (gameTime - board.lastCheckTick < 100) return;
            board.lastCheckTick = gameTime;

            // T1 落位臂（F-9220）：状态未确认（null）且有绑定机→force 使然一次——重启后
            // 持久化档位应用到机器的唯一路径（load/bindMachine 只恢复数据不触发使然的
            // 半边由 bindMachine 直调补齐）；置于 ALL 早退之前=ALL 档首拍也落位；落定
            // （非 null）后自然停用，常态零开销；机器缺席=落位失败保持 null，100t 一次
            // 重试成本有界（判断书 §3.1 成本口径）
            if (board.lastMachineActive == null && board.hasBoundMachine) {
                board.checkAndUpdateMachineState(true);
            }

            // 全天模式或未绑定打单机时，完全不干预，直接返回
            if (board.workSchedule == SCHEDULE_ALL || !board.hasBoundMachine) {
                return;
            }

            // 检查并更新营业状态
            board.checkAndUpdateMachineState(false);
        } catch (Exception e) {
            // 最外层保护：任何异常都不扩散，避免影响女仆AI或其他模组（WARN 观测=响面）
            LOGGER.warn("[mrb] 排班表时段机 tick 异常（本拍跳过，不扩散）: board={} err={}",
                    pos.toShortString(), e.toString());
        }
    }

    // ========== 分线闸家族（0.3.x MaidUtils.isScheduleBoardEnabled 语义原样——唯一单源 R18） ==========

    public static final int SCHED_AUTO_ENABLED = 0;
    public static final int SCHED_AUTO_DELIVERY = 1;
    public static final int SCHED_AUTO_PACKAGING = 2;
    // T3 案 X：SCHED_AUTO_COOKING(3) 整链退役（接单闸换 SCHED_AUTO_ACCEPT——fork 机器自烹饪
    // 无独立可闸面，COOKING 名下挂接单=一行为双开关二义根源，删除优于新增；显式 int 常量
    // 删除留数值洞=余下 case 按字面各自独立，判断书 §3.3 口径）
    public static final int SCHED_AUTO_PRE_COOKING = 4;
    public static final int SCHED_AUTO_COLLECT = 5;
    public static final int SCHED_AUTO_WASH = 6;
    public static final int SCHED_AUTO_ACCEPT = 7;

    /**
     * 机位锚找板：16 格内绑定了该打单机的排班表——只返回绑定当前机的板（0.3.x 语义原样：
     * 一机一板，避免一个排班表影响多个打单机）。V5 换形=chunk 单遍扫（F-9162 同款，禁
     * 33³ 逐点扫复刻——F-9159 反面先例）：遍历与机位 ±2×SCAN_RANGE 立方相交的已加载
     * chunk（getChunkNow 不强制加载）BE 表，绑定匹配即返。等价前提（码面可验）：绑定只经
     * tryBindNearestMachine 发生→一切可能匹配板距机 ≤SCAN_RANGE_H/V，chunk 收集面完备
     * （板表全 Y 遍历 ⊇ 0.3.x ±8 垂直窗——匹配判定按 boundMachinePos 等值，非距离窗）。
     */
    @Nullable
    public static ScheduleBoardBlockEntity getNearbyScheduleBoard(ServerLevel level, BlockPos machinePos) {
        if (level == null || machinePos == null) return null;
        int reach = 2 * SCAN_RANGE_H;
        int minCX = (machinePos.getX() - reach) >> 4;
        int maxCX = (machinePos.getX() + reach) >> 4;
        int minCZ = (machinePos.getZ() - reach) >> 4;
        int maxCZ = (machinePos.getZ() + reach) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue; // 未加载，跳过（与旧逐坐标扫在未加载区取不到 BE 一致）
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof ScheduleBoardBlockEntity board)) {
                        continue;
                    }
                    // 只返回绑定了当前打单机的排班表（0.3.x 原样）
                    if (board.hasBoundMachine() && machinePos.equals(board.getBoundMachinePos())) {
                        return board;
                    }
                }
            }
        }
        return null;
    }

    /**
     * 检查打单机附近的排班表中指定配置是否启用（0.3.x 原样）：没有排班表=默认 true
     * （全部启用）；总开关关闭=false 全禁；per-type 按开关。消费点=接单/装盘/预制巡检/
     * 铃单改道/洗碗/收盘六线（全部已落位——装盘=R2-fix F-9230，洗碗/收盘=WP12）。
     */
    public static boolean isScheduleBoardEnabled(ServerLevel level, BlockPos machinePos, int configType) {
        ScheduleBoardBlockEntity board = getNearbyScheduleBoard(level, machinePos);
        if (board == null) return true; // 没有排班表，默认全部启用（0.3.x 原样）
        if (!board.isAutoEnabled()) return false; // 总开关关闭，全部禁用
        return switch (configType) {
            case SCHED_AUTO_DELIVERY -> board.isAutoDelivery();
            case SCHED_AUTO_PACKAGING -> board.isAutoPackaging();
            case SCHED_AUTO_PRE_COOKING -> board.isAutoPreCooking();
            case SCHED_AUTO_COLLECT -> board.isAutoCollect();
            case SCHED_AUTO_WASH -> board.isAutoWash();
            case SCHED_AUTO_ACCEPT -> board.isAutoAccept();
            default -> true;
        };
    }

    /**
     * 洗碗下限读点（分线闸家族补成员——WP12-T3 消费点落位；家族形态同
     * isScheduleBoardEnabled「无板=默认」口径：无板=缺省 3〔字段初始化缺省值
     * minPlatesToWash=3 同值，load 臂 intOr 默认 3 同源——0.3.x 原样〕）。
     * 消费点=WaiterDishwashTask 投相触发闸（背包脏盘≥下限才投，D③ 数据面）。
     */
    public static int minPlatesToWashOf(ServerLevel level, BlockPos machinePos) {
        ScheduleBoardBlockEntity board = getNearbyScheduleBoard(level, machinePos);
        return board == null ? 3 : board.getMinPlatesToWash();
    }

    /**
     * 全局备菜阈值读点（055h 备菜阈值批 D-新⑥——分线闸家族补成员，家族形态同
     * minPlatesToWashOf「无板=缺省」口径：无板=缺省 0〔字段初始化缺省同值——不备菜=装 mod
     * 前行为连续〕）。消费点=RestockCardBridge.precookAudit（①盘点核销判据/②产单双闸/
     * 产卡数量——宿主差申报：Neo 读点=machine.getData(SHOP_RULES).stockThreshold() 附件面）。
     */
    public static int stockThresholdOf(ServerLevel level, BlockPos machinePos) {
        ScheduleBoardBlockEntity board = getNearbyScheduleBoard(level, machinePos);
        return board == null ? DEFAULT_STOCK_THRESHOLD : board.getStockThreshold();
    }

    /**
     * 单键围栏读法单源（055h 直迁 Neo ShopRules.readBoundedInt 同名同形——键缺=缺省零 WARN；
     * 错型=WARN 回落缺省；值域外=WARN 回落缺省，禁钳位装正常——R18 禁同构围栏复制扩散）。
     * 本批消费面=stockThreshold 读档（minPlates/workSchedule 既有 clamp 家族不动=禁顺手扩批，
     * 两代围栏并存=宿主差申报）。
     */
    private static int readBoundedInt(CompoundTag tag, String key, int def,
                                      int floor, int ceil, String label) {
        if (!tag.contains(key)) {
            return def;
        }
        if (!tag.contains(key, Tag.TAG_INT)) {
            LOGGER.warn("[mrb] {}存档错型（需 TAG_INT），回落缺省 {}: raw={}", label, def, tag.get(key));
            return def;
        }
        int v = tag.getInt(key);
        if (v < floor || v > ceil) {
            LOGGER.warn("[mrb] {}存档值域外（{}~{}），回落缺省 {}: raw={}", label, floor, ceil, def, v);
            return def;
        }
        return v;
    }

    /** GUI 菜单供给（0.3.x 原样——Block use 开屏腿消费；排班编辑 GUI 三件之一）。 */
    public MenuProvider getMenuProvider() {
        return new MenuProvider() {
            public Component getDisplayName() {
                return Component.literal("排班表");
            }

            @Nullable
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                return new ScheduleBoardMenu(id, inventory, ScheduleBoardBlockEntity.this);
            }
        };
    }

    // 同步配置到客户端（BE data 同步——探测模组/编辑 GUI 消费）
    private void syncToClient() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public void load(CompoundTag tag) {
        super.load(tag);
        // T2（F-9221）：布尔族围栏=家族第三成员 boolOr——非数值型坏档 ERROR 留痕按默认计
        // （数值型错型照 vanilla 宽容接受，仅拦非数值型；九点同族改布=同方法判型纪律对称化）
        this.hasBoundMachine = ShopLedger.boolOr(tag, TAG_HAS_MACHINE, false, "scheduleBoard.hasBoundMachine");
        if (this.hasBoundMachine) {
            // F-9160 判型闸：绑机坐标三键缺一/错型→WARN+拒绝绑定（原裸 getInt 缺键=绑 (0,0,0) 幽灵绑定面）
            if (tag.contains(TAG_MACHINE_X, Tag.TAG_INT) && tag.contains(TAG_MACHINE_Y, Tag.TAG_INT)
                    && tag.contains(TAG_MACHINE_Z, Tag.TAG_INT)) {
                this.boundMachinePos = new BlockPos(tag.getInt(TAG_MACHINE_X), tag.getInt(TAG_MACHINE_Y), tag.getInt(TAG_MACHINE_Z));
            } else {
                LOGGER.warn("[mrb] 排班表绑定坐标缺失或类型不符，绑定已拒绝（原幽灵绑定 (0,0,0) 面清除）");
                this.hasBoundMachine = false;
                this.boundMachinePos = null;
            }
        }
        this.autoEnabled = ShopLedger.boolOr(tag, TAG_AUTO_ENABLED, true, "scheduleBoard.autoEnabled");
        this.autoDelivery = ShopLedger.boolOr(tag, TAG_AUTO_DELIVERY, true, "scheduleBoard.autoDelivery");
        this.autoPackaging = ShopLedger.boolOr(tag, TAG_AUTO_PACKAGING, true, "scheduleBoard.autoPackaging");
        this.autoPreCooking = ShopLedger.boolOr(tag, TAG_AUTO_PRE_COOKING, true, "scheduleBoard.autoPreCooking");
        this.autoCollect = ShopLedger.boolOr(tag, TAG_AUTO_COLLECT, true, "scheduleBoard.autoCollect");
        this.autoWash = ShopLedger.boolOr(tag, TAG_AUTO_WASH, true, "scheduleBoard.autoWash");
        this.autoAccept = ShopLedger.boolOr(tag, TAG_AUTO_ACCEPT, true, "scheduleBoard.autoAccept");
        // 恢复面差集三字段（缺键回默认=0.3.x 原样——老档 WP7 数据面升版兼容）；读档复用
        // setter 钳位单源（R18）+越界 WARN（F-7990 响面——坏档不装正常）。行为差申报：
        // minPlates <1 旧码回 3→修后钳 1（与 setter 围栏一致）；workSchedule 越界旧码透传
        // →修后钳 0..3（isInWorkTime default→true 恒营业漂移面清除）；区间内旧档原样零扰
        int rawMinPlates = ShopLedger.intOr(tag, TAG_MIN_PLATES_TO_WASH, 3, "scheduleBoard.minPlatesToWash");
        this.minPlatesToWash = clampMinPlates(rawMinPlates);
        if (rawMinPlates != this.minPlatesToWash) {
            LOGGER.warn("[mrb] 排班表读档洗碗下限越界（{}→钳 1..10，与 setter 围栏对齐）: board={}",
                    rawMinPlates, this.worldPosition.toShortString());
        }
        int rawWorkSchedule = ShopLedger.intOr(tag, TAG_WORK_SCHEDULE, SCHEDULE_ALL, "scheduleBoard.workSchedule");
        this.workSchedule = clampWorkSchedule(rawWorkSchedule);
        if (rawWorkSchedule != this.workSchedule) {
            LOGGER.warn("[mrb] 排班表读档营业时间越界（{}→钳 0..3，坏档恒营业漂移面清除）: board={}",
                    rawWorkSchedule, this.worldPosition.toShortString());
        }
        this.bellEnabled = ShopLedger.boolOr(tag, TAG_BELL_ENABLED, true, "scheduleBoard.bellEnabled");
        // 备菜阈值读档（055h——readBoundedInt 单源围栏；旧档缺键=0 零 WARN=旧档 0 值护栏语义
        // 〔阈值关=合法关态，坏值 WARN 回落缺省〕）
        this.stockThreshold = readBoundedInt(tag, TAG_STOCK_THRESHOLD, DEFAULT_STOCK_THRESHOLD,
                STOCK_THRESHOLD_FLOOR, STOCK_THRESHOLD_CEIL, "备菜阈值");
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean(TAG_HAS_MACHINE, this.hasBoundMachine);
        if (this.hasBoundMachine && this.boundMachinePos != null) {
            tag.putInt(TAG_MACHINE_X, this.boundMachinePos.getX());
            tag.putInt(TAG_MACHINE_Y, this.boundMachinePos.getY());
            tag.putInt(TAG_MACHINE_Z, this.boundMachinePos.getZ());
        }
        tag.putBoolean(TAG_AUTO_ENABLED, this.autoEnabled);
        tag.putBoolean(TAG_AUTO_DELIVERY, this.autoDelivery);
        tag.putBoolean(TAG_AUTO_PACKAGING, this.autoPackaging);
        tag.putBoolean(TAG_AUTO_PRE_COOKING, this.autoPreCooking);
        tag.putBoolean(TAG_AUTO_COLLECT, this.autoCollect);
        tag.putBoolean(TAG_AUTO_WASH, this.autoWash);
        tag.putBoolean(TAG_AUTO_ACCEPT, this.autoAccept);
        tag.putInt(TAG_MIN_PLATES_TO_WASH, this.minPlatesToWash);
        tag.putInt(TAG_WORK_SCHEDULE, this.workSchedule);
        tag.putBoolean(TAG_BELL_ENABLED, this.bellEnabled);
        tag.putInt(TAG_STOCK_THRESHOLD, this.stockThreshold);
    }

    // ========== 客户端同步方法 ==========
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        this.saveAdditional(tag);
        return tag;
    }
}
