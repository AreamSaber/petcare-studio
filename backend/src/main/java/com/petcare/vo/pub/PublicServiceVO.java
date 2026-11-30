package com.petcare.vo.pub;

import com.petcare.entity.ServicePricing;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class PublicServiceVO {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String name;
    private String itemType;
    private String applicableSpecies;
    private String coverUrl;
    private String summary;
    private List<String> serviceSteps;
    private Integer isFeatured;
    private Integer sortOrder;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private Integer minDuration;
    private Integer maxDuration;
    private List<ServicePricing> pricings;
}
