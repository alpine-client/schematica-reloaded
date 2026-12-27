package com.github.lunatrius.schematica.ornithe;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommand;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.ornithemc.osl.commands.api.client.ClientCommands;
import net.ornithemc.osl.commands.api.client.command.ClientCommandSource;

final class OrnitheClientCommand {
    private static final String ARGUMENTS = "arguments";

    private OrnitheClientCommand() {}

    static void register(final CommandDispatcher<ClientCommandSource> dispatcher, final ICommand command) {
        dispatcher.register(ClientCommands.literal(command.getCommandName())
                .executes(context -> run(command))
                .then(ClientCommands.argument(ARGUMENTS, StringArgumentType.greedyString())
                        .suggests((context, builder) -> {
                            final String input = builder.getRemaining();
                            final SuggestionsBuilder lastArgument = builder.createOffset(builder.getStart() + input.lastIndexOf(' ') + 1);
                            command.addTabCompletionOptions(Minecraft.getMinecraft().thePlayer, input.split(" ", -1), null).forEach(lastArgument::suggest);
                            return lastArgument.buildFuture();
                        })
                        .executes(context -> run(command, StringArgumentType.getString(context, ARGUMENTS).split(" ")))));
    }

    private static int run(final ICommand command, final String... args) {
        final EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        try {
            command.processCommand(player, args);
            return 1;
        } catch (final CommandException e) {
            final ChatComponentTranslation message = new ChatComponentTranslation(e.getMessage(), e.getErrorObjects());
            message.getChatStyle().setColor(EnumChatFormatting.RED);
            player.addChatMessage(message);
            return 0;
        }
    }
}
