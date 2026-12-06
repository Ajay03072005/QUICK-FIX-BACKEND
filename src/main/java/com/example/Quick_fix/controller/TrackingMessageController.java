package com.example.Quick_fix.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

import com.example.Quick_fix.requestModel.TrackingLocationMessageModel;
import com.example.Quick_fix.requestModel.TrackingSessionMessageModel;
import com.example.Quick_fix.service.TrackingService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

@Controller
@Validated
@RequiredArgsConstructor
public class TrackingMessageController {

    private static final Logger log = LoggerFactory.getLogger(TrackingMessageController.class);

    private final TrackingService trackingService;
    private final Validator validator;

    @MessageMapping({ "/tracking/location", "/tracking/location/update" })
    public void recordLocation(TrackingLocationMessageModel message, Authentication authentication) {
        if (message == null || message.getBookingUniqueId() == null || message.getBookingUniqueId().isBlank()) {
            throw new IllegalArgumentException("bookingUniqueId is required");
        }
        for (ConstraintViolation<TrackingLocationMessageModel> violation : validator.validate(message)) {
            throw new IllegalArgumentException(violation.getMessage());
        }
        trackingService.recordWebSocketLocation(
                message.getBookingUniqueId(),
                message.toLocationRequest(),
                authentication);
    }

    @MessageMapping("/tracking/session/start")
    public void startSession(TrackingSessionMessageModel message, Authentication authentication) {
        if (message == null || message.getBookingUniqueId() == null || message.getBookingUniqueId().isBlank()) {
            throw new IllegalArgumentException("bookingUniqueId is required");
        }
        trackingService.startTrackingSession(message.getBookingUniqueId(), authentication);
    }

    @MessageMapping("/tracking/session/stop")
    public void stopSession(TrackingSessionMessageModel message, Authentication authentication) {
        if (message == null || message.getBookingUniqueId() == null || message.getBookingUniqueId().isBlank()) {
            throw new IllegalArgumentException("bookingUniqueId is required");
        }
        trackingService.stopTrackingSession(message.getBookingUniqueId(), authentication);
    }

    /**
     * Handle validation or transient state exceptions without tearing down the provider's WebSocket session.
     */
    @MessageExceptionHandler
    public void handleTrackingMessageException(Exception ex) {
        log.debug("Non-fatal tracking WebSocket message ignored: {}", ex.getMessage());
    }
}
