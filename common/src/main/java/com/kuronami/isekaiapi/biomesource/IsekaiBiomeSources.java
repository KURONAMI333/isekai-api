package com.kuronami.isekaiapi.biomesource;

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
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiBiomeSources {

    public static final Supplier<MapCodec<? extends BiomeSource>> RULE =
            () -> RuleBiomeSource.CODEC;

    public static final Supplier<MapCodec<? extends BiomeSource>> CLIMATE_ZONES =
            () -> ClimateZonesBiomeSource.CODEC;

    public static final Supplier<MapCodec<? extends BiomeSource>> OVERRIDE =
            () -> OverrideBiomeSource.CODEC;

    private IsekaiBiomeSources() {}
}
