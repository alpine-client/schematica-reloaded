package com.github.lunatrius.schematica.ornithe.mixin;

import com.github.lunatrius.schematica.handler.client.ClientEvents;
import net.minecraft.client.gui.GuiOverlayDebug;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** Vanilla never has both columns at once, so each of these throws the other one away. */
@Mixin(GuiOverlayDebug.class)
public abstract class MixinGuiOverlayDebug {
    @Inject(method = "call", at = @At("RETURN"))
    private void schematica$onLeftText(final CallbackInfoReturnable<List<String>> cir) {
        ClientEvents.onDebugText(cir.getReturnValue(), new ArrayList<>());
    }

    @Inject(method = "getDebugInfoRight", at = @At("RETURN"))
    private void schematica$onRightText(final CallbackInfoReturnable<List<String>> cir) {
        ClientEvents.onDebugText(new ArrayList<>(), cir.getReturnValue());
    }
}
