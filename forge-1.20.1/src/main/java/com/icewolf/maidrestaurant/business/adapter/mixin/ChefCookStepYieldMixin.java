package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.task_data.WorkBlockCache;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModTaskDataKeys;
import com.mastermarisa.maid_restaurant.maid.behavior.chef.MaidExecuteCookStepTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 厨师完工即让位（T2 批C 直迁，Neo 9f7e635 单源；055d 批 A——用户拍板方案 A 概览：上游
 * 做完菜站桩厨具交互位→堵第二个厨师取道〔MaidApproachWorkBlockTask 寻路目标被实体阻挡〕）。
 * 宿主=0.5.3 forge jar {@code MaidExecuteCookStepTask#stop}（javap 实证：stop(ServerLevel,
 * EntityMaid,long) 在役+private final float movementSpeed 字段在役=统一出口兜全部结束形态）。
 * 宿主差申报：①Neo 侧 stop 体反编译锚 :104-120 为 0.5.5 形——本线 0.5.3 stop 体语义以
 * javap 签名+父类 MaidTickRateTask 契约为准（TAIL 注入=宿主 stop 全尾，退出形态差异由
 * TAIL 位置吸收）；②{@link OtcFaces#chefWorkZone} 本线无 zone-oversize 扫描预算降级臂
 * （055c 未迁面）=层一区源全量迭代形态。{@code @Inject} TAIL 给女仆挂
 * 一次性 WALK_TARGET=让位点：
 * <ul>
 * <li><b>层一</b>：执照工作区（区源={@link OtcFaces#chefWorkZone} 单源 R18——读源
 *     ChefScheduler.getWorkZone〔厨师三段回归批 2026-12-06 换源——OTC 方块由工作区识别
 *     拍板〕=角色闸保持，中央观测/尺寸护栏单源内自然继承）内
 *     与厨具交互位水平距离 ≥3 格的随机可站立方块（可站判据=上游 PosUtil.isSafePos
 *     :33-35 public static 实证——位与上位碰撞空+地板碰撞实心）。</li>
 * <li><b>退化层二（协调设计非用户拍板）</b>：区内无可站立方→取交互位旁 ≥2 格偏移
 *     （水平四向 isSafePos 首个命中）；全败=null=不挂目标=站桩现行为（计划书 §5b：
 *     失败静默退化不劣于现状——本注如实登记，非防护缺失）。</li>
 * </ul>
 * 交互位锚=WORK_BLOCK_CACHE（MaidApproachWorkBlockTask onReached :134 写入=宿主 stop
 * 体 :110-113 同源消费面；removeTarget 在 TAIL 前已清 TARGET_POS 而 cache 数据 stop
 * 后存续=TAIL 可读；cache null=无锚退站桩）。走位写面=上游 MemoryUtil
 * .setWalkAndLookTargetMemories :15-18 单调用齐 vanilla WALK_TARGET+ModEntities
 * .WALK_TARGET 双记忆（ChefTakeOrderTask :176 同款配对写）；速度=宿主 movementSpeed
 * @Shadow 复用零新常量。一次性语义：只设记忆不挂 timer/listener（无注销配对面）；
 * 后续差事（StoreDish/ApproachWorkBlock 等）自设目标自然覆盖=无叠写冲突。护栏=本仓
 * mixin catch(Throwable) 家族（E1/E2 同构）：fork 缺陷不断宿主 stop 链，节流 ERROR
 * 留痕非静默。mixins.json mixins 节 16→17（055d 同批沿革；钉P8f2 计件精确集同批退役=
 * 用户裁砍钉口径，完整性由 runServer distinct Mixing 门承担〔件数现值以 runServer 日志/
 * SelfCheckV5Wp5 类注口径为准〕；厨师三段回归批 2026-12-06 退役快照件回归 16）。
 */
@Mixin(MaidExecuteCookStepTask.class)
public abstract class ChefCookStepYieldMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/CookStepYield");

    /** 让位最小水平距离平方（计划书 A 层一「≥3 格」判据——常量收口禁字面量散布）。 */
    @Unique
    private static final int MRB$YIELD_MIN_DIST_SQR = 9;

    @Shadow
    @Final
    private float movementSpeed;

    @Inject(
            method = "stop(Lnet/minecraft/server/level/ServerLevel;Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;J)V",
            at = @At("TAIL"))
    private void mrb$yieldWorkBlock(ServerLevel level, EntityMaid maid, long gameTime,
            CallbackInfo ci) {
        try {
            WorkBlockCache cache = (WorkBlockCache) maid.getData(ModTaskDataKeys.WORK_BLOCK_CACHE);
            if (cache == null || cache.getPos() == null) {
                return; // 交互位锚缺失=退化站桩现行为（计划书 §5b 静默退化登记——非静默回落默认值）
            }
            BlockPos workPos = cache.getPos().immutable();
            BlockPos yield = mrb$findYieldPos(level, maid, workPos);
            if (yield != null) {
                MemoryUtil.setWalkAndLookTargetMemories(maid, yield, yield, this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            // 护栏（本仓 mixin catch 家族）：退化=不挂目标=站桩现行为；节流 ERROR 非静默
            String key = level.dimension().location() + "|mixin|cook-step-yield|guard";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200L)) {
                MRB$LOGGER.error("[mrb] 厨师完工让位异常拦截（退化=站桩现行为）", t);
            }
        }
    }

    /**
     * 让位点两层选取（见类注）：层一=工作区内距交互位水平 ≥3 随机可站立方（随机源=
     * maid.getRandom 上游 CheckRateHelper:26 同款）；层二=交互位旁 ≥2 格四向首个可站；
     * null=全败站桩。区源=chefWorkZone 单源读工作区（T6 读源换接=getWorkZone＝用户裁
     * 「往工作区站」——非 OTC 方块识别消费者，对象域归属已确认）。null 时单源内含节流
     * 观测（无执照=INFO no-chef-license／执照在而未画=WARN no-work-zone 二分句）——
     * 本层不重复响。
     */
    @Unique
    private static BlockPos mrb$findYieldPos(ServerLevel level, EntityMaid maid, BlockPos workPos) {
        AbstractZone zone = OtcFaces.chefWorkZone(maid);
        if (zone != null) {
            // 蓄水池抽样（F-9358）：单次遍历 seen++/nextInt(seen)==0 替换——均匀分布与全量收集后
            // nextInt(size) 取一同分布，省候选列表（遍历与 isSafePos 查询次数不变）
            BlockPos picked = null;
            int seen = 0;
            for (BlockPos pos : zone) {
                BlockPos p = pos.immutable();
                int dx = p.getX() - workPos.getX();
                int dz = p.getZ() - workPos.getZ();
                if (dx * dx + dz * dz < MRB$YIELD_MIN_DIST_SQR) {
                    continue;
                }
                if (!level.isLoaded(p) || !PosUtil.isSafePos(level, p)) {
                    continue;
                }
                seen++;
                if (maid.getRandom().nextInt(seen) == 0) {
                    picked = p;
                }
            }
            if (picked != null) {
                return picked;
            }
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos p = workPos.relative(dir, 2);
            if (level.isLoaded(p) && PosUtil.isSafePos(level, p)) {
                return p;
            }
        }
        return null;
    }
}
