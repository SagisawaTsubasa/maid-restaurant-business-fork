package com.icewolf.maidrestaurant.business.adapter.behavior;

import com.icewolf.maidrestaurant.business.domain.OrderScore;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * V5forge-WP6 行为面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp6} 任务
 * 跑；形态沿 SelfCheckV5Wp1..Wp5 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件
 * 与构建产物零接触；新钉判别力=R25 修订版守卫钉先红后绿变异自检·每主题 2-3 枚代表钉）。
 *
 * <p>本批主题面（WP6 主题 1/2/3；接待/收盘/洗碗=WP12 已落位（钉扩展=F-9236 同族登记面
 * 归后续批裁量），打包=OTC 原生链承载）：
 * ①主题 1 OrderScore 直迁（V4.1 冻结树零换形）=行为钉（headless 直调：配送加权/factor=1
 * 无偏好/除零退化保序/币值主导/性价比分母/负币值归零——直迁件自带 selfCheck 全六用例
 * 复核+显式断言双保险）+源钉（score 签名整行+公式 javadoc 在案）；②主题 2 行为壳/注入面
 * =源钉整行锚：ChefTakeOrderTask 挑纸三件（OrderScore 调用行/ExpiryTick 到期跳过判据行
 * /captureAtCounter 直呼行+落台行）、WaiterPlateTask 官方通道双行（simulate 判齐+实做）、
 * TaskChef/TaskWaiter 双 mixin（@Inject createBrainTasks 行+tasks.add 行各恰 1）、
 * mixins.json 双条目声明、refmap 零新锚 neg 钉（TaskChef/TaskWaiter=前置模组自有成员
 * 保原名 D3 双态面——入 refmap 反而错）；③主题 3 D④ 包装架补货=WaiterRestockTask
 * 四整行锚（papers 属性写入行/满值常量行/料源 extract 行/ShelfBlock 判型行）+
 * TaskWaiterMixin 注入行扩钉。</p>
 *
 * <p>残余声明（RESIDUALS）：接待/收盘/洗碗=WP12 已落位（本 RESIDUALS 行转状态说明——
 * 下游计数依赖条数不变），打包=WaiterPackTask 已建（真机清偿批 46a7df6 ①线回植+R2-fix
 * 主题 A 键面家族形/G ②线塞站腿落位——Wp6 钉面不含 Pack，本行转状态说明）；生产面
 * createBrainTasks apply 与行为真机链=WP8 真机清单（DisposeOrder/心跳对账两职已落位接线
 * ——WP4' 落位+WP4p-fix 同步 F-9201）。</p>
 *
 * <p>红变异逐钉命名（R25 修订版每主题 2-3 枚代表钉，R23 副本制；全谱累积复拍=R23 废止
 * 禁再起——判别力证明按批新钉/改钉变异自检，run_redpin 子集执行）——首发谱（历史谱·旧轮
 * 红拍账目，M 号语义以本段为准）M1..M4 维持：
 * M1 TaskChefMixin tasks.add 行删除=钉MIX-TASKCHEF 红；M2 Chef ExpiryTick 判据 &lt;= 改
 * &lt;=钉BEH-TAKE 红；M3 OrderScore score 乘法改加法=钉OWS-A 红（javac 遮蔽轮）；M4
 * Restock setBlock 写入行删除=钉BEH-RESTOCK 红。R2-fix 谱 R1..R15（每枚先红后绿，副本制）：
 * R1 Chef shouldLog 行回退静态差值=钉THROTTLE 红/R2 carrying WARN 行删除=钉THROTTLE 红；
 * R3 storageZone 获取行改名=钉GUARD-ZONE 红/R4 任一 isLoaded 闸删除=钉GUARD-ZONE 红；
 * R5 take 行换回旧 extract 循环=钉BEH-RESTOCK 红/R6 放皮顺序对调（R3-fix 锚更新=实取记账
 * 行与 setBlock 行对调）=钉BEH-RESTOCK 红；R7 stop 自定义键清行删除=钉MEM-KEY 红/R8 入口
 * 锁键改 vanilla 键=钉MEM-KEY 红；R9 scorePaper 回填裸 getInt（R3-fix 锚更新=(nbt, false)
 * 新文本）=钉PAPER-NBT 红/R10 placePaper isExpired 调用删除=钉PAPER-NBT 红；R11 mixins.json
 * 副本 TaskChefMixin 移入 client=钉JSON 红/R12 build.gradle 副本删 check.dependsOn=钉GRADLE
 * 红/R13 simulate 布尔对调=钉BEH-PLATE 红/R14 checkExtraStartConditions 改 return false=
 * 钉ENTRY 红/R15 capture 行前移=钉BEH-TAKE 红。R3-fix 谱 R16..R26（每枚先红后绿，副本制，
 * 子集执行禁全谱）：R16 Chef 挑纸断供 WARN 行删=钉THROTTLE 红/R17 Restock 断供 WARN 臂删
 * =钉THROTTLE 红；R18 过期纸丢弃 spawn 行删=钉BEH-TAKE 红；R19 实取记账回退按请求=钉
 * BEH-RESTOCK 红/R20 回滚补偿块删=钉BEH-RESTOCK 红；R21 判型回退字符串双判=钉BEH-RESTOCK
 * 红；R22 入包回退单槽 0=钉BEH-TAKE 红；R23 打分臂回填一参响面=钉PAPER-NBT 红/R24 capture
 * 响臂 warnFloatTruncation 删=钉PAPER-NBT 红；R25 storage null 臂删=钉GUARD-ZONE 红/R26
 * zone==null 臂删（验真③钦定）=钉GUARD-ZONE 红。R2-fix-WP7 批 WP6 面谱 R27..R30（先红
 * 后绿副本制，F-9154/F-9155/F-9156 随批清偿）：R27 删 Chef zone 守卫行=钉GUARD-ZONE 红/
 * R28 翻 readFoodList 一参委托 false=钉PAPER-NBT 红/R29 删 reportMalformed 守卫条件=
 * 钉PAPER-NBT 红/R30 回滚 INFO 实参回退=钉BEH-RESTOCK 红。</p>
 *
 * <p>钉数口径：首发 9 枚+R2-fix 新增 6 枚=15 枚（钉READ 源文件臂另计；R3-fix 判据子句与
 * 锚换新不增钉数；R2-fix-WP7 批三钉判据补强=GUARD-ZONE/PAPER-NBT/BEH-RESTOCK 判据子句
 * 换新不增钉数）。WP4p-fix 批 MIX 两钉判据扩 DisposeOrderTask 行+Q4 扩心跳行=判据补强
 * 不增钉数（F-9202）。R1-fix（mrbf-对拍挂账批-forge 2026-12-03）新钉两枚=17 枚：钉
 * BAD-BAG-FILTER（T2 [2] 文本+行为双层）/钉POS-USABLE（T5 [5] 计划申报 PIN-POS-USABLE
 * 实体）——变异谱 R1F-M5/R1F-M6 先红后绿副本制。R3-fix（同批第 3 轮 2026-12-03）新钉
 * 一枚=18 枚：钉ESCROW-GATE（T-R3A [1] 改道托管盖章袋判别——行为五面 (a)-(e)+文本两面
 * (f)(g)）——变异谱 R1F-M11/M12/M13 先红后绿副本制（M11=删 isDeliveryBag 排除子句→
 * (b)(c) 双响红〔臂 A+臂 B 前提，双响先例=R1F-M1〕；M12=删第三分句 WARN 行→(g) 红〔臂 B
 * 观测面〕；M13=isStationRoutableBag 删空号门→(d) 红 (e) 绿判别互斥〔臂 C〕）。
 * 绿拍输出行「GREEN: 0 项违规（N 项残余声明）」格式不动（下游对账依赖）。真机debug
 * 修复批钉面回植（2026-12-04）新钉九枚=27 枚（Neo Wp6 九钉同形回植，红拍归审查批）：
 * 钉SERVE-UNBLOCK/钉SERVE-PLATE-GONE-REACH/钉WASH-DWELL/钉WASH-DURATION/
 * 钉WASH-STOP-NARROW/钉CLAIM-AGE/钉CLAIM-GATE/钉CLAIM-RELEASE/钉CLAIM-TAKEOVER-SOURCE
 * ——锚按 forge 落码面实取（Wash 面锚=本线件 WaiterDishwashTask.java：变量名 washerPos/
 * insertDirtyInto 四参调用形/stop 终结单相无 putCleanPlateToShelf 腿〔本线无归架相——
 * fact-check §四-4〕；Greet 面第二锚=本线方法名 findGreetableGuest）。
 *
 * <p>R2-fix 修复轮钉面（2026-12-04 判断书 T2/T3/T4/T5/T6）：新钉四枚=31 枚——钉WASH-PROBE
 * （T2 [2] ≥1 探针三消费点+washer-no-capacity 臂+fitsCleanPlates 禁形）/钉WASH-THROTTLE-KEY
 * （T5 [7] 稳定键+旧动态键形禁入）/钉SHOP-BIND-WAITER（T3 [4][5]+同族——Greet 3/Dishwash 1/
 * Collect 2〔:275 盘位归属保持腿〕/Plate 1/serve 2 保持腿，Chef/Translator/Router/
 * DisposeOrder/Restock=判书保持点零改不入钉）/钉PACK-UNBLOCK（T4 同族 Pack:598 F-9253
 * 对称收口——残量臂不迁差异申报面）；判据换新两枚不增钉数——钉SERVE-UNBLOCK（T4 [3][6]
 * removed 判+回塞+simulate 形+null 臂+序锚+ternary 禁形）/钉MIX-TASKWAITER（T6 [10] 挂载行
 * 全集 8 行全覆盖）。红拍=M-T1a..M-T7b 十八枚副本制 R23（判书 §七「17 枚」计数笔误——
 * 枚举 18 ID 为准，R27 对账按枚举；钉读副本、变异落副本、源与构建产物零接触）。</p>
 *
 * <p>R3-fix 复验轮钉面（2026-12-04 判断书 T4 [4]）：钉CLAIM-AGE 判据补强+1 腿（续认领
 * 保锚 renew-if 行锚「firstClaimAt = info.firstClaimAt();」恰 1）=判据补强不增钉数
 * （31 枚维持）；红拍 M-R3a 一枚副本制 R23（GreetBridge 副本删 renew-if 体三行→新腿红
 * 旧三腿仍绿=期望红集精确相等先红后绿；证据=maidrest-build/r3fix-redpin-forge/）。</p>
 *
 * <p>R1-fix 复验轮钉面（2026-12-05 判断书 v5-forge-055b R1-fix T1）：新钉三枚=34 枚——
 * 钉CLIP-FETCH（T2 [2] 夹→台直传差事四腿：stop 到点臂传到达台行/直传落位=arrivalCounter
 * 实参行/夹 BE 判型双点/夹源评分收集行）/钉STATION-GATE（T4+T1 站闸四腿：机纸/夹纸
 * 双调用点/站扫描判据本体/半径语义载体消费〔自造字面量回退即红=R18 负形〕/没站 WARN
 * 观测面本体）/钉ZONE-DUO（T3+T1 双收集+反向空闸三腿：夹源段反向空闸行/首空台收集行/
 * pickTarget 内 findCounter 单调用点〔二次遍历回魂即红〕）；锚=T2/T3 修后码面实取；
 * GUARD-ZONE 标签订正（Chef 2=夹源段+findCounter——原「机纸段+夹源段」错标订正，R21
 * 标签改真）。红拍 M-055b-a..f 六枚副本制 R23（期望红集=红钉集合精确相等）：M-055b-a
 * 到点臂回退病灶形态（stop 实参丢 target+直传实参回 pick.counterPos()）={钉CLIP-FETCH
 * 腿1,腿2}；M-055b-b 删夹源扫描段（合并循环内 clip 判型至评分收集块）={钉CLIP-FETCH
 * 腿3,腿4, 钉STATION-GATE 腿1, 钉PAPER-NBT isExpired 腿}——GUARD-ZONE isLoaded 腿
 * 保持绿（T3 合并循环后机械兜底移交新钉，如实记录）；M-055b-c 删站闸扫描臂=
 * {钉STATION-GATE 腿2}；M-055b-d 半径载体回退字面量 24={钉STATION-GATE 腿3}；
 * M-055b-e 删首空台收集行={钉ZONE-DUO 腿2}；M-055b-f 删反向空闸行（配对 } 同删，
 * 副本不编译无妨——钉读文本）={钉ZONE-DUO 腿1}。</p>
 */
