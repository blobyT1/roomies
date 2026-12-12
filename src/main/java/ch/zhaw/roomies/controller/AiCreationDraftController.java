package ch.zhaw.roomies.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.service.AiCreationDraftService;
import ch.zhaw.roomies.service.AiCreationDraftService.DraftResponse;
import ch.zhaw.roomies.service.AiCreationDraftService.Type;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class AiCreationDraftController {
    private final HouseholdAccessService access;
    private final HouseholdRepository households;
    private final AiCreationDraftService drafts;

    @PostMapping("/api/ai/drafts")
    public DraftResponse generate(@RequestBody DraftRequest request) {
        if (request.householdId() == null || request.householdId().isBlank() || request.householdId().length() > 128
                || request.type() == null || request.instruction() == null || request.instruction().isBlank()
                || request.instruction().length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft request.");
        }
        Type type;
        try {
            type = Type.valueOf(request.type());
        } catch (IllegalArgumentException unsupported) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid draft type.");
        }
        String creatorId = access.isReal() ? access.requireMember(request.householdId()).getId() : null;
        if (!households.existsById(request.householdId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found.");
        }
        return drafts.generate(type, request.instruction().strip(), request.householdId(), creatorId);
    }

    public record DraftRequest(String householdId, String type, String instruction) {}
}
