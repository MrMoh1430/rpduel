package com.rpduel.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.rpduel.duel.DuelManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /duel start [seconds] [viewer]  - spawn the Blue and Gray fighters in front of the viewer
 * /duel stop [viewer]             - cancel the duel and remove the fighters
 */
public final class DuelCommand {
    private DuelCommand() {}

    private static final int DEFAULT_SECONDS = 20;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("duel")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("start")
                        .executes(c -> start(c.getSource(), c.getSource().getPlayerOrException(), DEFAULT_SECONDS))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 300))
                                .executes(c -> start(c.getSource(), c.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(c, "seconds")))
                                .then(Commands.argument("viewer", EntityArgument.player())
                                        .executes(c -> start(c.getSource(), EntityArgument.getPlayer(c, "viewer"),
                                                IntegerArgumentType.getInteger(c, "seconds"))))))
                .then(Commands.literal("stop")
                        .executes(c -> stop(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("viewer", EntityArgument.player())
                                .executes(c -> stop(c.getSource(), EntityArgument.getPlayer(c, "viewer"))))));
    }

    private static int start(CommandSourceStack src, ServerPlayer viewer, int seconds) throws CommandSyntaxException {
        if (DuelManager.hasDuel(viewer)) {
            src.sendFailure(Component.translatable("msg.rpduel.already_running"));
            return 0;
        }
        DuelManager.start(viewer, seconds);
        viewer.sendSystemMessage(Component.translatable("msg.rpduel.started", seconds).withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int stop(CommandSourceStack src, ServerPlayer viewer) {
        DuelManager.stop(viewer);
        src.sendSuccess(() -> Component.translatable("msg.rpduel.stopped"), false);
        return 1;
    }
}
