package com.icewolf.maidrestaurant.business.domain;

/**
 * 选纸打分（WP11 主题①接单回植随迁件；设计源=Forge 线 v5.0-forge @5578369 同名类直迁，
 * 修法单源=forge 实形态；姊妹篇行为清单「取单入台」：按 orderScore 选纸——价格/饱和度
 * prestige/saturation，配送单乘 deliveryFeeFactor，参数进全局 toml）。
 *
 * <p>公式：{@code score = prestige × deliveryFactor(配送单) ÷ max(saturation, 1)}——
 * 性价比导向（币值高且饱腹成本低者优先）；saturation&lt;=0 时以 1 代（营养数据缺失的
 * 退化保序——MenuFoodCompatApi 对合法菜单菜恒返回正 nutrition，仅坏数据走该分支，
 * 非吞错：返回值照常参与排序，退化不改变其余菜相对序）。配送加权因子由适配层从
 * GlobalConfig 按次读入传入（禁缓存——GlobalConfig 消费纪律）。</p>
 *
 * <p>裁形申报（Neo 回植，forge 形态差一腿）：forge 版 {@code selfCheck()} 纯逻辑自检方法
 * 裁除——Neo 线消费面 SelfCheckV5Wp6 不接线（禁新增守卫钉=rrvpf 钉制度全砍 2026-11-30
 * 拍板），无消费者的自检方法=死码禁令面；公式漂移防线=审查面+runServer/真机链（WP11
 * 验收门形态）。打分公式本体与 forge 逐字保形。</p>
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
}
