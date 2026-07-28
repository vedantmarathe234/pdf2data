package com.pdf2data.platform.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public class AdminDTOs {
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class AdminStatsResponse {
        private long totalUsers;
        private long extractionsToday;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class AdminUserDTO {
        private Long id;
        private String username;
        private String email;
        private long extractionCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AdminExtractionDTO {
        private Long documentId;
        private String fileName;
        private String fileType;
        private Long fileSize;
        private String username;
        private String userEmail;
        private String status;
        private LocalDateTime timestamp;

    }
}