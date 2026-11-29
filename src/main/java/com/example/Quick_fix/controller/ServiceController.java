package com.example.Quick_fix.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.Quick_fix.ResponseModel.*;
import com.example.Quick_fix.requestModel.PricingCalculationRequestModel;
import com.example.Quick_fix.service.DynamicPricingService;
import com.example.Quick_fix.service.ServiceCatalogService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/services")
@RequiredArgsConstructor
public class ServiceController {
    private final ServiceCatalogService serviceCatalogService;
    private final DynamicPricingService dynamicPricingService;

    @GetMapping
    public ResponseEntity<List<ServiceResponseModel>> getAllServices() {
        return ResponseEntity.ok(serviceCatalogService.getAllServices());
    }

    @GetMapping("/categories")
    public ResponseEntity<List<String>> getAllCategories() {
        return ResponseEntity.ok(serviceCatalogService.getAllCategories());
    }

    @GetMapping("/{uniqueId}")
    public ResponseEntity<ServiceResponseModel> getService(@PathVariable String uniqueId) {
        return ResponseEntity.ok(serviceCatalogService.getServiceByUniqueId(uniqueId));
    }

    @GetMapping("/{uniqueId}/pricing")
    public ResponseEntity<ServicePricingConfigResponseModel> getServicePricingConfig(@PathVariable String uniqueId) {
        return ResponseEntity.ok(dynamicPricingService.getPricingConfig(uniqueId));
    }

    @GetMapping("/{uniqueId}/options")
    public ResponseEntity<List<ServiceOptionGroupResponseModel>> getServiceOptions(@PathVariable String uniqueId) {
        return ResponseEntity.ok(dynamicPricingService.getOptionGroups(uniqueId));
    }

    @GetMapping("/{uniqueId}/packages")
    public ResponseEntity<List<ServicePackageResponseModel>> getServicePackages(@PathVariable String uniqueId) {
        return ResponseEntity.ok(dynamicPricingService.getPackages(uniqueId));
    }

    @PostMapping("/calculate-price")
    public ResponseEntity<PricingCalculationResponseModel> calculatePrice(@RequestBody PricingCalculationRequestModel request) {
        return ResponseEntity.ok(dynamicPricingService.calculatePrice(request));
    }
}
