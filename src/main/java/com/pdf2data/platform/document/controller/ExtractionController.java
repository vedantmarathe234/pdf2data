package com.pdf2data.platform.document.controller;

import com.pdf2data.platform.document.repository.MongoExtractionRepository;
import com.pdf2data.platform.document.entity.MongoExtractionResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/extractions")
public class ExtractionController {

    private final MongoExtractionRepository mongoRepo;

    public ExtractionController(MongoExtractionRepository mongoRepo) {
        this.mongoRepo = mongoRepo;
    }

    @GetMapping
    public ResponseEntity<?> getExtractions() {
        try {
            List<MongoExtractionResult> results = mongoRepo.findAll();

            List<Map<String, Object>> response = results.stream().map(res -> {
                Map<String, Object> item = new HashMap<>();
                item.put("documentId", res.getDocumentId());
                item.put("fileName", res.getFileName());
                item.put("documentType", "GENERAL_DOCUMENT");
                item.put("status", "Success");
                item.put("extractedAt", res.getProcessedAt());
                return item;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getExtractionById(@PathVariable Long id) {
        try {
            Optional<MongoExtractionResult> extractionOpt = mongoRepo.findByDocumentId(id);

            if (extractionOpt.isPresent()) {
                MongoExtractionResult result = extractionOpt.get();

                Map<String, Object> response = new HashMap<>();
                response.put("documentId", result.getDocumentId());
                response.put("fileName", result.getFileName());
                response.put("parsedFields", result.getParsedFields());
                response.put("rawJsonData", result.getRawJsonData());

                return ResponseEntity.ok(response);
            } else {
                return ResponseEntity.notFound().build();
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}