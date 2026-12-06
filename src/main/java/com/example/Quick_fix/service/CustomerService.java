package com.example.Quick_fix.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;

import com.example.Quick_fix.Entity.CustomerAddressEntity;
import com.example.Quick_fix.Entity.CustomerAuthEntity;
import com.example.Quick_fix.Entity.CustomerContactEntity;
import com.example.Quick_fix.Entity.CustomerEntity;
import com.example.Quick_fix.Enums.CustomerStatus;
import com.example.Quick_fix.ResponseModel.CustomerAddressResponseModel;
import com.example.Quick_fix.ResponseModel.CustomerAuthResponseModel;
import com.example.Quick_fix.ResponseModel.CustomerContactResponseModel;
import com.example.Quick_fix.ResponseModel.CustomerResponseModel;
import com.example.Quick_fix.commons.Common;
import com.example.Quick_fix.repository.CustomerAddressRepository;
import com.example.Quick_fix.repository.CustomerAuthRepository;
import com.example.Quick_fix.repository.CustomerContactRepository;
import com.example.Quick_fix.repository.CustomerRepository;
import com.example.Quick_fix.requestModel.CustomerAddressRequestModel;
import com.example.Quick_fix.requestModel.CustomerAuthRequestModel;
import com.example.Quick_fix.requestModel.CustomerContactRequestModel;
import com.example.Quick_fix.requestModel.CustomerRegisterRequestModel;
import com.example.Quick_fix.requestModel.CustomerRequestModel;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
@Transactional
public class CustomerService {

	private final CustomerRepository customerRepository;
	private final CustomerAuthRepository customerAuthRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final CustomerContactRepository customerContactRepository;
	private final PasswordEncoder passwordEncoder;
	private final com.example.Quick_fix.config.JwtTokenProvider jwtTokenProvider;
	private final Common commons;
	

	// =========================================================
	// CUSTOMER
	// =========================================================

