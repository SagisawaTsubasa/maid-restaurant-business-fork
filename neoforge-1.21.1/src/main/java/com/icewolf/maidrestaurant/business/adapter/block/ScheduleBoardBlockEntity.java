package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 排班表方块实体：开关组载体（wiki 0.5.8 定稿批裁决——排班开关组存排班表 BE，维持开关
 * 粒度不做时段排班）+绑打单机（沿 0.3 机制：自动绑最近一台，一台一表）。
 *
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审修复后形态
 * 落码，修法单源=综合判断书-WP7-R1-20261130.md）：①时段排班机整体裁除（tick 时段机/
 * 反射 OTC active 字段/激活缓存与激活通知两腿/下班铃声——V5 全桥总开关=女仆营业模式
 * 〔配对〕，时段排班=0.5.8 明确不做，V4.1 依赖类全部退役）；②<b>T5/F-9161 裁除残留收净</b>
 * （2026-11-30 R2-fix 裁净）：时段排班数据面成员全链删除（NBT 键两枚+枚举常量四枚+字段
 * 两枚+读写方法五枚+load/saveAdditional 对应读写行——成员名逐项清单=判断书 §T5，字面
 * 不入本 javadoc〔钉LEGACY-NEG 负臂=字面零回流〕；原宣告裁除只删了机制类=死数据写进
 * V5 存档）；
 * ③两阈值（minPlatesToWash/preCookUnits）字段与 NBT 键裁除——载体拆分已定
 * 〔2026-11-10 R3#10〕：两阈值数据随打单机附件，排班表 GUI=编辑视图（呈现批落位）；
 * ④扫描半径键（V4.1 PerformanceConfig.scanRangeH/V）退役→常量
 * {@link #SCAN_RANGE_H}/{@link #SCAN_RANGE_V}（同默认值 16）；⑤GUI 菜单供给方法裁除；
 * ⑥<b>T6/F-9162 绑机嵌套全扫重写</b>：chunk 级单遍扫（仓内既有形态=findNearbyStation）
 * ——原「候选机数×33³ 次 getBlockEntity」主线程右键路径消解，机占用检查整方法删除
 * （占用集与候选集同一遍收集后按距选最近∉占用集）；⑦<b>T4/F-9160</b>：绑机
 * 坐标 TAG_INT 三连精确判型（缺一/错型→WARN+按未绑定处理，拒绝 (0,0,0) 空绑定）；
 * ⑧新增类 logger（mrb/ScheduleBoard——T4 响面载体，既有变量不够用理由=本类原无 logger）；
 * ⑨1.21.1 BE update 面（HolderLookup.Provider 形）。开关组消费面（行为线开关接线）=
 * 后续 WP 断点，字段=NBT 数据面先落。</p>
 */
public class ScheduleBoardBlockEntity extends BlockEntity {
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ScheduleBoard");

    public static final String TAG_MACHINE_X = "BoundMachineX";
    public static final String TAG_MACHINE_Y = "BoundMachineY";
    public static final String TAG_MACHINE_Z = "BoundMachineZ";
    public static final String TAG_HAS_MACHINE = "HasBoundMachine";

    // 自动化开关组（排班开关组存排班表 BE——wiki 0.5.8；消费面=行为线接线批/编辑视图=呈现批）
    public static final String TAG_AUTO_ENABLED = "AutoEnabled";
    public static final String TAG_AUTO_DELIVERY = "AutoDelivery";
    public static final String TAG_AUTO_PACKAGING = "AutoPackaging";
    public static final String TAG_AUTO_COOKING = "AutoCooking";
    public static final String TAG_AUTO_PRE_COOKING = "AutoPreCooking";
    public static final String TAG_AUTO_COLLECT = "AutoCollect";
    public static final String TAG_AUTO_WASH = "AutoWash";
    public static final String TAG_AUTO_ACCEPT = "AutoAccept";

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

    // 自动接单配置（默认关闭，需要玩家手动开启）
    private boolean autoAccept = false;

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
    }

    /**
     * 绑最近打单机（T6/F-9162：chunk 级单遍扫——原「候选机逐台再全扫 33³」嵌套面消解）。
     * 语义等价前提（码面可验）：绑定只经本方法发生→占用的排班表距其绑定机恒 ≤SCAN_RANGE_H；
     * 候选机距本方 ≤SCAN_RANGE_H → 一切可能占用它的排班表距本方 ≤2×SCAN_RANGE_H——
     * chunk 列全高覆盖+按距过滤，收集面完备。唯一调用点=ScheduleBoardBlock 服务端右键臂
     * （useItemOn/useWithoutItem 双口同源），非 ServerLevel 不可达=return false（不另设日志）。
     */
    public boolean tryBindNearestMachine(Level level) {
        if (this.hasBoundMachine) return true;
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        // 一遍收集：候选打单机集（距本方 SCAN_RANGE_H/V 内）+占用集（他表绑定机坐标）
        List<BlockPos> candidates = new ArrayList<>();
        Set<BlockPos> boundSet = new HashSet<>();
        int minCX = (this.worldPosition.getX() - 2 * SCAN_RANGE_H) >> 4;
        int maxCX = (this.worldPosition.getX() + 2 * SCAN_RANGE_H) >> 4;
        int minCZ = (this.worldPosition.getZ() - 2 * SCAN_RANGE_H) >> 4;
        int maxCZ = (this.worldPosition.getZ() + 2 * SCAN_RANGE_H) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue; // 未加载，跳过（与旧扫描在未加载区取不到 BE 一致）
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity) { // F-471：instanceof 稳定契约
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

    // Getters and setters（自动化开关组——编辑视图=呈现批消费）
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

    // 同步配置到客户端（BE data 同步——探测模组/呈现批消费）
    private void syncToClient() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.hasBoundMachine = tag.getBoolean(TAG_HAS_MACHINE);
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
        this.autoEnabled = tag.contains(TAG_AUTO_ENABLED) ? tag.getBoolean(TAG_AUTO_ENABLED) : true;
        this.autoDelivery = tag.contains(TAG_AUTO_DELIVERY) ? tag.getBoolean(TAG_AUTO_DELIVERY) : true;
        this.autoPackaging = tag.contains(TAG_AUTO_PACKAGING) ? tag.getBoolean(TAG_AUTO_PACKAGING) : true;
        this.autoCooking = tag.contains(TAG_AUTO_COOKING) ? tag.getBoolean(TAG_AUTO_COOKING) : true;
        this.autoPreCooking = tag.contains(TAG_AUTO_PRE_COOKING) ? tag.getBoolean(TAG_AUTO_PRE_COOKING) : true;
        this.autoCollect = tag.contains(TAG_AUTO_COLLECT) ? tag.getBoolean(TAG_AUTO_COLLECT) : true;
        this.autoWash = tag.contains(TAG_AUTO_WASH) ? tag.getBoolean(TAG_AUTO_WASH) : true;
        this.autoAccept = tag.contains(TAG_AUTO_ACCEPT) ? tag.getBoolean(TAG_AUTO_ACCEPT) : false;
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
