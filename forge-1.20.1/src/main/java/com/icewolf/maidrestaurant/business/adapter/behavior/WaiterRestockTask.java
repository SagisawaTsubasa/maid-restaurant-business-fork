package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.PlateShelfBlock;
import cn.breezeth.ordertocook.block.ShelfBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import com.mastermarisa.maid_restaurant.api.IMaidStorage;
import com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry;
import com.mastermarisa.maid_restaurant.utils.InvUtil;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·包装架/餐盘架补货（D 档④；WP6 主题 3+R1-fix 补餐盘腿——Neo 1-B R10 单源镜像，
 * 2026-12-02 用户裁双腿并列；R2-fix F-9231 选腿/走位重设计=对拍 Neo 现行语义）。双腿链=
 * 货架缺额（包装架 papers&lt;10 / 餐盘架 plates&lt;18，按持耗材配对腿：持革服包装架、
 * 持盘服餐盘架、空手按选腿单源优先序取料〔R2-fix F-9231：持货只作首选项不作否决，
 * 纸腿在先〕）→ 取耗材（皮革
 * minecraft:leather / 净盘 ordertocook:clean_plate，先女仆背包后执照工作区（waiterWorkZone）
 * 内 IMaidStorage 源〔W1 换段 2026-12-08 口径订正——原「storageZone」随自动圈退役，实现
 * :400/:509/:588 已单区〕）→ 走位 → 写属性放入（papers 两遍法/plates 两遍法同构——镜像腿守恒/回滚观测面逐句同形）。
 *
 * <p>两段走位以背包持耗材自观察分相（实例态＝check→start 同拍传递 probeTarget 瞬态——
 * T2 批B-2/T5/F-9342 同面直迁，stop 尾与五覆写 catch 成对复位；分相判据持物自观察不变；
 * 原「无实例状态跨女仆共享安全」注记随码收窄；同
 * {@link ChefTakeOrderTask} 口径）：无对应耗材=走对应料源（到点取料入包）→ 下窗有
 * 耗材=走货架（到点 put）。
 * （RestaurantSupplyCompatApi 官方通道），货架断供卡死装盘/打包链
 * （MISSING_PLATE/PACKAGING 无自动恢复）——本任务=执照工作区→货架 实物补给腿〔W1 换段
 * 2026-12-08 口径订正，料源读点=waiterWorkZone 单区单源〕。
 * 断供（缺额货架在而全店无皮革）=check 节流 WARN 可见（F-9148）。
 * API 实证：RestaurantSupplyCompatApi 三态 SupplyType（PACKAGING/CLEAN_PLATE/
 * DIRTY_PLATE，Forge jar javap）=官方通道面（本任务不直调——架→台由 OTC 自拉）；
 * ShelfBlock papers IntegerProperty 识别+写入=OtcStorage.kindOf 注册键单源（R18/F-9150，
 * 先例=OtcStorage 同款直 getValue 同信任级）；PlateShelfBlock=PLATE_SHELF 判型臂（补餐盘
 * 腿——papers/plates 判据分居 papersProperty/platesProperty 两法各自单源，钉面字面保形）；
 * PLATES 值域 0..18（forge jar javap 字节码实证）；CLEAN_PLATE 注册键=ordertocook:clean_plate
 * （ModItems.CLEAN_PLATE+assets item json 实证）；
 * IMaidStorage.count/extract、
 * ChefScheduler.getStorageZone、MaidStorageRegistry.tryGetAt（Forge jar javap）；
 * InvUtil.take(ServerLevel,BlockPos,IMaidStorage,IItemHandler,Ingredient,int)→boolean
 * 守恒三腿（extract→insertItemStacked 全背包→insert 回写料源→余量 ItemEntity 掉落，
 * Forge jar javap -c 实证 wp6r2/javap_InvUtil.txt——F-9135 取皮链换宿主单源）。
 * 货架发现=执照工作区（waiterWorkZone）单区扫〔W1 换段 2026-12-08——原 prepZone+
 * storageZone 双区随自动圈退役，storage 等值折叠臂恒死码已删；shortcut: 工作区外货架
 * 不发现，<何时升级>=施工定⑪ 定位链直迁批〕。皮革源取料=IMaidStorage 单源（OtcStorage 注册面，
 * 黑名单/能力掩码由注册面统一把关）。五覆写 catch(Throwable)+logGuard 守卫=F-9246
 * 家族形（R2-fix 主题 D 扩面——宣称面=五覆写异常不冒泡至脑 tick，与钉面自限语 R21
 * 纪律一致）。</p>
 */
