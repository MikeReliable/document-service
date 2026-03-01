package com.mike.document.dto;

import com.mike.document.domain.enums.DocumentStatus;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.List;

public record DocumentSearchRequest(
        List<DocumentStatus> statuses,
        String author,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo
) {}