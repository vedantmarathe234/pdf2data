package com.pdf2data.platform.processing.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdf2data.platform.auth.entity.User;
import com.pdf2data.platform.chat.entity.ChatDocument;
import com.pdf2data.platform.chat.entity.ChatSession;
import com.pdf2data.platform.chat.repository.ChatDocumentRepository;
import com.pdf2data.platform.chat.service.ChatSessionService;
import com.pdf2data.platform.classification.dto.ClassificationResult;
import com.pdf2data.platform.confidence.dto.ConfidenceResult;
import com.pdf2data.platform.confidence.service.ConfidenceService;
import com.pdf2data.platform.document.entity.Document;
import com.pdf2data.platform.document.repository.DocumentRepository;
import com.pdf2data.platform.document.service.AiExtractionService;
import com.pdf2data.platform.document.service.DocumentStorageService;
import com.pdf2data.platform.document.service.ExtractionService;
import com.pdf2data.platform.document.service.FileStorageService;
import com.pdf2data.platform.document.service.ImageOcrProcessor;
import com.pdf2data.platform.highlight.dto.HighlightRegion;
import com.pdf2data.platform.highlight.service.HighlightService;
import com.pdf2data.platform.learning.service.LearningService;
import com.pdf2data.platform.processing.dto.ProcessingResponse;
import com.pdf2data.platform.processing.entity.ExtractionLog;
import com.pdf2data.platform.processing.repository.ExtractionLogRepository;
import com.pdf2data.platform.reasoning.dto.ReasoningResult;
import com.pdf2data.platform.reasoning.service.ReasoningService;
import com.pdf2data.platform.validation.dto.ValidationResult;
import com.pdf2data.platform.validation.service.ValidationService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class ProcessingOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(ProcessingOrchestratorService.class);
    private static final int MIN_TEXT_THRESHOLD = 30;

    private final FileStorageService fileStorageService;
    private final ExtractionService extractionService;
    private final ImageOcrProcessor imageOcrProcessor;
    private final AiExtractionService aiExtractionService;
    private final ValidationService validationService;
    private final ConfidenceService confidenceService;
    private final HighlightService highlightService;
    private final LearningService learningService;
    private final ReasoningService reasoningService;
    private final DocumentStorageService documentStorageService;
    private final DocumentRepository documentRepository;
    private final ExtractionLogRepository extractionLogRepository;
    private final ChatSessionService chatSessionService;
    private final ChatDocumentRepository chatDocumentRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProcessingOrchestratorService(
            FileStorageService fileStorageService,
            ExtractionService extractionService,
            ImageOcrProcessor imageOcrProcessor,
            AiExtractionService aiExtractionService,
            ValidationService validationService,
            ConfidenceService confidenceService,
            HighlightService highlightService,
            LearningService learningService,
            ReasoningService reasoningService,
            DocumentStorageService documentStorageService,
            DocumentRepository documentRepository,
            ExtractionLogRepository extractionLogRepository,
            ChatSessionService chatSessionService,
            ChatDocumentRepository chatDocumentRepository
    ) {
        this.fileStorageService = fileStorageService;
        this.extractionService = extractionService;
        this.imageOcrProcessor = imageOcrProcessor;
        this.aiExtractionService = aiExtractionService;
        this.validationService = validationService;
        this.confidenceService = confidenceService;
        this.highlightService = highlightService;
        this.learningService = learningService;
        this.reasoningService = reasoningService;
        this.documentStorageService = documentStorageService;
        this.documentRepository = documentRepository;
        this.extractionLogRepository = extractionLogRepository;
        this.chatSessionService = chatSessionService;
        this.chatDocumentRepository = chatDocumentRepository;
    }

    public ProcessingResponse process(
            MultipartFile file,
            String prompt,
            Long chatSessionId,
            User user
    ) {
        String fileName = Objects.requireNonNull(file.getOriginalFilename());
        String filePath = fileStorageService.saveFile(file);

        Document document = Document.builder()
                .fileName(fileName)
                .filePath(filePath)
                .user(user)
                .build();
        document = documentRepository.save(document);

        ChatSession session = (chatSessionId == null)
                ? chatSessionService.createChat(fileName, user)
                : chatSessionService.getSession(chatSessionId);

        boolean isPdf = fileName.toLowerCase().endsWith(".pdf");
        List<ExtractionLog> pendingLogs = new ArrayList<>();
        List<String> pages = new ArrayList<>();
        String rawText = "";

        long t0 = System.currentTimeMillis();

        try {
            if (isPdf) {
                pages = extractionService.extractTextPerPageFromPDF(filePath);
                if (pages != null && !pages.isEmpty()) {
                    rawText = String.join("\n", pages).trim();
                }

                if (rawText.length() < MIN_TEXT_THRESHOLD) {
                    System.out.println("📸 [EXTRACTION ROUTE] -> IMAGE OCR USED (Scanned PDF)");
                    rawText = imageOcrProcessor.extractTextFromImage(filePath);
                    pages.clear();
                    pages.add(rawText);
                } else {
                    System.out.println("⚡ [EXTRACTION ROUTE] -> DIRECT TEXT PARSING (PDFBox)");
                }
            } else {
                System.out.println("📸 [EXTRACTION ROUTE] -> IMAGE OCR USED (Image File)");
                rawText = imageOcrProcessor.extractTextFromImage(filePath);
                pages.add(rawText);
            }

            bufferLog(pendingLogs, ExtractionLog.Stage.EXTRACTION, ExtractionLog.Status.SUCCESS,
                    "Extracted " + (rawText == null ? 0 : rawText.length()) + " characters", System.currentTimeMillis() - t0);

        } catch (Exception e) {
            bufferLog(pendingLogs, ExtractionLog.Stage.EXTRACTION, ExtractionLog.Status.FAILED, e.getMessage(), System.currentTimeMillis() - t0);
            throw e;
        }

        if (rawText == null || rawText.isBlank()) {
            throw new RuntimeException("No text could be extracted from document: " + fileName);
        }

        rawText = rawText.replaceAll("(?=(\\(\\d+\\)|\\([a-zA-Z]+\\)|\\b\\d+\\.|SECTION|Section))", "\n\n");

        t0 = System.currentTimeMillis();
        String finalDocType = classifyLocally(rawText);
        document.setDocumentType(finalDocType);
        documentRepository.save(document);

        ClassificationResult classification = ClassificationResult.builder()
                .documentType(finalDocType)
                .confidence(0.95)
                .build();

        bufferLog(pendingLogs, ExtractionLog.Stage.CLASSIFICATION, ExtractionLog.Status.SUCCESS,
                "Classified locally as " + finalDocType, System.currentTimeMillis() - t0);

        t0 = System.currentTimeMillis();
        String userInstructions = (prompt == null || prompt.isBlank())
                ? "Extract all key-value data, titles, dates, instructions, and content verbatim."
                : prompt;

        String strictPrompt = String.format("""
    DOCUMENT TYPE: %s
    USER REQUEST: %s

    INSTRUCTIONS:
    1. STRICT SCOPE CONTROL: Check the USER REQUEST above.
       - If the USER REQUEST asks for SPECIFIC FIELDS or TARGETS (e.g., "extract only phone number", "extract only subjects", "get dates only"):
         --> Extract ONLY those requested fields. Ignore and exclude all other text, headers, teachers, tables, or metadata.
       - If the USER REQUEST is general (e.g., "Extract all structured data verbatim"):
         --> Extract all available key-value pairs, tables, and sections.

    2. FORMATTING RULES:
       - Return a valid, raw JSON object.
       - JSON keys MUST be in Title Case using letters and numbers ONLY.
       - NEVER use dots/periods (.) or dollar signs ($) in key names (e.g., use 'Phone_Number' or 'Customer Phone' instead of 'Customer Phone.No').
       - Preserve Devanagari script (Hindi/Marathi) verbatim without translation or transliteration.
       - Return ONLY raw valid JSON (no markdown triple backticks, no markdown formatting, no conversational text).
    """, finalDocType, userInstructions);

        String rawAiResponse = aiExtractionService.extractDataWithAI(rawText, strictPrompt);

        if (rawAiResponse == null || rawAiResponse.startsWith("Error")) {
            bufferLog(pendingLogs, ExtractionLog.Stage.AI_EXTRACTION, ExtractionLog.Status.FAILED, rawAiResponse, System.currentTimeMillis() - t0);
            throw new RuntimeException("AI Processing Failed: " + rawAiResponse);
        }

        Map<String, Object> parsedFields;
        try {
            parsedFields = objectMapper.readValue(sanitizeJson(rawAiResponse), new TypeReference<Map<String, Object>>() {});
            parsedFields = documentStorageService.sanitizeKeysForMongo(parsedFields);
        } catch (Exception e) {
            log.warn("AI returned invalid JSON, wrapping raw output. Error: {}", e.getMessage());
            parsedFields = new HashMap<>();
            parsedFields.put("rawOutputText", rawAiResponse);
        }

        bufferLog(pendingLogs, ExtractionLog.Stage.AI_EXTRACTION, ExtractionLog.Status.SUCCESS,
                "Extracted " + parsedFields.size() + " top-level fields", System.currentTimeMillis() - t0);

        ValidationResult validationResult = validationService.validate(parsedFields);
        List<HighlightRegion> highlights = highlightService.mapHighlights(parsedFields, rawText, pages);

        ChatDocument chatDocument = ChatDocument.builder()
                .chatSessionId(session.getId())
                .documentId(document.getId())
                .build();
        chatDocumentRepository.save(chatDocument);

        flushLogs(pendingLogs, document.getId());


        ConfidenceResult confidenceResult = confidenceService.computeConfidence(
                document.getId(), parsedFields, validationResult, highlights, rawText, finalDocType);

        try {
            learningService.learnFromExtraction(finalDocType, rawText, highlights);
        } catch (Exception e) {
            log.warn("Learning stage failed non-fatally: {}", e.getMessage());
        }

        ReasoningResult reasoning = reasoningService.buildReasoning(classification, validationResult, confidenceResult);

        return ProcessingResponse.builder()
                .chatSessionId(session.getId())
                .documentId(document.getId())
                .fileName(fileName)
                .documentType(finalDocType)
                .documentTypeConfidence(classification.getConfidence())
                .data(parsedFields)
                .fieldConfidence(confidenceResult.getFieldConfidence())
                .overallConfidence(confidenceResult.getOverallConfidence())
                .validationIssues(validationResult.getIssues())
                .highlights(highlights)
                .reasoning(reasoning)
                .build();
    }


    public void saveApprovedExtraction(Long documentId, String rawJson, Map<String, Object> fields) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found with ID: " + documentId));

        documentStorageService.saveAll(document, rawJson, fields);
    }

    private String classifyLocally(String rawText) {
        if (rawText == null || rawText.isBlank()) return "GENERAL_DOCUMENT";
        String textLower = rawText.toLowerCase();

        if (textLower.contains("syllabus") || textLower.contains("academic year") || textLower.contains("std") || textLower.contains("school") || textLower.contains("exam")) {
            return "Academic Syllabus / Exam Document";
        }
        if (textLower.contains("invoice") || textLower.contains("bill to") || textLower.contains("total amount")) {
            return "INVOICE";
        }
        if ((textLower.contains("experience") || textLower.contains("education") || textLower.contains("resume")) && !textLower.contains("syllabus")) {
            return "RESUME";
        }
        return "GENERAL_DOCUMENT";
    }

    private String sanitizeJson(String json) {
        if (json == null) return "{}";
        String cleaned = json.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            cleaned = firstNewline != -1 ? cleaned.substring(firstNewline + 1) : cleaned.substring(3);
        }
        if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
        cleaned = cleaned.trim();
        int start = indexOfFirst(cleaned, '{', '[');
        int end = indexOfLast(cleaned, '}', ']');
        if (start != -1 && end != -1 && end > start) cleaned = cleaned.substring(start, end + 1);
        return cleaned.trim();
    }

    private int indexOfFirst(String text, char a, char b) {
        int ia = text.indexOf(a);
        int ib = text.indexOf(b);
        if (ia == -1) return ib;
        if (ib == -1) return ia;
        return Math.min(ia, ib);
    }

    private int indexOfLast(String text, char a, char b) {
        int ia = text.lastIndexOf(a);
        int ib = text.lastIndexOf(b);
        return Math.max(ia, ib);
    }

    private void bufferLog(List<ExtractionLog> pendingLogs, ExtractionLog.Stage stage, ExtractionLog.Status status, String message, long durationMs) {
        pendingLogs.add(ExtractionLog.builder().stage(stage).status(status).message(message).durationMs(durationMs).build());
    }

    private void flushLogs(List<ExtractionLog> pendingLogs, Long documentId) {
        try {
            for (ExtractionLog logEntry : pendingLogs) logEntry.setDocumentId(documentId);
            extractionLogRepository.saveAll(pendingLogs);
        } catch (Exception e) {
            log.warn("Failed to persist extraction logs: {}", e.getMessage());
        }
    }
}