package com.icewolf.maidrestaurant.business.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 预制保库存 N 表（V5-WP4 数据面；载体=打单机 BE capability {@code ShopCapabilities.
 * PRECOOK_TARGETS_CAP}——D5 换形，对拍基准=Neo ModAttachments.PRECOOK_TARGETS 附件；
 * 机制 2/6 wiki 0.5.4——排班表=编辑视图〔WP7〕）。V4.1 冻结树 6b26e71 同名类直迁（写口
 * 的 GUI 消费注记改挂 WP7 排班表编辑视图；载体注记按 V5 Forge capability 形态改写）。
 *
 * <p>每菜目标份数 map，消费面=600t 圈末巡检的缺口公式目标项（缺口 = N − 存量 − 在途，
 * 缺口算式单源={@code OrderPaperPort.gap}）。本批无 GUI 写口（默认空表=全菜 N0=不预制，
 * WP7 排班表编辑视图接线后用户可调 0~{@value #MAX_N}）；读面={@link #precookNOf}。
 * capability 变更后调用方须打单机 setChanged() 标脏（D5 持久化纪律同 ShopLedger）。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1）：INBTSerializable 无 provider 参签名
 * （serializeNBT()/deserializeNBT(CompoundTag)——1.21.1 Neo 为 Provider 双参形态），
 * selfCheck 同步无参。</p>
 */
public final class PrecookTargets implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/PrecookTargets");

    private static final String TAG_TARGETS = "precookTargets";

    /** N 上界（0.3 PreCookUnits int(0-16) 同口径——载体映射表）。 */
    public static final int MAX_N = 16;

    /** 每菜 N 表（菜注册键→目标份数；LinkedHashMap 保序=序列化确定序）。 */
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

    /** 条目迭代（圈末巡检消费——读面；保序快照拷贝）。 */
    public List<Map.Entry<String, Integer>> entries() {
        return new ArrayList<>(targets.entrySet());
    }

    /** 条目数（圈末巡检早退/自检用）。 */
    public int size() {
        return targets.size();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag root = new CompoundTag();
        CompoundTag map = new CompoundTag();
        targets.forEach(map::putInt);
        root.put(TAG_TARGETS, map);
        return root;
    }

    /**
     * 反序列化（F-7990 判型围栏口径）：节错型=按空表计并 ERROR 留痕；条目非 int=
     * ERROR 跳过（数值但非 int=vanilla getInt 静默截断装正常面，F-9098——自家写面恒
     * putInt，读端判型与写端对齐）；值域外（&lt;0 或 &gt;{@value #MAX_N}）=ERROR 跳过
     * （禁静默裁剪装正常）。坏档不炸不丢表，全部可观测。
     */
    @Override
    public void deserializeNBT(CompoundTag nbt) {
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
            if (!map.contains(key, Tag.TAG_INT)) {
                LOGGER.error("[mrb] 预制 N 表条目类型不符跳过 dish={}（期望 int——数值但非 int 为截断装正常面，实为 {}）：F-7990/F-9098 留痕",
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
     * 纯逻辑自检（对拍钉，SelfCheckV5Wp4 消费）：读面缺项=0/写口值域拒/NBT 往返逐值保持/
     * 坏档四型（节错型/条目错型/值域外/浮点条目 F-9098）围栏后不进表。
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
        rt.deserializeNBT(t.serializeNBT());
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
        bad.deserializeNBT(badRoot);
        if (bad.size() != 0) {
            violations.add("precook:节错型未按空表计");
        }
        CompoundTag badItems = new CompoundTag();
        badItems.putString("minecraft:apple", "x");
        CompoundTag badRoot2 = new CompoundTag();
        badRoot2.put(TAG_TARGETS, badItems);
        bad.deserializeNBT(badRoot2);
        if (bad.size() != 0) {
            violations.add("precook:条目错型未跳过");
        }
        CompoundTag rangeItems = new CompoundTag();
        rangeItems.putInt("minecraft:apple", MAX_N + 2);
        rangeItems.putInt("minecraft:bread", -1);
        CompoundTag badRoot3 = new CompoundTag();
        badRoot3.put(TAG_TARGETS, rangeItems);
        bad.deserializeNBT(badRoot3);
        if (bad.size() != 0) {
            violations.add("precook:值域外未跳过");
        }
        // 浮点坏档（F-9098——TAG_INT 精确判型拒 Float/Double/Long，静默截断必变值即红）
        CompoundTag floatItems = new CompoundTag();
        floatItems.putDouble("minecraft:apple", 3.9);
        CompoundTag badRoot4 = new CompoundTag();
        badRoot4.put(TAG_TARGETS, floatItems);
        bad.deserializeNBT(badRoot4);
        if (bad.size() != 0) {
            violations.add("precook:浮点条目未拒（静默截断装正常面）");
        }
        return violations;
    }
}
