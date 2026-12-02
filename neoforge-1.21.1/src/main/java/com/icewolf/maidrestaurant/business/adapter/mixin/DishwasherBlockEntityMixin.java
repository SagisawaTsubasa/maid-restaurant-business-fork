package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import cn.breezeth.ordertocook.registry.ModItems;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbDishwasherExt;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * OTC 洗碗机 fork 口（WP12 主题②洗碗链——wiki :519 洗碗线「塞洗碗机/取净盘」两腿的
 * 机器侧承接；D 档②「OTC 洗碗机进出料全是 Player 参数、只自动『机洗』段」缺口闭合）。
 *
 * <p>宿主=cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity（1.3.6 反编译树
 * D:\project\temp\v5-api-autopsy\src-ordertocook-1.3.6，行号本批全量重取）：五段状态机
 * 纯内部自驱（EMPTY_IN→DIRTY_IN 30t→WASHING 40/80t→CLEAR_OUT 24t→CLEAR_READY，
 * tickServer :130-155——机洗段 OTC 原生自动化，fork 零介入）；公开进出料
 * insertDirtyPlates(Player :95)/takeCleanPlates(Player :105) 走 vanilla Inventory 类型
 * ——EntityMaid 非 Player 不可直达；0.3 DishwashingBridge 的 FakePlayer 通道被 V5
 * 采纳账明确不采纳（0.5.6「不采纳 6：FakePlayer」）→本 mixin @Unique 双 fork 口=
 * 女仆背包 IItemHandler 进出料的剩余唯一通道。零 @Inject 零宿主逻辑改动（纯能力
 * 扩展，原生玩家路径原样）。接口注入={@link MrbDishwasherExt}（mixin interface
 * 通道——调用点 instanceof/cast 编译期签名面，与 mixin 成对申报）。</p>
 *
 * <p>语义镜像（与原方法逐段对照）：投料=canInsertDirtyPlates（:67 state==0）→从
 * IItemHandler 抽 dirty_plate ≤MAX 16（removeDirtyPlates :176-191 同款计数与上限）→
 * storedPlates=实抽数+setState(2,30)（:100 同值；写序口径=宿主 setState 原生块只写
 * state/timer/两清臂+setChanged+sync〔:161-167 实证〕，storedPlates 由本镜像调用方
 * 单独落账——F-9260 写序文书对齐）；取料=canTakeCleanPlates（:71
 * state==5∧storedPlates&gt;0）→CLEAN_PLATE 入 IItemHandler（insertItemStacked）。语义
 * 偏差一笔（对照原 takeCleanPlates :105-118「全取+溢出掉落」）：**容量内取+剩余留机**
 * ——取净盘臂先模拟容量，部分取时不 setState（留 CLEAR_READY 下拍续取）——防女仆
 * 自动链「取→溢出掉落→再取」循环（ItemEntity 持续堆叠面）；偏差申报在 plan.reason，
 * WP8 真机观察项候选。部分取落脏+sync=T2/F-9243（R13 守恒——宿主 state==5 整段跳过
 * tickServer 落脏臂，partial 减量修前无任何落脏路径；setChanged+宿主 sync=Renderer
 * /Jade 消费面同拍刷新）。音效腿省略=外观面（行为面等价，WaiterRestockTask 先例）。
 * 物品判定=ModItems.DIRTY_PLATE/CLEAN_PLATE 直引（registry :65-66 public DeferredHolder
 * ——fork 自家 adapter.registry.ModItems 异名同 SimpleName，本类 import 全限定 OTC 包）。</p>
 */
@Mixin(DishwasherBlockEntity.class)
public abstract class DishwasherBlockEntityMixin implements MrbDishwasherExt {

    @Shadow
    private int storedPlates;

    @Shadow
    protected abstract void setState(int state, int timer);

    /**
     * 宿主私有 sync（1.3.6 反编译 :170-174 private 带体——level.sendBlockUpdated 唯一点）
     * shadow（T2/F-9243；声明形态同 {@link #setState} 先例=protected abstract 宽化，
     * 宿主 private 方法 mixin 标准通道）。
     */
    @Shadow
    protected abstract void sync();

    /** 投料上限（宿主 MAX_PLATES=16 :43 实证同值——private 常量不 shadow，字面同值+锚）。 */
    @Unique
    private static final int MRB$MAX_PLATES = 16;

    /**
     * fork 投料口：女仆背包脏盘投机（镜像 insertDirtyPlates :95-103——Player 参数版
     * 的 IItemHandler 形态）。实抽 0=false 零状态变更（内容闸——背包无 dirty_plate 时
     * 途中漂移零动作自愈，F-9231 同族）。
     *
     * @return true=已投 N 盘进机（机进 DIRTY_IN 段）
     */
    @Unique
    @Override
    public boolean mrb$insertDirtyPlatesFrom(IItemHandler inv) {
        DishwasherBlockEntity self = (DishwasherBlockEntity) (Object) this;
        if (!self.canInsertDirtyPlates() || inv == null) {
            return false;
        }
        int removed = 0;
        for (int i = 0; i < inv.getSlots() && removed < MRB$MAX_PLATES; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty() || !stack.is(ModItems.DIRTY_PLATE.get())) {
                continue;
            }
            int take = Math.min(MRB$MAX_PLATES - removed, stack.getCount());
            ItemStack extracted = inv.extractItem(i, take, false);
            removed += extracted.getCount();
        }
        if (removed <= 0) {
            return false;
        }
        this.storedPlates = removed;
        this.setState(2, 30);
        return true;
    }

    /**
     * fork 取料口：机内净盘入女仆背包（镜像 takeCleanPlates :105-118 的 IItemHandler
     * 形态，语义偏差=容量内取+剩余留机，见类注）。背包满=0 取零状态变更（净盘留机
     * CLEAR_READY 下拍续取，无掉落无丢失）。
     *
     * @return 实取净盘数
     */
    @Unique
    @Override
    public int mrb$takeCleanPlatesTo(IItemHandler inv) {
        DishwasherBlockEntity self = (DishwasherBlockEntity) (Object) this;
        if (!self.canTakeCleanPlates() || inv == null) {
            return 0;
        }
        int count = this.storedPlates;
        ItemStack cleanPlates = new ItemStack(ModItems.CLEAN_PLATE.get(), count);
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(inv, cleanPlates, false);
        int taken = count - remainder.getCount();
        if (taken <= 0) {
            return 0;
        }
        this.storedPlates -= taken;
        self.setChanged(); // T2/F-9243 守恒：partial 减量落脏（宿主 state==5 跳过 tickServer 落脏臂——不落脏=存档重载复制净盘，R13）
        this.sync(); // T2/F-9243 客户端一致性：DishwasherRenderer/Jade 消费 storedPlates（宿主 sync=唯一 sendBlockUpdated 点，必修非可选）
        if (this.storedPlates <= 0) {
            this.storedPlates = 0;
            this.setState(1, 14); // 全取=原语义 :116 同款回 EMPTY_IN 段；部分取=留 CLEAR_READY 下拍续取
        }
        return taken;
    }
}
