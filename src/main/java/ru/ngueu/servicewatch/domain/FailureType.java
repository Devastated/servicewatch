package ru.ngueu.servicewatch.domain;

/**
 * Classification of the reason why a service was considered unavailable.
 */
public enum FailureType {
    NONE,
    STATUS_DOWN,
    STATUS_OUT_OF_SERVICE,
    STATUS_UNKNOWN,
    INVALID_STATUS,
    INVALID_RESPONSE,
    HTTP_ERROR,
    TIMEOUT,
    CONNECTION_REFUSED,
    CONNECTION_ERROR,
    DNS_ERROR,
    NETWORK_ERROR,
    INVALID_URL,
    INTERRUPTED,
    INTERNAL_ERROR
}
