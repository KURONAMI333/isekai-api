package com.kuronami.isekaiapi.impl;

import net.minecraft.world.level.levelgen.VerticalAnchor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link VerticalAnchor} resolution: 26.4's {@link VerticalAnchor#resolveY} adds the anchor
 * offset to the dimension's sea level for {@code RELATIVE_TO_SEA_LEVEL}, so the query API must
 * report the same Y instead of collapsing the anchor to 0.
 */
class HeightProviderExtractionTest {

    private static final int BOTTOM = -64;
    private static final int TOP = 319;
    private static final int SEA_LEVEL = 63;

    @Test
    void relativeToSeaLevelAddsTheOffsetToSeaLevel() {
        assertEquals(SEA_LEVEL + 10,
                HeightProviderExtraction.anchorToY(VerticalAnchor.relativeToSeaLevel(10), BOTTOM, TOP, SEA_LEVEL));
        assertEquals(SEA_LEVEL - 8,
                HeightProviderExtraction.anchorToY(VerticalAnchor.relativeToSeaLevel(-8), BOTTOM, TOP, SEA_LEVEL));
        assertEquals(SEA_LEVEL,
                HeightProviderExtraction.anchorToY(VerticalAnchor.seaLevel(), BOTTOM, TOP, SEA_LEVEL));
    }

    @Test
    void otherAnchorsIgnoreSeaLevel() {
        assertEquals(42, HeightProviderExtraction.anchorToY(VerticalAnchor.absolute(42), BOTTOM, TOP, SEA_LEVEL));
        assertEquals(BOTTOM + 5,
                HeightProviderExtraction.anchorToY(VerticalAnchor.aboveBottom(5), BOTTOM, TOP, SEA_LEVEL));
        assertEquals(TOP - 5,
                HeightProviderExtraction.anchorToY(VerticalAnchor.belowTop(5), BOTTOM, TOP, SEA_LEVEL));
    }
}
