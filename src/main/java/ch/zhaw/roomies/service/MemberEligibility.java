package ch.zhaw.roomies.service;

import java.util.Optional;
import java.util.function.Supplier;

import com.mongodb.MongoException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MemberEligibility {
    private static final int ATTEMPTS = 3;
    private final RoomiesEnvironment environment;
    private final MemberRepository members;
    private final Optional<TransactionOperations> transactions;

    public boolean isReal() {
        return "REAL".equals(environment.getMode());
    }

    public <T> T execute(Supplier<T> action) {
        if (!isReal()) {
            return action.get();
        }

        TransactionOperations transaction = transactions.orElseThrow();
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(status -> action.get());
            } catch (RuntimeException e) {
                if (!isRetryable(e)) {
                    throw e;
                }
                if (attempt == ATTEMPTS) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Please retry the request.");
                }
            }
        }
    }

    // Use inside execute(), so eligibility and the dependent write commit together.
    public void lockActive(String memberId) {
        if (isReal() && members.touchActiveMember(memberId) == 0) {
            throw new IllegalArgumentException("The member must be active.");
        }
    }

    private boolean isRetryable(Throwable error) {
        if (error instanceof OptimisticLockingFailureException) {
            return true;
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof MongoException mongo) {
                return mongo.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)
                        && !mongo.hasErrorLabel(MongoException.UNKNOWN_TRANSACTION_COMMIT_RESULT_LABEL);
            }
        }
        return false;
    }
}
