package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 数据附件类型注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>载体纪律（定稿批 §五，2026-11-26）：账本四账+PrecookTargets+两阈值+翻译记录表统一挂
 * OTC 打单机 OrderMachineBlockEntity 数据附件——附件类型是全局键（任何 IAttachmentHolder
 * 均可挂，注册不按 holder 类型），NeoForge 21.1.251 一切 BE extends AttachmentHolder。
 * 附件变更后调用方须对打单机 setChanged() 标脏（持久化纪律）。附件类型现役三件=shop_ledger
 * +precook_targets+shop_rules（判断书-R1 T8/[7] 订正——shop_rules=F-9262/D-2 案 B 第三
 * 附件在役），随消费批增量注册；注册管=初批建成（R2-fix 主题 H② 现时态订正）。</p>
 */
public final class ModAttachments {

    private ModAttachments() {
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MaidRestaurantBusiness.MOD_ID);

    /**
     * 店务账本（四账节，INBTSerializable 随 BE 存档——V4.1 SHOP_LEDGER 直迁形态：
     * AttachmentType.serializable(Supplier)；读写点=OTC OrderMachineBlockEntity（打单机=
     * 店的账本锚点），拆机=账随机器失（R9#11）。附件变更后调用方须打单机 setChanged()
     * 标脏（BE 附件持久化纪律）。
     */
    public static final Supplier<AttachmentType<ShopLedger>> SHOP_LEDGER =
            ATTACHMENT_TYPES.register("shop_ledger", () -> AttachmentType.serializable(ShopLedger::new).build());

    /**
     * 预制保库存 N 表（WP4——机制 2/6：常备菜清单载体=打单机附件，排班表=编辑视图 WP7；
     * V4.1 PRECOOK_TARGETS 直迁形态，PrecookTargets=domain INBTSerializable 纯件）。
     * 附件变更后调用方须打单机 setChanged() 标脏（BE 附件持久化纪律，类注同款）。
     */
    public static final Supplier<AttachmentType<com.icewolf.maidrestaurant.business.domain.PrecookTargets>> PRECOOK_TARGETS =
            ATTACHMENT_TYPES.register("precook_targets",
                    () -> AttachmentType.serializable(com.icewolf.maidrestaurant.business.domain.PrecookTargets::new).build());

    /**
     * 店面规则（F-9262/D-2 真机清偿批——洗碗下限阈值载体=打单机附件案 B；随消费批增量
     * 注册纪律第二件。ShopRules=domain INBTSerializable 纯件。附件变更后调用方须打单机
     * setChanged() 标脏（BE 附件持久化纪律，类注同款）。
     */
    public static final Supplier<AttachmentType<com.icewolf.maidrestaurant.business.domain.ShopRules>> SHOP_RULES =
            ATTACHMENT_TYPES.register("shop_rules",
                    () -> AttachmentType.serializable(com.icewolf.maidrestaurant.business.domain.ShopRules::new).build());
}
