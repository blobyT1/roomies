package ch.zhaw.roomies.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;

class RoomiesEnvironmentConfigurationTests {
    @TempDir
    Path directory;

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(RoomiesEnvironmentConfiguration.class)
            .withInitializer(context -> {
                // Missing-setting tests must not pick up the developer's real process settings.
                var sources = context.getEnvironment().getPropertySources();
                sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                try {
                    sources.addLast(new ResourcePropertySource("classpath:application.properties"));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });

    @ParameterizedTest
    @CsvSource({"DEMO,Roomies", "REAL,RoomiesReal"})
    void acceptsCorrectModeAndDatabaseAndTrimsDemoSubject(String mode, String database) {
        runner.withPropertyValues("ROOMIES_MODE=" + mode, "ROOMIES_DB_NAME=" + database,
                "ROOMIES_DEMO_SUB= auth0|owner ")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    RoomiesEnvironment environment = context.getBean(RoomiesEnvironment.class);
                    assertEquals(mode, environment.getMode());
                    assertEquals(database, environment.getDatabaseName());
                    assertEquals(database, context.getEnvironment().getProperty("spring.mongodb.database"));
                    assertEquals("auth0|owner", environment.getDemoSub());
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"OTHER", "demo", "real", ""})
    void rejectsUnsupportedModes(String mode) {
        configured().withPropertyValues("ROOMIES_MODE=" + mode).run(context -> assertNotNull(context.getStartupFailure()));
    }

    @ParameterizedTest
    @CsvSource({"DEMO,RoomiesReal", "REAL,Roomies", "DEMO,roomies", "REAL,RoomiesTest"})
    void rejectsModeAndDatabaseMismatch(String mode, String database) {
        configured().withPropertyValues("ROOMIES_MODE=" + mode, "ROOMIES_DB_NAME=" + database)
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void rejectsEmptyDatabaseInsteadOfUsingUriDatabase() {
        configured().withPropertyValues("ROOMIES_DB_NAME=", "MONGODB_URI=mongodb://localhost/Roomies")
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void rejectsConflictingDirectSpringDatabaseOverride() {
        configured().withPropertyValues("spring.mongodb.database=RoomiesReal")
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", ",", "auth0|first,", ",auth0|first", "auth0|first,auth0|second", "*", "auth0|*", "auth0|has space"})
    void rejectsMissingOrAmbiguousDemoOwner(String subject) {
        configured().withPropertyValues("ROOMIES_DEMO_SUB=" + subject)
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROOMIES_MODE", "ROOMIES_DB_NAME", "ROOMIES_DEMO_SUB"})
    void missingMandatorySettingsFailStartup(String missing) {
        List<String> properties = new ArrayList<>(List.of("ROOMIES_MODE=DEMO", "ROOMIES_DB_NAME=Roomies",
                "ROOMIES_DEMO_SUB=auth0|test"));
        properties.removeIf(property -> property.startsWith(missing + "="));
        runner.withPropertyValues(properties.toArray(String[]::new))
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void realStartsWithoutAnyDemoSubjectOrAllowlist() {
        runner.withPropertyValues("ROOMIES_MODE=REAL", "ROOMIES_DB_NAME=RoomiesReal")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    RoomiesEnvironment environment = context.getBean(RoomiesEnvironment.class);
                    assertTrue(environment.allowsSubject("auth0|newly-registered-user"));
                    assertTrue(environment.allowsSubject("google-oauth2|another-user"));
                    assertFalse(environment.allowsSubject(null));
                    assertFalse(environment.allowsSubject(" "));
                });
    }

    @ParameterizedTest
    @CsvSource({"DEMO,Roomies,8080", "REAL,RoomiesReal,8081"})
    void explicitFileImportsMergeSharedAndInstanceSettings(String mode, String database, String port) throws IOException {
        Path common = directory.resolve(".env");
        Path instance = directory.resolve(".env." + mode.toLowerCase());
        Files.writeString(common, """
                MONGODB_URI=mongodb://localhost/shared-test
                AUTH0_DOMAIN=roomies-test.invalid
                AUTH0_AUDIENCE=https://api.roomies.example
                ROOMIES_DEMO_SUB=auth0|owner
                """);
        Files.writeString(instance, "ROOMIES_MODE=" + mode + "\nROOMIES_DB_NAME=" + database
                + "\nSERVER_PORT=" + port + "\n");
        runner.withPropertyValues("spring.config.import=" + common.toUri() + "[.properties],"
                + instance.toUri() + "[.properties]")
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertEquals(database, context.getBean(RoomiesEnvironment.class).getDatabaseName());
                    assertEquals("auth0|owner", context.getBean(RoomiesEnvironment.class).getDemoSub());
                    assertEquals("mongodb://localhost/shared-test", context.getEnvironment().getProperty("spring.mongodb.uri"));
                    assertEquals("https://roomies-test.invalid/",
                            context.getEnvironment().getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"));
                    assertEquals(port, context.getEnvironment().getProperty("server.port"));
                });
    }

    @ParameterizedTest
    @CsvSource({"DEMO,Roomies,RoomiesReal", "REAL,RoomiesReal,Roomies"})
    void bootMongoTemplateAndFactoryUseOnlySelectedDatabaseEvenWhenUriNamesOtherDatabase(
            String mode, String selected, String uriDatabase) {
        MongoClient client = mock(MongoClient.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(client.getDatabase(selected)).thenReturn(database);
        when(database.getCodecRegistry()).thenReturn(MongoClientSettings.getDefaultCodecRegistry());
        runner.withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class))
                .withBean(MongoClient.class, () -> client)
                .withPropertyValues("ROOMIES_MODE=" + mode, "ROOMIES_DB_NAME=" + selected,
                        "ROOMIES_DEMO_SUB=auth0|test", "MONGODB_URI=mongodb://localhost/" + uriDatabase)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    MongoDatabaseFactory factory = context.getBean(MongoDatabaseFactory.class);
                    MongoTemplate template = context.getBean(MongoTemplate.class);
                    assertSame(factory, template.getMongoDatabaseFactory());
                    assertSame(database, factory.getMongoDatabase());
                    assertSame(database, template.getDb());
                    verify(client, atLeastOnce()).getDatabase(selected);
                    verify(client, never()).getDatabase(uriDatabase);
                    verifyNoInteractions(database);
                });
    }

    private ApplicationContextRunner configured() {
        return runner.withPropertyValues("ROOMIES_MODE=DEMO", "ROOMIES_DB_NAME=Roomies",
                "ROOMIES_DEMO_SUB=auth0|test");
    }
}
