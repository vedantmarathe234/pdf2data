package com.pdf2data.platform.processing.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaveExtractionRequest {
    private Long documentId;
    private String rawAiResponse;
    private Map<String, Object> parsedFields;
}