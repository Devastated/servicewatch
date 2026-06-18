package ru.ngueu.servicewatch.service;

import java.time.Instant;

public record TimeInterval(Instant start, Instant end) {
}
