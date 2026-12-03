package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.core.OrderGenerator;
import cn.breezeth.ordertocook.core.OrderNpcManager;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.utils.InvUtil;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 迎宾桥（fork 接待线 OTC 接触面单源——wiki 0.4 编排层 :516 迎宾 Greet=0.4 拍板沿用
 * 0.2.4 自研接待桥形态：复刻 OTC 玩家右键接待语义，OTC 内部类调用收进 compat.otc 桥
 * 唯一接触面；WP12 主题①新写，Neo 基准线）。
 *
 * <p>复刻源=OTC 1.3.6 反编译 OrderToCookMod.handleWalkInNpc（:250-358，反编译树
 * D:\project\temp\v5-api-autopsy\src-ordertocook-1.3.6，本批全量重取禁沿用旧行号）
 * 三步语义逐段保形：①生成订单纸=OrderGenerator.generateWalkInOrder（OrderGenerator
 * :40 public static，六参重载）+菜单=getBoundBoardMenuFoods（OrderMachineBlockEntity
 * :573 public static）+NBT 机器面补丁（DataCompat.copy/set :15/:20 public+
 * ensureMachineId :1022 public——pos_long/dimension/id 三键照原序）
 * ②OrderNpcManager.tagNpc（:1121 public——player 形参仅 devMode 消息消费 :1155，
 * null 安全实证；expiryTick/expirySys 自产单 NBT 带 ExpiryTick/ExpiryTime）
 * ③OrderNpcManager.changeToNormalTeam（:309 public，otc_npc_normal 队伍）。
 * 客态守卫与防重复=原 :255-260 保形（otc_walkin∧非 interacted 才接待，interacted
 * 打标先于全部读取——与 OTC 玩家路径同标天然互斥防双接待）。</p>
 *
 * <p>差异三笔（对照原语义逐笔）：①纸入女仆背包=InvUtil.getItemToMaid（0.5.3 反编译
 * :275 public——insertItemStacked 满则女仆脚边 spawnAtLocation 掉落可见）替代玩家背包
 * （wiki :516「纸入女仆背包沿 0.2.4」拍板面）——背包为迎宾腿中途态，落台段由
 * WaiterGreetTask 臂②承接（wiki :559，R1-fix T1/F-9242）；②音效腿省略（EXPERIENCE_ORB_PICKUP
 * =外观面，行为面等价——WaiterRestockTask 放架段同口径先例）；③tag 前缀常量直引 OTC
 * public 单源（OrderNpcManager.TAG_WALKIN 族 :73-77），otc_walkin_interacted 与
 * otc_level: OTC 侧无 public 常量（stripWalkInTags :1379 字面面）=本类常量收口。</p>
 *
 * <p>失败臂：spawnTick 三层兜底照原序（tick tag→sys tag 换算→gameTime）；copy null
 * 时跳过 tagNpc 照原结构（:348 tagNpc 在 if 内、:351 切队与入包在 if 外逐字保形）
 * +节流 WARN（fork 纪律错误必须响——异常保存面非常态）。本类无字段态，跨女仆共享安全。</p>
 *
 * <p>F-9265 跨女仆认领面（真机 debug 修复批 2026-12-03——发现即认领，tag 前置化）：复数
 * 侍者 check 同拍命中同一 walk-in 客各自走位=齐走病灶（台账增补⑦），修法=客侧认领 tag
 * {@link #TAG_GREET_CLAIM}（形态=mrb_greet_claim:&lt;claimerUUID&gt;:&lt;expireAt&gt;）
 * +TTL 自愈防死锁：认领面选型=客 NPC persistable tag（entity tags 随实体存档，客 despawn
 * 自动清零；TTL 判据=gameTime 对期，重启后旧 tag 自动失效——RuntimeState 注册表方案需
 * 自建 eviction+重启丢态两害，判定弃用）。谓词 {@link #claimedByOtherMaid}（发现面过滤）
 * 与 {@link #claimCustomer}（发现即认领，幂等续认领刷新 TTL）成对；他人有效认领被删=
 * 谓词失效漂移信号 WARN 必响（认领冲突观测面）。</p>
 */
public final class GreetBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/GreetBridge");

    /** OTC stripWalkInTags :1381-1383 字面前缀（OTC 无 public 常量，本类收口）。 */
    public static final String TAG_WALKIN_INTERACTED = "otc_walkin_interacted";
    /** 客等级 tag 前缀（OrderToCookMod :300 字面；WalkInNpcManager spawn :45 写入）。 */
    public static final String TAG_LEVEL_PREFIX = "otc_level:";

    /**
     * 认领 tag 前缀（F-9265——后接 claimerUUID:expireAt 两段；mrb 前缀=本 mod 私有面
     * 与 OTC stripWalkInTags 剥离域隔离，tagNpc 重打不互扰，残留至客 despawn 自清）。
     */
    public static final String TAG_GREET_CLAIM = "mrb_greet_claim:";
    /** 认领 TTL（tick——覆盖 24 格走位+接待全程≈60t 的 3 倍余量；过期即他女仆可接手）。 */
    public static final long CLAIM_TTL_TICKS = 200L;

    private GreetBridge() {
    }

    /**
     * 待接待判定（发现面与动作面同谓词单源——客带 otc_walkin 且未 interacted；
     * 与 OTC 玩家右键路径 handleWalkInNpc :255-258 同谓词）。
     */
    public static boolean awaitingGreet(LivingEntity entity) {
        return entity.getTags().contains(OrderNpcManager.TAG_WALKIN)
                && !entity.getTags().contains(TAG_WALKIN_INTERACTED);
    }

    /**
     * 客店归属机位解析单源（T5/F-9246——greet 内联机器位 tag 解析收编；缺/坏标签返 null=
     * 发现面落选（保守正确：OTC walk-in 客必带标签，缺标签=异常态不该被本店接——
     * WaiterGreetTask findCustomer/customerNear 店归属过滤消费）；greet 动作面自行回落客
     * 当前位置（原码 :320 三层兜底语义保持）。坏标签=NumberFormatException 捕获返 null
     * （显式落选语义非静默装正常）。
     */
    @Nullable
    public static BlockPos machinePosOf(LivingEntity entity) {
        for (String tag : entity.getTags()) {
            if (tag.startsWith(OrderNpcManager.TAG_WALKIN_MACHINE_POS_PREFIX)) {
                try {
                    return BlockPos.of(Long.parseLong(tag.substring(OrderNpcManager.TAG_WALKIN_MACHINE_POS_PREFIX.length())));
                } catch (NumberFormatException ignored) {
                    return null; // 坏标签=发现面落选；greet 侧自行回落（原 :320 兜底语义由消费面承载）
                }
            }
        }
        return null;
    }

    /**
     * 客认领有效判定（F-9265 发现面过滤谓词单源）：存在有效 claim tag（未过 TTL）且
     * 认领者非本女仆=true；本女仆自己认领=false（续走正常）；无 claim/已过期/坏 tag
     * =false（过期接手+坏 tag 自愈——坏 tag 节流 WARN 观测）。TTL 判据=gameTime 对期
     * （重启后旧 tag 自动失效=防死锁第二道；客 despawn=第一道自清）。
     */
    public static boolean claimedByOtherMaid(LivingEntity customer, UUID maidUuid, long now) {
        for (String tag : customer.getTags()) {
            if (!tag.startsWith(TAG_GREET_CLAIM)) {
                continue;
            }
            String rest = tag.substring(TAG_GREET_CLAIM.length());
            int sep = rest.indexOf(':');
            if (sep <= 0 || sep == rest.length() - 1) {
                warnBadClaimTag(customer);
                return false;
            }
            try {
                UUID claimer = UUID.fromString(rest.substring(0, sep));
                long expireAt = Long.parseLong(rest.substring(sep + 1));
                if (now < expireAt && !claimer.equals(maidUuid)) {
                    return true;
                }
            } catch (IllegalArgumentException e) {
                warnBadClaimTag(customer);
                return false;
            }
        }
        return false;
    }

    /**
     * 发现即认领（F-9265——幂等续认领刷新 TTL）：删旧 claim tag（理论至多 1 个，防御
     * 残留多删）+打新 tag。他人有效认领被删=谓词过滤失效漂移信号 WARN 必响（认领冲突
     * 观测面——正常到达路径仅两种：自己续认领/他人过期接手 INFO 不响）；坏 tag 静默删除
     * （观测面在谓词侧 warnBadClaimTag 单点，删除即自愈）。claim tag 无清理臂=知情取舍：
     * greet 成功后客已 interacted（awaitingGreet=false 不再进发现面），TTL 兜底+despawn
     * 自清（shortcut: 不做 greet 后显式清 claim，<何时升级>=客 despawn 面变化或 claim
     * tag 干扰其他 mod 扫描）。
     */
    public static void claimCustomer(LivingEntity customer, EntityMaid maid, long now) {
        UUID maidUuid = maid.getUUID();
        boolean takeoverLive = false;
        for (String tag : List.copyOf(customer.getTags())) {
            if (!tag.startsWith(TAG_GREET_CLAIM)) {
                continue;
            }
            customer.removeTag(tag);
            String rest = tag.substring(TAG_GREET_CLAIM.length());
            int sep = rest.indexOf(':');
            if (sep > 0 && sep < rest.length() - 1) {
                try {
                    UUID claimer = UUID.fromString(rest.substring(0, sep));
                    long expireAt = Long.parseLong(rest.substring(sep + 1));
                    takeoverLive |= now < expireAt && !claimer.equals(maidUuid);
                } catch (IllegalArgumentException ignored) {
                    // 坏 tag=过期自愈删除（谓词侧单点 WARN，此处不重复响）
                }
            }
        }
        customer.addTag(TAG_GREET_CLAIM + maidUuid + ":" + (now + CLAIM_TTL_TICKS));
        if (takeoverLive) {
            String key = "mrb|bridge|GreetBridge|claim-takeover";
            if (RuntimeState.get().shouldLog(key, now, 1200L)) {
                LOGGER.warn("[mrb] 认领冲突：他人有效认领被覆盖（谓词过滤失效漂移信号——正常仅续认领/过期接手两路）customer={} maid={}",
                        customer.blockPosition().toShortString(), maidUuid);
            }
        }
    }

    /** 坏 claim tag 观测（群键节流——tag 由本 mod 同码写入，坏形态=漂移信号）。 */
    private static void warnBadClaimTag(LivingEntity customer) {
        String key = "mrb|bridge|GreetBridge|bad-claim";
        if (RuntimeState.get().shouldLog(key, 0L, 1200L)) {
            LOGGER.warn("[mrb] 客认领 tag 解析失败（过期自愈=他女仆可接手）customer={}",
                    customer.blockPosition().toShortString());
        }
    }

    /**
     * 接待动作点（复刻 handleWalkInNpc :255-358 全序）。返回 false=客已接待（防重复
     * 打标闸）；返回 true=接待全序执行毕（纸已产已入女仆包，tagNpc/切队已落）。
     */
    public static boolean greet(ServerLevel level, LivingEntity customer, EntityMaid maid) {
        if (!customer.getTags().contains(OrderNpcManager.TAG_WALKIN)) {
            return false;
        }
        if (customer.getTags().contains(TAG_WALKIN_INTERACTED)) {
            return false;
        }
        customer.addTag(TAG_WALKIN_INTERACTED);

        long spawnTick = -1L;
        for (String tag : customer.getTags()) {
            if (tag.startsWith(OrderNpcManager.TAG_WALKIN_SPAWN_TIME)) {
                try {
                    spawnTick = Long.parseLong(tag.substring(OrderNpcManager.TAG_WALKIN_SPAWN_TIME.length()));
                } catch (NumberFormatException ignored) {
                    // 原码 :267 同款吞解析失败走兜底（-1→sys 臂→gameTime 三层兜底恒有值，
                    // 不会以 -1 进入产单，非静默装正常）
                }
                break;
            }
        }
        if (spawnTick == -1L) {
            long spawnSys = -1L;
            for (String tag : customer.getTags()) {
                if (tag.startsWith(OrderNpcManager.TAG_WALKIN_SPAWN_SYSTEM_TIME)) {
                    try {
                        spawnSys = Long.parseLong(tag.substring(OrderNpcManager.TAG_WALKIN_SPAWN_SYSTEM_TIME.length()));
                    } catch (NumberFormatException ignored) {
                        // 同上，-1 走第三层兜底
                    }
                    break;
                }
            }
            if (spawnSys != -1L) {
                long elapsedMs = Math.max(0L, System.currentTimeMillis() - spawnSys);
                long elapsedTicks = (elapsedMs + 49L) / 50L;
                spawnTick = Math.max(0L, level.getGameTime() - elapsedTicks);
            }
        }
        if (spawnTick == -1L) {
            spawnTick = level.getGameTime();
        }

        int customerLevel = 1;
        for (String tag : customer.getTags()) {
            if (tag.startsWith(TAG_LEVEL_PREFIX)) {
                try {
                    customerLevel = Integer.parseInt(tag.substring(TAG_LEVEL_PREFIX.length()));
                } catch (NumberFormatException ignored) {
                    // 原码 :303 同款吞解析走默认 1
                }
                break;
            }
        }
        if (customerLevel <= 0) {
            customerLevel = 1;
        }

        BlockPos machinePos = machinePosOf(customer);
        if (machinePos == null) {
            machinePos = customer.blockPosition(); // 原码 :320 三层兜底语义保持（greet 动作面）
        }

        String customerName = customer.getCustomName() != null
                ? customer.getCustomName().getString()
                : Component.translatable("keyword.ordertocook.customer").getString();
        List<Item> menuFoods = OrderMachineBlockEntity.getBoundBoardMenuFoods(level, machinePos);
        ItemStack order = OrderGenerator.generateWalkInOrder(level, customer.blockPosition(),
                customerLevel, spawnTick, customerName, menuFoods);
        CompoundTag nbt = DataCompat.copy(order);
        if (nbt != null) {
            nbt.putLong("order_machine.pos_long", machinePos.asLong());
            nbt.putString("order_machine.dimension", level.dimension().location().toString());
            int machineId = 0;
            if (level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine) {
                machineId = machine.ensureMachineId(level);
            }
            if (machineId > 0) {
                nbt.putInt("order_machine.id", machineId);
            }
            DataCompat.set(order, nbt);
            String orderId = nbt.getString("OrderId");
            long expiryTick = nbt.contains("ExpiryTick") ? nbt.getLong("ExpiryTick") : -1L;
            long expirySys = nbt.contains("ExpiryTime") ? nbt.getLong("ExpiryTime") : -1L;
            OrderNpcManager.tagNpc(null, orderId, expiryTick, expirySys, customer);
        } else {
            LOGGER.warn("[mrb] 迎宾产单 NBT 保存失败（order_machine 补丁与 tagNpc 跳过，切队与入包照原结构继续）customer={}",
                    customer.blockPosition().toShortString());
        }
        OrderNpcManager.changeToNormalTeam(level, customer);
        InvUtil.getItemToMaid(maid, order);
        return true;
    }
}
