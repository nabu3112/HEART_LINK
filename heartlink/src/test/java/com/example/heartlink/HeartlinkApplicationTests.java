package com.example.heartlink;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/** Needs the development database of docker-compose.yml, so it only runs when HEARTLINK_FULL_CONTEXT=true. */
@EnabledIfEnvironmentVariable(named = "HEARTLINK_FULL_CONTEXT", matches = "true")
@SpringBootTest
class HeartlinkApplicationTests {

	@Test
	void contextLoads() {
	}

}
