package com.icewolf.maidrestaurant.business.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 选纸打分（WP3'；姊妹篇行为清单「取单入台」：按 orderScore 选纸——价格/饱和度
 * prestige/saturation，配送单乘 deliveryFeeFactor，参数进全局 toml）。
 *
 * <p>公式：{@code score = prestige × deliveryFactor(配送单) ÷ max(saturation, 1)}——
 * 性价比导向（币值高且饱腹成本低者优先）；saturation&lt;=0 时以 1 代（营养数据缺失的
 * 退化保序——MenuFoodCompatApi 对合法菜单菜恒返回正 nutrition，仅坏数据走该分支，
 * 非吞错：返回值照常参与排序，退化不改变其余菜相对序）。配送加权因子由适配层从
 * GlobalConfig 按次读入传入（禁缓存——GlobalConfig 消费纪律）。</p>
 */
public final class OrderScore {

    private OrderScore() {
    }

    /** 打分（高=优先取）：prestige&lt;=0 按 0 计（无效币值数据不参与排序）。 */
    public static double score(int prestige, int saturation, boolean delivery, double deliveryFeeFactor) {
        int base = Math.max(prestige, 0);
        double weighted = delivery ? base * deliveryFeeFactor : base;
        return weighted / Math.max(saturation, 1);
    }

    /**
     * 纯逻辑自检（对拍钉，SelfCheckV5Wp6（Gradle selfCheckV5Wp6 任务）消费；无
     * ServerStarted 实跑项——纯函数打分件，公式漂移由构建门承载；判据十项第 10 项
     * ——每钉可变异失败）：
     * 配送加权/除零退化（saturation=0 保序不炸）/币值主导序/饱和度分母序/负币值归零。
     */
    public static List<String> selfCheck() {
        List<String> violations = new ArrayList<>();
        // 配送加权：同币值同饱和，配送单（factor>1）分高
        if (score(100, 10, true, 1.5) <= score(100, 10, false, 1.5)) {
            violations.add("score:配送加权未生效（factor>1 应加分）");
        }
        // factor=1 时配送无偏好
        if (score(100, 10, true, 1.0) != score(100, 10, false, 1.0)) {
            violations.add("score:factor=1 配送单仍被加权（应无偏好）");
        }
        // 除零退化：saturation=0 与 saturation=1 同分（退化保序）
        if (score(50, 0, false, 1.0) != score(50, 1, false, 1.0)) {
            violations.add("score:除零退化口径漂移（saturation<=0 应以 1 代）");
        }
        // 币值主导：同饱和高价优先
        if (score(200, 10, false, 1.0) <= score(100, 10, false, 1.0)) {
            violations.add("score:币值主导序失守（高价应优先）");
        }
        // 饱和度分母：同币值低饱和（高性价比）优先
        if (score(100, 20, false, 1.0) >= score(100, 5, false, 1.0)) {
            violations.add("score:性价比分母序失守（低饱和应优先）");
        }
        // 负币值归零
        if (score(-5, 10, false, 1.0) != 0.0) {
            violations.add("score:负币值未归零");
        }
        return violations;
    }
}
