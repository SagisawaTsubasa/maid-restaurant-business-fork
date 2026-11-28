package com.icewolf.maidrestaurant.business.adapter.mixin;

import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.narration.NarratableEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Screen.addRenderableWidget 暴露口（WP5 A 路线——V4.1 ScreenWidgetInvoker 直迁）：
 * @Shadow 只解析目标类自身声明方法，addRenderableWidget 声明在父类 Screen（1.21.1 joined
 * jar javap 实证 protected &lt;T extends GuiEventListener &amp; Renderable &amp; NarratableEntry&gt;
 * T addRenderableWidget(T)）——@Invoker 接口 mixin 走宿主 Screen，收款栏按钮注入经强转
 * 调用。纯暴露无行为改动。
 */
@Mixin(Screen.class)
public interface ScreenWidgetInvoker {

    @Invoker("addRenderableWidget")
    <T extends GuiEventListener & Renderable & NarratableEntry> T mrb$invokeAddRenderableWidget(T widget);
}
