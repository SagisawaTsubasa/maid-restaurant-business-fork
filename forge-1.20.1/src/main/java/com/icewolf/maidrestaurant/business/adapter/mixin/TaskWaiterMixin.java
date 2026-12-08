package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.behavior.DisposeOrderTask;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterCollectTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterDishwashTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterGreetTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterPackTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterPlateTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterRestockTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterServeTask;
import com.mojang.datafixers.util.Pair;
import com.mastermarisa.maid_restaurant.maid.task.TaskWaiter;
import java.util.List;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 前置 TaskWaiter 脑行为注入（wiki 0.5.4 挂载已定=createBrainTasks mixin 注入·DS I-9；
 * {@code createBrainTasks} 注入（DS I-9）；WP6 主题 2/3——已挂装盘+补货两任务；WP12 批并入接待/收盘/洗碗三任务（T1/T2/T3 落位，一次注入多任务形态）。打包任务=Neo 线 WaiterPackTask 独立件，本线打包面=OTC 原生链承载（WP11 腿②定谳形态不合并）——不入本注入口
 * 〔<b>T-F9259 翻案（真机清偿批 2026-12-03 用户拍板「forge 打包件回植（WP6 铃单线件——①线对齐）并入 T-F9259 腿」=规格语境变更授权）</b>：WaiterPackTask ①线铃单形态回植落位，本批入注入口；②线外卖塞站相位=R2-fix 主题 G 同日落位（Neo e6a9121 差值回植，DELIVER_STATION 腿+判据 NBT Delivery 单源——原「受阻转待零代码」断点兑现，注入口零新增挂载）〕。
 *
 * <p>形态与 TaskChefMixin 同构（RETURN 追加+模组自有宿主零 refmap+required；宿主返回面
 * 实证口径同=0.5.2 Forge jar javap createBrainTasks 每次新建可变 ArrayList，F-9138
 * 销案留档）；优先级 5/速度 0.4F/判距 2.5 对齐前置侍者白拿形态（TaskWaiter.java:44 同参）。
 * WP4'：追加 DisposeOrderTask（过期纸处置=厨师+侍者双族挂载，施工定⑭责任归属）。</p>
 */
@Mixin(TaskWaiter.class)
public abstract class TaskWaiterMixin {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("mrb/TaskWaiterMixin");
    private static final java.util.concurrent.atomic.AtomicBoolean FIRST_SHOT = new java.util.concurrent.atomic.AtomicBoolean(false);

    @Inject(method = "createBrainTasks", at = @At("RETURN"), cancellable = true)
    private void mrb$injectWaiterPlate(EntityMaid maid,
            CallbackInfoReturnable<List<Pair<Integer, BehaviorControl<? super EntityMaid>>>> cir) {
        // 顾客差事排除（2026-12-07 顾客排除与备菜单回归合并批 甲——T5 同面直迁，判据单源
        // =OtcFaces.isOtcCustomer；真机实证面=顾客跑送餐取盘/洗碗投脏盘/送餐交付+「无侍者
        // 执照」INFO 每分钟轮刷（DisposeOrderTask 无执照臂）——本闸排除在挂载面=一次性
        // （脑装配期），差事执行面零改动；OTC 顾客自身 AI（点单/吃/结算）零触碰=禁碰项
        // 申报。gate 前置于首拍自证=自证日志只在真追加拍打（顾客首拍不置闩不虚报——
        // F-9249 同向语义）。
        if (OtcFaces.isOtcCustomer(maid)) {
            return;
        }
        if (FIRST_SHOT.compareAndSet(false, true)) {
LOGGER.info("[mrb][v] TaskWaiterMixin 注入体首拍自证（server mixin apply 真机可证面——WP10 日志清单）：plate+restock+dispose+greet+pack+collect+dishwash+serve 差事已追加");
        }
        List<Pair<Integer, BehaviorControl<? super EntityMaid>>> tasks = cir.getReturnValue();
tasks.add(Pair.of(5, new WaiterPlateTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new WaiterRestockTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new DisposeOrderTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new WaiterGreetTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new WaiterPackTask()));
        tasks.add(Pair.of(5, new WaiterCollectTask(60, 0.4F, 2.5)));
        tasks.add(Pair.of(5, new WaiterDishwashTask(60, 0.4F, 2.5)));
        // T-F9267b 送餐线重建（真机 debug 修复批 2026-12-03，A2/B-3 提前回植 2026-12-04）：
        // 堂食 FOOD_PLATE 待配送台扫→取盘→orderId 匹配顾客送桌——装盘 FOOD_PLATE 零消费者缺口闭合
        tasks.add(Pair.of(5, new WaiterServeTask(60, 0.4F, 2.5)));
        cir.setReturnValue(tasks);
    }
}
