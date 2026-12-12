package ch.zhaw.roomies.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.MemberRepository;

class HouseholdMemberLookupTests {
    private final MemberRepository members = mock(MemberRepository.class);
    private final HouseholdMemberLookup lookup = new HouseholdMemberLookup(members);

    @Test
    void onlyResolvesNamesInTheAuthorizedHouseholdAndKeepsHistoricalMembers() {
        var historical = member("anna", "Anna Meier", "wg");
        setField(historical, "status", MemberStatus.INACTIVE);
        when(members.findByHouseholdId("wg")).thenReturn(List.of(historical, member("luca", "Luca Huber", "wg"),
                member("luca-elsewhere", "Luca Huber", "other"), member("sarah", "Sarah", "other")));

        var scope = lookup.load(context("luca"));

        assertEquals("anna", scope.resolve("  ANNA   MEIER ").memberId());
        assertEquals("luca", scope.resolve("LUCA").memberId());
        assertEquals("luca", scope.resolve("@self").memberId());
        assertEquals("MEMBER_NOT_FOUND", scope.resolve("Sarah").clarification());
        assertNull(scope.displayName("luca-elsewhere"));
        verify(members).findByHouseholdId("wg");
    }

    @Test
    void requiresClarificationForDuplicateNamesAndForSelfInDemo() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna1", "Anna Meier", "wg"),
                member("anna2", "Anna Meier", "wg"), member("anna3", "Anna Huber", "wg")));

        var scope = lookup.load(context(null));

        assertEquals("AMBIGUOUS_MEMBER", scope.resolve("Anna").clarification());
        assertEquals("AMBIGUOUS_MEMBER", scope.resolve("Anna Meier").clarification());
        assertEquals("DEMO_NAME_REQUIRED", scope.resolve("@self").clarification());
        assertEquals("anna3", scope.viewer("Anna Huber").memberId());
    }

    private static ToolContext context(String memberId) {
        return new ToolContext(Map.of(HouseholdMemberLookup.CONTEXT_KEY, new HouseholdMemberLookup.Access("wg", memberId)));
    }

    private static Member member(String id, String name, String household) {
        var member = new Member(name, id + "@example.org", household);
        setField(member, "id", id);
        return member;
    }
}