public final class SelfCheckV5Wp6 {

    private static final List<String> RESIDUALS = new ArrayList<>();
    private static final List<String> VIOLATIONS = new ArrayList<>();

    private SelfCheckV5Wp6() {
    }

    /** args[0]=src/main/java 根（红拍副本树传副本根，缺参=接线钉记红）；args[1]=mixins.json；args[2]=refmap；args[3]=build.gradle（R2-fix 接线面钉，args/inputs/红拍第 4 参/javadoc 用法行四处成对写=WP1 先例）。 */
    public static void main(String[] args) throws IOException {
        if (args.length < 4) {
            System.out.println("SelfCheckV5Wp6 RED: 缺参（需 src/main/java 根+mixins.json+refmap+build.gradle 四参）");
            System.exit(1);
            return;
        }
        Path srcRoot = Path.of(args[0]);
        String mixinsJson = Files.readString(Path.of(args[1]));
        String refmapJson = Files.readString(Path.of(args[2]));
        String buildGradle = Files.readString(Path.of(args[3]));

        RESIDUALS.add("接待/收盘/洗碗=WP12 已落位（本 RESIDUALS 行转状态说明——下游计数依赖条数不变）；打包=WaiterPackTask 已建（真机清偿批 46a7df6 ①线回植+R2-fix 主题 A 键面家族形/G ②线塞站腿落位——Pack 判据面已钉（R1-fix 钉BAD-BAG-FILTER/钉POS-USABLE+R3-fix 钉ESCROW-GATE），PACK 腿接线/真机链残余不变；R3-fix 臂 B 清出执行链（extract+popResource）headless 不可行为钉=钉ESCROW-GATE (b) 行为钉+(g) 文本钉+真机复验④ 三面承载）");
        RESIDUALS.add("生产面 createBrainTasks apply+行为真机链=WP8 真机清单（dev runServer TLM 外部阻断判定同源）");
        RESIDUALS.add("语义层残余（R21 显式登记）：T2 载块/NPE 面+T4 键生命周期面 plain main 钉不到（行在≠行为在），防线=审查面+WP8 真机面");
        RESIDUALS.add("T4 fork↔宿主锚交叉面（修复后才启用）：宿主行为并发三写覆盖自定义锚=白走一趟级退化无崩溃，WP8 真机清单观察");

        // ---- 主题 1：OrderScore 直迁（行为钉+源钉） ----
        List<String> scoreViolations = OrderScore.selfCheck();
        check("钉OWS-A 直迁件自检失守（配送加权/除零退化/币值/性价比/负币值任一红）",
                scoreViolations.isEmpty()
                        && OrderScore.score(100, 10, true, 1.5) > OrderScore.score(100, 10, false, 1.5)
                        && OrderScore.score(50, 0, false, 1.0) == OrderScore.score(50, 1, false, 1.0)
                        && OrderScore.score(-5, 10, false, 1.0) == 0.0D);
        String orderScore = read(srcRoot, "domain/OrderScore.java");
        check("钉OWS-B 直迁件源面漂移（score 签名行/公式 javadoc 任一缺）",
                count(orderScore, "public static double score(int prestige, int saturation, boolean delivery, double deliveryFeeFactor)") == 1
                        && orderScore.contains("prestige × deliveryFactor"));

        // ---- 主题 2：行为壳（接单/装盘）整行锚 ----
        String takeOrder = read(srcRoot, "adapter/behavior/ChefTakeOrderTask.java");
        check("钉BEH-TAKE 接单链源钉失守（OrderScore 挑纸行/判据委托行/captureAtCounter 直呼行/落台行/全背包入包行/过期纸处置让路行任一缺或漂移，含落台→捕获顺序断言=R25 型②）",
                count(takeOrder, "OrderScore.score(prestige, saturation, delivery, DELIVERY_FEE_FACTOR)") == 1
                        && count(takeOrder, "OrderTranslator.isOtcPaperExpired(nbt, now)") == 1
                        && count(takeOrder, "OrderTranslator.captureAtCounter(level, counterPos)") == 1
                        && count(takeOrder, "counter.getItems().set(0, paper)") == 1
                        && count(takeOrder, "ItemHandlerHelper.insertItemStacked(inv, stampedPaper, false)") == 1
                        && count(takeOrder, "OrderTranslator.isOtcPaperExpired(DataCompat.copy(peekCarriedPaper(maid)),") == 1
                        && takeOrder.indexOf("OrderTranslator.captureAtCounter(level, counterPos)")
                                > takeOrder.indexOf("counter.getItems().set(0, paper)"));
        String plate = read(srcRoot, "adapter/behavior/WaiterPlateTask.java");
        check("钉BEH-PLATE 装盘官方通道源钉失守（simulate 判齐行/实做行+方法体归属（判齐在 findPlateCounter/实做在 plateNow——布尔对调变异面）任一缺或漂移）",
                count(plate, "CountertopAutomationApi.Action.PLATE, null, true") == 1
                        && count(plate, "CountertopAutomationApi.Action.PLATE, null, false") == 1
                        && count(block(plate, "private void plateNow(", "private BlockPos findPlateCounter("),
                                "CountertopAutomationApi.Action.PLATE, null, false") == 1
                        && count(block(plate, "private BlockPos findPlateCounter(", "private static BlockPos walkTargetOf("),
                                "CountertopAutomationApi.Action.PLATE, null, true") == 1);

        // ---- 主题 3：D④ 包装架补货整行锚 ----
        String restock = read(srcRoot, "adapter/behavior/WaiterRestockTask.java");
        check("钉BEH-RESTOCK 补货链源钉失守（papers 写入行/满值常量行/InvUtil.take 换源行+旧 extract 链清零/ShelfBlock 判型单源行/放皮两遍法顺序（extractItem 在 setBlock 之后）/实取记账行+回滚补偿行任一缺或漂移）",
                count(restock, "level.setBlock(shelfPos, state.setValue(prop, papers), 3)") == 1
                        && count(restock, "public static final int MAX_SHELF_PAPERS = 10") == 1
                        && count(restock, "InvUtil.take(level, sourcePos, storage, inv,") == 1
                        && !restock.contains("storage.extract(level, sourcePos,")
                        && count(restock, "OtcStorage.kindOf(state.getBlock()) != OtcStorage.ShopBlockKind.SHELF") == 1
                        && count(restock, "remaining -= actual;") == 1
                        && count(restock, "state.setValue(prop, papers - remaining)") == 1
                        && count(restock, "papers - remaining") == 2
                        && restock.indexOf("inv.extractItem(slot, take, false)")
                                > restock.indexOf("level.setBlock(shelfPos, state.setValue(prop, papers), 3)"));

        // ---- 主题 2：TaskChef/TaskWaiter 注入面 ----
        String chefMixin = read(srcRoot, "adapter/mixin/TaskChefMixin.java");
        String waiterMixin = read(srcRoot, "adapter/mixin/TaskWaiterMixin.java");
        check("钉MIX-TASKCHEF 厨师注入面失守（@Inject createBrainTasks 行/tasks.add 行+DisposeOrderTask 行任一缺或漂移——F-9202 判据补强不增钉数）",
                count(chefMixin, "@Inject(method = \"createBrainTasks\", at = @At(\"RETURN\"), cancellable = true)") == 1
                        && count(chefMixin, "tasks.add(Pair.of(5, new ChefTakeOrderTask(60, 0.4F, 2.5)));") == 1
                        && count(chefMixin, "tasks.add(Pair.of(5, new DisposeOrderTask(60, 0.4F, 2.5)));") == 1);
        check("钉MIX-TASKWAITER 侍者注入面失守（@Inject 行/装盘+补货+DisposeOrder+serve+greet+collect+dishwash+pack 八 tasks.add 行任一缺或漂移——F-9202+R2-fix T6 [10] 挂载行全集 8 行全覆盖判据补强不增钉数；删 serve 挂载=整条送餐线不挂载最高杠杆缺口闭合）",
                count(waiterMixin, "@Inject(method = \"createBrainTasks\", at = @At(\"RETURN\"), cancellable = true)") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterPlateTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterRestockTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new DisposeOrderTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterServeTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterGreetTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterCollectTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterDishwashTask(60, 0.4F, 2.5)));") == 1
                        && count(waiterMixin, "tasks.add(Pair.of(5, new WaiterPackTask()));") == 1);
        check("钉JSON 注入 mixin 声明面失守（mixins 数组归属（主数组内各恰 1）+client 块缺席负臂——移入 client 变异面）",
                count(block(mixinsJson, "\"mixins\"", "\"client\""), "TaskChefMixin") == 1
                        && count(block(mixinsJson, "\"mixins\"", "\"client\""), "TaskWaiterMixin") == 1
                        && count(block(mixinsJson, "\"client\"", null), "TaskChefMixin") == 0
                        && count(block(mixinsJson, "\"client\"", null), "TaskWaiterMixin") == 0);
        // ---- T5 顾客排除闸/丙枚举面锚（2026-12-08，Neo 51c766d [5] 组 1/组 4 同面直迁——
        // 拆两 pin 各自恰 1 防一删一补互偿=跨文件计数一律拆单文件 R25 配比教训；窄锚
        // level.getAllEntities() 防 javadoc {@link} 字样毒化=M-D5b 同款教训）----
        check("钉OTC-CUST-GATE 两 mixin 顾客差事排除闸失守（各自恰 1——拆 pin 防一删一补互偿；判据单源=OtcFaces.isOtcCustomer）",
                count(waiterMixin, "if (OtcFaces.isOtcCustomer(maid)) {") == 1
                        && count(chefMixin, "if (OtcFaces.isOtcCustomer(maid)) {") == 1);
        check("钉OTC-CHEFS-ENUM findBoundChefs 全实体枚举调用失守（窄锚 level.getAllEntities() 恰 1——防 javadoc {@link} 字样毒化；红拍变异=恢复圈盒枚举删行即红）",
                count(read(srcRoot, "adapter/compat/otc/OtcFaces.java"), "level.getAllEntities()") == 1);
        check("钉REFMAP-NEG 零 refmap 键面失守（TaskChef/TaskWaiter=模组自有成员保原名 D3，入 refmap 即错）",
                !refmapJson.contains("TaskChef") && !refmapJson.contains("TaskWaiter"));

        // ---- WP6-R2-fix 修复面守卫钉（T1..T5，锚=修复后码面；先红后绿变异自检归钉） ----
        check("钉THROTTLE 节流单源失守（三行为壳 shouldLog 各恰 1〔WP10 判据换新：Plate 恰 3——verbose 四点定稿交付面〔计划书 §3c 日志清单〕probe 臂 60t INFO 节流键族 |probe|+posLong 与 WARN 壳键族不相交，禁自造时间戳纪律同守=R18 键面单源维持；Chef 恰 1 不变；Plate/Restock 恰 3/2=R2-fix 主题 D logGuard 家族形各 +1，判据子句换新不增钉数〕/自造静态时间戳清零/持纸停摆告警行在案/挑纸无台+断供+过期纸留包三 cause 正锚（R25 型②锚日志文案本体）/start 死臂 WARN 负锚——F-9044 三句式+F-9144+F-9146+F-9148）",
                count(takeOrder, "RuntimeState.get().shouldLog(") == 1
                        && count(plate, "RuntimeState.get().shouldLog(") == 3
                        && count(restock, "RuntimeState.get().shouldLog(") == 2
                        && count(plate, "|probe|") == 1
                        && !takeOrder.contains("lastWarnGameTime")
                        && !plate.contains("lastWarnGameTime")
                        && !restock.contains("lastWarnGameTime")
                        && count(takeOrder, "持纸但执照工作区内无空位操作台（停摆可见") == 1
                        && !takeOrder.contains("有单可接但 zone 内无空位操作台")
                        && count(restock, "有缺额包装架但全店无皮革（包装断供）") == 1
                        && count(restock, "有缺额餐盘架但全店无净盘（餐盘断供）") == 1
                        && count(takeOrder, "过期纸留包待处置任务回收") == 1
                        && count(takeOrder, "warnThrottled(level, maid, \"zone 内无空位操作台\")") == 0);
        check("钉GUARD-ZONE zone 迭代守卫失守（null 守卫行（Restock 3（scanZoneShelf/findLeatherSource/findPlateSource 各 1））+isLoaded 闸行（Chef 2〔夹源段+findCounter=055批B B-1 直迁同步〕+Plate 1+Restock 3）+Chef/Plate zone 守卫行各恰 1（删守卫钉仍绿面=F-9154 补判据）任一缺——F-9134/F-9139+F-9153+F-9154，F-7977 同族清偿；随批锚换新不增钉数沿革：Restock zone 读点 ChefScheduler→storageZoneOf〔T-F9221 先例〕→waiterWorkZone〔W1 换段 2026-12-08；storage 等值折叠臂随双区语义位退役消亡=登记不重建，双区本就同圈恒死码申报〕）",
                count(restock, "AbstractZone zone = OtcFaces.waiterWorkZone(maid);") == 3
                        && count(restock, "if (zone == null) {") == 3
                        && count(restock, "for (BlockPos pos : ChefScheduler.getStorageZone(maid))") == 0
                        && count(takeOrder, "if (!level.isLoaded(pos))") == 2
                        && count(plate, "if (!level.isLoaded(pos))") == 1
                        && count(restock, "if (!level.isLoaded(pos))") == 3
                        && count(takeOrder, "if (zone == null) {") == 1
                        && count(plate, "if (zone == null) {") == 1);
        check("钉MEM-KEY 记忆键锁锚清三点同键失守（入口锁行/stop 双清行三文件任一缺或漂移——F-9137 锁锚分离）",
                count(takeOrder, "ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT") == 1
                        && count(takeOrder, "eraseMemory(ModEntities.WALK_TARGET.get())") == 1
                        && count(takeOrder, "eraseMemory(MemoryModuleType.WALK_TARGET)") == 1
                        && count(plate, "ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT") == 1
                        && count(plate, "eraseMemory(ModEntities.WALK_TARGET.get())") == 1
                        && count(plate, "eraseMemory(MemoryModuleType.WALK_TARGET)") == 1
                        && count(restock, "ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT") == 1
                        && count(restock, "eraseMemory(ModEntities.WALK_TARGET.get())") == 1
                        && count(restock, "eraseMemory(MemoryModuleType.WALK_TARGET)") == 1);
        String translator = read(srcRoot, "adapter/compat/otc/OrderTranslator.java");
        check("钉PAPER-NBT 纸面消费契约失守（打分臂静默读面恰 1/capture 一参委托+响臂恰 1（translator 读面）/裸读 foods.getInt 清零/isExpired 判据单源+三消费点（定义+pickTarget 双源机纸/夹纸+placePaper=4——055批B B-1 夹源段直迁同步）任一缺——F-9136/F-9140+F-9152）",
                count(takeOrder, "OrderTranslator.readFoodList(nbt, false)") == 1
                        && count(translator, "readFoodList(nbt)") == 1
                        && count(translator, "return readFoodList(nbt, true);") == 1
                        && count(translator, "if (reportMalformed) {") == 1
                        && count(translator, "ShopLedger.warnFloatTruncation(list, key, \"otc.foodlist\")") == 1
                        && !takeOrder.contains("foods.getInt(key)")
                        && count(takeOrder, "private static boolean isExpired(@Nullable CompoundTag nbt, long now)") == 1
                        && count(takeOrder, "isExpired(") == 4);
        check("钉GRADLE 接线面失守（check.dependsOn 行/任务块内 args[3] build.gradle+inputs 配对任一缺——WP1 先例形态）",
                count(buildGradle, "check.dependsOn 'selfCheckV5Wp6'") == 1
                        && count(buildGradle, "tasks.register('selfCheckV5Wp6'") == 1
                        && count(block(buildGradle, "tasks.register('selfCheckV5Wp6'", "check.dependsOn 'selfCheckV5Wp6'"),
                                "\"$rootDir/build.gradle\"") == 2
                        && count(block(buildGradle, "tasks.register('selfCheckV5Wp6'", "check.dependsOn 'selfCheckV5Wp6'"),
                                "inputs.file \"$rootDir/build.gradle\"") == 1);
        // T2 批B-2/F-9342 机械重锚注记（2026-12-07）：ENTRY takeOrder 两腿换新——旧「pickTarget
        // 返臂+carrying 复检臂返行」随 check 瞬态记录臂改写退役，锚换 probePick/probeTarget 记录
        // 臂（判据子句换新不增钉数先例）；restock 三腿不破。
        check("钉ENTRY 接单/补货入口链失守（pickTarget 瞬态记录臂+持纸瞬态目标臂〔T2 批B-2 换新〕/补货双腿供给判 legSupplied 谓词行+resolveRestockTarget 料源臂行任一缺——修复后码面锚；R2-fix F-9231 判据换新不增钉数）",
                count(takeOrder, "this.probePick = pick; // T2 批B-2/F-9342 瞬态记录") == 1
                        && count(takeOrder, "this.probeTarget = counter;") == 1
                        && count(restock, ": (countLeather(maid) > 0 || findLeatherSource(level, maid) != null);") == 1
                        && count(restock, "BlockPos papersSource = papersLegSourceIfServiceable(level, maid);") == 1
                        && count(restock, "for (BlockPos pos : zone) {") == 3);

        // ---- R1-fix（mrbf-对拍挂账批-forge 2026-12-03）T2/T5：Pack 判据面钉两枚 ----
        // （T5 [5] D-9 钉面兑现=计划申报「PIN-POS-USABLE」实体=钉POS-USABLE+钉BAD-BAG-FILTER
        // 坏袋分流半边；谓词升包私有零行为变化。行为臂=反射直调——fg.deobf 五前置在
        // testCompileClasspath 缺席〔FG5 特性：main.compileClasspath 有/test 无〕，
        // WaiterPackTask 父类 MaidCheckRateTask 不可解析=同包包私有成员对 javac 不可见
        // 〔RestockCardBridge=Object 直系同包直调可编译，两源集可见性实证〕；运行时
        // testRuntimeClasspath 五前置在（runtimeOnly fg.deobf）=反射直调真实代码，
        // 反射先例=OtcFaces fridgeInventories 字段反射）
        String pack = read(srcRoot, "adapter/behavior/WaiterPackTask.java");
        bootVanillaForPins();
        check("钉BAD-BAG-FILTER 可取袋判据收窄对称失守（文本层=isTakeableBag 组合行 isDeliveryBag 形恰 1"
                + "〔R1F-M5 回退 isDeliveryBagItem 即红〕+行为层=坏袋栈（Delivery 真而 delivery_pos 缺）"
                + "isDeliveryBag=false 而识别面 isDeliveryBagItem=true（宽窄有意分层：识别含坏袋/处置窄）"
                + "+好袋栈 isDeliveryBag=true 任一失守）",
                count(pack, "return isBellBag(level, stack) || isDeliveryBag(stack);") == 1
                        && badBagFilterBehaviorOk());
        check("钉POS-USABLE delivery_pos x/z 精确判型三型失守（{x,z}→true/缺 x→false/"
                + "x 错型 putString→false——R1F-M6 删 x 判恒 true 即红，R25 型③跨型用例）",
                packPredicateBool("deliveryPosUsable", CompoundTag.class, dpXzInt())
                        && !packPredicateBool("deliveryPosUsable", CompoundTag.class, dpMissingX())
                        && !packPredicateBool("deliveryPosUsable", CompoundTag.class, dpWrongTypeX()));
        check("钉ESCROW-GATE 改道托管盖章袋判别失守（行为层=盖章袋 isEscrowStampedBag=true/"
                + "无章好袋=false 谓词双向+共享谓词 isDeliveryBag(盖章袋)=false 排除〔R1F-M11 删排除"
                + "子句即红〕+isStationRoutableBag 盖章袋=false/空单号好袋=false〔R1F-M13 删空号门即红〕"
                + "/有单号无章好袋=true（②线对照非回归面）任一失守；文本层=盖章常量读点单处"
                + "（SettlementGateway.NBT_ESCROW_STAMP 复用单源锚）+第三分句 WARN 文案本体锚"
                + "〔R1F-M12 删行即红〕任一失守）",
                escrowGateBehaviorOk()
                        && count(pack, "SettlementGateway.NBT_ESCROW_STAMP") == 1
                        && count(pack, "失效改道外卖袋清出女仆背包") == 1);

        // ---- 真机debug修复批 R1-fix 六钉+R2-fix 三钉（T-D3/T-D4/T-D5/T-E2/T-E3/T-E5——
        //      2026-12-03 Neo 面同形回植 2026-12-04；锚现值=forge 落码面实取，「以实取订正
        //      窗口」条款；钉清单与变异账面见类注回植段，F-9239 三方一致；红拍归审查批）----
        String greetTask = read(srcRoot, "adapter/behavior/WaiterGreetTask.java");
        String washTask = read(srcRoot, "adapter/behavior/WaiterDishwashTask.java");
        String serveTask = read(srcRoot, "adapter/behavior/WaiterServeTask.java");
        String greetBridge = read(srcRoot, "adapter/compat/otc/GreetBridge.java");

        // 钉SERVE-UNBLOCK（T-D3/[1]+R2-fix T4 [3][6] 判据换新不增钉数）：removed 判行+回塞臂
        // +simulate 调用形+null 臂调用形+序锚（清栈&lt;removed&lt;回塞）+旧 ternary 禁形
        // ——M-T4a null 臂回 ternary 成功语义=null 臂腿+禁形腿红；M-T4b 删 removed 判/回塞臂
        // =removed/回塞/序锚红；M-T4c simulate 换回实插在先=simulate 腿红（M-T4c 全序回退形
        // 序锚同红——变异账面见类注 R2-fix 段）
        check("钉SERVE-UNBLOCK 取盘守恒序失守（T4——[3][6]；M-T4a/M-T4b/M-T4c 见账面）",
                count(serveTask, "boolean removed = level.removeBlock(target.above(), false);") == 1
                        && count(serveTask, "plateBe.setPlateStack(plate);") == 1
                        && count(serveTask, "insertItemStacked(inv, plate.copy(), true)") == 1
                        && count(serveTask, "warnThrottled(level, maid, \"serve-inv-missing\",") == 1
                        && count(serveTask, "inv == null ? ItemStack.EMPTY") == 0
                        && serveTask.indexOf("plateBe.setPlateStack(ItemStack.EMPTY);")
                                < serveTask.indexOf("boolean removed = level.removeBlock(target.above(), false);")
                        && serveTask.indexOf("boolean removed = level.removeBlock(target.above(), false);")
                                < serveTask.indexOf("plateBe.setPlateStack(plate);"));

        // 钉SERVE-PLATE-GONE-REACH（R2-fix [5]）：serve-plate-gone 键的 warnThrottled 调用
        // 形恰 2（旧「块在栈空」臂+新「台在盘位空」臂；窄锚防 javadoc/类注同串毒化——
        // M-D5b 红拍同款教训，裸串含文书行不可用；删新分支=1 红〔M-E5〕）+新文案
        // 本体「背包满未取——盘留台」恰 1（回退旧「掉落脚边」文案=0 红〔M-E5〕）
        pin("钉SERVE-PLATE-GONE-REACH", "warnThrottled(level, maid, \"serve-plate-gone\",", serveTask, 2, 2);
        pin("钉SERVE-PLATE-GONE-REACH", "背包满未取——盘留台", serveTask, 1, 1);

        // 钉WASH-DWELL（T-D4/[5]+R2-fix [4] 腿2 改形）：腿1=canStillUse 到点投料当拍行；
        // 腿2=pinRegion 贴机臂区段计数=1（begin=本线变量名 washerPos 形〔stop/canStillUse/tick
        // 同族文本均否定形/变体不含该 begin 串——实取〕、end=else 首，区段恰含接力调用 ×1）
        // ——真调用腿取代注释腿（删接力调用留注释=区段 0≠1 红〔M-D4b 改靶〕）
        pin("钉WASH-DWELL", "insertDirtyInto(level, maid, dw, target, gameTime); // T-D4 腿② 投料当拍", washTask, 1, 1);
        pinRegion("钉WASH-DWELL", washTask,
                "if (isCloseEnough(maid, washerPos)) {",
                "} else {",
                "MemoryUtil.setWalkAndLookTargetMemories(maid, washerPos, washerPos,", 1);
        // 钉WASH-DURATION（R2-fix [2]）：duration 派生式整行锚（等待超时 WARN 可达性守卫
        // ——回退 60=整行失配红〔M-W1〕；pinLine trim 整行等值口径）
        pinLine("钉WASH-DURATION", "maxInterval, (int) (DISHWASH_WAIT_TIMEOUT_TICKS + DISHWASH_MOVE_TIMEOUT_TICKS + 100L));", washTask);

        // 钉WASH-STOP-NARROW（T-D4）：stop 区段负向断言（体内无 insertDirtyInto）+终结行锚
        // ——M-D4a 投料移回 stop=负向断言红；本线终结=取盘单相（无归架相与
        // putCleanPlateToShelf 件——归架 WaiterRestockTask 盘腿既有承载，fact-check §四-4）
        pinRegion("钉WASH-STOP-NARROW", washTask,
                "protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {",
                "maid.setDeltaMovement(Vec3.ZERO);",
                "insertDirtyInto(", 0);
        pinRegion("钉WASH-STOP-NARROW", washTask,
                "protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {",
                "maid.setDeltaMovement(Vec3.ZERO);",
                "takeAndReport(level, maid, target);", 1);

        // 钉CLAIM-AGE（T-D5/[6]+R3-fix [4] 保锚腿）：总龄上限常量行+总龄判据行+第四段字面
        // +续认领保锚行——M-D5a 删总龄判=判据行红；M-R3a 删 renew-if 体=保锚腿红（旧三腿
        // 仍绿=「三锚全绿缺口」前提复证）
        pin("钉CLAIM-AGE", "public static final long CLAIM_MAX_TOTAL_AGE_TICKS = 3 * CLAIM_TTL_TICKS;", greetBridge, 1, 1);
        pin("钉CLAIM-AGE", "now - info.firstClaimAt() <= CLAIM_MAX_TOTAL_AGE_TICKS", greetBridge, 1, 1);
        pin("钉CLAIM-AGE", "+ \":\" + firstClaimAt);", greetBridge, 1, 1);
        pin("钉CLAIM-AGE", "firstClaimAt = info.firstClaimAt();", greetBridge, 1, 1);

        // 钉CLAIM-GATE（T-D5）：check 序锚（闸判行在接待臂调用行前）——M-D5b 序交换=红；
        // 闸锚=闸调用行完整实参形（类注 javadoc 提及 SCHED_AUTO_ACCEPT 字样不参与锚——首现序
        // 被类注毒化假绿的缺陷经 M-D5b 红拍实证后收窄锚面；第二锚=本线方法名 findGreetableGuest）
        pinOrder("钉CLAIM-GATE", greetTask,
                "machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)",
                "findGreetableGuest(level, maid, machine)");

        // 钉CLAIM-RELEASE（T-D5）：releaseClaim 定义行+stop 调用行双锚——M-D5c 删 stop 调用=红
        pin("钉CLAIM-RELEASE", "public static void releaseClaim(LivingEntity customer, UUID maidUuid) {", greetBridge, 1, 1);
        pin("钉CLAIM-RELEASE", "GreetBridge.releaseClaim(guest, maid.getUUID());", greetTask, 1, 1);

        // 钉CLAIM-TAKEOVER-SOURCE（R2-fix [3]）：谓词调用形恰 1（claimCustomer 进口单源
        // 复用——谓词定义行含形参类型不匹配此调用形态，计数即复用点）+旧内联复制判据
        // 禁形（R18 负向量具）——M-E3 恢复复制行=双腿红
        pin("钉CLAIM-TAKEOVER-SOURCE", "claimedByOtherMaid(customer, maidUuid, now)", greetBridge, 1, 1);
        pinAbsent("钉CLAIM-TAKEOVER-SOURCE", greetBridge, "takeoverLive |=");

        // ---- R2-fix 修复轮四新钉（T2/T3/T4 同族/T5——2026-12-04 判断书；锚=修后码面实取）----
        String collectTask = read(srcRoot, "adapter/behavior/WaiterCollectTask.java");

        // 钉WASH-PROBE（R2-fix T2 [2]；T2 批B-2/F-9342 机械重锚申报：≥1 探针调用形恰 2
        // （check+takeAndReport——resolveTarget 随双臂内联退役）+washer-no-capacity 观测臂恰 1
        // +F-9255 全量闸 fitsCleanPlates 禁形 0（count=注释感知）
        check("钉WASH-PROBE 取盘量纲与观测臂失守（T2——[2]；M-T2a 删 check 探针记录臂=腿 1 红〔原 resolveTarget 门腿随 T2 批B-2 退役换新〕；M-T2b 删 washer-no-capacity 臂=腿 2 红；M-T2c fitsCleanPlates 回魂=腿 3 红）",
                count(washTask, "canReceiveCleanPlate(maid)") == 2
                        && count(washTask, "warnThrottled(level, maid, \"washer-no-capacity\",") == 1
                        && count(washTask, "fitsCleanPlates") == 0);
        // 钉WASH-THROTTLE-KEY（R2-fix T5 [7]）：稳定键调用形（wait-timeout 恰 1/take-zero 恰 2
        // ——动臂+缺位臂同键）+旧动态键形禁入两条（R25 型②锚调用形非锚 detail——detail 自由不受扰）
        check("钉WASH-THROTTLE-KEY 节流键文分离失守（T5——[7] F-8302 回归；M-T5a wait-timeout 回动态键形=稳定键腿+禁形腿红；M-T5b take-zero 同形回退=同红）",
                count(washTask, "warnThrottled(level, maid, \"wait-timeout\",") == 1
                        && count(washTask, "warnThrottled(level, maid, \"take-zero\",") == 2
                        && !washTask.contains("maid, \"洗碗驻留等洗超时")
                        && !washTask.contains("maid, \"判 READY 进场但取 0"));
        // 钉SHOP-BIND-WAITER（R2-fix T3 [4][5]+同族）：四行为件绑店单源计数+serve 保持腿+
        // Collect :275 盘位归属判 nearestPairedMachine 恰 1 保持腿（判书裁定等价推演登记）；
        // Chef/Translator/Router/DisposeOrder/Restock=判书保持点零改不入本钉（钉ENTRY12 锚
        // LedgerEventRouter :437 行勿动——判书明示）
        check("钉SHOP-BIND-WAITER 侍者行为面绑店单源失守（T3——[4][5]+Collect/Plate 同族；M-T3a Greet :115 回最近机=greet 双腿红；M-T3b Dishwash :164 回=wash 双腿红；M-T3c Collect 回=collect 双腿红）",
                count(greetTask, "OtcFaces.waiterPairedMachine(level, maid)") == 3
                        && count(greetTask, "OtcFaces.nearestPairedMachine(level") == 0
                        && count(washTask, "OtcFaces.waiterPairedMachine(level, maid)") == 1
                        && count(washTask, "OtcFaces.nearestPairedMachine(level") == 0
                        && count(collectTask, "OtcFaces.waiterPairedMachine(level, maid)") == 1
                        && count(collectTask, "OtcFaces.nearestPairedMachine(level") == 1
                        && count(plate, "OtcFaces.waiterPairedMachine(level, maid)") == 1
                        && count(plate, "OtcFaces.nearestPairedMachine(level") == 0
                        && count(serveTask, "OtcFaces.waiterPairedMachine(level, maid)") == 1);
        // T2 批B-2/F-9342 机械重锚注记（2026-12-07）：collect 2→1/serve 2→1——start 删机位
        // 重解析（probeTarget 瞬态消费），check 根解析单点保形；greet 3/wash 1/plate 1 三值不破。
        // 钉PACK-UNBLOCK（R2-fix T4 同族 Pack:598——F-9253 形对称收口）：removed 判行+回塞臂
        // +simulate 调用形+序锚（清栈&lt;removed&lt;回塞）；残量臂不迁=差异如实申报面（javadoc 申报）；
        // 无独立变异=判书红拍 18 枚清单不含 Pack 枚，判别力随 M-T4 同族申报（R27 对账注记）
        check("钉PACK-UNBLOCK 铃袋取袋守恒序失守（T4 同族——Serve/Collect 同构；判别力随 M-T4 同族申报）",
                count(pack, "boolean removed = level.removeBlock(counterPos.above(), false);") == 1
                        && count(pack, "bagBe.setBagStack(bag);") == 1
                        && count(pack, "insertItemStacked(inv, bag.copy(), true)") == 1
                        && pack.indexOf("bagBe.setBagStack(ItemStack.EMPTY);")
                                < pack.indexOf("boolean removed = level.removeBlock(counterPos.above(), false);")
                        && pack.indexOf("boolean removed = level.removeBlock(counterPos.above(), false);")
                                < pack.indexOf("bagBe.setBagStack(bag);"));

        // ---- R1-fix 复验轮三新钉（2026-12-05 判断书 v5-forge-055b R1-fix T1——055批B
        //      B-1/B-2 新面判别力补课；锚=T2/T3 修后码面实取；红拍 M-055b-a..f 副本制
        //      期望红集=红钉集合精确相等，见类注 R1-fix 段）----
        check("钉CLIP-FETCH 夹→台直传差事源钉失守（055批B B-1——stop 到点臂传到达台行/直传落位=arrivalCounter 实参行/夹 BE 判型双点/夹源评分收集行任一缺或漂移；M-055b-a/M-055b-b 红拍见类注）",
                count(takeOrder, "transferClipIfPicked(level, maid, target)") == 1
                        && count(takeOrder, "OrderTranslator.transferClipToCounter(level, pick.clipPos(), arrivalCounter)") == 1
                        && count(takeOrder, "instanceof OrderClipBlockEntity clip") == 2
                        && count(takeOrder, "bestClip = pos.immutable()") == 1);
        check("钉STATION-GATE B-2 站闸判别失守（055批B B-2——机纸/夹纸双调用点/站扫描判据本体/半径语义载体消费（自造字面量回退即红=R18 负形）/没站 WARN 观测面本体任一缺或漂移；M-055b-c/M-055b-d 红拍见类注）",
                count(takeOrder, "deliveryStationGate(level, maid, machine, nbt)") == 2
                        && count(takeOrder, "JiuhuStationBlockEntity.findNearbyStation(level, machine.getBlockPos(),") == 1
                        && count(takeOrder, "OtcFaces.WAITER_ZONE_RADIUS") == 1
                        && count(takeOrder, "外卖单暂缓接单：店界内无空位速递站") == 1);
        // T2 批B-2/F-9342 机械重锚注记（2026-12-07）：第三腿换新——旧「start findCounter 取台行」
        // 随瞬态消费改写退役，锚换 probeTarget 消费行（start 重新 findCounter 回魂即红=原「二次
        // 遍历回魂」face 同语义换新，不增钉数）。
        check("钉ZONE-DUO 夹源段守卫与同趟双收集失守（R1-fix [1][3]——夹源段反向空闸行/首空台收集行/start 瞬态取台消费点〔T2 批B-2 换新：findCounter 回魂即红〕任一缺或漂移；M-055b-e/M-055b-f 红拍见类注）",
                count(takeOrder, "if (zone != null) {") == 1
                        && count(takeOrder, "counterPos = pos.immutable()") == 1
                        && count(takeOrder, "BlockPos counterPos = this.probeTarget;") == 1);

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp6 GREEN: 0 项违规（" + RESIDUALS.size() + " 项残余声明）");
        } else {
            System.out.println("SelfCheckV5Wp6 RED: " + VIOLATIONS.size() + " 项违规");
            for (String v : VIOLATIONS) {
                System.out.println("  - " + v);
            }
            System.exit(1);
        }
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    private static void check(String label, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(label);
        }
    }

    /** 计数窗钉：锚出现次数落在 [min,max] 即绿（Neo Wp6 同名量具同文回植——真机debug修复批钉面）。 */
    private static void pin(String name, String anchor, String body, int min, int max) {
        int count = countOccurrences(body, anchor);
        if (count < min || count > max) {
            VIOLATIONS.add(name + "：锚「" + anchor + "」出现 " + count + " 次（期望 "
                    + (min == max ? min : min + "~" + (max == Integer.MAX_VALUE ? "*" : max)) + "）");
        }
    }

    /** 禁形钉：锚出现即红（R18 键面禁复制类）。 */
    private static void pinAbsent(String name, String body, String anchor) {
        int count = countOccurrences(body, anchor);
        if (count != 0) {
            VIOLATIONS.add(name + "：禁形锚「" + anchor + "」出现 " + count + " 次（期望 0——键面禁复制）");
        }
    }

    /** 整行等值钉：trim 后逐行精确等值——注释化/文案漂移即红（R25②）。 */
    private static void pinLine(String name, String anchorLine, String body) {
        for (String line : body.split("\\r?\\n", -1)) {
            if (line.trim().equals(anchorLine)) {
                return;
            }
        }
        VIOLATIONS.add(name + "：整行锚「" + anchorLine + "」缺失（注释化/改写即红——R25②）");
    }

    /** 首现序钉：anchors 按参数序首现严格递增（失败臂挪前/守恒重排即红——M7c）。 */
    private static void pinOrder(String name, String body, String... anchors) {
        int prev = -1;
        for (String a : anchors) {
            int idx = body.indexOf(a);
            if (idx < 0) {
                VIOLATIONS.add(name + "：序锚「" + a + "」缺失");
                return;
            }
            if (idx <= prev) {
                VIOLATIONS.add(name + "：序锚「" + a + "」首现 " + idx + " 未晚于前一锚首现 " + prev + "（序破坏）");
                return;
            }
            prev = idx;
        }
    }

    /** 区段计数钉：begin 首现与 end 首现之间锚出现次数恰为 expected（短路回归即红——M3c）。 */
    private static void pinRegion(String name, String body, String begin, String end, String anchor, int expected) {
        int b = body.indexOf(begin);
        int e = b >= 0 ? body.indexOf(end, b) : -1;
        if (b < 0 || e < 0) {
            VIOLATIONS.add(name + "：区段界定锚缺失（begin=" + begin + " / end=" + end + "）");
            return;
        }
        int count = countOccurrences(body.substring(b, e), anchor);
        if (count != expected) {
            VIOLATIONS.add(name + "：区段内锚「" + anchor + "」出现 " + count + " 次（期望恰 " + expected + "）");
        }
    }

    /** 裸子串计数（Neo countOccurrences 同文——不带注释过滤，与注释感知 count 并存：钉面锚形态=调用形窄锚时两口径等价，本钉面锚均经毒化检查申报）。 */
    private static int countOccurrences(String body, String anchor) {
        int count = 0;
        int idx = 0;
        while ((idx = body.indexOf(anchor, idx)) >= 0) {
            count++;
            idx += anchor.length();
        }
        return count;
    }

    /**
     * 源文件子串计数断言（R2-fix F-9234 注释感知=对齐 Wp1 基线——计数只作用于非注释行：
     * mixinsJson/refmap/build.gradle 的 JSON/gradle 面零注释行为不变，Java 面注释化关键行
     * 不再计入=诚实化同族）。
     */
    private static int count(String text, String needle) {
        int n = 0;
        for (String l : commentFilteredLines(text)) {
            int idx = 0;
            while ((idx = l.indexOf(needle, idx)) >= 0) {
                n++;
                idx += needle.length();
            }
        }
        return n;
    }
    /**
     * 块注释状态机行滤（Wp1 同款移植：无星号整行落块注释内不参与；整行 // 剔除——片段面
     * 行注释伪装形态；行中段 // 不剥=字符串字面量安全面）。
     */
    private static List<String> commentFilteredLines(String src) {
        List<String> out = new ArrayList<>();
        boolean inBlockComment = false;
        for (String raw : src.split("\n", -1)) {
            String line = raw.trim();
            if (inBlockComment) {
                int end = line.indexOf("*/");
                if (end < 0) {
                    continue;
                }
                inBlockComment = false;
                line = line.substring(end + 2).trim();
            }
            while (true) {
                int start = line.indexOf("/*");
                if (start < 0) {
                    break;
                }
                int end = line.indexOf("*/", start + 2);
                if (end >= 0) {
                    line = (line.substring(0, start) + line.substring(end + 2)).trim();
                } else {
                    line = line.substring(0, start).trim();
                    inBlockComment = true;
                    break;
                }
            }
            if (line.startsWith("//")) {
                continue;
            }
            out.add(line);
        }
        return out;
    }

    /** 定界提取（R25 型块内归属/块外缺席判据的最小结构化：indexOf+substring，endMark=null=至尾）。 */
    private static String block(String text, String startMark, String endMark) {
        int start = text.indexOf(startMark);
        if (start < 0) {
            return "";
        }
        int end = endMark == null ? text.length()
                : text.indexOf(endMark, start + startMark.length());
        return end < 0 ? "" : text.substring(start, end);
    }

    private static String read(Path srcRoot, String relative) throws IOException {
        Path p = srcRoot.resolve("com/icewolf/maidrestaurant/business").resolve(relative);
        if (!Files.exists(p)) {
            VIOLATIONS.add("钉READ 源文件缺席：" + relative + "（副本树接线/缺参面）");
            return "";
        }
        return Files.readString(p);
    }

    // ---- R1-fix（mrbf-对拍挂账批-forge）钉面行为臂（headless 纯 NBT/纯物品构造——
    // TakeoutBagItem 公开构造器 javap 实证；谓词反射直调=fg.deobf test 编译类路径缺席
    // 实证应对，见 main 钉面注记；异常必须响=直抛由 main 大面转 VIOLATIONS） ----

    private static boolean vanillaBooted;

    /**
     * vanilla 注册面 headless 引导（forge dev 类路径特形——vanilla
     * {@code Bootstrap.bootStrap()} 会走 forge 注册/事件静态装配（NetworkEvent listener
     * 异常实证），不可用；headless 行为臂只需：①tryDetectVersion（Game version not set
     * 实证）；②{@code isBootstrapped} 闸置位（任何 Item 类加载经 FeatureElement→
     * BuiltInRegistries 引导闸实证）；③强制 BuiltInRegistries &lt;clinit&gt; 先于 Item 类完成
     * （FeatureElement→Registries→BuiltInRegistries 循环静态初始化半初始态 NPE 实证）。
     * 行为臂零 registry 内容读面=空注册表安全。
     * shortcut: 行为臂涉 registry 内容（物品 id/标签）时升级 FML 上下文承载, &lt;何时升级&gt;=钉面扩注册表面批次。
     */
    private static void bootVanillaForPins() {
        if (!vanillaBooted) {
            net.minecraft.SharedConstants.tryDetectVersion();
            try {
                java.lang.reflect.Field gate = net.minecraft.server.Bootstrap.class
                        .getDeclaredField("isBootstrapped");
                gate.setAccessible(true);
                gate.setBoolean(null, true);
                Class.forName("net.minecraft.core.registries.BuiltInRegistries");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("vanilla 引导闸设置失败（字段/类名漂移——响非静默）", e);
            }
            vanillaBooted = true;
        }
    }

    /** WaiterPackTask 包私有静态谓词反射直调（单参 boolean——真实代码执行面）。 */
    private static boolean packPredicateBool(String method, Class<?> param, Object arg) {
        try {
            java.lang.reflect.Method m = Class
                    .forName("com.icewolf.maidrestaurant.business.adapter.behavior.WaiterPackTask")
                    .getDeclaredMethod(method, param);
            m.setAccessible(true);
            return (Boolean) m.invoke(null, arg);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("钉面反射直调失败（类/方法解析或加载故障——响非静默）: "
                    + method, e);
        }
    }

    /** 坏袋分流行为臂（钉BAD-BAG-FILTER 行为层）：坏袋不处置、好袋可处置、识别面宽判据保形。 */
    private static boolean badBagFilterBehaviorOk() {
        ItemStack bag = takeoutBagStack();
        CompoundTag nbt = bag.getOrCreateTag();
        nbt.putBoolean("Delivery", true);
        boolean badBag = !packPredicateBool("isDeliveryBag", ItemStack.class, bag)
                && packPredicateBool("isDeliveryBagItem", ItemStack.class, bag);
        CompoundTag dp = new CompoundTag();
        dp.putInt("x", 100);
        dp.putInt("z", -200);
        nbt.put("delivery_pos", dp);
        return badBag && packPredicateBool("isDeliveryBag", ItemStack.class, bag);
    }

    /**
     * 盖章袋分流行为臂（钉ESCROW-GATE 行为层 (a)-(e)）：盖章谓词双向+共享谓词排除+腿 1b
     * 选袋三面（盖章袋/空号袋/有单号无章好袋对照）。盖章载体=delivery_pos 子键布尔
     * （fixture 字面与 SettlementGateway 常量值漂移时 (a) 即红=响非静默；R3-fix T-R3A）。
     */
    private static boolean escrowGateBehaviorOk() {
        ItemStack stamped = takeoutBagStack();
        CompoundTag snbt = stamped.getOrCreateTag();
        snbt.putBoolean("Delivery", true);
        snbt.putString("OrderId", "wp6-escrow-stamped");
        CompoundTag sdp = new CompoundTag();
        sdp.putInt("x", 100);
        sdp.putInt("z", -200);
        sdp.putBoolean("mrb_escrow", true);
        snbt.put("delivery_pos", sdp);
        ItemStack plain = takeoutBagStack();
        CompoundTag pnbt = plain.getOrCreateTag();
        pnbt.putBoolean("Delivery", true);
        pnbt.putString("OrderId", "wp6-escrow-plain");
        CompoundTag pdp = dpXzInt();
        pnbt.put("delivery_pos", pdp);
        ItemStack noId = takeoutBagStack();
        CompoundTag nnbt = noId.getOrCreateTag();
        nnbt.putBoolean("Delivery", true);
        nnbt.put("delivery_pos", dpXzInt());
        return packPredicateBool("isEscrowStampedBag", ItemStack.class, stamped)
                && !packPredicateBool("isEscrowStampedBag", ItemStack.class, plain)
                && !packPredicateBool("isDeliveryBag", ItemStack.class, stamped)
                && !packPredicateBool("isStationRoutableBag", ItemStack.class, stamped)
                && !packPredicateBool("isStationRoutableBag", ItemStack.class, noId)
                && packPredicateBool("isStationRoutableBag", ItemStack.class, plain);
    }

    /**
     * 外卖袋栈构造（headless 实证形——forge ItemStack 构造器 delegate 闸对未注册 Item
     * 恒炸（getDelegateOrThrow 实证）：Unsafe 裸实例+{@code Holder.Reference.createIntrusive}
     * delegate/item/count 三字段注入；isEmpty/getItem/getOrCreateTag 全链探针实证。字段名
     * 漂移=响非静默。
     */
    private static ItemStack takeoutBagStack() {
        bootVanillaForPins();
        try {
            Class<?> bagCls = Class.forName("cn.breezeth.ordertocook.item.TakeoutBagItem");
            Item bagItem = (Item) bagCls.getConstructor(Item.Properties.class)
                    .newInstance(new Item.Properties());
            net.minecraft.core.Holder.Reference<Item> ref =
                    net.minecraft.core.Holder.Reference.createIntrusive(null, bagItem);
            sun.misc.Unsafe unsafe = theUnsafe();
            ItemStack bag = (ItemStack) unsafe.allocateInstance(ItemStack.class);
            putObj(unsafe, bag, ItemStack.class, "delegate", ref);
            putObj(unsafe, bag, ItemStack.class, "item", bagItem);
            Field count = ItemStack.class.getDeclaredField("count");
            unsafe.putInt(bag, unsafe.objectFieldOffset(count), 1);
            return bag;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("钉面外卖袋栈构造失败（类/字段漂移——响非静默）", e);
        }
    }

    private static sun.misc.Unsafe theUnsafe() throws ReflectiveOperationException {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }

    private static void putObj(sun.misc.Unsafe unsafe, Object target, Class<?> declaring,
                               String name, Object value) throws ReflectiveOperationException {
        Field f = declaring.getDeclaredField(name);
        unsafe.putObject(target, unsafe.objectFieldOffset(f), value);
    }

    /** {x:int,z:int}（真值用例）。 */
    private static CompoundTag dpXzInt() {
        CompoundTag dp = new CompoundTag();
        dp.putInt("x", 100);
        dp.putInt("z", -200);
        return dp;
    }

    /** 缺 x（假值用例）。 */
    private static CompoundTag dpMissingX() {
        CompoundTag dp = new CompoundTag();
        dp.putInt("z", -200);
        return dp;
    }

    /** x 错型 putString（R25 型③跨型用例——vanilla getInt 静默装 0 面）。 */
    private static CompoundTag dpWrongTypeX() {
        CompoundTag dp = dpXzInt();
        dp.putString("x", "100");
        return dp;
    }
}
