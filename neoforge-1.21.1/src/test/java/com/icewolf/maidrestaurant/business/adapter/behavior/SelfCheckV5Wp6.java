package com.icewolf.maidrestaurant.business.adapter.behavior;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * WP6 送包裹腿钉面（plain main 零框架依赖，build.gradle selfCheckV5Wp6 挂 check）。
 * 钉面判别力声明（R21① 如实——按钉点写，不宣称超出实际钉点的防护面）：结构锚/整行锚/
 * 区段计数/序锚=源文本在位性钉（删/换/序交换/注释化必红）；运行期 mixin apply 与行为
 * 语义=runServer 集成门非本钉面宣称（残余防线=审查面+真机面）。T5 行为腿撤除=R2-fix
 * fallback 备案（判断书 §3 T5 预置）：WaiterPackTask 类加载链=TLM/前置 release jar 与
 * mojmap dev MC 的 final 方法映射冲突（IncompatibleClassChangeError，build_wp6-r2fix
 * -v50neo.log 实证）——headless 直调不可载；M5a/M5b 判别力=x/z 文本双锚，行为面残余
 * 防线=runServer/真机面。
 * 钉清单：
 * <ul>
 * <li>PIN-SETTLE（主题一守卫钉）：拆包确认→settle 终态化接线在位（tryUnpackBellPackage 内
 *     escrow.settle(orderId) 唯一生产调用面——R3-fix T2 落位回归守卫）；</li>
 * <li>PIN-MOUNT-JSON：TaskWaiterMixin 在 mixins.json common 节在册（缺=注入面整体不 apply）；</li>
 * <li>PIN-MOUNT-TASK：createBrainTasks RETURN 臂追加 WaiterPackTask 的挂载行在位；</li>
 * <li>PIN-MOUNT-STRUCT（T7/F-8262 残余）：注入注解面结构锚四件——@Mixin 宿主/createBrainTasks
 *     方法锚/@At RETURN/handler 名（换宿主/换方法/换注入点即红）；</li>
 * <li>PIN-ID-SOURCE：WaiterPackTask 识别单源——isActivePackage 判定面恰 4 消费点
 *     4..4 窗（删任一即红——F-8270(c)）+R18 键面禁复制
 *     （entryInDim/machineDim.equals 零出现）；</li>
 * <li>PIN-GUARD（T1/F-8257+R3fix/F-8269）：五覆写 catch(Throwable) 计数窗 5..5
 *     +logGuard 调用 5..5+guard ERROR 日志整行锚（注释化即红——R25② 反例腿）
 *     +try/super 序锚（super 移出 try 即红）；</li>
 * <li>PIN-DIM-GATE（T2/F-8259）：维门文本双锚+序锚（levelByDim 先于 deliveryPointOf 调用）
 *     +deliver-dim-mismatch WARN 整行锚+probe 半 WARN 整行锚（F-8273：actDeliver 时点
 *     维复验 machineDimOf+托管维 WARN 双锚——删观测留键/整块删防线均红）；</li>
 * <li>PIN-DEAD-EXIT（T3/F-8260+R3fix/F-8268·F-8271）：失效退出腿定义+调用双锚（M3a 归钉
 *     =调用锚可独立变红）+清出文案整行锚（A 修后三情形文案）+判据行整行锚+0L 键行锚
 *     （含族别注）+id.hashCode 禁形（F-7988 族——哈希键回流即红）+首行 id/dim 闸整行锚
 *     与 !nbt.contains(delivery_pos 禁形（F-8272：规范回退形态必红——MA1 并入行定制变异
 *     假绿缺口闭合）+守恒动作锚（extractItem→popResource(dead)→WARN 三行序+pop 计数
 *     ——F-8274：删 pop 袋蒸发/extract 改引用复制均红）；</li>
 * <li>PIN-PROBE-FALLTHROUGH（T3；判断书-R1 T4 机械重锚 0→2）：probe 签名→「腿 2」标记
 *     区段内 return false==2（店解析上提后两处合法臂=无执照/解析失败；DELIVER/腿 1b 段
 *     短路回归即红——M3c 判别力保持）；</li>
 * <li>PIN-PACK-ACTION（T7/F-8264 主体）：PACK simulate/实打/两取袋调用五锚计数窗
 *     （simulate↔实打互换=双锚互红——M7b）；</li>
 * <li>PIN-FAIL-LEG：送达失败腿有序三锚（placePackageAt→reportDeliveryFailure→popResource
 *     首现递增——M7c 无条件退款重排即红）+守恒 pop 计数 2..2（失败臂+T1 finally——M1b）
 *     +place-fail 文案整行锚；</li>
 * <li>PIN-POS-USABLE（T5/F-8261）：x/z TAG_INT 精确判型文本双锚（M5a/M5b 文本锚——
 *     行为腿撤除=fallback 备案，见类注 R21 登记节）+调用点锚（F-8275：删接线第三
 *     conjunct 即红——函数体在接线可无锚删除的留串缺口闭合）；</li>
 * <li>PIN-TYPE-GATE（T6/F-8265）：isBellBag 物品面门+findBellBagSlot 判据单源复用双锚
 *     （M6a/M6b 两腿各自有钉）；</li>
 * <li>PIN-FAIL-OBS（T4/F-8267/R26+R3fix/F-8270(a)）：pack-execute-fail 文案整行锚
 *     +waiter-pack-inv-full 两腿计数 2..2（M3b/M4b 对称面互证）+两腿背包满 WARN 整行锚
 *     ×2（注释化即红——键串计数钉的 R25② 缺口闭合）；</li>
 * <li>PIN-NOPOS-OBS（R3fix/F-8270(b)·F-8268）：缺/坏 delivery_pos 拒送 WARN 整行锚
 *     （注释化即红——R3 报告实证两处零锚观测面（拒送 WARN+actDeliver 复验 WARN）
 *     随 F-8273 清偿全部入册，「唯一零锚」旧口径不实已订正）；</li>
 * <li>PIN-SEAM：resolvePairedMachine public seam 在位（WaiterPackTask 消费前提）。</li>
 * <li>PIN-DELIVERY-FACE（判断书-R1 T7/[6] 新钉族）：F-9259 新交付面骨架+观测面——锚现值
 *     =修后码面实取（判断书 §九「以实取订正窗口」条款）：isDeliveryPaperNbt( 3..3（删
 *     任一析取消费点即红）/Leg.DELIVER_STATION 3..3（删腿 1b 赋值即红）/findNearbyStation(
 *     level, 2..2（锚不含圆心实参=对 T4 圆心改动鲁棒——删任一调用即红）/addDeliveryBag(
 *     1..1/isDeliveryBagItem( 4..4（isTakeableBag 退化删析取即红）/probe 区段
 *     findDeliveryBagSlot(level, inv) 1..1（整腿 1b 删除即红）/getEntitiesOfClass(
 *     ItemEntity.class 2..2（发现面落地袋候选段——T3/[3] 随批，删段即红）/好外卖袋豁免
 *     判据行 1..1（T3/[4] 豁免回退无条件即红）/坏外卖袋清出 WARN 整行锚（T3/[4] 随批，
 *     注释化即红）；R1-fix T4/T5 增补（锚现值=修后码面实取）——Delivery TAG_BYTE 精确闸
 *     恰 1（helper deliveryFlagOn 单源，判据复制回消费点即红）/deliveryFlagOn( 定义+两
 *     消费点恰 3（helper 体删闸退化即红）/STATION_SCAN_RADIUS 半径源定义行（改字面/删行
 *     即红——与 R2-T3 拟增钉 3/4 查重：彼锚调用点、此锚定义源，互补不重复）；</li>
 * <li>PIN-GREET-PAPER-FIRST（判断书-R1 T9/[9] 随批可选钉落位）：WaiterGreetTask check 落台
 *     优先序锚（canPlaceCarriedPaper(level, maid, machine) 首现先于 findCustomer(level, maid,
 *     machine)——序交换回退即红，R25①变体；fa2 批 B-2/T5(a) 机械重锚——canPlaceCarriedPaper
 *     加 machine 形参，锚文本随被改行同步）。</li>
 * <li>真机debug修复批 R1-fix 六钉六变异（2026-12-03，F-9239 三方一致：javadoc 账面=实际
 *     钉数=变异期望红集）：钉SERVE-UNBLOCK（T-D3/[1]——WaiterServeTask removeBlock 行+
 *     序锚「清栈先于拆块」；M-D3 删 removeBlock 行=红）/钉WASH-DWELL（T-D4/[5]——
 *     WaiterWashTask canStillUse 到点投料当拍行+start 接力锚注释行；M-D4b 删接力锚=红）/
 *     钉WASH-STOP-NARROW（T-D4——stop 区段负向断言（体内无 insertDirtyInto）+终结两相
 *     takeAndReport/putCleanPlateToShelf 行锚；M-D4a 投料移回 stop=红）/钉CLAIM-AGE（T-D5/
 *     [6]——GreetBridge 总龄上限常量行+总龄判据行+第四段锚+：\" + firstClaimAt 字面；M-D5a
 *     删总龄判=红）/钉CLAIM-GATE（T-D5——WaiterGreetTask check 序锚闸调用行实参
 *     machine.getBlockPos(), SCHED_AUTO_ACCEPT) 在 findCustomer 调用行前〔窄锚防类注
 *     javadoc 字样毒化首现序——M-D5b 红拍实证后收窄〕；M-D5b 序交换=红）/钉CLAIM-RELEASE（T-D5——releaseClaim
 *     定义行+stop 调用行双锚；M-D5c 删 stop 释放调用=红）。逐钉「删行为留串是否仍绿」
 *     过表：计数窗/区段断言/序锚（R25①②③口径）。</li>
 * <li>真机debug修复批 R2-fix 新钉/改形（2026-12-03，F-9239 三方一致重建：javadoc 账面=
 *     实际钉数=变异期望红集）：钉WASH-DURATION（T-E2/R2[2]——duration 派生式整行锚
 *     pinLine；M-W1 回退 1200=红）/钉WASH-DWELL 腿2 改形（T-E4/R2[4]——注释串锚退役，
 *     pinRegion 贴机臂区段计数=1（begin=「if (isCloseEnough(maid, target)) {」首/end=
 *     「} else {」首，区段恰含接力调用 ×1），真调用腿取代注释腿；M-D4b 改靶（删 ：159-160
 *     调用留注释=区段 0≠1 红，账面注记 R2-fix 改靶）/钉CLAIM-TAKEOVER-SOURCE（T-E3/
 *     R2[3]——谓词调用形恰 1+takeoverLive |= 禁形双腿；M-E3 恢复内联复制=红）/钉
 *     SERVE-PLATE-GONE-REACH（T-E5/R2[5]——serve-plate-gone 键 warnThrottled 调用形恰 2
 *     〔窄锚防 javadoc/类注同串毒化=M-D5b 同款教训，裸串实取 5 处不可用〕+新文案本体
 *     「背包满未取——盘留台」恰 1；M-E5 删新分支+回退文案=双腿红）。锚现值=修后码面
 *     实取（「以实取订正窗口」条款——判断书申报锚形按实取窄化/换形均在此注记）。</li>
 * <li>PIN-OTC-CUST-GATE-WAITER/PIN-OTC-CUST-GATE-CHEF/PIN-OTC-CHEFS-ENUM（判断书-R1-fix
 *     T5 新锚组 1/4）：顾客差事排除闸两 mixin 各自恰 1（拆两 pin 防一删一补互偿）+
 *     findBoundChefs 全实体枚举调用恰 1（窄锚 level.getAllEntities() 防 javadoc {@link}
 *     字样毒化；红拍变异④=恢复圈盒枚举删行即红）。</li>
 * </ul>
 * R1-fix T5 残余声明（R21②）：本批新增面防线=静态存在锚（5 组：甲双闸/缓存窗双锚/立牌
 * 直读臂/getAllEntities 调用/reinjection 独立承接）+runServer 集成+真机清单——存在性锚
 * 不辨行为变体，宣称面=钉面（禁写「全链覆盖」）。
 * 红绿自检=R23 副本制（变异改临时副本重跑本钉，源树零接触；先红后绿=RRVPF V 步）。
 */
public final class SelfCheckV5Wp6 {

    private static final List<String> VIOLATIONS = new ArrayList<>();

    private SelfCheckV5Wp6() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.out.println("usage: SelfCheckV5Wp6 <src/main/java> <mixins.json>");
            System.exit(2);
        }
        Path src = Path.of(args[0]);
        Path mixinsJson = Path.of(args[1]);

        String redirect = read(src, "com/icewolf/maidrestaurant/business/adapter/compat/otc/BellOrderRedirect.java");
        String packTask = read(src, "com/icewolf/maidrestaurant/business/adapter/behavior/WaiterPackTask.java");
        String mountMixin = read(src, "com/icewolf/maidrestaurant/business/adapter/mixin/TaskWaiterMixin.java");
        String chefMixin = read(src, "com/icewolf/maidrestaurant/business/adapter/mixin/TaskChefMixin.java");
        String otcFaces = read(src, "com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcFaces.java");
        String json = Files.readString(mixinsJson);

        // ---- 既有钉保留（R2-fix 判断书 §3 T7：六钉原样）----
        pin("PIN-SETTLE", "escrow.settle(orderId)", redirect, 1, 1);
        pin("PIN-MOUNT-JSON", "TaskWaiterMixin", json, 1, 1);
        pin("PIN-MOUNT-TASK", "tasks.add(Pair.of(MRB$PACK_TASK_PRIORITY, new WaiterPackTask()))", mountMixin, 1, 1);
        // ---- R1-fix T5 新锚组 1/组 4（判断书-R1-fix §三-T5 §4；拆两 pin 各自恰 1 防一删一补
        //      互偿——跨文件计数一律拆单文件 R25 配比教训；窄锚 level.getAllEntities() 防
        //      javadoc {@link} 字样毒化=M-D5b 同款教训）----
        pin("PIN-OTC-CUST-GATE-WAITER", "if (OtcFaces.isOtcCustomer(maid)) {", mountMixin, 1, 1);
        pin("PIN-OTC-CUST-GATE-CHEF", "if (OtcFaces.isOtcCustomer(maid)) {", chefMixin, 1, 1);
        pin("PIN-OTC-CHEFS-ENUM", "level.getAllEntities()", otcFaces, 1, 1);
        pin("PIN-ID-SOURCE", "isActivePackage(", packTask, 4, 4);
        pinAbsent("PIN-ID-SOURCE", packTask, "entryInDim");
        pinAbsent("PIN-ID-SOURCE", packTask, "machineDim.equals");
        pin("PIN-SEAM", "public static MachineResolution resolvePairedMachine", redirect, 1, 1);

        // ---- T7 新钉（钉面最后收口）----
        pin("PIN-MOUNT-STRUCT", "@Mixin(TaskWaiter.class)", mountMixin, 1, 1);
        pin("PIN-MOUNT-STRUCT", "@Inject(method = \"createBrainTasks\"", mountMixin, 1, 1);
        pin("PIN-MOUNT-STRUCT", "@At(\"RETURN\")", mountMixin, 1, 1);
        pin("PIN-MOUNT-STRUCT", "mrb$appendPackTask", mountMixin, 1, 2);
        pin("PIN-GUARD", "catch (Throwable", packTask, 5, 5);
        pinLine("PIN-GUARD", "LOGGER.error(\"[mrb] WaiterPackTask {} 面异常拦截（行为终止，状态复位）\", face, t);", packTask);
        pin("PIN-GUARD", "logGuard(level,", packTask, 5, 5);
        pinOrder("PIN-GUARD", packTask, "try {", "super.checkExtraStartConditions");
        pin("PIN-DIM-GATE", "levelByDim(level.getServer(), bagDim)", packTask, 1, 1);
        pin("PIN-DIM-GATE", "shopLevel == level", packTask, 1, 1);
        pinOrder("PIN-DIM-GATE", packTask,
                "levelByDim(level.getServer(), bagDim)",
                "deliveryPointOf(level, dp.getInt(\"x\"), dp.getInt(\"z\"))");
        pinLine("PIN-DIM-GATE", "LOGGER.warn(\"[mrb] delivery 维度不可达或女仆异维——不送不落，返店后重探：orderId={} bagDim={} current={}\",", packTask);
        // F-8273：actDeliver 时点维复验（machineDimOf+托管维 WARN）双锚——probe 半之外第二道防线
        pinLine("PIN-DIM-GATE", "LOGGER.warn(\"[mrb] 包裹收货点与女仆不在同一维度，暂不派送（袋留背包，稍后自动重试）：orderId={} entryDim={}\",", packTask);
        pin("PIN-DIM-GATE", "machineDimOf(orderId)", packTask, 1, 1);
        pinLine("PIN-NOPOS-OBS", "LOGGER.warn(\"[mrb] 女仆手里的外卖包裹缺收货坐标，暂不派送（订单超时自动退款后会从背包清出）：orderId={}\",", packTask);
        pin("PIN-DEAD-EXIT", "private void dropDeadBellBag(ServerLevel level", packTask, 1, 1);
        pin("PIN-DEAD-EXIT", "dropDeadBellBag(level, maid, inv);", packTask, 1, 1);
        pinLine("PIN-DEAD-EXIT", "LOGGER.warn(\"[mrb] 过期外卖包裹已从女仆背包清出（订单已超时退款，或店铺数据不匹配），掉落物可捡回：orderId={} dim={}\", id, dim);", packTask);
        pinLine("PIN-DEAD-EXIT", "|| PlayerOrderPayment.get(level.getServer()).isActivePackage(id, dim)) {", packTask);
        // F-8272：判据首行 id/dim 闸整行锚+delivery_pos 禁形——规范回退（加回第三行）即红
        pinLine("PIN-DEAD-EXIT", "if (id.isEmpty() || dim.isEmpty()", packTask);
        pinAbsent("PIN-DEAD-EXIT", packTask, "!nbt.contains(\"delivery_pos\"");
        pinLine("PIN-DEAD-EXIT", "String key = throttleKey(level, 0L, \"dead-bag-drop\"); // 族别=失效袋清出（无店坐标键——F-7988：orderId 只进消息体，throttleAt 无淘汰面防随单数增长）", packTask);
        pinAbsent("PIN-DEAD-EXIT", packTask, "id.hashCode()");
        // F-8274：守恒动作锚（extract→pop(dead)→WARN 三行序+pop 计数）——删 pop 袋蒸发、
        // extract 改引用复制（每拍弹未移除原袋=复制面）均红
        pin("PIN-DEAD-EXIT", "Block.popResource(level, maid.blockPosition(), dead)", packTask, 1, 1);
        pinOrder("PIN-DEAD-EXIT", packTask,
                "inv.extractItem(slot, stack.getCount(), false)",
                "Block.popResource(level, maid.blockPosition(), dead)",
                "LOGGER.warn(\"[mrb] 过期外卖包裹已从女仆背包清出");
        // 判断书-R1 T4/[5] 机械重锚：店解析上提腿 1b 前=区段内两处合法 return false（无执照/
        // 解析失败臂）——期望 0→2；DELIVER/腿 1b 段短路回归（+1）即红（M3c 判别力保持）
        pinRegion("PIN-PROBE-FALLTHROUGH", packTask,
                "private boolean probe(ServerLevel level, EntityMaid maid)", "// 腿 2：本店操作台",
                "return false", 2);
        pin("PIN-PACK-ACTION", "CountertopAutomationApi.execute(level, counterPos,", packTask, 2, 2);
        pin("PIN-PACK-ACTION", "Action.PACK, null, true)", packTask, 1, 1);
        pin("PIN-PACK-ACTION", "Action.PACK, null, false)", packTask, 1, 1);
        pin("PIN-PACK-ACTION", "takeBellBagAbove(level, counterPos, inv)", packTask, 1, 1);
        pin("PIN-PACK-ACTION", "takeBellBagItemEntity(level, counterPos, inv)", packTask, 1, 1);
        pinOrder("PIN-FAIL-LEG", packTask,
                "if (placePackageAt(",
                "PlayerOrderPayment.reportDeliveryFailure(",
                "Block.popResource(level, maid.blockPosition(), bag)");
        // F-9259 ②线（真机清偿批）：DELIVER_STATION 塞站腿同守恒形态第三 pop 点——计数随码 (2,2)→(3,3)
        pin("PIN-FAIL-LEG", "Block.popResource(level, maid.blockPosition(), bag)", packTask, 3, 3);
        pin("PIN-FAIL-LEG", "PlayerOrderPayment.reportDeliveryFailure(", packTask, 1, 1);
        pinLine("PIN-FAIL-LEG", "LOGGER.warn(\"[mrb] 铃单包裹落点失败（送达失败半退+袋落女仆脚下）：orderId={} target={}\",", packTask);
        pin("PIN-POS-USABLE", "dp.contains(\"x\", CompoundTag.TAG_INT)", packTask, 1, 1);
        pin("PIN-POS-USABLE", "dp.contains(\"z\", CompoundTag.TAG_INT)", packTask, 1, 1);
        // F-8275：调用点锚——删接线第三 conjunct（deliveryPosUsable 调用）即红
        // F-9259 ②线（真机清偿批）：isDeliveryBag 塞站判定第二消费点——计数随码 (1,1)→(2,2)
        pin("PIN-POS-USABLE", "deliveryPosUsable(nbt.getCompound(\"delivery_pos\"))", packTask, 2, 2);
        pin("PIN-TYPE-GATE", "instanceof TakeoutBagItem", packTask, 1, 1);
        // F-9259 识别面扩（真机清偿批）：isTakeableBag 单源组合第二消费点——计数随码 (1,1)→(2,2)
        pin("PIN-TYPE-GATE", "isBellBag(level, stack)", packTask, 2, 2);
        pinLine("PIN-FAIL-OBS", "LOGGER.warn(\"[mrb] 铃单打包实打失败（纸原样留下下拍重试）：status={} orderId={} counter={}\",", packTask);
        pin("PIN-FAIL-OBS", "waiter-pack-inv-full", packTask, 2, 2);
        pinLine("PIN-FAIL-OBS", "LOGGER.warn(\"[mrb] 背包满——台上方袋留原位下拍重试：counter={}\", counterPos.toShortString());", packTask);
        pinLine("PIN-FAIL-OBS", "LOGGER.warn(\"[mrb] 背包满——落地袋残量留实体下拍重试：counter={}\", counterPos.toShortString());", packTask);

        // ---- 判断书-R1 T7/[6] 新钉族 PIN-DELIVERY-FACE（F-9259 新交付面骨架+观测面；锚现值
        //      =修后码面实取；T3/[3][4] 随批钉一并落）----
        pin("PIN-DELIVERY-FACE", "isDeliveryPaperNbt(", packTask, 3, 3);
        pin("PIN-DELIVERY-FACE", "Leg.DELIVER_STATION", packTask, 3, 3);
        pin("PIN-DELIVERY-FACE", "JiuhuStationBlockEntity.findNearbyStation(level,", packTask, 2, 2);
        pin("PIN-DELIVERY-FACE", "addDeliveryBag(", packTask, 1, 1);
        pin("PIN-DELIVERY-FACE", "isDeliveryBagItem(", packTask, 4, 4);
        pinRegion("PIN-DELIVERY-FACE", packTask,
                "private boolean probe(ServerLevel level, EntityMaid maid)", "// 腿 2：本店操作台",
                "findDeliveryBagSlot(level, inv)", 1);
        pin("PIN-DELIVERY-FACE", "getEntitiesOfClass(ItemEntity.class", packTask, 2, 2);
        pin("PIN-DELIVERY-FACE", "if (deliveryFace && isDeliveryBag(stack)) {", packTask, 1, 1);
        pinLine("PIN-DELIVERY-FACE", "LOGGER.warn(\"[mrb] 失效外卖袋清出女仆背包（delivery_pos 缺/坏——塞站腿永不承接，世界掉落可捡回）：orderId={} dim={}\", id, dim);", packTask);
        // R1-fix T4/T5 新锚（判断书-R1-fix §三-T4 §5/T5 §5；R25 逐钉自问：helper 闸退化裸
        // getBoolean→TAG_BYTE 锚红/判据复制回第三消费点→deliveryFlagOn 计数 3→4 红/半径改
        // 字面 24→定义行失红+编译红双保险）
        pin("PIN-DELIVERY-FACE", "contains(\"Delivery\", CompoundTag.TAG_BYTE)", packTask, 1, 1);
        pin("PIN-DELIVERY-FACE", "deliveryFlagOn(", packTask, 3, 3);
        pinLine("PIN-DELIVERY-FACE", "private static final int STATION_SCAN_RADIUS = OtcFaces.WAITER_ZONE_RADIUS;", packTask);

        // ---- 判断书-R1 T9/[9] 随批可选钉（落台优先序——序交换回退即红，R25①变体）----
        String greetTask = read(src, "com/icewolf/maidrestaurant/business/adapter/behavior/WaiterGreetTask.java");
        pinOrder("PIN-GREET-PAPER-FIRST", greetTask,
                "canPlaceCarriedPaper(level, maid, machine)", "findCustomer(level, maid, machine)");

        // ---- 真机debug修复批 R1-fix 六钉（T-D3/T-D4/T-D5——2026-12-03；锚现值=修后码面
        //      实取，「以实取订正窗口」条款；钉清单与变异账面见类注六钉段，F-9239 三方一致）----
        String washTask = read(src, "com/icewolf/maidrestaurant/business/adapter/behavior/WaiterWashTask.java");
        String serveTask = read(src, "com/icewolf/maidrestaurant/business/adapter/behavior/WaiterServeTask.java");
        String greetBridge = read(src, "com/icewolf/maidrestaurant/business/adapter/compat/otc/GreetBridge.java");

        // 钉SERVE-UNBLOCK（T-D3/[1]）：removeBlock 行+序锚（清栈先于拆块）——M-D3 删行=计数红
        pin("钉SERVE-UNBLOCK", "level.removeBlock(target.above(), false);", serveTask, 1, 1);
        pinOrder("钉SERVE-UNBLOCK", serveTask,
                "plateBe.setPlateStack(ItemStack.EMPTY);",
                "level.removeBlock(target.above(), false);");

        // 钉SERVE-PLATE-GONE-REACH（R2-fix [5]）：serve-plate-gone 键的 warnThrottled 调用
        // 形恰 2（旧「块在栈空」臂+新「台在盘位空」臂；窄锚防 javadoc/类注同串毒化——
        // M-D5b 红拍同款教训，裸串含文书行=5 处不可用；删新分支=1 红〔M-E5〕）+新文案
        // 本体「背包满未取——盘留台」恰 1（回退旧「掉落脚边」文案=0 红〔M-E5〕）
        pin("钉SERVE-PLATE-GONE-REACH", "warnThrottled(level, maid, \"serve-plate-gone\",", serveTask, 2, 2);
        pin("钉SERVE-PLATE-GONE-REACH", "背包满未取——盘留台", serveTask, 1, 1);

        // 钉WASH-DWELL（T-D4/[5]+R2-fix [4] 腿2 改形）：腿1=canStillUse 到点投料当拍行；
        // 腿2=pinRegion 贴机臂区段计数=1（begin=:155 首〔stop/canStillUse/tick 同族文本
        // 均否定形/变体不含该 begin 串——实取〕、end=:162 else 首，区段恰含接力调用 ×1）
        // ——原注释串锚「删行为留串仍绿」缺口闭合，真调用腿取代注释腿（删 ：159-160 调用
        // 留注释=区段内 0≠1 红〔M-D4b 改靶，账面注记 R2-fix〕）
        pin("钉WASH-DWELL", "insertDirtyInto(level, maid, dw, ext, target, gameTime); // T-D4 腿② 投料当拍", washTask, 1, 1);
        pinRegion("钉WASH-DWELL", washTask,
                "if (isCloseEnough(maid, target)) {",
                "} else {",
                "MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,", 1);
        // 钉WASH-DURATION（R2-fix [2]）：duration 派生式整行锚（等待超时 WARN 可达性守卫
        // ——回退 maxInterval, 1200=整行失配红〔M-W1〕；pinLine trim 整行等值口径）
        pinLine("钉WASH-DURATION", "maxInterval, (int) (DISHWASH_WAIT_TIMEOUT_TICKS + DISHWASH_MOVE_TIMEOUT_TICKS + 100L));", washTask);

        // 钉WASH-STOP-NARROW（T-D4）：stop 区段负向断言（体内无 insertDirtyInto）+终结两相
        // 行锚——M-D4a 投料移回 stop=负向断言红
        pinRegion("钉WASH-STOP-NARROW", washTask,
                "protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {",
                "maid.setDeltaMovement(Vec3.ZERO);",
                "insertDirtyInto(", 0);
        pinRegion("钉WASH-STOP-NARROW", washTask,
                "protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {",
                "maid.setDeltaMovement(Vec3.ZERO);",
                "takeAndReport(level, maid, target);", 1);
        pinRegion("钉WASH-STOP-NARROW", washTask,
                "protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {",
                "maid.setDeltaMovement(Vec3.ZERO);",
                "WaiterRestockTask.putCleanPlateToShelf(level, maid, target, UID, \"洗碗放盘\");", 1);

        // 钉CLAIM-AGE（T-D5/[6]）：总龄上限常量行+总龄判据行+第四段字面——M-D5a 删总龄判=判据行红
        pin("钉CLAIM-AGE", "public static final long CLAIM_MAX_TOTAL_AGE_TICKS = 3 * CLAIM_TTL_TICKS;", greetBridge, 1, 1);
        pin("钉CLAIM-AGE", "now - info.firstClaimAt() <= CLAIM_MAX_TOTAL_AGE_TICKS", greetBridge, 1, 1);
        pin("钉CLAIM-AGE", "+ \":\" + firstClaimAt);", greetBridge, 1, 1);

        // 钉CLAIM-GATE（T-D5）：check 序锚（闸判行在 findCustomer 调用行前）——M-D5b 序交换=红；
        // 闸锚=闸调用行完整实参形（类注 javadoc 提及 SCHED_AUTO_ACCEPT 字样不参与锚——首现序
        // 被类注毒化假绿的缺陷经 M-D5b 红拍实证后收窄锚面）
        pinOrder("钉CLAIM-GATE", greetTask,
                "machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)",
                "findCustomer(level, maid, machine)");

        // 钉CLAIM-RELEASE（T-D5）：releaseClaim 定义行+stop 调用行双锚——M-D5c 删 stop 调用=红
        pin("钉CLAIM-RELEASE", "public static void releaseClaim(LivingEntity customer, UUID maidUuid) {", greetBridge, 1, 1);
        pin("钉CLAIM-RELEASE", "GreetBridge.releaseClaim(customer, maid.getUUID());", greetTask, 1, 1);

        // 钉CLAIM-TAKEOVER-SOURCE（R2-fix [3]）：谓词调用形恰 1（claimCustomer 进口单源
        // 复用——谓词定义行含形参类型不匹配此调用形态，计数即复用点）+旧内联复制判据
        // 禁形（R18 负向量具）——M-E3 恢复复制行=双腿红
        pin("钉CLAIM-TAKEOVER-SOURCE", "claimedByOtherMaid(customer, maidUuid, now)", greetBridge, 1, 1);
        pinAbsent("钉CLAIM-TAKEOVER-SOURCE", greetBridge, "takeoverLive |=");

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp6 GREEN（WP6 送包裹腿钉面全过）");
            return;
        }
        System.out.println("SelfCheckV5Wp6 FAIL：" + VIOLATIONS.size() + " 项违规");
        for (String v : VIOLATIONS) {
            System.out.println("  " + v);
        }
        System.exit(1);
    }

    /** 计数窗钉：锚在 [min,max] 次出现内=GREEN（区分力=计数窗，禁恒绿恒红）。 */
    private static void pin(String name, String anchor, String body, int min, int max) {
        int count = countOccurrences(body, anchor);
        if (count < min || count > max) {
            VIOLATIONS.add(name + "：锚「" + anchor + "」出现 " + count + " 次（期望 "
                    + (min == max ? min : min + "~" + (max == Integer.MAX_VALUE ? "*" : max)) + "）");
        } else {
            System.out.println("  " + name + " GREEN：锚「" + anchor + "」×" + count);
        }
    }

    /** 禁形钉：锚出现即红（R18 键面禁复制类）。 */
    private static void pinAbsent(String name, String body, String anchor) {
        int count = countOccurrences(body, anchor);
        if (count != 0) {
            VIOLATIONS.add(name + "：禁形锚「" + anchor + "」出现 " + count + " 次（期望 0——键面禁复制）");
        } else {
            System.out.println("  " + name + " GREEN：禁形锚「" + anchor + "」×0");
        }
    }

    /** 整行等值钉（Wp2 钉P3 hasExactLine 移植）：trim 后逐行精确等值——注释化/文案漂移即红（R25②）。 */
    private static void pinLine(String name, String anchorLine, String body) {
        for (String line : body.split("\\r?\\n", -1)) {
            if (line.trim().equals(anchorLine)) {
                System.out.println("  " + name + " GREEN：整行锚「" + anchorLine + "」在位");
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
        System.out.println("  " + name + " GREEN：序锚 " + anchors.length + " 枚首现递增在位");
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
        } else {
            System.out.println("  " + name + " GREEN：区段「" + begin + "」→「" + end + "」内锚「" + anchor + "」×" + count);
        }
    }

    private static int countOccurrences(String body, String anchor) {
        int count = 0;
        int idx = 0;
        while ((idx = body.indexOf(anchor, idx)) >= 0) {
            count++;
            idx += anchor.length();
        }
        return count;
    }

    private static String read(Path src, String relative) throws IOException {
        Path file = src.resolve(relative);
        if (!Files.isRegularFile(file)) {
            VIOLATIONS.add("源文件缺失：" + relative);
            return "";
        }
        return Files.readString(file);
    }
}
