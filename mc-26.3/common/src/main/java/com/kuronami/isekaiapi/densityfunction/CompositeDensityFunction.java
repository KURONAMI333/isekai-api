package com.kuronami.isekaiapi.densityfunction;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

/**
 * Package-internal marker for Isekai composite density functions that hold one or more
 * inner {@link DensityFunction} children. Each composite implements the current
 * {@link DensityFunction} sampling and child-rewrite methods itself so recursive
 * rewrites reach every child.
 */
interface CompositeDensityFunction extends DensityFunction {
}
