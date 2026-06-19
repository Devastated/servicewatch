package ru.ngueu.servicewatch.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ServiceRequest(
        @NotBlank(message = "Название сервиса обязательно")
        @Size(max = 120, message = "Название не должно превышать 120 символов")
        String name,

        @Size(max = 1000, message = "Описание не должно превышать 1000 символов")
        String description,

        @NotBlank(message = "URL проверки состояния обязателен")
        @Size(max = 1000, message = "URL не должен превышать 1000 символов")
        String healthUrl,

        @Min(value = 100, message = "Таймаут должен быть не менее 100 мс")
        @Max(value = 60000, message = "Таймаут должен быть не более 60000 мс")
        Integer timeoutMillis,

        Boolean active
) {
}
