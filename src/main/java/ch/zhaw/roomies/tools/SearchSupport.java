package ch.zhaw.roomies.tools;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.data.core.TypedPropertyPath;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SearchSupport {
    static final int LIMIT = 10;

    static <T> Query householdQuery(HouseholdMemberLookup.Scope scope, TypedPropertyPath<T, String> householdId) {
        return Query.query(Criteria.where(householdId).is(scope.access().householdId())).limit(LIMIT + 1);
    }

    static boolean invalidKeyword(String value) {
        return value != null && (value.length() > 80 || value.chars().anyMatch(Character::isISOControl));
    }

    static Pattern keyword(String value) {
        return value == null || value.isBlank() ? null
                : Pattern.compile(Pattern.quote(value.strip()), Pattern.CASE_INSENSITIVE);
    }

    static String display(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        int length = value.codePointCount(0, value.length());
        return length <= 120 ? value : value.substring(0, value.offsetByCodePoints(0, 119)) + "…";
    }

    record Result<T>(List<T> matches, boolean truncated, String clarification) {
        static <T> Result<T> clarification(String reason) {
            return new Result<>(List.of(), false, reason);
        }
    }
}
