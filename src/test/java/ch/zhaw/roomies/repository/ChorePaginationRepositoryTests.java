package ch.zhaw.roomies.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.regex.Pattern;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.CountOptions;

import org.bson.Document;
import org.bson.BsonRegularExpression;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;

import ch.zhaw.roomies.model.ChoreStatus;

class ChorePaginationRepositoryTests {
    private final MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
    private final MongoDatabase database = mock(MongoDatabase.class);
    @SuppressWarnings("unchecked")
    private final MongoCollection<Document> collection = mock(MongoCollection.class);
    @SuppressWarnings("unchecked")
    private final FindIterable<Document> results = mock(FindIterable.class, RETURNS_SELF);
    @SuppressWarnings("unchecked")
    private final MongoCursor<Document> cursor = mock(MongoCursor.class);
    private ChoreRepository chores;

    @BeforeEach
    void configureRepository() {
        var codecs = MongoClientSettings.getDefaultCodecRegistry();
        when(factory.getMongoDatabase()).thenReturn(database);
        when(factory.getExceptionTranslator()).thenReturn(new MongoExceptionTranslator());
        when(database.getCodecRegistry()).thenReturn(codecs);
        when(database.getCollection("chore", Document.class)).thenReturn(collection);
        when(collection.getCodecRegistry()).thenReturn(codecs);
        when(collection.find(any(Document.class), eq(Document.class))).thenReturn(results);
        when(results.iterator()).thenReturn(cursor);
        chores = new MongoRepositoryFactory(new MongoTemplate(factory)).getRepository(ChoreRepository.class);
    }

    @Test
    void combinedQuerySendsFiltersSortAndPageToMongoAndCountsTheSameFilter() {
        var filter = new Document("householdId", "wg").append("status", "ASSIGNED").append("assignedMemberId", "member");
        when(collection.countDocuments(eq(filter), any(CountOptions.class))).thenReturn(12L);

        var page = chores.findByHouseholdIdAndStatusAndAssignedMemberId("wg", ChoreStatus.ASSIGNED, "member",
                PageRequest.of(2, 10, Sort.by("deadline", "id")));

        verify(collection).find(eq(filter), eq(Document.class));
        verify(results).skip(20);
        verify(results).limit(10);
        ArgumentCaptor<Document> sort = ArgumentCaptor.forClass(Document.class);
        verify(results).sort(sort.capture());
        assertEquals(List.of("deadline", "_id"), List.copyOf(sort.getValue().keySet()));
        assertEquals(new Document("deadline", 1).append("_id", 1), sort.getValue());
        ArgumentCaptor<CountOptions> count = ArgumentCaptor.forClass(CountOptions.class);
        verify(collection).countDocuments(eq(filter), count.capture());
        assertEquals(0, count.getValue().getSkip());
        assertEquals(0, count.getValue().getLimit());
        assertEquals(List.of(), page.getContent());
        assertEquals(12, page.getTotalElements());
        assertEquals(2, page.getTotalPages());
    }

    @Test
    void chatSearchSendsHouseholdAndStatusOutsideTheKeywordAlternativesAndLimitsResults() {
        var keyword = Pattern.compile(Pattern.quote("Bad (Dusche)"), Pattern.CASE_INSENSITIVE);
        var pageable = PageRequest.of(0, 10, Sort.by("deadline", "id"));

        assertEquals(List.of(), chores.searchByHouseholdIdAndStatus("wg", ChoreStatus.OPEN, keyword, pageable));

        var regex = new BsonRegularExpression(keyword.pattern(), "i");
        var filter = new Document("householdId", "wg").append("status", "OPEN")
                .append("$or", List.of(new Document("title", regex), new Document("notes", regex)));
        var sent = ArgumentCaptor.forClass(Document.class);
        verify(collection).find(sent.capture(), eq(Document.class));
        var codecs = MongoClientSettings.getDefaultCodecRegistry();
        assertEquals(filter.toBsonDocument(Document.class, codecs), sent.getValue().toBsonDocument(Document.class, codecs));
        verify(results).limit(10);
        verify(results).sort(new Document("deadline", 1).append("_id", 1));
        verify(collection, never()).countDocuments(any(Document.class), any(CountOptions.class));
    }
}
