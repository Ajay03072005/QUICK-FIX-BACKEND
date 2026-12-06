package com.example.Quick_fix.requestModel;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TrackingSessionMessageModel {
    @NotBlank
    private String bookingUniqueId;
    private String reason;
    private Double latitude;
    private Double longitude;
}
