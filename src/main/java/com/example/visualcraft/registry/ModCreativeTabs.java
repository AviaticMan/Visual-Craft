package com.example.visualcraft.registry;

import com.example.visualcraft.VisualCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.Iterator;
import java.util.Map;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, VisualCraft.MOD_ID);

    public static final RegistryObject<CreativeModeTab> VISUAL_CRAFT_TAB =
            CREATIVE_MODE_TABS.register("visual_craft", () -> CreativeModeTab.builder()
                    .title(Component.translatable("item_group.visualcraft.visual_craft"))
                    .withTabsBefore(CreativeModeTabs.FUNCTIONAL_BLOCKS)
                    .icon(() -> new ItemStack(ModItems.DISPLAY_ITEM.get()))
                    .displayItems((parameters, output) -> output.accept(ModItems.DISPLAY_ITEM.get()))
                    .build());

    public static void removeDisplayFromVanillaFunctionalBlocks(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            return;
        }

        Iterator<Map.Entry<ItemStack, CreativeModeTab.TabVisibility>> it = event.getEntries().iterator();
        while (it.hasNext()) {
            if (it.next().getKey().is(ModItems.DISPLAY_ITEM.get())) {
                it.remove();
            }
        }
    }

    private ModCreativeTabs() {
    }
}
