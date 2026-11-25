package com.noljo.nolzo.event.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EventEdgeCachePolicy {

    private final String cacheControl;

    public EventEdgeCachePolicy(
            @Value("${app.event.edge-cache.browser-max-age-seconds:1}") long browserMaxAgeSeconds,
            @Value("${app.event.edge-cache.shared-max-age-seconds:30}") long sharedMaxAgeSeconds,
            @Value("${app.event.edge-cache.stale-while-revalidate-seconds:30}") long staleWhileRevalidateSeconds,
            @Value("${app.event.edge-cache.stale-if-error-seconds:300}") long staleIfErrorSeconds
    ) {
        requireNonNegative(browserMaxAgeSeconds, "browser-max-age-seconds");
        requireNonNegative(sharedMaxAgeSeconds, "shared-max-age-seconds");
        requireNonNegative(staleWhileRevalidateSeconds, "stale-while-revalidate-seconds");
        requireNonNegative(staleIfErrorSeconds, "stale-if-error-seconds");

        this.cacheControl = "public, max-age=" + browserMaxAgeSeconds
                + ", s-maxage=" + sharedMaxAgeSeconds
                + ", stale-while-revalidate=" + staleWhileRevalidateSeconds
                + ", stale-if-error=" + staleIfErrorSeconds;
    }

    public String cacheControl() {
        return cacheControl;
    }

    private void requireNonNegative(long value, String propertyName) {
        if (value < 0) {
            throw new IllegalArgumentException(propertyName + " must be greater than or equal to zero");
        }
    }
}
