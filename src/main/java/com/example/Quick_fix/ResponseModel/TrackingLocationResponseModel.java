package com.example.Quick_fix.ResponseModel;

import java.time.LocalDateTime;

import com.example.Quick_fix.Enums.BookingStatus;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class TrackingLocationResponseModel {
    String eventType;
    String bookingUniqueId;
    String providerUniqueId;
    BookingStatus bookingStatus;
    Double latitude;
    Double longitude;
    Double heading;
    Double speed;
    Double accuracy;
    Double distanceRemainingKm;
    Long etaSeconds;
    boolean sessionActive;
    LocalDateTime recordedAt;
    LocalDateTime receivedAt;
    Long recordedAtEpochMs;
    Long receivedAtEpochMs;
    boolean stale;
}
