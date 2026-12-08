package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.CountertopAutomationApi;
import cn.breezeth.ordertocook.block.TakeoutBagBlock;
import cn.breezeth.ordertocook.block.entity.TakeoutBagBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.TakeoutBagItem;
import cn.breezeth.ordertocook.registry.ModBlocks;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderReroute;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.maid.WaiterScheduler;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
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
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者打包/送包裹行为（T-F9259 腿①线——真机清偿批 2026-12-03：Neo c88f099 WP6 铃单
 * 线件同形回植；<b>②线外卖塞站腿同日落位（R2-fix 主题 G——Neo e6a9121 差值回植，判据=
 * NBT {@code Delivery} 单源，OTC 1.3.6 树 OrderGenerator:58/:103 产单侧 putBoolean+
 * TakeoutBoxBlockEntity:69 PLATE 拒外卖单=PACK 唯一出口+:137-138 袋白名单携带 Delivery
 * 反编译实证）</b>）。挂载=TaskWaiterMixin 追加进前置 createBrainTasks；基类=前置
 * MaidCheckRateTask（节流+60t 行为时长随前置惯例）。护栏=T1+R3fix 五覆写 catch(Throwable)
 * （checkExtraStartConditions/start/canStillUse/tick/stop=vanilla Behavior 直调面全枚举）
 * +送达守恒 finally（F-7974 族——崩服级链闭合=五覆写全护，与 PIN-GUARD 5..5 锚一致）。
 *
 * <p>四腿单循环（前置池拉惯例；leg/targetPos/orderId 实例字段跨 tick 承载在途腿态
 * ——安全性前提=createBrainTasks 每女仆新建实例〔TaskWaiterMixin 注入口实证〕，
 * 非无状态共享；腿=target 每拍由探针重推）：</p>
 * <ol>
 * <li><b>DELIVER</b>：女仆已持铃单袋（托管在册={@link PlayerOrderPayment#isActivePackage}
 *     单源识别）→走买家选点（袋 NBT delivery_pos x/z+heightmap 解 y——OTC 原生同式
 *     TakeoutBagItem:873；x/z 精确判型={@link #deliveryPosUsable}（T5/F-8261 坏档静默装
 *     0 防线）；维门=袋维 shopLevel==女仆当前维才启动（T2/F-8259——异维不送不落返店后
 *     重探））→到达≤3 格{@link #placePackageAt}（V4.1 PlayerOrderManager:393-410 直迁
 *     裁形：可替换面落 OTC 袋方块+setBagStack）；落点失败=
 *     {@link PlayerOrderPayment#reportDeliveryFailure}（已打包半退，V4.1 :516-525 语义）
 *     +popResource 落袋守恒（V4.1 handleDeliveryFailure 形；T1 守恒 finally=抽袋→落袋
 *     段异常时袋回世界闭净丢件窗）。</li>
 * <li><b>DELIVER_STATION</b>：女仆已持外卖袋（②线——{@link #isDeliveryBag} 单源识别，
 *     非托管——托管在册袋由腿 1 亲送优先）→
 *     {@link JiuhuStationBlockEntity#findNearbyStation} 取站（店界半径内）→到达≤3 格
 *     {@link #actDeliverStation} 塞站（站自驱计时配送+配送费结算给女仆主人，fork 零介入）；
 *     站不可用（缺站或全满——findNearbyStation 只返有空槽站，同一诊断键）=袋回包守恒+
 *     节流 WARN 下拍重探（袋留包落 PACK 腿=生产力保持禁掉地丢弃）。</li>
 * <li><b>PACK_TAKE</b>：本店操作台（ShopLedger 容器位表 positionsOfKind(COUNTERTOP)）——
 *     ①铃单纸或外卖纸可打包（②线识别面扩 Delivery=true；probe=CountertopAutomationApi
 *     PACK simulate；实打=同 API 非模拟，
 *     袋落台上方方块或掉落 ItemEntity——OTC tryPackOrder:186-209 原生双态）→PACKED 事件
 *     经 Router 臂 markPacked（既有面零新增——LedgerEventRouter :154-163 实证）；②台上方
 *     TakeoutBagBlock/落地 ItemEntity 铃单袋/<b>可塞站外卖袋</b>（isTakeableBag——发现面
 *     与拾取面判据对称单源，R3-fix 主题 T1/[1]/R26；T2 [2] 外卖半边收窄 isDeliveryBag=
 *     坏袋不拾，消拾→丢自环）→取入女仆背包（useWithoutItem 同序：
 *     setBagStack(EMPTY)+removeBlock）。</li>
 * </ol>
 *
 * <p>识别单源（R18/T2）：袋/纸面 orderId+order_machine.dimension 进
 * {@link PlayerOrderPayment#isActivePackage}——原生 OTC 袋/纸无托管条目零误拦；
 * T6 物品面门=isBellBag 加 TakeoutBagItem 类型判定单点（订单纸同键同活动态可冒充袋过闸
 * ——OTC setBagStack 无类型校验 :31-33）；女仆→店绑定=前置 WaiterScheduler.getRestaurantKey
 * （侍者执照，0.5.3 forge jar javap javap-f-WaiterScheduler.txt :29 实证）→
 * {@link BellOrderReroute#resolveShopMachine} 店机解析（键歧义宁丢不误写——WARN 在解析面）。
 * <b>②线落位声明（F-9259——R2-fix 主题 G 2026-12-03，原「受阻转待」断点兑现）</b>：识别面
 * 扩外卖单纸/外卖袋（NBT {@code Delivery}=true——OTC 无独立单据类型类，纸面 NBT 布尔=
 * 唯一判据，Neo 主册受阻①解除实证同源）；DELIVER 腿序分流按托管台账：托管在册袋
 * （isActivePackage——铃单袋含铃单改道外卖〔BellOrderReroute :165 写 Delivery+:205 建托管；
 * 改道袋与原生外卖袋 NBT 同构，判别面=托管台账；delivery_pos 内 escrow 盖章=结算路由面
 * +R3-fix T-R3A 选袋判别面〕）腿 1 亲送买家选点 delivery_pos；非托管（无 escrow 盖章）
 * 且有单号的外卖袋腿 1b 塞 JiuhuStation（塞站腿消费 order_machine.pos_long，不读
 * delivery_pos；盖章改道托管袋只走腿 1——腿 1 瞬态落穿=本拍落 PACK 下拍重探，禁落
 * 腿 1b）；站不可用（缺站或全满——findNearbyStation 只返有空槽站，同一诊断键
 * station-absent）=袋回包守恒+节流 WARN（袋留包下拍重探禁掉地丢弃）；死袋退出腿对外卖袋
 * 豁免（无托管超时语义，站缺滞包有界；盖章改道袋除外——按托管台账活动态分流：
 * active=腿 1 续持、expired=清出+分句 WARN）。袋 NBT 缺/坏 delivery_pos=拒送+节流
 * WARN（袋待超时退款后由失效退出腿清除，禁默认点装正常）。</p>
 *
 * <p><b>回植换形申报（R10——Neo c88f099→forge 550aa7a 本批）</b>：①店机解析=Neo
 * BellOrderRedirect.resolvePairedMachine seam→forge {@link BellOrderReroute
 * #resolveShopMachine}（public 化复用——键匹配+isLockedPairing+唯一性判语义同构，
 * MachineResolution kind 枚举不回植=null 合并 UNPAIRED/BLOCKED 两态均 false 宁丢不误写）；
 * ②托管台账读取=Neo ModAttachments.SHOP_LEDGER→forge ShopCapabilities.ledgerOf
 * （capability 载体）；③items 包=neoforge→forge；④verbose 门=GlobalConfig.verboseLog()
 * （0.5.5-W2 logLevel 枚举键单源 accessor）；⑤TARGET_POS/WAITER 执照面 0.5.3 forge jar javap 在位实证；⑥②线塞站半径=
 * OTC ModConstants.CHAIR_SCAN_RADIUS 直引（D-13 2026-12-03 拍板——店界半径单源随
 * OtcFaces 店界圆判同源同值 24，禁复制字面量 R18）；⑦记忆键家族契约
 * （R2-fix 主题 A）——构造门=自定义 WALK_TARGET ABSENT+stop 双清 vanilla+自定义
 * WALK_TARGET=七类家族形（Greet F-9137 注同文）；T2 批B-1/F-9340 同面直迁后本类加 TARGET_POS
 * 持锁写臂（start 写、stop 并列释放）——门键仍 WALK_TARGET 系=本线口径（宿主差申报：
 * Neo 门=TARGET_POS 形；持锁面两线对齐、门键面各守本线家族契约），原「有意偏离不写
 * TARGET_POS」注记随码退役。守恒前提（T6/
 * F-8266 残余文书）：袋/纸均 stacksTo(1)（OTC ModItems:79/:73 反编译定谳）——actDeliver
 * 全量抽取恰 1 只零余量、insertItemStacked 整入整剩零半取。</p>
 *
 * <p>shortcut: 容器入袋腿（V4.1 placePackageAt 容器 IItemHandler 分支）本批未迁——铃单
 * 选点=OrderBellItem 选点语义（heightmap 地面），容器面真机需求出现时随 WP6' 补。
 * shortcut: 过期袋皮革转置腿（V4.1 expiredBagToLeather，fork8 回收链）未迁——送达途中
 * 超时=袋失格经失效退出腿（{@link #dropDeadBellBag}，popResource 世界掉落可捡回+WARN
 * 留痕）清除，不再落买家点位（R2-fix T3/T6 订正）；皮革转置挂 WP6' D 档洗碗/补货批。</p>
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

    /** 腿种：DELIVER=持铃单袋送买家选点；DELIVER_STATION=持外卖袋塞站（F-9259 ②线）；PACK_TAKE=操作台打包+取袋（三腿互斥，探针定）。 */
    private enum Leg { DELIVER, DELIVER_STATION, PACK_TAKE }

    /** 塞站发现半径（F-9259 ②线——店界半径单源=D-13 拍板 OTC CHAIR_SCAN_RADIUS 直引（与 OtcFaces 店界圆判同源同值 24），禁复制字面量 R18）。 */
    private static final int STATION_SCAN_RADIUS = cn.breezeth.ordertocook.core.ModConstants.CHAIR_SCAN_RADIUS;

    @Nullable
    private Leg leg;

    @Nullable
    private BlockPos targetPos;

    @Nullable
    private String orderId;

    public WaiterPackTask() {
        // [1]/R2-fix 主题 A：门=自定义 WALK_TARGET ABSENT（七类家族形——本类写键走
        // MemoryUtil.setWalkAndLookTargetMemories=写 vanilla WALK_TARGET+LOOK_TARGET+
        // 自定义 WALK_TARGET 三键；原 TARGET_POS 门=键面三方错位
        // 〔写自定义 WALK_TARGET/清从未写过的 TARGET_POS〕→自定义键残留→六姊妹门恒假
        // 运行期锁死；修后七类 7/7 家族契约齐+恢复互斥；T2 批B-1/F-9340 后另加 TARGET_POS
        // 持锁写臂=start 写/stop 释，门键面仍 WALK_TARGET 系=宿主差申报）
        super(ImmutableMap.of(ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT), PROBE_INTERVAL, DURATION);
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
            return probe(level, maid);
        } catch (Throwable t) {
            resetLegState();
            logGuard(level, "probe", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (targetPos != null) {
                // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（probe 定齐后先持锁再走位，
                // 同拍互斥完整；stop 尾与 WALK_TARGET 双清并列释放）
                maid.getBrain().setMemory(ModEntities.TARGET_POS.get(),
                        new BlockPosTracker(targetPos));
                MemoryUtil.setWalkAndLookTargetMemories(maid, targetPos, targetPos, MOVEMENT_SPEED, 0);
            }
        } catch (Throwable t) {
            resetLegState();
            logGuard(level, "start", t);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (leg == null || targetPos == null) {
                return false;
            }
            if (leg == Leg.DELIVER && findBellBagSlot(level, maid.getAvailableInv(false), orderId) < 0) {
                return false; // 袋已不在手（竞态/失效退出腿已清）——终结由 stop 自然空跑
            }
            if (leg == Leg.DELIVER_STATION
                    && findDeliveryBagSlot(level, maid.getAvailableInv(false), orderId) < 0) {
                return false; // 外卖袋已不在手（竞态）——终结由 stop 自然空跑
            }
            return !isCloseEnough(maid, targetPos, leg);
        } catch (Throwable t) {
            resetLegState();
            logGuard(level, "canStillUse", t);
            return false; // 降级=本拍不续，行为自然 stop
        }
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (gameTime % 10L == 0L && targetPos != null) {
                maid.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                        new WalkTarget(targetPos, MOVEMENT_SPEED, 0));
            }
        } catch (Throwable t) {
            resetLegState(); // 复位使 canStillUse 下一拍转假→行为自然 stop，状态干净
            logGuard(level, "tick", t);
        }
    }

    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (leg != null && targetPos != null && isCloseEnough(maid, targetPos, leg)) {
                if (leg == Leg.DELIVER) {
                    actDeliver(level, maid);
                } else if (leg == Leg.DELIVER_STATION) {
                    actDeliverStation(level, maid);
                } else {
                    actPackTake(level, maid, targetPos);
                }
            }
        } catch (Throwable t) {
            resetLegState(); // stop 尾本就复位，catch 复位覆盖异常中断点
            logGuard(level, "stop", t);
        }
        this.leg = null;
        this.targetPos = null;
        this.orderId = null;
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        // [1]/R2-fix 主题 A：ModEntities.WALK_TARGET 成对清（start 三键写=vanilla
        // WALK_TARGET/LOOK_TARGET+自定义 WALK_TARGET→stop 双清 vanilla+自定义
        // WALK_TARGET——七类家族契约（Greet F-9137 注同文）；LOOK_TARGET=vanilla 瞬态
        // 自管不清同口径）
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（T1/F-8257+R3fix：五覆写 catch(Throwable) 共享复位+节流 ERROR——F-7974 族）============

    /** 腿状态复位（状态配对：初始化=probe 成功臂，复位=stop 尾+五覆写 guard catch 成对）。 */
    private void resetLegState() {
        this.leg = null;
        this.targetPos = null;
        this.orderId = null;
    }

    /** 护栏日志（键与文案按消费面分句 R26——face=probe/start/tick/canStillUse/stop；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = throttleKey(level, 0L, "wp-guard-" + face);
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterPackTask {} 面异常拦截（行为终止，状态复位）", face, t);
        }
    }

    // ============ 探针（checkExtraStartConditions 内；腿+目标一次定齐）============

    /**
     * 腿探针：失效袋退出（腿 0）→DELIVER（持袋；维门+判型双门内）＞PACK_TAKE（本店操作台）。
     * DELIVER 段零早退（T3：未启动——区块未载/维门不过/缺坏 pos——一律落 PACK 腿续跑，
     * 持不可送达袋时女仆保持生产力，PACK 腿实质死亡态消除）。
     */
    private boolean probe(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        // 腿 0：失效铃单袋退出（T3——托管条目已不在册=超时退款闭环后的背包滞留清出口）
        dropDeadBellBag(level, maid, inv);
        // 腿 1：已持铃单袋→送达（店解绑——条目在册即送，配对翻新窗不阻断在途袋；
        // T2 维门=袋维 shopLevel==女仆当前维才启动 DELIVER，异维/不可达不送不落）
        int carriedSlot = inv != null ? findCarriedBellBagSlot(level, inv) : -1;
        if (carriedSlot >= 0) {
            ItemStack bag = inv.getStackInSlot(carriedSlot);
            CompoundTag nbt = DataCompat.copy(bag);
            if (nbt != null && nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)
                    && deliveryPosUsable(nbt.getCompound("delivery_pos"))) {
                CompoundTag dp = nbt.getCompound("delivery_pos");
                String bagDim = nbt.getString("order_machine.dimension");
                ServerLevel shopLevel = PlayerOrderPayment.levelByDim(level.getServer(), bagDim);
                if (shopLevel != null && shopLevel == level) {
                    BlockPos target = deliveryPointOf(level, dp.getInt("x"), dp.getInt("z"));
                    if (target != null) {
                        this.leg = Leg.DELIVER;
                        this.targetPos = target;
                        this.orderId = nbt.getString("OrderId");
                        return true;
                    }
                    // 高度面不可解=瞬态，本拍落 PACK 腿续跑（禁默认点装正常）
                } else {
                    String dimKey = throttleKey(level, 0L, "deliver-dim-mismatch");
                    if (RuntimeState.get().shouldLog(dimKey, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                        LOGGER.warn("[mrb] delivery 维度不可达或女仆异维——不送不落，返店后重探：orderId={} bagDim={} current={}",
                                nbt.getString("OrderId"), bagDim, level.dimension().location().toString());
                    }
                }
            } else {
                String key = throttleKey(level, 0L, "deliver-no-pos");
                if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                    LOGGER.warn("[mrb] 女仆持铃单袋缺/坏 delivery_pos 拒送（袋待超时退款后由失效退出腿清除）：orderId={}",
                            nbt == null ? "" : nbt.getString("OrderId"));
                }
            }
        }
        // 店解析上提（D-8 2026-12-03 拍板对齐 Neo T4/[5] UNIQUE 门形——塞站腿 1b 与腿 2
        // 共用单次解析：店界=绑店机位圆心〔Collect/Greet 先例皆以机为锚，女仆位圆心=店域
        // 扫描族唯一违例随本批消除〕；店机不可解析=无店界，塞站本不该自发跑=宁缺毋滥与
        // 腿 2 同门〔知情取舍：修复前「店未配对机但站恰在女仆边」可塞站，修复后不能——
        // 塞站是店业务，店界语义必须以店为锚〕）
        RestaurantKey restaurant = WaiterScheduler.getRestaurantKey(maid);
        if (restaurant == null) {
            return false; // 无执照=非营业女仆（前置绑定面）
        }
        OrderMachineBlockEntity shopMachine = BellOrderReroute.resolveShopMachine(level, restaurant);
        if (shopMachine == null) {
            return false; // UNPAIRED/BLOCKED=本店不可解析（宁丢不误写；WARN 已在解析面）
        }
        // 腿 1b：已持外卖袋→塞站（F-9259 ②线——DELIVER 分流右半边=非托管外卖袋（托管
        // 在册袋腿 1 亲送优先——口径见类注）；选袋判据=isStationRoutableBag 单源（R3-fix
        // T-R3A——escrow 盖章排除+OrderId 非空门在谓词内，盖章袋不进本腿）；站不可用=
        // 缺站/全满同一诊断键，节流 WARN 袋留包落 PACK 腿续跑，生产力保持禁掉地；
        // 圆心=绑店机位〔D-8 店界语义〕）
        int deliverySlot = inv != null ? findDeliveryBagSlot(level, inv) : -1;
        if (deliverySlot >= 0) {
            JiuhuStationBlockEntity station = JiuhuStationBlockEntity.findNearbyStation(level,
                    shopMachine.getBlockPos(), STATION_SCAN_RADIUS);
            if (station != null) { // findNearbyStation 只返有空槽站（hasEmptySlot 内滤=契约蕴含，冗余合取删）
                CompoundTag bagNbt = DataCompat.copy(inv.getStackInSlot(deliverySlot));
                this.leg = Leg.DELIVER_STATION;
                this.targetPos = station.getBlockPos();
                this.orderId = bagNbt != null ? bagNbt.getString("OrderId") : "";
                return true;
            }
            // 站不可用=缺站/全满同一诊断键（findNearbyStation 只返有空槽站——满站死枝
            // 已删；两态区分需新查询机制，登记不修随对拍轮裁）
            String stationKey = throttleKey(level, 0L, "station-absent");
            if (RuntimeState.get().shouldLog(stationKey, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 外卖袋塞站暂缓（范围内无有空槽速递站——缺站或全满；袋留包下拍重探，落 PACK 腿保持生产力）");
            }
        }
        // 腿 2：本店操作台（店解析已上提两腿共用→店账容器位表→台面两查）
        ShopLedger ledger = ShopCapabilities.ledgerOf(shopMachine);
        if (ledger == null) {
            return false; // D5 换形臂：capability 载体缺席=无账本可读（容器位表依赖）
        }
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
     * 操作台腿候选三查：①台上方袋块（识别面=isTakeableBag 单源——发现面对齐拾取面，
     * R3-fix 主题 T1/[1]/R26）②落地袋 ItemEntity（bagScanBox 同界同构）③台内铃单纸/
     * 外卖纸可打包（simulate 全闸=纸在+未过期+餐齐+包装足，OTC getAutomationStatus:61-83）。
     */
    private boolean counterLegCandidate(ServerLevel level, BlockPos counterPos) {
        if (level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe
                && isTakeableBag(level, bagBe.getBagStack())) {
            return true;
        }
        // 落地袋候选段（发现面与拾取面判据对称 R26——takeBellBagItemEntity 同构 AABB；
        // 外卖袋块/落地袋不进发现面=PACK_TAKE 永不分派、inv-full WARN 无重探入口）
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, bagScanBox(counterPos),
                e -> e.isAlive() && !e.getItem().isEmpty())) {
            if (isTakeableBag(level, entity.getItem())) {
                return true;
            }
        }
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            return false;
        }
        CompoundTag paperNbt = DataCompat.copy(counter.getItems().get(0));
        if (paperNbt == null) {
            return false;
        }
        String orderId = paperNbt.getString("OrderId");
        if (orderId.isEmpty()) {
            return false;
        }
        // F-9259 ②线：识别面扩外卖纸（NBT Delivery=true——OTC tryPlateOrder :300 明令禁装盘
        // 外卖单=PACK 唯一出口；托管闸与外卖闸析取，托管调用数零增）
        if (!PlayerOrderPayment.get(level.getServer()).isActivePackage(orderId,
                paperNbt.getString("order_machine.dimension"))
                && !isDeliveryPaperNbt(paperNbt)) {
            return false; // 非铃单纸且非外卖纸（原生/预制纸零误拦=识别单源）
        }
        CountertopAutomationApi.Result result = CountertopAutomationApi.execute(level, counterPos,
                CountertopAutomationApi.Action.PACK, null, true);
        // WP10 侍者腿 2 probe 逐拍状态码（清单 verbose 档——SUCCESS/MISSING_FOOD/EXPIRED/NO_ORDER 逐拍节流观测）
        mrbVerbose(level, counterPos.asLong(), "pack-probe",
                "PACK probe：orderId={} status={}", orderId, result.status());
        return result.status() == CountertopAutomationApi.Status.SUCCESS;
    }

    /** verbose 档观测行（清单 verbose 面——GlobalConfig.verboseLog() 门+600t 节流）。 */
    private static void mrbVerbose(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (!GlobalConfig.verboseLog()) {
            return;
        }
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, "v-" + cause), level.getGameTime(), 600L)) {
            LOGGER.info("[mrb] [verbose] " + format, args);
        }
    }

    // ============ 到达动作（stop 臂；前置 MaidServeDishTask.acceptTarget 同形）============

    /** 送达臂：取袋→placePackageAt；失败=reportDeliveryFailure（半退）+落袋守恒（T1 finally）。 */
    private void actDeliver(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        int slot = findBellBagSlot(level, inv, orderId);
        if (slot < 0) {
            return; // 袋已不在手（竞态/失效退出腿已清）——自然终结
        }
        // T2 时点防线：启动后 60t 窗内女仆跨维=不送不落（袋留背包，下一拍 probe 维门兜住）
        String entryDim = PlayerOrderPayment.get(level.getServer()).machineDimOf(orderId);
        if (entryDim == null || !entryDim.equals(level.dimension().location().toString())) {
            String dimKey = throttleKey(level, 0L, "deliver-dim-mismatch");
            if (RuntimeState.get().shouldLog(dimKey, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 铃单袋托管维度与女仆当前维不一致（不送不落，袋留背包下拍重探）：orderId={} entryDim={}",
                        orderId, entryDim);
            }
            return;
        }
        ItemStack bag = inv.extractItem(slot, inv.getStackInSlot(slot).getCount(), false);
        if (bag.isEmpty()) {
            return;
        }
        boolean discharged = false;
        try {
            CompoundTag nbt = DataCompat.copy(bag);
            String id = nbt != null ? nbt.getString("OrderId") : "";
            if (placePackageAt(level, bag, targetPos)) {
                discharged = true;
                LOGGER.info("[mrb] 铃单包裹已送达（买家拆包收口）：orderId={} at={}", id, targetPos.toShortString());
                return;
            }
            // 落点失败（占位/不可替换）=送达失败：托管半退（V4.1 :516-525 语义）+袋落女仆脚下守恒
            PlayerOrderPayment.reportDeliveryFailure(level, id);
            Block.popResource(level, maid.blockPosition(), bag);
            discharged = true;
            String key = throttleKey(level, 0L, "deliver-place-fail"); // 0L 哨兵=F-7988 同 dead-bag-drop 先例（买家落点随单无界——落点只进下方 detail，throttleAt 无淘汰面防随单数增长）
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 铃单包裹落点失败（送达失败半退+袋落女仆脚下）：orderId={} target={}",
                        id, targetPos.toShortString());
            }
        } finally {
            if (!discharged && !bag.isEmpty()) {
                Block.popResource(level, maid.blockPosition(), bag); // 异常守恒（T1/F-8257）：袋回世界闭净丢件窗
            }
        }
    }

    /**
     * 外卖袋塞站臂（F-9259 ②线——DELIVER_STATION 到点动作，Neo e6a9121 :656-694 同形差值
     * 回植）：袋出包→站侧 {@link JiuhuStationBlockEntity#addDeliveryBag}（machinePos=
     * 袋 NBT order_machine.pos_long，ownerUuid=女仆主人 TamableAnimal.getOwnerUUID
     * vanilla 1.20.1 tsrg :122049 实证返回裸 UUID 非 Optional，maidUuid=女仆自身）；
     * 站不可用=缺站/全满同一诊断键 station-absent（袋回包守恒 R13——提取先于存入，同拍
     * 回插无损耗窗；残量 popResource 落脚边；+节流 WARN。findNearbyStation 只返有空槽站
     * 内滤——两态区分需新查询机制，登记不修随对拍轮裁）；异常守恒 finally=T1 族
     * 同形（forge actDeliver :394-398 同款——崩服级链闭合=袋回世界闭净丢件窗）。
     */
    private void actDeliverStation(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        int slot = findDeliveryBagSlot(level, inv, orderId);
        if (slot < 0) {
            return; // 袋已不在手（竞态）——自然终结
        }
        ItemStack bag = inv.extractItem(slot, inv.getStackInSlot(slot).getCount(), false);
        if (bag.isEmpty()) {
            return;
        }
        boolean discharged = false;
        try {
            // 圆心=targetPos 站位（D-8 对齐 Neo T4/[5] 到点重验形——塞站腿写入的原站位
            // dist=0 必含；站被拆=附近他站换站，与女仆圆心行为等价）
            JiuhuStationBlockEntity station = JiuhuStationBlockEntity.findNearbyStation(level,
                    targetPos, STATION_SCAN_RADIUS);
            if (station != null // findNearbyStation 只返有空槽站（冗余合取删=契约蕴含）
                    && station.addDeliveryBag(bag, stationMachinePosOf(bag), maid.getOwnerUUID(),
                            maid.getUUID())) {
                discharged = true;
                LOGGER.info("[mrb] 外卖袋塞站（站自驱计时配送+配送费给女仆主人）：orderId={} station={}",
                        orderId, station.getBlockPos().toShortString());
                return;
            }
            // 站缺/满=袋回包守恒（R13）+节流 WARN（生产力保持）
            ItemStack left = ItemHandlerHelper.insertItemStacked(inv, bag, false);
            discharged = true; // 回插或落地残量后=袋已安置（finally 异常网自此关闭）
            if (!left.isEmpty()) {
                Block.popResource(level, maid.blockPosition(), left);
            }
            String key = throttleKey(level, 0L, "station-absent");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 外卖袋塞站未执行（范围内无有空槽速递站——缺站或全满；袋回包下拍重探）：orderId={}",
                        orderId);
            }
        } finally {
            if (!discharged && !bag.isEmpty()) {
                Block.popResource(level, maid.blockPosition(), bag); // 异常守恒（T1 族）：袋回世界闭净丢件窗
            }
        }
    }

    /** 塞站 machinePos 读（袋 NBT order_machine.pos_long 精确 TAG_LONG——白名单键面，缺=null 由站侧 @Nullable 承接）。 */
    @Nullable
    private static BlockPos stationMachinePosOf(ItemStack bag) {
        CompoundTag nbt = DataCompat.copy(bag);
        if (nbt != null && nbt.contains("order_machine.pos_long", CompoundTag.TAG_LONG)) {
            return BlockPos.of(nbt.getLong("order_machine.pos_long"));
        }
        return null;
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
                // F-9259 ②线：实打包闸同面扩外卖纸（probe 与实打同判据——R26 对称）
                if (!id.isEmpty() && (PlayerOrderPayment.get(level.getServer()).isActivePackage(id,
                        paperNbt.getString("order_machine.dimension"))
                        || isDeliveryPaperNbt(paperNbt))) {
                    CountertopAutomationApi.Result result = CountertopAutomationApi.execute(level, counterPos,
                            CountertopAutomationApi.Action.PACK, null, false);
                    if (result.success()) {
                        LOGGER.info("[mrb] 铃单打包成真（袋出台——PACKED 事件 Router 臂 markPacked 既有面）：orderId={} counter={}",
                                id, counterPos.toShortString());
                    } else {
                        // T4/F-8267：实打失败观测（原生纸静默=正确形态，WARN 只给 fork 铃单纸——R26）
                        String key = throttleKey(level, counterPos.asLong(), "pack-execute-fail");
                        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                            LOGGER.warn("[mrb] 铃单打包实打失败（纸原样留下下拍重试）：status={} orderId={} counter={}",
                                    result.status(), id, counterPos.toShortString());
                        }
                    }
                }
            }
        }
        takeBellBagAbove(level, counterPos, inv);
        takeBellBagItemEntity(level, counterPos, inv);
    }

    /** 台上方袋块取袋（OTC useWithoutItem 序改 F-9253 定谳守恒形——R2-fix T4 [6] 同族
     * Pack:598 对称收口：simulate 先行→清栈→removed 判→失败回塞+bag-remove-fail 节流 WARN
     * →实插；残量臂不迁=此路径无 maid 落点上下文，单物品袋 simulate→实插同窗不可达
     * 〔差异如实申报——守恒面=失败臂袋留原位〕；F-9259 识别面扩=isTakeableBag 铃单袋∨外卖袋）。 */
    private void takeBellBagAbove(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        if (!(level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe)) {
            return;
        }
        ItemStack bag = bagBe.getBagStack();
        if (bag.isEmpty() || !isTakeableBag(level, bag)) {
            return;
        }
        // R2-fix T4 [6] 同族（F-9253 形对称收口——Serve.arrive/Collect.collectNow 同构）：
        // simulate 先行（余量非空=袋留原位下拍重探，禁半取守恒）→清栈→removed 判→失败
        // 回塞+bag-remove-fail 节流 WARN（袋壳空残留堵台面病灶除根）→实插
        if (!ItemHandlerHelper.insertItemStacked(inv, bag.copy(), true).isEmpty()) {
            // 背包满=袋留原位下拍重探（守恒，禁半取）——T4 失败观测对称（R26 两腿同键分句）
            String key = throttleKey(level, counterPos.asLong(), "waiter-pack-inv-full");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 背包满——台上方袋留原位下拍重探：counter={}", counterPos.toShortString());
            }
            return;
        }
        bagBe.setBagStack(ItemStack.EMPTY);
        boolean removed = level.removeBlock(counterPos.above(), false);
        if (!removed) {
            bagBe.setBagStack(bag);
            String key = throttleKey(level, counterPos.asLong(), "bag-remove-fail");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 袋位拆除未生效（区块态竞态——袋回塞下拍重探）：counter={}",
                        counterPos.toShortString());
            }
            return;
        }
        ItemHandlerHelper.insertItemStacked(inv, bag, false);
    }

    /** 袋扫描 AABB 单源（R18 判据单源——counterLegCandidate 发现面与 takeBellBagItemEntity
     * 拾取面两消费点共用同界；BAG_SCAN_GROW=0.3 台上方袋块拾取框同口径）。 */
    private static AABB bagScanBox(BlockPos counterPos) {
        double g = BAG_SCAN_GROW;
        return new AABB(counterPos.getX() - g, counterPos.getY(), counterPos.getZ() - g,
                counterPos.getX() + 1 + g, counterPos.getY() + 2, counterPos.getZ() + 1 + g);
    }

    /** 落地袋拾取（tryPackOrder 台上方被占=ItemEntity 掉落态 :203-209；同识别门扩 isTakeableBag）。 */
    private void takeBellBagItemEntity(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        AABB box = bagScanBox(counterPos);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && !e.getItem().isEmpty())) {
            ItemStack bag = entity.getItem();
            if (!isTakeableBag(level, bag)) {
                continue;
            }
            ItemStack left = ItemHandlerHelper.insertItemStacked(inv, bag.copy(), false);
            if (left.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(left); // 部分入包=残量回写实体（守恒）
                String key = throttleKey(level, counterPos.asLong(), "waiter-pack-inv-full");
                if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                    LOGGER.warn("[mrb] 背包满——落地袋残量留实体下拍重探：counter={}", counterPos.toShortString());
                }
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

    /** 铃单袋物品面门谓词（T6/F-8265：TakeoutBagItem 类型判定单点落位本谓词——订单纸
     * 同键同活动态可冒充袋过闸=F-8265 纸冒充面 rationale；字面单点性=PIN-TYPE-GATE ×1
     * 约束，javadoc 不复写）。 */
    private static boolean isBellBagItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof TakeoutBagItem;
    }

    /** 铃单袋判定（R18 单源：物品面门=isBellBagItem 谓词——原生袋零误拦；标记键非门；
     * 托管条目在册=isActivePackage。 */
    private static boolean isBellBag(ServerLevel level, ItemStack stack) {
        if (!isBellBagItem(stack)) {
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

    /** 首个可塞站外卖袋槽位（F-9259 ②线塞站腿；-1=无——判据=isStationRoutableBag 单源，R3-fix T-R3A）。 */
    private static int findDeliveryBagSlot(ServerLevel level, IItemHandler inv) {
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            if (isStationRoutableBag(inv.getStackInSlot(slot))) {
                return slot;
            }
        }
        return -1;
    }

    /** 按 orderId 定位持外卖袋槽位（-1=无；塞站臂防换槽竞态）。 */
    private static int findDeliveryBagSlot(ServerLevel level, @Nullable IItemHandler inv,
            @Nullable String id) {
        if (inv == null || id == null || id.isEmpty()) {
            return -1;
        }
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            CompoundTag nbt = DataCompat.copy(stack);
            if (nbt != null && id.equals(nbt.getString("OrderId")) && isDeliveryBag(stack)) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * 可取袋判定（F-9259 识别面扩+T2 [2] 收窄对称化：铃单袋托管条目在册∨<b>可塞站外卖袋</b>
     * （isDeliveryBag——Delivery=true ∧ delivery_pos 可用 ∧ 非 escrow 盖章）——拾取面两谓词
     * 组合零表达式复制 R18；站腿处置判据=第三谓词 {@link #isStationRoutableBag}（多一道
     * 单号门——R3-fix [6] 如实订正，非「两谓词单源」直通处置面）。坏袋（Delivery 真而
     * pos 缺/坏）不拾=「能被发现/拾取」与「能被处置」同判据对称（消拾→丢自环：原
     * isDeliveryBagItem 宽判据下清出落地的坏袋仍可拾=PACK_TAKE 拾丢振荡；清出+WARN 在
     * {@link #dropDeadBellBag} 保持，落地坏袋不拾回留玩家回收/despawn 收口——真机复验④
     * 坏袋 WARN 可见性防线不变）；对称域=常规产链袋（OrderId 恒非空）——空单号好外卖袋=
     * 手工构造态（F-9306 登记不修）拾取面可入、处置面不接。过期盖章改道袋不再拾回
     * （R3-fix T-R3A——isDeliveryBag 收窄后判值 false，消「拾→清」振荡=R1-fix T2 同族延伸；
     * 清出+WARN 同在 {@link #dropDeadBellBag} 台账臂）。
     */
    private static boolean isTakeableBag(ServerLevel level, ItemStack stack) {
        return isBellBag(level, stack) || isDeliveryBag(stack);
    }

    /**
     * 外卖袋物品面门（F-9259：袋物品类型判定委托 {@link #isBellBagItem} 单源 R18——
     * 类型字面判据零复制；+纸面 Delivery=true——打包袋 NBT 白名单携带，OTC
     * TakeoutBoxBlockEntity :137-138 反编译实证；delivery_pos 携入=T5 javap
     * R1-fix-javap-takeoutbox.txt 实证）。可见性=包私有（去 private 保留 static 零行为
     * 变化）——Wp6 钉BAD-BAG-FILTER 行为钉同包直调承载（「识别面」宽判据职责：认出外卖
     * 面含坏袋，处置面收窄=isDeliveryBag）。
     */
    static boolean isDeliveryBagItem(ItemStack stack) {
        if (!isBellBagItem(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.getBoolean("Delivery");
    }

    /**
     * 可塞站外卖袋（Delivery=true ∧ delivery_pos x/z 精确判型可用——坏袋拒塞站腿
     * {@link #deliveryPosUsable} 单源复用，铃单袋 deliver-no-pos 同族；R3-fix T-R3A 再收窄：
     * ∧ 非 escrow 盖章（{@link #isEscrowStampedBag}）——改道托管袋只走腿 1 亲送（腿 1b
     * 塞站/死袋豁免/拾取面消费点同源排除，判别面=durable 盖章标记，活动态分流归
     * {@link #dropDeadBellBag} 台账臂）。可见性=包私有（去 private 保留 static 零行为
     * 变化）——Wp6 钉BAD-BAG-FILTER/钉ESCROW-GATE 行为钉同包直调承载（「可处置」窄
     * 判据：T2 [2] 拾取面收窄后=发现/拾取/处置三面统一单源）。
     */
    static boolean isDeliveryBag(ItemStack stack) {
        if (!isDeliveryBagItem(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)
                && deliveryPosUsable(nbt.getCompound("delivery_pos"))
                && !isEscrowStampedBag(stack); // R3-fix：改道托管袋只走腿 1（腿 1b 塞站/死袋豁免/拾取面同源排除——活动态分流归台账臂）
    }

    /**
     * 改道托管盖章袋判定（R3-fix T-R3A 预裁①）：isDeliveryBagItem 面 ∧ delivery_pos
     * 子键内 {@link SettlementGateway#NBT_ESCROW_STAMP} 盖章（读式=SettlementGateway
     * truncateOtcPayout escrowFunded 同构——R18 键面单源，禁另立字面量）。载体=delivery_pos
     * 子键（顶层自定义键不存活——SettlementGateway 类注 javap 实证）。durable 标记：盖章
     * 独立于托管条目存亡（过期退款删条目后章仍在袋）——死袋豁免引流判据（豁免不成立→
     * 落 {@link #dropDeadBellBag} 台账臂按活动态分流）。可见性=包私有——Wp6 钉ESCROW-GATE
     * 行为钉反射直调承载。
     */
    static boolean isEscrowStampedBag(ItemStack stack) {
        if (!isDeliveryBagItem(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)
                && nbt.getCompound("delivery_pos")
                        .getBoolean(SettlementGateway.NBT_ESCROW_STAMP);
    }

    /**
     * 腿 1b 可塞站袋判定（R3-fix T-R3A 预裁④）：有单号 ∧ isDeliveryBag（盖章排除已含在
     * isDeliveryBag 半边）。空单号袋=腿上无法定位（按单号载 {@link #findDeliveryBagSlot}
     * 同款门），选中即 canStillUse 恒假饿死 PACK 腿（R3 [1] 臂 C），宁可不选。与按单号载
     * 形状对称（R18）。可见性=包私有——Wp6 钉ESCROW-GATE 行为钉反射直调承载。
     */
    static boolean isStationRoutableBag(ItemStack stack) {
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && !nbt.getString("OrderId").isEmpty() && isDeliveryBag(stack);
    }

    /** 外卖纸 NBT 判据（F-9259 ②线——Delivery=true，OTC OrderGenerator :58/:103 产单侧 putBoolean 反编译实证）。 */
    private static boolean isDeliveryPaperNbt(@Nullable CompoundTag paperNbt) {
        return paperNbt != null && paperNbt.getBoolean("Delivery");
    }

    /** 按 orderId 定位持袋槽位（-1=无；送达臂防换槽竞态；T6 类型门=isBellBag 判据单源复用）。 */
    private static int findBellBagSlot(ServerLevel level, @Nullable IItemHandler inv, @Nullable String id) {
        if (inv == null || id == null || id.isEmpty()) {
            return -1;
        }
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            CompoundTag nbt = DataCompat.copy(stack);
            if (nbt != null && id.equals(nbt.getString("OrderId")) && isBellBag(level, stack)) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * 失效铃单袋退出（T3/F-8260）：持袋而托管条目已不在册（isActivePackage false——超时
     * 退款已闭环）时袋永留背包=PACK 腿实质死亡态，本腿 popResource 清出（世界掉落可捡回）
     * +节流 WARN 留痕。清出面=T6 物品面门（isBellBagItem）后残余——「TakeoutBagItem 且带
     * OrderId+order_machine.dimension 且托管条目非活动」=本腿职责（isActivePackage=false
     * ——条目已删/machineDim 失配/pending·SETTLED 非活动态均清出）；原「OrderId+dim 同构
     * NBT 物品手塞边角误清面」已由物品面门消掉（R2-fix T1/F-8312，登记随门清偿）。
     * D-9 豁免分流（2026-12-03 对齐 Neo 判断书-R1 T3/[4]）+R3-fix T-R3A 三分句：好外卖袋
     * （Delivery=true ∧ delivery_pos 可用=塞站腿可处置，盖章改道袋除外——经 isDeliveryBag
     * 排除落台账臂）豁免照旧；坏外卖袋（Delivery=true 而 pos 缺/坏——塞站腿永不承接）
     * 不再豁免落清出路径（orderId 不在托管账→isActivePackage false 自然放行——原生外卖单
     * 不入托管账；改道外卖袋=铃单流所产亦入托管账〔BellOrderReroute :172 盖章+:205 建托管〕，
     * 豁免分流按 {@link #isEscrowStampedBag} durable 标记引流台账臂），WARN 文案按消费面
     * 三分句（改道盖章袋/坏 pos 袋/铃单袋）。
     */
    private void dropDeadBellBag(ServerLevel level, EntityMaid maid, @Nullable IItemHandler inv) {
        if (inv == null) {
            return;
        }
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (!isBellBagItem(stack)) {
                continue; // T6/F-8312 物品面门——非袋物品零 NBT 读零误清
            }
            boolean deliveryFace = isDeliveryBagItem(stack);
            if (deliveryFace && isDeliveryBag(stack)) {
                continue; // F-9259 ②线：好外卖袋豁免（原生面——盖章改道袋不落此臂：经 isDeliveryBag 排除落台账分流）
            }
            // 坏外卖袋（deliveryFace 而 !isDeliveryBag=塞站腿永不承接）不再豁免——落清出
            // 路径（D-9 分流=判断书-R1 T3/[4]；原生外卖袋不入托管账→isActivePackage false
            // 自然放行；盖章改道袋亦落此——豁免被 isDeliveryBag 排除截住，台账臂按活动态分流）
            CompoundTag nbt = DataCompat.copy(stack);
            if (nbt == null) {
                continue;
            }
            String id = nbt.getString("OrderId");
            String dim = nbt.getString("order_machine.dimension");
            if (id.isEmpty() || dim.isEmpty()
                    || PlayerOrderPayment.get(level.getServer()).isActivePackage(id, dim)) {
                continue; // 在册=活袋（两腿正常处置）；id/dim 空=非铃单面物品零误拦
            }
            ItemStack dead = inv.extractItem(slot, stack.getCount(), false);
            if (dead.isEmpty()) {
                continue;
            }
            Block.popResource(level, maid.blockPosition(), dead);
            String key = throttleKey(level, 0L, "dead-bag-drop"); // 族别=失效袋清出（无店坐标键——F-7988：orderId 只进消息体，throttleAt 无淘汰面防随单数增长）
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                if (isEscrowStampedBag(stack)) {
                    // R3-fix T-R3A 第三分句（预裁③）：过期/已退改道托管袋清出（盖章袋禁塞站——落世界可捡回）
                    LOGGER.warn("[mrb] 失效改道外卖袋清出女仆背包（托管已过期/已退——盖章袋禁塞站，世界掉落可捡回）：orderId={} dim={}", id, dim);
                } else if (deliveryFace) {
                    // D-9 文案分句（判断书-R1 T3/[4] 独立整行——钉面锚文案本体）
                    LOGGER.warn("[mrb] 失效外卖袋清出女仆背包（delivery_pos 缺/坏——塞站腿永不承接，世界掉落可捡回）：orderId={} dim={}", id, dim);
                } else {
                    LOGGER.warn("[mrb] 失效铃单袋清出女仆背包（托管条目不在册或已非活动态（超时退款闭环/维度失配））：orderId={} dim={}", id, dim);
                }
            }
        }
    }

    /**
     * delivery_pos x/z 精确判型（T5/F-8261：vanilla getInt 缺键/跨型静默装 0=坏档送世界
     * 原点（F-7990 族）；contains(String,int) 精确型判定，与 probe TAG_COMPOUND 同 API 形。
     * F-8275 口径订正：行为腿已撤除（T5 fallback 备案，本文件零生产行为直调面）——
     * 判别力=x/z 文本双锚+调用点锚（SelfCheck 钉面随批申报）。
     */
    static boolean deliveryPosUsable(CompoundTag dp) {
        return dp.contains("x", CompoundTag.TAG_INT) && dp.contains("z", CompoundTag.TAG_INT);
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

    private boolean isCloseEnough(EntityMaid maid, BlockPos pos, Leg leg) {
        double distSqr = maid.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        // 三腿形（F-9259 ②线随腿扩随批翻转——PACK_TAKE=操作台 2 格，DELIVER/DELIVER_STATION
        // =送达 3 格；原两腿形「DELIVER→3 格余者 2 格」在 DELIVER_STATION 上错给 2 格）
        return distSqr <= (leg == Leg.PACK_TAKE ? COUNTER_ARRIVE_DIST_SQR : DELIVERY_PLACE_DIST_SQR);
    }

    private static String throttleKey(ServerLevel level, long posLong, String face) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|" + face;
    }
}
