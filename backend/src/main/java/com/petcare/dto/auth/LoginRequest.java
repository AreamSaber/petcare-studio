package com.petcare.dto.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "请输入用户名或手机号")
    private String account;

    @NotBlank(message = "请输入密码")
    private String password;
}
