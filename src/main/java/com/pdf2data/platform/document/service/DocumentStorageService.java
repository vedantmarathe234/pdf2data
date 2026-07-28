package com.pdf2data.platform.document.service;

import com.pdf2data.platform.document.entity.*;
import com.pdf2data.platform.document.repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class DocumentStorageService {

    private final DocumentRepository documentRepository;
    private final ExtractionResultRepository relationalRepo;
    private final MongoExtractionRepository mongoRepo;

    public DocumentStorageService(DocumentRepository docRepo,
                                  ExtractionResultRepository relRepo,
                                  MongoExtractionRepository mongoRepo) {
        this.documentRepository = docRepo;
        this.relationalRepo = relRepo;
        this.mongoRepo = mongoRepo;
    }

    public void saveAll(Document doc, String rawJson, Map<String, Object> parsedFields) {

        Long savedDocId = doc.getId();
        boolean mysqlSaved = false;
        boolean mongoSaved = false;

        try {
            Document savedDoc = documentRepository.save(doc);
            savedDocId = savedDoc.getId();

            ExtractionResult existingResult = relationalRepo.findByDocumentId(savedDocId).orElse(null);

            if (existingResult != null) {
                existingResult.setRawJsonData(rawJson);
                relationalRepo.save(existingResult);
            } else {
                relationalRepo.save(
                        ExtractionResult.builder()
                                .rawJsonData(rawJson)
                                .document(savedDoc)
                                .build()
                );
            }

            mysqlSaved = true;

        } catch (Exception e) {
            System.err.println("========== MYSQL ERROR ==========");
            e.printStackTrace();
            System.err.println("================================");
        }

        try {
            System.out.println("Saving to Mongo for Document ID = " + savedDocId);

            Map<String, Object> mongoSafeFields = sanitizeKeysForMongo(parsedFields);

            mongoRepo.save(
                    MongoExtractionResult.builder()
                            .documentId(savedDocId)
                            .fileName(doc.getFileName())
                            .rawJsonData(rawJson)
                            .parsedFields(mongoSafeFields)
                            .processedAt(LocalDateTime.now())
                            .build()
            );

            System.out.println("Mongo Saved Successfully for Document ID = " + savedDocId);
            mongoSaved = true;

        } catch (Exception e) {
            System.err.println("========== MONGODB ERROR ==========");
            e.printStackTrace();
            System.err.println("==================================");
        }

        if (!mysqlSaved && !mongoSaved) {
            throw new RuntimeException("CRITICAL: Both MySQL and MongoDB persistence failed.");
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> sanitizeKeysForMongo(Map<String, Object> inputMap) {
        if (inputMap == null) return new HashMap<>();
        Map<String, Object> sanitized = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : inputMap.entrySet()) {
            String key = entry.getKey();
            if (key != null) {
                key = key.replace('.', '_')
                        .replace('$', '_')
                        .trim();
            }

            Object value = entry.getValue();
            if (value instanceof Map) {
                value = sanitizeKeysForMongo((Map<String, Object>) value);
            } else if (value instanceof List) {
                value = sanitizeListForMongo((List<?>) value);
            } else if (value instanceof String) {
                value = ((String) value).trim();
            }

            sanitized.put(key, value);
        }
        return sanitized;
    }

    @SuppressWarnings("unchecked")
    private List<Object> sanitizeListForMongo(List<?> list) {
        List<Object> sanitizedList = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map) {
                sanitizedList.add(sanitizeKeysForMongo((Map<String, Object>) item));
            } else if (item instanceof String) {
                sanitizedList.add(((String) item).trim());
            } else {
                sanitizedList.add(item);
            }
        }
        return sanitizedList;
    }
}