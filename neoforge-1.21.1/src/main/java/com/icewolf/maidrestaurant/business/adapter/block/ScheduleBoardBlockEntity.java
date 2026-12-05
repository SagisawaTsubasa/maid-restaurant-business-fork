package com.icewolf.maidrestaurant.business.adapter.block;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.menu.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes;
import com.icewolf.maidrestaurant.business.adapter.registry.ModSounds;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import java.lang.reflect.Field;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表方块实体（V5-WP10 主题④排班表恢复——0.3.x fork 版排班表 UI+时段排班功能原样抽回，
 * 用户裁 2026-12-02「排班表我没说要退役，按老版本的 UI 和功能抽回来」；Forge 线 WP7 裁除的
 * 时段机本批恢复，修法单源=双线同批抽回）。合并不变面=V5 开关组+绑机（chunk 级单遍扫
 * T6/F-9162+绑机坐标 TAG_INT 三连精确判型 T4/F-9160）。
 *
 * <p>抽回面（0.3.0 26eaf57 同名类逐段保形）：①时段机=TAG_WORK_SCHEDULE 四态（0=白天/1=黑天/
 * 2=全天/3=歇业）+DAY_START/DAY_END 时间节点+isInWorkTime/getDayPhase/checkAndUpdateMachineState
 * （100t 检查+跨日出/日落相位切换才设态+切换到休息时间响下班铃 playBellSound=closing_bell
 * 仙女铃铛）；②反射单点=setMachineActive 经 {@link Field} 直写 OTC 打单机 active 私有字段
 * （OrderMachineBlockEntity :73 private boolean active，1.3.6 反编译零公开 setter 实证——
 * 未公开接口集中一处反射探本类单点，失败节流 WARN 禁静默〔0.3.0 静默 catch 家规升级=错误必须响〕）；
 * ③NBT=WorkSchedule 精确 TAG_INT（缺键=静默缺省 SCHEDULE_ALL〔新板缺键合法，与 readBooleanFlag 缺键同口径〕；错型=WARN+缺省——T4/F-9160 家规同构）
 * +布尔开关族=readBooleanFlag 单源判型（T1/F-9354：缺键静默取字段默认、数值型错型经 getByte
 * 数值族通道正确往返不告警、非数值型错型 WARN+回落字段默认——contains-getBoolean 错型静默
 * 读 0 面消解）；④GUI 供给=getMenuProvider（vanilla MenuProvider，
 * adapter 不 import 门面屏幕类=处置账 #4 形态，Menu 落 adapter/menu 同层）。</p>
 *
 * <p>0.3.0 裁形（V5 语义裁除面不回）：①激活缓存与激活通知两腿（V4.1-WP7 裁除的两类——
 * bindMachine/setAutoEnabled/setRemoved/onLoad 四处的 activate/deactivate/notify 调用面消失；
 * 时段机直接反射写打单机 active=功能语义本身）；②minPlatesToWash
 * 两阈值不抽（载体=打单机附件，V5 裁定 2026-11-10 R3#10，GUI 呈现归编辑视图批）；③
 * cycleWorkSchedule 死码裁除（0.3.0 GUI 自算 newVal 不经此法）；④绑机腿保持 V5 chunk 级
 * 单遍扫（不回 0.3.0 全扫）。</p>
 *
 * <p>0.3.0 静默 catch 两处升级=错误必须响（家规）：safeSetMachineActive/setMachineActive
 * 异常=直接 WARN（每次实际调用失败即响）；BE 缺位/反射字段空两条跳过臂=RuntimeState
 * 1200t 节流〔T1b〕（幂等由 setMachineActive 内部按实际 active 判等提供——lastMachineActive
 * 防抖态已删〔R1-fix T4/F-9216：默认 true 不播种不持久化=重启吞 true 向 force 写病灶除根〕；
 * 切档/绑机/载入首拍按 schedule 校正——落位（已载）才应用，未载不定闩下拍重试〔R3-fix/
 * F-9234〕；平时不干预〔R2-fix T-C/F-9230〕；外部改动在下次 force 或跨相位时才回收）。
 * 静态反射缓存=reflectionInitialized/
 * activeField 两枚（0.3.0 原样，进程级一次性探针非跨存档状态=RuntimeState 治理面外，同
 * OtcFaces fridgeUpper/fridgeLower 先例）。</p>
 */
public class ScheduleBoardBlockEntity extends BlockEntity {
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoard");

    public static final String TAG_MACHINE_X = "BoundMachineX";
    public static final String TAG_MACHINE_Y = "BoundMachineY";
    public static final String TAG_MACHINE_Z = "BoundMachineZ";
    public static final String TAG_HAS_MACHINE = "HasBoundMachine";

