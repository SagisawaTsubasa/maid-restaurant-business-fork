package com.icewolf.maidrestaurant.business.presentation;

import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.network.ScheduleBoardNetwork;
import com.icewolf.maidrestaurant.business.adapter.registry.ScheduleBoardMenu;
import com.icewolf.maidrestaurant.business.network.ScheduleBoardUpdatePacket;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 排班表编辑 GUI（V5 WP10 排班恢复批——0.3.12.3 ScheduleBoardScreen 低换形直迁，考古件=
 * temp\wb-review\v5-forge-wp10\s0312-ScheduleBoardScreen.java；包位换形
 * client.screen→presentation=V5 分层注记）：13 Button 面板（营业时间循环+总开关+自动接单
 * +配送/装盘/备菜/收盘/洗碗五功能开关+铃声开关+洗碗阈值加减+备菜阈值加减〔055h 直迁〕
 * ——0.3.x 原样布局含接单钮 s0312-Screen :64 在案；烹饪钮=fork 空悬半随 T3 案 X 退役，
 * 055h D-新① 备菜钮移行 3 左列=空洞补实），
 * 按钮点击=C2S 设值（{@link ScheduleBoardNetwork#sendUpdate} 通道单源——0.3.x ModMessages
 * 换形）+本地标签即时翻转；真值回推走 BE getUpdatePacket（syncToClient）。文案=0.3.x
 * 原样硬编码（§ 色码+中文——「UI 与功能对齐 0.3.x 原样」拍板口径，不 lang 化）；
 * 背景图=textures/gui/schedule_board_bg.png（0.3.12.3 资产直迁——256×256 源区 blit）。
 */
public class ScheduleBoardScreen extends AbstractContainerScreen<ScheduleBoardMenu> {
    private static final int GUI_WIDTH = 220;
    private static final int GUI_HEIGHT = 210;
    private static final ResourceLocation BG_TEXTURE = new ResourceLocation("maid_restaurant_business", "textures/gui/schedule_board_bg.png");

    private Button autoEnabledBtn;
    private Button autoAcceptBtn;
    private Button autoDeliveryBtn;
    private Button autoPackagingBtn;
    private Button autoPreCookingBtn;
    private Button autoCollectBtn;
    private Button autoWashBtn;
    private Button stockMinusBtn;
    private Button stockPlusBtn;
    private Button minPlatesMinusBtn;
    private Button minPlatesPlusBtn;
    private Button workScheduleBtn;
    private Button bellEnabledBtn;

    public ScheduleBoardScreen(ScheduleBoardMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
    }

    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;
        int centerX = x + (GUI_WIDTH - 150) / 2; // 居中按钮的x坐标
        int btnHeight = 18; // 按钮高度
        int leftX = x + 15; // 左侧按钮x坐标
        int rightX = x + GUI_WIDTH - 100; // 右侧按钮x坐标
        int rowGap = 22; // 行间距

        // ========== 总控设置区域 ==========
        // 营业时间按钮（点击循环切换白天/黑天/全天/歇业）
        workScheduleBtn = addRenderableWidget(Button.builder(Component.literal("§e营业时间: " + menu.getScheduleName()), btn -> {
            int newVal = (menu.getWorkSchedule() + 1) % 4;
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_WORK_SCHEDULE, newVal));
            btn.setMessage(Component.literal("§e营业时间: " + getScheduleName(newVal)));
        }).bounds(centerX, y + 28, 150, btnHeight).build());

        // 总自动化开关
        autoEnabledBtn = addRenderableWidget(Button.builder(Component.literal(getToggleText(menu.isAutoEnabled())), btn -> {
            boolean newVal = !menu.isAutoEnabled();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_ENABLED, newVal));
            btn.setMessage(Component.literal(getToggleText(newVal)));
        }).bounds(centerX, y + 28 + rowGap, 150, btnHeight).build());

        // 自动接单开关（T3 案 X 默认翻转=开，与接单行为闸 SCHED_AUTO_ACCEPT 同键）
        autoAcceptBtn = addRenderableWidget(Button.builder(Component.literal("§b自动接单: " + getOnOff(menu.isAutoAccept())), btn -> {
            boolean newVal = !menu.isAutoAccept();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_ACCEPT, newVal));
            btn.setMessage(Component.literal("§b自动接单: " + getOnOff(newVal)));
        }).bounds(centerX, y + 28 + rowGap * 2, 150, btnHeight).build());

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;

        // 自动配送
        autoDeliveryBtn = addRenderableWidget(Button.builder(Component.literal("配送: " + getOnOff(menu.isAutoDelivery())), btn -> {
            boolean newVal = !menu.isAutoDelivery();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_DELIVERY, newVal));
            btn.setMessage(Component.literal("配送: " + getOnOff(newVal)));
        }).bounds(leftX, funcStartY, 85, btnHeight).build());

        // 自动装盘/打包
        autoPackagingBtn = addRenderableWidget(Button.builder(Component.literal("装盘: " + getOnOff(menu.isAutoPackaging())), btn -> {
            boolean newVal = !menu.isAutoPackaging();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_PACKAGING, newVal));
            btn.setMessage(Component.literal("装盘: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY, 85, btnHeight).build());

        // 自动备菜（055h D-新① 开关区互换+S1 文案 备菜——原右列 row2 钮位让收盘，本钮移
        // 行 3 左列=烹饪钮退役空洞补实；「预烹饪」字样随 Neo S1 改「备菜」——0.3.x 硬编码
        // 惯例=改字面非 lang 键〔lang 键零新增禁碰项守〕）
        autoPreCookingBtn = addRenderableWidget(Button.builder(Component.literal("备菜: " + getOnOff(menu.isAutoPreCooking())), btn -> {
            boolean newVal = !menu.isAutoPreCooking();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_PRE_COOKING, newVal));
            btn.setMessage(Component.literal("备菜: " + getOnOff(newVal)));
        }).bounds(leftX, funcStartY + rowGap * 2, 85, btnHeight).build());

        // 自动收盘子（055h D-新①——行 3 左→行 2 右，与备菜钮位互换）
        autoCollectBtn = addRenderableWidget(Button.builder(Component.literal("收盘: " + getOnOff(menu.isAutoCollect())), btn -> {
            boolean newVal = !menu.isAutoCollect();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_COLLECT, newVal));
            btn.setMessage(Component.literal("收盘: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY + rowGap, 85, btnHeight).build());

        // 自动洗碗
        autoWashBtn = addRenderableWidget(Button.builder(Component.literal("洗碗: " + getOnOff(menu.isAutoWash())), btn -> {
            boolean newVal = !menu.isAutoWash();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_AUTO_WASH, newVal));
            btn.setMessage(Component.literal("洗碗: " + getOnOff(newVal)));
        }).bounds(rightX, funcStartY + rowGap * 2, 85, btnHeight).build());

        // ========== 底部带（055h D-新③ 重排——左→右：备菜阈值组→铃声钮〔52→40 宽右移〕
        // →洗碗阈值组；两阈值组标签在加减控件上方居中〔D-新④〕）==========
        int washAreaY = funcStartY + rowGap * 3 + 6;
        int washBtnY = washAreaY + 14;
        int smallBtnHeight = 16;

        // 备菜阈值组（最左：-/+ 钮 x+16/x+58——D-新⑤⑥ 全局统一阈值，值载体=板 BE
        // stockThreshold，写=TYPE_STOCK_THRESHOLD 包；±界=BE 值域常量单源，禁复制字面量）
        stockMinusBtn = addRenderableWidget(Button.builder(Component.literal("§c-"), btn -> {
            int newVal = Math.max(ScheduleBoardBlockEntity.STOCK_THRESHOLD_FLOOR, menu.getStockThreshold() - 1);
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_STOCK_THRESHOLD, newVal));
        }).bounds(x + 16, washBtnY, 18, smallBtnHeight).build());
        stockPlusBtn = addRenderableWidget(Button.builder(Component.literal("§a+"), btn -> {
            int newVal = Math.min(ScheduleBoardBlockEntity.STOCK_THRESHOLD_CEIL, menu.getStockThreshold() + 1);
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_STOCK_THRESHOLD, newVal));
        }).bounds(x + 58, washBtnY, 18, smallBtnHeight).build());

        // 铃铛声开关（055h D-新③——52→40 宽右移至带中段）
        bellEnabledBtn = addRenderableWidget(Button.builder(Component.literal("§e铃声 " + getOnOff(menu.isBellEnabled())), btn -> {
            boolean newVal = !menu.isBellEnabled();
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_BELL_ENABLED, newVal));
            btn.setMessage(Component.literal("§e铃声 " + getOnOff(newVal)));
        }).bounds(x + 90, washBtnY, 40, smallBtnHeight).build());

        // 洗碗阈值组（右段——055h D-新③ 右移：-/+ x+144/x+186）
        minPlatesMinusBtn = addRenderableWidget(Button.builder(Component.literal("§c-"), btn -> {
            int newVal = Math.max(1, menu.getMinPlatesToWash() - 1);
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal));
        }).bounds(x + 144, washBtnY, 18, smallBtnHeight).build());
        minPlatesPlusBtn = addRenderableWidget(Button.builder(Component.literal("§a+"), btn -> {
            int newVal = Math.min(10, menu.getMinPlatesToWash() + 1);
            ScheduleBoardNetwork.sendUpdate(new ScheduleBoardUpdatePacket(menu.getBlockPos(), ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal));
        }).bounds(x + 186, washBtnY, 18, smallBtnHeight).build());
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

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // F-9213 禁编辑腿：BE 缺席窗按钮禁用（每帧重估——现取解冻后 BE 到位即恢复可编辑；
        // 点击面零改动——onClick 读 getter=现取真值）
        boolean ready = menu.hasBoard();
        workScheduleBtn.active = ready;
        autoEnabledBtn.active = ready;
        autoAcceptBtn.active = ready;
        autoDeliveryBtn.active = ready;
        autoPackagingBtn.active = ready;
        autoPreCookingBtn.active = ready;
        autoCollectBtn.active = ready;
        autoWashBtn.active = ready;
        bellEnabledBtn.active = ready;
        stockMinusBtn.active = ready;
        stockPlusBtn.active = ready;
        minPlatesMinusBtn.active = ready;
        minPlatesPlusBtn.active = ready;
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int x = this.leftPos;
        int y = this.topPos;
        int rowGap = 22;

        // 绘制GUI背景图（深色橡木边框+米白羊皮纸+顶部金色装饰）
        RenderSystem.setShaderTexture(0, BG_TEXTURE);
        graphics.blit(BG_TEXTURE, x, y, GUI_WIDTH, GUI_HEIGHT, 0, 0, 256, 256, 256, 256);

        // 标题文字
        graphics.drawCenteredString(this.font, Component.literal("§6§l✦ 排班表 ✦"), x + GUI_WIDTH / 2, y + 8, 0xFF4A2C0A);

        // ========== 总控设置区域 ==========
        // 区域标签（在按钮上方）
        graphics.drawCenteredString(this.font, Component.literal("§7§o── 总控设置 ──"), x + GUI_WIDTH / 2, y + 20, 0xFF6B4423);

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;
        // 区域标签（在按钮上方）
        graphics.drawCenteredString(this.font, Component.literal("§7§o── 功能开关 ──"), x + GUI_WIDTH / 2, funcStartY - 10, 0xFF6B4423);

        // ========== 底部带（055h D-新③④⑤ 重排——两阈值组标签在加减控件上方居中，数字
        // 居中于 -/+ 之间；washBtnY 与 init 同式推算）==========
        int washAreaY = funcStartY + rowGap * 3 + 6;
        int washBtnY = washAreaY + 14;
        graphics.fill(x + 12, washAreaY, x + GUI_WIDTH - 12, washAreaY + 36, 0x90E8D4B8);
        graphics.fill(x + 12, washAreaY, x + GUI_WIDTH - 12, washAreaY + 1, 0x808B6914);
        graphics.fill(x + 12, washAreaY + 35, x + GUI_WIDTH - 12, washAreaY + 36, 0x808B6914);
        // 备菜阈值标签+数字（左组居中 x+46——标签字面=Neo S1 lang 值「§7备菜阈值」硬编码承载；
        // 数字格式=Neo 形「§b」+值〔新组随 Neo 形，洗碗组 0.3.x 原样不动=宿主差申报〕）
        graphics.drawCenteredString(this.font, Component.literal("§7备菜阈值"), x + 46, washAreaY + 4, 0xFF4A2C0A);
        graphics.drawCenteredString(this.font, Component.literal("§b" + menu.getStockThreshold()), x + 46, washBtnY + 4, 0xFF4A2C0A);
        // 洗碗阈值标签+数字（右组居中 x+174——标签字面随 Neo S1 改「§7洗碗阈值」）
        graphics.drawCenteredString(this.font, Component.literal("§7洗碗阈值"), x + 174, washAreaY + 4, 0xFF4A2C0A);
        graphics.drawCenteredString(this.font, Component.literal("§l§e" + menu.getMinPlatesToWash() + " §r§7盘"), x + 174, washBtnY + 4, 0xFF4A2C0A);
    }

    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 不渲染默认标签
    }
}
