package com.icewolf.maidrestaurant.business.domain.ledger;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 订单属性账（四账之四）——过期处置责任职业（V4.1 直迁；机制 8 wiki 0.5.4）。
 *
 * <p>纪律：责任职业只写一次（取纸/建纸时点），后写不覆盖（纸后续流转不改责任）；
 * 随单清账——订单完成/过期/销毁即删，附件不留死条目（R11#1）。</p>
 *
 * <p>V5 写入面：取纸/建纸时点=WP4 捕获三路与 WP6 行为任务接线（厨师线=chef/侍者线=
 * waiter）；本批消费面=订单生命周期随单清账+selfCheck 守卫钉。</p>
 */
final class OrderAttributeTable implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + OrderAttributeTable.class.getSimpleName());

    private static final String TAG_ORDERS = "orders";

    /** 责任职业分录：订单 ID→职业（chef=厨师/waiter=侍者）。 */
    private final Map<String, String> jobByOrder = new LinkedHashMap<>();

    /** 只写一次：首写/同值重写=true；异值后写=false（后写不覆盖，调用方 WARN）。 */
    boolean writeOnce(String orderId, String job) {
        if (orderId == null || orderId.isEmpty() || job == null || job.isEmpty()) {
            return false;
        }
        String existing = jobByOrder.putIfAbsent(orderId, job);
        return existing == null || existing.equals(job);
    }

    /** 随单清账：返回是否存在过。 */
    boolean remove(String orderId) {
        return jobByOrder.remove(orderId) != null;
    }

    /** 责任职业读面（过期处置线职业过滤消费；未写/已清返回 null）。 */
    @Nullable
    String jobOf(String orderId) {
        return orderId == null ? null : jobByOrder.get(orderId);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        CompoundTag tag = new CompoundTag();
        jobByOrder.forEach(tag::putString);
        root.put(TAG_ORDERS, tag);
        return root;
    }

    /**
     * 反序列化（F-7990 判型围栏，口径见 EarningLedger.deserializeNBT 注）：串条目判型
     * 不符 ERROR 留痕后跳过。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        jobByOrder.clear();
        CompoundTag tag = ShopLedger.compoundOrEmpty(nbt, TAG_ORDERS, "orderAttributes.orders");
        for (String key : tag.getAllKeys()) {
            if (!tag.contains(key, Tag.TAG_STRING)) {
                LOGGER.error("[mrb] 订单属性条目类型不符跳过 key={}（期望串，实为 {}）：读取会静默装空串，F-7990 留痕",
                        key, tag.get(key));
                continue;
            }
            jobByOrder.put(key, tag.getString(key));
        }
    }
}
