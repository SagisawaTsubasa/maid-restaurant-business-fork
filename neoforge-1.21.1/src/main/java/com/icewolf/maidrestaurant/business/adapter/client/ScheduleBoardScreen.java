package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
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
 * 营业时间四态循环按钮/总开关/自动接单/六功能开关/铃声开关）。按分层决议放在 adapter/client：
 * 呈现层（presentation）不反向依赖 adapter（F-9210）。
 * 0.3.0 裁形=洗碗阈值区（minPlates 三件：阈值行+加减钮+区域绘制）随两阈值载体裁除
 * （V5 裁定 2026-11-10 R3#10 载体=打单机附件——GUI 呈现归编辑视图批），其余布局/文案
 * 逐行原样。现状订正（判断书-R1 T8/[7]——F-9262/D-2 复活）：阈值行已回 GUI（案 B=值
 * 读写打单机附件 ShopRules，加减钮随行——裁除句为沿革记录）。文案=lang 化（T1/F-9336——
 * 0.3.0 硬编码中文字面退役，gui.maid_restaurant_business.schedule_board.* 键面，zh 逐字
 * 沿用原字面/en 同步；时段映射收 BE scheduleNameKey 单源，纯符号字面〔加减钮/数值显示〕
 * 不 lang 化）。标签回读（fix-a R1/F-9362）：0.3.0 点击即写标签的乐观写退役——
 * 点击回调零标签写，containerTick 逐拍按 Menu getter 真值重设（拒写臂不落 BE→客户端 BE
 * 保持旧值→标签保持旧值=真值，无回闪；写成功=标签随 BE 同步翻新）。
 */
