package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.typehandler.StringListTypeHandler;
import com.petcare.dto.service.ServiceAdminDtos.CategoryRequest;
import com.petcare.dto.service.ServiceAdminDtos.PricingEntry;
import com.petcare.dto.service.ServiceAdminDtos.PricingMatrixRequest;
import com.petcare.dto.service.ServiceAdminDtos.ServiceItemRequest;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;
import com.petcare.mapper.ServiceCategoryMapper;
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.service.AdminServiceCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminServiceCatalogServiceImpl implements AdminServiceCatalogService {

    private static final Set<String> VALID_APPLICABLE_SPECIES = Set.of("DOG", "CAT", "ALL");

    private final ServiceCategoryMapper serviceCategoryMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final ServicePricingMapper servicePricingMapper;

    @Override
    public List<ServiceCategory> listCategories() {
        return serviceCategoryMapper.selectList(new LambdaQueryWrapper<ServiceCategory>()
                .orderByAsc(ServiceCategory::getSortOrder, ServiceCategory::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceCategory createCategory(CategoryRequest request) {
        String name = request.name().trim();
        assertCategoryNameUnique(name, null);

        ServiceCategory category = new ServiceCategory();
        category.setName(name);
        category.setIcon(trimToNull(request.icon()));
        category.setSortOrder(request.sortOrder() != null ? request.sortOrder() : 0);
        category.setStatus(normalizeFlag(request.status(), 1, "分类状态"));
        serviceCategoryMapper.insert(category);
        return category;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceCategory updateCategory(Long id, CategoryRequest request) {
        ServiceCategory category = requireCategory(id);
        String name = request.name().trim();
        assertCategoryNameUnique(name, id);

        String icon = trimToNull(request.icon());
        Integer sortOrder = request.sortOrder() != null ? request.sortOrder() : category.getSortOrder();
        Integer status = request.status() != null
                ? normalizeFlag(request.status(), 1, "分类状态")
                : category.getStatus();
        LocalDateTime now = LocalDateTime.now();

        serviceCategoryMapper.update(null, new LambdaUpdateWrapper<ServiceCategory>()
                .eq(ServiceCategory::getId, id)
                .set(ServiceCategory::getName, name)
                .set(ServiceCategory::getIcon, icon)
                .set(ServiceCategory::getSortOrder, sortOrder)
                .set(ServiceCategory::getStatus, status)
                .set(ServiceCategory::getUpdatedAt, now));

        ServiceCategory updated = serviceCategoryMapper.selectById(id);
        if (updated != null) {
            return updated;
        }
        category.setName(name);
        category.setIcon(icon);
        category.setSortOrder(sortOrder);
        category.setStatus(status);
        category.setUpdatedAt(now);
        return category;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        requireCategory(id);
        long serviceCount = serviceItemMapper.selectCount(new LambdaQueryWrapper<ServiceItem>()
                .eq(ServiceItem::getCategoryId, id));
        if (serviceCount > 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "该分类下仍存在服务项目，请先移除或迁移服务后再删除");
        }
        serviceCategoryMapper.deleteById(id);
    }

    @Override
    public List<ServiceItem> listServices(Long categoryId, String itemType, Integer status, String keyword) {
        LambdaQueryWrapper<ServiceItem> wrapper = new LambdaQueryWrapper<ServiceItem>()
                .orderByAsc(ServiceItem::getSortOrder, ServiceItem::getId);
        if (categoryId != null) {
            wrapper.eq(ServiceItem::getCategoryId, categoryId);
        }
        if (StringUtils.hasText(itemType)) {
            wrapper.eq(ServiceItem::getItemType, itemType.trim().toUpperCase());
        }
        if (status != null) {
            wrapper.eq(ServiceItem::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(ServiceItem::getName, kw).or().like(ServiceItem::getSummary, kw));
        }
        return serviceItemMapper.selectList(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceItem createService(ServiceItemRequest request) {
        requireCategory(request.categoryId());
        String species = normalizeApplicableSpecies(request.applicableSpecies());

        ServiceItem item = new ServiceItem();
        item.setCategoryId(request.categoryId());
        item.setName(request.name().trim());
        item.setItemType(request.itemType().name());
        item.setApplicableSpecies(species);
        item.setCoverUrl(trimToNull(request.coverUrl()));
        item.setSummary(trimToNull(request.summary()));
        item.setServiceSteps(sanitizeSteps(request.serviceSteps()));
        item.setIsFeatured(normalizeFlag(request.isFeatured(), 0, "是否首页推荐"));
        item.setSortOrder(request.sortOrder() != null ? request.sortOrder() : 0);
        item.setStatus(normalizeFlag(request.status(), 1, "上架状态"));
        serviceItemMapper.insert(item);
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceItem updateService(Long id, ServiceItemRequest request) {
        ServiceItem item = requireService(id);
        requireCategory(request.categoryId());
        String species = normalizeApplicableSpecies(request.applicableSpecies());

        String name = request.name().trim();
        String coverUrl = trimToNull(request.coverUrl());
        String summary = trimToNull(request.summary());
        List<String> steps = sanitizeSteps(request.serviceSteps());
        List<String> stepsToPersist = steps.isEmpty() ? null : steps;
        Integer isFeatured = request.isFeatured() != null
                ? normalizeFlag(request.isFeatured(), 0, "是否首页推荐")
                : item.getIsFeatured();
        Integer sortOrder = request.sortOrder() != null ? request.sortOrder() : item.getSortOrder();
        Integer status = request.status() != null
                ? normalizeFlag(request.status(), 1, "上架状态")
                : item.getStatus();
        LocalDateTime now = LocalDateTime.now();

        serviceItemMapper.update(null, new LambdaUpdateWrapper<ServiceItem>()
                .eq(ServiceItem::getId, id)
                .set(ServiceItem::getCategoryId, request.categoryId())
                .set(ServiceItem::getName, name)
                .set(ServiceItem::getItemType, request.itemType().name())
                .set(ServiceItem::getApplicableSpecies, species)
                .set(ServiceItem::getCoverUrl, coverUrl)
                .set(ServiceItem::getSummary, summary)
                .set(ServiceItem::getServiceSteps, stepsToPersist,
                        "jdbcType=VARCHAR,typeHandler=" + StringListTypeHandler.class.getName())
                .set(ServiceItem::getIsFeatured, isFeatured)
                .set(ServiceItem::getSortOrder, sortOrder)
                .set(ServiceItem::getStatus, status)
                .set(ServiceItem::getUpdatedAt, now));

        ServiceItem updated = serviceItemMapper.selectById(id);
        if (updated != null) {
            return updated;
        }
        item.setCategoryId(request.categoryId());
        item.setName(name);
        item.setItemType(request.itemType().name());
        item.setApplicableSpecies(species);
        item.setCoverUrl(coverUrl);
        item.setSummary(summary);
        item.setServiceSteps(steps);
        item.setIsFeatured(isFeatured);
        item.setSortOrder(sortOrder);
        item.setStatus(status);
        item.setUpdatedAt(now);
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteService(Long id) {
        requireService(id);
        serviceItemMapper.deleteById(id);
    }

    @Override
    public List<ServicePricing> listPricings(Long serviceId) {
        requireService(serviceId);
        return queryPricingsByServiceId(serviceId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ServicePricing> savePricingMatrix(Long serviceId, PricingMatrixRequest request) {
        requireService(serviceId);

        Set<String> seenKeys = new HashSet<>();
        for (PricingEntry entry : request.pricings()) {
            String key = pricingKey(entry.species().name(), entry.sizeLevel().name(), entry.coatType().name());
            if (!seenKeys.add(key)) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "阶梯定价存在重复规格组合: " + key);
            }
            normalizeFlag(entry.enabled(), 1, "规格启用状态");
        }

        List<ServicePricing> existingRows = servicePricingMapper.selectAllByServiceIdIncludeDeleted(serviceId);
        Map<String, ServicePricing> existingMap = new LinkedHashMap<>();
        for (ServicePricing row : existingRows) {
            existingMap.put(pricingKey(row.getSpecies(), row.getSizeLevel(), row.getCoatType()), row);
        }

        for (PricingEntry entry : request.pricings()) {
            String key = pricingKey(entry.species().name(), entry.sizeLevel().name(), entry.coatType().name());
            int enabled = normalizeFlag(entry.enabled(), 1, "规格启用状态");
            ServicePricing existing = existingMap.get(key);
            if (existing != null) {
                existing.setPrice(entry.price());
                existing.setDurationMinutes(entry.durationMinutes());
                existing.setEnabled(enabled);
                existing.setDeleted(0);
                servicePricingMapper.restoreAndUpdatePricing(existing);
            } else {
                ServicePricing created = new ServicePricing();
                created.setServiceId(serviceId);
                created.setSpecies(entry.species().name());
                created.setSizeLevel(entry.sizeLevel().name());
                created.setCoatType(entry.coatType().name());
                created.setPrice(entry.price());
                created.setDurationMinutes(entry.durationMinutes());
                created.setEnabled(enabled);
                servicePricingMapper.insert(created);
            }
        }

        for (Map.Entry<String, ServicePricing> mapEntry : existingMap.entrySet()) {
            if (seenKeys.contains(mapEntry.getKey())) {
                continue;
            }
            ServicePricing row = mapEntry.getValue();
            boolean notDeleted = row.getDeleted() == null || row.getDeleted() == 0;
            if (notDeleted && !Integer.valueOf(0).equals(row.getEnabled())) {
                row.setEnabled(0);
                row.setUpdatedAt(null);
                servicePricingMapper.updateById(row);
            }
        }

        return queryPricingsByServiceId(serviceId);
    }

    private ServiceCategory requireCategory(Long id) {
        ServiceCategory category = serviceCategoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "服务分类不存在");
        }
        return category;
    }

    private ServiceItem requireService(Long id) {
        ServiceItem item = serviceItemMapper.selectById(id);
        if (item == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "服务项目不存在");
        }
        return item;
    }

    private void assertCategoryNameUnique(String name, Long excludeId) {
        LambdaQueryWrapper<ServiceCategory> wrapper = new LambdaQueryWrapper<ServiceCategory>()
                .eq(ServiceCategory::getName, name);
        if (excludeId != null) {
            wrapper.ne(ServiceCategory::getId, excludeId);
        }
        if (serviceCategoryMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "服务分类名称已存在");
        }
    }

    private List<ServicePricing> queryPricingsByServiceId(Long serviceId) {
        return servicePricingMapper.selectList(new LambdaQueryWrapper<ServicePricing>()
                .eq(ServicePricing::getServiceId, serviceId)
                .orderByAsc(
                        ServicePricing::getSpecies,
                        ServicePricing::getSizeLevel,
                        ServicePricing::getCoatType,
                        ServicePricing::getId
                ));
    }

    private String normalizeApplicableSpecies(String applicableSpecies) {
        String normalized = applicableSpecies == null ? "" : applicableSpecies.trim().toUpperCase();
        if (!VALID_APPLICABLE_SPECIES.contains(normalized)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "适用物种仅支持 DOG、CAT 或 ALL");
        }
        return normalized;
    }

    private int normalizeFlag(Integer value, int defaultValue, String fieldLabel) {
        if (value == null) {
            return defaultValue;
        }
        if (value != 0 && value != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, fieldLabel + "仅支持 0 或 1");
        }
        return value;
    }

    private List<String> sanitizeSteps(List<String> steps) {
        if (steps == null || steps.isEmpty()) {
            return Collections.emptyList();
        }
        return steps.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .toList();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String pricingKey(String species, String sizeLevel, String coatType) {
        return species + ":" + sizeLevel + ":" + coatType;
    }
}
