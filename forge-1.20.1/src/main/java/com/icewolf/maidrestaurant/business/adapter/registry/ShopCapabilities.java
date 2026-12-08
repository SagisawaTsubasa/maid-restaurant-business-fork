package com.icewolf.maidrestaurant.business.adapter.registry;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.domain.PrecookTargets;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 店务账本 capability 载体（V5 WP3——D5 换形件；对拍基准=Neo {@code ModAttachments.SHOP_LEDGER}
 * 附件形态，R10 对拍差异=载体换形核心点）。挂载目标=OTC 打单机 BE（打单机=店的账本锚点，
 * 拆机=账随机器失，R9#11：托管金无退款腿买家侧损失由全局托管台账 PlayerOrderPayment 兜底）。
 *
 * <p>接线面（组合根=MaidRestaurantBusiness 构造期）：①类注册=mod bus
 * {@link #onRegisterCapabilities}（RegisterCapabilitiesEvent.register(ShopLedger.class)——
 * javap 实证 1.20.1 签名 {@code <T> void register(Class<T>)}）；②BE 挂载=forge bus
 * {@link #onAttachCapabilities}（@Mod.EventBusSubscriber(bus=FORGE) 自动订阅——
 * AttachCapabilitiesEvent&lt;BlockEntity&gt; javap 实证 getObject/addCapability 双成员）。</p>
 *
 * <p>持久化面（往返验证=WP3 验证门④）：{@link Provider} 实现
 * {@code ICapabilitySerializable<CompoundTag>}（javap 实证=ICapabilityProvider+
 * INBTSerializable 合一），随 BE 的 ForgeData/CapabilityDispatcher 链自动持久化——mapped
 * 47.4.10 javap -c 实证 BlockEntity saveWithFullMetadata 写 "ForgeData" 子节经
 * getCapabilities() dispatcher 序列化（本线无逐字段落盘脚本，载体往返=NBT round-trip 钉
 * +生产 BE 存档往返=runServer/真机清单防线）。附件变更后调用方须打单机 {@code setChanged()}
 * 标脏（与 Neo 附件持久化纪律同款；四账调用点=Router applyOrderAction/Reconciler
 * scanBeat 纠偏臂/Payment creditLedgerOnRefund）。</p>
 *
 * <p>取账面={@link #ledgerOf}（Router/Reconciler/Payment 三消费点单源）：capability 缺席
 * 返 null 由调用方分臂（响性面——Neo 附件 getData 恒有 vs Forge 挂载事件时序可缺，R10
 * 对拍差异登记；缺席臂=Router 抛毒记录隔离面/Reconciler 跳拍/Payment 转 pending 重试）。
 * shortcut: Provider 不实现 ICapabilityProviderImpl（dispatcher.invalidate 不传播）——
 * LazyOptional 供给器持稳定实例无陈旧写入面，升级条件=BE 卸载面出现可观测泄漏。</p>
 */
@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShopCapabilities {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ShopCapabilities");

    /** capability 实例（CapabilityManager.get(CapabilityToken)——1.20.1 javap 实证形态）。 */
    public static final Capability<ShopLedger> SHOP_LEDGER_CAP =
            CapabilityManager.get(new CapabilityToken<>() {
            });

    /** 预制保库存 N 表 capability 实例（WP4——机制 2/6 圈末巡检目标项载体，D5 同形）。 */
    public static final Capability<PrecookTargets> PRECOOK_TARGETS_CAP =
            CapabilityManager.get(new CapabilityToken<>() {
            });

    /** 挂载键（Neo 对拍=附件注册名 "shop_ledger"/"precook_targets"，键面单源本类）。 */
    private static final ResourceLocation SHOP_LEDGER_KEY =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "shop_ledger");
    private static final ResourceLocation PRECOOK_TARGETS_KEY =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "precook_targets");

    private ShopCapabilities() {
    }

    /** mod bus：capability 类注册（组合根 addListener 接线）。 */
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(ShopLedger.class);
        event.register(PrecookTargets.class);
        LOGGER.info("[mrb] shop_ledger + precook_targets capabilities registered (D5 carrier: AttachCapabilitiesEvent on OTC order machine)");
    }

    /** forge bus：BE 挂载（打单机=账本锚点，其余 BE 零成本早退）。 */
    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<BlockEntity> event) {
        if (!(event.getObject() instanceof OrderMachineBlockEntity)) {
            return;
        }
        event.addCapability(SHOP_LEDGER_KEY, new Provider(new ShopLedger()));
        event.addCapability(PRECOOK_TARGETS_KEY, new PrecookProvider(new PrecookTargets()));
    }

    /** 店账本取面（三消费点单源；缺席=null 由调用方分臂响性——见类注）。 */
    @Nullable
    public static ShopLedger ledgerOf(OrderMachineBlockEntity machine) {
        return machine.getCapability(SHOP_LEDGER_CAP).resolve().orElse(null);
    }

    /**
     * 预制保库存 N 表取面（WP4 圈末巡检单消费点；缺席=null 由调用方分臂响性——D5 换形
     * 臂与 ledgerOf 同款：capability 挂载事件时序可缺，禁静默装空表）。
     */
    @Nullable
    public static PrecookTargets precookTargetsOf(OrderMachineBlockEntity machine) {
        return machine.getCapability(PRECOOK_TARGETS_CAP).resolve().orElse(null);
    }

    /**
     * 挂载 Provider（NBT 序列化直通 {@link ShopLedger}——INBTSerializable<CompoundTag>
     * Forge 1.20.1 无 provider 参签名）：capability 缺席臂=LazyOptional.empty；
     * serializeNBT/deserializeNBT 两行=往返验证钉面（SelfCheckV5Wp3 源钉）。
     */
    private static final class Provider implements ICapabilitySerializable<CompoundTag> {

        private final ShopLedger ledger;
        private final LazyOptional<ShopLedger> view;

        Provider(ShopLedger ledger) {
            this.ledger = ledger;
            this.view = LazyOptional.of(() -> ledger);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return cap == SHOP_LEDGER_CAP ? view.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            return ledger.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            ledger.deserializeNBT(nbt);
        }
    }

    /**
     * 预制表挂载 Provider（WP4——NBT 序列化直通 {@link PrecookTargets} INBTSerializable
     * 无 provider 参签名；serializeNBT/deserializeNBT 两行=往返验证钉面）。
     */
    private static final class PrecookProvider implements ICapabilitySerializable<CompoundTag> {

        private final PrecookTargets targets;
        private final LazyOptional<PrecookTargets> view;

        PrecookProvider(PrecookTargets targets) {
            this.targets = targets;
            this.view = LazyOptional.of(() -> targets);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return cap == PRECOOK_TARGETS_CAP ? view.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            return targets.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            targets.deserializeNBT(nbt);
        }
    }
}