	@PreAuthorize("hasRole('ADMIN')")
	public CustomerResponseModel createCustomer(CustomerRequestModel request) {
		if (request == null || request.getFirstName() == null || request.getFirstName().trim().isEmpty()) {
			throw new IllegalArgumentException("First name is required");
		}
		String phone = request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : null;
		if (phone != null && !phone.isEmpty() && customerRepository.existsByPhoneNumber(phone)) {
			throw new RuntimeException("Phone number already registered");
		}

		CustomerEntity customer = new CustomerEntity();

		customer.setFirstName(request.getFirstName().trim());
		customer.setLastName(request.getLastName());
		customer.setPhoneNumber(phone);
		customer.setProfileImage(request.getProfileImage());
		customer.setGender(request.getGender());
		customer.setDateOfBirth(request.getDateOfBirth());
		customer.setStatus(CustomerStatus.ACTIVE);
		customer.setUniqueId(commons.generateUniqueId());
		customer = customerRepository.save(customer);
		return mapCustomerResponse(customer);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerResponseModel getCustomer(String customerUniqueId) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));

		return mapCustomerResponse(customer);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerResponseModel updateCustomer(String customerUniqueId, CustomerRequestModel request) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));

		customer.setFirstName(request.getFirstName());
		customer.setLastName(request.getLastName());
		customer.setPhoneNumber(request.getPhoneNumber());
		customer.setProfileImage(request.getProfileImage());
		customer.setGender(request.getGender());
		customer.setStatus(request.getStatus());
		customer.setDateOfBirth(request.getDateOfBirth());

		customer = customerRepository.save(customer);

		return mapCustomerResponse(customer);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public void deleteCustomer(String customerUniqueId) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));
		// If using CustomerStatus for soft delete
		// customer.setStatus(CustomerStatus.INACTIVE);
		customerRepository.delete(customer);
	}

	// =========================================================
	// AUTH
	// =========================================================

	public String register(CustomerRegisterRequestModel request) {
		String email = request.getEmail() != null ? request.getEmail().trim() : "";
		String phone = request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : "";

		if (customerAuthRepository.existsByEmail(email)) {
			throw new RuntimeException("Email already registered");
		}
		if (!phone.isEmpty() && customerRepository.existsByPhoneNumber(phone)) {
			throw new RuntimeException("Phone number already registered");
		}
		CustomerEntity customer = new CustomerEntity();
		customer.setStatus(CustomerStatus.ACTIVE);
		customer.setFirstName(request.getFirstName().trim());
		customer.setPhoneNumber(phone);
		customer.setDateOfBirth(request.getDateOfBirth());
		customer.setGender(request.getGender());
		customer.setLastName(request.getLastName());
		customer.setUniqueId(commons.generateUniqueId());
		customer = customerRepository.save(customer);
		CustomerAuthEntity auth = new CustomerAuthEntity();
		auth.setCustomer(customer);
		auth.setEmail(email);
		auth.setPassword(passwordEncoder.encode(request.getPassword()));
		auth.setEmailVerified(false);

		auth = customerAuthRepository.save(auth);

		return "Registered SuccessFully please login";
	}

	public CustomerAuthResponseModel login(CustomerAuthRequestModel request) {
		String email = request.getEmail() != null ? request.getEmail().trim() : "";
		CustomerAuthEntity auth = customerAuthRepository.findByEmail(email)
				.orElseThrow(() -> new RuntimeException("Invalid email or password"));
		if (!passwordEncoder.matches(request.getPassword(), auth.getPassword())) {
			throw new RuntimeException("Invalid email or password");
		}
		auth.setLastLoginAt(LocalDateTime.now());
		auth = customerAuthRepository.save(auth);
		CustomerAuthResponseModel response = mapAuthResponse(auth);
		String token = jwtTokenProvider.generateToken(auth.getEmail(), "CUSTOMER", auth.getCustomer().getUniqueId(), auth.getCustomer().getUniqueId());
		response.setToken(token);
		return response;
	}

	// =========================================================
	// ADDRESS
	// =========================================================

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerAddressResponseModel addAddress(String customerUniqueId, CustomerAddressRequestModel request) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));

		CustomerAddressEntity address = new CustomerAddressEntity();

		address.setCustomer(customer);
		address.setAddressType(request.getAddressType());
		address.setAddressLine1(request.getAddressLine1());
		address.setAddressLine2(request.getAddressLine2());
		address.setCity(request.getCity());
		address.setState(request.getState());
		address.setCountry(request.getCountry());
		address.setPostalCode(request.getPostalCode());
		address.setLatitude(request.getLatitude());
		address.setLongitude(request.getLongitude());
		address.setDefaultAddress(request.isDefaultAddress());
		address.setUniqueId(commons.generateUniqueId());
		address = customerAddressRepository.save(address);

		return mapAddressResponse(address);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public List<CustomerAddressResponseModel> getAddresses(String customerUniqueId) {

		if (!customerRepository.existsByuniqueId(customerUniqueId)) {
			throw new RuntimeException("Customer not found");
		}
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		return customerAddressRepository.findByCustomerId(customer.getId()).stream().map(this::mapAddressResponse).toList();
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerAddressResponseModel updateAddress(String customerUniqueId,String addressUniqueId,
			CustomerAddressRequestModel request) {

		CustomerAddressEntity address = customerAddressRepository.findByUniqueId(addressUniqueId)
				.orElseThrow(() -> new RuntimeException("Address not found"));
		
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		if (!address.getCustomer().getId().equals(customer.getId())) {
			throw new RuntimeException("Address does not belong to this customer");
		}

		address.setAddressType(request.getAddressType());
		address.setAddressLine1(request.getAddressLine1());
		address.setAddressLine2(request.getAddressLine2());
		address.setCity(request.getCity());
		address.setState(request.getState());
		address.setCountry(request.getCountry());
		address.setPostalCode(request.getPostalCode());
		address.setLatitude(request.getLatitude());
		address.setLongitude(request.getLongitude());
		address.setDefaultAddress(request.isDefaultAddress());

		address = customerAddressRepository.save(address);

		return mapAddressResponse(address);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public void deleteAddress(String customerUniqueId , String addressUniqueId) {
		
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		CustomerAddressEntity address = customerAddressRepository.findByUniqueId(addressUniqueId)
				.orElseThrow(() -> new RuntimeException("Address not found"));

		if (!address.getCustomer().getId().equals(customer.getId())) {
			throw new RuntimeException("Address does not belong to this customer");
		}

		customerAddressRepository.delete(address);
	}

	// =========================================================
	// CONTACT
	// =========================================================

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerContactResponseModel addContact(String customerUniqueId, CustomerContactRequestModel request) {

		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId)
				.orElseThrow(() -> new RuntimeException("Customer not found"));

		CustomerContactEntity contact = new CustomerContactEntity();

		contact.setCustomer(customer);
		contact.setContactType(request.getContactType());
		contact.setContactValue(request.getContactValue());
		contact.setPrimaryContact(request.isPrimaryContact());
		contact.setVerified(request.isVerified());
		contact.setUniqueId(commons.generateUniqueId());
		contact = customerContactRepository.save(contact);

		return mapContactResponse(contact);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public List<CustomerContactResponseModel> getContacts(String customerUniqueId) {

		if (!customerRepository.existsByuniqueId(customerUniqueId)) {
			throw new RuntimeException("Customer not found");
		}
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		return customerContactRepository.findByCustomerId(customer.getId()).stream().map(this::mapContactResponse).toList();
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public CustomerContactResponseModel updateContact(String customerUniqueId, String ContactUniqueId,
			CustomerContactRequestModel request) {

		CustomerContactEntity contact = customerContactRepository.findByUniqueId(ContactUniqueId)
				.orElseThrow(() -> new RuntimeException("Contact not found"));
		
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		if (!contact.getCustomer().getId().equals(customer.getId())) {
			throw new RuntimeException("Contact does not belong to this customer");
		}

		contact.setContactType(request.getContactType());
		contact.setContactValue(request.getContactValue());
		contact.setPrimaryContact(request.isPrimaryContact());
		contact.setVerified(request.isVerified());

		contact = customerContactRepository.save(contact);

		return mapContactResponse(contact);
	}

	@PreAuthorize("@accessControl.isCustomer(authentication, #customerUniqueId)")
	public void deleteContact(String customerUniqueId, String ContactUniqueId) {

		CustomerContactEntity contact = customerContactRepository.findByUniqueId(ContactUniqueId)
				.orElseThrow(() -> new RuntimeException("Contact not found"));
		CustomerEntity customer = customerRepository.findByUniqueId(customerUniqueId).orElseThrow();
		if (!contact.getCustomer().getId().equals(customer.getId())) {
			throw new RuntimeException("Contact does not belong to this customer");
		}

		customerContactRepository.delete(contact);
	}

	// =========================================================
	// MAPPERS
	// =========================================================

	private CustomerResponseModel mapCustomerResponse(CustomerEntity customer) {

		CustomerResponseModel response = new CustomerResponseModel();

		response.setId(customer.getId());
		response.setUniqueId(customer.getUniqueId());
		response.setFirstName(customer.getFirstName());
		response.setLastName(customer.getLastName());
		response.setPhoneNumber(customer.getPhoneNumber());
		response.setProfileImage(customer.getProfileImage());
		response.setGender(customer.getGender());
		response.setStatus(customer.getStatus());
		response.setDateOfBirth(customer.getDateOfBirth());

		return response;
	}

	private CustomerAuthResponseModel mapAuthResponse(CustomerAuthEntity auth) {

		CustomerAuthResponseModel response = new CustomerAuthResponseModel();

		response.setId(auth.getId());
		response.setCustomerId(auth.getCustomer().getId());
		response.setCustomerUniqueId(auth.getCustomer().getUniqueId());
		response.setEmail(auth.getEmail());
		response.setEmailVerified(auth.isEmailVerified());
		response.setLastLoginAt(auth.getLastLoginAt());
		response.setToken(java.util.UUID.randomUUID().toString());

		return response;
	}

	private CustomerAddressResponseModel mapAddressResponse(CustomerAddressEntity address) {

		CustomerAddressResponseModel response = new CustomerAddressResponseModel();

		response.setId(address.getId());
		response.setCustomerId(address.getCustomer().getId());
		response.setAddressType(address.getAddressType());
		response.setAddressLine1(address.getAddressLine1());
		response.setAddressLine2(address.getAddressLine2());
		response.setCity(address.getCity());
		response.setState(address.getState());
		response.setCountry(address.getCountry());
		response.setPostalCode(address.getPostalCode());
		response.setLatitude(address.getLatitude());
		response.setLongitude(address.getLongitude());
		response.setUniqueId(address.getUniqueId());
		response.setDefaultAddress(address.isDefaultAddress());

		return response;
	}

	private CustomerContactResponseModel mapContactResponse(CustomerContactEntity contact) {

		CustomerContactResponseModel response = new CustomerContactResponseModel();

		response.setId(contact.getId());
		response.setCustomerId(contact.getCustomer().getId());
		response.setContactType(contact.getContactType());
		response.setContactValue(contact.getContactValue());
		response.setPrimaryContact(contact.isPrimaryContact());
		response.setVerified(contact.isVerified());
		response.setUniqueId(contact.getUniqueId());
		return response;
	}
}
