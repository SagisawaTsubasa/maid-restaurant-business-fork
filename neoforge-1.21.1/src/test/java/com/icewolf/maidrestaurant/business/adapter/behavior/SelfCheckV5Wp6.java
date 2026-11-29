package com.icewolf.maidrestaurant.business.adapter.behavior;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * WP6 送包裹腿钉面（plain main 零框架依赖，build.gradle selfCheckV5Wp6 挂 check）。
 * 钉清单：
 * <ul>
 * <li>PIN-SETTLE（主题一守卫钉）：拆包确认→settle 终态化接线在位（tryUnpackBellPackage 内
 *     escrow.settle(orderId) 唯一生产调用面——R3-fix T2 落位回归守卫）；</li>
 * <li>PIN-MOUNT-JSON：TaskWaiterMixin 在 mixins.json common 节在册（缺=注入面整体不 apply）；</li>
 * <li>PIN-MOUNT-TASK：createBrainTasks RETURN 臂追加 WaiterPackTask 的挂载行在位；</li>
 * <li>PIN-ID-SOURCE：WaiterPackTask 识别单源——isActivePackage 判定面 ≥3 消费点
 *     （counterLegCandidate/actPackTake/isBellBag）+R18 键面禁复制（entryInDim/machineDim
 *     .equals 零出现）；</li>
 * <li>PIN-FAIL-LEG：送达失败腿接线在位（placePackageAt false 臂=reportDeliveryFailure+
 *     popResource 守恒双腿）；</li>
 * <li>PIN-SEAM：resolvePairedMachine public seam 在位（WaiterPackTask 消费前提）。</li>
 * </ul>
 * 文本锚钉=既定形态（EntityMaid headless 不可构造=行为钉不可行，WP5 T7 同判先例）；
 * 红绿自检=R23 副本制（变异改临时副本重跑本钉，源树零接触）。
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
        String json = Files.readString(mixinsJson);

        pin("PIN-SETTLE", "escrow.settle(orderId)", redirect, 1, 1);
        pin("PIN-MOUNT-JSON", "TaskWaiterMixin", json, 1, 1);
        pin("PIN-MOUNT-TASK", "tasks.add(Pair.of(MRB$PACK_TASK_PRIORITY, new WaiterPackTask()))", mountMixin, 1, 1);
        pin("PIN-ID-SOURCE", "isActivePackage(", packTask, 3, Integer.MAX_VALUE);
        pinAbsent("PIN-ID-SOURCE", packTask, "entryInDim");
        pinAbsent("PIN-ID-SOURCE", packTask, "machineDim.equals");
        pin("PIN-FAIL-LEG", "PlayerOrderPayment.reportDeliveryFailure(", packTask, 1, 1);
        pin("PIN-FAIL-LEG", "Block.popResource(level, maid.blockPosition(), bag)", packTask, 1, 1);
        pin("PIN-SEAM", "public static MachineResolution resolvePairedMachine", redirect, 1, 1);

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
