package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.data.zone.CuboidZone;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSelection;
import com.mastermarisa.maid_restaurant.data.zone.ZoneSlot;
import com.mastermarisa.maid_restaurant.data.zone.ZoneStorage;
import com.mastermarisa.maid_restaurant.item.WaiterLicenseItem;
import com.mastermarisa.maid_restaurant.utils.ClientUtil;
import com.mastermarisa.maid_restaurant.utils.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;

/**
 * 侍者执照 zone 世界渲染（055 适配批 A-4 客户端件，计划书 §3 A-4②「fork 自写渲染器」——
 * 前置 {@code HeldItemOverlayRenderer.onRender :73} 按 instanceof ChefLicenseItem 类硬判，
 * 接口注入不自动生效=可行性 §3b；fork 自有事件订阅裁形零侵入前置，梯子②平台原生事件
 * 优先于改前置控制流）。
 *
 * <p>形态=HeldItemOverlayRenderer 直迁裁形（0.5.5 树全文实证）：@EventBusSubscriber CLIENT+
 * {@code RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES} 主手 WaiterLicenseItem 臂；
 * 渲染 slot 集={WORK}（与 WaiterLicenseItemZoneMixin.zoneSlots 同集〔R18 写读配对，
 * 0.5.5-W1 换段原 {STORAGE,PREP} 退役〕——颜色对齐前置 HeldItemOverlayRenderer
 * LICENSE_COLORS index0=BLUE〔javap 0.5.5 jar 静态 init 实证〕，玩家跨执照读色一致）。
 * 选区中靶槽高亮+
 * 拖拽框/点集/选择器立方（renderSelection 裁形）；锚点=公开静态 API（ZoneSelectionHandler
 * 全族/ZoneSelection/ZoneStorage/RenderUtil.renderThickAABB/ClientUtil.getTargetedBlock
 * ——前置树 :56-/:163-171/:44-52 交叉实证）。平滑插值（Vec3CacheHolder lerp 0.2）省略=
 * 选择器立方直绘（纯视觉差，免引前置包私有 Vec3CacheHolder）。
 * shortcut: 选区框无 lerp 平滑=直绘每帧跟随, 前置 Vec3CacheHolder 转公开或有观感反馈时补。
 * 事件订阅与注销成对=@EventBusSubscriber 类扫描自动成对（fork ScheduleBoardClient 同形）。
 * Dist.CLIENT+主 modid bus——专用服零加载。</p>
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, value = Dist.CLIENT)
public final class WaiterZoneOverlayRenderer {

    private static final ResourceLocation EMPTY_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");
    /** 颜色对齐前置 HeldItemOverlayRenderer LICENSE_COLORS index0（WORK=BLUE——javap
     * 0.5.5 jar 静态 init 实证；0.5.5-W1 换段，原 ORANGE/GREEN 两色对退役）。 */
    private static final float[] BLUE = new float[]{0.54509807F, 0.75686276F, 0.98039216F, 1.0F};
    private static final ZoneSlot[] SLOTS = new ZoneSlot[]{ZoneSlot.WORK};
    private static final float[][] COLORS = new float[][]{BLUE};
    private static final float THICKNESS = 0.075F;

    private WaiterZoneOverlayRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !(held.getItem() instanceof WaiterLicenseItem)) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        VertexConsumer consumer = mc.renderBuffers().bufferSource()
                .getBuffer(RenderType.entitySolid(EMPTY_TEXTURE));
        Vec3 cameraOffset = event.getCamera().getPosition().reverse();
        BlockPos cursor = ClientUtil.getTargetedBlock();
        renderZoneHolder(poseStack, consumer, cameraOffset, held, cursor);
    }

    /** 两槽 zone 框+选区中高亮（HeldItemOverlayRenderer.renderZoneHolder :87-102 裁形）。 */
    private static void renderZoneHolder(PoseStack poseStack, VertexConsumer consumer,
            Vec3 cameraOffset, ItemStack held, @Nullable BlockPos cursor) {
        boolean selecting = ZoneSelection.isSelecting(held);
        ZoneSlot target = selecting ? ZoneSelection.getTarget(held) : null;
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] != target) {
                drawZone(poseStack, consumer, cameraOffset, ZoneStorage.get(held, SLOTS[i]), COLORS[i]);
            }
        }
        if (selecting) {
            renderSelection(poseStack, consumer, cameraOffset, held, cursor, selectionColor(target));
        }
    }

    private static float[] selectionColor(@Nullable ZoneSlot target) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == target) {
                return COLORS[i];
            }
        }
        return BLUE;
    }

    /** 选区过程反馈（HeldItemOverlayRenderer.renderSelection :104-125 裁形——cuboid 拖拽/
     * 点集逐点/选择器立方三臂；lerp 平滑省略直绘）。 */
    private static void renderSelection(PoseStack poseStack, VertexConsumer consumer,
            Vec3 cameraOffset, ItemStack held, @Nullable BlockPos cursor, float[] color) {
        if (!ZoneSelection.isPointset(held)) {
            BlockPos corner = ZoneSelection.getCorner(held);
            if (corner != null) {
                Vec3 from = corner.getCenter();
                Vec3 to = cursor == null ? from : cursor.getCenter();
                RenderUtil.renderThickAABB(poseStack, consumer,
                        around(from, to).move(cameraOffset), THICKNESS, color);
            } else {
                drawSelector(poseStack, consumer, cameraOffset, cursor, color);
            }
        } else {
            List<BlockPos> points = ZoneSelection.getPoints(held);
            for (BlockPos pos : points) {
                RenderUtil.renderThickAABB(poseStack, consumer,
                        new AABB(pos).move(cameraOffset), THICKNESS, color);
            }
            drawSelector(poseStack, consumer, cameraOffset, cursor, color);
        }
    }

    /** zone 落地框（HeldItemOverlayRenderer.drawZone :127-137 直迁——cuboid 单框/点集逐格）。
     * fromTo max 三分量 +1=上游 :205-207 逐字（block 坐标含 max 块，AABB 到 max+1）。 */
    private static void drawZone(PoseStack poseStack, VertexConsumer consumer,
            Vec3 cameraOffset, @Nullable AbstractZone zone, float[] color) {
        if (zone == null) {
            return;
        }
        if (zone instanceof CuboidZone cuboid) {
            RenderUtil.renderThickAABB(poseStack, consumer,
                    fromTo(cuboid.getMin(), cuboid.getMax()).move(cameraOffset), THICKNESS, color);
        } else {
            for (BlockPos pos : zone) {
                RenderUtil.renderThickAABB(poseStack, consumer,
                        new AABB(pos).move(cameraOffset), THICKNESS, color);
            }
        }
    }

    private static void drawSelector(PoseStack poseStack, VertexConsumer consumer,
            Vec3 cameraOffset, @Nullable BlockPos cursor, float[] color) {
        if (cursor != null) {
            Vec3 center = cursor.getCenter();
            RenderUtil.renderThickAABB(poseStack, consumer,
                    cube(center).move(cameraOffset), THICKNESS, color);
        }
    }

    private static AABB cube(Vec3 center) {
        return new AABB(center.x - 0.5, center.y - 0.5, center.z - 0.5,
                center.x + 0.5, center.y + 0.5, center.z + 0.5);
    }

    private static AABB around(Vec3 from, Vec3 to) {
        return new AABB(
                Math.min(from.x, to.x) - 0.5,
                Math.min(from.y, to.y) - 0.5,
                Math.min(from.z, to.z) - 0.5,
                Math.max(from.x, to.x) + 0.5,
                Math.max(from.y, to.y) + 0.5,
                Math.max(from.z, to.z) + 0.5);
    }

    private static AABB fromTo(BlockPos from, BlockPos to) {
        return new AABB(
                Math.min(from.getX(), to.getX()),
                Math.min(from.getY(), to.getY()),
                Math.min(from.getZ(), to.getZ()),
                Math.max(from.getX(), to.getX()) + 1,
                Math.max(from.getY(), to.getY()) + 1,
                Math.max(from.getZ(), to.getZ()) + 1);
    }
}
