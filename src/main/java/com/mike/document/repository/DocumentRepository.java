package com.mike.document.repository;

import com.mike.document.domain.entity.Document;
import com.mike.document.domain.enums.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {

    @Query("SELECT d FROM Document d WHERE d.id IN :ids")
    Page<Document> findAllByIdIn(@Param("ids") List<Long> ids, Pageable pageable);

    @EntityGraph(attributePaths = "histories")
    @Query("SELECT d FROM Document d WHERE d.id = :id")
    Optional<Document> findByIdWithHistories(@Param("id") Long id);

    @Query("SELECT d.id FROM Document d WHERE d.status = :status ORDER BY d.createdDate ASC")
    List<Long> findIdsByStatus(@Param("status") DocumentStatus status, Pageable pageable);

    long countByStatus(DocumentStatus status);
}
