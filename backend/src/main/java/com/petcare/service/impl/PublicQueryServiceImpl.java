package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.exception.BusinessException;
import com.petcare.entity.Appointment;
import com.petcare.entity.AppointmentReview;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.Pet;
import com.petcare.entity.ServiceCategory;
import com.petcare.entity.ServiceItem;
import com.petcare.entity.ServicePricing;
import com.petcare.entity.SysBannerNotice;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.AppointmentReviewMapper;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.ServiceCategoryMapper;
import com.petcare.mapper.ServiceItemMapper;
import com.petcare.mapper.ServicePricingMapper;
import com.petcare.mapper.SysBannerNoticeMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.PublicQueryService;
import com.petcare.vo.pub.HomeVO;
import com.petcare.vo.pub.PublicGroomerVO;
import com.petcare.vo.pub.PublicReviewVO;
import com.petcare.vo.pub.PublicServiceVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PublicQueryServiceImpl implements PublicQueryService {

    private final SysBannerNoticeMapper bannerNoticeMapper;
    private final ServiceCategoryMapper serviceCategoryMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final ServicePricingMapper servicePricingMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final AppointmentReviewMapper appointmentReviewMapper;
    private final AppointmentMapper appointmentMapper;
    private final PetMapper petMapper;

    @Override
    public HomeVO getHomeData() {
        HomeVO vo = new HomeVO();
        vo.setBanners(bannerNoticeMapper.selectList(new LambdaQueryWrapper<SysBannerNotice>()
                .eq(SysBannerNotice::getContentType, "BANNER")
                .eq(SysBannerNotice::getStatus, 1)
                .orderByDesc(SysBannerNotice::getIsPinned)
                .orderByAsc(SysBannerNotice::getSortOrder, SysBannerNotice::getId)));
        vo.setNotices(bannerNoticeMapper.selectList(new LambdaQueryWrapper<SysBannerNotice>()
                .eq(SysBannerNotice::getContentType, "NOTICE")
                .eq(SysBannerNotice::getStatus, 1)
                .orderByDesc(SysBannerNotice::getIsPinned)
                .orderByAsc(SysBannerNotice::getSortOrder)
                .orderByDesc(SysBannerNotice::getCreatedAt)));

        List<ServiceCategory> enabledCategories = serviceCategoryMapper.selectList(new LambdaQueryWrapper<ServiceCategory>()
                .eq(ServiceCategory::getStatus, 1));
        Set<Long> enabledCategoryIds = enabledCategories.stream()
                .map(ServiceCategory::getId)
                .collect(Collectors.toSet());
        List<ServiceItem> featuredItems = enabledCategoryIds.isEmpty()
                ? Collections.emptyList()
                : serviceItemMapper.selectList(new LambdaQueryWrapper<ServiceItem>()
                        .eq(ServiceItem::getStatus, 1)
                        .eq(ServiceItem::getIsFeatured, 1)
                        .in(ServiceItem::getCategoryId, enabledCategoryIds)
                        .orderByAsc(ServiceItem::getSortOrder, ServiceItem::getId));
        vo.setFeaturedServices(enrichServices(featuredItems, false));
        vo.setGroomers(listPublicGroomers(null));
        return vo;
    }

    @Override
    public Map<String, Object> listPublicServices(Long categoryId, String itemType, String species, String keyword) {
        List<ServiceCategory> categories = serviceCategoryMapper.selectList(new LambdaQueryWrapper<ServiceCategory>()
                .eq(ServiceCategory::getStatus, 1)
                .orderByAsc(ServiceCategory::getSortOrder, ServiceCategory::getId));
        Set<Long> enabledCategoryIds = categories.stream()
                .map(ServiceCategory::getId)
                .collect(Collectors.toSet());

        List<ServiceItem> items;
        if (enabledCategoryIds.isEmpty() || (categoryId != null && !enabledCategoryIds.contains(categoryId))) {
            items = Collections.emptyList();
        } else {
            LambdaQueryWrapper<ServiceItem> wrapper = new LambdaQueryWrapper<ServiceItem>()
                    .eq(ServiceItem::getStatus, 1)
                    .orderByAsc(ServiceItem::getSortOrder, ServiceItem::getId);
            if (categoryId != null) {
                wrapper.eq(ServiceItem::getCategoryId, categoryId);
            } else {
                wrapper.in(ServiceItem::getCategoryId, enabledCategoryIds);
            }
            if (StringUtils.hasText(itemType)) {
                wrapper.eq(ServiceItem::getItemType, itemType.trim().toUpperCase());
            }
            if (StringUtils.hasText(species) && !"ALL".equalsIgnoreCase(species)) {
                String sp = species.trim().toUpperCase();
                wrapper.in(ServiceItem::getApplicableSpecies, List.of(sp, "ALL"));
            }
            if (StringUtils.hasText(keyword)) {
                String kw = keyword.trim();
                wrapper.and(w -> w.like(ServiceItem::getName, kw).or().like(ServiceItem::getSummary, kw));
            }
            items = serviceItemMapper.selectList(wrapper);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("categories", categories);
        result.put("services", enrichServices(items, true));
        return result;
    }

    @Override
    public Map<String, Object> getPublicServiceDetail(Long id) {
        ServiceItem item = serviceItemMapper.selectById(id);
        if (item == null || !Integer.valueOf(1).equals(item.getStatus())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "服务项目不存在或已下架");
        }
        ServiceCategory category = item.getCategoryId() != null
                ? serviceCategoryMapper.selectById(item.getCategoryId())
                : null;
        if (category == null || !Integer.valueOf(1).equals(category.getStatus())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "服务项目不存在或已下架");
        }
        List<PublicServiceVO> enriched = enrichServices(List.of(item), true);
        if (enriched.isEmpty()) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "服务项目不存在或已下架");
        }
        PublicServiceVO serviceVO = enriched.get(0);

        List<AppointmentReview> reviews = appointmentReviewMapper.selectRecentVisibleByServiceId(id, 10);
        List<PublicReviewVO> recentReviews = (reviews == null || reviews.isEmpty())
                ? Collections.emptyList()
                : enrichReviews(reviews);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", serviceVO);
        data.put("reviews", recentReviews);
        return data;
    }

    @Override
    public List<PublicGroomerVO> listPublicGroomers(String species) {
        LambdaQueryWrapper<GroomerProfile> wrapper = new LambdaQueryWrapper<GroomerProfile>()
                .eq(GroomerProfile::getWorkStatus, 1)
                .orderByDesc(GroomerProfile::getAvgRating, GroomerProfile::getCompletedOrders);
        if (StringUtils.hasText(species) && !"ALL".equalsIgnoreCase(species)) {
            wrapper.in(GroomerProfile::getSpecialtySpecies, List.of(species.trim().toUpperCase(), "ALL"));
        }
        List<GroomerProfile> profiles = groomerProfileMapper.selectList(wrapper);
        if (profiles.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = profiles.stream().map(GroomerProfile::getUserId).collect(Collectors.toSet());
        Map<Long, SysUser> userMap = sysUserMapper.selectBatchIds(userIds).stream()
                .filter(u -> Integer.valueOf(1).equals(u.getStatus()))
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        return profiles.stream()
                .filter(p -> userMap.containsKey(p.getUserId()))
                .map(p -> {
                    SysUser u = userMap.get(p.getUserId());
                    PublicGroomerVO vo = new PublicGroomerVO();
                    vo.setGroomerId(p.getId());
                    vo.setUserId(p.getUserId());
                    vo.setEmployeeNo(p.getEmployeeNo());
                    vo.setNickname(u.getNickname());
                    vo.setAvatarUrl(u.getAvatarUrl());
                    vo.setTitle(p.getTitle());
                    vo.setSpecialtySpecies(p.getSpecialtySpecies());
                    vo.setExperienceYears(p.getExperienceYears());
                    vo.setBio(p.getBio());
                    vo.setAvgRating(p.getAvgRating());
                    vo.setCompletedOrders(p.getCompletedOrders());
                    return vo;
                })
                .toList();
    }

    @Override
    public PageResult<PublicReviewVO> listPublicReviews(Long groomerId, Integer minRating, Boolean hasImages,
                                                        long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        LambdaQueryWrapper<AppointmentReview> wrapper = new LambdaQueryWrapper<AppointmentReview>()
                .eq(AppointmentReview::getVisible, 1)
                .orderByDesc(AppointmentReview::getCreatedAt);
        if (groomerId != null) {
            wrapper.eq(AppointmentReview::getGroomerId, groomerId);
        }
        if (minRating != null) {
            wrapper.ge(AppointmentReview::getServiceRating, minRating);
        }
        if (Boolean.TRUE.equals(hasImages)) {
            wrapper.apply("JSON_LENGTH(image_urls) > 0");
        }
        Page<AppointmentReview> mpPage = appointmentReviewMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<PublicReviewVO> voList = enrichReviews(mpPage.getRecords());
        return PageResult.of(voList, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    private List<PublicServiceVO> enrichServices(List<ServiceItem> items, boolean includePricingList) {
        if (items.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> catIds = items.stream()
                .map(ServiceItem::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> catNameMap = catIds.isEmpty()
                ? Collections.emptyMap()
                : serviceCategoryMapper.selectBatchIds(catIds).stream()
                        .filter(c -> Integer.valueOf(1).equals(c.getStatus()))
                        .collect(Collectors.toMap(ServiceCategory::getId, ServiceCategory::getName));

        List<ServiceItem> validItems = items.stream()
                .filter(item -> item.getCategoryId() != null && catNameMap.containsKey(item.getCategoryId()))
                .toList();
        if (validItems.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> serviceIds = validItems.stream().map(ServiceItem::getId).collect(Collectors.toSet());
        List<ServicePricing> allPricings = servicePricingMapper.selectList(new LambdaQueryWrapper<ServicePricing>()
                .in(ServicePricing::getServiceId, serviceIds)
                .eq(ServicePricing::getEnabled, 1));
        Map<Long, List<ServicePricing>> pricingMap = allPricings.stream()
                .collect(Collectors.groupingBy(ServicePricing::getServiceId));

        return validItems.stream().map(item -> {
            PublicServiceVO vo = new PublicServiceVO();
            vo.setId(item.getId());
            vo.setCategoryId(item.getCategoryId());
            vo.setCategoryName(catNameMap.getOrDefault(item.getCategoryId(), ""));
            vo.setName(item.getName());
            vo.setItemType(item.getItemType());
            vo.setApplicableSpecies(item.getApplicableSpecies());
            vo.setCoverUrl(item.getCoverUrl());
            vo.setSummary(item.getSummary());
            vo.setServiceSteps(item.getServiceSteps() != null ? item.getServiceSteps() : Collections.emptyList());
            vo.setIsFeatured(item.getIsFeatured());
            vo.setSortOrder(item.getSortOrder());

            List<ServicePricing> pricings = pricingMap.getOrDefault(item.getId(), Collections.emptyList());
            if (!pricings.isEmpty()) {
                vo.setMinPrice(pricings.stream().map(ServicePricing::getPrice).min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO));
                vo.setMaxPrice(pricings.stream().map(ServicePricing::getPrice).max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO));
                vo.setMinDuration(pricings.stream().map(ServicePricing::getDurationMinutes).min(Comparator.naturalOrder()).orElse(0));
                vo.setMaxDuration(pricings.stream().map(ServicePricing::getDurationMinutes).max(Comparator.naturalOrder()).orElse(0));
            }
            if (includePricingList) {
                vo.setPricings(pricings);
            }
            return vo;
        }).toList();
    }

    private List<PublicReviewVO> enrichReviews(List<AppointmentReview> reviews) {
        if (reviews.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> ownerIds = reviews.stream().map(AppointmentReview::getOwnerId).collect(Collectors.toSet());
        Set<Long> groomerIds = reviews.stream().map(AppointmentReview::getGroomerId).collect(Collectors.toSet());
        Set<Long> apptIds = reviews.stream().map(AppointmentReview::getAppointmentId).collect(Collectors.toSet());

        Map<Long, GroomerProfile> groomerMap = groomerProfileMapper.selectBatchIds(groomerIds).stream()
                .collect(Collectors.toMap(GroomerProfile::getId, Function.identity()));
        Set<Long> allUserIds = groomerMap.values().stream().map(GroomerProfile::getUserId).collect(Collectors.toSet());
        allUserIds.addAll(ownerIds);
        Map<Long, SysUser> userMap = sysUserMapper.selectBatchIds(allUserIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        Map<Long, Appointment> apptMap = appointmentMapper.selectBatchIds(apptIds).stream()
                .collect(Collectors.toMap(Appointment::getId, Function.identity()));
        Set<Long> petIds = apptMap.values().stream().map(Appointment::getPetId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Pet> pets = petIds.isEmpty() ? Collections.emptyList()
                : petMapper.selectBatchIdsIncludeDeleted(petIds);
        if ((pets == null || pets.isEmpty()) && !petIds.isEmpty()) {
            pets = petMapper.selectBatchIds(petIds);
        }
        Map<Long, Pet> petMap = pets == null ? Collections.emptyMap()
                : pets.stream().collect(Collectors.toMap(Pet::getId, Function.identity(), (a, b) -> a));

        return reviews.stream().map(r -> {
            PublicReviewVO vo = new PublicReviewVO();
            vo.setId(r.getId());
            vo.setAppointmentId(r.getAppointmentId());
            SysUser owner = userMap.get(r.getOwnerId());
            if (owner != null) {
                vo.setOwnerNickname(owner.getNickname());
                vo.setOwnerAvatarUrl(owner.getAvatarUrl());
            }
            Appointment appt = apptMap.get(r.getAppointmentId());
            if (appt != null) {
                Pet pet = petMap.get(appt.getPetId());
                if (pet != null) {
                    vo.setPetName(pet.getName());
                    vo.setPetBreed(pet.getBreed());
                } else {
                    vo.setPetName("已删除宠物");
                }
            }
            vo.setGroomerId(r.getGroomerId());
            GroomerProfile gp = groomerMap.get(r.getGroomerId());
            if (gp != null && userMap.containsKey(gp.getUserId())) {
                vo.setGroomerNickname(userMap.get(gp.getUserId()).getNickname());
            }
            vo.setServiceRating(r.getServiceRating());
            vo.setGroomerRating(r.getGroomerRating());
            vo.setTags(r.getTags() != null ? r.getTags() : Collections.emptyList());
            vo.setContent(r.getContent());
            vo.setImageUrls(r.getImageUrls() != null ? r.getImageUrls() : Collections.emptyList());
            vo.setMerchantReply(r.getMerchantReply());
            vo.setRepliedAt(r.getRepliedAt());
            vo.setCreatedAt(r.getCreatedAt());
            return vo;
        }).toList();
    }
}
