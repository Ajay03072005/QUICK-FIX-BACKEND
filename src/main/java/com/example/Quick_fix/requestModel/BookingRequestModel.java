package com.example.Quick_fix.requestModel;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class BookingRequestModel {

    @NotBlank(message = "Service unique ID is required")
    private String serviceUniqueId;

    private String addressUniqueId;

    private BookingAddressRequestModel address;

    @NotBlank(message = "Recipient name is required")
    private String recipientName;

    @NotBlank(message = "Recipient phone is required")
    private String recipientPhone;

    @NotNull(message = "Booking date is required")
    private LocalDate bookingDate;

    @NotNull(message = "Booking time is required")
    private LocalTime bookingTime;

    private String providerUniqueId;

    // Dynamic Pricing parameters
    private PricingCalculationRequestModel pricingSelection;
}
