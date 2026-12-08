package com.icewolf.maidrestaurant.business.adapter.block;

import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import cn.breezeth.ordertocook.util.CoinUtils;
import cn.breezeth.ordertocook.util.DataCompat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 酒狐速递站方块实体：5 槽外卖袋容器+配送计时 tick+到点自动结算（配送费结算给女仆主人，
 * wiki 0.5.8⑧ 与店账本三分录并存的差异面——不经本模组三截断面）。
 *
 * <p>V4.1 冻结树直迁换形（R10 首发）：①包位 business.block.entity→本包；②TakeoutConfig
 * 独立 toml 8 键退役→{@link GlobalConfig} takeout 节（ConfigValue 按次读，define 层单源）；
 * ③DataCompat/CoinUtils 反射→直调（SettlementGateway/OrderTranslator 直 import 先例——
 * V4.1 反射 catch 兜底臂随之消亡，NBT 读面异常兜底保留=错误必须响）；④收益进女仆包腿
 * （V4.1 钱包面）=V5 无 maid 钱包面裁除；⑤落袋补货触发腿（V4.1 桥钩）=V5 补货驱动改行为腿
 * （WaiterRestockTask，WP6 已落）裁除；⑥GUI 菜单供给方法（V4.1 速递站界面面）=
 * GUI 缓建裁除（shortcut: 呈现批落位时恢复）；⑦旧档迁移腿（V4.1 单值 owner/machine 腿）
 * =存档不兼容〔2026-11-26 用户裁〕裁除；⑧perf 调试计数腿（TaskManager/PerformanceConfig
 * 退役）裁除；⑨logger=类内自建 mrb/JiuhuStation（本仓形态先例，V4.1 引用主类 public
 * LOGGER——V5 主类 private）。其余（Container 面/tick 计时/结算/NBT 往返/findNearbyStation）
 * =原样直迁。</p>
 *
 * <p>WP7-R2fix 写面收紧（F-9158）：canPlaceItem 恒 false+setItem 拒外部写=本 BE 对
 * 漏斗/第三方 Container 适配只读（vanilla furnace 拒收同语义，静默拒绝免按次假警=R22）；
 * 女仆放袋=addDeliveryBag 直写 items[]（setItem 零内部调用点 grep 实证）；
 * completeDelivery owner==null 臂=收益未发放外卖袋退回（popResource），不再静默清格。</p>
 */
public class JiuhuStationBlockEntity extends BlockEntity implements Container {

    /** V5 换形⑨：类内自建 logger（本仓形态先例=行为/桥件类 mrb/<ClassName>；V4.1 引用主类 public LOGGER——V5 主类 LOGGER=private）。 */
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
        ItemStack stack = items[slot];
        if (stack.isEmpty()) return ItemStack.EMPTY;
        // 速递站的格子是只读的，玩家/漏斗都不能拿取（恒返 EMPTY）
        // 女仆放入走 addDeliveryBag 直写 items[]（不经 setItem/removeItem——F-9158 写面收紧）
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        // F-9158 写面收紧：外部 Container 写入（漏斗/适配器）一律拒绝——items[slot] 不写、
        // 不 initDelivery、槽未变不标脏；女仆放袋=addDeliveryBag（setItem 零内部调用点 grep 实证）
        if (slot < 0 || slot >= SLOT_COUNT) return;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        // F-9158 写面收紧：外部自动化写入全关（vanilla furnace 拒收同语义——漏斗空槽臂与
        // 合并 grow 臂皆先过 canPlaceItem 闸，一处覆写关闭两臂）
        return false;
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
    public boolean tryUpgrade(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (level == null || level.isClientSide) return false;
        ItemStack box = player.getItemInHand(hand);

        int maxLevel = GlobalConfig.TAKEOUT_MAX_UPGRADE_LEVEL.get();
        if (upgradeLevel >= maxLevel) {
            player.displayClientMessage(Component.translatable("message.business.jiuhu.max_level", maxLevel)
                    .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            return true; // 拦截右键，不打开界面、不消耗
        }

        upgradeLevel++;

        // 升级反馈：云屑粒子 + 锻造台/经验音效（与 OTC 升级装置 finishUpgrade 风格一致）
        double x = this.worldPosition.getX() + 0.5;
        double y = this.worldPosition.getY() + 0.75;
        double z = this.worldPosition.getZ() + 0.5;
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, x, y, z, 28, 0.35, 0.35, 0.35, 0.025);
        }
        level.playSound(null, this.worldPosition, net.minecraft.sounds.SoundEvents.ANVIL_USE,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.55f, 1.45f);
        level.playSound(null, this.worldPosition, net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.45f, 1.8f);

