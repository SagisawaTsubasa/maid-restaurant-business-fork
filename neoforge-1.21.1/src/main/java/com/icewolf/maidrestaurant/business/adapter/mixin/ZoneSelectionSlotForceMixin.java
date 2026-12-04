package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.item.ChefLicenseItem;
import com.mastermarisa.maid_restaurant.item.WaiterLicenseItem;
import com.mastermarisa.maid_restaurant.item.ZoneSelectionHandler;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 画区写侧单点（工作区批 C-1①——「识别面单源工作区」用户拍板 2026-12-04，计划书 §3 C-1
 * 定稿形态写侧腿）：宿主=0.5.5 {@code ZoneSelectionHandler.start}（全文 125 行实证：
 * :27-32=唯一 start 入口，:28 supportsZone 闸用原 slot 实参，:29=宿主内 {@code ZoneSelection.start}
 * 调用恰 1 处=本注入唯一目标；:100-104 finish 读 select.target 写段=强制段自然落卡，finish
 * 原体零触碰）。{@code @ModifyArg} 改写 :29 ZoneSelection.start 的 slot 实参（调用点唯一）：
 * <ul>
 * <li><b>厨师执照→WORK</b>：ZONE_SLOTS={WORK,STORAGE,PREP} 三段全集（0.5.5 ChefLicenseItem
 *     :22 实证）——画区屏三行按钮全过闸（supportsZone 对任意行恒真，ChefLicenseScreen ROWS
 *     :42 三行硬编码实证），用户点哪行都强制落 WORK=画一次全店生效；PREP/STORAGE 物品段
 *     保持空（快照腿=CHEF_INFO 三段同区运行时引用，物品 NBT 不镜像）。</li>
 * <li><b>侍者执照→PREP</b>：fork 注入 zoneSlots={STORAGE,PREP} 无 WORK 段
 *     （{@link WaiterLicenseItemZoneMixin} MRB$ZONE_SLOTS 实证）——fork 侍者屏两行
 *     （WaiterLicenseScreenZoneMixin MRB$SLOTS）supportsZone 恒真，点哪行强制 PREP=
 *     与读侧 OtcFaces.waiterWorkZone 单源写读闭环。</li>
 * <li><b>非执照类原参直通</b>：补货卡 AREA 段（0.5.5 RestockOrderItem :43 ZONE_SLOTS=
 *     Set.of(AREA) 实证——立项草稿「补货卡非 IZoneHolder 天然排除」误断已纠，显式执照类
 *     判定必须）等其余 IZoneHolder 语义零触碰。</li>
 * </ul>
 * supportsZone 闸零触碰=用户可达输入域内恒真（屏按钮集⊆zoneSlots），执照不支持段的发包
 * （作弊面）=闸原样拒——强制不放大权限面。判据=显式执照类 instanceof 双保险（IZoneHolder
 * 泛判会误伤补货卡）。@ModifyArg=本仓首例（计划书 C-1 定稿形态用户拍板——首实例 @Redirect
 * 提案按定稿否弃）；宿主方法 static→handler static（mixin 纪律）。落盘件=常驻件
 * （mixins.json mixins 节+钉P8f2 精确集 14→16 同批）。R7：本包=mixin 配置声明包整包禁区。
 */
@Mixin(ZoneSelectionHandler.class)
public class ZoneSelectionSlotForceMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/ZoneSlotForce");

    @ModifyArg(
            method = "start(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSlot;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSelection;start(Lnet/minecraft/world/item/ItemStack;Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSlot;Z)V"))
    private static ZoneSlot mrb$forceZoneSlot(ItemStack stack, ZoneSlot slot, boolean pointset) {
        try {
            if (stack.getItem() instanceof ChefLicenseItem) {
                return ZoneSlot.WORK;
            }
            if (stack.getItem() instanceof WaiterLicenseItem) {
                return ZoneSlot.PREP;
            }
        } catch (Throwable t) {
            // 错误必须响：强制面异常回落原实参=前置原生语义（用户所点段）——节流留痕非静默
            MRB$LOGGER.error("[mrb] 画区强制段判定异常，回落原实参：slot={}", slot, t);
        }
        return slot;
    }
}
