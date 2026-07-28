package com.pdf2data.platform.document.repository;

import com.pdf2data.platform.document.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    List<Document> findByUserId(Long userId);

    List<Document> findAllByOrderByUploadDateDesc();
    @Query("SELECT d FROM Document d LEFT JOIN FETCH d.user ORDER BY d.uploadDate DESC")
    List<Document> findAllWithUser();

    long countByUploadDateBetween(LocalDateTime start, LocalDateTime end);

    long countByUserId(Long userId);
}