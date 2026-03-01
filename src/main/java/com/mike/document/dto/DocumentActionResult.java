package com.mike.document.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DocumentActionResult(
        Long id,
        String status,
        String message
) {}