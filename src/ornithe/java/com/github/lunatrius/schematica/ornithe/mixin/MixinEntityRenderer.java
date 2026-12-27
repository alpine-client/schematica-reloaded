package com.github.lunatrius.schematica.ornithe.mixin;

import com.github.lunatrius.schematica.handler.client.ClientEvents;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {
    @Inject(method = "renderWorldPass", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", args = "ldc=hand"))
    private void schematica$onRenderWorldLast(final int pass, final float partialTicks, final long finishTimeNano, final CallbackInfo ci) {
        ClientEvents.onRenderWorldLast(partialTicks);
    }
}
