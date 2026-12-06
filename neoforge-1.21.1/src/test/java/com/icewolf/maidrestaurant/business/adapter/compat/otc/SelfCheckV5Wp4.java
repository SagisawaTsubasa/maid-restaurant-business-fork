package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import com.icewolf.maidrestaurant.business.domain.PrecookTargets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * V5neo-WP4 OTC 桥件面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp4} 任务跑；
 * 形态沿 SelfCheckV5Wp1/Wp2/Wp3 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件与
 * 构建产物零接触）。
 *
 * <p>防护面（R21 如实声明）：①端口行为面（headless 直调）=<b>缺口算式 gap 三态+超满足/
 * 超在途钳正</b>（OrderPaperPort.gap——账房端口表裁决单点）、<b>垫底让位判据四格真值表</b>
 * （precookYields）、<b>幂等键 UUID 派生确定性</b>（requestSource——UUID 直解/nameUUIDFromBytes
 * 双臂+空参大声抛）、PrecookTargets 自检（读写/NBT 往返/坏档三型+数值但非 int 截断面
 * ——直迁件自带钉面）；②桥件源钉（文本面）=OtcFaces 六出口形态（①dim-null retryable 恰 1/
 * ④⑤⑥已知维 retryable 恰 3/②③永久恰 2+isLoaded 闸+身份漂移臂+zone OTC 常量单源
 * 〔D-13 重锚——ATTRIBUTION 退役断言=R1-fix T2 起 countCodeOccurrences 代码行口径
 * （注释行豁免，负断言量具——countLines 整行口径对片段恒 0 假绿病灶修复）〕）、双拦 mixin
 * （mayPlace/mayPickup 双守卫+双 setReturnValue+json 双条目声明）、捕获三路（captureAtCounter/
 * captureAtClip 入口行+Router 捕获接线行+幂等刷新臂+重投臂夹面〔D-7——圈扫行+重放调
 * 计数+圈谓词计数+containment 序〕）、撤纸锚（PACKED 独立臂+COMPLETED/
 * EXPIRED 兜底臂随动作单源+静默臂 WARN+摘纸循环+双 Bus cancel）、圈末巡检接缝（Reconciler
 * 接线行+audit 核销双 cancel+产单行+圈楔死弃圈守卫）、读写分流（冰箱全开三闸/操作台禁取
 * 禁报/纸专槽拒收/槽 1..12/priority 6）、kinds 七键+七组 if↔return 相邻对（互换防，R3-fix
 * 主题 L 重建——原计数形态对互换零区分力见 F-8221）+每 return 恰 1 处计数（替换/重复防）、
 * 配对几何（WP9 机械同步=isWingNeighbor 翼几何恒等式+translator/faces/reconciler wingCoreOf
 * 接线行+四生产文件禁形 NOCOMPOSE，R3-fix 主题 I 后继；PROC-getID/SETUP-处理器注册两钉随
 * 0.5.3 C6 注册路由概念废除登记不重建——getProcessor 通道防线=runServer 门宿主直调生效）、
 * 撤纸空 id 防御闸（R3-fix 主题 J）、入口 1/2（kind null
 * 早退/counter 臂/双架短路/店归属解析/次半早退/recordBusiness 接线）、注册面（ForkOrderPaper
 * 物品行/PRECOOK_TARGETS 行/OtcSetup enqueueWork+mod bus 自动推断〔21.1.251〕）、纸面
 * NBT 键五常量+readSpec 幂等键校验+foods 精确判型+foods 跳过 DEBUG 观测腿（R3-fix 主题 K）、
 * 账本读面（positionsOfKind 双层声明+counts 精确判型；countOfKind 已随 2026-12-07 丙换源
 * 裁撤——钉LEDGER-READ countOfKind 检查项同批退役）。本批（R1-fix T5）新增面防线=静态存在锚
 * （5 组：甲双闸/缓存窗双锚/立牌直读臂/getAllEntities 调用/reinjection 独立承接）+runServer
 * 集成+真机清单——存在性锚不辨行为变体（R21② 残余声明）。不可静态钉面（残余，防线=runServer 集成门/真机清单）：生产面
 * mixin apply（SlotItemHandler 映射）、GUI 放/拿/换三动作与 creative 行为（施工定⑫真机）、
 * 捕获①③动作点（WP6/WP7）、配方树真世界配方面（RecipeCacheBuilder 依赖数据包）、预制巡检
 * 端到端、撤纸真机时序（PACKED 先于清纸槽）、让位行为面与毒纸注入（需 BE/宿主）。</p>
 *
 * <p>红变异逐钉命名（WP4 红拍 harness M1..M16 实跑定版账面；2026-11-28 红拍 16 轮全绿=归钉精确）：
 * M1 gap 正门 if(g&gt;0)→if(true)=钉PORT-gap 两格（超满足+超在途）+2；M2 gap 算式减→加=正缺口格 +1；
 * M3 yield 删合取=钉PORT-yield +1；M4 requestSource UUID 直解臂改派生=钉PORT-source 直解格 +1；
 * M5 空参守卫 if(false)=钉PORT-source 空参格 +1；M6 PrecookTargets put 值域守卫=钉PRECOOK +1；
 * M7 OtcStorage count 不报告行改写=钉STORAGE-count +1；M8 GuardMixin 删 mayPickup 守卫体=钉GUARD
 * mayPickup 格+双拒计数格 +2；M9 Router 删 retryable 入队臂=Wp3 钉B-接线改锚版 +1（Wp4 零增量）；
 * M10 OtcSetup 删处理器注册行=钉SETUP +1；M11 Reconciler 删巡检接线行（finishCircle seam 行）=
 * 钉AUDIT-接缝 +1；M12 OrderTranslator 删摘纸行=钉WITHDRAW 摘纸计数格 +1；M13 mixins.json 删
 * GuardMixin 条目=钉GUARD-json +1；M14 readSpec 幂等键校验 if(false)=钉PAPER-NBT +1；M15 次半
 * 判定行改写=钉KINDS-次半 +1；M16 captureAtCounter 双文件重命名（签名行+Router 调用点同步）=
 * 钉CAPTURE-路①②+钉CAPTURE-Router 接线行双锚 +2。原拟「零需求键」格=复合门钉（d≤0 需求门与
 * g&gt;0 正门联合排除，单一变异不可红=R23 判别力不达标）随批摘除；两轮实证校正留痕（错账修账面
 * 不修钉）：钉PORT-gap 用例断言初版误写 apple=2（在途=0 应为 3）；钉AUDIT-接缝初版只锚内层
 * 调用行（外层 seam 行删除不红）改双锚。</p>
 *
 * <p>R2-fix 新增变异账面（M17..M27，同日红拍续谱；主题 A~H+随批钉面）：M17 纸面判据三连
 * （isCounterCapture 判据体改 hasExec+satisfiedOf 回退 !hasExec+deliveryTargets 回退组合式）
 * =钉PAPER-CAPTURE 源钉+真值表+钉PROC-CAPTURE+钉PROC-TARGETS +4；M18 insertPaper 删让位臂=
 * 钉PROC-INSERT-YIELD +1；M19 OtcFaces 删归属卫生界块=钉OtcFaces-RADIUS +1；M20 Router 删
 * COMPLETED 撤纸臂=钉WITHDRAW-COMPLETED/EXPIRED 计数格 +1；M21 OrderTranslator 删 core 缺位臂
 * WARN=钉WITHDRAW-SILENT 计数格 +1；M22 process 改直调（摘 entryGuard 包裹）=钉PROC-GUARD +1；
 * M23 判型三连（PrecookTargets/ItemLedger/ForkOrderPaper readSpec TAG_INT→TAG_ANY_NUMERIC）=
 * 钉LEDGER-TAGINT+钉PAPER-FOODS-TAGINT +2（钉PRECOOK 截断用例并入 M6 起已红的聚合检查
 * =增量零——实证校正留痕：截断路径红证=首跑 joml 缺类栈轨迹证明 DoubleTag.getAsInt 经
 * deserializeNBT 执行+钉PRECOOK 聚合红在位；错账修账面不修钉）；M24 Reconciler 删 catch 内
 * dropCircle=钉RECON-DROPCIRCLE 计数格 +1；M25 注释化/翻转四连（GUARD mayPlace 行注释化+
 * SETUP 注册行注释化+count/extract 双闸条件翻转）=四源钉 +4；M26 补钉四连（删 recordBusiness
 * 接线行+删 request.source 行+captureAtCounter false→true+snapshotMiss 臂改 null）=四源钉 +4；
 * M27 MAX_N 16→15+KINDS return 替换（ORDER_MACHINE→COUNTERTOP）=钉PRECOOK-MAXN+钉KINDS-RETURN
 * 计数腿 +2，终态累积 Wp4 RED=40（Wp3 恒 1 自 M10 起）。〔R3-fix 勘误 F-8221：本段原记「KINDS
 * return 行互换」有误——R2 验真 harness 源码实证=替换型，真互换在旧计数钉下恒绿；历史 +2/40
 * 数值=旧单检口径的原样记录不改写，钉KINDS-RETURN 已重建为相邻对+计数双腿（见下段）。</p>
 *
 * <p>R3-fix 新增变异账面（M28..M37，主题 I/J/K/L 钉面）：M28 translator 撤纸链条件行改回
 * pairingPos().below() 错形=钉COREPOS-SITES+钉PAIRING-NOCOMPOSE-TR +2；M29 捕获链条件行同改=
 * 同两钉已红增量零（先红保持，RED=43）；M30 corePosOf 返回改 above=钉COREPOS-INV +1；M31
 * Reconciler 改回 raw below=钉COREPOS-AUDIT+钉PAIRING-NOCOMPOSE-RECON +2；M32 OtcFaces 同改=
 * 钉COREPOS-FACES+钉PAIRING-NOCOMPOSE-FACES +2；M33 ForkOrderProcessor 注入 pairingPos(machine
 * 字面=钉PAIRING-NOCOMPOSE-PROC +1；M34 withdraw-no-id 守卫 if(false)=钉WITHDRAW-NOID-GUARD
 * 计数 2→1 +1；M35 删 foodsOf 错型 DEBUG 行=钉PAPER-FOODS-DEBUG +1（累积终态 51）。M36/M37=
 * <b>对照轮</b>（副本全量重置后单变异实跑，非累积阶梯）：M36 真·互换（SHELF↔PLATE_SHELF
 * return 行对调）=钉KINDS-RETURN-PAIR 红、计数腿恒绿（RED=1——R20 命名变异「行互换」自此可红
 * 的区分力直接证明）；M37 替换型重跑（M27 的 KINDS 元组原样）=相邻对+计数双腿红（RED=2，
 * 订正后账面与实现自洽的对照）。钉KINDS-RETURN 拆双腿后 M27 替换变异连带相邻对腿：累积账面
 * M27=41（MAXN+COUNT+PAIR 各 +1；历史 40=旧单检口径不改写，错账修账面留痕）。</p>
 *
 * <p>WP10 退役重锚注记（2026-12-02 机制 2 B 方案）：ForkOrderPaper/ForkOrderProcessor 入队段
 * 退役=钉PAPER 族五钉/钉PROC 族七钉/钉PORT-yield/钉PAPER-CAPTURE 真值表/钉PAPER-CAPTURE-BAD
 * /钉CAPTURE-FALSE-ARG/钉REG-物品注册行随之裁除（退役面钉按退役裁除——派遣口径），语义存活面
 * 重锚=钉CARD 族（OtcRestockCards 键面/exec 判型/产单/gap/让位/cancel/摘卡）+钉CAPTURE 族
 * 重锚（幂等刷新臂新文案/区面接线/超限预警/无指南拒绝臂/foods 判型单点）+钉GUARD 换
 * isForkCard 判据+钉STORAGE-count 换菜槽实数面（施工定申报）+钉SETUP-立牌桥菜单规则接线行
 * 新增；历史 M 变异账面=原样记录不改写（错账修账面不修钉留痕纪律）。宣称面（R21）=本轮
 * 防护面声明与钉点逐一对齐，无「臂体互换必红」类超诺。</p>
 *
 * <p>判断书-R1 修复批钉面增补（2026-12-03 真机清偿批 R1-fix）：钉OtcFaces-RADIUS 机械
 * 重锚（T1——判据行参数化 maxDistSqr+三参重载签名行，两参委托默认保形）+钉CAPTURE-复合
 * exec 刷新臂（T2——R25② 锚 INFO 文案本体）+钉CARD-SUB-DISH（T5——快照写点恰 2+读面
 * 单源 subDishIdOf 恰 4）+钉CARD-COMPONENT-OBS（T6——zone 缺/失配方两 WARN 整行锚）。
 * 锚现值=修后码面实取（判断书 T7 §九「以实取订正窗口」条款）。宣称面（R21①）=各新钉
 * 按钉点如实写：源文本在位性钉，行为语义=runServer/真机面残余防线照旧。</p>
 *
 * <p>判断书-R1-fix 钉面增补（2026-12-03 对拍挂账批第 1 轮修复，五主题 T2 量具面收口）：
 * ①三处片段负断言改 countCodeOccurrences 代码行口径（[2]——ATTRIBUTION 退役/ANY_NUMERIC
 * 回退/fork_order_paper 注册回流三负断言恢复区分力，回植代码行即红=M2）；②钉REINJECT-CLIP
 * 补强（[4]——双签名在位锚消 indexOf=-1 真空+containment 双边界〔右锚=withdrawForEvent，
 * 夹面循环搬出 reinjectionAudit 体即红=M3〕+圈扫 offset 源 R/V 串计数锚〔改字面即红=M4〕）；
 * ③钉OtcFaces-RADIUS 机械重锚+补锚（T3 四参签名/圆柱判据行重锚+两参默认委托行〔M5〕+
 * inWaiterZone 判据两行〔M6〕）；④钉T1-ATTRIB-CALLSITE 落地（R2-T3 钉 1 承接，锚=T3 修后
 * 四参调用两行+Chef 诊断 zone 早退行〔M7/M8〕，BEHAVIOR_REL 新读面）。锚现值=修后码面
 * 实取（「以实取订正窗口」条款——ModItems fork_order_paper 在 javadoc 内=countCodeOccurrences
 * 注释行豁免面实例，判断书「行注释」表述按实取订正为「注释行豁免」）。宣称面（R21①）=
 * 各钉按钉点如实写。</p>
 *
 * <p>真机debug修复批 R1-fix 钉面增补（2026-12-03，五钉五变异 F-9239 三方一致：javadoc
 * 账面=实际钉数=变异期望红集）：钉PAPER-STAMP（T-D2/[3][4 主臂]——ChefTakeOrderTask 盖章
 * 段整行锚+序锚「盖章行在 insertItemStacked 行之前」；M-S2a 删盖章段=红）/钉STAMP-SINGLE
 * （T-D2——OrderTranslator helper 定义行恰 1+order_machine.id 键写点恰 1+三写点改调行各
 * 恰 1〔Chef/Bell/Greet〕；M-S2b 任一写点恢复内联三行=计数红）/钉SPAWN-CONFIRM（T-D1/
 * [2]——OrderSpawnBridge 确认臂序锚 spawn→INFO→ERROR 文案本体+回查调用恰 3〔定义+查重+
 * 确认，删任一调用即红〕；M-D1a 删确认臂 INFO 恢复无条件=双红）/钉SPAWN-IDEM（T-D1/[7]
 * ——spawn-duplicate 键串+查重臂序锚；M-D1b 删前置查重臂=红）/钉DELIVERY-RECYCLE（T-D6/
 * [4]——DeliveryBridge 差值/tryConsume/refund 三行锚+序；M-D6 删 refund 腿留差值行=红；
 * R2-fix 改形见下段）。逐钉「删行为留串是否仍绿」过表：锚日志文案本体与键串+调用计数
 * （R25②③口径）。</p>
 *
 * <p>真机debug修复批 R2-fix 钉面增补（2026-12-03，F-9239 三方一致重建：javadoc 账面=
 * 实际钉数=变异期望红集；R1-fix §六「11 变异」账面失守句随 M-D6 补跑订正归档——实物
 * 当轮 10 支，M-D6 从未定义）：钉FAKEPLAYER-STABLE（T-E1/R2[1]——两桥 randomUUID 代码
 * 行 0 禁形+nameUUIDFromBytes 各恰 1 正形；M-E1 任一桥回退随机身份=禁形腿红）/钉
 * PAPER-STAMP 扩腿（T-E4/R2[4]——DataCompat.set 落盘行在场守卫+序锚三链 stamp 调用
 * &lt;DataCompat.set&lt;insertItemStacked；M-S2c 删落盘行=红，M-S2a 旧靶仍红）/钉
 * DELIVERY-RECYCLE 改形（C.2——tryConsume 锚换 if 包裹新行形+序链子串去尾分号+防双计
 * 文案腿「跳过回收防双计」恰 1；M-D6 补跑删 refund 两行=序链断红）。锚现值=修后码面
 * 实取（「以实取订正窗口」条款）。</p>
 *
 * <p>判断书-R1-fix 钉面增补（2026-12-04 v5-inject-055 修复轮，五钉落 pin055InjectFace——
 * 判断书「六钉」口径按物理落点订正：本文件五钉，Wp5 两钉）：钉055-DESCRIPTOR（A-2 @Redirect
 * 三参描述符整行恰 1——M-R1a 退 2 参/改任一参数段即红，[1] 崩服形态文本面）/钉055-COMPOSITE-
 * JUDGE（复合卡判据行恰 1——M-R1b &gt;1 改 &gt;2 即红）/钉055-CARD-ZONESET（卡建 zone 落卡
 * 写行恰 3=复合+子卡+单卡构造点同文——M-R1c 删/注释化建卡写行即红）/钉055-WAITER-FIRST
 * （licenseZone 侍者优先臂行恰 1——M-R1d 删臂/注释化即红）/钉055-APPLY-EVIDENCE（Router
 * 强制类加载行 countCodeOccurrences 恰 1+reportSelfCheck 装配行整行锚——M-R1f 注释化
 * forName 行即红/M-R1g 目标串改字即红，[1] apply 证据线码面锚）。变异账面=M-R1a..d/f/g
 * （R2-fix 增补=M-R2fix-a 删装配行/M-R2fix-b 第二参改写即红，涉变重跑 M-R1f/M-R1g；判断书账面
 * 「M-R1e 归 Wp4 段」按物理落点订正归 Wp5 段）。锚现值=修后码面实取（「以实取订正窗口」
 * 条款）。宣称面（R21①）=源文本在位性钉+apply 证据代码在位钉；行为语义=runServer 证据行/
 * 真机面残余防线照旧（process 被真卡触达不在钉面）。R1-fix runServer 实证降级注记
 * （2026-12-04）：router 合并方法反射扫描腿撤除（ModLauncher 下对 getDeclaredMethods 不可见
 * =误红实证，本钉零锚该行），钉055-APPLY-EVIDENCE 锚零随动（forName 单行+装配行两锚不涉
 * 撤除行）——apply 证据=强制类加载成因+Mixing 行 14/14 日志面双锚。</p>
 *
 * <p>综合判断书-R1（v5-inject-055c 首审修复批 2026-12-05）钉面维护改锚（零新钉——钉制度
 * 全砍 2026-11-30 拍板下存量锚随码迁移）：钉CAPTURE-幂等刷新臂+钉CAPTURE-复合 exec 刷新
 * 臂两锚随 INFO 文案迁移（「夹→台搬运幂等不重建」→「同子单捕获双触发幂等不重建」——
 * T1 1b 撤卡判据与捕获同链修复后夹→台路径必先撤同父卡，旧文案=R21 宣称失真，锚随文案
 * 同步改写属存量钉维护）；钉REINJECT-CLIP 各锚零随动（T1 1c 工作区腿加在盒扫循环之前，
 * 变量名 zonePos 防串锚：captureAtClip(pos); 计数恰 1/containment 边界/RV 计数 4-2 全保持）。锚现值=修后码面实取（「以实取订正窗口」条款）。</p>
 *
 * <p>综合判断书-R1 批次2（v5-inject-055c 2026-12-05）钉面维护改锚续：钉055-WAITER-FIRST
 * 改锚升邻接对（T2 2a waiterWorkZone 中央观测重构使原单行锚 {@code return
 * ZoneStorage.get(waiter, ZoneSlot.PREP);} 消失——新锚=读行 {@code zone =
 * ZoneStorage.get(waiter, ZoneSlot.PREP);} 恰 1+邻接对「读行→if (zone == null) {」）。
 * R2-fix T-B/[2] 判别力改锚（2026-12-05）：R1 版两腿（计数+读行→if-null）对「先厨师后
 * 侍者两读源互换」变异恒绿——读行自身与其 null 检查的邻接均系互换不变量，R1 版
 * 「互换=邻接红」宣称=R21 假宣称订正；三腿组收口=读行恰 1+「if (!waiter.isEmpty()) {→读行」
 * 邻接腿（互换后 if 行下一位=厨师读行即红；删侍者优先臂=计数腿红）+既有「读行→if (zone == null)」腿
 * （删 null 检查即红）；钉面自限=侍者优先臂结构失守（R21②——观测存在性不涉钉面，
 * 归 runServer 日志面+真机面）。其余钉零随动
 * （钉REINJECT-CLIP containment/RV 计数与 T1 1c 加腿共存、钉CAPTURE-超限预警臂锚
 * counter 分支不动、钉055-APPLY-EVIDENCE 两锚不涉 T5 画区接线第二条 Class.forName——
 * 目标串不同计数仍 1）。锚现值=修后码面实取（「以实取订正窗口」条款）。</p>
 *
 * <p>0.5.5 正式版批 W1（2026-12-05）钉面维护改锚续：钉055-WAITER-FIRST 读行锚
 * {@code ZoneSlot.PREP}→{@code ZoneSlot.WORK}（侍者执照真 WORK 段批，用户裁——三腿组
 * 判别力结构不变，仅锚字面随码迁移；存量钉机械同步=钉制度全砍口径豁免面）。</p>
 *
 * <p>用法：gradlew selfCheckV5Wp4；args[0]=src/main/java 根（红拍副本树传副本根，缺参=
 * 接线钉记红）；args[1]=maid_restaurant_business.mixins.json 路径。</p>
 */
public final class SelfCheckV5Wp4 {
    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();

    private static final String PKG = "com/icewolf/maidrestaurant/business";
    private static final String PORT_REL = PKG + "/domain/OrderPaperPort.java";
    private static final String PRECOOK_REL = PKG + "/domain/PrecookTargets.java";
    private static final String RUNTIME_REL = PKG + "/domain/RuntimeState.java";
    private static final String ITEM_LEDGER_REL = PKG + "/domain/ledger/ItemLedger.java";
    private static final String SHOP_LEDGER_REL = PKG + "/domain/ledger/ShopLedger.java";
    private static final String OTC_REL = PKG + "/adapter/compat/otc";
    private static final String MIXIN_REL = PKG + "/adapter/mixin";
    private static final String LEDGER_REL = PKG + "/adapter/ledger";
    private static final String REGISTRY_REL = PKG + "/adapter/registry";
    private static final String BEHAVIOR_REL = PKG + "/adapter/behavior";

    private SelfCheckV5Wp4() {
    }

    /** 单钉断言（违例记名）。 */
    private static void check(String name, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(name);
        }
    }

    /**
     * 源文件整行等值断言（trim 后任一行完全相等——防注释骗过 contains 口径，F-9048；
     * R2-fix 主题 G：自 Wp2 :230-238 口径回退修复，碎片段锚一律改整行）。
     */
    private static boolean hasExactLine(String src, String line) {
        return src.lines().map(String::trim).anyMatch(line::equals);
    }

    /** 源文件整行计数断言（trim 后整行相等计数——同 F-9048 口径）。 */
    private static int countLines(String src, String line) {
        int n = 0;
        for (String s : src.lines().toArray(String[]::new)) {
            if (s.trim().equals(line)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 代码行片段计数（R1-fix T2/[2]——负断言量具：countLines 整行口径对片段恒 0=三处
     * 假绿病灶〔:335/:427/:588〕）。注释行豁免（trim 后 {@code //} 行注释与 javadoc/块
     * 注释行〔{@code *}、{@code /*} 开头〕不计——文书提及不算残留；ModItems javadoc 行
     * 提及 fork_order_paper 即本豁免面的实例）；行尾注释不豁免（代码行含片段即计）。
     * shortcut: 多行块注释仅按行首形态识别，跨行嵌套注释块形态出现时升级为词法级扫描。
     */
    private static int countCodeOccurrences(String src, String fragment) {
        int n = 0;
        for (String s : src.lines().toArray(String[]::new)) {
            String t = s.trim();
            if (t.isEmpty() || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) {
                continue;
            }
            if (t.contains(fragment)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 相邻对断言（R3-fix 主题 L）：if 行的下一非空行恰为 return 行（trim 整行等值——F-9048
     * 整行口径延伸）。countLines 位置无关故对 return 行互换零区分力（F-8221），本助手补齐
     * 相邻维；if 行按首现一处判定（kindOf 七组 if 行各恰 1 处由钉KINDS 计数面保）。
     */
    private static boolean hasAdjacentPair(String src, String ifLine, String returnLine) {
        String[] lines = src.lines().toArray(String[]::new);
        for (int i = 0; i < lines.length - 1; i++) {
            if (lines[i].trim().equals(ifLine)) {
                for (int j = i + 1; j < lines.length; j++) {
                    if (!lines[j].trim().isEmpty()) {
                        return lines[j].trim().equals(returnLine);
                    }
                }
            }
        }
        return false;
    }

    /**
     * 首个语句片段前禁提前 return（F-8226 随批清偿——kindOf 首部 {@code if(true)return null}
     * 零区分力病灶：签名行后至首个 if 行之间不得出现 return 开头行，方法首部短路=七组
     * if-return 对全部死码而既有相邻对/计数腿恒绿）。签名缺失=false（定位失败响面）。
     */
    private static boolean noEarlyReturnBefore(String src, String signatureLine, String firstStmtFrag) {
        String[] lines = src.lines().toArray(String[]::new);
        int sig = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].trim().equals(signatureLine)) {
                sig = i;
                break;
            }
        }
        if (sig < 0) {
            return false;
        }
        for (int i = sig + 1; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(firstStmtFrag)) {
                return true;
            }
            if (t.startsWith("return")) {
                return false;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;

        pinPortBehavior();
        pinPrecookTargets();
        pinPairingCorePos();
        pinOtcFaces(srcRoot);
        pinStorage(srcRoot);
        pinPaperAndProcessor(srcRoot);
        pin055InjectFace(srcRoot);
        pinTranslator(srcRoot);
        pinR1FixDebugBatch(srcRoot);
        pinEntry12(srcRoot);
        pinGuardMixin(srcRoot, mixinsJson);
        pinSetupAndRegistry(srcRoot);
        pinLedgerReadFaces(srcRoot);

        RESIDUALS.add("mixin 生产 apply 残余面（A-2 补货卡件已移入已证面=ServerStarted 证据线"
                + "强制类加载，钉055-APPLY-EVIDENCE 码面锚+runServer Mixing 行 14/14 日志面双锚；合并方法反射腿已撤=类注降级注记口径）/GUI 放拿换三动作+creative（施工定⑫）/捕获①③动作点（WP6/WP7）/"
                + "配方树真世界配方面/预制巡检端到端/撤纸真机时序/让位行为面与毒纸注入（需 BE 与宿主）/"
                + "readSpec 错型行为面（ItemStack 载荷需 FML 上下文——Bootstrap/裸 Item 双拍实证 headless 不可构造，R3-fix T7 源钉+M23 截断路径红证代偿）/"
                + "zone/归属界 24 圈（OTC CHAIR_SCAN_RADIUS）真机校准：headless 不可静态证——"
                + "防线=runServer 集成门与真机清单（WP8）");

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp4 GREEN: 0 项违规（" + RESIDUALS.size() + " 项残余声明）");
        } else {
            for (String v : VIOLATIONS) {
                System.out.println("  [RED] " + v);
            }
            System.out.println("SelfCheckV5Wp4 RED: " + VIOLATIONS.size() + " 项违规");
        }
        for (String r : RESIDUALS) {
            System.out.println("  [RESIDUAL] " + r);
        }
        if (!VIOLATIONS.isEmpty()) {
            System.exit(1);
        }
    }

    // ============ ①端口行为面（headless 直调）============

    private static void pinPortBehavior() {
        Map<String, Integer> demand = new LinkedHashMap<>();
        demand.put("minecraft:apple", 5);
        demand.put("minecraft:bread", 0);
        demand.put("minecraft:cookie", 3);
        ToIntFunction<String> satisfied = id -> "minecraft:apple".equals(id) ? 2 : 0;
        Map<String, Integer> inflight = Map.of("minecraft:cookie", 1);
        Map<String, Integer> g = OrderPaperPort.gap(demand, satisfied, inflight);
        check("钉PORT-gap 正缺口算式失守（需求−已满足−在途：apple=5−2−0=3，cookie=3−0−1=2）", g.size() == 2
                && g.get("minecraft:apple") != null && g.get("minecraft:apple") == 3
                && g.get("minecraft:cookie") != null && g.get("minecraft:cookie") == 2);
        check("钉PORT-gap 超满足未钳正（已满足≥需求应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 7, Map.of()).isEmpty());
        check("钉PORT-gap 超在途未钳正（在途≥净缺口应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 2, Map.of("minecraft:apple", 3)).isEmpty());


        UUID parsed = OrderPaperPort.requestSource("00000000-0000-0000-0000-00000000abcd");
        check("钉PORT-source UUID 串直解臂失守", parsed.equals(UUID.fromString("00000000-0000-0000-0000-00000000abcd")));
        UUID derived = OrderPaperPort.requestSource("dd000001");
        check("钉PORT-source 非串派生确定性失守（同键恒同 UUID）",
                derived.equals(UUID.nameUUIDFromBytes("dd000001".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        && derived.equals(OrderPaperPort.requestSource("dd000001")));
        boolean threw = false;
        try {
            OrderPaperPort.requestSource("");
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check("钉PORT-source 空参未大声抛（IllegalArgumentException）", threw);
    }

    private static void pinPrecookTargets() {
        List<String> violations = PrecookTargets.selfCheck();
        check("钉PRECOOK 直迁件自检失守（读写/NBT 往返/坏档三型+数值但非 int 截断面任一红）", violations.isEmpty());
    }

    /** 配对几何行为钉（WP9 左右紧邻机械同步——headless 纯数学直调；先例=Wp2 钉P2 翼几何直调形态）。 */
    private static void pinPairingCorePos() {
        BlockPos core = new BlockPos(1, 2, 3);
        Direction facing = Direction.NORTH;
        check("钉COREPOS-INV 翼几何恒等式失守（WP9——两翼位 true/旧叠放位 above 与同格与非翼邻 false）",
                OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getClockWise()))
                        && OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getCounterClockWise()))
                        && !OtcPairing.isWingNeighbor(core, facing, core.above())
                        && !OtcPairing.isWingNeighbor(core, facing, core)
                        && !OtcPairing.isWingNeighbor(core, facing, core.relative(facing)));
    }

    // ============ ②桥件源钉（文本面）============

    private static String readOrNull(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            return null;
        }
    }

    private static void pinOtcFaces(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉ROUTER-MIG src 根路径缺参（args[0]）");
            return;
        }
        String faces = readOrNull(srcRoot.resolve(OTC_REL + "/OtcFaces.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        String collectTask = readOrNull(srcRoot.resolve(BEHAVIOR_REL + "/WaiterCollectTask.java"));
        String chefTask = readOrNull(srcRoot.resolve(BEHAVIOR_REL + "/ChefTakeOrderTask.java"));
        check("钉ROUTER-MIG OtcFaces 文件缺失", faces != null && router != null);
        check("钉T1-ATTRIB-CALLSITE behavior 读面缺失（R1-fix T2 BEHAVIOR_REL 新读面——WaiterCollectTask/ChefTakeOrderTask）",
                collectTask != null && chefTask != null);
        if (faces == null || router == null) {
            return;
        }
        check("钉ROUTER-MIG Router 未走 OtcFaces 单源调用行", hasExactLine(faces,
                "public static MachineResolve resolveMachine(MinecraftServer server, ServerLevel eventWorld,")
                && hasExactLine(router, "OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(eventWorld.getServer(), eventWorld, machineId);"));
        check("钉OtcFaces-出口① dim=null retryable 臂形态失守（应恰 1 处=候选空归属未知）",
                countLines(faces, "return new MachineResolve(null, true, null);") == 1);
        check("钉OtcFaces-出口②③永久歧义臂失守（应恰 3 处=同维真冲突+无信号歧义+helper 维度键坏，弃事件不入队——WP9-fix T-B 对称化后）",
                countLines(faces, "return new MachineResolve(null, false, null);") == 3);
        check("钉OtcFaces-出口④⑤⑥已知维 retryable 臂失守（应恰 3 处）",
                countLines(faces, "return new MachineResolve(null, true, ref.dimension());") == 3);
        check("钉OtcFaces-isLoaded 纯查询闸缺失（F-7977）",
                hasExactLine(faces, "if (machineLevel == null || !machineLevel.isLoaded(machinePos)) {"));
        check("钉OtcFaces-身份漂移臂缺失（F-7821 简形）",
                hasExactLine(faces, "if (machineId > 0 && machine.getMachineId() > 0 && machineId != machine.getMachineId()) {"));
        check("钉OtcFaces-冰箱反射单点探针缺失（upperInventory 私有字段名漂移）",
                hasExactLine(faces, "upper = RefrigeratorBlockEntity.class.getDeclaredField(\"upperInventory\");"));
        check("钉OtcFaces-店归属配对判据缺失（WP9-fix T-A isLockedPairing 锁定判据谓词单行形态）",
                hasExactLine(faces, "if (!OtcPairing.isLockedPairing(core, machinePos)) {"));
        check("钉OtcFaces-最近配对机平局取小 posLong 失守",
                hasExactLine(faces, "if (dist < bestDist || (dist == bestDist && machinePosLong < bestPosLong)) {"));
        check("钉OtcFaces-RADIUS zone 常量 OTC 单源失守（D-13 2026-12-03 拍板重锚——16 自有归属界 ATTRIBUTION_RADIUS_SQR 退役，zone 直引 OTC CHAIR_SCAN_RADIUS/SCAN_VERTICAL，平方值 WAITER_ZONE_RADIUS_SQR 单源派生；R25 判别力自问过表：改回字面 16/平方根派生/删 OTC 引用/删 SQR 派生行任一变异即红，ATTRIBUTION 代码行残留计数>0 即红=退役失守；R1-fix T3 机械重锚——圆柱判据行 maxRadiusSqr+四参签名行（漏轴=编译错的签名式锁定面）+两参默认双轴委托行（M5 改字面 576 即红）+inWaiterZone 判据两行（M6 改字面 256 即红）在位）",
                countCodeOccurrences(faces, "ATTRIBUTION_RADIUS_SQR") == 0
                        && countLines(faces, "public static final int WAITER_ZONE_RADIUS = ModConstants.CHAIR_SCAN_RADIUS;") == 1
                        && countLines(faces, "public static final int WAITER_ZONE_VERTICAL = ModConstants.SCAN_VERTICAL;") == 1
                        && countLines(faces, "public static final int WAITER_ZONE_RADIUS_SQR = WAITER_ZONE_RADIUS * WAITER_ZONE_RADIUS;") == 1
                        && countLines(faces, "if (dist > maxRadiusSqr) {") == 1
                        && hasExactLine(faces, "public static OrderMachineBlockEntity nearestPairedMachine(ServerLevel level, BlockPos pos, double maxRadiusSqr, int maxVertical) {")
                        && hasExactLine(faces, "return nearestPairedMachine(level, pos, WAITER_ZONE_RADIUS_SQR, WAITER_ZONE_VERTICAL);")
                        && hasExactLine(faces, "return dx * dx + dz * dz <= WAITER_ZONE_RADIUS_SQR")
                        && hasExactLine(faces, "&& Math.abs(pos.getY() - center.getY()) <= WAITER_ZONE_VERTICAL;"));
        check("钉T1-ATTRIB-CALLSITE 归属调用双轴实参失守（R2-T3 钉 1 承接，锚文本=R1-fix T3 修后实取——四参签名漏轴=编译错的消费面在位锚：WaiterCollectTask 调用行+两轴实参行各恰 1（M7 垂直实参改字面即红）+Chef 诊断臂 zone 早退行（M8 删行即红））",
                collectTask != null && chefTask != null
                        && hasExactLine(collectTask, "OrderMachineBlockEntity nearest = OtcFaces.nearestPairedMachine(level, pos,")
                        && hasExactLine(collectTask, "(double) COLLECT_SCAN_RADIUS * COLLECT_SCAN_RADIUS, COLLECT_SCAN_VERTICAL);")
                        && hasExactLine(chefTask, "if (OtcFaces.inWaiterZone(machinePos, maidPos)) {"));
        check("钉COREPOS-FACES 归属校对反查改引失守（主题 I 同族收编后 WP9 机械同步——machine→core=wingCoreOf 单源）",
                hasExactLine(faces, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machinePos);"));
        check("钉PAIRING-NOCOMPOSE-FACES 配对几何散写禁形失守（.below()/.above()/pairingPos(machine 字面——几何只住 OtcPairing）",
                !faces.contains(".below()") && !faces.contains(".above()") && !faces.contains("pairingPos(machine"));
    }

    private static void pinStorage(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String storage = readOrNull(srcRoot.resolve(OTC_REL + "/OtcStorage.java"));
        check("钉STORAGE OtcStorage 文件缺失", storage != null);
        if (storage == null) {
            return;
        }
        check("钉STORAGE-register 双面注册行缺失（otc_fridge+otc_counter）",
                hasExactLine(storage, "new FaceStorage(Face.REFRIGERATOR));")
                        && hasExactLine(storage, "new FaceStorage(Face.COUNTERTOP));"));
        check("钉STORAGE-count 操作台菜槽实数面缺失（WP10 修订——RestockOrderProcessor 缺口算式 current=Σstorage.count 前提；EXTRACT 禁取半边不变）",
                hasExactLine(storage, "if (face == Face.COUNTERTOP) {")
                        && hasExactLine(storage, "if (!isValid(serverLevel, pos)) {")
                        && hasExactLine(storage, "for (int i = 1; i < slots.size(); i++) { // 槽 0=纸专槽不计"));
        check("钉STORAGE-COUNT-GATE count 闸条件行缺失（非服维度恒 0——extract/insert/count 三闸各 1，WP10 count 面新增第三闸）",
                countLines(storage, "if (!(level instanceof ServerLevel serverLevel)) {") == 3);
        check("钉STORAGE-extract 操作台禁取臂缺失",
                hasExactLine(storage, "return List.of(); // 操作台禁取（分流矩阵）；amount<=0 空集"));
        check("钉STORAGE-EXTRACT-GATE extract 闸条件行缺失（操作台/amount<=0 空集）",
                hasExactLine(storage, "if (face != Face.REFRIGERATOR || amount <= 0) {"));
        check("钉STORAGE-insert 纸专槽拒收臂缺失（OTC ORDER 纸永不入存储面）",
                hasExactLine(storage, "if (stack.is(cn.breezeth.ordertocook.registry.ModItems.ORDER.get())) {"));
        check("钉STORAGE-insert 冰箱食物闸缺失（OTC isAllowedFoodStorage 判据）",
                hasExactLine(storage, "if (!RefrigeratorBlockEntity.isAllowedFoodStorage(stack)) {"));
        check("钉STORAGE-insert 操作台槽 1..12 面（槽 0=纸专槽永拒）",
                hasExactLine(storage, "firstFitInsert(slots, remain, simulate, 1, slots.size());"));
        check("钉STORAGE-priority 殿后值漂移（采纳账=6 殿后 CommonStorage(5)）",
                hasExactLine(storage, "return 6; // 殿后 CommonStorage(5)/CreativeCrate(4)——采纳账"));
        check("钉KINDS 七键分类面缺失（ORDER_MACHINE/COUNTERTOP/REFRIGERATOR/DISHWASHER/SHELF/PLATE_SHELF/FOOD_PLATE）",
                hasExactLine(storage, "if (block == ModBlocks.ORDER_MACHINE.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.COUNTERTOP.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.REFRIGERATOR.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.DISHWASHER.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.SHELF.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.PLATE_SHELF.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.FOOD_PLATE_DISPLAY.get()) {"));
        check("钉KINDS-RETURN-PAIR 七组 if↔return 相邻对失守（互换防——R3-fix 主题 L 重建，原计数形态对互换零区分力见 F-8221）",
                hasAdjacentPair(storage, "if (block == ModBlocks.ORDER_MACHINE.get()) {", "return ShopBlockKind.ORDER_MACHINE;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.COUNTERTOP.get()) {", "return ShopBlockKind.COUNTERTOP;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.REFRIGERATOR.get()) {", "return ShopBlockKind.REFRIGERATOR;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.DISHWASHER.get()) {", "return ShopBlockKind.DISHWASHER;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.SHELF.get()) {", "return ShopBlockKind.SHELF;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.PLATE_SHELF.get()) {", "return ShopBlockKind.PLATE_SHELF;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.FOOD_PLATE_DISPLAY.get()) {", "return ShopBlockKind.FOOD_PLATE;"));
        check("钉KINDS-RETURN-COUNT 每 return 恰 1 处失守（替换/重复防——与相邻对腿互补，各守各宣称的变异形态）",
                countLines(storage, "return ShopBlockKind.ORDER_MACHINE;") == 1
                        && countLines(storage, "return ShopBlockKind.COUNTERTOP;") == 1
                        && countLines(storage, "return ShopBlockKind.REFRIGERATOR;") == 1
                        && countLines(storage, "return ShopBlockKind.DISHWASHER;") == 1
                        && countLines(storage, "return ShopBlockKind.SHELF;") == 1
                        && countLines(storage, "return ShopBlockKind.PLATE_SHELF;") == 1
                        && countLines(storage, "return ShopBlockKind.FOOD_PLATE;") == 1);
        check("钉KINDS-NOEARLY kindOf 首部提前 return 禁形失守（F-8226 随批清偿——首部短路=七组 if-return 对全死码而相邻对/计数腿恒绿）",
                noEarlyReturnBefore(storage, "public static ShopBlockKind kindOf(Block block) {", "if (block =="));
        check("钉KINDS-ledgerKey 单源方法缺失", hasExactLine(storage, "public String ledgerKey() {"));
        check("钉KINDS-次半判定缺失（F-7980 冰箱 UPPER 半）",
                hasExactLine(storage, "&& state.getValue(RefrigeratorBlock.HALF) == DoubleBlockHalf.UPPER;"));
        check("钉STORAGE-snapshotMiss BE 缺位/类型不符快照失败臂缺失（F-7979 节流 WARN 面）",
                hasExactLine(storage, "? stackCounts(machine.getItems()) : snapshotMiss(level, pos, kind, be);"));
    }

    private static void pinPaperAndProcessor(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String cards = readOrNull(srcRoot.resolve(OTC_REL + "/OtcRestockCards.java"));
        String reconciler = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerReconciler.java"));
        check("钉CARD 文件缺失", cards != null && reconciler != null);
        if (cards == null || reconciler == null) {
            return;
        }
        check("钉CARD-NBT 键面四常量缺失/漂移（fork_card_kind/fork_parent_order/fork_exec/order_id 单源——R18）",
                hasExactLine(cards, "public static final String TAG_KIND = \"fork_card_kind\";")
                        && hasExactLine(cards, "public static final String TAG_PARENT = \"fork_parent_order\";")
                        && hasExactLine(cards, "public static final String TAG_EXEC = \"fork_exec\";")
                        && hasExactLine(cards, "public static final String ORDER_ID_TAG = \"order_id\";"));
        check("钉CARD-EXEC-TAGLONG exec 判型精度失守（T7/F-8248 家规——精确 TAG_LONG 在+ANY_NUMERIC 回退形禁）",
                hasExactLine(cards, "return ItemData.peek(stack).contains(TAG_EXEC, CompoundTag.TAG_LONG);")
                        && countCodeOccurrences(cards, "contains(TAG_EXEC, CompoundTag.TAG_ANY_NUMERIC)") == 0);
        check("钉CARD-PRECOOK 产单构造臂缺失（圈末缺口快照卡——count 实参=全局阈值相邻对锚定，改值/换源/拆行即红 R25；区实参名随 2026-12-07 备菜单回归批(丙) fridgePosLongs→prepPosLongs 机械重锚〔第四代——R3-fix 枚举面迁移同族，钉语义「产单构造臂在位」不变〕）",
                hasExactLine(cards, "ItemStack card = buildPrecookCard(UUID.randomUUID(), guide, prepPosLongs,")
                        && countCodeOccurrences(cards, "buildPrecookCard(UUID.randomUUID(), guide, prepPosLongs,") == 1
                        && hasAdjacentPair(cards, "ItemStack card = buildPrecookCard(UUID.randomUUID(), guide, prepPosLongs,", "threshold);"));
        check("钉CARD-GAP 缺口算式接线缺失（端口单点已接——预制巡检产单腿；R1-fix T2/T3+V5.0 备菜阈值批+055h R3-fix 三代机械重锚：demand 面由逐菜值改全局阈值 threshold〔D-新⑤⑦〕再枚举面 targets 键→立牌菜单 dishId〔枚举源迁移，钉语义「端口单点已接」不变〕）+阈值来源行单源锚（F-9384：换字面量/它源即红）",
                hasExactLine(cards, "Map<String, Integer> gaps = OrderPaperPort.gap(Map.of(dishId, threshold),")
                        && hasExactLine(cards, "int threshold = machine.getData(ModAttachments.SHOP_RULES).stockThreshold();"));
        check("钉CARD-INSERT-YIELD OTC 卡让位臂缺失（垫底语义兑现——无空槽让位预制卡原位插入+未入核 WARN 臂；055h R1-fix 文案属实化 F-9383-2.3 随新文案机械重锚）",
                countLines(cards, "if (KIND_OTC.equals(kindOf(card))) {") == 1
                        && countLines(cards, "LOGGER.info(\"[mrb] OTC 捕获卡让位预制卡入核心槽 {}：parent={} 让位子单={}\",") == 1
                        && countLines(cards, "\"核心槽满补货卡未入核（卡对象本圈丢弃非滞留；OTC=纸在下圈重投、预制=立牌菜单在下圈重建自愈〔R3-fix 换源〕）：parent={}\", parentOf(card));") == 1);
        check("钉CARD-核销双 cancel 行缺失（履约完成撤卡在途；cancelBoth 单源双腿——R1-fix T2/F-9211 机械重锚：池键=request.id 恒 miss 重设计为按 source 扫池收集真实池键，锚换两池获取行 count==1 each，钉语义「cancelBoth 单源双腿」不变）",
                countLines(cards, "RequestPool<CookingRequest> cooking = CookingRequestBus.getInstance(level).pool(restaurantUuid);") == 1
                        && countLines(cards, "RequestPool<ServingRequest> serving = ServingRequestBus.getInstance(level).pool(restaurantUuid);") == 1);
        check("钉CARD-撤卡摘除循环行缺失（同父单号核心槽摘除）",
                countLines(cards, "inventory.setStackInSlot(i, ItemStack.EMPTY);") == 1);
        check("钉AUDIT-接缝接线行缺失（finishCircle→runPrecookAudit→precookAudit——禁另开 tick 钩的兑现行）",
                hasExactLine(reconciler, "runPrecookAudit(level, machine, ledger, shopKey);")
                        && hasExactLine(reconciler, "OtcRestockCards.precookAudit(level, core, machine, ledger);"));
        check("钉AUDIT-异常隔离缺失（巡检 Throwable 节流 ERROR 本圈跳过）",
                hasExactLine(reconciler, "LOGGER.error(\"[mrb] 预制巡检异常（本圈跳过，600t 后重试）：shop={}\", shopKey, t);"));
        check("钉RECON-DROPCIRCLE 圈楔死不变量守卫缺失（主题 F——finishCircle 失败强制弃圈 beat 不滞留）",
                hasExactLine(reconciler, "RuntimeState.get().dropCircle(shopKey);")
                        && countLines(reconciler, "RuntimeState.get().dropCircle(shopKey);") == 2
                        && countLines(reconciler, "} catch (Throwable circleFailure) {") == 1);
        check("钉AUDIT-REINJ-ISO 重投臂异常隔离独立承接缺失（R1-fix T4/[6]——reinjection 独立 try 新 ERROR 行整行锚：precook 抛出不再连带跳过撤纸臂；删 catch/注释化即红 R25②）",
                hasExactLine(reconciler, "LOGGER.error(\"[mrb] 重投巡检异常（本圈跳过，600t 后重试）：shop={}\", shopKey, t);"));
        check("钉COREPOS-AUDIT 巡检反查改引失守（主题 I 同族收编后 WP9 机械同步——machine→core=wingCoreOf 单源；锚串随 R1-fix T4 声明外提机械重锚，钉语义不变）",
                hasExactLine(reconciler, "core = OtcPairing.wingCoreOf(level, machine.getBlockPos());"));
        check("钉PAIRING-NOCOMPOSE-RECON 配对几何散写禁形失守（LedgerReconciler——几何只住 OtcPairing）",
                !reconciler.contains(".below()") && !reconciler.contains(".above()") && !reconciler.contains("pairingPos(machine"));
        check("钉PAIRING-NOCOMPOSE-CARD 配对几何散写禁形失守（OtcRestockCards——几何只住 OtcPairing）",
                !cards.contains(".below()") && !cards.contains(".above()") && !cards.contains("pairingPos(machine"));
        check("钉CARD-SUB-DISH 子条目菜 id 快照缺失（判断书-R1 T5/[8]——写点恰 2=建/扩卡同点+读面单源 subDishIdOf 恰 4〔定义+盘点/展开/撤卡三读点，删任一读点即红——R25 删行为留串判据〕）",
                countLines(cards, "guideTag.putString(TAG_SUB_DISH, sub.dishId());") == 2
                        && countLines(cards, "String dishId = subDishIdOf(guide);") == 3
                        && countLines(cards, "private static String subDishIdOf(ItemStack guide) {") == 1);
        check("钉CARD-COMPONENT-OBS 复合卡展开面错误观测缺失（判断书-R1 T6/[10]——zone 缺/菜 id 读不出两 WARN 消息整行锚，注释化/删 WARN 留 continue 即红 R25②）",
                hasExactLine(cards, "\"复合卡 zone 缺/坏（NBT 被清/坏档？），整卡本拍不产请求：parent={}\", parent);")
                        && hasExactLine(cards, "\"复合卡子条目菜 id 读不出（指南失配方/快照缺），本子条目本拍跳过：parent={} slot={}\","));
        check("钉CARD-RESCAN-WIN 备菜区缓存窗失守（R1-fix T1/[1]——常量行+判据片段双锚防只改一端：常量改回 600L/判据比较符漂移均红；窗必须严格大于审计间隔 600t——600t 同拍曾致命中臂恒 miss）",
                hasExactLine(cards, "private static final long PREP_ZONE_RESCAN_TICKS = 1200L;")
                        && countCodeOccurrences(cards, "now - cached.builtAt < PREP_ZONE_RESCAN_TICKS") == 1);
        check("钉CARD-BOARD-DIRECT 立牌模板位直读臂缺失（R1-fix T5 组 3 守乙枚举面——直读立牌 BE 原始指南栈；删循环行即红）",
                hasExactLine(cards, "for (ItemStack template : board.getItems()) {"));
    }

    /**
     * 判断书-R1-fix（v5-inject-055 修复轮）055 核心新面五钉（[4] 五全绿变异面收口+[1]
     * apply 证据线码面锚——锚现值=修后码面实取「以实取订正窗口」条款）：钉055-DESCRIPTOR/
     * 钉055-COMPOSITE-JUDGE/钉055-CARD-ZONESET/钉055-WAITER-FIRST/钉055-APPLY-EVIDENCE，
     * 变异账面=M-R1a..d/M-R1f/M-R1g+M-R2fix-a/b（红拍副本制记录见类注增补段）。宣称面（R21①）=
     * 源文本在位性钉+apply 证据代码在位钉；行为语义=runServer 证据行/真机面残余照旧。
     */
    private static void pin055InjectFace(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String mixin = readOrNull(srcRoot.resolve(MIXIN_REL + "/RestockOrderProcessorMixin.java"));
        String cards = readOrNull(srcRoot.resolve(OTC_REL + "/OtcRestockCards.java"));
        String dispose = readOrNull(srcRoot.resolve(BEHAVIOR_REL + "/DisposeOrderTask.java"));
        String otcFaces = readOrNull(srcRoot.resolve(OTC_REL + "/OtcFaces.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        check("钉055 读面缺失（mixin/cards/dispose/router/otcFaces 任一文件读不到）",
                mixin != null && cards != null && dispose != null && router != null && otcFaces != null);
        if (mixin == null || cards == null || dispose == null || router == null || otcFaces == null) {
            return;
        }
        check("钉055-DESCRIPTOR A-2 @Redirect 三参描述符失守（[4] 变异①=[1] 崩服形态——描述符退 2 参/改任一参数段即红）",
                countLines(mixin, "target = \"Lcom/mastermarisa/maid_restaurant/core/request/CookingRequestBus;"
                        + "enqueue(Ljava/util/UUID;Lcom/mastermarisa/maid_restaurant/core/request/CookingRequest;J)V\"))") == 1);
        check("钉055-COMPOSITE-JUDGE 复合卡判据失守（[4] 变异②——&gt;1 改 &gt;2=单菜单卡静默漏处理，判据臂删/改即红）",
                countLines(cards, "&& RestockOrderItem.getInventory(stack).getSlots() > 1;") == 1);
        check("钉055-CARD-ZONESET 卡建 zone 落卡写行失守（[4] 变异④——删写行/注释化即红；恰 3=复合+子卡+单卡三构造点同文）",
                countLines(cards, "ZoneStorage.set(stack, ZoneSlot.AREA, zone);") == 3);
        check("钉055-WAITER-FIRST waiterWorkZone 侍者优先臂失守（[4] 变异③——侍者优先臂删/注释化即红；工作区批 C-2 锚行迁移=licenseZone 收编 OtcFaces.waiterWorkZone 单源，跨执照借用回退删；R2-fix T-B/[2] 判别力改锚=三腿组：读行恰 1+if 行→读行邻接〔hasAdjacentPair 先例本文件 :251——两读源互换后 if 行下一位=厨师读行即红：原「读行→if-null」单腿对互换不变量恒绿=R1 版假宣称订正 R21〕+读行→if (zone == null) 邻接〔删 null 检查即红〕；删 WARN 留串不涉=结构钉自限 R21②，观测存在性归 runServer 日志面+真机面残余；0.5.5-W1 侍者执照真 WORK 段批=读行锚 PREP→WORK 存量钉机械同步，三腿判别力结构不变）",
                countLines(otcFaces, "zone = ZoneStorage.get(waiter, ZoneSlot.WORK);") == 1
                        && hasAdjacentPair(otcFaces, "if (!waiter.isEmpty()) {",
                                "zone = ZoneStorage.get(waiter, ZoneSlot.WORK);")
                        && hasAdjacentPair(otcFaces, "zone = ZoneStorage.get(waiter, ZoneSlot.WORK);",
                                "if (zone == null) {"));
        check("钉055-APPLY-EVIDENCE 补货卡接线 apply 证据线失守（[1]——强制类加载行恰 1+reportSelfCheck 装配行整行在场，删/注释化装配行、注释化 forName、目标串改字、第二参改写即红）",
                countCodeOccurrences(router,
                        "Class.forName(\"com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor\")") == 1
                        && hasExactLine(router, "reportSelfCheck(\"补货卡接线\", LedgerEventRouter::restockMixinEvidence);"));
    }

    private static void pinTranslator(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        check("钉TRANSLATOR 文件缺失", translator != null && router != null);
        if (translator == null || router == null) {
            return;
        }
        check("钉CAPTURE-路①②操作台入口行缺失（女仆动作点直呼/钩判共用单源）",
                hasExactLine(translator, "public static boolean captureAtCounter(ServerLevel level, BlockPos counterPos) {"));
        check("钉CAPTURE-路③挂夹入口行缺失（WP7 storeOne 动作点）",
                hasExactLine(translator, "public static boolean captureAtClip(ServerLevel level, ItemStack otcPaper, BlockPos clipPos) {"));
        check("钉CAPTURE-幂等刷新臂缺失（同子单捕获双触发子单不重建=仅刷新执行位；R1-fix T1 1b/[10] 撤卡同链修复后夹→台路径必先撤同父卡，本臂承接=捕获路②双触发——锚随 INFO 文案迁移维护）",
                hasExactLine(translator, "LOGGER.info(\"[mrb] 补货卡执行位刷新（同子单捕获双触发幂等不重建）：parent={} 子单={} exec={}\","));
        check("钉CAPTURE-区面操作台账本接线行缺失（B 方案区卡=ShopLedger COUNTERTOP 全量 pos）",
                hasExactLine(translator, "OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey());"));
        check("钉CAPTURE-超限预警臂缺失（zone.size()≤128 上限核对——错误必须响）",
                hasExactLine(translator, "warnThrottled(level, execPosLong, \"capture-zone-too-large\","));
        check("钉CAPTURE-无指南拒绝臂缺失（立牌桥查表拒绝面——真机「女仆不动」观测）",
                hasExactLine(translator, "warnThrottled(level, execPosLong, \"capture-no-guide\","));
        check("钉CAPTURE-FOODS-TAGINT foods 判型精度失守（主题 E——精确 TAG_INT 禁数值非 int 截断装正常）",
                countLines(translator, "if (list.contains(key, CompoundTag.TAG_INT)) {") == 1);
        check("钉CAPTURE-FOODS-DEBUG foods 跳过观测腿缺失（主题 K——错型 DEBUG 留痕）",
                hasExactLine(translator, "LOGGER.debug(\"[mrb] OTC FoodList 条目类型不对（需 TAG_INT），按缺失跳过、不做静默截断：key={}\", key);"));
        check("钉CAPTURE-Router 捕获路②接线行缺失（入口 1 钩内 counter 臂）",
                hasExactLine(router, "() -> OrderTranslator.captureAtCounter(level, pos));"));
        check("钉WITHDRAW-PACKED 主锚臂缺失（先毁 fork 侧再走 OTC 销毁）",
                hasExactLine(router, "OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId());"));
        check("钉WITHDRAW-COMPLETED/EXPIRED 兜底臂缺失（主题 C——撤卡随动作单源，两臂各恰 1 处）",
                countLines(router, "OrderTranslator.withdrawForMachine((ServerLevel) machine.getLevel(), machine, orderId);") == 2);
        check("钉WITHDRAW-SILENT 撤卡静默臂 WARN 缺失（错误必须响——core 缺位/店未开零动作臂节流 WARN 恰 2 处）",
                countLines(translator, "warnThrottled(level, machine.getBlockPos().asLong(), \"withdraw-silent\",") == 2);
        check("钉COREPOS-SITES 机位反查核心改引失守（主题 I 后 WP9 机械同步——捕获/撤卡两接线行同文恰 2 处）",
                countLines(translator, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());") == 2);
        check("钉PAIRING-NOCOMPOSE-TR 配对几何散写禁形失守（OrderTranslator——旧「pairingPos 逆=below」组合惯例禁形）",
                !translator.contains(".below()") && !translator.contains(".above()") && !translator.contains("pairingPos(machine"));
        check("钉WITHDRAW-NOID-GUARD 空 id 防御闸缺失（主题 J——withdrawForEvent 既有闸+withdrawForMachine 原语闸同文恰 2 处）",
                countLines(translator, "if (orderId == null || orderId.isEmpty()) {") == 2);
        check("钉WITHDRAW-NOID-GUARD-VENT 裸守卫相邻对失守（F-8227 随批清偿——withdrawForEvent if→return; 相邻，掏空体/删 return 即红）",
                hasAdjacentPair(translator, "if (orderId == null || orderId.isEmpty()) {", "return;"));
        check("钉WITHDRAW-NOID-GUARD-MACHINE 守卫体观测腿失守（F-8227 随批清偿——withdrawForMachine 守卫体 debugThrottled withdraw-no-id 恰 1，掏空守卫体即红）",
                countLines(translator, "debugThrottled(level, machine.getBlockPos().asLong(), \"withdraw-no-id\",") == 1);
        check("钉CAPTURE-复合 exec 刷新臂缺失（判断书-R1 T2/[2]——复合臂对称半边 R26，exec 滞留被心跳判 GONE 撤卡并取消全部子单在途；R1-fix T1 1b/[10] 锚随 INFO 文案迁移维护；R25② 锚 INFO 文案本体）",
                hasExactLine(translator, "LOGGER.info(\"[mrb] 复合卡执行位刷新（同子单捕获双触发幂等不重建）：parent={} exec={}\","));
        check("钉CAPTURE-EXPIRED 捕获过期闸缺失（R1-fix T1/[1]——F-9197 死单不复活，forge 同步移植=R9 吸收兑现；闸行+capture-expired 观测行双锚，删任一即红）",
                hasExactLine(translator, "if (isOtcPaperExpired(nbt, level.getGameTime())) {")
                        && countLines(translator, "debugThrottled(level, execPosLong, \"capture-expired\",") == 1);
        check("钉REINJECT-CLIP 重投臂夹面半边缺失（D-7 2026-12-03 对拍——店界圈一次/圈扫 OrderClipBlockEntity 非空→captureAtClip 重放；R1-fix T2/[4] 锚点补强——reinjectionAudit/withdrawForEvent 双签名在位锚消 indexOf=-1 真空+containment 双边界（左=reinjectionAudit 签名/右=withdrawForEvent 签名，夹面循环搬出 reinjectionAudit 体〔含搬进 withdrawForMachine〕即红 M3）+圈扫 offset 源计数锚（R 串恰 4 行/V 串恰 2 行，任一处改字面 16/8 即红 M4，整段删=计数 0 双红）；R25 判别力自问过表：删圈扫循环=betweenClosed 行红+R/V 计数 0/删重放调=clip.content 计数红/摘圈谓词=inWaiterZone 计数红）",
                hasExactLine(translator, "public static void reinjectionAudit(ServerLevel level, OrderMachineBlockEntity machine,")
                        && hasExactLine(translator, "public static void withdrawForEvent(ServerLevel level, int machineId, String orderId) {")
                        && hasExactLine(translator, "for (BlockPos pos : BlockPos.betweenClosed(min, max)) {")
                        && countLines(translator, "captureAtClip(level, clip.content(), pos);") == 1
                        && countLines(translator, "if (!OtcFaces.inWaiterZone(machinePos, pos) || !level.isLoaded(pos)) {") == 1
                        && countCodeOccurrences(translator, "OtcFaces.WAITER_ZONE_RADIUS") == 4
                        && countCodeOccurrences(translator, "OtcFaces.WAITER_ZONE_VERTICAL") == 2
                        && translator.indexOf("captureAtClip(level, clip.content(), pos);")
                                > translator.indexOf("public static void reinjectionAudit(ServerLevel level, OrderMachineBlockEntity machine,")
                        && translator.indexOf("captureAtClip(level, clip.content(), pos);")
                                < translator.indexOf("public static void withdrawForEvent(ServerLevel level, int machineId, String orderId) {"));
    }

    /**
     * 真机debug修复批 R1-fix 桥面五钉（T-D2/T-D1/T-D6——2026-12-03；钉清单与变异账面见
     * 类注「R1-fix 钉面增补」段，F-9239 三方一致）。锚现值=修后码面实取（「以实取订正
     * 窗口」条款）。
     */
    private static void pinR1FixDebugBatch(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String chefTask = readOrNull(srcRoot.resolve(BEHAVIOR_REL + "/ChefTakeOrderTask.java"));
        String bell = readOrNull(srcRoot.resolve(OTC_REL + "/BellOrderRedirect.java"));
        String greetBridge = readOrNull(srcRoot.resolve(OTC_REL + "/GreetBridge.java"));
        String spawnBridge = readOrNull(srcRoot.resolve(OTC_REL + "/OrderSpawnBridge.java"));
        String deliveryBridge = readOrNull(srcRoot.resolve(OTC_REL + "/DeliveryBridge.java"));
        String dishwashingBridge = readOrNull(srcRoot.resolve(OTC_REL + "/DishwashingBridge.java"));
        check("钉PAPER-STAMP/钉STAMP-SINGLE 读写面缺失", translator != null && chefTask != null
                && bell != null && greetBridge != null && spawnBridge != null && deliveryBridge != null
                && dishwashingBridge != null);
        if (translator == null || chefTask == null || bell == null || greetBridge == null
                || spawnBridge == null || deliveryBridge == null || dishwashingBridge == null) {
            return;
        }
        // 钉PAPER-STAMP（T-D2/R2-fix [4] 扩腿）：盖章段整行锚+落盘行在场守卫+序锚三链
        // 「stamp 调用<DataCompat.set<insertItemStacked」——M-S2a 删盖章段=整行锚红；
        // M-S2c 删 DataCompat.set 落盘行=在场守卫+序链双红（原形态只锚 helper 调用行+
        // 两点序，「删 ：163 落盘行留 helper 调用」仍绿=R25② 缺口，扩腿闭合）
        check("钉PAPER-STAMP ChefTakeOrderTask 盖章段缺失/落盘行缺失/序倒（T-D2——[3]/[4 主臂]；M-S2a 删盖章段=红；M-S2c 删 DataCompat.set 落盘行=红）",
                hasExactLine(chefTask, "OrderTranslator.stampOtcMachineFields(level, pick.machine(),")
                        && hasExactLine(chefTask, "DataCompat.set(stampedPaper, stampedNbt);")
                        && chefTask.indexOf("OrderTranslator.stampOtcMachineFields(level, pick.machine(),") >= 0
                        && chefTask.indexOf("OrderTranslator.stampOtcMachineFields(level, pick.machine(),")
                                < chefTask.indexOf("DataCompat.set(stampedPaper, stampedNbt);")
                        && chefTask.indexOf("DataCompat.set(stampedPaper, stampedNbt);")
                                < chefTask.indexOf("ItemHandlerHelper.insertItemStacked(inv, stampedPaper, false);"));
        // 钉STAMP-SINGLE（T-D2/R18 单源）：helper 定义行恰 1+id 键写点恰 1+三写点改调行各恰 1
        // ——M-S2b 任一写点恢复内联三行=对应计数红（R25 删行为留串自问：内联三行含 id 键字面
        // →id 键恰 1 腿同红）
        check("钉STAMP-SINGLE 盖章单源失守（T-D2——helper 定义+三写点改调恰 1 各；M-S2b 恢复内联复制=红）",
                countLines(translator, "public static CompoundTag stampOtcMachineFields(ServerLevel level,") == 1
                        && countCodeOccurrences(translator, "nbt.putInt(\"order_machine.id\"") == 1
                        && countLines(chefTask, "OrderTranslator.stampOtcMachineFields(level, pick.machine(),") == 1
                        && countLines(bell, "OrderTranslator.stampOtcMachineFields(level, machine, machine.getBlockPos(), nbt);") == 1
                        && countCodeOccurrences(greetBridge, "OrderTranslator.stampOtcMachineFields(level,") == 1);
        // 钉SPAWN-CONFIRM/钉SPAWN-IDEM（T-D1）：确认臂序锚 spawn→INFO→ERROR+回查恰 3+
        // spawn-duplicate 键串——M-D1a 删确认臂=计数 3→2+spawn-fail 文案缺失双红；
        // M-D1b 删前置查重臂=spawn-duplicate 键串红
        check("钉SPAWN-CONFIRM spawn 后确认臂缺失/序倒（T-D1——[2]；M-D1a 删确认臂=红）",
                countCodeOccurrences(spawnBridge, "hasTaggedCustomerNear(") == 3
                        && spawnBridge.indexOf("NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,")
                                < spawnBridge.indexOf("接单顾客生成：orderId=")
                        && spawnBridge.indexOf("接单顾客生成：orderId=")
                                < spawnBridge.indexOf("spawn-fail：订单纸已落台但顾客未出现"));
        check("钉SPAWN-IDEM spawn 前查重臂缺失（T-D1——[7]；M-D1b 删前置查重臂=红——键串在场腿+序腿双闸防 indexOf=-1 真空假绿，M-D1b 红拍实证后补强）",
                spawnBridge.indexOf("spawn-duplicate") >= 0
                        && spawnBridge.indexOf("spawn-duplicate")
                                < spawnBridge.indexOf("NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,"));
        // 钉DELIVERY-RECYCLE（T-D6/R2-fix C.2 改形）：差值行+tryConsume if 包裹新行形
        // （返回值已消费）+refund 序链（子串口径去尾分号=对 if 前缀鲁棒）+防双计文案腿
        // ——M-D6 删 refund 两行=序链断红；回退无条件 tryConsume=整行锚+防双计腿双红
        check("钉DELIVERY-RECYCLE 离线回收腿缺失/序倒/防双计臂缺失（T-D6——[4] 残余+R2-fix C.2；M-D6 删 refund 腿=红）",
                hasExactLine(deliveryBridge, "int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;")
                        && hasExactLine(deliveryBridge, "if (CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)) {")
                        && deliveryBridge.indexOf("int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;")
                                < deliveryBridge.indexOf("CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)")
                        && deliveryBridge.indexOf("CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)")
                                < deliveryBridge.indexOf("PlayerRefunds.get(level.getServer()).refund(level.getServer(), ownerUuid,")
                        && countCodeOccurrences(deliveryBridge, "跳过回收防双计") == 1);
        // 钉FAKEPLAYER-STABLE（R2-fix [1]/C.2 同批）：两桥随机身份禁形（代码行 0——
        // countCodeOccurrences 注释行豁免面）+nameUUIDFromBytes 正形各恰 1——M-E1 任一桥
        // 回退随机身份=禁形腿红（R25 自问：删常量改内联确定性表达式=正形腿红+禁形腿绿
        // 半红可接受——病灶不复发，钉面守「随机身份禁入」非守「常量形在位」）
        check("钉FAKEPLAYER-STABLE 两桥假人稳定身份失守（R2-fix [1]；M-E1 回退随机身份=红）",
                countCodeOccurrences(spawnBridge, "UUID.randomUUID()") == 0
                        && countCodeOccurrences(dishwashingBridge, "UUID.randomUUID()") == 0
                        && countCodeOccurrences(spawnBridge, "nameUUIDFromBytes") == 1
                        && countCodeOccurrences(dishwashingBridge, "nameUUIDFromBytes") == 1);
    }

    private static void pinEntry12(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        String mixin = readOrNull(srcRoot.resolve(MIXIN_REL + "/BlockEntitySetChangedMixin.java"));
        check("钉ENTRY12 Router/mixin 文件缺失", router != null && mixin != null);
        if (router == null || mixin == null) {
            return;
        }
        check("钉ENTRY1-mixin 调入行缺失（setChanged HEAD→路由器）",
                hasExactLine(mixin, "LedgerEventRouter.onBlockEntityChanged((BlockEntity) (Object) this);"));
        check("钉ENTRY1-通用容器早退臂缺失（V5 无店归属判定源不入账——死码禁令）",
                hasExactLine(router, "if (kind == null) {"));
        check("钉ENTRY1-counter 捕获臂缺失",
                hasExactLine(router, "if (kind == OtcStorage.ShopBlockKind.COUNTERTOP) {"));
        check("钉ENTRY1-recordBusiness 调用行缺失（入口 1 记账面接线）",
                hasExactLine(router, "recordBusiness(level, pos, be.getBlockState(), be, kind);"));
        check("钉ENTRY2-双架短路缺失（包装架/餐盘架 only）",
                hasExactLine(router, "if (kind != OtcStorage.ShopBlockKind.SHELF && kind != OtcStorage.ShopBlockKind.PLATE_SHELF) {"));
        check("钉ENTRY12-店归属解析行缺失（nearestPairedMachine 过渡裁决）",
                hasExactLine(router, "OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, pos);"));
        check("钉ENTRY12-次半早退臂缺失（F-7980）",
                hasExactLine(router, "if (OtcStorage.isUpperHalf(state, kind)) {"));
    }

    private static void pinGuardMixin(Path srcRoot, Path mixinsJson) throws IOException {
        String guard = srcRoot == null ? null : readOrNull(srcRoot.resolve(MIXIN_REL + "/SlotItemHandlerGuardMixin.java"));
        check("钉GUARD mixin 文件缺失", guard != null);
        if (guard != null) {
            check("钉GUARD-宿主锚漂移（SlotItemHandler 非 NeoForge 类）",
                    hasExactLine(guard, "@Mixin(SlotItemHandler.class)"));
            check("钉GUARD-mayPlace 守卫缺失（放=入栈 fork 卡拒——isForkCard 单源，玩家原生卡零误伤）",
                    hasExactLine(guard, "private void mrb$blockPaperPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (OtcRestockCards.isForkCard(stack)) {"));
            check("钉GUARD-mayPickup 守卫缺失（拿=槽位 fork 卡拒）",
                    hasExactLine(guard, "private void mrb$blockPaperPickup(Player player, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (OtcRestockCards.isForkCard(this.itemHandler.getStackInSlot(this.index))) {"));
            check("钉GUARD-双拒返回面失守（应恰 2 处 setReturnValue(false)）",
                    countLines(guard, "cir.setReturnValue(false);") == 2);
        }
        if (mixinsJson == null || !Files.exists(mixinsJson)) {
            VIOLATIONS.add("钉GUARD-json mixins.json 缺参或缺失（args[1]）");
        } else {
            String json = Files.readString(mixinsJson);
            check("钉GUARD-json mixins.json 未声明 BlockEntitySetChangedMixin",
                    json.contains("\"BlockEntitySetChangedMixin\""));
            check("钉GUARD-json mixins.json 未声明 SlotItemHandlerGuardMixin",
                    json.contains("\"SlotItemHandlerGuardMixin\""));
        }
    }

    private static void pinSetupAndRegistry(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String setup = readOrNull(srcRoot.resolve(OTC_REL + "/OtcSetup.java"));
        String modItems = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ModItems.java"));
        String attachments = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ModAttachments.java"));
        String runtime = readOrNull(srcRoot.resolve(RUNTIME_REL));
        check("钉SETUP 文件缺失", setup != null && modItems != null && attachments != null && runtime != null);
        if (setup == null || modItems == null || attachments == null || runtime == null) {
            return;
        }
        check("钉SETUP-注解行缺失（EventBusSubscriber modid 声明——FMLCommonSetup 归属；21.1.251 bus 自动推断=非废弃形态）",
                hasExactLine(setup, "@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)"));
        check("钉SETUP-enqueueWork 缺失（串行域注册；WP9 C6 机械同步=处理器注册步骤消失后单挂载）",
                hasExactLine(setup, "event.enqueueWork(OtcSetup::registerFaces);"));
        check("钉REG-退役面 fork_order_paper 注册回流禁形（B 方案零 fork 自产物物品——WP10 退役；R1-fix T2 改 countCodeOccurrences 代码行口径——注释行豁免，注册行回流/注释化残骸降级语义与整行注释同判）",
                countCodeOccurrences(modItems, "fork_order_paper") == 0);
        check("钉SETUP-立牌桥菜单规则接线行缺失（WP10 拍板①④——指南入菜单面）",
                hasExactLine(setup, "OtcBoardBridge.registerMenuRule();"));
        check("钉REG-附件注册行缺失（precook_targets——圈末巡检目标项载体）",
                hasExactLine(attachments, "ATTACHMENT_TYPES.register(\"precook_targets\","));
        check("钉REG-表 3 同维枚举读面缺失（machinePositionsIn——店归属解析数据源）",
                hasExactLine(runtime, "public java.util.List<Long> machinePositionsIn(String dimension) {"));
        check("钉PRECOOK-MAXN 硬值失守（0.3 PreCookUnits int(0-16) 口径——破测试与被测共用常量自证）",
                PrecookTargets.MAX_N == 16);
    }

    private static void pinLedgerReadFaces(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String itemLedger = readOrNull(srcRoot.resolve(ITEM_LEDGER_REL));
        String shopLedger = readOrNull(srcRoot.resolve(SHOP_LEDGER_REL));
        check("钉LEDGER-READ 账本文件缺失", itemLedger != null && shopLedger != null);
        if (itemLedger == null || shopLedger == null) {
            return;
        }
        check("钉LEDGER-READ positionsOfKind 双层声明缺失（内账+门面）",
                hasExactLine(itemLedger, "java.util.List<Long> positionsOfKind(String kind) {")
                        && hasExactLine(shopLedger, "public java.util.List<Long> positionsOfKind(String kind) {"));
        check("钉LEDGER-TAGINT counts 判型精度失守（主题 E 同族——精确 TAG_INT 禁截断计数入账）",
                countLines(itemLedger, "if (!counts.contains(item, Tag.TAG_INT)) {") == 1);
    }
}
