package com.rpduel;

import com.rpduel.entity.DuelFighter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    private ModEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RpDuel.MODID);

    public static final RegistryObject<EntityType<DuelFighter>> BLUE_FIGHTER = ENTITIES.register("blue_fighter",
            () -> EntityType.Builder.<DuelFighter>of(DuelFighter::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("blue_fighter"));

    public static final RegistryObject<EntityType<DuelFighter>> GRAY_FIGHTER = ENTITIES.register("gray_fighter",
            () -> EntityType.Builder.<DuelFighter>of(DuelFighter::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("gray_fighter"));
}
