package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberCreateDTO;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.MemberService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {
    private final MemberService memberService;
    private final MemberRepository memberRepository;
    private final HouseholdAccessService access;

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivateMember(@PathVariable String id) {
        memberService.deactivateMember(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<Member> createMember(@RequestBody MemberCreateDTO memberDTO) {
        if (memberDTO.getName() == null || memberDTO.getName().isBlank()
                || memberDTO.getEmail() == null || memberDTO.getEmail().isBlank()
                || memberDTO.getHouseholdId() == null || memberDTO.getHouseholdId().isBlank()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }

        Optional<Member> member = memberService.createMember(
                memberDTO.getName(), memberDTO.getEmail(), memberDTO.getHouseholdId());
        if (member.isPresent()) {
            return new ResponseEntity<>(member.get(), HttpStatus.CREATED);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping
    public ResponseEntity<List<Member>> getAllMembers(
            @RequestParam(required = false) String householdId,
            @RequestParam(required = false) String role) {
        MemberRole memberRole = null;
        if (role != null) {
            try {
                memberRole = MemberRole.valueOf(role);
            } catch (IllegalArgumentException e) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
        }

        if (access.isReal()) {
            if (householdId == null) {
                MemberRole filter = memberRole;
                return ResponseEntity.ok(access.authorizedMembers(null).stream()
                        .filter(member -> filter == null || member.getRole() == filter).toList());
            }
            access.requireMember(householdId);
        }
        List<Member> members;
        if (householdId != null && memberRole != null) {
            members = memberRepository.findByHouseholdIdAndRole(householdId, memberRole);
        } else if (householdId != null) {
            members = memberRepository.findByHouseholdId(householdId);
        } else if (memberRole != null) {
            members = memberRepository.findByRole(memberRole);
        } else {
            members = memberRepository.findAll();
        }

        return new ResponseEntity<>(members, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Member> getMemberById(@PathVariable String id) {
        Optional<Member> member = memberRepository.findById(id);
        if (member.isPresent()) {
            access.checkMembership(member.get().getHouseholdId());
            return new ResponseEntity<>(member.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }
}
