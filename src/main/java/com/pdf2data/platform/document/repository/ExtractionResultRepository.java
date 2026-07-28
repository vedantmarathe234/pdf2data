package com.pdf2data.platform.document.repository;

import com.pdf2data.platform.document.entity.ExtractionResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ExtractionResultRepository extends JpaRepository<ExtractionResult, Long> {
    Optional<ExtractionResult> findByDocumentId(Long documentId);
}