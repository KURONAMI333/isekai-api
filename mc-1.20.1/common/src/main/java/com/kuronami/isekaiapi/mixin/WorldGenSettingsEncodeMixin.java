package com.kuronami.isekaiapi.mixin;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Keeps Isekai's runtime biome-source wrapper out of {@code level.dat}.
 *
 * <p>{@link WorldGenSettings#encode(DynamicOps, WorldOptions, RegistryAccess)}
 * — the one path every save goes through ({@code PrimaryLevelData} calls it on
 * each save) — builds the settings from the <em>live</em> level stems, so a
 * generator the coexistence applier wrapped would be written with
 * {@code isekai_api:coexistence} as its biome source. A world saved that way
 * no longer opens once the mod jar is removed. Around the encode this mixin
 * swaps every wrapped source back to its delegate for the duration of the
 * write and restores it on return, so the file only ever carries the biome
 * source the world was created with. (A static leftover map restores at the
 * next encode even if this one exited by exception.)
 */
@ApiStatus.Internal
@Mixin(WorldGenSettings.class)
public abstract class WorldGenSettingsEncodeMixin {

    /** Generators currently swapped to their delegate for an encode in flight. */
    @Unique
    private static final Map<ChunkGenerator, BiomeSource> isekai$swapped = new IdentityHashMap<>();

    @Inject(method = "encode(Lcom/mojang/serialization/DynamicOps;"
            + "Lnet/minecraft/world/level/levelgen/WorldOptions;"
            + "Lnet/minecraft/core/RegistryAccess;)Lcom/mojang/serialization/DataResult;",
            at = @At("HEAD"))
    private static void isekai$swapOutCoexistence(DynamicOps<?> ops, WorldOptions options,
                                                    RegistryAccess access,
                                                    CallbackInfoReturnable<DataResult<?>> cir) {
        isekai$restoreSwapped();
        try {
            var stems = access.lookup(Registries.LEVEL_STEM).orElseThrow();
            for (var stem : stems.listElements().toList()) {
                ChunkGenerator generator = stem.value().generator();
                BiomeSource current = generator.getBiomeSource();
                if (current instanceof com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource coexistence) {
                    ((ChunkGeneratorBiomeSourceAccessor) (Object) generator)
                            .isekai$setBiomeSource(coexistence.delegate());
                    isekai$swapped.put(generator, current);
                }
            }
        } catch (RuntimeException e) {
            // Best effort: encoding proceeds with whatever was not swapped;
            // leftovers are restored by the next encode's HEAD pass.
        }
    }

    @Inject(method = "encode(Lcom/mojang/serialization/DynamicOps;"
            + "Lnet/minecraft/world/level/levelgen/WorldOptions;"
            + "Lnet/minecraft/core/RegistryAccess;)Lcom/mojang/serialization/DataResult;",
            at = @At("RETURN"))
    private static void isekai$restoreCoexistence(DynamicOps<?> ops, WorldOptions options,
                                                    RegistryAccess access,
                                                    CallbackInfoReturnable<DataResult<?>> cir) {
        isekai$restoreSwapped();
    }

    @Unique
    private static synchronized void isekai$restoreSwapped() {
        for (Map.Entry<ChunkGenerator, BiomeSource> entry : isekai$swapped.entrySet()) {
            try {
                ChunkGenerator generator = entry.getKey();
                if (entry.getValue() instanceof com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource coexistence
                        && generator.getBiomeSource() == coexistence.delegate()) {
                    ((ChunkGeneratorBiomeSourceAccessor) (Object) generator)
                            .isekai$setBiomeSource(entry.getValue());
                }
            } catch (RuntimeException ignored) {
                // Nothing sensible to do while unwinding a save; generation
                // keeps the delegate, which is a valid source on its own.
            }
        }
        isekai$swapped.clear();
    }
}
