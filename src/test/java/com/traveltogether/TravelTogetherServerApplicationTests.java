package com.traveltogether;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/** 애플리케이션 전체 설정 확인. 로컬 PostgreSQL과 .env가 필요하다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class TravelTogetherServerApplicationTests {

	/** 스프링 컨텍스트가 오류 없이 뜨는지 확인한다 */
	@Test
	void contextLoads() {
	}

}
