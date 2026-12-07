package com.kuronami.isekaiapi.feature;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's neutral feature types in {@code BuiltInRegistries.FEATURE}.
 * Datapack consumers invoke these via {@code "type": "isekai_api:<name>"} inside a
 * configured_feature JSON. The loader entry point registers the singleton instances
 * behind these suppliers.
 *
 * <p>Each feature is neutral — geometry / spatial pattern only, no biome / species / theme
 * baked in. Block / fluid choices are supplied by the consumer through codec fields.
 *
 * <p>Registered types:
 * <ul>
 *   <li>{@code isekai_api:cluster} — connected blob of N blocks (geometric primitive for
 *       moss patches, dirt veins, fungus spreads, etc.).</li>
 *   <li>{@code isekai_api:pool} — a bounded body of fluid dug into the terrain (vanilla
 *       {@code LakeFeature}'s algorithm: ellipsoid-union outline, lined shell, and a containment
 *       test that refuses terrain it would leak out of), sidesteps the
 *       {@code waterlogged_vegetation_patch} grass→dirt trap.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiFeatures {

    private static final ClusterFeature CLUSTER_INSTANCE = new ClusterFeature();
    private static final PoolFeature POOL_INSTANCE = new PoolFeature();

    public static final Supplier<ClusterFeature> CLUSTER = () -> CLUSTER_INSTANCE;
    public static final Supplier<PoolFeature> POOL = () -> POOL_INSTANCE;

    private IsekaiFeatures() {}
}
