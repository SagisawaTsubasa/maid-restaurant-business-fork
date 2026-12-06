package com.icewolf.maidrestaurant.business.adapter.network;

/**
 * 网络协议（wire）实现串版本号——WP5 落位（V4.1 WireVersion 直迁，V4.1 实现串 "12"）。
 *
 * <p>实现串 {@value #IMPLEMENTATION}（V5 首个 fork 网络载荷=收款栏三载荷，{@link
 * CollectNetwork} 注册面以本常量为握手版本）。机制约束：载荷结构或 wire 语义变更必须
 * 同批升版，否则混版握手会拒绝连接（现役串与消费点绑定）。沿革：V4.1 全量重做沿用
 * "12"（v1 线 WP5 收款包首升 "11"、WP6 升 "12" 口径累积，V4.1 决策 15）；R1-fix I1/
 * F-8236：S2C 加 messageKey+messageArg 两字段=契约变化，"12"→"13"。</p>
 */
public final class WireVersion {

    private WireVersion() {
    }

    /** wire 实现串（版本号，消费点=CollectNetwork 载荷注册握手）。 */
    public static final String IMPLEMENTATION = "13";
}
