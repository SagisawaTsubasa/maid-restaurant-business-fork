package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.mastermarisa.maid_restaurant.data.zone.ZoneSelection;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.item.IZoneHolder;
import com.mastermarisa.maid_restaurant.item.WaiterLicenseItem;
import com.mastermarisa.maid_restaurant.item.ZoneSelectionHandler;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 侍者执照 zone 能力注入（055 适配批 A-4——Bug 2 码面修，计划书 §3 A-4；用户裁 2026-12-03
 * 「mixin 让前置 WaiterLicenseItem 实现 IZoneHolder」）：宿主=0.5.5
 * {@code WaiterLicenseItem}（全文 40 行实证：仅 ctor/use :22-33 开屏/appendHoverText :35-38，
 * 无 zoneSlots/onItemUseFirst/isFoil/useOn——forge 1.20.1 线 javap 同形，SRG 名属 loader 线
 * 差异）。注入三面：
 * <ul>
 * <li><b>接口注入</b>：{@code implements IZoneHolder}（合并进宿主接口表——sponge-mixin 标准语义，
 *     仓内先例 DishwasherBlockEntityMixin implements MrbDishwasherExt :43-44）；zoneSlots()=
 *     {WORK} 单段（0.5.5-W1 侍者执照真 WORK 段批——原 {STORAGE,PREP} 子集退役，用户裁
 *     「非 PREP 改名=真 WORK 段」；fork 消费面=OtcFaces.waiterWorkZone 单源读 WORK 段
 *     〔写读配对 R18 五面：本集合/ZoneSelectionSlotForceMixin 强制段/waiterWorkZone/
 *     WaiterLicenseScreenZoneMixin MRB$SLOTS/WaiterZoneOverlayRenderer SLOTS〕，
 *     AREA=补货单专属语义污染不加，子集外槽=死按钮/语义冲突不加）。supportsZone
 *     不写=IZoneHolder default（0.5.5 IZoneHolder.java:9-11 基于 zoneSlots().contains）自动生效，
 *     选区唯一门 ZoneSelectionHandler.start :28（instanceof IZoneHolder）注入后自动过。</li>
 * <li><b>use HEAD 选区分流</b>：isSelecting 时镜像 ChefLicenseItem.use :44-49 形态（服务端
 *     onUseAir(stack,player)+sidedSuccess——0.5.5 ChefLicenseItem.java:44-49 实证签名）；为假
 *     不 cancel，宿主原「开 WaiterLicenseScreen」行为原样保留（不破坏原行为=可行性 §2c）。</li>
 * <li><b>onItemUseFirst 新增 override</b>：宿主无此方法（Item 虚方法）——mixin 类声明同签名
 *     public 方法合并为宿主新 override（可行性 §2c/§3a 标准手法），委托
 *     {@link ZoneSelectionHandler#onUseBlock}（本体按 main-hand+isSelecting+side 自守卫 :34-79）。
 *     无 @Unique：宿主未来原生加同名方法时 defaultRequire=1 硬报错（可发现性优先=可行性 R6）。</li>
 * </ul>
 * shortcut: isFoil 选区发光未注入（宿主无 isFoil 方法可挂注入点；合并式新增无法干净委托
 * Item.isFoil 原语义，视觉反馈非功能面——升级宿主原生实现 isFoil 或有真机反馈需求时补）,
 * A-4 审查/真机清单反馈时升级
 *
 * <p>服务端链零改动可达：SelectZoneMessage 服务端 handle 取主手→start 接口判定
 * （0.5.5 SelectZoneMessage.java:32-46/:47 注册实证）；划区须手持执照（R2 服务端主手约束，
 * 与厨师执照原生一致）。客户端 UI 入口=WaiterLicenseScreenZoneMixin（本包 client 节）。
 * R7：本包=mixin 配置声明包整包禁区。</p>
 */
@Mixin(WaiterLicenseItem.class)
public abstract class WaiterLicenseItemZoneMixin implements IZoneHolder {

    @Unique
    private static final Set<ZoneSlot> MRB$ZONE_SLOTS =
            Collections.unmodifiableSet(EnumSet.of(ZoneSlot.WORK));

    @Override
    @Unique
    public Set<ZoneSlot> zoneSlots() {
        return MRB$ZONE_SLOTS;
    }

    /**
     * 选区分流（use HEAD cancellable——可行性 §2c 挂点 1）：仅 isSelecting 臂 cancel 走
     * 原生 onUseAir 收尾/取消语义；非选区臂零触碰（原开屏 fallthrough）。
     */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void mrb$zoneSelectUse(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack stack = player.getItemInHand(hand);
        if (ZoneSelection.isSelecting(stack)) {
            if (!level.isClientSide()) {
                ZoneSelectionHandler.onUseAir(stack, player);
            }
            cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, level.isClientSide()));
        }
    }

    /**
     * 选区中右键方块选点（新增 override 合并——可行性 §2c 挂点 2）：全委托原生 onUseBlock
     * （主手/选区态/侧自守卫；shift 取消、超距 320 格拒、点集 toggle 语义全原生承载）。
     */
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return ZoneSelectionHandler.onUseBlock(stack, context);
    }
}
