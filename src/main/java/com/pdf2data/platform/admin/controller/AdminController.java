package com.pdf2data.platform.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdf2data.platform.admin.dto.AdminDTOs.*;
import com.pdf2data.platform.admin.service.AdminService;
import com.pdf2data.platform.document.entity.MongoExtractionResult;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final ObjectMapper objectMapper;

    public AdminController(AdminService adminService, ObjectMapper objectMapper) {
        this.adminService = adminService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> getStats() {
        return ResponseEntity.ok(adminService.getDashboardStats());
    }

    @GetMapping("/extractions")
    public ResponseEntity<?> getExtractions() {
        try {
            List<AdminExtractionDTO> data = adminService.getAllExtractions();
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserDTO>> getUsers() {
        return ResponseEntity.ok(adminService.getAllUsersWithStats());
    }

    @GetMapping("/extractions/{documentId}/download")
    public ResponseEntity<byte[]> downloadExtractionFile(@PathVariable Long documentId) {
        MongoExtractionResult mongo = adminService.getExtractionResult(documentId);

        try {
            String jsonContent = objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(mongo.getRawJsonData());

            byte[] fileBytes = jsonContent.getBytes(StandardCharsets.UTF_8);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"extraction_" + documentId + ".json\"")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(fileBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error generating JSON file download", e);
        }
    }
}