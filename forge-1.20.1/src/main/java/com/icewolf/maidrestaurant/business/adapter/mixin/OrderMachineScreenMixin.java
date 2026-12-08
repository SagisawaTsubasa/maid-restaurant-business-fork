package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.client.CollectBarClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 收款栏 client 注入壳（WP5 A 路线——V4.1 OrderMachineScreenMixin@6b26e71 换形直迁）：
 * OTC OrderMachineScreen init TAIL 侧栏追加收款按钮+containerTick TAIL 刷标签。逻辑全在
 * adapter.client.CollectBarClient（F-9333 迁位同步——原 presentation 位=全树唯一反向边
 * 消解；本类=注入壳，无业务）。fallback=存钱罐不触发（A 路线
 * 已定⑪）。
 *
 * <p>布局公式（OTC Forge 1.3.6 jar init 字节码+LineNumberTable 实证——与 Neo 1.21.1 同构
 * 四键侧栏 upgrade/toggle/rank/rename，btnW=60/btnH=20，upgrade y=top+20，toggle=+btnH+4，
 * rank=+round(btnH*1.5)，rename=+btnH+4；Forge 版 rename 输入框为按键后动态面〔init 四键
 * 无 EditBox 常驻，字节码实证〕，collect=rename 下方一格=renameY+btnH+4）。坐标基准=
 * getGuiLeft/getGuiTop/getXSize——Forge 增补公开 getter（1.20.1 srg jar javap 实证生产保
 * mojmap 名，零 refmap 面；V4.1 oc$ accessor 形态随 1.21.1 公开面差异退役）。
 *
 * <p>addRenderableWidget=protected 且声明在父类 Screen（1.20.1 mapped jar javap 实证）——
 * @Shadow 不解析继承方法（V4.1 client 冒烟门教训），经 {@link ScreenWidgetInvoker}
 * @Invoker 接口强转调用（refmap 裸名键格式=TLM refmap 真件 invoker 条目实证）。R6 注解
 * 归位：本类 @Inject×2 对处理器×2，Invoker 归 ScreenWidgetInvoker。
 *
 * <p>refmap owner 真值（WP5-R1 判断书 T1——生产 apply 必崩面订正）：Mixin 0.8.5 运行时
 * 无条件消费 refmap，MemberInfo.attach 要求 owner=宿主类本体——本类两条目（init m_7856_/
 * containerTick m_181908_）owner=cn.breezeth.ordertocook.screen.OrderMachineScreen（曾误写
 * 父类 Screen/AbstractContainerScreen=客户端首次开屏 TargetNotSupportedException 根因）；
 * remap=false 标志仅 AP 期语义（运行时无消费面），保留不动。
 */
@Mixin(targets = "cn.breezeth.ordertocook.screen.OrderMachineScreen", remap = false)
public abstract class OrderMachineScreenMixin {

    @Unique
    private Button mrb$collectButton;

    @Inject(method = "init()V", at = @At("TAIL"))
    private void mrb$addCollectBar(CallbackInfo ci) {
        cn.breezeth.ordertocook.screen.OrderMachineScreen self =
                (cn.breezeth.ordertocook.screen.OrderMachineScreen) (Object) this;
        int btnW = 60;
        int btnH = 20;
        int bx = self.getGuiLeft() + self.getXSize() + 8; // OTC getSidePanelX 同式（反编译 :arg+imageWidth+8）
        int uy = self.getGuiTop() + 20;                    // upgrade 基线（OTC init 同式）
        int ty = (uy + btnH + 4);                          // toggle
        int ry = ty + btnH + 4 + Math.round(btnH * 1.5f);  // rank（OTC 同式）
        int nyy = ry + btnH + 4;                           // rename
        int cy = nyy + btnH + 4;                           // collect=rename 下方一格
        CollectBarClient.resetForScreenInit(); // F-8169：pending 生命周期起点——清上一店残留；F-8176①：先于按钮文案快照
        this.mrb$collectButton = Button.builder(
                        Component.literal(CollectBarClient.buttonLabel()),
                        b -> CollectBarClient.sendCollect())
                .bounds(bx, cy, btnW, btnH).build();
        // addRenderableWidget 声明在父类 Screen（@Shadow 不解析继承方法）：经 @Invoker 接口强转调用
        ((ScreenWidgetInvoker) (Object) this).mrb$invokeAddRenderableWidget(this.mrb$collectButton);
        CollectBarClient.sendQuery(); // 开屏查询（S2C 回推标签首刷）
    }

    @Inject(method = "containerTick()V", at = @At("TAIL"))
    private void mrb$refreshCollectBar(CallbackInfo ci) {
        if (this.mrb$collectButton != null) {
            this.mrb$collectButton.setMessage(Component.literal(CollectBarClient.buttonLabel()));
        }
    }
}
