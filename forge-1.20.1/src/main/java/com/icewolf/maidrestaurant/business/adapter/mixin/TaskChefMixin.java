package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.behavior.ChefTakeOrderTask;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.behavior.DisposeOrderTask;
import com.mojang.datafixers.util.Pair;
import com.mastermarisa.maid_restaurant.maid.task.TaskChef;
import java.util.List;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 前置 TaskChef 脑行为注入（wiki 0.5.4 挂载已定=createBrainTasks mixin 注入·DS I-9
 * 「IExtraMaidBrain 只能挂 memory 挂不了行为」；WP6 主题 2）。
 *
 * <p>RETURN 追加（宿主返回每次新建的可变 ArrayList——0.5.2 Forge jar javap 实证
 * createBrainTasks 无重载无缓存，R1 验真 taskchef/taskwaiter javap 定谳=F-9138 销案
 * 留档；追加后 setReturnValue 显式化语义）。宿主=前置模组自有类非 vanilla——方法名生产
 * 环境保原名（D3 双态），零 refmap 键（neg 钉=SelfCheckV5Wp6 钉REFMAP-NEG 守空面）。
 * required=true（defaultRequire=1 全局已设；注入失败=大声失败，防静默降级成无 fork 线
 * 前置原样——营业模式总开关在配对侧已分域，本注入面失败必须显形）。优先级 5/速度 0.4F/
 * 判距 2.5 对齐前置四行为白拿形态（TaskChef.java:49-52 同参）。</p>
 */
@Mixin(TaskChef.class)
public abstract class TaskChefMixin {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("mrb/TaskChefMixin");
    private static final java.util.concurrent.atomic.AtomicBoolean FIRST_SHOT = new java.util.concurrent.atomic.AtomicBoolean(false);

    @Inject(method = "createBrainTasks", at = @At("RETURN"), cancellable = true)
    private void mrb$injectChefTakeOrder(EntityMaid maid,
            CallbackInfoReturnable<List<Pair<Integer, BehaviorControl<? super EntityMaid>>>> cir) {
        // 顾客差事排除（2026-12-07 顾客排除与备菜单回归合并批 甲——T5 同面直迁；
        // DisposeOrderTask 双族挂载双排，TaskWaiterMixin 同型段；漏一处=顾客仍跑过期纸处置。
        // 判据单源=OtcFaces.isOtcCustomer）：OTC TLM 兼容顾客=真 EntityMaid（外观与真女仆
        // 一致），追加段跳过=顾客 Brain 零 fork 差事（OTC 自有 AI 点单/吃/结算零触碰=
        // 禁碰项申报）；排除在挂载面=一次性（脑装配期）。gate 前置于首拍自证=自证日志只在
        // 真追加拍打（顾客首拍不置闩不虚报——F-9249 同向语义）。
        if (OtcFaces.isOtcCustomer(maid)) {
            return;
        }
        if (FIRST_SHOT.compareAndSet(false, true)) {
            LOGGER.info("[mrb][v] TaskChefMixin 注入体首拍自证（server mixin apply 真机可证面——WP10 日志清单）");
        }
        List<Pair<Integer, BehaviorControl<? super EntityMaid>>> tasks = cir.getReturnValue();
        tasks.add(Pair.of(5, new ChefTakeOrderTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new DisposeOrderTask(60, 0.4F, 2.5)));
        cir.setReturnValue(tasks);
    }
}
