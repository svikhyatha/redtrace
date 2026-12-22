package io.github.svikhyatha.redtrace.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits POST /analyses, the only public request that does real work and writes a row. Reads are cheap, and
 * webhooks are signed by GitHub, so neither is limited. A refused request gets 429 with Retry-After.
 */
class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimiter limiter;

    RateLimitFilter(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/analyses".equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (limiter.allow(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(limiter.secondsLeft()));
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Too many analyses. Try again in a minute.\"}");
    }
}
