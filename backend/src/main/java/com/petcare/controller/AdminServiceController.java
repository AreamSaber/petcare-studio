package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.Result;
import com.petcare.dto.service.ServiceAdminDtos.CategoryRequest;
import com.petcare.dto.service.ServiceAdminDtos.PricingMatrixRequest;
import com.petcare.dto.service.ServiceAdminDtos.ServiceItemRequest;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;
import com.petcare.service.AdminServiceCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理员-服务与阶梯定价管理", description = "服务分类、洗护服务项目及阶梯定价矩阵 CRUD")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminServiceController {

    private final AdminServiceCatalogService adminServiceCatalogService;

    @Operation(summary = "查询全部服务分类列表")
    @GetMapping("/service-categories")
    public Result<List<ServiceCategory>> listCategories() {
        return Result.ok(adminServiceCatalogService.listCategories());
    }

    @Operation(summary = "新增服务分类")
    @AuditLog(module = "SERVICE", action = "CREATE_CATEGORY")
    @PostMapping("/service-categories")
    public Result<ServiceCategory> createCategory(@Valid @RequestBody CategoryRequest request) {
        return Result.ok(adminServiceCatalogService.createCategory(request));
    }

    @Operation(summary = "更新服务分类")
    @AuditLog(module = "SERVICE", action = "UPDATE_CATEGORY")
    @PutMapping("/service-categories/{id}")
    public Result<ServiceCategory> updateCategory(@PathVariable Long id,
                                                  @Valid @RequestBody CategoryRequest request) {
        return Result.ok(adminServiceCatalogService.updateCategory(id, request));
    }

    @Operation(summary = "删除服务分类")
    @AuditLog(module = "SERVICE", action = "DELETE_CATEGORY")
    @DeleteMapping("/service-categories/{id}")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        adminServiceCatalogService.deleteCategory(id);
        return Result.ok();
    }

    @Operation(summary = "查询服务项目列表")
    @GetMapping("/services")
    public Result<List<ServiceItem>> listServices(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String itemType,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword) {
        return Result.ok(adminServiceCatalogService.listServices(categoryId, itemType, status, keyword));
    }

    @Operation(summary = "新增服务项目")
    @AuditLog(module = "SERVICE", action = "CREATE_SERVICE")
    @PostMapping("/services")
    public Result<ServiceItem> createService(@Valid @RequestBody ServiceItemRequest request) {
        return Result.ok(adminServiceCatalogService.createService(request));
    }

    @Operation(summary = "更新服务项目与上下架状态")
    @AuditLog(module = "SERVICE", action = "UPDATE_SERVICE")
    @PutMapping("/services/{id}")
    public Result<ServiceItem> updateService(@PathVariable Long id,
                                             @Valid @RequestBody ServiceItemRequest request) {
        return Result.ok(adminServiceCatalogService.updateService(id, request));
    }

    @Operation(summary = "删除服务项目")
    @AuditLog(module = "SERVICE", action = "DELETE_SERVICE")
    @DeleteMapping("/services/{id}")
    public Result<Void> deleteService(@PathVariable Long id) {
        adminServiceCatalogService.deleteService(id);
        return Result.ok();
    }

    @Operation(summary = "查询服务阶梯定价矩阵")
    @GetMapping("/services/{id}/pricings")
    public Result<List<ServicePricing>> listPricings(@PathVariable Long id) {
        return Result.ok(adminServiceCatalogService.listPricings(id));
    }

    @Operation(summary = "批量保存服务阶梯定价矩阵")
    @AuditLog(module = "SERVICE", action = "SAVE_PRICING_MATRIX")
    @PutMapping("/services/{id}/pricings")
    public Result<List<ServicePricing>> savePricingMatrix(@PathVariable Long id,
                                                          @Valid @RequestBody PricingMatrixRequest request) {
        return Result.ok(adminServiceCatalogService.savePricingMatrix(id, request));
    }
}
