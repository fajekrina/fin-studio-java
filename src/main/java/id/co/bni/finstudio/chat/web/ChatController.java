package id.co.bni.finstudio.chat.web;

import id.co.bni.finstudio.chat.application.ChatDtos.ChatHistory;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatMessageResponse;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatSendRequest;
import id.co.bni.finstudio.chat.application.ChatDtos.ChatSendResponse;
import id.co.bni.finstudio.chat.application.ChatService;
import id.co.bni.finstudio.common.mention.MentionParser;
import id.co.bni.finstudio.common.web.CurrentUser;
import id.co.bni.finstudio.llm.port.ProcessingListener;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Setara {@code http_app/routes/api/chat.py} (REST, non-stream). */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final CurrentUser currentUser;

    public ChatController(ChatService chatService, CurrentUser currentUser) {
        this.chatService = chatService;
        this.currentUser = currentUser;
    }

    @PostMapping("/widgets")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatSendResponse createWidgetAndSend(@Valid @RequestBody ChatSendRequest request) {
        return chatService.createWidgetAndSend(currentUser.id(), request.content(), ProcessingListener.NOOP);
    }

    @PostMapping("/widgets/{widgetId}/send")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatSendResponse send(@PathVariable String widgetId, @Valid @RequestBody ChatSendRequest request) {
        return chatService.sendMessage(currentUser.id(), widgetId, request.content(), ProcessingListener.NOOP);
    }

    @GetMapping("/widgets/{widgetId}/history")
    public ChatHistory history(@PathVariable String widgetId) {
        return chatService.getChatHistory(widgetId);
    }

    @GetMapping("/messages/{messageId}")
    public ChatMessageResponse message(@PathVariable String messageId) {
        return chatService.getMessage(messageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found"));
    }

    @DeleteMapping("/widgets/{widgetId}/history")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteHistory(@PathVariable String widgetId) {
        chatService.deleteChatHistory(widgetId);
    }

    /** {@code content} sebagai query param, sama seperti Python. */
    @PostMapping("/parse-mentions")
    public Map<String, Object> parseMentions(@RequestParam String content) {
        List<String> mentions = MentionParser.extractMentions(content);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("original", content);
        result.put("highlighted", MentionParser.highlightMentions(content));
        result.put("mentions", mentions);
        result.put("mentions_count", mentions.size());
        return result;
    }
}
