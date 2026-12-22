package ru.tsyplakov.airlines.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final BookingRateLimitInterceptor rateLimitInterceptor;

    public WebMvcConfig(BookingRateLimitInterceptor rateLimitInterceptor) {

        this.rateLimitInterceptor = rateLimitInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(rateLimitInterceptor).addPathPatterns("/api/v1/me/bookings");
    }
}