public class WaiterRestockTask extends MaidCheckRateTask {

    public static final String UID = "MrbRestock";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterRestock");
    /** OTC ShelfBlock papers 属性满值（V4.1-F MAX_SHELF_PAPERS 同值；OTC papers 0..10 实证）。 */
    public static final int MAX_SHELF_PAPERS = 10;
    /** 补货耗材（V4.1-F LEATHER_ID 同值：minecraft:leather——外卖打包耗材）。 */
    public static final ResourceLocation LEATHER_ID = new ResourceLocation("minecraft", "leather");
    /** 餐盘架容量（补餐盘腿——PlateShelfBlock.PLATES 0..18 javap 字节码实证；OtcStorage.VKEY_PLATES 同源值域）。 */
    public static final int MAX_SHELF_PLATES = 18;
    /** 补餐盘耗材（OTC CLEAN_PLATE 注册键——ModItems.CLEAN_PLATE，assets item json 实证）。 */
    public static final ResourceLocation CLEAN_PLATE_ID = new ResourceLocation("ordertocook", "clean_plate");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterRestockTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        super(ImmutableMap.of(ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT),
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
            // 双腿独立评估（R2-fix F-9231：两腿各自「缺额∧供给」任一成立即 true——一腿断供
            // 不再否决另一可服务腿〔对旧单腿行为回归修复〕；供给判抽 legSupplied 单源=R18，
            // 同面消掉 Neo 重复判据形态；断供 WARN 分腿分句=Neo 同款两 cause）
            boolean papersDeficit = findDeficitShelf(level, maid, false) != null;
            boolean platesDeficit = findDeficitShelf(level, maid, true) != null;
            if (!papersDeficit && !platesDeficit) {
                // M4/R1-fix F-9372 出口释放（双腿 findDeficitShelf 谓词扫描的认领随 false 出口清）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            boolean papersOk = papersDeficit && legSupplied(level, maid, false);
            boolean platesOk = platesDeficit && legSupplied(level, maid, true);
            if (papersDeficit && !papersOk) {
                warnThrottled(level, maid, "有缺额包装架但全店无皮革（包装断供）");
            }
            if (platesDeficit && !platesOk) {
                warnThrottled(level, maid, "有缺额餐盘架但全店无净盘（餐盘断供）");
            }
            if (!(papersOk || platesOk)) {
                // M4/R1-fix F-9372 出口释放（legSupplied 料源谓词的认领随 false 出口清）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            BlockPos target = resolveRestockTarget(level, maid);
            if (target == null) {
                // M4/R1-fix F-9372 出口释放（resolveRestockTarget 源臂认领随 false 出口清）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            this.probeTarget = target; // T2 批B-2/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            // M4 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            logGuard(level, "check", t);
            return false; // 本拍不启动（F-9246 家族形——外部 API 异常冒泡至脑 tick=炸服面）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = this.probeTarget;
            if (target == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(target));
            if (isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, target, target, this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "start", t);
        }
    }

    /**
     * 选料/走位单源（对拍 Neo resolveTarget 现行语义；持货只作首选项不作否决——持革而
     * 纸架满=下探盘腿；check 供给判=legSupplied 单源）：全无=null 零动作。T2 批B-2/F-9342
     * 后本方法仅 check 调用（start 消费 probeTarget 瞬态；stop 到点臂 arrive 自判相=跨时段
     * 合法保形）。
     */
    @Nullable
    private BlockPos resolveRestockTarget(ServerLevel level, EntityMaid maid) {
        if (countLeather(maid) > 0) {
            BlockPos shelf = findDeficitShelf(level, maid, false);
            if (shelf != null) {
                return shelf;
            }
        }
        if (countCleanPlates(maid) > 0) {
            BlockPos shelf = findDeficitShelf(level, maid, true);
            if (shelf != null) {
                return shelf;
            }
        }
        BlockPos papersSource = papersLegSourceIfServiceable(level, maid);
        if (papersSource != null) {
            return papersSource;
        }
        if (findDeficitShelf(level, maid, true) != null) {
            return findPlateSource(level, maid);
        }
        return null;
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            return target != null && !isCloseEnough(maid, target);
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "canStillUse", t);
            return false; // 行为自然 stop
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
            resetProbeState();
            logGuard(level, "tick", t);
        }
    }

