package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.domain.RuntimeState;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 侍者执照 zone 能力注入（T1 A-4 五配对面之一——055 适配批 A-4/W1 同面直迁 Neo 51c766d
 * 终态 @ 2026-12-08；用户裁 2026-12-03「mixin 让前置 WaiterLicenseItem 实现 IZoneHolder」；
 * 055e-W1 换段=zoneSlots={WORK} 真工作区段）：宿主=0.5.5-1.20.1
 * {@code WaiterLicenseItem}（官方 jar javap 实证：ctor/use〔m_7203_ SRG——release jar
 * vanilla-override 命名〕/appendHoverText，无 zoneSlots/onItemUseFirst——与 Neo 侧 javadoc
 * 「forge 1.20.1 线 javap 同形」实证一致）。注入三面：
 * <ul>
 * <li><b>接口注入</b>：{@code implements IZoneHolder}（sponge-mixin 标准语义）；zoneSlots()=
 *     {WORK} 单段（W1 真 WORK 段批；fork 消费面=OtcFaces.waiterWorkZone 单源读 WORK 段，
 *     写读配对 R18 五面：本集合/ZoneSelectionSlotForceMixin 强制段/waiterWorkZone/
 *     WaiterLicenseScreenZoneMixin MRB$SLOTS/WaiterZoneOverlayRenderer SLOTS）。
 *     supportsZone 不写=IZoneHolder default 自动生效，选区唯一门 ZoneSelectionHandler.start
 *     （instanceof IZoneHolder）注入后自动过。</li>
 * <li><b>use HEAD 选区分流</b>：主手门+isSelecting 时镜像 ChefLicenseItem.use 形态
 *     （含主手门=F-9357；服务端 onUseAir+sidedSuccess）；非主手/为假不 cancel，宿主原
 *     「开 WaiterLicenseScreen」行为原样保留。refmap=「use」→m_7203_ 手工同步（AP 否决
 *     面先例，Wp4 钉REFMAP 键面对拍）。</li>
 * <li><b>onItemUseFirst 新增 override</b>：宿主无此方法（IForgeItem 接口 default——官方
 *     mapped jar javap net/minecraftforge/common/extensions/IForgeItem 字节含
 *     onItemUseFirst 实证）——mixin 类声明同签名 public 方法合并为宿主新 override，委托
 *     {@link ZoneSelectionHandler#onUseBlock}（本体按 main-hand+isSelecting+side 自守卫）。
 *     无 @Unique：宿主未来原生加同名方法时 defaultRequire=1 硬报错（可发现性优先）。</li>
 * </ul>
 *
 * <p>护栏（本仓 mixin catch(Throwable) 家族——T2 批C 三只 zone mixin 注入回调护栏随本件
 * 兑现申报）：注入回调体全包裹，降级=cir 不动放行宿主 use（副手/非选区语义零改）；服务端
 * catch 走 RuntimeState.shouldLog 1200t 节流 ERROR（键带维度），客户端事件级直接 ERROR
 * 非静默。onItemUseFirst 降级=PASS（vanilla Item.useOn 本就 PASS）。
 * shortcut: isFoil 选区发光未注入（宿主 release jar 无 isFoil 可挂注入点；视觉反馈非功能
 * 面——升级宿主原生实现或有真机反馈需求时补）, A-4 审查/真机清单反馈时升级。
 *
 * <p>服务端链零改动可达：SelectZoneMessage 服务端 handle 取主手→start 接口判定；划区须
 * 手持执照（服务端主手约束，与厨师执照原生一致）。客户端 UI 入口=
 * WaiterLicenseScreenZoneMixin（client 节）。R7：本包=mixin 配置声明包整包禁区。</p>
 */
@Mixin(WaiterLicenseItem.class)
public abstract class WaiterLicenseItemZoneMixin implements IZoneHolder {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/WaiterLicenseItemZoneMixin");

    @Unique
    private static final Set<ZoneSlot> MRB$ZONE_SLOTS =
            Collections.unmodifiableSet(EnumSet.of(ZoneSlot.WORK));

    @Override
    @Unique
    public Set<ZoneSlot> zoneSlots() {
        return MRB$ZONE_SLOTS;
    }

    /**
     * 选区分流（use HEAD cancellable——挂点 1）：仅 isSelecting 臂 cancel 走原生 onUseAir
     * 收尾/取消语义；非选区臂零触碰（原开屏 fallthrough）。
     */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void mrb$zoneSelectUse(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (hand != InteractionHand.MAIN_HAND) {
            return; // F-9357 主手门：副手落回宿主 use（门序=ChefLicenseItem.use 形）
        }
        try {
            ItemStack stack = player.getItemInHand(hand);
            if (ZoneSelection.isSelecting(stack)) {
                if (!level.isClientSide) {
                    ZoneSelectionHandler.onUseAir(stack, player);
                }
                cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, level.isClientSide));
            }
        } catch (Throwable t) {
            // 护栏（本仓 mixin catch 家族）：退化=cir 不动放行宿主 use（原开屏行为）；错误必须响
            if (level.isClientSide) {
                MRB$LOGGER.error("[mrb] 侍者执照选区分流异常拦截（客户端事件级——退化=放行宿主开屏）", t);
            } else if (RuntimeState.get().shouldLog(
                    level.dimension().location() + "|mixin|waiter-license-zone-use|guard",
                    level.getGameTime(), 1200L)) {
                MRB$LOGGER.error("[mrb] 侍者执照选区分流异常拦截（退化=放行宿主开屏）", t);
            }
        }
    }

    /**
     * 选区中右键方块选点（新增 override 合并——挂点 2）：全委托原生 onUseBlock（主手/选区
     * 态/侧自守卫；shift 取消、超距拒、点集 toggle 语义全原生承载）。
     */
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        try {
            return ZoneSelectionHandler.onUseBlock(stack, context);
        } catch (Throwable t) {
            // 护栏（本仓 mixin catch 家族）：降级=PASS（vanilla Item.useOn 本就 PASS）；错误必须响
            Level lv = context.getLevel();
            if (lv.isClientSide) {
                MRB$LOGGER.error("[mrb] 侍者执照选区选点异常拦截（客户端事件级——退化=PASS）", t);
            } else if (RuntimeState.get().shouldLog(
                    lv.dimension().location() + "|mixin|waiter-license-zone-block|guard",
                    lv.getGameTime(), 1200L)) {
                MRB$LOGGER.error("[mrb] 侍者执照选区选点异常拦截（退化=PASS）", t);
            }
            return InteractionResult.PASS;
        }
    }
}
