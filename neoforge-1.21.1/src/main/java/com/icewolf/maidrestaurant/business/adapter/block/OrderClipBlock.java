package com.icewolf.maidrestaurant.business.adapter.block;

import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审修复后形态落码，
 * 修法单源=综合判断书-WP7-R1-20261130.md）：①1.21.1 use 单口拆分——存入腿=
 * {@link #useItemOn}（ItemInteractionResult）、取回腿={@link #useWithoutItem}
 * （引擎分派链 ServerPlayerGameMode:325-333：useItemOn 返 PASS_TO_DEFAULT→主手回落
 * useWithoutItem——1.20.1 单 use 双臂语义对齐）；②BaseEntityBlock 1.21.1 需 CODEC+codec()；
 * ③<b>T1/F-9157 双掉落修复</b>：onRemove 只弹内容（订单纸），本块物品掉落单源=loot 表
 * （data/maid_restaurant_business/loot_table/blocks/order_clip.json，1.21.1 目录单数形，
 * 含 survives_explosion 条件）——原「onRemove 弹块+loot 表」同物品双发=生存破坏 2 夹 1 纸
 * 可循环复制，已消解（玩家破坏=loot 一夹一纸，创造破坏=零掉落+内容弹，与排班表 fork10
 * 形态对齐）；④<b>T3/F-9166 判据单源</b>：{@link #isOrderItem} 类型闸委托
 * {@link OrderTranslator#isOtcOrderPaper}（与捕获判据单源）+标签闸双保险；⑤V5 桥语义接缝=
 * {@link OrderClipBlockEntity#storeOne} 内 captureAtClip 捕获路③直呼（机制 2「订单建立
 * 时点=订单纸进入执行位」）。</p>
 */
public class OrderClipBlock extends BaseEntityBlock {
    // codec 入参 Properties 无消费面（block 属性面=构造器硬编码 V4.1 形态）——lambda 形合法 Function
    public static final MapCodec<OrderClipBlock> CODEC = simpleCodec(props -> new OrderClipBlock());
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
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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

    /** 存入腿（1.21.1 useItemOn）：手持订单右键存入一张（创造模式同样消耗）。 */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !isOrderItem(stack)) {
            // 非订单持物/副手不拦截（PASS_TO_DEFAULT：主手回落 useWithoutItem 语义与 1.20.1 单 use 对齐）
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // v0.2.5-fork2（F-210）：先验证后扣减——旧实现 held.split(1) 先从手上扣掉再试存，
        // storeOne 失败（夹满/连点竞态）时那 1 张订单直接蒸发
        if (clip.storeOne(stack.copyWithCount(1))) {
            stack.shrink(1);
            playClipSound(level, pos, true);
            return ItemInteractionResult.SUCCESS;
        }
        // F-8281：存入失败（夹满/竞态）=FAIL 吃掉动作，防回落 useWithoutItem 把「存入」变成「取回旧单」
        //（引擎链=PASS_TO_DEFAULT+主手→useWithoutItem，验真 javap 实证）
        return ItemInteractionResult.FAIL;
    }

    /** 取回腿（1.21.1 useWithoutItem）：空手/非订单持物回落臂——取回夹着的订单优先放回选中主手槽。 */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() || isOrderItem(player.getOffhandItem())) {
            // F-8281：持物（含订单纸）=非取回意图——存入腿已处理或已 FAIL；取回资格=主手空且副手
            // 无订单纸（tooltip 契约「空手右键可取回」）。非订单持物保持原 PASS 语义（交回默认流程）
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return state.getValue(HAS_ORDER) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip)) {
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
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip) {
                ItemStack content = clip.content();
                if (!content.isEmpty()) {
                    Block.popResource(level, pos, content);
                }
                // T1/F-9157 双掉落修复：本块物品掉落单源=loot 表（order_clip.json，含
                // survives_explosion 条件）——此处不再 popResource 弹本块（原 onRemove 弹块
                // +loot 表同物品双发=生存破坏 2 夹 1 纸可循环复制，判断书 §T1 主修法=净删一行）。
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /**
     * 判断物品栈是否为下单了订单（带 FoodList 或 OrderId 自定义数据）。
     * T3/F-9166 判据单源（R18）：类型闸委托 {@link OrderTranslator#isOtcOrderPaper}
     * （与 captureExec 捕获判据单源——原「写口标签 contains 宽于 capture 的 instanceof 判据」
     * 双源漂移消解：伪纸在写口即拒→use 走 PASS，has_order 伪真消失）+标签闸双保险；
     * viewHandler.isItemValid 经本方法委托自动收紧。1.21.1 换形：getTag 退役→CUSTOM_DATA
     * 载体（DataCompat.copy，null=无自定义数据）。
     */
    public static boolean isOrderItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CompoundTag tag = DataCompat.copy(stack);
        return OrderTranslator.isOtcOrderPaper(stack) && tag != null
                && (tag.contains("FoodList") || tag.contains("OrderId"));
    }
}
