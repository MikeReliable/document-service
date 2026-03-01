# Search Query Performance Analysis

## Example Query

Search for documents with author `generator`, status `DRAFT`, created today (using a composite index):
```sql
SELECT * FROM documents
WHERE author = 'generator'
  AND status IN ('DRAFT')
  AND created_date >= CURRENT_DATE
  AND created_date < CURRENT_DATE + INTERVAL '1 day'
ORDER BY created_date DESC
    LIMIT 10000;
```

## Execution Plan (EXPLAIN ANALYZE)

```sql
Limit  (cost=0.29..1222.03 rows=10000 width=143) (actual time=0.070..13.270 rows=10000 loops=1)
  Buffers: shared hit=556 read=89
  ->  Index Scan using idx_documents_author_status_created_desc on documents  (cost=0.29..1366.32 rows=11181 width=143) (actual time=0.070..12.513 rows=10000 loops=1)
        Index Cond: (((author)::text = 'generator'::text) AND ((status)::text = 'DRAFT'::text) AND (created_date >= CURRENT_DATE) AND (created_date < (CURRENT_DATE + '1 day'::interval)))
        Buffers: shared hit=556 read=89
Planning:
  Buffers: shared hit=200
Planning Time: 0.644 ms
Execution Time: 13.682 ms
```

## Index Analysis
The query fully utilizes the **composite index** `idx_documents_author_status_created_desc` defined as:

```sql
CREATE INDEX idx_documents_author_status_created_desc
ON documents(author, status, created_date DESC);
```

## Buffer statistics:
* shared hit=556 – pages already in cache
* read=89 – pages read from disk (cold cache after restart)

Even with disk I/O, the query returns 10 000 rows in 13.7 ms, demonstrating excellent performance

## Database Indexes
All indexes are defined via Liquibase migrations. Below is the complete list with their purposes:

* `idx_documents_status`	-	Accelerates queries filtering by status alone (e.g., background workers)
* `idx_documents_author`	-	Speeds up searches by a specific author
* `idx_documents_created_date`	-	Optimizes date‑range queries and sorting by creation date
* `idx_documents_updated_date`	-	Helps queries filtering or sorting by the last update time
* `idx_documents_author_status_created_desc`	- Composite index for the most frequent search pattern (author + status + date range with descending sort)
* `idx_histories_document_id`	- Foreign‑key index to speed up joins with documents
* `idx_registry_document_id`	-	Foreign‑key index for fast lookups and to enforce uniqueness