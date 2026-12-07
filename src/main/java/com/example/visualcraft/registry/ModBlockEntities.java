package com.example.visualcraft.registry;

import com.example.visualcraft.VisualCraft;
import com.example.visualcraft.block.DisplayBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, VisualCraft.MOD_ID);

    @SuppressWarnings("DataFlowIssue") // Builder.build(null) is the standard Forge pattern
    public static final RegistryObject<BlockEntityType<DisplayBlockEntity>> DISPLAY =
            BLOCK_ENTITIES.register("display",
                    () -> BlockEntityType.Builder.of(
                            DisplayBlockEntity::new,
                            ModBlocks.DISPLAY.get()
                    ).build(null));

    private ModBlockEntities() {}
}
