package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 挂单夹方块实体：单个槽位，夹一张下单了(OTC)订单。
 * 无 GUI；订单具体内容不同步客户端，仅用 has_order 方块状态表达外观。
 * 对外暴露一个只读单槽物品 capability，供 Jade/WTHIT 等探测模组显示夹着的订单；
 * 漏斗等自动化无法抽插（存取只能通过右键）。
 *
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审修复后形态落码，
 * 修法单源=综合判断书-WP7-R1-20261130.md）：①capability 供给换形——NeoForge 1.21
 * capabilities rework 后 BE 无 getCapability 覆写面（vanilla BlockEntity 1.21.1 实证），
 * 只读 view handler 改经 {@code RegisterCapabilitiesEvent.registerBlockEntity} 事件注册
 * （组合根 MaidRestaurantBusiness 接线，供给器={@link #getViewHandler()}）——
 * invalidateCaps/reviveCaps 两 Forge 生命周期腿随之退役（事件供给器无缓存对无需失效对）；
 * ②V5 桥语义={@link #storeOne} 内 {@link OrderTranslator#captureAtClip} 捕获路③直呼
 * （wiki 0.5.4 机制 2「订单建立时点=订单纸进入执行位」；V4.1 到期登记表回收腿与 V5 过期
 * 语义勘误冲突裁除）；③setOrderTag（V4.1 fork9 OrderReqMarker 专用写口）V5 零消费面=裁除；
 * ④<b>T3/F-9167 时序倒置修复</b>：捕获先于状态提交+try/catch(Throwable) 护栏（异常=不落
 * 状态不扣纸）；⑤新增类 logger（mrb/OrderClip——错误必须响落日志面，既有变量不够用理由=
 * 本类原无任何 logger）；⑥<b>T4/F-9160</b>：load TAG_ORDER 精确判型（错型 WARN+置空，
 * 不再静默丢单）。</p>
 */
public class OrderClipBlockEntity extends BlockEntity {
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderClip");

    private static final String TAG_ORDER = "Order";

    private ItemStack order = ItemStack.EMPTY;

    // 只读单槽：镜像 order，拒绝任何插入/抽出，仅用于探测模组展示
    private final IItemHandler viewHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return slot == 0 ? order : ItemStack.EMPTY;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack; // 只读：拒绝插入
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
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

    public OrderClipBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ORDER_CLIP.get(), pos, state);
    }

    /** capability 供给面（RegisterCapabilitiesEvent.registerBlockEntity 提供器消费——只读探测面）。 */
    public IItemHandler getViewHandler() {
        return viewHandler;
    }

    public boolean isEmpty() {
        return order.isEmpty();
    }

    /**
     * 存入一张订单；已有订单或物品不是订单时失败（不吞物品，F-210 先验后扣）。
     * 契约五态（T3 javadoc；R2-fix F-8282 补第五态）：①拒（空/夹满/非订单纸）=false；
     * ②存+捕获成功=true；③存+未配对店（captureAtClip 内零动作语义）=仍存入 true——
     * 按设计保留（未配对店=纯前置店零动作）；④捕获链异常=中止 false+ERROR 落日志
     * （玩家纸未扣）；⑤存+坏纸（OrderId 空串/FoodList 空——captureExec warnThrottled
     * 留痕）=仍存入 true、厨房无单——boolean 压平的知情边界，三态化=挂账（F-8282 残余）。
     */
    public boolean storeOne(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !order.isEmpty() || !OrderClipBlock.isOrderItem(stack)) {
            return false;
        }
        // V5 机制 2 捕获路③：订单纸进入执行位（挂夹）=订单建立时点——storeOne 自家动作点
        // 直呼翻译器（与 ChefTakeOrderTask captureAtCounter 调用侧同形；失败观测面在
        // OrderTranslator.captureExec/resolveCore 内）。T3/F-9167：捕获先于状态提交——
        // 异常=不落状态不扣纸（use 的 F-210 先验后扣自动接住），不再「手里一张+夹里一张」。
        if (this.level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            try {
                // shortcut: captureAtClip 返回 boolean 压平「未配对/坏纸」两失败族，坏纸仅 WARN 不拒收, 若真机出现坏纸误夹反馈需求再三态化（挂账 F-8282 残余）
                OrderTranslator.captureAtClip(serverLevel, stack, this.worldPosition);
                // F-8290（旧#4）：提交腿纳入护栏——syncState 内 setBlock 抛出时状态已提交、外观未同步
                //（半提交穿出面）；提交与捕获同受 try 保护，异常一律回滚
                order = stack.copy();
                syncState();
                return true;
            } catch (Throwable t) {
                LOGGER.error("[mrb] 挂单夹捕获链异常，存入中止（玩家纸未扣）", t);
                order = ItemStack.EMPTY; // F-8290 半提交回滚（前置保证入口时 order 必 EMPTY，回滚即还原）
                return false;
            }
        }
        // F-8290：非服务端 level 臂不可达防御面——storeOne 唯一调用点=useItemOn 服务端臂
        //（OrderClipBlock 交互入口；客户端臂先拦），原 fallthrough 在此本地提交 order 且无捕获语义=死路径缺陷面，顺带闭合
        return false;
    }

    /**
     * 取下订单；夹上为空时返回空栈。
     */
    public ItemStack takeOne() {
        if (order.isEmpty()) {
            // F-8292：空臂归一——方块态 has_order 残真（load 错型置空后槽态已空而方块态未同步）
            // 在服务端交互点归一；只在「服务端+残真」时调 syncState，防空夹连点每击刷 setChanged
            //（载入期归一不可达：loadAdditional 期 level 未注入，syncState 的 level!=null 守门空转）
            if (this.level instanceof net.minecraft.server.level.ServerLevel
                    && getBlockState().getValue(OrderClipBlock.HAS_ORDER)) {
                syncState();
            }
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
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        if (!order.isEmpty()) {
            tag.put(TAG_ORDER, order.save(provider, new CompoundTag()));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        // T4/F-9160+F-8292：TAG_ORDER 精确判型——存在但错型（非 compound）→WARN+置空（丢单可见，
        // 错型响面=上方 WARN）；原「has_order 外观面由下次交互 syncState 自愈」对空夹交互不成立——
        // 外观归一点=takeOne 空臂（F-8292：载入期归一不可达——vanilla loadStatic 先 create 后
        // loadWithComponents，loadAdditional 期 level 未注入，syncState 的 level!=null 守门空转；
        // parseOptional 坏物品面=vanilla parse 自带 ERROR 留痕，mrb 不另 WARN）。
        if (tag.contains(TAG_ORDER, Tag.TAG_COMPOUND)) {
            this.order = ItemStack.parseOptional(provider, tag.getCompound(TAG_ORDER));
        } else if (tag.contains(TAG_ORDER)) {
            LOGGER.warn("[mrb] 挂单夹订单数据错型（非 compound），订单已置空（外观由 takeOne 空臂归一自愈——F-8292）");
            this.order = ItemStack.EMPTY;
        } else {
            this.order = ItemStack.EMPTY;
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return this.saveWithoutMetadata(provider);
    }
}
