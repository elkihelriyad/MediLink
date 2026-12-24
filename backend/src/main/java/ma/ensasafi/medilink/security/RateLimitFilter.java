package ma.ensasafi.medilink.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_AUTH_REQUESTS_PER_MINUTE = 60;

    private record WindowCounter(long minuteBucket, AtomicInteger count) {}

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith("/api/v1/auth/login") || uri.startsWith("/api/v1/auth/verify")) {
            String key = request.getRemoteAddr() + ":" + uri;
            long minute = Instant.now().getEpochSecond() / 60L;
            WindowCounter wc = counters.compute(key, (k, existing) -> {
                if (existing == null || existing.minuteBucket() != minute) {
                    return new WindowCounter(minute, new AtomicInteger(1));
                }
                existing.count().incrementAndGet();
                return existing;
            });
            if (wc.count().get() > MAX_AUTH_REQUESTS_PER_MINUTE) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMITED\",\"message\":\"Trop de tentatives rapprochées. Veuillez patienter une minute.\"}");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
