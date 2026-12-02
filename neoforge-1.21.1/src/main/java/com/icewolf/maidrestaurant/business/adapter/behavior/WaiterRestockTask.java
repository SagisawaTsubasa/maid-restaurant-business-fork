package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.ShelfBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.api.IMaidStorage;
import com.mastermarisa.maid_restaurant.core.storage.StorageRegistry;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.ChefScheduler;
import com.mastermarisa.maid_restaurant.utils.InvUtil;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·包装架补货（D 档④，wiki 0.5.8 用户裁「V4.1 有、V5 规格无需补」；WP11 主题③回植——
 * Neo WP6 静默缩水欠账补齐，设计源=Forge 线 v5.0-forge @5578369 同名类直迁，补货链逐字保形；
 * 补餐盘/包装袋=本任务皮革补给面承载，打包面=Neo 既有 {@link WaiterPackTask} 独立件不重复）。
 * 链=包装架缺额（OTC ShelfBlock papers&lt;10）→ 取皮革（先女仆背包后 storageZone 内
 * IMaidStorage 源）→ 走位 → 写 papers 属性放入（V4.1-F RestockBridge.putLeatherToShelf
 * 零换形直迁；音效腿省略=外观面，行为面等价）。
 *
 * <p>两段走位以背包持革自观察分相（无实例状态，跨女仆共享安全；同 ChefTakeOrderTask
 * 口径）：无革=走料源（到点 extract 入背包）→ 下窗有革=走货架（到点 put）。断供风险实证
 * 背景：OTC 原生只自动化「架→台」最后一段（RestaurantSupplyCompatApi 官方通道），货架
 * 断供卡死装盘/打包链（MISSING_PLATE/PACKAGING 无自动恢复）——本任务=storageZone→货架
 * 实物补给腿。断供（缺额货架在而全店无皮革）=check 节流 WARN 可见（F-9148）。
 * API 实证（0.5.3 Neo 反编译树 src-maid_restaurant-0.5.3+OTC 1.3.6 反编译树）：
 * RestaurantSupplyCompatApi 三态 SupplyType（PACKAGING/CLEAN_PLATE/DIRTY_PLATE）=官方通道
 * 面（本任务不直调——架→台由 OTC 自拉）；ShelfBlock papers IntegerProperty 识别+写入=
 * OtcStorage.kindOf 注册键单源（R18/F-9150，先例=OtcStorage 同款直 getValue 同信任级；
 * PlateShelfBlock=PLATE_SHELF≠SHELF 排除）；IMaidStorage.count/extract、
 * ChefScheduler.getStorageZone、StorageRegistry.tryGetAt（0.5.3 :25 实证）；
 * InvUtil.take(ServerLevel,BlockPos,IMaidStorage,IItemHandler,Ingredient,int)→boolean
 * 守恒三腿（extract→insertItemStacked 全背包→insert 回写料源→余量 ItemEntity 掉落，
 * 0.5.3 :244 实证——F-9135 取皮链换宿主单源）。货架发现=prepZone+storageZone 两区扫
 * （shortcut: 区外货架不发现，<何时升级>=施工定⑪ 定位链直迁批）。皮革源取料=IMaidStorage
 * 单源（OtcStorage 注册面，黑名单/能力掩码由注册面统一把关）。</p>
 *
 * <p>Neo 形态适配（forge 实形态差五笔，逐笔申报在 plan.reason）：①锁键=TARGET_POS
 * VALUE_ABSENT（Neo 1.21.1 家规）；②五覆写 catch(Throwable)+logGuard 护栏（Neo T1/R3fix
 * 纪律）；③warnThrottled F-8302 键文分离；④{@code new ResourceLocation(..)}→
 * {@code ResourceLocation.fromNamespaceAndPath(..)}（1.21.1 构造器私有化）；⑤锁键外
 * 行为面（两遍法/守恒补偿/双区扫描/需量口径）与 forge 逐字同形。</p>
 */
