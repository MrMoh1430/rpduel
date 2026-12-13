package com.rpduel.client;

import net.minecraft.util.Mth;

import static com.rpduel.entity.DuelFighter.*;

/**
 * Hand-keyed poses. Arm/leg/head angles are radians (model space); yaw/lean/roll are degrees
 * applied to the whole body; dy is a vertical offset in blocks.
 */
public final class FighterAnims {
    private FighterAnims() {}

    public static final class Pose {
        public float rax, ray, raz, lax, lay, laz, rlx, rlz, llx, llz, hx, yaw, lean, roll, dy;
    }

    private static float seg(float t, float a, float b) {
        return Mth.clamp((t - a) / (b - a), 0F, 1F);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return x < 0.5F ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2;
    }

    private static float out(float x) { // fast start, soft landing (for strikes)
        x = Mth.clamp(x, 0F, 1F);
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }

    private static float lerp(float k, float a, float b) {
        return a + (b - a) * k;
    }

    private static void stance(Pose p, float age) {
        // Boxing stance: fists up, light bounce on the toes.
        float bob = (float) Math.sin(age * 0.35F) * 0.025F;
        p.rax = -1.35F + bob; p.ray = -0.35F; p.raz = 0.15F;
        p.lax = -1.5F - bob; p.lay = 0.45F; p.laz = -0.15F;
        p.rlx = 0.3F; p.rlz = 0.06F; p.llx = -0.35F; p.llz = -0.06F;
        p.hx = 0.12F; p.yaw = -12F; p.lean = 6F; p.roll = 0F; p.dy = -0.05F + Math.abs(bob) * 1.2F;
    }

