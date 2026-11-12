package ch.zhaw.roomies.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MemberService {
    private final MemberRepository memberRepository;
    private final HouseholdRepository householdRepository;

    public Optional<Member> createMember(String name, String email, String householdId) {
        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        Member member = new Member(name, email, householdId);
        Member savedMember = memberRepository.save(member);
        return Optional.of(savedMember);
    }
}
