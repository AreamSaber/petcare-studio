package com.petcare.service;

import com.petcare.dto.auth.ChangePasswordRequest;
import com.petcare.dto.auth.LoginRequest;
import com.petcare.dto.auth.RefreshTokenRequest;
import com.petcare.dto.auth.RegisterRequest;
import com.petcare.dto.auth.UpdateProfileRequest;
import com.petcare.vo.auth.AuthTokenVO;
import com.petcare.vo.auth.UserProfileVO;

public interface AuthService {

    AuthTokenVO register(RegisterRequest request);

    AuthTokenVO login(LoginRequest request);

    AuthTokenVO refresh(RefreshTokenRequest request);

    UserProfileVO getCurrentProfile();

    UserProfileVO updateCurrentProfile(UpdateProfileRequest request);

    AuthTokenVO changePassword(ChangePasswordRequest request);

    void logout();
}
