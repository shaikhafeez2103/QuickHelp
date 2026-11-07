package com.quickhelp.controller;

import com.quickhelp.entity.ServiceCategory;
import com.quickhelp.service.ServiceCategoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/services")
public class ServiceCategoryController {

    private final ServiceCategoryService serviceCategoryService;

    public ServiceCategoryController(ServiceCategoryService serviceCategoryService) {
        this.serviceCategoryService = serviceCategoryService;
    }

    @GetMapping
    public ResponseEntity<List<ServiceCategory>> listActiveServices() {
        return ResponseEntity.ok(serviceCategoryService.getActiveCategories());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ServiceCategory> getServiceDetails(@PathVariable Long id) {
        return ResponseEntity.ok(serviceCategoryService.getCategoryById(id));
    }
}
