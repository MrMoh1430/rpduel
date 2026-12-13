package com.rpduel;

import com.rpduel.item.AltarBlock;
import com.rpduel.item.ShardItem;
import com.rpduel.story.Shard;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

public final class ModItems {
    private ModItems() {}

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RpDuel.MODID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, RpDuel.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RpDuel.MODID);

    public static final List<RegistryObject<Item>> SHARDS = new ArrayList<>();

    static {
        for (Shard s : Shard.values()) {
            SHARDS.add(ITEMS.register("shard_" + s.id, () -> new ShardItem(s)));
        }
    }

    public static final RegistryObject<Block> ALTAR = BLOCKS.register("altar", () -> new AltarBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(50.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 10)
                    .sound(SoundType.DEEPSLATE)));

    public static final RegistryObject<Item> ALTAR_ITEM = ITEMS.register("altar",
            () -> new BlockItem(ALTAR.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.rpduel"))
            .icon(() -> new ItemStack(SHARDS.get(0).get()))
            .displayItems((params, out) -> {
                out.accept(ALTAR_ITEM.get());
                for (RegistryObject<Item> s : SHARDS) out.accept(s.get());
            })
            .build());

    public static Item shard(Shard s) {
        return SHARDS.get(s.ordinal()).get();
    }
}
