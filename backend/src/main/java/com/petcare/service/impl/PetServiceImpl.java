package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.AlertSeverity;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.PetSizeLevel;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.pet.PetAlertTagRequest;
import com.petcare.dto.pet.PetSaveRequest;
import com.petcare.entity.GroomingCheckup;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.Pet;
import com.petcare.entity.PetAlertTag;
import com.petcare.entity.SysUser;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.GroomingCheckupMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.PetAlertTagMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.PetService;
import com.petcare.vo.pet.PetVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PetServiceImpl implements PetService {

    private static final long MAX_PETS_PER_OWNER = 20L;
    private static final BigDecimal MEDIUM_WEIGHT_THRESHOLD = new BigDecimal("10.00");
    private static final BigDecimal LARGE_WEIGHT_THRESHOLD = new BigDecimal("25.00");

    private final PetMapper petMapper;
    private final PetAlertTagMapper petAlertTagMapper;
    private final AppointmentMapper appointmentMapper;
    private final HealthRecordMapper healthRecordMapper;
    private final HealthReminderMapper healthReminderMapper;
    private final GroomingCheckupMapper groomingCheckupMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public List<PetVO> listMyPets() {
        Long ownerId = SecurityUtils.getCurrentUserId();
        List<Pet> pets = petMapper.selectList(new LambdaQueryWrapper<Pet>()
                .eq(Pet::getOwnerId, ownerId)
                .orderByDesc(Pet::getCreatedAt, Pet::getId));
        return assemblePetVOs(pets, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PetVO createPet(PetSaveRequest request) {
        Long ownerId = SecurityUtils.getCurrentUserId();
        long currentCount = petMapper.selectCount(new LambdaQueryWrapper<Pet>()
                .eq(Pet::getOwnerId, ownerId));
        if (currentCount >= MAX_PETS_PER_OWNER) {
            throw new BusinessException(ErrorCode.PET_LIMIT_EXCEEDED);
        }

        Pet pet = new Pet();
        pet.setOwnerId(ownerId);
        applyRequestFields(pet, request);
        petMapper.insert(pet);

        // 建档时自动写入首条体重成长记录
        HealthRecord initialWeight = new HealthRecord();
        initialWeight.setPetId(pet.getId());
        initialWeight.setRecordType(HealthRecordType.WEIGHT.name());
        initialWeight.setTitle("初始建档体重");
        initialWeight.setRecordDate(LocalDate.now());
        initialWeight.setInstitution("居家建档");
        initialWeight.setWeightKg(pet.getWeightKg());
        initialWeight.setIsAbnormal(0);
        initialWeight.setDetails("创建宠物档案时自动记录的初始体重。");
        initialWeight.setAttachmentUrls(Collections.emptyList());
        initialWeight.setCreatedBy(ownerId);
        initialWeight.setCreatedRole(UserRole.OWNER.name());
        healthRecordMapper.insert(initialWeight);

        return assemblePetVOs(List.of(pet), false).get(0);
    }

    @Override
    public PetVO getPetDetail(Long petId) {
        Pet pet = requirePet(petId);
        assertCanViewPet(pet);
        return assemblePetVOs(List.of(pet), SecurityUtils.isAdmin()).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PetVO updatePet(Long petId, PetSaveRequest request) {
        Pet existing = requirePet(petId);
        SecurityUtils.assertOwnerOrAdmin(existing.getOwnerId());

        BigDecimal oldWeight = existing.getWeightKg();
        applyRequestFields(existing, request);
        LocalDateTime now = LocalDateTime.now();
        existing.setUpdatedAt(now);

        petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                .eq(Pet::getId, petId)
                .set(Pet::getName, existing.getName())
                .set(Pet::getSpecies, existing.getSpecies())
                .set(Pet::getBreed, existing.getBreed())
                .set(Pet::getGender, existing.getGender())
                .set(Pet::getBirthday, existing.getBirthday())
                .set(Pet::getWeightKg, existing.getWeightKg())
                .set(Pet::getSizeLevel, existing.getSizeLevel())
                .set(Pet::getCoatType, existing.getCoatType())
                .set(Pet::getNeutered, existing.getNeutered())
                .set(Pet::getMicrochipNo, existing.getMicrochipNo())
                .set(Pet::getAvatarUrl, existing.getAvatarUrl())
                .set(Pet::getRemark, existing.getRemark())
                .set(Pet::getUpdatedAt, now));

        BigDecimal newWeight = existing.getWeightKg();
        if (newWeight != null && (oldWeight == null || newWeight.compareTo(oldWeight) != 0)) {
            LoginUser current = SecurityUtils.getCurrentUser();
            HealthRecord weightRecord = new HealthRecord();
            weightRecord.setPetId(petId);
            weightRecord.setRecordType(HealthRecordType.WEIGHT.name());
            weightRecord.setTitle("档案体重更新");
            weightRecord.setRecordDate(LocalDate.now());
            weightRecord.setInstitution(UserRole.ADMIN.name().equals(current.getRole()) ? "门店档案" : "居家建档");
            weightRecord.setWeightKg(newWeight);
            weightRecord.setIsAbnormal(0);
            weightRecord.setDetails("更新宠物档案体重时自动同步记录。");
            weightRecord.setAttachmentUrls(Collections.emptyList());
            weightRecord.setCreatedBy(current.getUserId());
            weightRecord.setCreatedRole(current.getRole());
            healthRecordMapper.insert(weightRecord);
        }

        Pet updated = petMapper.selectById(petId);
        return assemblePetVOs(List.of(updated != null ? updated : existing), SecurityUtils.isAdmin()).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePet(Long petId) {
        Pet pet = requirePet(petId);
        SecurityUtils.assertOwnerOrAdmin(pet.getOwnerId());
        if (appointmentMapper.countActiveByPetId(petId) > 0) {
            throw new BusinessException(ErrorCode.PET_HAS_ACTIVE_APPOINTMENT);
        }
        petMapper.deleteById(petId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PetAlertTag addAlertTag(Long petId, PetAlertTagRequest request) {
        Pet pet = requirePet(petId);
        SecurityUtils.assertOwnerOrAdmin(pet.getOwnerId());

        PetAlertTag tag = new PetAlertTag();
        tag.setPetId(petId);
        tag.setTagName(request.getTagName().trim());
        tag.setSeverity(request.getSeverity().name());
        tag.setDescription(request.getDescription() == null ? null : request.getDescription().trim());
        tag.setCreatedBy(SecurityUtils.getCurrentUserId());
        petAlertTagMapper.insert(tag);
        return tag;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAlertTag(Long petId, Long tagId) {
        Pet pet = requirePet(petId);
        SecurityUtils.assertOwnerOrAdmin(pet.getOwnerId());
        PetAlertTag tag = petAlertTagMapper.selectById(tagId);
        if (tag == null || !petId.equals(tag.getPetId())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "禁忌标签不存在");
        }
        petAlertTagMapper.deleteById(tagId);
    }

    @Override
    public PageResult<PetVO> pageAdminPets(String keyword, String species, long page, long size) {
        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        LambdaQueryWrapper<Pet> wrapper = new LambdaQueryWrapper<Pet>()
                .orderByDesc(Pet::getCreatedAt, Pet::getId);

        if (StringUtils.hasText(species) && !"ALL".equalsIgnoreCase(species)) {
            wrapper.eq(Pet::getSpecies, species.trim().toUpperCase());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            List<SysUser> matchedUsers = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .like(SysUser::getNickname, kw)
                    .or()
                    .like(SysUser::getPhone, kw));
            Set<Long> matchedOwnerIds = matchedUsers.stream().map(SysUser::getId).collect(Collectors.toSet());
            wrapper.and(w -> {
                w.like(Pet::getName, kw).or().like(Pet::getBreed, kw);
                if (!matchedOwnerIds.isEmpty()) {
                    w.or().in(Pet::getOwnerId, matchedOwnerIds);
                }
            });
        }

        Page<Pet> mpPage = petMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<PetVO> vos = assemblePetVOs(mpPage.getRecords(), true);
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    private Pet requirePet(Long petId) {
        Pet pet = petMapper.selectById(petId);
        if (pet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }
        return pet;
    }

    private void assertCanViewPet(Pet pet) {
        LoginUser current = SecurityUtils.getCurrentUser();
        if (UserRole.ADMIN.name().equals(current.getRole())) {
            return;
        }
        if (UserRole.OWNER.name().equals(current.getRole())) {
            if (!current.getUserId().equals(pet.getOwnerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return;
        }
        if (UserRole.GROOMER.name().equals(current.getRole())) {
            if (current.getGroomerId() == null
                    || appointmentMapper.countByPetIdAndGroomerId(pet.getId(), current.getGroomerId()) == 0) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    private void applyRequestFields(Pet pet, PetSaveRequest request) {
        pet.setName(request.getName().trim());
        pet.setSpecies(request.getSpecies().name());
        pet.setBreed(request.getBreed().trim());
        pet.setGender(StringUtils.hasText(request.getGender()) ? request.getGender().trim().toUpperCase() : "UNKNOWN");
        pet.setBirthday(request.getBirthday());
        pet.setWeightKg(request.getWeightKg());
        PetSizeLevel resolvedSize = request.getSizeLevel() != null
                ? request.getSizeLevel()
                : inferSizeLevel(request.getWeightKg());
        pet.setSizeLevel(resolvedSize.name());
        pet.setCoatType(request.getCoatType().name());
        pet.setNeutered(request.getNeutered() != null && request.getNeutered() == 1 ? 1 : 0);
        pet.setMicrochipNo(StringUtils.hasText(request.getMicrochipNo()) ? request.getMicrochipNo().trim() : null);
        pet.setAvatarUrl(StringUtils.hasText(request.getAvatarUrl()) ? request.getAvatarUrl().trim() : null);
        pet.setRemark(StringUtils.hasText(request.getRemark()) ? request.getRemark().trim() : null);
    }

    private PetSizeLevel inferSizeLevel(BigDecimal weightKg) {
        if (weightKg.compareTo(MEDIUM_WEIGHT_THRESHOLD) <= 0) {
            return PetSizeLevel.SMALL;
        }
        if (weightKg.compareTo(LARGE_WEIGHT_THRESHOLD) <= 0) {
            return PetSizeLevel.MEDIUM;
        }
        return PetSizeLevel.LARGE;
    }

    private List<PetVO> assemblePetVOs(List<Pet> pets, boolean includeOwnerInfo) {
        if (pets.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> petIds = pets.stream().map(Pet::getId).collect(Collectors.toSet());

        Map<Long, List<PetAlertTag>> tagsByPet = petAlertTagMapper.selectList(new LambdaQueryWrapper<PetAlertTag>()
                        .in(PetAlertTag::getPetId, petIds))
                .stream()
                .collect(Collectors.groupingBy(PetAlertTag::getPetId));

        Map<Long, Long> reminderCountByPet = healthReminderMapper.selectList(new LambdaQueryWrapper<HealthReminder>()
                        .in(HealthReminder::getPetId, petIds)
                        .in(HealthReminder::getStatus, List.of(ReminderStatus.DUE_SOON.name(), ReminderStatus.OVERDUE.name())))
                .stream()
                .collect(Collectors.groupingBy(HealthReminder::getPetId, Collectors.counting()));

        Map<Long, LocalDateTime> lastCheckupByPet = groomingCheckupMapper.selectList(new LambdaQueryWrapper<GroomingCheckup>()
                        .in(GroomingCheckup::getPetId, petIds))
                .stream()
                .collect(Collectors.toMap(
                        GroomingCheckup::getPetId,
                        GroomingCheckup::getCreatedAt,
                        (a, b) -> (a != null && b != null && a.isAfter(b)) ? a : b
                ));

        Map<Long, SysUser> ownerMap = Collections.emptyMap();
        if (includeOwnerInfo) {
            Set<Long> ownerIds = pets.stream().map(Pet::getOwnerId).collect(Collectors.toSet());
            ownerMap = sysUserMapper.selectBatchIds(ownerIds).stream()
                    .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        }

        Map<Long, SysUser> finalOwnerMap = ownerMap;
        return pets.stream().map(pet -> {
            PetVO vo = new PetVO();
            vo.setId(pet.getId());
            vo.setOwnerId(pet.getOwnerId());
            if (includeOwnerInfo && finalOwnerMap.containsKey(pet.getOwnerId())) {
                SysUser owner = finalOwnerMap.get(pet.getOwnerId());
                vo.setOwnerNickname(owner.getNickname());
                vo.setOwnerPhone(owner.getPhone());
            }
            vo.setName(pet.getName());
            vo.setSpecies(pet.getSpecies());
            vo.setBreed(pet.getBreed());
            vo.setGender(pet.getGender());
            vo.setBirthday(pet.getBirthday());
            vo.setWeightKg(pet.getWeightKg());
            vo.setSizeLevel(pet.getSizeLevel());
            vo.setCoatType(pet.getCoatType());
            vo.setNeutered(pet.getNeutered());
            vo.setMicrochipNo(pet.getMicrochipNo());
            vo.setAvatarUrl(pet.getAvatarUrl());
            vo.setRemark(pet.getRemark());
            vo.setCreatedAt(pet.getCreatedAt());

            List<PetAlertTag> sortedTags = tagsByPet.getOrDefault(pet.getId(), Collections.emptyList())
                    .stream()
                    .sorted(Comparator.comparingInt(t -> severityRank(t.getSeverity())))
                    .toList();
            vo.setAlertTags(sortedTags);
            vo.setPendingReminderCount(reminderCountByPet.getOrDefault(pet.getId(), 0L));
            vo.setLastCheckupAt(lastCheckupByPet.get(pet.getId()));
            return vo;
        }).toList();
    }

    private int severityRank(String severity) {
        try {
            return AlertSeverity.valueOf(severity).getPriority();
        } catch (Exception ex) {
            return 99;
        }
    }
}
