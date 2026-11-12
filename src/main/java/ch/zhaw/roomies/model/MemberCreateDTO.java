package ch.zhaw.roomies.model;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class MemberCreateDTO {
    private String name;
    private String email;
    private String householdId;
}
