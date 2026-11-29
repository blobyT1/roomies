package ch.zhaw.roomies.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;

class RoomieScoreQueryTests {
    @Test
    @SuppressWarnings("unchecked")
    void scoringQueriesSendStatusHouseholdScopeAndExclusiveEndAsBson() {
        MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
        MongoDatabase database = mock(MongoDatabase.class);
        MongoCollection<Document> collection = mock(MongoCollection.class);
        FindIterable<Document> results = mock(FindIterable.class, RETURNS_SELF);
        MongoCursor<Document> cursor = mock(MongoCursor.class);
        var codecs = MongoClientSettings.getDefaultCodecRegistry();
        when(factory.getMongoDatabase()).thenReturn(database);
        when(factory.getExceptionTranslator()).thenReturn(new MongoExceptionTranslator());
        when(database.getCodecRegistry()).thenReturn(codecs);
        when(database.getCollection(anyString(), eq(Document.class))).thenReturn(collection);
        when(collection.getCodecRegistry()).thenReturn(codecs);
        when(collection.find(any(Document.class), eq(Document.class))).thenReturn(results);
        when(results.iterator()).thenReturn(cursor);
        MongoTemplate mongo = new MongoTemplate(factory);
        MongoRepositoryFactory repositories = new MongoRepositoryFactory(mongo);
        LocalDateTime start = LocalDateTime.of(2026, 11, 1, 0, 0);
        LocalDateTime end = start.plusMonths(1);

        repositories.getRepository(ChoreRepository.class).findCompletedInPeriod("wg", start, end);
        repositories.getRepository(ShoppingItemRepository.class).findBoughtInPeriod("wg", start, end);
        repositories.getRepository(ExpenseShareRepository.class).findPaidInPeriod(List.of("anna", "luca"), start, end);

        ArgumentCaptor<Document> query = ArgumentCaptor.forClass(Document.class);
        verify(collection, times(3)).find(query.capture(), eq(Document.class));
        var mapper = mongo.getConverter();
        var beginning = assertInstanceOf(Date.class, mapper.convertToMongoType(start));
        var ending = assertInstanceOf(Date.class, mapper.convertToMongoType(end));
        var range = new Document("$gte", beginning).append("$lt", ending);
        assertEquals(List.of(
                new Document("householdId", "wg").append("status", "DONE").append("completedAt", range),
                new Document("householdId", "wg").append("status", "BOUGHT").append("boughtAt", range),
                new Document("memberId", new Document("$in", List.of("anna", "luca"))).append("status", "PAID")
                        .append("paidAt", range)), query.getAllValues());
    }
}
