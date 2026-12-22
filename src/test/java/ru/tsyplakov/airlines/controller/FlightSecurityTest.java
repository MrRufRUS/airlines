package ru.tsyplakov.airlines.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.tsyplakov.airlines.config.SecurityConfig;
import ru.tsyplakov.airlines.service.BookingRateLimiter;
import ru.tsyplakov.airlines.service.FlightService;

@WebMvcTest(FlightController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class FlightSecurityTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private FlightService flightService;
    @MockitoBean private BookingRateLimiter bookingRateLimiter;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private JwtAuthenticationConverter jwtAuthenticationConverter;

    @Test
    void deleteWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(delete("/api/v1/flights/1")).andExpect(status().isUnauthorized());

        verifyNoInteractions(flightService);
    }

    @Test
    void deleteByPassengerReturnsForbidden() throws Exception {
        mockMvc.perform(
                        delete("/api/v1/flights/1")
                                .with(
                                        jwt().authorities(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_PASSENGER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(flightService);
    }

    @Test
    void deleteByAdminReturnsNoContent() throws Exception {
        mockMvc.perform(
                        delete("/api/v1/flights/1")
                                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        verify(flightService).delete(1L);
    }
}
