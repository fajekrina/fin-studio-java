package id.co.bni.finstudio.llm.port;

/** Pesan chat untuk API LLM. role: system | user | assistant. */
public record LlmMessage(String role, String content) {}
