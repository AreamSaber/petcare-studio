package com.petcare.vo.pub;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PublicGroomerVO {

    private Long groomerId;
    private Long userId;
    private String employeeNo;
    private String nickname;
    private String avatarUrl;
    private String title;
    private String specialtySpecies;
    private Integer experienceYears;
    private String bio;
    private BigDecimal avgRating;
    private Integer completedOrders;
}
