package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.vo.pub.HomeVO;
import com.petcare.vo.pub.PublicGroomerVO;
import com.petcare.vo.pub.PublicReviewVO;
import com.petcare.vo.pub.PublicServiceVO;

import java.util.List;
import java.util.Map;

public interface PublicQueryService {

    HomeVO getHomeData();

    Map<String, Object> listPublicServices(Long categoryId, String itemType, String species, String keyword);

    Map<String, Object> getPublicServiceDetail(Long id);

    List<PublicGroomerVO> listPublicGroomers(String species);

    PageResult<PublicReviewVO> listPublicReviews(Long groomerId, Integer minRating, Boolean hasImages, long page, long size);
}
