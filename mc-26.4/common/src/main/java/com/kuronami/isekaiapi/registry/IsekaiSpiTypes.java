package com.kuronami.isekaiapi.registry;

import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.TransitionRule;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Accessors for Isekai's five custom {@code MapCodec} registries — the open extension
 * points behind {@link IsekaiRegistries}. The registries themselves are created and
 * populated by the loader entry point, which installs a supplier for each live
 * registry through the {@code install...Registry} methods below; before that install
 * (datagen, unit tests without the mod loaded) every supplier throws, mirroring a
 * registry that does not exist yet.
 *
 * <p>Built-in variant ids ({@code y_in_range}, {@code linear}, …) stay under the
 * {@code isekai_api} namespace, owned by the loader registration. The legacy
 * {@code isekai:} prefix used in older datapacks is accepted as a deprecated alias by
 * {@link IsekaiDispatch}.
 */
@ApiStatus.Internal
public final class IsekaiSpiTypes {

    private IsekaiSpiTypes() {}

    private static volatile Supplier<Registry<MapCodec<? extends SpatialPredicate>>> spatialPredicateRegistry =
            () -> { throw new IllegalStateException(
                    "no SpatialPredicate registry installed: the loader entry point must call installSpatialPredicateRegistry(...)"); };
    private static volatile Supplier<Registry<MapCodec<? extends RemapStrategy>>> remapStrategyRegistry =
            () -> { throw new IllegalStateException(
                    "no RemapStrategy registry installed: the loader entry point must call installRemapStrategyRegistry(...)"); };
    private static volatile Supplier<Registry<MapCodec<? extends BiomeZone>>> biomeZoneRegistry =
            () -> { throw new IllegalStateException(
                    "no BiomeZone registry installed: the loader entry point must call installBiomeZoneRegistry(...)"); };
    private static volatile Supplier<Registry<MapCodec<? extends SurfaceAnchor>>> surfaceAnchorRegistry =
            () -> { throw new IllegalStateException(
                    "no SurfaceAnchor registry installed: the loader entry point must call installSurfaceAnchorRegistry(...)"); };
    private static volatile Supplier<Registry<MapCodec<? extends TransitionRule>>> transitionRuleRegistry =
            () -> { throw new IllegalStateException(
                    "no TransitionRule registry installed: the loader entry point must call installTransitionRuleRegistry(...)"); };

    // ---- SpatialPredicate ------------------------------------------------

    public static final Supplier<Registry<MapCodec<? extends SpatialPredicate>>> SPATIAL_PREDICATE_REGISTRY =
            () -> spatialPredicateRegistry.get();

    public static void installSpatialPredicateRegistry(
            Supplier<Registry<MapCodec<? extends SpatialPredicate>>> registry) {
        spatialPredicateRegistry = Objects.requireNonNull(registry, "registry");
    }

    // ---- RemapStrategy ---------------------------------------------------

    public static final Supplier<Registry<MapCodec<? extends RemapStrategy>>> REMAP_STRATEGY_REGISTRY =
            () -> remapStrategyRegistry.get();

    public static void installRemapStrategyRegistry(
            Supplier<Registry<MapCodec<? extends RemapStrategy>>> registry) {
        remapStrategyRegistry = Objects.requireNonNull(registry, "registry");
    }

    // ---- BiomeZone -------------------------------------------------------

    public static final Supplier<Registry<MapCodec<? extends BiomeZone>>> BIOME_ZONE_REGISTRY =
            () -> biomeZoneRegistry.get();

    public static void installBiomeZoneRegistry(
            Supplier<Registry<MapCodec<? extends BiomeZone>>> registry) {
        biomeZoneRegistry = Objects.requireNonNull(registry, "registry");
    }

    // ---- SurfaceAnchor ---------------------------------------------------

    public static final Supplier<Registry<MapCodec<? extends SurfaceAnchor>>> SURFACE_ANCHOR_REGISTRY =
            () -> surfaceAnchorRegistry.get();

    public static void installSurfaceAnchorRegistry(
            Supplier<Registry<MapCodec<? extends SurfaceAnchor>>> registry) {
        surfaceAnchorRegistry = Objects.requireNonNull(registry, "registry");
    }

    // ---- TransitionRule --------------------------------------------------

    public static final Supplier<Registry<MapCodec<? extends TransitionRule>>> TRANSITION_RULE_REGISTRY =
            () -> transitionRuleRegistry.get();

    public static void installTransitionRuleRegistry(
            Supplier<Registry<MapCodec<? extends TransitionRule>>> registry) {
        transitionRuleRegistry = Objects.requireNonNull(registry, "registry");
    }
}
