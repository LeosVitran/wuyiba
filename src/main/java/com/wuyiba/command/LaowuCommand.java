package com.wuyiba.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.wuyiba.data.ShameData;
import com.wuyiba.duel.DuelManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.UUID;

public final class LaowuCommand {
    private LaowuCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("laowu")
                .then(Commands.literal("accept")
                        .then(Commands.argument("challenger", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    String raw = StringArgumentType.getString(ctx, "challenger");
                                    try {
                                        UUID challengerId = UUID.fromString(raw);
                                        DuelManager.tryAcceptPvpInvite(player, challengerId);
                                        return 1;
                                    } catch (IllegalArgumentException ex) {
                                        player.sendSystemMessage(Component.translatable("wuyiba.msg.pvp_invite_expired")
                                                .withStyle(ChatFormatting.RED));
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("shame")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                            for (ServerPlayer sp : targets) {
                                                DuelManager.setShame(sp, ShameData.NONE);
                                                ctx.getSource().sendSuccess(
                                                        () -> Component.translatable("wuyiba.msg.shame_cleared", sp.getName().getString()),
                                                        true
                                                );
                                            }
                                            return targets.size();
                                        })))));
    }
}
