package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.dto.pet.PetAlertTagRequest;
import com.petcare.dto.pet.PetSaveRequest;
import com.petcare.entity.PetAlertTag;
import com.petcare.service.PetService;
import com.petcare.vo.pet.PetVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "宠物档案与禁忌标签", description = "宠物主宠物档案维护与洗护禁忌警示标签管理")
@RestController
@RequestMapping("/api/v1/pets")
@RequiredArgsConstructor
public class PetController {

    private final PetService petService;

    @Operation(summary = "查询本人名下宠物列表")
    @PreAuthorize("hasRole('OWNER')")
    @GetMapping
    public Result<List<PetVO>> listMyPets() {
        return Result.ok(petService.listMyPets());
    }

    @Operation(summary = "新增宠物档案（自动写入初始体重记录）")
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping
    public Result<PetVO> createPet(@Valid @RequestBody PetSaveRequest request) {
        return Result.ok(petService.createPet(request));
    }

    @Operation(summary = "查询宠物综合详情")
    @PreAuthorize("hasAnyRole('OWNER','GROOMER','ADMIN')")
    @GetMapping("/{petId}")
    public Result<PetVO> getPetDetail(@PathVariable Long petId) {
        return Result.ok(petService.getPetDetail(petId));
    }

    @Operation(summary = "编辑宠物基础信息")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @PutMapping("/{petId}")
    public Result<PetVO> updatePet(@PathVariable Long petId, @Valid @RequestBody PetSaveRequest request) {
        return Result.ok(petService.updatePet(petId, request));
    }

    @Operation(summary = "删除宠物档案（存在未完成预约时禁止删除）")
    @PreAuthorize("hasRole('OWNER')")
    @DeleteMapping("/{petId}")
    public Result<Void> deletePet(@PathVariable Long petId) {
        petService.deletePet(petId);
        return Result.ok();
    }

    @Operation(summary = "新增宠物洗护禁忌/健康警示标签")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @PostMapping("/{petId}/alert-tags")
    public Result<PetAlertTag> addAlertTag(@PathVariable Long petId,
                                           @Valid @RequestBody PetAlertTagRequest request) {
        return Result.ok(petService.addAlertTag(petId, request));
    }

    @Operation(summary = "删除宠物禁忌标签")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    @DeleteMapping("/{petId}/alert-tags/{tagId}")
    public Result<Void> deleteAlertTag(@PathVariable Long petId, @PathVariable Long tagId) {
        petService.deleteAlertTag(petId, tagId);
        return Result.ok();
    }
}
