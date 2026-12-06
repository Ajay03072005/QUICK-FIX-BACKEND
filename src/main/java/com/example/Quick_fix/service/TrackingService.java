package com.example.Quick_fix.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import com.example.Quick_fix.Entity.BookingAddressEntity;
import com.example.Quick_fix.Entity.BookingTrackingPointEntity;
import com.example.Quick_fix.Entity.CustomerEntity;
import com.example.Quick_fix.Entity.ProviderAddressEntity;
import com.example.Quick_fix.Entity.ProviderEntity;
import com.example.Quick_fix.Entity.ServiceBookingEntity;
import com.example.Quick_fix.Enums.BookingStatus;
import com.example.Quick_fix.ResponseModel.TrackingLocationResponseModel;
import com.example.Quick_fix.repository.BookingRepository;
import com.example.Quick_fix.repository.BookingTrackingPointRepository;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.ProviderAddressRepository;
import com.example.Quick_fix.repository.ProviderAuthRepository;
import com.example.Quick_fix.requestModel.TrackingLocationRequestModel;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TrackingService {

    private static final Duration MAX_RECORDED_AGE = Duration.ofMinutes(5);
    private static final Duration FUTURE_TOLERANCE = Duration.ofSeconds(30);
    private static final Duration STALE_AFTER = Duration.ofSeconds(45);
    private static final Duration MIN_WS_INTERVAL = Duration.ofSeconds(1);
    private static final Duration DB_PERSIST_INTERVAL = Duration.ofSeconds(15);
    private static final double MIN_DB_MOVE_METERS = 20.0;
    private static final double NEARBY_THRESHOLD_KM = 0.35;
    private static final double AVERAGE_CITY_SPEED_KMH = 24.0;
    private static final double ROAD_DISTANCE_FACTOR = 1.28;
    private static final String REDIS_TRACKING_PREFIX = "qf:tracking:live:";

    private final BookingRepository bookingRepository;
    private final BookingTrackingPointRepository trackingPointRepository;
    private final CustomerAuthRepository customerAuthRepository;
    private final ProviderAuthRepository providerAuthRepository;
    private final ProviderAddressRepository providerAddressRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider;

    @Value("${app.cache.redis.enabled:false}")
    private boolean redisEnabled;

    private final ConcurrentMap<String, LiveTrackingState> liveStates = new ConcurrentHashMap<>();

    private static class LiveTrackingState {
        volatile TrackingLocationResponseModel latest;
        volatile boolean sessionActive;
        volatile Instant lastAcceptedInstant;
        volatile Instant lastPersistedInstant;
        volatile Double lastPersistedLat;
        volatile Double lastPersistedLng;
    }

    @Transactional
    public TrackingLocationResponseModel recordLocation(
            String bookingUniqueId,
            TrackingLocationRequestModel request,
            Authentication authentication) {
        return recordLocationInternal(bookingUniqueId, request, authentication, false);
    }

    @Transactional
    public TrackingLocationResponseModel recordWebSocketLocation(
            String bookingUniqueId,
            TrackingLocationRequestModel request,
            Authentication authentication) {
        return recordLocationInternal(bookingUniqueId, request, authentication, true);
    }

    private TrackingLocationResponseModel recordLocationInternal(
            String bookingUniqueId,
            TrackingLocationRequestModel request,
            Authentication authentication,
            boolean lenientRateLimit) {
        if (request == null || request.getLatitude() == null || request.getLongitude() == null
                || request.getRecordedAt() == null || request.getRecordedAt().isBlank()) {
            throw new IllegalArgumentException("Latitude, longitude, and recordedAt are required");
        }
        if (!Double.isFinite(request.getLatitude()) || !Double.isFinite(request.getLongitude())
                || request.getLatitude() < -90.0 || request.getLatitude() > 90.0
                || request.getLongitude() < -180.0 || request.getLongitude() > 180.0) {
            throw new IllegalArgumentException("Coordinates are outside valid latitude/longitude bounds");
        }

        ServiceBookingEntity booking = getBooking(bookingUniqueId);
        ProviderEntity provider = requireAssignedProvider(booking, authentication);
        validateTravelState(booking);

        Instant nowInstant = Instant.now();
        LocalDateTime nowLocal = LocalDateTime.ofInstant(nowInstant, ZoneId.systemDefault());
        Instant recordedInstant = parseTimestampToInstant(request.getRecordedAt());
        LocalDateTime recordedLocal = LocalDateTime.ofInstant(recordedInstant, ZoneId.systemDefault());

        if (recordedInstant.isAfter(nowInstant.plus(FUTURE_TOLERANCE))
                || Duration.between(recordedInstant, nowInstant).compareTo(MAX_RECORDED_AGE) > 0) {
            if (lenientRateLimit) {
                recordedInstant = nowInstant;
                recordedLocal = nowLocal;
            } else {
                throw new IllegalArgumentException("Location timestamp is outside the accepted window");
            }
        }

        LiveTrackingState state = liveStates.computeIfAbsent(bookingUniqueId, ignored -> new LiveTrackingState());
        state.sessionActive = true;

        // Deduplicate & throttle rapid GPS bursts gracefully without terminating WebSocket
        if (state.lastAcceptedInstant != null) {
            long sinceLastMs = Duration.between(state.lastAcceptedInstant, nowInstant).toMillis();
            if (!recordedInstant.isAfter(state.lastAcceptedInstant) && lenientRateLimit && sinceLastMs < 2500) {
                return enrichWithFreshStaleness(state.latest, booking.getStatus(), true, nowInstant);
            }
            if (sinceLastMs < MIN_WS_INTERVAL.toMillis()) {
                if (lenientRateLimit && state.latest != null) {
                    return enrichWithFreshStaleness(state.latest, booking.getStatus(), true, nowInstant);
                }
                throw new IllegalArgumentException("Location updates are arriving too frequently");
            }
        }

        // Auto-promote PROVIDER_EN_ROUTE -> PROVIDER_NEARBY once live telemetry reaches threshold
        Double distanceRemainingKm = computeRemainingRoadDistanceKm(
                request.getLatitude(),
                request.getLongitude(),
                booking.getBookingAddress());
        if (booking.getStatus() == BookingStatus.PROVIDER_EN_ROUTE
                && distanceRemainingKm != null
                && distanceRemainingKm <= NEARBY_THRESHOLD_KM) {
            booking.setStatus(BookingStatus.PROVIDER_NEARBY);
            booking = bookingRepository.save(booking);
        }

        Long etaSeconds = estimateEtaSeconds(distanceRemainingKm, request.getSpeed());

        // Persist meaningful movement / milestone points to DB (avoids saturating TiDB)
        boolean shouldPersist = shouldPersistPoint(state, request.getLatitude(), request.getLongitude(), nowInstant);
        if (shouldPersist) {
            BookingTrackingPointEntity point = new BookingTrackingPointEntity();
            point.setBooking(booking);
            point.setProvider(provider);
            point.setLatitude(request.getLatitude());
            point.setLongitude(request.getLongitude());
            point.setHeading(request.getHeading());
            point.setSpeed(request.getSpeed());
            point.setRecordedAt(recordedLocal);
            point.setReceivedAt(nowLocal);
            trackingPointRepository.save(point);

            state.lastPersistedInstant = nowInstant;
            state.lastPersistedLat = request.getLatitude();
            state.lastPersistedLng = request.getLongitude();
        }

        state.lastAcceptedInstant = recordedInstant.isAfter(nowInstant) ? nowInstant : recordedInstant;

        TrackingLocationResponseModel response = TrackingLocationResponseModel.builder()
                .eventType("LOCATION_UPDATE")
                .bookingUniqueId(bookingUniqueId)
                .providerUniqueId(provider.getUniqueId())
                .bookingStatus(booking.getStatus())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .heading(request.getHeading())
                .speed(request.getSpeed())
                .accuracy(request.getAccuracy())
                .distanceRemainingKm(distanceRemainingKm)
                .etaSeconds(etaSeconds)
                .sessionActive(true)
                .recordedAt(recordedLocal)
                .receivedAt(nowLocal)
                .recordedAtEpochMs(recordedInstant.toEpochMilli())
                .receivedAtEpochMs(nowInstant.toEpochMilli())
                .stale(false)
                .build();

        state.latest = response;
        writeToRedis(bookingUniqueId, response);
        publishTrackingEvent(bookingUniqueId, response);
        return response;
    }

    @Transactional
    public TrackingLocationResponseModel initializeSessionForBooking(
            ServiceBookingEntity booking,
            boolean activeSession,
            String eventType) {
        if (booking == null || booking.getUniqueId() == null) {
            return null;
        }
        String bookingUniqueId = booking.getUniqueId();
        LiveTrackingState state = liveStates.computeIfAbsent(bookingUniqueId, ignored -> new LiveTrackingState());
        state.sessionActive = activeSession;

        Instant now = Instant.now();
        LocalDateTime nowLocal = LocalDateTime.ofInstant(now, ZoneId.systemDefault());

        TrackingLocationResponseModel current = state.latest != null ? state.latest : readFromRedis(bookingUniqueId);
        if (current == null) {
            current = trackingPointRepository
                    .findFirstByBooking_UniqueIdOrderByRecordedAtDesc(bookingUniqueId)
                    .map(point -> toResponseFromEntity(point, booking, true, now))
                    .orElse(null);
        }

        Double lat = current != null ? current.getLatitude() : null;
        Double lng = current != null ? current.getLongitude() : null;
        boolean fromSeed = false;

        if ((lat == null || lng == null) && booking.getProvider() != null) {
            Optional<ProviderAddressEntity> addr = findProviderOriginAddress(booking.getProvider());
            if (addr.isPresent() && addr.get().getLatitude() != null && addr.get().getLongitude() != null) {
                lat = addr.get().getLatitude();
                lng = addr.get().getLongitude();
                fromSeed = true;
            }
        }

        Double distanceRemainingKm = computeRemainingRoadDistanceKm(lat, lng, booking.getBookingAddress());
        Long etaSeconds = estimateEtaSeconds(distanceRemainingKm, current != null ? current.getSpeed() : null);

        TrackingLocationResponseModel event = TrackingLocationResponseModel.builder()
                .eventType(eventType)
                .bookingUniqueId(bookingUniqueId)
                .providerUniqueId(booking.getProvider() != null ? booking.getProvider().getUniqueId() : null)
                .bookingStatus(booking.getStatus())
                .latitude(lat)
                .longitude(lng)
                .heading(current != null ? current.getHeading() : null)
                .speed(current != null ? current.getSpeed() : null)
                .accuracy(current != null ? current.getAccuracy() : null)
                .distanceRemainingKm(distanceRemainingKm)
                .etaSeconds(etaSeconds)
                .sessionActive(activeSession)
                .recordedAt(current != null && current.getRecordedAt() != null ? current.getRecordedAt() : nowLocal)
                .receivedAt(nowLocal)
                .recordedAtEpochMs(current != null && current.getRecordedAtEpochMs() != null
                        ? current.getRecordedAtEpochMs()
                        : now.toEpochMilli())
                .receivedAtEpochMs(now.toEpochMilli())
                .stale(fromSeed || (current != null && current.isStale()))
                .build();

        if (lat != null && lng != null) {
            state.latest = event;
            writeToRedis(bookingUniqueId, event);
        }
        publishTrackingEvent(bookingUniqueId, event);
        return event;
    }

    @Transactional
    public TrackingLocationResponseModel startTrackingSession(
            String bookingUniqueId,
            Authentication authentication) {
        ServiceBookingEntity booking = getBooking(bookingUniqueId);
        requireAssignedProvider(booking, authentication);
        if (booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.PROVIDER_ACCEPTED) {
            booking.setStatus(BookingStatus.PROVIDER_EN_ROUTE);
            booking = bookingRepository.save(booking);
        } else {
            validateTravelState(booking);
        }
        return initializeSessionForBooking(booking, true, "SESSION_STARTED");
    }

    @Transactional
    public TrackingLocationResponseModel stopTrackingSession(
            String bookingUniqueId,
            Authentication authentication) {
        ServiceBookingEntity booking = getBooking(bookingUniqueId);
        requireBookingAccess(booking, authentication);
        return stopTrackingSessionInternal(booking, "SESSION_STOPPED");
    }

    public TrackingLocationResponseModel stopTrackingSessionInternal(
            ServiceBookingEntity booking,
            String eventType) {
        if (booking == null || booking.getUniqueId() == null) {
            return null;
        }
        String bookingUniqueId = booking.getUniqueId();
        LiveTrackingState state = liveStates.computeIfAbsent(bookingUniqueId, ignored -> new LiveTrackingState());
        state.sessionActive = false;
        Instant now = Instant.now();
        LocalDateTime nowLocal = LocalDateTime.ofInstant(now, ZoneId.systemDefault());

        TrackingLocationResponseModel prev = state.latest;
        TrackingLocationResponseModel event = TrackingLocationResponseModel.builder()
                .eventType(eventType)
                .bookingUniqueId(bookingUniqueId)
                .providerUniqueId(booking.getProvider() != null ? booking.getProvider().getUniqueId() : null)
                .bookingStatus(booking.getStatus())
                .latitude(prev != null ? prev.getLatitude() : null)
                .longitude(prev != null ? prev.getLongitude() : null)
                .heading(prev != null ? prev.getHeading() : null)
                .speed(prev != null ? prev.getSpeed() : null)
                .distanceRemainingKm(prev != null ? prev.getDistanceRemainingKm() : null)
                .etaSeconds(0L)
                .sessionActive(false)
                .recordedAt(prev != null ? prev.getRecordedAt() : nowLocal)
                .receivedAt(nowLocal)
                .recordedAtEpochMs(prev != null && prev.getRecordedAtEpochMs() != null
                        ? prev.getRecordedAtEpochMs()
                        : now.toEpochMilli())
                .receivedAtEpochMs(now.toEpochMilli())
                .stale(true)
                .build();

        state.latest = event;
        writeToRedis(bookingUniqueId, event);
        publishTrackingEvent(bookingUniqueId, event);
        return event;
    }

    @Transactional
    public TrackingLocationResponseModel getLatestLocation(
            String bookingUniqueId,
            Authentication authentication) {
        ServiceBookingEntity booking = getBooking(bookingUniqueId);
        requireBookingAccess(booking, authentication);

        Instant now = Instant.now();
        LiveTrackingState state = liveStates.get(bookingUniqueId);
        TrackingLocationResponseModel snapshot = state != null ? state.latest : null;
        boolean sessionActive = state != null ? state.sessionActive : isTravelStatus(booking.getStatus());

        if (snapshot == null) {
            snapshot = readFromRedis(bookingUniqueId);
        }
        if (snapshot == null) {
            snapshot = trackingPointRepository
                    .findFirstByBooking_UniqueIdOrderByRecordedAtDesc(bookingUniqueId)
                    .map(point -> toResponseFromEntity(point, booking, sessionActive, now))
                    .orElse(null);
        }
        if (snapshot == null) {
            return null;
        }
        return enrichWithFreshStaleness(snapshot, booking.getStatus(), sessionActive, now);
    }

    @Transactional
    public List<TrackingLocationResponseModel> getTrackingHistory(
            String bookingUniqueId,
            Authentication authentication) {
        ServiceBookingEntity booking = getBooking(bookingUniqueId);
        requireBookingAccess(booking, authentication);
        Instant now = Instant.now();
        boolean sessionActive = isSessionActive(bookingUniqueId, booking.getStatus());
        return trackingPointRepository
                .findByBooking_UniqueIdOrderByRecordedAtDesc(bookingUniqueId)
                .stream()
                .limit(100)
                .map(point -> toResponseFromEntity(point, booking, sessionActive, now))
                .toList();
    }

    public boolean isSessionActive(String bookingUniqueId, BookingStatus status) {
        LiveTrackingState state = liveStates.get(bookingUniqueId);
        if (state != null) {
            return state.sessionActive && isTravelStatus(status);
        }
        return isTravelStatus(status);
    }

    private boolean isTravelStatus(BookingStatus status) {
        return status == BookingStatus.PROVIDER_EN_ROUTE || status == BookingStatus.PROVIDER_NEARBY;
    }

    private void publishTrackingEvent(String bookingUniqueId, TrackingLocationResponseModel payload) {
        messagingTemplate.convertAndSend("/topic/bookings/" + bookingUniqueId + "/tracking", payload);
        messagingTemplate.convertAndSend("/topic/tracking/" + bookingUniqueId, payload);
    }

    private boolean shouldPersistPoint(LiveTrackingState state, double lat, double lng, Instant now) {
        if (state.lastPersistedInstant == null || state.lastPersistedLat == null || state.lastPersistedLng == null) {
            return true;
        }
        if (Duration.between(state.lastPersistedInstant, now).compareTo(DB_PERSIST_INTERVAL) >= 0) {
            return true;
        }
        return haversineMeters(state.lastPersistedLat, state.lastPersistedLng, lat, lng) >= MIN_DB_MOVE_METERS;
    }

    private Instant parseTimestampToInstant(String raw) {
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(trimmed).atZone(ZoneId.systemDefault()).toInstant();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid recordedAt ISO timestamp format");
        }
    }

    private TrackingLocationResponseModel toResponseFromEntity(
            BookingTrackingPointEntity point,
            ServiceBookingEntity booking,
            boolean sessionActive,
            Instant now) {
        Instant recordedInstant = point.getRecordedAt().atZone(ZoneId.systemDefault()).toInstant();
        Instant receivedInstant = point.getReceivedAt().atZone(ZoneId.systemDefault()).toInstant();
        boolean stale = Duration.between(receivedInstant, now).compareTo(STALE_AFTER) > 0;
        Double distanceRemainingKm = computeRemainingRoadDistanceKm(
                point.getLatitude(),
                point.getLongitude(),
                booking.getBookingAddress());
        Long etaSeconds = estimateEtaSeconds(distanceRemainingKm, point.getSpeed());

        return TrackingLocationResponseModel.builder()
                .eventType("LOCATION_UPDATE")
                .bookingUniqueId(booking.getUniqueId())
                .providerUniqueId(point.getProvider().getUniqueId())
                .bookingStatus(booking.getStatus())
                .latitude(point.getLatitude())
                .longitude(point.getLongitude())
                .heading(point.getHeading())
                .speed(point.getSpeed())
                .distanceRemainingKm(distanceRemainingKm)
                .etaSeconds(etaSeconds)
                .sessionActive(sessionActive)
                .recordedAt(point.getRecordedAt())
                .receivedAt(point.getReceivedAt())
                .recordedAtEpochMs(recordedInstant.toEpochMilli())
                .receivedAtEpochMs(receivedInstant.toEpochMilli())
                .stale(stale)
                .build();
    }

    private TrackingLocationResponseModel enrichWithFreshStaleness(
            TrackingLocationResponseModel model,
            BookingStatus currentStatus,
            boolean sessionActive,
            Instant now) {
        if (model == null) return null;
        long receivedEpoch = model.getReceivedAtEpochMs() != null
                ? model.getReceivedAtEpochMs()
                : model.getReceivedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        boolean stale = (now.toEpochMilli() - receivedEpoch) > STALE_AFTER.toMillis();

        return TrackingLocationResponseModel.builder()
                .eventType(model.getEventType())
                .bookingUniqueId(model.getBookingUniqueId())
                .providerUniqueId(model.getProviderUniqueId())
                .bookingStatus(currentStatus != null ? currentStatus : model.getBookingStatus())
                .latitude(model.getLatitude())
                .longitude(model.getLongitude())
                .heading(model.getHeading())
                .speed(model.getSpeed())
                .accuracy(model.getAccuracy())
                .distanceRemainingKm(model.getDistanceRemainingKm())
                .etaSeconds(model.getEtaSeconds())
                .sessionActive(sessionActive)
                .recordedAt(model.getRecordedAt())
                .receivedAt(model.getReceivedAt())
                .recordedAtEpochMs(model.getRecordedAtEpochMs())
                .receivedAtEpochMs(receivedEpoch)
                .stale(stale)
                .build();
    }

    private Optional<ProviderAddressEntity> findProviderOriginAddress(ProviderEntity provider) {
        if (provider == null || provider.getUniqueId() == null) return Optional.empty();
        return providerAddressRepository.findByProvider_UniqueIdAndPrimary(provider.getUniqueId(), true)
                .or(() -> {
                    List<ProviderAddressEntity> all = providerAddressRepository
                            .findAllAddressesByProviderIds(List.of(provider.getUniqueId()));
                    return (all == null || all.isEmpty()) ? Optional.empty() : Optional.of(all.get(0));
                });
    }

    private Double computeRemainingRoadDistanceKm(Double lat, Double lng, BookingAddressEntity target) {
        if (lat == null || lng == null || target == null
                || target.getLatitude() == null || target.getLongitude() == null) {
            return null;
        }
        double directKm = haversineMeters(lat, lng, target.getLatitude(), target.getLongitude()) / 1000.0;
        return Math.round(directKm * ROAD_DISTANCE_FACTOR * 100.0) / 100.0;
    }

    private Long estimateEtaSeconds(Double roadDistanceKm, Double speedMetersPerSec) {
        if (roadDistanceKm == null) return null;
        if (roadDistanceKm <= 0.05) return 30L;
        double speedKmh = (speedMetersPerSec != null && speedMetersPerSec >= 2.0)
                ? Math.min(60.0, speedMetersPerSec * 3.6)
                : AVERAGE_CITY_SPEED_KMH;
        return Math.max(30L, Math.round((roadDistanceKm / speedKmh) * 3600.0));
    }

    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private void writeToRedis(String bookingUniqueId, TrackingLocationResponseModel value) {
        if (!redisEnabled) return;
        try {
            RedisTemplate<String, Object> template = redisTemplateProvider.getIfAvailable();
            if (template != null) {
                template.opsForValue().set(
                        REDIS_TRACKING_PREFIX + bookingUniqueId,
                        value,
                        Duration.ofMinutes(30));
            }
        } catch (Exception ignored) {
            // Redis caching must never block real-time tracking
        }
    }

    private TrackingLocationResponseModel readFromRedis(String bookingUniqueId) {
        if (!redisEnabled) return null;
        try {
            RedisTemplate<String, Object> template = redisTemplateProvider.getIfAvailable();
            if (template != null) {
                Object raw = template.opsForValue().get(REDIS_TRACKING_PREFIX + bookingUniqueId);
                if (raw instanceof TrackingLocationResponseModel model) {
                    return model;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private ProviderEntity requireAssignedProvider(
            ServiceBookingEntity booking,
            Authentication authentication) {
        if (booking.getProvider() == null) {
            throw new IllegalStateException("Booking has no assigned provider");
        }
        String email = requireEmail(authentication);
        ProviderEntity provider = providerAuthRepository.findByEmail(email)
                .map(auth -> auth.getProvider())
                .orElseThrow(() -> new SecurityException("Authenticated user is not a provider"));
        if (!provider.getId().equals(booking.getProvider().getId())) {
            throw new SecurityException("Provider is not assigned to this booking");
        }
        return provider;
    }

    private void requireBookingAccess(ServiceBookingEntity booking, Authentication authentication) {
        if (hasRole(authentication, "ROLE_ADMIN")) {
            return;
        }
        String email = requireEmail(authentication);
        boolean customerAccess = customerAuthRepository.findByEmail(email)
                .map(auth -> sameId(auth.getCustomer(), booking.getCustomer()))
                .orElse(false);
        boolean providerAccess = providerAuthRepository.findByEmail(email)
                .map(auth -> booking.getProvider() != null
                        && sameId(auth.getProvider(), booking.getProvider()))
                .orElse(false);
        if (!customerAccess && !providerAccess) {
            throw new SecurityException("User is not authorized for this booking");
        }
    }

    private void validateTravelState(ServiceBookingEntity booking) {
        if (!isTravelStatus(booking.getStatus())) {
            throw new IllegalStateException("Location updates require an en-route or nearby booking");
        }
    }

    private ServiceBookingEntity getBooking(String bookingUniqueId) {
        return bookingRepository.findByUniqueId(bookingUniqueId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
    }

    private String requireEmail(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getName() == null || authentication.getName().isBlank()) {
            throw new SecurityException("Authentication is required");
        }
        return authentication.getName();
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private boolean sameId(Object first, Object second) {
        if (first instanceof CustomerEntity firstCustomer && second instanceof CustomerEntity secondCustomer) {
            return firstCustomer.getId().equals(secondCustomer.getId());
        }
        if (first instanceof ProviderEntity firstProvider && second instanceof ProviderEntity secondProvider) {
            return firstProvider.getId().equals(secondProvider.getId());
        }
        return false;
    }
}
