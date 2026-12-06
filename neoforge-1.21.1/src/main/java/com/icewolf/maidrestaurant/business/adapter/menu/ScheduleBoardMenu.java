package com.icewolf.maidrestaurant.business.adapter.menu;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes;
import com.icewolf.maidrestaurant.business.domain.ShopRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import javax.annotation.Nullable;

/**
 * 排班表菜单（V5-WP10 主题④排班表恢复——0.3.0 同名类直迁换形：撤 0.3.0 客户端静态
 * pendingBlockPos 网段黑科技，双端统一 (id, inv, blockPos) 构造（buf 传位 BE 现场解析
 * ——IMenuTypeExtension 标准网络菜单形态）。本类落 adapter/menu，Screen/Client 落
 * adapter/client（R1-fix T4/F-9210——GUI 组合整体住 adapter 层，presentation 零 adapter
 * import，package-info 保证满格不放宽）。
 *
 * <p>0.3.0 裁形：getMinPlatesToWash 配读行裁除（两阈值载体=打单机附件，V5 裁定
 * 2026-11-10 R3#10；GUI 无阈值行）；其余开关/时段读面 0.3.0 原样。现状订正（判断书-R1
 * T8/[7]——F-9262/D-2 复活）：minPlatesSynced DataSlot 配读行已恢复（服务端逐拍读附件
 * 现值供差分探测）、GUI 阈值行已回——裁除句为沿革记录。</p>
 */
public class ScheduleBoardMenu extends AbstractContainerMenu {

    private final ScheduleBoardBlockEntity blockEntity;
    private final BlockPos blockPos;

    /**
     * 洗碗下限阈值菜单同步缓存（F-9262 案 B DataSlot 载体——客户端 set() 由 vanilla
     * ContainerSynchronizer 推送写入；服务端 get() 逐拍读附件现值供差分探测，客户端
     * get() 返本缓存。零业务写义务：写面=TYPE_MIN_PLATES 包）。
     */
    private int minPlatesSynced;

    /**
     * 备菜阈值菜单同步缓存（V5.0 备菜阈值批 S3——D-新⑥ 照洗碗 DataSlot 载体同构；
     * 零业务写义务：写面=TYPE_STOCK_THRESHOLD 包）。
     */
    private int stockThresholdSynced;

    /** 双端统一构造：服务端=MenuProvider.createMenu 传位；客户端=MenuType factory 解 buf 传位。 */
    public ScheduleBoardMenu(int id, Inventory inventory, BlockPos blockPos) {
        super(ModMenuTypes.SCHEDULE_BOARD.get(), id);
        this.blockPos = blockPos;
        BlockEntity be = inventory.player.level().getBlockEntity(blockPos);
        this.blockEntity = be instanceof ScheduleBoardBlockEntity board ? board : null;
        this.addDataSlot(new DataSlot() {
            @Override
            public int get() {
                // 服务端=附件现值（差分推送探测源）；客户端=同步缓存（附件不同步到客户端——
                // OTC BE update tag 不含 fork 附件，读缓存是唯一通道）
                if (ScheduleBoardMenu.this.blockEntity != null
                        && ScheduleBoardMenu.this.blockEntity.getLevel() != null
                        && !ScheduleBoardMenu.this.blockEntity.getLevel().isClientSide) {
                    return readMachineMinPlates();
                }
                return minPlatesSynced;
            }

            @Override
            public void set(int value) {
                minPlatesSynced = value;
            }
        });
        // 备菜阈值 DataSlot（V5.0 备菜阈值批 S3——D-新⑥ 照洗碗载体同构）
        this.addDataSlot(new DataSlot() {
            @Override
            public int get() {
                if (ScheduleBoardMenu.this.blockEntity != null
                        && ScheduleBoardMenu.this.blockEntity.getLevel() != null
                        && !ScheduleBoardMenu.this.blockEntity.getLevel().isClientSide) {
                    return readMachineStockThreshold();
                }
                return stockThresholdSynced;
            }

            @Override
            public void set(int value) {
                stockThresholdSynced = value;
            }
        });
    }

