package com.mike.document.repository;

import com.mike.document.domain.entity.ApprovalRegistry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalRegistryRepository extends JpaRepository<ApprovalRegistry, Long> {

    @Query("SELECT COUNT(r) FROM ApprovalRegistry r WHERE r.document.id = :documentId")
    long countByDocumentId(@Param("documentId") Long documentId);

}