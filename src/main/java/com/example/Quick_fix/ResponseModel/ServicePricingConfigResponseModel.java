package com.example.Quick_fix.ResponseModel;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

import lombok.Data;

@Data
public class ServicePricingConfigResponseModel implements Serializable {
    private static final long serialVersionUID = 1L;
    private Integer serviceId;
    private String serviceUniqueId;
    private String serviceName;
    private String serviceType;
    private String pricingModel;
    private BigDecimal baseServiceCharge;
    private Boolean active;
    private List<ServiceOptionGroupResponseModel> optionGroups;
    private List<ServicePackageResponseModel> packages;
}
