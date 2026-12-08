/**
 * V5 方块面（wiki 0.5.2 结构树 adapter/block 节点）：速递站+BE（外卖发货口）、排班表+BE
 * （开关组载体·绑打单机沿 0.3 机制）、挂单夹（纸暂存点·captureAtClip 捕获路③）——
 * V4.1 冻结树 forge-1.20.1 模块直迁换形（包位 business.block(+block.entity)→本包合并；
 * GUI/menu 面=呈现批缓建裁除，公示栏=缓建不建〔⑯定案〕）。
 *
 * <p>依赖规矩（wiki 0.5.2 三条）：本包=跑腿层 adapter，可碰 vanilla/OTC 类；账房 domain
 * 禁 import 本包；mixin 不落本包。BE 直迁换形差异逐件见各类 javadoc「V5 换形注记」。</p>
 */
package com.icewolf.maidrestaurant.business.adapter.block;
