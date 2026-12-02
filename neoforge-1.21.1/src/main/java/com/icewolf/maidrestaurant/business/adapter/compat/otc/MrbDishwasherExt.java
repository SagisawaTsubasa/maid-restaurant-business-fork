package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import net.neoforged.neoforge.items.IItemHandler;

/**
 * OTC 洗碗机 fork 口接口（WP12 主题②洗碗链——mixin interface 注入通道：
 * {@link com.icewolf.maidrestaurant.business.adapter.mixin.DishwasherBlockEntityMixin}
 * implements 本接口，运行时宿主实例即本接口实现，调用点=普通 instanceof/cast（
 * 「instanceof MrbDishwasherExt ext」），SpongePowered mixin 标准通道，宿主零感知零
 * 侵入；新增 @Unique 方法无接口则调用点编译期无签名可依——本接口与 mixin 成对申报）。
 *
 * <p>归属=compat.otc（移包申报：mixin 包=mixins.json package 声明整包禁直接引用
 * 〔runServer 实证 FML mixin 包规则——包内类被 fork 行为类 import/instanceof 即
 * 『cannot be referenced directly』异常〕，接口须在非 mixin 包供调用点引用；mixin
 * 类 implements 非包内接口不受限）。</p>
 *
 * <p>语义与偏差申报见 DishwasherBlockEntityMixin 类注（容量内取+剩余留机等）。
 * 接口方法名带 mrb$ 前缀=与 mixin @Unique 方法名一致（合入宿主后单签名）。</p>
 */
public interface MrbDishwasherExt {

    /**
     * 投料口：女仆背包脏盘投机（镜像宿主 insertDirtyPlates 的 IItemHandler 形态）。
     *
     * @return true=已投 N 盘进机（机进 DIRTY_IN 段）；false=机非 IDLE/背包无脏盘
     */
    boolean mrb$insertDirtyPlatesFrom(IItemHandler inv);

    /**
     * 取料口：机内净盘入女仆背包（镜像宿主 takeCleanPlates，偏差=容量内取剩余留机）。
     *
     * @return 实取净盘数（0=机非 CLEAR_READY/背包满）
     */
    int mrb$takeCleanPlatesTo(IItemHandler inv);
}
