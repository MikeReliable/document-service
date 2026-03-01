package com.mike.document.dto;

import com.mike.document.domain.enums.DocumentStatus;

public record ConcurrentTestResult(
        int totalAttempts,
        int successCount,
        int conflictCount,
        int errorCount,
        DocumentStatus finalStatus
) {}