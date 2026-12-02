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

    /** 洗碗下限缺省（forge GameplayConfig :43「排班表默认3」同源）。 */
    public static final int DEFAULT_MIN_PLATES_TO_WASH = 3;
    /** GUI 编辑值域下界（旧屏 61ce341 -钮 max(1,·) 形态）。 */
    public static final int MIN_PLATES_FLOOR = 1;
    /** GUI 编辑值域上界（旧屏 +钮 min(10,·) 形态）。 */
    public static final int MIN_PLATES_CEIL = 10;

    private int minPlatesToWash = DEFAULT_MIN_PLATES_TO_WASH;

    public int minPlatesToWash() {
        return minPlatesToWash;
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

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_MIN_PLATES, minPlatesToWash);
        return tag;
    }

    /**
     * 载入判型围栏（ScheduleBoardBlockEntity WorkSchedule 家规同构）：键缺=缺省（新机
     * 首读常态零 WARN）；键在而错型/值域外=WARN 后回落缺省（错误必须响禁静默装正常）。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        if (!tag.contains(TAG_MIN_PLATES)) {
            minPlatesToWash = DEFAULT_MIN_PLATES_TO_WASH;
            return;
        }
        if (!tag.contains(TAG_MIN_PLATES, Tag.TAG_INT)) {
            LOGGER.warn("[mrb] 洗碗下限阈值存档错型（需 TAG_INT），回落缺省 {}：raw={}",
                    DEFAULT_MIN_PLATES_TO_WASH, tag.get(TAG_MIN_PLATES));
            minPlatesToWash = DEFAULT_MIN_PLATES_TO_WASH;
            return;
        }
        int v = tag.getInt(TAG_MIN_PLATES);
        if (v < MIN_PLATES_FLOOR || v > MIN_PLATES_CEIL) {
            LOGGER.warn("[mrb] 洗碗下限阈值存档值域外（{}~{}），回落缺省 {}：raw={}",
                    MIN_PLATES_FLOOR, MIN_PLATES_CEIL, DEFAULT_MIN_PLATES_TO_WASH, v);
            minPlatesToWash = DEFAULT_MIN_PLATES_TO_WASH;
            return;
        }
        minPlatesToWash = v;
    }
}
