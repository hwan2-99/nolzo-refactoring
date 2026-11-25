package com.noljo.nolzo.event.cache;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CaffeineEventLocalCacheAdapterTest {

    private final CaffeineEventLocalCacheAdapter cache =
            new CaffeineEventLocalCacheAdapter(10_000L, 100L);

    @Test
    void 상세_JSON을_저장하고_삭제한다() {
        cache.put(1L, "detail");

        assertThat(cache.findById(1L)).contains("detail");

        cache.evict(1L);
        assertThat(cache.findById(1L)).isEmpty();
    }

    @Test
    void 목록_JSON을_저장하고_삭제한다() {
        cache.putAll("list");

        assertThat(cache.findAll()).contains("list");

        cache.evictAll();
        assertThat(cache.findAll()).isEmpty();
    }
}
