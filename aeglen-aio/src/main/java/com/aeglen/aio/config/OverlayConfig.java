package com.aeglen.aio.config;

import java.util.List;

/** Paint overlay layout. */
public record OverlayConfig(boolean enabled, List<OverlayField> fields, int refreshMillis) {

    public OverlayConfig {
        fields = Checks.list(fields, "overlay.fields");
        Checks.unique(fields, f -> f, "overlay.fields");
        Checks.range(refreshMillis, 50, 10_000, "overlay.refreshMillis");
    }
}
