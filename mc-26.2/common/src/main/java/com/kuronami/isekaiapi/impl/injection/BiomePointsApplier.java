package com.kuronami.isekaiapi.impl.injection;

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableSet;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.biomesource.OverrideBiomeSource;
import com.kuronami.isekaiapi.mixin.BiomeSourceAccessor;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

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
 *       duplicates rows. Applied rows are recorded only after the mutation
 *       succeeds, keyed by weak identity of the parameter list.</li>
 * </ul>
 *
 * <p>Right after the table mutation the source's memoized
 * {@code possibleBiomes} supplier is replaced with one over the extended
 * rows: the integrated server validates generators (computing that memo)
 * before this applier runs, and without the reset the added biomes would be
 * excluded from decoration. When the source draws from a shared preset, the
 * preset's own list is extended in place and every dimension using that
 * preset gains the points; that is logged at {@code WARN} because it reaches
 * beyond the named dimension.
 */
@ApiStatus.Internal
public final class BiomePointsApplier {

    /**
     * Rows already added, per parameter-list instance. Weak keys: a list (and
     * its registry) must not be pinned for the JVM's lifetime by this guard.
     */
    private static final Map<Climate.ParameterList<Holder<Biome>>, Set<String>> APPLIED =
            Collections.synchronizedMap(new WeakHashMap<>());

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

        Set<String> alreadyApplied = APPLIED.get(parameterList);
        List<Pair<Climate.ParameterPoint, Holder<Biome>>> additions = new ArrayList<>();
        List<String> additionKeys = new ArrayList<>();
        for (WorldgenInjection.AddBiomePoints.ClimatePointEntry entry : points) {
            var holder = biomeLookup.get(entry.biome());
            if (holder.isEmpty()) {
                IsekaiApi.LOGGER.warn("[Isekai] add_points: biome {} does not exist — point skipped",
                        entry.biome().identifier());
                continue;
            }
            String key = appliedKey(entry.point(), holder.get());
            if (alreadyApplied != null && alreadyApplied.contains(key)) continue;
            if (additionKeys.contains(key)) continue;
            additions.add(Pair.of(entry.point(), holder.get()));
            additionKeys.add(key);
        }
        if (additions.isEmpty()) return false;

        List<Pair<Climate.ParameterPoint, Holder<Biome>>> extended =
                expandValues(parameterList.values(), additions);
        var access = (ClimateParameterListAccessor) (Object) parameterList;
        access.isekai$setValues(extended);
        access.isekai$setIndex(Climate.RTree.create(extended));

        // The mutation landed: only now record the rows as applied, refresh
        // the memoized possible-biome set (it may already have been computed
        // by an earlier generator validation), and refresh any Isekai
        // delegating wrapper sitting on top of this source.
        APPLIED.computeIfAbsent(parameterList, ignored ->
                Collections.synchronizedSet(new java.util.HashSet<>())).addAll(additionKeys);
        ((BiomeSourceAccessor) (Object) multiNoise).isekai$setPossibleBiomes(Suppliers.memoize(() ->
                extended.stream().map(Pair::getSecond).distinct().collect(ImmutableSet.toImmutableSet())));
        if (source instanceof CoexistenceBiomeSource coexistence) {
            coexistence.resetPossibleBiomes();
        } else if (source instanceof OverrideBiomeSource override) {
            override.resetPossibleBiomes();
        }

        if (either.right().isPresent()) {
            IsekaiApi.LOGGER.warn("[Isekai] add_points: extended the shared multi-noise preset {} "
                    + "(+{} row(s)); every dimension using this preset now sees the new points",
                    either.right().map(h -> h.unwrapKey()
                            .map(k -> k.identifier().toString()).orElse("<direct>")).orElse("<direct>"),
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

    /**
     * Whether every resolvable row of {@code points} is already recorded on
     * {@code source}'s table. The applier's late-pass guard uses this to tell
     * "already applied, nothing to do" from "new work arriving after levels
     * exist". Sources the applier would skip anyway (not multi-noise,
     * TerraBlender present, unresolvable biomes) count as fully applied.
     */
    public static boolean fullyApplied(BiomeSource source,
                                       List<WorldgenInjection.AddBiomePoints.ClimatePointEntry> points,
                                       HolderGetter<Biome> biomeLookup) {
        if (points.isEmpty()) return true;
        if (IsekaiPlatforms.get().isModLoaded("terrablender")) return true;
        BiomeSource effective = unwrap(source);
        if (!(effective instanceof MultiNoiseBiomeSource multiNoise)) return true;
        var either = ((MultiNoiseBiomeSourceAccessor) (Object) multiNoise).isekai$parameters();
        Climate.ParameterList<Holder<Biome>> parameterList = either.map(
                left -> left,
                preset -> preset.value().parameters());
        Set<String> applied;
        synchronized (APPLIED) {
            applied = APPLIED.get(parameterList);
        }
        if (applied == null) return false;
        for (WorldgenInjection.AddBiomePoints.ClimatePointEntry entry : points) {
            var holder = biomeLookup.get(entry.biome());
            if (holder.isEmpty()) continue;
            if (!applied.contains(appliedKey(entry.point(), holder.get()))) return false;
        }
        return true;
    }

    private static String appliedKey(Climate.ParameterPoint point, Holder<Biome> biome) {
        String biomeId = biome.unwrapKey()
                .map(k -> k.identifier().toString())
                .orElseGet(() -> "direct@" + System.identityHashCode(biome.value()));
        return point + "|" + biomeId;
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
