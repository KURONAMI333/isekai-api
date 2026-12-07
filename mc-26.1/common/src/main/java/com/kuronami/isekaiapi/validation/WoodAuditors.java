package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.IsekaiApi;
import java.util.Objects;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Process-wide holder for the installed {@link WoodAuditor}, mirroring
 * {@code IsekaiPlatforms}. Without an install (unit tests, datagen) the audit
 * degrades to an empty report: {@code /isekai validate} then reports only the
 * datapack validation result, which is the same answer as a namespace holding no
 * wood sets.
 */
@ApiStatus.Internal
public final class WoodAuditors {

    private static volatile @Nullable WoodAuditor auditor;

    /** Whether the missing-auditor info line has been emitted for this process. */
    private static volatile boolean warnedMissingAuditor;

    private WoodAuditors() {}

    public static void set(WoodAuditor implementation) {
        auditor = Objects.requireNonNull(implementation, "implementation");
        warnedMissingAuditor = false;
    }

    public static WoodAuditReport audit(String namespace, ResourceManager resources) {
        WoodAuditor installed = auditor;
        if (installed != null) {
            return installed.audit(namespace, resources);
        }
        // The Fabric cell ships no WoodSet API, so no auditor is ever installed there.
        // Say so once instead of letting /isekai validate look like the wood audit ran.
        if (!warnedMissingAuditor) {
            warnedMissingAuditor = true;
            IsekaiApi.LOGGER.info(
                    "[Isekai] WoodSet auditor is not installed on this loader; skipping wood audit");
        }
        return WoodAuditReport.empty();
    }
}
