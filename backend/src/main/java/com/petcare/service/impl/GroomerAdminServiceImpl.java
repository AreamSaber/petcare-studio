package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.dto.schedule.GroomerScheduleDtos.AdminGroomerVO;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerCreateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerUpdateRequest;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.GroomerAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GroomerAdminServiceImpl implements GroomerAdminService {

    private static final Set<String> VALID_SPECIALTIES = Set.of("DOG", "CAT", "ALL");
    private static final String DEFAULT_TITLE = "资深洗护师";

    private final GroomerProfileMapper groomerProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public List<AdminGroomerVO> listGroomers(String keyword, String specialtySpecies, Integer workStatus) {
        LambdaQueryWrapper<GroomerProfile> wrapper = new LambdaQueryWrapper<GroomerProfile>()
                .orderByDesc(GroomerProfile::getWorkStatus)
                .orderByAsc(GroomerProfile::getId);

        if (StringUtils.hasText(specialtySpecies)) {
            wrapper.eq(GroomerProfile::getSpecialtySpecies, specialtySpecies.trim().toUpperCase());
        }
        if (workStatus != null) {
            wrapper.eq(GroomerProfile::getWorkStatus, workStatus);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            List<SysUser> matchedUsers = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRole, UserRole.GROOMER.name())
                    .and(w -> w.like(SysUser::getNickname, kw)
                            .or().like(SysUser::getUsername, kw)
                            .or().like(SysUser::getPhone, kw)));
            Set<Long> matchedUserIds = matchedUsers.stream().map(SysUser::getId).collect(Collectors.toSet());
            wrapper.and(w -> {
                w.like(GroomerProfile::getEmployeeNo, kw)
                        .or().like(GroomerProfile::getTitle, kw);
                if (!matchedUserIds.isEmpty()) {
                    w.or().in(GroomerProfile::getUserId, matchedUserIds);
                }
            });
        }

        List<GroomerProfile> profiles = groomerProfileMapper.selectList(wrapper);
        if (profiles.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = profiles.stream().map(GroomerProfile::getUserId).collect(Collectors.toSet());
        Map<Long, SysUser> userMap = sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        return profiles.stream()
                .map(profile -> toVO(profile, userMap.get(profile.getUserId())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminGroomerVO createGroomer(GroomerCreateRequest request) {
        String username = request.username().trim();
        String phone = request.phone().trim();
        String nickname = request.nickname().trim();
        String employeeNo = request.employeeNo().trim();
        String specialty = validateSpecialtySpecies(request.specialtySpecies());

        long existingUsers = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .or()
                .eq(SysUser::getPhone, phone));
        if (existingUsers > 0) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }

        long existingEmpNo = groomerProfileMapper.selectCount(new LambdaQueryWrapper<GroomerProfile>()
                .eq(GroomerProfile::getEmployeeNo, employeeNo));
        if (existingEmpNo > 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "员工工号已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(nickname);
        user.setAvatarUrl(trimToNull(request.avatarUrl()));
        user.setRole(UserRole.GROOMER.name());
        user.setStatus(1);
        user.setLoginFailCount(0);
        sysUserMapper.insert(user);

        GroomerProfile profile = new GroomerProfile();
        profile.setUserId(user.getId());
        profile.setEmployeeNo(employeeNo);
        profile.setTitle(StringUtils.hasText(request.title()) ? request.title().trim() : DEFAULT_TITLE);
        profile.setSpecialtySpecies(specialty);
        profile.setExperienceYears(request.experienceYears() != null ? request.experienceYears() : 1);
        profile.setBio(trimToNull(request.bio()));
        profile.setAvgRating(new BigDecimal("5.00"));
        profile.setCompletedOrders(0);
        profile.setWorkStatus(1);
        groomerProfileMapper.insert(profile);

        return toVO(profile, user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminGroomerVO updateGroomer(Long id, GroomerUpdateRequest request) {
        GroomerProfile profile = groomerProfileMapper.selectById(id);
        if (profile == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "洗护师档案不存在");
        }
        String specialty = validateSpecialtySpecies(request.specialtySpecies());
        if (request.workStatus() == null || (request.workStatus() != 0 && request.workStatus() != 1)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "接单状态仅支持 0 或 1");
        }

        SysUser user = sysUserMapper.selectById(profile.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "洗护师关联账号不存在");
        }

        String nickname = request.nickname().trim();
        String avatarUrl = trimToNull(request.avatarUrl());
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getNickname, nickname)
                .set(SysUser::getAvatarUrl, avatarUrl));
        user.setNickname(nickname);
        user.setAvatarUrl(avatarUrl);

        String title = StringUtils.hasText(request.title())
                ? request.title().trim()
                : (StringUtils.hasText(profile.getTitle()) ? profile.getTitle() : DEFAULT_TITLE);
        Integer experienceYears = request.experienceYears() != null
                ? request.experienceYears()
                : profile.getExperienceYears();
        String bio = trimToNull(request.bio());

        groomerProfileMapper.update(null, new LambdaUpdateWrapper<GroomerProfile>()
                .eq(GroomerProfile::getId, profile.getId())
                .set(GroomerProfile::getTitle, title)
                .set(GroomerProfile::getSpecialtySpecies, specialty)
                .set(GroomerProfile::getExperienceYears, experienceYears)
                .set(GroomerProfile::getBio, bio)
                .set(GroomerProfile::getWorkStatus, request.workStatus()));

        profile.setTitle(title);
        profile.setSpecialtySpecies(specialty);
        profile.setExperienceYears(experienceYears);
        profile.setBio(bio);
        profile.setWorkStatus(request.workStatus());

        return toVO(profile, user);
    }

    private String validateSpecialtySpecies(String specialtySpecies) {
        if (!StringUtils.hasText(specialtySpecies)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "擅长物种不能为空");
        }
        String normalized = specialtySpecies.trim().toUpperCase();
        if (!VALID_SPECIALTIES.contains(normalized)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "擅长物种仅支持 DOG、CAT 或 ALL");
        }
        return normalized;
    }

    private AdminGroomerVO toVO(GroomerProfile profile, SysUser user) {
        return new AdminGroomerVO(
                profile.getId(),
                profile.getUserId(),
                user != null ? user.getUsername() : null,
                user != null ? user.getPhone() : null,
                user != null ? user.getNickname() : null,
                user != null ? user.getAvatarUrl() : null,
                user != null ? user.getStatus() : null,
                profile.getEmployeeNo(),
                profile.getTitle(),
                profile.getSpecialtySpecies(),
                profile.getExperienceYears(),
                profile.getBio(),
                profile.getAvgRating(),
                profile.getCompletedOrders(),
                profile.getWorkStatus()
        );
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
