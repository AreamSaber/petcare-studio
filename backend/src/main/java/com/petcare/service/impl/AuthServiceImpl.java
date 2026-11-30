package com.petcare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.petcare.common.api.ErrorCode;
import com.petcare.common.enums.UserRole;
import com.petcare.common.exception.BusinessException;
import com.petcare.common.util.JwtUtils;
import com.petcare.common.util.SecurityUtils;
import com.petcare.dto.auth.ChangePasswordRequest;
import com.petcare.dto.auth.LoginRequest;
import com.petcare.dto.auth.RefreshTokenRequest;
import com.petcare.dto.auth.RegisterRequest;
import com.petcare.dto.auth.UpdateProfileRequest;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysUserMapper;
import com.petcare.service.AuthService;
import com.petcare.vo.auth.AuthTokenVO;
import com.petcare.vo.auth.UserProfileVO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final int MAX_LOGIN_FAIL_COUNT = 5;
    private static final int LOCK_MINUTES = 10;

    private final SysUserMapper sysUserMapper;
    private final GroomerProfileMapper groomerProfileMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO register(RegisterRequest request) {
        long existing = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.getUsername())
                .or()
                .eq(SysUser::getPhone, request.getPhone()));
        if (existing > 0) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }

        SysUser user = new SysUser();
        user.setUsername(request.getUsername().trim());
        user.setPhone(request.getPhone().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setRole(UserRole.OWNER.name());
        user.setStatus(1);
        user.setLoginFailCount(0);
        user.setTokenVersion(1);
        user.setLastLoginAt(LocalDateTime.now());
        sysUserMapper.insert(user);

        return issueTokens(user);
    }

    @Override
    public AuthTokenVO login(LoginRequest request) {
        String account = request.getAccount().trim();
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, account)
                .or()
                .eq(SysUser::getPhone, account)
                .last("LIMIT 1"));
        if (user == null) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        LocalDateTime now = LocalDateTime.now();
        if (user.getLockUntil() != null && user.getLockUntil().isAfter(now)) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            boolean lockExpired = user.getLockUntil() != null && !user.getLockUntil().isAfter(now);
            int baseFailCount = lockExpired ? 0 : (user.getLoginFailCount() == null ? 0 : user.getLoginFailCount());
            int nextFailCount = baseFailCount + 1;
            LocalDateTime lockUntil = nextFailCount >= MAX_LOGIN_FAIL_COUNT ? now.plusMinutes(LOCK_MINUTES) : null;
            sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getId, user.getId())
                    .set(SysUser::getLoginFailCount, nextFailCount)
                    .set(SysUser::getLockUntil, lockUntil));
            if (lockUntil != null) {
                throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
            }
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getLoginFailCount, 0)
                .set(SysUser::getLockUntil, null)
                .set(SysUser::getLastLoginAt, now));
        user.setLoginFailCount(0);
        user.setLockUntil(null);
        user.setLastLoginAt(now);

        return issueTokens(user);
    }

    @Override
    public AuthTokenVO refresh(RefreshTokenRequest request) {
        Claims claims;
        try {
            claims = jwtUtils.parseClaims(request.getRefreshToken().trim());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (!JwtUtils.TOKEN_TYPE_REFRESH.equals(claims.get("tokenType", String.class))) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        Long userId = Long.parseLong(claims.getSubject());
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        Integer tokenVersion = jwtUtils.extractTokenVersion(claims);
        int currentVersion = user.getTokenVersion() == null ? 1 : user.getTokenVersion();
        if (tokenVersion == null || tokenVersion != currentVersion) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        return issueTokens(user);
    }

    @Override
    public UserProfileVO getCurrentProfile() {
        Long userId = SecurityUtils.getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return buildUserProfile(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserProfileVO updateCurrentProfile(UpdateProfileRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getNickname, request.getNickname().trim())
                .set(SysUser::getAvatarUrl, request.getAvatarUrl()));
        user.setNickname(request.getNickname().trim());
        user.setAvatarUrl(request.getAvatarUrl());
        return buildUserProfile(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO changePassword(ChangePasswordRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "原密码不正确");
        }
        int expectedNextVersion = (user.getTokenVersion() == null ? 1 : user.getTokenVersion()) + 1;
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getPasswordHash, passwordEncoder.encode(request.getNewPassword()))
                .setSql("token_version = COALESCE(token_version, 1) + 1"));

        SysUser updated = sysUserMapper.selectById(userId);
        if (updated == null) {
            updated = user;
        }
        int currentVersion = updated.getTokenVersion() == null ? 1 : updated.getTokenVersion();
        if (currentVersion < expectedNextVersion) {
            updated.setTokenVersion(expectedNextVersion);
        }
        return issueTokens(updated);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void logout() {
        Long userId = SecurityUtils.getCurrentUserId();
        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .setSql("token_version = COALESCE(token_version, 1) + 1"));
    }

    private AuthTokenVO issueTokens(SysUser user) {
        int tokenVersion = user.getTokenVersion() == null ? 1 : user.getTokenVersion();
        String accessToken = jwtUtils.generateAccessToken(user.getId(), user.getUsername(), user.getRole(), tokenVersion);
        String refreshToken = jwtUtils.generateRefreshToken(user.getId(), user.getUsername(), user.getRole(), tokenVersion);
        return new AuthTokenVO(accessToken, refreshToken, jwtUtils.getAccessExpireSeconds(), buildUserProfile(user));
    }

    private UserProfileVO buildUserProfile(SysUser user) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setPhone(user.getPhone());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setLastLoginAt(user.getLastLoginAt());

        if (UserRole.GROOMER.name().equals(user.getRole())) {
            GroomerProfile gp = groomerProfileMapper.selectOne(new LambdaQueryWrapper<GroomerProfile>()
                    .eq(GroomerProfile::getUserId, user.getId())
                    .last("LIMIT 1"));
            if (gp != null) {
                UserProfileVO.GroomerSummary summary = new UserProfileVO.GroomerSummary();
                summary.setGroomerId(gp.getId());
                summary.setEmployeeNo(gp.getEmployeeNo());
                summary.setTitle(gp.getTitle());
                summary.setSpecialtySpecies(gp.getSpecialtySpecies());
                summary.setExperienceYears(gp.getExperienceYears());
                summary.setAvgRating(gp.getAvgRating());
                summary.setCompletedOrders(gp.getCompletedOrders());
                summary.setWorkStatus(gp.getWorkStatus());
                vo.setGroomerProfile(summary);
            }
        }
        return vo;
    }
}
