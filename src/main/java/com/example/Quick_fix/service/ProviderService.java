package com.example.Quick_fix.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;

import com.example.Quick_fix.Entity.ProviderAddressEntity;
import com.example.Quick_fix.Entity.ProviderAuthEntity;
import com.example.Quick_fix.Entity.ProviderContactEntity;
import com.example.Quick_fix.Entity.ProviderDocumentEntity;
import com.example.Quick_fix.Entity.ProviderEntity;
import com.example.Quick_fix.Entity.ProviderServiceHistoryEntity;

import com.example.Quick_fix.ResponseModel.ProviderAddressReponseModel;
import com.example.Quick_fix.ResponseModel.ProviderServiceHistoryReponseModel;
import com.example.Quick_fix.ResponseModel.ProviderAuthResponseModel;
import com.example.Quick_fix.ResponseModel.ProviderContactResponseModel;
import com.example.Quick_fix.ResponseModel.ProviderDocumentReponseModel;
import com.example.Quick_fix.ResponseModel.ProviderResponseModel;
import com.example.Quick_fix.ResponseModel.ProviderServiceHistoryReponseModel;

import com.example.Quick_fix.repository.ProviderAuthRepository;
import com.example.Quick_fix.repository.ProviderAddressRepository;
import com.example.Quick_fix.repository.ProviderServiceHistoryRepository;
import com.example.Quick_fix.repository.ProviderRepository;

import com.example.Quick_fix.requestModel.ProviderAddressRequestModel;
import com.example.Quick_fix.requestModel.ProviderAuthRequestModel;
import com.example.Quick_fix.requestModel.ProviderContactRequestModel;
import com.example.Quick_fix.requestModel.ProviderDocumentRequestModel;
import com.example.Quick_fix.cache.CacheInvalidationService;
import com.example.Quick_fix.requestModel.ProviderRegisterRequestModel;
import com.example.Quick_fix.requestModel.ProviderRequestModel;
import com.example.Quick_fix.requestModel.ProviderServiceHistoryRequestModel;

