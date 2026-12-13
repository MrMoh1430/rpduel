package com.rpduel.entity;

import com.rpduel.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * A roleplay fighter. While the duel is "staged" it can never drop below a minimum
 * health, so the fight looks real but nobody dies until the watcher picks a winner.
 */
public class DuelFighter extends PathfinderMob {
    public static final int BLUE_COLOR = 0x2F6BFF;
    public static final int GRAY_COLOR = 0x8A8A8A;
    private static final float MIN_STAGED_HEALTH = 6.0F;

    /** Server-side only: true while the duel is still being decided. */
    private boolean staged = true;

    public DuelFighter(EntityType<? extends DuelFighter> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15D, true));
    }

    public boolean isBlue() {
        return this.getType() == ModEntities.BLUE_FIGHTER.get();
    }

    public void setStaged(boolean staged) {
        this.staged = staged;
    }

    /** Gives the fighter a sword, dyed leather armor and a coloured name tag. */
    public void equipForDuel() {
        int color = isBlue() ? BLUE_COLOR : GRAY_COLOR;
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(isBlue() ? Items.IRON_SWORD : Items.STONE_SWORD));
        this.setItemSlot(EquipmentSlot.HEAD, dyed(Items.LEATHER_HELMET, color));
        this.setItemSlot(EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE, color));
        this.setItemSlot(EquipmentSlot.LEGS, dyed(Items.LEATHER_LEGGINGS, color));
        this.setItemSlot(EquipmentSlot.FEET, dyed(Items.LEATHER_BOOTS, color));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0F);
        }
        this.setCustomName(Component.translatable(isBlue() ? "entity.rpduel.blue_fighter" : "entity.rpduel.gray_fighter")
                .withStyle(isBlue() ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD));
        this.setCustomNameVisible(true);
    }

    private static ItemStack dyed(Item item, int color) {
        ItemStack stack = new ItemStack(item);
        if (item instanceof DyeableLeatherItem dyeable) {
            dyeable.setColor(stack, color);
        }
        return stack;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (staged && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // Spectators can't interfere with the duel.
            if (source.getEntity() instanceof Player) {
                return false;
            }
            float allowed = this.getHealth() - MIN_STAGED_HEALTH;
            // Keep a tiny bit of damage so the hit animation and knockback still play.
            amount = Math.max(0.01F, Math.min(amount, allowed));
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Fighters are temporary: they are not saved with the world. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
