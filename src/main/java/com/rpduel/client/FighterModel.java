package com.rpduel.client;

import com.rpduel.entity.DuelFighter;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/** Player-shaped model driven by the keyframe poses in {@link FighterAnims}. */
public class FighterModel extends PlayerModel<DuelFighter> {
    private final FighterAnims.Pose pose = new FighterAnims.Pose();

    public FighterModel(ModelPart root) {
        super(root, false);
    }

    @Override
    public void setupAnim(DuelFighter e, float limbSwing, float limbAmount, float age, float netHeadYaw, float headPitch) {
        super.setupAnim(e, limbSwing, limbAmount, age, netHeadYaw, headPitch);
        if (e.deathTime > 0) return;
        float partial = age - e.tickCount;
        FighterAnims.compute(e.getAnim(), e.animTime(partial), age, pose);

        this.rightArm.xRot = pose.rax;
        this.rightArm.yRot = pose.ray;
        this.rightArm.zRot = pose.raz;
        this.leftArm.xRot = pose.lax;
        this.leftArm.yRot = pose.lay;
        this.leftArm.zRot = pose.laz;
        this.rightLeg.xRot = pose.rlx;
        this.rightLeg.zRot = pose.rlz;
        this.leftLeg.xRot = pose.llx;
        this.leftLeg.zRot = pose.llz;
        this.rightLeg.yRot = 0F;
        this.leftLeg.yRot = 0F;
        this.head.xRot = pose.hx;
        this.head.yRot = 0F;
        this.body.xRot = 0F;
        this.body.yRot = 0F;

        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftPants.copyFrom(this.leftLeg);
        this.rightPants.copyFrom(this.rightLeg);
    }
}
