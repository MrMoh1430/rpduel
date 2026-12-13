package com.rpduel.client;

import com.rpduel.RpDuel;
import com.rpduel.network.CutscenePacket;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side film director. Takes over the camera with an invisible marker entity and cuts
 * between hand-made shots, with letterbox bars, name cards, health bars, shake and fades.
 */
@Mod.EventBusSubscriber(modid = RpDuel.MODID, value = Dist.CLIENT)
public final class Cutscene {
    private Cutscene() {}

    private static final int INTRO = 120;
    private static final int EST = 40; // establishing aerial shot
    private static final int STRIKE = 30;
    private static final int APPROACH = 76;
    private static final int SHOT = 70;
    private static final int FINALE = 170;
    private static final net.minecraft.resources.ResourceLocation VIGNETTE =
            new net.minecraft.resources.ResourceLocation(RpDuel.MODID, "textures/gui/vignette.png");
    private static final int[] FIGHT_ORDER = {0, 2, 1, 3, 4, 5};

    private static boolean active;
    private static int phase;
    private static int blueId, grayId, winnerId, targetId = -1;
    private static int tick, globalTick, missing, lastShot = -1;
    private static int flash, fadeAfter, freezeTicks, redAfter, giftTicks;
    private static boolean wasFrozen;
    private static float fov = 70F, roll;
    private static Vec3 lastBlue, lastGray, visionOrigin;
    private static Marker cam;
    private static FightMusic music;
    private static CameraType prevType;

    public static boolean isActive() {
        return active;
    }

    private record Shot(Vec3 pos, Vec3 target, float fov, float roll) {}

    // ------------------------------------------------------------------ control

