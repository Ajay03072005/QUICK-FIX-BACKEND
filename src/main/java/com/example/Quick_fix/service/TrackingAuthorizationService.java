package com.example.Quick_fix.service;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Quick_fix.Entity.ServiceBookingEntity;
import com.example.Quick_fix.repository.BookingRepository;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.ProviderAuthRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TrackingAuthorizationService {

    private final BookingRepository bookingRepository;
    private final CustomerAuthRepository customerAuthRepository;
    private final ProviderAuthRepository providerAuthRepository;

    @Transactional(readOnly = true)
    public void verifySubscriptionAccess(String bookingUniqueId, Object principal) {
        if (bookingUniqueId == null || bookingUniqueId.isBlank() || !(principal instanceof java.security.Principal user)) {
            throw new SecurityException("Only authorized booking tracking subscriptions are allowed");
        }

        ServiceBookingEntity booking = bookingRepository.findByUniqueId(bookingUniqueId)
                .orElseThrow(() -> new SecurityException("Booking not found"));

        boolean adminAccess = user instanceof Authentication authentication
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (adminAccess) {
            return;
        }

        String email = user.getName();
        Long bookingCustomerId = booking.getCustomer() != null ? booking.getCustomer().getId() : null;
        Integer bookingProviderId = booking.getProvider() != null ? booking.getProvider().getId() : null;

        boolean customerAccess = bookingCustomerId != null && customerAuthRepository.findByEmail(email)
                .map(auth -> bookingCustomerId.equals(auth.getCustomer().getId()))
                .orElse(false);

        boolean providerAccess = bookingProviderId != null && providerAuthRepository.findByEmail(email)
                .map(auth -> bookingProviderId.equals(auth.getProvider().getId()))
                .orElse(false);

        if (!customerAccess && !providerAccess) {
            throw new SecurityException("User is not authorized for this booking");
        }
    }
}
