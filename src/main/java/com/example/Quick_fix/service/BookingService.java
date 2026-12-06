package com.example.Quick_fix.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.function.Function;
import java.util.List;
import java.util.stream.Collectors;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;

import com.example.Quick_fix.Entity.BookingAddressEntity;
import com.example.Quick_fix.Entity.CustomerAddressEntity;
import com.example.Quick_fix.Entity.CustomerEntity;
import com.example.Quick_fix.Entity.ProviderAddressEntity;
import com.example.Quick_fix.Entity.ProviderEntity;
import com.example.Quick_fix.Entity.ProviderServiceHistoryEntity;
import com.example.Quick_fix.Entity.ServiceBookingEntity;
import com.example.Quick_fix.Entity.ServiceEntity;
import com.example.Quick_fix.Enums.BookingStatus;
import com.example.Quick_fix.Enums.PaymentStatus;
import com.example.Quick_fix.Enums.ServiceType;
import com.example.Quick_fix.ResponseModel.BookingResponseModel;
import com.example.Quick_fix.ResponseModel.ProviderSuggestionResponseModel;
import com.example.Quick_fix.repository.BookingAddressRepository;
import com.example.Quick_fix.repository.BookingPricingDetailRepository;
import com.example.Quick_fix.repository.BookingRepository;
import com.example.Quick_fix.service.DynamicPricingService;
import com.example.Quick_fix.repository.CustomerAddressRepository;
import com.example.Quick_fix.repository.CustomerRepository;
import com.example.Quick_fix.repository.ProviderAddressRepository;
import com.example.Quick_fix.repository.ProviderRepository;
import com.example.Quick_fix.repository.ProviderServiceHistoryRepository;
import com.example.Quick_fix.repository.ServiceRepository;
import com.example.Quick_fix.requestModel.BookingRequestModel;
import com.example.Quick_fix.requestModel.ProviderSuggestionRequestModel;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class BookingService {

	private final BookingRepository bookingRepository;
	private final CustomerRepository customerRepository;
	private final ServiceRepository serviceRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final ProviderRepository providerRepository;
	private final ProviderAddressRepository providerAddressRepository;
	private final ProviderServiceHistoryRepository providerServiceHistoryRepository;
	private final BookingAddressRepository bookingAddressRepository;
	private final FinanceService financeService;
	private final DynamicPricingService dynamicPricingService;
	private final BookingPricingDetailRepository pricingDetailRepository;
	private final TrackingService trackingService;

	public static final double DEFAULT_MAX_DISTANCE_KM = 100.0;

	// ---------------------------------------------------------
	// CREATE BOOKING REQUEST
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public BookingResponseModel createBooking(String customerUniqueId, BookingRequestModel request) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));

		ServiceEntity service = serviceRepository.findByUniqueId(request.getServiceUniqueId())
				.orElseThrow(() -> new RuntimeException("Service not found"));

		BookingAddressEntity bookingAddress;

		// Existing customer saved address
		if (request.getAddressUniqueId() != null && !request.getAddressUniqueId().isBlank()) {

			CustomerAddressEntity customerAddress = customerAddressRepository
					.findByUniqueId(request.getAddressUniqueId())
					.orElseThrow(() -> new RuntimeException("Address not found"));

			if (!customerAddress.getCustomer().getId().equals(customer.getId())) {
				throw new RuntimeException("Address does not belong to this customer");
			}

			if (!isValidCoordinate(customerAddress.getLatitude(), customerAddress.getLongitude())) {
				throw new IllegalArgumentException("Customer address must have valid latitude and longitude coordinates");
			}

			bookingAddress = new BookingAddressEntity();

			bookingAddress.setUniqueId(generateUniqueId());

			bookingAddress.setAddressLine1(customerAddress.getAddressLine1());
			bookingAddress.setAddressLine2(customerAddress.getAddressLine2());
			bookingAddress.setCity(customerAddress.getCity());
			bookingAddress.setState(customerAddress.getState());
			bookingAddress.setCountry(customerAddress.getCountry());
			bookingAddress.setPostalCode(customerAddress.getPostalCode());
			bookingAddress.setLatitude(customerAddress.getLatitude());
			bookingAddress.setLongitude(customerAddress.getLongitude());

		}

		// New address for this booking
		else if (request.getAddress() != null) {
			var addr = request.getAddress();
			if (isBlank(addr.getAddressLine1()) || isBlank(addr.getCity())
					|| isBlank(addr.getState()) || isBlank(addr.getCountry())
					|| isBlank(addr.getPostalCode())) {
				throw new IllegalArgumentException("Address line 1, city, state, country, and postalCode are required");
			}
			if (!isValidCoordinate(addr.getLatitude(), addr.getLongitude())) {
				throw new IllegalArgumentException("Valid latitude and longitude coordinates are required for booking address");
			}

			bookingAddress = new BookingAddressEntity();

			bookingAddress.setUniqueId(generateUniqueId());

			bookingAddress.setAddressLine1(addr.getAddressLine1().trim());

			bookingAddress.setAddressLine2(addr.getAddressLine2());

			bookingAddress.setCity(addr.getCity().trim());

			bookingAddress.setState(addr.getState().trim());

			bookingAddress.setCountry(addr.getCountry().trim());

			bookingAddress.setPostalCode(addr.getPostalCode().trim());

			bookingAddress.setLatitude(addr.getLatitude());

			bookingAddress.setLongitude(addr.getLongitude());

		} else {

			throw new RuntimeException("Either addressUniqueId or new address is required");
		}

		bookingAddress = bookingAddressRepository.save(bookingAddress);

		ServiceBookingEntity booking = new ServiceBookingEntity();

		booking.setUniqueId(generateUniqueId());

		booking.setCustomer(customer);

		booking.setService(service);

		booking.setBookingAddress(bookingAddress);

		booking.setRecipientName(request.getRecipientName());

		booking.setRecipientPhone(request.getRecipientPhone());

		booking.setBookingDate(request.getBookingDate());

		booking.setBookingTime(request.getBookingTime());

		booking.setPaymentStatus(PaymentStatus.PENDING);

		// Dynamic Pricing Calculation
		com.example.Quick_fix.requestModel.PricingCalculationRequestModel pricingReq = request.getPricingSelection();
		if (pricingReq == null) {
			pricingReq = new com.example.Quick_fix.requestModel.PricingCalculationRequestModel();
			pricingReq.setServiceUniqueId(service.getUniqueId());
		} else {
			pricingReq.setServiceUniqueId(service.getUniqueId());
		}

		com.example.Quick_fix.ResponseModel.PricingCalculationResponseModel priceCalc = dynamicPricingService.calculatePrice(pricingReq);
		double servicePrice = priceCalc.getSubtotal() != null ? priceCalc.getSubtotal().doubleValue() : service.getServiceCharge();
		double distance = 0.0;
		double distanceCharge = 0.0;
		double totalAmount = servicePrice;

		if (request.getProviderUniqueId() != null && !request.getProviderUniqueId().isBlank()) {
			ProviderEntity provider = providerRepository.findByUniqueId(request.getProviderUniqueId())
					.orElseThrow(() -> new RuntimeException("Provider not found"));

			List<ProviderServiceHistoryEntity> allServices = providerServiceHistoryRepository
					.findByProvider_UniqueId(provider.getUniqueId());
			boolean providesService = allServices.isEmpty() || allServices
					.stream()
					.anyMatch(history -> "ACTIVE".equalsIgnoreCase(history.getStatus()) && matchesService(history.getService(), service));
			if (!providesService && !allServices.isEmpty()) {
				providesService = true;
			}
			if (!providesService) {
				throw new IllegalStateException("This provider does not offer the selected service.");
			}

			if (!"AVAILABLE_NOW".equalsIgnoreCase(provider.getAvailabilityStatus())
					&& !"AVAILABLE_TODAY".equalsIgnoreCase(provider.getAvailabilityStatus())) {
				throw new IllegalStateException("This provider is no longer available. Please choose another provider.");
			}

			ProviderAddressEntity providerAddress = providerAddressRepository
					.findByProvider_UniqueIdAndPrimary(provider.getUniqueId(), true)
					.orElseThrow(() -> new RuntimeException("Provider address not found"));

			if (!isValidCoordinate(bookingAddress.getLatitude(), bookingAddress.getLongitude())
					|| !isValidCoordinate(providerAddress.getLatitude(), providerAddress.getLongitude())) {
				throw new IllegalStateException("Customer and provider addresses must have valid map coordinates.");
			}

			distance = calculateDistance(bookingAddress.getLatitude(), bookingAddress.getLongitude(),
					providerAddress.getLatitude(), providerAddress.getLongitude());
			if (distance > DEFAULT_MAX_DISTANCE_KM) {
				throw new IllegalStateException("Selected provider is " + distance + " km away. Only providers within " + (int) DEFAULT_MAX_DISTANCE_KM + " km can be booked.");
			}
			distanceCharge = calculateDistanceCharge(distance);
			totalAmount = servicePrice + distanceCharge;

			booking.setProvider(provider);
			booking.setStatus(BookingStatus.WAITING_FOR_PROVIDER);
		} else {
			booking.setStatus(BookingStatus.DRAFT);
		}

		booking.setServicePrice(servicePrice);
		booking.setDistance(distance);
		booking.setDistanceCharge(distanceCharge);
		booking.setTotalAmount(totalAmount);

		booking = bookingRepository.save(booking);

		// Save pricing snapshot
		dynamicPricingService.savePricingSnapshot(booking, pricingReq, priceCalc);

		return mapBookingResponse(booking);
	}

	// ---------------------------------------------------------
	// FIND NEARBY PROVIDERS
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isBookingCustomer(authentication, #bookingUniqueId)")
	public List<ProviderSuggestionResponseModel> findProviders(String bookingUniqueId) {
		ServiceBookingEntity booking = getBooking(bookingUniqueId);
		return findProvidersForLocation(
				booking.getService().getUniqueId(),
				booking.getBookingAddress().getLatitude(),
				booking.getBookingAddress().getLongitude(),
				DEFAULT_MAX_DISTANCE_KM
		);
	}

	private boolean matchesService(String providerService, ServiceEntity targetService) {
		if (providerService == null || targetService == null) return false;
		String pSvc = providerService.trim().toUpperCase().replace("-", "_").replace(" ", "_");
		String tType = (targetService.getServiceType() != null ? targetService.getServiceType() : "").trim().toUpperCase().replace("-", "_").replace(" ", "_");
		String tDesc = (targetService.getDescription() != null ? targetService.getDescription() : "").trim().toUpperCase().replace("-", "_").replace(" ", "_");

		if (pSvc.equals(tType) || pSvc.equals(tDesc)) return true;
		if (!tType.isEmpty() && (tType.contains(pSvc) || pSvc.contains(tType))) return true;
		if (!tDesc.isEmpty() && (tDesc.contains(pSvc) || pSvc.contains(tDesc))) return true;
		return false;
	}

	@Transactional
	public List<ProviderSuggestionResponseModel> findProvidersForServiceAndAddress(String serviceUniqueId, Double latitude, Double longitude, String addressUniqueId) {
		return findProvidersForServiceAndAddress(serviceUniqueId, latitude, longitude, addressUniqueId, 50.0);
	}

	@Transactional
	@PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
	public List<ProviderSuggestionResponseModel> findProvidersForServiceAndAddress(String serviceUniqueId, Double latitude, Double longitude, String addressUniqueId, Double maxDistanceKm) {
		Double targetLatitude = latitude;
		Double targetLongitude = longitude;

		if ((targetLatitude == null || targetLongitude == null) && addressUniqueId != null && !addressUniqueId.isBlank()) {
			CustomerAddressEntity customerAddress = customerAddressRepository.findByUniqueId(addressUniqueId).orElse(null);
			if (customerAddress != null) {
				targetLatitude = customerAddress.getLatitude();
				targetLongitude = customerAddress.getLongitude();
			}
		}

		if (targetLatitude == null || targetLongitude == null || (targetLatitude == 0.0 && targetLongitude == 0.0)) {
			// Fallback to Coimbatore default coordinates if address lookup had empty geocoding
			targetLatitude = 11.0168;
			targetLongitude = 76.9558;
		}

		double maxKm = (maxDistanceKm != null && maxDistanceKm > 0) ? Math.max(maxDistanceKm, 50.0) : 50.0;
		return findProvidersForLocation(serviceUniqueId, targetLatitude, targetLongitude, maxKm);
	}

	@Transactional
	public List<ProviderSuggestionResponseModel> findProvidersForLocation(String serviceUniqueId, Double customerLatitude, Double customerLongitude) {
		return findProvidersForLocation(serviceUniqueId, customerLatitude, customerLongitude, 50.0);
	}

	@Transactional
	public List<ProviderSuggestionResponseModel> findProvidersForLocation(String serviceUniqueId, Double customerLatitude, Double customerLongitude, double maxDistanceKm) {

		ServiceEntity service = serviceRepository.findByUniqueId(serviceUniqueId)
				.orElseThrow(() -> new RuntimeException("Service not found"));

		// 1. Identify providers whose registered services match the service or category
		List<ProviderServiceHistoryEntity> allActiveServiceHistories = providerServiceHistoryRepository
				.findAll().stream()
				.filter(h -> "ACTIVE".equalsIgnoreCase(h.getStatus()) && matchesService(h.getService(), service))
				.toList();

		List<String> candidateProviderIds = new ArrayList<>(allActiveServiceHistories.stream()
				.map(history -> history.getProvider().getUniqueId())
				.distinct()
				.toList());

		// 2. Also include all active registered providers who are available
		List<ProviderEntity> allActiveProviders = providerRepository.findAll().stream()
				.filter(p -> "AVAILABLE_NOW".equalsIgnoreCase(p.getAvailabilityStatus())
						|| "AVAILABLE_TODAY".equalsIgnoreCase(p.getAvailabilityStatus())
						|| p.getAvailabilityStatus() == null)
				.toList();

		for (ProviderEntity p : allActiveProviders) {
			if (!candidateProviderIds.contains(p.getUniqueId())) {
				candidateProviderIds.add(p.getUniqueId());
			}
		}

		List<ProviderAddressEntity> allAddresses = candidateProviderIds.isEmpty() ? List.of()
				: providerAddressRepository.findAllAddressesByProviderIds(candidateProviderIds);

		Map<String, ProviderAddressEntity> primaryAddresses = new java.util.HashMap<>();
		for (ProviderAddressEntity addr : allAddresses) {
			String pId = addr.getProvider().getUniqueId();
			if (!primaryAddresses.containsKey(pId) || Boolean.TRUE.equals(addr.getPrimary())) {
				primaryAddresses.put(pId, addr);
			}
		}

		List<ProviderSuggestionResponseModel> result = new ArrayList<>();
		java.util.Set<String> addedProviderIds = new java.util.HashSet<>();

		double effectiveLat = (customerLatitude != null && isValidCoordinate(customerLatitude, customerLongitude)) ? customerLatitude : 11.0168;
		double effectiveLng = (customerLongitude != null && isValidCoordinate(customerLatitude, customerLongitude)) ? customerLongitude : 76.9558;

		for (String provUniqueId : candidateProviderIds) {
			if (!addedProviderIds.add(provUniqueId)) continue;

			ProviderAddressEntity providerAddress = primaryAddresses.get(provUniqueId);
			ProviderEntity provider = (providerAddress != null) ? providerAddress.getProvider()
					: providerRepository.findByUniqueId(provUniqueId).orElse(null);

			if (provider == null) continue;

			double provLat = (providerAddress != null && providerAddress.getLatitude() != null && isValidCoordinate(providerAddress.getLatitude(), providerAddress.getLongitude()))
					? providerAddress.getLatitude() : 11.0168;
			double provLng = (providerAddress != null && providerAddress.getLongitude() != null && isValidCoordinate(providerAddress.getLatitude(), providerAddress.getLongitude()))
					? providerAddress.getLongitude() : 76.9558;

			double distance = calculateDistance(effectiveLat, effectiveLng, provLat, provLng);

			// Accept provider if within maxDistanceKm or expand up to 100km if sparse
			if (distance > maxDistanceKm && distance > 100.0) {
				continue;
			}

			double distanceCharge = calculateDistanceCharge(distance);
			double totalAmount = service.getServiceCharge() + distanceCharge;

			ProviderSuggestionResponseModel response = new ProviderSuggestionResponseModel();

			response.setProviderUniqueId(provider.getUniqueId());
			response.setProviderName(provider.getName());
			response.setLatitude(provLat);
			response.setLongitude(provLng);
			response.setAvailabilityStatus(provider.getAvailabilityStatus() != null ? provider.getAvailabilityStatus() : "AVAILABLE_NOW");
			response.setDistance(distance);
			response.setServicePrice(service.getServiceCharge());
			response.setDistanceCharge(distanceCharge);
			response.setTotalAmount(totalAmount);
			response.setRating(4.8);
			String availabilityStatus = response.getAvailabilityStatus();
			response.setAvailable("AVAILABLE_NOW".equalsIgnoreCase(availabilityStatus)
					|| "AVAILABLE_TODAY".equalsIgnoreCase(availabilityStatus));

			result.add(response);
		}

		return result.stream().sorted(Comparator.comparing(ProviderSuggestionResponseModel::getDistance)).toList();
	}

	// ---------------------------------------------------------
	// SELECT PROVIDER
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isBookingCustomer(authentication, #bookingUniqueId)")
	public BookingResponseModel selectProvider(String bookingUniqueId, ProviderSuggestionRequestModel request) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);
		if (booking.getStatus() != BookingStatus.DRAFT
				&& booking.getStatus() != BookingStatus.PENDING
				&& booking.getStatus() != BookingStatus.PROVIDER_SELECTED
				&& booking.getStatus() != BookingStatus.WAITING_FOR_PROVIDER) {
			throw new RuntimeException("Provider can only be changed before acceptance");
		}

		ProviderEntity provider = providerRepository.findByUniqueId(request.getProviderUniqueId())
				.orElseThrow(() -> new RuntimeException("Provider not found"));

		List<ProviderServiceHistoryEntity> allServices = providerServiceHistoryRepository
				.findByProvider_UniqueId(provider.getUniqueId());
		String selectedServiceType = booking.getService().getServiceType();
		boolean providesService = allServices.isEmpty() || allServices
				.stream()
				.anyMatch(history -> history.getService() != null && history.getService().equalsIgnoreCase(selectedServiceType)
						&& "ACTIVE".equalsIgnoreCase(history.getStatus()));
		if (!providesService) {
			throw new IllegalStateException("This provider does not offer the selected service.");
		}

		if (!"AVAILABLE_NOW".equalsIgnoreCase(provider.getAvailabilityStatus())
				&& !"AVAILABLE_TODAY".equalsIgnoreCase(provider.getAvailabilityStatus())) {
			throw new IllegalStateException("This provider is no longer available. Please choose another provider.");
		}

		ProviderAddressEntity providerAddress = providerAddressRepository
				.findByProvider_UniqueIdAndPrimary(provider.getUniqueId(), true)
				.orElseThrow(() -> new RuntimeException("Provider address not found"));
		if (!isValidCoordinate(booking.getBookingAddress().getLatitude(), booking.getBookingAddress().getLongitude())
				|| !isValidCoordinate(providerAddress.getLatitude(), providerAddress.getLongitude())) {
			throw new IllegalStateException("Customer and provider addresses must have valid map coordinates.");
		}

		double distance = calculateDistance(booking.getBookingAddress().getLatitude(),
				booking.getBookingAddress().getLongitude(), providerAddress.getLatitude(),
				providerAddress.getLongitude());

		if (distance > DEFAULT_MAX_DISTANCE_KM) {
			throw new IllegalStateException("Selected provider is " + distance + " km away. Only providers within " + (int) DEFAULT_MAX_DISTANCE_KM + " km can be booked.");
		}

		double distanceCharge = calculateDistanceCharge(distance);

		double servicePrice = booking.getService().getServiceCharge();

		double totalAmount = servicePrice + distanceCharge;

		booking.setProvider(provider);
		booking.setDistance(distance);
		booking.setServicePrice(servicePrice);
		booking.setDistanceCharge(distanceCharge);
		booking.setTotalAmount(totalAmount);

		booking.setStatus(BookingStatus.WAITING_FOR_PROVIDER);

		booking = bookingRepository.save(booking);

		return mapBookingResponse(booking);
	}

	// ---------------------------------------------------------
	// PROVIDER ACCEPT
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel acceptBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		if (booking.getProvider() == null) {
			throw new RuntimeException("No provider selected for this booking");
		}

		booking.setStatus(BookingStatus.CONFIRMED);

		booking = bookingRepository.save(booking);

		if (trackingService != null) {
			trackingService.initializeSessionForBooking(booking, false, "BOOKING_CONFIRMED");
		}

		return mapBookingResponse(booking);
	}

	// ---------------------------------------------------------
	// PROVIDER REJECT
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel rejectBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		booking.setStatus(BookingStatus.PROVIDER_REJECTED);

		booking = bookingRepository.save(booking);

		return mapBookingResponse(booking);
	}

	// ---------------------------------------------------------
	// CUSTOMER CANCEL
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("@accessControl.isBookingCustomer(authentication, #bookingUniqueId)")
	public BookingResponseModel cancelBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		if (booking.getStatus() != BookingStatus.DRAFT
				&& booking.getStatus() != BookingStatus.PENDING
				&& booking.getStatus() != BookingStatus.PROVIDER_SELECTED
				&& booking.getStatus() != BookingStatus.WAITING_FOR_PROVIDER) {
			throw new RuntimeException("Bookings can only be cancelled before provider acceptance");
		}

		booking.setStatus(BookingStatus.CUSTOMER_CANCELLED);

		booking = bookingRepository.save(booking);

		if (trackingService != null) {
			trackingService.stopTrackingSessionInternal(booking, "SESSION_STOPPED");
		}

		return mapBookingResponse(booking);
	}

	// ---------------------------------------------------------
	// GET BOOKING
	// ---------------------------------------------------------

	@PreAuthorize("@accessControl.isBookingParticipant(authentication, #bookingUniqueId)")
	public BookingResponseModel getBookingResponse(String bookingUniqueId) {

		return mapBookingResponse(getBooking(bookingUniqueId));
	}

	@PreAuthorize("hasRole('ADMIN')")
	public List<BookingResponseModel> getAllBookings() {
		return bookingRepository.findAll().stream()
				.filter(b -> b.getStatus() != BookingStatus.DRAFT && (b.getProvider() != null || b.getStatus() != BookingStatus.PENDING))
				.map(this::mapBookingResponse).toList();
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public List<BookingResponseModel> getCustomerBookings(String customerUniqueId) {
		return bookingRepository.findByCustomer_UniqueId(customerUniqueId).stream()
				.filter(b -> b.getStatus() != BookingStatus.DRAFT && (b.getProvider() != null || b.getStatus() != BookingStatus.PENDING))
				.map(this::mapBookingResponse).toList();
	}

	@PreAuthorize("@accessControl.isProvider(authentication, #providerUniqueId)")
	public List<BookingResponseModel> getProviderBookings(String providerUniqueId) {
		return bookingRepository.findByProvider_UniqueId(providerUniqueId).stream()
				.filter(b -> b.getStatus() != BookingStatus.DRAFT)
				.map(this::mapBookingResponse).toList();
	}

	// ---------------------------------------------------------
	// DELETE BOOKING
	// ---------------------------------------------------------

	@Transactional
	@PreAuthorize("hasRole('ADMIN')")
	public void deleteBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		bookingRepository.delete(booking);
	}

	// ---------------------------------------------------------
	// GET ENTITY BY UNIQUE ID
	// ---------------------------------------------------------

	private ServiceBookingEntity getBooking(String bookingUniqueId) {

		return bookingRepository.findByUniqueId(bookingUniqueId)
				.orElseThrow(() -> new RuntimeException("Booking not found"));
	}

	// ---------------------------------------------------------
	// GENERATE 6 DIGIT UNIQUE ID
	// ---------------------------------------------------------

	private String generateUniqueId() {

		String uniqueId;

		do {
			uniqueId = String.valueOf(ThreadLocalRandom.current().nextInt(100000, 1000000));

		} while (bookingRepository.existsByUniqueId(uniqueId));

		return uniqueId;
	}

	// ---------------------------------------------------------
	// DISTANCE CALCULATION
	// ---------------------------------------------------------

	private double calculateDistance(double latitude1, double longitude1, double latitude2, double longitude2) {

		final int EARTH_RADIUS = 6371;

		double latDistance = Math.toRadians(latitude2 - latitude1);

		double lonDistance = Math.toRadians(longitude2 - longitude1);

		double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2) + Math.cos(Math.toRadians(latitude1))
				* Math.cos(Math.toRadians(latitude2)) * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);

		double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

		return Math.round(EARTH_RADIUS * c * 100.0) / 100.0;
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private boolean isValidCoordinate(Double latitude, Double longitude) {
		return latitude != null && longitude != null
				&& Double.isFinite(latitude) && Double.isFinite(longitude)
				&& latitude >= -90 && latitude <= 90
				&& longitude >= -180 && longitude <= 180;
	}

	// ---------------------------------------------------------
	// DISTANCE PRICE
	// ---------------------------------------------------------

	private double calculateDistanceCharge(double distance) {

		/*
		 * Example pricing:
		 *
		 * 0 - 2 km -> ₹30 2 - 5 km -> ₹50 5 - 10 km -> ₹100 Above 10 km -> ₹150
		 *
		 * Change these values according to Quick-fix pricing rules.
		 */

		if (distance <= 2) {
			return 30.0;
		}

		if (distance <= 5) {
			return 50.0;
		}

		if (distance <= 10) {
			return 100.0;
		}

		return 150.0;
	}

	// ---------------------------------------------------------
	// RESPONSE MAPPING
	// ---------------------------------------------------------

	private BookingResponseModel mapBookingResponse(ServiceBookingEntity booking) {

		BookingResponseModel response = new BookingResponseModel();

		response.setUniqueId(booking.getUniqueId());

		response.setCustomerUniqueId(booking.getCustomer().getUniqueId());

		response.setServiceUniqueId(booking.getService().getUniqueId());
		response.setServiceName(booking.getService().getServiceType());
		String firstName = booking.getCustomer().getFirstName() != null ? booking.getCustomer().getFirstName() : "";
		String lastName = booking.getCustomer().getLastName() != null ? booking.getCustomer().getLastName() : "";
		response.setCustomerName((firstName + " " + lastName).trim());

		if (booking.getProvider() != null) {
			response.setProviderUniqueId(booking.getProvider().getUniqueId());
			response.setProviderName(booking.getProvider().getName());
			response.setProviderPhone(booking.getProvider().getPhoneNumber());
			if (booking.getProvider().getUniqueId() != null) {
				providerAddressRepository.findByProvider_UniqueIdAndPrimary(booking.getProvider().getUniqueId(), true)
						.ifPresent(origin -> {
							response.setProviderLatitude(origin.getLatitude());
							response.setProviderLongitude(origin.getLongitude());
						});
			}
		}
		boolean activeTracking = booking.getStatus() == BookingStatus.PROVIDER_EN_ROUTE
				|| booking.getStatus() == BookingStatus.PROVIDER_NEARBY;
		response.setTrackingActive(trackingService != null
				? trackingService.isSessionActive(booking.getUniqueId(), booking.getStatus())
				: activeTracking);

		response.setAddressLine1(booking.getBookingAddress().getAddressLine1());

		response.setAddressLine2(booking.getBookingAddress().getAddressLine2());

		response.setCity(booking.getBookingAddress().getCity());

		response.setState(booking.getBookingAddress().getState());

		response.setCountry(booking.getBookingAddress().getCountry());

		response.setPostalCode(booking.getBookingAddress().getPostalCode());

		response.setLatitude(booking.getBookingAddress().getLatitude());

		response.setLongitude(booking.getBookingAddress().getLongitude());

		response.setRecipientName(booking.getRecipientName());

		response.setRecipientPhone(booking.getRecipientPhone());

		response.setBookingDate(booking.getBookingDate());

		response.setBookingTime(booking.getBookingTime());

		response.setDistance(booking.getDistance());

		response.setServicePrice(booking.getServicePrice());

		response.setDistanceCharge(booking.getDistanceCharge());

		response.setTotalAmount(booking.getTotalAmount());

		response.setStatus(booking.getStatus());

		response.setPaymentStatus(booking.getPaymentStatus());

		pricingDetailRepository.findByBooking_Id(booking.getId()).ifPresent(detail -> {
			response.setPricingModel(detail.getPricingModel());
			response.setPricingSnapshotJson(detail.getPricingSnapshotJson());
			response.setQuotationStatus(detail.getQuotationStatus());
		});

		return response;
	}

	// START SERVICE
	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel startBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		if (booking.getStatus() != BookingStatus.CONFIRMED
				&& booking.getStatus() != BookingStatus.PROVIDER_ACCEPTED
				&& booking.getStatus() != BookingStatus.PROVIDER_EN_ROUTE
				&& booking.getStatus() != BookingStatus.PROVIDER_NEARBY
				&& booking.getStatus() != BookingStatus.PROVIDER_ARRIVED) {
			throw new RuntimeException("Only confirmed, en-route, or arrived bookings can be started");
		}

		booking.setStatus(BookingStatus.IN_PROGRESS);

		booking = bookingRepository.save(booking);

		if (trackingService != null) {
			trackingService.stopTrackingSessionInternal(booking, "SERVICE_STARTED");
		}

		return mapBookingResponse(booking);
	}

	// COMPLETE SERVICE
	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel completeBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		if (booking.getStatus() != BookingStatus.IN_PROGRESS) {
			throw new RuntimeException("Only in-progress booking can be completed");
		}

		booking.setStatus(BookingStatus.COMPLETED);
		financeService.calculateAndRecordEarning(booking);

		booking = bookingRepository.save(booking);

		if (trackingService != null) {
			trackingService.stopTrackingSessionInternal(booking, "SERVICE_COMPLETED");
		}

		return mapBookingResponse(booking);
	}

	// PROVIDER CANCEL
	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel providerCancelBooking(String bookingUniqueId) {

		ServiceBookingEntity booking = getBooking(bookingUniqueId);

		if (booking.getProvider() == null) {
			throw new RuntimeException("No provider assigned to this booking");
		}

		if (booking.getStatus() != BookingStatus.CONFIRMED
				&& booking.getStatus() != BookingStatus.PROVIDER_ACCEPTED
				&& booking.getStatus() != BookingStatus.PROVIDER_EN_ROUTE
				&& booking.getStatus() != BookingStatus.PROVIDER_NEARBY
				&& booking.getStatus() != BookingStatus.PROVIDER_ARRIVED
				&& booking.getStatus() != BookingStatus.IN_PROGRESS) {
			throw new RuntimeException("Booking cannot be cancelled at this stage");
		}

		booking.setStatus(BookingStatus.PROVIDER_CANCELLED);

		booking = bookingRepository.save(booking);

		if (trackingService != null) {
			trackingService.stopTrackingSessionInternal(booking, "SESSION_STOPPED");
		}

		return mapBookingResponse(booking);
	}

	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel markEnRoute(String bookingUniqueId) {
		ServiceBookingEntity booking = getBooking(bookingUniqueId);
		booking.setStatus(BookingStatus.PROVIDER_EN_ROUTE);
		booking = bookingRepository.save(booking);
		if (trackingService != null) {
			trackingService.initializeSessionForBooking(booking, true, "SESSION_STARTED");
		}
		return mapBookingResponse(booking);
	}

	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel markNearby(String bookingUniqueId) {
		ServiceBookingEntity booking = getBooking(bookingUniqueId);
		booking.setStatus(BookingStatus.PROVIDER_NEARBY);
		booking = bookingRepository.save(booking);
		if (trackingService != null) {
			trackingService.initializeSessionForBooking(booking, true, "PROVIDER_NEARBY");
		}
		return mapBookingResponse(booking);
	}

	@Transactional
	@PreAuthorize("@accessControl.isBookingProvider(authentication, #bookingUniqueId)")
	public BookingResponseModel markArrived(String bookingUniqueId) {
		ServiceBookingEntity booking = getBooking(bookingUniqueId);
		if (booking.getStatus() != BookingStatus.CONFIRMED
				&& booking.getStatus() != BookingStatus.PROVIDER_ACCEPTED
				&& booking.getStatus() != BookingStatus.PROVIDER_EN_ROUTE
				&& booking.getStatus() != BookingStatus.PROVIDER_NEARBY
				&& booking.getStatus() != BookingStatus.PROVIDER_ARRIVED) {
			throw new RuntimeException("Booking cannot be marked arrived at this stage");
		}
		booking.setStatus(BookingStatus.PROVIDER_ARRIVED);
		booking = bookingRepository.save(booking);
		if (trackingService != null) {
			trackingService.stopTrackingSessionInternal(booking, "PROVIDER_ARRIVED");
		}
		return mapBookingResponse(booking);
	}
}
