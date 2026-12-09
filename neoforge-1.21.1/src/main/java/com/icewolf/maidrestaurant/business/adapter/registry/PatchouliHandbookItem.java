package com.icewolf.maidrestaurant.business.adapter.registry;

import java.util.List;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/**
 * 女仆营业中！物品（Patchouli 指南书入口，软前置形态）。
 *
 * <p>软前置约束③（2026-12-08 用户定）：未装 Patchouli 不得崩、不影响模组其余功能、右键给可见
 * 提示。实现形态：</p>
 * <ul>
 *   <li>本类本体零 Patchouli 类引用——注册/tooltip/未装分支的类加载与符号解析不触 Patchouli；</li>
 *   <li>Patchouli 引用全部隔离在嵌套类 {@link PatchouliBookOpener}，仅在 ModList.isLoaded 通过
 *       后的分支内被首次类加载（fork9 教训：ModList 惰性判定，字面量=modId {@code patchouli}）；</li>
 *   <li>开书形态=Patchouli 自家 ItemModBook.use 字节码同构（libs/Patchouli-1.21.1-93-NEOFORGE.jar
 *       javap 实证，offset 32-51）：{@code player instanceof ServerPlayer} → 服务侧
 *       {@code PatchouliAPI.get().openBookGUI(sp, bookId)}（Patchouli 自带网络包开客户端 GUI），
 *       返回 SUCCESS holder——客户端分支不做任何事，两端同一返回值。</li>
 * </ul>
 *
 * <p>书内容=jar 内资源 {@code assets/<modid>/patchouli_books/patchouli_handbook/<lang>/}（book.json
 * 在 {@code data/<modid>/patchouli_books/patchouli_handbook/}——前置书实样+BookRegistry 字节码双证），
 * 证据：批次目录 api-evidence.md。</p>
 */
public class PatchouliHandbookItem extends Item {

    public static final ResourceLocation BOOK_ID =
            ResourceLocation.fromNamespaceAndPath(MaidRestaurantBusiness.MOD_ID, "patchouli_handbook");

    /** fork9 教训#15：ModList.isLoaded 字面量=modId（jar 字节码 PatchouliAPI.MOD_ID="patchouli" 实证）。 */
    private static final String PATCHOULI_MOD_ID = "patchouli";

    public PatchouliHandbookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            if (ModList.get().isLoaded(PATCHOULI_MOD_ID)) {
                PatchouliBookOpener.openBook(serverPlayer, BOOK_ID);
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.maid_restaurant_business.handbook.needs_patchouli")
                                .withStyle(ChatFormatting.RED),
                        false);
            }
        }
        return new InteractionResultHolder<>(InteractionResult.SUCCESS, stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        // Shift 说明形态=同包 TooltipBlockItem 直迁（1.21.1 appendHoverText 四参签名同款；
        // Screen 引用=惰性解析，dedicated server 不触发类加载——既有生产实证形态）。
        if (Screen.hasShiftDown()) {
            tooltip.add(Component.translatable("tooltips.maid_restaurant_business.patchouli_handbook")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltips.maid_restaurant_business.shift_hint")
                    .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY).withItalic(true)));
        }
    }

    /**
     * Patchouli 类隔离承载（包私有嵌套类）：仅 {@link #use} 的 isLoaded 分支内被首次类加载——
     * 未装 Patchouli 时本嵌套类不加载、PatchouliAPI 符号不解析（软闸类加载边界=施工验证项）。
     * 方法体形态=ItemModBook.use 字节码实证：{@code PatchouliAPI.get().openBookGUI(ServerPlayer, ResourceLocation)}。
     */
    static final class PatchouliBookOpener {

        private PatchouliBookOpener() {
        }

        static void openBook(ServerPlayer player, ResourceLocation bookId) {
            vazkii.patchouli.api.PatchouliAPI.get().openBookGUI(player, bookId);
        }
    }
}
