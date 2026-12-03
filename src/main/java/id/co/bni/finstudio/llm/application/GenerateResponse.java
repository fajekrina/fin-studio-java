package id.co.bni.finstudio.llm.application;

import java.util.Map;

/** Setara GenerateResponse Python: {content, html, card, query}. */
public record GenerateResponse(String content, String html, Map<String, Object> card, String query) {}
