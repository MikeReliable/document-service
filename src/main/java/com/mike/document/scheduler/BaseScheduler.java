package com.mike.document.scheduler;

import com.mike.document.config.BatchConfig;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.dto.DocumentActionResult;
import com.mike.document.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public abstract class BaseScheduler {

    private final DocumentRepository documentRepository;
    private final BatchConfig batchConfig;

    void processDocuments(DocumentStatus status,
                          DocumentProcessor processor,
                          String schedulerName) {
        long startTime = System.currentTimeMillis();
        log.info("{} started at {}", schedulerName, Instant.now());
        int batchSize = batchConfig.getBatchSize();

        List<Long> ids = documentRepository.findIdsByStatus(status, PageRequest.of(0, batchSize));
        if (ids.isEmpty()) {
            log.info("No {} documents to process", status);
            return;
        }

        log.info("Found {} {} documents to process", ids.size(), status);
        List<DocumentActionResult> results = processor.process(ids, "system");

        long success = results.stream().filter(r -> "SUCCESS".equals(r.status())).count();
        long conflict = results.stream().filter(r -> "CONFLICT".equals(r.status())).count();
        long errors = results.size() - success - conflict;

        long duration = System.currentTimeMillis() - startTime;
        log.info("{} finished in {} ms: processed {}, success {}, conflict {}, errors {}",
                schedulerName, duration, ids.size(), success, conflict, errors);

        long remaining = documentRepository.countByStatus(status);
        log.info("Remaining {} documents: {}", status, remaining);
    }
}