import org.springframework.cache.annotation.Cacheable;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProviderService {

	private final ProviderRepository providerRepository;
	private final ProviderAuthRepository providerAuthRepository;
	private final ProviderAddressRepository providerAddressRepository;
	private final ProviderServiceHistoryRepository providerServiceHistoryRepository;
	private final com.example.Quick_fix.repository.ProviderAvailabilityRepository providerAvailabilityRepository;
	private final com.example.Quick_fix.repository.ProviderDocumentRepository providerDocumentRepository;
	private final PasswordEncoder passwordEncoder;
	private final com.example.Quick_fix.config.JwtTokenProvider jwtTokenProvider;
	private final com.example.Quick_fix.commons.Common commons;
	private final CacheInvalidationService cacheInvalidationService;

	@Transactional
	@PreAuthorize("@accessControl.isProvider(authentication, #providerUniqueId)")
	public ProviderServiceHistoryReponseModel addProviderService(String providerUniqueId, ProviderServiceHistoryRequestModel request) {
		ProviderEntity provider = providerRepository.findByUniqueId(providerUniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found"));
		boolean alreadyActive = providerServiceHistoryRepository
				.findByProvider_UniqueIdAndService(providerUniqueId, request.getService()).stream()
				.anyMatch(history -> "ACTIVE".equalsIgnoreCase(history.getStatus()));
		if (alreadyActive) throw new IllegalArgumentException("This service is already in your catalog");

		java.time.LocalDateTime now = java.time.LocalDateTime.now();
		ProviderServiceHistoryEntity history = new ProviderServiceHistoryEntity();
		history.setProvider(provider);
		history.setService(request.getService());
		history.setStartDate(request.getStartDate() == null ? java.time.LocalDate.now() : request.getStartDate());
		history.setEndDate(request.getEndDate());
		history.setStatus("ACTIVE");
		history.setNotes(request.getNotes());
		history.setCreatedDate(now);
		history.setUpdatedDate(now);
		history.setUniqueId(commons.generateUniqueId());
		history = providerServiceHistoryRepository.save(history);

		cacheInvalidationService.evict("provider-services", providerUniqueId);

		ProviderServiceHistoryReponseModel response = new ProviderServiceHistoryReponseModel();
		response.setService(history.getService());
		response.setStartDate(history.getStartDate());
		response.setEndDate(history.getEndDate());
		response.setStatus(history.getStatus());
		response.setNotes(history.getNotes());
		response.setUniqueId(history.getUniqueId());
		response.setCreatedDate(history.getCreatedDate());
		response.setUpdatedDate(history.getUpdatedDate());
		return response;
	}

	@Cacheable(value = "provider-services", key = "#providerUniqueId")
	public List<ProviderServiceHistoryReponseModel> getProviderServices(String providerUniqueId) {
		return providerServiceHistoryRepository.findByProvider_UniqueId(providerUniqueId).stream()
				.filter(history -> "ACTIVE".equalsIgnoreCase(history.getStatus()))
				.map(history -> {
					ProviderServiceHistoryReponseModel m = new ProviderServiceHistoryReponseModel();
					m.setService(history.getService());
					m.setStartDate(history.getStartDate());
					m.setEndDate(history.getEndDate());
					m.setStatus(history.getStatus());
					m.setNotes(history.getNotes());
					m.setUniqueId(history.getUniqueId());
					m.setCreatedDate(history.getCreatedDate());
					m.setUpdatedDate(history.getUpdatedDate());
					return m;
				}).toList();
	}

	@Transactional
	@PreAuthorize("@accessControl.isProvider(authentication, #providerUniqueId)")
	public ProviderAddressReponseModel savePrimaryAddress(String providerUniqueId, ProviderAddressRequestModel request) {
		if (request.getLatitude() == null || request.getLongitude() == null) {
			throw new IllegalArgumentException("Latitude and longitude are required for nearby provider matching");
		}

		ProviderEntity provider = providerRepository.findByUniqueId(providerUniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found"));
		ProviderAddressEntity address = providerAddressRepository
				.findByProvider_UniqueIdAndPrimary(providerUniqueId, true)
				.orElseGet(ProviderAddressEntity::new);

		address.setProvider(provider);
		address.setAddressType(request.getAddressType());
		address.setAddressLine1(request.getAddressLine1());
		address.setAddressLine2(request.getAddressLine2());
		address.setCity(request.getCity());
		address.setState(request.getState());
		address.setCountry(request.getCountry());
		address.setPostalCode(request.getPostalCode());
		address.setLatitude(request.getLatitude());
		address.setLongitude(request.getLongitude());
		address.setPrimary(true);
		if (address.getUniqueId() == null) address.setUniqueId(commons.generateUniqueId());
		address = providerAddressRepository.save(address);

		ProviderAddressReponseModel response = new ProviderAddressReponseModel();
		response.setUniqueId(address.getUniqueId());
		response.setAddressType(address.getAddressType());
		response.setAddressLine1(address.getAddressLine1());
		response.setAddressLine2(address.getAddressLine2());
		response.setCity(address.getCity());
		response.setState(address.getState());
		response.setCountry(address.getCountry());
		response.setPostalCode(address.getPostalCode());
		response.setPrimary(address.getPrimary());
		response.setLatitude(address.getLatitude());
		response.setLongitude(address.getLongitude());
		return response;
	}

	@Transactional
	@PreAuthorize("hasRole('ADMIN')")
	public String createProvider(ProviderRequestModel request) {
		if (request == null || request.getName() == null || request.getName().trim().isEmpty()) {
			throw new IllegalArgumentException("Provider name is required");
		}
		String phone = request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : null;
		if (phone != null && !phone.isEmpty() && providerRepository.existsByPhoneNumber(phone)) {
			throw new RuntimeException("Phone number already registered");
		}

		ProviderEntity providerEntity = new ProviderEntity();
		providerEntity.setName(request.getName().trim());
		providerEntity.setPhoneNumber(phone);
		providerEntity.setEmail(request.getEmail() != null ? request.getEmail().trim() : null);
		providerEntity.setUniqueId(commons.generateUniqueId());
		providerEntity.setAvailabilityStatus("AVAILABLE_NOW");

		List<ProviderAddressEntity> addressEntities = new ArrayList<>();

		if (request.getAddresses() != null) {

			for (ProviderAddressRequestModel addressRequest : request.getAddresses()) {

				ProviderAddressEntity addressEntity = new ProviderAddressEntity();

				addressEntity.setUniqueId(commons.generateUniqueId());
				addressEntity.setAddressType(addressRequest.getAddressType());

				addressEntity.setAddressLine1(addressRequest.getAddressLine1());

				addressEntity.setAddressLine2(addressRequest.getAddressLine2());

				addressEntity.setCity(addressRequest.getCity());

				addressEntity.setState(addressRequest.getState());

				addressEntity.setCountry(addressRequest.getCountry());

				addressEntity.setPostalCode(addressRequest.getPostalCode());

				addressEntity.setPrimary(addressRequest.getPrimary());
				addressEntity.setLatitude(addressRequest.getLatitude());
				addressEntity.setLongitude(addressRequest.getLongitude());

				// CHILD → PARENT
				addressEntity.setProvider(providerEntity);

				addressEntities.add(addressEntity);
			}
		}

		if (request.getAddresses() != null) {
			replaceManagedCollection(providerEntity.getAddresses(), addressEntities,
					providerEntity::setAddresses);
		}
		List<ProviderContactEntity> contactEntities = new ArrayList<>();

		if (request.getContacts() != null) {

			for (ProviderContactRequestModel contactRequest : request.getContacts()) {

				ProviderContactEntity contactEntity = new ProviderContactEntity();

				contactEntity.setUniqueId(commons.generateUniqueId());
				contactEntity.setFirstName(contactRequest.getFirstName());

				contactEntity.setLastName(contactRequest.getLastName());

				contactEntity.setPhoneNumber(contactRequest.getPhoneNumber());

				contactEntity.setEmail(contactRequest.getEmail());

				contactEntity.setPrimary(contactRequest.getPrimary());

				// CHILD → PARENT
				contactEntity.setProvider(providerEntity);

				contactEntities.add(contactEntity);
			}
		}

		if (request.getContacts() != null) {
			replaceManagedCollection(providerEntity.getContacts(), contactEntities,
					providerEntity::setContacts);
		}

		List<ProviderServiceHistoryEntity> serviceEntities = new ArrayList<>();

		if (request.getProviderServices() != null) {
			LocalDateTime now = LocalDateTime.now();
			for (ProviderServiceHistoryRequestModel serviceRequest : request.getProviderServices()) {
				if (serviceRequest.getService() == null || serviceRequest.getService().isBlank()) {
					throw new IllegalArgumentException("Service name is required for provider service entry");
				}

				ProviderServiceHistoryEntity serviceEntity = new ProviderServiceHistoryEntity();

				serviceEntity.setUniqueId(commons.generateUniqueId());
				serviceEntity.setService(serviceRequest.getService().trim());

				serviceEntity.setStartDate(serviceRequest.getStartDate() != null ? serviceRequest.getStartDate() : java.time.LocalDate.now());

				serviceEntity.setEndDate(serviceRequest.getEndDate());

				serviceEntity.setStatus(serviceRequest.getStatus() != null && !serviceRequest.getStatus().isBlank() ? serviceRequest.getStatus() : "ACTIVE");

				serviceEntity.setNotes(serviceRequest.getNotes());

				serviceEntity.setCreatedDate(serviceRequest.getCreatedDate() != null ? serviceRequest.getCreatedDate() : now);

				serviceEntity.setUpdatedDate(serviceRequest.getUpdatedDate() != null ? serviceRequest.getUpdatedDate() : now);

				// CHILD → PARENT
				serviceEntity.setProvider(providerEntity);

				serviceEntities.add(serviceEntity);
			}
		}

		if (request.getProviderServices() != null) {
			replaceManagedCollection(providerEntity.getProviderServices(), serviceEntities,
					providerEntity::setProviderServices);
		}

		List<ProviderDocumentEntity> documentEntities = new ArrayList<>();

		if (request.getDocuments() != null) {

			for (ProviderDocumentRequestModel documentRequest : request.getDocuments()) {
				if (documentRequest.getDocumentType() == null) {
					throw new IllegalArgumentException("Document type is required");
				}

				ProviderDocumentEntity documentEntity = new ProviderDocumentEntity();

				documentEntity.setUniqueId(commons.generateUniqueId());
				documentEntity.setDocumentType(documentRequest.getDocumentType());

				documentEntity.setDocumentNumber(documentRequest.getDocumentNumber());

				documentEntity.setFileName(documentRequest.getFileName());

				documentEntity.setFilePath(documentRequest.getFilePath());

				documentEntity.setFileUrl(documentRequest.getFileUrl());

				documentEntity.setIssueDate(documentRequest.getIssueDate());

				documentEntity.setExpiryDate(documentRequest.getExpiryDate());

				documentEntity.setStatus(documentRequest.getStatus());

				documentEntity.setProvider(providerEntity);

				documentEntities.add(documentEntity);
			}
		}

		if (request.getDocuments() != null) {
			replaceManagedCollection(providerEntity.getDocuments(), documentEntities,
					providerEntity::setDocuments);
		}

		ProviderEntity savedProvider = providerRepository.save(providerEntity);
		return "Created Sucessfully:";
	}

	@Transactional
	public ProviderAuthResponseModel registerProvider(ProviderRegisterRequestModel request) {
		String email = request.getEmail() != null ? request.getEmail().trim() : "";
		String phone = request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : "";
		if (providerAuthRepository.existsByEmail(email)) {
			throw new RuntimeException("Email already registered");
		}
		if (!phone.isEmpty() && providerRepository.existsByPhoneNumber(phone)) {
			throw new RuntimeException("Phone number already registered");
		}

		ProviderEntity provider = new ProviderEntity();
		provider.setName(request.getName().trim());
		provider.setPhoneNumber(phone);
		provider.setEmail(email);
		provider.setUniqueId(commons.generateUniqueId());
		provider.setAvailabilityStatus("AVAILABLE_NOW");
		provider = providerRepository.save(provider);

		ProviderAuthEntity auth = new ProviderAuthEntity();
		auth.setProvider(provider);
		auth.setEmail(email);
		auth.setPassword(passwordEncoder.encode(request.getPassword()));
		auth.setLastLoginAt(LocalDateTime.now());
		providerAuthRepository.save(auth);

		ProviderAuthResponseModel response = mapAuthResponse(auth);
		String token = jwtTokenProvider.generateToken(auth.getEmail(), "PROVIDER", provider.getUniqueId(), String.valueOf(provider.getId()));
		response.setToken(token);
		return response;
	}

	@Transactional
	public ProviderAuthResponseModel loginProvider(ProviderAuthRequestModel request) {
		String email = request.getEmail() != null ? request.getEmail().trim() : "";
		ProviderAuthEntity auth = providerAuthRepository.findByEmail(email)
				.orElseThrow(() -> new RuntimeException("Invalid email or password"));
		if (!passwordEncoder.matches(request.getPassword(), auth.getPassword())) {
			throw new RuntimeException("Invalid email or password");
		}
		auth.setLastLoginAt(LocalDateTime.now());
		providerAuthRepository.save(auth);
		ProviderAuthResponseModel response = mapAuthResponse(auth);
		String token = jwtTokenProvider.generateToken(auth.getEmail(), "PROVIDER", auth.getProvider().getUniqueId(), String.valueOf(auth.getProvider().getId()));
		response.setToken(token);
		return response;
	}

	@Transactional
	public ProviderResponseModel getProviderById(Integer id) {

		ProviderEntity providerEntity = providerRepository.findById(id)
				.orElseThrow(() -> new RuntimeException("Provider not found with id: " + id));
		ensureProviderIdentity(providerEntity);

		return convertToResponse(providerEntity);
	}

	@Transactional
	public ProviderResponseModel getProviderByUniqueId(String uniqueId) {
		return convertToResponse(providerRepository.findByUniqueId(uniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found")));
	}

	@Transactional
	public List<ProviderResponseModel> getAllProviders() {

		List<ProviderEntity> providers = providerRepository.findAll();

		List<ProviderResponseModel> responses = new ArrayList<>();

		for (ProviderEntity provider : providers) {
			ensureProviderIdentity(provider);

			responses.add(convertToResponse(provider));
		}

		return responses;
	}

	@Transactional
	@PreAuthorize("@accessControl.isProvider(authentication, #uniqueId)")
	public ProviderResponseModel updateAvailability(String uniqueId, String status) {
		ProviderEntity provider = providerRepository.findByUniqueId(uniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found"));
		provider.setAvailabilityStatus(status);
		return convertToResponse(providerRepository.save(provider));
	}

	@Transactional
	@PreAuthorize("@accessControl.isProviderId(authentication, #id)")
	public ProviderResponseModel updateAvailability(Integer id, String status) {
		ProviderEntity provider = providerRepository.findById(id)
				.orElseThrow(() -> new RuntimeException("Provider not found"));
		ensureProviderIdentity(provider);
		provider.setAvailabilityStatus(status);
		return convertToResponse(providerRepository.save(provider));
	}

	@Transactional
	public List<com.example.Quick_fix.ResponseModel.ProviderAvailabilityResponseModel> getProviderAvailability(String uniqueId) {
		ProviderEntity provider = providerRepository.findByUniqueId(uniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found"));
		List<com.example.Quick_fix.Entity.ProviderAvailabilityEntity> list = providerAvailabilityRepository.findByProviderId(provider.getId());
		return list.stream().map(avail -> new com.example.Quick_fix.ResponseModel.ProviderAvailabilityResponseModel(
				avail.getId(), avail.getWeekday(), avail.getStartTime(), avail.getEndTime(), avail.isWorkingDay()
		)).toList();
	}

	@Transactional
	@PreAuthorize("@accessControl.isProvider(authentication, #uniqueId)")
	public List<com.example.Quick_fix.ResponseModel.ProviderAvailabilityResponseModel> saveProviderAvailability(
			String uniqueId, List<com.example.Quick_fix.requestModel.ProviderAvailabilityRequestModel> requests) {
		ProviderEntity provider = providerRepository.findByUniqueId(uniqueId)
				.orElseThrow(() -> new RuntimeException("Provider not found"));

		providerAvailabilityRepository.deleteByProviderId(provider.getId());

		List<com.example.Quick_fix.Entity.ProviderAvailabilityEntity> entities = new ArrayList<>();
		boolean hasWorkingDay = false;
		if (requests != null) {
			for (com.example.Quick_fix.requestModel.ProviderAvailabilityRequestModel req : requests) {
				if (req == null || req.getWeekday() == null || req.getWeekday() < 0 || req.getWeekday() > 6) {
					throw new IllegalArgumentException("Weekday must be provided and between 0 and 6");
				}
				com.example.Quick_fix.Entity.ProviderAvailabilityEntity entity = new com.example.Quick_fix.Entity.ProviderAvailabilityEntity();
				entity.setProvider(provider);
				entity.setWeekday(req.getWeekday());
				entity.setStartTime(req.getStartTime());
				entity.setEndTime(req.getEndTime());
				entity.setWorkingDay(req.isWorkingDay());
				hasWorkingDay |= req.isWorkingDay();
				entities.add(entity);
			}
		}

		List<com.example.Quick_fix.Entity.ProviderAvailabilityEntity> saved = providerAvailabilityRepository.saveAll(entities);
		provider.setAvailabilityStatus(hasWorkingDay ? "AVAILABLE_NOW" : "OFFLINE");
		providerRepository.save(provider);
		return saved.stream().map(avail -> new com.example.Quick_fix.ResponseModel.ProviderAvailabilityResponseModel(
				avail.getId(), avail.getWeekday(), avail.getStartTime(), avail.getEndTime(), avail.isWorkingDay()
		)).toList();
	}

	@Transactional
	@PreAuthorize("hasRole('ADMIN')")
	public void updateDocumentStatus(Long documentId, String status) {
		ProviderDocumentEntity doc = providerDocumentRepository.findById(documentId)
				.orElseThrow(() -> new RuntimeException("Document not found"));
		doc.setStatus(status);
		providerDocumentRepository.save(doc);
	}

	@Transactional
	@PreAuthorize("@accessControl.isProviderId(authentication, #id)")
	public ProviderResponseModel updateProvider(Integer id, ProviderRequestModel request) {

		ProviderEntity providerEntity = providerRepository.findById(id)
				.orElseThrow(() -> new RuntimeException("Provider not found with id: " + id));

		providerEntity.setName(request.getName());
		providerEntity.setPhoneNumber(request.getPhoneNumber());
		providerEntity.setEmail(request.getEmail());

		List<ProviderAddressEntity> addressEntities = new ArrayList<>();

		if (request.getAddresses() != null) {

			for (ProviderAddressRequestModel addressRequest : request.getAddresses()) {

				ProviderAddressEntity addressEntity = new ProviderAddressEntity();

				addressEntity.setAddressType(addressRequest.getAddressType());

				addressEntity.setAddressLine1(addressRequest.getAddressLine1());

				addressEntity.setAddressLine2(addressRequest.getAddressLine2());

				addressEntity.setCity(addressRequest.getCity());

				addressEntity.setState(addressRequest.getState());

				addressEntity.setCountry(addressRequest.getCountry());

				addressEntity.setPostalCode(addressRequest.getPostalCode());

				addressEntity.setPrimary(addressRequest.getPrimary());

				addressEntity.setProvider(providerEntity);

				addressEntities.add(addressEntity);
			}
		}

		if (request.getAddresses() != null) {
			replaceManagedCollection(providerEntity.getAddresses(), addressEntities,
					providerEntity::setAddresses);
		}

		List<ProviderContactEntity> contactEntities = new ArrayList<>();

		if (request.getContacts() != null) {

			for (ProviderContactRequestModel contactRequest : request.getContacts()) {

				ProviderContactEntity contactEntity = new ProviderContactEntity();

				contactEntity.setFirstName(contactRequest.getFirstName());

				contactEntity.setLastName(contactRequest.getLastName());

				contactEntity.setPhoneNumber(contactRequest.getPhoneNumber());

				contactEntity.setEmail(contactRequest.getEmail());

				contactEntity.setPrimary(contactRequest.getPrimary());

				contactEntity.setProvider(providerEntity);

				contactEntities.add(contactEntity);
			}
		}

		if (request.getContacts() != null) {
			replaceManagedCollection(providerEntity.getContacts(), contactEntities,
					providerEntity::setContacts);
		}

		List<ProviderServiceHistoryEntity> serviceEntities = new ArrayList<>();

		if (request.getProviderServices() != null) {

			for (ProviderServiceHistoryRequestModel serviceRequest : request.getProviderServices()) {

				ProviderServiceHistoryEntity serviceEntity = new ProviderServiceHistoryEntity();

				serviceEntity.setService(serviceRequest.getService());

				serviceEntity.setStartDate(serviceRequest.getStartDate());

				serviceEntity.setEndDate(serviceRequest.getEndDate());

				serviceEntity.setStatus(serviceRequest.getStatus());

				serviceEntity.setNotes(serviceRequest.getNotes());

				serviceEntity.setCreatedDate(serviceRequest.getCreatedDate());

				serviceEntity.setUpdatedDate(serviceRequest.getUpdatedDate());

				serviceEntity.setProvider(providerEntity);

				serviceEntities.add(serviceEntity);
			}
		}

		if (request.getProviderServices() != null) {
			replaceManagedCollection(providerEntity.getProviderServices(), serviceEntities,
					providerEntity::setProviderServices);
		}

		// -----------------------------------------------------
		// UPDATE DOCUMENTS
		// -----------------------------------------------------

		List<ProviderDocumentEntity> documentEntities = new ArrayList<>();

		if (request.getDocuments() != null) {

			for (ProviderDocumentRequestModel documentRequest : request.getDocuments()) {

				ProviderDocumentEntity documentEntity = new ProviderDocumentEntity();

				documentEntity.setDocumentType(documentRequest.getDocumentType());

				documentEntity.setDocumentNumber(documentRequest.getDocumentNumber());

				documentEntity.setFileName(documentRequest.getFileName());

				documentEntity.setFilePath(documentRequest.getFilePath());

				documentEntity.setFileUrl(documentRequest.getFileUrl());

				documentEntity.setIssueDate(documentRequest.getIssueDate());

				documentEntity.setExpiryDate(documentRequest.getExpiryDate());

				documentEntity.setStatus(documentRequest.getStatus());

				documentEntity.setProvider(providerEntity);

				documentEntities.add(documentEntity);
			}
		}

		if (request.getDocuments() != null) {
			replaceManagedCollection(providerEntity.getDocuments(), documentEntities,
					providerEntity::setDocuments);
		}

		ProviderEntity updatedProvider = providerRepository.save(providerEntity);

		return convertToResponse(updatedProvider);
	}

	private <T> void replaceManagedCollection(List<T> current, List<T> replacements,
			java.util.function.Consumer<List<T>> setter) {
		if (current == null) {
			setter.accept(new ArrayList<>(replacements));
			return;
		}
		current.clear();
		current.addAll(replacements);
	}

	@Transactional
	@PreAuthorize("hasRole('ADMIN')")
	public String deleteProvider(Integer id) {

		ProviderEntity providerEntity = providerRepository.findById(id)
				.orElseThrow(() -> new RuntimeException("Provider not found with id: " + id));

		providerRepository.delete(providerEntity);

		return "Provider deleted successfully with id: " + id;
	}

	private ProviderAuthResponseModel mapAuthResponse(ProviderAuthEntity auth) {
		ProviderAuthResponseModel response = new ProviderAuthResponseModel();
		response.setId(auth.getId());
		response.setProviderId(auth.getProvider().getId());
		response.setProviderUniqueId(auth.getProvider().getUniqueId());
		response.setEmail(auth.getEmail());
		response.setLastLoginAt(auth.getLastLoginAt());
		response.setToken(java.util.UUID.randomUUID().toString());
		return response;
	}

	private ProviderResponseModel convertToResponse(ProviderEntity providerEntity) {

		ProviderResponseModel response = new ProviderResponseModel();
		response.setId(providerEntity.getId());
		response.setUniqueId(providerEntity.getUniqueId());

		response.setName(providerEntity.getName());

		response.setPhoneNumber(providerEntity.getPhoneNumber());

		response.setEmail(providerEntity.getEmail());
		response.setAvailabilityStatus(providerEntity.getAvailabilityStatus());

		List<ProviderAddressReponseModel> addressResponses = new ArrayList<>();

		if (providerEntity.getAddresses() != null) {

			for (ProviderAddressEntity addressEntity : providerEntity.getAddresses()) {

				ProviderAddressReponseModel addressResponse = new ProviderAddressReponseModel();

				addressResponse.setAddressType(addressEntity.getAddressType());

				addressResponse.setAddressLine1(addressEntity.getAddressLine1());

				addressResponse.setAddressLine2(addressEntity.getAddressLine2());

				addressResponse.setCity(addressEntity.getCity());

				addressResponse.setState(addressEntity.getState());

				addressResponse.setCountry(addressEntity.getCountry());

				addressResponse.setPostalCode(addressEntity.getPostalCode());

				addressResponse.setPrimary(addressEntity.getPrimary());
				addressResponse.setUniqueId(addressEntity.getUniqueId());
				addressResponse.setLatitude(addressEntity.getLatitude());
				addressResponse.setLongitude(addressEntity.getLongitude());

				addressResponses.add(addressResponse);
			}
		}

		response.setAddresses(addressResponses);

		// =====================================================
		// CONTACTS
		// =====================================================

		List<ProviderContactResponseModel> contactResponses = new ArrayList<>();

		if (providerEntity.getContacts() != null) {

			for (ProviderContactEntity contactEntity : providerEntity.getContacts()) {

				ProviderContactResponseModel contactResponse = new ProviderContactResponseModel();

				contactResponse.setFirstName(contactEntity.getFirstName());

				contactResponse.setLastName(contactEntity.getLastName());

				contactResponse.setPhoneNumber(contactEntity.getPhoneNumber());

				contactResponse.setEmail(contactEntity.getEmail());

				contactResponse.setPrimary(contactEntity.getPrimary());

				contactResponses.add(contactResponse);
			}
		}

		response.setContacts(contactResponses);

		List<ProviderServiceHistoryReponseModel> serviceResponses = new ArrayList<>();

		if (providerEntity.getProviderServices() != null) {

			for (ProviderServiceHistoryEntity serviceEntity : providerEntity.getProviderServices()) {

				ProviderServiceHistoryReponseModel serviceResponse = new ProviderServiceHistoryReponseModel();

				serviceResponse.setService(serviceEntity.getService());

				serviceResponse.setStartDate(serviceEntity.getStartDate());

				serviceResponse.setEndDate(serviceEntity.getEndDate());

				serviceResponse.setStatus(serviceEntity.getStatus());

				serviceResponse.setNotes(serviceEntity.getNotes());

				serviceResponse.setCreatedDate(serviceEntity.getCreatedDate());

				serviceResponse.setUpdatedDate(serviceEntity.getUpdatedDate());

				serviceResponses.add(serviceResponse);
			}
		}

		response.setProviderServices(serviceResponses);

		List<ProviderDocumentReponseModel> documentResponses = new ArrayList<>();

		if (providerEntity.getDocuments() != null) {

			for (ProviderDocumentEntity documentEntity : providerEntity.getDocuments()) {

				ProviderDocumentReponseModel documentResponse = new ProviderDocumentReponseModel();

				documentResponse.setDocumentType(documentEntity.getDocumentType());

				documentResponse.setDocumentNumber(documentEntity.getDocumentNumber());

				documentResponse.setFileName(documentEntity.getFileName());

				documentResponse.setFilePath(documentEntity.getFilePath());

				documentResponse.setFileUrl(documentEntity.getFileUrl());

				documentResponse.setIssueDate(documentEntity.getIssueDate());

				documentResponse.setExpiryDate(documentEntity.getExpiryDate());

				documentResponse.setStatus(documentEntity.getStatus());

				documentResponses.add(documentResponse);
			}
		}

		response.setDocuments(documentResponses);

		return response;
	}

	private void ensureProviderIdentity(ProviderEntity provider) {
		boolean changed = false;
		if (provider.getUniqueId() == null || provider.getUniqueId().isBlank()) {
			provider.setUniqueId(commons.generateUniqueId());
			changed = true;
		}
		if (provider.getAvailabilityStatus() == null || provider.getAvailabilityStatus().isBlank()) {
			provider.setAvailabilityStatus("AVAILABLE_NOW");
			changed = true;
		}
		if (changed) providerRepository.save(provider);
	}
}
