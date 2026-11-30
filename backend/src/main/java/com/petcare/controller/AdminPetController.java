package com.petcare.controller;

import com.petcare.common.api.PageResult;
import com.petcare.common.api.Result;
import com.petcare.service.PetService;
import com.petcare.vo.pet.PetVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理员-宠物档案总览", description = "全平台宠物档案检索与分页查看")
@RestController
@RequestMapping("/api/v1/admin/pets")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPetController {

    private final PetService petService;

    @Operation(summary = "分页检索全平台宠物档案")
    @GetMapping
    public Result<PageResult<PetVO>> pageAdminPets(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String species,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(petService.pageAdminPets(keyword, species, page, size));
    }
}
