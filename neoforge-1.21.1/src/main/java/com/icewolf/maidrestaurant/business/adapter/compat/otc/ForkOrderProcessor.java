package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import com.icewolf.maidrestaurant.business.domain.PrecookTargets;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.api.ISpecialOrder;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.capability.CapabilityRegistry;
import com.mastermarisa.maid_restaurant.core.recipe.RecipeCacheBuilder;
import com.mastermarisa.maid_restaurant.core.request.CookingRequest;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.core.request.RequestPool;
import com.mastermarisa.maid_restaurant.core.request.ServingRequest;
import com.mastermarisa.maid_restaurant.core.request.ServingRequestBus;
import com.mastermarisa.maid_restaurant.core.tree.RecipeNode;
import com.mastermarisa.maid_restaurant.core.tree.RecipeStep;
import com.mastermarisa.maid_restaurant.core.world.LevelRecipeLookup;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 配对纸处理器（结构树 v3「ForkOrderProcessor ISpecialOrder 处理器：缺口算式+一菜一请求
 * 入池+预制让位检查（垫底硬保证）」★WP4 落位；机制 2 重推形态——槽处理全前置白拿：核心
 * serverTick 每 20t 轮一槽/240t 一循环（RestaurantCoreBlockEntity.java:44-62）调本类
 * process，返回 true 仅 setChanged 不删单=纸常驻幂等）。宿主前置原生消费（BellMenuItem
 * :91-100 一菜一请求先例；RestockOrderProcessor :46-98 缺口/入池形态直迁）。
 *
 * <p>本类=「读世界状态→调账房端口→写回/入池」（处置账 #3 端口表纪律）：缺口算式/
 * 垫底让位/幂等键派生全在 {@link OrderPaperPort}；配方树构建（翻译五步：查配方/取成品/
 * 填料/填量/递归子配方）=前置 RecipeCacheBuilder/CapabilityRegistry 公开面直调（非复刻）。
 * 「已满足」口径（施工定⑩）：操作台捕获纸=读执行位台内槽 1..12 计数（TakeoutBoxBlockEntity
 * .getItems 公开 :480-482；槽 0=纸不计）；挂夹单与预制纸=读账本冰箱存量（ShopLedger.
 * countOfKind——判定只准读账本，跨冰箱聚合；已知边界：挂夹与预制纸同菜并存时存量互复计
 * =低频欠产边，过期/核销兜底自愈，登记不修）。两态判据单源={@link ForkOrderPaper.PaperSpec
 * #isCounterCapture()}（R2-fix 主题 A——satisfiedOf/deliveryTargets 同源引用）。</p>
 *
 * <p>圈末巡检职（机制 6：600t 圈末单一产单点——LedgerReconciler.finishCircle 接缝调入
 * {@link #precookAudit}，禁另开 tick 钩）：每菜 N−存量−在途 缺口快照产预制纸入核心空槽
 * （并发度 1=同菜在纸即跳过）；履约完成（缺口归零）即核销撤纸+cancel 在途；垫底=本店存在
 * 未清 OTC 配对纸整轮让位（{@link OrderPaperPort#precookYields}）。</p>
 */
public class ForkOrderProcessor implements ISpecialOrder {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ForkOrderProcessor");

    /** 单请求批量上界（RestockOrderProcessor MAX_BATCH=64 同款）。 */
    private static final int MAX_BATCH = 64;

    /** 配方树递归深度上界（翻译五步·递归子配方——仅经已注册 ICookCapability 配方面展开）。 */
    private static final int MAX_TREE_DEPTH = 4;

    /** 送达 targets 上限（RestockOrderProcessor MAX_TARGETS=16 同款）。 */
    private static final int MAX_TARGETS = 16;

    private static final long WARN_INTERVAL_TICKS = 1200L;

    @Override
    public boolean process(ServerLevel level, RestaurantKey restaurant, ItemStack stack) {
        // 前置早退留护栏外（非 fork 纸/spec 解析失败臂自身 WARN+false 安全面；entryGuard
        // 节流键需 corePosLong——主题 D：F-7974 第 4 宿主回调消费点收口，前置宿主
        // RestaurantCoreBlockEntity.serverTick 全链无 try/catch，毒纸从崩服级降为
        // 节流 ERROR+本拍跳过，600t 校对兜底）
        if (!(stack.getItem() instanceof ForkOrderPaper)) {
            return false;
        }
        ForkOrderPaper.PaperSpec spec = ForkOrderPaper.readSpec(stack, level.getGameTime());
        if (spec == null) {
            warnThrottled(level, throttleKey(level, 0L, "paper-parse"),
                    "配对纸面解析失败（缺幂等键/核心坐标，跳过本轮）");
            return false;
        }
        boolean[] ok = new boolean[1];
        LedgerEventRouter.entryGuard("fork-process", level, spec.corePosLong(),
                () -> ok[0] = processInner(level, restaurant, stack, spec));
        return ok[0];
    }

    /** process 核心（护栏内面：core/店机寻址+让位检查+缺口算式+一菜一请求入池）。 */
    private boolean processInner(ServerLevel level, RestaurantKey restaurant, ItemStack stack,
                                 ForkOrderPaper.PaperSpec spec) {
        if (!(level.getBlockEntity(BlockPos.of(spec.corePosLong())) instanceof RestaurantCoreBlockEntity core)) {
            warnThrottled(level, throttleKey(level, spec.corePosLong(), "core-gone"),
                    "配对纸核心不在位（机制 1 清理链 WP5/WP6 收口前兜底跳过）：orderId={}", spec.orderId());
            return false;
        }
        OrderMachineBlockEntity machine = OtcPairing.pairedMachineOf(level, core);
        if (machine == null) {
            warnThrottled(level, throttleKey(level, spec.corePosLong(), "machine-gone"),
                    "配对纸店机不在位（配对职翻新中跳过本轮）：orderId={}", spec.orderId());
            return false;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        // 垫底让位（端口表判据）：预制纸遇本店未清 OTC 配对纸→本轮跳过（纸常驻等下轮）
        if (OrderPaperPort.precookYields(spec.isPrecook(), hasUnresolvedOtcPaper(level, core))) {
            return false;
        }
        Map<String, Integer> gaps = OrderPaperPort.gap(spec.foods(),
                foodId -> satisfiedOf(level, spec, foodId, ledger),
                inflightByFood(level, restaurant, OrderPaperPort.requestSource(spec.orderId())));
        if (gaps.isEmpty()) {
            return false;
        }
        boolean enqueued = false;
        for (Map.Entry<String, Integer> gap : gaps.entrySet()) {
            int batch = Math.min(gap.getValue(), MAX_BATCH);
            RecipeNode tree = buildDishTree(level, gap.getKey());
            if (tree == null) {
                warnThrottled(level, throttleKey(level, spec.corePosLong(), "no-recipe"),
                        "配对纸菜品无已注册配方（Impossible 投影，本菜本轮跳过）：dish={} orderId={}",
                        gap.getKey(), spec.orderId());
                continue;
            }
            List<ServingRequest.Target> targets = deliveryTargets(level, spec, ledger);
            if (targets.isEmpty()) {
                warnThrottled(level, throttleKey(level, spec.corePosLong(), "no-targets"),
                        "配对纸送达面为空（执行位/冰箱不可达），本菜本轮跳过：orderId={}", spec.orderId());
                continue;
            }
            CookingRequest request = new CookingRequest(tree);
            request.source = OrderPaperPort.requestSource(spec.orderId());
            request.root.applyCount(LevelRecipeLookup.of(level), batch);
            ServingRequest bound = request.bindRequest(tree.getIngredient(), batch);
            bound.targets = targets;
            CookingRequestBus.getInstance(level).enqueue(restaurant.uuid(), request);
            LOGGER.debug("[mrb] 配对纸产请求（一菜一请求）：orderId={} dish={} batch={} exec={} toFridge={}",
                    spec.orderId(), gap.getKey(), batch, spec.execPosLong(), spec.toFridge());
            enqueued = true;
        }
        return enqueued;
    }

    /** 圈末巡检产单（机制 6；LedgerReconciler.finishCircle 接缝调入——四职单点纪律）。 */
    public static void precookAudit(ServerLevel level, RestaurantCoreBlockEntity core,
                                    OrderMachineBlockEntity machine, ShopLedger ledger) {
        PrecookTargets targets = machine.getData(ModAttachments.PRECOOK_TARGETS);
        if (targets.size() == 0 || core.getRestaurant() == null) {
            return;
        }
        // 垫底：本店存在未清 OTC 配对纸→本圈不产不核销（预制整轮让位）
        if (hasUnresolvedOtcPaper(level, core)) {
            return;
        }
        Set<String> precookedDishes = new HashSet<>();
        // ①在纸预制核销/盘点（履约完成=缺口归零→撤纸+cancel 在途）
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack paper = inventory.getStackInSlot(i);
            if (!(paper.getItem() instanceof ForkOrderPaper)) {
                continue;
            }
            ForkOrderPaper.PaperSpec spec = ForkOrderPaper.readSpec(paper, level.getGameTime());
            if (spec == null || !spec.isPrecook()) {
                continue;
            }
            Map<String, Integer> gaps = OrderPaperPort.gap(spec.foods(),
                    foodId -> ledger.countOfKind(OtcStorage.ShopBlockKind.REFRIGERATOR.ledgerKey(), foodId),
                    inflightByFood(level, core.getRestaurant(), OrderPaperPort.requestSource(spec.orderId())));
            if (gaps.isEmpty()) {
                inventory.setStackInSlot(i, ItemStack.EMPTY);
                CookingRequestBus.getInstance(level).cancel(core.getRestaurant().uuid(),
                        OrderPaperPort.requestSource(spec.orderId()));
                ServingRequestBus.getInstance(level).cancel(core.getRestaurant().uuid(),
                        OrderPaperPort.requestSource(spec.orderId()));
                LOGGER.info("[mrb] 预制纸履约核销（缺口归零）：orderId={} foods={}", spec.orderId(), spec.foods());
            } else {
                precookedDishes.addAll(spec.foods().keySet());
            }
        }
        // ②缺口产单（快照单：产后不随库存浮动；并发度 1=同菜在纸即跳过）
        for (Map.Entry<String, Integer> target : targets.entries()) {
            if (target.getValue() <= 0 || precookedDishes.contains(target.getKey())) {
                continue;
            }
            Map<String, Integer> gaps = OrderPaperPort.gap(Map.of(target.getKey(), target.getValue()),
                    foodId -> ledger.countOfKind(OtcStorage.ShopBlockKind.REFRIGERATOR.ledgerKey(), foodId),
                    Map.of());
            if (gaps.isEmpty()) {
                continue;
            }
            Map<String, Integer> snapshot = new LinkedHashMap<>();
            snapshot.put(target.getKey(), gaps.get(target.getKey()));
            ItemStack paper = ForkOrderPaper.createForPrecook(UUID.randomUUID(), snapshot,
                    core.getBlockPos().asLong());
            insertPaper(level, core, paper, target.getKey());
        }
    }

    /**
     * 配对纸入核心空槽（产单/捕获共用）。垫底语义 OTC 先行（R2-fix 主题 A 选型 (b) 淘汰
     * 让位）：OTC 捕获纸（非预制）无空槽时让位一张预制纸原位插入——预制纸=可再生态
     * （precookAudit 每圈按 PRECOOK_TARGETS 重建，并发度 1 闸防重复），被让位纸缺口下圈
     * 自动补产；OTC 纸=事件衍生态（捕获点不重演）优先级高。预制纸无空槽=节流 WARN 滞留
     * 核心外（原行为不变）。
     */
    static boolean insertPaper(ServerLevel level, RestaurantCoreBlockEntity core, ItemStack paper,
                               String dishForLog) {
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            if (inventory.getStackInSlot(i).isEmpty()) {
                inventory.setStackInSlot(i, paper); // onContentsChanged→core.setChanged（前置匿名 handler :27-29）
                LOGGER.info("[mrb] 配对纸入核心槽 {}（{}）：orderId={} foods={}", i,
                        dishForLog, ForkOrderPaper.orderIdOf(paper), ForkOrderPaper.foodsOf(paper).keySet());
                return true;
            }
        }
        // 让位臂（主题 A）：OTC 捕获纸无空槽→找一张预制纸原位替换
        ForkOrderPaper.PaperSpec incoming = ForkOrderPaper.readSpec(paper, level.getGameTime());
        if (incoming != null && !incoming.isPrecook()) {
            for (int i = 0; i < inventory.getSlots(); i++) {
                ItemStack current = inventory.getStackInSlot(i);
                if (!(current.getItem() instanceof ForkOrderPaper)) {
                    continue;
                }
                ForkOrderPaper.PaperSpec held = ForkOrderPaper.readSpec(current, level.getGameTime());
                if (held == null || !held.isPrecook()) {
                    continue;
                }
                inventory.setStackInSlot(i, paper); // 原位替换（onContentsChanged→core.setChanged）
                LOGGER.info("[mrb] OTC 捕获纸让位预制纸入核心槽 {}：dish={} orderId={} 让位预制 orderId={}",
                        i, dishForLog, incoming.orderId(), held.orderId());
                return true;
            }
        }
        String key = RuntimeState.shopKey(level.dimension().location().toString(),
                core.getBlockPos().asLong()) + "|paper-slot-full";
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 核心槽满配对纸滞留（OTC 单优先占用语义）：dish={} orderId={}",
                    dishForLog, ForkOrderPaper.orderIdOf(paper));
        }
        return false;
    }

    /** 本店未清 OTC 配对纸判定（垫底让位的识别面）：核心槽内带执行位的 fork 纸。level=readSpec 节流时钟实参（WP9-fix T-F/F-8319）。 */
    static boolean hasUnresolvedOtcPaper(ServerLevel level, RestaurantCoreBlockEntity core) {
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!(stack.getItem() instanceof ForkOrderPaper)) {
                continue;
            }
            ForkOrderPaper.PaperSpec spec = ForkOrderPaper.readSpec(stack, level.getGameTime());
            if (spec != null && spec.hasExec()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 「已满足」读数（施工定⑩三臂）：操作台捕获纸=执行位台内槽 1..12 计数（槽 0=纸不计）；
     * 挂夹/预制纸=账本冰箱存量（countOfKind 跨冰箱聚合）；执行位缺位/类型不符=0（600t
     * 校对与捕获路径自愈）。分态判据=PaperSpec.isCounterCapture 单源（R2-fix 主题 A：
     * 原实现漏 toFridge 臂——挂夹单误落操作台读数恒 0，F-8207 清偿）。
     */
    private static int satisfiedOf(ServerLevel level, ForkOrderPaper.PaperSpec spec, String foodId,
                                   ShopLedger ledger) {
        if (!spec.isCounterCapture()) {
            return ledger.countOfKind(OtcStorage.ShopBlockKind.REFRIGERATOR.ledgerKey(), foodId);
        }
        if (!(level.getBlockEntity(BlockPos.of(spec.execPosLong())) instanceof TakeoutBoxBlockEntity counter)) {
            return 0;
        }
        ResourceLocation foodKey = ResourceLocation.tryParse(foodId);
        Item food = foodKey == null ? null : BuiltInRegistries.ITEM.get(foodKey);
        int total = 0;
        var slots = counter.getItems();
        for (int i = 1; i < slots.size(); i++) { // 槽 0=OTC 纸，1..12=菜
            ItemStack stack = slots.get(i);
            if (food != null && !stack.isEmpty() && stack.getItem() == food) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 送达面：操作台捕获纸=执行位单 target；挂夹/预制纸=账本冰箱位集（≤16，Kind.STORAGE 入容器——0.5.3 Target 第二参 int→Kind 枚举，CODEC value 0=STORAGE 与旧 int 0 语义对齐）。 */
    private static List<ServingRequest.Target> deliveryTargets(ServerLevel level, ForkOrderPaper.PaperSpec spec,
                                                               ShopLedger ledger) {
        List<ServingRequest.Target> targets = new ArrayList<>();
        if (spec.isCounterCapture()) {
            targets.add(new ServingRequest.Target(BlockPos.of(spec.execPosLong()), ServingRequest.Kind.STORAGE));
            return targets;
        }
        for (Long posLong : ledger.positionsOfKind(OtcStorage.ShopBlockKind.REFRIGERATOR.ledgerKey())) {
            targets.add(new ServingRequest.Target(BlockPos.of(posLong), ServingRequest.Kind.STORAGE));
            if (targets.size() >= MAX_TARGETS) {
                break;
            }
        }
        return targets;
    }

    /**
     * 在途聚合（RestockOrderProcessor :171-199 形态直迁改面）：烹饪池=请求根菜匹配加根数+
     * 绑定送达面已取数；送达池=按源匹配加请求量——source 幂等键由 {@link OrderPaperPort
     * #requestSource} 确定性派生（process 重入匹配前提）。
     */
    private static Map<String, Integer> inflightByFood(ServerLevel level, RestaurantKey restaurant,
                                                       UUID source) {
        Map<String, Integer> inflight = new LinkedHashMap<>();
        RequestPool<CookingRequest> cooking = CookingRequestBus.getInstance(level).pool(restaurant.uuid());
        if (cooking != null) {
            for (RequestPool<CookingRequest>.Entry entry : cooking.getEntries()) {
                CookingRequest request = (CookingRequest) entry.getRequest();
                if (!source.equals(request.source)) {
                    continue;
                }
                for (String foodId : matchFoodIds(request.root.getIngredient())) {
                    inflight.merge(foodId, request.root.getCount(), Integer::sum);
                    if (request.boundRequest != null) {
                        for (ServingRequest.Source served : request.boundRequest.sources) {
                            inflight.merge(foodId, served.count(), Integer::sum);
                        }
                    }
                }
            }
        }
        RequestPool<ServingRequest> serving = ServingRequestBus.getInstance(level).pool(restaurant.uuid());
        if (serving != null) {
            for (RequestPool<ServingRequest>.Entry entry : serving.getEntries()) {
                ServingRequest request = (ServingRequest) entry.getRequest();
                if (!source.equals(request.source)) {
                    continue;
                }
                for (String foodId : matchFoodIds(request.dish)) {
                    inflight.merge(foodId, request.count, Integer::sum);
                }
            }
        }
        return inflight;
    }

    /** 请求菜匹配面（Ingredient 样品集→注册键集合；请求根=单菜面）。 */
    private static List<String> matchFoodIds(Ingredient dish) {
        List<String> ids = new ArrayList<>();
        for (ItemStack sample : dish.getItems()) {
            ids.add(BuiltInRegistries.ITEM.getKey(sample.getItem()).toString());
        }
        return ids;
    }

    /**
     * 菜品配方树构建（翻译五步·前置公开面直调：查配方=RecipeCacheBuilder.MATCHED_RECIPE_MAP
     * 全表扫测（键=配方原料 Ingredient 实例——buildCache :110-118 实证，同实例恒等测试）/
     * 取成品=LevelRecipeLookup.byKey/填料=getIngredientStacks/填量=capability.getIngredientCount
     * /递归子配方=子节点同查限深 4+配方 visited 防环）。无已注册配方（Impossible 面）
     * 返回 null——调用方节流 WARN。
     */
    @Nullable
    static RecipeNode buildDishTree(ServerLevel level, String dishId) {
        ResourceLocation dishKey = ResourceLocation.tryParse(dishId);
        if (dishKey == null || !BuiltInRegistries.ITEM.containsKey(dishKey)) {
            return null;
        }
        ItemStack sample = new ItemStack(BuiltInRegistries.ITEM.get(dishKey));
        RecipeStep step = findStepFor(level, sample, new HashSet<>());
        if (step == null) {
            return null;
        }
        RecipeNode root = new RecipeNode(Ingredient.of(sample), 1, step);
        buildChildren(level, root, 1, new HashSet<>());
        return root;
    }

    /** 查配方单步：MATCHED_RECIPE_MAP 全表扫测取首个可解析配方的（capabilityID, recipeId）。 */
    @Nullable
    private static RecipeStep findStepFor(ServerLevel level, ItemStack sample, Set<ResourceLocation> visited) {
        if (sample.isEmpty()) {
            return null;
        }
        for (Map.Entry<Ingredient, List<ResourceLocation>> entry : RecipeCacheBuilder.MATCHED_RECIPE_MAP.entrySet()) {
            if (!entry.getKey().test(sample)) {
                continue;
            }
            for (ResourceLocation recipeId : entry.getValue()) {
                if (!visited.add(recipeId)) {
                    continue;
                }
                Recipe<?> recipe = LevelRecipeLookup.of(level).byKey(recipeId);
                var capability = recipe == null ? null : CapabilityRegistry.get(recipe.getType());
                if (capability != null) {
                    return new RecipeStep(capability.getID(), recipeId);
                }
                visited.remove(recipeId);
            }
        }
        return null;
    }

    /** 填料+填量+递归子配方（CookingGuideScreen.buildChildren :280-296 直迁形态——服务端面）。 */
    private static void buildChildren(ServerLevel level, RecipeNode node, int depth, Set<ResourceLocation> visited) {
        RecipeStep step = node.getStep();
        if (step == null || depth >= MAX_TREE_DEPTH) {
            return;
        }
        Recipe<?> recipe = node.getRecipe(LevelRecipeLookup.of(level));
        var capability = node.getCapability();
        if (recipe == null || capability == null) {
            return;
        }
        for (var stack : RecipeCacheBuilder.getIngredientStacks(step.recipeId())) {
            int count = capability.getIngredientCount(recipe, node.getCount(), stack, level.registryAccess());
            RecipeNode child = new RecipeNode(stack.getIngredient(), count, null);
            node.addChild(child);
        }
        for (RecipeNode child : node.getChildren()) {
            ItemStack sample = child.getIngredient().getItems().length > 0
                    ? child.getIngredient().getItems()[0] : ItemStack.EMPTY;
            RecipeStep childStep = findStepFor(level, sample, visited);
            if (childStep != null) {
                child.setStep(childStep);
                buildChildren(level, child, depth + 1, visited);
            }
        }
    }

    private static String throttleKey(ServerLevel level, long corePosLong, String cause) {
        return RuntimeState.shopKey(level.dimension().location().toString(), corePosLong) + "|paper|" + cause;
    }

    private static void warnThrottled(ServerLevel level, String key, String format, Object... args) {
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }
}
