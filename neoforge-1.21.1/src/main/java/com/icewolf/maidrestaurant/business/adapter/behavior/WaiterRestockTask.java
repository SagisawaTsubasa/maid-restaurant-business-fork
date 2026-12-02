package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.PlateShelfBlock;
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
 * 侍者·包装架/餐盘架补货（D 档④；WP11 主题③回植+R1-fix T2/F-9222 用户裁本批补腿
 * 2026-12-02——判断书推荐②归 WP12 作废，设计拍板=补货件承载袋+盘双腿，洗碗链不含补餐盘；
 * 设计源=Forge 线 v5.0-forge @5578369 同名类直迁，包装袋腿逐字保形）。**双腿并列**：
 * 包装袋=皮革→OTC 包装架 papers 面（ShelfBlock 0..10）；补餐盘=净盘→OTC 餐盘架 PLATES 面
 * （PlateShelfBlock 0..18，CLEAN_PLATE 料源——镜像 papers 两遍法同守恒/回滚观测面）；
 * 打包面=Neo 既有 {@link WaiterPackTask} 独立件不重复。净盘生产端=玩家投放/未来洗碗链——
 * 本腿只承载补给半边：装盘线 MISSING_PLATE 恢复路径=storage 有净盘即自动补〔真机面归
 * WP8 观察项随批申报〕。T7/F-9248 单源锚：putCleanPlateToShelf/countCleanPlate/
 * findDeficitPlateShelf 三 public static=Wash 侧共享消费（键族 taskUid 参数化——放盘段
 * sceneLabel「补货放盘/洗碗放盘」按消费点分句 R26）。
 * 链=缺额架（papers&lt;10 或 PLATES&lt;18）→ 取耗材（先女仆背包后 storageZone 内
 * IMaidStorage 源）→ 走位 → 写属性放入（两遍法同守恒；音效腿省略=外观面，行为面等价）。
 *
 * <p>两段走位以背包持物自观察分相（无实例状态，跨女仆共享安全；同 ChefTakeOrderTask
 * 口径）：无持=走料源（到点 extract 入背包）→ 下窗有持=走货架（到点 put）。断供风险实证
 * 背景：OTC 原生只自动化「架→台」最后一段（RestaurantSupplyCompatApi 官方通道），货架
 * 断供卡死装盘/打包链（MISSING_PLATE/PACKAGING 无自动恢复）——本任务=storageZone→货架
 * 实物补给腿。断供（缺额架在而全店无可取对应耗材）=check 节流 WARN 可见（F-9148；盘腿断供
 * =no-clean-plate 键同形）。resolveTarget 腿序=包装袋腿在先（forge 单腿原序保持）、盘腿
 * 随后；持革而纸架满=下探盘腿（forge 单腿 return 语义的双腿并列固有差，check 面闸整体
 * 触发——R1-fix T2 plan.reason 申报在案）。
 * API 实证（0.5.3 Neo 反编译树 src-maid_restaurant-0.5.3+OTC 1.3.6 反编译树）：
 * RestaurantSupplyCompatApi 三态 SupplyType（PACKAGING/CLEAN_PLATE/DIRTY_PLATE）=官方通道
 * 面（本任务不直调——架→台由 OTC 自拉）；ShelfBlock papers IntegerProperty 识别+写入=
 * OtcStorage.kindOf 注册键单源（R18/F-9150，先例=OtcStorage 同款直 getValue 同信任级；
 * papersProperty 面 PlateShelfBlock=PLATE_SHELF≠SHELF 排除〔盘腿由 platesProperty 承载
 * ——R1-fix T2 双腿判型臂并列〕）；IMaidStorage.count/extract、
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
    /** OTC PlateShelfBlock plates 属性满值（R1-fix T2/F-9222 盘腿；OTC plates 0..18 实证——OtcStorage VKEY_PLATES 同值域）。 */
    public static final int MAX_SHELF_PLATES = 18;
    /** 补盘耗材（R1-fix T2/F-9222：ordertocook:clean_plate——OTC ModItems :65 注册名实证；PlateShelfBlock.useWithoutItem 装载面同键）。 */
    public static final ResourceLocation CLEAN_PLATE_ID = ResourceLocation.fromNamespaceAndPath("ordertocook", "clean_plate");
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
            BlockPos plateShelf = findDeficitPlateShelf(level, maid, UID);
            if (shelf == null && plateShelf == null) {
                return false;
            }
            // 双腿并列（R1-fix T2/F-9222）：断供 WARN 形=F-9148 原样；可用性单次求值复用
            // （R4-fix/F-9237：原 return 对 WARN 段已算判据无信息重算——find 族 6→4/count 族 4→2）
            boolean leatherOk = shelf == null || countLeather(maid) > 0 || findLeatherSource(level, maid) != null;
            if (shelf != null && !leatherOk) {
                warnThrottled(level, maid, "no-leather", "有缺额包装架但全店无可取皮革（包装断供——操作台等只读存放面不可抽取不计入料源）");
            }
            boolean plateOk = plateShelf == null || countCleanPlate(maid) > 0 || findCleanPlateSource(level, maid) != null;
            if (plateShelf != null && !plateOk) {
                warnThrottled(level, maid, "no-clean-plate", "有缺额餐盘架但全店无可取净盘（餐盘断供——装盘 MISSING_PLATE 恢复路径=storage 有可取净盘即自动补，净盘生产端=玩家投放/洗碗链；只读存放面不计入）");
            }
            // R2-fix T-A/F-9228-b：check 闸收紧=可执行目标判据（判据与修后 resolveTarget 可动作集
            // 逐项相等=check true ⟺ start 有动作；WARN 在 return 之前=信号不丢；R4-fix/F-9237 复用局部量）
            return (shelf != null && leatherOk) || (plateShelf != null && plateOk);
        } catch (Throwable t) {
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = resolveTarget(level, maid);
            if (target == null) {
                return;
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

    /**
     * 目标解析单源（R1-fix T2/F-9222 双腿并列——包装袋腿在先=forge 单腿原序保持、盘腿随后；
     * 两段走位以背包持物自观察分相同 forge 口径）：持革→走缺额纸架；持净盘→走缺额盘架；
     * 无持=按缺额架优先序取料（纸架缺→革料源，盘架缺→净盘料源）；全无=null（零动作）。
     * 持革而纸架满=下探盘腿；纸缺而无革=下探盘腿（R2-fix T-A/F-9228-a 料源臂穿透——forge
     * 单腿 return 语义的双腿并列固有差两向申报齐，check 面闸=可执行目标判据同批收紧）。
     */
    @Nullable
    private BlockPos resolveTarget(ServerLevel level, EntityMaid maid) {
        if (countLeather(maid) > 0) {
            BlockPos shelf = findDeficitShelf(level, maid);
            if (shelf != null) {
                return shelf;
            }
        }
        if (countCleanPlate(maid) > 0) {
            BlockPos shelf = findDeficitPlateShelf(level, maid, UID);
            if (shelf != null) {
                return shelf;
            }
        }
        if (findDeficitShelf(level, maid) != null) {
            BlockPos src = findLeatherSource(level, maid);
            if (src != null) {
                return src;
            }
        }
        if (findDeficitPlateShelf(level, maid, UID) != null) {
            return findCleanPlateSource(level, maid);
        }
        return null;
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

    /**
     * 到点动作分相（R1-fix T2 双腿并列）：料源=抽耗材入包——取革臂判据=纸缺且全店有革源
     * （与 resolveTarget 料源臂同谓词——R3-fix/F-9233 料源穿透下探：原「缺额架存在性」代理
     * 在纸缺无革态误派取革臂→内容闸静默否决→盘腿饿死）；否则→取盘臂；货架=放耗材写属性
     * （纸架=皮革/盘架=净盘）；目标无对应耗材=方法内内容闸否决零动作自愈（R2-fix T-A/F-9231）。
     */
    private void arrive(ServerLevel level, EntityMaid maid, BlockPos target) {
        BlockState targetState = level.getBlockState(target);
        if (papersProperty(targetState) != null) {
            putLeatherToShelf(level, maid, target);
        } else if (platesProperty(targetState) != null) {
            putCleanPlateToShelf(level, maid, target, UID, "补货放盘");
        } else if (findDeficitShelf(level, maid) != null && findLeatherSource(level, maid) != null) {
            // R3-fix/F-9233：取革臂谓词=料源穿透下探（与 resolveTarget 臂1 同源）——纸缺无革态
            // 下探取盘臂，饿死循环断根；漂移态由 take 方法内容闸否决零动作自愈（F-9231）
            takeLeatherFromSource(level, maid, target);
        } else {
            takeCleanPlateFromSource(level, maid, target);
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
        Ingredient leather = Ingredient.of(Items.LEATHER);
        // R2-fix T-A/F-9231 内容闸：目标料源无革=途中相位漂移/料源耗尽——零动作自愈，
        // 禁跨料误取与误导 INFO（判据=实存物料 storage.count，非缺额存在性代理）
        if (storage.count(level, sourcePos, leather) <= 0) {
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        boolean ok = InvUtil.take(level, sourcePos, storage, inv, leather, need);
        if (ok) {
            LOGGER.info("[mrb] 补货取皮：source={} need={}", sourcePos.toShortString(), need);
        } else {
            warnThrottled(level, maid, "take-leather-short", "补货取皮未成或不足额（料源拒发=零掉落零移动；背包拒收=部分取余量掉落可见，非静默销毁）：source="
                    + sourcePos.toShortString() + " need=" + need);
        }
    }

    /**
     * 取盘段（R1-fix T2/F-9222 盘腿——镜像取皮段同 InvUtil.take 守恒三腿，耗材=净盘）：
     * 缺口=最近缺额餐盘架需量；take false=取盘不足 INFO 可见（料源拒发/背包拒收两态）。
     */
    private void takeCleanPlateFromSource(ServerLevel level, EntityMaid maid, BlockPos sourcePos) {
        IMaidStorage storage = StorageRegistry.tryGetAt(level, sourcePos);
        if (storage == null) {
            warnThrottled(level, maid, "storage-gone", "料源存储缺席（拆机/漂移）");
            return;
        }
        int need = plateNeed(level, maid);
        if (need <= 0) {
            return;
        }
        Ingredient plate = Ingredient.of(BuiltInRegistries.ITEM.get(CLEAN_PLATE_ID));
        // R2-fix T-A/F-9231 内容闸（镜像取皮段）：目标料源无净盘=途中相位漂移/料源耗尽——
        // 零动作自愈，禁跨料误取与误导 INFO
        if (storage.count(level, sourcePos, plate) <= 0) {
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        boolean ok = InvUtil.take(level, sourcePos, storage, inv, plate, need);
        if (ok) {
            LOGGER.info("[mrb] 补货取盘：source={} need={}", sourcePos.toShortString(), need);
        } else {
            warnThrottled(level, maid, "take-plate-short", "补货取盘未成或不足额（料源拒发=零掉落零移动；背包拒收=部分取余量掉落可见，非静默销毁）：source="
                    + sourcePos.toShortString() + " need=" + need);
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
        // R1-fix T9/F-9227：补偿 setBlock 返回值判读——失败时打货架实况不打意图（R13 守恒
        // +F-9156/R26 观测失真同族）；重试/回滚已提取量不做=提取已发生，低概率事件按可见
        // 告警+下轮重试吸收，错误必须响已满足
        boolean compensated = true;
        if (remaining > 0) {
            compensated = level.setBlock(shelfPos, state.setValue(prop, papers - remaining), 3);
            if (!compensated) {
                // R2-fix T-A/F-9232：同拍重试一次（零新状态，同一调用复用——补偿目标值恒异于
                // pass-1 落盘值不触 vanilla setBlock 同态 false 面）
                compensated = level.setBlock(shelfPos, state.setValue(prop, papers - remaining), 3);
            }
            warnThrottled(level, maid, "extract-shortfall", compensated
                    ? "放皮实取不足已回滚 papers=-" + remaining
                    : "放皮实取不足且回滚落盘两次失败，货架超发 " + remaining + " 皮革且余量仍在包（重存会双记，须人工核对货架/拆机重置）");
        }
        maid.swing(InteractionHand.OFF_HAND);
        // F-9156/R26 观测腿收口：回滚补偿后 INFO 原打回滚前值=日志自相矛盾——改打回滚后实况
        // （remaining=0 时值等价；remaining>0 时=补偿后的实际 papers；补偿写失败时打货架实况
        // papers〔R1-fix T9/F-9227——打实况不打意图〕）
        LOGGER.info("[mrb] 补货放皮：put={} shelf={} papers={}", put,
                shelfPos.toShortString(), remaining > 0 && !compensated ? papers : papers - remaining);
    }

    /**
     * 放盘段（R1-fix T2/F-9222 盘腿——镜像放皮段两遍法同守恒〔F-9141 先算 put 落盘成功才
     * extract 扣库存+F-9149/R26 extractItem 实取&lt;请求反向补偿〕+T9 compensated 判读同形；
     * 写 PLATES 属性；音效腿省略=外观面）。T7/F-9248 收口 public static（Wash 侧共享消费
     * 锚——内部逻辑逐行保形零语义变化，仅形态 static 化+taskUid 键族/sceneLabel 文案参数
     * 化：键构造单源=R18 本义、sceneLabel 进 INFO 文案按消费点分句 R26；F-9227/F-9232 已
     * 销案语义在重构中保持——既有保证点名）。
     */
    public static void putCleanPlateToShelf(ServerLevel level, EntityMaid maid, BlockPos shelfPos,
            String taskUid, String sceneLabel) {
        IItemHandler inv = maid.getAvailableInv(false);
        BlockState state = level.getBlockState(shelfPos);
        IntegerProperty prop = platesProperty(state);
        if (prop == null) {
            return;
        }
        int plates = state.getValue(prop);
        int put = 0;
        for (int slot = 0; slot < inv.getSlots() && plates < MAX_SHELF_PLATES; slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!CLEAN_PLATE_ID.equals(rl)) {
                continue;
            }
            int toPut = Math.min(stack.getCount(), MAX_SHELF_PLATES - plates);
            if (toPut <= 0) {
                continue;
            }
            plates += toPut;
            put += toPut;
        }
        if (put <= 0) {
            return;
        }
        if (!level.setBlock(shelfPos, state.setValue(prop, plates), 3)) {
            warnThrottledTask(level, maid, taskUid, sceneLabel + "暂缓", "setblock-failed", "餐盘架落盘失败");
            return;
        }
        int remaining = put;
        for (int slot = 0; slot < inv.getSlots() && remaining > 0; slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!CLEAN_PLATE_ID.equals(rl)) {
                continue;
            }
            int take = Math.min(stack.getCount(), remaining);
            if (take <= 0) {
                continue;
            }
            int actual = inv.extractItem(slot, take, false).getCount();
            remaining -= actual;
        }
        boolean compensated = true;
        if (remaining > 0) {
            compensated = level.setBlock(shelfPos, state.setValue(prop, plates - remaining), 3);
            if (!compensated) {
                // R2-fix T-A/F-9232：同拍重试一次（镜像放皮段——零新状态同一调用复用）
                compensated = level.setBlock(shelfPos, state.setValue(prop, plates - remaining), 3);
            }
            warnThrottledTask(level, maid, taskUid, sceneLabel + "暂缓", "extract-shortfall", compensated
                    ? "放盘实取不足已回滚 plates=-" + remaining
                    : "放盘实取不足且回滚落盘两次失败，餐盘架超发 " + remaining + " 净盘且余量仍在包（重存会双记，须人工核对货架/拆机重置）");
        }
        maid.swing(InteractionHand.OFF_HAND);
        LOGGER.info("[mrb] {}：put={} shelf={} plates={}", sceneLabel, put,
                shelfPos.toShortString(), remaining > 0 && !compensated ? plates : plates - remaining);
    }

    /**
     * 缺额货架发现：prepZone+storageZone 两区扫 ShelfBlock（papers&lt;满值）；两区均 null=
     * no-chef-zone 节流 WARN（R1-fix T1/F-9221-b miss 分支信号半边——机制半边挂账
     * WP12/施工定⑪）。
     */
    @Nullable
    private BlockPos findDeficitShelf(ServerLevel level, EntityMaid maid) {
        AbstractZone prep = ChefScheduler.getPrepZone(maid);
        AbstractZone storage = ChefScheduler.getStorageZone(maid);
        if (prep == null && storage == null) {
            warnThrottled(level, maid, "no-chef-zone", "无厨师执照或工作区未设（prep/storage zone 均无），补货发现面为空（侍者惰性面已登记挂账——纯侍者需厨师执照提供工作区，同 DisposeOrderTask 口径）");
            return null;
        }
        BlockPos best = scanZoneShelf(level, maid, prep, null, null);
        double bestDist = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
        if (storage != null) {
            for (BlockPos pos : storage) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                IntegerProperty prop = papersProperty(state);
                if (prop == null || state.getValue(prop) >= MAX_SHELF_PAPERS) {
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
            BlockState state = level.getBlockState(pos);
            IntegerProperty prop = papersProperty(state);
            if (prop == null || state.getValue(prop) >= MAX_SHELF_PAPERS) {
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
        BlockState state = level.getBlockState(shelf);
        IntegerProperty prop = papersProperty(state);
        return prop == null ? 0 : MAX_SHELF_PAPERS - state.getValue(prop);
    }

    /** 最近缺额餐盘架需量（取盘段容量口径单源——R1-fix T2 盘腿镜像；无缺额餐盘架=0）。 */
    private int plateNeed(ServerLevel level, EntityMaid maid) {
        BlockPos shelf = findDeficitPlateShelf(level, maid, UID);
        if (shelf == null) {
            return 0;
        }
        BlockState state = level.getBlockState(shelf);
        IntegerProperty prop = platesProperty(state);
        return prop == null ? 0 : MAX_SHELF_PLATES - state.getValue(prop);
    }

    /**
     * 缺额餐盘架发现（R1-fix T2/F-9222 盘腿——镜像 findDeficitShelf：prepZone+storageZone
     * 两区扫 PlateShelfBlock（PLATES&lt;满值）；两区均 null=no-chef-zone 节流 WARN）。
     * T7/F-9248 收口 public static（Wash 侧共享消费锚——no-chef-zone 键族 taskUid 参数化，
     * 同文案单源 R18 对齐=「同文案单源」宣称兑现：Wash/Restock 两侧各自持有同文案字符串
     * 的复制面消解，中性文案「缺额餐盘架发现面为空」两消费侧一致）。
     */
    @Nullable
    public static BlockPos findDeficitPlateShelf(ServerLevel level, EntityMaid maid, String taskUid) {
        AbstractZone prep = ChefScheduler.getPrepZone(maid);
        AbstractZone storage = ChefScheduler.getStorageZone(maid);
        if (prep == null && storage == null) {
            warnThrottledTask(level, maid, taskUid, "差事暂缓", "no-chef-zone", "无厨师执照或工作区未设（prep/storage zone 均无），缺额餐盘架发现面为空（侍者惰性面已登记挂账——纯侍者需厨师执照提供工作区）");
            return null;
        }
        BlockPos best = scanZonePlateShelf(level, maid, prep, null, null);
        double bestDist = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
        if (storage != null) {
            for (BlockPos pos : storage) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                IntegerProperty prop = platesProperty(state);
                if (prop == null || state.getValue(prop) >= MAX_SHELF_PLATES) {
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

    /** 单区缺额餐盘架扫描（盘腿发现双区扫描的 prep 侧臂——镜像 scanZoneShelf；T7/F-9248 static 化=findDeficitPlateShelf 共享 static 内部消费面）。 */
    @Nullable
    private static BlockPos scanZonePlateShelf(ServerLevel level, EntityMaid maid, @Nullable AbstractZone zone,
                                        @Nullable BlockPos best, @Nullable Double bestDist) {
        if (zone == null) {
            return best;
        }
        double d0 = bestDist == null ? Double.MAX_VALUE : bestDist;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            IntegerProperty prop = platesProperty(state);
            if (prop == null || state.getValue(prop) >= MAX_SHELF_PLATES) {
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

    /** 料源可取判据单源（R18）：simulate 探针非空=首件可抽取实况——R4-fix/F-9236：
     * count>0 会命中只读面（OTC 操作台 count=菜槽实数而 extract 禁取）→ check 真
     * arrive 空转成环；禁取面 extract 恒空集被排除（OtcStorage 分流矩阵首行）。 */
    private static boolean canExtract(ServerLevel level, BlockPos pos,
            @Nullable IMaidStorage storage, Ingredient ing) {
        return storage != null && !storage.extract(level, pos, ing, 1, true).isEmpty();
    }

    /**
     * 皮革料源发现：storageZone 内可取皮革源取最近（可取判据=canExtract simulate 探针
     * ——R4-fix/F-9236：count&gt;0 会命中只读操作台〔count=菜槽实数而 extract 禁取〕
     * →check 真 arrive 空转成环；F-9202 的 count 面属 OtcStorage 注册层不动）；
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
            if (!canExtract(level, pos, storage, leather)) {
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

    /**
     * 净盘料源发现（R1-fix T2/F-9222 盘腿——镜像 findLeatherSource 形，Ingredient 换
     * CLEAN_PLATE 注册键；可取判据=canExtract simulate 探针——R4-fix/F-9236 同镜：
     * count&gt;0 会命中只读操作台〔count=菜槽实数而 extract 禁取〕→check 真 arrive
     * 空转成环；F-9202 的 count 面属 OtcStorage 注册层不动；storageZone 未配=返 null
     * 同 F-9134 null 守卫口径）。
     */
    @Nullable
    private BlockPos findCleanPlateSource(ServerLevel level, EntityMaid maid) {
        Ingredient plate = Ingredient.of(BuiltInRegistries.ITEM.get(CLEAN_PLATE_ID));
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
            if (!canExtract(level, pos, storage, plate)) {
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

    /** 持净盘计数（R1-fix T2 盘腿——镜像 countLeather，耗材=CLEAN_PLATE 注册键；T7/F-9248 收口 public static=Wash 侧共享消费锚）。 */
    public static int countCleanPlate(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        Ingredient plate = Ingredient.of(BuiltInRegistries.ITEM.get(CLEAN_PLATE_ID));
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && plate.test(stack)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** OTC ShelfBlock papers 属性判型（OtcStorage.kindOf 注册键单源（R18/F-9150）——先例=OtcStorage 同款直 getValue 同信任级；PlateShelfBlock=PLATE_SHELF≠SHELF 天然排除〔盘腿由 platesProperty 承载——R1-fix T2/F-9222 双腿判型臂并列〕）。 */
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

    /**
     * OTC PlateShelfBlock plates 属性判型（R1-fix T2/F-9222 盘腿——OtcStorage.kindOf 同款
     * 单源直 getValue 同信任级 :140-141 实证；ShelfBlock=SHELF≠PLATE_SHELF 天然排除〔双腿
     * 判据互斥：纸架/盘架不混装〕）。
     */
    @Nullable
    public static IntegerProperty platesProperty(@Nullable BlockState state) {
        if (state == null || state.getBlock() == null) {
            return null;
        }
        if (OtcStorage.kindOf(state.getBlock()) != OtcStorage.ShopBlockKind.PLATE_SHELF) {
            return null;
        }
        return PlateShelfBlock.PLATES;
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

    /**
     * 键族参数化节流 WARN（T7/F-9248 收口共享 static 键构造单源——taskUid 进键族构造=R18
     * 本义，prefix 进文案=R26 消费点分句；消费面=putCleanPlateToShelf/findDeficitPlateShelf
     * 两共享 static 的 WARN 腿；键族=「维度|behavior|taskUid|女仆 UUID|causeKey」同族）。
     */
    private static void warnThrottledTask(ServerLevel level, EntityMaid maid, String taskUid,
            String prefix, String causeKey, String detail) {
        String key = level.dimension().location() + "|behavior|" + taskUid
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] {}：{}（可见告警非静默回落）", prefix, detail);
        }
    }
}
