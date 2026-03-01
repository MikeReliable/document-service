package com.mike.document.service;

import com.mike.document.config.ProcessingConfig;
import com.mike.document.domain.entity.Document;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.dto.*;
import com.mike.document.exception.*;
import com.mike.document.mapper.DocumentMapper;
import com.mike.document.repository.DocumentRepository;
import com.mike.document.repository.specification.DocumentSpecification;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentMapper documentMapper;
    private final DocumentTransactionService transactionService;
    private final ProcessingConfig processingConfig;

    @Transactional
    public DocumentResponse createDocument(CreateDocumentRequest request, String initiator) {
        log.info("Creating document with author: {}, title: {}, initiator: {}",
                request.author(), request.title(), initiator);

        String uniqueNumber = generateUniqueNumber();

        Document document = Document.builder()
                .uniqueNumber(uniqueNumber)
                .author(request.author())
                .title(request.title())
                .status(DocumentStatus.DRAFT)
                .build();

        Document saved = documentRepository.save(document);

        log.info("Document created with id: {}, uniqueNumber: {}", saved.getId(), saved.getUniqueNumber());

        return documentMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(Long id) {
        Document document = documentRepository.findByIdWithHistories(id)
                .orElseThrow(() -> new DocumentNotFoundException(id));
        return documentMapper.toResponse(document);
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> getDocumentsByIds(List<Long> ids, Pageable pageable) {
        Page<Document> page = documentRepository.findAllByIdIn(ids, pageable);
        return page.stream().map(documentMapper::toResponseWithoutHistories).toList();
    }

    public List<DocumentActionResult> submitDocuments(List<Long> ids, String initiator) {
        return processDocuments(ids, initiator, this::processSubmitChunk, "submit");
    }

    public List<DocumentActionResult> approveDocuments(List<Long> ids, String initiator) {
        return processDocuments(ids, initiator, this::processApproveChunk, "approve");
    }

    private List<DocumentActionResult> processDocuments(List<Long> ids, String initiator,
                                                        ChunkProcessor chunkProcessor,
                                                        String operationName) {
        int chunkSize = processingConfig.getChunkSize();
        int parallelism = processingConfig.getParallelism();
        long timeoutSeconds = processingConfig.getTimeoutSeconds();

        List<List<Long>> chunks = partition(ids, chunkSize);
        Map<Long, DocumentActionResult> resultsMap = new ConcurrentHashMap<>();
        boolean timedOut = false;

        ExecutorService executor = Executors.newFixedThreadPool(parallelism);
        try {
            List<CompletableFuture<Void>> futures = chunks.stream()
                    .map(chunk -> CompletableFuture.runAsync(
                            () -> chunkProcessor.process(chunk, initiator, resultsMap),
                            executor))
                    .toList();

            CompletableFuture<Void> all = CompletableFuture.allOf(
                    futures.toArray(new CompletableFuture[0]));

            try {
                all.get(timeoutSeconds, TimeUnit.SECONDS);
                log.info("All {} chunks processed successfully within timeout", operationName);
            } catch (TimeoutException e) {
                timedOut = true;
                long completed = futures.stream().filter(CompletableFuture::isDone).count();
                log.warn("{} processing timeout after {} seconds, returning partial results. " +
                        "Completed chunks: {}/{}", operationName, timeoutSeconds, completed, futures.size());
                futures.stream()
                        .filter(f -> !f.isDone())
                        .forEach(f -> f.cancel(true));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ProcessingInterruptedException(operationName + " processing interrupted", e);
            } catch (ExecutionException e) {
                log.error("Unexpected error during {} processing", operationName, e.getCause());
            }
        } finally {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        List<DocumentActionResult> orderedResults = new ArrayList<>(ids.size());
        for (Long id : ids) {
            DocumentActionResult result = resultsMap.get(id);
            if (result != null) {
                orderedResults.add(result);
                continue;
            }
            if (timedOut) {
                orderedResults.add(new DocumentActionResult(id, "TIMEOUT",
                        operationName + " processing timed out"));
            } else {
                orderedResults.add(new DocumentActionResult(id, "ERROR",
                        "Missing processing result"));
            }
        }

        return orderedResults;
    }

    private void processSubmitChunk(List<Long> chunk, String initiator, Map<Long, DocumentActionResult> results) {
        for (Long id : chunk) {
            try {
                transactionService.submitDocument(id, initiator);
                results.putIfAbsent(id, new DocumentActionResult(id, "SUCCESS", null));
            } catch (DocumentNotFoundException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "NOT_FOUND", e.getMessage()));
            } catch (InvalidStatusException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "CONFLICT", e.getMessage()));
            } catch (Exception e) {
                log.error("Unexpected error submitting document {}", id, e);
                results.putIfAbsent(id, new DocumentActionResult(id, "ERROR", e.getMessage()));
            }
        }
    }

    private void processApproveChunk(List<Long> chunk, String initiator, Map<Long, DocumentActionResult> results) {
        for (Long id : chunk) {
            try {
                transactionService.approveDocument(id, initiator);
                results.putIfAbsent(id, new DocumentActionResult(id, "SUCCESS", null));
            } catch (DocumentNotFoundException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "NOT_FOUND", e.getMessage()));
            } catch (InvalidStatusException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "CONFLICT", e.getMessage()));
            } catch (RegistryException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "REGISTRY_ERROR", e.getMessage()));
            } catch (ConcurrentModificationException | OptimisticLockException | DataIntegrityViolationException e) {
                results.putIfAbsent(id, new DocumentActionResult(id, "CONFLICT", "Concurrent modification"));
            } catch (Exception e) {
                log.error("Unexpected error approving document {}", id, e);
                results.putIfAbsent(id, new DocumentActionResult(id, "ERROR", e.getMessage()));
            }
        }
    }

    private <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> partitions = new ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            partitions.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return partitions;
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> searchDocuments(DocumentSearchRequest request, Pageable pageable) {
        Specification<Document> spec = DocumentSpecification.withFilters(
                request.statuses(),
                request.author(),
                request.createdFrom(),
                request.createdTo()
        );
        Page<Document> page = documentRepository.findAll(spec, pageable);
        return page.map(documentMapper::toResponseWithoutHistories);
    }

    private String generateUniqueNumber() {
        return UUID.randomUUID().toString();
    }

    public ConcurrentTestResult testConcurrentApprove(Long documentId, int threads, int attempts, String initiator) {
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        List<Callable<DocumentActionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            tasks.add(() -> {
                try {
                    transactionService.approveDocument(documentId, initiator);
                    return new DocumentActionResult(documentId, "SUCCESS", null);
                } catch (InvalidStatusException | ConcurrentModificationException e) {
                    return new DocumentActionResult(documentId, "CONFLICT", e.getMessage());
                } catch (Exception e) {
                    return new DocumentActionResult(documentId, "ERROR", e.getMessage());
                }
            });
        }

        int success = 0;
        int conflict = 0;
        int error = 0;

        try {
            List<Future<DocumentActionResult>> futures = executor.invokeAll(tasks);
            for (Future<DocumentActionResult> future : futures) {
                DocumentActionResult result = future.get();
                switch (result.status()) {
                    case "SUCCESS" -> success++;
                    case "CONFLICT" -> conflict++;
                    default -> error++;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProcessingInterruptedException("Concurrent test interrupted", e);
        } catch (Exception e) {
            error = attempts;
        } finally {
            executor.shutdown();
        }

        Document finalDoc = documentRepository.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException(documentId));

        return new ConcurrentTestResult(attempts, success, conflict, error, finalDoc.getStatus());
    }
}
