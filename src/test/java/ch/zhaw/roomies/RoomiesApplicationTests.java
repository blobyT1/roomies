package ch.zhaw.roomies;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "roomies.chore-rotation.scheduling-enabled=false")
class RoomiesApplicationTests {

	@Test
	void contextLoads() {
	}

}
