package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.block.entity.BoardBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.api.IMaidStorage;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor;
import com.mastermarisa.maid_restaurant.core.request.CookingRequest;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.core.request.RequestPool;
import com.mastermarisa.maid_restaurant.core.request.ServingRequest;
import com.mastermarisa.maid_restaurant.core.request.ServingRequestBus;
import com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry;
import com.mastermarisa.maid_restaurant.core.tree.RecipeNode;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.PointsetZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import com.mastermarisa.maid_restaurant.item.RestockOrderItem;
import com.mastermarisa.maid_restaurant.maid.ChefScheduler;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.items.ItemStackHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 补货卡桥（机制 2 重构 B 方案——WP10，用户裁 2026-12-02；权威=Neo 计划书 §1/§3c+wiki 0.5 章）：
 * 捕获 OTC 单后生成<b>前置原生补货卡</b>（RestockOrderItem：格 0=程序生成区卡〔PointsetZone=
 * ShopLedger 全量操作台 pos 集合〕+格 1=烹饪指南〔立牌桥查表装载 recipe_root〕+count=份数+
 * order_id=派生单号〔多菜拆卡=每菜一卡〕）→核心槽轮询由<b>前置 RestockOrderProcessor 白拿</b>
 * （缺口=target−current−inflight/幂等/入请求总线全前置原生——0.5.3 forge jar javap 成员面
 * 实证〔core.order.RestockOrderProcessor process/containers/inflight/findTargets 在位；
 * R1-fix 交付注意②滞差核证〕）→前置女仆做菜进容器→fork 配送资金段接手
 * （PACK/送买家/托管结退三段 fork 件保留不变）。ForkOrderPaper/ForkOrderProcessor 入队段
 * 退役（捕获/托管/心跳对账锚换补货卡+OTC 单号；配对纸无图标问题随退役消失——生成物=前置
 * 原生卡自带图标）。
 *
 * <p><b>载体换形（Forge 1.20.1，D1 同族；055-1201 宿主升版 2026-12-08 随批换形）</b>：前置
 * Forge 版 RestockOrderItem 的卡内 NBT=栈原生 tag 三键 {@code order_id}/{@code inventory}/
 * {@code count}（Neo 版走 utils.ItemData DataComponents 通道——官方 0.5.5-1.20.1 jar
 * unzip 实证 utils 包无 ItemData.class=Neo 通道本线缺席）。本类只经宿主公开静态面写卡：
 * {@code getInventory/setInventory}（net.minecraftforge.items.ItemStackHandler 往返）+
 * {@code setCount}（钳 0..4096）+ {@code ZoneStorage.set(stack, ZoneSlot.AREA, zone)}
 * （zone=NBT 直存——0.5.5 卡形，0.5.3 区卡占格形态与 ZoneDefinitionItem 随宿主退役）+
 * {@code CookingGuideItem.setRecipeRoot}（菜谱卡）；{@code order_id} 直写栈 tag=宿主私有
 * 常量外部锚（javap ldc "order_id" 实证；宿主无公开 setter，写面注释在键常量处——
 * shortcut: 宿主改键名时此处编译不红、由卡幂等失效真机暴露, <何时升级>=前置改卡键面批次）。
 * fork 自有锚键=栈 tag 附加兄弟键（{@code mrb_*} 五键，R18 键面单源=本类常量；宿主只读
 * 自有三键，兄弟键零干扰）。物品 id 实证=forge jar assets/models/item
 * （maid_restaurant:restock_order/cooking_guide；pointset_zone_definition 件 0.5.5 资产面
 * 存留但卡面零引用=区 NBT 化后退役申报）。</p>
 *
 * <p><b>派生单号</b>（§3c A 方案落定）：卡 order_id=UUID（宿主 inflight 按 source 汇总键）
 * ——单菜退化=一卡直接用原单号派生 {@link OrderPaperPort#requestSource}（幂等身份与旧
 * 配对纸一致）；多菜=每菜派生 {@code nameUUIDFromBytes(otc单号+"#"+菜键)}（菜键=OTC
 * FoodList 键面单菜唯一——readFoodList 同键合并坐实；菜序号语义=每菜独立派生号防宿主
 * inflight 按 orderId 汇总跨菜互扰，§3c 拍板原文；以菜键代序号=派生号对 FoodList 键序
 * 不敏感的等价承载，偏差申报在案）。托管/退款/对账仍锚 OTC 原单号（mrb_order_id 键）。</p>
 *
 * <p><b>立牌桥查表</b>（五拍板④定位）：订单来源打单机→OTC 原生注册立牌
 * （OrderMachineBlockEntity 私有 {@code ensureBoundBoard(ServerLevel)} 反射直调=绑定+
 * 200t 重扫缓存全 OTC 原生语义继承〔OTC 1.3.6 forge jar javap 实证 private long
 * ensureBoundBoard(ServerLevel)——R1-fix 交付注意②滞差核证〕；模组自有成员
 * 生产保原名=D3）→立牌 templates 槽内 CookingGuideItem 按<b>成品</b>匹配菜键
 * （CookingGuideItem.getRecipeIngredient 样品集比对=RestockOrderItem.getTarget 同构——
 * 0.5.3 forge jar javap 实证 getRecipeIngredient/getRecipeRoot/setRecipeRoot 在位，
 * R1-fix 交付注意②滞差核证）→取 recipe_root 装载菜谱卡。反射漂移=节流 WARN+该卡查表失败
 * （捕获臂 no-guide WARN 可见，禁静默装空）。</p>
 *
 * <p><b>圈末巡检职</b>（机制 6 ⑬随载体迁移，LedgerReconciler 接缝调入
 * {@link #precookAudit}）：①在卡预制核销/盘点（履约完成=缺口归零→撤卡+cancel 在途）；
 * ②缺口产单（快照卡：zone=账本冰箱位集、菜谱=fork 五步翻译树、count=缺口；并发度 1=
 * 同菜在卡即跳过）；垫底=本店存在未清 OTC 补货卡（mrb_order_id 在卡）整轮让位（⑬OTC
 * 优先垫底语义承载，原 process 级让位随入队段退役消失——宿主对两类卡同轮处理无冲突面：
 * 派生单号互异=inflight 互不干扰）。菜谱查无（Impossible 面）=节流 WARN 不产卡。</p>
 *
 * <p><b>R10 对拍换形登记</b>（Forge 1.20.1，本批）：①ResourceLocation 公开构造器；
 * ②BuiltInRegistries 面 1.20.1 同形；③反射面 ensureBoundBoard（OTC 侧未换版，Neo 侧
 * 同名方法——Neo 反编译 :590 私有形）；④卡面 zone 写面=ZoneStorage.set NBT 直存
 * 〔055-1201 宿主升版 2026-12-08：原 0.5.3 ZoneDefinitionItem.setZone 区卡两参静态随宿主
 * 退役——官方 jar javap 实证〕。禁施工面申报：捕获时序死锁修复①②④已撤（用户裁 02:35——重试/拦拿分流/
 * 失败可观测三子项随撤，本文零重试机制）；③拆核心防掉落载体语义映射补货卡=WP10 其余
 * 主题落位。</p>
 */
public final class RestockCardBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/RestockCardBridge");

    /** 宿主 modid（卡物品注册命名空间——forge jar assets 实证）。 */
    private static final String HOST_MOD_ID = "maid_restaurant";

    /**
     * 宿主卡 order_id 键（外部锚——宿主 RestockOrderItem 私有 TAG_ORDER_ID，javap ldc
     * "order_id" 实证；宿主无公开 setter，写面见类注 shortcut）。
     */
    private static final String HOST_TAG_ORDER_ID = "order_id";

    // ==== fork 卡锚键面（R18 键面单源——读写两端禁另写字面量；宿主 tag 兄弟键零干扰）====

    /** OTC 原单号（托管/退款/对账锚——撤卡/心跳/探针按本键寻卡）。 */
    public static final String TAG_OTC_ORDER_ID = "mrb_order_id";

    /** 卡面菜键（FoodList 键——预制核销盘点/并发度 1 判据）。 */
    public static final String TAG_DISH = "mrb_dish";

    /** 执行位 posLong（OTC 捕获卡=操作台/挂单夹坐标；预制卡无此键）。 */
    public static final String TAG_EXEC = "mrb_exec";

    /** targets=冰箱标记（挂夹捕获卡 true——配送面锚，配送段消费）。 */
    public static final String TAG_TO_FRIDGE = "mrb_to_fridge";

    /** 预制卡识别键（自产快照卡——心跳对账排除面+垫底识别互补面）。 */
    public static final String TAG_PRECOOK = "mrb_precook";

    // ==== 复合卡子条目锚键（T-F9263——R18 键面单源=本类常量；载体=子条目 guide 栈 tag，
    // 宿主只读自有三键零干扰）。读写两端禁另写字面量。 ====

    /** 子条目菜键（FoodList 键）。 */
    public static final String TAG_SUB_DISH = "mrb_sub_dish";

    /** 子条目份数（deficit 归宿主 process 逐子卡算式）。 */
    public static final String TAG_SUB_COUNT = "mrb_sub_count";

    /** 子条目子单号（childId=derivedOrderId(parent,dish,true)=parent#dish 派生——子单派生不变语义）。 */
    public static final String TAG_SUB_CHILD = "mrb_sub_child";

    /**
     * 前置 zone 尺寸上界（T5 丙 区卡闸——0.5.5 RestockOrderProcessor.MAX_VOLUME public
     * javap 实证直引；建卡 WARN 与预制闸共用=Neo MAX_ZONE_SIZE 同面直迁；原 fork MAX_BATCH
     * /MAX_TARGETS/MAX_TREE_DEPTH 三常量随 绝对目标口径+立牌直读换源 退役申报——产卡数量
     * =绝对目标 N 不再 min 钳制、区卡面 MaidStorageRegistry 活读不再位集钳制）。
     */
    public static final int MAX_ZONE_SIZE = RestockOrderProcessor.MAX_VOLUME;

    private static final long WARN_INTERVAL_TICKS = 1200L;

    /** 立牌绑定反射方法缓存（单点探针——OtcFaces fridgeUpper 同形漂移面）。 */
    private static volatile Method boundBoardMethod;

    private RestockCardBridge() {
    }

    // ==== 卡面规格 ====

    /**
     * 补货卡规格（解析结果纯数据）：cardId=宿主 order_id（宿主首拍 process 生成写入——
     * zone 缺失时宿主不生成=null，该卡亦无在途可 cancel）；otcOrderId/dish/exec/
     * toFridge=OTC 捕获卡锚；isPrecook=预制识别。null=非 fork 卡（玩家手作补货卡无
     * mrb 键=宿主原生语义零干扰—— SlotItemHandlerGuardMixin 门面按本判据收窄）。
     */
    public record CardSpec(@Nullable UUID cardId, String otcOrderId, String dish,
                           long execPosLong, boolean toFridge, boolean isPrecook) {

        /** OTC 捕获卡识别面（预制卡互补——心跳对账只对账本面）。 */
        public boolean isOtcCaptured() {
            return !this.isPrecook;
        }
    }

    /** fork 卡判据（SlotItemHandlerGuardMixin 双拦门面+readCard 前闸单源）：宿主卡+任一
     *  mrb 锚键在 tag=fork 侧记账品。 */
    public static boolean isForkCard(@Nullable ItemStack stack) {
        CompoundTag tag = stack == null ? null : stack.getTag();
        if (tag == null || !(stack.getItem() instanceof RestockOrderItem)) {
            return false;
        }
        return tag.contains(TAG_OTC_ORDER_ID) || tag.contains(TAG_PRECOOK);
    }

    /**
     * 卡面解析（非 fork 卡/键错型=null 调用方跳过；order_id 键宿主首拍生成——缺席=cardId
     * null 非无效卡）。otcOrderId/dish 双键缺失=无效（锚键在但面残=坏卡，节流 WARN 面
     * 在调用方——解析源收口 R17：本方法 null 即跳，不炸整槽扫描）。复合形态
     * （{@link #isCompositeForm}）=首子条目 spec——垫底闸/心跳对账/insertCard 日志消费面
     * 按此（R2-fix 主题 C：原复合分支被坏卡闸先吞=[4] 死代码+三消费面静默失效，修后
     * 前置分支可达；业务展开面仍一律走 expandCard）。
     */
    @Nullable
    public static CardSpec readCard(ItemStack stack) {
        if (!isForkCard(stack)) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        boolean isPrecook = tag.getBoolean(TAG_PRECOOK);
        String otcOrderId = tag.contains(TAG_OTC_ORDER_ID, CompoundTag.TAG_STRING)
                ? tag.getString(TAG_OTC_ORDER_ID) : "";
        // R2-fix 主题 C：复合形态前置分支（先于坏卡闸——复合卡按构造不写卡级 TAG_DISH
        // 〔buildCompositeCard :381-387 只写 order_id/mrb_order_id/mrb_exec/toFridge〕，
        // 原闸 dish.isEmpty() 判据先吞复合卡=[4] 死代码；复合分支经本面展开无环：
        // expandCard 复合路径不再回 readCard）。T1：null 级身份面展开（zone 生产判据不属
        // 身份面——心跳对账/垫底闸语义=物理在卡；坏子卡静默跳）
        if (isCompositeForm(tag)) {
            List<CardSpec> expanded = expandCard(null, null, stack);
            return expanded.isEmpty() ? null : expanded.get(0);
        }
        String dish = tag.contains(TAG_DISH, CompoundTag.TAG_STRING)
                ? tag.getString(TAG_DISH) : "";
        if (!isPrecook && (otcOrderId.isEmpty() || dish.isEmpty())) {
            return null; // OTC 卡锚残缺=坏卡（捕获写面恒双键——解析端收口不装正常）
        }
        if (isPrecook && dish.isEmpty()) {
            return null;
        }
        UUID cardId = tag.hasUUID(HOST_TAG_ORDER_ID) ? tag.getUUID(HOST_TAG_ORDER_ID) : null;
        boolean hasExec = tag.contains(TAG_EXEC, CompoundTag.TAG_ANY_NUMERIC);
        return new CardSpec(cardId, otcOrderId, dish, hasExec ? tag.getLong(TAG_EXEC) : 0L,
                tag.getBoolean(TAG_TO_FRIDGE), isPrecook);
    }

    /**
     * 复合形态判据单源（R2-fix 主题 C——判据=expandCard 原内联式收编 R18：预制卡非+
     * OTC 锚在+无卡级 TAG_DISH〔形态判定〕；子条目在位检查不属读面判据
     * 〔={@link #isCompositeOtcCard} 强判定，Mixin detour 门专用——两者语义不同不合并，
     * 只-missing 重建路径可能产 1 子条目复合卡，形态判据正确覆盖〕）。消费面=readCard
     * 前置分支+expandCard。
     */
    private static boolean isCompositeForm(CompoundTag tag) {
        boolean isPrecook = tag.getBoolean(TAG_PRECOOK);
        String otcOrderId = tag.contains(TAG_OTC_ORDER_ID, CompoundTag.TAG_STRING)
                ? tag.getString(TAG_OTC_ORDER_ID) : "";
        return !isPrecook && !otcOrderId.isEmpty() && !tag.contains(TAG_DISH);
    }

    /**
     * 复合卡子条目解析结果（T1/[1] 判据单源 R18——expandCard/buildSubcard 两消费面共用）：
     * dish/childId/count=解析值；fault=null=合法（covered 与可产单判据对称化的承载）。
     * 纯 NBT 面（无 level 无 WARN）——Wp4 钉SUB-PARSE headless 行为钉承载（R25 型③跨型
     * 用例），分句 WARN 由调用方按 fault 落。
     */
    record SubParse(String dish, @Nullable UUID childId, int count, @Nullable SubFault fault) {
    }

    /** 坏子条目分类（T1/[1]：DISH_ID=菜/子单键缺·错型·childId 串坏；COUNT_KEY=份数键缺/错型/≤0）。 */
    enum SubFault {
        DISH_ID,
        COUNT_KEY
    }

    /**
     * 子条目解析单源（T1/[1] P1——R18 判据单源化本体：expandCard（covered 盘点）与
     * buildSubcard（产单构造）同一判据，消「有菜键+childId、缺份数键」被 covered 计入却
     * 永不产单的静默欠产形态）。判据：DISH 键缺（非 STRING）/CHILD 键缺（非 STRING）/
     * childId 串坏→DISH_ID；COUNT 键缺（非 ANY_NUMERIC）或 ≤0→COUNT_KEY。
     *
     * <p>份数 ≤0 计 WARN 有意分歧申报（与 Neo vanilla 惰性语义 count≤0 静默 continue
     * 不同）：forge 产卡链份数由 captureCards 经 OrderTranslator.readFoodList :351
     * {@code count > 0} 过滤后写入恒&gt;0，≤0 只能是坏档——坏档必须响（WARN+跳过）非
     * 静默 1 份（原 {@code Math.max(1,…)} 即静默 1 份面=审查建议方向采纳撤除）。fault
     * !=null 时 dish/childId/count 字段无意义（占位值）。</p>
     *
     * <p>float/double 响臂（R2 [4]——与 OrderTranslator.readFoodList 响臂单源同形，F-7993
     * 读取前留痕）：COUNT 判据宽判 ANY_NUMERIC 通过后 {@code getInt}=Mth.floor 截断，
     * 读取前 {@code ShopLedger.warnFloatTruncation} ERROR 留痕（键缺/整型时内部 contains
     * (FLOAT|DOUBLE)=false 静默返回，不与 COUNT_KEY fault 双重计响）。超限申报：超限份数
     * 由宿主 RestockOrderItem.setCount 钳 0..4096（类注既有申报——buildSubcard 子卡写入面
     * 同受宿主钳制），fork 不复制钳制判据（R18），坏档-only 知情接受。</p>
     */
    static SubParse parseSubEntry(CompoundTag sub) {
        if (!sub.contains(TAG_SUB_DISH, CompoundTag.TAG_STRING)
                || !sub.contains(TAG_SUB_CHILD, CompoundTag.TAG_STRING)) {
            return new SubParse("", null, 0, SubFault.DISH_ID);
        }
        UUID child = parseChildId(sub);
        if (child == null) {
            return new SubParse(sub.getString(TAG_SUB_DISH), null, 0, SubFault.DISH_ID);
        }
        ShopLedger.warnFloatTruncation(sub, TAG_SUB_COUNT, "otc.subcount");
        if (!sub.contains(TAG_SUB_COUNT, CompoundTag.TAG_ANY_NUMERIC)
                || sub.getInt(TAG_SUB_COUNT) <= 0) {
            return new SubParse(sub.getString(TAG_SUB_DISH), child, 0, SubFault.COUNT_KEY);
        }
        return new SubParse(sub.getString(TAG_SUB_DISH), child, sub.getInt(TAG_SUB_COUNT), null);
    }

    /**
     * 子条目 childId 解析单源（R18——全类 UUID.fromString 解析表达式只此一处；withdraw
     * 撤卡直读面复用）。键缺（非 STRING）/串坏=null（调用方按消费面分级：covered/产单面
     * =跳过，撤卡面=WARN 残余可见）。
     */
    private static UUID parseChildId(CompoundTag sub) {
        if (!sub.contains(TAG_SUB_CHILD, CompoundTag.TAG_STRING)) {
            return null;
        }
        try {
            return UUID.fromString(sub.getString(TAG_SUB_CHILD));
        } catch (IllegalArgumentException badChild) {
            return null; // childId 串坏=坏子卡（解析源收口 R17——null 跳过非静默装正常）
        }
    }

    /**
     * 复合卡 zone 生产判据单点（T1/[1]——Mixin 整卡早退与 expandCard covered 盘点两消费面
     * 共用=R18）：格 0 zone 缺/空=整卡不可产单（宿主 process 区卡空转零缺口面）→true
     * （调用方早退/返回空表）。节流 WARN 键=调用方前缀+本方法单点后缀（F-7988 键界：
     * composite-zone-missing=Neo 定稿键名 OtcRestockCards :305 实读，跨线可 grep 对账
     * R10；orderId 只进消息体不进键）。level=null=纯检查（readCard 身份面静默调用）。
     */
    public static boolean compositeZoneAbsent(@Nullable ServerLevel level, String warnKey,
                                              ItemStack composite) {
        if (RestockOrderItem.getZone(composite) != null) {
            return false;
        }
        if (level != null) {
            CompoundTag tag = composite.getTag();
            warnThrottled(level, warnKey + "|composite-zone-missing",
                    "复合卡区卡缺失（格 0 被换/坏档），整卡不产请求不计 covered（补操作台后重放纸重建自愈）：parent={}",
                    tag != null ? tag.getString(TAG_OTC_ORDER_ID) : "?");
        }
        return true;
    }

    /**
     * 坏子条目分句 WARN 单点（T1/[1]——composite-sub-no-dish/composite-sub-no-count 两键
     * =Neo 已定稿键名对拍〔Neo OtcRestockCards :317/:326 实读，跨线可 grep 对账 R10〕；
     * expandCard 与 buildSubcard 两消费面共用=R18）。level=null=静默（身份面调用）。
     */
    private static void warnSubFault(@Nullable ServerLevel level, String warnKey, SubFault fault,
                                     String parent, int slot) {
        if (level == null) {
            return;
        }
        if (fault == SubFault.DISH_ID) {
            warnThrottled(level, warnKey + "|composite-sub-no-dish",
                    "复合卡子条目菜 id/子单键不可解析（键缺/错型/childId 串坏），本子条目跳过：parent={} slot={}",
                    parent, slot);
        } else {
            warnThrottled(level, warnKey + "|composite-sub-no-count",
                    "复合卡子条目份数键缺/错型/≤0（坏档响而非静默 1 份），本子条目跳过：parent={} slot={}",
                    parent, slot);
        }
    }

    /**
     * 单卡展开读面（T-F9263——R18 单源）：单菜卡=单 spec（尾部 readCard 复用——复合卡经
     * 本面展开不再回 readCard 复合前置分支=无环）；复合卡=每子条目一 spec（cardId=子条目
     * childId/dish=子条目 dish/exec/toFridge=卡面共享值）。非 fork 卡/空栈=空表。
     *
     * <p>T1/[1] 判据单源化双态面（R18）：warnKey!=null=<b>covered 生产面</b>（otcCardsOf
     * 调用）——zone 缺=整卡空表（covered 不计→captureExec 判菜缺失→only-missing 重建+
     * reinvestAudit 圈末重投自愈=静默欠产消除的承载臂）；逐槽 {@link #parseSubEntry}，
     * fault!=null=按类节流 WARN+跳过（解析边界四类 WARN 之二，余两类=Mixin 整卡早退
     * compositeZoneAbsent 与撤卡残余 withdraw-sub-no-dish）。warnKey=null=<b>身份面</b>
     * （readCard 复合前置分支——心跳对账/垫底闸按「卡在卡」识别不问 zone 生产判据：心跳
     * 终态臂撤卡与垫底让位语义=物理在卡，zone 缺坏档卡的身份仍在；坏子卡静默跳）。</p>
     */
    private static List<CardSpec> expandCard(@Nullable ServerLevel level, @Nullable String warnKey,
                                             ItemStack stack) {
        List<CardSpec> out = new ArrayList<>();
        if (stack.isEmpty() || !(stack.getItem() instanceof RestockOrderItem)) {
            return out;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return out;
        }
        String otcOrderId = tag.contains(TAG_OTC_ORDER_ID, CompoundTag.TAG_STRING)
                ? tag.getString(TAG_OTC_ORDER_ID) : "";
        boolean hasExec = tag.contains(TAG_EXEC, CompoundTag.TAG_ANY_NUMERIC);
        long exec = hasExec ? tag.getLong(TAG_EXEC) : 0L;
        boolean toFridge = tag.getBoolean(TAG_TO_FRIDGE);
        boolean composite = isCompositeForm(tag); // R2-fix 主题 C：内联式收编单源 R18
        if (composite) {
            if (warnKey != null && compositeZoneAbsent(level, warnKey, stack)) {
                return out; // zone 缺=整卡不计 covered（captureExec only-missing 重建臂自愈）
            }
            ItemStackHandler inv = RestockOrderItem.getInventory(stack);
            for (int s = RestockOrderItem.SLOT_RECIPE; s < inv.getSlots(); s++) {
                ItemStack guide = inv.getStackInSlot(s);
                CompoundTag sub = guide.isEmpty() ? null : guide.getTag();
                if (sub == null) {
                    continue; // 空槽/无 tag 槽=非子条目（静默——解析面只对在位条目）
                }
                SubParse parsed = parseSubEntry(sub);
                if (parsed.fault() != null) {
                    warnSubFault(level, warnKey, parsed.fault(), otcOrderId, s);
                    continue; // 坏子卡=covered 不计（观测=解析边界 WARN；自愈归重建臂）
                }
                out.add(new CardSpec(parsed.childId(), otcOrderId, parsed.dish(), exec,
                        toFridge, false));
            }
            return out;
        }
        CardSpec spec = readCard(stack);
        if (spec != null) {
            out.add(spec);
        }
        return out;
    }

    /**
     * 派生单号单点（§3c A 方案）：单菜单退化=原单号直派生（requestSource——幂等身份与旧
     * 配对纸一致）；多菜=otcOrderId+"#"+菜键派生（菜键单菜唯一=readFoodList 同键合并）。
     */
    public static UUID derivedOrderId(String otcOrderId, String dishKey, boolean multiDish) {
        if (!multiDish) {
            return OrderPaperPort.requestSource(otcOrderId);
        }
        return UUID.nameUUIDFromBytes((otcOrderId + "#" + dishKey)
                .getBytes(StandardCharsets.UTF_8));
    }

    // ==== 捕获建卡（OrderTranslator.captureExec 消费）====

    /**
     * OTC 单建卡（每菜一卡；skipDishes=only-missing 跳过集——F-9211 幂等重建面：在卡菜
     * 在途不动，仅对缺失菜建卡）：查立牌指南→查无=节流 WARN 跳该菜（卡不建=订单滞留执行位
     * 原生流程，补指南后重放纸即捕获——无重试机制=撤销拍板面，WARN 可见）；查有=建卡入
     * 核心空槽。返回建卡数（0=全部菜未建——调用方日志臂）。count=菜全量份数（缺口归宿主
     * process 计算——B 方案分工：fork 不做缺口算式）。区=账本全量操作台位 NBT（空集=不建卡
     * ——F-9211 修法 C 死卡不入槽：宿主 no-op 卡零收益+垫底级联面随 2026-12-08 T5 让位臂
     * 改形消（整轮早退臂退役=insertCard OTC 让位臂承载），补操作台后重放纸自愈）。
     * multiDish 判据从 foods 全量取（skip 过滤前——派生单号防退化）。
     */
    public static int captureCards(ServerLevel level, OrderMachineBlockEntity machine,
                                   RestaurantCoreBlockEntity core, String otcOrderId,
                                   Map<String, Integer> foods, long execPosLong, boolean toFridge,
                                   ShopLedger ledger, Set<String> skipDishes) {
        List<Long> countertopPos = ledger.positionsOfKind(
                OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey());
        String shopKey = RuntimeState.shopKey(level.dimension().location().toString(),
                machine.getBlockPos().asLong());
        if (countertopPos.isEmpty()) {
            warnThrottled(level, shopKey + "|capture-no-countertop",
                    "账本无在册操作台（区卡空集——宿主缺口算式恒无容器，补操作台入店后重放纸）：orderId={}",
                    otcOrderId);
            return 0; // F-9211 修法 C：空区不建卡（死卡不入槽——循环前置出）
        }
        boolean multiDish = foods.size() > 1; // 全量取（skip 过滤前——F-9211 派生单号防退化）
        // 指南查表（no-guide WARN 保形——可落菜集）
        Map<String, RecipeNode> recipes = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> dish : foods.entrySet()) {
            if (skipDishes.contains(dish.getKey())) {
                continue; // only-missing：在卡菜在途不动（F-9211 修法 A 分支④）
            }
            RecipeNode recipe = findGuideRecipe(level, machine, dish.getKey());
            if (recipe == null) {
                warnThrottled(level, shopKey + "|capture-no-guide",
                        "立牌无该菜指南（卡不建，补指南后重放纸自愈——无重试机制=撤销拍板面；"
                                + "圈末重投臂补齐）：dish={} orderId={}",
                        dish.getKey(), otcOrderId);
                continue;
            }
            recipes.put(dish.getKey(), recipe);
        }
        if (recipes.isEmpty()) {
            return 0;
        }
        // T-F9263 复合格子：多菜可落=一单一卡复合卡（核心槽 12 格<并发捕获卡数容量墙
        // =F-9263 根因修法本体——9 菜=9 子条目 1 格；detour 逐菜展开语义见
        // RestockOrderProcessorMixin）；单菜单可落=原版单菜卡退化（宿主 process 原生语义
        // 直走=零 detour 面）。
        if (recipes.size() == 1) {
            Map.Entry<String, RecipeNode> dish = recipes.entrySet().iterator().next();
            ItemStack card = buildOtcCard(derivedOrderId(otcOrderId, dish.getKey(), multiDish),
                    otcOrderId, dish.getKey(), foods.get(dish.getKey()), dish.getValue(),
                    countertopPos, execPosLong, toFridge);
            return insertCard(level, core, card, dish.getKey()) ? 1 : 0;
        }
        ItemStack card = buildCompositeCard(otcOrderId, recipes, foods, countertopPos,
                execPosLong, toFridge);
        if (!insertCard(level, core, card, "composite×" + recipes.size())) {
            return 0;
        }
        LOGGER.info("[mrb] 复合捕获卡入核心槽（一单一卡）：otcOrderId={} dishes={} exec={} toFridge={}",
                otcOrderId, recipes.keySet(), execPosLong, toFridge);
        return recipes.size();
    }

    /**
     * 复合捕获卡构造（T-F9263）：子条目=槽 1..n 每菜 guide 栈+栈 tag 三键
     * {@code mrb_sub_dish/mrb_sub_count/mrb_sub_child}（childId=derivedOrderId(parent,
     * dish,true)——子单派生不变语义）；zone=操作台区卡共享；卡面 tag=mrb_order_id+exec
     * +toFridge（<b>无卡级 TAG_DISH=复合形态判据锚</b>）。宿主公开面写卡（柔性尺寸=
     * forge jar javap getInventory→ItemStackHandler.deserializeNBT 实证）。卡面 order_id
     * 置 parent 派生确定性 UUID（宿主首拍覆盖语义歧义消解——detour 在宿主首拍前拦截；
     * 降级臂见 Mixin 类注 R5）。子条目上限不设硬值（FoodList 键数自然界+log 观测——
     * fact-check 申报面）。
     *
     * <p>实现注（0.5.5-W4 定位落档——对齐 Neo OtcRestockCards 同面直迁；T8/F-9331 文书订正
     * @ 2026-12-07 判据陈述与实现对齐）：handler 分配 {@code SLOT_RECIPE+1+N} 槽（zone 格+
     * 子条目 N 格+尾格），尾格恒空载=结构常态非缺陷（isCompositeOtcCard 复合判据=
     * {@code getSlots()>SLOT_RECIPE+1} <b>且</b> {@code slot[SLOT_RECIPE+1]} 非空——复合卡
     * 至少 2 子条目〔buildCompositeCard 全仓唯一调用点 recipes N≥2 推演前提，F-9331 复核
     * 成立〕，单子条目形态闸=false=走宿主原生路径〔buildOtcCard 单菜通道承载〕，原「单子
     * 条目复合卡过闸防误入」表述与实现不符故订正）；空格=三读面静默跳过常态（盘点
     * expandCard covered/展开 buildSubcard/撤卡 withdrawCards——本线撤卡读面既有空格静默
     * 形，W4 落档=行为零改对账）。</p>
     */
    private static ItemStack buildCompositeCard(String otcOrderId, Map<String, RecipeNode> recipes,
                                                Map<String, Integer> foods, List<Long> countertopPos,
                                                long execPosLong, boolean toFridge) {
        ItemStack card = new ItemStack(restockOrderItem());
        ItemStackHandler inventory = new ItemStackHandler(
                RestockOrderItem.SLOT_RECIPE + recipes.size());
        ZoneStorage.set(card, ZoneSlot.AREA, newZone(countertopPos));
        int slot = RestockOrderItem.SLOT_RECIPE;
        for (Map.Entry<String, RecipeNode> e : recipes.entrySet()) {
            ItemStack guide = buildGuide(e.getValue());
            CompoundTag subTag = guide.getOrCreateTag();
            subTag.putString(TAG_SUB_DISH, e.getKey());
            subTag.putInt(TAG_SUB_COUNT, foods.get(e.getKey()));
            subTag.putString(TAG_SUB_CHILD, derivedOrderId(otcOrderId, e.getKey(), true).toString());
            inventory.setStackInSlot(slot++, guide);
        }
        RestockOrderItem.setInventory(card, inventory);
        RestockOrderItem.setCount(card, 1); // 卡面 count 无宿主复合语义（deficit 归子卡面）——置 1 防 0 拒臂
        CompoundTag tag = card.getOrCreateTag();
        tag.putUUID(HOST_TAG_ORDER_ID, derivedOrderId(otcOrderId, "#composite", true));
        tag.putString(TAG_OTC_ORDER_ID, otcOrderId);
        tag.putLong(TAG_EXEC, execPosLong);
        if (toFridge) {
            tag.putBoolean(TAG_TO_FRIDGE, true);
        }
        return card;
    }

    /**
     * 复合形态判据（T-F9263——Mixin detour 闸单源）：KIND_OTC 锚在+无卡级 TAG_DISH+
     * 槽 2+ 有子条目。单菜卡/玩家卡/预制卡=false=宿主原生路径。
     */
    public static boolean isCompositeOtcCard(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof RestockOrderItem)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_OTC_ORDER_ID) || tag.contains(TAG_PRECOOK)
                || tag.contains(TAG_DISH)) {
            return false;
        }
        ItemStackHandler inv = RestockOrderItem.getInventory(stack);
        return inv.getSlots() > RestockOrderItem.SLOT_RECIPE + 1
                && !inv.getStackInSlot(RestockOrderItem.SLOT_RECIPE + 1).isEmpty();
    }

    /**
     * 复合卡逐子条目虚拟单菜卡构造（T-F9263 detour 消费——Mixin 传宿主 this 直调原版
     * process=语义零复刻）：zone 共享拷贝+格 1=该子条目 guide 拷贝+count=子条目份数+
     * tag=childId/单菜锚键全量。返回 null=坏子卡：空槽/无 tag 槽静默；键残缺/childId 串
     * 坏/份数 ≤0=按 {@link #parseSubEntry} fault 节流 WARN 后 null（T1/[1] 判据单源化
     * ——与 expandCard covered 盘点同一判据，covered 与可产单对称；原 {@code Math.max(1,…)}
     * 静默 1 份面撤除，count=解析值）。level/warnKey=WARN 面（调用方 Mixin 唯一——
     * restock-probe 既有 dim|restaurantUuid 有界键形）。
     */
    @Nullable
    public static ItemStack buildSubcard(@Nullable ServerLevel level, String warnKey,
                                         ItemStack composite, int subSlot) {
        ItemStackHandler inv = RestockOrderItem.getInventory(composite);
        CompoundTag srcTag = composite.getTag();
        ItemStack guide = inv.getStackInSlot(subSlot);
        CompoundTag subTag = guide.isEmpty() ? null : guide.getTag();
        if (subTag == null) {
            return null; // 空槽/无 tag 槽=非子条目（静默——解析面只对在位条目）
        }
        SubParse parsed = parseSubEntry(subTag);
        if (parsed.fault() != null) {
            warnSubFault(level, warnKey, parsed.fault(),
                    srcTag != null ? srcTag.getString(TAG_OTC_ORDER_ID) : "?", subSlot);
            return null;
        }
        ItemStack sub = new ItemStack(restockOrderItem());
        ItemStackHandler subInv = new ItemStackHandler(1);
        subInv.setStackInSlot(RestockOrderItem.SLOT_RECIPE, guide.copy());
        RestockOrderItem.setInventory(sub, subInv);
        AbstractZone compositeZone = RestockOrderItem.getZone(composite);
        if (compositeZone != null) {
            ZoneStorage.set(sub, ZoneSlot.AREA, compositeZone);
        }
        RestockOrderItem.setCount(sub, parsed.count());
        CompoundTag tag = sub.getOrCreateTag();
        tag.putUUID(HOST_TAG_ORDER_ID, parsed.childId());
        tag.putString(TAG_OTC_ORDER_ID, srcTag != null ? srcTag.getString(TAG_OTC_ORDER_ID) : "");
        tag.putString(TAG_DISH, parsed.dish());
        if (srcTag != null && srcTag.contains(TAG_EXEC, CompoundTag.TAG_ANY_NUMERIC)) {
            tag.putLong(TAG_EXEC, srcTag.getLong(TAG_EXEC));
        }
        if (srcTag != null && srcTag.getBoolean(TAG_TO_FRIDGE)) {
            tag.putBoolean(TAG_TO_FRIDGE, true);
        }
        return sub;
    }

    /**
     * OTC 捕获卡构造（fork 自有锚键+宿主公开面写卡——载体换形见类注）：格 0=菜谱卡/
     * zone=操作台区 NBT 直存（055-1201 宿主升版 2026-12-08——0.5.5 卡形：ZoneSlot.AREA
     * NBT 不占格位〔ZoneStorage.set 官方 jar javap 实证；0.5.3 区卡占 SLOT_ZONE 格形态
     * 随宿主退役〕）/count=份数/order_id=派生单号。宿主物品缺注册（理论不可达=mandatory
     * 前置）=RuntimeException 显式炸（响面=捕获臂 entryGuard 节流 ERROR，禁静默跳菜）。
     */
    private static ItemStack buildOtcCard(UUID cardId, String otcOrderId, String dishKey, int count,
                                          RecipeNode recipe, List<Long> countertopPos,
                                          long execPosLong, boolean toFridge) {
        ItemStack card = new ItemStack(restockOrderItem());
        ItemStackHandler inventory = new ItemStackHandler(1);
        inventory.setStackInSlot(RestockOrderItem.SLOT_RECIPE, buildGuide(recipe));
        RestockOrderItem.setInventory(card, inventory);
        ZoneStorage.set(card, ZoneSlot.AREA, newZone(countertopPos));
        RestockOrderItem.setCount(card, count);
        CompoundTag tag = card.getOrCreateTag();
        tag.putUUID(HOST_TAG_ORDER_ID, cardId);
        tag.putString(TAG_OTC_ORDER_ID, otcOrderId);
        tag.putString(TAG_DISH, dishKey);
        tag.putLong(TAG_EXEC, execPosLong);
        if (toFridge) {
            tag.putBoolean(TAG_TO_FRIDGE, true);
        }
        return card;
    }

    /**
     * 预制快照卡构造（precookAudit ②产单消费；T5 乙丙 终态形）：格 0=立牌模板位原始指南栈
     * 全量 copy（乙——recipe_root 随卡实读：tryAddTemplate 模板栈含 CUSTOM_DATA/recipe_root，
     * 全量 copy=OTC DataCompat 与前置 ItemData 同用 vanilla tag 合并不互踩——Neo 同面申报；
     * 原五步翻译树 buildGuide 构造臂随翻译链退役）/zone=厨师备菜区并集 posLongs NBT（丙）/
     * count=绝对目标 N（055h 裁决口径——缺口由前置 deficit 自扣）/fork 键=TAG_DISH+TAG_PRECOOK
     * +order_id（fork 键面保持=线差申报）。guide 非 CookingGuideItem/无配方=拒绝（错误必须响
     * ——调用方枚举臂三重判据先滤，此为防御臂再响）。
     */
    @Nullable
    private static ItemStack buildPrecookCard(UUID cardId, String dishKey, ItemStack guide,
                                              List<Long> prepPosLongs, int count) {
        if (!(guide.getItem() instanceof CookingGuideItem)
                || CookingGuideItem.getRecipeRoot(guide).isEmpty()) {
            LOGGER.warn("[mrb] 预制卡构造拒绝（指南面非带配方烹饪指南）：dish={}", dishKey);
            return null;
        }
        ItemStack card = new ItemStack(restockOrderItem());
        ItemStackHandler inventory = new ItemStackHandler(1);
        inventory.setStackInSlot(RestockOrderItem.SLOT_RECIPE, guide.copy());
        RestockOrderItem.setInventory(card, inventory);
        ZoneStorage.set(card, ZoneSlot.AREA, newZone(prepPosLongs));
        RestockOrderItem.setCount(card, count);
        CompoundTag tag = card.getOrCreateTag();
        tag.putUUID(HOST_TAG_ORDER_ID, cardId);
        tag.putString(TAG_DISH, dishKey);
        tag.putBoolean(TAG_PRECOOK, true);
        return card;
    }

    /** 区构造（PointsetZone 程序生成——055-1201 宿主升版：0.5.5 卡形 zone=NBT 直存
     * 〔ZoneStorage.set 卡面键〕，ZoneDefinitionItem 区卡物品随宿主退役）。 */
    private static PointsetZone newZone(List<Long> positions) {
        PointsetZone zone = new PointsetZone();
        for (Long posLong : positions) {
            zone.add(BlockPos.of(posLong));
        }
        return zone;
    }

    /** 菜谱卡构造（recipe_root 经 CookingGuideItem.setRecipeRoot 公开写面——javap 实证）。 */
    private static ItemStack buildGuide(RecipeNode recipe) {
        ItemStack guide = new ItemStack(cookingGuideItem());
        CookingGuideItem.setRecipeRoot(guide, recipe.serializeNBT());
        return guide;
    }

    /** 宿主卡物品取面（注册表 id=jar assets 实证；缺注册=显式炸）。 */
    private static Item restockOrderItem() {
        return hostItem("restock_order");
    }

    private static Item cookingGuideItem() {
        return hostItem("cooking_guide");
    }

    private static Item hostItem(String path) {
        Item item = net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getValue(new ResourceLocation(HOST_MOD_ID, path));
        if (item == null || item == Items.AIR) {
            throw new IllegalStateException("前置物品缺注册（mandatory 前置异常面）: " + HOST_MOD_ID + ":" + path);
        }
        return item;
    }

    /**
     * 卡入核心空槽（旧 ForkOrderProcessor.insertPaper 换载体保形）+OTC 让位臂（T5 跃迁 Neo
     * 51c766d 同面——垫底语义从「整轮早退」（原 hasUnresolvedOtcCards 臂，随本批退役申报）
     * 收敛为槽位级让位：OTC 卡无空槽时让位一张 fork 预制卡原位替换（预制=可再生态，下圈
     * 巡检自动补产）；玩家原生卡（无 mrb 键）不可剥夺。无空槽可入=节流 WARN 后卡对象本圈
     * 丢弃（非滞留——OTC=纸在下圈重投、预制=立牌菜单在下圈重建自愈〔R3-fix 换源〕文案
     * 属实化）。被顶卡在途真取消（T2/F-9211——cancelInflight 双 Bus 重设计后生效）。
     * onContentsChanged→core.setChanged（前置匿名 handler）。
     */
    static boolean insertCard(ServerLevel level, RestaurantCoreBlockEntity core, ItemStack card,
                              String dishForLog) {
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            if (inventory.getStackInSlot(i).isEmpty()) {
                inventory.setStackInSlot(i, card);
                CardSpec spec = readCard(card);
                LOGGER.info("[mrb] 补货卡入核心槽 {}（{}）：otcOrderId={} dish={} cardId={}", i,
                        dishForLog, spec == null ? "?" : spec.otcOrderId(), dishForLog,
                        spec == null ? null : spec.cardId());
                return true;
            }
        }
        CompoundTag cardTag = card.getTag();
        boolean isOtcCard = cardTag != null && cardTag.contains(TAG_OTC_ORDER_ID)
                && !cardTag.getBoolean(TAG_PRECOOK);
        if (isOtcCard) {
            for (int i = 0; i < inventory.getSlots(); i++) {
                ItemStack current = inventory.getStackInSlot(i);
                CompoundTag curTag = current.getTag();
                if (curTag != null && curTag.getBoolean(TAG_PRECOOK)) {
                    // T2/F-9211：被顶卡在途真取消（双 Bus cancel——旧在途不再必然跑完）
                    UUID displaced = childIdOf(current);
                    if (displaced != null) {
                        cancelInflight(level, core, displaced);
                    }
                    inventory.setStackInSlot(i, card); // 原位替换（onContentsChanged→core.setChanged）
                    LOGGER.info("[mrb] OTC 捕获卡让位预制卡入核心槽 {}：dish={} 让位子单={}",
                            i, dishForLog, displaced);
                    return true;
                }
            }
        }
        String key = RuntimeState.shopKey(level.dimension().location().toString(),
                core.getBlockPos().asLong()) + "|card|card-slot-full";
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 核心槽满补货卡未入核（卡对象本圈丢弃非滞留；OTC=纸在下圈重投、"
                    + "预制=立牌菜单在下圈重建自愈〔R3-fix 换源〕）：dish={}", dishForLog);
        }
        return false;
    }

    /**
     * 按 OTC 单号取全部捕获卡面（OrderTranslator 幂等覆盖判消费——F-9211 逐菜粒度：
     * 首卡形态只看第一张=部分捕获重放被短路/面变误判根因，全扫返回=覆盖判与面变判据
     * 承载；预制卡不属本面）。查无=空表。T1/[1]：level+core=WARN 键前缀承载
     * （RuntimeState.shopKey 既有形）——expandCard covered 生产面判据（zone 缺整卡空表/
     * 坏子卡分句 WARN）经本面接线。
     */
    public static List<CardSpec> otcCardsOf(ServerLevel level, RestaurantCoreBlockEntity core,
                                            String otcOrderId) {
        String shopKey = RuntimeState.shopKey(level.dimension().location().toString(),
                core.getBlockPos().asLong());
        List<CardSpec> cards = new ArrayList<>();
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            // T-F9263：展开读面（复合卡=N 子条目 spec/单菜卡=单 spec——captureExec 幂等
            // covered 判与面变判据消费面保形）
            for (CardSpec spec : expandCard(level, shopKey, inventory.getStackInSlot(i))) {
                if (spec.isOtcCaptured() && otcOrderId.equals(spec.otcOrderId())) {
                    cards.add(spec);
                }
            }
        }
        return cards;
    }

    // ==== 撤卡（OrderTranslator.withdrawForMachine 消费——R18 配对腿 cancel 镜像）====

    /**
     * 按 OTC 原单号撤卡：逐卡 cancel 双 Bus 在途（source=卡 order_id——宿主入池键）+清槽。
     * 幂等（卡不在=零动作）；预制卡不属本面（otcOrderId 键缺=不匹配）。返回是否撤除。
     *
     * <p>T1/[1] 撤卡腿 childId 直读（R26 对称收口的<b>有意不对称面</b>）：复合卡逐槽
     * {@link #parseChildId}——凡 childId 可解析一律 cancel，<b>不问份数合法</b>（撤卡要
     * 取消覆盖面最大化，不是可产性——判据统一后份数坏条目会被 covered/产单判据排除而其
     * childId 不 cancel=撤卡残余在途〔旧 max(1) 时代产过单的存量卡撤卡漏取消〕，javadoc
     * 写明防后人「顺手统一」）；不可解析=warnThrottled withdraw-sub-no-dish「该子单在途
     * 可能漏取消」（对齐 Neo OtcRestockCards :517-527 同键名语义，跨线可 grep 对账 R10；
     * 解析边界四类 WARN 之四）。单菜卡路径=readCard→cardId→cancel 保形。</p>
     */
    public static boolean withdrawCards(ServerLevel level, RestaurantCoreBlockEntity core,
                                        String otcOrderId) {
        boolean removed = false;
        String shopKey = RuntimeState.shopKey(level.dimension().location().toString(),
                core.getBlockPos().asLong());
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            CompoundTag tag = stack.getTag();
            if (tag == null || !tag.contains(TAG_OTC_ORDER_ID) || tag.getBoolean(TAG_PRECOOK)
                    || !otcOrderId.equals(tag.getString(TAG_OTC_ORDER_ID))) {
                continue; // 非 OTC 捕获卡/预制卡/异单=跳过（复合卡同键同摘=一张）
            }
            if (isCompositeForm(tag)) {
                // 逐子单 childId 直读 cancel（撤卡取消覆盖面最大化=T1 撤卡腿语义，见 javadoc）
                ItemStackHandler inv = RestockOrderItem.getInventory(stack);
                for (int s = RestockOrderItem.SLOT_RECIPE; s < inv.getSlots(); s++) {
                    ItemStack guide = inv.getStackInSlot(s);
                    if (guide.isEmpty()) {
                        continue; // 空槽=结构常态（尾格空载/未满卡——静默跳过，W4 落档同形）
                    }
                    CompoundTag sub = guide.getTag();
                    if (sub == null) {
                        // T8/F-9332 行为对齐（非空无 tag 槽=登记病灶静默吞臂拆出——数据缺陷信号
                        // 禁与空槽同臂静默；节流 WARN 与 childId 不可解析同族键面分句；该子单
                        // 在途可能漏取消=观测面如实申报；真机破坏路径复核未结=随批登记面）
                        warnThrottled(level, shopKey + "|withdraw-sub-no-tag",
                                "复合卡子条目非空无 tag（数据缺陷信号——该子单在途可能漏取消）：parent={} slot={}",
                                otcOrderId, s);
                        continue;
                    }
                    UUID child = parseChildId(sub);
                    if (child == null) {
                        warnThrottled(level, shopKey + "|withdraw-sub-no-dish",
                                "复合卡子条目 childId 不可解析（键缺/错型/串坏），该子单在途可能漏取消：parent={} slot={}",
                                otcOrderId, s);
                        continue;
                    }
                    cancelInflight(level, core, child);
                }
            } else {
                CardSpec spec = readCard(stack);
                cancelInflight(level, core, spec == null ? null : spec.cardId());
            }
            inventory.setStackInSlot(i, ItemStack.EMPTY);
            removed = true;
        }
        if (removed) {
            core.setChanged();
            LOGGER.info("[mrb] 补货卡撤除（先毁 fork 侧再走 OTC 销毁）：otcOrderId={}", otcOrderId);
        }
        return removed;
    }

    /**
     * 按 OTC 单号刷新在卡面（D-11 面变保卡 2026-12-03——OrderTranslator captureExec
     * faceChanged 臂消费，对齐 Neo OrderTranslator 单菜幂等臂/复合对称半边刷新形）：
     * 逐卡 TAG_EXEC/TAG_TO_FRIDGE 刷到本口（夹→台搬运幂等不重建——卡与在途烹饪保留只刷
     * 执行位；F-9174 全撤重建形态随拍板退役）。选卡判据=withdrawCards 同款（复合卡同键
     * 同刷=一张——卡级键全子条目生效）；刷新写形与 buildOtcCard/buildCompositeCard 对称
     * （toFridge false=键缺）。逐卡 INFO 留痕（刷新是行为变更，须可对账）；幂等（无在卡
     * =零动作不 setChanged）。
     */
    public static void refreshCardFaces(RestaurantCoreBlockEntity core, String otcOrderId,
                                        long execPosLong, boolean toFridge) {
        boolean refreshed = false;
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            CompoundTag tag = stack.getTag();
            if (tag == null || !tag.contains(TAG_OTC_ORDER_ID) || tag.getBoolean(TAG_PRECOOK)
                    || !otcOrderId.equals(tag.getString(TAG_OTC_ORDER_ID))) {
                continue; // 非 OTC 捕获卡/预制卡/异单=跳过（复合卡同键同刷=一张）
            }
            tag.putLong(TAG_EXEC, execPosLong);
            if (toFridge) {
                tag.putBoolean(TAG_TO_FRIDGE, true);
            } else {
                tag.remove(TAG_TO_FRIDGE); // false=键缺（buildOtcCard/buildCompositeCard 写形对称）
            }
            refreshed = true;
            LOGGER.info("[mrb] 补货卡面刷新（夹→台搬运幂等不重建）：otcOrderId={} exec={} toFridge={}",
                    otcOrderId, execPosLong, toFridge);
        }
        if (refreshed) {
            core.setChanged();
        }
    }

    /**
     * 双 Bus 在途 cancel（T-F9263 批对齐 Neo cancelBoth——F-9211 重设计回植断根：池键=
     * request.id〔randomUUID，0.5.3 CookingRequest 池面〕而本方法入参 source=childId——
     * 旧直调 cancel 按 source 匹配 RequestPool.remove 的 Entry.id 恒 miss=撤卡取消系统性
     * 空转。现按 source 扫池收集真实池键再逐 id 取消（前置 CancelRestaurantOrderMessage
     * 按 Entry.id=公开原生 id 通道同型）；先收集后取消=getEntries 活列表迭代中 remove 防
     * CME。restaurant 键取核心店；店关窗 null=跳过 cancel 只摘卡——F-8299 口径不变。
     * 生效取消数 INFO 留痕（取消是行为变更，须可对账）。
     */
    private static void cancelInflight(ServerLevel level, RestaurantCoreBlockEntity core,
                                       @Nullable UUID source) {
        if (source == null || core.getRestaurant() == null) {
            return;
        }
        UUID restaurantUuid = core.getRestaurant().uuid();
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
        if (!cookingIds.isEmpty() || !servingIds.isEmpty()) {
            LOGGER.info("[mrb] 在途请求取消：source={} cooking={} serving={}",
                    source, cookingIds.size(), servingIds.size());
        }
    }

    // ==== 圈末巡检职（机制 6 ⑬载体迁移——LedgerReconciler.runPrecookAudit 接缝调入；
    // T5 2026-12-08 一次性跃迁 Neo 51c766d 终态：055h 备菜阈值语义+小修批 乙丙 产卡形态，
    // 禁 27acd8a/9410dec 中间态绕行=派遣书申报面）====

    /** 备菜区并集容器项（丙——posLong+已解析 MaidStorage 项，①盘点活读与②产卡区共用一份解析）。 */
    private record UnionContainer(long posLong, IMaidStorage storage) {
    }

    /** 备菜区并集缓存条目（区面指纹+并集+建时刻；跨存档 gameTime 倒退由读面 now>=builtAt 守卫自愈）。 */
    private record PrepZoneCache(int faceHash, java.util.List<UnionContainer> containers, long builtAt) {
    }

    /**
     * 备菜区并集缓存（店键→上次并集——丙 层②指纹对比载体；R14 静态可变字段=RuntimeState
     * 类注豁免清单在案登记〔暂态派生缓存非跨存档状态，丢失=一次全扫重建〕；失效写口=
     * {@link #invalidateChefPrepZoneCache}，读口={@link #chefPrepZoneContainers}）。
     */
    private static final Map<String, PrepZoneCache> PREP_ZONE_CACHE = new HashMap<>();

    /** 备菜区并集低频兜底重建窗（丙 层③——1200t=2×巡检圈；区内容器增减不改区面指纹，靠本窗兜底重扫。窗必须严格大于审计间隔 600t 才可能命中：600t 同拍曾致命中臂恒 miss（R1 [1]——命中判据严格 <）；容器增减兜底感知延迟 ≤1200t=旧 600t 设计意图的放宽（性能换新鲜度的明示取舍）。 */
    private static final long PREP_ZONE_RESCAN_TICKS = 1200L;

    /**
     * 备菜区并集缓存失效（丙 层①事件驱动——ZoneSelectionSlotForceMixin 画区完成 TAIL 单点
     * 调入（T1 落位后接线；接线前失效面=1200t 兜底窗+RuntimeState clear 换实例整清承载=
     * 派遣书申报面），厨师执照画区（WORK/STORAGE/PREP 任一段）后下一巡检圈即按新区重建；
     * 全局清=画区罕见事件，代价=各店一次全扫，方向性无害）。 */
    public static void invalidateChefPrepZoneCache() {
        PREP_ZONE_CACHE.clear();
    }

    /**
     * 厨师执照备菜区可插容器并集（丙 区域源——按店找绑店厨师执照女仆
     * （{@link OtcFaces#findBoundChefs}——R1-fix T2 换源=本维全实体枚举×执照绑店筛，
     * 位置无关）→逐只 CHEF_INFO.prepZone（ChefScheduler.getPrepZone 0.5.5-1.20.1 官方 jar
     * javap 实证——执照空=null）→区内 MaidStorageRegistry.tryGetAt 命中位去重合集
     * （通用判定与前置 RestockOrderProcessor.collect 同源——容器点位直写卡区，128 闸自然
     * 满足=槽 1 决策 b）。性能三层：①画区完成钩子失效（{@link #invalidateChefPrepZoneCache}）；
     * ②区面指纹=chefs uuid 全集+逐 chef AbstractZone.REGISTRY.serialize(prep).hashCode()
     * （序列化内容 hash——禁对象身份，摘戴执照替换 CHEF_INFO 对象不误判=计划书风险区条款；
     * 指纹含 chef 全集=厨师增减/换执照绑店即变）一致且 1200t 窗内=复用缓存零容器扫描；
     * ③1200t 兜底重扫（容器增减不改区面指纹的兜底层；窗=2×巡检圈，必须严格大于审计间隔
     * 600t 才可能命中——600t 同拍曾致命中臂恒 miss〔R1 [1]〕）。修后收益边界（如实申报）：
     * 命中圈省容器扫描段（scanChefPrepZoneContainers+区遍历+去重表+预算内 tryGetAt），
     * 实体枚举+指纹计算仍每圈跑（指纹输入=chefs 集合+区面 serialize，必须先枚举实体才能
     * 算指纹）。宿主差申报：店键=RuntimeState.shopKey（fork 治理面键形，Neo 同名静态——
     * 键面单源一致）。
     */
    private static java.util.List<UnionContainer> chefPrepZoneContainers(ServerLevel level,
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
     * 降级，预算单源={@link OtcFaces#WAITER_ZONE_SCAN_BUDGET}；pos 去重=LinkedHashMap 保首见
     * 稳定序）。错误必须响面=超预算 WARN；执照在而 PREP 行未画=null=设计内常态静默
     * （厨师执照三段可空，无区女仆无备菜区可扫）。
     */
    private static List<UnionContainer> scanChefPrepZoneContainers(ServerLevel level,
            List<EntityMaid> chefs) {
        LinkedHashMap<Long, UnionContainer> seen = new LinkedHashMap<>();
        for (EntityMaid chef : chefs) {
            AbstractZone prep = ChefScheduler.getPrepZone(chef);
            if (prep == null) {
                continue;
            }
            if (prep.size() > OtcFaces.WAITER_ZONE_SCAN_BUDGET) {
                // 0L 哨兵=F-9305 家族先例（R1-fix 2026-12-08 综合判断书-R1 主题 E/[4]——原键嵌
                // 厨师实时坐标=每走一格新键，throttleAt 无逐键淘汰面无界增长，F-7988 同族第三犯
                // 收口；maid UUID+prep.size() 已进下方 detail 不丢定位信息）
                warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                0L) + "|card|prep-zone-oversize",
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
     * RestockOrderProcessor.count 同原语；ingredient=指南自身 recipe ingredient
     * 〔guideOutputId 判据同链——dishId 非空⇒ingredient 非空〕，与前置 process 读数零口径
     * 分叉；纯读面零 EXTRACT=DS I-4 禁取半边不变）。
     */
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
            cancelInflight(level, core, childId);
        }
        LOGGER.info("[mrb] 预制卡备菜区变更撤旧卡（区跟随拍板：撤旧产新，本圈按当前并集补产）：子单={} dish={}",
                childId, safeTargetId(card));
    }

    /**
     * 指南成品菜 id 读（乙 收录/盘点判据面——recipe_root ingredient 首样品注册键；无配方/空
     * ingredient=null）。RestockOrderItem.getTarget 同构面但 target 只回栈，此处直接判 id
     * 免建栈（Neo guideOutputId 同面直迁）。
     */
    @Nullable
    private static String guideOutputId(ItemStack guide) {
        Ingredient ingredient = CookingGuideItem.getRecipeIngredient(guide);
        ItemStack[] items = ingredient == null ? new ItemStack[0] : ingredient.getItems();
        return items.length > 0 ? BuiltInRegistries.ITEM.getKey(items[0].getItem()).toString() : null;
    }

    /**
     * 卡面成品菜 id 读（预制盘点/日志自证——格 0 指南成品判据；读不出=null）。读面走
     * {@link RestockOrderItem#getInventory} 重建 handler（宿主公开 API，无直写面）。
     * （线差申报：fork 卡另有 TAG_DISH 快照键供心跳对账/垫底识别面，盘点判据以指南活读
     * 单源=「手持 GUI 换指南后读面不错位」为反例的 Neo 语义不适用——fork 换指南=捕获重放
     * 重建卡整卡面变刷新臂承载，双源并存在案。） */
    @Nullable
    private static String cardTargetId(ItemStack card) {
        ItemStack guide = RestockOrderItem.getInventory(card).getStackInSlot(RestockOrderItem.SLOT_RECIPE);
        return guide.isEmpty() ? null : guideOutputId(guide);
    }

    /** 日志用菜 id（null 安全）。 */
    private static String safeTargetId(ItemStack card) {
        String id = cardTargetId(card);
        return id == null ? "?" : id;
    }

    /** 预制卡核销（圈末巡检履约完成臂——摘卡+cancel 在途；Neo retirePrecookCard 同面直迁，撤卡动作与旧内联臂同形）。 */
    private static void retirePrecookCard(ServerLevel level, RestaurantCoreBlockEntity core,
            int slot, ItemStack card) {
        core.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
        core.setChanged();
        UUID childId = childIdOf(card);
        if (childId != null) {
            cancelInflight(level, core, childId);
        }
        LOGGER.info("[mrb] 预制卡履约核销（存量达标）：子单={} dish={}",
                childId, safeTargetId(card));
    }

    /** 卡面子单 UUID 读（fork 键面——TAG 携带 order_id UUID；缺键=null）。 */
    @Nullable
    private static UUID childIdOf(ItemStack card) {
        CompoundTag tag = card.getTag();
        return tag != null && tag.hasUUID(HOST_TAG_ORDER_ID) ? tag.getUUID(HOST_TAG_ORDER_ID) : null;
    }

    /**
     * 预制补货圈末巡检（退役前 ForkOrderProcessor.precookAudit 补货卡等价承载；T5 2026-12-08
     * 一次性跃迁 Neo 51c766d 终态=055h D-新⑤⑦ 全局阈值+核心级单卡互斥+小修批 乙丙 产卡
     * 形态回归修复，禁 27acd8a/9410dec 中间态绕行=派遣书申报面）：①在卡盘点（判据钉①
     * 「核心已有任意预制卡」判定面=TAG_PRECOOK fork 键面单源〔TAG_PRECOOK 写入点唯一=
     * buildPrecookCard，玩家原生卡无键零误伤，参照源 0.5.5/1.3.6 零命中 mrb 键——R18 既有
     * 实证面〕；履约完成=存量达全局阈值 stock≥N 或卡面目标达成 stock≥卡面 count〔055h
     * R1-fix/F-9382——阈值上调后旧卡随自身履约退役、下圈按新阈值重建；「卡面 count=绝对
     * 目标」用户裁决语义不变，卡面值=该卡正在追赶的目标〕→核销摘卡+cancel——T2/F-9211：
     * 在途期间卡留存核心槽，前置 deficit≤0 不追加=零过度产；阈值关 N≤0=全核销（上移到
     * 卡形判读后，含坏卡——F-9383-2.2）；坏卡观测待清理且占槽堵产单；滞留卡（存活未达标且
     * 零在途）=节流 WARN 观测〔F-9383-2.1——前置静默拒绝全程可见，裁定观测不退役：retire
     * 后下圈同菜重建占回互斥槽=纯 churn〕；②缺口产单（快照卡：区=厨师执照备菜区并集
     * 〔2026-12-07 丙 换源——原冰箱位集退役〕；SCHED_AUTO_PRE_COOKING 闸保持+全局备菜阈值
     * N>0 双闸+核心无任意预制卡闸；按立牌模板位原始指南栈（乙 直读——收录判据三重=非空+
     * 带配方（getRecipeRoot 非空）+OTC 营养判定（ORDER_GENERATION 与 OTC 收录同源）=
     * 「立牌同一条路」用户 2026-12-07 确认；原生陈列模板（非指南）不备=OTC 陈列语义保持；
     * 去重按菜粒度 guideOutputId，板格收录序=玩家摆板可见确定性序）枚举序找第一个「库存&lt;N」
     * 菜产一张（数量=绝对目标 N——用户 2026-12-06 裁决口径，缺口由前置 deficit 自扣搬运；
     * 每圈至多一张——D-新⑦ 硬约束「核心内同时最多一张预制卡」；〔旧口径否决注记：计划书
     * D-新⑦ 字面「min(N−库存,上限)」系起草时沿袭 0.5.3 旧语境的表述歧义——喂缺口会使库存
     * 收敛于 N−stock₀ 且核销闸 stock>=N 失效，已按裁决废弃=R9 绝对目标口径〕）；区空集/
     * 超上限=节流 WARN；立牌无收录菜=节流 WARN（观测面——原 targets 恒空静默早退升响，
     * fork R9 同病面同修）；收录菜无带配方指南=不备（OTC 原生陈列语义）节流 WARN；静默臂
     * 观测面挂 debugThrottled verbose 门。垫底=insertCard 让位臂承载（OTC 先行；被顶预制卡
     * cancel 在途真取消〔F-9211〕——原 hasUnresolvedOtcCards 整轮早退臂随让位臂退役申报：
     * 垫底语义从「整轮跳过」收敛为「槽位级让位」，OTC 卡在无空槽时才顶替预制卡=行为面
     * 更精细，与 Neo 51c766d 同形）。
     *
     * <p>宿主差申报（T5 落码定）：①阈值读点=板 BE 开关组（{@link ScheduleBoardBlockEntity#
     * stockThresholdOf}——T4 落位面；Neo=machine.getData(SHOP_RULES).stockThreshold() 附件面，
     * Neo ShopRules 附件载体 forge 缺席=既有宿主差）；②甲乙丙语义外 fork 键面保持=预制卡
     * 仍写 TAG_DISH 快照（心跳对账/垫底识别面消费）+cardId=HOST_TAG_ORDER_ID（Neo childId=
     * ORDER_ID_TAG 同槽键名差——fork 键常量面）；③ledger 形参保留（钉AUDIT-接缝签名零随动；
     * 本批后本类 ledger 生产读面=0——Neo 同批申报，countOfKind 裁撤随批落 ItemLedger/
     * ShopLedger/Wp4）；④枚举序=board.getItems() 板格收录序（乙 换源后 targets 枚举序退役=
     * PrecookTargets 附件本体与注册保留零 API 变更〔Wp4 钉面不动〕，precookAudit 消费面
     * 退役=Neo R3-fix 同构申报）。</p>
     */
    public static void precookAudit(ServerLevel level, RestaurantCoreBlockEntity core,
                                    OrderMachineBlockEntity machine, ShopLedger ledger) {
        if (core.getRestaurant() == null) {
            debugThrottled(level, machine.getBlockPos().asLong(), "v-no-restaurant",
                    "预制巡检店归属缺失（防御闸）：machine={}", machine.getBlockPos().toShortString());
            return;
        }
        // D-新⑥ 全局备菜阈值（055h/T4 落位面——宿主差申报=板 BE 读点，见方法 javadoc）
        int threshold = ScheduleBoardBlockEntity.stockThresholdOf(level, machine.getBlockPos());
        // 丙 区域源（2026-12-07 换源——原冰箱位集两行退役）：厨师执照备菜区并集（缓存+指纹
        // +1200t 三层降频见 chefPrepZoneContainers；ledger fridgeKey 读面随区退役）
        List<UnionContainer> prepContainers = chefPrepZoneContainers(level, core, machine);
        List<Long> prepPosLongs = new ArrayList<>();
        for (UnionContainer container : prepContainers) {
            prepPosLongs.add(container.posLong());
        }
        // 并集可用闸（非空∧≤128）：①盘点 stock 活读与决策 c 区跟随比对共用（不可用=不判
        // 不撤不产，卡留存+②闸 WARN 承载观测——禁 chef 暂时缺席误核销/误撤）
        boolean prepZoneUsable = !prepContainers.isEmpty() && prepContainers.size() <= MAX_ZONE_SIZE;
        // ①在卡盘点（判据钉①=TAG_PRECOOK fork 键面单源逐卡核销——履约完成=存量达标；
        // hasLivePrecookCard=核心尚存任意预制卡〔含坏卡占槽〕——单卡互斥闸面）
        var inventory = core.getInventory();
        boolean hasLivePrecookCard = false;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack card = inventory.getStackInSlot(i);
            CompoundTag rawTag = card.getTag();
            if (rawTag == null || !rawTag.getBoolean(TAG_PRECOOK)) {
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
                warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                core.getBlockPos().asLong()) + "|card|precook-bad-card",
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
                if (stock != null && inflightOfSource(level, core.getRestaurant(),
                        childIdOf(card)) == 0) {
                    warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                    core.getBlockPos().asLong()) + "|card|precook-stalled",
                            "在卡预制卡零在途且库存未达标（前置持续拒绝=原料/投放面卡死，或交付间隙偶发一响）：dish={} stock={} 卡面目标={} 全局阈值={}",
                            dishId, stock, cardTarget, threshold);
                }
            }
        }
        // D-10 排班分线闸（2026-12-03 拍板「只停新单」——①盘点核销臂前置不受影响：在卡留存
        // 照核销腾槽，关闸只停缺口补产，开关重开后下圈自动补产；R18 闸判据单源，锚=打单机位；
        // R3-fix 观测面=verbose 门）
        if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level, machine.getBlockPos(),
                ScheduleBoardBlockEntity.SCHED_AUTO_PRE_COOKING)) {
            debugThrottled(level, machine.getBlockPos().asLong(), "v-switch-off",
                    "排班表备菜开关关=本圈不产新预制单（在卡盘点核销臂不受影响，开关重开后下圈自动补产）");
            return;
        }
        // D-新⑦ 双闸：全局备菜阈值 N>0+核心无任意预制卡（判据钉①——单卡互斥硬约束；
        // N=0 的在卡清场由①盘点臂先行承接；R3-fix 观测面=verbose 门——原「常态闸静默，
        // 非错误不 WARN」自认面按「错误必须响」清偿：用户设了 N 而产单不动的排障场景该闸
        // 必可观测）
        if (threshold <= 0 || hasLivePrecookCard) {
            debugThrottled(level, machine.getBlockPos().asLong(), "v-gate-idle",
                    "备菜产单闸未开本圈产单跳过：threshold={} hasLivePrecookCard={}",
                    threshold, hasLivePrecookCard);
            return;
        }
        if (prepContainers.isEmpty() || prepContainers.size() > MAX_ZONE_SIZE) {
            warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                            core.getBlockPos().asLong()) + "|card|precook-bad-zone",
                    "厨师备菜区并集空集/超上限 {}（无绑店厨师执照女仆/备菜区未画/区无可插容器——区卡不产请求），本圈预制产单跳过：size={}",
                    MAX_ZONE_SIZE, prepContainers.size());
        } else {
            // 乙 直读立牌 BE 模板位原始指南栈（2026-12-07 换源——裸 Item 翻译链/五步翻译树
            // 退役：收录判据三重=非空+带配方+OTC 营养判定（ORDER_GENERATION 与 OTC 收录
            // 同源）=「立牌同一条路」；原生陈列模板（非指南）不备=OTC 陈列语义保持；去重按
            // 菜粒度 guideOutputId（板格收录序=玩家摆板可见确定性序））
            long boardPosLong = boundBoardPos(level, machine);
            if (boardPosLong == Long.MIN_VALUE
                    || !(level.getBlockEntity(BlockPos.of(boardPosLong)) instanceof BoardBlockEntity board)) {
                // R3-fix 观测面文案保持（无绑定立牌=OTC 原生 ensureBoundBoard 200t 重绑自愈；
                // 载体差申报=反射 ensureBoundBoard（fork 既有探针）vs Neo OtcBoardBridge
                // .boundBoardOf——同一 OTC 原生绑定语义两载体）
                warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                core.getBlockPos().asLong()) + "|card|precook-no-menu",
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
                        warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                        core.getBlockPos().asLong()) + "|card|precook-no-guide",
                                "立牌收录菜无一带配方指南（原生陈列不参与备菜），本圈预制产单跳过——立牌摆上带配方指南后下圈自动补产");
                    } else {
                        warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                                        core.getBlockPos().asLong()) + "|card|precook-no-menu",
                                "绑定立牌无收录菜（立牌空/营养门全拒），本圈预制产单跳过——立牌摆上带配方指南后下圈自动补产");
                    }
                } else {
                    // 按板格收录序找第一个「库存<N」菜产一张（每圈至多一张——D-新⑦ 单卡互斥）
                    for (Map.Entry<String, ItemStack> entry : guidedDishes.entrySet()) {
                        String dishId = entry.getKey();
                        ItemStack guide = entry.getValue();
                        int stock = countDishStock(level, prepContainers,
                                CookingGuideItem.getRecipeIngredient(guide));
                        // 「库存<N」判据=gap 端口单点（demand=全局阈值 N、inflight 空表——gaps
                        // 非空⇔stock<N，缺口值即 N−库存）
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
                        // 目标值）；setCount 另有 4096 clamp 面兜底。〔旧口径否决注记见方法 javadoc。〕
                        ItemStack card = buildPrecookCard(UUID.randomUUID(), dishId, guide, prepPosLongs,
                                threshold);
                        if (card != null) {
                            insertCard(level, core, card, dishId);
                        }
                        break; // D-新⑦ 单卡互斥：每圈至多产一张
                    }
                }
            }
        }
    }

    /**
     * 在途聚合（宿主 RestockOrderProcessor.inflight 同构改面——按 source 计）：烹饪池=根
     * 份数+绑定送达面已取数；送达池=按源匹配加请求量。预制核销缺口算式消费（OTC 卡缺口
     * 归宿主——本面 fork 侧唯一 inflight 读点）。
     */
    private static int inflightOfSource(ServerLevel level, RestaurantKey restaurant,
                                        @Nullable UUID source) {
        if (source == null) {
            return 0;
        }
        int total = 0;
        RequestPool<CookingRequest> cooking = CookingRequestBus.getInstance(level).pool(restaurant.uuid());
        if (cooking != null) {
            for (RequestPool<CookingRequest>.Entry entry : cooking.getEntries()) {
                CookingRequest request = entry.getRequest();
                if (!source.equals(request.source)) {
                    continue;
                }
                total += request.root.getCount();
                if (request.boundRequest != null) {
                    for (ServingRequest.Source served : request.boundRequest.sources) {
                        total += served.count();
                    }
                }
            }
        }
        RequestPool<ServingRequest> serving = ServingRequestBus.getInstance(level).pool(restaurant.uuid());
        if (serving != null) {
            for (RequestPool<ServingRequest>.Entry entry : serving.getEntries()) {
                ServingRequest request = entry.getRequest();
                if (source.equals(request.source)) {
                    total += request.count;
                }
            }
        }
        return total;
    }

    // ==== 立牌桥查表（捕获建卡的菜谱装载面——五拍板④定位）====

    /**
     * 按菜查立牌指南 recipe_root：订单来源打单机→OTC 原生绑定立牌（ensureBoundBoard 反射
     * 直调）→templates 内 CookingGuideItem 成品匹配→RecipeNode。查无（无绑定立牌/无该菜
     * 指南/反射漂移）=null（捕获臂 no-guide WARN 面）。
     */
    @Nullable
    public static RecipeNode findGuideRecipe(ServerLevel level, OrderMachineBlockEntity machine,
                                             String dishKey) {
        long boardPosLong = boundBoardPos(level, machine);
        if (boardPosLong == Long.MIN_VALUE
                || !(level.getBlockEntity(BlockPos.of(boardPosLong)) instanceof BoardBlockEntity board)) {
            return null;
        }
        ResourceLocation dishId = ResourceLocation.tryParse(dishKey);
        if (dishId == null) {
            return null;
        }
        Item dish = BuiltInRegistries.ITEM.get(dishId);
        for (ItemStack template : board.getItems()) {
            if (!(template.getItem() instanceof CookingGuideItem)) {
                continue;
            }
            Ingredient product = CookingGuideItem.getRecipeIngredient(template);
            if (product == null) {
                continue;
            }
            for (ItemStack sample : product.getItems()) {
                if (!dish.getDefaultInstance().isEmpty() && sample.getItem() == dish) {
                    CompoundTag root = CookingGuideItem.getRecipeRoot(template);
                    return root.isEmpty() ? null : RecipeNode.fromNBT(root);
                }
            }
        }
        return null;
    }

    /**
     * OTC 原生绑定立牌定位（私有 ensureBoundBoard 反射直调——绑定+200t 重扫缓存全 OTC
     * 原生语义继承；返回宿主 Long.MIN_VALUE 哨兵=无绑定）。反射漂移=缓存置空+节流 WARN
     * （OtcFaces fridgeUpper 同形漂移面），禁静默装无立牌。
     */
    private static long boundBoardPos(ServerLevel level, OrderMachineBlockEntity machine) {
        try {
            Method method = boundBoardMethod;
            if (method == null) {
                method = OrderMachineBlockEntity.class.getDeclaredMethod("ensureBoundBoard",
                        ServerLevel.class);
                method.setAccessible(true);
                boundBoardMethod = method;
            }
            return (Long) method.invoke(machine, level);
        } catch (Throwable t) {
            boundBoardMethod = null;
            warnThrottled(level, RuntimeState.shopKey(level.dimension().location().toString(),
                    machine.getBlockPos().asLong()) + "|board-reflection",
                    "立牌绑定反射漂移（OTC 私有 ensureBoundBoard 不可调），该机查表面跳过：machine={}",
                    machine.getBlockPos().toShortString());
            return Long.MIN_VALUE;
        }
    }

    // ==== 配方树构建（旧 ForkOrderProcessor 五步翻译原样迁移——2026-12-08 T5 乙 换源随批
    // 退役：预制产单枚举面改直读立牌 BE 模板位原始指南栈（board.getItems()），指南栈自带
    // recipe_root 随卡，五步翻译树/CookCapabilityRegistry 查配方臂零消费面=整段退役申报；
    // Neo 同面=R3-fix 裸 Item 翻译链退役同构）====

    // ==== 告警节流（F-9044 同构——RuntimeState.shouldLog，禁自造静态时间戳）====

    private static void warnThrottled(ServerLevel level, String key, String format, Object... args) {
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }

    /**
     * verbose 档静默臂观测行（R3-fix 静默分支群清偿同面直迁——T5 乙丙 观测面：GlobalConfig
     * .verboseLog 门+1200t 节流+INFO 级 [verbose] 前缀，quiet 档零开销；键族复用 warnThrottled
     * 的 |card| 族，per-item 面 cause 携 dishId 分槽防互吞）。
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

    // ==== 圈末重投臂（T-F9263 用户裁必做）====

    /**
     * 圈末重投（F-9263——巡检圈扫「在架订单纸 foods×核心捕获卡」差集补齐）：捕获不完整
     * 面（立牌后补指南 no-guide 跳菜/首卡入槽失败滞留）的巡检补齐——执行位在架纸（操作
     * 台槽 0/挂单夹）逐张重调捕获入口：captureExec 幂等 only-missing 只补缺菜=差集判
     * 单源零复制（完全覆盖=零动作臂原生承载）；复合卡子条目追加=柔性槽无空格面；首卡
     * 滞留=insertCard 空槽查格承载（用户裁「查空格」语义）。复捕事实源=纸在架
     * （ledger-sec-neo-capacity F-9263 修复候选原文）。闸=配对门（captureExec 内既有
     * 全桥总开关——非预烹饪线不带 SCHED 闸）。
     *
     * <p>计数申报（R2 [1] 连带观测收口）：replayed=重放产生核心侧变化（刷新或补建）——
     * faceChanged 纯刷新轮亦计（captureExec 聚合返回「核心侧变化」契约内语义）；INFO
     * 「圈末重投臂（差集补齐）」标签在纯刷新轮字面过宽=知情接受（计数不修，标签失真以
     * 本申报消歧）。</p>
     */
    public static void reinvestAudit(ServerLevel level, RestaurantCoreBlockEntity core,
                                     OrderMachineBlockEntity machine, ShopLedger ledger) {
        if (core.getRestaurant() == null) {
            return;
        }
        int replayed = 0;
        for (Long posLong : ledger.positionsOfKind(OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey())) {
            BlockPos pos = BlockPos.of(posLong);
            if (!level.isLoaded(pos)) {
                continue; // F-7977 纯查询闸
            }
            if (level.getBlockEntity(pos) instanceof cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity
                    && OrderTranslator.captureAtCounter(level, pos)) {
                replayed++;
            }
        }
        // 挂单夹面：夹上纸（storeOne 捕获后滞留差集）重放=captureAtClip 幂等
        // （面变/幂等判由 captureExec 承载，本臂只对「夹纸现存」重放）
        for (BlockPos pos : clipPositions(level, machine)) {
            if (level.getBlockEntity(pos) instanceof com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity clip
                    && !clip.isEmpty()
                    && OrderTranslator.captureAtClip(level, clip.content(), pos)) {
                replayed++;
            }
        }
        if (replayed > 0) {
            LOGGER.info("[mrb] 圈末重投臂（差集补齐）：replayed={} core={}", replayed,
                    core.getBlockPos().toShortString());
        }
    }

    /**
     * 店内挂单夹位发现（重投臂夹面——W1 换段 2026-12-08 换源：绑店侍者执照工作区腿
     * 〔findBoundWaiter→waiterWorkZone 两步解析=Neo 工作区批 C-4/R1-fix T1 1c 同面，
     * 原店机锚店界圆 shopZoneOf 扫描随自动圈废弃退役〕；无绑店侍者/执照区未画=空表=
     * 重投夹腿本圈跳过，captureExec 捕获臂自愈承载）。复捕对象=执照工作区内夹全量。
     */
    private static List<BlockPos> clipPositions(ServerLevel level, OrderMachineBlockEntity machine) {
        List<BlockPos> out = new ArrayList<>();
        EntityMaid boundWaiter = OtcFaces.findBoundWaiter(level, machine);
        if (boundWaiter == null) {
            return out;
        }
        AbstractZone zone = OtcFaces.waiterWorkZone(boundWaiter);
        if (zone == null) {
            return out;
        }
        for (BlockPos pos : zone) {
            if (level.isLoaded(pos)
                && level.getBlockEntity(pos) instanceof com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity) {
                out.add(pos.immutable());
            }
        }
        return out;
    }
}
