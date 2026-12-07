package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.impl.MobSpawnScope;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Applies the per-(dimension, biome) mob spawn rule to every natural spawn attempt.
 *
 * <p>{@code NaturalSpawner#mobsAt} resolves the biome, asks the chunk generator's
 * {@code getMobsAt}, returns the nether fortress list before ever reading the biome
 * otherwise, and (on NeoForge) hands the result to {@code EventHooks#getPotentialSpawns}.
 * This hook sits at its RETURN — after every other mod's additions, which the rule must
 * also see — exactly as the 1.21.1 cell hooks it. Redirecting the inner {@code getMobsAt}
 * call instead would scope the list before NeoForge's {@code PotentialSpawns} event runs,
 * so entries other mods add there would escape the dimension rule.
 *
 * <p>The fortress override is deliberately skipped via
 * {@link NaturalSpawner#isInNetherFortressBounds}: it never went through the biome list,
 * and 2.x never scoped fortress spawns either. On Fabric there is no such event, so the
 * RETURN list is the generator's list, unchanged in meaning.
 *
 * <p>Only a rule-bearing pair is touched; every other spawn pays one map lookup. The
 * returned list keeps the original {@link MobSpawnSettings.SpawnerData} instances whose
 * weight did not change, because {@code NaturalSpawner#canSpawnMobAt} re-reads the list
 * and checks {@code contains(data)} by identity.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMobsAtMixin {

    @Inject(method = "mobsAt", at = @At("RETURN"), cancellable = true)
    private static void isekai$scopeMobsAt(ServerLevel level,
                                            StructureManager structureManager,
                                            ChunkGenerator generator,
                                            MobCategory category,
                                            BlockPos pos,
                                            CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> cir) {
        if (MobSpawnScope.isEmpty()) return;
        WeightedList<MobSpawnSettings.SpawnerData> original = cir.getReturnValue();
        if (original == null) return;
        // Resolve the pair before the fortress probe: a dimension/biome without a rule pays no
        // structure lookup, and the probe only matters when this hook would change the list.
        Holder<Biome> target = level.getBiome(pos);
        if (!MobSpawnScope.hasRulesFor(level.dimension(), target)) return;
        // The fortress override never went through the biome list; leave it as 2.x did.
        if (NaturalSpawner.isInNetherFortressBounds(pos, level, category, structureManager)) return;
        // Another mod's PotentialSpawns handler can cancel to an empty list, which reaches us
        // exactly like a genuinely empty one; never resurrect it with the rule's additions.
        if (original.isEmpty()) return;

        List<net.minecraft.util.random.Weighted<MobSpawnSettings.SpawnerData>> scoped =
                MobSpawnScope.apply(level.dimension(), target, category, original.unwrap());
        if (scoped != original.unwrap()) {
            cir.setReturnValue(WeightedList.of(scoped));
        }
    }
}
