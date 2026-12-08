package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者任务认领桥（V5.0 侍者任务认领互斥批 M0——GreetBridge 跨女仆认领形态泛化单件；
 * 台账 F-93xx 预留待审后登记）。母本=GreetBridge 四形态（谓词/认领/幂等续认领/超时
 * 失效——GreetBridge.java :127-143 谓词、:158-186 认领、:76-84 TTL+总龄常量，F-9265/
 * T-D5 实证形态）；母本消费三形态逐项迁移：发现面谓词过滤→claim 成功才选定返回、
 * 幂等续认领保 firstClaimAt 只刷 expireAt、TTL+总龄双判据超时失效（懒删自愈）。
 *
 * <p>载体改判（与母本唯一结构差——逐笔论证）：母本载体=客 NPC persistable tag（目标
 * =实体，tag 随实体存档/客 despawn 自清）；本桥目标=BlockPos/orderId 无实体 tag 载体
 * （写 BE NBT=污染上游存档数据面弃用）→ 载体=RuntimeState 在册表（JVM 内存态，
 * clearRuntimeState 跨存档整清=判据① F-7958 结构性挂接零新增清理点）。重启丢态窗=
 * 全体认领清零重选，与 TTL 失效同族自愈语义（危害=重启瞬间一次齐走概率面，计划书
 * §5b 知情）。GreetBridge 保持原样（顾客认领既有行为零回归面——计划书 M0 最小 diff
 * 裁定项：tag 载体与注册表载体机制不同无法共享实现，改薄壳的回归面=真机齐走病灶
 * 根治件，收益零）。</p>
 *
 * <p>TTL 放大论证：母本 200t=24 格走位+接待全程 60t 的 3 倍余量；本桥消费链最长
 * =WaiterWashTask 驻留等待 1200t+移动 200t（T-D4/F-9266 双超时常量同族）→
 * TTL=1600t 覆盖全链（行为激活后 check 不再跑、tick 不续认领=单次 claim 覆盖
 * 链全程的设计；Restock 两段走位 120-180t 同覆盖）。总龄上限=3×TTL 照母本
 * （「活着但到不了」无限续租封顶）。滞留锁上限=TTL 1600t（80s，母本 200t 同判
 * 放大——stop 全出口 releaseAll+check catch 释放已覆盖主动面，TTL 只兜 crash 级漏网）。</p>
 *
 * <p>域裁定（键=「维度|域|目标id」三元组——计划书 §5b 域前缀隔离拍板面+F-9374 维度
 * 分量：posLong=维度内局部坐标、orderId=OtcRuntimeIdState per-dimension 按维发号，
 * 无维度分量=跨维同键系统性碰撞；维度在先与 RuntimeState.shopKey 同族格式）：域=互斥域
 * 语义按目标类型定，非任务 UID——DOMAIN_RESTOCK_PLATE（缺额盘架）跨 Wash/Restock
 * 统一：findDeficitPlateShelf 两任务共享消费单源（T7/F-9248 收口）+putCleanPlateToShelf
 * 两遍法 setBlock 属性写并发覆盖=盘计数丢失竞态（先 setBlock 后 extract 补偿序），
 * 域分裂=互斥失效；同型跨域共存面=只读料源（皮革源/净盘源可同落一个普通容器——宿主
 * CommonStorage priority 5 覆盖任意带 ItemHandler.BLOCK 能力的 BE，两腿均只 extract
 * 无共享属性写，跨域并存=合法并发非互斥失效）。
 * shortcut: 两料源域分裂暂缓，升级=任一料源腿引入非单拍写入补偿时合并为 DOMAIN_RESTOCK_SOURCE。
 * 同拍竞态安全=MC 服务端主线程单线程（行为 check 串行，谓词→claim 同点绑定无交错窗）。</p>
 *
 * <p>释放契约（审查重点②释放完整性）：check false 出口+stop 尾+check guard catch
 * 全出口释放点 {@link #releaseAll}（Plate/Serve check false 出口可证零认领=claim⟺非空
 * 返回绑定不变式不释放，Restock/Wash 补出口释放=F-9372/F-9373；按认领者全清——侍者
 * 行为 TARGET_POS 锁互斥=同女仆同时至多一个差事行为在跑，stop 时自己名下认领均属
 * 本行为链残留，全清无误删面）；母本
 * releaseClaim 按实体单点形态在注册表载体下泛化为 releaseAll=全出口释放承载，
 * TTL+总龄兜底保留（计划书 §5b「超时失效兜底必须随迁移保留」）。</p>
 */
public final class MrbTaskClaimBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/MrbTaskClaimBridge");

    /**
     * 认领 TTL（tick——覆盖最长任务链=Wash 驻留等待 1200t+移动 200t+余量 200t；
     * 母本 GreetBridge.CLAIM_TTL_TICKS=200t 的同判放大版，论证见类注）。
     */
    public static final long CLAIM_TTL_TICKS = 1600L;

    /** 认领总龄上限（母本 3×TTL 同判——续租封顶防「活着但到不了」无限续租）。 */
    public static final long CLAIM_MAX_TOTAL_AGE_TICKS = 3 * CLAIM_TTL_TICKS;

    /** M1 装盘互斥域（餐齐台位——TakeoutBox 判齐面）。 */
    public static final String DOMAIN_PLATE = "plate";
    /** M2 洗碗互斥域（洗碗机位——READY/IDLE 两臂同域，BE 状态机天然互斥不冲突）。 */
    public static final String DOMAIN_WASH = "wash";
    /** M3 送餐互斥域（orderId 天然键）。 */
    public static final String DOMAIN_SERVE = "serve";
    /** M4 包装袋腿互斥域（缺额纸架位）。 */
    public static final String DOMAIN_RESTOCK_PAPER = "restock-paper";
    /**
     * M4 盘腿互斥域（缺额餐盘架位——<b>Wash 归架臂共享统一域</b>：两任务对同一盘架
     * 同动作，域分裂=两遍法 setBlock 并发覆盖盘计数丢失，论证见类注；固定单源字面
     * 不随调用方 taskUid 分裂）。
     */
    public static final String DOMAIN_RESTOCK_PLATE = "restock-plate";
    /** M4 包装袋腿互斥域（皮革料源位）。 */
    public static final String DOMAIN_RESTOCK_LEATHER = "restock-leather";
    /** M4 盘腿互斥域（净盘料源位）。 */
    public static final String DOMAIN_RESTOCK_PLATE_SRC = "restock-plate-src";

    private MrbTaskClaimBridge() {
    }

    /**
     * 认领目标键单点（维度|域|目标id 三元组——维度在先与 RuntimeState.shopKey 同族格式；
     * F-9374：posLong 维度内局部+orderId 按维发号，维度分量单源于此一点=键面全配对面
     * （claim/谓词/懒删）自动继承，改键面必 grep 全部配对面〔R18〕）。
     */
    public static String claimKey(String dim, String domain, String targetId) {
        return dim + "|" + domain + "|" + targetId;
    }

    /**
     * 目标认领有效判定（母本 claimedByOtherMaid 泛化——发现面过滤谓词单源）：存在
     * 有效认领（未过 TTL∧总龄未超 {@link #CLAIM_MAX_TOTAL_AGE_TICKS}）且认领者非本
     * 女仆=true；本女仆自己认领=false（续走正常）；无认领/已过期/总龄超限=false
     * （过期接手+懒删自愈——过期条目即删防膨胀，母本坏 tag 自愈同位；内存表 record
     * 强型无坏形态面，母本 warnBadClaimTag 观测位不迁移）。
     */
    public static boolean claimedByOtherMaid(String dim, String domain, String targetId,
            UUID maidUuid, long now) {
        String key = claimKey(dim, domain, targetId);
        RuntimeState.TaskClaim entry = RuntimeState.get().getTaskClaim(key);
        if (entry == null) {
            return false;
        }
        if (isExpired(entry, now)) {
            RuntimeState.get().removeTaskClaim(key); // 过期懒删自愈（母本过期接手同语义，零日志）
            return false;
        }
        return !entry.claimer().equals(maidUuid);
    }

    /**
     * 发现即认领（母本 claimCustomer 泛化——幂等续认领刷新 TTL；总龄语义同母本：
     * 续认领〔自己的有效认领〕保 firstClaimAt 不变只刷 expireAt=总龄累计，新认领
     * firstClaimAt=now 重锚——无限续租受 {@link #CLAIM_MAX_TOTAL_AGE_TICKS} 封顶）。
     * 调用契约=谓词先行（发现面 {@link #claimedByOtherMaid} 过滤后才认领——母本同
     * 形态）；他人有效认领在位时覆盖+takover 漂移 WARN 必响（谓词过滤失效漂移信号
     * ——正常三路=续认领/过期接手/超龄接管，唯本条=谓词漏过滤真漂移；母本
     * GreetBridge.java :179-185 同位同构，主线程串行下防御性探测器常态静默）。
     */
    public static void claim(String dim, String domain, String targetId, UUID maidUuid, long now) {
        String key = claimKey(dim, domain, targetId);
        RuntimeState.TaskClaim existing = RuntimeState.get().getTaskClaim(key);
        boolean takeoverLive = existing != null && !isExpired(existing, now)
                && !existing.claimer().equals(maidUuid);
        long firstClaimAt = now; // 新认领锚=now；自己有效认领=续认领保旧锚（下分支覆写）
        if (existing != null && !isExpired(existing, now)
                && existing.claimer().equals(maidUuid)) {
            firstClaimAt = existing.firstClaimAt();
        }
        RuntimeState.get().putTaskClaim(key,
                new RuntimeState.TaskClaim(maidUuid, now + CLAIM_TTL_TICKS, firstClaimAt));
        if (takeoverLive) {
            // 节流键族别申报（RuntimeState.shouldLog javadoc 判据⑥——无店坐标键须注明族别）：
            // 桥面族别=维度+域粒度（takeover=谓词漏过滤防御探测，域粒度定位足够，无店坐标面）
            String throttleKey = dim + "|mrb|bridge|MrbTaskClaimBridge|claim-takeover|" + domain;
            if (RuntimeState.get().shouldLog(throttleKey, now, 1200L)) {
                LOGGER.warn("[mrb] 任务认领冲突：他人有效认领被覆盖（谓词过滤失效漂移信号——正常三路=续认领/过期接手/超龄接管，唯本条=谓词漏过滤真漂移）domain={} target={} maid={}",
                        domain, targetId, maidUuid);
            }
        }
    }

    /**
     * 全量释放（stop 全出口释放单点——该女仆名下全部认领清零；域面误删分析见类注
     * 释放契约段）。母本 releaseClaim 按实体+claimer 的域窄形态泛化为按 claimer 全清
     * =审查重点②（stop 全出口释放防滞留锁）承载面。
     */
    public static void releaseAll(UUID maidUuid) {
        RuntimeState.get().removeTaskClaimsOf(maidUuid);
    }

    /**
     * 过期判定（TTL+总龄双判据——母本 claimedByOtherMaid 判据段单源：有效=
     * now&lt;expireAt∧now-firstClaimAt≤总龄上限）。
     */
    private static boolean isExpired(RuntimeState.TaskClaim entry, long now) {
        return now >= entry.expireAt()
                || now - entry.firstClaimAt() > CLAIM_MAX_TOTAL_AGE_TICKS;
    }
}
