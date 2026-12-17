package ch.zhaw.roomies.service;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.mongodb.MongoException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.OnboardingRequests.CreateHousehold;
import ch.zhaw.roomies.model.OnboardingRequests.JoinHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.CreatedHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinedHousehold;
import ch.zhaw.roomies.model.OnboardingResponses.JoinCode;
import ch.zhaw.roomies.model.OnboardingResponses.Membership;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@ConditionalOnProperty(name = "roomies.mode", havingValue = "REAL")
@RequiredArgsConstructor
public class OnboardingService {
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");
    private static final int TRANSACTION_ATTEMPTS = 3;
    private static final String JOIN_CODE_USES = "joinCodeUses";

    private final HouseholdRepository households;
    private final MemberRepository members;
    private final MongoTemplate mongo;
    private final TransactionOperations onboardingTransactions;
    private final HouseholdJoinCodes joinCodes;
    private final Clock clock;
    private final HouseholdAccessService access;

    public CreatedHousehold createHousehold(String subject, CreateHousehold request) {
        String displayName = required(request.displayName(), "displayName", 120);
        String email = email(request.email());
        Household household = new Household(required(request.name(), "name", 120),
                required(request.address(), "address", 240), required(request.place(), "place", 120));
        JoinCode code = joinCodes.generate();
        household.setJoinCodeHash(joinCodes.hash(code.code()));
        household.setJoinCodeExpiresAt(code.expiresAt());

        return onboardingTransactions.execute(status -> {
            Household created = households.insert(household);
            Member admin = members.insert(Member.linkedToAuth0(displayName, email, created.getId(), subject, MemberRole.ADMIN));
            return new CreatedHousehold(created, membership(created, admin), code);
        });
    }

    public JoinedHousehold join(String subject, JoinHousehold request) {
        String displayName = required(request.displayName(), "displayName", 120);
        String email = email(request.email());
        String input = required(request.joinCode(), "joinCode", 128);
        String hash;
        try {
            hash = joinCodes.hash(input);
        } catch (IllegalArgumentException e) {
            throw invalidCode();
        }

        try {
            return withRetry(status -> {
                // Writing the matching document serializes a join against rotation of the code.
                // This counter and the Member insert commit or roll back together.
                Query activeCode = Query.query(Criteria.where(Household::getJoinCodeHash).is(hash)
                        .and(Household::getJoinCodeExpiresAt).gt(clock.instant())).collation(Collation.simple());
                Household household = mongo.findAndModify(activeCode, new Update().inc(JOIN_CODE_USES, 1), Household.class);
                if (household == null) {
                    throw invalidCode();
                }
                if (members.findByAuth0UserIdAndHouseholdId(subject, household.getId()).isPresent()) {
                    throw duplicateMembership();
                }
                Member member = members.insert(
                        Member.linkedToAuth0(displayName, email, household.getId(), subject, MemberRole.MEMBER));
                return new JoinedHousehold(household, membership(household, member));
            });
        } catch (DuplicateKeyException e) {
            throw duplicateMembership();
        }
    }

    public List<Membership> memberships(String subject) {
        List<Member> ownMembers = members.findByAuth0UserId(subject).stream().filter(Member::isActive).toList();
        if (ownMembers.isEmpty()) {
            return List.of();
        }
        Map<String, Household> ownHouseholds = households.findAllById(ownMembers.stream()
                        .map(Member::getHouseholdId).distinct().toList()).stream()
                .collect(Collectors.toMap(Household::getId, Function.identity()));
        return ownMembers.stream()
                .filter(member -> ownHouseholds.containsKey(member.getHouseholdId()))
                .map(member -> membership(ownHouseholds.get(member.getHouseholdId()), member))
                .toList();
    }

    public Membership actingMembership(Member member) {
        Household household = households.findById(member.getHouseholdId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Household is unavailable."));
        return membership(household, member);
    }

    public JoinCode rotateJoinCode(String subject, String householdId) {
        access.requireAdmin(subject, householdId);
        JoinCode code = joinCodes.generate();
        return withRetry(status -> {
            var result = mongo.updateFirst(Query.query(Criteria.where(Household::getId).is(householdId)).collation(Collation.simple()),
                    new Update().set(Household::getJoinCodeHash, joinCodes.hash(code.code()))
                            .set(Household::getJoinCodeExpiresAt, code.expiresAt()).unset(JOIN_CODE_USES), Household.class);
            if (result.getMatchedCount() == 0) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Household admin membership required.");
            }
            return code;
        });
    }

    private <T> T withRetry(TransactionCallback<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return onboardingTransactions.execute(action);
            } catch (RuntimeException e) {
                if (!isRetryableTransaction(e)) {
                    throw e;
                }
                if (attempt == TRANSACTION_ATTEMPTS) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Please retry the onboarding request.");
                }
            }
        }
    }

    private boolean isRetryableTransaction(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof MongoException mongoError) {
                return mongoError.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)
                        && !mongoError.hasErrorLabel(MongoException.UNKNOWN_TRANSACTION_COMMIT_RESULT_LABEL);
            }
        }
        return false;
    }

    private Membership membership(Household household, Member member) {
        return new Membership(household.getId(), household.getName(), member.getId(), member.getName(), member.getRole());
    }

    private String required(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.strip().length() > maxLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is missing or too long.");
        }
        return value.strip();
    }

    private String email(String value) {
        String email = required(value, "email", 254);
        if (!EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email format.");
        }
        return email;
    }

    private ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid or expired join code.");
    }

    private ResponseStatusException duplicateMembership() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Household membership already exists.");
    }
}
