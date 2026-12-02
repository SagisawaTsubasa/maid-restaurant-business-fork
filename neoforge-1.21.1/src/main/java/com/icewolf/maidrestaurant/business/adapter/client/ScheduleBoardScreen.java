package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.adapter.menu.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.adapter.network.ScheduleBoardUpdatePacket;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 排班表 GUI（V5-WP10 主题④排班表恢复——0.3.0 同名类直迁裁形；UI 与功能对齐 0.3.x 原样，
 * 落 adapter/client=GUI 组合整体住 adapter 层〔R1-fix T4/F-9210——presentation 零 adapter
 * import，package-info 保证满格不放宽；施工定偏差申报=迁移文件类体除本归属句零改〕）：
 * 营业时间四态循环按钮/总开关/自动接单/六功能开关/铃声开关。
 * 0.3.0 裁形=洗碗阈值区（minPlates 三件：阈值行+加减钮+区域绘制）随两阈值载体裁除
 * （V5 裁定 2026-11-10 R3#10 载体=打单机附件——GUI 呈现归编辑视图批），其余布局/文案
 * 逐行原样。现状订正（判断书-R1 T8/[7]——F-9262/D-2 复活）：阈值行已回 GUI（案 B=值
 * 读写打单机附件 ShopRules，加减钮随行——裁除句为沿革记录）。文案=0.3.0 硬编码中文字面
 * 原样（0.3.0 本面零 lang 键——申报）。
 */
