package com.petcare.vo.pet;

import com.petcare.entity.PetAlertTag;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PetVO {

    private Long id;
    private Long ownerId;
    private String ownerNickname;
    private String ownerPhone;
    private String name;
    private String species;
    private String breed;
    private String gender;
    private LocalDate birthday;
    private BigDecimal weightKg;
    private String sizeLevel;
    private String coatType;
    private Integer neutered;
    private String microchipNo;
    private String avatarUrl;
    private String remark;
    private LocalDateTime createdAt;

    private List<PetAlertTag> alertTags;
    private long pendingReminderCount;
    private LocalDateTime lastCheckupAt;
}
