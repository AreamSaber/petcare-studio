package com.petcare.controller;

import com.petcare.aspect.AuditLog;
import com.petcare.common.api.Result;
import com.petcare.dto.schedule.GroomerScheduleDtos.AdminGroomerVO;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerCreateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerUpdateRequest;
import com.petcare.service.GroomerAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理后台-洗护师管理", description = "洗护师账号创建与档案信息维护")
@RestController
@RequestMapping("/api/v1/admin/groomers")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminGroomerController {

    private final GroomerAdminService groomerAdminService;

    @Operation(summary = "查询洗护师列表")
    @GetMapping
    public Result<List<AdminGroomerVO>> listGroomers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String specialtySpecies,
            @RequestParam(required = false) Integer workStatus) {
        return Result.ok(groomerAdminService.listGroomers(keyword, specialtySpecies, workStatus));
    }

    @Operation(summary = "新增洗护师")
    @AuditLog(module = "GROOMER", action = "新增洗护师")
    @PostMapping
    public Result<AdminGroomerVO> createGroomer(@Valid @RequestBody GroomerCreateRequest request) {
        return Result.ok(groomerAdminService.createGroomer(request));
    }

    @Operation(summary = "更新洗护师信息")
    @AuditLog(module = "GROOMER", action = "更新洗护师信息")
    @PutMapping("/{id}")
    public Result<AdminGroomerVO> updateGroomer(
            @PathVariable Long id,
            @Valid @RequestBody GroomerUpdateRequest request) {
        return Result.ok(groomerAdminService.updateGroomer(id, request));
    }
}
