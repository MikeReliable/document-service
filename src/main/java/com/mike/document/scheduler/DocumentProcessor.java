package com.mike.document.scheduler;

import com.mike.document.dto.DocumentActionResult;

import java.util.List;

@FunctionalInterface
interface DocumentProcessor {
    List<DocumentActionResult> process(List<Long> ids, String initiator);
}
