package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.entity.CustomerEntity;
import cn.breezeth.ordertocook.item.TakeoutBagItem;
import cn.breezeth.ordertocook.registry.ModItems;
import cn.breezeth.ordertocook.util.CoinUtils;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerRefunds;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 堂食送餐交付桥（T-F9267b——0.3.12 {@code DeliveryBridge.deliverToCustomer}（:68-160
 * 一带）+CustomerCompat 判客 helper 三件直迁改形，对照树=maid-restaurant-business-fork-forge
 * @ 458d8da；V5 送餐线缺口=装盘 FOOD_PLATE 无任何消费者（台账增补⑦四轮单根定性），
 * 本桥=交付动作与判客判据单源，扫描与行为面归 {@link com.icewolf.maidrestaurant.business
 * .adapter.behavior.WaiterServeTask}）。
 *
 * <p>直 import 实证（fact-check FC 族）：trySubmitDineInFromEntityUse(ServerLevel,Player,
 * ItemStack,Entity)=OTC 1.3.6 TakeoutBagItem.java:349 public static（原生堂食交付权威面
 * ——内部完成链 emit COMPLETED+发薪+盘 shrink，LedgerEventRouter COMPLETED 臂账面闭环）；
 * CustomerEntity.isChairCustomer()=1.3.6 CustomerEntity.java:248 public 实例方法；
 * getPlateStack/setPlateStack=FoodPlateBlockEntity.java:40/:52 public（待配送台盘载体）；
 * FakePlayerFactory.get=NeoForge 21.1.251 sources FakePlayerFactory.java:32（FC-2）。</p>
 *
 * <p>直迁改形五笔（逐笔申报）：①0.3.12 交付动作的 manager 簿记面（BusinessManager
 * activeOrders/counterToMachine remove）退役=V5 无全局订单簿对应物（相位机模型，无簿记
 * 面可清）；②反射 findCompleteDeliveryMethod fallback+manuallyGiveReward 兜底面退役=
 * 0.3.12 防 OTC 旧版 API 缺位的防御式，本批 1.3.6 公开 API 实证直 import 单源
 * （F-9352 改述：Throwable 护栏在消费侧 WaiterServeTask.stop——本桥不再包一层，同一次
 * 异常两处都记是重复日志；API 失败盘留包 WARN 下拍重试）；③MaidPayout 收益进女仆包
 * 改道面退役=0.3 线专属件 V5 无对应（V5 收益=OTC 原生结算+LedgerEventRouter COMPLETED
 * 臂账本承载）；④CustomerCompat 的 Fabric getCommandTags 反射族退役=NeoForge 单线
 * getTags 恒可用（0.3.12 双 Loader 防御，V5 Neo 基准线）；⑤失败盘处置保形=盘留包
 * （0.3.12 fork9 P2「失败不删背包盘」语义直迁——物品凭空消失面禁再犯），滞盘自查面
 * （过期转脏）挂简报遗留申报。touhou 完成单 tag 双认保形（少认漏送有害，多认无害——
 * OTC 交付内部权威校验兜底）。</p>
 */
