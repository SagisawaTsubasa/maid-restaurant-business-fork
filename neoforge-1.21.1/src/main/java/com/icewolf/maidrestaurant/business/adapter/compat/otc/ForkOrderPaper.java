package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.api.ISpecialOrder;
import com.mastermarisa.maid_restaurant.item.SpecialOrderItem;
import com.mastermarisa.maid_restaurant.utils.ItemData;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 配对纸（结构树 v3「ForkOrderPaper 配对纸（SpecialOrderItem 子类·注册物品；NBT=orderId+菜+
 * 份数·fork 直插核心槽）」★WP4 落位；机制 2 重推形态——「翻译=构造前置自家类型的配对纸，
 * 1 OTC 纸=1 配对纸，整单多菜同纸」，实证=V5.0机制2重推-特殊订单纸.md 问一/问三）。
 *
 * <p>NBT 载体=前置 {@code ItemData}（DataComponents.CUSTOM_DATA，ItemData.java:12-27 实证），
 * 键面单源=本类常量：{@code fork_order_id}=幂等键（OTC orderId 串或预制自生成 UUID 串）；
 * {@code fork_foods}=菜→份数（OTC FoodList 同构键面：物品注册键→int，OrderItem tooltip
 * 读取 :69-99 同构）；{@code fork_exec}=执行位 posLong（OTC 捕获纸=操作台/挂单夹坐标；
 * 预制纸无此键=识别面）；{@code fork_core}=配对核心 posLong（process 重入寻址+让位检查
 * 扫描面）；{@code fork_to_fridge}=targets=冰箱（挂夹/预制纸 true，缺省 false=操作台）。
 * 配对纸不入玩家手（SlotItemHandlerGuardMixin 双拦 + fork 自插核心槽），纸常驻幂等
 * （核心 serverTick process 返回 true 仅 setChanged 不删单，RestaurantCoreBlockEntity
 * :54-56 实证）。</p>
 *
 * <p>0.5.3 换形（C6 机械改）：处理器通道={@link #getProcessor()} 直返单例（宿主
 * RestaurantCoreBlockEntity :54-55 直调 specialOrder.getProcessor().process——0.5.2
 * SpecialOrderRegistry 注册步骤消失，fork 只注册物品）；行号实证=src-maid_restaurant-0.5.3
 * RestaurantCoreBlockEntity.java。</p>
 */
public class ForkOrderPaper extends SpecialOrderItem {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ForkOrderPaper");

    /** 处理器单例（无状态——0.5.2 组合根 new ForkOrderProcessor() 语义原样移此）。 */
    private static final ForkOrderProcessor PROCESSOR = new ForkOrderProcessor();

    /** NBT 键面单源（R18 键面纪律——读写两端禁另写字面量）。 */
    public static final String TAG_ORDER_ID = "fork_order_id";
    public static final String TAG_FOODS = "fork_foods";
    public static final String TAG_EXEC = "fork_exec";
    public static final String TAG_CORE = "fork_core";
    public static final String TAG_TO_FRIDGE = "fork_to_fridge";

    public ForkOrderPaper(Item.Properties properties) {
        super(properties);
    }

    @Override
    public ISpecialOrder getProcessor() {
        return PROCESSOR;
    }

    /** 纸面规格（解析结果纯数据；foods 保序=请求入池序确定）。 */
    public record PaperSpec(String orderId, Map<String, Integer> foods, long execPosLong,
                            boolean hasExec, long corePosLong, boolean toFridge) {

        /** 预制纸识别面（无执行位=自产快照单——垫底让位判据的「OTC 配对纸」识别互补面）。 */
        public boolean isPrecook() {
            return !this.hasExec;
        }

        /**
         * 操作台捕获纸判据（R2-fix 主题 A 单源——「OTC 捕获 vs 预制」×「操作台 vs 冰箱」
         * 两态组合的唯一定义点：hasExec∧!toFridge=执行位操作台读数臂；其余态=账本冰箱
         * 存量臂。消费面=satisfiedOf/deliveryTargets，禁在消费点再展开组合式）。
         */
        public boolean isCounterCapture() {
            return this.hasExec && !this.toFridge;
        }
    }

    /**
     * 纸面解析（缺键/错型返回 null——调用方节流 WARN 禁静默装空单；foods 条目错型跳过留
     * DEBUG——脏键面不炸整单解析）。幂等键/核心坐标两键缺一即无效（process 重入寻址前提）。
     * WP9-fix T-F/F-8319：gameTime=节流时钟实参（调用方传 level.getGameTime()——TAG_FOODS
     * 缺失 WARN 全局键折叠 1200t，撤 F-8223「事件频度非逐帧不节流」失真前提）。
     * R3-fix T7/F-8248：core/exec 精确 TAG_LONG（原 TAG_ANY_NUMERIC+getLong=Double/Float
     * 静默截断成错误坐标病灶除根——寻址坐标语义必需强型；exec 键在而错型=hasExec false+
     * DEBUG 留痕，exec 缺键=预制面语义保留不变）。
     */
    public static PaperSpec readSpec(ItemStack stack, long gameTime) {
        CompoundTag tag = ItemData.peek(stack);
        if (!tag.contains(TAG_ORDER_ID, CompoundTag.TAG_STRING)) {
            return null;
        }
        String orderId = tag.getString(TAG_ORDER_ID);
        if (orderId.isEmpty() || !tag.contains(TAG_CORE, CompoundTag.TAG_LONG)) {
            return null;
        }
        Map<String, Integer> foods = new LinkedHashMap<>();
        if (tag.contains(TAG_FOODS, CompoundTag.TAG_COMPOUND)) {
            CompoundTag list = tag.getCompound(TAG_FOODS);
            for (String key : list.getAllKeys()) {
                // 精确判型（F-7990/F-8211 数值非 int=错型跳过留 DEBUG 禁截断装正常）
                if (list.contains(key, CompoundTag.TAG_INT)) {
                    int count = list.getInt(key);
                    if (count > 0) {
                        foods.put(key, count);
                    } else {
                        LOGGER.debug("[mrb] 配对纸 foods 条目非正值跳过：orderId={} key={} count={}", orderId, key, count);
                    }
                } else {
                    LOGGER.debug("[mrb] 配对纸 foods 条目错型跳过（非 TAG_INT，禁截断装正常）：orderId={} key={}", orderId, key);
                }
            }
        } else if (RuntimeState.get().shouldLog("fork-paper|foods-missing", gameTime, 1200L)) {
            // WP9-fix T-F/F-8319 节流口径（撤 D4/F-8223「事件频度非逐帧，不节流也不刷屏」失真
            // 前提——0.5.3 宿主 serverTick 每 20t 轮一槽、12 槽 240t 一循环，坏纸滞槽=每循环双
            // 读+心跳面持续重复观测）：键=全局固定键（族别=配对纸面解析——解析时点无寻址上下文
            // 无店坐标键；orderId 只进消息体=F-7988 throttleAt 无淘汰面防随单数增长；不同店坏纸
            // WARN 同窗折叠 1200t、首条必响=观测腿保底）；foodsOf 为 tooltip 逐帧面不动，其残余
            // =展示面 DEBUG 现状维持
            LOGGER.warn("[mrb] 配对纸 TAG_FOODS 缺失/非节（静默装空表病灶观测——坏纸或写入面漂移）：orderId={} raw={}",
                    orderId, tag.get(TAG_FOODS));
        }
        // 精确判型（T7/F-8248：exec 缺键=预制面语义保留不变；键在而错型=hasExec false+DEBUG
        // 留痕——截断装正常病灶除根）
        boolean hasExec = tag.contains(TAG_EXEC, CompoundTag.TAG_LONG);
        if (!hasExec && tag.contains(TAG_EXEC)) {
            LOGGER.debug("[mrb] 配对纸 fork_exec 错型忽略（非精确 LONG——预制面语义保留）：orderId={} raw={}",
                    orderId, tag.get(TAG_EXEC));
        }
        return new PaperSpec(orderId, foods, hasExec ? tag.getLong(TAG_EXEC) : 0L,
                hasExec, tag.getLong(TAG_CORE), tag.getBoolean(TAG_TO_FRIDGE));
    }

    /**
     * OTC 捕获纸构造（OrderTranslator 三捕获路消费）：整单多菜同纸；exec=执行位（操作台/
     * 挂单夹），toFridge=挂夹单 true；core=配对核心（捕获时点已定位——process 重入寻址）。
     */
    public static ItemStack createForOtc(String orderId, Map<String, Integer> foods,
                                         long execPosLong, long corePosLong, boolean toFridge) {
        return build(orderId, foods, execPosLong, corePosLong, toFridge);
    }

    /** 预制快照纸构造（圈末巡检产单；无 exec 键=预制识别面；id=自生成 UUID 幂等键）。 */
    public static ItemStack createForPrecook(UUID orderId, Map<String, Integer> snapshotFoods,
                                             long corePosLong) {
        return build(orderId.toString(), snapshotFoods, null, corePosLong, true);
    }

    private static ItemStack build(String orderId, Map<String, Integer> foods,
                                   Long execPosLong, long corePosLong, boolean toFridge) {
        ItemStack stack = new ItemStack(
                com.icewolf.maidrestaurant.business.adapter.registry.ModItems.FORK_ORDER_PAPER.get());
        CompoundTag tag = ItemData.get(stack);
        tag.putString(TAG_ORDER_ID, orderId);
        CompoundTag foodTag = new CompoundTag();
        foods.forEach(foodTag::putInt);
        tag.put(TAG_FOODS, foodTag);
        if (execPosLong != null) {
            tag.putLong(TAG_EXEC, execPosLong);
        }
        tag.putLong(TAG_CORE, corePosLong);
        if (toFridge) {
            tag.putBoolean(TAG_TO_FRIDGE, true);
        }
        ItemData.save(stack, tag);
        return stack;
    }

    /** 纸面幂等键读取（撤纸/让位扫描消费；缺键返回 null——调用方跳过该栈）。 */
    public static String orderIdOf(ItemStack stack) {
        CompoundTag tag = ItemData.peek(stack);
        return tag.contains(TAG_ORDER_ID, CompoundTag.TAG_STRING) ? tag.getString(TAG_ORDER_ID) : null;
    }

    /** 纸面菜品键读取（预制核销面按菜寻纸消费；无 foods 节=空表）。 */
    public static Map<String, Integer> foodsOf(ItemStack stack) {
        CompoundTag tag = ItemData.peek(stack);
        Map<String, Integer> foods = new LinkedHashMap<>();
        if (tag.contains(TAG_FOODS, CompoundTag.TAG_COMPOUND)) {
            CompoundTag list = tag.getCompound(TAG_FOODS);
            for (String key : list.getAllKeys()) {
                // 精确判型（F-7990/F-8211 数值非 int=错型跳过留 DEBUG 禁截断装正常）
                if (list.contains(key, CompoundTag.TAG_INT)) {
                    int count = list.getInt(key);
                    if (count > 0) {
                        foods.put(key, count);
                    } else {
                        LOGGER.debug("[mrb] 配对纸 foods 条目非正值跳过：key={} count={}", key, count);
                    }
                } else {
                    LOGGER.debug("[mrb] 配对纸 foods 条目错型跳过（非 TAG_INT，禁截断装正常）：key={}", key);
                }
            }
        }
        return foods;
    }
}
