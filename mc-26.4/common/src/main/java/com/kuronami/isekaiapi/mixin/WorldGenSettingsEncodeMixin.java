package com.kuronami.isekaiapi.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Keeps Isekai's runtime biome-source wrapper out of the saved world settings.
 *
 * <p>On 26.2 {@link WorldGenSettings} is a {@link SavedData} (type
 * {@code world_gen_settings}) with no {@code encode} method of its own: saves
 * go through {@link SavedDataStorage}, whose private
 * {@code encodeUnchecked(type, data, ops)} encodes each dirty saved-data
 * instance through its type codec. The instance being encoded is the one the
 * storage holds, built from the live level stems, so a generator the
 * coexistence applier wrapped would be written with
 * {@code isekai_api:coexistence} as its biome source. A world saved that way
 * no longer opens once the mod jar is removed. Around that encode this mixin
 * swaps every wrapped source in the settings back to its delegate for the
 * duration of the write and restores it on return, so the file only ever
 * carries the biome source the world was created with. (A static leftover map
 * restores at the next encode even if this one exited by exception.)
 */
@ApiStatus.Internal
@Mixin(SavedDataStorage.class)
public abstract class WorldGenSettingsEncodeMixin {

    /** Generators currently swapped to their delegate for an encode in flight. */
    @Unique
    private static final Map<ChunkGenerator, BiomeSource> isekai$swapped = new IdentityHashMap<>();

    @Inject(method = "encodeUnchecked(Lnet/minecraft/world/level/saveddata/SavedDataType;"
            + "Lnet/minecraft/world/level/saveddata/SavedData;"
            + "Lnet/minecraft/resources/RegistryOps;)Lnet/minecraft/nbt/CompoundTag;",
            at = @At("HEAD"))
    private void isekai$swapOutCoexistence(SavedDataType<?> type, SavedData data, RegistryOps<Tag> ops,
                                           CallbackInfoReturnable<CompoundTag> cir) {
        if (!(data instanceof WorldGenSettings settings)) return;
        isekai$restoreSwapped();
        try {
            for (var stem : settings.dimensions().dimensions().values()) {
                ChunkGenerator generator = stem.generator();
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

    @Inject(method = "encodeUnchecked(Lnet/minecraft/world/level/saveddata/SavedDataType;"
            + "Lnet/minecraft/world/level/saveddata/SavedData;"
            + "Lnet/minecraft/resources/RegistryOps;)Lnet/minecraft/nbt/CompoundTag;",
            at = @At("RETURN"))
    private void isekai$restoreCoexistence(SavedDataType<?> type, SavedData data, RegistryOps<Tag> ops,
                                           CallbackInfoReturnable<CompoundTag> cir) {
        if (!(data instanceof WorldGenSettings)) return;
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
