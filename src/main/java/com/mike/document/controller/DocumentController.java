package com.mike.document.controller;

import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.dto.*;
import com.mike.document.exception.ErrorResponse;
import com.mike.document.exception.InvalidRequestException;
import com.mike.document.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Documents", description = "Document management API")
public class DocumentController {

    private static final int MAX_IDS_REQUEST = 1000;
    private static final int MAX_PAGE_SIZE = 200;

    private final DocumentService documentService;

    @PostMapping
    @Operation(summary = "Create a document",
            description = "Creates a new document in DRAFT status. Unique number is auto-generated.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Document created successfully",
                    content = @Content(schema = @Schema(implementation = DocumentResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<DocumentResponse> createDocument(
            @Valid @RequestBody CreateDocumentRequest request,
            @RequestHeader(value = "X-Initiator", defaultValue = "system") String initiator) {
        DocumentResponse response = documentService.createDocument(request, initiator);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get document by ID",
            description = "Returns a document with its history")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Document found",
                    content = @Content(schema = @Schema(implementation = DocumentResponse.class))),
            @ApiResponse(responseCode = "404", description = "Document not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<DocumentResponse> getDocument(@PathVariable Long id) {
        DocumentResponse response = documentService.getDocumentById(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "Get documents by ID list",
            description = "Batch fetch documents by a list of IDs with pagination and sorting")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Documents retrieved successfully",
                    content = @Content(schema = @Schema(implementation = DocumentResponse.class))),
            @ApiResponse(responseCode = "400", description = "Empty ID list or invalid parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<DocumentResponse>> getDocuments(
            @RequestParam
            @Parameter(description = "List of document IDs", schema = @Schema(type = "array", example = "[1, 2, 3]"))
            List<Long> ids,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDirection) {

        if (ids.isEmpty()) {
            throw new InvalidRequestException("Parameter 'ids' must not be empty");
        }
        if (ids.size() > MAX_IDS_REQUEST) {
            throw new InvalidRequestException("Parameter 'ids' must not exceed " + MAX_IDS_REQUEST);
        }
        if (page < 0) {
            throw new InvalidRequestException("Parameter 'page' must be non-negative");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Parameter 'size' must be between 1 and " + MAX_PAGE_SIZE);
        }

        Sort sort = Sort.by(Sort.Direction.fromString(sortDirection), sortBy);
        Pageable pageable = PageRequest.of(page, size, sort);

        List<DocumentResponse> responses = documentService.getDocumentsByIds(ids, pageable);
        return ResponseEntity.ok(responses);
    }

    @PostMapping("/submit")
    @Operation(summary = "Submit documents for approval",
            description = "Moves documents from DRAFT to SUBMITTED (batch up to 1000 IDs). Returns result per ID.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Processing completed (partial successes allowed)",
                    content = @Content(schema = @Schema(implementation = DocumentActionResult.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<DocumentActionResult>> submitDocuments(
            @Valid @RequestBody DocumentIdsRequest request,
            @RequestHeader("X-Initiator") String initiator) {
        List<DocumentActionResult> results = documentService.submitDocuments(request.ids(), initiator);
        return ResponseEntity.ok(results);
    }

    @PostMapping("/approve")
    @Operation(summary = "Approve documents",
            description = "Moves documents from SUBMITTED to APPROVED with registry entry (batch up to 1000 IDs). On registry error, approval is rolled back.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Processing completed (partial successes allowed)",
                    content = @Content(schema = @Schema(implementation = DocumentActionResult.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<DocumentActionResult>> approveDocuments(
            @Valid @RequestBody DocumentIdsRequest request,
            @RequestHeader("X-Initiator") String initiator) {
        List<DocumentActionResult> results = documentService.approveDocuments(request.ids(), initiator);
        return ResponseEntity.ok(results);
    }

    @GetMapping("/search")
    @Operation(summary = "Search documents",
            description = "Search documents with filters: status(es), author, creation date period. Pagination and sorting. " +
                    "Period is interpreted by creation date (createdDate).")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Search successful",
                    content = @Content(schema = @Schema(implementation = Page.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Page<DocumentResponse>> searchDocuments(
            @RequestParam(required = false) List<DocumentStatus> statuses,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @Parameter(description = "Start of creation date range (ISO format)", example = "2026-01-01T00:00:00Z")
            Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @Parameter(description = "End of creation date range (ISO format)", example = "2026-12-31T23:59:59Z")
            Instant createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdDate") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {

        DocumentSearchRequest searchRequest = new DocumentSearchRequest(statuses, author, createdFrom, createdTo);
        Sort sort = Sort.by(Sort.Direction.fromString(sortDirection), sortBy);
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<DocumentResponse> result = documentService.searchDocuments(searchRequest, pageable);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/concurrent-approve-test")
    @Operation(summary = "Test concurrent approval",
            description = "Runs multiple parallel attempts to approve the same document and returns statistics. " +
                    "Expected behavior: exactly one attempt succeeds.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Test completed",
                    content = @Content(schema = @Schema(implementation = ConcurrentTestResult.class))),
            @ApiResponse(responseCode = "400", description = "Invalid parameters (threads/attempts must be positive)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Document not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ConcurrentTestResult> testConcurrentApprove(
            @RequestParam Long documentId,
            @RequestParam int threads,
            @RequestParam int attempts,
            @RequestHeader("X-Initiator") String initiator) {

        if (threads <= 0 || attempts <= 0) {
            throw new InvalidRequestException("threads and attempts must be positive");
        }

        ConcurrentTestResult result = documentService.testConcurrentApprove(documentId, threads, attempts, initiator);
        return ResponseEntity.ok(result);
    }
}
