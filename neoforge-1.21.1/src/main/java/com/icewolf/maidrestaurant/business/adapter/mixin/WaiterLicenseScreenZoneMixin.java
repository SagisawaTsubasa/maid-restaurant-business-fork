package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.mastermarisa.maid_restaurant.client.gui.widget.IconButton;
import com.mastermarisa.maid_restaurant.client.gui.widget.ImageData;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSummary;
import com.mastermarisa.maid_restaurant.item.WaiterLicenseItem;
import com.mastermarisa.maid_restaurant.network.NetworkHandler;
import com.mastermarisa.maid_restaurant.network.message.SelectZoneMessage;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 侍者执照屏划区行注入（055 适配批 A-4 客户端件，计划书 §3 A-4②；可行性报告 mixin 清单
 * #2「必须」路径）：宿主=0.5.5 {@code WaiterLicenseScreen}（全文 85 行实证：ModScreen 子类、
 * RestaurantKeySelector 换绑店 widget init :43-48/render :54-57/mouseClicked :63-66 现役，
 * 面板 176x190）。注入三面：
 * <ul>
 * <li><b>init TAIL</b>：加单行 cuboid/pointset 按钮（照抄 ChefLicenseScreen init :67-88
 *     IconButton 构造形态——ImageData 厨师执照 cuboid/pointset 纹理复用=通用图形非厨师
 *     执照专属资源）；行位 y=50（chef 行距形态，选择器占 topPos+15..29 下方零重叠）。
 *     055d 单区化：行标签弃前置 {@code slot.labelKey()}（「储存区/备餐区」文案根源）换
 *     fork 自有键 {@code gui.mrb.zone.workspace}（zh_cn「工作区」/en_us "Workspace"，
 *     fork lang 两文件补键）。</li>
 * <li><b>render TAIL</b>：槽标签+zone 摘要+按钮帧定位/渲染/tooltip 透传（照抄 ChefLicenseScreen
 *     render :91-141 形态裁形——ZoneStorage.get(stack,slot) stack 通用 :15-23 实证，
 *     ZoneSummary.shortSummary 原生）；leftPos/topPos/license @Shadow（宿主 init :42-43 赋值
 *     /:33 final 字段，render 晚于 init 零竞态——状态配对）。</li>
 * <li><b>mouseClicked HEAD cancellable</b>：按钮命中即消费（照抄 ChefLicenseScreen :150-161
 *     循环形态），未命中 fallthrough 宿主选择器/super 链原样。</li>
 * </ul>
 * 发包=single {@link SelectZoneMessage}(slot,action)（NetworkHandler.sendToServer :67-68 public
 * static 实证；SelectZoneMessage 已在前置 NetworkHandler.register 注册 playToServer :47——通道
 * 复用合法零注册工作=可行性 §3c），发后 onClose（ChefLicenseScreen.select :189-192 同形）。
 * 服务端 start 门=instanceof IZoneHolder+supportsZone（ZoneSelectionHandler.start :28）——
 * {@link WaiterLicenseItemZoneMixin} 注入后自动过门，本屏单行=supportsZone 对齐零死按钮
 * （可行性 §4b；0.5.5-W1 换段后点行强制 WORK 语义）。R2：服务端从主手取 stack——手持执照点按（与厨师执照原生一致，屏不复制
 * 该提示=原生同缺省）。R5：zone 写回客户端组件同步滞后=前置原生同款瑕疵，对齐不修。
 * <p>护栏（T7/F-9356——本仓 mixin catch(Throwable) 家族 35/35 收口）：三回调体全包裹，
 * 降级=init 不建行/render 不画该行/click 不消费（cir 不动落回宿主选择器链）；client 无
 * RuntimeState=节流门用实例字段 mrb$lastGuardLogAt（屏实例每次开屏新建，逐帧渲染只跑
 * 在本实例上；1s 间隔 slf4j ERROR——OrderMachineScreenMixin 同族形态），非静默。
 * R7：本包=mixin 配置声明包整包禁区。
 */
@Mixin(com.mastermarisa.maid_restaurant.client.gui.screen.WaiterLicenseScreen.class)
public abstract class WaiterLicenseScreenZoneMixin extends Screen {

    @Shadow
    private int leftPos;

    @Shadow
    private int topPos;

    @Shadow
    @Final
    private ItemStack license;

    /** 055d 单区化（用户拍板 2026-12-05）+0.5.5-W1 真 WORK 段批换段：侍者执照设计上只有
     * 一段=工作区——屏控件收敛单行 WORK（原单行 PREP 退役，用户裁「真 WORK 段非改名」）；
     * 读写配对 R18 五面同步（zoneSlots/强制段/waiterWorkZone/本屏 MRB$SLOTS/overlay
     * SLOTS）；发布注记=老区 PREP 键下旧区失效，重画一次。 */
    @Unique
    private static final ZoneSlot[] MRB$SLOTS = {ZoneSlot.WORK};

    /** 行 y（chef 屏 ROWS 形态裁单行；面板 190 高，选择器下方零重叠）。 */
    @Unique
    private static final int[] MRB$ROW_Y = {50};

    @Unique
    private static final ImageData MRB$CUBOID_ICON =
            new ImageData("textures/gui/chef_license/cuboid.png", 0, 0, 16, 16, 16, 16);

    @Unique
    private static final ImageData MRB$CUBOID_ICON_HOVERED =
            new ImageData("textures/gui/chef_license/cuboid_hovered.png", 0, 0, 18, 18, 18, 18);

