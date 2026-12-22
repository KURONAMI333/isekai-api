package com.kuronami.isekaiapi.validation;

import java.util.List;
import org.jetbrains.annotations.ApiStatus;

/**
 * Result of one wood-set audit: how many sets were found, how many checks ran, how
 * many were skipped (not visible to the resource manager), and the findings.
 */
@ApiStatus.Internal
public record WoodAuditReport(int sets, int checks, int skipped, List<WoodAuditFinding> findings) {

    public WoodAuditReport {
        findings = List.copyOf(findings);
    }

    public boolean isOk() {
        return findings.isEmpty();
    }

    static WoodAuditReport empty() {
        return new WoodAuditReport(0, 0, 0, List.of());
    }
}
