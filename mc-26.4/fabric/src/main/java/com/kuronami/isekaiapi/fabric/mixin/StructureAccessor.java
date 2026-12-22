package com.kuronami.isekaiapi.fabric.mixin;

import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Swaps a structure's settings record after the spawn-override merge. The record
 * is immutable, so the runner builds a replacement that keeps biomes/step/terrain
 * and carries the merged spawn overrides.
 */
@ApiStatus.Internal
@Mixin(Structure.class)
public interface StructureAccessor {

    @Accessor("settings")
    Structure.StructureSettings isekai$settings();

    @Mutable
    @Accessor("settings")
    void isekai$setSettings(Structure.StructureSettings settings);
}
