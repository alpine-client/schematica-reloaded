package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.command.client.CommandSchematicaConfig;
import com.github.lunatrius.schematica.command.client.CommandSchematicaReplace;
import com.github.lunatrius.schematica.handler.client.InputHandler;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;

public class ForgeClientSide implements ForgeSide {
    @Override
    public void preInit() {
        for (final KeyBinding keyBinding : InputHandler.KEY_BINDINGS) {
            ClientRegistry.registerKeyBinding(keyBinding);
        }
    }

    @Override
    public void init() {
        MinecraftForge.EVENT_BUS.register(new ForgeClientEvents());

        ClientCommandHandler.instance.registerCommand(new CommandSchematicaConfig());
        ClientCommandHandler.instance.registerCommand(new CommandSchematicaReplace());
    }
}