    /**
     * 服务端附件现值读（F-9262/D-2）：绑定机附件 ShopRules.minPlatesToWash；无绑定机/
     * 机缺位/未载=缺省 {@link ShopRules#DEFAULT_MIN_PLATES_TO_WASH}（与 WaiterWashTask
     * 消费面无板缺省同口径——D-2 forge minPlatesToWashOf 形态）。绑机解析链单源=
     * {@link #boundShopRules()}（R18：两阈值同构读面禁判据链复制）。
     */
    private int readMachineMinPlates() {
        ShopRules rules = boundShopRules();
        return rules != null ? rules.minPlatesToWash() : ShopRules.DEFAULT_MIN_PLATES_TO_WASH;
    }

    /**
     * 服务端备菜阈值现值读（V5.0 备菜阈值批 S3——D-新⑥ 照 readMachineMinPlates 同构；
     * 缺省臂={@link ShopRules#DEFAULT_STOCK_THRESHOLD}）。
     */
    private int readMachineStockThreshold() {
        ShopRules rules = boundShopRules();
        return rules != null ? rules.stockThreshold() : ShopRules.DEFAULT_STOCK_THRESHOLD;
    }

    /**
     * 绑定机 ShopRules 附件解析单源（无绑定机/机缺位/未载/判型不符=null——两阈值读面
     * 共用此判据链，缺省臂由调用方按各自默认值承接）。
     */
    @Nullable
    private ShopRules boundShopRules() {
        ScheduleBoardBlockEntity board = ScheduleBoardMenu.this.blockEntity;
        if (board == null || !board.hasBoundMachine() || board.getBoundMachinePos() == null
                || board.getLevel() == null) {
            return null;
        }
        if (!board.getLevel().isLoaded(board.getBoundMachinePos())) {
            return null;
        }
        return board.getLevel().getBlockEntity(board.getBoundMachinePos())
                instanceof OrderMachineBlockEntity machine
                ? machine.getData(ModAttachments.SHOP_RULES)
                : null;
    }

    public BlockPos getBlockPos() {
        return this.blockPos;
    }

    @Nullable
    public ScheduleBoardBlockEntity getBlockEntity() {
        return this.blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.blockEntity != null) {
            return this.blockEntity.getLevel().getBlockEntity(this.blockEntity.getBlockPos()) == this.blockEntity;
        }
        return false; // T1a-2/F-9198：BE 缺位即关（vanilla 标准形态——0.3.0「跨维/未加载也允许打开」在 V5 网络面=敞口，写入面全落空）
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    // 配置读取方法（优先从 BE 读，客户端 BE 缺位返回默认值——0.3.0 原样）
    public boolean isAutoEnabled() { return blockEntity != null && blockEntity.isAutoEnabled(); }
    public boolean isAutoDelivery() { return blockEntity != null && blockEntity.isAutoDelivery(); }
    public boolean isAutoPackaging() { return blockEntity != null && blockEntity.isAutoPackaging(); }
    public boolean isAutoCooking() { return blockEntity != null && blockEntity.isAutoCooking(); }
    public boolean isAutoPreCooking() { return blockEntity != null && blockEntity.isAutoPreCooking(); }
    public boolean isAutoCollect() { return blockEntity != null && blockEntity.isAutoCollect(); }
    public boolean isAutoWash() { return blockEntity != null && blockEntity.isAutoWash(); }
    public int getWorkSchedule() { return blockEntity != null ? blockEntity.getWorkSchedule() : 2; }
    public boolean isBellEnabled() { return blockEntity != null && blockEntity.isBellEnabled(); }
    public boolean isAutoAccept() { return blockEntity != null && blockEntity.isAutoAccept(); }
    // F-9336：getScheduleName 删除——原「全天」缺省字面与其唯一消费点（屏 :59/:62）随 lang 化
    // 退役，时段映射单源=ScheduleBoardBlockEntity.scheduleNameKey（屏直呼）

    /** 洗碗下限阈值读（F-9262 GUI 行显示面——DataSlot 同步缓存/服务端附件现值，见构造器）。 */
    public int getMinPlatesToWash() { return this.minPlatesSynced; }

    /** 备菜阈值读（V5.0 备菜阈值批 GUI 行显示面——DataSlot 同构，见构造器）。 */
    public int getStockThreshold() { return this.stockThresholdSynced; }
}
