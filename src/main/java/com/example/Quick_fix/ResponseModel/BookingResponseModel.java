package com.example.Quick_fix.ResponseModel;

import java.time.LocalDate;
import java.time.LocalTime;

import com.example.Quick_fix.Enums.BookingStatus;
import com.example.Quick_fix.Enums.PaymentStatus;

import lombok.Data;

@Data
public class BookingResponseModel {

	private String uniqueId;

	private String customerUniqueId;

	private String serviceUniqueId;

	private String serviceName;

	private String providerUniqueId;

	private String providerName;

	private String providerPhone;

	private Double providerRating;

	private Integer providerCompletedJobs;

	private Double providerLatitude;

	private Double providerLongitude;

	private boolean trackingActive;

	private String customerName;

	private String addressUniqueId;

	private String recipientName;

	private String recipientPhone;

	private LocalDate bookingDate;

	private LocalTime bookingTime;

	private Double distance;

	private Double servicePrice;

	private Double distanceCharge;

	private Double totalAmount;

	private BookingStatus status;

	private PaymentStatus paymentStatus;

	private String pricingModel;

	private String pricingSnapshotJson;

	private String quotationStatus;

	private String addressLine1;
	private String addressLine2;
	private String city;
	private String state;
	private String country;
	private String postalCode;
	private Double latitude;
	private Double longitude;
}
