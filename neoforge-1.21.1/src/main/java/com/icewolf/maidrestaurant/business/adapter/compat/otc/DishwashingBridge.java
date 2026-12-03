package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 洗碗取净盘桥（T-F9266——0.3.12 {@code DishwashingBridge.takeCleanPlatesFromDishwasher}
 * 直迁改形，对照树=maid-restaurant-business-fork-forge @ 458d8da neoforge-1.21.1
 * DishwashingBridge.java:479-515 一带；取盘修法单源回归 OTC 原生通道——
 * {@code DishwasherBlockEntityMixin.mrb$takeCleanPlatesTo} 容量内取镜像退役，
 * 用户拍板 2026-12-03「mixin 镜像退役=修法单源回归原生方法」）。
 *
 * <p>直 import 实证（fact-check FC-2 同族）：takeCleanPlates(Player)=OTC 1.3.6
 * DishwasherBlockEntity.java:105-118 public——canTakeCleanPlates 门（state==5∧storedPlates&gt;0
 * :71-73）内全量造 CLEAN_PLATE stack→player.getInventory().add→不进 player.drop 掉地面
 * （原生溢出面）；getStoredPlates()=同文件 :91-93 public（实取数直读，全量语义 :106-108
 * 门内 storedPlates 清零）；FakePlayerFactory.get(ServerLevel,GameProfile)=NeoForge 21.1.251
 * sources FakePlayerFactory.java:32，FakePlayer extends ServerPlayer（:97）——原生 Player
 * 形参可传。0.3.12 同通道在案（同桥源码 FakePlayerFactory.get+setPos+takeCleanPlates）。</p>
 *
 * <p>直迁改形三笔（逐笔申报）：①返回值 void→int 实取净盘数——取零必响观测面归调用侧
 * （WaiterWashTask 取盘两调用点已判 canTakeCleanPlates 进场，实取 0=竞态漂移信号须响三
 * 诊断；桥只报数不代响，等待常态的 canTake false 不经本桥）；②MaidUtils.getInventory→
 * maid.getAvailableInv(false)（V5 惯例单源——WaiterWashTask/Restock 全家同款）；③全量
 * 转移+溢出 popResource 掉地 WARN 段逐字直迁（0.3.12 v0.2.5-fork5/F-104 语义——旧实现
 * 只认 clean_plate 其余物品滞留临时 FakePlayer 随 GC 蒸发的教训保持收口）。FakePlayer
 * 临时对象不持币不入账（JiuhuStationBlockEntity.java:51 教训面不在本桥适用域——BE 侧
 * 只做盘数转移与 setState(1,14) 音效，无结算面）。</p>
 *
 * <p>假人身份=R2[1] 稳定身份（{@link #TAKE_PROFILE_UUID}——FakePlayerFactory 缓存键=
 * level+GameProfile 值型，实例每 level 每身份至多 1、随 unloadLevel 清；复用无状态
 * 残留=取盘后 clearContent 既有行保证）。</p>
 */
public final class DishwashingBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/DishwashingBridge");

    /** 取盘假人身份名（0.3.12 同值——BE 内部仅作 takeCleanPlates 的 Player 形参）。 */
    private static final String TAKE_PROFILE_NAME = "MaidDishwasher";
    /**
     * 取盘假人稳定身份（R2[1] 同族——随机 UUID 恒新键恒 miss=FakePlayerFactory 静态表
     * 无界累积病灶（洗碗频次更高臂）；稳定键=每 level 每身份至多 1 实例有界复用，随
     * unloadLevel 清；复用无状态残留=取盘后 clearContent 既有行保证）。
     */
    private static final UUID TAKE_PROFILE_UUID =
            UUID.nameUUIDFromBytes("mrb:dishwash-take".getBytes(StandardCharsets.UTF_8));

    private DishwashingBridge() {
    }

    /**
     * 机内净盘全量取出（原生 takeCleanPlates 通道）+FakePlayer 背包全量转移女仆背包
     * （转移不进的余量掉落洗碗机位置 WARN——溢出面必响）。
     *
     * @return 实取净盘数（全量语义=门内 storedPlates 直读；0=BE 缺/背包无 handler/
     *         canTake 竞态翻转/异常拦截——调用侧已判 canTake 进场的取零=漂移信号，
     *         须响三诊断；本桥不代响，等待常态的 canTake false 不经本桥）
     */
    public static int takeCleanPlatesFromDishwasher(ServerLevel level, EntityMaid maid,
            BlockPos dwPos) {
        BlockEntity be = level.getBlockEntity(dwPos);
        if (!(be instanceof DishwasherBlockEntity dishwasher)) {
            return 0;
        }
        IItemHandler maidInv = maid.getAvailableInv(false);
        if (maidInv == null) {
            return 0;
        }
        if (!dishwasher.canTakeCleanPlates()) {
            return 0;
        }
        try {
            int plateCount = dishwasher.getStoredPlates();
            FakePlayer fakePlayer = FakePlayerFactory.get(level,
                    new GameProfile(TAKE_PROFILE_UUID, TAKE_PROFILE_NAME));
            fakePlayer.setPos((double) dwPos.getX() + 0.5, (double) dwPos.getY(),
                    (double) dwPos.getZ() + 0.5);
            dishwasher.takeCleanPlates((Player) fakePlayer);
            // 全量转移 FakePlayer 背包（0.3.12 F-104 语义直迁——不认物品类型，滞留=蒸发丢失面）
            for (int i = 0; i < fakePlayer.getInventory().getContainerSize(); ++i) {
                ItemStack stack = fakePlayer.getInventory().getItem(i);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemStack remainder = ItemHandlerHelper.insertItemStacked(maidInv, stack.copy(), false);
                stack.setCount(remainder.getCount());
                if (!remainder.isEmpty()) {
                    Block.popResource(level, dwPos, remainder);
                    stack.setCount(0);
                    LOGGER.warn("[mrb] 洗碗: 女仆背包已满，净盘/物品掉落在洗碗机 {} 处（overflow={}）",
                            dwPos.toShortString(), remainder.getCount());
                }
            }
            fakePlayer.getInventory().clearContent();
            return plateCount;
        } catch (Throwable t) {
            LOGGER.error("[mrb] 洗碗取净盘失败 dw={}", dwPos.toShortString(), t);
            return 0;
        }
    }
}
