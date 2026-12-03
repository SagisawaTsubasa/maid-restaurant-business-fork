package com.icewolf.maidrestaurant.business.adapter.compat.kaleido;

import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import java.lang.reflect.Method;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 森罗垃圾桶反射面（WP4' DisposeOrder 处置腿；V4.1 OrderExpiryBridge「森罗软依赖反射接入」
 * 直迁裁形——零类型引用约束：mods.toml 森罗不声明〔2026-11-27 用户裁，wiki 0.5.3 optional 行
 * 被取代〕，kaleidoscopecookery 类禁 import，取路=类名字符串反射探针单点）。识别+丢入双口，
 * 失败要响：类探测失败=一次性 WARN+整链禁用（禁静默装回收——废纸维持现状可见）。
 *
 * <p>API 实证：TrashCanBlockEntity.putItem(ItemStack) public void——本仓 libs/森罗 jar
 * （kaleidoscopecookery-1.7.0-neoforge+mc1.21.1 为 build.gradle 当前接线版；1.6.0 javap=历史实证）javap 实证
 * （归档 WP4-prime/javap/kaleido160-neo.txt）；类名与 1.5.1-forge 完全同名同签名
 * （未混淆类名常量直查=跨版本稳定面）。putItem 语义=满槽溢出部分由森罗直接销毁
 * （V4.1 fork8.1 实证），不回弹不失败。R10 对拍差异登记：反射探针双线同构
 * （Neo 线本批以 Forge b8d45ee 本类为设计源直迁）。</p>
 */
public final class TrashCanBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/TrashCanBridge");

    /** 森罗垃圾桶 BE 类名（未混淆）。 */
    private static final String TRASH_CAN_BE_CLASS =
            "com.github.ysbbbbbb.kaleidoscopecookery.blockentity.misc.TrashCanBlockEntity";

    /** 探测状态（volatile 双检查锁——ensureKaleido 生产者开头逐次闸；缺席=永不再探）。 */
    private static volatile boolean kaleidoAbsent;
    private static volatile Class<?> trashCanClass;
    private static volatile Method putItemMethod;

    private TrashCanBridge() {
    }

    /**
     * 森罗懒加载探针（类+putItem Method 双缓存；缺席=一次性 WARN+false——V4.1 F-338 探测入口
     * 在生产者开头，保证「链禁用」先于任何任务生产，WARN 必可达）。
     */
    public static boolean ensureKaleido() {
        if (putItemMethod != null) {
            return true;
        }
        if (kaleidoAbsent) {
            return false;
        }
        synchronized (TrashCanBridge.class) {
            if (putItemMethod != null) {
                return true;
            }
            try {
                trashCanClass = Class.forName(TRASH_CAN_BE_CLASS);
                putItemMethod = trashCanClass.getMethod("putItem", ItemStack.class);
                return true;
            } catch (ClassNotFoundException e) {
                kaleidoAbsent = true;
                LOGGER.warn("[mrb] 未检测到森罗烹饪（kaleidoscopecookery），过期订单纸处置任务链禁用；"
                        + "废纸维持现状（不静默装回收）");
                return false;
            } catch (Throwable t) {
                kaleidoAbsent = true;
                LOGGER.error("[mrb] 森罗垃圾桶接口探测失败（类/方法面漂移），处置任务链禁用", t);
                return false;
            }
        }
    }

    /**
     * 垃圾桶 BE 谓词（V4.1 F-340 同款：寻桶/丢入统一此谓词，反射 isInstance 精确判定——
     * 缓存扫描类名宽判定的超集语义）。trashCanClass 为 null=森罗未探到（ensureKaleido 未过）
     * 恒 false。
     */
    public static boolean isTrashCan(@Nullable BlockEntity be) {
        return be != null && trashCanClass != null && trashCanClass.isInstance(be);
    }

    /** 位置版谓词（寻桶过滤用）：区块未载恒 false（F-8301——getBlockEntity 会强制加载/生成区块卡服，
     * DisposeOrderTask.scanZoneInto 同守卫形态=isLoaded 单点声明）；探测先于取 BE——森罗缺席恒 false。 */
    public static boolean isTrashCan(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (!ensureKaleido()) {
            return false;
        }
        return isTrashCan(level.getBlockEntity(pos));
    }

    /**
     * 丢入垃圾桶（反射 putItem；copy 传入=所有权交森罗）。false=森罗缺席/非桶/反射漂移——
     * 调用方（DisposeOrderTask）回塞不丢弃（F-341 对称臂，禁静默蒸发）。反射异常=节流 WARN
     * （键=维度+桶位漂移哨兵，禁裸 catch 吞错）。
     */
    public static boolean putIntoTrashCan(ServerLevel level, BlockPos canPos, ItemStack stack) {
        // F-8301/R26 对称腿：canPos=跨 tick PUT 走位目标（deriveLeg 拍寻到、act 拍才丢）——区块可能
        // 已卸载，与寻桶腿同 isLoaded 守卫；false=调用方回塞臂+WARN 承接（失败可见）
        if (!ensureKaleido() || stack.isEmpty() || !level.isLoaded(canPos)) {
            return false;
        }
        try {
            BlockEntity be = level.getBlockEntity(canPos);
            if (!isTrashCan(be)) {
                return false;
            }
            putItemMethod.invoke(be, stack.copy());
            return true;
        } catch (Throwable t) {
            String key = RuntimeState.shopKey(level.dimension().location().toString(), canPos.asLong())
                    + "|trashcan-drift";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 丢入森罗垃圾桶失败（putItem 反射面漂移？）can={}", canPos, t);
            }
            return false;
        }
    }
}
