package ch.zhaw.roomies.tools;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class HouseholdMemberLookup {
    public static final String CONTEXT_KEY = "authorizedHousehold";
    private final MemberRepository members;

    public Scope load(ToolContext context) {
        if (context == null || !(context.getContext().get(CONTEXT_KEY) instanceof Access access)
                || access.householdId() == null || access.householdId().isBlank()) {
            throw new IllegalStateException("Missing authorized household context.");
        }
        Map<String, String> names = new HashMap<>();
        for (var member : members.findByHouseholdId(access.householdId())) {
            if (access.householdId().equals(member.getHouseholdId()) && member.getId() != null) {
                names.put(member.getId(), member.getName());
            }
        }
        return new Scope(access, Collections.unmodifiableMap(names));
    }

    public record Access(String householdId, String viewerId) {}

    public record Resolution(String memberId, String clarification) {}

    public record Scope(Access access, Map<String, String> names) {
        public String displayName(String memberId) {
            return SearchSupport.display(names.get(memberId));
        }

        public List<String> memberIds() {
            return List.copyOf(names.keySet());
        }

        public Resolution viewer(String demoViewerName) {
            if (access.viewerId() != null) {
                return names.containsKey(access.viewerId()) ? new Resolution(access.viewerId(), null)
                        : new Resolution(null, "MEMBER_NOT_FOUND");
            }
            if (demoViewerName == null || demoViewerName.isBlank() || "@self".equalsIgnoreCase(demoViewerName.strip())) {
                return new Resolution(null, "DEMO_NAME_REQUIRED");
            }
            return resolve(demoViewerName);
        }

        public Resolution resolve(String requestedName) {
            if (requestedName == null || requestedName.isBlank()) {
                return new Resolution(null, null);
            }
            if (requestedName.length() > 120 || requestedName.chars().anyMatch(Character::isISOControl)) {
                return new Resolution(null, "INVALID_MEMBER_NAME");
            }
            String requested = normalize(requestedName);
            if (requested.equals("@self")) {
                return viewer(null);
            }
            boolean firstName = !requested.contains(" ");
            var matches = names.entrySet().stream().filter(entry -> entry.getValue() != null)
                    .filter(entry -> {
                        String name = normalize(entry.getValue());
                        return name.equals(requested) || (firstName && name.startsWith(requested + " "));
                    })
                    .limit(2).toList();
            return switch (matches.size()) {
                case 0 -> new Resolution(null, "MEMBER_NOT_FOUND");
                case 1 -> new Resolution(matches.getFirst().getKey(), null);
                default -> new Resolution(null, "AMBIGUOUS_MEMBER");
            };
        }

        private static String normalize(String name) {
            return name.strip().replaceAll("(?U)\\s+", " ").toLowerCase(Locale.ROOT);
        }
    }
}
