package com.example.visualcraft.registry;

import com.example.visualcraft.VisualCraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, VisualCraft.MOD_ID);

    // One inventory item only. The nine grid positions are blockstates, not separate blocks.
    public static final RegistryObject<Item> DISPLAY_ITEM = ITEMS.register(
            "display",
            () -> new BlockItem(ModBlocks.DISPLAY.get(), new Item.Properties())
    );

    private ModItems() {}
}
