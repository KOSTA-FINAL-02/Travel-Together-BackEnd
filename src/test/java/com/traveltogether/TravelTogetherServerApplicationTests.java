package com.traveltogether;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class TravelTogetherServerApplicationTests {

	@Test
	void contextLoads() {
	}

}
