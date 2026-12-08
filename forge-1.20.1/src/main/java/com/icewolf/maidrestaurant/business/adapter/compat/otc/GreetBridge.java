package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.core.OrderGenerator;
import cn.breezeth.ordertocook.core.OrderNpcManager;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 迎宾桥（D-3 桥收编——真机清偿批 2026-12-03，Neo 主册对拍 §2 D-3 同形回植）：
 * fork 接待线 OTC 接触面单源（wiki 0.4 拍板「OTC 内部类调用收进世界适配层唯一接触面」
 * :516/:573+机制 4 :732「OrderNpcManager 调用收进 compat.otc 桥」）——WaiterGreetTask
 * 类内直调 OrderGenerator/OrderNpcManager/DataCompat（对拍 D-3 P3 形态偏离）收编本类，
 * 行为类薄壳化。
 *
 * <p><b>形态差值申报（对 Neo GreetBridge）</b>：①tag 常量=字面收口（0.5.3/1.3.6 forge
 * 件 OrderNpcManager TAG 族=private〔javap 实证〕——Neo 件 public 直引形态不适用本线）；
 * ②桥粒度=原语级（产纸/补丁+通知/切队/三读面分立）——Neo=单入口 greet() 内聚全序；
 * 差因=<b>行为语义保形</b>（对拍 D-02/D-04/D-05 已申报失败臂偏离=F-8110 tag 后置/
 * F-9244 模拟预检/isEmpty 显式拒，均在 WaiterGreetTask 壳内时序承载——收形态不改行为
 * 是 D-3 本批硬约束，单入口内聚会迫使 tag 时序变 Neo 形）。③原语复用面：
 * {@link #resolveGuestMachine}/{@link #awaitingGreet} 原壳内 private 单点收编=R18
 * 单源化副产品（壳与未来消费面共引）。</p>
 *
 * <p>API 实证（OTC 1.3.6 forge jar 42b6d9fb——WaiterGreetTask 类注 javap 取证链沿用）：
 * OrderGenerator.generateWalkInOrder(ServerLevel,BlockPos,int,long,String,List&lt;Item&gt;)
 * public static；OrderNpcManager.tagNpc(Player,String,long,long,LivingEntity)/
 * changeToNormalTeam(ServerLevel,LivingEntity) public static（Player=null=devMode 分支
 * null 安全）；OrderMachineBlockEntity.getBoundBoardMenuFoods(ServerLevel,BlockPos)/
 * ensureMachineId(ServerLevel) public static；DataCompat.copy(ItemStack)/set(ItemStack,
 * CompoundTag) public static。本类无实例字段态（静态面仅 LOGGER 日志器），跨女仆共享安全。</p>
 *
 * <p>F-9265 跨女仆认领面（真机debug修复批 2026-12-03 Neo 同形回植 2026-12-04——发现即认领，
 * tag 前置化）：复数侍者 check 同拍命中同一 walk-in 客各自走位=齐走病灶（台账增补⑦），修法=
 * 客侧认领 tag {@link #TAG_GREET_CLAIM}（形态=mrb_greet_claim:&lt;claimerUUID&gt;:&lt;expireAt&gt;）
 * +TTL 自愈防死锁：认领面选型=客 NPC persistable tag（entity tags 随实体存档，客 despawn
 * 自动清零；TTL 判据=gameTime 对期，重启后旧 tag 自动失效——RuntimeState 注册表方案需
 * 自建 eviction+重启丢态两害，判定弃用）。谓词 {@link #claimedByOtherMaid}（发现面过滤）
 * 与 {@link #claimCustomer}（发现即认领，幂等续认领刷新 TTL）成对——同判据单源复用
 * （R2[3]：claimCustomer 进口处谓词一次，判据复制清零）；他人有效认领被删=谓词失效
 * 漂移信号 WARN 必响（认领冲突观测面）。</p>
 */
public final class GreetBridge {

    /** OTC walk-in 幂等 tag（OrderNpcManager.handleWalkInNpc 字面——forge 件 private 收口）。 */
    public static final String TAG_WALKIN = "otc_walkin";

    /** 迎宾已接待 tag（stripWalkInTags 字面；F-8110=建纸成功时点落）。 */
    public static final String TAG_WALKIN_INTERACTED = "otc_walkin_interacted";

    /** 客等级 tag 前缀（handleWalkInNpc 字面；WalkInNpcManager.spawn 写入）。 */
    public static final String TAG_LEVEL_PREFIX = "otc_level:";

    /** spawn tick tag 前缀（WalkInNpcManager.spawn 写入）。 */
    public static final String TAG_SPAWN_TIME_PREFIX = "otc_walkin_spawn_time:";

    /** spawn 系统毫秒 tag 前缀（跨重启换算源）。 */
    public static final String TAG_SPAWN_SYS_PREFIX = "otc_walkin_spawn_sys:";

    /** 客绑定机位 tag 前缀（spawn 无条件写入=F-9243 绑店权威）。 */
    public static final String TAG_MACHINE_POS_PREFIX = "otc_walkin_machine_pos:";

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/GreetBridge");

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
     * 待接待谓词（发现面与动作面同谓词单源——客带 otc_walkin 且未 interacted；
     * 与 OTC 玩家右键路径同谓词）。
     */
    public static boolean awaitingGreet(LivingEntity entity) {
        return entity.getTags().contains(TAG_WALKIN)
                && !entity.getTags().contains(TAG_WALKIN_INTERACTED);
    }

    /**
     * spawnTick 读取三臂（handleWalkInNpc 原生同序+原生 -1 哨兵变量模式，F-9252）：
     * spawnTick=-1 起值→臂 1 解析 spawn_time（坏格式/解析值==-1 均不采用，下探）→
     * 臂 2 解析 spawn_sys 且源值!=-1 才换算（缺此判则 -1 换算出 gameTime 兜底为 0）→
     * 臂 3 gameTime 兜底。坏格式 tag=数据缺陷面——回退下探臂继续（tag 无业务分支）。
     */
    public static long readSpawnTick(ServerLevel level, LivingEntity guest) {
        long spawnTick = -1L;
        for (String tag : guest.getTags()) {
            if (tag.startsWith(TAG_SPAWN_TIME_PREFIX)) {
                try {
                    spawnTick = Long.parseLong(tag.substring(TAG_SPAWN_TIME_PREFIX.length()));
                } catch (NumberFormatException ignored) {
                    spawnTick = -1L; // 坏格式复位哨兵下探 sys 臂
                }
                break;
            }
        }
        if (spawnTick == -1L) {
            for (String tag : guest.getTags()) {
                if (tag.startsWith(TAG_SPAWN_SYS_PREFIX)) {
                    try {
                        long spawnSys = Long.parseLong(tag.substring(TAG_SPAWN_SYS_PREFIX.length()));
                        if (spawnSys != -1L) {
                            long elapsedMs = Math.max(0L, System.currentTimeMillis() - spawnSys);
                            long elapsedTicks = (elapsedMs + 49L) / 50L;
                            spawnTick = Math.max(0L, level.getGameTime() - elapsedTicks);
                        }
                    } catch (NumberFormatException ignored) {
                        // 坏格式复位哨兵（保持 -1）下探 fallback 臂
                    }
                    break;
                }
            }
        }
        if (spawnTick == -1L) {
            spawnTick = level.getGameTime();
        }
        return spawnTick;
    }

    /** 客等级读取（otc_level: 标签；缺臂/坏格式/≤0 回 1=handleWalkInNpc 原生同口径）。 */
    public static int readGuestLevel(LivingEntity guest) {
        for (String tag : guest.getTags()) {
            if (tag.startsWith(TAG_LEVEL_PREFIX)) {
                try {
                    return Math.max(1, Integer.parseInt(tag.substring(TAG_LEVEL_PREFIX.length())));
                } catch (NumberFormatException ignored) {
                    break;
                }
            }
        }
        return 1;
    }

    /**
     * 客绑定机解析（F-9243 绑店权威）：读客身 {@code otc_walkin_machine_pos:} 权威 tag
     * （spawn 无条件写入=forge jar javap 实证），解析+双校验（已加载+机 BE 判型）通过才
     * 采用；缺 tag/坏格式/校验失败=null（调用方回落女仆最近配对机）。
     */
    @Nullable
    public static OrderMachineBlockEntity resolveGuestMachine(ServerLevel level, LivingEntity guest) {
        for (String tag : guest.getTags()) {
            if (tag.startsWith(TAG_MACHINE_POS_PREFIX)) {
                try {
                    BlockPos machinePos = BlockPos.of(Long.parseLong(
                            tag.substring(TAG_MACHINE_POS_PREFIX.length())));
                    if (level.isLoaded(machinePos)
                            && level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine) {
                        return machine;
                    }
                } catch (NumberFormatException ignored) {
                    // 坏格式=数据缺陷面——null 回落臂，下窗重试
                }
                return null;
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
     * 产纸（复刻 handleWalkInNpc 产单序）：绑机立牌菜单→generateWalkInOrder。空返
     * （EMPTY）=OTC 产单空返——调用方 isEmpty 拒臂（F-9244 形，未 tag 可重推）。
     */
    public static ItemStack buildWalkInOrder(ServerLevel level, BlockPos machinePos,
                                             LivingEntity guest, int guestLevel, long spawnTick,
                                             String customerName) {
        List<Item> menuFoods = OrderMachineBlockEntity.getBoundBoardMenuFoods(level, machinePos);
        return OrderGenerator.generateWalkInOrder(level, guest.blockPosition(),
                guestLevel, spawnTick, customerName, menuFoods);
    }

    /**
     * 纸 NBT 机器面补丁+NPC 通知（复刻 handleWalkInNpc 补丁序：DataCompat.copy→
     * order_machine 三键〔pos_long/dimension/id 照原序〕→DataCompat.set→expiry 双键读→
     * tagNpc(null,...)——Player 形参仅 devMode 消息用、null 安全）。返回补丁后 nbt
     * （copy null=补丁与 tagNpc 跳过照原结构——调用方观测面分句）；order 不可变参数面
     * =调用方保证已产非空纸。
     */
    @Nullable
    public static CompoundTag bindAndNotify(ServerLevel level, ItemStack order, BlockPos machinePos,
                                            @Nullable OrderMachineBlockEntity machine,
                                            LivingEntity guest) {
        CompoundTag nbt = DataCompat.copy(order);
        if (nbt == null) {
            return null;
        }
        // T-D2 收编单源=OrderTranslator.stampOtcMachineFields（三键序照 onTake；machine
        // 缺位臂=客位兜底锚 BE 非机只盖 pos_long/dimension 两键——原内联同语义保形）
        OrderTranslator.stampOtcMachineFields(level, machine, machinePos, nbt);
        DataCompat.set(order, nbt);
        long expiryTick = nbt.contains("ExpiryTick") ? nbt.getLong("ExpiryTick") : -1L;
        long expirySys = nbt.contains("ExpiryTime") ? nbt.getLong("ExpiryTime") : -1L;
        OrderNpcManager.tagNpc(null, nbt.getString("OrderId"), expiryTick, expirySys, guest);
        return nbt;
    }

    /** 切队（changeToNormalTeam——otc_npc_normal 队伍；tagNpc 后调用=handleWalkInNpc 原序）。 */
    public static void switchToNormalTeam(ServerLevel level, LivingEntity guest) {
        OrderNpcManager.changeToNormalTeam(level, guest);
    }
}
