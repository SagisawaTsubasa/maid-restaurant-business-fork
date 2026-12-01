package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
 * 排班表（壁挂薄板）：开关组+时段排班载体方块（开关组存排班表 BE——wiki 0.5.8 定稿批裁决；
 * 时段排班机 WP10 主题④自 0.3.x 抽回），右键=绑最近打单机+开 GUI（沿 0.3 机制）。
 *
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审修复后形态
 * 落码，修法单源=综合判断书-WP7-R1-20261130.md）：①1.21.1 use 单口拆分——绑机腿在
 * {@link #useItemOn}/{@link #useWithoutItem} 双口同源（{@link #tryBindServer} 单源，
 * R18 判据/文案单面）；②BaseEntityBlock 1.21.1 需 CODEC+codec()；③<b>T8/F-9165</b>：
 * 绑机消息硬编码中文→lang 化（board.bound/bind_fail 两键——键名全串不入本 javadoc，
 * Component.translatable+ChatFormatting，与 jiuhu 消息形态对齐）；④右键开 GUI 腿=
 * WP10 主题④已恢复（openMenu MenuProvider+buf 传位——「GUI 缓建」shortcut 已兑现销账）；
 * ⑤扫描半径=V4.1 PerformanceConfig
 * 键退役，常量 {@link ScheduleBoardBlockEntity}（16/16 同默认值）；⑥playerDestroy 掉落
 * =原样直迁（fork10 十一.27 形态：创造模式不弹）。时段排班机/反射打单机 active 腿=WP10
 * 主题④自 0.3.x 抽回（见 BE 类 javadoc）；激活缓存/激活通知两腿维持 V5 裁除（拆排班表
 * 不动打单机 active 状态，玩家手动重开）。</p>
 */
public class ScheduleBoardBlock extends BaseEntityBlock {
    // codec 入参 Properties 无消费面（block 属性面=构造器硬编码 V4.1 形态）——lambda 形合法 Function
    public static final MapCodec<ScheduleBoardBlock> CODEC = simpleCodec(props -> new ScheduleBoardBlock());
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

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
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

    /** 时段排班机 tick（WP10 主题④——0.3.0 原样 getTicker 服务端臂；泛型 lambda unchecked=0.3.0 原形态）。 */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, tickPos, tickState, tickBlockEntity) ->
                ScheduleBoardBlockEntity.tick(lvl, tickPos, tickState, tickBlockEntity);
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
        return new ScheduleBoardBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** 绑机单源（T8：两 use 口同源调用——判据/文案单面，R18）；客户端臂只出 SUCCESS 预测。 */
    private static InteractionResult bindInteraction(Level level, BlockPos pos, Player player) {
        if (level.isClientSide) {
            // 客户端臂仅返回 SUCCESS 预测（openMenu 腿在下方服务端臂——WP10 主题④已恢复；
            // 0.3.0 客户端静态 pendingBlockPos 黑科技已撤为 IMenuTypeExtension buf 形态；
            // 绑机提示由服务端 sendSystemMessage 下发）
            return InteractionResult.SUCCESS;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ScheduleBoardBlockEntity)) {
            return InteractionResult.PASS;
        }
        ScheduleBoardBlockEntity board = (ScheduleBoardBlockEntity)be;
        // 尝试自动绑定最近的打单机
        if (!board.hasBoundMachine()) {
            if (board.tryBindNearestMachine(level)) {
                player.sendSystemMessage(Component.translatable("message.business.board.bound")
                        .withStyle(ChatFormatting.GREEN));
            } else {
                // v0.2.5-fork2（F-218 微缓解）：删除失败分支的二次全扫（仅为区分提示文案），
                // 改为合并提示（扫描范围=BE 常量 16/16，V4.1 PerformanceConfig 键退役）
                player.sendSystemMessage(Component.translatable("message.business.board.bind_fail",
                        ScheduleBoardBlockEntity.SCAN_RANGE_H, ScheduleBoardBlockEntity.SCAN_RANGE_V)
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
        // WP10 主题④：GUI 腿恢复（0.3.x 排班表 UI 抽回——openMenu MenuProvider+buf 传位，
        // client MenuType factory 解 buf 构造；前置 RestockOrderItem:58 同式）
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.openMenu(board.getMenuProvider(), buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.SUCCESS;
    }

    /** 绑机腿（1.21.1 useItemOn——手持任意物品右键同绑机语义；PASS→PASS_TO_DEFAULT 回落 useWithoutItem 同口复检，BE 判据幂等无副作用）。 */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return switch (bindInteraction(level, pos, player)) {
            case PASS -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            default -> ItemInteractionResult.SUCCESS;
        };
    }

    /** 绑机腿（1.21.1 useWithoutItem——空手右键）。 */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        return bindInteraction(level, pos, player);
    }

    // fork10 十一.27：掉落从 onRemove（任何移除路径都弹，含创造模式=额外掉落）移到玩家破坏路径
    @Override
    public void playerDestroy(Level level, Player player,
                              BlockPos pos, BlockState state,
                              @Nullable BlockEntity blockEntity,
                              ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide && !player.getAbilities().instabuild) {
            popResource(level, pos, new ItemStack(ModItems.SCHEDULE_BOARD.get()));
        }
    }

}
