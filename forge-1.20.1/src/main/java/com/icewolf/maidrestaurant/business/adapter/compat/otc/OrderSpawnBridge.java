package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.core.NormalOrderNpcManager;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterGreetTask;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 接单顾客生成桥（T-F9264——0.3.12 {@code OrderBridge.spawnCustomerForOrder} 直迁改形，
 * 对照树=maid-restaurant-business-fork-forge @ 458d8da neoforge-1.21.1 OrderBridge.java:489-513；
 * 调用点形态=0.3.12 OrderFetchBridge.java:525/V2FetchOrderBehavior.java:268「落台成功即调」）。
 *
 * <p>修法（用户拍板 2026-12-03）：女仆接单堂食单生成顾客 NPC——原生 GUI 手接三件套
 * （OrderMachineScreenHandler.java:194/:201/:204 emit ACCEPTED+spawn+recordAcceptedOrder）中
 * 女仆接单链缺第二件 spawn；第一件 ACCEPTED emit 在消费侧（ChefTakeOrderTask SUCCESS 臂）
 * 补发（fact-check FC-3：监听面=LedgerEventRouter GUEST_ARRIVE 幂等入账，女仆接单链当前
 * 零触发）；第三件 recordAcceptedOrder=OTC 1.3.6 实现仅 setChanged 无状态记录
 * （OrderMachineBlockEntity.java:919-921）不补无损。本桥=第二件。</p>
 *
 * <p>直 import 实证（forge 面差值 fact-check ①，2026-12-04——回植自 Neo 同名件 @ 3b05d0d）：
 * NormalOrderNpcManager.spawn public static 八参（forge libs/ordertocook-1.3.6.jar javap 同构——
 * 与 Neo 1.3.6 反编译 :16-18 引注逐字一致）；FakePlayerFactory.get(ServerLevel,GameProfile)
 * +FakePlayer extends ServerPlayer（forge-1.20.1-47.4.10-universal.jar javap——本线包名=
 * net.minecraftforge.common.util，在役先例 JiuhuStationBlockEntity.java:358）。0.3.12 反射=
 * 防御式，直 import【OTC 硬前置，fork 既定形态——本线 OtcFaces 同款直 import】。</p>
 *
 * <p>直迁改形三笔（对照 0.3.12 逐笔申报）：①签名 machinePos→counterPos——0.3.12 调用侧
 * 持有纸来源机引用，V5 落台 SUCCESS 臂持纸臂无 pick 引用，spawn 锚单点解析归桥
 * （R2-fix T7 [11] 纸面臂在先=纸面已盖章权威机址优先——spawnAnchor 读 order_machine
 * 双键走 OrderTranslator.resolveTarget 同款链，本链接管「多店相邻/本店机未载锚落他店
 * 或远端」主病灶；miss 臂={@link OtcFaces#nearestPairedMachine} 纯查询 null WARN+回落
 * counterPos 锚可见非静默——findSpawnPosNormal 搜索圈=锚 ±24 圆径向找椅
 * （OrderNpcManager.java:1618-1659），「锚偏差仅生成位微移」句退役：偏差面仅存于两级
 * 回落臂+既有 WARN）；②反射→直 import（见上）；③spawn 后
 * 存在性回查确认才打 INFO/未命中节流 ERROR（T-D1 2026-12-03——[2] spawn void+内部静默
 * 面的无条件 INFO=假绿自证，订正原「spawn 成功加一行 INFO 观测面」直迁形态；另前置
 * 同 orderId 查重臂=[7] 幂等）。其余语义逐字保形：delivery=true 跳过（外卖②线天然衔接）、
 * orderId 空 WARN、expiryTick/expirySys 缺省 -1、FakePlayer 临时对象不持币不入账
 * （JiuhuStationBlockEntity.java:51 教训面不在本桥适用域——OTC 内部仅作归属记录）。</p>
 *
 * <p>假人身份=R2[1] 稳定身份（{@link #SPAWN_PROFILE_UUID}——FakePlayerFactory 缓存键=
 * level+GameProfile 值型，实例每 level 每身份至多 1、随 unloadLevel 清；消费面零身份
 * 差异——tagNpc devMode 消息/addMapping 均不消费 player 身份，验真 [1] 点 5）。</p>
 */
public final class OrderSpawnBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderSpawnBridge");

    /** 顾客归属假人身份名（0.3.12 同值——仅 tagNpc/addMapping 归属记录用）。 */
    private static final String SPAWN_PROFILE_NAME = "MaidAutoOrder";
    /**
     * 顾客归属假人稳定身份（R2[1]——随机 UUID 恒新键恒 miss=FakePlayerFactory 静态表
     * 随订单数无界累积病灶；nameUUIDFromBytes 确定性派生=每 level 每身份至多 1 实例
     * 有界复用，随 unloadLevel 清；位置由 moveTo 每单重定位，身份无状态面）。
     */
    private static final UUID SPAWN_PROFILE_UUID =
            UUID.nameUUIDFromBytes("mrb:spawn".getBytes(StandardCharsets.UTF_8));

    private OrderSpawnBridge() {
    }

    /**
     * 堂食单落台成功后生成顾客 NPC（外卖单不生成——delivery=true 直接返回）。
     *
     * @param level      服务端世界
     * @param counterPos 落台操作台位（spawn 锚解析起点——见类注改形①）
     * @param nbt        订单纸面 NBT（DataCompat.copy 产物；null 臂 WARN 可见）
     */
    public static void spawnCustomerForOrder(ServerLevel level, BlockPos counterPos, CompoundTag nbt) {
        if (nbt == null) {
            LOGGER.warn("[mrb] 订单纸面 NBT 缺失，无法生成顾客（counter={}）", counterPos.toShortString());
            return;
        }
        boolean delivery = nbt.getBoolean("Delivery");
        if (delivery) {
            return;
        }
        String orderId = nbt.getString("OrderId");
        String customerName = nbt.getString("CustomerName");
        long expiryTick = nbt.contains("ExpiryTick") ? nbt.getLong("ExpiryTick") : -1L;
        long expirySys = nbt.contains("ExpiryTime") ? nbt.getLong("ExpiryTime") : -1L;
        if (orderId.isEmpty()) {
            LOGGER.warn("[mrb] 订单ID为空，无法生成顾客（counter={}）", counterPos.toShortString());
            return;
        }
        try {
            BlockPos anchorPos = spawnAnchor(level, counterPos, nbt);
            // T-D1 spawn 前幂等查重（[7] P3——同 orderId 客已在场=跳过不重生成，防 OTC
            // addMapping put 覆盖旧映射的孤儿客；tag 判据=DeliveryBridge.hasOrderTag 单源）
            if (hasTaggedCustomerNear(level, anchorPos, orderId)) {
                if (RuntimeState.get().shouldLog(level.dimension().location()
                        + "|bridge|OrderSpawnBridge|spawn-duplicate", level.getGameTime(), 1200L)) {
                    LOGGER.warn("[mrb] spawn-duplicate：同 orderId 顾客已在场，跳过重生成（幂等自证）"
                            + "orderId={} anchor={}", orderId, anchorPos.toShortString());
                }
                return;
            }
            FakePlayer fakePlayer = FakePlayerFactory.get(level,
                    new GameProfile(SPAWN_PROFILE_UUID, SPAWN_PROFILE_NAME));
            fakePlayer.moveTo((double) anchorPos.getX() + 0.5, (double) anchorPos.getY(),
                    (double) anchorPos.getZ() + 0.5, 0.0F, 0.0F);
            NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,
                    expiryTick, expirySys, nbt);
            // T-D1 spawn 后存在性回查确认才打 INFO/未命中节流 ERROR（[2]——spawn void+内部
            // 静默（findSpawnPosNormal 无位/createNpc null 均无信号），无条件 INFO=假绿自证；
            // devMode 消息发假人不可见=OTC 内部面禁直改登记边界，可见性由本 ERROR 承接；
            // 同拍回查前提=实体加入即入 section 索引【推演——真机复验面兜底】）
            if (hasTaggedCustomerNear(level, anchorPos, orderId)) {
                LOGGER.info("[mrb] 接单顾客生成：orderId={} customer={} anchor={}",
                        orderId, customerName, anchorPos.toShortString());
            } else if (RuntimeState.get().shouldLog(level.dimension().location()
                    + "|bridge|OrderSpawnBridge|spawn-fail", level.getGameTime(), 1200L)) {
                LOGGER.error("[mrb] spawn-fail：顾客生成未确认（纸已落台无客，观测必响——OTC 侧"
                        + "devMode 消息发假人不可见）orderId={} anchor={}",
                        orderId, anchorPos.toShortString());
            }
        } catch (Throwable t) {
            LOGGER.error("[mrb] 自动接单生成顾客失败: orderId={} counter={}", orderId,
                    counterPos.toShortString(), t);
        }
    }

    /**
     * spawn 锚解析（改形①单点+R2-fix T7 [11] 纸面臂在先）：纸面已盖章权威机址优先
     * （T-D2 盖章在插包前——ChefTakeOrderTask 落台臂产纸已带 order_machine 三键，spawn
     * 收同一 nbt〔调用点作用域既有且非 null :79-82 已闸〕；OrderTranslator.resolveTarget
     * 同款链：dimension TAG_STRING+pos_long TAG_ANY_NUMERIC 双键精确判型→同维闸→isLoaded
     * →BE instanceof OrderMachineBlockEntity→返回纸面机址；零新常量/字段，debugThrottled
     * 观测臂不复制=miss 观测由既有 spawn-fail ERROR 承载〔锚偏差面=既有 WARN 语义与修前
     * 一致〕）→miss 臂保持既有两级回落零改（zone 内最近配对打单机位→counterPos+WARN
     * 可见非静默——瞬态配对窗内落台不应断顾客腿）。
     */
    private static BlockPos spawnAnchor(ServerLevel level, BlockPos counterPos, CompoundTag nbt) {
        // R2-fix T7 [11]——纸已盖章=单源事实，锚本就该读它（忽略纸面=多店相邻/本店机未载
        // 时锚落他店或远端，findSpawnPosNormal 以锚为中心 24 圈找椅→客生成外溢）
        if (nbt.contains("order_machine.dimension", CompoundTag.TAG_STRING)
                && nbt.contains("order_machine.pos_long", CompoundTag.TAG_ANY_NUMERIC)) {
            String paperDim = nbt.getString("order_machine.dimension");
            if (paperDim.equals(level.dimension().location().toString())) {
                BlockPos paperPos = BlockPos.of(nbt.getLong("order_machine.pos_long"));
                if (level.isLoaded(paperPos)
                        && level.getBlockEntity(paperPos) instanceof OrderMachineBlockEntity paperAnchor) {
                    return paperPos;
                }
            }
        }
        OrderMachineBlockEntity anchor = OtcFaces.nearestPairedMachine(level, counterPos);
        if (anchor == null) {
            LOGGER.warn("[mrb] spawn 锚解析失败（纸面臂 miss 且 zone 内无配对机），顾客生成锚回落操作台位：counter={}",
                    counterPos.toShortString());
            return counterPos;
        }
        return anchor.getBlockPos();
    }

    /**
     * tag 客圈查（T-D1——无就座过滤的存在性回查/查重谓词）：复用 {@link DeliveryBridge
     * #hasOrderTag} 判据单源（本体/坐骑/乘客三层透传）+{@link WaiterGreetTask
     * #GREET_SCAN_RADIUS}=24 既有常量（OTC findEmptyChair 椅圈 24/findFallbackPosNearMachine
     * 回落 5 均在内）——零新常量；不走 findCustomerByOrderId（R2-fix T1 后其谓词虽已改
     * otc_npc 判无就座过滤，保留独立谓词理由=半径量纲不同：查重圈=GUEST_SCAN_RADIUS
     * 24 单源 vs DELIVERY_CUSTOMER_RANGE=32——量纲不同不改走，防回查圈扩大误报面）。
     */
    private static boolean hasTaggedCustomerNear(ServerLevel level, BlockPos center, String orderId) {
        return !level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center).inflate(WaiterGreetTask.GUEST_SCAN_RADIUS),
                e -> e.isAlive() && DeliveryBridge.hasOrderTag(e, orderId)).isEmpty();
    }
}
