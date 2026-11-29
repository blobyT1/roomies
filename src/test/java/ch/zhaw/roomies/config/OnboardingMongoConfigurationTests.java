package ch.zhaw.roomies.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.service.HouseholdJoinCodes;

class OnboardingMongoConfigurationTests {
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final IndexOperations memberIndexes = mock(IndexOperations.class);
    private final IndexOperations householdIndexes = mock(IndexOperations.class);
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withInitializer(context -> context.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(OnboardingMongoConfiguration.class)
            .withBean(MongoTemplate.class, () -> mongo)
            .withBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void realInstallsPartialUniqueIndexesAndUsesConfiguredCodeLifetime() {
        when(mongo.indexOps(Member.class)).thenReturn(memberIndexes);
        when(mongo.indexOps(Household.class)).thenReturn(householdIndexes);
        when(mongo.getMongoDatabaseFactory()).thenReturn(mock(MongoDatabaseFactory.class));

        contextRunner.withPropertyValues("roomies.mode=REAL", "roomies.onboarding.join-code-validity=2h")
                .withBean(RoomiesEnvironment.class, () -> new RoomiesEnvironment("REAL", "RoomiesReal", ""))
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertNotNull(context.getBean(TransactionOperations.class));
                    assertEquals(NOW.plus(Duration.ofHours(2)),
                            context.getBean(HouseholdJoinCodes.class).generate().expiresAt());

                    ArgumentCaptor<IndexDefinition> membership = ArgumentCaptor.forClass(IndexDefinition.class);
                    verify(memberIndexes).createIndex(membership.capture());
                    assertEquals(new Document("auth0UserId", 1).append("householdId", 1), membership.getValue().getIndexKeys());
                    assertPartialUnique(membership.getValue(), "auth0UserId");

                    ArgumentCaptor<IndexDefinition> code = ArgumentCaptor.forClass(IndexDefinition.class);
                    verify(householdIndexes).createIndex(code.capture());
                    assertEquals(new Document("joinCodeHash", 1), code.getValue().getIndexKeys());
                    assertPartialUnique(code.getValue(), "joinCodeHash");
                });
    }

    @Test
    void demoDoesNotCreateIndexesOrOnboardingTransactionManager() {
        contextRunner.withPropertyValues("roomies.mode=DEMO").run(context -> {
            assertNull(context.getStartupFailure());
            assertTrue(context.getBeansOfType(TransactionOperations.class).isEmpty());
            verify(mongo, never()).indexOps(Member.class);
            verify(mongo, never()).indexOps(Household.class);
        });
    }

    private void assertPartialUnique(IndexDefinition index, String field) {
        Document options = index.getIndexOptions();
        assertEquals(true, options.getBoolean("unique"));
        assertEquals(new Document(field, new Document("$type", "string")), options.get("partialFilterExpression"));
    }
}
