package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 排班表（壁挂薄板）：开关组载体+时段排班机宿主方块（0.3.x 原样恢复——2026-12-02 用户
 * 拍板「排班表 0.3.x 恢复（并入基座口径）」；并入基座=WP7 显示版 Block 差集补齐，禁推倒）。
 * 右键=绑最近打单机（沿 0.3 机制）+开排班编辑 GUI（0.3.x 原样恢复）。
 *
 * <p>V4.1 冻结树直迁换形（R10 首发）沿革+本批恢复：①包位 business.block→本包；②右键开
 * GUI 腿=V4.1 缓建 shortcut 在 :126——本批（WP10 排班恢复批 2026-12-02）恢复 openScreen
 * 腿（NetworkHooks openScreen Consumer 变体写 BlockPos——Menu 客户端构造读取；绑机腿保留，
 * 消息 lang 化 F-9165 维持）；③扫描半径=常量 {@link ScheduleBoardBlockEntity}
 * （16/16 同默认值）；④playerDestroy 掉落=fork10 十一.27 形态维持（创造模式不弹）。
 * 本批恢复面=getTicker（服务端臂调 {@link ScheduleBoardBlockEntity#tick}——时段机 100t
 * 内部门在 BE 侧，速递站 getTicker 仓内先例同款）+开屏腿；V4.1 退役腿（时段机/激活缓存/
 * 反射 active）恢复面在 BE 类注（0.3.x 原样恢复拍板口径）。</p>
 */
public class ScheduleBoardBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    // 壁挂排班表薄板：宽14（x1~15）、高7（y4~11）、厚1.5，贴在方块朝外一侧
    private static final VoxelShape NORTH = Block.box(1.0, 4.0, 14.5, 15.0, 11.0, 16.0);
    private static final VoxelShape SOUTH = Block.box(1.0, 4.0, 0.0, 15.0, 11.0, 1.5);
    private static final VoxelShape WEST = Block.box(14.5, 4.0, 1.0, 16.0, 11.0, 15.0);
    private static final VoxelShape EAST = Block.box(0.0, 4.0, 1.0, 1.5, 11.0, 15.0);

    public ScheduleBoardBlock() {
        super(BlockBehaviour.Properties.of().strength(0.5f).sound(SoundType.WOOD).noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return switch ((Direction)state.getValue(FACING)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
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
        return new ScheduleBoardBlockEntity(pos, state);
    }

    /** 时段机 ticker（0.3.x 原样恢复——服务端臂每 tick 调 BE.tick，100t 检查门在 BE 侧；速递站 getTicker 仓内先例同款）。 */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, blockEntity) -> ScheduleBoardBlockEntity.tick(lvl, pos, st, blockEntity);
    }

    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            // 客户端臂仅返回 SUCCESS（openScreen 在服务端臂——Forge use 约定；绑机提示由
            // 服务端 sendSystemMessage 下发）
            return InteractionResult.SUCCESS;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ScheduleBoardBlockEntity)) {
            return InteractionResult.PASS;
        }
        ScheduleBoardBlockEntity board = (ScheduleBoardBlockEntity)be;
        // 尝试自动绑定最近的打单机（WP7-R2fix T8/F-9165：消息 lang 化——样式随原 §a/§e
        // 语义改 ChatFormatting，与 jiuhu 消息 translatable 形态对齐）
        if (!board.hasBoundMachine()) {
            if (board.tryBindNearestMachine(level)) {
                player.sendSystemMessage(Component.translatable("message.business.board.bound")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            } else {
                // v0.2.5-fork2（F-218 微缓解）：删除失败分支的二次全扫（仅为区分提示文案），
                // 改为合并提示（扫描范围=BE 常量 16/16，V4.1 PerformanceConfig 键退役）
                player.sendSystemMessage(Component.translatable("message.business.board.bind_fail",
                        ScheduleBoardBlockEntity.SCAN_RANGE_H, ScheduleBoardBlockEntity.SCAN_RANGE_V)
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            }
        }
        // 0.3.x 原样恢复（2026-12-02 用户拍板）：绑机腿后开排班编辑 GUI（菜单供给=BE
        // getMenuProvider；NetworkHooks openScreen Consumer 变体写 BlockPos——Menu 客户端
        // 构造读取；绑机与否都开 GUI=0.3.x 同形态）
        if (player instanceof ServerPlayer serverPlayer) {
            net.minecraftforge.network.NetworkHooks.openScreen(serverPlayer, board.getMenuProvider(),
                    buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.SUCCESS;
    }

    // fork10 十一.27：掉落从 onRemove（任何移除路径都弹，含创造模式=额外掉落）移到玩家破坏路径
    @Override
    public void playerDestroy(Level level, net.minecraft.world.entity.player.Player player,
                              BlockPos pos, BlockState state,
                              @javax.annotation.Nullable net.minecraft.world.level.block.entity.BlockEntity blockEntity,
                              net.minecraft.world.item.ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide && !player.getAbilities().instabuild) {
            popResource(level, pos, new ItemStack(ModItems.SCHEDULE_BOARD.get()));
        }
    }

}