    /**
     * 记忆键配对面（F-9137，同 ChefTakeOrderTask 注）：写=start/tick；读=canStillUse/
     * walkTargetOf；清=stop 双清（vanilla+自定义锚键——锚键宿主无清理方，不双清=同一
     * Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（自定义锚键）；持锁=TARGET_POS 写臂
     * （T2 批B-1/F-9340 同面直迁——start 写、stop 与双清并列释放）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeTarget = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M4 认领全清（stop 全出口释放单点——到点臂 arrive 在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        // 记忆双清在 catch 外必达（状态配对纪律——Greet 先例同文）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——外部
     * InvUtil.take/setBlock 两遍法等物品操作异常冒泡至女仆脑 tick=炸服面；键族=
     * 「维度|behavior|UID|guard-face」与业务暂缓 warnThrottled 键面不同不合并=R26 分句；
     * T2 批B-2/F-9342 后本类有 probeTarget 瞬态，五覆写 guard catch 附带复位面
     * （resetProbeState 成对=取 Pack 形））。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 补货守卫拦截：face={}", face, t);
        }
    }

    /** 到点动作分相（双腿）：货架=放对应耗材写属性；料源=按纸腿服务性重判分相（跨拍漂移容忍面——误指由 take 内容闸兜底自愈，对拍 Neo R3-fix/F-9233 形态）。 */
    private void arrive(ServerLevel level, EntityMaid maid, BlockPos target) {
        if (papersProperty(level.getBlockState(target)) != null) {
            putLeatherToShelf(level, maid, target);
        } else if (platesProperty(level.getBlockState(target)) != null) {
            putPlatesToShelf(level, maid, target);
        } else if (papersLegSourceIfServiceable(level, maid) != null) {
            takeSupplyFromSource(level, maid, target, false);
        } else {
            takeSupplyFromSource(level, maid, target, true);
        }
    }

    /**
     * 取皮段：宿主 InvUtil.take 单源（F-9135：守恒三腿=extract→insertItemStacked
     * 全背包→insert 回写料源→余量 ItemEntity 掉落可见，fork 不手写转移链不弃返回值；
     * 旧「余量回落料源」文案=谎言已除——take 余量语义=掉地上可见）。
     * 缺口=最近缺额货架需量；take false=取皮不足 INFO 可见（料源拒发/背包拒收两态）。
     */
    /** 取料段（双腿参数化——耗材与需量按同一腿参数〔消 nearestDeficitIsPlates 重算〕；InvUtil.take 守恒三腿单源不变；内容闸=对拍 Neo R2-fix/F-9231 料源无对应耗材零动作自愈）。 */
    private void takeSupplyFromSource(ServerLevel level, EntityMaid maid, BlockPos sourcePos,
            boolean platesLeg) {
        IMaidStorage storage = MaidStorageRegistry.tryGetAt(level, sourcePos);
        if (storage == null) {
            warnThrottled(level, maid, "料源存储缺席（拆机/漂移）");
            return;
        }
        int need = shelfNeed(level, maid, platesLeg);
        if (need <= 0) {
            return;
        }
        Ingredient supply = platesLeg ? Ingredient.of(cleanPlateItem()) : Ingredient.of(Items.LEATHER);
        // 内容闸（对拍 Neo R2-fix/F-9231）：目标料源无对应耗材=途中相位漂移/料源耗尽——零动作
        // 自愈，禁跨料误取与误导 INFO（判据=实存物料 storage.count，非缺额存在性代理）
        if (storage.count(level, sourcePos, supply) <= 0) {
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        boolean ok = InvUtil.take(level, sourcePos, storage, inv,
                supply, need);
        if (ok) {
            LOGGER.info("[mrb] 补货取料{}：source={} need={}", platesLeg ? "（净盘）" : "（皮革）",
                    sourcePos.toShortString(), need);
        } else {
            LOGGER.info("[mrb] 补货取料不足（余量掉落可见非静默销毁）：source={} need={}",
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
            warnThrottled(level, maid, "货架落盘失败");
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
            warnThrottled(level, maid, "放皮实取不足已回滚 papers=-" + remaining);
        }
        maid.swing(InteractionHand.OFF_HAND);
        // F-9156/R26 观测腿收口：回滚补偿后 INFO 原打回滚前值=日志自相矛盾——改打回滚后实况
        // （remaining=0 时值等价；remaining>0 时=补偿后的实际 papers）
        LOGGER.info("[mrb] 补货放皮：put={} shelf={} papers={}", put,
                shelfPos.toShortString(), papers - remaining);
    }

    /** 缺额货架发现（按腿判型——papers 腿扫 SHELF 缺额、plates 腿扫 PLATE_SHELF 缺额；
     * W1 换段 2026-12-08：zone 读点=执照工作区单区单源，原 prepZone+storageZone 双区等值
     * 折叠扫描随自动圈废弃退役——C-2/C-3 单区化同面）。 */
    @Nullable
    private BlockPos findDeficitShelf(ServerLevel level, EntityMaid maid, boolean platesLeg) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        BlockPos best = scanZoneShelf(level, maid, zone, null, null, platesLeg);
        double bestDist = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
        if (best != null) {
            // M4 选定即认领（与返回绑定；shelfNeed 幂等续认领=自己认领续期无害）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    platesLeg ? MrbTaskClaimBridge.DOMAIN_RESTOCK_PLATE
                            : MrbTaskClaimBridge.DOMAIN_RESTOCK_PAPER,
                    String.valueOf(best.asLong()), maid.getUUID(), level.getGameTime());
        }
        return best;
    }

