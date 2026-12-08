package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.HeartbeatAuditor;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerReconciler;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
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
 * 形态=Neo 线 WP2（c56b2c0，wiki ★WP2 已验形态）R10 对拍回植。
 *
 * <p>钩级异常隔离（R2-fix T1，审查[1] 防御纵深重裁 P3 修；R2-fixb 主题一随批扩裹）：
 * 钩体（instanceof 门内）执行体整体 try/catch (Throwable)——第三方 API 调用面（OTC
 * snapshotStats/名字解析链/evaluate 实参求值）与 WP3 两职执行体全在包裹内，失败=
 * OtcPairing.logCrashThrottled 节流 ERROR+配对状态保持前值（fail-soft：本钩只在迁移
 * 翻新时写状态，catch 后不写=TAG 不动无副本态），崩服面=前置宿主自身（vanilla 无逐
 * BE 隔离）。instanceof 门留包裹外（纯 vanilla 类型判定非第三方面；serverLevel 变量
 * 作用域要求包裹起点在门体内）。R10 对拍差异登记：本钩级隔离为 Forge 先行（Neo 线同钩
 * 零隔离，R2-fix 批实读），待 Neo 线对应轮清偿回流。</p>
 *
 * <p>宿主=前置 {@code RestaurantCoreBlockEntity#serverTick()V}（0.5.2 Forge jar javap
 * 实证 public void serverTick()——模组自有成员生产保原名，非 vanilla 类无映射歧义〔D3：
 * 同 jar vanilla 覆写已 SRG m_5995_ 等对照实证〕；tick 驱动=RestaurantCoreBlock
 * getTicker 前置自装配〔可行性论证 §2.1 m_142354_ 锚在〕）。HEAD @Inject + 自带 %20 门
 * （gameTime+phase 与宿主同相位——{@code phase} 宿主私有 final（Forge jar javap
 * private final int 实证；语义=构造期 floorMod(pos.hashCode,240)，Neo 反编译 :37/:41
 * 对照），@Shadow @Final 精确锚定，apply 期字段缺失=大声失败）：配对检查对无主核心也
 * 生效（宿主原卫哨 restaurant!=null 在 %20 门内，注入态在门内卫哨外——Neo 线 WP2 实证
 * 语义，清名后机器仍在位即正确失配迁移）。required=true（R5 分级：配对=全桥总开关核心
 * 面，apply 失败必须大声失败而非静默降级成永无营业模式）。</p>
 *
 * <p>otc_paired 载体=核心 BE {@code getPersistentData()} NBT（mapped official 47.4.10
 * javap 实证 public CompoundTag getPersistentData()=Forge patch dev/生产同名——Forge 添
 * 成员不入 SRG 映射；随持久化链自动往返，getBoolean 缺省 false=旧存档自愈）——键单源=
 * {@link OtcPairing#TAG_OTC_PAIRED}+锁机位 {@link OtcPairing#TAG_PAIRED_MACHINE}（WP9a
 * 双键，R18，钉P4 守单源）。迁移翻新（配对态或锁机位任一变）才 setChanged 标脏+持久化，
 * 稳态 tick 零写放大。配对拓扑=左右紧邻（WP9a，Neo 5cb2e03 回植）——evaluate 返回锁定
 * 机位，双键写面见钩体注。level/worldPosition 走 vanilla public
 * getter（mixin 类不继承目标，protected 字段不可直引——getLevel/getBlockPos mapped jar
 * javap 实证）。纯 sponge @Inject/HEAD/CallbackInfo，零 MixinExtras（R4：版本敏感注入面
 * 不触发）。本 WP 锚点全模组自有=零 refmap（D3 双态同名）；WP4/WP5 vanilla 成员锚须接
 * Mixin AP+refmap（build.gradle shortcut 注释在案）。R7：本包=mixin 配置声明包整包禁区，
 * 禁留非 mixin 类。钉面=SelfCheckV5Wp2 钉P3（注册面+本类三把门行归属臂）+SelfCheckV5Wp3
 * 钉Q4 组合钉（校对职调用行不受 20t 配对门约束——R2-fixb 主题一复合闸除根判别钉）。
 * dev runServer 已按 WP0 判定降级（TLM SRG 阻断早于本模组类加载）——生产 apply 实证归
 * 路线 B 生产服/真机清单（WP8，grep 日志须 -a 防 GBK 假阴性）。</p>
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
            try {
                long time = serverLevel.getGameTime() + this.phase;
                if (time % 20L == 0L) {
                    boolean previous = self.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED);
                    // WP9a 左右紧邻重绑定（Neo 5cb2e03 形态回植）：evaluate 返回本次锁定机位
                    // （null=未配对）；写面=双键（otc_paired 布尔+otc_paired_machine posLong，
                    // 迁移才 setChanged=稳态 tick 零写放大；旧档布尔无机位键=未配对面，配对职
                    // 两翼重扫自愈重锁）。护栏=钩级 try/catch（本钩既有 Forge 形态）经
                    // OtcPairing.logCrashThrottled 落日志——Neo T-C 职级 entryGuard 不互植
                    BlockPos lockedMachine = OtcPairing.evaluate(serverLevel, self, previous);
                    boolean paired = lockedMachine != null;
                    CompoundTag data = self.getPersistentData();
                    boolean changed = paired != previous;
                    if (paired != previous) {
                        self.getPersistentData().putBoolean(OtcPairing.TAG_OTC_PAIRED, paired);
                    }
                    if (paired) {
                        long lockLong = lockedMachine.asLong();
                        if (!data.contains(OtcPairing.TAG_PAIRED_MACHINE, CompoundTag.TAG_LONG)
                                || data.getLong(OtcPairing.TAG_PAIRED_MACHINE) != lockLong) {
                            data.putLong(OtcPairing.TAG_PAIRED_MACHINE, lockLong);
                            changed = true;
                        }
                    } else if (data.contains(OtcPairing.TAG_PAIRED_MACHINE, CompoundTag.TAG_LONG)) {
                        data.remove(OtcPairing.TAG_PAIRED_MACHINE);
                        changed = true;
                    }
                    if (changed) {
                        self.setChanged();
                    }
                }
                // WP3 校对职（四职之三，同一注入点——禁另开 tick 钩）：读持久化配对态（配对职
                // 每 20t 翻新评估）。20t 配对门外逐 tick 直调（R2-fixb 主题一复合闸除根：
                // 外闸相位不再约束校对职，CRT 前提消除），600t 节拍=Reconciler 30t 拍闸单独
                // 承担（20 拍×30t=600t）；圈末巡检职接缝=圈末点（WP4）
                LedgerReconciler.onCoreTick(serverLevel, self, self.getBlockPos(),
                        self.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED));
                // WP4' 心跳对账职（四职之二，同一注入点——禁另开 tick 钩；§1 ⑭）：100t 周期
                // （相位错峰 time 同源）对每张在册配对纸查对应 OTC 订单存在性/EXPIRED 标记，
                // 终态收尾=撤配对纸停产+cancel 在途+过期纸处置腿（退款权威=托管到期扫描，
                // F-9197 退款单源化）；半途边缘不触发失败=前置原生重试自愈（机制 7）；
                // 护栏与职间隔离自含（entryGuard 在 Auditor 内）
                HeartbeatAuditor.onCoreTick(serverLevel, self, time);
            } catch (Throwable t) {
                OtcPairing.logCrashThrottled(serverLevel.getGameTime(), self.getBlockPos(), t);
            }
        }
    }
}
