package ch.zhaw.roomies.model;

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

    public static Member linkedToAuth0(String name, String email, String householdId, String subject, MemberRole role) {
        Member member = new Member(name, email, householdId);
        member.auth0UserId = subject;
        member.role = role;
        return member;
    }
}
