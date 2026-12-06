package com.icewolf.maidrestaurant.business.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 预制保库存 N 表（WP4 数据面；载体=打单机附件 {@code ModAttachments.PRECOOK_TARGETS}，
 * 机制 2/6 wiki 0.5.4——排班表=编辑视图〔WP7〕）。V4.1 冻结树 6b26e71 同名类直迁（写口
 * 的 WP6 GUI 消费注记改挂 WP7 排班表编辑视图；载体注记按 V5 打单机附件定稿批形态改写）。
 *
 * <p>每菜目标份数 map。本批无写口（默认空表=全菜 N0=不预制，WP7 排班表编辑视图接线后
 * 用户可调 0~{@value #MAX_N}）；读面={@link #precookNOf}。055h R3-fix 起不再作产单
 * 枚举源（圈末巡检可做菜全集改挂 OTC 绑定立牌菜单——OtcRestockCards.precookAudit），
 * 附件本体与注册保留零 API 变更、现无生产消费面（仅自检）；附件变更后调用方须打单机
 * setChanged() 标脏（BE 附件持久化纪律）。</p>
 */
public final class PrecookTargets implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/PrecookTargets");

    private static final String TAG_TARGETS = "precookTargets";

    /** N 上界（0.3 PreCookUnits int(0-16) 同口径——载体映射表）。 */
    public static final int MAX_N = 16;

    /** 每菜 N 表（菜注册键→目标份数；插入序仅内存态保持，序列化经 CompoundTag=HashMap
     * 语义、重载后枚举序=哈希序≠配置序但同键集稳定〔F-9387——枚举序消费面已随 055h
     * R3-fix 枚举源迁移移除〕；值面退役：0=禁用护栏消费点 OtcRestockCards 产单循环
     * 同批移除〔F-9388〕）。 */
    private final Map<String, Integer> targets = new LinkedHashMap<>();

    /** 读面：目标份数（缺项=0=不预制）。 */
    public int precookNOf(String dishId) {
        return targets.getOrDefault(dishId, 0);
    }

    /**
     * 写口（WP7 排班表编辑视图唯一写面；本批仅自检消费）：值域 0~{@value #MAX_N} 外拒写并
     * WARN（值域单源校验，禁静默裁剪装正常）。同值幂等。
     */
    public boolean put(String dishId, int n) {
        if (dishId == null || dishId.isEmpty()) {
            return false;
        }
        if (n < 0 || n > MAX_N) {
            LOGGER.warn("[mrb] 预制保库存 N 值域外拒写（0~{}）：dish={} n={}", MAX_N, dishId, n);
            return false;
        }
        targets.put(dishId, n);
        return true;
    }

    /** 条目迭代（快照拷贝（内存插入序；重载后=哈希序，见字段注）；原圈末巡检消费随
     * 055h R3-fix 枚举源迁移移除，保留=WP7 编辑视图读面预留）。 */
    public List<Map.Entry<String, Integer>> entries() {
        return new ArrayList<>(targets.entrySet());
    }

    /** 条目数（自检用；原圈末巡检早退消费随 055h R3-fix 枚举源迁移移除）。 */
    public int size() {
        return targets.size();
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        CompoundTag map = new CompoundTag();
        targets.forEach(map::putInt);
        root.put(TAG_TARGETS, map);
        return root;
    }

    /**
     * 反序列化（F-7990 判型围栏口径）：节错型=按空表计并 ERROR 留痕；条目值非精确 int
     * （含数值但非 int 的截断装正常面——F-8211）=ERROR 跳过；值域外（&lt;0 或 &gt;
     * {@value #MAX_N}）=ERROR 跳过（禁静默裁剪装正常）。坏档不炸不丢表，全部可观测。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        targets.clear();
        CompoundTag map = nbt.get(TAG_TARGETS) instanceof CompoundTag loaded ? loaded : null;
        if (nbt.contains(TAG_TARGETS) && map == null) {
            LOGGER.error("[mrb] 预制 N 表节类型不符按空表计（期望节，实为 {}）：F-7990 留痕", nbt.get(TAG_TARGETS));
            return;
        }
        if (map == null) {
            return; // 无键=空表（新档常态）
        }
        for (String key : map.getAllKeys()) {
            // 精确判型（R2-fix 主题 E/F-8211：数值但非 int 经 getInt 静默截断装正常——
            // DoubleTag(3.9)→3、LongTag(2^32+3)→3，截断值落值域内静默入表=自家数据面围栏精度）
            if (!map.contains(key, Tag.TAG_INT)) {
                LOGGER.error("[mrb] 预制 N 表条目类型不符跳过 dish={}（期望 int，数值但非 int 属截断装正常面，实为 {}）：F-7990 留痕",
                        key, map.get(key));
                continue;
            }
            int n = map.getInt(key);
            if (n < 0 || n > MAX_N) {
                LOGGER.error("[mrb] 预制 N 表条目值域外跳过 dish={} n={}（0~{}）：F-7990 留痕", key, n, MAX_N);
                continue;
            }
            targets.put(key, n);
        }
    }

    /**
     * 纯逻辑自检（对拍钉，selfCheckV5Wp4 消费）：读面缺项=0/写口值域拒/NBT 往返逐值保持/
     * 坏档三型（节错型/条目错型/值域外）围栏后不进表。
     */
    public static List<String> selfCheck() {
        List<String> violations = new ArrayList<>();
        PrecookTargets t = new PrecookTargets();
        if (t.precookNOf("minecraft:apple") != 0) {
            violations.add("precook:缺项读面非 0");
        }
        if (!t.put("minecraft:apple", 3) || t.precookNOf("minecraft:apple") != 3) {
            violations.add("precook:写口/读面往返失守");
        }
        if (t.put("minecraft:apple", MAX_N + 1) || t.put("minecraft:apple", -1)) {
            violations.add("precook:写口值域外未拒");
        }
        // NBT 往返（多键逐值保持）
        t.put("minecraft:bread", MAX_N);
        PrecookTargets rt = new PrecookTargets();
        rt.deserializeNBT(null, t.serializeNBT(null));
        if (rt.precookNOf("minecraft:apple") != 3 || rt.precookNOf("minecraft:bread") != MAX_N) {
            violations.add("precook:NBT 往返漂移");
        }
        if (rt.size() != 2) {
            violations.add("precook:NBT 往返条目数漂移");
        }
        // 坏档三型
        PrecookTargets bad = new PrecookTargets();
        CompoundTag badRoot = new CompoundTag();
        badRoot.putInt(TAG_TARGETS, 5);
        bad.deserializeNBT(null, badRoot);
        if (bad.size() != 0) {
            violations.add("precook:节错型未按空表计");
        }
        CompoundTag badItems = new CompoundTag();
        badItems.putString("minecraft:apple", "x");
        CompoundTag badRoot2 = new CompoundTag();
        badRoot2.put(TAG_TARGETS, badItems);
        bad.deserializeNBT(null, badRoot2);
        if (bad.size() != 0) {
            violations.add("precook:条目错型未跳过");
        }
        CompoundTag rangeItems = new CompoundTag();
        rangeItems.putInt("minecraft:apple", MAX_N + 2);
        rangeItems.putInt("minecraft:bread", -1);
        CompoundTag badRoot3 = new CompoundTag();
        badRoot3.put(TAG_TARGETS, rangeItems);
        bad.deserializeNBT(null, badRoot3);
        if (bad.size() != 0) {
            violations.add("precook:值域外未跳过");
        }
        // 数值但非 int 截断装正常面（F-8211 判型精度）：DoubleTag/LongTag 均不入表
        CompoundTag truncItems = new CompoundTag();
        truncItems.putDouble("minecraft:apple", 3.9D);
        truncItems.putLong("minecraft:bread", (long) Integer.MAX_VALUE + 3L);
        CompoundTag badRoot4 = new CompoundTag();
        badRoot4.put(TAG_TARGETS, truncItems);
        bad.deserializeNBT(null, badRoot4);
        if (bad.size() != 0) {
            violations.add("precook:数值但非 int 静默截断入表（判型精度失守）");
        }
        return violations;
    }
}
