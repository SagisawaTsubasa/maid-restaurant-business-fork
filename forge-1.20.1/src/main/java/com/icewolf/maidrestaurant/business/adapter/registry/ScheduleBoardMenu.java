package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 排班表开屏容器（V5 WP10 排班恢复批——0.3.12.3 ScheduleBoardMenu 低换形直迁，考古件=
 * temp\wb-review\v5-forge-wp10\0312-ScheduleBoardMenu.java；包位换形 menu→adapter.registry
 * 毗邻=V5 分层注记，ModMenuTypes 同包直呼）：双构造（服务端 BE 面/客户端 FriendlyByteBuf
 * 读 BlockPos——MenuType 经 {@code IMenuTypeExtension.create(ScheduleBoardMenu::new)} 工厂
 * 接线，签名匹配 IContainerFactory）；stillValid 服务端臂=平台静态 Block 变体（1.20.1 唯一
 * 重载，javap 实证——F-9210 距离闸）/客户端 BE 缺席放行（0.3.x 原样——NULL access 恒 true）；+
 * quickMoveStack 恒空（纯开关面板无槽位，0.3.x 原样）。配置读取=board() 现取单源（客户端
 * getter=按 blockPos 现取，构造期不冻结——F-9213 构造期 null 定死终身消解；缺席窗=回默认
 * 呈现+按钮禁用〔Screen render hasBoard 闸〕，GUI 只读呈现+按钮点击发 C2S 设值——
 * ScheduleBoardNetwork.sendUpdate 单源）；设值真值回推走 BE getUpdatePacket（syncToClient），
 * 菜单不缓存（每次打开新实例）。
 */
public class ScheduleBoardMenu extends AbstractContainerMenu {
    private final ScheduleBoardBlockEntity blockEntity;
    private final BlockPos blockPos; // 客户端存储方块位置
    private final ContainerLevelAccess access;
    private final Player player;
    private final boolean isClient;

    // 服务端构造函数
    public ScheduleBoardMenu(int id, Inventory inventory, ScheduleBoardBlockEntity blockEntity) {
        super(ModMenuTypes.SCHEDULE_BOARD.get(), id);
        this.blockEntity = blockEntity;
        this.blockPos = blockEntity.getBlockPos();
        this.player = inventory.player;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());
        this.isClient = false;
    }

    // 客户端构造函数
    public ScheduleBoardMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        super(ModMenuTypes.SCHEDULE_BOARD.get(), id);
        this.blockPos = buf.readBlockPos();
        BlockEntity be = inventory.player.level().getBlockEntity(this.blockPos);
        if (be instanceof ScheduleBoardBlockEntity) {
            this.blockEntity = (ScheduleBoardBlockEntity)be;
        } else {
            this.blockEntity = null;
        }
        this.player = inventory.player;
        this.access = ContainerLevelAccess.NULL;
        this.isClient = true;
    }

    public BlockPos getBlockPos() {
        return this.blockPos;
    }

    /**
     * BE 现取单源（F-9213 构造期冻结消解——T4）：服务端臂/已命中=直接回构造字段；客户端臂=
     * 按 blockPos 现取（ClientChunkCache 纯查询不促载）。缺席（区块未载/BE 换型）=null。
     * R18：全部 getter+getBlockEntity 经本访问器，禁内联复制现取表达式。
     */
    private ScheduleBoardBlockEntity board() {
        if (blockEntity != null) {
            return blockEntity;
        }
        if (isClient && player.level().getBlockEntity(blockPos) instanceof ScheduleBoardBlockEntity live) {
            return live;
        }
        return null;
    }

    /** BE 在位判定（Screen render 每帧闸——缺席窗按钮禁用=不可编辑态可见，F-9213）。 */
    public boolean hasBoard() {
        return board() != null;
    }

    public ScheduleBoardBlockEntity getBlockEntity() {
        return board();
    }

    @Override
    public boolean stillValid(Player player) {
        // F-9210：服务端臂=平台静态 Block 变体（1.20.1 唯一重载 javap 实证——手写 BE 同一性
        // 替换为距离闸，8 格外菜单自关+每 tick 促载回载循环消亡；「板被拆/换」关闭语义由
        // getBlockState(pos).is(block) 天然覆盖）；客户端臂=ContainerLevelAccess.NULL
        // evaluate 恒空→orElse(true)=0.3.x「客户端 BE 缺席放行」契约原样。
        return AbstractContainerMenu.stillValid(this.access, player, ModBlocks.SCHEDULE_BOARD.get());
    }

    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    // 配置读取：board() 现取单源（R18）——客户端缺席窗=回默认呈现（F-9213 构造期不冻结）
    public boolean isAutoEnabled() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoEnabled(); }
    public boolean isAutoDelivery() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoDelivery(); }
    public boolean isAutoPackaging() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoPackaging(); }
    public boolean isAutoPreCooking() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoPreCooking(); }
    public boolean isAutoCollect() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoCollect(); }
    public boolean isAutoWash() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoWash(); }
    public int getMinPlatesToWash() { ScheduleBoardBlockEntity b = board(); return b == null ? 3 : b.getMinPlatesToWash(); }

    /**
     * 备菜阈值读（055h GUI 行显示面——board() 现取单源家族形，缺席窗=缺省 0=关态真值）。
     * Neo DataSlot 同步缓存载体=附件不同步的补偿面；forge BE 全 tag 同步（getUpdatePacket）
     * 既有通道承载同语义=宿主差自然满足申报（零 DataSlot 面）。
     */
    public int getStockThreshold() { ScheduleBoardBlockEntity b = board(); return b == null ? 0 : b.getStockThreshold(); }
    public int getWorkSchedule() { ScheduleBoardBlockEntity b = board(); return b == null ? 2 : b.getWorkSchedule(); }
    public boolean isBellEnabled() { ScheduleBoardBlockEntity b = board(); return b != null && b.isBellEnabled(); }
    public boolean isAutoAccept() { ScheduleBoardBlockEntity b = board(); return b != null && b.isAutoAccept(); }
    public String getScheduleName() { ScheduleBoardBlockEntity b = board(); return b == null ? "全天" : b.getScheduleName(); }
}
