package com.icewolf.maidrestaurant.business.adapter.network;

/**
 * 网络协议（wire）实现串版本号（V4.1 6b26e71 直迁零改——纯常量类，F-8170 wire 契约层）：
 * 实现串 {@value #IMPLEMENTATION}。V5-WP5 SimpleChannel 以本常量为握手版本串
 * （NetworkRegistry.newSimpleChannel 版本面——客户端/服务端谓词恒等匹配，混版即拒连）。
 * 载荷结构或 wire 语义变更须同批升版。
 */
public final class WireVersion {

    private WireVersion() {
    }

    /** wire 实现串（消费点=CollectNetwork 通道版本谓词三处）。 */
    public static final String IMPLEMENTATION = "12";
}
