package com.example.Quick_fix.requestModel;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProviderServiceHistoryRequestModel {

    @NotBlank(message = "Service is required")
    private String service;

    private LocalDate startDate;

    private LocalDate endDate;

    private String status;
    
    private String notes;

    private LocalDateTime createdDate;

    private LocalDateTime updatedDate;
}
