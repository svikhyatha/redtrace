package io.github.svikhyatha.redtrace.ratelimit;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RateLimitConfig {
    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilter(@Value("${redtrace.rate-limit.per-client:20}") int perClient,
                                                            @Value("${redtrace.rate-limit.total:200}") int total) {
        FilterRegistrationBean<RateLimitFilter> bean =
                new FilterRegistrationBean<>(new RateLimitFilter(new RateLimiter(perClient, total, Clock.systemUTC())));
        bean.addUrlPatterns("/analyses");
        return bean;
    }
}
