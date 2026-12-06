package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.behavior.DisposeOrderTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterCollectTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterGreetTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterPackTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterWashTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterPlateTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterRestockTask;
import com.icewolf.maidrestaurant.business.adapter.behavior.WaiterServeTask;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.maid.task.TaskWaiter;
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
 * 侍者差事注入（WP6 送包裹腿——wiki 0.5.2 结构树 mixin 面「TaskChef/TaskWaiter（前置排班
 * 插 fork 差事）」+⑫已定 createBrainTasks mixin 注入形态；fork9 教训 DS I-9：
 * IExtraMaidBrain 只能挂 memory 挂不了行为=注行为唯一缝）。宿主=前置 TaskWaiter
 * .createBrainTasks（0.5.2 反编译 :43-45——返回 Lists.newArrayList 可变 List，RETURN 臂
 * 追加零破坏；同优先级 5 与前置取菜/送菜并行，实跑竞争由 entryCondition
 * TARGET_POS VALUE_ABSENT 互斥闸+行为时长轮转承载——T3/F-9340 fork 差事 start 持锁写
 * TARGET_POS、stop 释放，宣称与码面归一）。
 *
 * <p>护栏（T3/F-8243 同族）：注入体 try/catch(Throwable)——降级=不追加（fork 差事缺席，
 * 前置原生链保活）+guardLog 节流 ERROR（F-7974：宿主 createBrainTasks 可达女仆脑装配链，
 * 异常上抛=女仆上线失败级；禁吞静默）。</p>
 *
 * <p>WP11 主题②③：追加 WaiterPlateTask（装盘差事——forge 同族直迁，判齐官方语义 simulate
 * →PLATE 实做）+WaiterRestockTask（包装架/餐盘架补货差事——forge 同族直迁，包装袋=皮革面+补餐盘=PLATES 面双腿并列〔R1-fix T2/F-9222 用户裁本批补腿已落码〕；
 * 打包面 WaiterPackTask 独立件不重复）。
 *
 * <p>WP12：追加 WaiterGreetTask（接待=复刻 OTC 玩家右键三步语义，GreetBridge 桥承载）
 * +WaiterCollectTask（收盘=堂食链尾段）+WaiterWashTask（洗碗五段 fork 侧=触发/投料/
 * 取净/归架，机洗段 DishwasherBlockEntity 五段机 BE 自驱——wiki 0.5.4 机制 4 全规格）。
 *
 * <p>WP4'：追加 DisposeOrderTask（过期纸处置=厨师+侍者双族挂载，施工定⑭责任归属；
 * 设计源=Forge b8d45ee 同名挂载行直迁——TaskChefMixin 同批新建承接厨师族）。
 * F-8306 声明订正（WP4p-fix）：侍者挂载有效面=机器源取纸+自包暂存；zone/寻桶依赖厨师执照
 * （ChefScheduler.getPrepZone/getStorageZone 先验 chef license（getChefLicense :34-38
 * 源头行，无执照=EMPTY→getStorageZone :53-55/getPrepZone :64-66 license.isEmpty() 直判 null
 * ——0.5.2 反编译完整口径，F-8308 验真备注）），纯侍者 counter/clip 源与送桶惰性——登记挂账
 * WP9 批。</p>
 *
 * <p>顾客差事排除（2026-12-07 顾客排除与备菜单回归合并批 甲）：追加段顶部
 * {@link OtcFaces#isOtcCustomer} 闸——OTC TLM 兼容顾客=真 EntityMaid（外观与真女仆一致），
 * 挂载面跳过=顾客 Brain 零 fork 差事（计划书拍板「倾向此=顾客 Brain 不挂 fork 差事最干净」）；
 * 真机实证=顾客跑送餐取盘/洗碗投脏盘/送餐交付（maid= 均非存档真女仆）+「无侍者执照」INFO
 * 每分钟轮刷（DisposeOrderTask 无执照臂）。排除在挂载面=一次性（脑装配期），差事执行面零改动；
 * OTC 顾客自身 AI（点单/吃/结算）零触碰=禁碰项申报。判据与消费面清单见 OtcFaces.isOtcCustomer
 * javadoc（TaskChefMixin 同型段=R18 配对面，两族都排）。</p>
 */
@Mixin(TaskWaiter.class)
public abstract class TaskWaiterMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/TaskWaiterMixin");

    @Unique
    private static final int MRB$PACK_TASK_PRIORITY = 5;

    @Unique
    private static boolean MRB$FIRST_SHOT = false;

    @Inject(method = "createBrainTasks",
            at = @At("RETURN"))
    private void mrb$appendPackTask(EntityMaid maid,
                                    CallbackInfoReturnable<List<Pair<Integer, BehaviorControl<? super EntityMaid>>>> cir) {
        try {
            // 顾客差事排除（本批 甲——判据单源=OtcFaces.isOtcCustomer）：OTC TLM 兼容顾客=真
            // EntityMaid（TouhouLittleMaidCustomerCompat.createMaid EntityType.create 实证），
            // 追加段跳过=顾客 Brain 零 fork 差事，OTC 自有 AI（点单/吃/结算）零触碰
            if (OtcFaces.isOtcCustomer(maid)) {
                return;
            }
            List<Pair<Integer, BehaviorControl<? super EntityMaid>>> tasks = cir.getReturnValue();
            if (tasks != null) {
                tasks.add(Pair.of(MRB$PACK_TASK_PRIORITY, new WaiterPackTask()));
                tasks.add(Pair.of(5, new WaiterPlateTask(60, 0.4F, 2.5)));
                tasks.add(Pair.of(5, new WaiterRestockTask(60, 0.4F, 2.5)));
                tasks.add(Pair.of(5, new DisposeOrderTask(60, 0.4F, 2.5)));
                // WP12 接待+洗碗链批：接待（GreetBridge 三步语义）/收盘（堂食链尾段）/
                // 洗碗（五段 fork 侧：触发投料取净归架，机洗段 BE 自驱）三差事并列
                tasks.add(Pair.of(5, new WaiterGreetTask(60, 0.4F, 2.5)));
                tasks.add(Pair.of(5, new WaiterCollectTask(60, 0.4F, 2.5)));
                tasks.add(Pair.of(5, new WaiterWashTask(60, 0.4F, 2.5)));
                // T-F9267b 送餐线重建（真机 debug 修复批 2026-12-03）：堂食 FOOD_PLATE
                // 待配送台扫→取盘→orderId 匹配顾客送桌——装盘 FOOD_PLATE 零消费者缺口闭合
                tasks.add(Pair.of(5, new WaiterServeTask(60, 0.4F, 2.5)));
                // T8/F-9249 自证后置：置闩+INFO 移到 add 全成后（修前先置闩先 INFO 后 add
                // ——add 抛异常/tasks==null 时日志已宣称成功且闩已置=假绿自证；失败不置闩
                // 下一拍重新自证，catch 臂节流 ERROR 覆盖语义）；INFO 补 tasks.size() 实数
                if (!MRB$FIRST_SHOT) {
                    MRB$FIRST_SHOT = true;
                    if (GlobalConfig.verboseLog()) {
                        MRB$LOGGER.info("[mrb] [verbose] 行为注入确认（mixin 已生效）：greet+collect+wash+pack+plate+restock+dispose+serve 差事已追加，当前共 {} 项", tasks.size());
                    }
                }
            }
        } catch (Throwable t) {
            // 降级=不追加（fork 差事缺席前置链保活）；节流 ERROR 留观测（错误必须响）
            String key = "taskwaiter-inject-guard";
            if (RuntimeState.get().shouldLog(key,
                    maid != null && maid.level() instanceof ServerLevel sl ? sl.getGameTime() : 0L, 1200L)) {
                MRB$LOGGER.error("[mrb] TaskWaiter 行为注入异常拦截（降级=不追加，前置原生链保活）", t);
            }
        }
    }
}
