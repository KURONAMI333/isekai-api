package com.kuronami.isekaiapi.biomemodifier.phase;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.impl.CarverScope;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;

import java.util.Set;
import org.jetbrains.annotations.ApiStatus;

/**
 * REMOVE-phase logic for {@code isekai_api:apply_worldshape}. One concern remains here:
 * <ul>
 *   <li>{@link #excludedCarvers} — drop every ConfiguredWorldCarver in
 *       {@code exclusions.carvers} from every carving step.</li>
 * </ul>
 *
 * <p>Features used to be removed here as well ({@code exclusions.features} and the originals
 * pending an {@code oreStrategy} remap). Both moved to
 * {@link com.kuronami.isekaiapi.impl.DimensionFeatureScope}, which drops them per dimension at
 * decoration time: this phase runs inside a biome modifier, where no dimension is in scope, so
 * a nether descriptor's removals used to erase the same features from every dimension sharing
 * those biomes.
 *
 * <p>Carvers take the same route through {@link CarverScope}: the exclusion is recorded per
 * (dimension, biome) and applied at carve time by {@code NoiseBasedChunkGeneratorCarverMixin},
 * so it no longer erases the carver from every dimension reusing the biome. Only a dimension
 * whose generator the hook cannot reach keeps the old biome-wide edit, because there the
 * alternative is losing the exclusion entirely.
 *
 * <p>Writes go through {@link BiomeEditSink}; this class names no loader API.
 */
@ApiStatus.Internal
public final class RemovePhase {

    private RemovePhase() {}

    public static void excludedCarvers(WorldshapeDescriptor descriptor,
                                        ResourceKey<Biome> biomeKey,
                                        BiomeEditSink sink) {
        var excluded = descriptor.exclusions().carvers();
        if (excluded.isEmpty() || biomeKey == null) return;
        if (CarverScope.hookable(descriptor.dimension())) {
            CarverScope.recordRemovals(descriptor.dimension(), biomeKey, excluded);
            return;
        }
        int removed = removeCarversByKey(sink, excluded);
        if (removed > 0) {
            IsekaiApi.LOGGER.debug("[Isekai] removed {} excluded carvers (dim={})",
                    removed, descriptor.dimension().identifier());
        }
    }

    /**
     * Drop every carver whose key is in {@code targets} from every carving step of
     * {@code sink}. Returns the total number of entries removed.
     */
    private static int removeCarversByKey(BiomeEditSink sink,
                                          Set<ResourceKey<ConfiguredWorldCarver<?>>> targets) {
        int removed = 0;
        for (var step : CarvingStep.values()) {
            removed += sink.removeCarvers(step, holder -> matchesKey(holder, targets));
        }
        return removed;
    }

    private static <T> boolean matchesKey(Holder<T> holder, Set<ResourceKey<T>> targets) {
        return holder.unwrapKey().map(targets::contains).orElse(false);
    }
}