public class WaiterRestockTask extends MaidCheckRateTask {

    public static final String UID = "MrbRestock";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterRestock");
    /** OTC ShelfBlock papers 属性满值（V4.1-F MAX_SHELF_PAPERS 同值；OTC papers 0..10 实证）。 */
    public static final int MAX_SHELF_PAPERS = 10;
    /** 补货耗材（V4.1-F LEATHER_ID 同值：minecraft:leather——外卖打包耗材）。 */
    public static final ResourceLocation LEATHER_ID = ResourceLocation.fromNamespaceAndPath("minecraft", "leather");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterRestockTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        super(ImmutableMap.of(ModEntities.TARGET_POS.get(), MemoryStatus.VALUE_ABSENT),
                maxInterval, 60);
        this.movementSpeed = movementSpeed;
        this.closeEnoughDistSqr = closeEnoughDist * closeEnoughDist;
    }

    @Override
    public String getUID() {
        return UID;
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, EntityMaid maid) {
        try {
            if (!super.checkExtraStartConditions(level, maid)) {
                return false;
            }
            BlockPos shelf = findDeficitShelf(level, maid);
            if (shelf == null) {
                return false;
            }
            boolean supplied = countLeather(maid) > 0 || findLeatherSource(level, maid) != null;
            if (!supplied) {
                warnThrottled(level, maid, "no-leather", "有缺额货架但全店无皮革（包装断供）");
            }
            return supplied;
        } catch (Throwable t) {
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target;
            if (countLeather(maid) > 0) {
                target = findDeficitShelf(level, maid);
                if (target == null) {
                    return;
                }
            } else {
                target = findLeatherSource(level, maid);
                if (target == null) {
                    return;
                }
            }
            if (isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, target, target, this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            logGuard(level, "start", t);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            return target != null && !isCloseEnough(maid, target);
        } catch (Throwable t) {
            logGuard(level, "canStillUse", t);
            return false; // 降级=本拍不续，行为自然 stop
        }
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (gameTime % 10L == 0L) {
                BlockPos pos = walkTargetOf(maid);
                if (pos != null) {
                    MemoryUtil.setIfAbsent(maid, MemoryModuleType.WALK_TARGET,
                            new WalkTarget(pos, this.movementSpeed, 0));
                }
            }
        } catch (Throwable t) {
            logGuard(level, "tick", t);
        }
    }

    /**
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，DisposeOrderTask 同构）：写=start 走位三写+
     * tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂（自定义锚键）；
     * 清=stop 双清（vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS——上游行为
     * 全家同键=同优先级互斥的显式第二道闸，Neo 1.21.1 口径）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            }
        } catch (Throwable t) {
            logGuard(level, "stop", t);
        }
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——DisposeOrderTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterRestockTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 到点动作分相：料源=抽皮入包；货架=放皮写 papers。 */
    private void arrive(ServerLevel level, EntityMaid maid, BlockPos target) {
        if (papersProperty(level.getBlockState(target)) != null) {
            putLeatherToShelf(level, maid, target);
        } else {
            takeLeatherFromSource(level, maid, target);
        }
    }

    /**
     * 取皮段：宿主 InvUtil.take 单源（F-9135：守恒三腿=extract→insertItemStacked
     * 全背包→insert 回写料源→余量 ItemEntity 掉落可见，fork 不手写转移链不弃返回值；
     * 旧「余量回落料源」文案=谎言已除——take 余量语义=掉地上可见）。
     * 缺口=最近缺额货架需量；take false=取皮不足 INFO 可见（料源拒发/背包拒收两态）。
     */
    private void takeLeatherFromSource(ServerLevel level, EntityMaid maid, BlockPos sourcePos) {
        IMaidStorage storage = StorageRegistry.tryGetAt(level, sourcePos);
        if (storage == null) {
            warnThrottled(level, maid, "storage-gone", "料源存储缺席（拆机/漂移）");
            return;
        }
        int need = shelfNeed(level, maid);
        if (need <= 0) {
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        boolean ok = InvUtil.take(level, sourcePos, storage, inv,
                Ingredient.of(Items.LEATHER), need);
        if (ok) {
            LOGGER.info("[mrb] 补货取皮：source={} need={}", sourcePos.toShortString(), need);
        } else {
            LOGGER.info("[mrb] 补货取皮不足（余量掉落可见非静默销毁）：source={} need={}",
                    sourcePos.toShortString(), need);
        }
    }

    /**
     * 放皮段：两遍法（F-9141：第一遍只算 put 不动 inv 不动 papers；setBlock 落盘成功
     * 才第二遍 extractItem 逐槽扣库存——先取后落盘=区块写失败即物品净消失；setBlock
     * false=WARN 可见直接 return 无假成功 INFO；写 papers 属性；音效腿省略=外观面）。
     * 守恒第二腿对称收口（F-9149/R26：extractItem 契约允许实取&lt;请求——第二遍按实取
     * 递减（remaining 终值即缺口），循环后 remaining&gt;0=setBlock 反向补偿 papers+WARN
     * 双响；取皮腿 F-9135 InvUtil.take 已收口、放皮腿同构补齐）。
     */
    private void putLeatherToShelf(ServerLevel level, EntityMaid maid, BlockPos shelfPos) {
        IItemHandler inv = maid.getAvailableInv(false);
        BlockState state = level.getBlockState(shelfPos);
        IntegerProperty prop = papersProperty(state);
        if (prop == null) {
            return;
        }
        int papers = state.getValue(prop);
        int put = 0;
        for (int slot = 0; slot < inv.getSlots() && papers < MAX_SHELF_PAPERS; slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!LEATHER_ID.equals(rl)) {
                continue;
            }
            int toPut = Math.min(stack.getCount(), MAX_SHELF_PAPERS - papers);
            if (toPut <= 0) {
                continue;
            }
            papers += toPut;
            put += toPut;
        }
        if (put <= 0) {
            return;
        }
        if (!level.setBlock(shelfPos, state.setValue(prop, papers), 3)) {
            warnThrottled(level, maid, "setblock-failed", "货架落盘失败");
            return;
        }
        int remaining = put;
        for (int slot = 0; slot < inv.getSlots() && remaining > 0; slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!LEATHER_ID.equals(rl)) {
                continue;
            }
            int take = Math.min(stack.getCount(), remaining);
            if (take <= 0) {
                continue;
            }
            int actual = inv.extractItem(slot, take, false).getCount();
            remaining -= actual;
        }
        if (remaining > 0) {
            level.setBlock(shelfPos, state.setValue(prop, papers - remaining), 3);
            warnThrottled(level, maid, "extract-shortfall", "放皮实取不足已回滚 papers=-" + remaining);
        }
        maid.swing(InteractionHand.OFF_HAND);
        // F-9156/R26 观测腿收口：回滚补偿后 INFO 原打回滚前值=日志自相矛盾——改打回滚后实况
        // （remaining=0 时值等价；remaining>0 时=补偿后的实际 papers）
        LOGGER.info("[mrb] 补货放皮：put={} shelf={} papers={}", put,
                shelfPos.toShortString(), papers - remaining);
    }

    /** 缺额货架发现：prepZone+storageZone 两区扫 ShelfBlock（papers&lt;满值）。 */
    @Nullable
    private BlockPos findDeficitShelf(ServerLevel level, EntityMaid maid) {
        BlockPos best = scanZoneShelf(level, maid, ChefScheduler.getPrepZone(maid), null, null);
        double bestDist = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
        AbstractZone storage = ChefScheduler.getStorageZone(maid);
        if (storage != null) {
            for (BlockPos pos : storage) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                IntegerProperty prop = papersProperty(level.getBlockState(pos));
                if (prop == null || level.getBlockState(pos).getValue(prop) >= MAX_SHELF_PAPERS) {
                    continue;
                }
                double d = maid.blockPosition().distSqr(pos);
                if (d < bestDist) {
                    bestDist = d;
                    best = pos;
                }
            }
        }
        return best;
    }

    /** 单区缺额货架扫描（发现双区扫描的 prep 侧臂）。 */
    @Nullable
    private BlockPos scanZoneShelf(ServerLevel level, EntityMaid maid, @Nullable AbstractZone zone,
                                   @Nullable BlockPos best, @Nullable Double bestDist) {
        if (zone == null) {
            return best;
        }
        double d0 = bestDist == null ? Double.MAX_VALUE : bestDist;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            IntegerProperty prop = papersProperty(level.getBlockState(pos));
            if (prop == null || level.getBlockState(pos).getValue(prop) >= MAX_SHELF_PAPERS) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < d0) {
                d0 = d;
                best = pos;
            }
        }
        return best;
    }

    /** 最近缺额货架需量（取皮段容量口径单源；无缺额货架=0）。 */
    private int shelfNeed(ServerLevel level, EntityMaid maid) {
        BlockPos shelf = findDeficitShelf(level, maid);
        if (shelf == null) {
            return 0;
        }
        IntegerProperty prop = papersProperty(level.getBlockState(shelf));
        return prop == null ? 0 : MAX_SHELF_PAPERS - level.getBlockState(shelf).getValue(prop);
    }

    /**
     * 皮革料源发现：storageZone 内 IMaidStorage.count(皮革)&gt;0 取最近；
     * storageZone 未配=返 null（店配置面非故障，同 findDeficitShelf storage 臂判——
     * F-9134 null 守卫：宿主 getStorageZone 可空，裸迭代=NPE 崩服面）。
     */
    @Nullable
    private BlockPos findLeatherSource(ServerLevel level, EntityMaid maid) {
        Ingredient leather = Ingredient.of(Items.LEATHER);
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        AbstractZone zone = ChefScheduler.getStorageZone(maid);
        if (zone == null) {
            return null;
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            IMaidStorage storage = StorageRegistry.tryGetAt(level, pos);
            if (storage == null || storage.count(level, pos, leather) <= 0) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        return best;
    }

    private static int countLeather(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        Ingredient leather = Ingredient.of(Items.LEATHER);
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && leather.test(stack)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** OTC ShelfBlock papers 属性判型（OtcStorage.kindOf 注册键单源（R18/F-9150）——先例=OtcStorage 同款直 getValue 同信任级；PlateShelfBlock=PLATE_SHELF≠SHELF 天然排除）。 */
    @Nullable
    public static IntegerProperty papersProperty(@Nullable BlockState state) {
        if (state == null || state.getBlock() == null) {
            return null;
        }
        if (OtcStorage.kindOf(state.getBlock()) != OtcStorage.ShopBlockKind.SHELF) {
            return null;
        }
        return ShelfBlock.PAPERS;
    }

    @Nullable
    private static BlockPos walkTargetOf(EntityMaid maid) {
        return maid.getBrain().getMemory(ModEntities.WALK_TARGET.get())
                .<BlockPos>map(PositionTracker::currentBlockPosition)
                .orElse(null);
    }

    private boolean isCloseEnough(EntityMaid maid, BlockPos pos) {
        double distHorizontal = PosUtil.distSqrHorizontal(maid, pos);
        double distVertical = Math.abs(maid.getY() - pos.getY());
        return distHorizontal <= this.closeEnoughDistSqr && distVertical <= 4.0D;
    }

    /**
     * 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离：RuntimeState.shouldLog 按
     * causeKey 节流；键族=「维度|behavior|行为 UID|女仆 UUID|causeKey」稳定字面量，动点
     * 只进 detail，同 ChefTakeOrderTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 补货暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
