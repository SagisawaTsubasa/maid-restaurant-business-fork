package com.icewolf.maidrestaurant.business.domain;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * 配对纸账房端口（WP4；处置账 #3 账房端口表「缺口算式 gap(纸面,已满足,在途)」落位）——
 * domain 对 adapter 只暴露纯函数，配对纸处理器（adapter.compat.otc.ForkOrderProcessor）
 * 与圈末巡检只做「读世界状态→调端口→写回/入池」，禁自带业务 if。
 *
 * <p>缺口陷阱钉（机制 2 wiki 0.5.4）：履约单缺口分母=「已满足」，禁容器存量口径防
 * 「顾客吃一份再做一份」循环——口径选择（执行位台内槽/冰箱存量）归调用方，本端口只做
 * 算式。headless 可钉（零 MC 类型）。</p>
 */
public final class OrderPaperPort {

    private OrderPaperPort() {
    }

    /**
     * 缺口算式（账房端口表 gap 单点实现）：逐菜 max 判正的 {@code 需求 − 已满足 − 在途}，
     * ≤0 的菜不出现在结果里（RestockOrderProcessor :72-74 deficit 同式——无下限钳制，
     * 超满足/超在途即本菜无缺口）。LinkedHashMap 保序=请求入池序确定。
     */
    public static Map<String, Integer> gap(Map<String, Integer> demand,
                                           ToIntFunction<String> satisfied,
                                           Map<String, Integer> inflight) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : demand.entrySet()) {
            int d = e.getValue();
            if (d <= 0) {
                continue;
            }
            int g = d - satisfied.applyAsInt(e.getKey()) - inflight.getOrDefault(e.getKey(), 0);
            if (g > 0) {
                out.put(e.getKey(), g);
            }
        }
        return out;
    }

    /**
     * 垫底让位判据（机制 2 预制垫底硬保证单点实现）：预制纸在本店存在未清 OTC 配对纸时
     * 本轮让位（process 返回 false 不产请求，纸常驻等下轮）。「OTC 配对纸」识别=
     * 带 OTC 执行位捕获坐标的配对纸（预制纸无）——识别面归调用方，本端口只做判据。
     */
    public static boolean precookYields(boolean isPrecookPaper, boolean shopHasUnresolvedOtcPaper) {
        return isPrecookPaper && shopHasUnresolvedOtcPaper;
    }

    /**
     * 幂等键→烹饪请求 source UUID（确定性派生单点）：合法 UUID 串直解析（预制纸自生成
     * UUID 键），否则 nameUUIDFromBytes 派生（OTC orderId=「dd%06d」串，OtcRuntimeIdState
     * :35-40 实证非 UUID）——同键恒同 UUID 是 process 重入 inflight 匹配的前提。
     */
    public static UUID requestSource(String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            throw new IllegalArgumentException("orderId 不能为空（配对纸幂等键单源）");
        }
        try {
            return UUID.fromString(orderId);
        } catch (IllegalArgumentException notUuid) {
            return UUID.nameUUIDFromBytes(orderId.getBytes(StandardCharsets.UTF_8));
        }
    }
}
