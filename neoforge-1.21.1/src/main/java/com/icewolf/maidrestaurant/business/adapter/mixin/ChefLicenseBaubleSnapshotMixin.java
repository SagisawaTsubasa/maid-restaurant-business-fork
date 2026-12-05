package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.task_data.ChefInformation;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.init.ModTaskDataKeys;
import com.mastermarisa.maid_restaurant.item.bauble.ChefLicenseBauble;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 厨师执照快照单点（工作区批 C-1②——计划书 §3 C-1 定稿形态快照腿）：宿主=0.5.5
 * {@code ChefLicenseBauble.onPutOn}（全文 23 行实证：:12-18=全树唯一 CHEF_INFO 写入点，
 * 前置 :14-16 读 ZoneStorage 三段构造 ChefInformation :25 三参构造后 setData——佩戴瞬间
 * 读三段）。{@code @Inject} TAIL 重设 CHEF_INFO=ChefInformation(work, work, work) 三段
 * 引用同一工作区对象：前置读点 getWorkZone/getStorageZone/getPrepZone（ChefScheduler
 * :40-70 实证段）全拿工作区=零前置读面 mixin。
 * <p>work==null 跳过=前置 setData 已落三段原值（同语义幂等——无区时快照三段全空；C-1
 * 写侧强制段后画区恒落 WORK，STORAGE/PREP 物品段恒空）。引用同一性=运行时态（C-1 拍板
 * 语义：快照三段引用同区，执照物品 NBT 不镜像——摘→画→戴回天然刷新，无快照刷新腿；
 * 老档旧执照区不迁移=重画即得，计划书 5b 风险区既认）。侍者无快照腿（WaiterLicenseBauble
 * 不动照 055 册裁——侍者读面=fork OtcFaces.waiterWorkZone 读 WORK 段〔0.5.5-W1 换段原
 * PREP〕）。落盘件=常驻件
 * （mixins.json mixins 节 14→16 同批；钉P8f2 计件精确集已于 055d 退役=runServer distinct
 * Mixing 门承担）。
 * <p>护栏（T7/F-9356——本仓 mixin catch(Throwable) 家族 35/35 收口）：回调体全包裹，降级=
 * 跳过快照（宿主 onPutOn :12-18 已落三段原值=行为回到 fork 介入前）；catch 走
 * RuntimeState.shouldLog 1200t 节流 ERROR（键带维度，钟=maid.level() ServerLevel 判形
 * OtcFaces:460-463 同款），非静默。R7：本包=mixin 配置声明包整包禁区。
 */
@Mixin(ChefLicenseBauble.class)
public class ChefLicenseBaubleSnapshotMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/ChefLicenseBaubleSnapshot");

    @Inject(method = "onPutOn(Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL"))
    private void mrb$snapshotWorkZoneToAllSlots(EntityMaid maid, ItemStack baubleItem, CallbackInfo ci) {
        try {
            AbstractZone work = ZoneStorage.get(baubleItem, ZoneSlot.WORK);
            if (work == null) {
                return; // 前置已 setData(ChefInformation(W,S,P)) 同值——无区快照三段全空=同语义幂等
            }
            maid.setData(ModTaskDataKeys.CHEF_INFO, new ChefInformation(work, work, work));
        } catch (Throwable t) {
            // 护栏（T7/F-9356 本仓 mixin catch 家族）：退化=跳过快照（宿主 onPutOn 已落三段原值）；
            // 节流 ERROR 非静默（键带维度，钟=maid.level() ServerLevel 判形——OtcFaces:460-463 同款）
            String key = maid.level().dimension().location() + "|mixin|chef-license-snapshot|guard";
            if (RuntimeState.get().shouldLog(key,
                    maid.level() instanceof ServerLevel sl ? sl.getGameTime() : 0L, 1200L)) {
                MRB$LOGGER.error("[mrb] 厨师执照工作区快照异常拦截（退化=跳过快照，宿主三段原值生效）", t);
            }
        }
    }
}
