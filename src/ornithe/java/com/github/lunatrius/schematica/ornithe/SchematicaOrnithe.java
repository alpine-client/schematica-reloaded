package com.github.lunatrius.schematica.ornithe;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.command.client.CommandSchematicaConfig;
import com.github.lunatrius.schematica.command.client.CommandSchematicaReplace;
import com.github.lunatrius.schematica.handler.QueueTickHandler;
import com.github.lunatrius.schematica.handler.client.ClientEvents;
import com.github.lunatrius.schematica.handler.client.InputHandler;
import com.github.lunatrius.schematica.platform.Platform;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import com.github.lunatrius.schematica.reference.Reference;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommand;
import net.minecraft.server.MinecraftServer;
import net.ornithemc.osl.commands.api.client.ClientCommandEvents;
import net.ornithemc.osl.entrypoints.api.client.ClientModInitializer;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import net.ornithemc.osl.lifecycle.api.server.MinecraftServerEvents;
import net.ornithemc.osl.networking.api.client.ClientConnectionEvents;

public class SchematicaOrnithe implements ClientModInitializer {
    @Override
    public void initClient() {
        Platform.set(new OrnithePlatform());
        OrnitheNetwork.init();

        // Minecraft doesn't exist yet, and the proxy needs it
        MinecraftClientEvents.START.register(minecraft -> {
            Schematica.proxy = new ClientProxy();
            Schematica.proxy.preInit(Reference.logger, FabricLoader.getInstance().getConfigDir().resolve(Reference.MOD_ID + ".json").toFile());
        });
        MinecraftClientEvents.READY.register(minecraft -> Schematica.proxy.postInit());
        MinecraftClientEvents.TICK_END.register(minecraft -> ClientEvents.onClientTick());
        ClientConnectionEvents.DISCONNECT.register(context -> ClientEvents.onDisconnect());

        KeybindEvents.REGISTER_KEYBINDS.register(() -> {
            for (final KeyBinding keyBinding : InputHandler.KEY_BINDINGS) {
                KeybindRegistry.register(keyBinding);
            }
        });
        ClientCommandEvents.REGISTER_COMMANDS.register((dispatcher, selection, context) -> {
            OrnitheClientCommand.register(dispatcher, new CommandSchematicaConfig());
            OrnitheClientCommand.register(dispatcher, new CommandSchematicaReplace());
        });

        MinecraftServerEvents.READY.register(SchematicaOrnithe::registerServerCommands);
        MinecraftServerEvents.TICK_END.register(server -> QueueTickHandler.INSTANCE.onServerTick());
    }

    private static void registerServerCommands(final MinecraftServer server) {
        final CommandHandler commandHandler = (CommandHandler) server.getCommandManager();
        for (final ICommand command : Schematica.proxy.createServerCommands()) {
            commandHandler.registerCommand(command);
        }
    }
}
