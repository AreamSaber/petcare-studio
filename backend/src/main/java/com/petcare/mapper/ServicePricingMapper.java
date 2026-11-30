package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.entity.ServicePricing;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ServicePricingMapper extends BaseMapper<ServicePricing> {

    List<ServicePricing> selectAllByServiceIdIncludeDeleted(@Param("serviceId") Long serviceId);

    int restoreAndUpdatePricing(ServicePricing pricing);
}
