package com.mike.document.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateDocumentRequest(
        @NotBlank String author,
        @NotBlank String title
) {}