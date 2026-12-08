package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 通用 BlockEntity.setChanged 钩子（账本三入口之入口 1——WP4 生产端钩激活；V4.1
 * BlockEntitySetChangedMixin@6b26e71 先例形态=HEAD @Inject 直迁重挂；0.3 同名先例 F-505）。
 *
 * <p>宿主=vanilla BlockEntity#setChanged()V（描述符显式带——类内另有静态 3 参重载
 * setChanged(Level,BlockPos,BlockState)，裸名匹配会歧义；mapped official 47.4.10 javap
 * 实证双成员并存）。目标 vanilla 稳定面；副作用面早退在路由器（null level/客户端/非 OTC
 * 业务方块），钩体零开销一跳——WP4 消费面=OTC 业务方块 kinds 快照（OtcStorage 分类面）
 * +操作台纸捕获路②（机制 2），通用容器路径 V5 无店归属判定源（zone【施工定】未落）不入账
 * （WP3 死码禁令注记延续）。R7：本包=mixin 配置声明包整包禁区，禁留非 mixin 类。</p>
 *
 * <p>WP4 vanilla 锚点=本类与 SlotItemHandlerGuardMixin 两只——refmap 已接（WP2 build.gradle
 * shortcut 到期兑现：mixins.json refmap 键+手写资源 maid_restaurant_business.refmap.json，
 * 本类锚 {@code setChanged()V→m_6596_}=build/createMcpToSrg/output.tsrg 官方映射实证；
 * 生产 SRG 面别名经 refmap 解析，dev official 面按注记原名命中）。required 配置级=true
 * （账本事件入口 1=发现面主通道，apply 失败必须大声失败）。</p>
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntitySetChangedMixin {

    @Inject(method = "setChanged()V", at = @At("HEAD"))
    private void mrb$onSetChanged(CallbackInfo ci) {
        LedgerEventRouter.onBlockEntityChanged((BlockEntity) (Object) this);
    }
}
