package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.platform.Platform;
import com.github.lunatrius.schematica.proxy.CommonProxy;
import com.github.lunatrius.schematica.reference.Reference;
import net.minecraft.command.ICommand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.network.NetworkCheckHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;

@Mod(modid = Reference.MOD_ID, name = Reference.MOD_NAME, version = Reference.MOD_VERSION, guiFactory = "com.github.lunatrius.schematica.client.gui.config.GuiFactory", useMetadata = true)
public class SchematicaForge {
    @SidedProxy(serverSide = "com.github.lunatrius.schematica.proxy.ServerProxy", clientSide = "com.github.lunatrius.schematica.proxy.ClientProxy")
    public static CommonProxy proxy;

    @SidedProxy(serverSide = "com.github.lunatrius.schematica.forge.ForgeServerSide", clientSide = "com.github.lunatrius.schematica.forge.ForgeClientSide")
    public static ForgeSide side;

    @NetworkCheckHandler
    public boolean checkModList(final Map<String, String> versions, final Side side) {
        return true;
    }

    @Mod.EventHandler
    public void preInit(final FMLPreInitializationEvent event) {
        Platform.set(new ForgePlatform());
        Schematica.proxy = proxy;

        proxy.preInit(event.getModLog(), event.getSuggestedConfigurationFile());
        side.preInit();
    }

    @Mod.EventHandler
    public void init(final FMLInitializationEvent event) {
        ForgeNetwork.init();
        MinecraftForge.EVENT_BUS.register(new ForgeEvents());
        side.init();
    }

    @Mod.EventHandler
    public void postInit(final FMLPostInitializationEvent event) {
        proxy.postInit();
    }

    @Mod.EventHandler
    public void serverStarting(final FMLServerStartingEvent event) {
        for (final ICommand command : proxy.createServerCommands()) {
            event.registerServerCommand(command);
        }
        side.serverStarting(event.getServer());
    }
}
