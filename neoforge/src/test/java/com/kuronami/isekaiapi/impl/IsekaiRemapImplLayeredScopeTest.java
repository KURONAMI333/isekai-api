package com.kuronami.isekaiapi.impl;

import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.query.HeightDistribution;
import com.kuronami.isekaiapi.api.query.VerticalRange;
import com.kuronami.isekaiapi.api.remap.LayeredDescriptor;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.Scope;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.TransitionRule;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behavioural lock for the layered registry: two {@code layered_worldshape} stacks that share a
 * dimension key but declare different {@code required_dimension_types} must coexist, and the
 * active whole stack must follow the level's dimension type.
 *
 * <p>Before 3.1.0 the store kept one list per dimension key, so the second declaration silently
 * replaced the first. These tests use the package-private
 * {@link IsekaiRemapImpl#getActiveLayers(ResourceKey, java.util.function.Function)} seam, so no
 * game snapshot is needed.
 */
class IsekaiRemapImplLayeredScopeTest {

    private static final ResourceKey<Level> OVERWORLD = Level.OVERWORLD;
    private static final ResourceKey<DimensionType> SKY = dimensionType("sky_world", "sky");
    private static final ResourceKey<DimensionType> FROZEN = dimensionType("frozen_world", "frozen");
    private static final ResourceKey<DimensionType> VANILLA = dimensionType("minecraft", "overworld");

    private static ResourceKey<DimensionType> dimensionType(String namespace, String path) {
        return ResourceKey.create(Registries.DIMENSION_TYPE,
                ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static WorldshapeDescriptor descriptor(Scope scope, int priority) {
        return WorldshapeDescriptor.builder()
                .scope(scope)
                .playableRange(new VerticalRange(80, 200, HeightDistribution.UNIFORM))
                .surfaceAnchor(new SurfaceAnchor.WorldSurface())
                .oreStrategy(new RemapStrategy.Linear())
                .structureStrategy(new RemapStrategy.Identity())
                .mobSpawnStrategy(new RemapStrategy.Identity())
                .defaultStructurePredicate(new SpatialPredicate.Always())
                .priority(priority)
                .build();
    }

    private static LayeredDescriptor layer(Scope scope, int priority, int minY, int maxY) {
        return new LayeredDescriptor(
                new VerticalRange(minY, maxY, HeightDistribution.UNIFORM),
                descriptor(scope, priority),
                new TransitionRule.Hard());
    }

    private static List<LayeredDescriptor> stack(Scope scope, int priority) {
        return List.of(
                layer(scope, priority, 0, 128),
                layer(scope, priority, 128, 256));
    }

    private static List<LayeredDescriptor> active(IsekaiRemapImpl remap,
                                                  ResourceKey<DimensionType> levelType) {
        return remap.getActiveLayers(OVERWORLD, dimension -> levelType);
    }

    @Test
    void dimensionTypePicksTheMatchingLayeredStack() {
        List<LayeredDescriptor> sky = stack(Scope.of(OVERWORLD, SKY), 100);
        List<LayeredDescriptor> frozen = stack(Scope.of(OVERWORLD, FROZEN), 100);

        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, sky);
        remap.declareLayeredWorldshape(OVERWORLD, frozen);

        assertEquals(sky, active(remap, SKY),
                "sky_world:sky must resolve to its own stack, not the later declaration");
        assertEquals(frozen, active(remap, FROZEN),
                "frozen_world:frozen must keep its own stack");
        assertTrue(active(remap, VANILLA).isEmpty(),
                "neither restricted stack was written for vanilla's overworld type");
    }

    @Test
    void restrictedStackBeatsUnrestrictedStackForAMatchingType() {
        List<LayeredDescriptor> unrestricted = stack(Scope.of(OVERWORLD), 100);
        List<LayeredDescriptor> sky = stack(Scope.of(OVERWORLD, SKY), 1);

        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, unrestricted);
        remap.declareLayeredWorldshape(OVERWORLD, sky);

        assertEquals(sky, active(remap, SKY),
                "a restricted match wins even with a lower priority");
        assertEquals(unrestricted, active(remap, VANILLA),
                "the unrestricted stack still covers every other world type");
    }

    @Test
    void sameScopeReplacesTheWholeStack() {
        List<LayeredDescriptor> first = stack(Scope.of(OVERWORLD, SKY), 200);
        List<LayeredDescriptor> replacement = stack(Scope.of(OVERWORLD, SKY), 100);

        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, first);
        remap.declareLayeredWorldshape(OVERWORLD, replacement);

        assertEquals(replacement, active(remap, SKY),
                "one scope holds one stack; a new declaration replaces it as a whole");
    }

    @Test
    void twoRestrictedStacksWithUnknownTypeAreAmbiguous() {
        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, stack(Scope.of(OVERWORLD, SKY), 100));
        remap.declareLayeredWorldshape(OVERWORLD, stack(Scope.of(OVERWORLD, FROZEN), 100));

        assertTrue(remap.getActiveLayers(OVERWORLD, dimension -> null).isEmpty(),
                "without a known dimension type, picking either world would be a guess");
    }

    @Test
    void singleRestrictedStackFailsOpenWhenTypeIsUnknown() {
        List<LayeredDescriptor> sky = stack(Scope.of(OVERWORLD, SKY), 100);

        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, sky);

        assertEquals(sky, remap.getActiveLayers(OVERWORLD, dimension -> null),
                "a lone stack keeps the pre-3.0.0 fail-open behaviour");
    }

    @Test
    void removeWorldshapeDropsEveryLayeredStack() {
        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, stack(Scope.of(OVERWORLD, SKY), 100));
        remap.declareLayeredWorldshape(OVERWORLD, stack(Scope.of(OVERWORLD, FROZEN), 100));
        assertEquals(1, remap.getDeclaredDimensions().size(),
                "two stacks for one dimension key are still one declared dimension");

        remap.removeWorldshape(OVERWORLD);

        assertTrue(active(remap, SKY).isEmpty());
        assertTrue(active(remap, FROZEN).isEmpty());
        assertTrue(remap.getDeclaredDimensions().isEmpty());
    }

    @Test
    void clearAllDropsLayeredStacks() {
        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        remap.declareLayeredWorldshape(OVERWORLD, stack(Scope.of(OVERWORLD, SKY), 100));

        remap.clearAll();

        assertTrue(active(remap, SKY).isEmpty());
        assertTrue(remap.getDeclaredDimensions().isEmpty());
    }
}
