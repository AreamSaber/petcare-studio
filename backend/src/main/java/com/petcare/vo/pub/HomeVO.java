package com.petcare.vo.pub;

import com.petcare.entity.SysBannerNotice;
import lombok.Data;

import java.util.List;

@Data
public class HomeVO {

    private List<SysBannerNotice> banners;
    private List<SysBannerNotice> notices;
    private List<PublicServiceVO> featuredServices;
    private List<PublicGroomerVO> groomers;
}
