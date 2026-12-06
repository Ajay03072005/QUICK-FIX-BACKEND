package com.example.Quick_fix.requestModel;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProviderServiceApplicationRequestModel {
    @NotBlank(message = "Service unique ID is required")
    private String serviceUniqueId;
    private Integer experienceYears;
    private String certifications;
    private String serviceArea;
    private String notes;
}
