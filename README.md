# 📄 Document Service

This project is a backend service for managing documents with a lifecycle (DRAFT → SUBMITTED → APPROVED), status history, and an approval registry
It provides a REST API, batch processing, scheduled workers for automatic status transitions, and a CLI utility for mass document generation

## 🚀 Features
* Create document (status DRAFT) with auto-generated unique number.
* Change status individually or in batches (up to 1000 IDs): submit (DRAFT → SUBMITTED) and approve (SUBMITTED → APPROVED)
* Record history for every action (initiator, action type, optional comment)
* Atomic approval: on success, create entry in `approval_registries`; if registry entry fails, approval is rolled back
* Batch fetch documents by ID list with pagination and sorting
* Search with filters: status(es), author, creation date period (**createdDate** is used)
* Dedicated endpoint to test concurrent approval (expects exactly one success)
* Two background workers processing documents in configurable batches (`batchSize`):
    * **SubmitWorker** – moves DRAFT → SUBMITTED
    * **ApproveWorker** – moves SUBMITTED → APPROVED
* CLI utility to generate N documents via API (N read from properties file)
* Uniform error format: `{"code": "...", "message": "..."}`
* Integration tests with Testcontainers

## 🛠 Technologies
### Core
* **Java 21** – records (DTO), Stream API, CompletableFuture for asynchronous and parallel processing of chunks, platform threads for fixed size pools
* **Spring Boot 3.5.11** – Web, Data JPA, Validation, Scheduling
* **MapStruct** – compile‑time DTO mapping
* **Lombok** – boilerplate reduction
* **SpringDoc OpenAPI** – Swagger UI

### Infrastructure
* **PostgreSQL 15**
* **Liquibase** – schema versioning
* **Testcontainers** – integration testing
* **Maven** – build tool

## 🧱 Architecture
The service follows a layered architecture:
* **Controller Layer** – REST endpoints with OpenAPI documentation
* **Service Layer** – business logic, `@Transactional`, optimistic locking, chunked parallel processing with timeout
* **Repository Layer** – Spring Data JPA repositories
* **Domain Layer** – JPA entities (`Document`, `DocumentHistory`, `ApprovalRegistry`) and enums
* **Schedulers** – two background workers (`SubmitScheduler`, `ApproveScheduler`) running in separate threads
* **Utilities** – standalone generator for mass document creation

Database schema is managed by Liquibase; all communication is synchronous REST (for API) and asynchronous via `@Scheduled`

## 🚀 Getting Started
### Prerequisites
* JDK 21
* Docker & Docker Compose

### Run
Start PostgreSQL:
```bash
docker-compose up -d
```

Build and run the application:
```bash
./mvnw spring-boot:run
```

Access Swagger UI: http://localhost:8080/swagger-ui.html

## ⚙️ Configuration
Main settings in `application.yml`:
```yaml
app:
  batch:
    size: 1000                 # batch size for workers
  scheduler:
    submit:
      delay: 30000             # milliseconds between submit runs
    approve:
      delay: 30000             # milliseconds between approve runs
  processing:
    chunk-size: 200            # chunk size
    parallelism: 20            # number of parallel threads
    timeout-seconds: 30        # maximum request processing time (sec)
```

## 📚 API Endpoints
All endpoints that modify documents (**POST** requests) require the header `X-Initiator` (the actor performing the action)

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | `/api/documents` | Create a new document (status = DRAFT) |
| GET | `/api/documents/{id}` | Retrieve a document with its history |
| GET | `/api/documents?ids=...` | Batch fetch by IDs (paginated) |
| POST | `/api/documents/submit` | Submit documents (DRAFT → SUBMITTED) batch up to 1000 IDs |
| POST | `/api/documents/approve` | Approve documents (SUBMITTED → APPROVED) with registry entry |
| POST | `/api/documents/concurrent-approve-test` | Test concurrent approvals with given threads/attempts |
| GET | `/api/documents/search` | Search with filters (status, author, creation date period) |

Batch endpoints return a list of results per ID with statuses: `SUCCESS`, `NOT_FOUND`, `CONFLICT`, `REGISTRY_ERROR`, `TIMEOUT`, `ERROR`

**Note:** `TIMEOUT` indicates that the request processing time exceeded the configured limit (see `timeout-seconds`).
> Documents with this status **may not have been processed** – the client should retry the request for those IDs later.

