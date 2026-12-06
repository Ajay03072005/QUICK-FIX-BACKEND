package com.example.Quick_fix;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.example.Quick_fix.Entity.BookingAddressEntity;
import com.example.Quick_fix.Entity.CustomerAddressEntity;
import com.example.Quick_fix.Entity.CustomerAuthEntity;
import com.example.Quick_fix.Entity.CustomerEntity;
import com.example.Quick_fix.Entity.LedgerEntryEntity;
import com.example.Quick_fix.Entity.ProviderAddressEntity;
import com.example.Quick_fix.Entity.ProviderAuthEntity;
import com.example.Quick_fix.Entity.ProviderEntity;
import com.example.Quick_fix.Entity.ServiceBookingEntity;
import com.example.Quick_fix.Entity.ServiceEntity;
import com.example.Quick_fix.Entity.SupportTicketEntity;
import com.example.Quick_fix.Enums.AddressType;
import com.example.Quick_fix.Enums.BookingStatus;
import com.example.Quick_fix.Enums.CustomerStatus;
import com.example.Quick_fix.Enums.PaymentStatus;
import com.example.Quick_fix.config.JwtTokenProvider;
import com.example.Quick_fix.repository.BookingAddressRepository;
import com.example.Quick_fix.repository.BookingRepository;
import com.example.Quick_fix.repository.CustomerAddressRepository;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.CustomerRepository;
import com.example.Quick_fix.repository.LedgerEntryRepository;
import com.example.Quick_fix.repository.ProviderAddressRepository;
import com.example.Quick_fix.repository.ProviderAuthRepository;
import com.example.Quick_fix.repository.ProviderRepository;
import com.example.Quick_fix.repository.ServiceRepository;
import com.example.Quick_fix.repository.SupportTicketRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import jakarta.servlet.Filter;