    // 自动化开关组（排班开关组存排班表 BE——wiki 0.5.8；消费面=行为线接线批/编辑视图=ScheduleBoardScreen——WP10 已恢复，经 Menu 读写）
    public static final String TAG_AUTO_ENABLED = "AutoEnabled";
    public static final String TAG_AUTO_DELIVERY = "AutoDelivery";
    public static final String TAG_AUTO_PACKAGING = "AutoPackaging";
    public static final String TAG_AUTO_COOKING = "AutoCooking";
    public static final String TAG_AUTO_PRE_COOKING = "AutoPreCooking";
    public static final String TAG_AUTO_COLLECT = "AutoCollect";
    public static final String TAG_AUTO_WASH = "AutoWash";
    public static final String TAG_AUTO_ACCEPT = "AutoAccept";

    // ===== WP10 时段排班抽回面（0.3.0 原样键面/常量）=====
    /** 时段排班 NBT 键（0.3.0 原样）。 */
    public static final String TAG_WORK_SCHEDULE = "WorkSchedule";
    /** 下班铃开关 NBT 键（0.3.0 原样）。 */
    public static final String TAG_BELL_ENABLED = "BellEnabled";

    /** 时段四态：白天（0.3.0 原样常量）。 */
    public static final int SCHEDULE_DAY = 0;
    /** 时段四态：黑天。 */
    public static final int SCHEDULE_NIGHT = 1;
    /** 时段四态：全天。 */
    public static final int SCHEDULE_ALL = 2;
    /** 时段四态：歇业。 */
    public static final int SCHEDULE_CLOSED = 3;

    /** 时间节点：日出（Minecraft dayTime，0.3.0 原样）。 */
    public static final int DAY_START = 1000;
    /** 时间节点：日落（0.3.0 原样）。 */
    public static final int DAY_END = 12000;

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
    private boolean autoCooking = true;
    private boolean autoPreCooking = true;
    private boolean autoCollect = true;
    private boolean autoWash = true;

    // 自动接单配置（默认关闭，需要玩家手动开启；无板时本闸按默认关判——T4/F-9245，:300 源头特判臂）
    private boolean autoAccept = false;

    // ===== WP10 时段排班抽回面字段（0.3.0 原样）=====
    /** 营业时间配置（默认全天）。 */
    private int workSchedule = SCHEDULE_ALL;
    /** 下班铃开关（默认开）。 */
    private boolean bellEnabled = true;
    /** 上一次的时间段：0=白天, 1=黑夜, -1=未初始化（tick 状态——BE 实例字段随存档往返外=瞬态防抖，0.3.0 原样；ALL/CLOSED 模式下兼任 force 已应用闩〔R2-fix T-C/F-9230〕——落位（已载）才置位，未载重臂回 -1〔R3-fix/F-9234〕）。 */
    private int lastDayPhase = -1;
    /** tick 节拍（100t 检查窗口锚——0.3.0 原样）。 */
    private long lastCheckTick = 0;