public final class DeliveryBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/DeliveryBridge");

    /** 客 NPC 身份 tag（1.3.6 OrderNpcManager tagNpc :1123 addTag("otc_npc") 字面——OTC 无 public 常量，GreetBridge TAG_WALKIN_INTERACTED 同款收口）。 */
    private static final String TAG_NPC = "otc_npc";
    /** 订单 tag 前缀（tagNpc :1124 addTag("otc_order:"+orderId) 字面）。 */
    private static final String TAG_ORDER_PREFIX = "otc_order:";
    /** 车万女仆完成单 tag 前缀（0.3.12 CustomerCompat:25 字面保形——双认防漏送，见类注改形申报）。 */
    private static final String TAG_TOUHOU_COMPLETION_ORDER_PREFIX = "otc_touhou_completion_order:";
    /** 主人假人身份名（0.3.12 getMaidOwner 同值——真实主人离线时的交付代理）。 */
    private static final String OWNER_PROFILE_NAME = "MaidOwner";
    /** 顾客搜索半径（0.3.12 DeliveryBridge:518 三参包装默认 32.0 同值）。 */
    public static final double DELIVERY_CUSTOMER_RANGE = 32.0;

    private DeliveryBridge() {
    }

    /**
     * 实体是否带指定订单 tag（0.3.12 CustomerCompat.hasOrderTag:68-84 直迁保形：双 tag 面
     * +本体/坐骑/乘客三层透传——顾客坐 SeatEntity 时 tag 在 NPC 本体，SeatEntity 载客形态
     * 反查保形）。
     */
    public static boolean hasOrderTag(Entity entity, String orderId) {
        if (entity == null || orderId == null || orderId.isEmpty()) {
            return false;
        }
        String orderTag = TAG_ORDER_PREFIX + orderId;
        String touhouOrderTag = TAG_TOUHOU_COMPLETION_ORDER_PREFIX + orderId;
        if (hasTag(entity, orderTag) || hasTag(entity, touhouOrderTag)) {
            return true;
        }
        Entity vehicle = entity.getVehicle();
        if (vehicle != null && (hasTag(vehicle, orderTag) || hasTag(vehicle, touhouOrderTag))) {
            return true;
        }
        for (Entity passenger : entity.getPassengers()) {
            if (hasTag(passenger, orderTag) || hasTag(passenger, touhouOrderTag)) {
                return true;
            }
        }
        return false;
    }

    /** tag 判读（NeoForge 单线 getTags 直用——Fabric 反射族退役见类注改形④）。 */
    private static boolean hasTag(Entity entity, String tag) {
        return entity.getTags().contains(tag);
    }

    /**
     * 客实体判（0.3.12 CustomerCompat.isChairCustomer:138-160 直迁改形：CustomerEntity
     * instanceof 直调 isChairCustomer（1.3.6 :248 public 实证）替代 0.3.12 反射试探——
     * 反射族退役同改形④；非 CustomerEntity=坐骑 fallback 保形（车万女仆客
     * TouhouLittleMaidCustomerCompat 产=非 CustomerEntity 形态）。
     */
    private static boolean isChairCustomer(LivingEntity customer) {
        if (customer instanceof CustomerEntity ce) {
            return ce.isChairCustomer();
        }
        return customer.getVehicle() != null;
    }

    /**
     * 订单 id 找顾客（0.3.12 CustomerCompat.findCustomerByOrderId:184-204 直迁保形：
     * 存活∧就座客∧订单 tag 匹配，取首只；找不到返 null 不错配他客——盘面 orderId 匹配
     * 权威判据面。找齐调用侧节流 WARN 承载（0.3.12 WARNED_MISSING_BY_ORDER 集合防刷面
     * 不迁=V5 warnThrottled 家族同语义承载）。
     */
    @Nullable
    public static LivingEntity findCustomerByOrderId(ServerLevel level, BlockPos center,
            String orderId, double range) {
        if (orderId == null || orderId.isEmpty()) {
            return null;
        }
        AABB area = new AABB(center).inflate(range);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area,
                c -> c.isAlive() && isChairCustomer(c))) {
            if (hasOrderTag(entity, orderId)) {
                return entity;
            }
        }
        return null;
    }

    /**
     * 堂食交付动作（0.3.12 deliverToCustomer 直迁改形——manager 簿记/MaidPayout 改道/
     * 反射 fallback 三面退役见类注）：只选任务绑定盘（fork9 P2 语义——背包滞留旧盘不毒化
     * 本单）→盘面 orderId 匹配核（不匹配=全局重寻，找不到=失败盘留包）→主人身份交付
     * （在线真实主人/离线 FakePlayer 代理）→OTC 权威交付。
     *
     * @return true=交付完成（盘已 extract+OTC 内部完成链已走——COMPLETED emit 账面闭环）；
     *         false=盘缺/客缺/交付被拒（盘留包下拍重试——观测面调用侧节流 WARN）
     */
    public static boolean deliverToCustomer(ServerLevel level, EntityMaid maid,
            LivingEntity customer, BlockPos counterPos, String expectedOrderId) {
        IItemHandler inv = maid.getAvailableInv(false);
        if (inv == null) {
            return false;
        }
        int plateSlot = -1;
        ItemStack plateStack = ItemStack.EMPTY;
        for (int i = 0; i < inv.getSlots(); ++i) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty() || !s.is(ModItems.FOOD_PLATE.get())) {
                continue;
            }
            if (expectedOrderId != null && !expectedOrderId.isEmpty()) {
                CompoundTag t = DataCompat.copy(s);
                String oid = t != null ? t.getString("OrderId") : "";
                if (!expectedOrderId.equals(oid)) {
                    continue;
                }
            }
            plateSlot = i;
            plateStack = s;
            break;
        }
        if (plateStack.isEmpty()) {
            LOGGER.warn("[mrb] 送餐: 女仆背包中没有匹配餐盘 orderId={} maid={}",
                    expectedOrderId, maid.getUUID());
            return false;
        }
        CompoundTag plateTag = DataCompat.copy(plateStack);
        String plateOrderId = plateTag != null ? plateTag.getString("OrderId") : "";
        LivingEntity target = customer;
        if (!plateOrderId.isEmpty() && !hasOrderTag(target, plateOrderId)) {
            LivingEntity correct = findCustomerByOrderId(level, counterPos, plateOrderId,
                    DELIVERY_CUSTOMER_RANGE);
            if (correct != null) {
                target = correct;
            } else {
                LOGGER.warn("[mrb] 送餐: 没有匹配顾客 orderId={} counter={}（盘留包下拍重试）",
                        plateOrderId, counterPos.toShortString());
                return false;
            }
        }
        Player deliverPlayer = getMaidOwner(level, maid);
        if (deliverPlayer == null) {
            LOGGER.warn("[mrb] 送餐: 交付身份解析失败（主人离线且 FakePlayer 获取失败）maid={}",
                    maid.getUUID());
            return false;
        }
        // T-D6 离线臂差值锚（交付前取数——离线=主人 UUID 的 FakePlayer 交付身份，截断网关
        // 不可路由回退原发钱臂币落假人需回收；在线主人路径零改动=instanceof FakePlayer 闸隔离）
        boolean offlineDelivery = deliverPlayer instanceof FakePlayer;
        int coinsBefore = offlineDelivery ? CoinUtils.countCoins(deliverPlayer) : 0;
        InteractionResult result = TakeoutBagItem.trySubmitDineInFromEntityUse(level,
                deliverPlayer, plateStack.copy(), target);
        if (result.consumesAction()) {
            inv.extractItem(plateSlot, 1, false);
            LOGGER.info("[mrb] 送餐交付：orderId={} counter={} maid={}", plateOrderId,
                    counterPos.toShortString(), maid.getUUID());
            if (offlineDelivery) {
                recycleOfflinePayout(level, deliverPlayer, maid.getOwnerUUID(), coinsBefore,
                        plateOrderId);
            }
            return true;
        }
        LOGGER.warn("[mrb] 送餐: API 交付被拒 result={} orderId={}（盘留包下拍重试）",
                result, plateOrderId);
        return false;
    }

    /**
     * 离线交付回收腿（T-D6 2026-12-03——[4] 残余②③）：交付前后金币差值=回退原发钱臂落
     * 进假人的币（截断网关已承接时差值=0 无回收需求——金币蒸发主臂由 T-D2 补章消解）——
     * {@link CoinUtils#tryConsume} 清出假人币+{@link PlayerRefunds#refund} 挂主人户头
     * （离线恒走 pending.merge，登录 grantOnLogin 自动发放——仓内既有 SavedData 回补队列
     * 单源，零新增持久面）；prestige 无离线持久面=登记缩水（WARN 明示玩家知情——判断书
     * §四-2 知情取舍不扩处置面）。无论差值多寡落一条节流 WARN（错误必须响）。
     * 差值读数推演项=SDM 币模式（真机未知集）经 CurrencyHelper 反射读假人——R2-fix C.2：
     * 背包扣减失败臂跳过 refund 防双计（tryConsume 返回值已消费），SDM 账户读数推演残余
     * 仍归真机复验面兜底（钉DELIVERY-RECYCLE 锚行为面）。
     */
    private static void recycleOfflinePayout(ServerLevel level, Player deliverPlayer,
            UUID ownerUuid, int coinsBefore, String orderId) {
        int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;
        String coinNote;
        if (gain > 0) {
            // R2-fix C.2——tryConsume 返回值已消费（原形态忽略返回值：SDM 币模式读数走账户
            // 而背包路径扣减恒假、refund 照行=双计）；失败臂=币不扣+refund 不发+节流 WARN
            // 可见（错误必须响，coinNote 承载失败语义经既有 ：241 节流 WARN 出面）
            if (CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)) {
                PlayerRefunds.get(level.getServer()).refund(level.getServer(), ownerUuid,
                        OWNER_PROFILE_NAME, gain);
                coinNote = "回退原发钱 " + gain + " 币已回收挂账主人待领";
            } else {
                coinNote = "SDM 币模式（背包路径扣减失败）跳过回收防双计——残余读数面真机复验兜底";
            }
        } else {
            coinNote = "金币经截断网关入店账（差值=0 无回收需求）";
        }
        String key = level.dimension().location() + "|bridge|DeliveryBridge|offline-delivery";
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200L)) {
            LOGGER.warn("[mrb] 离线主人交付（金币：{}；prestige 未记主人名下——离线无持久面，登记缩水）："
                            + "orderId={} owner={}", coinNote, orderId, ownerUuid);
        }
    }

    /**
     * 交付身份解析（0.3.12 getMaidOwner:198-225 直迁保形）：女仆主人在线=真实玩家；
     * 离线=主人 UUID 的 FakePlayer 交付身份（T-D6 订正——旧注「交付记账身份保真——
     * CoinUtils/Prestige 记在主人名下」被 R1 验真证伪：金币经截断网关入店账/回退臂由
     * {@link #recycleOfflinePayout} 回收挂账；prestige 离线缩水=登记不修知情取舍）。
     */
    @Nullable
    private static Player getMaidOwner(ServerLevel level, EntityMaid maid) {
        try {
            UUID ownerUuid = maid.getOwnerUUID();
            if (ownerUuid == null) {
                return null;
            }
            if (level.getServer() != null) {
                ServerPlayer realPlayer = level.getServer().getPlayerList().getPlayer(ownerUuid);
                if (realPlayer != null) {
                    return realPlayer;
                }
                FakePlayer fakePlayer = FakePlayerFactory.get(level,
                        new GameProfile(ownerUuid, OWNER_PROFILE_NAME));
                fakePlayer.moveTo(maid.getX(), maid.getY(), maid.getZ(), maid.getYRot(),
                        maid.getXRot());
                return fakePlayer;
            }
        } catch (Throwable t) {
            LOGGER.warn("[mrb] 送餐: 获取主人身份失败 maid={}", maid.getUUID(), t);
        }
        return null;
    }
}
