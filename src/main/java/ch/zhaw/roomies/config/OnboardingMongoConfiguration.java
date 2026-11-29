package ch.zhaw.roomies.config;

import java.time.Clock;
import java.time.Duration;

import com.mongodb.ReadPreference;
import com.mongodb.TransactionOptions;
import com.mongodb.WriteConcern;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;

import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.service.HouseholdJoinCodes;

@Configuration
@ConditionalOnProperty(name = "roomies.mode", havingValue = "REAL")
public class OnboardingMongoConfiguration {
    @Bean
    HouseholdJoinCodes householdJoinCodes(Clock clock,
            @Value("${roomies.onboarding.join-code-validity:30d}") Duration validity) {
        Assert.isTrue(validity.toMillis() > 0, "ROOMIES_JOIN_CODE_VALIDITY must be positive.");
        return new HouseholdJoinCodes(clock, validity);
    }

    @Bean
    @Lazy(false)
    public TransactionOperations onboardingTransactions(MongoTemplate mongo, RoomiesEnvironment environment) {
        Assert.state("REAL".equals(environment.getMode()), "Onboarding indexes are only installed in REAL.");
        // These indexes also create the two collections before the first transaction.
        mongo.indexOps(Member.class).createIndex(new Index()
                .on("auth0UserId", Direction.ASC).on("householdId", Direction.ASC)
                .named("unique_auth0_household_membership").unique().collation(Collation.simple())
                .partial(stringField("auth0UserId")));
        mongo.indexOps(Household.class).createIndex(new Index()
                .on("joinCodeHash", Direction.ASC)
                .named("unique_household_join_code_hash").unique().collation(Collation.simple())
                .partial(stringField("joinCodeHash")));

        TransactionOptions options = TransactionOptions.builder()
                .readPreference(ReadPreference.primary()).writeConcern(WriteConcern.MAJORITY).build();
        return new TransactionTemplate(new MongoTransactionManager(mongo.getMongoDatabaseFactory(), options));
    }

    private PartialIndexFilter stringField(String field) {
        return PartialIndexFilter.of(new Document(field, new Document("$type", "string")));
    }
}
