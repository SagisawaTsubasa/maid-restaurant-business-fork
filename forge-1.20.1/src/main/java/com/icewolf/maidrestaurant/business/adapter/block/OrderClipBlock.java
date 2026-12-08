package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 挂单夹：贴在操作台旁墙上的横向金属夹轨，无 GUI、无碰撞薄板，只夹一张订单。
 *
 * <p>手持订单右键存入（创造模式也消耗一张，一单一客），空手右键取回；外观随 {@link #HAS_ORDER}
 * 在空夹 / 夹着订单两个模型间切换。碰撞与选取箱只覆盖贴墙的夹轨，垂下的订单纸可穿过、不挡路。</p>
 *
 * <p>V4.1 冻结树直迁换形（R10 首发）：包位 business.block→本包+注册引用换
 * adapter.registry.ModItems。方块属性面/贴墙放置/HAS_ORDER 二态/右键存取语义=原样直迁
 * （0.3 同源契约逐字节一致——R19 对拍件见 v5-forge-wp7 证据目录）。V5 桥语义接缝=
 * {@link OrderClipBlockEntity#storeOne} 内 captureAtClip 捕获路③直呼（机制 2「订单建立
 * 时点=订单纸进入执行位」——挂夹也建单=提前做=提前开火）。</p>
 */
public class OrderClipBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty HAS_ORDER = BooleanProperty.create("has_order");

    // 夹轨贴墙：以北面墙为例，轨道位于 z=14~16、y=10~13.5，订单纸模型垂下但不参与碰撞
    private static final VoxelShape NORTH = Block.box(1.0, 10.0, 14.0, 15.0, 13.5, 16.0);
    private static final VoxelShape SOUTH = Block.box(1.0, 10.0, 0.0, 15.0, 13.5, 2.0);
    private static final VoxelShape WEST = Block.box(14.0, 10.0, 1.0, 16.0, 13.5, 15.0);
    private static final VoxelShape EAST = Block.box(0.0, 10.0, 1.0, 2.0, 13.5, 15.0);

    public OrderClipBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.6f).sound(SoundType.METAL).noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HAS_ORDER, false));
    }


    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction facing;
        if (face.getAxis().isHorizontal()) {
            // 贴在被点的竖直侧面：FACING 取点击面本身（从墙面朝外、朝向玩家），与1.20.1一致；不能getOpposite()否则贴到墙背面
            facing = face;
        } else {
            // 点在上 / 下面时，沿玩家水平朝向贴墙
            facing = context.getHorizontalDirection().getOpposite();
        }
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HAS_ORDER);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OrderClipBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** 右键交互（1.20.1 单 use）：
     *  空手=取回夹着的订单（优先放回当前选中的主手槽）；手持订单=存入一张（创造模式同样消耗）。 */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean storing = isOrderItem(held);
        if (!storing && !held.isEmpty()) {
            // 非订单持物不拦截（1.21 useItemOn 同语义：交回默认流程）
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return storing || state.getValue(HAS_ORDER) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip)) {
            return InteractionResult.PASS;
        }
        if (storing) {
            // v0.2.5-fork2（F-210）：先验证后扣减——旧实现 held.split(1) 先从手上扣掉再试存，
            // storeOne 失败（夹满/连点竞态）时那 1 张订单直接蒸发
            if (clip.storeOne(held.copyWithCount(1))) {
                held.shrink(1);
                playClipSound(level, pos, true);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        ItemStack taken = clip.takeOne();
        if (taken.isEmpty()) {
            return InteractionResult.PASS;
        }
        giveBack(player, taken);
        playClipSound(level, pos, false);
        return InteractionResult.SUCCESS;
    }

    /** 取回的订单优先放回玩家当前选中的主手槽（与厨具架交互习惯一致），放不下再进背包。 */
    private static void giveBack(Player player, ItemStack stack) {
        var inventory = player.getInventory();
        int selected = inventory.selected;
        if (inventory.getItem(selected).isEmpty()) {
            inventory.setItem(selected, stack);
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static void playClipSound(Level level, BlockPos pos, boolean add) {
        level.playSound(null, pos, add ? SoundEvents.ITEM_FRAME_ADD_ITEM : SoundEvents.ITEM_FRAME_REMOVE_ITEM,
                SoundSource.BLOCKS, 0.8f, 1.0f);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip) {
                ItemStack content = clip.content();
                if (!content.isEmpty()) {
                    Block.popResource(level, pos, content);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /**
     * 判断物品栈是否为下单了订单：类型闸（OTC OrderItem）=OrderTranslator.isOtcOrderPaper
     * 单源委托（R18——写口与捕获判据同源，WP7-R2fix T3/F-9166）+标签闸
     * （FoodList/OrderId）双保险；伪纸在写口即拒（use 走 PASS 非订单持物臂）。
     */
    public static boolean isOrderItem(ItemStack stack) {
        if (stack == null || !OrderTranslator.isOtcOrderPaper(stack)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && (tag.contains("FoodList") || tag.contains("OrderId"));
    }
}
