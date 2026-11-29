package com.example.Quick_fix.ResponseModel;

import java.io.Serializable;
import lombok.Data;

@Data
public class ServiceGuidanceItemResponseModel implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long id;
    private String itemType; // SKILL, TOOL, MATERIAL
    private String name;
    private Boolean mandatory;
    private String notes;
}
