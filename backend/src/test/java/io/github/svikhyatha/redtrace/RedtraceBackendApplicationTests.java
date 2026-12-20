package io.github.svikhyatha.redtrace;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/** Checks the wiring only. With Flyway off nothing connects, so no database is needed. */
@SpringBootTest(properties = {"spring.flyway.enabled=false", "spring.datasource.password=unused"})
class RedtraceBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
