package com.pdf2data.platform.document.service;

import com.pdf2data.platform.document.dto.ExtractionResponse;
import com.pdf2data.platform.document.entity.Document;
import com.pdf2data.platform.document.entity.MongoExtractionResult;
import com.pdf2data.platform.document.repository.DocumentRepository;
import com.pdf2data.platform.document.repository.MongoExtractionRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ExtractionHistoryService {

    private final DocumentRepository documentRepository;
    private final MongoExtractionRepository mongoRepository;

    public ExtractionHistoryService(DocumentRepository documentRepository,
                                    MongoExtractionRepository mongoRepository) {
        this.documentRepository = documentRepository;
        this.mongoRepository = mongoRepository;
    }

    public List<ExtractionResponse> getAllExtractions() {

        List<Document> documents = documentRepository.findAll();

        List<ExtractionResponse> response = new ArrayList<>();

        for (Document doc : documents) {

            MongoExtractionResult mongo =
                    mongoRepository.findByDocumentId(doc.getId()).orElse(null);

            response.add(

                    ExtractionResponse.builder()

                            .documentId(doc.getId())

                            .fileName(doc.getFileName())

                            .documentType(doc.getDocumentType())

                            .status(mongo != null ? "Success" : "Pending")

                            .extractedAt(
                                    mongo != null
                                            ? mongo.getProcessedAt()
                                            : doc.getUploadDate()
                            )

                            .parsedFields(
                                    mongo != null
                                            ? mongo.getParsedFields()
                                            : null
                            )

                            .rawJsonData(
                                    mongo != null
                                            ? mongo.getRawJsonData()
                                            : null
                            )

                            .build()

            );
        }

        return response;
    }

    public ExtractionResponse getExtraction(Long documentId) {

        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        MongoExtractionResult mongo =
                mongoRepository.findByDocumentId(documentId)
                        .orElseThrow(() -> new RuntimeException("Extraction not found"));

        return ExtractionResponse.builder()

                .documentId(doc.getId())

                .fileName(doc.getFileName())

                .documentType(doc.getDocumentType())

                .status("Success")

                .extractedAt(mongo.getProcessedAt())

                .parsedFields(mongo.getParsedFields())

                .rawJsonData(mongo.getRawJsonData())

                .build();
    }
}