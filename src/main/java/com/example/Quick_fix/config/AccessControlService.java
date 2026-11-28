package com.example.Quick_fix.config;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.example.Quick_fix.repository.BookingRepository;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.PaymentRepository;
import com.example.Quick_fix.repository.ProviderAuthRepository;
import com.example.Quick_fix.repository.ProviderRepository;
import com.example.Quick_fix.repository.ProviderServiceApplicationRepository;

import lombok.RequiredArgsConstructor;

@Component("accessControl")
@RequiredArgsConstructor
public class AccessControlService {

    private final CustomerAuthRepository customerAuthRepository;
    private final ProviderAuthRepository providerAuthRepository;
    private final ProviderRepository providerRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final ProviderServiceApplicationRepository serviceApplicationRepository;

    public boolean isCustomer(Authentication authentication, String customerUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_CUSTOMER")
                && customerUniqueId != null
                && customerAuthRepository.findByEmail(authentication.getName())
                .map(auth -> customerUniqueId.equals(auth.getCustomer().getUniqueId())).orElse(false));
    }

    public boolean isProvider(Authentication authentication, String providerUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_PROVIDER")
                && providerUniqueId != null
                && providerAuthRepository.findByEmail(authentication.getName())
                .map(auth -> providerUniqueId.equals(auth.getProvider().getUniqueId())).orElse(false));
    }

    public boolean isProviderId(Authentication authentication, Integer providerId) {
        return hasRole(authentication, "ROLE_ADMIN") || (providerId != null
                && providerRepository.findById(providerId).map(provider -> isProvider(authentication, provider.getUniqueId()))
                        .orElse(false));
    }

    public boolean isBookingCustomer(Authentication authentication, String bookingUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_CUSTOMER")
                && bookingUniqueId != null
                && bookingRepository.findByUniqueId(bookingUniqueId).flatMap(booking ->
                customerAuthRepository.findByCustomer_UniqueId(booking.getCustomer().getUniqueId()))
                .map(auth -> authentication.getName().equals(auth.getEmail())).orElse(false));
    }

    public boolean isBookingProvider(Authentication authentication, String bookingUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_PROVIDER")
                && bookingUniqueId != null
                && bookingRepository.findByUniqueId(bookingUniqueId).filter(booking -> booking.getProvider() != null)
                .flatMap(booking -> providerAuthRepository.findByEmail(authentication.getName())
                        .filter(auth -> auth.getProvider().getId().equals(booking.getProvider().getId())))
                .isPresent());
    }

    public boolean isBookingParticipant(Authentication authentication, String bookingUniqueId) {
        return isBookingCustomer(authentication, bookingUniqueId) || isBookingProvider(authentication, bookingUniqueId);
    }

    public boolean isPaymentCustomer(Authentication authentication, String paymentUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_CUSTOMER")
                && paymentUniqueId != null
                && paymentRepository.findByUniqueIdWithBooking(paymentUniqueId).flatMap(payment ->
                customerAuthRepository.findByCustomer_UniqueId(payment.getBooking().getCustomer().getUniqueId()))
                .map(auth -> authentication.getName().equals(auth.getEmail())).orElse(false));
    }

    public boolean isBookingPaymentCustomer(Authentication authentication, String bookingUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_CUSTOMER")
                && bookingUniqueId != null
                && bookingRepository.findByUniqueId(bookingUniqueId).flatMap(booking ->
                customerAuthRepository.findByCustomer_UniqueId(booking.getCustomer().getUniqueId()))
                .map(auth -> authentication.getName().equals(auth.getEmail())).orElse(false));
    }

    public boolean isPaymentOrderCustomer(Authentication authentication, String razorpayOrderId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_CUSTOMER")
                && razorpayOrderId != null
                && paymentRepository.findByRazorpayOrderIdWithBooking(razorpayOrderId).flatMap(payment ->
                customerAuthRepository.findByCustomer_UniqueId(payment.getBooking().getCustomer().getUniqueId()))
                .map(auth -> authentication.getName().equals(auth.getEmail())).orElse(false));
    }

    public boolean isPaymentVerificationAuthorized(Authentication authentication, String paymentUniqueId,
            String razorpayOrderId) {
        if (hasRole(authentication, "ROLE_ADMIN")) return true;
        if (!hasRole(authentication, "ROLE_CUSTOMER") || authentication == null || razorpayOrderId == null) return false;
        var payment = paymentUniqueId != null && !paymentUniqueId.isBlank()
                ? paymentRepository.findByUniqueIdWithBooking(paymentUniqueId)
                : paymentRepository.findByRazorpayOrderIdWithBooking(razorpayOrderId);
        return payment.filter(record -> razorpayOrderId.equals(record.getRazorpayOrderId()))
                .flatMap(record -> customerAuthRepository.findByCustomer_UniqueId(
                        record.getBooking().getCustomer().getUniqueId()))
                .map(auth -> authentication.getName().equals(auth.getEmail())).orElse(false);
    }

    public boolean isProviderServiceApplication(Authentication authentication, String applicationUniqueId) {
        return hasRole(authentication, "ROLE_ADMIN") || (hasRole(authentication, "ROLE_PROVIDER")
                && applicationUniqueId != null
                && serviceApplicationRepository.findByUniqueId(applicationUniqueId)
                .flatMap(application -> providerAuthRepository.findByEmail(authentication.getName())
                        .filter(auth -> auth.getProvider().getId().equals(application.getProvider().getId())))
                .isPresent());
    }

    public boolean canCreateSupportTicket(Authentication authentication, String customerUniqueId,
            String providerUniqueId, String bookingUniqueId) {
        if (hasRole(authentication, "ROLE_ADMIN") || hasRole(authentication, "ROLE_SUPPORT")) {
            return true;
        }
        if (hasRole(authentication, "ROLE_CUSTOMER") && isCustomer(authentication, customerUniqueId)) {
            return bookingUniqueId == null || bookingUniqueId.isBlank()
                    || isBookingCustomer(authentication, bookingUniqueId);
        }
        if (hasRole(authentication, "ROLE_PROVIDER") && isProvider(authentication, providerUniqueId)) {
            return bookingUniqueId == null || bookingUniqueId.isBlank()
                    || isBookingProvider(authentication, bookingUniqueId);
        }
        return false;
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> role.equals(authority.getAuthority()));
    }
}
