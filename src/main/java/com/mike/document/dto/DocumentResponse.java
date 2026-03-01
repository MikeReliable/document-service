package com.mike.document.dto;

import com.mike.document.domain.enums.DocumentStatus;

import java.time.Instant;
import java.util.List;

public record DocumentResponse(
        Long id,
        String uniqueNumber,
        String author,
        String title,
        DocumentStatus status,
        Instant createdDate,
        Instant updatedDate,
        List<HistoryResponse> histories
) {}