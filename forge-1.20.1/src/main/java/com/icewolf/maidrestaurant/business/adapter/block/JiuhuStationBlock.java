package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 酒狐速递站（外卖发货口）：女仆装袋后 {@code WaiterPackTask} 塞站（塞站腿已接线
 * ——真机清偿批 R2-fix 主题 G 2026-12-03）→ 站内计时配送 → 到点自动结算发收益（配送费结算给女仆主人，
 * wiki 0.5.8⑧ 差异面——非店账本三分录，与本模组三截断面无涉）。
 *
 * <p>V4.1 冻结树 forge-1.20.1 模块直迁换形（R10 首发）：①包位 business.block→本包；
 * ②空手开 GUI 腿=V4.1 JiuhuStationMenu 面缓建（V5 呈现批未落），落位前空手右键=无交互
 * PASS（shortcut: GUI 缓建, 呈现批落位时恢复 openMenu 腿）；③注册引用换
 * {@code adapter.registry.ModItems}。方块属性面/朝向/升级装置腿/onRemove 掉落=原样直迁
 * （0.3 同源契约逐字节一致——R19 对拍件见 v5-forge-wp7 证据目录）。</p>
 */
public class JiuhuStationBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public JiuhuStationBlock() {
        super(BlockBehaviour.Properties.of().strength(1.0f).sound(SoundType.WOOD).noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    // 选中/碰撞箱直接用一整个方块（屋顶外沿也在整格内，避免判定与模型不符）
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction[] directions = context.getNearestLookingDirections();
        for (Direction direction : directions) {
            if (direction.getAxis().isHorizontal()) {
                Direction facing = direction.getOpposite();
                return this.defaultBlockState().setValue(FACING, facing);
            }
        }
        return this.defaultBlockState().setValue(FACING, Direction.NORTH);
    }

    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiuhuStationBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, blockEntity) -> JiuhuStationBlockEntity.tick(lvl, pos, st, blockEntity);
    }

    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    // OTC 升级装置（otc_upgrade_box）：手持右键速递站时消耗一个、升一级，不打开界面
    private static net.minecraft.world.item.Item otcUpgradeBoxItem() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                new net.minecraft.resources.ResourceLocation("ordertocook", "otc_upgrade_box"));
    }

    private static boolean isUpgradeBox(ItemStack stack) {
        return !stack.isEmpty() && stack.is(otcUpgradeBoxItem());
    }

    // 右键交互（1.20.1 单 use）：手持 OTC 升级装置→升级流程；其余=PASS（空手开 GUI 腿
    // =呈现批缓建，见类 javadoc 换形②）。
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof JiuhuStationBlockEntity station)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (isUpgradeBox(held)) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            station.tryUpgrade(player, hand);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof JiuhuStationBlockEntity station) {
                    // 掉落所有外卖袋
                    for (int i = 0; i < station.getContainerSize(); i++) {
                        ItemStack stack = station.getItem(i);
                        if (!stack.isEmpty()) {
                            popResource(level, pos, stack);
                        }
                    }
                }
                popResource(level, pos, new ItemStack(ModItems.JIUHU_STATION.get()));
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
