package com.mike.document.service;

import com.mike.document.dto.DocumentActionResult;

import java.util.List;
import java.util.Map;

@FunctionalInterface
interface ChunkProcessor {
    void process(List<Long> chunk, String initiator, Map<Long, DocumentActionResult> results);
}
