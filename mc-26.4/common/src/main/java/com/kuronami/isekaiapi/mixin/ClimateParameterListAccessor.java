package com.kuronami.isekaiapi.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Rewrites a climate parameter list in place: the extended value rows and a
 * freshly built {@code RTree} index over them. Both fields are final in
 * vanilla and the original list instance is shared (a preset holder resolves
 * to one list object for every dimension using that preset), so in-place
 * replacement is the only way adding points can take effect for the source
 * that already resolved its parameters.
 */
@ApiStatus.Internal
@Mixin(Climate.ParameterList.class)
public interface ClimateParameterListAccessor {

    /** Replace the list's value rows. */
    @Mutable
    @Accessor("values")
    void isekai$setValues(List<Pair<Climate.ParameterPoint, Holder<Biome>>> values);

    /** Replace the list's search index. */
    @Mutable
    @Accessor("index")
    void isekai$setIndex(Climate.RTree<Holder<Biome>> index);
}
