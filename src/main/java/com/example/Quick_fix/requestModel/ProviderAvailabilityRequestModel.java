package com.example.Quick_fix.requestModel;

import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProviderAvailabilityRequestModel {
    @NotNull(message = "Weekday is required")
    @Min(value = 0, message = "Weekday must be between 0 and 6")
    @Max(value = 6, message = "Weekday must be between 0 and 6")
    private Integer weekday; // 0=Sunday, 1=Monday, ... 6=Saturday
    private LocalTime startTime;
    private LocalTime endTime;
    @JsonProperty("isWorkingDay")
    private boolean isWorkingDay = true;
}
