package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.biomesource.ZoneContext;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.api.remap.BiomeSelection;
import com.kuronami.isekaiapi.biomesource.OverrideBiomeSource;
import com.kuronami.isekaiapi.biomesource.RuleBiomeSource;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * A delegating {@link BiomeSource} that applies the biome-replacement
 * injections ({@code force_placement}, {@code replace_partially},
 * {@code replace_fully}) on top of a wrapped source.
 *
 * <p>Evaluation asks the delegate once, builds a {@link ZoneContext} around
 * that answer (so {@code base_biome} and {@code climate} zones read the same
 * sample the delegate just produced), then tries the entries in category
 * order — force first (immediate return on a zone hit), then partial
 * replacements (target selection <em>and</em> zone), then full replacements
 * (target selection only). Within a category, entries run in the order the
 * applier sorted them (priority, then declaration id). No hit returns the
 * delegate's answer unchanged, which is what makes a wrapped dimension with
 * no matching declaration indistinguishable from vanilla.
 *
 * <p>{@link #collectPossibleBiomes()} is the delegate's set plus every
 * replacement biome. Biomes a full replacement displaces are deliberately
 * <em>kept</em>: the set also feeds feature sorting and biome lookup for
 * other systems, and dropping a biome other code expects to find is a louder
 * failure than sorting features for a biome that never wins a position.
 *
 * <p>This type is created at runtime by the injection applier and is not
 * meant to be authored in datapack JSON. Its {@link #CODEC} exists to satisfy
 * the {@link BiomeSource} contract (it carries the delegate and drops entries
 * on encode). It is registered under {@code isekai_api:coexistence} so stray
 * encodes cannot fail on an unregistered type, but live saves never write it:
 * the world-settings save swaps wrapped sources back to their delegates for
 * the duration of the write (see {@code WorldGenSettingsEncodeMixin}, which
 * hooks the {@code SavedDataStorage} encode on 26.2), so the saved settings
 * only ever carry the original biome source and a world stays openable after
 * this mod is removed.
 */
@ApiStatus.Internal
public final class CoexistenceBiomeSource extends BiomeSource {

    /** Which replacement rule an entry applies. */
    public enum Kind {
        /** Zone hit answers the replacement immediately, whatever the base said. */
        FORCE,
        /** Replacement applies where the base matches the selection and the zone holds. */
        PARTIAL,
        /** Replacement applies wherever the base matches the selection. */
        FULLY
    }

    /**
     * One resolved replacement rule: the public declaration with its biome key
     * already turned into a holder, ready to answer {@code getNoiseBiome}.
     */
    public record PreparedEntry(Kind kind, Holder<Biome> replacement, BiomeSelection targets,
                                BiomeZone zone, int priority, Identifier id) {
        public PreparedEntry {
            if (zone == null && kind != Kind.FULLY) {
                zone = new BiomeZone.Always();
            }
            if (targets == null) {
                targets = BiomeSelection.EMPTY;
            }
        }

        private PreparedEntry withWorldSeed(long worldSeed) {
            if (zone == null) return this;
            return new PreparedEntry(kind, replacement, targets, zone.withWorldSeed(worldSeed),
                    priority, id);
        }
    }

    /**
     * Codec satisfying the {@link BiomeSource} contract for this runtime-only
     * wrapper. Carries the delegate only; entries are runtime state created by
     * the applier, never decoded from JSON.
     */
    public static final MapCodec<CoexistenceBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("base").forGetter(source -> source.delegate),
            Codec.STRING.optionalFieldOf("injections_marker", "").forGetter(source -> ""))
            .apply(i, (base, ignored) -> new CoexistenceBiomeSource(base, List.of())));

    private final BiomeSource delegate;
    private final List<PreparedEntry> entries;
    private volatile List<PreparedEntry> activeEntries;
    private volatile boolean bound;

    public CoexistenceBiomeSource(BiomeSource delegate, List<PreparedEntry> entries) {
        this.delegate = delegate;
        this.entries = List.copyOf(entries);
        this.activeEntries = this.entries;
    }

    /**
     * Build a wrapper from already-sorted declarations, resolving replacement
     * biome keys through {@code resolver}. Declarations that are not biome
     * replacements are ignored; a replacement key that does not resolve is
     * logged and skipped. Returns empty when no entry survived — the caller
     * must then leave the generator alone.
     */
    public static Optional<CoexistenceBiomeSource> fromInjections(
            BiomeSource delegate,
            Collection<Map.Entry<Identifier, WorldgenInjection>> sortedInjections,
            Function<ResourceKey<Biome>, Optional<Holder<Biome>>> resolver) {
        List<PreparedEntry> prepared = new ArrayList<>();
        for (Map.Entry<Identifier, WorldgenInjection> entry : sortedInjections) {
            Identifier id = entry.getKey();
            PreparedEntry resolved = resolve(id, entry.getValue(), resolver);
            if (resolved != null) prepared.add(resolved);
        }
        if (prepared.isEmpty()) return Optional.empty();
        return Optional.of(new CoexistenceBiomeSource(delegate, prepared));
    }

    private static PreparedEntry resolve(Identifier id, WorldgenInjection injection,
                                         Function<ResourceKey<Biome>, Optional<Holder<Biome>>> resolver) {
        Kind kind;
        ResourceKey<Biome> replacementKey;
        BiomeSelection targets = BiomeSelection.EMPTY;
        BiomeZone zone = null;
        switch (injection) {
            case WorldgenInjection.ForceBiomePlacement force -> {
                kind = Kind.FORCE;
                replacementKey = force.replacement();
                zone = force.zone();
            }
            case WorldgenInjection.ReplaceBiomePartially partial -> {
                kind = Kind.PARTIAL;
                replacementKey = partial.replacement();
                targets = partial.targets();
                zone = partial.zone();
            }
            case WorldgenInjection.ReplaceBiomeFully fully -> {
                kind = Kind.FULLY;
                replacementKey = fully.replacement();
                targets = fully.targets();
            }
            default -> {
                return null;
            }
        }
        Optional<Holder<Biome>> holder = resolver.apply(replacementKey);
        if (holder.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] coexistence injection {}: replacement biome {} "
                    + "does not exist in the registry — declaration skipped", id, replacementKey.identifier());
            return null;
        }
        return new PreparedEntry(kind, holder.get(), targets, zone, injection.priority(), id);
    }

    /** The wrapped source this wrapper delegates to. */
    public BiomeSource delegate() {
        return delegate;
    }

    /** The resolved entries, in evaluation order within each category. */
    public List<PreparedEntry> entries() {
        return entries;
    }

    /**
     * Rebuild every entry's zone against {@code worldSeed} and forward the
     * seed to the wrapped source when it is one of Isekai's own. Mirrors
     * {@code OverrideBiomeSource#bindWorldSeed}: re-binding re-derives from the
     * zones' own seed fields, so calling it twice is harmless.
     */
    public void bindWorldSeed(long worldSeed) {
        this.activeEntries = entries.stream().map(e -> e.withWorldSeed(worldSeed)).toList();
        this.bound = true;
        if (delegate instanceof RuleBiomeSource rule) {
            rule.bindWorldSeed(worldSeed);
        } else if (delegate instanceof OverrideBiomeSource override) {
            override.bindWorldSeed(worldSeed);
        } else if (delegate instanceof CoexistenceBiomeSource nested) {
            nested.bindWorldSeed(worldSeed);
        }
    }

    /** Whether this source (and any Isekai source it wraps) has seen {@link #bindWorldSeed}. */
    public boolean isBound() {
        if (!bound) return false;
        if (delegate instanceof RuleBiomeSource rule) return rule.isBound();
        if (delegate instanceof OverrideBiomeSource override) return override.isBound();
        if (delegate instanceof CoexistenceBiomeSource nested) return nested.isBound();
        return true;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        Stream<Holder<Biome>> replacements = entries.stream().map(PreparedEntry::replacement);
        return Stream.concat(delegate.possibleBiomes().stream(), replacements);
    }

    /**
     * Drop the memoized possible-biome set so the next {@link #possibleBiomes()}
     * recomputes from the delegate. Called by the climate-point applier after
     * it grows the wrapped multi-noise source's table (the delegate's own memo
     * is reset there; this wrapper's memo must not keep serving the old set).
     */
    public void resetPossibleBiomes() {
        ((com.kuronami.isekaiapi.mixin.BiomeSourceAccessor) (Object) this)
                .isekai$setPossibleBiomes(com.google.common.base.Suppliers.memoize(() ->
                        collectPossibleBiomes().distinct()
                                .collect(com.google.common.collect.ImmutableSet.toImmutableSet())));
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    /** Forward the F3 lines to the wrapped source, like the override source does. */
    @Override
    public void addDebugInfo(BiConsumer<String, String> info, BlockPos pos, Climate.Sampler sampler) {
        delegate.addDebugInfo(info, pos, sampler);
    }

    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        NoiseBiomeResolver delegateResolver = delegate.createResolver(sampler);
        Holder<Biome> base = delegateResolver.getNoiseBiome(quartX, quartY, quartZ);
        if (activeEntries.isEmpty()) return base;
        // Zones that ask for the base answer at this position get the sample
        // already taken above, so the delegate is sampled once per position.
        ZoneContext ctx = new ZoneContext(quartX, quartY, quartZ,
                (qx, qy, qz) -> qx == quartX && qy == quartY && qz == quartZ
                        ? base
                        : delegateResolver.getNoiseBiome(qx, qy, qz),
                sampler);
        for (PreparedEntry entry : activeEntries) {
            if (entry.kind() == Kind.FORCE && entry.zone().test(quartX, quartY, quartZ, ctx)) {
                return entry.replacement();
            }
        }
        for (PreparedEntry entry : activeEntries) {
            if (entry.kind() == Kind.PARTIAL
                    && entry.targets().matches(base)
                    && entry.zone().test(quartX, quartY, quartZ, ctx)) {
                return entry.replacement();
            }
        }
        for (PreparedEntry entry : activeEntries) {
            if (entry.kind() == Kind.FULLY && entry.targets().matches(base)) {
                return entry.replacement();
            }
        }
        return base;
    }

    @Override
    public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
        return (x, y, z) -> getNoiseBiome(x, y, z, sampler);
    }
}
