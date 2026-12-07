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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression for B1: per-scope removal removes only the stale scope on reload while preserving
 * sibling scopes and the opposite layer kind on the same dimension key.
 */
class IsekaiRemapImplScopeRemovalTest {

    private static final ResourceKey<DimensionType> SKY = ResourceKey.create(
            Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath("sky_world", "sky"));
    private static final ResourceKey<DimensionType> FROZEN = ResourceKey.create(
            Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath("frozen_world", "frozen"));

    private static WorldshapeDescriptor descriptor(Scope scope, int minY, int maxY) {
        return WorldshapeDescriptor.builder()
                .scope(scope)
                .playableRange(new VerticalRange(minY, maxY, HeightDistribution.UNIFORM))
                .surfaceAnchor(new SurfaceAnchor.FixedY(minY))
                .oreStrategy(new RemapStrategy.Identity())
                .structureStrategy(new RemapStrategy.Identity())
                .mobSpawnStrategy(new RemapStrategy.Identity())
                .defaultStructurePredicate(new SpatialPredicate.Always())
                .build();
    }

    @Test
    void removingOneLayeredScopeKeepsSiblingLayeredScopeAndSingleLayer() {
        IsekaiRemapImpl remap = new IsekaiRemapImpl();
        Scope skyScope = Scope.of(Level.OVERWORLD, SKY);
        Scope frozenScope = Scope.of(Level.OVERWORLD, FROZEN);

        LayeredDescriptor skyLayer = new LayeredDescriptor(
                new VerticalRange(0, 128, HeightDistribution.UNIFORM),
                descriptor(skyScope, 0, 128),
                new TransitionRule.Hard());
        LayeredDescriptor frozenLayer = new LayeredDescriptor(
                new VerticalRange(0, 256, HeightDistribution.UNIFORM),
                descriptor(frozenScope, 0, 256),
                new TransitionRule.Hard());

        remap.declareLayeredWorldshape(Level.OVERWORLD, List.of(skyLayer));
        remap.declareLayeredWorldshape(Level.OVERWORLD, List.of(frozenLayer));
        remap.declareWorldshape(descriptor(skyScope, 10, 200));

        remap.removeLayeredScope(skyScope);

        assertTrue(remap.getActiveLayers(Level.OVERWORLD, d -> SKY).isEmpty(),
                "removed sky layered stack must not linger");
        assertEquals(1, remap.getActiveLayers(Level.OVERWORLD, d -> FROZEN).size(),
                "sibling frozen layered stack must survive");
        assertTrue(remap.getActiveDescriptor(Level.OVERWORLD, d -> SKY).isPresent(),
                "single-layer declaration on the same scope must not be wiped by layered removal");
        assertTrue(remap.getDeclaredDimensions().contains(Level.OVERWORLD));

        remap.removeLayeredScope(frozenScope);
        remap.removeSingleLayerScope(skyScope);

        assertTrue(remap.getActiveLayers(Level.OVERWORLD, d -> FROZEN).isEmpty());
        assertTrue(remap.getActiveDescriptor(Level.OVERWORLD, d -> SKY).isEmpty());
        assertFalse(remap.getDeclaredDimensions().contains(Level.OVERWORLD),
                "dimension key must be cleared once all scopes are gone");
    }
}
