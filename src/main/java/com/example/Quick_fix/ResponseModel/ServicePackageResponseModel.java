package com.example.Quick_fix.ResponseModel;

import java.io.Serializable;
import java.math.BigDecimal;

import lombok.Data;

@Data
public class ServicePackageResponseModel implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long id;
    private Integer serviceId;
    private String packageName;
    private String description;
    private BigDecimal packagePrice;
    private Boolean active;
}
