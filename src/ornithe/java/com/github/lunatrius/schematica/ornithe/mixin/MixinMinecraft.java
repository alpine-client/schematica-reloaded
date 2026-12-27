package com.github.lunatrius.schematica.ornithe.mixin;

import com.github.lunatrius.schematica.handler.client.ClientEvents;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {
    @Shadow
    public WorldClient theWorld;

    /** Whether the game is processing a keyboard or mouse event. */
    @Unique
    private boolean schematica$hasInputEvent;

    /** Asking for the next event means that the game is done with the current one. */
    @WrapOperation(method = "runTick", at = {
            @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z", remap = false),
            @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;next()Z", remap = false)
    })
    private boolean schematica$onInput(final Operation<Boolean> next) {
        if (this.schematica$hasInputEvent) {
            this.schematica$hasInputEvent = false;
            ClientEvents.onInput();
        }

        this.schematica$hasInputEvent = next.call();
        return this.schematica$hasInputEvent;
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"))
    private void schematica$onRenderTick(final CallbackInfo ci) {
        ClientEvents.onRenderTick();
    }

    @ModifyVariable(method = "displayGuiScreen", at = @At("HEAD"), argsOnly = true)
    private GuiScreen schematica$onScreenOpen(final GuiScreen screen) {
        return ClientEvents.onScreenOpen(screen) ? null : screen;
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void schematica$onWorldUnload(final WorldClient world, final String message, final CallbackInfo ci) {
        if (this.theWorld != null) {
            ClientEvents.onWorldUnload(this.theWorld);
        }
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("RETURN"))
    private void schematica$onWorldLoad(final WorldClient world, final String message, final CallbackInfo ci) {
        if (world != null) {
            ClientEvents.onWorldLoad(world);
        }
    }
}
