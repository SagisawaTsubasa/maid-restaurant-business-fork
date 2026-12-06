package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.screen.OrderMachineScreen;
import com.icewolf.maidrestaurant.business.adapter.client.CollectBarClient;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * 刷标签。逻辑全在 adapter.client.CollectBarClient（F-9333 迁移；本类=注入壳，无业务）。
 * fallback=存钱罐不触发（A 路线已定⑪）。
 *
 * <p>护栏（E2/F-8232）：两回调 try/catch(Throwable)+客户端侧节流（RuntimeState 为服务端
 * 面禁触——client 无 server，@Unique static volatile long 门 1000ms 间隔+slf4j ERROR）；
 * 降级=init 臂 return（按钮缺失但不炸 GUI；sendQuery 在 try 内=查询失败不阻断 init 剩余
 * 体）、tick 臂 return。F2/F-8233：init 首次执行 INFO=client mixin 运行期 apply 证据载体
 * （真机开一次打单机 GUI 即留 apply 行——真机清单项证据；ScreenWidgetInvoker 无回调体
 * 不挂日志，其 apply 证据=init 内强转调用成功即自证）。R21 残余：护栏保宿主存活不保
 * 业务原子性，运行期证明=真机清单。</p>
 */
@Mixin(targets = "cn.breezeth.ordertocook.screen.OrderMachineScreen", remap = false)
public abstract class OrderMachineScreenMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/OrderMachineScreenMixin");

    /** client 侧节流门（E2——RuntimeState 为服务端面禁触，1s 间隔防逐帧刷屏）。 */
    @Unique
    private static volatile long mrb$lastGuardLogAt = 0L;

    /** F2 apply 留痕门（首次执行 INFO——进程级单次）。 */
    @Unique
    private static volatile boolean mrb$applyLogged = false;

    @Unique
    private Button mrb$collectButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void mrb$addCollectBar(CallbackInfo ci) {
        if (!mrb$applyLogged) {
            mrb$applyLogged = true;
            // 一次性 INFO=client mixin apply 证据线（F2/F-8233：本行出现在 client 日志即证明
            // mixin 已应用、init TAIL 执行；ScreenWidgetInvoker 同窗强转自证——验证语义留注释）
            MRB$LOGGER.info("[mrb] 收款栏已加载（F2/F-8233）");
        }
        try {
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
        } catch (Throwable t) {
            // E2/F-8232：init 臂降级=return（按钮缺失但不炸 GUI）
            mrb$throttledClientError("add-collect-bar", t);
        }
    }

    @Inject(method = "containerTick", at = @At("TAIL"))
    private void mrb$refreshCollectBar(CallbackInfo ci) {
        try {
            if (this.mrb$collectButton != null) {
                this.mrb$collectButton.setMessage(Component.literal(CollectBarClient.buttonLabel()));
            }
        } catch (Throwable t) {
            // E2/F-8232：tick 臂降级=return（标签不刷但 GUI 存活）
            mrb$throttledClientError("refresh-collect-bar", t);
        }
    }

    /** client 侧节流 ERROR（1000ms 间隔——RuntimeState 为服务端面禁触）。 */
    @Unique
    private static void mrb$throttledClientError(String cbName, Throwable t) {
        long now = System.currentTimeMillis();
        if (now - mrb$lastGuardLogAt >= 1000L) {
            mrb$lastGuardLogAt = now;
            MRB$LOGGER.error("[mrb] client mixin 回调异常拦截（1s 节流——降级动作已随 catch 臂）：callback={}", cbName, t);
        }
    }
}
