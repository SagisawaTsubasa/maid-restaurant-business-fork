package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import cn.breezeth.ordertocook.registry.ModItems;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbDishwasherExt;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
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
 * ——EntityMaid 非 Player 不可直达；T-F9266 起取盘面改走 FakePlayer 通道回归原生
 * takeCleanPlates（{@link com.icewolf.maidrestaurant.business.adapter.compat.otc
 * .DishwashingBridge}——0.5.6「不采纳 6：FakePlayer」对取盘面翻案=用户拍板 2026-12-03
 * 修法单源回归原生），本 mixin @Unique fork 口余投料口单法（IItemHandler 形态）。
 * 零 @Inject 零宿主逻辑改动（纯能力扩展，原生玩家路径原样）。接口注入={@link
 * MrbDishwasherExt}（mixin interface 通道——调用点 instanceof/cast 编译期签名面，
 * 与 mixin 成对申报）。</p>
 *
 * <p>语义镜像（与原方法逐段对照）：投料=canInsertDirtyPlates（:67 state==0）→从
 * IItemHandler 抽 dirty_plate ≤MAX 16（removeDirtyPlates :176-191 同款计数与上限）→
 * storedPlates=实抽数+setState(2,30)（:100 同值；写序口径=宿主 setState 原生块只写
 * state/timer/两清臂+setChanged+sync〔:161-167 实证〕，storedPlates 由本镜像调用方
 * 单独落账——F-9260 写序文书对齐）。**T-F9266 取料口退役**（用户拍板 2026-12-03）：
 * 原 fork 取料口 {@code mrb$takeCleanPlatesTo}（容量内取+剩余留机镜像）删除——取盘修法
 * 单源回归 OTC 原生 takeCleanPlates(FakePlayer) 通道（{@link com.icewolf.maidrestaurant
 * .business.adapter.compat.otc.DishwashingBridge} 直迁：全取+溢出掉地 WARN，:105-118
 * 原生语义）——镜像偏差面（容量内取/部分取落脏 T2/F-9243 setChanged+sync 手工守恒腿）
 * 随退役整体消亡，原生方法自带 setState(1,14)+playSound 落账。音效腿省略注记随取料口
 * 退役失效（原生路径自带音效）。物品判定=ModItems.DIRTY_PLATE 直引（registry :66 public
 * DeferredHolder——fork 自家 adapter.registry.ModItems 异名同 SimpleName，本类 import
 * 全限定 OTC 包）。</p>
 */
@Mixin(DishwasherBlockEntity.class)
public abstract class DishwasherBlockEntityMixin implements MrbDishwasherExt {

    @Shadow
    private int storedPlates;

    @Shadow
    protected abstract void setState(int state, int timer);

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

}
