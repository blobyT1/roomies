package ch.zhaw.roomies.controller;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.OnboardingRequests.CreateHousehold;
import ch.zhaw.roomies.model.OnboardingRequests.JoinHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.CreatedHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinedHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinCode;
import ch.zhaw.roomies.model.OnboardingResponses.Membership;
import ch.zhaw.roomies.service.OnboardingService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/onboarding")
@ConditionalOnProperty(name = "roomies.mode", havingValue = "REAL")
@RequiredArgsConstructor
public class OnboardingController {
    private final OnboardingService onboarding;

    @PostMapping("/households")
    public ResponseEntity<CreatedHousehold> create(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateHousehold request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(onboarding.createHousehold(jwt.getSubject(), request));
    }

    @PostMapping("/join")
    public ResponseEntity<JoinedHousehold> join(@AuthenticationPrincipal Jwt jwt, @RequestBody JoinHousehold request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(onboarding.join(jwt.getSubject(), request));
    }

    @GetMapping("/memberships")
    public List<Membership> memberships(@AuthenticationPrincipal Jwt jwt) {
        return onboarding.memberships(jwt.getSubject());
    }

    @PostMapping("/households/{id}/join-code/rotate")
    public ResponseEntity<JoinCode> rotate(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(onboarding.rotateJoinCode(jwt.getSubject(), id));
    }
}
