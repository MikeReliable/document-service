package com.mike.document.dto;

import java.time.Instant;

public record HistoryResponse(
        Long id,
        String action,
        String initiator,
        String comment,
        Instant actionDate
) {}