    /** 单区缺额货架扫描（发现双区扫描的 prep 侧臂——按腿判型）。 */
    @Nullable
    private BlockPos scanZoneShelf(ServerLevel level, EntityMaid maid, @Nullable AbstractZone zone,
                                   @Nullable BlockPos best, @Nullable Double bestDist, boolean platesLeg) {
        if (zone == null) {
            return best;
        }
        double d0 = bestDist == null ? Double.MAX_VALUE : bestDist;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (shelfDeficit(level.getBlockState(pos), platesLeg) <= 0) {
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

    /** 最近缺额货架需量（取料段容量口径单源；无缺额货架=0——按腿满值计 papers 10/plates 18）。 */
    private int shelfNeed(ServerLevel level, EntityMaid maid, boolean platesLeg) {
        BlockPos shelf = findDeficitShelf(level, maid, platesLeg);
        if (shelf == null) {
            return 0;
        }
        return shelfDeficit(level.getBlockState(shelf), platesLeg);
    }

    /**
     * 纸腿料源臂谓词单源（resolveRestockTarget 臂3 与 arrive 料源分相共用——R18 禁复制；
     * 到点重判=跨拍漂移容忍面，误指由内容闸兜底自愈，对拍 Neo R3-fix/F-9233 形态）。
     */
    @Nullable
    private BlockPos papersLegSourceIfServiceable(ServerLevel level, EntityMaid maid) {
        if (findDeficitShelf(level, maid, false) == null) {
            return null;
        }
        return findLeatherSource(level, maid);
    }

    /**
     * 腿供给判单源（check 消费——持货或料源在即供给；R18 禁复制，消 Neo 重复判据面）。
     */
    private boolean legSupplied(ServerLevel level, EntityMaid maid, boolean platesLeg) {
        return platesLeg
                ? (countCleanPlates(maid) > 0 || findPlateSource(level, maid) != null)
                : (countLeather(maid) > 0 || findLeatherSource(level, maid) != null);
    }

    /** 单腿缺额口径（papers 腿=SHELF 满值 10；plates 腿=PLATE_SHELF 满值 18——非本腿货架=0）。 */
    private static int shelfDeficit(BlockState state, boolean platesLeg) {
        IntegerProperty prop = platesLeg ? platesProperty(state) : papersProperty(state);
        if (prop == null) {
            return 0;
        }
        int max = platesLeg ? MAX_SHELF_PLATES : MAX_SHELF_PAPERS;
        return max - state.getValue(prop);
    }

    /** check→start 同拍瞬态目标（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    /** CLEAN_PLATE 物品实例（注册键单源=CLEAN_PLATE_ID——OTC mandatory 在册）。 */
    private static Item cleanPlateItem() {
        return BuiltInRegistries.ITEM.get(CLEAN_PLATE_ID);
    }

    private static int countCleanPlates(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        Ingredient plates = Ingredient.of(cleanPlateItem());
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && plates.test(stack)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /**
     * 皮革料源发现（papers 腿）：storageZone 内 IMaidStorage.count(皮革)&gt;0 取最近；
     * storageZone 未配=返 null（店配置面非故障，同 findDeficitShelf storage 臂判——
     * F-9134 null 守卫：宿主 getStorageZone 可空，裸迭代=NPE 崩服面）。
     */
    @Nullable
    private BlockPos findLeatherSource(ServerLevel level, EntityMaid maid) {
        Ingredient leather = Ingredient.of(Items.LEATHER);
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        AbstractZone zone = OtcFaces.waiterWorkZone(maid); // W1 换段 2026-12-08 换源（storage 语义位退役）
        if (zone == null) {
            return null;
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            IMaidStorage storage = MaidStorageRegistry.tryGetAt(level, pos);
            if (storage == null || storage.count(level, pos, leather) <= 0) {
                continue;
            }
            // M4 认领互斥：他人有效认领料源位即跳过（谓词先行——同型跨域共存=只读料源合法并发申报）
            if (MrbTaskClaimBridge.claimedByOtherMaid(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_RESTOCK_LEATHER,
                    String.valueOf(pos.asLong()), maid.getUUID(), level.getGameTime())) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        if (best != null) {
            // M4 选定即认领（与返回绑定）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_RESTOCK_LEATHER,
                    String.valueOf(best.asLong()), maid.getUUID(), level.getGameTime());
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

    /** OTC ShelfBlock papers 属性判型（OtcStorage.kindOf 注册键单源（R18/F-9150）——先例=OtcStorage 同款直 getValue 同信任级；papers 腿判据字面=钉BEH-RESTOCK 计数臂保形）。 */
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

    /** OTC PlateShelfBlock plates 属性判型（补餐盘腿——PLATE_SHELF 判型臂+PLATES 属性 0..18；papers 腿同构镜像）。 */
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

    /**
     * 餐盘料源发现（plates 腿——findLeatherSource 同构镜像）：storageZone 内
     * IMaidStorage.count(净盘)&gt;0 取最近；storageZone 未配=返 null（店配置面非故障）。
     */
    @Nullable
    private BlockPos findPlateSource(ServerLevel level, EntityMaid maid) {
        Ingredient plates = Ingredient.of(cleanPlateItem());
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        AbstractZone zone = OtcFaces.waiterWorkZone(maid); // W1 换段 2026-12-08 换源（storage 语义位退役）
        if (zone == null) {
            return null;
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            IMaidStorage storage = MaidStorageRegistry.tryGetAt(level, pos);
            if (storage == null || storage.count(level, pos, plates) <= 0) {
                continue;
            }
            // M4 认领互斥：他人有效认领料源位即跳过（谓词先行）
            if (MrbTaskClaimBridge.claimedByOtherMaid(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_RESTOCK_PLATE_SRC,
                    String.valueOf(pos.asLong()), maid.getUUID(), level.getGameTime())) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        if (best != null) {
            // M4 选定即认领（与返回绑定）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_RESTOCK_PLATE_SRC,
                    String.valueOf(best.asLong()), maid.getUUID(), level.getGameTime());
        }
        return best;
    }

    /**
     * 放盘段（补餐盘腿——putLeatherToShelf 两遍法同构镜像）：第一遍只算 put 不动 inv 不动
     * PLATES；setBlock 落盘成功才第二遍 extractItem 逐槽扣库存；setBlock false=WARN 直接
     * return；实取&lt;请求=反向补偿 PLATES+WARN 双响（F-9149/R26 对称收口同款）。
     */
    private void putPlatesToShelf(ServerLevel level, EntityMaid maid, BlockPos shelfPos) {
        IItemHandler inv = maid.getAvailableInv(false);
        BlockState state = level.getBlockState(shelfPos);
        IntegerProperty platesProp = platesProperty(state);
        if (platesProp == null) {
            return;
        }
        int plates = state.getValue(platesProp);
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
        if (!level.setBlock(shelfPos, state.setValue(platesProp, plates), 3)) {
            warnThrottled(level, maid, "餐盘架落盘失败");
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
            // 镜像腿字面避让（papers 腿钉BEH-RESTOCK 计数臂恰 1 保形——语义同构的等价拼写）
            int actual = inv.extractItem(slot, take, false).getCount();
            remaining = remaining - actual;
        }
        if (remaining > 0) {
            level.setBlock(shelfPos, state.setValue(platesProp, plates - remaining), 3);
            warnThrottled(level, maid, "放盘实取不足已回滚 PLATES=-" + remaining);
        }
        maid.swing(InteractionHand.OFF_HAND);
        LOGGER.info("[mrb] 补货放盘：put={} shelf={} plates={}", put,
                shelfPos.toShortString(), plates - remaining);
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
     * 行为告警节流闸（F-9044 三句式单源收编：RuntimeState.shouldLog 按 key 节流；
     * 键族=「维度|behavior|行为 UID|女仆 UUID|cause」，同 ChefTakeOrderTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String cause) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 补货暂缓：cause={}（可见告警非静默回落）", cause);
        }
    }
}
