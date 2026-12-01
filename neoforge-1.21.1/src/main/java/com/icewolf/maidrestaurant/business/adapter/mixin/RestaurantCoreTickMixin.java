package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.HeartbeatAuditor;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerReconciler;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RestaurantCore 心跳注入（结构树 v3「新增注入面 RestaurantCoreTick——核心心跳四职=
 * 配对+心跳对账 100t[查配对纸对应 OTC 订单存在性/EXPIRED 标记]+600t 校对+圈末巡检」：
 * 四职=本钩单点——配对职 WP2 落地、心跳对账职 WP4' 接线 HeartbeatAuditor.onCoreTick、
 * 600t 校对职 WP3 接线 LedgerReconciler.onCoreTick、圈末巡检职=圈末接缝随 WP4 接入
 * 本钩——禁止另开 tick 钩，防多 mixin 同宿主双门相位漂移）。
 * 形态=v5-bridge-neo 旧分支 WP2（9b71981，wiki ★WP2 已验形态）重落位。
 *
 * <p>宿主=前置 {@code RestaurantCoreBlockEntity#serverTick()V}（0.5.2 反编译 :44-62，
 * public void serverTick()——方法名即作者原命名，非 vanilla 类无映射歧义；tick 驱动=
 * RestaurantCoreBlock getTicker 前置自装配）。HEAD @Inject + 自带 %20 门（gameTime+phase
 * 与宿主同相位——{@code phase} 宿主私有 final（0.5.2 反编译 :37 private final int，
 * 构造期 floorMod(pos.hashCode,240)），@Shadow @Final 精确锚定，apply 期字段缺失=大声
 * 失败）：配对检查对无主核心也生效（宿主原卫哨 restaurant!=null 在 %20 门内，注入态在
 * 门内卫哨外——旧分支 WP2 实证语义，清名后机器仍在位即正确失配迁移）。required=true
 * （R5 分级：配对=全桥总开关核心面，apply 失败必须大声失败而非静默降级成永无营业模式）。</p>
 *
 * <p>otc_paired 载体=核心 BE {@code getPersistentData()} NBT（NeoForge 21.1.251 patched
 * BlockEntity javap 实证 public CompoundTag getPersistentData()；随持久化链自动往返，
 * getBoolean 缺省 false=旧存档自愈）——键单源={@link OtcPairing#TAG_OTC_PAIRED}（R18，
 * 钉P4 守单源）。迁移翻新（false→true/true→false）才 setChanged 标脏+持久化，稳态 tick
 * 零写放大。level/worldPosition 走 vanilla public getter（mixin 类不继承目标，protected
 * 字段不可直引——getLevel/getBlockPos=NeoForge 21.1.251 joined jar javap 实证）。纯
 * sponge @Inject/HEAD/CallbackInfo，零 MixinExtras（R4：版本敏感注入面不触发）。R7：
 * 本包=mixin 配置声明包整包禁区，禁留非 mixin 类。钉面=SelfCheckV5Wp2 钉P3（注册面四件
 * +本类三把门行：%20 门/evaluate 接线/NBT 直写）。</p>
 */
@Mixin(RestaurantCoreBlockEntity.class)
public abstract class RestaurantCoreTickMixin {

    @Shadow
    @Final
    private int phase;

    @Inject(method = "serverTick()V", at = @At("HEAD"))
    private void mrb$pairingTick(CallbackInfo ci) {
        RestaurantCoreBlockEntity self = (RestaurantCoreBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level instanceof ServerLevel serverLevel) {
            long time = serverLevel.getGameTime() + this.phase;
            if (time % 20L == 0L) {
                boolean previous = self.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED);
                boolean paired = OtcPairing.evaluate(serverLevel, self.getBlockPos(),
                        self.getRestaurant(), previous);
                if (paired != previous) {
                    self.getPersistentData().putBoolean(OtcPairing.TAG_OTC_PAIRED, paired);
                    self.setChanged();
                }
            }
            // WP3 校对职（四职之三，同一注入点——禁另开 tick 钩）：读持久化配对态（配对职
            // 每 20t 翻新），600t 分帧自节流（30t 相位×20 拍）；圈末巡检职接缝=圈末点（WP4）
            LedgerReconciler.onCoreTick(serverLevel, self, self.getBlockPos(),
                    self.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED));
            // WP4' 心跳对账职（四职之二，同一注入点——禁另开 tick 钩；§1 ⑭）：100t 周期
            // （相位错峰 time 同源）对每张在册配对纸查对应 OTC 订单存在性/EXPIRED 标记，
            // 终态失败=撤配对纸+cancel 在途（退款归托管台账到期扫描主锚——WP4p-fix T1）+过期纸处置腿；
            // 半途边缘不触发失败=前置原生重试自愈（机制 7）；护栏与职间隔离自含（entryGuard 在 Auditor 内）
            HeartbeatAuditor.onCoreTick(serverLevel, self, time);
        }
    }
}
