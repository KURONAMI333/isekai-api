package com.kuronami.isekaiapi.fabric;

import org.jetbrains.annotations.ApiStatus;

/**
 * Duck interface the Fabric spawn veto rides on. {@link MobFinalizeSpawnVetoMixin}
 * marks a mob whose {@code finalizeSpawn} was vetoed by a worldshape mob exclusion;
 * the {@code addFreshEntity} mixins on the level classes then refuse to admit a
 * marked entity. This is the Fabric counterpart of NeoForge's
 * {@code FinalizeSpawnEvent#setSpawnCancelled} plus its join-level blocker.
 * @since 3.1.0
 */
@ApiStatus.Internal
public interface IsekaiSpawnCancellable {

    /** Whether a worldshape exclusion vetoed this mob's spawn. */
    boolean isekai$isSpawnCancelled();

    /** Mark this mob as vetoed; the level refuses it at {@code addFreshEntity}. */
    void isekai$markSpawnCancelled();
}
