package ru.tsyplakov.airlines.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import ru.tsyplakov.airlines.service.BookingRateLimiter;

@Component
public class BookingRateLimitInterceptor implements HandlerInterceptor {

    private final BookingRateLimiter rateLimiter;

    public BookingRateLimitInterceptor(BookingRateLimiter rateLimiter) {

        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {

        if (!"POST".equals(request.getMethod())) {
            return true;
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwt)
                || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }

        String userId = jwt.getToken().getClaimAsString("userId");

        if (userId == null) {
            throw new AccessDeniedException("Please sign in again");
        }

        rateLimiter.check(Long.valueOf(userId));

        return true;
    }
}
