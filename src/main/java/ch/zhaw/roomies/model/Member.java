package ch.zhaw.roomies.model;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@NoArgsConstructor
@RequiredArgsConstructor
@Getter
@Document("member")
public class Member {
    @Id
    private String id;

    @NonNull
    private String name;

    @NonNull
    private String email;

    private MemberRole role = MemberRole.MEMBER;

    @NonNull
    private String householdId;

    private String auth0UserId;
    private MemberStatus status = MemberStatus.ACTIVE;
    private LocalDateTime leftAt;

    public MemberStatus getStatus() {
        return status == null ? MemberStatus.ACTIVE : status;
    }

    @JsonIgnore
    public boolean isActive() {
        return getStatus() == MemberStatus.ACTIVE;
    }

    public static Member linkedToAuth0(String name, String email, String householdId, String subject, MemberRole role) {
        Member member = new Member(name, email, householdId);
        member.auth0UserId = subject;
        member.role = role;
        return member;
    }
}
