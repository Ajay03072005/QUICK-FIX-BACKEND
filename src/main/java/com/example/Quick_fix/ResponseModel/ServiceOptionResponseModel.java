package com.example.Quick_fix.ResponseModel;

import java.io.Serializable;
import java.math.BigDecimal;

import lombok.Data;

@Data
public class ServiceOptionResponseModel implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long id;
    private Long groupId;
    private String optionName;
    private BigDecimal additionalCharge;
    private Boolean active;
}
