package io.github.nicolasgoyon.cartofold.client;

import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.network.SurveyMapPayload;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapId;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapItem;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapLookup;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderItemInFrameEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/** The survey maps in the hands of the player and in the item frames, with the poses of the vanilla maps. */
@EventBusSubscriber(modid = Cartofold.MOD_ID, value = Dist.CLIENT)
public final class SurveyMapHands {
    private static final RenderType BACKGROUND =
            RenderTypes.text(Identifier.withDefaultNamespace("textures/map/map_background.png"));
    private static final RenderType BACKGROUND_CHECKERBOARD =
            RenderTypes.text(Identifier.withDefaultNamespace("textures/map/map_background_checkerboard.png"));
    /** The id of the survey map in an item frame, in the render state of the frame. */
    private static final ContextKey<SurveyMapId> FRAME_MAP =
            new ContextKey<>(Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "survey_map"));
    /** The light of a glow item frame: the light of the vanilla maps in a glow item frame. */
    private static final int GLOW_LIGHT = 15728850;

    private SurveyMapHands() {
    }

    /** Draws a survey map in a hand, with the poses of the vanilla map. */
    public static void render(PoseStack pose, SubmitNodeCollector collector, int packedLight, ItemStack stack) {
        pose.mulPose(Axis.YP.rotationDegrees(180.0f));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
        pose.scale(0.38f, 0.38f, 0.38f);
        pose.translate(-0.5f, -0.5f, 0.0f);
        pose.scale(0.0078125f, 0.0078125f, 0.0078125f);
        SurveyMapId id = SurveyMapItem.id(stack);
        SurveyMapPayload map = id == null ? null : SurveyMapLookup.client(id);
        collector.submitCustomGeometry(pose, map == null ? BACKGROUND : BACKGROUND_CHECKERBOARD, (matrix, consumer) -> {
            consumer.addVertex(matrix, -7.0f, 135.0f, 0.0f).setColor(-1).setUv(0.0f, 1.0f).setLight(packedLight);
            consumer.addVertex(matrix, 135.0f, 135.0f, 0.0f).setColor(-1).setUv(1.0f, 1.0f).setLight(packedLight);
            consumer.addVertex(matrix, 135.0f, -7.0f, 0.0f).setColor(-1).setUv(1.0f, 0.0f).setLight(packedLight);
            consumer.addVertex(matrix, -7.0f, -7.0f, 0.0f).setColor(-1).setUv(0.0f, 0.0f).setLight(packedLight);
        });
        if (map != null) {
            SurveyMapRenderer.render(pose, collector, map, packedLight, true);
        }
    }

    /** Keeps the id of the survey map of each item frame in the render state of the frame. */
    @SubscribeEvent
    public static void onRegisterRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerEntityModifier(new TypeToken<ItemFrameRenderer<ItemFrame>>() { },
                (ItemFrame frame, ItemFrameRenderState state) -> state.setRenderData(FRAME_MAP,
                        SurveyMapItem.id(frame.getItem())));
    }

    /** Draws a survey map in an item frame, with the poses of the vanilla map. */
    @SubscribeEvent
    public static void onRenderItemInFrame(RenderItemInFrameEvent event) {
        ItemFrameRenderState frame = event.getItemFrameRenderState();
        SurveyMapId id = frame.getRenderData(FRAME_MAP);
        if (id == null) {
            return;
        }
        event.setCanceled(true);
        SurveyMapPayload map = SurveyMapLookup.client(id);
        if (map == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        int rotation = frame.rotation;
        // The frame turns an item by 1/8 of a turn for each rotation, and a map by 1/4 of a turn.
        pose.mulPose(Axis.ZP.rotationDegrees((rotation % 4 * 2 - rotation) * 45.0f));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
        pose.scale(0.0078125f, 0.0078125f, 0.0078125f);
        pose.translate(-64.0f, -64.0f, 0.0f);
        pose.translate(0.0f, 0.0f, -1.0f);
        int light = frame.isGlowFrame ? GLOW_LIGHT : frame.lightCoords;
        SurveyMapRenderer.render(pose, event.getSubmitNodeCollector(), map, light, false);
    }
}