    /** 反射缓存：OTC 打单机 active 私有字段（进程级一次性探针——RuntimeState 治理面外，OtcFaces fridge 反射先例同族）。 */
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
        // T1b/F-9198：绑机立即按当前时段应用（唯一调用点=tryBindNearestMachine 服务端右键臂，
        // level 在场；force 臂无铃——不会误响下班铃）
        checkAndUpdateMachineState(true);
    }

    /**
     * 绑最近打单机（T6/F-9162：chunk 级单遍扫——原「候选机逐台再全扫 33³」嵌套面消解）。
     * 语义等价前提（码面可验）：绑定只经本方法发生（T1b 解绑观察腿=tick 拆除检测非绑定路径，
     * 解绑后再次绑定仍只经本方法）→占用的排班表距其绑定机恒 ≤SCAN_RANGE_H；
     * 候选机距本方 ≤SCAN_RANGE_H → 一切可能占用它的排班表距本方 ≤2×SCAN_RANGE_H——
     * chunk 列全高覆盖+按距过滤，收集面完备。唯一调用点=ScheduleBoardBlock 服务端右键臂
     * （useItemOn/useWithoutItem 双口同源），非 ServerLevel 不可达=return false（不另设日志）。
     * T2/F-9353 候选归属闸（三知情默认 2026-12-06）：机无主放行（收款栏「无主首收领店」同
     * 口径）、机主=玩家名（ownerMatches 单源 R18）、owner 读到 null 拒绝；不做距离闸、不追溯
     * 清理修前已被他人板绑走的存量绑定。
     */
    public boolean tryBindNearestMachine(Level level, Player player) {
        if (this.hasBoundMachine) return true;
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        // 一遍收集：候选打单机集（距本方 SCAN_RANGE_H/V 内）+占用集（他表绑定机坐标）
        java.util.List<BlockPos> candidates = new java.util.ArrayList<>();
        java.util.Set<BlockPos> boundSet = new java.util.HashSet<>();
        int minCX = (this.worldPosition.getX() - 2 * SCAN_RANGE_H) >> 4;
        int maxCX = (this.worldPosition.getX() + 2 * SCAN_RANGE_H) >> 4;
        int minCZ = (this.worldPosition.getZ() - 2 * SCAN_RANGE_H) >> 4;
        int maxCZ = (this.worldPosition.getZ() + 2 * SCAN_RANGE_H) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue; // 未加载，跳过（与旧扫描在未加载区取不到 BE 一致）
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity machine) { // F-471：instanceof 稳定契约
                        // T2/F-9353 归属闸：机无主放行/机主=玩家（ownerMatches 单源 R18）/owner
                        // 读到 null=读取失败拒绝（CollectNetwork 三态同口径）——越权机不入候选
                        String machineOwnerName = machine.snapshotStats().owner();
                        if (machineOwnerName == null
                                || (!machineOwnerName.isEmpty()
                                    && !OtcPairing.ownerMatches(machineOwnerName,
                                            player.getGameProfile().getName()))) {
                            continue;
                        }
                        BlockPos p = be.getBlockPos();
                        if (Math.abs(p.getX() - this.worldPosition.getX()) > SCAN_RANGE_H
                                || Math.abs(p.getZ() - this.worldPosition.getZ()) > SCAN_RANGE_H
                                || Math.abs(p.getY() - this.worldPosition.getY()) > SCAN_RANGE_V) {
                            continue;
                        }
                        candidates.add(p.immutable());
                    } else if (be instanceof ScheduleBoardBlockEntity otherBoard && otherBoard != this) {
                        if (otherBoard.hasBoundMachine() && otherBoard.getBoundMachinePos() != null) {
                            boundSet.add(otherBoard.getBoundMachinePos());
                        }
                    }
                }
            }
        }
        // 取最近候选∉占用集绑定（一台一表互斥——占用集收集完成后再选，免遍历序偏差）
        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (BlockPos p : candidates) {
            if (boundSet.contains(p)) {
                continue;
            }
            double dist = p.distSqr(this.worldPosition);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = p;
            }
        }
        if (nearest != null) {
            this.bindMachine(nearest);
            return true;
        }
        return false;
    }

    // Getters and setters（自动化开关组——编辑视图=ScheduleBoardScreen，WP10 已恢复经 Menu 读写）
    public boolean isAutoEnabled() { return autoEnabled; }
    public void setAutoEnabled(boolean v) { this.autoEnabled = v; syncToClient(); }

    public boolean isAutoDelivery() { return autoDelivery; }
    public void setAutoDelivery(boolean v) { this.autoDelivery = v; syncToClient(); }

    public boolean isAutoPackaging() { return autoPackaging; }
    public void setAutoPackaging(boolean v) { this.autoPackaging = v; syncToClient(); }

    public boolean isAutoCooking() { return autoCooking; }
    public void setAutoCooking(boolean v) { this.autoCooking = v; syncToClient(); }

    public boolean isAutoPreCooking() { return autoPreCooking; }
    public void setAutoPreCooking(boolean v) { this.autoPreCooking = v; syncToClient(); }

    public boolean isAutoCollect() { return autoCollect; }
    public void setAutoCollect(boolean v) { this.autoCollect = v; syncToClient(); }

    public boolean isAutoWash() { return autoWash; }
    public void setAutoWash(boolean v) { this.autoWash = v; syncToClient(); }

    public boolean isAutoAccept() { return autoAccept; }
    public void setAutoAccept(boolean v) { this.autoAccept = v; syncToClient(); }

    // ===== WP11 分线闸家族（forge v5.0-forge 同名类同族直迁——0.3.x MaidUtils 语义原样，
    // 本类=唯一单源 R18；接线消费点=接单 ChefTakeOrderTask（SCHED_AUTO_COOKING）+装盘
    // WaiterPlateTask（SCHED_AUTO_PACKAGING，R1-fix T3/F-9224 接闸）先行，预制巡检
    // SCHED_AUTO_PRE_COOKING/铃单改道 SCHED_AUTO_DELIVERY/洗碗收盘随 WP12 各行为
    // 线落位批接闸——forge :47-49 同款接线表）=====

    /** 分线判定 configType 常量（forge :422-429 同值同序）。 */
    public static final int SCHED_AUTO_ENABLED = 0;
    public static final int SCHED_AUTO_DELIVERY = 1;
    public static final int SCHED_AUTO_PACKAGING = 2;
    public static final int SCHED_AUTO_COOKING = 3;
    public static final int SCHED_AUTO_PRE_COOKING = 4;
    public static final int SCHED_AUTO_COLLECT = 5;
    public static final int SCHED_AUTO_WASH = 6;
    public static final int SCHED_AUTO_ACCEPT = 7;

    /**
     * 机位锚找绑定该机的排班表（0.3.x 一机一板；chunk 单遍扫 F-9162 同款——不变量=
     * 绑定只经 tryBindNearestMachine 发生（bindMachine 唯一调用点）→被绑机距其板不超过
     * SCAN_RANGE_H/V，reach=SCAN_RANGE_H chunk 收集面完备（T6(i)/F-9332 收域——原
     * ±2×SCAN_RANGE 过保守面消解；forge 逐字保形注记=0.3.x 直迁沿革）。
     */
    @Nullable
    public static ScheduleBoardBlockEntity getNearbyScheduleBoard(ServerLevel level, BlockPos machinePos) {
        if (level == null || machinePos == null) return null;
        int reach = SCAN_RANGE_H; // T6(i)/F-9332：绑定不变量（被绑机距板 ≤SCAN_RANGE_H/V）收域——原 2× 过保守
        int minCX = (machinePos.getX() - reach) >> 4;
        int maxCX = (machinePos.getX() + reach) >> 4;
        int minCZ = (machinePos.getZ() - reach) >> 4;
        int maxCZ = (machinePos.getZ() + reach) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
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
     * 检查打单机附近的排班表中指定配置是否启用（0.3.x 原样+AUTO_ACCEPT 无板例外）：没有
     * 排班表=默认 true（全部启用，与七闸字段默认 true 一致），唯 AUTO_ACCEPT 例外按默认
     * 关判（T4/F-9245——autoAccept 字段默认 false、「自动接单开关（默认关闭）」GUI 只在
     * 排班表 Screen，无板=开关无载体时取字段默认语义，与 WP10 数据面拍板一致）；总开关
     * 关闭=false 全禁；per-type 按开关。消费点=接单（本批）+预制巡检/铃单改道（随批）
     * +洗碗/收盘/装盘/接单 accept（随各行为线落位批）。
     */
    public static boolean isScheduleBoardEnabled(ServerLevel level, BlockPos machinePos, int configType) {
        ScheduleBoardBlockEntity board = getNearbyScheduleBoard(level, machinePos);
        if (board == null) return configType != SCHED_AUTO_ACCEPT; // 无板=开关无载体：AUTO_ACCEPT 按字段默认关判（T4/F-9245——数据面 autoAccept 默认 false 同源），其余闸默认全部启用（0.3.x 原样）
        if (!board.isAutoEnabled()) return false; // 总开关关闭，全部禁用
        return switch (configType) {
            case SCHED_AUTO_DELIVERY -> board.isAutoDelivery();
            case SCHED_AUTO_PACKAGING -> board.isAutoPackaging();
            case SCHED_AUTO_COOKING -> board.isAutoCooking();
            case SCHED_AUTO_PRE_COOKING -> board.isAutoPreCooking();
            case SCHED_AUTO_COLLECT -> board.isAutoCollect();
            case SCHED_AUTO_WASH -> board.isAutoWash();
            case SCHED_AUTO_ACCEPT -> board.isAutoAccept();
            default -> true;
        };
    }

    // ===== WP10 时段排班抽回面（0.3.0 原样方法段）=====

    public int getWorkSchedule() { return workSchedule; }

    public void setWorkSchedule(int v) {
        this.workSchedule = Math.max(0, Math.min(3, v));
        syncToClient();
        // 切换模式时立即检查并调整营业状态（0.3.0 原样）
        if (this.level != null && !this.level.isClientSide) {
            checkAndUpdateMachineState(true);
        }
    }

    public boolean isBellEnabled() { return bellEnabled; }
    public void setBellEnabled(boolean v) { this.bellEnabled = v; syncToClient(); }

    // ===== F-9336 时段文案 lang 化（0.3.0 字面副本 BE/屏×2 收敛「档位→翻译键」单源——屏与 BE 日志各取所需）=====
    /** 排班表 GUI 标题翻译键（屏顶绘制+BE getDisplayName 同源）。 */
    public static final String KEY_GUI_TITLE = "gui.maid_restaurant_business.schedule_board.title";
    /** 时段四态翻译键（zh 文案=0.3.0 字面逐字沿用的 lang 承载）。 */
    public static final String KEY_SCHEDULE_DAY = "gui.maid_restaurant_business.schedule_board.schedule.day";
    public static final String KEY_SCHEDULE_NIGHT = "gui.maid_restaurant_business.schedule_board.schedule.night";
    public static final String KEY_SCHEDULE_ALL = "gui.maid_restaurant_business.schedule_board.schedule.all";
    public static final String KEY_SCHEDULE_CLOSED = "gui.maid_restaurant_business.schedule_board.schedule.closed";

    /** 档位→翻译键单源（0.3.0 字面映射的 lang 形；BE 日志打印键面=专用服无 lang 上下文的标准形态）。 */
    public static String scheduleNameKey(int schedule) {
        return switch (schedule) {
            case SCHEDULE_DAY -> KEY_SCHEDULE_DAY;
            case SCHEDULE_NIGHT -> KEY_SCHEDULE_NIGHT;
            case SCHEDULE_ALL -> KEY_SCHEDULE_ALL;
            case SCHEDULE_CLOSED -> KEY_SCHEDULE_CLOSED;
            default -> KEY_SCHEDULE_ALL;
        };
    }

    /** 营业时间显示名（翻译键面——消费点=BE 日志〔setMachineActive INFO 唯一调用〕；Menu.getScheduleName 已删=F-9336，屏经 scheduleNameKey 直取，不经 Menu）。 */
    public String getScheduleName() {
        return scheduleNameKey(this.workSchedule);
    }

    /** 检查当前是否在工作时间内（0.3.0 原样）。 */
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

    /** 获取当前时间段：0=白天, 1=黑夜（0.3.0 原样）。 */
    private int getDayPhase(int dayTime) {
        int time = dayTime % 24000;
        return (time >= DAY_START && time < DAY_END) ? 0 : 1;
    }

    /**
     * 安全设置打单机状态（异常=直接 WARN 禁静默（每次实际调用失败即响——调用频次由
     * force 闩设计压低位〔R2-fix T-C/F-9230、R3-fix/F-9234〕）——错误必须响家规；幂等由被调方
     * setMachineActive 内部按实际 active 判等提供〔R1-fix T4/F-9216：外层 lastMachineActive
     * 防抖删除——默认 true 不播种不持久化=重启吞 true 向 force 写，判据比的是上次意图非现态〕）。
     */
    private void safeSetMachineActive(boolean active) {
        try {
            setMachineActive(active);
        } catch (Exception e) {
            LOGGER.warn("[mrb] 排班表设置打单机营业状态失败（须重绑/切档/板重载恢复；白天黑天模式跨相位自愈）：pos={} active={}",
                    this.worldPosition, active, e);
        }
    }

    /**
     * 检查并更新打单机营业状态（0.3.0 原样全新时间段比较方案）：
     * 全天/歇业=切换时设一次；白天/黑天=只在跨日出/日落相位时设一次（到休息时间响铃）。
     * T1b：force 入口三处=setWorkSchedule（既有）+bindMachine（绑机即应用）+tick 载入首拍
     * （lastDayPhase=-1=未应用既有瞬态标记——零新增变量）；force 落位（isLoaded 通过）才
     * 应用+解闩，未载重臂回 -1 下拍重试（R3-fix/F-9234）；相位差臂未载闩不动重试、铃随落位；
     * ALL/CLOSED steady state 对 machine 零调用零写（R2-fix T-C/F-9230 保持），重复 force 由
     * setMachineActive 内部按实际 active 判等幂等（R1-fix T4/F-9216 防抖态删除后口径）；
     * DAY/NIGHT 相位臂零改（dayTime/currentPhase 上提共享）。
     */
    private void checkAndUpdateMachineState(boolean force) {
        if (this.level == null || this.level.isClientSide) return;
        if (!this.hasBoundMachine || this.boundMachinePos == null) return;
        int dayTime = (int)(this.level.getDayTime() % 24000); // R2-fix T-C/F-9230 上提共享（原在 DAY/NIGHT 段计算）
        int currentPhase = getDayPhase(dayTime);

        // 全天模式：切换时设置为营业，平时不干预
        if (this.workSchedule == SCHEDULE_ALL) {
            if (force) {
                // R3-fix/F-9234：落位（已载）才应用+解闩；未载=重臂回 -1 下拍重试（原=静默跳写仍解闩→ALL 档开机丢失）
                if (this.level.isLoaded(this.boundMachinePos)) {
                    safeSetMachineActive(true);
                    lastDayPhase = currentPhase;
                } else {
                    lastDayPhase = -1;
                }
            }
            return;
        }

        // 歇业模式：切换时设置为停业，平时不干预
        if (this.workSchedule == SCHEDULE_CLOSED) {
            if (force) {
                // R3-fix/F-9234：同 ALL 臂（落位才解闩，未载重臂）
                if (this.level.isLoaded(this.boundMachinePos)) {
                    safeSetMachineActive(false);
                    lastDayPhase = currentPhase;
                } else {
                    lastDayPhase = -1;
                }
            }
            return;
        }

        // 白天/黑天模式：使用时间段比较检测时间节点（dayTime/currentPhase 已上提共享）

        if (force) {
            // 切换模式时立即设置一次（R3-fix/F-9234：落位才解闩，未载重臂下拍重试）
            if (this.level.isLoaded(this.boundMachinePos)) {
                safeSetMachineActive(isInWorkTime(dayTime));
                lastDayPhase = currentPhase;
            } else {
                lastDayPhase = -1;
            }
            return;
        }
        if (lastDayPhase >= 0 && lastDayPhase != currentPhase) {
            // 时间段发生变化（跨过了日出或日落），才设置打单机状态
            // （R3-fix/F-9234 同族收口：未载=闩不动下拍重试，应用与铃随落位一并走——原=静默跳写闩照常前进）
            if (this.level.isLoaded(this.boundMachinePos)) {
                boolean inWorkTime = isInWorkTime(dayTime);
                safeSetMachineActive(inWorkTime);
                if (!inWorkTime) {
                    playBellSound();
                }
                lastDayPhase = currentPhase;
            }
            return;
        }
        lastDayPhase = currentPhase;
    }

    /** 初始化反射（0.3.0 原样单点——失败节流 WARN 升级面，禁静默装正常）。 */
    private void initReflection() {
        if (reflectionInitialized) return;
        try {
            Class<?> machineClass = Class.forName("cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity");
            activeField = machineClass.getDeclaredField("active");
            activeField.setAccessible(true);
            reflectionInitialized = true;
        } catch (Exception e) {
            reflectionInitialized = true; // 标记为已尝试，避免重复尝试
            LOGGER.warn("[mrb] OTC 打单机 active 反射探失败（时段排班机不可用，OTC 换版漂移面）：pos={}",
                    this.worldPosition, e);
        }
    }

    /**
     * 设置打单机营业状态（0.3.0 原样反射写面；异常臂=直接 WARN，BE 缺位/反射探缺失两
     * 跳过臂=节流 WARN〔T1b〕——错误必须响，0.3.0 静默 catch 家规升级申报。T1b：BE 缺位/
     * 反射探缺失两静默臂改节流 WARN；getBlockEntity 前
     * isLoaded 闸——未载跳过〔F-7977 纯查询闸家族〕，重试由调用方 force 闩承载：未载不解闩
     * 下拍重试〔R3-fix/F-9234〕）。
     */
    private void setMachineActive(boolean active) {
        if (!this.hasBoundMachine || this.boundMachinePos == null) return;
        if (this.level == null || this.level.isClientSide) return;

        // T1b 同族/F-7977 纯查询闸：未载跳过（禁主线程同步载区块）；重试由调用方 force 闩承载——未载不解闩下拍重试（R3-fix/F-9234）
        if (!this.level.isLoaded(this.boundMachinePos)) return;

        BlockEntity be = this.level.getBlockEntity(this.boundMachinePos);
        if (be == null) {
            // T1b/F-9198：静默 return 改节流 WARN（错误必须响——绑定残留/载入竞态可观测）
            String beKey = "schedule-machine-missing|" + this.level.dimension().location()
                    + "|" + this.worldPosition.asLong();
            if (RuntimeState.get().shouldLog(beKey, this.level.getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 排班表绑定机 BE 缺位（营业状态设置跳过，解绑观察腿将接管）：board={} machine={}",
                        this.worldPosition.toShortString(), this.boundMachinePos.toShortString());
            }
            return;
        }

        initReflection();
        if (activeField == null) {
            // T1b/F-9198：静默 return 改节流 WARN（initReflection 失败已首响——重复响=可观测升级非新机制）
            String fieldKey = "schedule-machine-field-null|" + this.level.dimension().location()
                    + "|" + this.worldPosition.asLong();
            if (RuntimeState.get().shouldLog(fieldKey, this.level.getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 排班表 active 反射探不可用（营业状态设置跳过）：board={}",
                        this.worldPosition.toShortString());
            }
            return;
        }

        try {
            boolean current = activeField.getBoolean(be);
            if (current != active) {
                activeField.setBoolean(be, active);
                be.setChanged();
                // 同步到客户端
                this.level.sendBlockUpdated(this.boundMachinePos, be.getBlockState(), be.getBlockState(), 3);
                LOGGER.info("[mrb] 排班表时段切换打单机营业状态：machine={} active={} schedule={} pos={}",
                        this.boundMachinePos.toShortString(), active, getScheduleName(),
                        this.worldPosition.toShortString());
            }
        } catch (Exception e) {
            LOGGER.warn("[mrb] 排班表反射设置打单机 active 失败（须重绑/切档/板重载恢复；白天黑天模式跨相位自愈）：pos={}",
                    this.worldPosition, e);
        }
    }

    /** 播放下班铃声（仙女铃铛，柔和梦幻——0.3.0 原样；closing_bell=ModSounds 注册+assets 随批直迁）。 */
    private void playBellSound() {
        if (!this.bellEnabled) return;
        if (this.level == null || this.level.isClientSide) return;
        this.level.playSound(null, this.worldPosition, ModSounds.CLOSING_BELL.get(), SoundSource.BLOCKS, 0.8f, 1.0f);
    }

    /** tick 方法（0.3.0 原样 100t 检查+未绑定早退；T1b：载入首拍 force 应用+解绑观察腿；调用点=ScheduleBoardBlock.getTicker 服务端臂）。 */
    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T blockEntity) {
        if (!(blockEntity instanceof ScheduleBoardBlockEntity board)) return;
        if (level.isClientSide) return;

        try {
            long gameTime = level.getGameTime();
            // 每 100tick（5 秒）检查一次，日出/日落检测不需要秒级精度
            if (gameTime - board.lastCheckTick < 100) return;
            board.lastCheckTick = gameTime;

            // 未绑定打单机时，完全不干预，直接返回
            if (!board.hasBoundMachine) {
                return;
            }

            // T1b/F-9198 解绑观察腿：绑定机被拆除时解绑（可右键重绑）；isLoaded 闸——未载≠拆除
            // （绑定保留，重载后下拍再查）；instanceof 稳定契约同 tryBindNearestMachine（F-471）
            if (board.boundMachinePos != null && level.isLoaded(board.boundMachinePos)) {
                BlockEntity machineBe = level.getBlockEntity(board.boundMachinePos);
                if (!(machineBe instanceof OrderMachineBlockEntity)) {
                    String unbindKey = "schedule-unbind|" + level.dimension().location() + "|" + pos.asLong();
                    if (RuntimeState.get().shouldLog(unbindKey, gameTime, 1200L)) {
                        LOGGER.warn("[mrb] 排班表绑定打单机消失（拆除检测解绑，右键可重绑）：board={} machine={}",
                                pos.toShortString(), board.boundMachinePos.toShortString());
                    }
                    board.hasBoundMachine = false;
                    board.boundMachinePos = null;
                    board.setChanged();
                }
            }

            // 检查并更新营业状态（T1b：lastDayPhase=-1=载入后未应用的既有瞬态标记→首拍 force 应用；
            // force 落位才应用+解闩，未载重臂回 -1 下拍重试〔R3-fix/F-9234〕——首拍后
            // lastDayPhase≥0 恢复原「跨相位才设+到休息时间响铃/平时不干预」语义）
            board.checkAndUpdateMachineState(board.lastDayPhase < 0);
        } catch (Exception e) {
            // 最外层保护：任何异常都不扩散，避免影响女仆 AI 或其他模组（节流 WARN——错误必须响）
            String key = "schedule-tick-guard|" + level.dimension().location() + "|" + pos.asLong();
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200L)) {
                LOGGER.warn("[mrb] 排班表 tick 异常拦截（本拍跳过，100t 后重检）", e);
            }
        }
    }

    // 同步配置到客户端
    private void syncToClient() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    /**
     * GUI 菜单供给（WP10 主题④抽回——WP7 裁除面恢复；vanilla MenuProvider 形态=处置账 #4
     * 「adapter 向门面注册 MenuProvider 不 import 屏幕类」：Menu 落 adapter/menu 同层，
     * Screen/Client 落 adapter/client（R1-fix T4/F-9210 GUI 组合整体住 adapter 层——
     * 「GUI 打开路径不 import 屏幕类」迁移后依然成立）。调用点=ScheduleBoardBlock GUI 腿 openMenu。
     */
    public MenuProvider getMenuProvider() {
        return new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable(KEY_GUI_TITLE); // F-9336：0.3.0 硬编码中文 lang 化
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                return new ScheduleBoardMenu(id, inventory, ScheduleBoardBlockEntity.this.worldPosition);
            }
        };
    }

    /**
     * 布尔开关族读侧单源判型（T1/F-9354——0.3.0 抽回件 contains-getBoolean 错型静默读 0 面
     * 消解）：缺键=静默取字段默认（新板缺键合法，与 WorkSchedule 缺键同口径）；数值型错型
     * （short/int/long/float/double）经 getByte 数值族通道正确往返，不告警（订正口径——翻转面
     * =非数值型）；非数值型错型（String/List/Compound）WARN+回落字段默认。load 路径无
     * gameTime 上下文不节流（JiuhuStationBlockEntity load 段既有知情取舍先例同形）。
     */
    private boolean readBooleanFlag(CompoundTag tag, String key, boolean defaultValue) {
        if (!tag.contains(key)) {
            return defaultValue;
        }
        if (!tag.contains(key, Tag.TAG_ANY_NUMERIC)) {
            LOGGER.warn("[mrb] 排班表布尔键错型（需 TAG_BYTE/数值型），按字段默认回落：key={} raw={} pos={}",
                    key, tag.get(key), this.worldPosition);
            return defaultValue;
        }
        return tag.getByte(key) != 0;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.hasBoundMachine = readBooleanFlag(tag, TAG_HAS_MACHINE, false);
        if (this.hasBoundMachine) {
            // T4/F-9160：绑机坐标 TAG_INT 三连精确判型——缺一/错型→WARN+按未绑定处理
            // （原 new BlockPos(getInt×3) 缺省 (0,0,0) 空绑定面消解）
            if (tag.contains(TAG_MACHINE_X, Tag.TAG_INT)
                    && tag.contains(TAG_MACHINE_Y, Tag.TAG_INT)
                    && tag.contains(TAG_MACHINE_Z, Tag.TAG_INT)) {
                this.boundMachinePos = new BlockPos(tag.getInt(TAG_MACHINE_X), tag.getInt(TAG_MACHINE_Y), tag.getInt(TAG_MACHINE_Z));
            } else {
                LOGGER.warn("[mrb] 排班表绑定坐标缺失/错型（需三轴 TAG_INT），按未绑定处理（拒绝 (0,0,0) 幽灵绑定）");
                this.hasBoundMachine = false;
                this.boundMachinePos = null;
            }
        } else {
            this.boundMachinePos = null;
        }
        this.autoEnabled = readBooleanFlag(tag, TAG_AUTO_ENABLED, true);
        this.autoDelivery = readBooleanFlag(tag, TAG_AUTO_DELIVERY, true);
        this.autoPackaging = readBooleanFlag(tag, TAG_AUTO_PACKAGING, true);
        this.autoCooking = readBooleanFlag(tag, TAG_AUTO_COOKING, true);
        this.autoPreCooking = readBooleanFlag(tag, TAG_AUTO_PRE_COOKING, true);
        this.autoCollect = readBooleanFlag(tag, TAG_AUTO_COLLECT, true);
        this.autoWash = readBooleanFlag(tag, TAG_AUTO_WASH, true);
        this.autoAccept = readBooleanFlag(tag, TAG_AUTO_ACCEPT, false);
        // WP10 时段排班抽回面 NBT（WorkSchedule 精确 TAG_INT 判型——T4/F-9160 家规同构）
        if (tag.contains(TAG_WORK_SCHEDULE, Tag.TAG_INT)) {
            this.workSchedule = Math.max(0, Math.min(3, tag.getInt(TAG_WORK_SCHEDULE)));
        } else {
            if (tag.contains(TAG_WORK_SCHEDULE)) {
                LOGGER.warn("[mrb] 排班表 WorkSchedule 错型（需 TAG_INT），按缺省全天处理：raw={}", tag.get(TAG_WORK_SCHEDULE));
            }
            this.workSchedule = SCHEDULE_ALL;
        }
        this.bellEnabled = readBooleanFlag(tag, TAG_BELL_ENABLED, true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putBoolean(TAG_HAS_MACHINE, this.hasBoundMachine);
        if (this.hasBoundMachine && this.boundMachinePos != null) {
            tag.putInt(TAG_MACHINE_X, this.boundMachinePos.getX());
            tag.putInt(TAG_MACHINE_Y, this.boundMachinePos.getY());
            tag.putInt(TAG_MACHINE_Z, this.boundMachinePos.getZ());
        }
        tag.putBoolean(TAG_AUTO_ENABLED, this.autoEnabled);
        tag.putBoolean(TAG_AUTO_DELIVERY, this.autoDelivery);
        tag.putBoolean(TAG_AUTO_PACKAGING, this.autoPackaging);
        tag.putBoolean(TAG_AUTO_COOKING, this.autoCooking);
        tag.putBoolean(TAG_AUTO_PRE_COOKING, this.autoPreCooking);
        tag.putBoolean(TAG_AUTO_COLLECT, this.autoCollect);
        tag.putBoolean(TAG_AUTO_WASH, this.autoWash);
        tag.putBoolean(TAG_AUTO_ACCEPT, this.autoAccept);
        tag.putInt(TAG_WORK_SCHEDULE, this.workSchedule);
        tag.putBoolean(TAG_BELL_ENABLED, this.bellEnabled);
    }

    // ========== 客户端同步方法（1.21.1 Provider 形——OTC OrderMachineBlockEntity:1129/:1138 同形）==========
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return this.saveWithoutMetadata(provider);
    }
}
