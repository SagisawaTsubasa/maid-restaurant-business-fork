package com.icewolf.maidrestaurant.business.adapter.block;

import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerRefunds;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 酒狐速递站方块实体：5 槽外卖袋容器+配送计时 tick+到点自动结算（配送费结算给女仆主人，
 * wiki 0.5.8⑧ 与店账本三分录并存的差异面——不经本模组三截断面）。
 *
 * <p>Forge 线 WP7（81f4d14）同源移植换形（NeoForge 1.21.1；本批按 Forge 首审修复后形态落码，
 * 修法单源=综合判断书-WP7-R1-20261130.md）：①TakeoutConfig 独立 toml 8 键→
 * {@link GlobalConfig} takeout 节（ConfigValue 按次读）；②DataCompat/CoinUtils 反射→直调；
 * ③收益进女仆包腿裁除（V5 无 maid 钱包面）；④落袋补货触发腿裁除（WaiterRestockTask 已落
 * WP6）；⑤GUI 菜单供给方法裁除（shortcut: 呈现批落位时恢复）；⑥旧档迁移腿裁除（存档
 * 不兼容〔2026-11-26 用户裁〕）；⑦logger=类内自建 mrb/JiuhuStation；⑧1.21.1 BE 面——
 * load/saveAdditional 带 {@code HolderLookup.Provider}、ItemStack parse/save(provider)、
 * getUpdateTag(Provider)（OTC TakeoutBoxBlockEntity:498-504/:39/:46 同形）；
 * ⑨主人离线收益腿=挂 {@code PlayerRefunds} 待领台账（SavedData 按 UUID 累计+登录自动补发；
 * R2-fix F-8276：原 NeoForge FakePlayerFactory 补发形态已裁——金币实物随临时对象丢弃，注释「OTC 按 UUID 记账」被 jar 实证证伪）。<b>本批修复面（判断书 T2/T4）</b>：写口收紧——
 * {@link #canPlaceItem} 恒 false+{@link #setItem} 拒外部写入（T2/F-9158：漏斗插入启动
 * 配送/合并少付/失败清格三症状一处覆写全关）；owner==null 臂补退袋（先弹后清）；
 * NBT 判型族收口（T4/F-9159+F-9160+F-8278+F-8288：Prestige 精确 TAG_INT+越界拒收回落默认
 *（PRESTIGE_CAP，非钳制——F-8286 订正）/delivery_pos TAG_COMPOUND+x/z TAG_INT/upgradeLevel
 * 精确 TAG_INT+越界拒收/Items+三数组+MachinePositions+OwnerUUIDs 四族精确判型+错型 WARN
 *（F-8288）/load 尾「有物无计时或无收益」重初始化臂/totalDeliveryTimes 归零）。
 * 其余（Container 读面/tick 计时/结算/findNearbyStation 区块遍历）=原样直迁。</p>
 */
public class JiuhuStationBlockEntity extends BlockEntity implements Container {

    /** V5 换形⑦：类内自建 logger（本仓形态先例=行为/桥件类 mrb/&lt;ClassName&gt;）。 */
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/JiuhuStation");

    public static final int SLOT_COUNT = 5;
    public static final String TAG_ITEMS = "Items";
    public static final String TAG_DELIVERY_TIMES = "DeliveryTimes";
    public static final String TAG_TOTAL_DELIVERY_TIMES = "TotalDeliveryTimes";
    public static final String TAG_BASE_PROFITS = "BaseProfits";

    private final ItemStack[] items = new ItemStack[SLOT_COUNT];
    private final int[] deliveryTimes = new int[SLOT_COUNT]; // 剩余配送时间（tick）
    private final int[] totalDeliveryTimes = new int[SLOT_COUNT]; // 总配送时间（tick），用于进度计算
    private final int[] baseProfits = new int[SLOT_COUNT]; // 基础收益
    // 每个槽位独立的归属信息：避免多个外卖袋先后放入时互相覆盖，
    // 导致所有配送都把收益算给最后一个放入袋子的女仆主人
    private final BlockPos[] machinePositions = new BlockPos[SLOT_COUNT]; // 各槽关联打单机
    private final java.util.UUID[] ownerUuids = new java.util.UUID[SLOT_COUNT]; // 各槽女仆主人UUID（结算收益用）
    private final java.util.UUID[] maidUuids = new java.util.UUID[SLOT_COUNT]; // 各槽放入外卖袋的女仆UUID

    // 速递站自身等级：手持 OTC 升级装置右键速递站升级，持久化，决定配送速度与手续费。
    // 不再反射关联打单机取等级（速递站并未绑定打单机，旧逻辑永远取到 0 级）。
    private int upgradeLevel = 0;
    public static final String TAG_UPGRADE_LEVEL = "UpgradeLevel";
    /** F-8278 上界闸（F-8286 订正：越界拒收回落默认 10，非钳制——OTC OrderGenerator.calculateCoin 默认配置合法 Prestige=个位数~低百位〔反编译实证 OrderGenerator:324-348+ModConfig:52-58〕，越界臂只命中伪造/坏档；钳制会把伪造数据付到 0.6×CAP 满帽，拒收回落才是防作弊侧正确形态。config 篡改面不做兼容——shortcut: 服主显式改倍率/baseCoin 使合法单>10000 会被本闸误伤，出现该服形态时再议 CAP 口径，挂台账遗留清单随批清偿）。 */
    private static final int PRESTIGE_CAP = 10_000;

    public static final String TAG_OWNER_UUIDS = "OwnerUUIDs";
    public static final String TAG_MACHINE_POSITIONS = "MachinePositions";
    public static final String TAG_MAID_UUIDS = "MaidUuids";

    /** 垂直扫描半径常量（V4.1 PerformanceConfig.scanRangeV 默认值 16；键面随 0.4 配置族退役，shortcut: 若真机出现跨层布局需求再议配置键）。 */
    public static final int SCAN_RANGE_V = 16;

    public JiuhuStationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.JIUHU_STATION.get(), pos, state);
        for (int i = 0; i < SLOT_COUNT; i++) {
            items[i] = ItemStack.EMPTY;
            deliveryTimes[i] = 0;
            baseProfits[i] = 0;
        }
    }

    // ========== Container 接口 ==========
    @Override
    public int getContainerSize() { return SLOT_COUNT; }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return ItemStack.EMPTY;
        return items[slot];
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot < 0 || slot >= SLOT_COUNT) return ItemStack.EMPTY;
        // 速递站的格子是只读的，玩家不能手动拿取——removeItem 恒返 EMPTY=不可手取；
        // 女仆放袋=addDeliveryBag 直写 items[]（T2/F-9158 订正：旧注释「女仆放入时需要调用
        // setItem」失真——setItem 已收紧为拒外部写入）
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        // T2/F-9158：写口对外全关——对一切外部自动化（漏斗/发射器/第三方 Container 适配器）
        // =只读。闸位=vanilla 漏斗 canPlaceItemInContainer 先问本闸再走空槽/合并两臂
        // （HopperBlockEntity:298-302 一处覆写全关）；静默拒绝=vanilla 原生语义（furnace
        // canPlaceItem 拒收即静默），非「本应成功的操作被掩盖」——漏斗每 8t 重试按次记日志=
        // 假警族（R22），可观测面由钉STATION-WRITE 承担（删覆写即红）。
        return false;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        // T2/F-9158 纵深防御：外部 Container 写入到此即拒绝（items 不写、不 initDelivery、
        // 槽未变不 setChanged）；女仆放袋走 {@link #addDeliveryBag} 直写 items[]——
        // 本方法零内部生产调用（grep 实证）。
        if (slot < 0 || slot >= SLOT_COUNT) return;
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.level.getBlockEntity(this.worldPosition) != this) return false;
        return player.distanceToSqr((double)this.worldPosition.getX() + 0.5, (double)this.worldPosition.getY() + 0.5, (double)this.worldPosition.getZ() + 0.5) <= 64.0;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            items[i] = ItemStack.EMPTY;
            deliveryTimes[i] = 0;
            totalDeliveryTimes[i] = 0;
            baseProfits[i] = 0;
            machinePositions[i] = null;
            ownerUuids[i] = null;
            maidUuids[i] = null;
        }
    }

    // ========== 配送逻辑 ==========

    /**
     * 女仆放入外卖袋时调用，初始化配送计时
     * @param stack 外卖袋
     * @param machinePos 关联的打单机位置
     * @param ownerUuid 女仆主人的UUID（用于收益）
     */
    public boolean addDeliveryBag(ItemStack stack, @Nullable BlockPos machinePos, @Nullable java.util.UUID ownerUuid,
                                  @Nullable java.util.UUID maidUuid) {
        // 找空格子
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (items[i].isEmpty()) {
                items[i] = stack.copy();
                this.machinePositions[i] = machinePos;
                this.ownerUuids[i] = ownerUuid;
                this.maidUuids[i] = maidUuid;
                initDelivery(i, stack, machinePos);
                setChanged();
                // 同步数据到客户端（GUI/BER 消费面=呈现批，同步链保留）
                if (level != null && !level.isClientSide) {
                    level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
                }
                return true;
            }
        }
        return false; // 已满
    }

    /**
     * 检查是否有空格子
     */
    public boolean hasEmptySlot() {
        for (ItemStack stack : items) {
            if (stack.isEmpty()) return true;
        }
        return false;
    }

    public int getUpgradeLevel() { return upgradeLevel; }

    /**
     * 手持 OTC 升级装置右键速递站：消耗 1 个升级装置，速递站等级 +1。
     * 满级时不消耗、仅提示。等级决定配送速度与手续费。
     * @return true 表示本次右键被升级流程处理（调用方应返回成功、不再打开界面）
     */
    public boolean tryUpgrade(Player player, InteractionHand hand) {
        if (level == null || level.isClientSide) return false;
        ItemStack box = player.getItemInHand(hand);

        int maxLevel = GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get();
        if (upgradeLevel >= maxLevel) {
            player.displayClientMessage(Component.translatable("message.business.jiuhu.max_level", maxLevel)
                    .withStyle(ChatFormatting.YELLOW), true);
            return true; // 拦截右键，不打开界面、不消耗
        }

        upgradeLevel++;

        // 升级反馈：云屑粒子 + 锻造台/经验音效（与 OTC 升级装置 finishUpgrade 风格一致）
        double x = this.worldPosition.getX() + 0.5;
        double y = this.worldPosition.getY() + 0.75;
        double z = this.worldPosition.getZ() + 0.5;
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.CLOUD, x, y, z, 28, 0.35, 0.35, 0.35, 0.025);
        }
        level.playSound(null, this.worldPosition, SoundEvents.ANVIL_USE,
                SoundSource.BLOCKS, 0.55f, 1.45f);
        level.playSound(null, this.worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.BLOCKS, 0.45f, 1.8f);

        // 创造模式不消耗，生存消耗 1 个升级装置
        if (!player.getAbilities().instabuild) {
            box.shrink(1);
        }

        player.displayClientMessage(Component.translatable("message.business.jiuhu.upgraded", upgradeLevel)
                .withStyle(ChatFormatting.GOLD), true);

        setChanged();
        BlockState curState = getBlockState();
        level.sendBlockUpdated(this.worldPosition, curState, curState, 3);
        return true;
    }

    /**
     * 初始化配送计时（T4/F-9159：NBT 读面精确判型——错型/缺键一律 WARN 落默认，
     * 禁截断装正常；customerPos 死变量裁除〔声明/赋值零读取——删除优于新增〕）。
     */
    private void initDelivery(int slot, ItemStack stack, @Nullable BlockPos machinePos) {
        try {
            // 外卖袋 NBT 快照（DataCompat.copy 直调——OrderTranslator/SettlementGateway 同形；
            // 袋 NBT=15 键白名单含 delivery_pos 子键+Prestige，WP5-R1fix T3 javap 实证）
            CompoundTag tag = DataCompat.copy(stack);

            int deliveryDist = 50; // 默认距离50格
            int profit = 10; // 默认收益

            if (tag == null) {
                // T4：无 CUSTOM_DATA=异常输入，响面（原静默走默认值装正常）
                LOGGER.warn("酒狐速递站: 外卖袋无自定义数据（CUSTOM_DATA 缺席），按默认距离/收益计（slot={}）", slot);
            } else {
                // 读取顾客坐标（字段名是delivery_pos，CompoundTag包含x和z）——T4：TAG_COMPOUND
                // 外层闸+x/z TAG_INT 内层双判（错型/缺一→WARN+默认，原 contains+getInt 静默截断装默认）
                if (tag.contains("delivery_pos", Tag.TAG_COMPOUND)) {
                    CompoundTag posTag = tag.getCompound("delivery_pos");
                    if (posTag.contains("x", Tag.TAG_INT) && posTag.contains("z", Tag.TAG_INT)) {
                        int cx = posTag.getInt("x");
                        int cz = posTag.getInt("z");
                        // 计算配送站到顾客的x、z距离
                        int dx = Math.abs(cx - this.worldPosition.getX());
                        int dz = Math.abs(cz - this.worldPosition.getZ());
                        deliveryDist = dx + dz; // 曼哈顿距离
                    } else {
                        LOGGER.warn("酒狐速递站: 外卖袋 delivery_pos.x/z 缺失或错型（需 TAG_INT），使用默认距离 {} 格（slot={}）", deliveryDist, slot);
                    }
                } else {
                    LOGGER.warn("酒狐速递站: 外卖袋中没有delivery_pos字段，使用默认距离 {} 格（slot={}）", deliveryDist, slot);
                }

                // 读取收益（字段名是Prestige，不是profit）——F-8278：精确 TAG_INT+越界拒收回落默认 10
                //（F-8286 订正：非钳制——防伪造数据付满帽，详见 PRESTIGE_CAP javadoc；
                //原 TAG_ANY_NUMERIC+getInt=Double/Float 跨型静默截断，类注释承诺与实现漂移）
                if (tag.contains("Prestige", Tag.TAG_INT)) {
                    int raw = tag.getInt("Prestige");
                    if (raw >= 0 && raw <= PRESTIGE_CAP) {
                        profit = raw;
                    } else {
                        LOGGER.warn("酒狐速递站: 外卖袋 Prestige 越界（{} ∉ [0,{}]），使用默认收益 {}（slot={}）", raw, PRESTIGE_CAP, profit, slot);
                    }
                } else if (tag.contains("Prestige")) {
                    LOGGER.warn("酒狐速递站: 外卖袋 Prestige 字段错型（非数值），使用默认收益 {}（slot={}）", profit, slot);
                } else {
                    LOGGER.warn("酒狐速递站: 外卖袋中没有Prestige字段，使用默认收益 {}（slot={}）", profit, slot);
                }
            }

            // 速递站自身等级（用 OTC 升级装置右键升级，持久化），不再反射关联打单机取等级。
            int levelForStats = this.upgradeLevel;

            // 计算配送时间：距离 / 速度（GlobalConfig takeout 节按次读）
            int speed = GlobalConfig.TAKEOUT_BASE_DELIVERY_SPEED.get() + levelForStats * GlobalConfig.TAKEOUT_SPEED_PER_LEVEL.get();
            int deliverySeconds = Math.max(GlobalConfig.TAKEOUT_MIN_DELIVERY_SECONDS.get(),
                    Math.min(GlobalConfig.TAKEOUT_MAX_DELIVERY_SECONDS.get(), deliveryDist / speed));
            deliveryTimes[slot] = deliverySeconds * 20;
            totalDeliveryTimes[slot] = deliverySeconds * 20;

            // 计算手续费和实际收益
            double fee = Math.max(GlobalConfig.TAKEOUT_MIN_FEE.get(),
                    GlobalConfig.TAKEOUT_BASE_FEE.get() - levelForStats * GlobalConfig.TAKEOUT_FEE_PER_LEVEL.get());
            baseProfits[slot] = Math.max(1, (int)Math.floor(profit * (1.0 - fee)));

        } catch (Exception e) {
            LOGGER.error("酒狐速递站: initDelivery错误", e);
            deliveryTimes[slot] = GlobalConfig.TAKEOUT_MIN_DELIVERY_SECONDS.get() * 20;
            totalDeliveryTimes[slot] = GlobalConfig.TAKEOUT_MIN_DELIVERY_SECONDS.get() * 20;
            baseProfits[slot] = 1;
        }
    }

    /**
     * 获取配送进度（0-1）
     */
    public float getDeliveryProgress(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return 0;
        if (items[slot].isEmpty() || totalDeliveryTimes[slot] <= 0) return 0;
        if (deliveryTimes[slot] <= 0) return 1.0f; // 已完成
        return 1.0f - ((float)deliveryTimes[slot] / (float)totalDeliveryTimes[slot]);
    }

    /**
     * 获取总配送时间（秒）
     */
    public int getTotalSeconds(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return 0;
        return totalDeliveryTimes[slot] / 20;
    }

    /**
     * 获取剩余配送时间（秒）
     */
    public int getRemainingSeconds(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return 0;
        return deliveryTimes[slot] / 20;
    }

    /**
     * 获取实际收益
     */
    public int getActualProfit(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return 0;
        return baseProfits[slot];
    }

    /**
     * 结算配送完成的订单（收益=OTC 硬币直发女仆主人——wiki 0.5.8⑧ 差异面，
     * 不经店账本；主人离线经 PlayerRefunds 待领台账（SavedData 按 UUID 累计+登录自动补发））。
     */
    private void completeDelivery(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        ItemStack stack = items[slot];
        if (stack.isEmpty()) return;

        int profit = baseProfits[slot];
        java.util.UUID owner = ownerUuids[slot];

        // 用"放入该外卖袋的女仆主人"UUID结算（每槽独立，互不覆盖）。
        // 主人在线直接发（giveCoinsLongSafe 护栏，实发数观测）；主人离线全额挂 PlayerRefunds
        // 待领台账，登录自动补发。
        if (level != null && !level.isClientSide && owner != null && level.getServer() != null) {
            ServerPlayer online = level.getServer().getPlayerList().getPlayer(owner);
            PlayerRefunds refunds = PlayerRefunds.get(level.getServer());
            if (online != null) {
                // 离线/在线统一护栏：giveCoinsLongSafe 单块抛=ERROR 留痕+返回已发数额，不再外抛
                //（F-8277 已知 thrower 病灶除根；外层 tick 级 Throwable 兜底仍留——F-8287：PlayerRefunds.get/refund 等腿无独立收口，兜底防新 thrower 复发崩服）
                long given = SettlementGateway.giveCoinsLongSafe(online, profit);
                if (given < profit) {
                    // 差额即时补发（refund 内护栏；残余挂待领台账登录自动补发；只传差额，幂等无双发）
                    refunds.refund(level.getServer(), owner, null, (int) (profit - given));
                    LOGGER.warn("酒狐速递站: 在线主人配送费部分发放，差额即时补发（refund 内护栏；残余挂待领台账登录自动补发）: owner={} profit={} given={}", owner, profit, given);
                }
                if (given > 0) {
                    // F-8285：播报按实发数（given）非应付数（profit）——F-8250「消息按实发——禁谎报」纪律收口；
                    // 部分发放时 PlayerRefunds 差额腿另行按其实发数播报，两条合计=实得
                    online.displayClientMessage(Component.translatable(
                            "message.ordertocook.order_complete", given).withStyle(ChatFormatting.GOLD), false);
                }
            } else {
                // F-8276：离线主人全额挂 PlayerRefunds 待领台账（SavedData 持久化+登录补发，
                // 原「FakePlayer 同 UUID 补发=OTC 按 UUID 记账」注释被 jar 实证证伪——金币实物随对象丢弃）
                refunds.refund(level.getServer(), owner, null, profit);
                LOGGER.info("酒狐速递站: 主人离线，配送费 {} 已挂待领台账（owner={}，登录自动补发）", profit, owner);
            }
        } else if (level != null && !level.isClientSide && owner == null) {
            // F-211 + T2/F-9158：owner null（放入时女仆无主人）不再静默清格——袋退回
            // （先弹后清：popResource 按引用内容弹出实体，clearDeliverySlot 再清槽；
            // 外部写口已关=退袋不会被漏斗回插，无循环）。「清格前退袋」=守恒（R13）。
            Block.popResource(level, this.worldPosition, stack);
            LOGGER.warn("酒狐速递站: 槽位 {} 的外卖袋无主人归属，收益 {} 未发放，外卖袋退回", slot, profit);
        } else if (level != null && !level.isClientSide && owner != null) {
            // F-8294：三分支穷尽补臂（owner!=null 且 server==null=发放/挂账双不可达防御深度态，
            // 原直落清格=袋与收益无声销毁零日志）——对称 owner==null 臂袋退回（R26 镜像同判据；
            // ServerLevel.getServer() 结构性恒非空〔R4 验真四重证据〕，本臂=防御深度可见化）
            Block.popResource(level, this.worldPosition, stack);
            LOGGER.warn("酒狐速递站: 槽位 {} 结算面 server 不可达（防御深度态），收益 {} 未发放，外卖袋退回", slot, profit);
        }

        // 清空格子及其归属
        clearDeliverySlot(slot);
    }

    /** 抽取清空逻辑（复用） */
    private void clearDeliverySlot(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        items[slot] = ItemStack.EMPTY;
        deliveryTimes[slot] = 0;
        totalDeliveryTimes[slot] = 0;
        baseProfits[slot] = 0;
        machinePositions[slot] = null;
        ownerUuids[slot] = null;
        maidUuids[slot] = null;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    // ========== Tick ==========
    // 配送进度向客户端同步的间隔（tick）。配送计时每tick推进，但整格NBT同步从每tick降到每5tick（4Hz）：
    // 进度条按整数秒显示，0.25秒一跳视觉无差异，却把同步包与getUpdateTag序列化开销降到约1/5。
    private static final long SYNC_INTERVAL = 5L;

    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T blockEntity) {
        if (!(blockEntity instanceof JiuhuStationBlockEntity station)) return;
        if (level.isClientSide) return;

        long gt = level.getGameTime();

        boolean delivering = false; // 本tick是否有外卖袋正在配送
        boolean completed = false;  // 本tick是否有订单刚好结算（结算当刻必须立即同步一次）
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!station.items[i].isEmpty() && station.deliveryTimes[i] > 0) {
                station.deliveryTimes[i]--;
                delivering = true;
                if (station.deliveryTimes[i] <= 0) {
                    try {
                        station.completeDelivery(i); // 内部已 setChanged()
                        completed = true;
                    } catch (Throwable t) {
                        // F-8287：tick 级兜底护栏——:383 已知 thrower（giveCoinsLongSafe）之外，
                        // PlayerRefunds.get/refund（SavedData 装载+发放+消息）等腿无独立收口，
                        // 异常沿区块 ticker 上抛=崩服级；此处截断+强制清槽防「计时已减 0=永久卡槽」。
                        // 清槽=袋与收益数据丢弃（支付状态未知禁重投防双付，币守恒优先于物守恒）。
                        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                                level.dimension().location().toString(), pos.asLong()) + "|station-settle-crash",
                                gt, 1200L)) {
                            LOGGER.error("酒狐速递站: 槽位 {} 结算异常（tick 兜底接管，强制清槽），弃袋防双付", i, t);
                        }
                        try {
                            station.clearDeliverySlot(i);
                        } catch (Throwable t2) {
                            // F-8294 残余抛出面：clearDeliverySlot 的 setChanged/sendBlockUpdated 同步腿
                            // 在 catch 体内再抛=崩 tick 一次（字段已先清不卡槽——R4 验真）——内层截断可见
                            if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                                    level.dimension().location().toString(), pos.asLong()) + "|station-clear-crash",
                                    gt, 1200L)) {
                                LOGGER.error("酒狐速递站: 槽位 {} 兜底清槽同步腿异常（字段已清不卡槽，同步残余弃）", i, t2);
                            }
                        }
                    }
                }
            }
        }

        // 计时推进期间落盘标记也降到每5tick一次（结算当刻 completeDelivery 已自行 setChanged）
        if (delivering && gt % SYNC_INTERVAL == 0L) {
            station.setChanged();
        }
        // 向客户端同步：结算当刻强制一次，其余配送中按5tick节奏；保证结算/放入不丢包
        boolean shouldSync = completed || (delivering && gt % SYNC_INTERVAL == 0L);
        if (shouldSync) {
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    // ========== NBT（1.21.1 形态：loadAdditional/saveAdditional 带 HolderLookup.Provider）==========
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        // F-8278：upgradeLevel 精确 TAG_INT+越界拒收（伪造等级不给白嫖——越界按 0 级与错型臂同默认；
        // 原 TAG_ANY_NUMERIC+getInt=Double/Long 跨型静默截断/饱和装正常）
        if (tag.contains(TAG_UPGRADE_LEVEL, Tag.TAG_INT)) {
            int raw = tag.getInt(TAG_UPGRADE_LEVEL);
            int maxLevel = GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get();
            if (raw >= 0 && raw <= maxLevel) {
                this.upgradeLevel = raw;
            } else {
                LOGGER.warn("酒狐速递站: UpgradeLevel 越界（{} ∉ [0,{}]），按 0 级处理", raw, maxLevel);
                this.upgradeLevel = 0;
            }
        } else if (tag.contains(TAG_UPGRADE_LEVEL)) {
            LOGGER.warn("酒狐速递站: UpgradeLevel 字段错型（非数值），按 0 级处理");
            this.upgradeLevel = 0;
        } else {
            this.upgradeLevel = 0;
        }
        // F-8288：Items 外层精确闸——TAG_LIST 闸内取 getList；错型 WARN（五槽外卖袋按空载处理，
        // 袋面数据丢失可见）；缺键静默空载（新站空载合法，对齐 UpgradeLevel 缺键静默先例）
        ListTag itemsList;
        if (tag.contains(TAG_ITEMS, Tag.TAG_LIST)) {
            itemsList = tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
        } else if (tag.contains(TAG_ITEMS)) {
            LOGGER.warn("酒狐速递站: Items 字段错型（非列表），五槽外卖袋按空载处理（袋面数据丢失可见）");
            itemsList = new ListTag();
        } else {
            itemsList = new ListTag();
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            items[i] = ItemStack.EMPTY;
            deliveryTimes[i] = 0;
            totalDeliveryTimes[i] = 0; // T4/F-9160：reset 循环补齐（原漏 totalDeliveryTimes——坏档「有物无计时」永久卡槽面）
            baseProfits[i] = 0;
        }
        for (int i = 0; i < itemsList.size() && i < SLOT_COUNT; i++) {
            CompoundTag itemTag = itemsList.getCompound(i);
            // F-9354：条目级 Slot 精确判型——非数值型错型 getByte 恒返 0=槽 0 翻转覆盖面（袋面
            // 错位丢失可见），错型条目跳过+WARN；数值型错型（int 等）经 getByte 数值族通道正确
            // 往返，不告警（订正口径）。load 路径无 gameTime 上下文不节流（既有知情取舍先例）。
            if (!itemTag.contains("Slot", Tag.TAG_ANY_NUMERIC)) {
                LOGGER.warn("酒狐速递站: Items 条目 {} Slot 键错型（需数值型），该条目按缺失处理", i);
                continue;
            }
            int slot = itemTag.getByte("Slot");
            if (slot >= 0 && slot < SLOT_COUNT) {
                items[slot] = ItemStack.parseOptional(provider, itemTag);
            }
        }
        if (tag.contains(TAG_DELIVERY_TIMES, Tag.TAG_INT_ARRAY)) {
            int[] times = tag.getIntArray(TAG_DELIVERY_TIMES);
            for (int i = 0; i < times.length && i < SLOT_COUNT; i++) {
                deliveryTimes[i] = times[i];
            }
        } else if (tag.contains(TAG_DELIVERY_TIMES)) {
            // F-8288：字段错型非 TAG_INT_ARRAY——按缺失处理（全零），有袋槽位由 load 尾重初始化兜底
            LOGGER.warn("酒狐速递站: DeliveryTimes 字段错型（非 TAG_INT_ARRAY），按缺失处理（重初始化兜底）");
        }
        if (tag.contains(TAG_TOTAL_DELIVERY_TIMES, Tag.TAG_INT_ARRAY)) {
            int[] times = tag.getIntArray(TAG_TOTAL_DELIVERY_TIMES);
            for (int i = 0; i < times.length && i < SLOT_COUNT; i++) {
                totalDeliveryTimes[i] = times[i];
            }
        } else if (tag.contains(TAG_TOTAL_DELIVERY_TIMES)) {
            LOGGER.warn("酒狐速递站: TotalDeliveryTimes 字段错型（非 TAG_INT_ARRAY），按缺失处理（进度比例丢失，重初始化兜底）");
        }
        if (tag.contains(TAG_BASE_PROFITS, Tag.TAG_INT_ARRAY)) {
            int[] profits = tag.getIntArray(TAG_BASE_PROFITS);
            for (int i = 0; i < profits.length && i < SLOT_COUNT; i++) {
                baseProfits[i] = profits[i];
            }
        } else if (tag.contains(TAG_BASE_PROFITS)) {
            LOGGER.warn("酒狐速递站: BaseProfits 字段错型（非 TAG_INT_ARRAY），按缺失处理（重初始化兜底）");
        }
        // 每槽归属（新格式：按槽位存列表）
        java.util.Map<Integer, BlockPos> machineBySlot = new java.util.HashMap<>();
        java.util.Map<Integer, java.util.UUID> ownerBySlot = new java.util.HashMap<>();
        java.util.Map<Integer, java.util.UUID> maidBySlot = new java.util.HashMap<>();
        if (tag.contains(TAG_MACHINE_POSITIONS, Tag.TAG_LIST)) {
            ListTag posList = tag.getList(TAG_MACHINE_POSITIONS, Tag.TAG_COMPOUND);
            for (int i = 0; i < posList.size(); i++) {
                CompoundTag pt = posList.getCompound(i);
                int s = pt.getByte("Slot");
                if (s >= 0 && s < SLOT_COUNT && pt.contains("x", Tag.TAG_INT) && pt.contains("y", Tag.TAG_INT) && pt.contains("z", Tag.TAG_INT)) {
                    machineBySlot.put(s, new BlockPos(pt.getInt("x"), pt.getInt("y"), pt.getInt("z")));
                }
            }
        } else if (tag.contains(TAG_MACHINE_POSITIONS)) {
            // F-8288：字段错型非列表——归属按缺失处理；条目级 x/y/z 错型静默跳过（对齐 MaidUuids 条目级形态；
            // 该数组当前为只写字段，initDelivery 的 machinePos 形参零消费，条目级不告警=知情取舍）
            LOGGER.warn("酒狐速递站: MachinePositions 字段错型（非列表），归属按缺失处理");
        }
        if (tag.contains(TAG_OWNER_UUIDS, Tag.TAG_LIST)) {
            ListTag ownerList = tag.getList(TAG_OWNER_UUIDS, Tag.TAG_COMPOUND);
            for (int i = 0; i < ownerList.size(); i++) {
                CompoundTag ot = ownerList.getCompound(i);
                // F-9354：条目级 Slot 精确判型——非数值型错型 getByte 恒返 0=槽 0 翻转面，置 -1
                // 落下方既有错型/越界 WARN 臂（归属按缺失处理）；数值型错型正确往返不告警
                int s = ot.contains("Slot", Tag.TAG_ANY_NUMERIC) ? ot.getByte("Slot") : -1;
                // F-8288：hasUUID 安全形（原 contains+getUUID——错型条目抛 IAE→loadStatic catch(Throwable)
                // →BE 丢弃站体瘫痪）。F-8293：错型条目不再静默跳过——ownerUuids=结算消费面
                //（completeDelivery 读取，owner==null→袋退回臂），归属丢失必须可见。
                // shortcut: load 路径低频（一次读档≤5 条）不节流——load 时无 gameTime 上下文，
                // 伪造静态时间戳违 F-9044 家规本体，<何时升级>=load 侧节流键批。
                if (s >= 0 && s < SLOT_COUNT && ot.hasUUID("UUID")) {
                    ownerBySlot.put((int) s, ot.getUUID("UUID"));
                } else {
                    LOGGER.warn("酒狐速递站: OwnerUUIDs 条目 {} 错型（Slot={} 越界/错型或 UUID 键错型），该槽归属按缺失处理（结算走袋退回臂）", i, s);
                }
            }
        } else if (tag.contains(TAG_OWNER_UUIDS)) {
            LOGGER.warn("酒狐速递站: OwnerUUIDs 字段错型（非列表），归属按缺失处理");
        }
        // F-9354：外层 TAG_LIST 精确判型（照 Items/MachinePositions/OwnerUUIDs 三兄弟键同形——
        // 0.3.x 抽回件判型族补全），错型 WARN 女仆归属按缺失处理
        if (tag.contains(TAG_MAID_UUIDS, Tag.TAG_LIST)) {
            ListTag maidList = tag.getList(TAG_MAID_UUIDS, Tag.TAG_COMPOUND);
            for (int i = 0; i < maidList.size(); i++) {
                CompoundTag mt = maidList.getCompound(i);
                // F-9354：条目级 Slot 精确判型——非数值型错型置 -1 落既有静默跳过臂（本臂条目级
                // 契约=无告警静默跳过，F-277 无女仆归属合法；数值型错型正确往返不告警）
                int s = mt.contains("Slot", Tag.TAG_ANY_NUMERIC) ? mt.getByte("Slot") : -1;
                if (s >= 0 && s < SLOT_COUNT && mt.hasUUID("MaidUUID")) {
                    maidBySlot.put((int) s, mt.getUUID("MaidUUID"));
                }
            }
        } else if (tag.contains(TAG_MAID_UUIDS)) {
            LOGGER.warn("酒狐速递站: MaidUUIDs 字段错型（非列表），女仆归属按缺失处理");
        }
        for (int s = 0; s < SLOT_COUNT; s++) {
            machinePositions[s] = machineBySlot.get(s);
            ownerUuids[s] = ownerBySlot.get(s);
            maidUuids[s] = maidBySlot.get(s); // F-277：无 MaidUuids 段的旧档=无女仆归属
        }
        // T4/F-9160+F-8288 收尾校验臂：「有物无计时或无收益」坏档（DeliveryTimes/BaseProfits
        // 缺失/错型→空数组/0）不再永久卡槽或到期 0 收益清格（tick 只推进 >0、removeItem 恒 EMPTY
        // 不可手取）——按袋自身 NBT 重初始化（与新鲜放入同一计算路径，非伪造数据）；进度比例丢失如实告警。
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!items[i].isEmpty() && (deliveryTimes[i] <= 0 || baseProfits[i] <= 0)) {
                LOGGER.warn("酒狐速递站: 槽位 {} 有袋无计时/无收益数据（存档缺失/错型），按袋 NBT 重初始化配送计时（进度比例丢失）", i);
                initDelivery(i, items[i], machinePositions[i]);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt(TAG_UPGRADE_LEVEL, upgradeLevel);
        ListTag itemsList = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!items[i].isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte)i);
                // 1.21.1 ItemStack 序列化（save(provider, tag) 编码进给定 tag；OTC 同族单参形态
                // save(registryLookup) 等价——两参形保留 Slot 字节写入顺序）
                items[i].save(provider, itemTag);
                itemsList.add(itemTag);
            }
        }
        tag.put(TAG_ITEMS, itemsList);
        tag.putIntArray(TAG_DELIVERY_TIMES, deliveryTimes);
        tag.putIntArray(TAG_TOTAL_DELIVERY_TIMES, totalDeliveryTimes);
        tag.putIntArray(TAG_BASE_PROFITS, baseProfits);
        // 每槽归属写为列表
        ListTag machineList = new ListTag();
        ListTag ownerList = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (machinePositions[i] != null) {
                CompoundTag pt = new CompoundTag();
                pt.putByte("Slot", (byte) i);
                pt.putInt("x", machinePositions[i].getX());
                pt.putInt("y", machinePositions[i].getY());
                pt.putInt("z", machinePositions[i].getZ());
                machineList.add(pt);
            }
            if (ownerUuids[i] != null) {
                CompoundTag ot = new CompoundTag();
                ot.putByte("Slot", (byte) i);
                ot.putUUID("UUID", ownerUuids[i]);
                ownerList.add(ot);
            }
        }
        tag.put(TAG_MACHINE_POSITIONS, machineList);
        tag.put(TAG_OWNER_UUIDS, ownerList);
        ListTag maidList = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (maidUuids[i] != null) {
                CompoundTag mt = new CompoundTag();
                mt.putByte("Slot", (byte) i);
                mt.putUUID("MaidUUID", maidUuids[i]);
                maidList.add(mt);
            }
        }
        tag.put(TAG_MAID_UUIDS, maidList);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return this.saveWithoutMetadata(provider);
    }

    // ========== 静态工具方法 ==========

    /**
     * 查找附近有空格的酒狐速递站（塞站腿=WaiterPackTask 消费点，WP6 已落）。
     * 区块级遍历：只扫描与搜索立方相交的已加载chunk（getChunkNow不强制加载），
     * 从原先逐坐标 getBlockEntity（range=24时约6万次）降到只检查几十个方块实体，结果等价。
     */
    @Nullable
    public static JiuhuStationBlockEntity findNearbyStation(Level level, BlockPos centerPos, int range) {
        if (level == null || centerPos == null) return null;

        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;
        int yHalf = SCAN_RANGE_V;

        if (level instanceof ServerLevel serverLevel) {
            int minCX = (centerPos.getX() - range) >> 4;
            int maxCX = (centerPos.getX() + range) >> 4;
            int minCZ = (centerPos.getZ() - range) >> 4;
            int maxCZ = (centerPos.getZ() + range) >> 4;
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue; // 未加载，跳过，与原立方扫描在未加载区取不到BE一致
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (!(be instanceof JiuhuStationBlockEntity station)) continue;
                        BlockPos p = be.getBlockPos();
                        int dx = Math.abs(p.getX() - centerPos.getX());
                        int dy = Math.abs(p.getY() - centerPos.getY());
                        int dz = Math.abs(p.getZ() - centerPos.getZ());
                        if (dx > range || dz > range || dy > yHalf) continue;
                        if (!station.hasEmptySlot()) continue;
                        double dist = p.distSqr(centerPos);
                        if (dist < nearestDist) {
                            nearestDist = dist;
                            nearest = p.immutable();
                        }
                    }
                }
            }
        } else {
            // 客户端或非ServerLevel兜底：保留原逐坐标立方扫描
            for (BlockPos pos : BlockPos.betweenClosed(centerPos.offset(-range, -yHalf, -range), centerPos.offset(range, yHalf, range))) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof JiuhuStationBlockEntity station) {
                    if (!station.hasEmptySlot()) continue;
                    double dist = pos.distSqr(centerPos);
                    if (dist < nearestDist) {
                        nearestDist = dist;
                        nearest = pos.immutable();
                    }
                }
            }
        }

        if (nearest != null) {
            BlockEntity be = level.getBlockEntity(nearest);
            if (be instanceof JiuhuStationBlockEntity station) {
                return station;
            }
        }
        return null;
    }
}
