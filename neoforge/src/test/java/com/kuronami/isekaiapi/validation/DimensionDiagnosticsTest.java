package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.api.remap.Scope;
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
 * Rules behind the two diagnostics added in 3.1.0: the {@code LevelStem} count that makes vanilla
 * show an experimental-settings warning, and declarations that both apply to one dimension type
 * so one silently loses.
 *
 * <p>The server-specific gathering stays in {@link DimensionDiagnostics#validate}; these tests
 * lock the pure decision functions, which is where a wrong threshold or a false positive would
 * live.
 */
class DimensionDiagnosticsTest {

    private static final ResourceKey<DimensionType> SKY = dimensionType("sky_world", "sky");
    private static final ResourceKey<DimensionType> FROZEN = dimensionType("frozen_world", "frozen");
    private static final ResourceKey<DimensionType> VANILLA = dimensionType("minecraft", "overworld");

    private static ResourceKey<DimensionType> dimensionType(String namespace, String path) {
        return ResourceKey.create(Registries.DIMENSION_TYPE,
                ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    @Test
    void vanillaDimensionCountIsNotWarned() {
        assertTrue(DimensionDiagnostics.levelStemCountIssues(3).isEmpty());
    }

    @Test
    void extraOrMissingDimensionsWarnAboutExperimentalSettings() {
        for (int count : new int[]{2, 4, 12}) {
            var issues = DimensionDiagnostics.levelStemCountIssues(count);
            assertEquals(1, issues.size(), "count " + count + " must produce one warning");
            assertEquals(DimensionDiagnostics.Severity.WARN, issues.get(0).severity());
            assertTrue(issues.get(0).message().contains("experimental"),
                    "the warning must explain vanilla's experimental-settings prompt");
        }
    }

    @Test
    void layeredStackShadowingASingleLayerIsWarned() {
        var issues = DimensionDiagnostics.declarationConflictIssues(Level.OVERWORLD,
                List.of(Scope.of(Level.OVERWORLD, SKY)),
                List.of(Scope.of(Level.OVERWORLD, SKY)),
                SKY);

        assertEquals(1, issues.size());
        assertTrue(issues.get(0).message().contains("layered stack takes precedence"));
    }

    @Test
    void twoSingleLayerDeclarationsApplyingToOneTypeAreWarned() {
        var issues = DimensionDiagnostics.declarationConflictIssues(Level.OVERWORLD,
                List.of(Scope.of(Level.OVERWORLD), Scope.of(Level.OVERWORLD, VANILLA)),
                List.of(),
                VANILLA);

        assertEquals(1, issues.size());
        assertEquals(DimensionDiagnostics.Severity.WARN, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("2 worldshape"));
    }

    @Test
    void twoLayeredStacksApplyingToOneTypeAreWarned() {
        var issues = DimensionDiagnostics.declarationConflictIssues(Level.OVERWORLD,
                List.of(),
                List.of(Scope.of(Level.OVERWORLD), Scope.of(Level.OVERWORLD, VANILLA)),
                VANILLA);

        assertEquals(1, issues.size());
        assertTrue(issues.get(0).message().contains("2 layered_worldshape"));
    }

    @Test
    void distinctDimensionTypesAreTheIntendedCoexistence() {
        var issues = DimensionDiagnostics.declarationConflictIssues(Level.OVERWORLD,
                List.of(Scope.of(Level.OVERWORLD, SKY), Scope.of(Level.OVERWORLD, FROZEN)),
                List.of(Scope.of(Level.OVERWORLD, FROZEN)),
                SKY);

        assertTrue(issues.isEmpty(),
                "restricted declarations for different types coexist by design, got: " + issues);
    }

    @Test
    void noDeclarationsProduceNoConflict() {
        assertTrue(DimensionDiagnostics.declarationConflictIssues(Level.OVERWORLD,
                List.of(), List.of(), VANILLA).isEmpty());
    }
}
