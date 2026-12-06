package com.example.Quick_fix;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.AbstractMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.util.MimeTypeUtils;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.example.Quick_fix.Entity.CustomerAuthEntity;
import com.example.Quick_fix.Entity.CustomerEntity;
import com.example.Quick_fix.Entity.ProviderAddressEntity;
import com.example.Quick_fix.Entity.ProviderAuthEntity;
import com.example.Quick_fix.Entity.ProviderEntity;
import com.example.Quick_fix.Entity.ServiceEntity;
import com.example.Quick_fix.Enums.CustomerStatus;
import com.example.Quick_fix.config.JwtTokenProvider;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.CustomerRepository;
import com.example.Quick_fix.repository.ProviderAddressRepository;
import com.example.Quick_fix.repository.ProviderAuthRepository;
import com.example.Quick_fix.repository.ProviderRepository;
import com.example.Quick_fix.repository.ServiceRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveTrackingWebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired private CustomerRepository customerRepository;
    @Autowired private CustomerAuthRepository customerAuthRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private ProviderAuthRepository providerAuthRepository;
    @Autowired private ProviderAddressRepository providerAddressRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private ObjectMapper objectMapper;

    @BeforeEach
    void init() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    private String uid(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String sixCharUid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private CustomerEntity createCustomer(String email, String phone) {
        CustomerEntity customer = new CustomerEntity();
        customer.setUniqueId(uid("CUS-"));
        customer.setFirstName("Track");
        customer.setLastName("Customer");
        customer.setPhoneNumber(phone);
        customer.setStatus(CustomerStatus.ACTIVE);
        customer = customerRepository.save(customer);

        CustomerAuthEntity auth = new CustomerAuthEntity();
        auth.setCustomer(customer);
        auth.setEmail(email);
        auth.setPassword(passwordEncoder.encode("Pass@1234"));
        auth.setEmailVerified(true);
        customerAuthRepository.save(auth);
        return customer;
    }

    private ProviderEntity createProvider(String email, String phone, double lat, double lng) {
        ProviderEntity provider = new ProviderEntity();
        provider.setUniqueId(uid("PRO-"));
        provider.setName("Track Provider");
        provider.setEmail(email);
        provider.setPhoneNumber(phone);
        provider.setAvailabilityStatus("AVAILABLE_NOW");
        provider = providerRepository.save(provider);

        ProviderAuthEntity auth = new ProviderAuthEntity();
        auth.setProvider(provider);
        auth.setEmail(email);
        auth.setPassword(passwordEncoder.encode("Pass@1234"));
        providerAuthRepository.save(auth);

        ProviderAddressEntity addr = new ProviderAddressEntity();
        addr.setProvider(provider);
        addr.setAddressType("HOME");
        addr.setAddressLine1("MG Road");
        addr.setCity("Bengaluru");
        addr.setState("KA");
        addr.setCountry("India");
        addr.setPostalCode("560001");
        addr.setPrimary(true);
        addr.setLatitude(lat);
        addr.setLongitude(lng);
        addr.setUniqueId(uid("PADR-"));
        providerAddressRepository.save(addr);
        return provider;
    }

    private ServiceEntity createService() {
        ServiceEntity service = new ServiceEntity();
        service.setUniqueId(uid("SRV-"));
        service.setServiceType("PLUMBING_" + sixCharUid());
        service.setDescription("Live tracking test service");
        service.setServiceCharge(499.0);
        service.setPricingModel("FIXED");
        service.setActive(true);
        return serviceRepository.save(service);
    }

    private String customerToken(CustomerEntity customer, String email) {
        return jwtTokenProvider.generateToken(email, "CUSTOMER", customer.getUniqueId(), customer.getUniqueId());
    }

    private String providerToken(ProviderEntity provider, String email) {
        return jwtTokenProvider.generateToken(email, "PROVIDER", provider.getUniqueId(), String.valueOf(provider.getId()));
    }

    private HttpResponse<String> httpRequest(String method, String path, String token, Object body) throws Exception {
        String jsonBody = body == null ? "" : objectMapper.writeValueAsString(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        switch (method) {
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
            case "GET" -> builder.GET();
            default -> throw new IllegalArgumentException("Unsupported method: " + method);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new AbstractMessageConverter(MimeTypeUtils.APPLICATION_JSON, MimeTypeUtils.TEXT_PLAIN) {
            @Override
            protected boolean supports(Class<?> clazz) {
                return String.class.equals(clazz);
            }

            @Override
            protected Object convertFromInternal(Message<?> message, Class<?> targetClass, Object conversionHint) {
                Object payload = message.getPayload();
                if (payload instanceof byte[] bytes) {
                    return new String(bytes, StandardCharsets.UTF_8);
                }
                return payload != null ? payload.toString() : null;
            }

            @Override
            protected Object convertToInternal(Object payload, MessageHeaders headers, Object conversionHint) {
                return payload != null ? payload.toString().getBytes(StandardCharsets.UTF_8) : new byte[0];
            }
        });
        return client;
    }

    private StompSession connectStomp(WebSocketStompClient client, String token) throws Exception {
        StompHeaders headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client.connectAsync(
                        "ws://localhost:" + port + "/ws",
                        new WebSocketHttpHeaders(),
                        headers,
                        new StompSessionHandlerAdapter() {
                            @Override
                            public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                                System.err.println(">>> WS CLIENT STOMP ERROR [" + command + "]: " + exception.getMessage());
                            }

                            @Override
                            public void handleTransportError(StompSession session, Throwable exception) {
                                System.err.println(">>> WS CLIENT TRANSPORT ERROR: " + exception.getMessage());
                            }
                        })
                .get(5, TimeUnit.SECONDS);
    }

    private BlockingQueue<JsonNode> subscribeJson(StompSession session, String destination) {
        BlockingQueue<JsonNode> queue = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public java.lang.reflect.Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                try {
                    queue.offer(objectMapper.readTree(String.valueOf(payload)));
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }
        });
        return queue;
    }

    private String createConfirmedBooking(
            CustomerEntity customer,
            String custToken,
            ProviderEntity provider,
            String provToken,
            ServiceEntity service,
            double destLat,
            double destLng) throws Exception {
        HttpResponse<String> createRes = httpRequest(
                "POST",
                "/api/bookings?customerUniqueId=" + customer.getUniqueId(),
                custToken,
                Map.of(
                        "serviceUniqueId", service.getUniqueId(),
                        "providerUniqueId", provider.getUniqueId(),
                        "recipientName", "Ajay",
                        "recipientPhone", "9999988888",
                        "bookingDate", LocalDate.now().plusDays(1).toString(),
                        "bookingTime", "10:30:00",
                        "address", Map.of(
                                "addressLine1", "Indiranagar 100ft Rd",
                                "city", "Bengaluru",
                                "state", "KA",
                                "country", "India",
                                "postalCode", "560038",
                                "latitude", destLat,
                                "longitude", destLng)));
        assertEquals(200, createRes.statusCode(), "Create booking failed: " + createRes.body());
        String bookingUid = objectMapper.readTree(createRes.body()).get("uniqueId").asText();

        HttpResponse<String> acceptRes = httpRequest(
                "PUT",
                "/api/bookings/" + bookingUid + "/accept?providerUniqueId=" + provider.getUniqueId(),
                provToken,
                null);
        assertEquals(200, acceptRes.statusCode(), "Accept booking failed: " + acceptRes.body());
        assertEquals("CONFIRMED", objectMapper.readTree(acceptRes.body()).get("status").asText());
        return bookingUid;
    }

    @Test
    void fullTwoSessionRealTimeTrackingLifecycleAndHttpFallback() throws Exception {
        String custEmail = "track-cust-" + sixCharUid() + "@test.com";
        String provEmail = "track-prov-" + sixCharUid() + "@test.com";
        CustomerEntity customer = createCustomer(custEmail, "91" + System.nanoTime() % 100000000L);
        ProviderEntity provider = createProvider(provEmail, "92" + System.nanoTime() % 100000000L, 12.9716, 77.5946);
        ServiceEntity service = createService();

        String custToken = customerToken(customer, custEmail);
        String provToken = providerToken(provider, provEmail);

        // Customer destination in Indiranagar (~5 km away from MG Road)
        double destLat = 12.9784;
        double destLng = 77.6408;
        String bookingUid = createConfirmedBooking(customer, custToken, provider, provToken, service, destLat, destLng);

        WebSocketStompClient wsClient = createStompClient();
        StompSession customerSession = connectStomp(wsClient, custToken);
        BlockingQueue<JsonNode> bookingTopicEvents = subscribeJson(customerSession, "/topic/bookings/" + bookingUid + "/tracking");
        BlockingQueue<JsonNode> unifiedTopicEvents = subscribeJson(customerSession, "/topic/tracking/" + bookingUid);

        // Small pause to ensure broker registration completes before publish
        Thread.sleep(200);

        // 1. Provider marks En Route -> Customer subscribed BEFORE travel immediately receives event
        HttpResponse<String> enRouteRes = httpRequest(
                "PUT",
                "/api/bookings/" + bookingUid + "/en-route?providerUniqueId=" + provider.getUniqueId(),
                provToken,
                null);
        assertEquals(200, enRouteRes.statusCode(), "En-route failed: " + enRouteRes.body());

        JsonNode startedEvent = bookingTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(startedEvent, "Customer did not receive WebSocket event when provider started travel");
        assertEquals("PROVIDER_EN_ROUTE", startedEvent.get("bookingStatus").asText());
        assertTrue(startedEvent.get("sessionActive").asBoolean());

        JsonNode unifiedStartedEvent = unifiedTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(unifiedStartedEvent, "Customer did not receive event on unified /topic/tracking/{id}");

        // 2. Provider connects WebSocket and publishes live GPS coordinates with UTC Z ISO timestamp
        StompSession providerSession = connectStomp(wsClient, provToken);
        String wsPayload1 = objectMapper.writeValueAsString(Map.of(
                "bookingUniqueId", bookingUid,
                "latitude", 12.9740,
                "longitude", 77.6150,
                "heading", 72.5,
                "speed", 9.5,
                "accuracy", 11.2,
                "recordedAt", Instant.now().toString()));
        providerSession.send("/app/tracking/location/update", wsPayload1);

        JsonNode moveEvent = bookingTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(moveEvent, "Customer did not receive live GPS movement event");
        assertEquals(12.9740, moveEvent.get("latitude").asDouble(), 0.0001);
        assertEquals(77.6150, moveEvent.get("longitude").asDouble(), 0.0001);
        assertEquals(11.2, moveEvent.get("accuracy").asDouble(), 0.01);
        assertTrue(moveEvent.get("distanceRemainingKm").asDouble() > 1.0);
        assertTrue(moveEvent.get("etaSeconds").asLong() > 0);
        assertTrue(moveEvent.get("recordedAtEpochMs").asLong() > 0);
        assertTrue(moveEvent.get("receivedAtEpochMs").asLong() > 0);

        // 3. Burst update within <1s is absorbed gracefully WITHOUT killing the provider WebSocket
        providerSession.send("/app/tracking/location/update", objectMapper.writeValueAsString(Map.of(
                "bookingUniqueId", bookingUid,
                "latitude", 12.9741,
                "longitude", 77.6151,
                "recordedAt", Instant.now().toString())));
        Thread.sleep(300);
        assertTrue(providerSession.isConnected(), "Provider WS session should stay connected on burst message");

        // 4. Provider nears destination (<= 0.35 km) -> auto-transition to PROVIDER_NEARBY
        Thread.sleep(1100);
        providerSession.send("/app/tracking/location/update", objectMapper.writeValueAsString(Map.of(
                "bookingUniqueId", bookingUid,
                "latitude", 12.9781,
                "longitude", 77.6402,
                "heading", 88.0,
                "speed", 5.0,
                "accuracy", 8.0,
                "recordedAt", Instant.now().toString())));

        JsonNode nearbyEvent = bookingTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(nearbyEvent, "Customer did not receive PROVIDER_NEARBY transition event");
        assertEquals("PROVIDER_NEARBY", nearbyEvent.get("bookingStatus").asText());
        assertTrue(nearbyEvent.get("distanceRemainingKm").asDouble() <= 0.35);

        // 5. HTTP REST fallback (when WebSocket is temporarily offline) also broadcasts & persists
        Thread.sleep(1100);
        HttpResponse<String> httpFallbackRes = httpRequest(
                "POST",
                "/api/bookings/" + bookingUid + "/tracking/location",
                provToken,
                Map.of(
                        "latitude", 12.9783,
                        "longitude", 77.6406,
                        "heading", 90.0,
                        "speed", 3.2,
                        "accuracy", 6.5,
                        "recordedAt", Instant.now().toString()));
        assertEquals(200, httpFallbackRes.statusCode(), "HTTP fallback failed: " + httpFallbackRes.body());

        JsonNode fallbackBroadcast = bookingTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(fallbackBroadcast, "HTTP fallback coordinate was not broadcast to subscriber");
        assertEquals(12.9783, fallbackBroadcast.get("latitude").asDouble(), 0.0001);

        // 6. Customer reconnect REST recovery (/latest & /history)
        HttpResponse<String> latestRes = httpRequest("GET", "/api/bookings/" + bookingUid + "/tracking/latest", custToken, null);
        assertEquals(200, latestRes.statusCode());
        assertEquals(12.9783, objectMapper.readTree(latestRes.body()).get("latitude").asDouble(), 0.0001);

        HttpResponse<String> historyRes = httpRequest("GET", "/api/bookings/" + bookingUid + "/tracking/history", custToken, null);
        assertEquals(200, historyRes.statusCode());
        assertTrue(objectMapper.readTree(historyRes.body()).size() >= 1);

        // 7. Provider arrives -> stops travel tracking session cleanly
        HttpResponse<String> arrivedRes = httpRequest(
                "PUT",
                "/api/bookings/" + bookingUid + "/arrived?providerUniqueId=" + provider.getUniqueId(),
                provToken,
                null);
        assertEquals(200, arrivedRes.statusCode(), "Mark arrived failed: " + arrivedRes.body());
        assertEquals("PROVIDER_ARRIVED", objectMapper.readTree(arrivedRes.body()).get("status").asText());
        assertFalse(objectMapper.readTree(arrivedRes.body()).get("trackingActive").asBoolean());

        JsonNode stoppedEvent = bookingTopicEvents.poll(5, TimeUnit.SECONDS);
        assertNotNull(stoppedEvent, "Customer did not receive stopped tracking event on arrival");
        assertEquals("PROVIDER_ARRIVED", stoppedEvent.get("bookingStatus").asText());
        assertFalse(stoppedEvent.get("sessionActive").asBoolean());

        // 8. Post-arrival location push via REST is rejected (no longer en route)
        HttpResponse<String> postArrivalRes = httpRequest(
                "POST",
                "/api/bookings/" + bookingUid + "/tracking/location",
                provToken,
                Map.of(
                        "latitude", 12.9783,
                        "longitude", 77.6407,
                        "recordedAt", Instant.now().toString()));
        assertTrue(postArrivalRes.statusCode() >= 400 && postArrivalRes.statusCode() < 500,
                "Expected 4xx when sending location after arrival, got: " + postArrivalRes.statusCode());

        customerSession.disconnect();
        providerSession.disconnect();
    }

    @Test
    void securityAndMultiBookingIsolationAreStrictlyEnforced() throws Exception {
        String cust1Email = "iso-c1-" + sixCharUid() + "@test.com";
        String cust2Email = "iso-c2-" + sixCharUid() + "@test.com";
        String prov1Email = "iso-p1-" + sixCharUid() + "@test.com";
        String prov2Email = "iso-p2-" + sixCharUid() + "@test.com";

        CustomerEntity cust1 = createCustomer(cust1Email, "93" + System.nanoTime() % 100000000L);
        CustomerEntity cust2 = createCustomer(cust2Email, "94" + System.nanoTime() % 100000000L);
        ProviderEntity prov1 = createProvider(prov1Email, "95" + System.nanoTime() % 100000000L, 12.9716, 77.5946);
        ProviderEntity prov2 = createProvider(prov2Email, "96" + System.nanoTime() % 100000000L, 13.0827, 80.2707);
        ServiceEntity service = createService();

        String cust1Token = customerToken(cust1, cust1Email);
        String cust2Token = customerToken(cust2, cust2Email);
        String prov1Token = providerToken(prov1, prov1Email);
        String prov2Token = providerToken(prov2, prov2Email);

        String booking1 = createConfirmedBooking(cust1, cust1Token, prov1, prov1Token, service, 12.9784, 77.6408);
        String booking2 = createConfirmedBooking(cust2, cust2Token, prov2, prov2Token, service, 13.0900, 80.2800);

        assertEquals(200, httpRequest("PUT", "/api/bookings/" + booking1 + "/en-route?providerUniqueId=" + prov1.getUniqueId(), prov1Token, null).statusCode());
        assertEquals(200, httpRequest("PUT", "/api/bookings/" + booking2 + "/en-route?providerUniqueId=" + prov2.getUniqueId(), prov2Token, null).statusCode());

        WebSocketStompClient wsClient = createStompClient();

        // A. Unauthenticated WebSocket CONNECT must fail
        assertThrows(Exception.class, () -> connectStomp(wsClient, null),
                "Unauthenticated STOMP CONNECT must be rejected");

        // B. Customer 2 calling REST tracking for Booking 1 must fail (403)
        HttpResponse<String> crossCustRest = httpRequest("GET", "/api/bookings/" + booking1 + "/tracking/latest", cust2Token, null);
        assertEquals(403, crossCustRest.statusCode());

        // C. Provider 2 pushing location to Booking 1 via REST must fail (403)
        HttpResponse<String> crossProvRest = httpRequest(
                "POST",
                "/api/bookings/" + booking1 + "/tracking/location",
                prov2Token,
                Map.of("latitude", 12.97, "longitude", 77.60, "recordedAt", Instant.now().toString()));
        assertEquals(403, crossProvRest.statusCode());

        // D. Customer 2 subscribing to Booking 1 over WebSocket triggers ERROR / gets no Booking 1 events
        BlockingQueue<String> errorQueue = new LinkedBlockingQueue<>();
        StompSession unauthorizedCustSession = wsClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(),
                buildAuthHeaders(cust2Token),
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                        errorQueue.offer(exception.getMessage() == null ? "ERROR" : exception.getMessage());
                    }

                    @Override
                    public void handleTransportError(StompSession session, Throwable exception) {
                        errorQueue.offer(exception.getMessage() == null ? "TRANSPORT_ERROR" : exception.getMessage());
                    }
                }).get(5, TimeUnit.SECONDS);
        BlockingQueue<JsonNode> stolenEvents = subscribeJson(unauthorizedCustSession, "/topic/bookings/" + booking1 + "/tracking");
        Thread.sleep(300);

        // E. Simultaneous bookings isolation: Customer 1 <-> Booking 1, Customer 2 <-> Booking 2
        StompSession sCust1 = connectStomp(wsClient, cust1Token);
        StompSession sCust2 = connectStomp(wsClient, cust2Token);
        BlockingQueue<JsonNode> q1 = subscribeJson(sCust1, "/topic/bookings/" + booking1 + "/tracking");
        BlockingQueue<JsonNode> q2 = subscribeJson(sCust2, "/topic/bookings/" + booking2 + "/tracking");
        Thread.sleep(250);

        StompSession sProv1 = connectStomp(wsClient, prov1Token);
        StompSession sProv2 = connectStomp(wsClient, prov2Token);

        sProv1.send("/app/tracking/location/update", objectMapper.writeValueAsString(Map.of(
                "bookingUniqueId", booking1,
                "latitude", 12.9750,
                "longitude", 77.6200,
                "recordedAt", Instant.now().toString())));
        sProv2.send("/app/tracking/location/update", objectMapper.writeValueAsString(Map.of(
                "bookingUniqueId", booking2,
                "latitude", 13.0850,
                "longitude", 80.2750,
                "recordedAt", Instant.now().toString())));

        JsonNode c1Event = q1.poll(5, TimeUnit.SECONDS);
        JsonNode c2Event = q2.poll(5, TimeUnit.SECONDS);
        assertNotNull(c1Event);
        assertNotNull(c2Event);
        assertEquals(booking1, c1Event.get("bookingUniqueId").asText());
        assertEquals(12.9750, c1Event.get("latitude").asDouble(), 0.0001);
        assertEquals(booking2, c2Event.get("bookingUniqueId").asText());
        assertEquals(13.0850, c2Event.get("latitude").asDouble(), 0.0001);

        // Zero cross-leak onto unauthorized subscription or other customer queue
        assertNull(stolenEvents.poll(400, TimeUnit.MILLISECONDS),
                "Unauthorized customer must not receive Booking 1 tracking events");
        assertNull(q1.poll(200, TimeUnit.MILLISECONDS),
                "Customer 1 must not receive Booking 2 updates");
        assertNull(q2.poll(200, TimeUnit.MILLISECONDS),
                "Customer 2 must not receive Booking 1 updates");

        sCust1.disconnect();
        sCust2.disconnect();
        sProv1.disconnect();
        sProv2.disconnect();
    }

    private StompHeaders buildAuthHeaders(String token) {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        return headers;
    }
}