public class ScheduleBoardScreen extends AbstractContainerScreen<ScheduleBoardMenu> {
    private static final int GUI_WIDTH = 220;
    private static final int GUI_HEIGHT = 210;
    private static final ResourceLocation BG_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "maid_restaurant_business", "textures/gui/schedule_board_bg.png");

    private static void send(ScheduleBoardMenu menu, int type, boolean value) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new ScheduleBoardUpdatePacket(menu.getBlockPos(), type, value));
    }

    private static void send(ScheduleBoardMenu menu, int type, int value) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new ScheduleBoardUpdatePacket(menu.getBlockPos(), type, value));
    }

    public ScheduleBoardScreen(ScheduleBoardMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;
        int centerX = x + (GUI_WIDTH - 150) / 2;
        int btnHeight = 18;
        int leftX = x + 15;
        int rightX = x + GUI_WIDTH - 100;
        int rowGap = 22;

        // ========== 总控设置区域 ==========
        // 营业时间按钮（点击循环切换白天/黑天/全天/歇业）——0.3.0 原样
        addRenderableWidget(Button.builder(Component.literal("§e营业时间: " + menu.getScheduleName()), btn -> {
            int newVal = (menu.getWorkSchedule() + 1) % 4;
            send(menu, ScheduleBoardUpdatePacket.TYPE_WORK_SCHEDULE, newVal);
            btn.setMessage(Component.literal("§e营业时间: " + getScheduleName(newVal)));
        }).bounds(centerX, y + 28, 150, btnHeight).build());

        // 总自动化开关——0.3.0 原样
        addRenderableWidget(Button.builder(Component.literal(getToggleText(menu.isAutoEnabled())), btn -> {
            boolean newVal = !menu.isAutoEnabled();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_ENABLED, newVal);
            btn.setMessage(Component.literal(getToggleText(newVal)));
        }).bounds(centerX, y + 28 + rowGap, 150, btnHeight).build());

        // 自动接单开关（默认关闭）——0.3.0 原样
        addRenderableWidget(Button.builder(Component.literal("§b自动接单: " + getOnOff(menu.isAutoAccept())), btn -> {
            boolean newVal = !menu.isAutoAccept();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_ACCEPT, newVal);
            btn.setMessage(Component.literal("§b自动接单: " + getOnOff(newVal)));
        }).bounds(centerX, y + 28 + rowGap * 2, 150, btnHeight).build());

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;

        addRenderableWidget(Button.builder(Component.literal("配送: " + getOnOff(menu.isAutoDelivery())), btn -> {
            boolean newVal = !menu.isAutoDelivery();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_DELIVERY, newVal);
            btn.setMessage(Component.literal("配送: " + getOnOff(newVal)));
        }).bounds(leftX, funcStartY, 85, btnHeight).build());

        addRenderableWidget(Button.builder(Component.literal("装盘: " + getOnOff(menu.isAutoPackaging())), btn -> {
            boolean newVal = !menu.isAutoPackaging();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_PACKAGING, newVal);
            btn.setMessage(Component.literal("装盘: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY, 85, btnHeight).build());

        addRenderableWidget(Button.builder(Component.literal("烹饪: " + getOnOff(menu.isAutoCooking())), btn -> {
            boolean newVal = !menu.isAutoCooking();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_COOKING, newVal);
            btn.setMessage(Component.literal("烹饪: " + getOnOff(newVal)));
        }).bounds(leftX, funcStartY + rowGap, 85, btnHeight).build());

        addRenderableWidget(Button.builder(Component.literal("预烹饪: " + getOnOff(menu.isAutoPreCooking())), btn -> {
            boolean newVal = !menu.isAutoPreCooking();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_PRE_COOKING, newVal);
            btn.setMessage(Component.literal("预烹饪: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY + rowGap, 85, btnHeight).build());

        addRenderableWidget(Button.builder(Component.literal("收盘: " + getOnOff(menu.isAutoCollect())), btn -> {
            boolean newVal = !menu.isAutoCollect();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_COLLECT, newVal);
            btn.setMessage(Component.literal("收盘: " + getOnOff(newVal)));
        }).bounds(leftX, funcStartY + rowGap * 2, 85, btnHeight).build());

        addRenderableWidget(Button.builder(Component.literal("洗碗: " + getOnOff(menu.isAutoWash())), btn -> {
            boolean newVal = !menu.isAutoWash();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_WASH, newVal);
            btn.setMessage(Component.literal("洗碗: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY + rowGap * 2, 85, btnHeight).build());

        // ========== 底部区域（0.3.0 铃声开关行——阈值区裁除后铃声行原位保留） ==========
        int bellAreaY = funcStartY + rowGap * 3 + 6;
        int bellBtnY = bellAreaY + 14;
        int smallBtnHeight = 16;

        addRenderableWidget(Button.builder(Component.literal("§e铃声 " + getOnOff(menu.isBellEnabled())), btn -> {
            boolean newVal = !menu.isBellEnabled();
            send(menu, ScheduleBoardUpdatePacket.TYPE_BELL_ENABLED, newVal);
            btn.setMessage(Component.literal("§e铃声 " + getOnOff(newVal)));
        }).bounds(leftX, bellBtnY, 52, smallBtnHeight).build());

        // ========== 洗碗下限阈值行（F-9262 案 B 编辑视图——0.3.0 阈值行随铃声行同带复刻，
        // 值载体=打单机附件 ShopRules〔用户拍 2026-12-03〕；读=DataSlot 同步，写=包面）==========
        // 阈值减号（界=ShopRules 值域单源，禁复制字面量）
        addRenderableWidget(Button.builder(Component.literal("§c-"), btn -> {
            int newVal = Math.max(com.icewolf.maidrestaurant.business.domain.ShopRules.MIN_PLATES_FLOOR,
                    menu.getMinPlatesToWash() - 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal);
        }).bounds(x + 80, bellBtnY, 18, smallBtnHeight).build());

        // 阈值加号
        addRenderableWidget(Button.builder(Component.literal("§a+"), btn -> {
            int newVal = Math.min(com.icewolf.maidrestaurant.business.domain.ShopRules.MIN_PLATES_CEIL,
                    menu.getMinPlatesToWash() + 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal);
        }).bounds(x + 122, bellBtnY, 18, smallBtnHeight).build());
    }

    private String getToggleText(boolean enabled) {
        return enabled ? "总开关: 开" : "总开关: 关";
    }

    private String getOnOff(boolean on) {
        return on ? "§a开" : "§c关";
    }

    private String getScheduleName(int schedule) {
        return switch (schedule) {
            case 0 -> "白天";
            case 1 -> "黑天";
            case 2 -> "全天";
            case 3 -> "歇业";
            default -> "全天";
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int x = this.leftPos;
        int y = this.topPos;
        int rowGap = 22;

        // 绘制 GUI 背景图（深色橡木边框+米白羊皮纸+顶部金色装饰）——0.3.0 原样
        graphics.blit(BG_TEXTURE, x, y, GUI_WIDTH, GUI_HEIGHT, 0, 0, 256, 256, 256, 256);

        // 标题文字
        graphics.drawCenteredString(this.font, Component.literal("§6§l✦ 排班表 ✦"), x + GUI_WIDTH / 2, y + 8, 0xFF4A2C0A);

        // ========== 总控设置区域 ==========
        graphics.drawCenteredString(this.font, Component.literal("§7§o── 总控设置 ──"), x + GUI_WIDTH / 2, y + 20, 0xFF6B4423);

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;
        graphics.drawCenteredString(this.font, Component.literal("§7§o── 功能开关 ──"), x + GUI_WIDTH / 2, funcStartY - 10, 0xFF6B4423);

        // ========== 底部区域（0.3.0 阈值区底色带原样保留——铃声+阈值行承载面） ==========
        int bellAreaY = funcStartY + rowGap * 3 + 6;
        graphics.fill(x + 12, bellAreaY, x + GUI_WIDTH - 12, bellAreaY + 36, 0x90E8D4B8);
        graphics.fill(x + 12, bellAreaY, x + GUI_WIDTH - 12, bellAreaY + 1, 0x808B6914);
        graphics.fill(x + 12, bellAreaY + 35, x + GUI_WIDTH - 12, bellAreaY + 36, 0x808B6914);

        // 洗碗下限阈值显示（F-9262——值=DataSlot 同步缓存逐帧读，按钮标签自更新；
        // bellBtnY 与 init 同式推算）
        int bellBtnY = bellAreaY + 14;
        graphics.drawString(this.font, Component.literal("§b" + this.menu.getMinPlatesToWash()),
                x + 101, bellBtnY + 4, 0xFF4A2C0A, false);
        graphics.drawString(this.font, Component.literal("§7洗碗下限"),
                x + 142, bellBtnY + 4, 0xFF4A2C0A, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 不渲染默认标签——0.3.0 原样
    }
}
