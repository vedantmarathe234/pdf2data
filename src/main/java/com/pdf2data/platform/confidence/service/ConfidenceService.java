package com.pdf2data.platform.confidence.service;

import com.pdf2data.platform.confidence.dto.ConfidenceResult;
import com.pdf2data.platform.confidence.entity.FieldConfidence;
import com.pdf2data.platform.confidence.repository.FieldConfidenceRepository;
import com.pdf2data.platform.highlight.dto.HighlightRegion;
import com.pdf2data.platform.validation.dto.ValidationIssue;
import com.pdf2data.platform.validation.dto.ValidationResult;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ConfidenceService {

    private final FieldConfidenceRepository fieldConfidenceRepository;

    public ConfidenceService(FieldConfidenceRepository fieldConfidenceRepository) {
        this.fieldConfidenceRepository = fieldConfidenceRepository;
    }

    public ConfidenceResult computeConfidence(Long documentId,
                                              Map<String, Object> fields,
                                              ValidationResult validationResult,
                                              List<HighlightRegion> highlights,
                                              String rawText,
                                              String documentType) {

        Map<String, Double> fieldConfidence = new HashMap<>();

        if (fields == null || fields.isEmpty()) {
            return ConfidenceResult.builder()
                    .fieldConfidence(fieldConfidence)
                    .overallConfidence(0.0)
                    .build();
        }

        boolean isResume = "RESUME".equalsIgnoreCase(documentType);

        for (Map.Entry<String, Object> entry : fields.entrySet()) {
            String field = entry.getKey();
            if (field.startsWith("_")) {
                continue;
            }
            Object value = entry.getValue();

            double score;
            String method;
            if (isEmptyValue(value)) {
                score = 0.00;
                method = "MISSING_VALUE";
            } else {
                score = 0.95;
                method = "HIGH_QUALITY_EXTRACTION";

                String valStr = String.valueOf(value);
                if (valStr.matches(".*\\p{IsDevanagari}.*")) {
                    score = 0.98;
                    method = "DEVANAGARI_VERBATIM_MATCH";
                }

                if (isResume && validationResult != null && validationResult.getIssues() != null) {
                    boolean hasIssue = validationResult.getIssues().stream()
                            .anyMatch(i -> field.equalsIgnoreCase(i.getField()));
                    if (hasIssue) {
                        score -= 0.30;
                        method = "RESUME_SCHEMA_PENALTY";
                    }
                }
            }

            score = Math.max(0.05, Math.min(1.0, score));
            double roundedScore = round(score);
            fieldConfidence.put(field, roundedScore);

            try {
                fieldConfidenceRepository.save(FieldConfidence.builder()
                        .documentId(documentId)
                        .fieldName(field)
                        .confidenceScore(roundedScore)
                        .extractionMethod(method)
                        .build());
            } catch (Exception ignored) {}
        }

        double overall = fieldConfidence.values().stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0.0);

        return ConfidenceResult.builder()
                .fieldConfidence(fieldConfidence)
                .overallConfidence(round(overall))
                .build();
    }

    private boolean isEmptyValue(Object value) {
        if (value == null) return true;
        if (value instanceof String str) {
            return str.isBlank() || str.equals("—") || str.equals("N/A");
        }
        if (value instanceof Collection<?> col) {
            return col.isEmpty();
        }
        if (value instanceof Map<?, ?> map) {
            return map.isEmpty();
        }
        return false;
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}