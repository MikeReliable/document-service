package com.mike.document.scheduler;

import com.mike.document.config.BatchConfig;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.repository.DocumentRepository;
import com.mike.document.service.DocumentService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ApproveScheduler extends BaseScheduler {

    private final DocumentService documentService;

    public ApproveScheduler(DocumentRepository documentRepository,
                            BatchConfig batchConfig,
                            DocumentService documentService) {
        super(documentRepository, batchConfig);
        this.documentService = documentService;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.approve.delay:60000}")
    public void processSubmittedDocuments() {
        processDocuments(DocumentStatus.SUBMITTED,
                documentService::approveDocuments,
                "ApproveScheduler");
    }
}