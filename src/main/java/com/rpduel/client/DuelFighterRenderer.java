package com.rpduel.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.rpduel.entity.DuelFighter;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class DuelFighterRenderer extends HumanoidMobRenderer<DuelFighter, FighterModel> {
    private final ResourceLocation texture;
    private final FighterAnims.Pose pose = new FighterAnims.Pose();

    public DuelFighterRenderer(EntityRendererProvider.Context ctx, ResourceLocation texture) {
        super(ctx, new FighterModel(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.texture = texture;
    }

    @Override
    public ResourceLocation getTextureLocation(DuelFighter entity) {
        return texture;
    }

    /** Whole-body motion: spins, lunges, leans, dodges and crouches. */
    @Override
    protected void setupRotations(DuelFighter e, PoseStack ps, float age, float rotationYaw, float partialTicks) {
        super.setupRotations(e, ps, age, rotationYaw, partialTicks);
        if (e.deathTime > 0) return;
        FighterAnims.compute(e.getAnim(), e.animTime(partialTicks), age, pose);
        ps.translate(0.0F, pose.dy, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(pose.yaw));
        ps.mulPose(Axis.XP.rotationDegrees(-pose.lean));
        ps.mulPose(Axis.ZP.rotationDegrees(pose.roll));
    }
}
