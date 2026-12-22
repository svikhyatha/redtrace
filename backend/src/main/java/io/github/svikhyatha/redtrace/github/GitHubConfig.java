package io.github.svikhyatha.redtrace.github;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(GitHubAppProperties.class)
class GitHubConfig {
    @Bean
    GitHubApi gitHubApi(GitHubAppProperties props, JsonMapper json) {
        // Redirects are followed by hand, so the token is never sent to the log download address.
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return new GitHubAppClient(props, http, json, Clock.systemUTC());
    }
}
