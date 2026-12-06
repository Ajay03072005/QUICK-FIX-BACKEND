package com.example.Quick_fix.requestModel;

import com.example.Quick_fix.Enums.AddressType;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CustomerAddressRequestModel {

    private AddressType addressType;

    @NotBlank(message = "Address line 1 is required")
    private String addressLine1;

    private String addressLine2;

    @NotBlank(message = "City is required")
    private String city;

    @NotBlank(message = "State is required")
    private String state;

    @NotBlank(message = "Country is required")
    private String country;

    @NotBlank(message = "Postal code is required")
    private String postalCode;

    private Double latitude;

    private Double longitude;

    private boolean defaultAddress;
}
