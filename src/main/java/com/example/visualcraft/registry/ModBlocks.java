package com.example.visualcraft.registry;

import com.example.visualcraft.VisualCraft;
import com.example.visualcraft.block.DisplayBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, VisualCraft.MOD_ID);

    public static final RegistryObject<DisplayBlock> DISPLAY = BLOCKS.register(
            "display",
            () -> new DisplayBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .sound(SoundType.METAL)
                    .strength(3.0F, 6.0F)
                    .noOcclusion())
    );

    private ModBlocks() {}
}
