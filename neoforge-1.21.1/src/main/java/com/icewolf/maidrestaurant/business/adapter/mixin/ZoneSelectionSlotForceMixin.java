package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.item.ChefLicenseItem;
import com.mastermarisa.maid_restaurant.item.WaiterLicenseItem;
import com.mastermarisa.maid_restaurant.item.ZoneSelectionHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 画区写侧单点（工作区批 C-1①——「识别面单源工作区」用户拍板 2026-12-04，计划书 §3 C-1
 * 定稿形态写侧腿）：宿主=0.5.5 {@code ZoneSelectionHandler.start}（全文 125 行实证：
 * :27-32=唯一 start 入口，:28 supportsZone 闸用原 slot 实参，:29=宿主内 {@code ZoneSelection.start}
 * 调用恰 1 处=本注入唯一目标；:100-104 finish 读 select.target 写段=强制段自然落卡，finish
 * 原体零触碰）。{@code @ModifyArg} 改写 :29 ZoneSelection.start 的 slot 实参（调用点唯一；
 * index=1 显式——R2-fix T-D/[4]：ModifyArg.index 默认 -1 按「实参类型==handler 返回类型」
 * 唯一匹配隐式解析〔sponge-mixin 0.8.7 findArgIndex 字节码实证〕，显式化=目标签名漂移时
 * defaultRequire=1 apply 硬门即响而非静默重解析）：
 * <ul>
 * <li><b>厨师执照=原参直通（厨师三段回归批 2026-12-06 拍板撤臂）</b>：原「点哪行都强制
 *     落 WORK」臂退役——画区回归原生三段（ZONE_SLOTS={WORK,STORAGE,PREP} 三行全集，
 *     点哪行存哪行=女仆餐厅本来的行为）；mrb$forcedSlot 对厨师执照返 null=强制臂与
 *     旧段清除臂双双自动停用。</li>
 * <li><b>侍者执照→WORK</b>（0.5.5-W1 真 WORK 段批——原 PREP 强制段退役，用户裁「真
 *     WORK 段非改名」）：fork 注入 zoneSlots={WORK} 单段
 *     （{@link WaiterLicenseItemZoneMixin} MRB$ZONE_SLOTS 实证）——fork 侍者屏单行
 *     （WaiterLicenseScreenZoneMixin MRB$SLOTS={WORK}）supportsZone 恒真，
 *     点行强制 WORK=与读侧 OtcFaces.waiterWorkZone 单源写读闭环；发布注记=老区
 *     PREP 键下旧区失效，重画一次。</li>
 * <li><b>非执照类原参直通</b>：补货卡 AREA 段（0.5.5 RestockOrderItem :43 ZONE_SLOTS=
 *     Set.of(AREA) 实证——立项草稿「补货卡非 IZoneHolder 天然排除」误断已纠，显式执照类
 *     判定必须）等其余 IZoneHolder 语义零触碰。</li>
 * </ul>
 * supportsZone 闸零触碰=用户可达输入域内恒真（屏按钮集⊆zoneSlots），执照不支持段的发包
 * （作弊面）=闸原样拒——强制不放大权限面。判据=显式执照类 instanceof（现役仅侍者执照
 * ——IZoneHolder 泛判会误伤补货卡）。@ModifyArg=本仓首例（计划书 C-1 定稿形态用户拍板——首实例 @Redirect
 * 提案按定稿否弃）；宿主方法 static→handler static（mixin 纪律）。落盘件=常驻件
 * （mixins.json mixins 节 14→16 同批；钉P8f2 计件精确集已于 055d 退役=runServer distinct
 * Mixing 门承担）。R7：本包=mixin 配置声明包整包禁区。
 *
 * <p>R1-fix T3 第二注入器（v5-inject-055c 首审 [7]——C-1 写侧单点强制后 NBT 旧段残影
 * 清除）：宿主 finish 只写 select.target 一段不清理其它段既有 NBT。现役作用域=侍者执照
 * （强制段=WORK）：{@code mrb$clearStaleSegments} @Inject finish TAIL（宿主已写强制段
 * +ZoneSelection.cancel 已行后）清除非强制段=NBT 真态化，侍者屏渲染零改动自动显示真态
 * （空行=空）。厨师执照随厨师三段回归批 2026-12-06 撤臂后 forced==null 早退=旧段清除
 * 对厨师执照自动停清（原生三段各存各=每行 NBT 本就是真态，审计 D3 修法确认，无需单独
 * 改码）。语义保持：补货卡 AREA 画区零触碰
 * （forced==null 早退=原参直通）；取消画区（cancel 路径不经 finish）旧区原样保留；清除只
 * 发生在「确认落区」用户可观察动作点后。强制段判据抽 {@code mrb$forcedSlot} @Unique 单源
 * 两注入器共用（R18——防第二消费者复制 instanceof 表达式；0.5.5-W1 起侍者执照强制段也
 * =WORK）。mixins.json 计件零
 * 变化（同宿主类第二注入器）。画区→段落落卡的端到端行为=runServer apply 日志+真机首画区
 * 验证残余（R21②——mixin 参数改写发生在生产类变换期，selfCheck/runServer 冒烟均不画区，
 * 静态面不可达；055c 台账 [4] 行登记）。</p>
 *
 * <p>备菜区失效钩（2026-12-07 顾客排除与备菜单回归合并批 丙——计划书「一行调用零新注入面」
 * 兑现，本注入器体内非新注入器）：finish TAIL 内厨师执照判据
 * {@code instanceof ChefLicenseItem}→{@link OtcRestockCards#invalidateChefPrepZoneCache}
 * 全局失效（WORK/STORAGE/PREP 任一段画区都可能动 PREP，保守全清=方向性无害；非执照类/
 * 侍者执照画区零触碰）。mixins.json 计件零变化。</p>
 */
@Mixin(ZoneSelectionHandler.class)
public class ZoneSelectionSlotForceMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/ZoneSlotForce");

    /**
     * 强制段判据单源（R1-fix T3——原 mrb$forceZoneSlot 内联 instanceof 判据抽形，两注入器
     * 共用 R18）：侍者执照→WORK（0.5.5-W1 真 WORK 段，原 PREP 退役）/其它→null=原参
     * 直通（厨师执照三段回归批 2026-12-06 拍板撤臂——画区回归原生三段，点哪行存哪行；
     * 补货卡 AREA 语义零触碰）。
     */
    @Unique
    private static ZoneSlot mrb$forcedSlot(ItemStack stack) {
        if (stack.getItem() instanceof WaiterLicenseItem) {
            return ZoneSlot.WORK;
        }
        return null;
    }

    @ModifyArg(
            method = "start(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSlot;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSelection;start(Lnet/minecraft/world/item/ItemStack;Lcom/mastermarisa/maid_restaurant/data/zone/ZoneSlot;Z)V"),
            index = 1)
    private static ZoneSlot mrb$forceZoneSlot(ItemStack stack, ZoneSlot slot, boolean pointset) {
        try {
            ZoneSlot forced = mrb$forcedSlot(stack);
            if (forced != null) {
                return forced;
            }
        } catch (Throwable t) {
            // 错误必须响：强制面异常回落原实参=前置原生语义（用户所点段）——节流留痕非静默
            MRB$LOGGER.error("[mrb] 画区强制段判定异常，回落原实参：slot={}", slot, t);
        }
        return slot;
    }

    /**
     * 画区落区 TAIL 清除旧段（R1-fix T3/[7]——见类注第二注入器段）：forced==null=补货卡
     * AREA 等非执照类零触碰（原参直通语义保持）；只清非强制段=强制段宿主写入不动。错误
     * 必须响：确定性 NBT 操作无预期异常路径，Throwable 护栏照本类 catch 纪律节流 ERROR
     * （清除失败=旧段 NBT 残留可观测，不静默）。
     */
    @Inject(method = "finish(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lcom/mastermarisa/maid_restaurant/data/zone/AbstractZone;)V",
            at = @At("TAIL"))
    private static void mrb$clearStaleSegments(Player player, ItemStack stack, AbstractZone zone,
            CallbackInfo ci) {
        try {
            // 丙 层①事件驱动失效（一行调用零新注入面）：厨师执照画区完成（WORK/STORAGE/PREP
            // 任一段=PREP 可能变更）→备菜区并集缓存全局失效，下一巡检圈按新区重建
            // （OtcRestockCards 单源；非执照类/侍者执照画区零触碰）
            if (stack.getItem() instanceof ChefLicenseItem) {
                OtcRestockCards.invalidateChefPrepZoneCache();
            }
            ZoneSlot forced = mrb$forcedSlot(stack);
            if (forced == null) {
                return;
            }
            for (ZoneSlot slot : ZoneSlot.values()) {
                if (slot != forced) {
                    ZoneStorage.set(stack, slot, null);
                }
            }
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 画区旧段清除异常（旧段 NBT 残留可观测）", t);
        }
    }
}
