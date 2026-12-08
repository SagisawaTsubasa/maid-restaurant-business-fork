package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 挂单夹方块实体：单个槽位，夹一张下单了(OTC)订单。
 * 无 GUI；订单具体内容不同步客户端，仅用 has_order 方块状态表达外观。
 * 对外暴露一个只读单槽物品 capability，供 Jade/WTHIT 等探测模组显示夹着的订单；
 * 漏斗等自动化无法抽插（存取只能通过右键）。
 *
 * <p>V4.1 冻结树直迁换形（R10 首发）：①包位 business.block.entity→本包；②V5 桥语义=
 * {@link #storeOne} 内 {@link OrderTranslator#captureAtClip} 捕获路③直呼（wiki 0.5.4
 * 机制 2「订单建立时点=订单纸进入执行位」——V4.1 的到期登记表回收腿
 * 与 V5 过期语义勘误〔OTC 过期=标记 EXPIRED 纸不消失，2026-11-29 用户实证〕冲突，
 * 裁除）；③setOrderTag（V4.1 fork9 OrderReqMarker 专用写口）V5 零消费面=裁除。</p>
 */
public class OrderClipBlockEntity extends BlockEntity {
    /** WP7-R2fix T3：类内自建 logger（本仓形态先例=JiuhuStationBlockEntity ⑨）——捕获链异常臂落日志用。 */
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderClipBlockEntity");

    private static final String TAG_ORDER = "Order";

    private ItemStack order = ItemStack.EMPTY;

    // 只读单槽：镜像 order，拒绝任何插入/抽出，仅用于探测模组展示
    private final IItemHandler viewHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        @NotNull
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? order : ItemStack.EMPTY;
        }

        @Override
        @NotNull
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack; // 只读：拒绝插入
        }

        @Override
        @NotNull
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY; // 只读：拒绝抽出
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return slot == 0 && OrderClipBlock.isOrderItem(stack);
        }
    };

    private LazyOptional<IItemHandler> itemHandlerCap = LazyOptional.of(() -> viewHandler);

    public OrderClipBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ORDER_CLIP.get(), pos, state);
    }

    public boolean isEmpty() {
        return order.isEmpty();
    }

    /**
     * 存入一张订单；契约四态（WP7-R2fix T3/F-9167）：①拒（夹满/空/非订单纸）；②存+捕获
     * 成功；③存+捕获返回 false=未配对店纯前置零动作（按设计仍存入）；④捕获链异常=ERROR
     * 落日志+中止（不落状态不扣纸——use 的 F-210 先验后扣自动接住）。捕获先于状态提交
     * （时序倒置修：异常不再产生「手里一张+夹里一张」复制面）。
     */
    public boolean storeOne(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !order.isEmpty() || !OrderClipBlock.isOrderItem(stack)) {
            return false;
        }
        // V5 机制 2 捕获路③：订单纸进入执行位（挂夹）=订单建立时点——捕获先于提交+护栏
        // （与 ChefTakeOrderTask captureAtCounter 调用侧同形；未配对店=纯前置店零动作语义，
        // 失败观测面在 OrderTranslator.captureExec/resolveCore 内）。
        if (this.level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            try {
                OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);
            } catch (Throwable t) {
                LOGGER.error("[mrb] 挂单夹捕获链异常，存入中止（玩家纸未扣）", t);
                return false;
            }
        }
        order = stack.copy();
        syncState();
        return true;
    }

    /**
     * 取下订单；夹上为空时返回空栈。
     */
    public ItemStack takeOne() {
        if (order.isEmpty()) {
            syncState(); // WP7-R3fix U2/F-9169：空臂自愈腿——load 错型臂 WARN 承诺「has_order 随下次交互自愈」在此兑现（交互时点 level 必在）
            return ItemStack.EMPTY;
        }
        ItemStack out = order.copy();
        order = ItemStack.EMPTY;
        syncState();
        return out;
    }

    /** 夹着的订单副本（破坏方块时掉落用）。 */
    public ItemStack content() {
        return order.isEmpty() ? ItemStack.EMPTY : order.copy();
    }

    private void syncState() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            boolean has = !order.isEmpty();
            if (state.hasProperty(OrderClipBlock.HAS_ORDER) && state.getValue(OrderClipBlock.HAS_ORDER) != has) {
                level.setBlock(worldPosition, state.setValue(OrderClipBlock.HAS_ORDER, has), 3);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!order.isEmpty()) {
            tag.put(TAG_ORDER, order.save(new CompoundTag()));
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // F-9160 判型闸：Order 键存在但类型不符→WARN+丢单可见（order=EMPTY；
        // has_order 状态面由下次交互 syncState 自愈）
        if (tag.contains(TAG_ORDER, Tag.TAG_COMPOUND)) {
            this.order = ItemStack.of(tag.getCompound(TAG_ORDER));
            // WP7-R3fix U2/F-9169 空栈观测腿（R26 对称）：saveAdditional 只在非空时写 Order 键，
            // 键在而反序列化空=必然损失（ItemStack.of 坏物品 catch 后返 EMPTY 不抛，javap 实证）
            if (this.order.isEmpty()) {
                LOGGER.warn("[mrb] 挂单夹存档订单反序列化为空（物品缺注册或坏栈），订单丢失（has_order 随下次交互自愈）");
            }
        } else {
            if (tag.contains(TAG_ORDER)) {
                LOGGER.warn("[mrb] 挂单夹存档 Order 键类型不符，订单丢失（has_order 状态随下次交互自愈）");
            }
            this.order = ItemStack.EMPTY;
        }
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemHandlerCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemHandlerCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemHandlerCap = LazyOptional.of(() -> viewHandler);
    }
}
