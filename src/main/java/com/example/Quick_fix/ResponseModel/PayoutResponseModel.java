package com.example.Quick_fix.ResponseModel;

import java.time.LocalDateTime;

import com.example.Quick_fix.Entity.PayoutEntity;

import lombok.Data;

@Data
public class PayoutResponseModel {
    private Long id;
    private String uniqueId;
    private String providerUniqueId;
    private Double amount;
    private String status;
    private String providerPayoutRef;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static PayoutResponseModel from(PayoutEntity payout) {
        PayoutResponseModel response = new PayoutResponseModel();
        response.setId(payout.getId());
        response.setUniqueId(payout.getUniqueId());
        response.setProviderUniqueId(payout.getProvider().getUniqueId());
        response.setAmount(payout.getAmount());
        response.setStatus(payout.getStatus());
        response.setProviderPayoutRef(payout.getProviderPayoutRef());
        response.setPaidAt(payout.getPaidAt());
        response.setCreatedAt(payout.getCreatedAt());
        response.setUpdatedAt(payout.getUpdatedAt());
        return response;
    }
}