public class ScheduleBoardScreen extends AbstractContainerScreen<ScheduleBoardMenu> {
    private static final int GUI_WIDTH = 220;
    private static final int GUI_HEIGHT = 210;
    private static final ResourceLocation BG_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "maid_restaurant_business", "textures/gui/schedule_board_bg.png");

    // ===== F-9336 GUI 文案翻译键（zh/en 双文件对称；标题/时段四态键单源在 BE）=====
    private static final String KEY_SECTION_MASTER = "gui.maid_restaurant_business.schedule_board.section.master";
    private static final String KEY_SECTION_FUNCTIONS = "gui.maid_restaurant_business.schedule_board.section.functions";
    private static final String KEY_SCHEDULE_LABEL = "gui.maid_restaurant_business.schedule_board.schedule.label";
    private static final String KEY_TOGGLE_MASTER = "gui.maid_restaurant_business.schedule_board.toggle.master";
    private static final String KEY_TOGGLE_ACCEPT = "gui.maid_restaurant_business.schedule_board.toggle.accept";
    private static final String KEY_TOGGLE_DELIVERY = "gui.maid_restaurant_business.schedule_board.toggle.delivery";
    private static final String KEY_TOGGLE_PACKAGING = "gui.maid_restaurant_business.schedule_board.toggle.packaging";
    private static final String KEY_TOGGLE_COOKING = "gui.maid_restaurant_business.schedule_board.toggle.cooking";
    private static final String KEY_TOGGLE_PRE_COOKING = "gui.maid_restaurant_business.schedule_board.toggle.pre_cooking";
    private static final String KEY_TOGGLE_COLLECT = "gui.maid_restaurant_business.schedule_board.toggle.collect";
    private static final String KEY_TOGGLE_WASH = "gui.maid_restaurant_business.schedule_board.toggle.wash";
    private static final String KEY_TOGGLE_BELL = "gui.maid_restaurant_business.schedule_board.toggle.bell";
    private static final String KEY_STATE_ON = "gui.maid_restaurant_business.schedule_board.state.on";
    private static final String KEY_STATE_OFF = "gui.maid_restaurant_business.schedule_board.state.off";
    private static final String KEY_WASH_FLOOR = "gui.maid_restaurant_business.schedule_board.wash.floor";
    /** 备菜阈值标签（V5.0 备菜阈值批——D-新⑤ 控件带标签，样式同洗碗阈值）。 */
    private static final String KEY_STOCK_THRESHOLD = "gui.maid_restaurant_business.schedule_board.stock.threshold";

    // ===== F-9362 标签回读载体：10 钮存字段（回读必需引用载体——children() 按消息匹配=脆断；
    // 洗碗加减钮不在此列：数值显示走 DataSlot 逐帧读，无标签面不动）=====
    private Button scheduleButton;
    private Button masterButton;
    private Button acceptButton;
    private Button deliveryButton;
    private Button packagingButton;
    private Button cookingButton;
    private Button preCookingButton;
    private Button collectButton;
    private Button washButton;
    private Button bellButton;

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

    /** 开/关状态文案（§a/§c 色码随 lang 值承载）。 */
    private Component onOff(boolean on) {
        return Component.translatable(on ? KEY_STATE_ON : KEY_STATE_OFF);
    }

    /** 时段四态文案（BE 档位→翻译键单源）。 */
    private Component scheduleName(int schedule) {
        return Component.translatable(ScheduleBoardBlockEntity.scheduleNameKey(schedule));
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
        scheduleButton = addRenderableWidget(Button.builder(Component.translatable(KEY_SCHEDULE_LABEL, scheduleName(menu.getWorkSchedule())), btn -> {
            int newVal = (menu.getWorkSchedule() + 1) % 4;
            send(menu, ScheduleBoardUpdatePacket.TYPE_WORK_SCHEDULE, newVal);
        }).bounds(centerX, y + 28, 150, btnHeight).build());

        // 总自动化开关——0.3.0 原样
        masterButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_MASTER, onOff(menu.isAutoEnabled())), btn -> {
            boolean newVal = !menu.isAutoEnabled();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_ENABLED, newVal);
        }).bounds(centerX, y + 28 + rowGap, 150, btnHeight).build());

        // 自动接单开关（默认关闭）——0.3.0 原样
        acceptButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_ACCEPT, onOff(menu.isAutoAccept())), btn -> {
            boolean newVal = !menu.isAutoAccept();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_ACCEPT, newVal);
        }).bounds(centerX, y + 28 + rowGap * 2, 150, btnHeight).build());

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;

        deliveryButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_DELIVERY, onOff(menu.isAutoDelivery())), btn -> {
            boolean newVal = !menu.isAutoDelivery();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_DELIVERY, newVal);
        }).bounds(leftX, funcStartY, 85, btnHeight).build());

        packagingButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_PACKAGING, onOff(menu.isAutoPackaging())), btn -> {
            boolean newVal = !menu.isAutoPackaging();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_PACKAGING, newVal);
        }).bounds(rightX, funcStartY, 85, btnHeight).build());

        cookingButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_COOKING, onOff(menu.isAutoCooking())), btn -> {
            boolean newVal = !menu.isAutoCooking();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_COOKING, newVal);
        }).bounds(leftX, funcStartY + rowGap, 85, btnHeight).build());

        // D-新①（V5.0 备菜阈值批）：功能行2 右列=收盘、行3 左列=备菜（原两钮位互换）
        collectButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_COLLECT, onOff(menu.isAutoCollect())), btn -> {
            boolean newVal = !menu.isAutoCollect();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_COLLECT, newVal);
        }).bounds(rightX, funcStartY + rowGap, 85, btnHeight).build());

        preCookingButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_PRE_COOKING, onOff(menu.isAutoPreCooking())), btn -> {
            boolean newVal = !menu.isAutoPreCooking();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_PRE_COOKING, newVal);
        }).bounds(leftX, funcStartY + rowGap * 2, 85, btnHeight).build());

        washButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_WASH, onOff(menu.isAutoWash())), btn -> {
            boolean newVal = !menu.isAutoWash();
            send(menu, ScheduleBoardUpdatePacket.TYPE_AUTO_WASH, newVal);
        }).bounds(rightX, funcStartY + rowGap * 2, 85, btnHeight).build());

        // ========== 底部带（V5.0 备菜阈值批 D-新③ 重排——左→右：备菜数量设定→铃声钮
        // 〔宽 52→40 右移〕→洗碗阈值；两阈值组标签在加减控件上方居中〔D-新④〕）==========
        int bellAreaY = funcStartY + rowGap * 3 + 6;
        int bellBtnY = bellAreaY + 14;
        int smallBtnHeight = 16;

        // 备菜数量设定组（最左：-/+ 钮 x+16/x+58，数字与标签居中 x+46——D-新⑤⑥ 全局统一
        // 阈值，值载体=打单机附件 ShopRules.stockThreshold，写=TYPE_STOCK_THRESHOLD 包）
        // 减号（界=ShopRules 值域单源，禁复制字面量）
        addRenderableWidget(Button.builder(Component.literal("§c-"), btn -> {
            int newVal = Math.max(com.icewolf.maidrestaurant.business.domain.ShopRules.STOCK_THRESHOLD_FLOOR,
                    menu.getStockThreshold() - 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_STOCK_THRESHOLD, newVal);
        }).bounds(x + 16, bellBtnY, 18, smallBtnHeight).build());
        // 加号
        addRenderableWidget(Button.builder(Component.literal("§a+"), btn -> {
            int newVal = Math.min(com.icewolf.maidrestaurant.business.domain.ShopRules.STOCK_THRESHOLD_CEIL,
                    menu.getStockThreshold() + 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_STOCK_THRESHOLD, newVal);
        }).bounds(x + 58, bellBtnY, 18, smallBtnHeight).build());

        bellButton = addRenderableWidget(Button.builder(Component.translatable(KEY_TOGGLE_BELL, onOff(menu.isBellEnabled())), btn -> {
            boolean newVal = !menu.isBellEnabled();
            send(menu, ScheduleBoardUpdatePacket.TYPE_BELL_ENABLED, newVal);
        }).bounds(x + 90, bellBtnY, 40, smallBtnHeight).build());

        // ========== 洗碗阈值行（F-9262 案 B 编辑视图——值载体=打单机附件 ShopRules；
        // 读=DataSlot 同步，写=包面；D-新④ 标签移加减控件上方居中，组右移至带右段）==========
        // 阈值减号（界=ShopRules 值域单源，禁复制字面量）
        addRenderableWidget(Button.builder(Component.literal("§c-"), btn -> {
            int newVal = Math.max(com.icewolf.maidrestaurant.business.domain.ShopRules.MIN_PLATES_FLOOR,
                    menu.getMinPlatesToWash() - 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal);
        }).bounds(x + 144, bellBtnY, 18, smallBtnHeight).build());

        // 阈值加号
        addRenderableWidget(Button.builder(Component.literal("§a+"), btn -> {
            int newVal = Math.min(com.icewolf.maidrestaurant.business.domain.ShopRules.MIN_PLATES_CEIL,
                    menu.getMinPlatesToWash() + 1);
            send(menu, ScheduleBoardUpdatePacket.TYPE_MIN_PLATES, newVal);
        }).bounds(x + 186, bellBtnY, 18, smallBtnHeight).build());
    }

    /**
     * F-9362：逐拍回读重设标签（真值链=服务端 BE syncToClient→客户端 BE→Menu getter→本处
     * 重设；初始化=init 首刷+resize 重挂，使用=render 前逐拍刷新；文案单源=KEY_*+onOff()+
     * scheduleName() 禁复制字面）。点击回调零乐观写：写成功=标签随 BE 同步翻新（最坏 ≤2 拍
 * 滞后，无正确性风险）；写被归属闸拒=客户端 BE 保持旧值→标签保持旧值=真值（拒绝另有
 * 服务端节流 WARN+两不可判定臂红字提示，见 ScheduleBoardUpdatePacket）。模式先例=
 * OrderMachineScreenMixin mrb$refreshCollectBar（containerTick 刷标签=本仓已验形态）。
 *
 * <p>V5.0 备菜阈值批（2026-12-06）：功能行2/3 收盘↔备菜位互换（D-新①）+底部带重排=
 * 备菜阈值组（新增，值载体 ShopRules.stockThreshold）→铃声钮（52→40 宽右移）→洗碗
 * 阈值组（标签移加减控件上方居中、数字按宽度居中——D-新③④⑤）。</p>
 */
    @Override
    protected void containerTick() {
        scheduleButton.setMessage(Component.translatable(KEY_SCHEDULE_LABEL, scheduleName(menu.getWorkSchedule())));
        masterButton.setMessage(Component.translatable(KEY_TOGGLE_MASTER, onOff(menu.isAutoEnabled())));
        acceptButton.setMessage(Component.translatable(KEY_TOGGLE_ACCEPT, onOff(menu.isAutoAccept())));
        deliveryButton.setMessage(Component.translatable(KEY_TOGGLE_DELIVERY, onOff(menu.isAutoDelivery())));
        packagingButton.setMessage(Component.translatable(KEY_TOGGLE_PACKAGING, onOff(menu.isAutoPackaging())));
        cookingButton.setMessage(Component.translatable(KEY_TOGGLE_COOKING, onOff(menu.isAutoCooking())));
        preCookingButton.setMessage(Component.translatable(KEY_TOGGLE_PRE_COOKING, onOff(menu.isAutoPreCooking())));
        collectButton.setMessage(Component.translatable(KEY_TOGGLE_COLLECT, onOff(menu.isAutoCollect())));
        washButton.setMessage(Component.translatable(KEY_TOGGLE_WASH, onOff(menu.isAutoWash())));
        bellButton.setMessage(Component.translatable(KEY_TOGGLE_BELL, onOff(menu.isBellEnabled())));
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
        graphics.drawCenteredString(this.font, Component.translatable(ScheduleBoardBlockEntity.KEY_GUI_TITLE), x + GUI_WIDTH / 2, y + 8, 0xFF4A2C0A);

        // ========== 总控设置区域 ==========
        graphics.drawCenteredString(this.font, Component.translatable(KEY_SECTION_MASTER), x + GUI_WIDTH / 2, y + 20, 0xFF6B4423);

        // ========== 功能开关区域 ==========
        int funcStartY = y + 28 + rowGap * 3 + 8;
        graphics.drawCenteredString(this.font, Component.translatable(KEY_SECTION_FUNCTIONS), x + GUI_WIDTH / 2, funcStartY - 10, 0xFF6B4423);

        // ========== 底部区域（0.3.0 阈值区底色带原样保留——铃声+阈值行承载面） ==========
        int bellAreaY = funcStartY + rowGap * 3 + 6;
        graphics.fill(x + 12, bellAreaY, x + GUI_WIDTH - 12, bellAreaY + 36, 0x90E8D4B8);
        graphics.fill(x + 12, bellAreaY, x + GUI_WIDTH - 12, bellAreaY + 1, 0x808B6914);
        graphics.fill(x + 12, bellAreaY + 35, x + GUI_WIDTH - 12, bellAreaY + 36, 0x808B6914);

        // 两阈值组标签与数字显示（V5.0 备菜阈值批 D-新④——标签在加减控件上方居中，数字
        // 按宽度居中于 -/+ 之间；bellBtnY 与 init 同式推算；值=DataSlot 同步缓存逐帧读）
        int bellBtnY = bellAreaY + 14;
        graphics.drawCenteredString(this.font, Component.translatable(KEY_STOCK_THRESHOLD),
                x + 46, bellAreaY + 4, 0xFF4A2C0A);
        graphics.drawCenteredString(this.font, Component.translatable(KEY_WASH_FLOOR),
                x + 174, bellAreaY + 4, 0xFF4A2C0A);
        graphics.drawCenteredString(this.font, Component.literal("§b" + this.menu.getStockThreshold()),
                x + 46, bellBtnY + 4, 0xFF4A2C0A);
        graphics.drawCenteredString(this.font, Component.literal("§b" + this.menu.getMinPlatesToWash()),
                x + 174, bellBtnY + 4, 0xFF4A2C0A);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 不渲染默认标签——0.3.0 原样
    }
}
