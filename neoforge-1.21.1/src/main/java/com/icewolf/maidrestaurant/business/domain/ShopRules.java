package com.icewolf.maidrestaurant.business.domain;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 店面规则附件（F-9262/D-2 真机清偿批——洗碗下限阈值载体；定稿批 §五附件纪律=两阈值挂
 * 打单机 BE 数据附件，排班表 GUI=编辑视图〔2026-11-10 R3#10 载体裁定+2026-12-03 用户
 * 案 B 确认：数值留打单机附件、GUI 行读写附件值，消费链零改动〕）。INBTSerializable
 * 纯件（ModAttachments.serializable 供应商形态，PrecookTargets 同族）。缺省=3（forge
 * GameplayConfig :43「排班表默认3」同源=0.3.x 默认语义连续；无板/附件缺省臂同值——
 * WaiterWashTask 消费面口径）。附件变更后调用方须打单机 setChanged() 标脏（BE 附件
 * 持久化纪律）。
 */
public final class ShopRules implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ShopRules");

    private static final String TAG_MIN_PLATES = "minPlatesToWash";
    /** 备菜阈值 NBT 键（D-新⑥ 全局统一备菜阈值——V5.0 备菜阈值批 S3）。 */
    private static final String TAG_STOCK_THRESHOLD = "stockThreshold";

    /** 洗碗下限缺省（forge GameplayConfig :43「排班表默认3」同源）。 */
    public static final int DEFAULT_MIN_PLATES_TO_WASH = 3;
    /** GUI 编辑值域下界（旧屏 61ce341 -钮 max(1,·) 形态）。 */
    public static final int MIN_PLATES_FLOOR = 1;
    /** GUI 编辑值域上界（旧屏 +钮 min(10,·) 形态）。 */
    public static final int MIN_PLATES_CEIL = 10;

    /** 备菜阈值缺省=0（不备菜=装 mod 前行为连续；D-新⑦「全局 N>0」双闸的合法关态）。 */
    public static final int DEFAULT_STOCK_THRESHOLD = 0;
    /** 备菜阈值编辑值域下界（0=关——D-新⑦ 双闸之一 N>0 的合法态）。 */
    public static final int STOCK_THRESHOLD_FLOOR = 0;
    /** 备菜阈值编辑值域上界（PrecookTargets.MAX_N 同族口径——0.3 PreCookUnits int(0-16)）。 */
    public static final int STOCK_THRESHOLD_CEIL = PrecookTargets.MAX_N;

    private int minPlatesToWash = DEFAULT_MIN_PLATES_TO_WASH;
    /** 全局备菜阈值（D-新⑤⑥——所有可做菜统一备到 N；消费面=OtcRestockCards.precookAudit 圈末巡检）。 */
    private int stockThreshold = DEFAULT_STOCK_THRESHOLD;

    public int minPlatesToWash() {
        return minPlatesToWash;
    }

    /** 备菜阈值读（S4 消费面=precookAudit 双闸/核销判据/产卡数量——V5.0 备菜阈值批）。 */
    public int stockThreshold() {
        return stockThreshold;
    }

    /**
     * 写口（ScheduleBoardUpdatePacket TYPE_MIN_PLATES 唯一写面）：值域 {@link
     * #MIN_PLATES_FLOOR}~{@link #MIN_PLATES_CEIL} 外拒写并 WARN（值域单源校验禁静默
     * 裁剪装正常——PrecookTargets.put 同族口径）。
     */
    public boolean setMinPlatesToWash(int v) {
        if (v < MIN_PLATES_FLOOR || v > MIN_PLATES_CEIL) {
            LOGGER.warn("[mrb] 洗碗下限阈值值域外拒写（{}~{}）：v={}",
                    MIN_PLATES_FLOOR, MIN_PLATES_CEIL, v);
            return false;
        }
        minPlatesToWash = v;
        return true;
    }

    /**
     * 备菜阈值写口（ScheduleBoardUpdatePacket TYPE_STOCK_THRESHOLD 唯一写面）：值域
     * {@link #STOCK_THRESHOLD_FLOOR}~{@link #STOCK_THRESHOLD_CEIL} 外拒写并 WARN（值域
     * 单源校验禁静默裁剪装正常——setMinPlatesToWash 同构口径）。
     */
    public boolean setStockThreshold(int v) {
        if (v < STOCK_THRESHOLD_FLOOR || v > STOCK_THRESHOLD_CEIL) {
            LOGGER.warn("[mrb] 备菜阈值值域外拒写（{}~{}）：v={}",
                    STOCK_THRESHOLD_FLOOR, STOCK_THRESHOLD_CEIL, v);
            return false;
        }
        stockThreshold = v;
        return true;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_MIN_PLATES, minPlatesToWash);
        tag.putInt(TAG_STOCK_THRESHOLD, stockThreshold);
        return tag;
    }

    /**
     * 载入判型围栏（ScheduleBoardBlockEntity WorkSchedule 家规同构）：键缺=缺省（新机
     * 首读常态零 WARN）；键在而错型/值域外=WARN 后回落缺省（错误必须响禁静默装正常）。
     * 两键（洗碗下限/备菜阈值）各自独立围栏，读法单源=readBoundedInt（R18 禁同构围栏
     * 复制扩散）。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        minPlatesToWash = readBoundedInt(tag, TAG_MIN_PLATES, DEFAULT_MIN_PLATES_TO_WASH,
                MIN_PLATES_FLOOR, MIN_PLATES_CEIL, "洗碗下限阈值");
        stockThreshold = readBoundedInt(tag, TAG_STOCK_THRESHOLD, DEFAULT_STOCK_THRESHOLD,
                STOCK_THRESHOLD_FLOOR, STOCK_THRESHOLD_CEIL, "备菜阈值");
    }

    /** 单键围栏读法单源（键缺=缺省零 WARN；错型/值域外=WARN 回落缺省——两键同构面 R18 单源）。 */
    private static int readBoundedInt(CompoundTag tag, String key, int def,
                                      int floor, int ceil, String label) {
        if (!tag.contains(key)) {
            return def;
        }
        if (!tag.contains(key, Tag.TAG_INT)) {
            LOGGER.warn("[mrb] {}存档错型（需 TAG_INT），回落缺省 {}：raw={}",
                    label, def, tag.get(key));
            return def;
        }
        int v = tag.getInt(key);
        if (v < floor || v > ceil) {
            LOGGER.warn("[mrb] {}存档值域外（{}~{}），回落缺省 {}：raw={}",
                    label, floor, ceil, def, v);
            return def;
        }
        return v;
    }
}
