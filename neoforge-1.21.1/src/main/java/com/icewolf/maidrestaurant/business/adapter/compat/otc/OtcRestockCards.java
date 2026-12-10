package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.block.entity.BoardBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.api.IMaidStorage;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.PointsetZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.init.ModItems;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import com.mastermarisa.maid_restaurant.item.RestockOrderItem;
import com.mastermarisa.maid_restaurant.maid.ChefScheduler;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor;
import com.mastermarisa.maid_restaurant.core.request.CookingRequest;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.core.request.RequestPool;
import com.mastermarisa.maid_restaurant.core.request.ServingRequest;
import com.mastermarisa.maid_restaurant.core.request.ServingRequestBus;
import com.mastermarisa.maid_restaurant.utils.ItemData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 补货卡桥（机制 2 重构=补货卡驱动 B 方案，计划书 §3c 2026-12-02 用户裁——WP10 落位）：
 * OTC 单捕获后生成<b>前置原生补货卡</b>（RestockOrderItem：zone=物品 NBT zones.AREA 直存（{@link ZoneStorage#set}，0.5.5
 * ZoneStorage.java:25-41 实证）+格 0=烹饪指南经立牌桥查表装载 recipe_root；{@code getRecipe}
 * 只读格 0 且须 CookingGuideItem 实证=0.5.5 RestockOrderItem.java:139-173），核心槽处理全前置白拿
 * （RestockOrderProcessor.INSTANCE——缺口=target−current(storage.count)−inflight(orderId
 * 汇总)，同文件 :39-92 实证）。ForkOrderPaper/ForkOrderProcessor 入队段随本类落位退役
 * （捕获/托管/心跳对账锚换补货卡+OTC 单号；配送/资金/对账三段 fork 件不动）。
 *
 * <p><b>派生单号（单菜一卡/多菜复合卡）</b>：单菜单=一卡，子单号=OTC 原单号直派生
 * （{@link OrderPaperPort#requestSource}——「dd%06d」串非 UUID，nameUUIDFromBytes 确定性
 * 派生，OtcRuntimeIdState 实证）；多菜单=一张复合卡（D18——格 0..N-1 菜指南子条目一卡
 * 承载，F-9263 复合卡族），逐菜子单号=requestSource(orderId+"#"+dishId) 展开臂派生
 * （processCompositeCard :340 deriveChildId(parent,true,dishId)）——RestockOrderProcessor
 * .inflight 按 orderId 汇总（:165-193 实证），同单多菜共号会让 deficit 跨菜互扣
 * （deficit=target−current−inflight :65），故逐菜独立子号。子号
 * 确定性派生=「OTC 单号→N 子单」归属映射零新表（卡面 {@link #TAG_PARENT} 自带父单号，
 * 撤卡/对账按父单号扫核心槽即得 N 子单，R14 无新可变集合）。托管/退款/对账仍锚 OTC
 * 原单号（Router/托管台账接口零变化）。</p>
 *
 * <p><b>fork 标记键面（R18 单源=本类常量）</b>：{@link #TAG_KIND}=fork 识别（玩家原生
 * 补货卡无此键——双拦只拦 fork 卡，玩家自卡零误伤）；{@link #TAG_PARENT}=OTC 父单号
 * （OTC 卡专属）；{@link #TAG_EXEC}=执行位 posLong（OTC 卡专属——心跳探针定位链语义，
 * 与退役 ForkOrderPaper fork_exec 同义）。前置侧 order_id 键=RestockOrderItem 私有常量
 * "order_id"（:36 实证无公开 setter），fork 读写收 {@link #ORDER_ID_TAG} 一点（R18：
 * 无公开 API 可代，字面量唯一出现处声明于此）。</p>
 *
 * <p><b>zone=操作台区</b>（用户裁；0.5.5 起 NBT zones.AREA 直存不占格位）：PointsetZone=
 * ShopLedger positionsOfKind(COUNTERTOP) 全量操作台 pos 集合（zone.size()≤128 上限=
 * RestockOrderProcessor process :42 与 collect :118-121 双实证，超限=process 恒 false
 * 卡死面→捕获侧闸拒绝+节流 WARN（OrderTranslator capture-zone-too-large/precookAudit
 * precook-bad-zone 两闸同型在役——A-3 复核既有面零新增）；写卡={@link ZoneStorage#set}(stack, ZoneSlot.AREA,
 * zone)（ZoneStorage.java:25-41 实证；PointsetZone 构造后直落卡 NBT）。预制卡区=厨师执照
 * 备菜区并集（本批 丙 换源——按店绑店厨师执照女仆（chef 集合枚举=按店全实体筛×执照绑店
 * ——{@link OtcFaces#findBoundChefs}，R1-fix T2）→CHEF_INFO.prepZone→MaidStorageRegistry
 * 可插容器点集；原冰箱位集只认 OTC 冰箱——「前置持续拒绝」真拒因未定谳：已证伪半边=
 * 「OTC 冰箱无 item-handler capability→tryGetAt 恒 miss」（FaceStorage REFRIGERATOR
 * 已注册进前置 MaidStorageRegistry 且 tryGetAt 按 isValid 链解析可达——0.5.5 jar javap
 * 实证，R1 [7]）；残留假设=旧区含 UPPER 半位被 isValid 排除/旧区未在册/process 成品
 * 落位腿——待真机取证定谳（复裁触发=计划书 §4 真机验收不达；备选面=冰箱+OTC radius-24
 * 拉取，登记计划书门行）；stock/gap/核销读面随区同源换并集活读 IMaidStorage.count）。
 * 性能三层降频=画区完成钩子失效+区面指纹（serialize 内容 hash 禁对象身份）+1200t 兜底
 * 重扫（窗必须严格大于审计间隔 600t 才可能命中——600t 同拍曾致命中臂恒 miss〔R1 [1]〕；
 * {@link #chefPrepZoneContainers} javadoc 全谱）。</p>
 *
 * <p><b>R3-fix 回归注记（本批 乙 改述）</b>：055h R3-fix 枚举源迁移挂
 * getBoundBoardMenuFoods（1.3.6 :573 裸 Item 翻译链）+findGuideForDish 查表回装=三跳链；
 * 本批改直读立牌 BE 模板位原始指南栈（BoardBlockEntity.getItems()——tryAddTemplate 全量
 * copy 含 CUSTOM_DATA/recipe_root 实证；OTC DataCompat 与前置 ItemData 同用 vanilla
 * CUSTOM_DATA 组件但 tryAddTemplate 读改写合并不互踩），收录判据三重=非空+带配方
 * （getRecipeRoot 非空）+OTC 营养判定（resolve(s, ORDER_GENERATION) 与 OTC 收录同源），
 * guide 原始栈（recipe_root 随卡）进 buildPrecookCard——前置解析天然通零前置侧改动
 * （用户 2026-12-07「走立牌同一条路」确认）；去重按菜粒度（guideOutputId，F-9263 对齐）。
 * 立牌绑定读面复用 OtcBoardBridge.boundBoardOf（board 桥先例零新注入面）。</p>
 *
 * <p><b>count 缺口对齐（本批施工定申报面）</b>：RestockOrderProcessor.current=count(level,containers,ingredient,target)（:61 实证；
 * containers=collect 按 zone 逐 pos MaidStorageRegistry.tryGetAt（:113-129，:122 实证），
 * Σ container.storage().count（:131-141 实证）——操作台 count 面
 * 由 OtcStorage.FaceStorage.COUNTERTOP 真数承接（原施工定⑨ count 恒 0 为旧纸方案
 * satisfiedOf 直读台槽语境的产物，B 方案「count 汇总零额外设计」前提=count 真数；
 * EXTRACT 仍关，DS I-4 禁取半边不变）。预制卡 count=绝对目标 N（R1-fix T3/[7]——前置
 * deficit=target−current−inflight 自扣存量与在途，喂缺口=双扣存量致系统性欠产；核销
 * 判据=存量达标 stock≥N）。残余风险与备选（区=冰箱+OTC radius-24 拉取）
 * 登记计划书门行，归主会话/用户复裁。</p>
 */
public final class OtcRestockCards {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcRestockCards");

    /** fork 卡识别键（双拦/退役扫描判据；玩家原生卡无此键零误伤）。 */
    public static final String TAG_KIND = "fork_card_kind";
    /** OTC 卡父单号（托管/退款/对账锚=原单号，卡面只作归属映射与撤卡扫描）。 */
    public static final String TAG_PARENT = "fork_parent_order";
    /** OTC 卡执行位 posLong（心跳探针定位链——captureExec 幂等刷新臂维护）。 */
    public static final String TAG_EXEC = "fork_exec";

    /** 卡种：OTC 捕获卡。 */
    public static final String KIND_OTC = "otc";
    /** 卡种：预制快照卡（圈末巡检产——机制 6）。 */
    public static final String KIND_PRECOOK = "precook";

    /** 前置 order_id 键（RestockOrderItem TAG_ORDER_ID 私有 :36——fork 唯一写读点）。 */
    public static final String ORDER_ID_TAG = "order_id";

    /** 前置 zone 尺寸上界（0.5.5 RestockOrderProcessor.MAX_VOLUME=128 public :33 实证直引；建卡 WARN 与预制闸共用）。 */
    public static final int MAX_ZONE_SIZE = RestockOrderProcessor.MAX_VOLUME;

    /**
     * 复合卡子条目份数键（F-9263——菜指南栈面 TAG_INT；dishId 读面=快照键优先（见下）
     * fallback guideOutputId、childId=deriveChildId(parent#dish) 展开臂派生。键面单源=
     * 本类 R18）。
     */
    public static final String TAG_SUB_COUNT = "fork_sub_count";

    /**
     * 复合卡子条目菜 id 快照键（判断书-R1 T5/[8]——捕获/展开时按原菜落快照：手持 GUI 换
     * slot 1 指南后，盘点/展开/撤卡三读面从快照取=全链不错位〔撤卡按新菜派生会取消从未
     * 入队的子单且原菜在途漏取消〕。读面单源=subDishIdOf（快照优先、guide 实读 fallback
     * =旧档过渡兼容）；写点恰 2=建/扩卡同点（照 TAG_SUB_COUNT 既有模式扩展）。
     * 键面单源=本类 R18。
     */
    public static final String TAG_SUB_DISH = "fork_sub_dish";

    private static final long WARN_INTERVAL_TICKS = 1200L;

    private OtcRestockCards() {
    }

    // ============ 判据与读面（R18 键面单源）============

    /**
     * fork 补货卡判据（SlotItemHandlerGuardMixin 双拦/各退役扫描唯一入口——玩家原生卡
     * （无 fork 标记键）恒 false 零误伤；null/空栈=false）。读面=ItemData.peek（只读，
     * 禁 get 落写链）。
     */
    public static boolean isForkCard(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem() instanceof RestockOrderItem
                && ItemData.peek(stack).contains(TAG_KIND);
    }

    /** 卡面 kind 读（非 fork 卡/未知值=null）。 */
    @Nullable
    public static String kindOf(@Nullable ItemStack stack) {
        if (!isForkCard(stack)) {
            return null;
        }
        String kind = ItemData.peek(stack).getString(TAG_KIND);
        return KIND_OTC.equals(kind) || KIND_PRECOOK.equals(kind) ? kind : null;
    }

    /** 卡面父单号读（OTC 卡=非空串；预制卡/非卡=空串）。 */
    public static String parentOf(ItemStack stack) {
        return ItemData.peek(stack).getString(TAG_PARENT);
    }

    /** 卡面子单 UUID 读（缺键=null——撤卡 cancel/心跳探针面）。 */
    @Nullable
    public static UUID childIdOf(ItemStack stack) {
        CompoundTag tag = ItemData.peek(stack);
        return tag.hasUUID(ORDER_ID_TAG) ? tag.getUUID(ORDER_ID_TAG) : null;
    }

    /** 卡面执行位在否（OTC 卡幂等刷新臂判据）。 */
    public static boolean hasExec(ItemStack stack) {
        return ItemData.peek(stack).contains(TAG_EXEC, CompoundTag.TAG_LONG);
    }

    public static long execOf(ItemStack stack) {
        return ItemData.peek(stack).getLong(TAG_EXEC);
    }

    /** 子单号确定性派生（单菜=原单号直派生；多菜=单号+"#"+菜 id——见类注）。 */
    public static UUID deriveChildId(String parentOrderId, boolean multiDish, @Nullable String dishId) {
        return multiDish
                ? OrderPaperPort.requestSource(parentOrderId + "#" + dishId)
                : OrderPaperPort.requestSource(parentOrderId);
    }

    // ============ 复合卡族（F-9263 真机清偿批步骤 5b——一单一卡解核心槽容量墙）============

    /** 复合卡子条目（构造对齐用——guide 调用方已拷贝或由本类拷贝；count=纸面 foods 份数；
     * dishId=原菜 id 快照〔判断书-R1 T5/[8]——构造方=OrderTranslator missing 差集臂，dishId
     * 即枚举键零额外解析〕）。 */
    record SubEntry(ItemStack guide, int count, String dishId) {
    }

    /**
     * 复合卡判据（F-9263——KIND_OTC fork 卡且卡内 inventory Size&gt;1：格 0..N-1=菜指南子条目
     * （0.5.5 布局 [guide...]，zone=NBT 不占格位）；结构判据零新键——单菜单卡 Size=1 走
     * vanilla process 路径零改）。RestockOrderItem.getInventory
     * 反序列化按 Size 重设槽数（NeoForge ItemStackHandler contains("Size",TAG_INT)→setSize
     * 字节码实证 21.1.251）。
     */
    public static boolean isCompositeCard(@Nullable ItemStack stack) {
        return KIND_OTC.equals(kindOf(stack))
                && RestockOrderItem.getInventory(stack).getSlots() > 1;
    }

    /** 复合卡子条目菜 id 列表（covered 盘点/撤卡 cancel——subDishIdOf 快照优先单源读〔判断书-R1 T5/[8]〕；格 0..N-1 逐格，空格/读不出=跳过）。 */
    public static List<String> compositeDishesOf(ItemStack card) {
        List<String> dishes = new ArrayList<>();
        var inventory = RestockOrderItem.getInventory(card);
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack guide = inventory.getStackInSlot(i);
            String dishId = subDishIdOf(guide);
            if (dishId != null) {
                dishes.add(dishId);
            }
        }
        return dishes;
    }

    /**
     * OTC 复合捕获卡构造（F-9263——一单一卡：zone=操作台区 NBT 直存+格 0..N-1=菜指南子条目
     * 〔每指南栈挂 {@link #TAG_SUB_COUNT} TAG_INT 份数〕；例 9 菜=9 格→核心 12 槽=12
     * 并发单。卡级 order_id 不设（子单号=逐菜派生、撤卡 cancel 走复合分支逐子条目；
     * childIdOf(复合卡)=null=约定面）；TAG_PARENT/TAG_EXEC 照常（撤卡/心跳定位锚）。
     * 空子条目集=null（调用方 missing 空集不建卡）。
     *
     * <p>实现注：复合卡固定分配 1+N 槽（格 0..N-1=子条目，尾槽 N 恒空）。多留的空尾槽让
     * 「槽数&gt;1」本身就能识别复合卡（单子条目复合卡也有 2 槽），并防住缺 order_id 的卡被
     * 误当普通卡走进原版处理路径；空尾槽在三处读面按静默跳过处理——盘点 compositeDishesOf/
     * 展开 processCompositeCard/撤卡 withdrawCardsForParent〔0.5.5-W4〕。</p>
     */
    @Nullable
    public static ItemStack buildCompositeOtcCard(String parentOrderId, long execPosLong,
            List<Long> countertopPosLongs, List<SubEntry> subs) {
        if (subs.isEmpty()) {
            return null;
        }
        ItemStack stack = new ItemStack(ModItems.RESTOCK_ORDER.get());
        ItemStackHandler inventory = new ItemStackHandler(1 + subs.size());
        PointsetZone zone = new PointsetZone();
        for (Long posLong : countertopPosLongs) {
            zone.add(BlockPos.of(posLong));
        }
        for (int i = 0; i < subs.size(); i++) {
            SubEntry sub = subs.get(i);
            ItemStack guide = sub.guide().copy();
            CompoundTag guideTag = ItemData.get(guide);
            guideTag.putInt(TAG_SUB_COUNT, sub.count());
            // 判断书-R1 T5/[8] 快照——原菜 id 落子格（手持换指南后读面不错位）
            guideTag.putString(TAG_SUB_DISH, sub.dishId());
            ItemData.save(guide, guideTag);
            inventory.setStackInSlot(RestockOrderItem.SLOT_RECIPE + i, guide);
        }
        RestockOrderItem.setInventory(stack, inventory);
        ZoneStorage.set(stack, ZoneSlot.AREA, zone);
        CompoundTag tag = ItemData.get(stack);
        tag.putString(TAG_KIND, KIND_OTC);
        tag.putString(TAG_PARENT, parentOrderId);
        tag.putLong(TAG_EXEC, execPosLong);
        ItemData.save(stack, tag);
        return stack;
    }

    /**
     * 复合卡扩展（重投臂/复捕路径——已捕获父单缺菜追加子条目：读现 handler→append 指南+
     * 份数→Size 重设写回→setChanged。F-9263 一单一卡不变式=撤卡摘一张；非复合卡=false
     * （调用方 covered 差集臂分流）。
     */
    public static boolean extendCompositeCard(RestaurantCoreBlockEntity core, ItemStack card,
            List<SubEntry> subs) {
        if (subs.isEmpty() || !isCompositeCard(card)) {
            return false;
        }
        ItemStackHandler inventory = RestockOrderItem.getInventory(card);
        int base = inventory.getSlots();
        ItemStackHandler extended = new ItemStackHandler(base + subs.size());
        for (int i = 0; i < base; i++) {
            extended.setStackInSlot(i, inventory.getStackInSlot(i));
        }
        for (int i = 0; i < subs.size(); i++) {
            SubEntry sub = subs.get(i);
            ItemStack guide = sub.guide().copy();
            CompoundTag guideTag = ItemData.get(guide);
            guideTag.putInt(TAG_SUB_COUNT, sub.count());
            // 判断书-R1 T5/[8] 快照——同建卡点（写点恰 2 钉面）
            guideTag.putString(TAG_SUB_DISH, sub.dishId());
            ItemData.save(guide, guideTag);
            extended.setStackInSlot(base + i, guide);
        }
        RestockOrderItem.setInventory(card, extended);
        core.setChanged();
        return true;
    }

    /**
     * 复合卡展开处理（F-9263——RestockOrderProcessorMixin HEAD detour 调入；临时卡递归）:
     * 逐子条目构造 Size=1 临时卡（zone=NBT 直存、格 0=该菜指南、count=子条目份数、
     * order_id=childId={@link #deriveChildId}(parent,true,dish) 派生不变）→INSTANCE.process
     * 原版路径（deficit/inflight/batch≤64/containers 缓存语义零复制——临时卡无 fork 标记=
     * 非复合=无递归；request.source=childId 与旧逐菜卡同键=inflight 匹配面不变）。错误
     * 必须响三臂（判断书-R1 T6/[10] 同函数错误响应一致化）：①zone 缺/坏=整卡本拍早退
     * +节流 WARN；②份数键缺/
     * 非 TAG_INT=跳过+节流 WARN；③菜 id 读不出（快照缺+指南失配方）=跳过+节流 WARN。
     * count≤0 保持静默=vanilla 惰性语义对齐（非错误）。dishId 读=subDishIdOf 快照优先
     * （判断书-R1 T5/[8]）。返回=任一子条目产请求（vanilla process 返回值语义）。
     */
    public static boolean processCompositeCard(ServerLevel level, RestaurantKey restaurant,
            ItemStack card) {
        String parent = parentOf(card);
        long anchor = hasExec(card) ? execOf(card) : 0L;
        var inventory = RestockOrderItem.getInventory(card);
        AbstractZone zone = RestockOrderItem.getZone(card);
        if (zone == null) {
            // 判断书-R1 T6/[10] 错误必须响（zone 被清/缺=整卡每 240t 空转零 WARN——早退
            // 省掉已知必 false 的逐子条目空转；anchor=execOf 或 0L 哨兵与份数键臂同构）
            warnThrottled(level, anchor, "composite-zone-missing",
                    "复合卡 zone 缺/坏（NBT 被清/坏档？），整卡本拍不产请求：parent={}", parent);
            return false;
        }
        boolean any = false;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack guide = inventory.getStackInSlot(i);
            if (!(guide.getItem() instanceof CookingGuideItem)) {
                continue;
            }
            CompoundTag guideTag = ItemData.peek(guide);
            if (!guideTag.contains(TAG_SUB_COUNT, CompoundTag.TAG_INT)) {
                warnThrottled(level, anchor, "composite-sub-no-count",
                        "复合卡子条目份数键缺/错型（需 TAG_INT——手持 GUI 换指南面/坏档），本子条目本拍跳过：parent={} slot={}",
                        parent, i);
                continue;
            }
            int count = guideTag.getInt(TAG_SUB_COUNT);
            String dishId = subDishIdOf(guide);
            if (dishId == null) {
                // 判断书-R1 T6/[10] 错误必须响（指南失配方静默跳过=与份数键臂不对称——一致化）
                warnThrottled(level, anchor, "composite-sub-no-dish",
                        "复合卡子条目菜 id 读不出（指南失配方/快照缺），本子条目本拍跳过：parent={} slot={}",
                        parent, i);
                continue;
            }
            if (count <= 0) {
                continue;
            }
            ItemStack temp = buildSubCard(zone, guide, count,
                    deriveChildId(parent, true, dishId));
            if (temp == null) {
                continue;
            }
            if (RestockOrderProcessor.INSTANCE.process(level, restaurant, temp)) {
                any = true;
            }
        }
        return any;
    }

    /** 展开临时卡构造（processCompositeCard 内用——Size=1 [guide]+zone=NBT 直存+count+order_id；无 fork 标记=INSTANCE.process vanilla 路径零递归；纯临时对象不入任何容器）。 */
    @Nullable
    private static ItemStack buildSubCard(@Nullable AbstractZone zone, ItemStack guide,
            int count, UUID childId) {
        ItemStack stack = new ItemStack(ModItems.RESTOCK_ORDER.get());
        ItemStackHandler inventory = new ItemStackHandler(1);
        inventory.setStackInSlot(RestockOrderItem.SLOT_RECIPE, guide.copy());
        RestockOrderItem.setInventory(stack, inventory);
        if (zone != null) {
            ZoneStorage.set(stack, ZoneSlot.AREA, zone);
        }
        RestockOrderItem.setCount(stack, count);
        CompoundTag tag = ItemData.get(stack);
        tag.putUUID(ORDER_ID_TAG, childId);
        ItemData.save(stack, tag);
        return stack;
    }

    // ============ 卡构造 ============

    /**
     * OTC 捕获卡构造：zone=操作台区 NBT（ledger 全量 COUNTERTOP pos）+格 0=指南（立牌桥
     * 查表所得 CookingGuideItem 栈）+count=份数+order_id=子单号。null=指南面非法
     * （调用方 captureExec 拒绝臂）。
     */
    @Nullable
    public static ItemStack buildOtcCard(UUID childId, String parentOrderId, long execPosLong,
                                         ItemStack guide, List<Long> countertopPosLongs, int count) {
        return buildCard(KIND_OTC, childId, parentOrderId, execPosLong, guide, countertopPosLongs, count);
    }

    /** 预制快照卡构造（圈末巡检产单；无父单号/执行位——对账排除面识别互补；区实参=
     * 厨师备菜区并集 posLongs〔本批 丙 换源——原冰箱位集〕）。 */
    @Nullable
    public static ItemStack buildPrecookCard(UUID childId, ItemStack guide,
                                             List<Long> prepPosLongs, int count) {
        return buildCard(KIND_PRECOOK, childId, null, null, guide, prepPosLongs, count);
    }

    @Nullable
    private static ItemStack buildCard(String kind, UUID childId, @Nullable String parentOrderId,
                                       @Nullable Long execPosLong, ItemStack guide,
                                       List<Long> zonePosLongs, int count) {
        if (!(guide.getItem() instanceof CookingGuideItem) || CookingGuideItem.getRecipeRoot(guide).isEmpty()) {
            // 错误必须响（调用方各节流拒绝臂；此处防御臂再响一声）
            LOGGER.warn("[mrb] 补货卡构造拒绝（格 0 非带配方烹饪指南）");
            return null;
        }
        ItemStack stack = new ItemStack(ModItems.RESTOCK_ORDER.get());
        ItemStackHandler inventory = new ItemStackHandler(1);
        PointsetZone zone = new PointsetZone();
        for (Long posLong : zonePosLongs) {
            zone.add(BlockPos.of(posLong));
        }
        inventory.setStackInSlot(RestockOrderItem.SLOT_RECIPE, guide.copy());
        RestockOrderItem.setInventory(stack, inventory);
        ZoneStorage.set(stack, ZoneSlot.AREA, zone);
        RestockOrderItem.setCount(stack, count);
        CompoundTag tag = ItemData.get(stack);
        tag.putUUID(ORDER_ID_TAG, childId);
        tag.putString(TAG_KIND, kind);
        if (parentOrderId != null) {
            tag.putString(TAG_PARENT, parentOrderId);
        }
        if (execPosLong != null) {
            tag.putLong(TAG_EXEC, execPosLong);
        }
        ItemData.save(stack, tag);
        return stack;
    }

    /**
     * 指南成品菜 id 读（立牌桥查表判据——recipe_root ingredient 首样品注册键；无配方/空
     * ingredient=null）。RestockOrderItem.getTarget 同构面（:109-127 实证）但 target 只回
     * 栈，此处直接判 id 免建栈。
     */
    @Nullable
    public static String guideOutputId(ItemStack guide) {
        Ingredient ingredient = CookingGuideItem.getRecipeIngredient(guide);
        ItemStack[] items = ingredient == null ? new ItemStack[0] : ingredient.getItems();
        return items.length > 0 ? BuiltInRegistries.ITEM.getKey(items[0].getItem()).toString() : null;
    }

    /**
     * 子条目菜 id 读单源（判断书-R1 T5/[8]——盘点/展开/撤卡三读面共用，R18 禁三点复制
     * 读法）：TAG_SUB_DISH 快照优先（捕获时按原菜落）；快照缺=guide 实读 fallback
     * （guideOutputId——现状行为过渡兼容）。
     * shortcut: 旧档复合卡无快照键仍从当前指南反推=现状局限, 旧档自然消化（无存档接续）后删 fallback
     */
    @Nullable
    private static String subDishIdOf(ItemStack guide) {
        if (guide.isEmpty()) {
            return null;
        }
        CompoundTag guideTag = ItemData.peek(guide);
        String snapshot = guideTag.contains(TAG_SUB_DISH, CompoundTag.TAG_STRING)
                ? guideTag.getString(TAG_SUB_DISH) : "";
        return snapshot.isEmpty() ? guideOutputId(guide) : snapshot;
    }

    /**
     * 卡面成品菜 id 读（预制盘点/日志自证——格 0 指南成品判据；读不出=null）。读面走
     * {@link RestockOrderItem#getInventory} 重建 handler（上游公开 API，无直写面）。
     */
    @Nullable
    public static String cardTargetId(ItemStack card) {
        ItemStack guide = RestockOrderItem.getInventory(card).getStackInSlot(RestockOrderItem.SLOT_RECIPE);
        return guide.isEmpty() ? null : guideOutputId(guide);
    }

    // ============ 核心槽入卡/撤卡（ForkOrderProcessor.insertPaper 让位语义等价承载）============

    /**
     * 补货卡入核心空槽。垫底语义 OTC 先行（机制 6 用户裁「预制饿死=设计意图」）：OTC 卡
     * 无空槽时让位一张 <b>fork 预制卡</b> 原位替换（预制=可再生态，下圈巡检自动补产）；
     * 玩家原生卡（无 fork 标记）不可剥夺。无空槽可入=节流 WARN 后卡对象本圈丢弃（非滞
     * 留——OTC=纸在下圈重投、预制=立牌菜单在下圈重建自愈〔R3-fix 换源〕，055h R1-fix/F-9383-2.3 文案
     * 属实化）。
     */
    static boolean insertCard(ServerLevel level, RestaurantCoreBlockEntity core, ItemStack card) {
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            if (inventory.getStackInSlot(i).isEmpty()) {
                inventory.setStackInSlot(i, card); // onContentsChanged→core.setChanged（前置匿名 handler）
                LOGGER.info("[mrb] 补货卡入核心槽 {}（kind={}）：子单={} parent={}", i,
                        kindOf(card), childIdOf(card), parentOf(card));
                return true;
            }
        }
        if (KIND_OTC.equals(kindOf(card))) {
            for (int i = 0; i < inventory.getSlots(); i++) {
                ItemStack current = inventory.getStackInSlot(i);
                if (KIND_PRECOOK.equals(kindOf(current))) {
                    // T2/[9]+F-9211：被顶卡在途真取消（cancelBoth 重设计后生效——旧在途不再必然跑完）
                    UUID displaced = childIdOf(current);
                    if (displaced != null) {
                        cancelBoth(level, core, displaced);
                    }
                    inventory.setStackInSlot(i, card); // 原位替换（onContentsChanged→core.setChanged）
                    LOGGER.info("[mrb] OTC 捕获卡让位预制卡入核心槽 {}：parent={} 让位子单={}",
                            i, parentOf(card), childIdOf(current));
                    return true;
                }
            }
        }
        warnThrottled(level, core.getBlockPos().asLong(), "card-slot-full",
                "核心槽满补货卡未入核（卡对象本圈丢弃非滞留；OTC=纸在下圈重投、预制=立牌菜单在下圈重建自愈〔R3-fix 换源〕）：parent={}", parentOf(card));
        return false;
    }

    /**
     * 撤 OTC 父单号名下全部 fork 卡（撤纸锚单源=OrderTranslator.withdrawForMachine 调入）：
     * 逐卡摘除+逐卡子单号双 Bus cancel 在途（幂等：卡不在=零动作）。返回摘除数。
     */
    static int withdrawCardsForParent(ServerLevel level, RestaurantCoreBlockEntity core, String parentOrderId) {
        int removed = 0;
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack card = inventory.getStackInSlot(i);
            if (!KIND_OTC.equals(kindOf(card)) || !parentOrderId.equals(parentOf(card))) {
                continue;
            }
            inventory.setStackInSlot(i, ItemStack.EMPTY);
            removed++;
            if (isCompositeCard(card)) {
                // F-9263 复合卡：逐子条目 cancel（卡级 order_id 不设——子单号=逐菜派生；
                // 一单一卡不变式=父单撤卡摘复合卡一张）
                int subs = 0;
                var cardInventory = RestockOrderItem.getInventory(card);
                for (int s = 0; s < cardInventory.getSlots(); s++) {
                    ItemStack guide = cardInventory.getStackInSlot(s);
                    if (guide.isEmpty()) {
                        // 0.5.5-W4：空子格静默跳过（buildCompositeOtcCard 1+N 槽尾槽空载=结构
                        // 常态非数据损失；三读面同形 R26——盘点 compositeDishesOf/展开
                        // processCompositeCard 对空格皆静默，唯撤卡面原样报警=alpha 真机
                        // 4 单 slot=2「在途可能漏取消」假警根因，空格无子单可取消）
                        continue;
                    }
                    String dishId = subDishIdOf(guide);
                    if (dishId == null) {
                        // 判断书-R1 T5/[8] 残余可见性（快照缺+指南失配方=真数据损失——响非静默；
                        // 0.5.5-W4 起本臂只对非空不可读响=已处置记录语义，空格假警臂上移消除）
                        warnThrottled(level, core.getBlockPos().asLong(), "withdraw-sub-no-dish",
                                "复合卡子条目 dishId 不可读，该子单在途可能漏取消：parent={} slot={}",
                                parentOrderId, s);
                        continue;
                    }
                    cancelBoth(level, core, deriveChildId(parentOrderId, true, dishId));
                    subs++;
                }
                if (subs > 0) {
                    LOGGER.info("[mrb] 复合卡撤除逐子条目取消：parent={} subs={}", parentOrderId, subs);
                }
            } else {
                UUID childId = childIdOf(card);
                if (childId != null) {
                    cancelBoth(level, core, childId);
                }
            }
        }
        if (removed > 0) {
            core.setChanged();
        }
        return removed;
    }

    /** 预制卡核销（圈末巡检履约完成臂——摘卡+cancel 在途）。 */
    static void retirePrecookCard(ServerLevel level, RestaurantCoreBlockEntity core, int slot, ItemStack card) {
        core.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
        core.setChanged();
        UUID childId = childIdOf(card);
        if (childId != null) {
            cancelBoth(level, core, childId);
        }
        LOGGER.info("[mrb] 预制卡履约核销（缺口归零）：子单={} dish={}",
                childId, safeTargetId(card));
    }

    /**
     * 在卡预制卡在途请求数读（055h R1-fix/F-9383-2.1 滞留观测——只读池零写入零状态，
     * 仿 cancelBoth 收集半边同构扫 cooking+serving 两池按 request.source 计数；框架
     * inflight() 私有不可达、cancelBoth 只收集不复数——最小读面零新字段）。返 0=该卡
     * 前置零在途（配合库存未达标=前置持续拒绝或交付间隙）。source=null/店关窗 null=0
     * （防御臂照 cancelBoth 口径；childId 读不出的病态卡经此臂可见）。
     */
    private static int precookInflight(ServerLevel level, RestaurantCoreBlockEntity core,
                                       @Nullable UUID source) {
        if (source == null) {
            return 0;
        }
        RestaurantKey restaurant = core.getRestaurant();
        if (restaurant == null) {
            return 0;
        }
        UUID restaurantUuid = restaurant.uuid();
        int total = 0;
        // 池获取行用 var 形态——与 cancelBoth 的显式类型行保持不同文（钉CARD-核销双 cancel
        // 行锚 count==1 指 cancelBoth 单源，055h R1-fix helper 落码同族排查补钉）
        var cookingPool = CookingRequestBus.getInstance(level).pool(restaurantUuid);
        if (cookingPool != null) {
            for (RequestPool<CookingRequest>.Entry entry : cookingPool.getEntries()) {
                if (source.equals(entry.getRequest().source)) {
                    total++;
                }
            }
        }
        var servingPool = ServingRequestBus.getInstance(level).pool(restaurantUuid);
        if (servingPool != null) {
            for (RequestPool<ServingRequest>.Entry entry : servingPool.getEntries()) {
                if (source.equals(entry.getRequest().source)) {
                    total++;
                }
            }
        }
        return total;
    }

    /**
     * 双 Bus cancel（F-9211 重设计：前置池键=request.id〔randomUUID，0.5.3 CookingRequest
     * :15〕而本方法入参 source=childId——旧直调 cancel 按 source 匹配 RequestPool.remove
     * 的 Entry.id 恒 miss=withdraw/retire/让位三腿取消系统性空转。现按 source 扫池收集
     * 真实池键再逐 id 取消（前置 CancelRestaurantOrderMessage 按 Entry.id=公开原生 id
     * 通道同型；RestockOrderProcessor.inflight 按 request.source 扫池先例）。restaurant
     * 键取核心店；店关窗 null=跳过 cancel 只摘卡——F-8299「restaurant==null 仅闸 cancel
     * 腿」同族口径不变。先收集后取消=getEntries 活列表迭代中 remove 防 CME。
     */
    private static void cancelBoth(ServerLevel level, RestaurantCoreBlockEntity core, UUID source) {
        RestaurantKey restaurant = core.getRestaurant();
        if (restaurant == null) {
            return;
        }
        UUID restaurantUuid = restaurant.uuid();
        List<UUID> cookingIds = new ArrayList<>();
        RequestPool<CookingRequest> cooking = CookingRequestBus.getInstance(level).pool(restaurantUuid);
        if (cooking != null) {
            for (RequestPool<CookingRequest>.Entry entry : cooking.getEntries()) {
                if (source.equals(entry.getRequest().source)) {
                    cookingIds.add(entry.getId());
                }
            }
        }
        List<UUID> servingIds = new ArrayList<>();
        RequestPool<ServingRequest> serving = ServingRequestBus.getInstance(level).pool(restaurantUuid);
        if (serving != null) {
            for (RequestPool<ServingRequest>.Entry entry : serving.getEntries()) {
                if (source.equals(entry.getRequest().source)) {
                    servingIds.add(entry.getId());
                }
            }
        }
        for (UUID id : cookingIds) {
            CookingRequestBus.getInstance(level).cancel(restaurantUuid, id);
        }
        for (UUID id : servingIds) {
            ServingRequestBus.getInstance(level).cancel(restaurantUuid, id);
        }
        // 取消命中数 INFO 留痕（旧恒 no-op 不可观测——生效后取消是行为变更，须可对账）
        if (!cookingIds.isEmpty() || !servingIds.isEmpty()) {
            LOGGER.info("[mrb] 在途请求取消：source={} cooking={} serving={}",
                    source, cookingIds.size(), servingIds.size());
        }
    }

    // ============ 厨师备菜区并集（丙 区域源——缓存+指纹+1200t 三层降频）============

    /** 备菜区并集容器项（posLong+已解析 MaidStorage 项——①盘点活读与②产卡区共用一份解析，避免逐 dish 重复 tryGetAt）。 */
    private record UnionContainer(long posLong, IMaidStorage storage) {
    }

    /** 备菜区并集缓存条目（区面指纹+并集+建时刻；跨存档 gameTime 倒退由读面 now>=builtAt 守卫自愈）。 */
    private record PrepZoneCache(int faceHash, List<UnionContainer> containers, long builtAt) {
    }

    /**
     * 备菜区并集缓存（店键→上次并集——丙 层②指纹对比载体；R14 静态可变字段=RuntimeState
     * 类注豁免清单在案登记〔暂态派生缓存非跨存档状态，丢失=一次全扫重建〕；失效写口=
     * {@link #invalidateChefPrepZoneCache}（画区完成钩子单点调入），读口=
     * {@link #chefPrepZoneContainers}）。 */
    private static final Map<String, PrepZoneCache> PREP_ZONE_CACHE = new HashMap<>();

    /** 备菜区并集低频兜底重建窗（丙 层③——1200t=2×巡检圈；区内容器增减不改区面指纹，靠本窗兜底重扫。窗必须严格大于审计间隔 600t 才可能命中：600t 同拍曾致命中臂恒 miss（R1 [1]——命中判据严格 <）；容器增减兜底感知延迟 ≤1200t=旧 600t 设计意图的放宽（性能换新鲜度的明示取舍）。 */
    private static final long PREP_ZONE_RESCAN_TICKS = 1200L;

    /**
     * 备菜区并集缓存失效（丙 层①事件驱动——ZoneSelectionSlotForceMixin 画区完成 TAIL 单点
     * 调入，厨师执照画区（WORK/STORAGE/PREP 任一段）后下一巡检圈即按新区重建；全局清=画区
     * 罕见事件，代价=各店一次全扫，方向性无害）。 */
    public static void invalidateChefPrepZoneCache() {
        PREP_ZONE_CACHE.clear();
    }

    /**
     * 厨师执照备菜区可插容器并集（丙 区域源——按店找绑店厨师执照女仆
     * （{@link OtcFaces#findBoundChefs}——R1-fix T2 换源=本维全实体枚举×执照绑店筛，
     * 位置无关）→逐只 CHEF_INFO.prepZone（ChefScheduler.getPrepZone
     * 0.5.5 :48-56 实证——执照空=null）→区内 MaidStorageRegistry.tryGetAt 命中位去重合集
     * （通用判定与前置 RestockOrderProcessor.collect :113-129 同源——容器点位直写卡区，
     * 128 闸自然满足=槽 1 决策 b）。性能三层：①画区完成钩子失效
     * （{@link #invalidateChefPrepZoneCache}）；②区面指纹=chefs uuid 全集+逐 chef
     * AbstractZone.REGISTRY.serialize(prepZone).hashCode()（序列化内容 hash——禁对象身份，
     * 摘戴执照替换 CHEF_INFO 对象不误判=计划书风险区条款；指纹含 chef 全集=厨师增减/换执照
     * 绑店即变）一致且 1200t 窗内=复用缓存零容器扫描；③1200t 兜底重扫（容器增减不改区面
     * 指纹的兜底层；窗=2×巡检圈，必须严格大于审计间隔 600t 才可能命中——600t 同拍曾致
     * 命中臂恒 miss〔R1 [1]〕）。修后收益边界（如实申报）：命中圈省容器扫描段
     * （scanChefPrepZoneContainers+区遍历+去重表+预算内 tryGetAt），实体枚举+指纹计算
     * 仍每圈跑（指纹输入=chefs 集合+区面 serialize，必须先枚举实体才能算指纹）。 */
    private static List<UnionContainer> chefPrepZoneContainers(ServerLevel level,
            RestaurantCoreBlockEntity core, OrderMachineBlockEntity machine) {
        String shopKey = RuntimeState.shopKey(level.dimension().location().toString(),
                machine.getBlockPos().asLong());
        List<EntityMaid> chefs = OtcFaces.findBoundChefs(level, core);
        int face = 0;
        for (EntityMaid chef : chefs) {
            face = face * 31 + chef.getUUID().hashCode();
            AbstractZone prep = ChefScheduler.getPrepZone(chef);
            face = face * 31 + (prep == null ? 0 : AbstractZone.REGISTRY.serialize(prep).hashCode());
        }
        long now = level.getGameTime();
        PrepZoneCache cached = PREP_ZONE_CACHE.get(shopKey);
        if (cached != null && cached.faceHash() == face && now >= cached.builtAt()
                && now - cached.builtAt < PREP_ZONE_RESCAN_TICKS) {
            return cached.containers();
        }
        List<UnionContainer> containers = scanChefPrepZoneContainers(level, chefs);
        PREP_ZONE_CACHE.put(shopKey, new PrepZoneCache(face, containers, now));
        return containers;
    }

    /**
     * 逐厨师备菜区扫描（超预算区=节流 WARN+该厨师跳过——OtcFaces zone-oversize 同款知情
     * 降级；pos 去重=LinkedHashMap 保首见稳定序）。错误必须响面=超预算 WARN；执照在而
     * PREP 行未画=null=设计内常态静默（ChefLicenseBauble.onPutOn 三段可空，无区女仆无
     * 备菜区可扫）。 */
    private static List<UnionContainer> scanChefPrepZoneContainers(ServerLevel level,
            List<EntityMaid> chefs) {
        LinkedHashMap<Long, UnionContainer> seen = new LinkedHashMap<>();
        for (EntityMaid chef : chefs) {
            AbstractZone prep = ChefScheduler.getPrepZone(chef);
            if (prep == null) {
                continue;
            }
            if (prep.size() > OtcFaces.WAITER_ZONE_SCAN_BUDGET) {
                // 0L 哨兵=F-9305 家族先例（同 Forge 侧收口——原键嵌厨师实时坐标=每走一格
                // 新键，throttleAt 无逐键淘汰面无界增长；maid UUID+prep.size() 已进下方
                // detail 不丢定位信息；R1fix 2026-12-09 跨线同步）
                warnThrottled(level, 0L, "prep-zone-oversize",
                        "厨师执照备菜区体积 {} 超扫描预算 {}——该厨师备菜区本圈跳过（知情降级，缩小区或分帧扫描批升级）：maid={}",
                        prep.size(), OtcFaces.WAITER_ZONE_SCAN_BUDGET, chef.getUUID());
                continue;
            }
            for (BlockPos pos : prep) {
                IMaidStorage storage = MaidStorageRegistry.tryGetAt(level, pos);
                if (storage != null) {
                    seen.putIfAbsent(pos.asLong(), new UnionContainer(pos.asLong(), storage));
                }
            }
        }
        return List.copyOf(seen.values());
    }

    /**
     * 并集容器内成品活读（丙 stock/gap/核销同源读面——IMaidStorage.count 与前置
     * RestockOrderProcessor.count :131-141 同原语；ingredient=指南自身 recipe ingredient
     * 〔guideOutputId 判据同链——dishId 非空⇒ingredient 非空〕，与前置 process 读数零口径
     * 分叉；纯读面零 EXTRACT=DS I-4 禁取半边不变）。 */
    private static int countDishStock(ServerLevel level, List<UnionContainer> containers,
            @Nullable Ingredient ingredient) {
        if (ingredient == null || containers.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (UnionContainer container : containers) {
            total += container.storage().count(level, BlockPos.of(container.posLong()), ingredient);
        }
        return total;
    }

    /**
     * 卡内区 vs 当前并集内容比对（槽 1 决策 c——区实现形态无关（iterate→posLong 集合比较），
     * 序列化内容级非对象身份；卡区 null=旧档/坏档=不一致（撤旧产新自愈）。 */
    private static boolean cardZoneMatches(ItemStack card, List<UnionContainer> containers) {
        AbstractZone cardZone = RestockOrderItem.getZone(card);
        if (cardZone == null) {
            return false;
        }
        Set<Long> cardPos = new HashSet<>();
        for (BlockPos pos : cardZone) {
            cardPos.add(pos.asLong());
        }
        if (cardPos.size() != containers.size()) {
            return false;
        }
        for (UnionContainer container : containers) {
            if (!cardPos.contains(container.posLong())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 备菜区变更撤旧卡（槽 1 决策 c 自动跟随——撤旧产新同圈：hasLivePrecookCard 不置位=
     * ②按当前并集立即补产；cancel 在途真取消 F-9211 同 retire 口径；INFO 文案与履约核销
     * 分句（R26——「履约核销」文案对区变更撤卡恒不兑现=R21，故独立行）。 */
    private static void withdrawPrecookCardForZoneChange(ServerLevel level,
            RestaurantCoreBlockEntity core, int slot, ItemStack card) {
        core.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
        core.setChanged();
        UUID childId = childIdOf(card);
        if (childId != null) {
            cancelBoth(level, core, childId);
        }
        LOGGER.info("[mrb] 预制卡备菜区变更撤旧卡（区跟随拍板：撤旧产新，本圈按当前并集补产）：子单={} dish={}",
                childId, safeTargetId(card));
    }

    // ============ 圈末巡检（机制 6；LedgerReconciler.finishCircle 接缝调入——四职单点纪律）============

    /**
     * 预制补货圈末巡检（退役前 ForkOrderProcessor.precookAudit 补货卡等价承载；V5.0
     * 备菜阈值批 D-新⑤⑦ 改版=全局阈值+核心级单卡互斥，取代机制 6「每菜并发度 1」。
     * R3-fix 枚举源迁移（2026-12-07 乙改述=直读立牌 BE 模板位原始指南栈，见下段随源
     * 改述与本批类注 R3-fix 回归注记；本段=历史沿革）：产单可做菜全集改挂 OTC 绑定立牌
     * 菜单（getBoundBoardMenuFoods
     * 1.3.6 :573 public static 合流至 getMenuFoodsForBoardPos :644 立牌驱动，FoodList
     * 翻译已在收录点生效=指南栈以成品菜 Item 形态入表——复用既有 API 禁新写枚举；
     * 语义=立牌摆了哪些菜的带配方指南就备哪些菜，立牌没摆的不备；PrecookTargets
     * 附件退役出枚举面，本体与注册保留零 API 变更））：①在卡盘点（判据钉①「核心已有
     * 任意预制卡」判定面=kindOf==KIND_PRECOOK 键面单源〔TAG_KIND 写入点唯一=buildCard，
     * 玩家原生卡无键零误伤，参照源 0.5.5/1.3.6 零命中 fork 键——实证见批简报〕；履约
     * 完成=存量达全局阈值 stock≥N 或卡面目标达成 stock≥卡面 count〔055h R1-fix/F-9382
     * ——阈值上调后旧卡随自身履约退役、下圈按新阈值重建；「卡面 count=绝对目标」用户
     * 裁决语义不变，卡面值=该卡正在追赶的目标〕→核销摘卡+cancel——T2/F-9211：在途期间
     * 卡留存核心槽，前置 deficit≤0 不追加=零过度产；阈值关 N≤0=全核销（上移到卡形判读
     * 后，含坏卡——F-9383-2.2）；坏卡观测待清理且占槽堵产单；滞留卡（存活未达标且零
     * 在途）=节流 WARN 观测〔F-9383-2.1——前置静默拒绝全程可见，裁定观测不退役：retire
     * 后下圈同菜重建占回互斥槽=纯 churn〕）；②缺口产单（快照卡：区=厨师执照备菜区并集
     * （同下段随源改述②——冰箱位集已退役）；
     * SCHED_AUTO_PRE_COOKING 闸保持+全局备菜阈值 N>0 双闸+核心无任意预制卡闸；按
     * 立牌菜单全集枚举序找第一个「库存&lt;N」且有带配方指南的菜产一张（数量=绝对目标 N
     * ——用户 2026-12-06 裁决口径，缺口由前置 deficit 自扣搬运，详见产卡点注释；每圈
     * 至多一张——D-新⑦ 硬约束「核心内同时最多一张预制卡」；枚举序=立牌板格收录序=玩家
     * 摆板可见确定性序——F-9387 判据随源迁移）；区空集/超上限=节流 WARN〔R1[8]，
     * captureExec 同型闸〕；立牌无收录菜=节流 WARN（R3-fix 观测面——原 targets 恒空
     * 静默早退升响）；收录菜无带配方指南=不备（OTC 原生陈列语义）verbose 观测、全菜
     * 无指南=节流 WARN；静默臂观测面=R3-fix 清偿（调查报告 §根因2 五处零日志——枚举
     * 0 值面随源迁移消失，余者挂 debugThrottled verbose 门）。垫底=insertCard 让位臂
     * 承载（OTC 先行；被顶预制卡 cancelBoth 在途真取消〔F-9211/[9]〕）。
     *
     * <p>本批（2026-12-07 顾客排除与备菜单回归合并批 乙丙）随源改述：①枚举面=直读立牌
     * BE 模板位原始指南栈（R3-fix 裸 Item 翻译链退役——类注 R3-fix 回归注记全谱；v-no-guide
     * 逐菜 verbose 臂随查表面消失=判据跳过面语义内化，全集版 precook-no-guide WARN 保持）；
     * ②区/stock/核销读面=厨师执照备菜区并集（findBoundChefs→prepZone→MaidStorageRegistry
     * 容器点集，缓存+指纹+1200t 三层降频；原冰箱位集退役——「前置持续拒绝」真拒因未定谳：
     * 已证伪半边=「OTC 冰箱无 capability→tryGetAt 恒 miss」（FaceStorage REFRIGERATOR
     * 已注册且 tryGetAt 按 isValid 链解析可达——0.5.5 jar javap 实证，R1 [7]）；残留假设
     * 与复裁触发见类注未定谳段）；③槽 1 决策 c 自动跟随=①盘点臂每圈对比卡内区 vs 当前并集不一致
     * 自动撤旧卡产新卡（withdrawPrecookCardForZoneChange——guide 面快照生命周期独立勿随动
     * =禁碰项申报）；④ledger 形参保留（钉AUDIT-接缝签名零随动；本批后暂无读面）。</p>
     */
    public static void precookAudit(ServerLevel level, RestaurantCoreBlockEntity core,
                                    OrderMachineBlockEntity machine, ShopLedger ledger) {
        if (core.getRestaurant() == null) {
            // R3-fix 观测面（调查报告 :679 双静默早退——targets 恒空半边随枚举源迁移消失，
            // 余下半边=防御重复闸〔runPrecookAudit 同闸前置 LedgerReconciler :262-264〕，
            // 常态前置挂 verbose 门）
            debugThrottled(level, machine.getBlockPos().asLong(), "v-no-restaurant",
                    "预制巡检店归属缺失（防御闸）：machine={}", machine.getBlockPos().toShortString());
            return;
        }
        // D-新⑥ 全局备菜阈值（V5.0 备菜阈值批；R3-fix R21 订正——需求值面=全局阈值单源，
        // 可做菜键面=立牌菜单全集非本附件，原「targets 键面=可做菜清单」失实注随源退役）
        int threshold = machine.getData(ModAttachments.SHOP_RULES).stockThreshold();
        // 丙 区域源换锚（本批——原冰箱位集两行退役）：厨师执照备菜区并集（缓存+指纹+1200t
        // 三层降频见 chefPrepZoneContainers； fridgeKey/positionsOfKind 读面随区退役）
        List<UnionContainer> prepContainers = chefPrepZoneContainers(level, core, machine);
        List<Long> prepPosLongs = new ArrayList<>();
        for (UnionContainer container : prepContainers) {
            prepPosLongs.add(container.posLong());
        }
        // 并集可用闸（非空∧≤128）：①盘点 stock 活读与决策 c 区跟随比对共用（不可用=不判
        // 不撤不产，卡留存+②闸 WARN 承载观测——禁 chef 暂时缺席误核销/误撤）
        boolean prepZoneUsable = !prepContainers.isEmpty() && prepContainers.size() <= MAX_ZONE_SIZE;
        // ①在卡盘点（判据钉①=kindOf==KIND_PRECOOK 键面单源逐卡核销——履约完成=存量达标，
        // 见下方判据；hasLivePrecookCard=核心尚存任意预制卡〔含坏卡占槽〕——单卡互斥闸面）
        var inventory = core.getInventory();
        boolean hasLivePrecookCard = false;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack card = inventory.getStackInSlot(i);
            if (!KIND_PRECOOK.equals(kindOf(card))) {
                continue;
            }
            // F-9383-2.2：阈值关=全核销上移到卡形判读后（含坏卡——原内联「N<=0=全核销」
            // 注释语义兑现；玩家主动关闭+清理属预期，核销走 retire INFO 不另 WARN）
            if (threshold <= 0) {
                retirePrecookCard(level, core, i, card);
                continue;
            }
            String dishId = cardTargetId(card);
            if (dishId == null) {
                // 坏卡（指南面读不出菜）占槽——观测面待玩家/拆机清理（F-8298 同族口径）；
                // 坏卡计存活堵产单（防坏卡+新卡并存双占核心槽）
                warnThrottled(level, core.getBlockPos().asLong(), "precook-bad-card",
                        "预制卡指南面菜 id 读不出（坏卡占槽无自动清理，待玩家/拆机清理）：slot={}", i);
                hasLivePrecookCard = true;
                continue;
            }
            // 槽 1 决策 c 自动跟随（备菜巡检每圈对比「卡内区 vs 当前并集」，不一致自动撤旧卡
            // 产新卡，重画区下一轮巡检即生效）：撤旧卡=hasLivePrecookCard 不置位→本圈 ② 立即
            // 按新并集补产；区不可用=不比对（撤旧需有效并集为参照）
            if (prepZoneUsable && !cardZoneMatches(card, prepContainers)) {
                withdrawPrecookCardForZoneChange(level, core, i, card);
                continue;
            }
            Integer stock = null;
            if (prepZoneUsable) {
                var cardInventory = RestockOrderItem.getInventory(card);
                ItemStack cardGuide = cardInventory.getStackInSlot(RestockOrderItem.SLOT_RECIPE);
                stock = countDishStock(level, prepContainers,
                        CookingGuideItem.getRecipeIngredient(cardGuide));
            }
            int cardTarget = RestockOrderItem.getCount(card);
            // T2/[7]附注+F-9211+055h R1-fix/F-9382：履约完成判据=存量达全局阈值（D-新⑤
            // 用户裁决绝对目标口径）或卡自身目标达成 stock>=cardTarget（阈值上调后旧卡随
            // 履约退役、下圈按新阈值重建——卡面值=该卡正在追赶的目标；getCount 缺键=0→
            // 病态 0 值卡 stock>=0 立即核销=自愈，不加 cardTarget>0 防御支）；cancel 生效
            // 后「存量+在途≥N 即核销」旧判据会撤销正是履约所需生产——在途期间卡留存核心
            // 槽，前置 deficit≤0 不追加=零过度产
            if (stock != null && (stock >= threshold || stock >= cardTarget)) {
                retirePrecookCard(level, core, i, card);
            } else {
                hasLivePrecookCard = true;
                // F-9383-2.1 滞留观测：在途为零+库存未达标=前置静默拒绝（原料/投放面卡死）
                // 或交付间隙（单圈采样，偶发一响如实声明）；stock null=并集不可用不判不响
                // （chef 暂时缺席不产假警——区可用性观测归②闸 precook-bad-zone WARN）
                if (stock != null && precookInflight(level, core, childIdOf(card)) == 0) {
                    warnThrottled(level, core.getBlockPos().asLong(), "precook-stalled",
                            "在卡预制卡零在途且库存未达标（前置持续拒绝=原料/投放面卡死，或交付间隙偶发一响）：dish={} stock={} 卡面目标={} 全局阈值={}",
                            dishId, stock, cardTarget, threshold);
                }
            }
        }
        // ②缺口产单（快照卡；产后不随库存浮动——核销由下圈盘点臂承接）。T3/[8] 区卡输入闸：
        // 冰箱区空集/超上限=本圈产单跳过节流 WARN（OTC 路径 captureExec 同型闸——空区/超限
        // 死卡占槽且玩家取不走；闸值=MAX_ZONE_SIZE 与前置 zone.size()<=128 对齐）；①盘点臂
        // 不受影响（stock 计数与核销判据不依赖区卡）。F-9258 死闸接线（真机清偿批步骤 6b）：
        // SCHED_AUTO_PRE_COOKING「预烹饪」开关关=本圈不产新预制单（①盘点核销臂前置不受影响
        // ——在卡留存，前置 deficit≤0 不追加=零过度产；开关重开后下圈自动补产；R3-fix
        // 观测面=verbose 门）
        if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level, machine.getBlockPos(),
                ScheduleBoardBlockEntity.SCHED_AUTO_PRE_COOKING)) {
            debugThrottled(level, machine.getBlockPos().asLong(), "v-switch-off",
                    "排班表备菜开关关=本圈不产新预制单（在卡盘点核销臂不受影响，开关重开后下圈自动补产）");
            return;
        }
        // 坏区判别先于产单双闸（F-S3[1]/Neo 单开同病修，批 1）：原排在双闸之后，坏区+活卡
        // 常态组合（区解绑/重画后卡留存）下双闸早退吞掉 WARN——上移让坏区观测在双闸任意
        // 状态下可达；WARN 后 return 语义不变（区不可用=不判不撤不产）
        if (prepContainers.isEmpty() || prepContainers.size() > MAX_ZONE_SIZE) {
            warnThrottled(level, core.getBlockPos().asLong(), "precook-bad-zone",
                    "厨师备菜区并集空集/超上限 {}（无绑店厨师执照女仆/备菜区未画/区无可插容器——区卡不产请求），本圈预制产单跳过：size={}",
                    MAX_ZONE_SIZE, prepContainers.size());
            return;
        }
        // D-新⑦ 双闸：全局备菜阈值 N>0+核心无任意预制卡（判据钉①——单卡互斥硬约束；
        // N=0 的在卡清场由①盘点臂先行承接；R3-fix 观测面=verbose 门——原「常态闸静默，
        // 非错误不 WARN」自认面按「错误必须响」清偿：用户设了 N 而产单不动的排障场景该闸必可观测）
        if (threshold <= 0 || hasLivePrecookCard) {
            debugThrottled(level, machine.getBlockPos().asLong(), "v-gate-idle",
                    "备菜产单闸未开本圈产单跳过：threshold={} hasLivePrecookCard={}",
                    threshold, hasLivePrecookCard);
            return;
        }
        // 乙 直读立牌 BE 模板位原始指南栈（本批换源——R3-fix 裸 Item 翻译链退役：
        // getBoundBoardMenuFoods+findGuideForDish 三跳链→单跳 getItems()；收录判据三重
        // =非空+带配方+OTC 营养判定（ORDER_GENERATION 与 OTC 收录同源）=「立牌同一条路」；
        // 原生陈列模板（非指南）不备=OTC 陈列语义保持；去重按菜粒度 guideOutputId
        // （F-9263 对齐，板格收录序=玩家摆板可见确定性序 F-9387 保持））
        BoardBlockEntity board = OtcBoardBridge.boundBoardOf(level, machine);
        if (board == null) {
            // R3-fix 观测面文案保持（无绑定立牌=OTC 原生 ensureBoundBoard 200t 重绑自愈）
            warnThrottled(level, core.getBlockPos().asLong(), "precook-no-menu",
                    "绑定立牌无收录菜（无绑定立牌/立牌空/营养门全拒），本圈预制产单跳过——立牌摆上带配方指南后下圈自动补产");
        } else {
            LinkedHashMap<String, ItemStack> guidedDishes = new LinkedHashMap<>();
            boolean anyTemplate = false;
            for (ItemStack template : board.getItems()) {
                if (template.isEmpty()) {
                    continue; // 判据①非空（1+N 布局空尾槽=结构常态静默）
                }
                anyTemplate = true;
                if (!(template.getItem() instanceof CookingGuideItem)) {
                    continue; // 原生陈列模板（原版食物/自定义菜）不参与备菜=OTC 原生语义
                }
                if (CookingGuideItem.getRecipeRoot(template).isEmpty()) {
                    continue; // 判据②带配方（recipe_root 非空——无配方指南不备）
                }
                if (MenuFoodCompatApi.resolve(template,
                        MenuFoodCompatApi.Purpose.ORDER_GENERATION).nutrition() <= 0) {
                    continue; // 判据③OTC 营养判定（与 OTC 菜单收录同源——营养门全拒不备）
                }
                String dishId = guideOutputId(template);
                if (dishId != null) {
                    guidedDishes.putIfAbsent(dishId, template.copy());
                }
            }
            if (guidedDishes.isEmpty()) {
                if (anyTemplate) {
                    // R3-fix 观测面文案保持（模板在而无带配方指南=原生陈列不参与备菜）
                    warnThrottled(level, core.getBlockPos().asLong(), "precook-no-guide",
                            "立牌收录菜无一带配方指南（原生陈列不参与备菜），本圈预制产单跳过——立牌摆上带配方指南后下圈自动补产");
                } else {
                    warnThrottled(level, core.getBlockPos().asLong(), "precook-no-menu",
                            "绑定立牌无收录菜（立牌空/营养门全拒），本圈预制产单跳过——立牌摆上带配方指南后下圈自动补产");
                }
            } else {
                // 按板格收录序找第一个「库存<N」菜产一张（每圈至多一张——D-新⑦ 单卡互斥）
                for (Map.Entry<String, ItemStack> entry : guidedDishes.entrySet()) {
                    String dishId = entry.getKey();
                    ItemStack guide = entry.getValue();
                    int stock = countDishStock(level, prepContainers,
                            CookingGuideItem.getRecipeIngredient(guide));
                    // 「库存<N」判据=gap 端口单点（demand=全局阈值 N、inflight 空表——gaps 非空
                    // ⇔stock<N，缺口值即 N−库存；钉CARD-GAP 锚行 R3-fix 三代机械重锚：枚举面
                    // targets 键→立牌菜单 dishId，钉语义「端口单点已接」不变）
                    Map<String, Integer> gaps = OrderPaperPort.gap(Map.of(dishId, threshold),
                            foodId -> stock,
                            Map.of());
                    if (gaps.isEmpty()) {
                        // R3-fix 观测面（stock>=N 常态 verbose 观测）
                        debugThrottled(level, machine.getBlockPos().asLong(),
                                "v-gap-none|" + dishId,
                                "备菜缺口为零本菜跳过：dish={} stock={} 阈值={}",
                                dishId, stock, threshold);
                        continue;
                    }
                    // 产卡数量=绝对目标 N（用户 2026-12-06 交互窗裁决：目标面包阈值 10 现存 2
                    // →卡面即 10，缺口由前置 deficit=target−current−inflight 自扣搬运——卡=
                    // 目标值，T3/[7] 同口径先例）；setCount 另有 4096 clamp 面兜底。
                    // 〔旧口径否决注记：计划书 D-新⑦ 字面「min(N−库存,上限)」系起草时沿袭
                    // 0.5.3 旧语境的表述歧义（0.5.5 补货卡已改造）——喂缺口会使库存收敛于
                    // N−stock₀ 且核销闸 stock>=N 失效，已按裁决废弃。〕
                    ItemStack card = buildPrecookCard(UUID.randomUUID(), guide, prepPosLongs,
                            threshold);
                    if (card != null) {
                        insertCard(level, core, card);
                    }
                    break; // D-新⑦ 单卡互斥：每圈至多产一张
                }
            }
        }
    }

    /** 日志用菜 id（null 安全）。 */
    private static String safeTargetId(ItemStack card) {
        String id = cardTargetId(card);
        return id == null ? "?" : id;
    }

    /**
     * verbose 档静默臂观测行（R3-fix 静默分支群清偿——调查报告 §根因2；OrderTranslator
     * debugThrottled :914 同形：GlobalConfig.verboseLog 门+1200t 节流+INFO 级 [verbose]
     * 前缀，quiet 档零开销；键族复用 warnThrottled 的 |card| 族，per-item 面 cause 携
     * dishId 分槽防互吞）。
     */
    private static void debugThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (!GlobalConfig.verboseLog()) {
            return;
        }
        if (RuntimeState.get().shouldLog(
                RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|card|" + cause,
                level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.info("[mrb] [verbose] " + format, args);
        }
    }

    private static void warnThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        String key = RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|card|" + cause;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }
}
