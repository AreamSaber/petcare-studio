package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.service.PublicQueryService;
import com.petcare.vo.pub.HomeVO;
import com.petcare.vo.pub.PublicGroomerVO;
import com.petcare.vo.pub.PublicReviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "公开浏览接口", description = "首页聚合、上架服务目录与阶梯价、洗护师名录与门店评价广场")
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicController {

    private final PublicQueryService publicQueryService;

    @Operation(summary = "首页聚合数据")
    @GetMapping("/home")
    public Result<HomeVO> home() {
        return Result.ok(publicQueryService.getHomeData());
    }

    @Operation(summary = "浏览上架服务分类与服务列表")
    @GetMapping("/services")
    public Result<Map<String, Object>> services(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String itemType,
            @RequestParam(required = false) String species,
            @RequestParam(required = false) String keyword) {
        return Result.ok(publicQueryService.listPublicServices(categoryId, itemType, species, keyword));
    }

    @Operation(summary = "服务详情、阶梯价格与关联评价")
    @GetMapping("/services/{id}")
    public Result<Map<String, Object>> serviceDetail(@PathVariable Long id) {
        return Result.ok(publicQueryService.getPublicServiceDetail(id));
    }

    @Operation(summary = "可预约洗护师公开名录")
    @GetMapping("/groomers")
    public Result<List<PublicGroomerVO>> groomers(@RequestParam(required = false) String species) {
        return Result.ok(publicQueryService.listPublicGroomers(species));
    }

    @Operation(summary = "门店评价广场分页列表")
    @GetMapping("/reviews")
    public Result<PageResult<PublicReviewVO>> reviews(
            @RequestParam(required = false) Long groomerId,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) Boolean hasImages,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(publicQueryService.listPublicReviews(groomerId, minRating, hasImages, page, size));
    }
}
