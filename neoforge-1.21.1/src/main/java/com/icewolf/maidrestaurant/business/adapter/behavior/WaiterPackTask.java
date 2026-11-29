package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.CountertopAutomationApi;
import cn.breezeth.ordertocook.block.TakeoutBagBlock;
import cn.breezeth.ordertocook.block.entity.TakeoutBagBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.registry.ModBlocks;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.uitls.MemoryUtil;
import com.mastermarisa.maid_restaurant.uitls.WaiterScheduler;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者打包/送包裹行为（WP6 送包裹腿——wiki 0.5.4 铃单改道「上桌腿」+机制 4 外卖链玩家铃单
 * 分支；V4.1 forge 树 v2/V2DeliveryBehavior stage3 直迁裁形+Neo 冻结树 WaiterLineBehavior
 * PACK 线铃单半边收窄）。挂载=TaskWaiterMixin 追加进前置 createBrainTasks（⑫已定）；
 * 基类=前置 MaidCheckRateTask（0.5.6 CheckRate 三件白拿；节流+60t 行为时长随前置惯例）。
 *
 * <p>三腿单循环（前置池拉惯例——行为无跨 tick 自留状态，腿=target 每拍由探针重推）：</p>
 * <ol>
 * <li><b>DELIVER</b>：女仆已持铃单袋（托管在册=isActivePackage 单源识别）→走买家选点
 *     （袋 NBT delivery_pos x/z+heightmap 解 y——OTC 原生同式 TakeoutBagItem:873）→
 *     到达≤3 格{@link #placePackageAt}（V4.1 PlayerOrderManager:393-410 直迁裁形：
 *     可替换面落 OTC 袋方块+setBagStack）；落点失败={@link PlayerOrderPayment#reportDeliveryFailure}
 *     （已打包半退，V4.1 :516-525 语义）+popResource 落袋守恒（V4.1 handleDeliveryFailure 形）。</li>
 * <li><b>PACK_TAKE</b>：本店操作台（ShopLedger 容器位表 positionsOfKind(COUNTERTOP)）——
 *     ①铃单纸可打包（probe=CountertopAutomationApi PACK simulate；实打=同 API 非模拟，
 *     袋落台上方方块或掉落 ItemEntity——OTC tryPackOrder:186-209 原生双态）→PACKED 事件
 *     经 Router 臂 markPacked（既有面零新增）；②台上方 TakeoutBagBlock/落地 ItemEntity
 *     铃单袋→取入女仆背包（useWithoutItem 同序：setBagStack(EMPTY)+removeBlock）。</li>
 * </ol>
 *
 * <p>识别单源（R18/T2）：袋/纸面 orderId+order_machine.dimension 进
 * {@link PlayerOrderPayment#isActivePackage}——原生 OTC 袋/纸无托管条目零误拦；
 * 女仆→店绑定=前置 WaiterScheduler.getRestaurantKey（侍者执照，0.5.2 实证 :23-29）→
 * {@link BellOrderRedirect#resolvePairedMachine} 店机解析（WP5 单源 seam 暴露；UNIQUE 才动——
 * BLOCKED 歧义不动=宁丢不误写同族）。范围声明：仅铃单袋——NPC 外卖单打包塞速递站腿=WP7
 * 速递站落位断点（0.5.2 结构树 WaiterPackTask 右半边）；袋 NBT 缺 delivery_pos=拒取+
 * 节流 WARN（袋留原地走超时退款闭环，禁默认点装正常）。</p>
 *
 * <p>shortcut: 容器入袋腿（V4.1 placePackageAt 容器 IItemHandler 分支）本批未迁——铃单
 * 选点=OrderBellItem 选点语义（heightmap 地面），容器面真机需求出现时随 WP6' 补。
 * shortcut: 过期袋皮革转置腿（V4.1 expiredBagToLeather，fork8 回收链）未迁——持袋过期
 * 竞态窗（送达途中超时）落 placePackageAt 正常路径（canUnpack 买家侧拒拆走退款闭环），
 * 袋本体随原生 onRemove/玩家处置；皮革转置挂 WP6' D 档洗碗/补货批。</p>
 */
public class WaiterPackTask extends MaidCheckRateTask {

    public static final String UID = "mrb_waiter_pack";

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + WaiterPackTask.class.getSimpleName());

    private static final long WARN_INTERVAL_TICKS = 1200L;

    /** 走位速度/节流间隔/时长=前置侍者行为惯例（MaidPickupDishTask(60,0.4F,2.5) 同款）。 */
    private static final float MOVEMENT_SPEED = 0.4F;
    private static final int PROBE_INTERVAL = 60;
    private static final int DURATION = 60;

    /** 操作台到达判定（V4.1 CLOSE_ENOUGH_DIST=2.0 同值）。 */
    private static final double COUNTER_ARRIVE_DIST_SQR = 2.0 * 2.0;

    /** 送包裹落包判定（V4.1 PLAYER_DELIVERY_PLACE_DIST=3.0 同值）。 */
    private static final double DELIVERY_PLACE_DIST_SQR = 3.0 * 3.0;

    /** 台上方/落地袋拾取扫描半径（isOutputBlocked AABB 同口径 :389-394）。 */
    private static final double BAG_SCAN_GROW = 0.3;

    /** 腿种：DELIVER=持袋送买家选点；PACK_TAKE=操作台打包+取袋（两腿互斥，探针定）。 */
    private enum Leg { DELIVER, PACK_TAKE }

    @Nullable
    private Leg leg;

    @Nullable
    private BlockPos targetPos;

    @Nullable
    private String orderId;

    public WaiterPackTask() {
        super(ImmutableMap.of(ModEntities.TARGET_POS.get(), MemoryStatus.VALUE_ABSENT), PROBE_INTERVAL, DURATION);
    }

    @Override
    public String getUID() {
        return UID;
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, EntityMaid maid) {
        if (!super.checkExtraStartConditions(level, maid)) {
            return false;
        }
        return probe(level, maid);
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        if (targetPos != null) {
            MemoryUtil.setWalkAndLookTargetMemories(maid, targetPos, targetPos, MOVEMENT_SPEED, 0);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        if (leg == null || targetPos == null) {
            return false;
        }
        if (leg == Leg.DELIVER && findBellBagSlot(maid.getAvailableInv(false), orderId) < 0) {
            return false; // 袋已不在手（竞态）——终结由 stop 自然空跑
        }
        return !isCloseEnough(maid, targetPos, leg);
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        if (gameTime % 10L == 0L && targetPos != null) {
            maid.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                    new WalkTarget(targetPos, MOVEMENT_SPEED, 0));
        }
    }

    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        if (leg != null && targetPos != null && isCloseEnough(maid, targetPos, leg)) {
            if (leg == Leg.DELIVER) {
                actDeliver(level, maid);
            } else {
                actPackTake(level, maid, targetPos);
            }
        }
        this.leg = null;
        this.targetPos = null;
        this.orderId = null;
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 探针（checkExtraStartConditions 内；腿+目标一次定齐）============

    /** 腿探针：DELIVER（持袋）＞PACK_TAKE（本店操作台）。false=无差事（本拍跳过）。 */
    private boolean probe(ServerLevel level, EntityMaid maid) {
        // 腿 1：已持铃单袋→送达（店解绑——条目在册即送，配对翻新窗不阻断在途袋）
        IItemHandler inv = maid.getAvailableInv(false);
        int carriedSlot = inv != null ? findCarriedBellBagSlot(level, inv) : -1;
        if (carriedSlot >= 0) {
            ItemStack bag = inv.getStackInSlot(carriedSlot);
            CompoundTag nbt = DataCompat.copy(bag);
            if (nbt != null && nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)) {
                CompoundTag dp = nbt.getCompound("delivery_pos");
                BlockPos target = deliveryPointOf(level, dp.getInt("x"), dp.getInt("z"));
                if (target != null) {
                    this.leg = Leg.DELIVER;
                    this.targetPos = target;
                    this.orderId = nbt.getString("OrderId");
                    return true;
                }
                // 高度面不可解（目标区块未载）=瞬态跳过，下拍重探（禁默认点装正常）
                return false;
            }
            String key = throttleKey(level, 0L, "deliver-no-pos");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 女仆持铃单袋缺 delivery_pos（拒送留袋走超时退款闭环）：orderId={}",
                        nbt == null ? "" : nbt.getString("OrderId"));
            }
            return false;
        }
        // 腿 2：本店操作台（执照→店机解析 UNIQUE→店账容器位表→台面两查）
        RestaurantKey restaurant = WaiterScheduler.getRestaurantKey(maid);
        if (restaurant == null) {
            return false; // 无执照=非营业女仆（前置绑定面）
        }
        BellOrderRedirect.MachineResolution resolution = BellOrderRedirect.resolvePairedMachine(level, restaurant);
        if (resolution.kind() != BellOrderRedirect.Resolution.UNIQUE || resolution.machine() == null) {
            return false; // UNPAIRED/BLOCKED=本店不可解析（宁丢不误写；WARN 已在解析面）
        }
        ShopLedger ledger = resolution.machine().getData(ModAttachments.SHOP_LEDGER);
        for (Long posLong : ledger.positionsOfKind(OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey())) {
            BlockPos counterPos = BlockPos.of(posLong);
            if (!level.isLoaded(counterPos)) {
                continue; // F-7977 纯查询闸（getBlockEntity 非纯查询）
            }
            if (counterLegCandidate(level, counterPos)) {
                this.leg = Leg.PACK_TAKE;
                this.targetPos = counterPos;
                this.orderId = null; // 台腿 orderId 随到达面实取（纸/袋面各自单源识别）
                return true;
            }
        }
        return false;
    }

    /**
     * 操作台腿候选两查：①台上方袋块/落地袋（托管在册=待取）②台内铃单纸可打包
     * （simulate 全闸=纸在+未过期+餐齐+包装足，OTC getAutomationStatus:61-83）。
     */
    private boolean counterLegCandidate(ServerLevel level, BlockPos counterPos) {
        if (level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe
                && isBellBag(level, bagBe.getBagStack())) {
            return true;
        }
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            return false;
        }
        CompoundTag paperNbt = DataCompat.copy(counter.getItems().get(0));
        if (paperNbt == null) {
            return false;
        }
        String orderId = paperNbt.getString("OrderId");
        if (orderId.isEmpty()
                || !PlayerOrderPayment.get(level.getServer()).isActivePackage(orderId,
                        paperNbt.getString("order_machine.dimension"))) {
            return false; // 非铃单纸（原生/预制纸零误拦=识别单源）
        }
        return CountertopAutomationApi.execute(level, counterPos,
                CountertopAutomationApi.Action.PACK, null, true).status()
                == CountertopAutomationApi.Status.SUCCESS;
    }

    // ============ 到达动作（stop 臂；前置 MaidServeDishTask.acceptTarget 同形）============

    /** 送达臂：取袋→placePackageAt；失败=reportDeliveryFailure（半退）+落袋守恒。 */
    private void actDeliver(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        int slot = findBellBagSlot(inv, orderId);
        if (slot < 0) {
            return; // 袋已不在手（竞态/过期清除）——自然终结
        }
        ItemStack bag = inv.extractItem(slot, inv.getStackInSlot(slot).getCount(), false);
        if (bag.isEmpty()) {
            return;
        }
        CompoundTag nbt = DataCompat.copy(bag);
        String id = nbt != null ? nbt.getString("OrderId") : "";
        if (placePackageAt(level, bag, targetPos)) {
            LOGGER.info("[mrb] 铃单包裹已送达（买家拆包收口）：orderId={} at={}", id, targetPos.toShortString());
            return;
        }
        // 落点失败（占位/不可替换）=送达失败：托管半退（V4.1 :516-525 语义）+袋落女仆脚下守恒
        PlayerOrderPayment.reportDeliveryFailure(level, id);
        Block.popResource(level, maid.blockPosition(), bag);
        String key = throttleKey(level, targetPos.asLong(), "deliver-place-fail");
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 铃单包裹落点失败（送达失败半退+袋落女仆脚下）：orderId={} target={}",
                    id, targetPos.toShortString());
        }
    }

    /** 台臂：可打包铃单纸→PACK（PACKED 事件走 Router 既有臂）→台上方/落地袋取入背包。 */
    private void actPackTake(ServerLevel level, EntityMaid maid, BlockPos counterPos) {
        IItemHandler inv = maid.getAvailableInv(false);
        if (inv == null) {
            return;
        }
        if (level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter) {
            CompoundTag paperNbt = DataCompat.copy(counter.getItems().get(0));
            if (paperNbt != null) {
                String id = paperNbt.getString("OrderId");
                if (!id.isEmpty() && PlayerOrderPayment.get(level.getServer()).isActivePackage(id,
                        paperNbt.getString("order_machine.dimension"))
                        && CountertopAutomationApi.execute(level, counterPos,
                                CountertopAutomationApi.Action.PACK, null, false).success()) {
                    LOGGER.info("[mrb] 铃单打包成真（袋出台——PACKED 事件 Router 臂 markPacked 既有面）：orderId={} counter={}",
                            id, counterPos.toShortString());
                }
            }
        }
        takeBellBagAbove(level, counterPos, inv);
        takeBellBagItemEntity(level, counterPos, inv);
    }

    /** 台上方袋块取袋（OTC useWithoutItem 同序：验托管门→入包→清块）。 */
    private void takeBellBagAbove(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        if (!(level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe)) {
            return;
        }
        ItemStack bag = bagBe.getBagStack();
        if (bag.isEmpty() || !isBellBag(level, bag)) {
            return;
        }
        ItemStack left = ItemHandlerHelper.insertItemStacked(inv, bag.copy(), false);
        if (left.isEmpty()) {
            bagBe.setBagStack(ItemStack.EMPTY);
            level.removeBlock(counterPos.above(), false);
        }
        // left 非空=背包满——袋留原位下拍重试（守恒，禁半取）
    }

    /** 落地袋拾取（tryPackOrder 台上方被占=ItemEntity 掉落态 :203-209；同托管门）。 */
    private void takeBellBagItemEntity(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        double g = BAG_SCAN_GROW;
        AABB box = new AABB(counterPos.getX() - g, counterPos.getY(), counterPos.getZ() - g,
                counterPos.getX() + 1 + g, counterPos.getY() + 2, counterPos.getZ() + 1 + g);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && !e.getItem().isEmpty())) {
            ItemStack bag = entity.getItem();
            if (!isBellBag(level, bag)) {
                continue;
            }
            ItemStack left = ItemHandlerHelper.insertItemStacked(inv, bag.copy(), false);
            if (left.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(left); // 部分入包=残量回写实体（守恒）
            }
            return; // 每拍一袋（袋不叠——NBT 各异）
        }
    }

    // ============ 放包（V4.1 PlayerOrderManager.placePackageAt :393-410 直迁裁形——
    // OTC 直依赖同 classloader，registry/setBagStack 直调免 V4.1 反射面）============

    /**
     * 买家选点落袋方块：可替换面（air）→OTC 袋方块（FACING=NORTH——V4.1 同值）+
     * setBagStack 入 BE；false=目标被占（送达失败臂承接）。V4.1 容器 IItemHandler 分支
     * 未迁（shortcut 见类注）。
     */
    private static boolean placePackageAt(ServerLevel level, ItemStack pkg, BlockPos pos) {
        if (pkg.isEmpty()) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.canBeReplaced()) {
            return false;
        }
        Block bagBlock = ModBlocks.TAKEOUT_BAG.get();
        BlockState bs = bagBlock.defaultBlockState();
        if (bagBlock instanceof TakeoutBagBlock && bs.hasProperty(TakeoutBagBlock.FACING)) {
            bs = bs.setValue(TakeoutBagBlock.FACING, Direction.NORTH);
        }
        level.setBlock(pos, bs, Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof TakeoutBagBlockEntity bagBe) {
            bagBe.setBagStack(pkg.copy());
            pkg.shrink(1);
            return true;
        }
        level.removeBlock(pos, false); // BE 未成形（注册漂移信号）——不留空壳方块
        return false;
    }

    // ============ 识别与定位（单源面）============

    /** 铃单袋判定（R18 单源：托管条目在册=isActivePackage——原生袋零误拦；标记键非门）。 */
    private static boolean isBellBag(ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        if (nbt == null) {
            return false;
        }
        String id = nbt.getString("OrderId");
        return !id.isEmpty() && PlayerOrderPayment.get(level.getServer()).isActivePackage(id,
                nbt.getString("order_machine.dimension"));
    }

    /** 持袋定位（首个铃单袋槽位；-1=无）。 */
    private static int findCarriedBellBagSlot(ServerLevel level, IItemHandler inv) {
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            if (isBellBag(level, inv.getStackInSlot(slot))) {
                return slot;
            }
        }
        return -1;
    }

    /** 按 orderId 定位持袋槽位（-1=无；送达臂防换槽竞态）。 */
    private static int findBellBagSlot(@Nullable IItemHandler inv, @Nullable String id) {
        if (inv == null || id == null || id.isEmpty()) {
            return -1;
        }
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            CompoundTag nbt = DataCompat.copy(stack);
            if (nbt != null && id.equals(nbt.getString("OrderId"))) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * 买家选点 y 解（OTC 原生同式：hasChunk 闸+MOTION_BLOCKING_NO_LEAVES heightmap——
     * TakeoutBagItem:872-873；区块未载=null=瞬态跳过禁同步加载）。
     */
    @Nullable
    private static BlockPos deliveryPointOf(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static boolean isCloseEnough(EntityMaid maid, BlockPos pos, Leg leg) {
        double distSqr = maid.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return distSqr <= (leg == Leg.DELIVER ? DELIVERY_PLACE_DIST_SQR : COUNTER_ARRIVE_DIST_SQR);
    }

    private static String throttleKey(ServerLevel level, long posLong, String face) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|" + face;
    }
}
