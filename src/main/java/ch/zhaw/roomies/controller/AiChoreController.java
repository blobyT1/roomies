package ch.zhaw.roomies.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.service.AiChoreSuggestionService;
import ch.zhaw.roomies.service.AiChoreSuggestionService.Suggestion;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class AiChoreController {
    private static final int MAX_HOUSEHOLD_ID_LENGTH = 128;
    private static final int MAX_NOTES_LENGTH = 1000;

    private final HouseholdAccessService access;
    private final AiChoreSuggestionService suggestions;

    @PostMapping("/api/ai/chores/suggest-title")
    public Suggestion suggestTitle(@RequestBody TitleRequest request) {
        if (invalidRequiredText(request.householdId(), MAX_HOUSEHOLD_ID_LENGTH)
                || invalidRequiredText(request.title(), AiChoreSuggestionService.MAX_TITLE_LENGTH)
                || (request.notes() != null && request.notes().length() > MAX_NOTES_LENGTH)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid household ID, title or notes.");
        }
        access.checkMembership(request.householdId());
        return suggestions.suggestTitle(request.title(), request.notes());
    }

    private static boolean invalidRequiredText(String text, int maxLength) {
        return text == null || text.isBlank() || text.length() > maxLength;
    }

    public record TitleRequest(String householdId, String title, String notes) {}
}
