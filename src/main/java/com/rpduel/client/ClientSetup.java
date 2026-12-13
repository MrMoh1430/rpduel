package com.rpduel.client;

import com.rpduel.ModEntities;
import com.rpduel.RpDuel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RpDuel.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    private static final ResourceLocation BLUE = new ResourceLocation(RpDuel.MODID, "textures/entity/blue_fighter.png");
    private static final ResourceLocation GRAY = new ResourceLocation(RpDuel.MODID, "textures/entity/gray_fighter.png");

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BLUE_FIGHTER.get(), ctx -> new DuelFighterRenderer(ctx, BLUE));
        event.registerEntityRenderer(ModEntities.GRAY_FIGHTER.get(), ctx -> new DuelFighterRenderer(ctx, GRAY));
    }
}
