package com.kuronami.isekaiapi;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * Shared constants for Isekai API. The loader entry point (for example
 * {@code NeoForgeIsekaiApi} on NeoForge) is the {@code @Mod} class; this holder stays
 * loader-neutral so common code and consumers can reference the mod id, logger and
 * version without depending on a loader API.
 */
public final class IsekaiApi {
    public static final String MODID = "isekai_api";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Mod version, set from the loader entry point at construction (single source of
     * truth = the published artifact's mod metadata version), so it can never drift
     * from the published artifact the way a hardcoded constant did. {@code "unknown"}
     * only if accessed before the loader entry point runs, which the mod's own code
     * never does.
     */
    private static volatile String version = "unknown";

    /** @return this mod's version string (e.g. {@code "1.1.0"}). */
    public static String version() {
        return version;
    }

    static void setVersion(String newVersion) {
        version = newVersion;
    }

    public IsekaiApi() {}
}
