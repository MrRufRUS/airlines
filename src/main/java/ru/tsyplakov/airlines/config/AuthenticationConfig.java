package ru.tsyplakov.airlines.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.tsyplakov.airlines.repository.UserRepository;

@Configuration
public class AuthenticationConfig {

    @Bean
    public UserDetailsService userDetailsService(UserRepository users) {
        return email ->
                users.findByEmail(email)
                        .map(
                                user ->
                                        User.withUsername(user.getEmail())
                                                .password(user.getPasswordHash())
                                                .roles(user.getRole().name())
                                                .build())
                        .orElseThrow(() -> new UsernameNotFoundException(email));
    }

    @Bean
    public AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);

        return new ProviderManager(provider);
    }
}
