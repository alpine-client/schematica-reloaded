package com.github.lunatrius.schematica.ornithe.mixin;

import com.github.lunatrius.schematica.client.renderer.chunk.proxy.SchematicRenderChunk;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RegionRenderCache;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderChunk.class)
public abstract class MixinRenderChunk {
    @WrapOperation(method = "rebuildChunk", at = @At(value = "NEW", target = "(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;Lnet/minecraft/util/BlockPos;I)Lnet/minecraft/client/renderer/RegionRenderCache;"))
    private RegionRenderCache schematica$createRegionRenderCache(final World world, final BlockPos from, final BlockPos to, final int subtract, final Operation<RegionRenderCache> original) {
        if (this instanceof SchematicRenderChunk) {
            return ((SchematicRenderChunk) this).createRegionRenderCache(world, from, to, subtract);
        }
        return original.call(world, from, to, subtract);
    }
}
