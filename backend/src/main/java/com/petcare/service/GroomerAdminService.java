package com.petcare.service;

import com.petcare.dto.schedule.GroomerScheduleDtos.AdminGroomerVO;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerCreateRequest;
import com.petcare.dto.schedule.GroomerScheduleDtos.GroomerUpdateRequest;

import java.util.List;

public interface GroomerAdminService {

    List<AdminGroomerVO> listGroomers(String keyword, String specialtySpecies, Integer workStatus);

    AdminGroomerVO createGroomer(GroomerCreateRequest request);

    AdminGroomerVO updateGroomer(Long id, GroomerUpdateRequest request);
}
