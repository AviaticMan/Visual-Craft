package com.example.visualcraft;

import com.example.visualcraft.network.ModMessages;
import com.example.visualcraft.registry.ModBlockEntities;
import com.example.visualcraft.registry.ModBlocks;
import com.example.visualcraft.registry.ModCreativeTabs;
import com.example.visualcraft.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(VisualCraft.MOD_ID)
public final class VisualCraft {
    public static final String MOD_ID = "visualcraft";

    public VisualCraft() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        modEventBus.addListener(ModCreativeTabs::removeDisplayFromVanillaFunctionalBlocks);

        ModMessages.register();
    }
}
