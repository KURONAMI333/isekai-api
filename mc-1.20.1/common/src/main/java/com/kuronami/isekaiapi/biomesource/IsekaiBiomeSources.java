package com.kuronami.isekaiapi.biomesource;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.biome.BiomeSource;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's {@link BiomeSource} types for {@code BuiltInRegistries.BIOME_SOURCE}.
 * Datapack consumers reference them via {@code "type": "isekai_api:<name>"} inside a
 * dimension's {@code biome_source} field. The loader entry point registers each
 * supplier here into the vanilla registry.
 *
 * <p>Currently registered:
 * <ul>
 *   <li>{@code isekai_api:rule} — assigns biomes by evaluating
 *       {@link com.kuronami.isekaiapi.api.biomesource.BiomeZone} rules in order. See
 *       {@link RuleBiomeSource}.</li>
 *   <li>{@code isekai_api:climate_zones} — maps climate noise onto biome zones. See
 *       {@link ClimateZonesBiomeSource}.</li>
 *   <li>{@code isekai_api:override} — replaces the biome inside zone footprints of another
 *       source, delegating everything else to it. See {@link OverrideBiomeSource}.</li>
 *   <li>{@code isekai_api:coexistence} — the runtime wrapper the injection applier installs
 *       for biome-replacement declarations. Registered so the wrapped source encodes
 *       through {@link BiomeSource#CODEC} (world-settings saves) instead of logging an
 *       unregistered-holder error; entries are runtime state and are rebuilt by the
 *       applier on every start. See
 *       {@link com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource}.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiBiomeSources {

    public static final Supplier<Codec<? extends BiomeSource>> RULE =
            () -> RuleBiomeSource.KEY_CODEC;

    public static final Supplier<Codec<? extends BiomeSource>> CLIMATE_ZONES =
            () -> ClimateZonesBiomeSource.KEY_CODEC;

    public static final Supplier<Codec<? extends BiomeSource>> OVERRIDE =
            () -> OverrideBiomeSource.KEY_CODEC;

    public static final Supplier<Codec<? extends BiomeSource>> COEXISTENCE =
            () -> com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource.KEY_CODEC;

    private IsekaiBiomeSources() {}
}
