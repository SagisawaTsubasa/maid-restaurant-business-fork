package com.icewolf.maidrestaurant.business.domain.ledger;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 客位账（四账之三）——顾客在场状态（V4.1 直迁；机制 8 wiki 0.5.4）。
 *
 * <p>口径：在场=订单 ID→顾客名。座位占用不记——OTC 自管座位（TAG_CHAIR_SEAT*，
 * 风险清障案③锚点澄清：0.4 设计不管座位），fork 侧无座位语义字段。</p>
 *
 * <p>V5 写入面：订单生命周期 ACCEPTED（堂食单接单即刷客，LedgerEventRouter 入口 3——
 * delivery 单无随单客户不入账）；清账=COMPLETED/EXPIRED 随单清账。walk-in 到店客
 * （无 ACCEPTED 事件）写入面=WP6 迎宾任务接线。</p>
 */
final class GuestLedger implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + GuestLedger.class.getSimpleName());

    private static final String TAG_PRESENT = "present";

    /** 在场分录：订单 ID→顾客名。 */
    private final Map<String, String> present = new LinkedHashMap<>();

    /** 到场入账（同名单重写顾客名为幂等形态——接单重放不重复占位）。 */
    void arrive(String orderId, String customerName) {
        if (orderId == null || orderId.isEmpty() || customerName == null || customerName.isEmpty()) {
            return;
        }
        present.put(orderId, customerName);
    }

    /** 离场清账：返回是否实际移除（幂等二次 false）。 */
    boolean depart(String orderId) {
        return present.remove(orderId) != null;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        CompoundTag tag = new CompoundTag();
        present.forEach(tag::putString);
        root.put(TAG_PRESENT, tag);
        return root;
    }

    /**
     * 反序列化（F-7990 判型围栏，口径见 EarningLedger.deserializeNBT 注）：getString 对
     * 「键存在但非串」静默装空串（contains(key,8) 判定）——判型不符 ERROR 留痕后跳过。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        present.clear();
        CompoundTag tag = ShopLedger.compoundOrEmpty(nbt, TAG_PRESENT, "guests.present");
        for (String key : tag.getAllKeys()) {
            if (!tag.contains(key, Tag.TAG_STRING)) {
                LOGGER.error("[mrb] 客位条目类型不符跳过 key={}（期望串，实为 {}）：读取会静默装空串，F-7990 留痕",
                        key, tag.get(key));
                continue;
            }
            present.put(key, tag.getString(key));
        }
    }
}