    public static void compute(int anim, float t, float age, Pose p) {
        stance(p, age);
        final float sRax = p.rax, sRay = p.ray, sLax = p.lax, sLay = p.lay;
        switch (anim) {
            case A_WALK -> {
                float s = (float) Math.sin(t * 0.55F);
                p.rlx = s * 0.7F; p.llx = -s * 0.7F; p.rlz = p.llz = 0F;
                p.lax = -s * 0.5F; p.lay = 0F; p.laz = 0F;
                p.rax = s * 0.5F; p.ray = 0F; p.raz = 0F;
                p.yaw = 0F; p.lean = 3F; p.hx = 0F; p.dy = (float) Math.abs(Math.cos(t * 0.55F)) * 0.03F;
            }
            case A_RUN -> {
                float s = (float) Math.sin(t * 0.85F);
                p.rlx = s * 1.0F; p.llx = -s * 1.0F;
                p.lax = -s * 0.9F; p.lay = 0F; p.rax = s * 0.9F; p.ray = 0F; p.raz = p.laz = 0F;
                p.yaw = 0F; p.lean = 16F; p.dy = (float) Math.abs(Math.cos(t * 0.85F)) * 0.06F;
            }
            case A_STEP -> {
                float s = (float) Math.sin(t * 0.5F);
                p.rlx += s * 0.35F; p.llx -= s * 0.35F;
                p.dy += (float) Math.abs(s) * 0.02F;
            }
            case A_DASH -> {
                float s = (float) Math.sin(t * 0.9F);
                p.lean = 15F; p.yaw = -20F;
                p.rlx = s * 0.9F; p.llx = -s * 0.9F; p.dy = -0.05F;
            }
            case A_SLASH -> { // HOOK PUNCH (right hand swings round)
                if (t < 3) {
                    float k = ease(seg(t, 0, 3));
                    p.rax = lerp(k, sRax, -1.45F); p.ray = lerp(k, sRay, 0.9F); p.raz = lerp(k, 0.15F, 0.5F);
                    p.yaw = lerp(k, -12, 25);
                } else if (t < 6) {
                    float k = out(seg(t, 3, 6));
                    p.rax = -1.5F; p.ray = lerp(k, 0.9F, -0.8F); p.raz = 0.3F;
                    p.yaw = lerp(k, 25, -45); p.lean = lerp(k, 6, 12); p.rlx = 0.45F; p.llx = -0.5F;
                } else {
                    float k = ease(seg(t, 6, 11));
                    p.rax = lerp(k, -1.5F, sRax); p.ray = lerp(k, -0.8F, sRay); p.yaw = lerp(k, -45, -12); p.lean = lerp(k, 12, 6);
                }
            }
            case A_OVERHEAD -> { // HIGH KICK (right leg)
                if (t < 4) {
                    float k = ease(seg(t, 0, 4));
                    p.rlx = lerp(k, 0.3F, 0.5F); p.lean = lerp(k, 6, 0); p.yaw = lerp(k, -12, 10);
                } else if (t < 7) {
                    float k = out(seg(t, 4, 7));
                    p.rlx = lerp(k, 0.5F, -1.75F); p.rlz = 0.15F; p.llx = 0.15F;
                    p.lean = lerp(k, 0, -18); p.yaw = lerp(k, 10, -20);
                    p.rax = -0.9F; p.raz = 0.6F; p.lax = -1.7F;
                } else {
                    float k = ease(seg(t, 7, 13));
                    p.rlx = lerp(k, -1.75F, 0.3F); p.lean = lerp(k, -18, 6); p.yaw = lerp(k, -20, -12);
                    p.rax = lerp(k, -0.9F, sRax); p.raz = lerp(k, 0.6F, 0.15F); p.lax = lerp(k, -1.7F, sLax);
                }
            }
            case A_THRUST -> { // STRAIGHT PUNCH (cross)
                if (t < 3) {
                    float k = ease(seg(t, 0, 3));
                    p.rax = lerp(k, sRax, -1.2F); p.ray = lerp(k, sRay, 0.2F); p.yaw = lerp(k, -12, 15);
                } else if (t < 5) {
                    float k = out(seg(t, 3, 5));
                    p.rax = lerp(k, -1.2F, -1.62F); p.ray = lerp(k, 0.2F, -0.05F); p.raz = 0F;
                    p.yaw = lerp(k, 15, -30); p.lean = lerp(k, 6, 16); p.rlx = 0.6F * k; p.llx = -0.6F * k;
                } else {
                    float k = ease(seg(t, 5, 10));
                    p.rax = lerp(k, -1.62F, sRax); p.ray = lerp(k, -0.05F, sRay); p.yaw = lerp(k, -30, -12); p.lean = lerp(k, 16, 6);
                }
            }
            case A_BLOCK -> { // high guard, forearms in front of the face
                float k = out(seg(t, 0, 3));
                float recoil = t > 3 && t < 9 ? (float) Math.sin((t - 3) / 6F * Math.PI) : 0F;
                p.rax = lerp(k, sRax, -2.05F); p.ray = lerp(k, sRay, -0.55F); p.raz = 0F;
                p.lax = lerp(k, sLax, -2.05F); p.lay = lerp(k, sLay, 0.55F); p.laz = 0F;
                p.hx = 0.3F; p.lean = lerp(k, 6, -4) - recoil * 8; p.dy = -0.08F - recoil * 0.05F;
            }
            case A_HIT -> {
                p.yaw = 0F;
                float a = 1 - ease(seg(t, 0, 10));
                p.lean = -28 * a + 8 * (1 - a); p.rax = lerp(a, sRax, -0.3F); p.raz = 0.6F * a;
                p.lax = lerp(a, sLax, -0.3F); p.laz = -0.6F * a; p.hx = -0.5F * a; p.dy = -0.1F * a;
            }
            case A_DODGE_L, A_DODGE_R -> {
                float sg = anim == A_DODGE_L ? 1F : -1F;
                float a = (float) Math.sin(Math.PI * Mth.clamp(t / 10F, 0F, 1F));
                p.roll = sg * 28 * a; p.dy = -0.25F * a; p.lean = 12;
                p.lax = -0.3F; p.laz = -0.5F * sg * a;
            }
            case A_SPIN -> { // SPINNING BACK KICK
                float k = ease(seg(t, 0, 14));
                float leg = (float) Math.sin(Math.PI * seg(t, 3, 13));
                p.yaw = -360F * k; p.rlx = lerp(leg, 0.3F, -1.5F); p.rlz = 0.4F * leg; p.llx = 0.1F;
                p.rax = -0.6F; p.raz = 0.9F; p.lax = -0.6F; p.laz = -0.9F;
                p.lean = -10 * leg; p.dy = -0.05F;
            }
            case A_LOCK -> { // GRAPPLE: hands on each other's shoulders, pushing
                float tr = (float) Math.sin(age * 2.3F) * 0.05F;
                p.rax = -1.65F + tr; p.ray = 0.25F; p.raz = 0F; p.lax = -1.65F - tr; p.lay = -0.25F; p.laz = 0F; p.hx = 0.35F;
                p.lean = 5; p.yaw = (float) Math.sin(age * 1.7F) * 3; p.rlx = 0.55F; p.llx = -0.55F; p.dy = -0.12F;
            }
            case A_JUMP -> {
                if (t < 4) {
                    float k = ease(seg(t, 0, 4));
                    p.dy = -0.3F * k; p.lean = lerp(k, 8, 22); p.rax = lerp(k, sRax, -0.3F); p.ray = lerp(k, sRay, 0.6F);
                } else {
                    float k = ease(seg(t, 4, 8));
                    p.rax = lerp(k, -0.3F, -2.5F); p.ray = 0F; p.lax = lerp(k, sLax, -1.2F);
                    p.rlx = -0.9F; p.llx = 0.5F; p.lean = -6; p.dy = 0F; // flying knee / leap
                }
            }
            case A_SLAM -> {
                float k = out(seg(t, 0, 2));
                float r = ease(seg(t, 5, 10));
                p.rax = lerp(r, lerp(k, -2.9F, -0.45F), sRax); p.ray = 0F;
                p.lax = lerp(r, lerp(k, -2.7F, -0.6F), sLax);
                p.lean = lerp(r, lerp(k, -10, 20), 8); p.dy = lerp(r, -0.35F * k, 0F);
                p.rlx = lerp(r, 0.8F, 0.25F); p.llx = lerp(r, -0.6F, -0.3F);
            }
            case A_FLY_BACK -> {
                float w = (float) Math.sin(age * 0.9F) * 0.3F;
                p.lean = -45; p.rax = -1.4F + w; p.raz = 0.4F; p.lax = -1.4F - w; p.laz = -0.4F;
                p.rlx = -0.5F; p.llx = -0.2F; p.hx = 0.4F; p.dy = 0F;
            }
            case A_GETUP -> {
                float k = ease(seg(t, 0, 18));
                p.dy = lerp(k, -0.55F, 0F); p.lean = lerp(k, 35, 8);
                p.rlx = lerp(k, -1.4F, 0.25F); p.llx = lerp(k, 0.9F, -0.3F);
                p.rax = lerp(k, -0.2F, sRax); p.lax = lerp(k, -1.1F, sLax); p.hx = lerp(k, 0.5F, 0.05F);
            }
            case A_EXHAUSTED -> {
                float br = (float) Math.sin(age * 0.18F);
                p.yaw = 0F;
                p.lean = 20 + br * 3; p.dy = -0.12F + br * 0.02F;
                p.rax = -0.15F; p.ray = 0F; p.raz = 0.1F; p.lax = -0.3F; p.lay = 0F; p.laz = -0.15F;
                p.hx = 0.3F; p.rlx = 0.3F; p.llx = -0.25F;
            }
            case A_VICTORY -> { // fist raised
                float k = out(seg(t, 0, 6));
                p.yaw = lerp(k, -12, 0);
                p.rax = lerp(k, sRax, -3.0F + (float) Math.sin(age * 0.2F) * 0.05F); p.ray = 0F; p.raz = 0.15F * k;
                p.lax = lerp(k, sLax, -0.2F); p.lay = 0F; p.laz = -0.25F * k;
                p.lean = lerp(k, 8, -6); p.hx = -0.25F * k; p.rlx = 0.1F; p.llx = -0.1F; p.dy = 0F;
            }
            case A_GIVE -> {
                float k = ease(seg(t, 0, 8));
                p.yaw = lerp(k, -12, 0);
                p.rax = lerp(k, sRax, -1.5F); p.ray = lerp(k, sRay, 0F); p.lax = lerp(k, sLax, -0.3F); p.lay = 0F;
                p.lean = 6; p.hx = 0.2F; p.rlx = 0.05F; p.llx = -0.05F; p.dy = 0F;
            }
            case A_BOW -> {
                p.yaw = 0F;
                float k = ease(seg(t, 0, 6)) * (1 - ease(seg(t, 14, 20)));
                p.lean = 35 * k; p.rax = -0.1F; p.ray = 0F; p.lax = -0.1F; p.lay = 0F; p.hx = 0.4F * k;
                p.rlx = 0F; p.llx = 0F; p.dy = 0F;
            }
            case A_STARE -> {
                p.yaw = 0F;
                // Dead still, sword lowered, head slightly tilted: unsettling.
                p.rax = -0.1F; p.ray = 0F; p.raz = 0.05F; p.lax = 0F; p.lay = 0F; p.laz = -0.05F;
                p.rlx = 0F; p.llx = 0F; p.lean = 2; p.hx = 0.15F; p.roll = 6F * ease(seg(t, 0, 20)); p.dy = 0F;
            }
            default -> {
            }
        }
    }
}
