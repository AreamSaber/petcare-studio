package com.petcare.vo.auth;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class UserProfileVO {

    private Long id;
    private String username;
    private String phone;
    private String nickname;
    private String avatarUrl;
    private String role;
    private Integer status;
    private LocalDateTime lastLoginAt;
    private GroomerSummary groomerProfile;

    @Data
    public static class GroomerSummary {
        private Long groomerId;
        private String employeeNo;
        private String title;
        private String specialtySpecies;
        private Integer experienceYears;
        private BigDecimal avgRating;
        private Integer completedOrders;
        private Integer workStatus;
    }
}
