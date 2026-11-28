package com.icewolf.maidrestaurant.business.adapter.network;

/**
 * 网络协议（wire）实现串版本号——WP5 落位（V4.1 WireVersion 直迁，实现串原值 "12"）。
 *
 * <p>实现串 {@value #IMPLEMENTATION}：V4.1 全量重做沿用 "12"（v1 线 WP5 收款包首升 "11"、
 * WP6 升 "12" 口径累积，V4.1 决策 15）；V5 首个 fork 网络载荷（收款栏三载荷——
 * {@link CollectNetwork} 注册面）以本常量为握手版本。载荷结构或 wire 语义变更须同批
 * 升版（混版握手契约——现役串与消费点绑定）。</p>
 */
public final class WireVersion {

    private WireVersion() {
    }

    /** wire 实现串（版本号，消费点=CollectNetwork 载荷注册握手）。 */
    public static final String IMPLEMENTATION = "12";
}
