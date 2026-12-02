package com.noljo.nolzo.global.aop.idempotent;

import com.fasterxml.jackson.databind.JsonNode;

record IdempotencyEntry(
        IdempotencyStatus status,
        String requestHash,
        JsonNode response
) {

    static IdempotencyEntry processing(String requestHash) {
        return new IdempotencyEntry(IdempotencyStatus.PROCESSING, requestHash, null);
    }

    static IdempotencyEntry succeeded(String requestHash, JsonNode response) {
        return new IdempotencyEntry(IdempotencyStatus.SUCCEEDED, requestHash, response);
    }
}
