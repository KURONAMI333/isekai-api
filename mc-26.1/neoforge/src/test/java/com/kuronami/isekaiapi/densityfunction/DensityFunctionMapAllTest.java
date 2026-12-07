package com.kuronami.isekaiapi.densityfunction;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * On 26.1.2 (as on 1.21.1) {@code DensityFunction#mapAll} is the recursive walk: a composite
 * must call {@code mapAll} on each child and then {@code visitor.apply} on its rebuilt self.
 * Vanilla uses this walk to wire noises and insert cache wrappers, so a composite that only
 * applies the visitor to its direct children leaves grandchildren unwired.
 */
class DensityFunctionMapAllTest {

    /** Counts every node the visitor sees and returns it unchanged. */
    private static final class CountingVisitor implements DensityFunction.Visitor {
        final List<DensityFunction> seen = new ArrayList<>();

        @Override
        public DensityFunction apply(DensityFunction f) {
            seen.add(f);
            return f;
        }
    }

    @Test
    void mapAllVisitsEveryNodeOfANestedTree() {
        DensityFunction leafA = DensityFunctions.constant(1.0);
        DensityFunction leafB = DensityFunctions.constant(2.0);
        DensityFunction leafC = DensityFunctions.constant(3.0);
        DensityFunction leafD = DensityFunctions.constant(4.0);
        // abs(step(add(a, multiply(b, c)), 0, d, d)): 4 composites over 5 constant leaves.
        DensityFunction tree = new AbsDF(new StepDF(
                new AddDF(leafA, new MultiplyDF(leafB, leafC)), 0.0, leafD, leafD));

        CountingVisitor visitor = new CountingVisitor();
        DensityFunction result = tree.mapAll(visitor);

        assertEquals(9, visitor.seen.size(), "every composite and every leaf is visited once");
        assertInstanceOf(AbsDF.class, visitor.seen.get(visitor.seen.size() - 1),
                "the root is visited last, after its rebuilt children");
        assertInstanceOf(AbsDF.class, result);
    }

    @Test
    void visitorReplacementReachesGrandchildren() {
        DensityFunction one = DensityFunctions.constant(1.0);
        DensityFunction two = DensityFunctions.constant(2.0);
        DensityFunction three = DensityFunctions.constant(3.0);
        DensityFunction tree = new AbsDF(new AddDF(one, new MultiplyDF(two, three)));
        java.util.Set<DensityFunction> leaves =
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        leaves.addAll(List.of(one, two, three));
        // Replace every original leaf with 10: abs(10 + 10 * 10) = 110.
        DensityFunction replaced = tree.mapAll(f ->
                leaves.contains(f) ? DensityFunctions.constant(10.0) : f);
        assertEquals(110.0, replaced.compute(new DensityFunction.SinglePointContext(0, 0, 0)), 1e-9);
    }
}