    public static void handle(int ph, int blue, int gray, int extra) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        blueId = blue;
        grayId = gray;
        switch (ph) {
            case CutscenePacket.START -> { begin(mc); phase = CutscenePacket.START; tick = 0; lastShot = -1; }
            case CutscenePacket.STANDOFF -> { stopMusic(); begin(mc); phase = CutscenePacket.STANDOFF; tick = 0; flash = 3; }
            case CutscenePacket.FINALE -> { begin(mc); phase = CutscenePacket.FINALE; tick = 0; winnerId = extra; flash = 5; }
            case CutscenePacket.END -> stop();
            case CutscenePacket.KILL -> { stop(); redAfter = 30; fadeAfter = 0; }
            case CutscenePacket.GIFT -> giftTicks = 70;
            case CutscenePacket.TARGET -> targetId = extra;
            case CutscenePacket.VISION -> {
                begin(mc);
                phase = CutscenePacket.VISION;
                tick = 0;
                visionOrigin = new Vec3(blue + 0.5, gray, extra + 0.5);
                flash = 6;
            }
            case CutscenePacket.HUNT -> { stopMusic(); begin(mc); phase = CutscenePacket.HUNT; tick = 0; flash = 3; }
            default -> {}
        }
    }

    private static void begin(Minecraft mc) {
        if (active) return;
        cam = new Marker(EntityType.MARKER, mc.level);
        cam.copyPosition(mc.player);
        prevType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
        active = true;
        missing = 0;
        globalTick = 0;
        lastBlue = lastGray = null;
        targetId = -1;
    }

    private static void startMusic(Minecraft mc) {
        stopMusic();
        mc.getMusicManager().stopPlaying();
        music = new FightMusic();
        mc.getSoundManager().play(music);
    }

    public static void stopAllMusic() {
        stopMusic();
    }

    private static void stopMusic() {
        if (music != null) {
            music.fadeOut();
            music = null;
        }
    }

    public static void stop() {
        stopMusic();
        if (!active) return;
        active = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (prevType != null) mc.options.setCameraType(prevType);
        cam = null;
        fadeAfter = 14;
    }

    private static boolean bothFrozen() {
        LivingEntity b = fighter(blueId), g = fighter(grayId);
        return b instanceof com.rpduel.entity.DuelFighter fb && g instanceof com.rpduel.entity.DuelFighter fg
                && fb.getAnim() == com.rpduel.entity.DuelFighter.A_LOCK && fg.getAnim() == com.rpduel.entity.DuelFighter.A_LOCK;
    }

    private static LivingEntity fighter(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Entity e = mc.level.getEntity(id);
        return e instanceof LivingEntity le ? le : null;
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (fadeAfter > 0) fadeAfter--;
        if (redAfter > 0) redAfter--;
        if (giftTicks > 0) giftTicks--;
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || cam == null || cam.level() != mc.level) {
            active = false;
            cam = null;
            return;
        }
        tick++;
        globalTick++;
        if (flash > 0) flash--;
        boolean frozen = phase == CutscenePacket.START && tick > INTRO && bothFrozen();
        if (frozen) freezeTicks++;
        else {
            if (wasFrozen) flash = 4; // clash released
            freezeTicks = 0;
        }
        wasFrozen = frozen;
        if (phase == CutscenePacket.VISION) {
            if (tick > 320) stop();
        } else if (fighter(blueId) == null && fighter(grayId) == null) {
            if (++missing > 60) stop();
        } else {
            missing = 0;
        }
        if (phase == CutscenePacket.START && tick == INTRO) startMusic(mc);
        if (phase == CutscenePacket.FINALE && tick == APPROACH) flash = 4;
        if (phase == CutscenePacket.FINALE && tick > 1000) stop();
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !active || cam == null) return;
        Shot s = computeShot(event.renderTickTime);
        if (s == null) return;
        Vec3 pos = clip(s.target(), s.pos());
        cam.setPos(pos.x, pos.y, pos.z);
        cam.xo = cam.xOld = pos.x;
        cam.yo = cam.yOld = pos.y;
        cam.zo = cam.zOld = pos.z;
        Vec3 d = s.target().subtract(pos);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) (Mth.atan2(d.z, d.x) * (180.0 / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(d.y, horiz) * (180.0 / Math.PI)));
        cam.setYRot(yaw);
        cam.yRotO = yaw;
        cam.setXRot(pitch);
        cam.xRotO = pitch;
        fov = s.fov();
        roll = s.roll();
    }

    // ------------------------------------------------------------------ shots

    private static Shot visionShot(float t) {
        Vec3 c = visionOrigin;
        if (c == null) return null;
        if (t < 80) { // aerial dolly down the ruined avenue
            float k = ease(t / 80F);
            Vec3 pos = c.add(-20 + 24 * k, 17 - 5 * k, 0.5);
            return new Shot(pos, pos.add(9, -5, 0), 70F, 0F);
        }
        if (t < 160) { // street level, walking among the dead
            float k = (t - 80) / 80F;
            Vec3 pos = c.add(-12 + 20 * k, 2.6, 1.2 + Math.sin(t * 0.08) * 0.4);
            return new Shot(pos, pos.add(6, -0.3, Math.sin(t * 0.05) * 2.5), 76F, (float) Math.sin(t * 0.11) * 3F);
        }
        float k = ease((t - 160) / 80F); // crane up: the whole city in ruins
        Vec3 pos = c.add(14, 4 + 24 * k, 12 + 8 * k);
        return new Shot(pos, c.add(0, 5, 0), Mth.lerp(k, 70F, 62F), 0F);
    }

    private static Shot computeShot(float pt) {
        if (phase == CutscenePacket.VISION) return visionShot(tick + pt);
        LivingEntity blue = fighter(blueId);
        LivingEntity gray = fighter(grayId);
        if (blue != null) lastBlue = blue.getPosition(pt);
        if (gray != null) lastGray = gray.getPosition(pt);
        Vec3 a = lastBlue, b = lastGray;
        if (a == null || b == null) return null;

        float t = tick + pt;
        Vec3 flat = new Vec3(b.x - a.x, 0, b.z - a.z);
        Vec3 dir = flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize();
        Vec3 perp = new Vec3(-dir.z, 0, dir.x);
        Vec3 mid = a.add(b).scale(0.5);
        double base = Math.atan2(perp.z, perp.x);

        switch (phase) {
            case CutscenePacket.START -> {
                if (t < EST) { // aerial establishing shot, descending and circling
                    float k = ease(t / EST);
                    double ang = base - 0.9 + k * 0.9;
                    double r = Mth.lerp(k, 16F, 9F);
                    Vec3 pos = mid.add(Math.cos(ang) * r, Mth.lerp(k, 15F, 3.5F), Math.sin(ang) * r);
                    return new Shot(pos, mid.add(0, 1.0, 0), Mth.lerp(k, 75F, 62F), 0F);
                }
                if (t < INTRO) {
                    float half = (INTRO - EST) / 2F;
                    boolean first = t < EST + half;
                    Vec3 p = first ? a : b;
                    Vec3 face = first ? dir : dir.scale(-1);
                    Vec3 side = first ? perp : perp.scale(-1);
                    float k = ease(((first ? t - EST : t - EST - half)) / half);
                    Vec3 pos = p.add(face.scale(Mth.lerp(k, 2.8F, 1.6F))).add(side.scale(0.6)).add(0, Mth.lerp(k, 1.2F, 1.6F), 0);
                    return new Shot(pos, p.add(0, 1.55, 0), Mth.lerp(k, 62F, 44F), first ? -5F : 5F);
                }
                float u = t - INTRO;
                if (freezeTicks > 0) { // sword clash freeze-frame: snap close and push in
                    float k = ease(Math.min(1F, (freezeTicks + pt) / 10F));
                    Vec3 pos = mid.add(perp.scale(Mth.lerp(k, 2.8F, 1.9F))).add(0, 1.35, 0);
                    return new Shot(pos, mid.add(0, 1.3, 0), Mth.lerp(k, 55F, 38F), Mth.lerp(k, 0F, -8F));
                }
                int idx = (int) (u / SHOT);
                if (idx != lastShot) {
                    if (lastShot >= 0) flash = 3;
                    lastShot = idx;
                }
                float k = (u % SHOT) / SHOT;
                return fightShot(FIGHT_ORDER[idx % FIGHT_ORDER.length], k, a, b, mid, dir, perp, base);
            }
            case CutscenePacket.STANDOFF -> {
                // Dolly zoom (vertigo): camera pulls back while the lens zooms in.
                float k = ease(Math.min(1F, t / 80F));
                float dist = Mth.lerp(k, 3.2F, 9.0F);
                float lens = (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(70 / 2.0)) * 3.2 / dist));
                Vec3 pos = mid.add(perp.scale(dist)).add(0, 1.5, 0);
                return new Shot(pos, mid.add(0, 1.45, 0), lens, 0F);
            }
            case CutscenePacket.FINALE -> {
                boolean blueWins = winnerId == blueId;
                Vec3 w = blueWins ? a : b;
                Vec3 l = blueWins ? b : a;
                Vec3 wl = blueWins ? dir : dir.scale(-1);
                Vec3 wm = w.add(l).scale(0.5);
                if (t < 7) { // the winner launches
                    Vec3 pos = w.subtract(wl.scale(2.2)).add(perp.scale(0.8)).add(0, 0.6, 0);
                    return new Shot(pos, w.add(0, 1.2, 0), 60F, -4F);
                }
                if (t < STRIKE) { // bullet time: orbit the frozen moment
                    float k = ease((t - 7) / (STRIKE - 7F));
                    double ang = base + k * Math.PI;
                    Vec3 pos = wm.add(Math.cos(ang) * 3.4, Mth.lerp(k, 1.0F, 2.0F), Math.sin(ang) * 3.4);
                    return new Shot(pos, wm.add(0, 1.4, 0), Mth.lerp(k, 55F, 42F), Mth.lerp(k, 6F, -6F));
                }
                if (t < 52) { // the impact, low and close on the loser
                    float k = ease((t - STRIKE) / 22F);
                    Vec3 pos = l.add(perp.scale(2.7)).add(wl.scale(0.6)).add(0, 0.45, 0);
                    return new Shot(pos, l.add(0, 1.0, 0), Mth.lerp(k, 50F, 64F), Mth.lerp(k, 12F, 0F));
                }
                if (t >= APPROACH) {
                    Minecraft mc = Minecraft.getInstance();
                    LivingEntity win = fighter(winnerId);
                    boolean meTarget = mc.player != null && mc.player.getId() == targetId;
                    if (!meTarget && win != null) { // everyone else: follow him from the side
                        Vec3 wp = win.getPosition(pt);
                        Vec3 fwd = Vec3.directionFromRotation(0, win.getViewYRot(pt));
                        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
                        Vec3 pos = wp.add(side.scale(3.2)).subtract(fwd.scale(1.5)).add(0, 1.9, 0);
                        return new Shot(pos, wp.add(fwd.scale(2.0)).add(0, 1.4, 0), 62F, 0F);
                    }
                    if (meTarget) { // first-person: you watch the winner come for you
                        Vec3 eye = mc.player.getEyePosition(pt);
                        Vec3 head = win != null ? win.getEyePosition(pt) : w.add(0, 1.6, 0);
                        double dist = eye.distanceTo(head);
                        float lens = (float) Mth.clamp(40 + dist * 2.5, 42, 70);
                        return new Shot(eye, head, lens, blueWins ? 0F : 2F);
                    }
                }
                float q = Math.min(1F, (t - 52) / (APPROACH - 52F));
                double ang = base + Math.PI + q * Math.PI * 0.85;
                double r = Mth.lerp(q, 3.0F, 5.0F);
                Vec3 pos = w.add(Math.cos(ang) * r, Mth.lerp(q, 0.7F, 2.8F), Math.sin(ang) * r);
                return new Shot(pos, w.add(0, 1.3, 0), 60F, 0F);
            }
            case CutscenePacket.HUNT -> { // first person: they both turn... and come for you
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null) return null;
                Vec3 eye = mc.player.getEyePosition(pt);
                if (t < 31) {
                    float k = ease(t / 30F);
                    return new Shot(eye, mid.add(0, 1.6, 0), Mth.lerp(k, 70F, 40F), 0F);
                }
                LivingEntity near = blue;
                if (near == null || (gray != null && gray.distanceToSqr(mc.player) < near.distanceToSqr(mc.player))) near = gray;
                Vec3 head = near != null ? near.getEyePosition(pt) : mid.add(0, 1.6, 0);
                float run = Math.min(1F, (t - 31) / 8F);
                return new Shot(eye, head, Mth.lerp(run, 40F, 82F), (float) Math.sin(t * 0.7F) * 2F);
            }
            default -> { return null; }
        }
    }

    private static Shot fightShot(int kind, float k, Vec3 a, Vec3 b, Vec3 mid, Vec3 dir, Vec3 perp, double base) {
        Vec3 look = mid.add(0, 1.1, 0);
        switch (kind) {
            case 0 -> { // wide orbit
                double ang = base + k * Math.PI * 0.5;
                return new Shot(mid.add(Math.cos(ang) * 7.5, 3.0, Math.sin(ang) * 7.5), look, 70F, 0F);
            }
            case 1 -> { // low tracking dolly
                Vec3 pos = mid.add(perp.scale(4.6)).add(dir.scale(Mth.lerp(k, -2.8F, 2.8F))).add(0, 0.35, 0);
                return new Shot(pos, mid.add(0, 1.3, 0), 66F, 0F);
            }
            case 2 -> { // over Blue's shoulder
                Vec3 pos = a.subtract(dir.scale(2.4)).add(perp.scale(0.9)).add(0, 2.0 + k * 0.2, 0);
                return new Shot(pos, b.add(0, 1.3, 0), 58F, -3F);
            }
            case 3 -> { // over Gray's shoulder
                Vec3 pos = b.add(dir.scale(2.4)).subtract(perp.scale(0.9)).add(0, 2.0 + k * 0.2, 0);
                return new Shot(pos, a.add(0, 1.3, 0), 58F, 3F);
            }
            case 4 -> { // dutch-angle close orbit
                double ang = base + Math.PI + k * 0.7;
                return new Shot(mid.add(Math.cos(ang) * 3.3, 1.7, Math.sin(ang) * 3.3), mid.add(0, 1.2, 0), 74F, 14F);
            }
            default -> { // crane shot from above
                Vec3 pos = mid.add(perp.scale(1.4)).add(0, Mth.lerp(ease(k), 11F, 6.5F), 0);
                return new Shot(pos, mid, 66F, 0F);
            }
        }
    }

    /** Keep the camera out of walls. */
    private static Vec3 clip(Vec3 target, Vec3 pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || cam == null) return pos;
        BlockHitResult hit = mc.level.clip(new ClipContext(target, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, cam));
        if (hit.getType() == HitResult.Type.MISS) return pos;
        Vec3 back = pos.subtract(target);
        if (back.lengthSqr() < 1.0E-6) return pos;
        return hit.getLocation().subtract(back.normalize().scale(0.3));
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return x < 0.5F ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2;
    }

    // ------------------------------------------------------------------ camera feel

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active) return;
        float shake = 0F;
        for (int id : new int[]{blueId, grayId}) {
            LivingEntity le = fighter(id);
            if (le != null && le.hurtTime > 0) shake = Math.max(shake, le.hurtTime / 10F);
        }
        if (phase == CutscenePacket.FINALE && tick >= STRIKE && tick < STRIKE + 15)
            shake = Math.max(shake, 2.4F * (1 - (tick - STRIKE) / 15F));
        if (freezeTicks > 0 || (phase == CutscenePacket.FINALE && tick >= 7 && tick < STRIKE)) shake = 0F;
        float t = globalTick + (float) event.getPartialTick();
        float amp = shake * 1.4F;
        // gentle handheld sway, always on
        float swayYaw = (float) (Math.sin(t * 0.071) * 0.45 + Math.sin(t * 0.23) * 0.15);
        float swayPitch = (float) (Math.sin(t * 0.093 + 1.3) * 0.3 + Math.sin(t * 0.31) * 0.1);
        event.setYaw(event.getYaw() + swayYaw + (float) Math.sin(t * 2.7) * amp);
        event.setPitch(event.getPitch() + swayPitch + (float) Math.cos(t * 3.3) * amp);
        event.setRoll(roll + (float) Math.sin(t * 4.1) * amp * 0.6F);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (active && phase == CutscenePacket.VISION) {
            event.setRed(0.42F);
            event.setGreen(0.26F);
            event.setBlue(0.16F);
        }
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        if (active && phase == CutscenePacket.VISION) {
            event.setNearPlaneDistance(4F);
            event.setFarPlaneDistance(60F);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (active) event.setFOV(fov);
    }

    // ------------------------------------------------------------------ hide normal HUD / input

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (active) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (music != null) Minecraft.getInstance().getSoundManager().stop(music);
        music = null;
        active = false;
        cam = null;
        if (prevType != null) Minecraft.getInstance().options.setCameraType(prevType);
    }

    // ------------------------------------------------------------------ cinematic overlay

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        float pt = event.getPartialTick();

        if (!active) {
            if (redAfter > 0) g.fill(0, 0, w, h, (Mth.clamp((int) (redAfter / 30F * 230), 0, 255) << 24) | 0x8B0000);
            if (fadeAfter > 0) g.fill(0, 0, w, h, alpha(fadeAfter / 14F));
            return;
        }
        Font font = Minecraft.getInstance().font;
        float t = tick + pt;

        // vignette, stronger in tense moments
        boolean tense = phase == CutscenePacket.STANDOFF || freezeTicks > 0 || phase == CutscenePacket.VISION
                || (phase == CutscenePacket.FINALE && t >= 7 && t < STRIKE)
                || (phase == CutscenePacket.FINALE && t >= APPROACH && winnerId == grayId)
                || phase == CutscenePacket.HUNT;
        float vig = tense ? 0.95F : 0.6F;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1F, 1F, 1F, vig);
        g.blit(VIGNETTE, 0, 0, w, h, 0, 0, 256, 256, 256, 256);
        g.setColor(1F, 1F, 1F, 1F);
        if (tense) g.fill(0, 0, w, h, 0x22300000);

        // letterbox bars slide in (2.39:1 film ratio)
        float barK = phase == CutscenePacket.START ? ease((globalTick + pt) / 20F) : 1F;
        int bar = (int) (Math.max(0, (h - w / 2.39F) / 2F) * barK);
        bar = Math.max(bar, (int) (h * 0.1F * barK));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);

        switch (phase) {
            case CutscenePacket.START -> {
                if (t < EST) {
                    float a = Math.min(1F, (t - 6) / 10F) * (t > 32 ? 1 - (t - 32) / 8F : 1F);
                    bigText(g, font, Component.translatable("cutscene.rpduel.title"), w / 2F, h / 2F - 10, 4F, 0xF2E6C8, a);
                    bigText(g, font, Component.translatable("cutscene.rpduel.subtitle"), w / 2F, h / 2F + 22, 1.3F, 0xB0A890, a);
                } else if (t < INTRO) {
                    float half = (INTRO - EST) / 2F;
                    boolean first = t < EST + half;
                    float lt = first ? t - EST : t - EST - half;
                    nameCard(g, font, w, h, bar, first, lt);
                    if (t > INTRO - 14) {
                        float k = ease((t - (INTRO - 14)) / 8F);
                        float fade = t > INTRO - 4 ? 1 - (t - (INTRO - 4)) / 4F : 1F;
                        bigText(g, font, Component.literal("VS"), w / 2F, h / 2F, Mth.lerp(k, 9F, 5F), 0xFFD700, fade);
                    }
                } else {
                    float u = t - INTRO;
                    healthBars(g, font, w, bar);
                    if (u < 26) {
                        float k = ease(u / 7F);
                        float fade = u > 16 ? 1 - (u - 16) / 10F : 1F;
                        bigText(g, font, Component.translatable("cutscene.rpduel.fight"), w / 2F, h / 2F,
                                Mth.lerp(k, 8F, 4F), 0xFF3B3B, fade);
                    }
                }
                if (t < 14) g.fill(0, 0, w, h, alpha(1 - t / 14F));
            }
            case CutscenePacket.STANDOFF -> {
                healthBars(g, font, w, bar);
                if (t > 15 && Minecraft.getInstance().screen == null) {
                    float a = Math.min(1F, (t - 15) / 15F) * (0.75F + 0.25F * (float) Math.sin(t * 0.25));
                    bigText(g, font, Component.translatable("cutscene.rpduel.decide"), w / 2F, h - bar / 2F, 1.6F, 0xF2C94C, a);
                }
            }
            case CutscenePacket.FINALE -> {
                if (t >= 52 && t < APPROACH) {
                    boolean blueWins = winnerId == blueId;
                    float k = ease((t - 52) / 10F);
                    float fade = Math.min(1F, (t - 52) / 6F) * Math.min(1F, (APPROACH - t) / 6F);
                    Component txt = Component.translatable(blueWins ? "msg.rpduel.blue_wins" : "msg.rpduel.gray_wins");
                    bigText(g, font, txt, w / 2F, h * 0.32F, Mth.lerp(k, 6F, 3F), blueWins ? 0x4D8BFF : 0xDADADA, fade);
                    bigText(g, font, Component.translatable("cutscene.rpduel.victory"), w / 2F, h - bar / 2F, 1.4F, 0xFFD700, fade);
                }
                if (giftTicks > 0) {
                    float a = Math.min(1F, (70 - giftTicks) / 8F) * Math.min(1F, giftTicks / 10F);
                    bigText(g, font, Component.translatable("msg.rpduel.gift"), w / 2F, h - bar / 2F, 1.4F, 0x7FD4FF, a);
                }
            }
            case CutscenePacket.VISION -> {
                g.fill(0, 0, w, h, 0x38401808); // burnt sepia tint
                if ((globalTick / 3) % 7 == 0) g.fill(0, (globalTick * 37) % h, w, (globalTick * 37) % h + 1, 0x30FFFFFF); // film flicker
                if (t > 10 && t < 70) {
                    float a = Math.min(1F, (t - 10) / 10F) * Math.min(1F, (70 - t) / 10F);
                    bigText(g, font, Component.translatable("cutscene.rpduel.vision_title"), w / 2F, h - bar / 2F, 1.6F, 0xE8B874, a);
                }
                if (t > 175 && t < 236) {
                    float k = ease((t - 175) / 12F);
                    float a = Math.min(1F, (t - 175) / 8F) * Math.min(1F, (236 - t) / 8F);
                    bigText(g, font, Component.translatable("cutscene.rpduel.vision_word"), w / 2F, h / 2F, Mth.lerp(k, 7F, 4.5F), 0xE5484D, a);
                }
                if (t > 226) g.fill(0, 0, w, h, alpha(Math.min(1F, (t - 226) / 14F)));
            }
            default -> {}
        }

        if (flash > 0) g.fill(0, 0, w, h, ((int) (Math.min(1F, (flash - pt) / 3F) * 140) << 24) | 0xFFFFFF);
    }

    private static void nameCard(GuiGraphics g, Font font, int w, int h, int bar, boolean blue, float lt) {
        float in = ease(lt / 10F);
        float a = lt > 32 ? Math.max(0F, 1 - (lt - 32) / 8F) : 1F;
        if (a <= 0.02F) return;
        int color = blue ? 0x1E4FD8 : 0x5E5E5E;
        int y = h - bar - 58;
        int stripe = (int) (w * 0.55F * in);
        int alpha = (int) (a * 215);
        if (blue) {
            g.fill(0, y, stripe, y + 38, (alpha << 24) | color);
            g.fill(0, y, stripe, y + 2, ((int) (a * 255) << 24) | 0xFFD700);
        } else {
            g.fill(w - stripe, y, w, y + 38, (alpha << 24) | color);
            g.fill(w - stripe, y, w, y + 2, ((int) (a * 255) << 24) | 0xFFD700);
        }
        Component name = ModernUI.tr(blue ? "entity.rpduel.blue_fighter" : "entity.rpduel.gray_fighter");
        float scale = 2.6F;
        float tw = font.width(name) * scale;
        float x = blue ? 14 - (1 - in) * 250 : w - 14 - tw + (1 - in) * 250;
        g.pose().pushPose();
        g.pose().translate(x, y + 8, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, name, 0, 0, textColor(0xFFFFFF, a), true);
        g.pose().popPose();
    }

    private static void healthBars(GuiGraphics g, Font font, int w, int bar) {
        if (bar < 18) return;
        LivingEntity b = fighter(blueId);
        LivingEntity gr = fighter(grayId);
        int bw = w / 2 - 40;
        int y = bar / 2 + 1;
        float fb = frac(b);
        float fg = frac(gr);
        g.fill(19, y - 1, 21 + bw, y + 7, 0xFF000000);
        g.fill(20, y, 20 + bw, y + 6, 0xFF3A1010);
        g.fill(20 + bw - (int) (bw * fb), y, 20 + bw, y + 6, 0xFF2F6BFF);
        g.fill(w - 21 - bw, y - 1, w - 19, y + 7, 0xFF000000);
        g.fill(w - 20 - bw, y, w - 20, y + 6, 0xFF3A1010);
        g.fill(w - 20 - bw, y, w - 20 - bw + (int) (bw * fg), y + 6, 0xFFB5B5B5);
        g.drawString(font, ModernUI.tr("entity.rpduel.blue_fighter"), 20, y - 11, 0xFF6F9BFF, true);
        Component gn = ModernUI.tr("entity.rpduel.gray_fighter");
        g.drawString(font, gn, w - 20 - font.width(gn), y - 11, 0xFFCFCFCF, true);
        g.drawCenteredString(font, Component.literal("VS"), w / 2, y - 1, 0xFFFFD700);
    }

    private static float frac(LivingEntity e) {
        if (e == null) return 0F;
        float max = e.getMaxHealth() - 6F;
        return max <= 0 ? 0F : Mth.clamp((e.getHealth() - 6F) / max, 0.04F, 1F);
    }

    private static void bigText(GuiGraphics g, Font font, Component c, float x, float y, float scale, int rgb, float a) {
        if (a <= 0.02F) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1F);
        Component m = ModernUI.t(c);
        int tw = font.width(m);
        g.drawString(font, m, -tw / 2, -4, textColor(rgb, a), true);
        g.pose().popPose();
    }

    private static int textColor(int rgb, float a) {
        int alpha = Mth.clamp((int) (a * 255), 5, 255);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static int alpha(float a) {
        return Mth.clamp((int) (a * 255), 0, 255) << 24;
    }
}
