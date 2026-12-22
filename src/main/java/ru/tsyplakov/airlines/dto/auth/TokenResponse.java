package ru.tsyplakov.airlines.dto.auth;

public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn) {}