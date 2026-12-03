package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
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
 * 酒狐速递站（外卖发货口）：女仆装袋后 {@code WaiterPackTask} 塞站（F-9259 ②线落位——
 * 2026-12-03 真机清偿批：原「WP6 已落位腿」系假宣称〔git 八版零引用实证〕，本批兑现=
 * WaiterPackTask DELIVER_STATION 腿店界（半径引用 zone 单源=OTC CHAIR_SCAN_RADIUS 24，R18；
 * 接收形状=站 API 自有方界（|dx|,|dz|≤24、|dy|≤SCAN_RANGE_V=16），非 zone 圆柱——D-13 留白
 * 申报，判断书-R1-fix T5）内 {@code findNearbyStation} 取站、到点
 * {@code addDeliveryBag} 插入）→ 站内计时配送 → 到点自动结算发收益（配送费
 * 结算给女仆主人，wiki 0.5.8⑧ 差异面——非店账本三分录，与本模组三截断面无涉）。
 *
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审 11 发现的
 * 修复后形态落码，修法单源=综合判断书-WP7-R1-20261130.md）：①1.21.1 use 单口拆分——
 * 升级装置腿走 {@link #useItemOn}（ItemInteractionResult；引擎分派链=
 * ServerPlayerGameMode:325-333 实证：useItemOn 返 PASS_TO_DEFAULT→主手回落 useWithoutItem）；
 * ②BaseEntityBlock 1.21.1 需 CODEC+codec()（vanilla BaseEntityBlock:20 abstract）；
 * ③onRemove 掉落形态维持 V4.1 原样纯 onRemove（内容五袋+本块，创造路径也弹=V4.1 形态
 * 知情保留——T1 双掉落修复仅涉挂单夹，速递站无 loot 表无双发面）；④空手开 GUI 腿=
 * 呈现批缓建（shortcut: GUI 缓建, 呈现批落位时恢复）。</p>
 */
public class JiuhuStationBlock extends BaseEntityBlock {
    // codec 入参 Properties 无消费面（block 属性面=构造器硬编码 V4.1 形态）——lambda 形合法 Function
    public static final MapCodec<JiuhuStationBlock> CODEC = simpleCodec(props -> new JiuhuStationBlock());
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public JiuhuStationBlock() {
        super(BlockBehaviour.Properties.of().strength(1.0f).sound(SoundType.WOOD).noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    // 选中/碰撞箱直接用一整个方块（屋顶外沿也在整格内，避免判定与模型不符）
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Nullable
    @Override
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
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiuhuStationBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // 三元臂单行形态（钉STATION-TICK 锚——client 侧恒 null 不挂 ticker）
        return level.isClientSide ? null : (lvl, pos, st, blockEntity) -> JiuhuStationBlockEntity.tick(lvl, pos, st, blockEntity);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    // OTC 升级装置（otc_upgrade_box）：手持右键速递站时消耗一个、升一级，不打开界面
    private static net.minecraft.world.item.Item otcUpgradeBoxItem() {
        return BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("ordertocook", "otc_upgrade_box"));
    }

    private static boolean isUpgradeBox(ItemStack stack) {
        return !stack.isEmpty() && stack.is(otcUpgradeBoxItem());
    }

    // 右键交互（1.21.1 useItemOn）：手持 OTC 升级装置→升级流程；其余=PASS_TO_DEFAULT
    // （空手开 GUI 腿=呈现批缓建，见类 javadoc 换形④）
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof JiuhuStationBlockEntity station)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        ItemStack held = player.getItemInHand(hand);
        if (isUpgradeBox(held)) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            station.tryUpgrade(player, hand);
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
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