## 🔁 Background Workers
Two schedulers run at configurable intervals:
* **SubmitScheduler** – picks up DRAFT documents (up to `batchSize`) and calls submit API
* **ApproveScheduler** – picks up SUBMITTED documents and calls approve API

Logs include start time, duration, number of processed documents, success/conflict/error counts, and remaining documents

## 🧪 Testing
* Integration tests using **Testcontainers** (PostgreSQL) and `@SpringBootTest`
* Happy path creation, batch submit/approve with partial results, and registry rollback are covered
* Concurrent approval test verifies that only one attempt succeeds

### Run tests:
```bash
./mvnw test
```

Tests use Testcontainers, so Docker must be running

### 📊 Logging

* Start and end times of operations (document creation, batch sending)
* Number of documents processed by workers, broken down by status
* Generation utility progress
* Errors with corresponding codes

## 🔎 EXPLAIN and Indexes
See `EXPLAIN.md` for a sample search query, its execution plan (`EXPLAIN ANALYZE`), and  index performance analysis. 
The following indexes are created by Liquibase to optimize queries:
* `idx_documents_status`
* `idx_documents_author`
* `idx_documents_created_date`
* `idx_documents_updated_date`
* `idx_documents_author_status_created_desc`
* `idx_histories_document_id`
* `idx_registry_document_id`

The composite index is particularly important for queries like the one analyzed in `EXPLAIN.md`

## 📦 Utility: Document Generator
A standalone CLI tool reads the number **N** from a configuration file (e.g., `config.properties` with `generator.count=50`) and creates `N` documents via the REST API
Progress and total time are printed to console

### Usage

Create a properties file `config.properties`:
```properties
generator.count=5000
```

#### Run:
```bash
./mvnw exec:java -Dexec.mainClass="com.mike.document.util.DocumentGeneratorUtil" -Dexec.args="config.properties"
```

## 📌 Notes
* All modifying requests require the `X-Initiator` header
* Search period is interpreted as creation date (`created_date`)
* Batch endpoints accept 1 to 1000 IDs; validation is handled by `@Size` in `DocumentIdsRequest`
* Optimistic locking (`@Version`) on `Document` prevents race conditions during concurrent updates
* Approval registry has a unique constraint on `document_id`; a duplicate leads to `ConcurrentModificationException` and a `CONFLICT` result
* For large lists the service automatically splits them into chunks and processes them in parallel with a configurable timeout
* If the timeout is exceeded, partial results are returned – any ID with status `TIMEOUT` should be retried.

## 📈 Optional improvements
### 1. Maximum Throughput per Request
With the **current configuration**:
* Chunk size: 200 IDs
* Parallelism: 20 threads
* Timeout: 30 seconds
* Average processing time per document: ~10–20 ms (including database transactions)

The system can handle approximately **30 000 to 60 000 documents in a single batch request** before hitting the timeout.
Actual throughput depends on database performance, network latency, and hardware resources.
The timeout mechanism ensures that even if processing is incomplete, partial results are returned and resources are not blocked indefinitely

### 2. Separating the Approval Registry (Outbox + Saga Pattern)
To move the approval registry into a separate database or service while maintaining consistency, 
the **Outbox pattern combined with a Saga** is recommended:

#### 1. Local Transaction + Outbox
When a document is approved, the main database transaction updates the document status to `APPROVED`
and **atomically inserts an event** (`ApprovalCreated`) into an outbox table

#### 2. Reliable Delivery
A background process (`@Scheduled`) polls the outbox table and publishes events to a message queue (Kafka, RabbitMQ). 
This guarantees at-least-once delivery even if the main service crashes

#### 3. Asynchronous Registry Write
The registry service (separate database) consumes the events and creates the approval record. 
The operation must be idempotent to handle duplicates

#### 4. Compensation (Saga)
If the registry write fails, the registry service publishes a rollback event. 
The main service, upon receiving it, reverts the document status to `SUBMITTED`. This ensures ***eventual consistency**

#### Advantages:
* Loose coupling, independent scalability
* No distributed transactions
* High reliability via outbox and retries
* Pluggable message broker (Kafka, RabbitMQ)

This approach is suitable for production systems requiring high scalability and fault tolerance