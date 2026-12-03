package id.co.bni.finstudio.llm.port;

/** Menerima event "processing" dari stream Gemini agent (functionCall/functionResponse). */
@FunctionalInterface
public interface ProcessingListener {

    ProcessingListener NOOP = (agent, content, processingTime) -> {};

    void onProcessing(String agent, String content, String processingTime);
}
