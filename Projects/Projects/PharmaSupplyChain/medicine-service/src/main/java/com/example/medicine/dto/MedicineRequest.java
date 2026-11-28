package com.example.medicine.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record MedicineRequest(
        @NotBlank(message = "Name is required")
        String name,

        String description,

        @NotBlank(message = "Category is required")
        String category,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.0", message = "Price must be zero or positive")
        BigDecimal price,

        @NotNull(message = "Stock is required")
        @Min(value = 0, message = "Stock must be zero or positive")
        Integer stock,

        boolean prescriptionRequired,

        @NotBlank(message = "Manufacturer is required")
        String manufacturer
) {
}