@SpringBootTest
class PostEndpointsIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter springSecurityFilterChain;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private CustomerAuthRepository customerAuthRepository;
    @Autowired private CustomerAddressRepository customerAddressRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private ProviderAuthRepository providerAuthRepository;
    @Autowired private ProviderAddressRepository providerAddressRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingAddressRepository bookingAddressRepository;
    @Autowired private LedgerEntryRepository ledgerEntryRepository;
    @Autowired private SupportTicketRepository supportTicketRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;
    private String adminToken;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        adminToken = jwtTokenProvider.generateToken("admin@quickfix.test", "ADMIN", "ADM-001", "1");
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
        customer.setFirstName("Test");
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

    private ProviderEntity createProvider(String email, String phone) {
        ProviderEntity provider = new ProviderEntity();
        provider.setUniqueId(uid("PRO-"));
        provider.setName("Test Provider");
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
        addr.setLatitude(12.9716);
        addr.setLongitude(77.5946);
        addr.setUniqueId(uid("PADR-"));
        providerAddressRepository.save(addr);
        return provider;
    }

    private ServiceEntity createService(String type) {
        ServiceEntity service = new ServiceEntity();
        service.setUniqueId(uid("SRV-"));
        service.setServiceType(type + "_" + sixCharUid());
        service.setDescription("Standard " + type);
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

    // ---------------------------------------------------------
    // 1. CUSTOMER AUTH REGISTER & LOGIN & ADMIN CREATE
    // ---------------------------------------------------------
    @Test
    void customerRegisterLoginAndValidation() throws Exception {
        String email = "cust-" + sixCharUid() + "@test.com";
        String phone = "98" + System.nanoTime() % 100000000L;

        Map<String, Object> validReg = Map.of(
                "email", email,
                "password", "Secret@123",
                "firstName", "Alice",
                "lastName", "Smith",
                "phoneNumber", phone
        );

        // Valid register
        mockMvc.perform(post("/api/customers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReg)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Registered")));

        // Duplicate email -> 400/409 (should not be 500)
        Map<String, Object> dupEmail = Map.of(
                "email", email,
                "password", "Secret@123",
                "firstName", "Alice",
                "phoneNumber", "97" + System.nanoTime() % 100000000L
        );
        mockMvc.perform(post("/api/customers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupEmail)))
                .andExpect(status().is4xxClientError());

        // Duplicate phone -> 400/409
        Map<String, Object> dupPhone = Map.of(
                "email", "other-" + sixCharUid() + "@test.com",
                "password", "Secret@123",
                "firstName", "Alice",
                "phoneNumber", phone
        );
        mockMvc.perform(post("/api/customers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupPhone)))
                .andExpect(status().is4xxClientError());

        // Blank fields on register -> 400 Bad Request (NOT 500!)
        mockMvc.perform(post("/api/customers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\",\"firstName\":\"\",\"phoneNumber\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Login valid
        mockMvc.perform(post("/api/customers/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Secret@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.email", is(email)));

        // Login invalid password -> 4xx
        mockMvc.perform(post("/api/customers/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Wrong"))))
                .andExpect(status().is4xxClientError());

        // Login blank fields -> 400
        mockMvc.perform(post("/api/customers/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerAdminCreateAddressAndContact() throws Exception {
        String email = "caddr-" + sixCharUid() + "@test.com";
        CustomerEntity customer = createCustomer(email, "91" + System.nanoTime() % 100000000L);
        String token = customerToken(customer, email);

        // Admin create customer
        mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "firstName", "AdminCreated",
                                "lastName", "User",
                                "phoneNumber", "92" + System.nanoTime() % 100000000L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId", notNullValue()));

        // Customer forbidden from admin create customer
        mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Blocked\"}"))
                .andExpect(status().isForbidden());

        // Add address valid
        mockMvc.perform(post("/api/customers/" + customer.getUniqueId() + "/addresses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressType", "HOME",
                                "addressLine1", "100 Feet Road",
                                "city", "Bengaluru",
                                "state", "KA",
                                "country", "India",
                                "postalCode", "560038",
                                "latitude", 12.97,
                                "longitude", 77.64,
                                "defaultAddress", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId", notNullValue()));

        // Add address missing required fields -> 400 Bad Request (NOT 500 or 409!)
        mockMvc.perform(post("/api/customers/" + customer.getUniqueId() + "/addresses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressLine1\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Add contact valid
        mockMvc.perform(post("/api/customers/" + customer.getUniqueId() + "/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contactType", "MOBILE",
                                "contactValue", "9988776655",
                                "primaryContact", true,
                                "verified", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId", notNullValue()));

        // Add contact missing required fields -> 400 Bad Request
        mockMvc.perform(post("/api/customers/" + customer.getUniqueId() + "/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contactValue\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------
    // 2. PROVIDER REGISTER, LOGIN, CREATE, SERVICES, SCHEDULE, APPLICATIONS
    // ---------------------------------------------------------
    @Test
    void providerPostEndpoints() throws Exception {
        String email = "prov-" + sixCharUid() + "@test.com";
        String phone = "93" + System.nanoTime() % 100000000L;

        // Register provider
        MvcResult regRes = mockMvc.perform(post("/api/providers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Sparky Pro",
                                "email", email,
                                "phoneNumber", phone,
                                "password", "Pass@1234"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String provUniqueId = regJson.get("providerUniqueId").asText();
        String provToken = regJson.get("token").asText();

        // Register blank -> 400
        mockMvc.perform(post("/api/providers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"\",\"phoneNumber\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Login provider
        mockMvc.perform(post("/api/providers/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Pass@1234"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()));

        // Login blank -> 400
        mockMvc.perform(post("/api/providers/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Admin create provider
        mockMvc.perform(post("/api/providers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Admin Provider",
                                "phoneNumber", "94" + System.nanoTime() % 100000000L,
                                "email", "aprov-" + sixCharUid() + "@test.com",
                                "addresses", List.of(Map.of(
                                        "addressType", "OFFICE",
                                        "addressLine1", "Main St",
                                        "city", "BLR",
                                        "state", "KA",
                                        "country", "India",
                                        "postalCode", "560001",
                                        "primary", true))))))
                .andExpect(status().isCreated());

        // Add provider service
        mockMvc.perform(post("/api/providers/unique/" + provUniqueId + "/services")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "service", "PLUMBING",
                                "notes", "10 years exp"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service", is("PLUMBING")));

        // Add blank provider service -> 400
        mockMvc.perform(post("/api/providers/unique/" + provUniqueId + "/services")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"service\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Save schedule valid
        mockMvc.perform(post("/api/providers/unique/" + provUniqueId + "/schedule")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(Map.of(
                                "weekday", 1,
                                "startTime", "09:00:00",
                                "endTime", "18:00:00",
                                "isWorkingDay", true)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].weekday", is(1)));

        // Save schedule invalid weekday -> 400
        mockMvc.perform(post("/api/providers/unique/" + provUniqueId + "/schedule")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"startTime\":\"09:00:00\"}]"))
                .andExpect(status().isBadRequest());

        // Submit service application
        ServiceEntity service = createService("CARPENTRY");
        mockMvc.perform(post("/api/provider/service-applications")
                        .param("providerUniqueId", provUniqueId)
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serviceUniqueId", service.getUniqueId(),
                                "experienceYears", 4,
                                "certifications", "Certified",
                                "serviceArea", "Bengaluru"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")));

        // Missing serviceUniqueId -> 400
        mockMvc.perform(post("/api/provider/service-applications")
                        .param("providerUniqueId", provUniqueId)
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experienceYears\":2}"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------
    // 3. SERVICE PRICE CALCULATION, BOOKINGS, TRACKING, REVIEWS
    // ---------------------------------------------------------
    @Test
    void pricingBookingTrackingAndReviewPostEndpoints() throws Exception {
        String custEmail = "bcust-" + sixCharUid() + "@test.com";
        CustomerEntity customer = createCustomer(custEmail, "95" + System.nanoTime() % 100000000L);
        String custToken = customerToken(customer, custEmail);

        String provEmail = "bprov-" + sixCharUid() + "@test.com";
        ProviderEntity provider = createProvider(provEmail, "96" + System.nanoTime() % 100000000L);
        String provToken = providerToken(provider, provEmail);

        ServiceEntity service = createService("ELECTRICAL");

        // Calculate price
        mockMvc.perform(post("/api/services/calculate-price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("serviceUniqueId", service.getUniqueId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal", is(499.0)));

        // Calculate price missing id -> 400
        mockMvc.perform(post("/api/services/calculate-price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Create booking with new address and provider
        MvcResult bookingRes = mockMvc.perform(post("/api/bookings")
                        .param("customerUniqueId", customer.getUniqueId())
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serviceUniqueId", service.getUniqueId(),
                                "providerUniqueId", provider.getUniqueId(),
                                "recipientName", "Ajay",
                                "recipientPhone", "9999988888",
                                "bookingDate", LocalDate.now().plusDays(1).toString(),
                                "bookingTime", "10:30:00",
                                "address", Map.of(
                                        "addressLine1", "Indiranagar",
                                        "city", "Bengaluru",
                                        "state", "KA",
                                        "country", "India",
                                        "postalCode", "560038",
                                        "latitude", 12.9784,
                                        "longitude", 77.6408)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueId", notNullValue()))
                .andExpect(jsonPath("$.status", is("WAITING_FOR_PROVIDER")))
                .andReturn();

        String bookingUid = objectMapper.readTree(bookingRes.getResponse().getContentAsString()).get("uniqueId").asText();

        // Create booking with saved customer address missing coordinates (DRAFT should reject null coords cleanly -> 400, not 409/500!)
        CustomerAddressEntity noCoordAddr = new CustomerAddressEntity();
        noCoordAddr.setCustomer(customer);
        noCoordAddr.setUniqueId(uid("CADR-"));
        noCoordAddr.setAddressType(AddressType.HOME);
        noCoordAddr.setAddressLine1("No Coords");
        noCoordAddr.setCity("Bengaluru");
        noCoordAddr.setState("KA");
        noCoordAddr.setCountry("India");
        noCoordAddr.setPostalCode("560001");
        noCoordAddr = customerAddressRepository.save(noCoordAddr);

        mockMvc.perform(post("/api/bookings")
                        .param("customerUniqueId", customer.getUniqueId())
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serviceUniqueId", service.getUniqueId(),
                                "addressUniqueId", noCoordAddr.getUniqueId(),
                                "recipientName", "Ajay",
                                "recipientPhone", "9999988888",
                                "bookingDate", LocalDate.now().plusDays(1).toString(),
                                "bookingTime", "11:00:00"))))
                .andExpect(status().isBadRequest());

        // Create booking missing recipientName -> 400 (not 409/500)
        mockMvc.perform(post("/api/bookings")
                        .param("customerUniqueId", customer.getUniqueId())
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serviceUniqueId", service.getUniqueId(),
                                "address", Map.of(
                                        "addressLine1", "Indiranagar",
                                        "city", "Bengaluru",
                                        "state", "KA",
                                        "country", "India",
                                        "postalCode", "560038",
                                        "latitude", 12.97,
                                        "longitude", 77.64)))))
                .andExpect(status().isBadRequest());

        // Prepare booking for tracking (PROVIDER_EN_ROUTE)
        ServiceBookingEntity booking = bookingRepository.findByUniqueId(bookingUid).orElseThrow();
        booking.setStatus(BookingStatus.PROVIDER_EN_ROUTE);
        booking = bookingRepository.save(booking);

        mockMvc.perform(post("/api/bookings/" + bookingUid + "/tracking/location")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 12.975,
                                "longitude", 77.61,
                                "heading", 90.0,
                                "speed", 25.0,
                                "recordedAt", LocalDateTime.now().minusSeconds(2).toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingUniqueId", is(bookingUid)));

        // Tracking validation failure (@Valid) -> 400 (NOT 500!)
        mockMvc.perform(post("/api/bookings/" + bookingUid + "/tracking/location")
                        .header("Authorization", "Bearer " + provToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 120.0,
                                "longitude", 77.61,
                                "recordedAt", LocalDateTime.now().toString()))))
                .andExpect(status().isBadRequest());

        // Complete booking then submit review
        booking.setStatus(BookingStatus.COMPLETED);
        booking = bookingRepository.save(booking);

        mockMvc.perform(post("/api/reviews")
                        .param("customerUniqueId", customer.getUniqueId())
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bookingUniqueId", bookingUid,
                                "rating", 5,
                                "comment", "Great service"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating", is(5)));

        // Invalid review rating (@Valid) -> 400 (NOT 500!)
        mockMvc.perform(post("/api/reviews")
                        .param("customerUniqueId", customer.getUniqueId())
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bookingUniqueId", bookingUid,
                                "rating", 10))))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------
    // 4. FINANCE, PAYMENTS, SUPPORT, ADMIN, CACHE POST ENDPOINTS
    // ---------------------------------------------------------
    @Test
    void financePaymentSupportAdminAndCachePostEndpoints() throws Exception {
        String provEmail = "fprov-" + sixCharUid() + "@test.com";
        ProviderEntity provider = createProvider(provEmail, "90" + System.nanoTime() % 100000000L);
        String provToken = providerToken(provider, provEmail);

        String custEmail = "fcust-" + sixCharUid() + "@test.com";
        CustomerEntity customer = createCustomer(custEmail, "89" + System.nanoTime() % 100000000L);
        String custToken = customerToken(customer, custEmail);

        // Seed provider earning credit in ledger
        LedgerEntryEntity credit = new LedgerEntryEntity();
        credit.setUniqueId(uid("LED-"));
        credit.setProvider(provider);
        credit.setEntryType("PROVIDER_EARNING");
        credit.setDirection("CREDIT");
        credit.setAmount(1000.0);
        credit.setDescription("Seeded earning");
        ledgerEntryRepository.save(credit);

        // Payout valid
        mockMvc.perform(post("/api/finance/provider/" + provider.getUniqueId() + "/payouts")
                        .param("amount", "400.0")
                        .header("Authorization", "Bearer " + provToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount", is(400.0)));

        // Payout missing param -> 400 (NOT 500!)
        mockMvc.perform(post("/api/finance/provider/" + provider.getUniqueId() + "/payouts")
                        .header("Authorization", "Bearer " + provToken))
                .andExpect(status().isBadRequest());

        // Payment order missing body validation -> 400 (NOT 500!)
        mockMvc.perform(post("/api/payments/orders")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingUniqueId\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Payment verify missing body validation -> 400 (NOT 500!)
        mockMvc.perform(post("/api/payments/verify")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razorpayOrderId\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Payment webhook missing signature -> 400
        mockMvc.perform(post("/api/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isBadRequest());

        // Support ticket creation by customer
        MvcResult ticketRes = mockMvc.perform(post("/api/support/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "Need help with invoice",
                                "category", "PAYMENT",
                                "priority", "HIGH",
                                "customerUniqueId", customer.getUniqueId(),
                                "initialMessage", "Please send receipt"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uniqueId", notNullValue()))
                .andReturn();

        String ticketUid = objectMapper.readTree(ticketRes.getResponse().getContentAsString()).get("uniqueId").asText();

        // Support ticket blank subject -> 400
        mockMvc.perform(post("/api/support/tickets")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "",
                                "customerUniqueId", customer.getUniqueId()))))
                .andExpect(status().isBadRequest());

        // Support add message by admin
        mockMvc.perform(post("/api/support/tickets/" + ticketUid + "/messages")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "senderName", "Support Agent",
                                "senderRole", "SUPPORT",
                                "visibility", "PUBLIC",
                                "messageBody", "Sent to your email"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageBody", is("Sent to your email")));

        // Support add message blank body -> 400
        mockMvc.perform(post("/api/support/tickets/" + ticketUid + "/messages")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageBody\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Admin audit log valid
        mockMvc.perform(post("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("actor", "admin@quickfix.test")
                        .param("action", "PROVIDER_APPROVE")
                        .param("targetType", "PROVIDER")
                        .param("targetId", provider.getUniqueId())
                        .param("reason", "Verified docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action", is("PROVIDER_APPROVE")));

        // Admin audit log missing param -> 400 (NOT 500!)
        mockMvc.perform(post("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("actor", "admin@quickfix.test"))
                .andExpect(status().isBadRequest());

        // Admin guidance save
        ServiceEntity service = createService("PLUMBING");
        mockMvc.perform(post("/api/admin/guidance")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serviceUniqueId", service.getUniqueId(),
                                "overview", "Fix leaks safely",
                                "minExperienceYears", 2,
                                "items", List.of(Map.of(
                                        "itemType", "TOOL",
                                        "name", "Pipe Wrench",
                                        "mandatory", true))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview", is("Fix leaks safely")));

        // Admin guidance missing serviceUniqueId -> 400
        mockMvc.perform(post("/api/admin/guidance")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overview\":\"Missing service id\"}"))
                .andExpect(status().isBadRequest());

        // Admin cache clear
        mockMvc.perform(post("/api/admin/cache/clear")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("cleared")));
    }
}
