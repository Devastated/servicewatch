package ru.ngueu.servicewatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "servicewatch.jwt")
public record JwtProperties(String secret, long expirationSeconds) {
}
