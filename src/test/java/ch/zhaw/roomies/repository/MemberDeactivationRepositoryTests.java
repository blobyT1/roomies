package ch.zhaw.roomies.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Date;

import com.mongodb.MongoClientSettings;
import com.mongodb.MongoNamespace;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.result.UpdateResult;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;

class MemberDeactivationRepositoryTests {
    @Test
    void reopensOnlyUnfinishedOneTimeChoresOfTheMemberWithoutReplacingDocuments() {
        MongoCollection<Document> collection = collection("chore");
        var chores = repositories(collection, "chore").getRepository(ChoreRepository.class);
        when(collection.updateMany(any(Document.class), any(Document.class), any(UpdateOptions.class)))
                .thenReturn(UpdateResult.acknowledged(2, 2L, null));

        assertEquals(2, chores.reopenAssignedOneTimeChores("wg", "member"));

        ArgumentCaptor<Document> filter = ArgumentCaptor.forClass(Document.class);
        ArgumentCaptor<Document> update = ArgumentCaptor.forClass(Document.class);
        verify(collection).updateMany(filter.capture(), update.capture(), any(UpdateOptions.class));
        assertEquals(new Document("householdId", "wg").append("assignedMemberId", "member")
                .append("status", "ASSIGNED").append("rotationId", null).append("completedAt", null), filter.getValue());
        assertEquals(new Document("$set", new Document("status", "OPEN"))
                .append("$unset", new Document("assignedMemberId", "")), update.getValue());
    }

    @Test
    void writesInactiveStatusAndExitTimestampForActiveOrLegacyMember() {
        MongoCollection<Document> collection = collection("member");
        var members = repositories(collection, "member").getRepository(MemberRepository.class);
        when(collection.updateMany(any(Document.class), any(Document.class), any(UpdateOptions.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        assertEquals(1, members.deactivateActiveMember("member", LocalDateTime.of(2026, 11, 29, 11, 0)));

        ArgumentCaptor<Document> filter = ArgumentCaptor.forClass(Document.class);
        ArgumentCaptor<Document> update = ArgumentCaptor.forClass(Document.class);
        verify(collection).updateMany(filter.capture(), update.capture(), any(UpdateOptions.class));
        assertEquals("member", filter.getValue().getString("_id"));
        assertEquals("MEMBER", filter.getValue().getString("role"));
        var statuses = filter.getValue().get("status", Document.class).getList("$in", String.class);
        assertTrue(statuses.contains("ACTIVE"));
        assertTrue(statuses.contains(null));
        assertFalse(statuses.contains("INACTIVE"));
        Document fields = update.getValue().get("$set", Document.class);
        assertEquals("INACTIVE", fields.getString("status"));
        assertTrue(fields.get("leftAt") instanceof Date);
    }

    @SuppressWarnings("unchecked")
    private MongoCollection<Document> collection(String name) {
        MongoCollection<Document> collection = mock(MongoCollection.class);
        when(collection.getNamespace()).thenReturn(new MongoNamespace("RoomiesReal", name));
        when(collection.getCodecRegistry()).thenReturn(MongoClientSettings.getDefaultCodecRegistry());
        return collection;
    }

    private MongoRepositoryFactory repositories(MongoCollection<Document> collection, String name) {
        MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(factory.getMongoDatabase()).thenReturn(database);
        when(factory.getExceptionTranslator()).thenReturn(new MongoExceptionTranslator());
        when(database.getCodecRegistry()).thenReturn(MongoClientSettings.getDefaultCodecRegistry());
        when(database.getCollection(name, Document.class)).thenReturn(collection);
        return new MongoRepositoryFactory(new MongoTemplate(factory));
    }
}
