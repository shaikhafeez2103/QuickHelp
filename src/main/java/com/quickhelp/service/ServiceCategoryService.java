package com.quickhelp.service;

import com.quickhelp.dto.ServiceCategoryRequest;
import com.quickhelp.entity.ServiceCategory;
import com.quickhelp.entity.User;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.ServiceCategoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ServiceCategoryService {

    private final ServiceCategoryRepository serviceCategoryRepository;
    private final ActivityLogService activityLogService;
    private BigDecimal defaultHourlyRate;

    public ServiceCategoryService(
            ServiceCategoryRepository serviceCategoryRepository,
            ActivityLogService activityLogService,
            @Value("${app.service.default-hourly-rate:60.00}") BigDecimal defaultHourlyRate) {
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.activityLogService = activityLogService;
        this.defaultHourlyRate = defaultHourlyRate;
    }

    @Transactional(readOnly = true)
    public List<ServiceCategory> getActiveCategories() {
        return serviceCategoryRepository.findByActiveTrueOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public List<ServiceCategory> getAllCategories() {
        return serviceCategoryRepository.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public ServiceCategory getCategoryById(Long id) {
        return serviceCategoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service category not found."));
    }

    @Transactional
    public ServiceCategory createCategory(ServiceCategoryRequest req, User admin) {
        String code = req.getCode().trim().toUpperCase().replace(" ", "_");
        if (serviceCategoryRepository.existsByCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "Service category code already exists: " + code);
        }

        ServiceCategory sc = new ServiceCategory();
        sc.setCode(code);
        sc.setName(req.getName().trim());
        sc.setDescription(req.getDescription().trim());
        sc.setSubServices(req.getSubServices());
        sc.setSafetyNotice(req.getSafetyNotice());
        sc.setHourlyRate(req.getHourlyRate() != null ? req.getHourlyRate() : defaultHourlyRate);
        sc.setIconName(req.getIconName() != null ? req.getIconName() : "bi-shield-check");
        sc.setActive(req.getActive() == null || req.getActive());
        sc = serviceCategoryRepository.save(sc);

        activityLogService.log(admin, "SERVICE_CATEGORY_CREATED", "ServiceCategory", sc.getId(),
                "Created service category: " + sc.getName() + " (₹" + sc.getHourlyRate() + "/hr)");
        return sc;
    }

    @Transactional
    public ServiceCategory updateCategory(Long id, ServiceCategoryRequest req, User admin) {
        ServiceCategory sc = getCategoryById(id);
        sc.setName(req.getName().trim());
        sc.setDescription(req.getDescription().trim());
        if (req.getSubServices() != null) sc.setSubServices(req.getSubServices());
        if (req.getSafetyNotice() != null) sc.setSafetyNotice(req.getSafetyNotice());
        if (req.getHourlyRate() != null) sc.setHourlyRate(req.getHourlyRate());
        if (req.getIconName() != null) sc.setIconName(req.getIconName());
        if (req.getActive() != null) sc.setActive(req.getActive());
        sc = serviceCategoryRepository.save(sc);

        activityLogService.log(admin, "SERVICE_CATEGORY_UPDATED", "ServiceCategory", sc.getId(),
                "Updated service category: " + sc.getName() + " (₹" + sc.getHourlyRate() + "/hr)");
        return sc;
    }

    @Transactional
    public void updateGlobalHourlyRate(BigDecimal newHourlyRate, User admin) {
        if (newHourlyRate == null || newHourlyRate.compareTo(new BigDecimal("10.00")) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hourly rate must be at least ₹10.00.");
        }
        this.defaultHourlyRate = newHourlyRate;
        List<ServiceCategory> all = serviceCategoryRepository.findAll();
        for (ServiceCategory sc : all) {
            sc.setHourlyRate(newHourlyRate);
        }
        serviceCategoryRepository.saveAll(all);
        activityLogService.log(admin, "SERVICE_CHARGES_UPDATED", "ServiceCategory", null,
                "Updated platform hourly rate across all categories to ₹" + newHourlyRate + "/hr");
    }

    public BigDecimal getDefaultHourlyRate() {
        return defaultHourlyRate;
    }
}
