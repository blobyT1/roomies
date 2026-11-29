package ch.zhaw.roomies;

import static org.junit.jupiter.api.Assertions.*;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;

@SpringBootTest(properties = {
        "roomies.chore-rotation.scheduling-enabled=false",
        "spring.mongodb.uri=mongodb://localhost:27017/roomies-context-test?serverSelectionTimeoutMS=1000",
        "AUTH0_DOMAIN=roomies-test.invalid",
        "AUTH0_AUDIENCE=https://api.roomies.example",
        "ROOMIES_MODE=DEMO",
        "ROOMIES_DB_NAME=Roomies",
        "ROOMIES_DEMO_SUB=auth0|context-test-user"
})
class RoomiesApplicationTests {
    @Autowired
    private MongoTemplate mongo;

	@Test
	void contextLoads() {
	}

    @Test
    void legacyMemberDocumentWithoutAStatusMapsToActive() {
        var doc = new Document("_id", "member").append("name", "Anna")
                .append("email", "anna@example.org").append("householdId", "wg");
        Member legacy = mongo.getConverter().read(Member.class, doc);
        assertEquals(MemberStatus.ACTIVE, legacy.getStatus());
        assertTrue(legacy.isActive());
        assertNull(legacy.getLeftAt());
    }

}
