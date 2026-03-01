package com.mike.document.scheduler;

import com.mike.document.config.BatchConfig;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.repository.DocumentRepository;
import com.mike.document.service.DocumentService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SubmitScheduler extends BaseScheduler {

    private final DocumentService documentService;

    public SubmitScheduler(DocumentRepository documentRepository,
                           BatchConfig batchConfig,
                           DocumentService documentService) {
        super(documentRepository, batchConfig);
        this.documentService = documentService;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.submit.delay:1m}")
    public void processDraftDocuments() {
        processDocuments(DocumentStatus.DRAFT,
                documentService::submitDocuments,
                "SubmitScheduler");
    }
}
