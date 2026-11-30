package com.petcare.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthTokenVO {

    private String accessToken;
    private String refreshToken;
    private long expiresIn;
    private UserProfileVO user;
}
