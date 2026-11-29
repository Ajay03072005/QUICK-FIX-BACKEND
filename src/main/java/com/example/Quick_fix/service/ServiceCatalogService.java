package com.example.Quick_fix.service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Quick_fix.Entity.ServiceEntity;
import com.example.Quick_fix.ResponseModel.ServiceResponseModel;
import com.example.Quick_fix.cache.CacheInvalidationService;
import com.example.Quick_fix.repository.ServiceRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final CacheInvalidationService cacheInvalidationService;

    @Transactional(readOnly = true)
    @Cacheable(value = "services", key = "'all'")
    public List<ServiceResponseModel> getAllServices() {
        return serviceRepository.findAll().stream()
                .filter(service -> Boolean.TRUE.equals(service.getActive()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "services", key = "#uniqueId")
    public ServiceResponseModel getServiceByUniqueId(String uniqueId) {
        return toResponse(serviceRepository.findByUniqueId(uniqueId)
                .orElseThrow(() -> new RuntimeException("Service not found")));
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "service-categories", key = "'all'")
    public List<String> getAllCategories() {
        return serviceRepository.findAll().stream()
                .filter(service -> Boolean.TRUE.equals(service.getActive()) && service.getServiceType() != null)
                .map(ServiceEntity::getServiceType)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public void evictService(String uniqueId) {
        cacheInvalidationService.evict("services", uniqueId);
        cacheInvalidationService.evict("services", "all");
        cacheInvalidationService.clear("service-categories");
    }

    public ServiceResponseModel toResponse(ServiceEntity service) {
        ServiceResponseModel response = new ServiceResponseModel();
        response.setId(service.getId());
        response.setUniqueId(service.getUniqueId());
        response.setServiceType(service.getServiceType());
        response.setPricingModel(service.getPricingModel() != null ? service.getPricingModel() : "FIXED");
        response.setDescription(service.getDescription());
        response.setServiceCharge(service.getServiceCharge());
        response.setActive(service.getActive());
        return response;
    }
}
