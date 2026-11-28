package com.example.order.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateOrderRequest(
        Long userId,
        @NotNull(message = "Medicine ID is required") Long medicineId,
        @Positive(message = "Quantity must be greater than zero") int quantity
) {
}
