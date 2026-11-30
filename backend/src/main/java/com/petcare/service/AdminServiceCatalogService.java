package com.petcare.service;

import com.petcare.dto.service.ServiceAdminDtos.CategoryRequest;
import com.petcare.dto.service.ServiceAdminDtos.PricingMatrixRequest;
import com.petcare.dto.service.ServiceAdminDtos.ServiceItemRequest;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;

import java.util.List;

public interface AdminServiceCatalogService {

    List<ServiceCategory> listCategories();

    ServiceCategory createCategory(CategoryRequest request);

    ServiceCategory updateCategory(Long id, CategoryRequest request);

    void deleteCategory(Long id);

    List<ServiceItem> listServices(Long categoryId, String itemType, Integer status, String keyword);

    ServiceItem createService(ServiceItemRequest request);

    ServiceItem updateService(Long id, ServiceItemRequest request);

    void deleteService(Long id);

    List<ServicePricing> listPricings(Long serviceId);

    List<ServicePricing> savePricingMatrix(Long serviceId, PricingMatrixRequest request);
}
