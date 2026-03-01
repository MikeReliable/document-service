package com.mike.document.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mike.document.AbstractIntegrationTest;
import com.mike.document.domain.entity.ApprovalRegistry;
import com.mike.document.domain.entity.Document;
import com.mike.document.domain.enums.DocumentStatus;
import com.mike.document.dto.CreateDocumentRequest;
import com.mike.document.dto.DocumentActionResult;
import com.mike.document.dto.DocumentIdsRequest;
import com.mike.document.dto.DocumentResponse;
import com.mike.document.repository.ApprovalRegistryRepository;
import com.mike.document.repository.DocumentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class DocumentControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private ApprovalRegistryRepository registryRepository;

    @Test
    void createAndGetDocument() throws Exception {
        // given
        CreateDocumentRequest request = new CreateDocumentRequest("Test Author", "Test Title");

        // when
        String responseJson = mockMvc.perform(post("/api/documents")
                        .header("X-Initiator", "tester")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        // then
        DocumentResponse created = objectMapper.readValue(responseJson, DocumentResponse.class);
        assertThat(created.id()).isNotNull();
        assertThat(created.uniqueNumber()).isNotBlank();
        assertThat(created.author()).isEqualTo("Test Author");
        assertThat(created.title()).isEqualTo("Test Title");
        assertThat(created.status()).isEqualTo((DocumentStatus.DRAFT));
        assertThat(created.histories()).isEmpty();

        // when retrieving by id
        mockMvc.perform(get("/api/documents/{id}", created.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id()))
                .andExpect(jsonPath("$.author").value("Test Author"))
                .andExpect(jsonPath("$.title").value("Test Title"))
                .andExpect(jsonPath("$.status").value(DocumentStatus.DRAFT.name()));
    }

    @Test
    void batchSubmit_partialSuccess() throws Exception {
        // given
        Long id1 = createDocument("Author1", "Doc1");
        Long id2 = createDocument("Author2", "Doc2");
        List<Long> ids = List.of(id1, 999L);
        DocumentIdsRequest request = new DocumentIdsRequest(ids);

        // when
        String jsonResponse = mockMvc.perform(post("/api/documents/submit")
                        .header("X-Initiator", "tester")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // then
        List<DocumentActionResult> results = objectMapper.readValue(jsonResponse, new TypeReference<>() {
        });
        assertThat(results).hasSize(2);

        Map<Long, String> actual = results.stream()
                .collect(Collectors.toMap(DocumentActionResult::id, DocumentActionResult::status));

        assertThat(actual).containsEntry(id1, "SUCCESS");
        assertThat(actual).containsEntry(999L, "NOT_FOUND");

        // verify final statuses
        mockMvc.perform(get("/api/documents/{id}", id1))
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        mockMvc.perform(get("/api/documents/{id}", id2))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void batchApprove_partialSuccess() throws Exception {
        // given
        Long id1 = createDocument("Author1", "Doc1");
        submitDocument(id1);
        Long id2 = createDocument("Author2", "Doc2");
        Long id3 = createDocument("Author3", "Doc3");
        submitDocument(id3);
        approveDocument(id3);
        List<Long> ids = List.of(id1, id2, id3);
        DocumentIdsRequest request = new DocumentIdsRequest(ids);

        // when
        String jsonResponse = mockMvc.perform(post("/api/documents/approve")
                        .header("X-Initiator", "tester")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // then
        List<DocumentActionResult> results = objectMapper.readValue(jsonResponse, new TypeReference<>() {
        });
        assertThat(results).hasSize(3);

        Map<Long, String> actual = results.stream()
                .collect(Collectors.toMap(DocumentActionResult::id, DocumentActionResult::status));

        assertThat(actual).containsEntry(id1, "SUCCESS");
        assertThat(actual).containsEntry(id2, "CONFLICT");
        assertThat(actual).containsEntry(id3, "CONFLICT");

        // verify final statuses
        checkDocumentStatus(id1, "APPROVED");
        checkDocumentStatus(id2, "DRAFT");
        checkDocumentStatus(id3, "APPROVED");
    }

    private void checkDocumentStatus(Long id, String expectedStatus) throws Exception {
        mockMvc.perform(get("/api/documents/{id}", id))
                .andExpect(jsonPath("$.status").value(expectedStatus));
    }

    @Test
    void approveRollbackOnRegistryError() throws Exception {
        // given
        Long docId = createDocument("Author", "Doc");
        submitDocument(docId);
        Document document = documentRepository.findById(docId).orElseThrow();
        ApprovalRegistry registry = ApprovalRegistry.builder()
                .document(document)
                .registryNumber("REG-" + UUID.randomUUID())
                .build();
        registryRepository.save(registry);
        registryRepository.flush();

        // when
        DocumentIdsRequest request = new DocumentIdsRequest(List.of(docId));
        String jsonResponse = mockMvc.perform(post("/api/documents/approve")
                        .header("X-Initiator", "tester")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // then
        List<DocumentActionResult> results = objectMapper.readValue(jsonResponse, new TypeReference<>() {
        });
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().id()).isEqualTo(docId);
        assertThat(results.getFirst().status()).isEqualTo("CONFLICT");
        assertThat(results.getFirst().message()).contains("Concurrent modification");

        // verify document status unchanged and only one registry entry remains
        mockMvc.perform(get("/api/documents/{id}", docId))
                .andExpect(jsonPath("$.status").value(DocumentStatus.SUBMITTED.name()));
        long count = registryRepository.countByDocumentId(docId);
        assertThat(count).isEqualTo(1);
    }

    // Helper methods
    private Long createDocument(String author, String title) throws Exception {

        CreateDocumentRequest request = new CreateDocumentRequest(author, title);
        String response = mockMvc.perform(post("/api/documents")
                        .header("X-Initiator", "test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(response, DocumentResponse.class).id();
    }

    private void submitDocument(Long id) throws Exception {
        DocumentIdsRequest req = new DocumentIdsRequest(List.of(id));
        mockMvc.perform(post("/api/documents/submit")
                        .header("X-Initiator", "test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    private void approveDocument(Long id) throws Exception {
        DocumentIdsRequest req = new DocumentIdsRequest(List.of(id));
        mockMvc.perform(post("/api/documents/approve")
                        .header("X-Initiator", "test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }
}