    @Unique
    private static final ImageData MRB$POINTSET_ICON =
            new ImageData("textures/gui/chef_license/pointset.png", 0, 0, 16, 16, 16, 16);

    @Unique
    private static final ImageData MRB$POINTSET_ICON_HOVERED =
            new ImageData("textures/gui/chef_license/pointset_hovered.png", 0, 0, 18, 18, 18, 18);

    @Unique
    private final List<IconButton> mrb$buttons = new ArrayList<>();

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/WaiterLicenseScreenZone");

    /** 护栏节流门（T7/F-9356——client 无 RuntimeState；屏实例一次开屏一个=实例字段够用，
     * 逐帧渲染只跑在本实例上；随屏实例回收，无注销面）。 */
    @Unique
    private long mrb$lastGuardLogAt = 0L;

    protected WaiterLicenseScreenZoneMixin() {
        super(Component.empty());
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void mrb$addZoneRows(CallbackInfo ci) {
        try {
            this.mrb$buttons.clear();
            for (ZoneSlot slot : MRB$SLOTS) {
                this.mrb$buttons.add(new IconButton(new Rectangle(0, 0, 16, 16),
                        MRB$CUBOID_ICON, MRB$CUBOID_ICON_HOVERED,
                        Component.translatable("gui.maid_restaurant.zone.select_cuboid"),
                        () -> this.mrb$select(slot, SelectZoneMessage.Action.CUBOID)));
                this.mrb$buttons.add(new IconButton(new Rectangle(0, 0, 16, 16),
                        MRB$POINTSET_ICON, MRB$POINTSET_ICON_HOVERED,
                        Component.translatable("gui.maid_restaurant.zone.select_pointset"),
                        () -> this.mrb$select(slot, SelectZoneMessage.Action.POINTSET)));
            }
        } catch (Throwable t) {
            // 护栏（T7/F-9356 本仓 mixin catch 家族）：降级=不建行（开屏一次事件级；cir 不动=宿主链零触碰）
            this.mrb$throttledGuardError("add-zone-rows", t);
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void mrb$renderZoneRows(GuiGraphics graphics, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        try {
            ItemStack license = this.mrb$displayLicense();
            for (int i = 0; i < MRB$SLOTS.length; i++) {
                int y = this.topPos + MRB$ROW_Y[i];
                Component label = Component.translatable("gui.mrb.zone.workspace");
                int labelX = this.leftPos + 41 - this.font.width(label) / 2;
                int labelY = y + 8 - 9 / 2;
                graphics.drawString(this.font, label, labelX, labelY, -1, false);
                AbstractZone zone = ZoneStorage.get(license, MRB$SLOTS[i]);
                if (zone != null) {
                    Component value = ZoneSummary.shortSummary(zone).copy();
                    labelX = this.leftPos + 96 - this.font.width(value) / 2;
                    labelY = y + 9 - 9 / 2;
                    graphics.drawString(this.font, value, labelX, labelY, -3418113, false);
                }
                this.mrb$buttons.get(i * 2).frame.setLocation(this.leftPos + 134, y);
                this.mrb$buttons.get(i * 2 + 1).frame.setLocation(this.leftPos + 152, y);
            }
            this.mrb$buttons.forEach(button -> button.render(graphics, mouseX, mouseY));
            this.mrb$buttons.forEach(button -> button.tryRenderTooltip(graphics, mouseX, mouseY));
        } catch (Throwable t) {
            // 护栏（T7/F-9356 本仓 mixin catch 家族）：降级=本帧不画该行（ZoneStorage.get 坏执照
            // NBT 可抛——P2 定级链）；逐帧回调=节流 ERROR 防刷屏
            this.mrb$throttledGuardError("render-zone-rows", t);
        }
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"), cancellable = true)
    private void mrb$clickZoneButtons(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        try {
            for (IconButton iconButton : this.mrb$buttons) {
                if (iconButton.onMouseClicked(mouseX, mouseY, button)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        } catch (Throwable t) {
            // 护栏（T7/F-9356 本仓 mixin catch 家族）：降级=不消费（cir 不动——落回宿主选择器/super 链）
            this.mrb$throttledGuardError("click-zone-buttons", t);
        }
    }

    /** 护栏节流 ERROR（1s 间隔——client 无 RuntimeState，OrderMachineScreenMixin 同族形态）。 */
    @Unique
    private void mrb$throttledGuardError(String cbName, Throwable t) {
        long now = System.currentTimeMillis();
        if (now - this.mrb$lastGuardLogAt >= 1000L) {
            this.mrb$lastGuardLogAt = now;
            MRB$LOGGER.error("[mrb] 侍者执照屏划区行异常拦截（1s 节流——降级动作已随 catch 臂）：callback={}",
                    cbName, t);
        }
    }

    /** 划区发包（ChefLicenseScreen.select :189-192 同形——发后关屏，选区态由服务端 start 落执照 NBT）。 */
    @Unique
    private void mrb$select(ZoneSlot slot, SelectZoneMessage.Action action) {
        NetworkHandler.sendToServer(new SelectZoneMessage(slot, action));
        this.onClose();
    }

    /** 划区读面栈（宿主 currentLicense :80-85 私有同构复制——主手优先、构造栈兜底；展示面用，
     * 划区写面走服务端主手=R2 已注）。 */
    @Unique
    private ItemStack mrb$displayLicense() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack held = player.getMainHandItem();
            if (held.getItem() instanceof WaiterLicenseItem) {
                return held;
            }
        }
        return this.license;
    }
}
