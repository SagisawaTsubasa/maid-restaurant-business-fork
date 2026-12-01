package com.icewolf.maidrestaurant.business.domain.ledger;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 物品账（四账之一）——店界内容器物品快照（V4.1 直迁；机制 8 wiki 0.5.4）。
 *
 * <p>口径：条目键=容器方块 posLong（账本随打单机 BE 附件存活，店界同维度）；计数键=
 * 物品注册键串，业务状态量用 {@code @} 前缀虚拟键（包装架 {@code @papers}/餐盘架
 * {@code @plates}/洗碗机 {@code @plates}+{@code @busy}——WP4/WP6 业务面落位时随批启用）。
 * 写入口径单一：事件接入（变动即记）与 600t 校对（纠偏）统一走 {@link #applySnapshot}，
 * 调用方=ShopLedger 门面（领域外禁直取本类——包私有）。</p>
 *
 * <p>V5 现状（WP4 回植后现时态）：读面（countOfKind/positionsOfKind）已回植，消费方=
 * 预制处理器（satisfiedOf/deliveryTargets/precookAudit）与送达面；写面=事件接入（变动
 * 即记）与 600t 校对（纠偏）统一走 {@link #applySnapshot}；盘位/纸位读面消费随 WP6
 * 洗碗/补货线批增量回植（V4.1 判据④：不预建无人读的查询方法）。</p>
 */
final class ItemLedger implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + ItemLedger.class.getSimpleName());

    /** 容器条目：kind=种类翻译串（如 otc.countertop / container）；counts=物品键→数量。 */
    static final class ContainerEntry {

        final String kind;
        final Map<String, Integer> counts;

        ContainerEntry(String kind, Map<String, Integer> counts) {
            this.kind = kind;
            this.counts = counts;
        }
    }

    private final Map<Long, ContainerEntry> containers = new LinkedHashMap<>();

    /** 统一写口（拷贝入账，调用方随后可复用 counts 图）：返回账面是否因此变化。 */
    boolean applySnapshot(long posLong, String kind, Map<String, Integer> counts) {
        ContainerEntry fresh = new ContainerEntry(kind, new LinkedHashMap<>(counts));
        ContainerEntry old = containers.put(posLong, fresh);
        return old == null || !old.kind.equals(kind) || !old.counts.equals(fresh.counts);
    }

    /** 移除消失容器：返回账面是否因此变化。 */
    boolean remove(long posLong) {
        return containers.remove(posLong) != null;
    }

    /** 在册容器 posLong 活视图（单线程服务端 tick 内消费；迭代中删除须先拷贝）。 */
    Set<Long> positions() {
        return containers.keySet();
    }

    /**
     * 指定 kind 容器位集（WP4 预制存量读面回植——V4.1 positionsOfKind 直迁形；补货卡
     * 区面构造消费【OtcRestockCards.precookAudit 冰箱位集】——WP10 B 方案）。
     */
    java.util.List<Long> positionsOfKind(String kind) {
        java.util.List<Long> out = new java.util.ArrayList<>();
        for (Map.Entry<Long, ContainerEntry> e : containers.entrySet()) {
            if (e.getValue().kind.equals(kind)) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** 指定 kind 容器的物品计数聚合（WP4 冰箱存量单源——判定只准读账本；V4.1 countOfKind 直迁形）。 */
    int countOfKind(String kind, String itemKey) {
        int count = 0;
        for (ContainerEntry entry : containers.values()) {
            if (entry.kind.equals(kind)) {
                count += entry.counts.getOrDefault(itemKey, 0);
            }
        }
        return count;
    }

    int size() {
        return containers.size();
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        for (Map.Entry<Long, ContainerEntry> e : containers.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("kind", e.getValue().kind);
            CompoundTag counts = new CompoundTag();
            e.getValue().counts.forEach(counts::putInt);
            entry.put("counts", counts);
            root.put(Long.toString(e.getKey()), entry);
        }
        return root;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        containers.clear();
        for (String key : nbt.getAllKeys()) {
            try {
                // 条目内部错型围栏（F-7990 口径）：kind 非串/counts 非节原生静默装
                // 默认（空串/空节）——判型不符 ERROR 留痕后跳过（钉=selfCheck 坏档钉）
                CompoundTag entry = ShopLedger.compoundOrEmpty(nbt, key, "items.entry");
                if (!entry.contains("kind", Tag.TAG_STRING)) {
                    LOGGER.error("[mrb] 物品账条目 kind 键类型不符跳过 key={}（期望串，实为 {}）：读取会静默装空串，F-7990 留痕",
                            key, entry.get("kind"));
                    continue;
                }
                CompoundTag counts;
                if (!entry.contains("counts", Tag.TAG_COMPOUND)) {
                    // counts 缺失或非节=条目结构残缺——原生 getCompound 会静默装空节记成「空容器」,
                    // 整条跳过留痕（自检钉：错型条目在册数不得计入）
                    LOGGER.error("[mrb] 物品账条目 counts 键缺失或类型不符跳过 key={}（期望节，实为 {}）：F-7990 留痕",
                            key, entry.get("counts"));
                    continue;
                }
                counts = entry.getCompound("counts");
                Map<String, Integer> map = new LinkedHashMap<>();
                for (String item : counts.getAllKeys()) {
                    // 精确判型（R2-fix 主题 E 同族/F-8211：数值非 int 截断计数静默入账=自家数据面围栏精度）
                    if (!counts.contains(item, Tag.TAG_INT)) {
                        LOGGER.error("[mrb] 物品账计数键类型不符跳过 key={} item={}（期望 int，数值但非 int 属截断装正常面，实为 {}）：读取会静默装零，F-7990 留痕",
                                key, item, counts.get(item));
                        continue;
                    }
                    map.put(item, counts.getInt(item));
                }
                containers.put(Long.parseLong(key), new ContainerEntry(entry.getString("kind"), map));
            } catch (RuntimeException e) {
                // 错误必须响：损坏条目跳过并留痕，不静默装正常、不炸整个账本
                LOGGER.error("[mrb] 物品账条目损坏跳过 key={}：{}", key, e.toString());
            }
        }
    }
}
