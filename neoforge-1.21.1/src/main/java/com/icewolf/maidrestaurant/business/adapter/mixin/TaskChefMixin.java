package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.behavior.ChefTakeOrderTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.DisposeOrderTask;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.maid.task.TaskChef;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 厨师差事注入（WP4' 过期纸处置腿——wiki 0.5.4 施工定⑭责任归属「厨师+侍者双族专属任务」
 * 〔F-8306 声明订正（WP4p-fix）：侍者半面 zone/寻桶依赖厨师执照，纯侍者惰性面=登记挂账 WP9
 * ——详见 DisposeOrderTask 类注〕；
 * 设计源=Forge b8d45ee TaskChefMixin 直迁，壳=Neo 线 TaskWaiterMixin 同构）。宿主=前置
 * {@code TaskChef#createBrainTasks}（0.5.2-1.21.1 反编译 :46-55——返回 Lists.newArrayList
 * 可变 List，RETURN 臂追加零破坏；前置四行为全优先级 5，追加行为同优先级=同键互斥单活
 * ——互斥承载=TARGET_POS 持锁，T3/F-9340 fork 差事 start 持、stop 释）。
 * 追加={@link ChefTakeOrderTask}+{@link DisposeOrderTask}（60,0.4F,2.5）——参数对齐前置
 * MaidGatherMaterialTask (60,0.4F,2.5) 同款（TaskChef 反编译 :49）；接单=WP11 主题①回植
 * （forge 同族直迁，用户玩法拍板「女仆接单」，挑纸语义逐字保形——Neo 形态适配三笔申报见
 * ChefTakeOrderTask 类注）。
 *
 * <p>护栏（T3/F-8243 同族，TaskWaiterMixin 同构）：注入体 try/catch(Throwable)——降级=不追加
 * （fork 差事缺席，前置原生链保活）+guard 节流 ERROR（F-7974：宿主 createBrainTasks 可达女仆
 * 脑装配链，异常上抛=女仆上线失败级；禁吞静默）。</p>
 *
 * <p>顾客差事排除（2026-12-07 顾客排除与备菜单回归合并批 甲——R18 配对面=TaskWaiterMixin
 * 同型段，两族都排漏一处=顾客仍跑过期纸处置）：追加段顶部 {@link OtcFaces#isOtcCustomer}
 * 闸——挂载面跳过=顾客 Brain 零 fork 差事（take-order+dispose 双双不挂）；OTC 顾客自身
 * AI（点单/吃/结算）零触碰=禁碰项申报。判据四源实证清单见 OtcFaces.isOtcCustomer javadoc。</p>
 */
@Mixin(TaskChef.class)
public abstract class TaskChefMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/TaskChefMixin");

    @Unique
    private static final int MRB$DISPOSE_TASK_PRIORITY = 5;

    @Unique
    private static boolean MRB$FIRST_SHOT = false;

    @Inject(method = "createBrainTasks",
            at = @At("RETURN"))
    private void mrb$appendDisposeTask(EntityMaid maid,
                                       CallbackInfoReturnable<List<Pair<Integer, BehaviorControl<? super EntityMaid>>>> cir) {
        try {
            // 顾客差事排除（本批 甲——DisposeOrderTask 双族挂载双排，TaskWaiterMixin 同型段；
            // 漏一处=顾客仍跑过期纸处置。判据单源=OtcFaces.isOtcCustomer）
            if (OtcFaces.isOtcCustomer(maid)) {
                return;
            }
            List<Pair<Integer, BehaviorControl<? super EntityMaid>>> tasks = cir.getReturnValue();
            if (tasks != null) {
                tasks.add(Pair.of(5, new ChefTakeOrderTask(60, 0.4F, 2.5)));
                tasks.add(Pair.of(MRB$DISPOSE_TASK_PRIORITY, new DisposeOrderTask(60, 0.4F, 2.5)));
                // T8/F-9249 自证后置（TaskWaiterMixin 同款——add 全成后置闩+实数；失败不置闩下一拍重证）
                if (!MRB$FIRST_SHOT) {
                    MRB$FIRST_SHOT = true;
                    if (GlobalConfig.verboseLog()) {
                        MRB$LOGGER.info("[mrb] [verbose] 行为注入确认（mixin 已生效）：take-order+dispose 差事已追加，当前共 {} 项", tasks.size());
                    }
                }
            }
        } catch (Throwable t) {
            // 降级=不追加（fork 差事缺席前置链保活）；节流 ERROR 留观测（错误必须响）
            String key = "taskchef-inject-guard";
            if (RuntimeState.get().shouldLog(key,
                    maid != null && maid.level() instanceof ServerLevel sl ? sl.getGameTime() : 0L, 1200L)) {
                MRB$LOGGER.error("[mrb] TaskChef 行为注入异常拦截（降级=不追加，前置原生链保活）", t);
            }
        }
    }
}
