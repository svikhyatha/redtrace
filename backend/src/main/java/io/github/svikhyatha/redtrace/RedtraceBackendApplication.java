package io.github.svikhyatha.redtrace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class RedtraceBackendApplication {

	public static void main(String[] args) {
		String problem = DbUrlCheck.problem(System.getenv("REDTRACE_DB_URL"));
		if (problem != null) {
			System.err.println("Redtrace cannot start: " + problem);
			System.exit(2);
		}
		SpringApplication.run(RedtraceBackendApplication.class, args);
	}

}
