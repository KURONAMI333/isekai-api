package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.biomesource.OverrideBiomeSource;
import com.kuronami.isekaiapi.mixin.ClimateParameterListAccessor;
import com.kuronami.isekaiapi.mixin.MultiNoiseBiomeSourceAccessor;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Applies {@code add_points} declarations: new climate rows appended to a
 * multi-noise source's parameter list, with the search index rebuilt over
 * the extended rows.
 *
 * <p>Guard rails, in order:
 * <ul>
 *   <li>TerraBlender present — skip with a warning. TerraBlender searches
 *       its own tree over the same preset, so extending our list would leave
 *       the two indexes describing different tables.</li>
 *   <li>Source is not multi-noise (after unwrapping Isekai's own delegating
 *       sources) — skip with a warning instead of failing the start.</li>
 *   <li>A point whose biome key does not resolve — skip that point.</li>
 *   <li>A point already added to the same list instance — skip it, so a
 *       repeated applier pass or two dimensions sharing one preset never
 *       duplicates rows.</li>
 * </ul>
 *
 * <p>When the source draws from a shared preset, the preset's own list is
 * extended in place and every dimension using that preset gains the points;
 * that is logged at {@code WARN} because it reaches beyond the named
 * dimension.
 */
@ApiStatus.Internal
public final class BiomePointsApplier {

    /** Rows already added per parameter-list instance (by identity hash + row). */
    private static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();

    private BiomePointsApplier() {}

    /**
     * Extend {@code source}'s climate table with {@code points}, resolving
     * biome keys through {@code biomeLookup}.
     * @return {@code true} when at least one row was added
     */
    public static boolean apply(BiomeSource source,
                                List<WorldgenInjection.AddBiomePoints.ClimatePointEntry> points,
                                HolderGetter<Biome> biomeLookup) {
        if (points.isEmpty()) return false;

        if (IsekaiPlatforms.get().isModLoaded("terrablender")) {
            IsekaiApi.LOGGER.warn("[Isekai] add_points skipped: TerraBlender is loaded and keeps "
                    + "its own search tree over the shared preset, so extending the parameter "
                    + "list here would leave the two tables inconsistent. Remove TerraBlender "
                    + "or drop the add_points declaration ({} point(s)).", points.size());
            return false;
        }

        BiomeSource effective = unwrap(source);
        if (!(effective instanceof MultiNoiseBiomeSource multiNoise)) {
            IsekaiApi.LOGGER.warn("[Isekai] add_points skipped: biome source {} is not a "
                    + "multi-noise source, so it has no climate table to extend. "
                    + "The declaration has no effect on this dimension.",
                    effective.getClass().getSimpleName());
            return false;
        }

        var either = ((MultiNoiseBiomeSourceAccessor) (Object) multiNoise).isekai$parameters();
        Climate.ParameterList<Holder<Biome>> parameterList = either.map(
                left -> left,
                preset -> preset.value().parameters());

        List<Pair<Climate.ParameterPoint, Holder<Biome>>> additions = new ArrayList<>();
        for (WorldgenInjection.AddBiomePoints.ClimatePointEntry entry : points) {
            var holder = biomeLookup.get(entry.biome());
            if (holder.isEmpty()) {
                IsekaiApi.LOGGER.warn("[Isekai] add_points: biome {} does not exist — point skipped",
                        entry.biome().location());
                continue;
            }
            String key = appliedKey(parameterList, entry.point(), holder.get());
            if (!APPLIED.add(key)) continue;
            additions.add(Pair.of(entry.point(), holder.get()));
        }
        if (additions.isEmpty()) return false;

        List<Pair<Climate.ParameterPoint, Holder<Biome>>> extended =
                expandValues(parameterList.values(), additions);
        var access = (ClimateParameterListAccessor) (Object) parameterList;
        access.isekai$setValues(extended);
        access.isekai$setIndex(Climate.RTree.create(extended));

        if (either.right().isPresent()) {
            IsekaiApi.LOGGER.warn("[Isekai] add_points: extended the shared multi-noise preset {} "
                    + "(+{} row(s)); every dimension using this preset now sees the new points",
                    either.right().map(h -> h.unwrapKey()
                            .map(k -> k.location().toString()).orElse("<direct>")).orElse("<direct>"),
                    additions.size());
        } else {
            IsekaiApi.LOGGER.info("[Isekai] add_points: extended a direct climate table "
                    + "(+{} row(s))", additions.size());
        }
        return true;
    }

    /**
     * The row list after appending {@code additions} to {@code existing},
     * skipping rows already present. Pure: the caller rebuilds the index (or
     * a whole new parameter list) from the result.
     */
    public static List<Pair<Climate.ParameterPoint, Holder<Biome>>> expandValues(
            List<Pair<Climate.ParameterPoint, Holder<Biome>>> existing,
            List<Pair<Climate.ParameterPoint, Holder<Biome>>> additions) {
        List<Pair<Climate.ParameterPoint, Holder<Biome>>> merged = new ArrayList<>(existing);
        for (Pair<Climate.ParameterPoint, Holder<Biome>> addition : additions) {
            if (!merged.contains(addition)) {
                merged.add(addition);
            }
        }
        return merged;
    }

    /** Forget every applied row. Called on server stop (and by tests). */
    public static void clearApplied() {
        APPLIED.clear();
    }

    private static String appliedKey(Climate.ParameterList<Holder<Biome>> parameterList,
                                     Climate.ParameterPoint point, Holder<Biome> biome) {
        String biomeId = biome.unwrapKey()
                .map(k -> k.location().toString())
                .orElseGet(() -> "direct@" + System.identityHashCode(biome.value()));
        return System.identityHashCode(parameterList) + "|" + point + "|" + biomeId;
    }

    /** Peel Isekai's own delegating wrappers to find the underlying source. */
    private static BiomeSource unwrap(BiomeSource source) {
        BiomeSource current = source;
        while (true) {
            if (current instanceof CoexistenceBiomeSource coexistence) {
                current = coexistence.delegate();
            } else if (current instanceof OverrideBiomeSource override) {
                current = override.base();
            } else {
                return current;
            }
        }
    }
}
