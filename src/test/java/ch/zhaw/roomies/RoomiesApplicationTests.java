package ch.zhaw.roomies;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "roomies.chore-rotation.scheduling-enabled=false",
        "spring.mongodb.uri=mongodb://localhost:27017/roomies-context-test?serverSelectionTimeoutMS=1000",
        "AUTH0_DOMAIN=roomies-test.invalid",
        "AUTH0_AUDIENCE=https://api.roomies.example"
})
class RoomiesApplicationTests {

	@Test
	void contextLoads() {
	}

}
