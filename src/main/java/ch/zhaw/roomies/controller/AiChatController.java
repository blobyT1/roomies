package ch.zhaw.roomies.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.service.AiChatService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class AiChatController {
    private final AiChatService chat;

    @PostMapping("/api/ai/chat")
    public ChatReply chat(@RequestBody ChatRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request.householdId() == null || request.householdId().isBlank() || request.householdId().length() > 128
                || request.message() == null || request.message().isBlank() || request.message().length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid household ID or message.");
        }
        UUID conversationId = parseConversationId(request.conversationId());
        return new ChatReply(chat.chat(jwt.getSubject(), request.householdId(), conversationId, request.message()));
    }

    private static UUID parseConversationId(String value) {
        if (value != null && value.length() == 36) {
            try {
                UUID uuid = UUID.fromString(value);
                if (uuid.toString().equalsIgnoreCase(value)) {
                    return uuid;
                }
            } catch (IllegalArgumentException ignored) {
                // Report invalid input without echoing it.
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid conversation ID.");
    }

    public record ChatRequest(String householdId, String conversationId, String message) {}

    public record ChatReply(String reply) {}
}
