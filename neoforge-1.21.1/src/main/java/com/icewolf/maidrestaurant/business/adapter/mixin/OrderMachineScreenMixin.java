package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.screen.OrderMachineScreen;
import com.icewolf.maidrestaurant.business.presentation.CollectBarClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 收款栏 client 注入（WP5 A 路线——V4.1 OrderMachineScreenMixin 直迁；规格=wiki 0.5.2
 * mixin 树「OrderMachineScreen 打单机界面画收款栏」存活 3 之一）：OTC OrderMachineScreen
 * init TAIL 侧栏追加收款按钮（布局复刻 OTC init 同式常量：upgrade/toggle/rank/rename 侧栏
 * 纵序；oc$ 公开访问器取 GUI 基准——OTC 1.3.6 :232-247 四访问器 public 实证），containerTick
 * 刷标签。逻辑全在 presentation.CollectBarClient（本类=注入壳，无业务）。
 * fallback=存钱罐不触发（A 路线已定⑪）。
 */
@Mixin(targets = "cn.breezeth.ordertocook.screen.OrderMachineScreen", remap = false)
public abstract class OrderMachineScreenMixin {

    @Unique
    private Button mrb$collectButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void mrb$addCollectBar(CallbackInfo ci) {
        OrderMachineScreen self = (OrderMachineScreen) (Object) this;
        int btnW = 60;
        int btnH = 20;
        int x = self.oc$getGuiLeft();
        int y = self.oc$getGuiTop();
        int bx = x + self.oc$getBackgroundWidth() + 8; // OTC getSidePanelX 同式（:241-243 private——同式计算替代）
        int by = y + 20;                               // upgrade 基线（OTC init :53）
        int ry = (by + btnH + 4) + Math.round(btnH * 1.5f); // rank（toggle 之后，OTC :60-67）
        int ny = ry + btnH + 4;                        // rename（OTC :74）
        int cy = ny + btnH + 4 + 18 + 20 + 2;          // rename 输入框(18)+确认行(14+余量)下方
        CollectBarClient.resetForScreenInit(); // pending 生命周期起点——清上一店残留；先于按钮文案快照（首帧即 PENDING 态）
        this.mrb$collectButton = Button.builder(
                        Component.literal(CollectBarClient.buttonLabel()),
                        b -> CollectBarClient.sendCollect())
                .bounds(bx, cy, btnW, btnH).build();
        // addRenderableWidget 声明在父类 Screen（@Shadow 不解析继承方法——V4.1 client 冒烟门
        // 实证）：经 @Invoker 接口（ScreenWidgetInvoker→Screen 宿主）强转调用
        ((ScreenWidgetInvoker) (Object) this).mrb$invokeAddRenderableWidget(this.mrb$collectButton);
        CollectBarClient.sendQuery(); // 开屏查询（S2C 回推标签首刷）
    }

    @Inject(method = "containerTick", at = @At("TAIL"))
    private void mrb$refreshCollectBar(CallbackInfo ci) {
        if (this.mrb$collectButton != null) {
            this.mrb$collectButton.setMessage(Component.literal(CollectBarClient.buttonLabel()));
        }
    }
}
