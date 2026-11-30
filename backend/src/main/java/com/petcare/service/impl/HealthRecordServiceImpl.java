package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.api.PageResult;
import com.petcare.common.enums.HealthRecordType;
import com.petcare.common.enums.NotificationCategory;
import com.petcare.common.enums.ReminderStatus;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.health.HealthDtos.HealthRecordSaveRequest;
import com.petcare.dto.health.HealthDtos.HealthRecordVO;
import com.petcare.dto.health.HealthDtos.HealthReminderVO;
import com.petcare.dto.health.HealthDtos.ReminderRuleRequest;
import com.petcare.dto.health.HealthDtos.ReminderStatusRequest;
import com.petcare.dto.health.HealthDtos.WeightPointVO;
import com.petcare.dto.health.HealthDtos.WeightTrendVO;
import com.petcare.entity.HealthRecord;
import com.petcare.entity.HealthReminder;
import com.petcare.entity.HealthReminderRule;
import com.petcare.entity.Pet;
import com.petcare.mapper.AppointmentMapper;
import com.petcare.mapper.HealthRecordMapper;
import com.petcare.mapper.HealthReminderMapper;
import com.petcare.mapper.HealthReminderRuleMapper;
import com.petcare.mapper.PetMapper;
import com.petcare.security.LoginUser;
import com.petcare.service.HealthRecordService;
import com.petcare.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HealthRecordServiceImpl implements HealthRecordService {

    private static final int DEFAULT_ADVANCE_DAYS = 7;
    private static final Set<String> VALID_RULE_SPECIES = Set.of("DOG", "CAT", "ALL");
    private static final EnumSet<HealthRecordType> REMINDER_RECORD_TYPES = EnumSet.of(
            HealthRecordType.VACCINE,
            HealthRecordType.DEWORM_INTERNAL,
            HealthRecordType.DEWORM_EXTERNAL,
            HealthRecordType.CHECKUP
    );
    private static final List<String> ACTIVE_REMINDER_STATUSES = List.of(
            ReminderStatus.UPCOMING.name(),
            ReminderStatus.DUE_SOON.name(),
            ReminderStatus.OVERDUE.name()
    );
    private static final List<String> TERMINAL_REMINDER_STATUSES = List.of(
            ReminderStatus.DONE.name(),
            ReminderStatus.IGNORED.name()
    );

    private final PetMapper petMapper;
    private final AppointmentMapper appointmentMapper;
    private final HealthRecordMapper healthRecordMapper;
    private final HealthReminderMapper healthReminderMapper;
    private final HealthReminderRuleMapper healthReminderRuleMapper;
    private final NotificationService notificationService;

    @Override
    public PageResult<HealthRecordVO> getHealthTimeline(Long petId, String recordType, long page, long size) {
        Pet pet = requirePet(petId);
        assertCanViewPet(pet);

        long safePage = Math.max(page, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<HealthRecord> wrapper = new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getPetId, petId)
                .orderByDesc(HealthRecord::getRecordDate, HealthRecord::getId);

        if (StringUtils.hasText(recordType) && !"ALL".equalsIgnoreCase(recordType)) {
            wrapper.eq(HealthRecord::getRecordType, recordType.trim().toUpperCase());
        }

        Page<HealthRecord> mpPage = healthRecordMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        List<HealthRecord> records = mpPage.getRecords();
        Map<Long, Long> ruleIdByRecordId = loadRuleIdMapByRecordIds(records);
        List<HealthRecordVO> vos = records.stream()
                .map(r -> toRecordVO(r, ruleIdByRecordId.get(r.getId())))
                .toList();
        return PageResult.of(vos, mpPage.getTotal(), mpPage.getCurrent(), mpPage.getSize());
    }

    @Override
    public WeightTrendVO getWeightTrend(Long petId) {
        Pet pet = requirePet(petId);
        assertCanViewPet(pet);

        List<HealthRecord> records = healthRecordMapper.selectList(new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getPetId, petId)
                .eq(HealthRecord::getRecordType, HealthRecordType.WEIGHT.name())
                .isNotNull(HealthRecord::getWeightKg)
                .orderByAsc(HealthRecord::getRecordDate, HealthRecord::getId));

        List<WeightPointVO> points = records.stream()
                .map(r -> new WeightPointVO(r.getId(), r.getRecordDate(), r.getWeightKg(), r.getCreatedRole()))
                .toList();

        BigDecimal latestWeightKg = !points.isEmpty()
                ? points.get(points.size() - 1).weightKg()
                : pet.getWeightKg();

        return new WeightTrendVO(pet.getId(), pet.getName(), latestWeightKg, points);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HealthRecordVO createHealthRecord(Long petId, HealthRecordSaveRequest request) {
        Pet pet = requirePet(petId);
        assertOwnerSelfOrAdmin(pet);

        if (request.recordType() == HealthRecordType.GROOMING_CHECK) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "洗护初检记录由洗护师初检流程自动同步，不可手动创建");
        }
        if (request.recordType() == HealthRecordType.WEIGHT && request.weightKg() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "录入体重记录时必须填写体重数值");
        }

        HealthReminderRule matchedRule = null;
        LocalDate resolvedNextDueDate = request.nextDueDate();
        if (REMINDER_RECORD_TYPES.contains(request.recordType()) && request.ruleId() != null) {
            matchedRule = requireEnabledRule(request.ruleId(), request.recordType(), pet);
            if (resolvedNextDueDate == null && matchedRule.getIntervalDays() != null) {
                resolvedNextDueDate = request.recordDate().plusDays(matchedRule.getIntervalDays());
            }
        }
        if (resolvedNextDueDate != null && resolvedNextDueDate.isBefore(request.recordDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "下次到期日期不能早于记录执行日期");
        }

        LoginUser current = SecurityUtils.getCurrentUser();
        HealthRecord record = new HealthRecord();
        record.setPetId(petId);
        record.setRecordType(request.recordType().name());
        record.setTitle(request.title().trim());
        record.setRecordDate(request.recordDate());
        record.setNextDueDate(resolvedNextDueDate);
        record.setInstitution(trimToNull(request.institution()));
        record.setProductOrDrug(trimToNull(request.productOrDrug()));
        record.setWeightKg(request.weightKg());
        record.setIsAbnormal(Integer.valueOf(1).equals(request.isAbnormal()) ? 1 : 0);
        record.setDetails(trimToNull(request.details()));
        record.setAttachmentUrls(request.attachmentUrls() != null ? request.attachmentUrls() : Collections.emptyList());
        record.setSourceCheckupId(null);
        record.setCreatedBy(current.getUserId());
        record.setCreatedRole(current.getRole());
        healthRecordMapper.insert(record);

        if (request.recordType() == HealthRecordType.WEIGHT) {
            HealthRecord latestWeight = findLatestWeightRecord(petId);
            if (latestWeight != null && latestWeight.getId().equals(record.getId())) {
                petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                        .eq(Pet::getId, petId)
                        .set(Pet::getWeightKg, record.getWeightKg()));
            }
        }

        Long matchedRuleId = matchedRule != null ? matchedRule.getId() : null;
        if (REMINDER_RECORD_TYPES.contains(request.recordType())) {
            closeActiveReminders(
                    petId,
                    pet.getName(),
                    request.recordType().name(),
                    matchedRuleId,
                    record.getTitle(),
                    record.getRecordDate()
            );
            if (resolvedNextDueDate != null
                    && !hasNewerRecordOrReminder(
                    petId,
                    pet.getName(),
                    request.recordType().name(),
                    matchedRuleId,
                    record.getTitle(),
                    record.getRecordDate(),
                    record.getId())) {
                createAndMaybeDispatchReminder(pet, record, matchedRule, resolvedNextDueDate);
            }
        }

        HealthRecord saved = healthRecordMapper.selectById(record.getId());
        return toRecordVO(saved != null ? saved : record, matchedRuleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HealthRecordVO updateHealthRecord(Long petId, Long recordId, HealthRecordSaveRequest request) {
        Pet pet = requirePet(petId);
        assertOwnerSelfOrAdmin(pet);

        HealthRecord existing = requireHealthRecord(petId, recordId);
        if (existing.getSourceCheckupId() != null && SecurityUtils.isOwner()) {
            throw new BusinessException(ErrorCode.HEALTH_RECORD_READONLY);
        }
        if (request.recordType() == HealthRecordType.GROOMING_CHECK && existing.getSourceCheckupId() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "禁止将手动健康记录修改为洗护初检类型");
        }
        if (request.recordType() == HealthRecordType.WEIGHT && request.weightKg() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "体重记录必须填写体重数值");
        }

        HealthReminderRule matchedRule = null;
        LocalDate resolvedNextDueDate = request.nextDueDate();
        if (REMINDER_RECORD_TYPES.contains(request.recordType()) && request.ruleId() != null) {
            matchedRule = requireRuleForUpdate(request.ruleId(), request.recordType(), pet, recordId);
            if (resolvedNextDueDate == null && matchedRule.getIntervalDays() != null) {
                resolvedNextDueDate = request.recordDate().plusDays(matchedRule.getIntervalDays());
            }
        }
        if (resolvedNextDueDate != null && resolvedNextDueDate.isBefore(request.recordDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "下次到期日期不能早于记录执行日期");
        }

        String oldType = existing.getRecordType();
        LocalDate oldNextDueDate = existing.getNextDueDate();
        boolean wasWeight = HealthRecordType.WEIGHT.name().equals(oldType);
        boolean wasReminderType = isReminderRecordType(oldType);
        boolean isReminderType = REMINDER_RECORD_TYPES.contains(request.recordType());
        String newTitle = request.title().trim();
        String newInstitution = trimToNull(request.institution());
        String newProduct = trimToNull(request.productOrDrug());
        Integer newIsAbnormal = Integer.valueOf(1).equals(request.isAbnormal()) ? 1 : 0;
        String newDetails = trimToNull(request.details());
        List<String> newAttachments = request.attachmentUrls() != null ? request.attachmentUrls() : Collections.emptyList();

        existing.setRecordType(request.recordType().name());
        existing.setTitle(newTitle);
        existing.setRecordDate(request.recordDate());
        existing.setNextDueDate(resolvedNextDueDate);
        existing.setInstitution(newInstitution);
        existing.setProductOrDrug(newProduct);
        existing.setWeightKg(request.weightKg());
        existing.setIsAbnormal(newIsAbnormal);
        existing.setDetails(newDetails);
        existing.setAttachmentUrls(newAttachments);
        healthRecordMapper.updateById(existing);

        // Explicitly persist nullable scalar fields so clearing an optional value works reliably
        healthRecordMapper.update(null, new LambdaUpdateWrapper<HealthRecord>()
                .eq(HealthRecord::getId, recordId)
                .set(HealthRecord::getNextDueDate, resolvedNextDueDate)
                .set(HealthRecord::getInstitution, newInstitution)
                .set(HealthRecord::getProductOrDrug, newProduct)
                .set(HealthRecord::getWeightKg, request.weightKg())
                .set(HealthRecord::getDetails, newDetails));

        if (wasWeight || request.recordType() == HealthRecordType.WEIGHT) {
            syncLatestPetWeight(petId);
        }

        if (isReminderType) {
            syncReminderForUpdatedRecord(pet, existing, matchedRule, oldNextDueDate);
        } else if (wasReminderType) {
            healthReminderMapper.delete(new LambdaQueryWrapper<HealthReminder>()
                    .eq(HealthReminder::getSourceRecordId, recordId)
                    .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES));
        }

        HealthRecord updated = healthRecordMapper.selectById(recordId);
        return toRecordVO(updated != null ? updated : existing, matchedRule != null ? matchedRule.getId() : null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteHealthRecord(Long petId, Long recordId) {
        Pet pet = requirePet(petId);
        assertOwnerSelfOrAdmin(pet);

        HealthRecord existing = requireHealthRecord(petId, recordId);
        if (existing.getSourceCheckupId() != null && SecurityUtils.isOwner()) {
            throw new BusinessException(ErrorCode.HEALTH_RECORD_READONLY);
        }

        healthRecordMapper.deleteById(recordId);

        // Remove active reminders linked directly to this deleted record
        healthReminderMapper.delete(new LambdaQueryWrapper<HealthReminder>()
                .eq(HealthReminder::getSourceRecordId, recordId)
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES));

        if (HealthRecordType.WEIGHT.name().equals(existing.getRecordType())) {
            syncLatestPetWeight(petId);
        }
    }

    @Override
    public List<HealthReminderRule> listActiveReminderRules(String species) {
        LambdaQueryWrapper<HealthReminderRule> wrapper = new LambdaQueryWrapper<HealthReminderRule>()
                .eq(HealthReminderRule::getEnabled, 1)
                .orderByAsc(HealthReminderRule::getRecordType, HealthReminderRule::getId);

        if (StringUtils.hasText(species) && !"ALL".equalsIgnoreCase(species)) {
            wrapper.in(HealthReminderRule::getSpecies, List.of(species.trim().toUpperCase(), "ALL"));
        }
        return healthReminderRuleMapper.selectList(wrapper);
    }

    @Override
    public List<HealthReminderRule> listAllReminderRules() {
        return healthReminderRuleMapper.selectList(new LambdaQueryWrapper<HealthReminderRule>()
                .orderByDesc(HealthReminderRule::getEnabled)
                .orderByAsc(HealthReminderRule::getRecordType, HealthReminderRule::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HealthReminderRule createReminderRule(ReminderRuleRequest request) {
        String species = validateRuleSpecies(request.species());
        validateRuleRecordType(request.recordType());

        HealthReminderRule rule = new HealthReminderRule();
        rule.setSpecies(species);
        rule.setRecordType(request.recordType().name());
        rule.setItemName(request.itemName().trim());
        rule.setIntervalDays(request.intervalDays());
        rule.setAdvanceDays(request.advanceDays());
        rule.setDescription(trimToNull(request.description()));
        rule.setEnabled(request.enabled() != null && request.enabled() == 0 ? 0 : 1);
        healthReminderRuleMapper.insert(rule);
        return healthReminderRuleMapper.selectById(rule.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HealthReminderRule updateReminderRule(Long id, ReminderRuleRequest request) {
        HealthReminderRule existing = healthReminderRuleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "提醒周期模板不存在");
        }
        String species = validateRuleSpecies(request.species());
        validateRuleRecordType(request.recordType());
        Integer enabled = request.enabled() != null ? (request.enabled() == 0 ? 0 : 1) : existing.getEnabled();
        String description = trimToNull(request.description());

        healthReminderRuleMapper.update(null, new LambdaUpdateWrapper<HealthReminderRule>()
                .eq(HealthReminderRule::getId, id)
                .set(HealthReminderRule::getSpecies, species)
                .set(HealthReminderRule::getRecordType, request.recordType().name())
                .set(HealthReminderRule::getItemName, request.itemName().trim())
                .set(HealthReminderRule::getIntervalDays, request.intervalDays())
                .set(HealthReminderRule::getAdvanceDays, request.advanceDays())
                .set(HealthReminderRule::getDescription, description)
                .set(HealthReminderRule::getEnabled, enabled));

        return healthReminderRuleMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReminderRule(Long id) {
        HealthReminderRule existing = healthReminderRuleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "提醒周期模板不存在");
        }
        healthReminderRuleMapper.deleteById(id);
    }

    @Override
    public List<HealthReminderVO> listMyReminders(Long petId, String status) {
        Long ownerId = SecurityUtils.getCurrentUserId();
        LambdaQueryWrapper<HealthReminder> wrapper = new LambdaQueryWrapper<HealthReminder>()
                .eq(HealthReminder::getOwnerId, ownerId);

        if (petId != null) {
            wrapper.eq(HealthReminder::getPetId, petId);
        }
        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status)) {
            String normalized = status.trim().toUpperCase();
            if ("ACTIVE".equals(normalized)) {
                wrapper.in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES);
            } else {
                wrapper.eq(HealthReminder::getStatus, normalized);
            }
        }

        List<HealthReminder> reminders = healthReminderMapper.selectList(wrapper);
        if (reminders.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> petIds = reminders.stream().map(HealthReminder::getPetId).collect(Collectors.toSet());
        Map<Long, Pet> petMap = petMapper.selectBatchIds(petIds).stream()
                .collect(Collectors.toMap(Pet::getId, Function.identity()));

        LocalDate today = LocalDate.now();
        return reminders.stream()
                .filter(r -> petMap.containsKey(r.getPetId()))
                .sorted(Comparator
                        .comparingInt((HealthReminder r) -> reminderStatusOrder(r.getStatus()))
                        .thenComparing(HealthReminder::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(HealthReminder::getId))
                .map(r -> toReminderVO(r, petMap.get(r.getPetId()), today))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HealthReminderVO updateReminderStatus(Long id, ReminderStatusRequest request) {
        Long ownerId = SecurityUtils.getCurrentUserId();
        HealthReminder reminder = healthReminderMapper.selectById(id);
        if (reminder == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "健康提醒不存在");
        }
        if (!ownerId.equals(reminder.getOwnerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (request.status() != ReminderStatus.DONE && request.status() != ReminderStatus.IGNORED) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "仅允许将提醒状态标记为 DONE 或 IGNORED");
        }

        LocalDateTime completedAt = request.status() == ReminderStatus.DONE ? LocalDateTime.now() : null;
        healthReminderMapper.update(null, new LambdaUpdateWrapper<HealthReminder>()
                .eq(HealthReminder::getId, id)
                .set(HealthReminder::getStatus, request.status().name())
                .set(HealthReminder::getCompletedAt, completedAt));

        reminder.setStatus(request.status().name());
        reminder.setCompletedAt(completedAt);
        Pet pet = petMapper.selectById(reminder.getPetId());
        return toReminderVO(reminder, pet, LocalDate.now());
    }

    @Override
    public int scanAndDispatchReminders() {
        List<HealthReminder> activeReminders = healthReminderMapper.selectList(new LambdaQueryWrapper<HealthReminder>()
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES)
                .orderByAsc(HealthReminder::getDueDate, HealthReminder::getId));
        if (activeReminders.isEmpty()) {
            return 0;
        }

        Set<Long> petIds = activeReminders.stream().map(HealthReminder::getPetId).collect(Collectors.toSet());
        Map<Long, Pet> petMap = petMapper.selectBatchIds(petIds).stream()
                .collect(Collectors.toMap(Pet::getId, Function.identity()));

        LocalDate today = LocalDate.now();
        int dispatchedCount = 0;

        for (HealthReminder reminder : activeReminders) {
            Pet pet = petMap.get(reminder.getPetId());
            if (pet == null || reminder.getDueDate() == null) {
                continue;
            }
            int advanceDays = reminder.getAdvanceDays() != null ? reminder.getAdvanceDays() : DEFAULT_ADVANCE_DAYS;
            long diffDays = ChronoUnit.DAYS.between(today, reminder.getDueDate());
            ReminderStatus targetStatus = resolveReminderStatus(diffDays, advanceDays);

            if (!targetStatus.name().equals(reminder.getStatus())) {
                healthReminderMapper.update(null, new LambdaUpdateWrapper<HealthReminder>()
                        .eq(HealthReminder::getId, reminder.getId())
                        .set(HealthReminder::getStatus, targetStatus.name()));
                reminder.setStatus(targetStatus.name());
            }

            if (targetStatus == ReminderStatus.DUE_SOON || targetStatus == ReminderStatus.OVERDUE) {
                if (dispatchReminderNotification(reminder, pet, targetStatus, today, diffDays)) {
                    dispatchedCount++;
                }
            }
        }
        return dispatchedCount;
    }

    private void closeActiveReminders(Long petId, String petName, String recordType, Long ruleId, String title, LocalDate recordDate) {
        List<HealthReminder> activeReminders = healthReminderMapper.selectList(new LambdaQueryWrapper<HealthReminder>()
                .eq(HealthReminder::getPetId, petId)
                .eq(HealthReminder::getRecordType, recordType)
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES));
        if (activeReminders.isEmpty()) {
            return;
        }

        String normalizedTitle = trimToNull(title);
        List<HealthReminder> matchedCandidates = activeReminders.stream()
                .filter(r -> {
                    if (ruleId != null) {
                        return ruleId.equals(r.getRuleId());
                    }
                    return r.getRuleId() == null && matchesCustomReminderTitle(r.getTitle(), normalizedTitle, petName);
                })
                .toList();
        if (matchedCandidates.isEmpty()) {
            return;
        }

        Set<Long> sourceRecordIds = matchedCandidates.stream()
                .map(HealthReminder::getSourceRecordId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, HealthRecord> sourceRecordMap = sourceRecordIds.isEmpty()
                ? Collections.emptyMap()
                : healthRecordMapper.selectBatchIds(sourceRecordIds).stream()
                        .collect(Collectors.toMap(HealthRecord::getId, Function.identity()));

        List<Long> idsToClose = matchedCandidates.stream()
                .filter(r -> {
                    if (recordDate != null && r.getSourceRecordId() != null) {
                        HealthRecord sourceRecord = sourceRecordMap.get(r.getSourceRecordId());
                        if (sourceRecord != null
                                && sourceRecord.getRecordDate() != null
                                && recordDate.isBefore(sourceRecord.getRecordDate())) {
                            return false;
                        }
                    }
                    return true;
                })
                .map(HealthReminder::getId)
                .filter(Objects::nonNull)
                .toList();
        if (idsToClose.isEmpty()) {
            return;
        }

        healthReminderMapper.update(null, new LambdaUpdateWrapper<HealthReminder>()
                .in(HealthReminder::getId, idsToClose)
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES)
                .set(HealthReminder::getStatus, ReminderStatus.DONE.name())
                .set(HealthReminder::getCompletedAt, LocalDateTime.now()));
    }

    private boolean hasNewerRecordOrReminder(Long petId, String petName, String recordType,
                                             Long ruleId, String title, LocalDate recordDate, Long excludeRecordId) {
        if (recordDate == null) {
            return false;
        }
        String normalizedTitle = trimToNull(title);
        // 1. Check active reminders linked to a newer source record
        List<HealthReminder> activeReminders = healthReminderMapper.selectList(new LambdaQueryWrapper<HealthReminder>()
                .eq(HealthReminder::getPetId, petId)
                .eq(HealthReminder::getRecordType, recordType)
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES));
        if (activeReminders != null && !activeReminders.isEmpty()) {
            List<HealthReminder> matchedReminders = activeReminders.stream()
                    .filter(r -> excludeRecordId == null || !excludeRecordId.equals(r.getSourceRecordId()))
                    .filter(r -> ruleId != null
                            ? ruleId.equals(r.getRuleId())
                            : (r.getRuleId() == null && matchesCustomReminderTitle(r.getTitle(), normalizedTitle, petName)))
                    .toList();
            if (!matchedReminders.isEmpty()) {
                Set<Long> sourceIds = matchedReminders.stream()
                        .map(HealthReminder::getSourceRecordId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                if (!sourceIds.isEmpty()) {
                    List<HealthRecord> sources = healthRecordMapper.selectBatchIds(sourceIds);
                    if (sources != null) {
                        for (HealthRecord src : sources) {
                            if (src.getRecordDate() != null && src.getRecordDate().isAfter(recordDate)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }

        // 2. Check newer health records of the same type matching ruleId or normalized title
        LambdaQueryWrapper<HealthRecord> newerQuery = new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getPetId, petId)
                .eq(HealthRecord::getRecordType, recordType)
                .gt(HealthRecord::getRecordDate, recordDate);
        if (excludeRecordId != null) {
            newerQuery.ne(HealthRecord::getId, excludeRecordId);
        }
        List<HealthRecord> newerRecords = healthRecordMapper.selectList(newerQuery);
        if (newerRecords == null || newerRecords.isEmpty()) {
            return false;
        }
        if (ruleId != null) {
            Map<Long, Long> newerRuleMap = loadRuleIdMapByRecordIds(newerRecords);
            for (HealthRecord nr : newerRecords) {
                if (ruleId.equals(newerRuleMap.get(nr.getId()))) {
                    return true;
                }
            }
            return false;
        }
        if (normalizedTitle == null) {
            return false;
        }
        String strippedTitle = stripPetNamePrefix(normalizedTitle, petName);
        for (HealthRecord nr : newerRecords) {
            String nrTitle = stripPetNamePrefix(trimToNull(nr.getTitle()), petName);
            if (strippedTitle.equals(nrTitle)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCustomReminderTitle(String candidateTitle, String recordTitle, String petName) {
        if (!StringUtils.hasText(candidateTitle) || !StringUtils.hasText(recordTitle)) {
            return false;
        }
        String candidate = candidateTitle.trim();
        String normalizedRecordTitle = stripPetNamePrefix(recordTitle.trim(), petName);
        if (candidate.equals(normalizedRecordTitle) || candidate.equals(recordTitle.trim())) {
            return true;
        }
        if (StringUtils.hasText(petName) && candidate.equals(petName.trim() + " - " + normalizedRecordTitle)) {
            return true;
        }
        int firstSep = candidate.indexOf(" - ");
        return firstSep > 0 && candidate.substring(firstSep + 3).equals(normalizedRecordTitle);
    }

    private String stripPetNamePrefix(String label, String petName) {
        if (!StringUtils.hasText(label)) {
            return "";
        }
        String trimmed = label.trim();
        if (StringUtils.hasText(petName)) {
            String prefix = petName.trim() + " - ";
            while (trimmed.startsWith(prefix)) {
                trimmed = trimmed.substring(prefix.length()).trim();
            }
        }
        return trimmed;
    }

    private String buildReminderTitle(String petName, String itemLabel) {
        String cleanLabel = stripPetNamePrefix(itemLabel, petName);
        if (!StringUtils.hasText(petName)) {
            return truncate(cleanLabel, 100);
        }
        return truncate(petName.trim() + " - " + cleanLabel, 100);
    }

    private boolean isReminderRecordType(String recordType) {
        if (!StringUtils.hasText(recordType)) {
            return false;
        }
        try {
            return REMINDER_RECORD_TYPES.contains(HealthRecordType.valueOf(recordType));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void createAndMaybeDispatchReminder(Pet pet, HealthRecord record, HealthReminderRule rule, LocalDate dueDate) {
        int advanceDays = (rule != null && rule.getAdvanceDays() != null) ? rule.getAdvanceDays() : DEFAULT_ADVANCE_DAYS;
        LocalDate today = LocalDate.now();
        long diffDays = ChronoUnit.DAYS.between(today, dueDate);
        ReminderStatus initialStatus = resolveReminderStatus(diffDays, advanceDays);

        String itemLabel = (rule != null && StringUtils.hasText(rule.getItemName()))
                ? rule.getItemName()
                : record.getTitle();
        String reminderTitle = buildReminderTitle(pet.getName(), itemLabel);

        HealthReminder reminder = new HealthReminder();
        reminder.setPetId(pet.getId());
        reminder.setOwnerId(pet.getOwnerId());
        reminder.setSourceRecordId(record.getId());
        reminder.setRuleId(rule != null ? rule.getId() : null);
        reminder.setRecordType(record.getRecordType());
        reminder.setTitle(reminderTitle);
        reminder.setDueDate(dueDate);
        reminder.setAdvanceDays(advanceDays);
        reminder.setStatus(initialStatus.name());
        healthReminderMapper.insert(reminder);

        if (initialStatus == ReminderStatus.DUE_SOON || initialStatus == ReminderStatus.OVERDUE) {
            dispatchReminderNotification(reminder, pet, initialStatus, today, diffDays);
        }
    }

    private void syncReminderForUpdatedRecord(Pet pet, HealthRecord record, HealthReminderRule rule, LocalDate oldNextDueDate) {
        LocalDate dueDate = record.getNextDueDate();
        HealthReminder linkedActive = healthReminderMapper.selectOne(new LambdaQueryWrapper<HealthReminder>()
                .eq(HealthReminder::getSourceRecordId, record.getId())
                .in(HealthReminder::getStatus, ACTIVE_REMINDER_STATUSES)
                .last("LIMIT 1"));

        if (dueDate == null) {
            if (linkedActive != null) {
                healthReminderMapper.deleteById(linkedActive.getId());
            }
            return;
        }

        if (linkedActive == null) {
            HealthReminder linkedTerminal = healthReminderMapper.selectOne(new LambdaQueryWrapper<HealthReminder>()
                    .eq(HealthReminder::getSourceRecordId, record.getId())
                    .in(HealthReminder::getStatus, TERMINAL_REMINDER_STATUSES)
                    .last("LIMIT 1"));
            if (linkedTerminal != null && Objects.equals(oldNextDueDate, dueDate)) {
                return;
            }
            Long ruleId = rule != null ? rule.getId() : null;
            if (hasNewerRecordOrReminder(
                    pet.getId(), pet.getName(), record.getRecordType(),
                    ruleId, record.getTitle(), record.getRecordDate(), record.getId())) {
                return;
            }
            closeActiveReminders(
                    pet.getId(),
                    pet.getName(),
                    record.getRecordType(),
                    ruleId,
                    record.getTitle(),
                    record.getRecordDate()
            );
            createAndMaybeDispatchReminder(pet, record, rule, dueDate);
            return;
        }

        Long nextRuleId = rule != null ? rule.getId() : null;
        int advanceDays = (rule != null && rule.getAdvanceDays() != null)
                ? rule.getAdvanceDays()
                : (linkedActive.getRuleId() == null && linkedActive.getAdvanceDays() != null
                ? linkedActive.getAdvanceDays()
                : DEFAULT_ADVANCE_DAYS);
        LocalDate today = LocalDate.now();
        long diffDays = ChronoUnit.DAYS.between(today, dueDate);
        ReminderStatus nextStatus = resolveReminderStatus(diffDays, advanceDays);
        String itemLabel = (rule != null && StringUtils.hasText(rule.getItemName()))
                ? rule.getItemName()
                : record.getTitle();
        String reminderTitle = buildReminderTitle(pet.getName(), itemLabel);

        healthReminderMapper.update(null, new LambdaUpdateWrapper<HealthReminder>()
                .eq(HealthReminder::getId, linkedActive.getId())
                .set(HealthReminder::getRecordType, record.getRecordType())
                .set(HealthReminder::getRuleId, nextRuleId)
                .set(HealthReminder::getTitle, reminderTitle)
                .set(HealthReminder::getDueDate, dueDate)
                .set(HealthReminder::getAdvanceDays, advanceDays)
                .set(HealthReminder::getStatus, nextStatus.name()));

        linkedActive.setRecordType(record.getRecordType());
        linkedActive.setRuleId(nextRuleId);
        linkedActive.setTitle(reminderTitle);
        linkedActive.setDueDate(dueDate);
        linkedActive.setAdvanceDays(advanceDays);
        linkedActive.setStatus(nextStatus.name());

        if (nextStatus == ReminderStatus.DUE_SOON || nextStatus == ReminderStatus.OVERDUE) {
            dispatchReminderNotification(linkedActive, pet, nextStatus, today, diffDays);
        }
    }

    private boolean dispatchReminderNotification(HealthReminder reminder, Pet pet,
                                                 ReminderStatus status, LocalDate today, long diffDays) {
        String dedupeKey = buildDedupeKey(reminder, status, today, diffDays);
        String title;
        String content;
        if (status == ReminderStatus.OVERDUE) {
            long overdueDays = Math.abs(diffDays);
            title = truncate(reminder.getTitle() + "（已逾期）", 120);
            content = truncate(String.format(
                    "爱宠「%s」的健康项目「%s」原定于 %s 到期，目前已逾期 %d 天，请尽快安排并在健康档案中登记最新记录。",
                    pet.getName(), reminder.getTitle(), reminder.getDueDate(), overdueDays), 500);
        } else {
            title = truncate(reminder.getTitle() + "（即将到期）", 120);
            if (diffDays == 0) {
                content = truncate(String.format(
                        "爱宠「%s」的健康项目「%s」今日（%s）到期，请及时处理并在健康档案中登记。",
                        pet.getName(), reminder.getTitle(), reminder.getDueDate()), 500);
            } else {
                content = truncate(String.format(
                        "爱宠「%s」的健康项目「%s」将于 %s 到期（距今 %d 天），请提前安排并在完成后登记健康记录。",
                        pet.getName(), reminder.getTitle(), reminder.getDueDate(), diffDays), 500);
            }
        }
        return notificationService.send(
                reminder.getOwnerId(),
                NotificationCategory.HEALTH_REMINDER,
                title,
                content,
                "PET_HEALTH",
                reminder.getPetId(),
                dedupeKey
        );
    }

    private String buildDedupeKey(HealthReminder reminder, ReminderStatus status, LocalDate today, long diffDays) {
        if (status == ReminderStatus.DUE_SOON) {
            return "REMINDER:" + reminder.getId() + ":DUE_SOON:" + reminder.getDueDate();
        }
        if (diffDays == -1 || diffDays == 0) {
            return "REMINDER:" + reminder.getId() + ":OVERDUE:" + today;
        }
        return "REMINDER:" + reminder.getId() + ":OVERDUE:"
                + today.get(IsoFields.WEEK_BASED_YEAR) + "-W" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    private ReminderStatus resolveReminderStatus(long diffDays, int advanceDays) {
        if (diffDays < 0) {
            return ReminderStatus.OVERDUE;
        }
        if (diffDays <= advanceDays) {
            return ReminderStatus.DUE_SOON;
        }
        return ReminderStatus.UPCOMING;
    }

    private HealthRecord findLatestWeightRecord(Long petId) {
        return healthRecordMapper.selectOne(new LambdaQueryWrapper<HealthRecord>()
                .eq(HealthRecord::getPetId, petId)
                .eq(HealthRecord::getRecordType, HealthRecordType.WEIGHT.name())
                .isNotNull(HealthRecord::getWeightKg)
                .orderByDesc(HealthRecord::getRecordDate, HealthRecord::getId)
                .last("LIMIT 1"));
    }

    private void syncLatestPetWeight(Long petId) {
        HealthRecord latestWeight = findLatestWeightRecord(petId);
        if (latestWeight != null) {
            petMapper.update(null, new LambdaUpdateWrapper<Pet>()
                    .eq(Pet::getId, petId)
                    .set(Pet::getWeightKg, latestWeight.getWeightKg()));
        }
    }

    private Pet requirePet(Long petId) {
        Pet pet = petMapper.selectById(petId);
        if (pet == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "宠物档案不存在");
        }
        return pet;
    }

    private HealthRecord requireHealthRecord(Long petId, Long recordId) {
        HealthRecord record = healthRecordMapper.selectById(recordId);
        if (record == null || !petId.equals(record.getPetId())) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "健康记录不存在");
        }
        return record;
    }

    private HealthReminderRule requireEnabledRule(Long ruleId, HealthRecordType recordType, Pet pet) {
        HealthReminderRule rule = healthReminderRuleMapper.selectById(ruleId);
        if (rule == null || !Integer.valueOf(1).equals(rule.getEnabled())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒周期模板不存在或已停用");
        }
        if (recordType == null || !recordType.name().equals(rule.getRecordType())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒模板与当前健康记录类型不匹配");
        }
        String ruleSpecies = rule.getSpecies();
        if (!"ALL".equalsIgnoreCase(ruleSpecies)
                && (pet == null || !StringUtils.hasText(pet.getSpecies())
                || !pet.getSpecies().equalsIgnoreCase(ruleSpecies))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒模板不适用于该宠物品种/物种");
        }
        return rule;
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

    private void assertOwnerSelfOrAdmin(Pet pet) {
        LoginUser current = SecurityUtils.getCurrentUser();
        if (UserRole.ADMIN.name().equals(current.getRole())) {
            return;
        }
        if (UserRole.OWNER.name().equals(current.getRole()) && current.getUserId().equals(pet.getOwnerId())) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    private String validateRuleSpecies(String species) {
        String normalized = species == null ? "" : species.trim().toUpperCase();
        if (!VALID_RULE_SPECIES.contains(normalized)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "适用物种仅支持 DOG、CAT 或 ALL");
        }
        return normalized;
    }

    private void validateRuleRecordType(HealthRecordType recordType) {
        if (!REMINDER_RECORD_TYPES.contains(recordType)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "提醒模板仅支持 VACCINE、DEWORM_INTERNAL、DEWORM_EXTERNAL 或 CHECKUP");
        }
    }

    private int reminderStatusOrder(String status) {
        if (ReminderStatus.OVERDUE.name().equals(status)) {
            return 0;
        }
        if (ReminderStatus.DUE_SOON.name().equals(status)) {
            return 1;
        }
        if (ReminderStatus.UPCOMING.name().equals(status)) {
            return 2;
        }
        if (ReminderStatus.DONE.name().equals(status)) {
            return 3;
        }
        return 4;
    }

    private HealthReminderRule requireRuleForUpdate(Long ruleId, HealthRecordType recordType, Pet pet, Long recordId) {
        HealthReminderRule rule = healthReminderRuleMapper.selectById(ruleId);
        if (rule == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒周期模板不存在或已删除");
        }
        if (!Integer.valueOf(1).equals(rule.getEnabled())) {
            HealthReminder existingLinked = healthReminderMapper.selectOne(new LambdaQueryWrapper<HealthReminder>()
                    .eq(HealthReminder::getSourceRecordId, recordId)
                    .eq(HealthReminder::getRuleId, ruleId)
                    .last("LIMIT 1"));
            if (existingLinked == null) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒周期模板已停用");
            }
        }
        if (recordType == null || !recordType.name().equals(rule.getRecordType())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒模板与当前健康记录类型不匹配");
        }
        String ruleSpecies = rule.getSpecies();
        if (!"ALL".equalsIgnoreCase(ruleSpecies)
                && (pet == null || !StringUtils.hasText(pet.getSpecies())
                || !pet.getSpecies().equalsIgnoreCase(ruleSpecies))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "所选提醒模板不适用于该宠物品种/物种");
        }
        return rule;
    }

    private Map<Long, Long> loadRuleIdMapByRecordIds(List<HealthRecord> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> recordIds = records.stream()
                .map(HealthRecord::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (recordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<HealthReminder> reminders = healthReminderMapper.selectList(new LambdaQueryWrapper<HealthReminder>()
                .in(HealthReminder::getSourceRecordId, recordIds)
                .isNotNull(HealthReminder::getRuleId)
                .orderByDesc(HealthReminder::getId));
        if (reminders == null || reminders.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> map = new HashMap<>();
        for (HealthReminder r : reminders) {
            if (r.getSourceRecordId() != null && r.getRuleId() != null) {
                map.putIfAbsent(r.getSourceRecordId(), r.getRuleId());
            }
        }
        return map;
    }

    private HealthRecordVO toRecordVO(HealthRecord r, Long ruleId) {
        return new HealthRecordVO(
                r.getId(),
                r.getPetId(),
                r.getRecordType(),
                r.getTitle(),
                r.getRecordDate(),
                r.getNextDueDate(),
                ruleId,
                r.getInstitution(),
                r.getProductOrDrug(),
                r.getWeightKg(),
                r.getIsAbnormal(),
                r.getDetails(),
                r.getAttachmentUrls() != null ? r.getAttachmentUrls() : Collections.emptyList(),
                r.getSourceCheckupId(),
                r.getCreatedBy(),
                r.getCreatedRole(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getSourceCheckupId() != null
        );
    }

    private HealthReminderVO toReminderVO(HealthReminder r, Pet pet, LocalDate today) {
        long daysUntilDue = r.getDueDate() != null ? ChronoUnit.DAYS.between(today, r.getDueDate()) : 0L;
        return new HealthReminderVO(
                r.getId(),
                r.getPetId(),
                pet != null ? pet.getName() : null,
                pet != null ? pet.getSpecies() : null,
                r.getOwnerId(),
                r.getSourceRecordId(),
                r.getRuleId(),
                r.getRecordType(),
                r.getTitle(),
                r.getDueDate(),
                r.getAdvanceDays(),
                r.getStatus(),
                daysUntilDue,
                r.getCompletedAt(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
