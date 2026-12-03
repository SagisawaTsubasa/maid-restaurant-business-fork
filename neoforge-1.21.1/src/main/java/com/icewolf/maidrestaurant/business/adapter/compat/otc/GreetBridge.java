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
 * 与 {@link #claimCustomer}（发现即认领，幂等续认领刷新 TTL）成对——同判据单源复用
 * （R2[3]：claimCustomer 进口处谓词一次，判据复制清零）；他人有效认领被删=谓词失效
 * 漂移信号 WARN 必响（认领冲突观测面）。</p>
 */
public final class GreetBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/GreetBridge");

    /** OTC stripWalkInTags :1381-1383 字面前缀（OTC 无 public 常量，本类收口）。 */
    public static final String TAG_WALKIN_INTERACTED = "otc_walkin_interacted";
    /** 客等级 tag 前缀（OrderToCookMod :300 字面；WalkInNpcManager spawn :45 写入）。 */
    public static final String TAG_LEVEL_PREFIX = "otc_level:";

    /**
     * 认领 tag 前缀（F-9265——后接 claimerUUID:expireAt:firstClaimAt 三段；T-D5 腿①扩
     * 总龄锚第四段，旧三段形态兼容臂见 parseClaimTag；mrb 前缀=本 mod 私有面与 OTC
     * stripWalkInTags 剥离域隔离，tagNpc 重打不互扰，残留至客 despawn 自清/释放腿即时清）。
     */
    public static final String TAG_GREET_CLAIM = "mrb_greet_claim:";
    /** 认领 TTL（tick——覆盖 24 格走位+接待全程≈60t 的 3 倍余量；过期即他女仆可接手）。 */
    public static final long CLAIM_TTL_TICKS = 200L;
    /**
     * 认领总龄上限（T-D5 腿① 2026-12-03——3×TTL=600t 覆盖 3 轮走位尝试窗：「活着但
     * 到不了」的认领者续租受此封顶，超龄认领视为过期他女仆可接手——TTL 防死锁只覆盖
     * 「认领者消失」缺口的补全面）。
     */
    public static final long CLAIM_MAX_TOTAL_AGE_TICKS = 3 * CLAIM_TTL_TICKS;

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
     * 客认领有效判定（F-9265 发现面过滤谓词单源；T-D5 腿①扩总龄判据）：存在有效 claim tag
     * （未过 TTL∧总龄未超 {@link #CLAIM_MAX_TOTAL_AGE_TICKS}）且认领者非本女仆=true；
     * 本女仆自己认领=false（续走正常）；无 claim/已过期/总龄超限/坏 tag=false（过期接手+
     * 坏 tag 自愈——坏 tag 节流 WARN 观测；总龄超限=「活着但到不了」的无限续租封顶，
     * 他女仆可接手）。TTL 判据=gameTime 对期（重启后旧 tag 自动失效=防死锁第二道；
     * 客 despawn=第一道自清）。
     */
    public static boolean claimedByOtherMaid(LivingEntity customer, UUID maidUuid, long now) {
        for (String tag : customer.getTags()) {
            if (!tag.startsWith(TAG_GREET_CLAIM)) {
                continue;
            }
            ClaimInfo info = parseClaimTag(tag);
            if (info == null) {
                warnBadClaimTag(customer);
                return false;
            }
            if (now < info.expireAt() && !info.claimer().equals(maidUuid)
                    && now - info.firstClaimAt() <= CLAIM_MAX_TOTAL_AGE_TICKS) {
                return true;
            }
        }
        return false;
    }

    /**
     * 发现即认领（F-9265——幂等续认领刷新 TTL；T-D5 腿①总龄上限语义：续认领〔自己的有效
     * claim〕保持 firstClaimAt 不变只刷 expireAt=总龄累计，新认领 firstClaimAt=now 重锚——
     * 无限续租自此被 {@link #CLAIM_MAX_TOTAL_AGE_TICKS} 封顶）：删旧 claim tag（理论至多
     * 1 个，防御残留多删）+打新 tag（四段=claimerUUID:expireAt:firstClaimAt）。他人有效
     * 认领被删=谓词过滤失效漂移信号 WARN 必响（认领冲突观测面——正常三路：自己续认领/
     * 他人过期接手/超龄接管，后两路 INFO 不响、超龄接管零日志〔R2[3]——takeoverLive=
     * 谓词单源复用后本 WARN 常态静默=漂移探测器正确形态〕）；坏 tag 静默删除（观测面在谓词侧
     * warnBadClaimTag 单点，删除即自愈）。claim tag 清理=despawn 自清+T-D5 腿③
     * releaseClaim（接待未成 stop 到点臂即时清）；greet 成功后 tag 残留=interacted 后
     * 不再进发现面，despawn 兜底（shortcut: 成功面不即时清，<何时升级>=客 despawn 面变化
     * 或 claim tag 干扰其他 mod 扫描）。
     */
    public static void claimCustomer(LivingEntity customer, EntityMaid maid, long now) {
        UUID maidUuid = maid.getUUID();
        // R2[3]——takeoverLive=谓词单源复用（旧复制判据缺总龄项，超龄接管误报漂移 WARN）：
        // 进口处旧 tag 未删，谓词返回值即「live∧总龄未超∧他人」逐字同判据；坏 tag WARN
        // 归谓词侧 warnBadClaimTag 单点（javadoc 自述，循环内本就不重复响）
        boolean takeoverLive = claimedByOtherMaid(customer, maidUuid, now);
        long firstClaimAt = now; // T-D5 腿①——新认领锚=now；自己有效认领=续认领保旧锚（下循环覆写）
        for (String tag : List.copyOf(customer.getTags())) {
            if (!tag.startsWith(TAG_GREET_CLAIM)) {
                continue;
            }
            customer.removeTag(tag);
            ClaimInfo info = parseClaimTag(tag);
            if (info == null) {
                continue; // 坏 tag=过期自愈删除（谓词侧单点 WARN，此处不重复响）
            }
            if (info.expireAt() > now && info.claimer().equals(maidUuid)) {
                firstClaimAt = info.firstClaimAt(); // 续认领——首认锚保持只刷 expireAt
            }
        }
        customer.addTag(TAG_GREET_CLAIM + maidUuid + ":" + (now + CLAIM_TTL_TICKS) + ":" + firstClaimAt);
        if (takeoverLive) {
            String key = "mrb|bridge|GreetBridge|claim-takeover";
            if (RuntimeState.get().shouldLog(key, now, 1200L)) {
                LOGGER.warn("[mrb] 认领冲突：他人有效认领被覆盖（谓词过滤失效漂移信号——正常三路=续认领/过期接手/超龄接管，唯本条=谓词漏过滤真漂移）customer={} maid={}",
                        customer.blockPosition().toShortString(), maidUuid);
            }
        }
    }

    /**
     * 认领 tag 解析单源（T-D5 2026-12-03——R18 键面复制消解：claimedByOtherMaid/
     * claimCustomer/releaseClaim 三消费点共用；null=坏形态，观测面归谓词侧
     * warnBadClaimTag 单点）。四段=claimerUUID:expireAt:firstClaimAt；旧三段形态（重启窗
     * 内在场）缺省 firstClaimAt=expireAt-CLAIM_TTL_TICKS（兼容臂——防御深度，不依赖其出现）。
     */
    @Nullable
    private static ClaimInfo parseClaimTag(String tag) {
        String rest = tag.substring(TAG_GREET_CLAIM.length());
        int sep = rest.indexOf(':');
        if (sep <= 0 || sep == rest.length() - 1) {
            return null;
        }
        try {
            UUID claimer = UUID.fromString(rest.substring(0, sep));
            String tail = rest.substring(sep + 1);
            int sep2 = tail.indexOf(':');
            if (sep2 > 0 && sep2 < tail.length() - 1) {
                return new ClaimInfo(claimer, Long.parseLong(tail.substring(0, sep2)),
                        Long.parseLong(tail.substring(sep2 + 1)));
            }
            long expireAt = Long.parseLong(tail); // 旧三段形态（无第四段）
            return new ClaimInfo(claimer, expireAt, expireAt - CLAIM_TTL_TICKS);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 认领 tag 解析结果（T-D5 腿①——claimer/expireAt/firstClaimAt，总龄判据载体）。 */
    private record ClaimInfo(UUID claimer, long expireAt, long firstClaimAt) {
    }

    /**
     * 认领释放（T-D5 腿③——stop 到点臂接待未成时释放自己的 claim，他人 claim 不动；
     * parse 单源复用）。shortcut: 走位中途被上游抢占的 stop 拿不到客引用不即时释放，
     * <何时升级>=客引用可从 walkTarget 反推时补中途释放；防死锁由总龄上限+TTL 双兜底
     * （最坏挡他女仆窗=600t 有界）。
     */
    public static void releaseClaim(LivingEntity customer, UUID maidUuid) {
        for (String tag : List.copyOf(customer.getTags())) {
            if (!tag.startsWith(TAG_GREET_CLAIM)) {
                continue;
            }
            ClaimInfo info = parseClaimTag(tag);
            if (info != null && info.claimer().equals(maidUuid)) {
                customer.removeTag(tag);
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
            // T-D2 收编单源=OrderTranslator.stampOtcMachineFields（三键序照 onTake；machine
            // 缺位臂=客位兜底锚 BE 非机只盖 pos_long/dimension 两键——原内联同语义保形）
            OrderTranslator.stampOtcMachineFields(level,
                    level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine
                            ? machine : null,
                    machinePos, nbt);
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
