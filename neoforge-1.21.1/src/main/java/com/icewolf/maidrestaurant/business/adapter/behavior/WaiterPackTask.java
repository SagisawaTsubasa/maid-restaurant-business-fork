package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.CountertopAutomationApi;
import cn.breezeth.ordertocook.block.TakeoutBagBlock;
import cn.breezeth.ordertocook.block.entity.TakeoutBagBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.TakeoutBagItem;
import cn.breezeth.ordertocook.registry.ModBlocks;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.maid.WaiterScheduler;
import java.util.Map;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者打包/送包裹行为（WP6 送包裹腿——wiki 0.5.4 铃单改道「上桌腿」+机制 4 外卖链玩家铃单
 * 分支；V4.1 forge 树 v2/V2DeliveryBehavior stage3 直迁裁形+Neo 冻结树 WaiterLineBehavior
 * PACK 线铃单半边收窄）。挂载=TaskWaiterMixin 追加进前置 createBrainTasks（⑫已定）；
 * 基类=前置 MaidCheckRateTask（0.5.6 CheckRate 三件白拿；节流+60t 行为时长随前置惯例）。
 * 护栏=T1+R3fix 五覆写 catch(Throwable)（checkExtraStartConditions/start/canStillUse/
 * tick/stop=vanilla Behavior 直调面全枚举）+送达守恒 finally（F-7974 族——崩服级链闭合
 * =五覆写全护，与 PIN-GUARD 5..5 锚一致）。
 *
 * <p>四腿单循环（前置池拉惯例——行为无跨 tick 自留状态，腿=target 每拍由探针重推）：</p>
 * <ol>
 * <li><b>DELIVER</b>：女仆已持铃单袋（托管在册=isActivePackage 单源识别）→走买家选点
 *     （袋 NBT delivery_pos x/z+heightmap 解 y——OTC 原生同式 TakeoutBagItem:873；x/z
 *     精确判型={@link #deliveryPosUsable}（T5/F-8261 坏档静默装 0 防线）；维门=袋维
 *     shopLevel==女仆当前维才启动（T2/F-8259——异维不送不落返店后重探））→
 *     到达≤3 格{@link #placePackageAt}（V4.1 PlayerOrderManager:393-410 直迁裁形：
 *     可替换面落 OTC 袋方块+setBagStack）；落点失败={@link PlayerOrderPayment#reportDeliveryFailure}
 *     （已打包半退，V4.1 :516-525 语义）+popResource 落袋守恒（V4.1 handleDeliveryFailure 形；
 *     T1 守恒 finally=抽袋→落袋段异常时袋回世界闭净丢件窗）。</li>
 * <li><b>DELIVER_STATION</b>：女仆已持外卖袋（F-9259 ②线——isDeliveryBag 单源识别）→
 *     店界内 findNearbyStation 取站（店界半径=OTC CHAIR_SCAN_RADIUS 24 引用 zone 单源
 *     〔R18 禁字面量〕；接收形状=站 API 自有方界（|dx|,|dz|≤24、|dy|≤SCAN_RANGE_V=16），
 *     非 zone 圆柱（24 圆/±8）——形状差异按 D-13 留白申报〔判断书-R1-fix T5〕；店界=绑店
 *     机位圆心——判断书-R1 T4/[5] 圆心锚
 *     对齐：女仆位圆心=店域扫描族唯一违例已除）→到达≤3 格 addDeliveryBag 塞站（站自驱
 *     计时配送+配送费结算=0.3.x 实证形态，fork 零介入；站缺/满=袋回包 WARN 下拍重探）。</li>
 * <li><b>PACK_TAKE</b>：本店操作台（ShopLedger 容器位表 positionsOfKind(COUNTERTOP)）——
 *     ①铃单纸或外卖纸可打包（F-9259 识别面扩 Delivery=true；probe=CountertopAutomationApi
 *     PACK simulate；实打=同 API 非模拟，袋落台上方方块或掉落 ItemEntity——OTC
 *     tryPackOrder:186-209 原生双态）→PACKED 事件经 Router 臂 markPacked（既有面零新增）；
 *     ②台上方 TakeoutBagBlock/落地 ItemEntity 可取袋→取入女仆背包（useWithoutItem 同序：
 *     setBagStack(EMPTY)+removeBlock；发现面与拾取面判据对称=isTakeableBag 单源——
 *     判断书-R1 T3/[3]，袋块/落地袋滞留面消解）。</li>
 * </ol>
 *
 * <p>识别单源（R18/T2）：袋/纸面 orderId+order_machine.dimension 进
 * {@link PlayerOrderPayment#isActivePackage}——原生 OTC 袋/纸无托管条目零误拦；
 * T6 物品面门=isBellBag 加 TakeoutBagItem 类型判定单点（订单纸同键同活动态可冒充袋过闸——
 * OTC setBagStack 无类型校验 :31-33）；女仆→店绑定=前置 WaiterScheduler.getRestaurantKey
 * （侍者执照，0.5.2 实证 :23-29）→{@link BellOrderRedirect#resolvePairedMachine} 店机解析
 * （WP5 单源 seam 暴露；UNIQUE 才动——BLOCKED 歧义不动=宁丢不误写同族）。范围声明
 * （F-9259 ②线 2026-12-03 真机清偿批落位——右半边断点兑现）：识别面扩外卖单纸/外卖袋
 * （NBT {@code Delivery}=true——OTC tryPlateOrder :300 明令禁装盘外卖单=PACK 唯一出口；
 * 袋 NBT 白名单含 Delivery+delivery_pos，tryPackOrder :248-270 反编译实证）；DELIVER 腿
 * 按单据类型分流=铃单袋亲送买家选点/外卖袋 DELIVER_STATION 腿塞 JiuhuStation
 * （findNearbyStation 店界（半径引用 zone 单源=OTC CHAIR_SCAN_RADIUS 24，R18；接收形状=
 * 站 API 自有方界 24/±16 非 zone 圆柱——D-13 留白申报，判断书-R1-fix T5）内取站→addDeliveryBag——店界=绑店机位圆心〔判断书-R1
 * T4/[5] 对齐〕，站自驱计时配送+配送费结算给女仆主人，fork 零介入）；站缺/满=袋回包守恒
 * +节流 WARN（生产力保持，禁掉地丢弃）。袋 NBT 缺/坏 delivery_pos=拒送+节流 WARN（袋待
 * 超时退款后由失效退出腿清除，禁默认点装正常）——该「拒送+失效退出清除」面只覆盖铃单袋
 * （托管在册识别面）；外卖袋坏 pos=失效退出腿清出+独立 WARN（判断书-R1 T3/[4] 分流——
 * 塞站腿永不承接），好外卖袋无 ExpiryTick=永不过期，站缺=袋留包节流 WARN 重探（店界内
 * 出现站即自愈，非自动清出）。</p>
 *
 * <p>守恒前提（T6/F-8266 残余文书）：袋/纸均 stacksTo(1)（OTC ModItems:79/:73 反编译定谳）
 * ——actDeliver 全量抽取恰 1 只零余量、insertItemStacked 整入整剩零半取；若未来袋可叠：
 * 余量弃置（全量抽 vs 单只放）与部分插入复制窗（copy 插入 vs 仅空臂回写）即显形，届时须改
 * extractItem(slot,1)+残量回写。</p>
 *
 * <p>shortcut: 容器入袋腿（V4.1 placePackageAt 容器 IItemHandler 分支）本批未迁——铃单
 * 选点=OrderBellItem 选点语义（heightmap 地面），容器面真机需求出现时随 WP6' 补。
 * shortcut: 过期袋皮革转置腿（V4.1 expiredBagToLeather，fork8 回收链）未迁——送达途中
 * 超时=袋失格经失效退出腿（{@link #dropDeadBellBag}，popResource 世界掉落可捡回+WARN 留痕）
 * 清除，不再落买家点位（R2-fix T3/T6 订正原「placePackageAt 正常路径」半边=清偿买家侧
 * 不可拆袋方块残留缺陷）；皮革转置挂 WP6' D 档洗碗/补货批。</p>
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

    /** 塞站发现半径（F-9259——半径引用 zone 单源=OtcFaces.WAITER_ZONE_RADIUS（OTC CHAIR_SCAN_RADIUS 24，R18 禁字面量）；接收形状=站 API 自有方界（|dx|,|dz|≤24、|dy|≤SCAN_RANGE_V=16），非 zone 圆柱（24 圆/±8）——判断书-R1-fix T5 文书订正）。 */
    private static final int STATION_SCAN_RADIUS = OtcFaces.WAITER_ZONE_RADIUS;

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
                // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（查锁不持锁修法——probe 定齐后
                // start 消费即持锁；stop 尾与 WALK_TARGET 双清并列释放）
                maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(targetPos));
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
        // T6/[3]：ModEntities.WALK_TARGET 成对清（start 三键写→stop 双键清——DisposeOrderTask
        // stop 同文唯一合规先例；LOOK_TARGET=vanilla 瞬态，vanilla 行为链自管不清同口径）
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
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
        // 店解析上提（判断书-R1 T4/[5]——塞站腿 1b 与腿 2 共用单次解析：店界=绑店机位圆心
        // （半径引用 zone 单源=OTC CHAIR_SCAN_RADIUS 24，R18；接收形状=站 API 自有方界 24/±16 非 zone 圆柱——判断书-R1-fix T5），女仆位圆心=店域扫描族唯一违例〔Collect/Greet 先例皆以机为锚〕；店机不可
        // 解析=无店界，塞站本不该自发跑=宁缺毋滥与腿 2 同门〔知情取舍：修复前「店未配对机
        // 但站恰在女仆边」可塞站，修复后不能——塞站是店业务，店界语义必须以店为锚〕）
        RestaurantKey restaurant = WaiterScheduler.getRestaurantKey(maid);
        if (restaurant == null) {
            return false; // 无执照=非营业女仆（前置绑定面）
        }
        BellOrderRedirect.MachineResolution resolution = BellOrderRedirect.resolvePairedMachine(level, restaurant);
        if (resolution.kind() != BellOrderRedirect.Resolution.UNIQUE || resolution.machine() == null) {
            return false; // UNPAIRED/BLOCKED=本店不可解析（宁丢不误写；WARN 已在解析面）
        }
        // 腿 1b：已持外卖袋→塞站（F-9259 ②线——DELIVER 按单据类型分流右半边；站缺/满=
        // 节流 WARN 袋留包落 PACK 腿续跑，生产力保持禁掉地；圆心=绑店机位〔T4 店界语义〕）
        int deliverySlot = inv != null ? findDeliveryBagSlot(level, inv) : -1;
        if (deliverySlot >= 0) {
            JiuhuStationBlockEntity station = JiuhuStationBlockEntity.findNearbyStation(level,
                    resolution.machine().getBlockPos(), STATION_SCAN_RADIUS);
            if (station != null && station.hasEmptySlot()) {
                CompoundTag bagNbt = DataCompat.copy(inv.getStackInSlot(deliverySlot));
                this.leg = Leg.DELIVER_STATION;
                this.targetPos = station.getBlockPos();
                this.orderId = bagNbt != null ? bagNbt.getString("OrderId") : "";
                return true;
            }
            String stationKey = throttleKey(level, 0L,
                    station == null ? "station-absent" : "station-full");
            if (RuntimeState.get().shouldLog(stationKey, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 外卖袋塞站暂缓（{}——袋留包下拍重探，落 PACK 腿保持生产力）：station={}",
                        station == null ? "店界内无速递站" : "站槽满",
                        station == null ? "无" : station.getBlockPos().toShortString());
            }
        }
        // 腿 2：本店操作台（店账容器位表→台面两查——店解析已上提两腿共用）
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
     * 操作台腿候选三查：①台上方袋块（识别面=isTakeableBag 单源——判断书-R1 T3/[3] 发现
     * 面对齐拾取面）②落地袋 ItemEntity（bagScanBox 同界同构）③台内铃单纸/外卖纸可打包
     * （simulate 全闸=纸在+未过期+餐齐+包装足，OTC getAutomationStatus:61-83）。
     */
    private boolean counterLegCandidate(ServerLevel level, BlockPos counterPos) {
        if (level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe
                && isTakeableBag(level, bagBe.getBagStack())) {
            return true;
        }
        // T3/[3] 落地袋候选段（发现面与拾取面判据对称 R26——takeBellBagItemEntity 同构
        // AABB；外卖袋块/落地袋不进发现面=PACK_TAKE 永不分派、inv-full WARN 无重探入口）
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

    /** verbose 档观测行（清单 verbose 面——GlobalConfig.verboseLog 门+600t 节流）。 */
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
            String key = throttleKey(level, targetPos.asLong(), "deliver-place-fail");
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

    /** 台上方袋块取袋（OTC useWithoutItem 同序：验托管门→入包→清块；F-9259 识别面扩=isTakeableBag 铃单袋∨外卖袋）。 */
    private void takeBellBagAbove(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        if (!(level.getBlockEntity(counterPos.above()) instanceof TakeoutBagBlockEntity bagBe)) {
            return;
        }
        ItemStack bag = bagBe.getBagStack();
        if (bag.isEmpty() || !isTakeableBag(level, bag)) {
            return;
        }
        ItemStack left = ItemHandlerHelper.insertItemStacked(inv, bag.copy(), false);
        if (left.isEmpty()) {
            bagBe.setBagStack(ItemStack.EMPTY);
            level.removeBlock(counterPos.above(), false);
        } else {
            // 背包满=袋留原位下拍重试（守恒，禁半取）——T4 失败观测对称（R26 两腿同键分句）
            String key = throttleKey(level, counterPos.asLong(), "waiter-pack-inv-full");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 背包满——台上方袋留原位下拍重试：counter={}", counterPos.toShortString());
            }
        }
    }

    /**
     * 袋扫描 AABB 单源（R18 判据单源——counterLegCandidate 发现面与 takeBellBagItemEntity
     * 拾取面两消费点共用同界；BAG_SCAN_GROW=0.3 台上方袋块拾取框同口径）。
     */
    private static AABB bagScanBox(BlockPos counterPos) {
        double g = BAG_SCAN_GROW;
        return new AABB(counterPos.getX() - g, counterPos.getY(), counterPos.getZ() - g,
                counterPos.getX() + 1 + g, counterPos.getY() + 2, counterPos.getZ() + 1 + g);
    }

    /** 落地袋拾取（tryPackOrder 台上方被占=ItemEntity 掉落态 :203-209；同识别门扩 isTakeableBag）。 */
    private void takeBellBagItemEntity(ServerLevel level, BlockPos counterPos, IItemHandler inv) {
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, bagScanBox(counterPos),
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
                    LOGGER.warn("[mrb] 背包满——落地袋残量留实体下拍重试：counter={}", counterPos.toShortString());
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

    /** 首个外卖袋槽位（F-9259 ②线塞站腿；-1=无）。 */
    private static int findDeliveryBagSlot(ServerLevel level, IItemHandler inv) {
        for (int slot = 0; slot < inv.getSlots(); slot++) {
            if (isDeliveryBag(inv.getStackInSlot(slot))) {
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
     * 可取袋判定（F-9259 识别面扩：铃单袋托管条目在册 OR 外卖袋 Delivery=true——两谓词
     * 单源组合零表达式复制 R18；钉面计数随本消费点重锚——识别面扩第二消费点申报）。
     */
    private static boolean isTakeableBag(ServerLevel level, ItemStack stack) {
        return isBellBag(level, stack) || isDeliveryBagItem(stack);
    }

    /**
     * 外卖面 Delivery 键判型单源（R1-fix T4/[6]——R18/R17：TAG_BYTE 精确判型禁非数值型
     * 错型静默装 false〔vanilla getBoolean=getByte≠0 经 TAG_ANY_NUMERIC 数值兼容，
     * Int/Double 照读——退化面=String 等非数值错型恒 false 静默漏识别〕；错型 DEBUG=
     * Chef scorePaper 同形，热路径静默形态响面归识别源头 R17）。
     */
    private static boolean deliveryFlagOn(CompoundTag nbt) {
        if (!nbt.contains("Delivery", CompoundTag.TAG_BYTE)) {
            LOGGER.debug("[mrb] 外卖面 Delivery 键错型跳过（非 TAG_BYTE，禁截断装正常）");
            return false;
        }
        return nbt.getBoolean("Delivery");
    }

    /**
     * 外卖袋物品面门（F-9259：袋物品类型判定委托 {@link #isBellBagItem} 单源 R18——
     * 类型字面判据零复制（钉面保形）；+纸面 Delivery=true（{@link #deliveryFlagOn}
     * 判型单源——TAG_BYTE 精确闸，R1-fix T4）
     * ——打包袋 NBT 白名单携带，OTC tryPackOrder :248-250 反编译实证）。
     */
    private static boolean isDeliveryBagItem(ItemStack stack) {
        if (!isBellBagItem(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && deliveryFlagOn(nbt);
    }

    /**
     * 可塞站外卖袋（Delivery=true ∧ OrderId 非空 ∧ delivery_pos x/z 精确判型可用——
     * R1-fix T4 补 OrderId 维：id 空袋=probe 不选/塞站腿不承接/dropDeadBellBag 不豁免
     * （probe→塞站空转消解；滞留观测=B-R2 R2-T1 修法 c 在案承接）；坏袋拒塞站腿
     * {@link #deliveryPosUsable} 单源复用，铃单袋 deliver-no-pos 同族）。
     */
    private static boolean isDeliveryBag(ItemStack stack) {
        if (!isDeliveryBagItem(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && !nbt.getString("OrderId").isEmpty()
                && nbt.contains("delivery_pos", CompoundTag.TAG_COMPOUND)
                && deliveryPosUsable(nbt.getCompound("delivery_pos"));
    }

    /** 外卖纸 NBT 判据（F-9259 ②线——Delivery=true（{@link #deliveryFlagOn} 判型单源，R1-fix T4 TAG_BYTE 精确闸），OTC OrderGenerator :58/:103 产单侧 putBoolean 反编译实证）。 */
    private static boolean isDeliveryPaperNbt(@Nullable CompoundTag paperNbt) {
        return paperNbt != null && deliveryFlagOn(paperNbt);
    }

    /**
     * 外卖袋塞站臂（F-9259 ②线——DELIVER_STATION 到点动作）：袋出包→站侧 addDeliveryBag
     * （machinePos=袋 NBT order_machine.pos_long，ownerUuid=女仆主人 TamableAnimal
     * .getOwnerUUID vanilla 1.21.1 实证，maidUuid=女仆自身）；站缺/满=袋回包守恒 R13
     * （提取先于存入，同拍回插无损耗窗；残量 popResource 落脚边）+节流 WARN；异常守恒
     * finally=T1 族同形（崩服级链闭合——袋回世界闭净丢件窗）。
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
            // 圆心=targetPos 站位（判断书-R1 T4/[5]——到点重验 dist=0 必含原站，站被拆=
            // 附近他站换站与女仆圆心行为等价〔推演，前提=3 格内女仆位与站位同 chunk 已载〕；
            // stop :213 判空在前 null 安全）
            JiuhuStationBlockEntity station = JiuhuStationBlockEntity.findNearbyStation(level,
                    targetPos, STATION_SCAN_RADIUS);
            if (station != null && station.hasEmptySlot()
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
            String key = throttleKey(level, 0L, station == null ? "station-absent" : "station-full");
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 外卖袋塞站未执行（{}——袋回包下拍重探）：orderId={} station={}",
                        station == null ? "店界内无速递站" : "站槽满",
                        station == null ? "无" : station.getBlockPos().toShortString());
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
     * 判断书-R1 T3/[4] 豁免分流：好外卖袋（delivery_pos 可用=塞站腿可处置）豁免照旧；
     * 坏外卖袋（Delivery=true 而 pos 缺/坏——塞站腿永不承接）不再豁免落清出路径（orderId
     * 不在托管账→isActivePackage false 自然放行——escrow 唯一入口=铃单流，外卖单不入
     * 托管账），WARN 文案按消费面分句 R26。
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
                continue; // F-9259 ②线：好外卖袋豁免（delivery_pos 可用=塞站腿可处置；站缺=滞包重探）
            }
            // 坏外卖袋（deliveryFace 而 !isDeliveryBag=塞站腿永不承接）不再豁免——落既有
            // 清出路径（判断书-R1 T3/[4]）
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
                if (deliveryFace) {
                    // 判断书-R1 T3/[4] 文案分句 R26（独立整行——钉面锚文案本体）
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
     * 判别力=x/z 文本双锚+调用点锚（SelfCheckV5Wp6 PIN-POS-USABLE）。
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

    private static boolean isCloseEnough(EntityMaid maid, BlockPos pos, Leg leg) {
        double distSqr = maid.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return distSqr <= (leg == Leg.PACK_TAKE ? COUNTER_ARRIVE_DIST_SQR : DELIVERY_PLACE_DIST_SQR);
    }

    private static String throttleKey(ServerLevel level, long posLong, String face) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|" + face;
    }
}
