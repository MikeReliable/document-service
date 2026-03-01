package com.mike.document.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record DocumentIdsRequest(
        @NotEmpty(message = "Document IDs list must not be empty")
        @Size(min = 1, max = 1000, message = "Number of documents must be between 1 and 1000")
        @Schema(description = "List of document IDs", example = "[1, 2, 3]")
        List<Long> ids
) {}