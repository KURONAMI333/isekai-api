package com.kuronami.isekaiapi.validation;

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

    private WoodAuditors() {}

    public static void set(WoodAuditor implementation) {
        auditor = Objects.requireNonNull(implementation, "implementation");
    }

    public static WoodAuditReport audit(String namespace, ResourceManager resources) {
        WoodAuditor installed = auditor;
        return installed == null
                ? WoodAuditReport.empty()
                : installed.audit(namespace, resources);
    }
}
