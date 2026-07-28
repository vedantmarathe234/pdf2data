package com.pdf2data.platform.admin.service;

import com.pdf2data.platform.admin.dto.AdminDTOs.*;
import com.pdf2data.platform.auth.entity.User;
import com.pdf2data.platform.auth.repository.UserRepository;
import com.pdf2data.platform.document.entity.Document;
import com.pdf2data.platform.document.entity.MongoExtractionResult;
import com.pdf2data.platform.document.repository.DocumentRepository;
import com.pdf2data.platform.document.repository.MongoExtractionRepository;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final DocumentRepository documentRepository;
    private final MongoExtractionRepository mongoRepository;

    public AdminService(UserRepository userRepository,
                        DocumentRepository documentRepository,
                        MongoExtractionRepository mongoRepository) {
        this.userRepository = userRepository;
        this.documentRepository = documentRepository;
        this.mongoRepository = mongoRepository;
    }

    public AdminStatsResponse getDashboardStats() {
        long totalUsers = userRepository.count();

        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().atTime(LocalTime.MAX);

        long extractionsToday = documentRepository.countByUploadDateBetween(startOfDay, endOfDay);

        return AdminStatsResponse.builder()
                .totalUsers(totalUsers)
                .extractionsToday(extractionsToday)
                .build();
    }

    public List<AdminExtractionDTO> getAllExtractions() {
        List<Document> documents = documentRepository.findAllWithUser();
        List<AdminExtractionDTO> result = new ArrayList<>();

        for (Document doc : documents) {
            MongoExtractionResult mongo = mongoRepository
                    .findFirstByDocumentIdOrderByProcessedAtDesc(doc.getId())
                    .orElse(null);

            User user = doc.getUser();

            result.add(AdminExtractionDTO.builder()
                    .documentId(doc.getId())
                    .fileName(doc.getFileName())
                    .fileType(doc.getFileType())
                    .fileSize(doc.getFileSize())
                    .username(user != null ? user.getUsername() : "System / Guest")
                    .userEmail(user != null ? user.getEmail() : "N/A")
                    .status(mongo != null ? "Success" : "Pending")
                    .timestamp(mongo != null && mongo.getProcessedAt() != null ? mongo.getProcessedAt() : doc.getUploadDate())
                    .build());
        }

        return result;
    }

    public List<AdminUserDTO> getAllUsersWithStats() {
        List<User> users = userRepository.findAll();
        List<AdminUserDTO> result = new ArrayList<>();

        for (User user : users) {
            long docCount = documentRepository.countByUserId(user.getId());

            result.add(AdminUserDTO.builder()
                    .id(user.getId())
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .extractionCount(docCount)
                    .build());
        }

        return result;
    }

    public MongoExtractionResult getExtractionResult(Long documentId) {
        return mongoRepository.findFirstByDocumentIdOrderByProcessedAtDesc(documentId)
                .orElseThrow(() -> new RuntimeException("Extraction data not found for Document ID: " + documentId));
    }
}