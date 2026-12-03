package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.PlateShelfBlock;
import cn.breezeth.ordertocook.block.RefrigeratorBlock;
import cn.breezeth.ordertocook.block.ShelfBlock;
import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import cn.breezeth.ordertocook.block.entity.FoodPlateBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.RefrigeratorBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.registry.ModBlocks;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.api.IMaidStorage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 业务方块桥（结构树 v3「OtcStorage 教女仆用 OTC 容器：冰箱=可放可取可数；操作台=
 * 只放只数禁取（防静默蒸发）」★WP4 落位），三面：①kinds 分类/快照面（账本三入口 1/2 与
 * 600t 校对面的 OTC 业务方块识别与计数——V4.1 OtcBridge.ShopBlockKind/snapshot 直迁重挂）；
 * ②{@link IMaidStorage} 读写分流实现（前置 MaidStorageRegistry 注册——能力掩码 DS I-4：
 * 冰箱 INSERT/COUNT/EXTRACT 全开；操作台 INSERT 开、EXTRACT 关且 count=菜槽 1..12 实数
 * （WP10 换源复裁现案——RestockOrderProcessor 缺口算式 current=Σstorage.count 前提；
 * 候选化 Fetch 空取循环边=已登记残余 F-9202，备选区改冰箱+radius-24 挂 WP8 复裁））；
 * ③双半方块次半判定（F-7980：冰箱 BE 只挂下半，次半不扫不记）。
 *
     * <p>OTC 全 BE 无 IItemHandler capability（1.3.6 反编译实证——前置 CommonStorage.isValid
     * 恒 miss），故前置取料/送达腿（GATHER_MATERIAL/SERVE type=0）须经本类注册才触达 OTC
     * 冰箱/操作台。冰箱物理读写走 {@link OtcFaces#fridgeInventories} 反射单点探针（无公开
     * 全槽 API）；操作台槽面 {@code getItems()} 公开（槽 0=纸、1-12=菜）。分流矩阵=施工定⑨
     * 裁决记录（见类尾注释表；WP10 修订：操作台 count 面 0→菜槽实数——机制 2 B 方案
     * RestockOrderProcessor 缺口算式 current=Σstorage.count 前提，EXTRACT 禁取半边不变，
     * 申报面见 OtcRestockCards 类注+计划书 §3c 门行）。priority=6（采纳账「OtcStorage
     * 殿后 CommonStorage(5)」，tryGetAt 升序枚举殿后语义）。</p>
 */
public final class OtcStorage {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcStorage");

    /** 快照失败节流间隔（判据⑥键族同款）。 */
    private static final long SNAPSHOT_WARN_INTERVAL_TICKS = 1200L;

    /**
     * OTC 业务方块种类（账本物品键口径的 kind 串=枚举名小写加 otc. 前缀；V4.1 七种直迁，
     * kind 串单源=本枚举唯一构造点）。
     */
    public enum ShopBlockKind {
        ORDER_MACHINE("otc.order_machine"),
        COUNTERTOP("otc.countertop"),
        REFRIGERATOR("otc.refrigerator"),
        DISHWASHER("otc.dishwasher"),
        SHELF("otc.shelf"),
        PLATE_SHELF("otc.plate_shelf"),
        FOOD_PLATE("otc.food_plate");

        final String key;

        ShopBlockKind(String key) {
            this.key = key;
        }

        /** 账本 kind 串（单源）。 */
        public String ledgerKey() {
            return key;
        }
    }

    /** 虚拟键：洗碗机盘数/占用（公开状态面推断，1.3.6 getStoredPlates/isIdleForPreview 实证）。 */
    public static final String VKEY_PLATES = "@plates";
    public static final String VKEY_BUSY = "@busy";
    /** 虚拟键：包装架纸张数（BlockState PAPERS 0..10）/餐盘架净盘数（PLATES 0..18）。 */
    public static final String VKEY_PAPERS = "@papers";

    private OtcStorage() {
    }

    // ============ ①kinds 分类/快照面 ============

    /** 方块种类翻译：非 OTC 业务方块返回 null（调用方据此走通用容器/前置方块判定）。 */
    @Nullable
    public static ShopBlockKind kindOf(Block block) {
        if (block == ModBlocks.ORDER_MACHINE.get()) {
            return ShopBlockKind.ORDER_MACHINE;
        }
        if (block == ModBlocks.COUNTERTOP.get()) {
            return ShopBlockKind.COUNTERTOP;
        }
        if (block == ModBlocks.REFRIGERATOR.get()) {
            return ShopBlockKind.REFRIGERATOR;
        }
        if (block == ModBlocks.DISHWASHER.get()) {
            return ShopBlockKind.DISHWASHER;
        }
        if (block == ModBlocks.SHELF.get()) {
            return ShopBlockKind.SHELF;
        }
        if (block == ModBlocks.PLATE_SHELF.get()) {
            return ShopBlockKind.PLATE_SHELF;
        }
        if (block == ModBlocks.FOOD_PLATE_DISPLAY.get()) {
            return ShopBlockKind.FOOD_PLATE;
        }
        return null;
    }

    /**
     * 双半方块次半判定（F-7980 直迁）：冰箱 BE 只挂下半（1.3.6 RefrigeratorBlock.newBlockEntity
     * 实证——HALF==LOWER 才建 BE，UPPER 返回 null）。次半不扫不记——整台冰箱由下半位单条目
     * 覆盖，防 UPPER 位每圈固定 snapshotFailed 永久噪音。
     */
    public static boolean isUpperHalf(BlockState state, @Nullable ShopBlockKind kind) {
        return kind == ShopBlockKind.REFRIGERATOR
                && state.getValue(RefrigeratorBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    /**
     * BlockState 属性容器读数（包装架/餐盘架无 BE——setChanged 覆盖不到，邻居通知入口 2
     * 代理信号与 600t 校对都读本面）：非双架状态返回 null。
     */
    @Nullable
    public static Map<String, Integer> stateContainerCounts(BlockState state, ShopBlockKind kind) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        switch (kind) {
            case SHELF -> counts.put(VKEY_PAPERS, state.getValue(ShelfBlock.PAPERS));
            case PLATE_SHELF -> counts.put(VKEY_PLATES, state.getValue(PlateShelfBlock.PLATES));
            default -> {
                return null;
            }
        }
        return counts;
    }

    /**
     * 容器快照（物品注册键→数量，空栈跳过；虚拟键随种类面补）：BE 缺位或类型不符返回
     * null 并节流 WARN（snapshotMiss，F-7979 直迁）——调用方显式处理（事件面跳过/校对面
     * 计 degraded），禁静默装零。
     */
    @Nullable
    public static Map<String, Integer> snapshot(ServerLevel level, BlockPos pos, BlockState state,
                                                @Nullable BlockEntity be, ShopBlockKind kind) {
        return switch (kind) {
            case ORDER_MACHINE -> be instanceof OrderMachineBlockEntity machine
                    ? stackCounts(machine.getItems()) : snapshotMiss(level, pos, kind, be);
            case COUNTERTOP -> be instanceof TakeoutBoxBlockEntity countertop
                    ? stackCounts(countertop.getItems()) : snapshotMiss(level, pos, kind, be);
            case FOOD_PLATE -> be instanceof FoodPlateBlockEntity plate
                    ? plateCounts(plate) : snapshotMiss(level, pos, kind, be);
            case DISHWASHER -> be instanceof DishwasherBlockEntity washer
                    ? dishwasherCounts(washer) : snapshotMiss(level, pos, kind, be);
            case REFRIGERATOR -> be instanceof RefrigeratorBlockEntity fridge
                    ? fridgeCounts(fridge, level, pos) : snapshotMiss(level, pos, kind, be);
            case SHELF, PLATE_SHELF -> stateContainerCounts(state, kind);
        };
    }

    /** BE 缺位/类型不符的快照失败（F-7979：节流 WARN 后返回 null，调用方不入账不误记）。 */
    @Nullable
    private static Map<String, Integer> snapshotMiss(ServerLevel level, BlockPos pos, ShopBlockKind kind,
                                                     @Nullable BlockEntity be) {
        String key = RuntimeState.shopKey(level.dimension().location().toString(), pos.asLong())
                + "|snapshot-miss|" + kind.ledgerKey();
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), SNAPSHOT_WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 业务方块快照失败（BE 缺位或类型不符，不入账待 600t 校对兜底）：dim={} pos={} kind={} be={}",
                    level.dimension().location(), pos.toShortString(), kind.ledgerKey(),
                    be == null ? "null" : be.getClass().getName());
        }
        return null;
    }

    /** 餐盘快照：getPlateStack 公开 getter 可被第三方置 null——逐栈 null 防御（F-7974 局部防护）。 */
    private static Map<String, Integer> plateCounts(FoodPlateBlockEntity plate) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        addOne(counts, plate.getPlateStack());
        return counts;
    }

    private static Map<String, Integer> dishwasherCounts(DishwasherBlockEntity washer) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put(VKEY_PLATES, washer.getStoredPlates());
        counts.put(VKEY_BUSY, washer.isIdleForPreview() ? 0 : 1);
        return counts;
    }

    /** 冰箱双库存快照：反射单点探针读面（OtcFaces），漂移=null（节流 WARN 已在探针响过）。 */
    @Nullable
    private static Map<String, Integer> fridgeCounts(RefrigeratorBlockEntity fridge, ServerLevel level, BlockPos pos) {
        List<NonNullList<ItemStack>> invs = OtcFaces.fridgeInventories(level, pos);
        if (invs == null) {
            return null;
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (NonNullList<ItemStack> inv : invs) {
            addStackCounts(counts, inv);
        }
        return counts;
    }

    /** 物品计数：List&lt;ItemStack&gt; → 注册键计数图。 */
    private static Map<String, Integer> stackCounts(List<ItemStack> stacks) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        addStackCounts(counts, stacks);
        return counts;
    }

    private static void addStackCounts(Map<String, Integer> counts, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            addOne(counts, stack);
        }
    }

    private static void addOne(Map<String, Integer> counts, @Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        counts.merge(id.toString(), stack.getCount(), Integer::sum);
    }

    // ============ ②IMaidStorage 读写分流（前置 MaidStorageRegistry 注册面） ============

    /**
     * 前置 MaidStorageRegistry 注册（OtcSetup 组合根调用；两实例=冰箱全开面+操作台只放面，
     * id=otc_fridge/otc_counter，priority=6 殿后 CommonStorage(5)——采纳账）。
     */
    public static void registerAll() {
        com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry.register(
                new FaceStorage(Face.REFRIGERATOR));
        com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry.register(
                new FaceStorage(Face.COUNTERTOP));
        LOGGER.info("[mrb] OtcStorage 已注册进前置 MaidStorageRegistry（otc_fridge 全开 + otc_counter 只放禁取）");
    }

    /** 读写分流的 OTC 容器面。 */
    public enum Face {
        /** 冰箱：INSERT/COUNT/EXTRACT 全开（反射物理面）。 */
        REFRIGERATOR,
        /** 操作台：INSERT 开、EXTRACT 关、count=菜槽 1..12 实数（WP10 换源复裁现案；候选化 Fetch 空取循环边=登记残余 F-9202）。 */
        COUNTERTOP
    }

    /**
     * 单面 IMaidStorage 实现（isValid=方块+BE 类型判据——冰箱 UPPER 次半无 BE 自然无效，
     * F-7980 同向；count/extract/insert 见类注分流矩阵）。
     */
    public static final class FaceStorage implements IMaidStorage {

        private final Face face;
        private final ResourceLocation id;

        FaceStorage(Face face) {
            this.face = face;
            this.id = com.mastermarisa.maid_restaurant.MaidRestaurant.modLoc(
                    face == Face.REFRIGERATOR ? "otc_fridge" : "otc_counter");
        }

        @Override
        public ResourceLocation getID() {
            return id;
        }

        @Override
        public int getPriority() {
            return 6; // 殿后 CommonStorage(5)/CreativeCrate(4)——采纳账
        }

        @Override
        public boolean isValid(Level level, BlockPos pos) {
            if (!level.isLoaded(pos)) {
                return false; // T-H/F-8322：纯查询闸（F-7977 同族——registry 扫描面禁同步载入未载区块，未载=不可服务）
            }
            Block block = level.getBlockState(pos).getBlock();
            if (face == Face.REFRIGERATOR) {
                return block == ModBlocks.REFRIGERATOR.get()
                        && level.getBlockEntity(pos) instanceof RefrigeratorBlockEntity;
            }
            return block == ModBlocks.COUNTERTOP.get()
                    && level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity;
        }

        @Override
        public List<ItemStack> extract(Level level, BlockPos pos, Ingredient ingredient, int amount, boolean simulate) {
            if (face != Face.REFRIGERATOR || amount <= 0) {
                return List.of(); // 操作台禁取（分流矩阵）；amount<=0 空集
            }
            if (!(level instanceof ServerLevel serverLevel)) {
                return List.of();
            }
            List<NonNullList<ItemStack>> invs = OtcFaces.fridgeInventories(serverLevel, pos);
            if (invs == null) {
                return List.of();
            }
            List<ItemStack> extracted = new ArrayList<>();
            int remain = amount;
            for (NonNullList<ItemStack> inv : invs) {
                for (int i = 0; i < inv.size() && remain > 0; i++) {
                    ItemStack stack = inv.get(i);
                    if (stack.isEmpty() || !ingredient.test(stack)) {
                        continue;
                    }
                    int take = Math.min(stack.getCount(), remain);
                    if (!simulate) {
                        ItemStack picked = stack.copy();
                        picked.setCount(take);
                        extracted.add(picked);
                        stack.shrink(take);
                    } else {
                        ItemStack preview = stack.copy();
                        preview.setCount(take);
                        extracted.add(preview);
                    }
                    remain -= take;
                }
            }
            if (!simulate && !extracted.isEmpty()) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null) {
                    be.setChanged(); // 事件钩子入账（入口 1）
                }
            }
            return extracted;
        }

        @Override
        public ItemStack insert(Level level, BlockPos pos, ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) {
                return stack;
            }
            if (!(level instanceof ServerLevel serverLevel)) {
                return stack;
            }
            if (face == Face.REFRIGERATOR) {
                if (!(level.getBlockEntity(pos) instanceof RefrigeratorBlockEntity fridge)) {
                    return stack;
                }
                if (!RefrigeratorBlockEntity.isAllowedFoodStorage(stack)) {
                    return stack; // OTC 冰箱食物闸（setItem 同款判据——非食物拒收）
                }
                List<NonNullList<ItemStack>> invs = OtcFaces.fridgeInventories(serverLevel, pos);
                if (invs == null) {
                    return stack;
                }
                ItemStack remain = stack.copy();
                firstFitInsert(invs.get(0), remain, simulate);
                firstFitInsert(invs.get(1), remain, simulate);
                if (!simulate && remain.getCount() < stack.getCount()) {
                    fridge.setChanged();
                }
                return remain;
            }
            if (!(level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity countertop)) {
                return stack;
            }
            if (stack.is(cn.breezeth.ordertocook.registry.ModItems.ORDER.get())) {
                return stack; // 纸专槽闸（TakeoutBoxScreenHandler 槽 0 mayPlace 判据——存储投递面永不含纸）
            }
            NonNullList<ItemStack> slots = countertop.getItems();
            ItemStack remain = stack.copy();
            // 槽 0=纸专槽——只投菜槽 1..12
            firstFitInsert(slots, remain, simulate, 1, slots.size());
            if (!simulate && remain.getCount() < stack.getCount()) {
                countertop.setChanged();
            }
            return remain;
        }

        @Override
        public int count(Level level, BlockPos pos, Ingredient ingredient) {
            if (!(level instanceof ServerLevel serverLevel)) {
                return 0;
            }
            // WP10 修订（B 方案缺口算式前提，申报面见类注）：操作台 count=菜槽 1..12 实数
            // （RestockOrderProcessor.current 直消费；EXTRACT 仍关=DS I-4 禁取半边不变——
            // 只读计数不产生取走面）
            if (face == Face.COUNTERTOP) {
                if (!isValid(serverLevel, pos)) {
                    return 0;
                }
                if (!(serverLevel.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity countertop)) {
                    return 0;
                }
                int total = 0;
                var slots = countertop.getItems();
                for (int i = 1; i < slots.size(); i++) { // 槽 0=纸专槽不计
                    ItemStack stack = slots.get(i);
                    if (!stack.isEmpty() && ingredient.test(stack)) {
                        total += stack.getCount();
                    }
                }
                return total;
            }
            List<NonNullList<ItemStack>> invs = OtcFaces.fridgeInventories(serverLevel, pos);
            if (invs == null) {
                return 0;
            }
            int total = 0;
            for (NonNullList<ItemStack> inv : invs) {
                for (ItemStack stack : inv) {
                    if (!stack.isEmpty() && ingredient.test(stack)) {
                        total += stack.getCount();
                    }
                }
            }
            return total;
        }

        /** 逐槽 first-fit 合并+空槽投递（merge 段+empty 段两轮；余量留原栈返回）。 */
        private static void firstFitInsert(NonNullList<ItemStack> slots, ItemStack remain, boolean simulate) {
            firstFitInsert(slots, remain, simulate, 0, slots.size());
        }

        private static void firstFitInsert(NonNullList<ItemStack> slots, ItemStack remain, boolean simulate,
                                           int from, int to) {
            for (int i = from; i < to && !remain.isEmpty(); i++) {
                ItemStack inSlot = slots.get(i);
                if (!inSlot.isEmpty() && ItemStack.isSameItemSameComponents(inSlot, remain)) {
                    int room = inSlot.getMaxStackSize() - inSlot.getCount();
                    if (room > 0) {
                        int move = Math.min(room, remain.getCount());
                        if (!simulate) {
                            inSlot.grow(move);
                        }
                        remain.shrink(move);
                    }
                }
            }
            for (int i = from; i < to && !remain.isEmpty(); i++) {
                if (slots.get(i).isEmpty()) {
                    int move = Math.min(remain.getMaxStackSize(), remain.getCount());
                    if (!simulate) {
                        slots.set(i, remain.split(move));
                    } else {
                        remain.shrink(move);
                    }
                }
            }
        }
    }

    // ============ 分流矩阵（施工定⑨裁决记录；WP10 修订面申报见类注/OtcRestockCards）============
    // 冰箱:     INSERT ✓（食物闸） | COUNT ✓ | EXTRACT ✓ | 前置 source 候选 ✓（原料面）
    // 操作台:   INSERT ✓（菜槽 1..12，纸专槽 0 永拒） | COUNT ✓（WP10 修订：菜槽实数——B 方案
    //           RestockOrderProcessor 缺口算式前提；EXTRACT ✗ 禁取不变） | 前置 source 候选
    //           =残余风险登记（countertop∈storageZone 且原料匹配台上成品时候选化——申报面）；
    //           SERVE type=0 target ✓
}
