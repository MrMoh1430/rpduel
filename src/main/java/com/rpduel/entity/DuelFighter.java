package com.rpduel.entity;

import com.rpduel.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * A fully scripted roleplay fighter: no AI. The server places it every tick and tells the
 * client which keyframe animation to play; the client poses the model from that.
 */
public class DuelFighter extends PathfinderMob {
    public static final int BLUE_COLOR = 0x2F6BFF;

    // Animation ids (shared by server choreography and client poses)
    public static final int A_STANCE = 0, A_WALK = 1, A_DASH = 2, A_SLASH = 3, A_OVERHEAD = 4, A_THRUST = 5,
            A_BLOCK = 6, A_HIT = 7, A_DODGE_L = 8, A_DODGE_R = 9, A_SPIN = 10, A_LOCK = 11, A_JUMP = 12,
            A_SLAM = 13, A_FLY_BACK = 14, A_GETUP = 15, A_EXHAUSTED = 16, A_VICTORY = 17, A_GIVE = 18,
            A_BOW = 19, A_STEP = 20, A_STARE = 21, A_RUN = 22;

    private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(DuelFighter.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIM_SEQ = SynchedEntityData.defineId(DuelFighter.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FREEZE = SynchedEntityData.defineId(DuelFighter.class, EntityDataSerializers.INT);

    private static final float MIN_STAGED_HEALTH = 6.0F;

    /** Server-side only: true while the duel is still being decided. */
    private boolean staged = true;
    /** Server: tick the current anim started. Client: local tickCount when the anim was received. */
    private int animStart;

    public DuelFighter(EntityType<? extends DuelFighter> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setNoAi(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(ANIM, A_STANCE);
        this.entityData.define(ANIM_SEQ, 0);
        this.entityData.define(FREEZE, -1);
    }

    @Override
    protected void registerGoals() {
        // No AI goals: everything is choreographed.
    }

    // ------------------------------------------------------------------ animation state

    /** Server: start (or restart) an animation. */
    public void playAnim(int id) {
        this.entityData.set(ANIM, id);
        this.entityData.set(ANIM_SEQ, this.entityData.get(ANIM_SEQ) + 1);
        this.entityData.set(FREEZE, -1);
        this.animStart = this.tickCount;
    }

    /** Server: freeze the current animation at a given frame (bullet time). -1 unfreezes. */
    public void freezeAnim(int frame) {
        this.entityData.set(FREEZE, frame);
    }

    public int getAnim() {
        return this.entityData.get(ANIM);
    }

    /** Time into the current animation, in ticks (with partial tick on the client). */
    public float animTime(float partialTick) {
        int frozen = this.entityData.get(FREEZE);
        if (frozen >= 0) return frozen;
        return (this.tickCount - this.animStart) + partialTick;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ANIM_SEQ.equals(key) && this.level().isClientSide) {
            this.animStart = this.tickCount;
        }
    }

    @Override
    public void tick() {
        super.tick();
        // Body always faces where the script points it.
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
    }

    // ------------------------------------------------------------------ looks

    public boolean isBlue() {
        return this.getType() == ModEntities.BLUE_FIGHTER.get();
    }

    public void setStaged(boolean staged) {
        this.staged = staged;
    }

    public void equipForDuel() {
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(isBlue() ? Items.DIAMOND_SWORD : Items.NETHERITE_SWORD));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0F);
        }
        this.setCustomName(Component.translatable(isBlue() ? "entity.rpduel.blue_fighter" : "entity.rpduel.gray_fighter")
                .withStyle(isBlue() ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD));
        this.setCustomNameVisible(true);
    }

    // ------------------------------------------------------------------ combat rules

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (staged && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof Player) {
                return false; // spectators can't interfere
            }
            float allowed = this.getHealth() - MIN_STAGED_HEALTH;
            amount = Math.max(0.01F, Math.min(amount, allowed));
        }
        return super.hurt(source, amount);
    }

    /** Knockback is choreographed, never physics. */
    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