        // 创造模式不消耗，生存消耗 1 个升级装置
        if (!player.getAbilities().instabuild) {
            box.shrink(1);
        }

        player.displayClientMessage(Component.translatable("message.business.jiuhu.upgraded", upgradeLevel)
                .withStyle(net.minecraft.ChatFormatting.GOLD), true);

        setChanged();
        BlockState curState = getBlockState();
        level.sendBlockUpdated(this.worldPosition, curState, curState, 3);
        return true;
    }

    /**
     * 初始化配送计时
     */
    private void initDelivery(int slot, ItemStack stack, @Nullable BlockPos machinePos) {
        try {
            // 外卖袋 NBT 快照（DataCompat.copy 直调——OrderTranslator/SettlementGateway 同形；
            // 袋 NBT=15 键白名单含 delivery_pos 子键+Prestige，WP5-R1fix T3 javap 实证）
            CompoundTag tag = DataCompat.copy(stack);

            int deliveryDist = 50; // 默认距离50格
            int profit = 10; // 默认收益

            if (tag != null) {
                // 读取顾客坐标（字段名是delivery_pos，CompoundTag包含x和z；F-9159 判型族——
                // contains 带类型闸+缺键/错型 WARN，禁裸 getInt 截断装正常）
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
                        LOGGER.warn("酒狐速递站: 外卖袋 delivery_pos 缺 x/z 或类型不符，使用默认距离 {} 格", deliveryDist);
                    }
                } else {
                    LOGGER.warn("酒狐速递站: 外卖袋中没有delivery_pos字段，使用默认距离 {} 格", deliveryDist);
                }

                // 读取收益（字段名是Prestige，不是profit；F-9159——TAG_ANY_NUMERIC 闸+错型 WARN）
                if (tag.contains("Prestige", CompoundTag.TAG_ANY_NUMERIC)) {
                    ShopLedger.warnFloatTruncation(tag, "Prestige", "jiuhu.bag");
                    profit = tag.getInt("Prestige");
                } else {
                    LOGGER.warn("酒狐速递站: 外卖袋中没有Prestige字段或类型不符，使用默认收益 {}", profit);
                }
            } else {
                LOGGER.warn("酒狐速递站: 外卖袋 NBT 快照为 null（DataCompat 返回空），距离/收益按默认值处理");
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
     * 不经店账本；主人离线用同 UUID FakePlayer 补发）。
     */
    private void completeDelivery(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        ItemStack stack = items[slot];
        if (stack.isEmpty()) return;

        int profit = baseProfits[slot];
        java.util.UUID owner = ownerUuids[slot];

        // 用"放入该外卖袋的女仆主人"UUID结算（每槽独立，互不覆盖）。
        // 主人在线直接发；主人离线时用同一UUID的FakePlayer补发，OTC金币按UUID记账，主人上线后到账。
        if (level != null && !level.isClientSide && owner != null && level.getServer() != null) {
            net.minecraft.server.level.ServerPlayer online = level.getServer().getPlayerList().getPlayer(owner);
            net.minecraft.world.entity.player.Player payee = online;
            if (payee == null && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                try {
                    payee = net.minecraftforge.common.util.FakePlayerFactory.get(
                            serverLevel, new com.mojang.authlib.GameProfile(owner, "MaidOwner"));
                } catch (Throwable t) {
                    LOGGER.error("酒狐速递站: 创建离线主人FakePlayer失败", t);
                }
            }
            if (payee != null) {
                // OTC CoinUtils 直调（SettlementGateway giveCoinsLongSafe 同源 API 面；
                // 参数是 Player 不是 ServerPlayer，FakePlayer 也可）
                CoinUtils.giveCoins(payee, profit);
                // 仅在线主人发可见提示（复用OTC原版翻译键 message.ordertocook.order_complete）
                if (online != null) {
                    online.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                            "message.ordertocook.order_complete", profit).withStyle(net.minecraft.ChatFormatting.GOLD), false);
                }
            } else {
                LOGGER.warn("酒狐速递站: 找不到主人 {} 且无法补发，收益未发放", owner);
            }
        } else if (level != null && !level.isClientSide && owner == null) {
            // F-211+F-9158：owner null（放入时女仆无主人）不再静默清格——外卖袋退回地面
            // （先弹后清：弹的是 items[slot] 引用内容，clearDeliverySlot 清槽后引用仍有效）
            Block.popResource(level, this.worldPosition, stack);
            LOGGER.warn(
                "酒狐速递站: 槽位 {} 的外卖袋无主人归属，收益 {} 未发放，外卖袋退回", slot, profit);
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
                    station.completeDelivery(i); // 内部已 setChanged()
                    completed = true;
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

    // ========== NBT ==========
    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(TAG_UPGRADE_LEVEL, Tag.TAG_ANY_NUMERIC)) {
            ShopLedger.warnFloatTruncation(tag, TAG_UPGRADE_LEVEL, "jiuhu.load");
            this.upgradeLevel = tag.getInt(TAG_UPGRADE_LEVEL);
        } else {
            if (tag.contains(TAG_UPGRADE_LEVEL)) {
                LOGGER.warn("酒狐速递站: UpgradeLevel 键类型不符，按 0 处理");
            }
            this.upgradeLevel = 0;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            items[i] = ItemStack.EMPTY;
            deliveryTimes[i] = 0;
            totalDeliveryTimes[i] = 0; // F-9160：原 reset 循环漏此数组——半写档「有物无计时」面
            baseProfits[i] = 0;
        }
        // WP7-R3fix U3/F-9170：TAG_LIST 闸——getList 键类型不符静默返空表（javap 实证），
        // 整箱外卖袋丢失必须可见（对照挂单夹 Order 键 WARN 先例；键缺=存档本无，非损失不警）
        if (tag.contains(TAG_ITEMS, Tag.TAG_LIST)) {
            ListTag itemsList = tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < itemsList.size() && i < SLOT_COUNT; i++) {
                CompoundTag itemTag = itemsList.getCompound(i);
                int slot = itemTag.getByte("Slot");
                if (slot >= 0 && slot < SLOT_COUNT) {
                    items[slot] = ItemStack.of(itemTag);
                }
            }
        } else {
            if (tag.contains(TAG_ITEMS)) {
                LOGGER.warn("酒狐速递站: Items 键类型不符，整箱外卖袋丢失");
            }
        }
        // WP7-R4fix T2/F-9179：TAG_INT_ARRAY 闸——getIntArray 键缺失或错型一律静默空数组
        // （javap 实证），三腿同构镜像四列表闸既有形态；键缺=存档本无不警（R22 口径），
        // 错型分句 WARN 明后果（R26 文案按消费点）
        if (tag.contains(TAG_DELIVERY_TIMES, Tag.TAG_INT_ARRAY)) {
            int[] times = tag.getIntArray(TAG_DELIVERY_TIMES);
            for (int i = 0; i < times.length && i < SLOT_COUNT; i++) {
                deliveryTimes[i] = times[i];
            }
        } else {
            if (tag.contains(TAG_DELIVERY_TIMES)) {
                LOGGER.warn("酒狐速递站: DeliveryTimes 键类型不符，计时丢失（有物槽位由自愈臂重初始化）");
            }
        }
        if (tag.contains(TAG_TOTAL_DELIVERY_TIMES, Tag.TAG_INT_ARRAY)) {
            int[] times = tag.getIntArray(TAG_TOTAL_DELIVERY_TIMES);
            for (int i = 0; i < times.length && i < SLOT_COUNT; i++) {
                totalDeliveryTimes[i] = times[i];
            }
        } else {
            if (tag.contains(TAG_TOTAL_DELIVERY_TIMES)) {
                LOGGER.warn("酒狐速递站: TotalDeliveryTimes 键类型不符，进度基线丢失（有物槽位由自愈臂重初始化）");
            }
        }
        if (tag.contains(TAG_BASE_PROFITS, Tag.TAG_INT_ARRAY)) {
            int[] profits = tag.getIntArray(TAG_BASE_PROFITS);
            for (int i = 0; i < profits.length && i < SLOT_COUNT; i++) {
                baseProfits[i] = profits[i];
            }
        } else {
            if (tag.contains(TAG_BASE_PROFITS)) {
                LOGGER.warn("酒狐速递站: BaseProfits 键类型不符，收益基线丢失（有物槽位由自愈臂重初始化）");
            }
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
                // WP7-R3fix U3/F-9170：三键加型——错型条目跳过=归属缺失（同缺键臂语义），不静默装 0 坐标
                if (s >= 0 && s < SLOT_COUNT && pt.contains("x", Tag.TAG_INT) && pt.contains("y", Tag.TAG_INT) && pt.contains("z", Tag.TAG_INT)) {
                    machineBySlot.put(s, new BlockPos(pt.getInt("x"), pt.getInt("y"), pt.getInt("z")));
                }
            }
        } else {
            if (tag.contains(TAG_MACHINE_POSITIONS)) {
                LOGGER.warn("酒狐速递站: 机位表键类型不符，机位归属丢失");
            }
        }
        if (tag.contains(TAG_OWNER_UUIDS, Tag.TAG_LIST)) {
            ListTag ownerList = tag.getList(TAG_OWNER_UUIDS, Tag.TAG_COMPOUND);
            for (int i = 0; i < ownerList.size(); i++) {
                CompoundTag ot = ownerList.getCompound(i);
                int s = ot.getByte("Slot");
                // WP7-R3fix U3/F-9170：hasUUID 同 maid 臂形态——getUUID 直透 loadUUID 只认
                // IntArray(len==4)（36 字符串亦抛 IAE，javap 实证）；hasUUID=false→槽无主人，
                // completeDelivery owner==null 退袋 WARN 腿下游已响，不另加第二道
                if (s >= 0 && s < SLOT_COUNT && ot.hasUUID("UUID")) {
                    ownerBySlot.put((int) s, ot.getUUID("UUID"));
                }
            }
        } else {
            if (tag.contains(TAG_OWNER_UUIDS)) {
                LOGGER.warn("酒狐速递站: 主人表键类型不符，主人归属丢失");
            }
        }
        if (tag.contains(TAG_MAID_UUIDS, Tag.TAG_LIST)) {
            ListTag maidList = tag.getList(TAG_MAID_UUIDS, Tag.TAG_COMPOUND);
            for (int i = 0; i < maidList.size(); i++) {
                CompoundTag mt = maidList.getCompound(i);
                int s = mt.getByte("Slot");
                if (s >= 0 && s < SLOT_COUNT && mt.hasUUID("MaidUUID")) {
                    maidBySlot.put((int) s, mt.getUUID("MaidUUID"));
                }
            }
        } else {
            if (tag.contains(TAG_MAID_UUIDS)) {
                LOGGER.warn("酒狐速递站: 女仆表键类型不符，女仆归属丢失");
            }
        }
        for (int s = 0; s < SLOT_COUNT; s++) {
            machinePositions[s] = machineBySlot.get(s);
            ownerUuids[s] = ownerBySlot.get(s);
            maidUuids[s] = maidBySlot.get(s); // F-277：无 MaidUuids 段的旧档=无女仆归属
        }
        // F-9160 卡槽自愈：有物无计时（计时键缺失/错型→空数组，tick 只推进 >0）=按袋自身 NBT
        // 重初始化（与新鲜放入同一计算路径，非伪造数据；进度比例丢失如实告警）。正常存档
        // items 与计时/收益数组同写同读（saveAdditional 恒配对），本臂永不触发；真机首验=WP8。
        // WP7-R4fix T2/F-9179：条件扩三读任一 ≤0——错型收益（付 0 清袋）/负值注入/旧档零收益
        // 三面同臂兜住（有物槽位收益恒 ≥1=生产不变量，initDelivery 同一保证）
        for (int s = 0; s < SLOT_COUNT; s++) {
            if (!items[s].isEmpty() && (deliveryTimes[s] <= 0 || totalDeliveryTimes[s] <= 0 || baseProfits[s] <= 0)) {
                LOGGER.warn("酒狐速递站: 槽位 {} 计时/收益数据缺失/错型，按袋 NBT 重初始化（进度比例丢失）", s);
                initDelivery(s, items[s], machinePositions[s]);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(TAG_UPGRADE_LEVEL, upgradeLevel);
        ListTag itemsList = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!items[i].isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte)i);
                items[i].save(itemTag);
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
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        this.saveAdditional(tag);
        return tag;
    }

    // ========== 静态工具方法 ==========

    /**
     * 查找附近有空格的酒狐速递站（塞站腿=WaiterPackTask 已接线消费点——真机清偿批 R2-fix 主题 G 2026-12-03）。
     * 区块级遍历：只扫描与搜索立方相交的已加载chunk（getChunkNow不强制加载），
     * 从原先逐坐标 getBlockEntity（range=24时约6万次）降到只检查几十个方块实体，结果等价。
     * 契约：满站内滤不参与最近竞争（hasEmptySlot=false 直接跳过，双路径同式）——
     * 调用方缺站/全满同一诊断键（R3-fix 主题 T2/[2]）。
     */
    @Nullable
    public static JiuhuStationBlockEntity findNearbyStation(Level level, BlockPos centerPos, int range) {
        if (level == null || centerPos == null) return null;

        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;
        int yHalf = SCAN_RANGE_V;

        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            int minCX = (centerPos.getX() - range) >> 4;
            int maxCX = (centerPos.getX() + range) >> 4;
            int minCZ = (centerPos.getZ() - range) >> 4;
            int maxCZ = (centerPos.getZ() + range) >> 4;
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    net.minecraft.world.level.chunk.LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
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
