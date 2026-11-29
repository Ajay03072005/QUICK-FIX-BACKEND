package com.example.Quick_fix.ResponseModel;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Data;

@Data
public class ProviderServiceHistoryReponseModel implements Serializable {
	private static final long serialVersionUID = 1L;
	private String service;

	private LocalDate startDate;

	private LocalDate endDate;

	private String status;

	private String notes;

	private String uniqueId;

	private LocalDateTime createdDate;

	private LocalDateTime updatedDate;
}
