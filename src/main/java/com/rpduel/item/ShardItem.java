package com.rpduel.item;

import com.rpduel.story.Shard;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public class ShardItem extends Item {
    public final Shard shard;

    public ShardItem(Shard shard) {
        super(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
        this.shard = shard;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.rpduel.shard_" + shard.id + ".lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.rpduel.shard.hint").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
