package com.github.lunatrius.schematica.ornithe.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftInvoker {
    @Invoker("pickBlockWithNBT")
    ItemStack schematica$pickBlockWithNBT(Item item, int meta, TileEntity tileEntity);
}
