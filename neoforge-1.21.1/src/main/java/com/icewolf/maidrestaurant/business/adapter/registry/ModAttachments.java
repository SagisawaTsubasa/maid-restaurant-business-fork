package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 数据附件类型注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>载体纪律（定稿批 §五，2026-11-26）：账本四账+PrecookTargets+两阈值+翻译记录表统一挂
 * OTC 打单机 OrderMachineBlockEntity 数据附件——附件类型是全局键（任何 IAttachmentHolder
 * 均可挂，注册不按 holder 类型），NeoForge 21.1.251 一切 BE extends AttachmentHolder。
 * 附件变更后调用方须对打单机 setChanged() 标脏（持久化纪律）。附件类型随 WP3 账本四账落；
 * WP1 只建注册管。</p>
 */
public final class ModAttachments {

    private ModAttachments() {
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MaidRestaurantBusiness.MOD_ID);
}
