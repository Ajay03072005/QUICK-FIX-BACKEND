package com.example.Quick_fix.requestModel;

import java.time.LocalDate;

import com.example.Quick_fix.Enums.Gender;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CustomerRegisterRequestModel {

	@NotBlank(message = "Email is required")
	@Email(message = "Email must be valid")
	private String email;

	@NotBlank(message = "Password is required")
	private String password;

	@NotBlank(message = "First name is required")
	private String firstName;

	private String lastName;

	@NotBlank(message = "Phone number is required")
	private String phoneNumber;

	private String profileImage;

	private Gender gender;

	private LocalDate dateOfBirth;
}
