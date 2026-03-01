package com.mike.document.service;

import com.mike.document.domain.entity.ApprovalRegistry;
import com.mike.document.domain.entity.Document;
import com.mike.document.domain.entity.DocumentHistory;
import com.mike.document.domain.enums.ActionType;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.exception.ConcurrentModificationException;
import com.mike.document.exception.DocumentNotFoundException;
import com.mike.document.exception.InvalidStatusException;
import com.mike.document.exception.RegistryException;
import com.mike.document.repository.ApprovalRegistryRepository;
import com.mike.document.repository.DocumentHistoryRepository;
import com.mike.document.repository.DocumentRepository;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentTransactionService {

    private final DocumentRepository documentRepository;
    private final DocumentHistoryRepository historyRepository;
    private final ApprovalRegistryRepository registryRepository;

    @Transactional
    public void submitDocument(Long id, String initiator) {
        Document document = documentRepository.findById(id)
                .orElseThrow(() -> new DocumentNotFoundException(id));

        if (document.getStatus() != DocumentStatus.DRAFT) {
            throw new InvalidStatusException("Document is not in DRAFT status");
        }

        document.setStatus(DocumentStatus.SUBMITTED);
        documentRepository.save(document);

        DocumentHistory history = DocumentHistory.builder()
                .document(document)
                .action(ActionType.SUBMIT)
                .initiator(initiator)
                .build();
        historyRepository.save(history);

        log.info("Document {} submitted by {}", id, initiator);
    }

    @Transactional
    public void approveDocument(Long id, String initiator) {
        Document document = documentRepository.findById(id)
                .orElseThrow(() -> new DocumentNotFoundException(id));

        if (document.getStatus() != DocumentStatus.SUBMITTED) {
            throw new InvalidStatusException("Document is not in SUBMITTED status");
        }

        try {
            ApprovalRegistry registry = ApprovalRegistry.builder()
                    .document(document)
                    .registryNumber(generateRegistryNumber())
                    .build();
            registryRepository.save(registry);
            registryRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConcurrentModificationException(id);
        } catch (Exception e) {
            throw new RegistryException("Failed to create registry entry for document " + id, e);
        }

        document.setStatus(DocumentStatus.APPROVED);
        try {
            documentRepository.save(document);
        } catch (OptimisticLockException e) {
            throw new ConcurrentModificationException(id);
        }

        DocumentHistory history = DocumentHistory.builder()
                .document(document)
                .action(ActionType.APPROVE)
                .initiator(initiator)
                .build();
        historyRepository.save(history);

        log.info("Document {} approved by {}", id, initiator);
    }

    private String generateRegistryNumber() {
        return "REG-" + UUID.randomUUID();
    }
}