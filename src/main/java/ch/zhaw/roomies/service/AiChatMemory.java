package ch.zhaw.roomies.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

@Component
public class AiChatMemory {
    private static final int MAX_MESSAGES = 6;
    private static final int MAX_CONVERSATIONS = 128;
    private static final Duration RETENTION = Duration.ofMinutes(30);
    private final LinkedHashMap<ConversationKey, Conversation> conversations = new LinkedHashMap<>(16, 0.75f, true);

    synchronized List<Message> messages(ConversationKey key) {
        Instant now = Instant.now();
        conversations.values().removeIf(conversation -> !conversation.expiresAt().isAfter(now));
        Conversation conversation = conversations.get(key);
        return conversation == null ? List.of() : conversation.messages();
    }

    synchronized void remember(ConversationKey key, UserMessage question, AssistantMessage reply) {
        var messages = new ArrayList<>(messages(key));
        messages.add(question);
        messages.add(reply);
        int first = Math.max(0, messages.size() - MAX_MESSAGES);
        conversations.put(key, new Conversation(List.copyOf(messages.subList(first, messages.size())),
                Instant.now().plus(RETENTION)));
        if (conversations.size() > MAX_CONVERSATIONS) {
            conversations.pollFirstEntry();
        }
    }

    record ConversationKey(String subject, String householdId, String memberId, UUID conversationId) {}

    private record Conversation(List<Message> messages, Instant expiresAt) {}
}
