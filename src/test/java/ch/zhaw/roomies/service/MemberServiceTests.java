package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import com.mongodb.ClientSessionOptions;
import com.mongodb.client.ClientSession;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;

class MemberServiceTests {
    @Test
    void rotationWriteFailureRollsBackMemberAndChoreChanges() {
        MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
        ClientSession session = mock(ClientSession.class);
        when(factory.getSession(any(ClientSessionOptions.class))).thenReturn(session);
        MemberRepository members = mock(MemberRepository.class);
        HouseholdAccessService access = mock(HouseholdAccessService.class);
        ChoreRepository chores = mock(ChoreRepository.class);
        ChoreRotationService rotations = mock(ChoreRotationService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneId.of("Europe/Zurich"));
        MemberEligibility eligibility = new MemberEligibility(new RoomiesEnvironment("REAL", "RoomiesReal", ""),
                members, Optional.of(new TransactionTemplate(new MongoTransactionManager(factory))));
        MemberService service = new MemberService(members, mock(HouseholdRepository.class), access,
                eligibility, chores, rotations, clock);
        Member target = new Member("Member", "member@example.com", "wg");
        Member admin = Member.linkedToAuth0("Admin", "admin@example.com", "wg", "auth0|admin", MemberRole.ADMIN);
        ReflectionTestUtils.setField(target, "id", "member");
        ReflectionTestUtils.setField(admin, "id", "admin");
        when(access.memberById("member")).thenReturn(target);
        when(access.requireAdmin("wg")).thenReturn(admin);
        LocalDateTime leftAt = LocalDateTime.now(clock);
        when(members.deactivateActiveMember("member", leftAt)).thenReturn(1L);
        doThrow(new DataAccessResourceFailureException("rotation write failed"))
                .when(rotations).handleInactiveMember("wg", "member");

        assertThrows(DataAccessResourceFailureException.class, () -> service.deactivateMember("member"));

        var order = inOrder(session, members, chores, rotations);
        order.verify(session).startTransaction();
        order.verify(members).deactivateActiveMember("member", leftAt);
        order.verify(chores).reopenAssignedOneTimeChores("wg", "member");
        order.verify(rotations).handleInactiveMember("wg", "member");
        order.verify(session).abortTransaction();
        verify(session, never()).commitTransaction();
    }
}
