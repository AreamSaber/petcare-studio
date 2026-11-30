package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.dto.pet.PetAlertTagRequest;
import com.petcare.dto.pet.PetSaveRequest;
import com.petcare.entity.PetAlertTag;
import com.petcare.vo.pet.PetVO;

import java.util.List;

public interface PetService {

    List<PetVO> listMyPets();

    PetVO createPet(PetSaveRequest request);

    PetVO getPetDetail(Long petId);

    PetVO updatePet(Long petId, PetSaveRequest request);

    void deletePet(Long petId);

    PetAlertTag addAlertTag(Long petId, PetAlertTagRequest request);

    void deleteAlertTag(Long petId, Long tagId);

    PageResult<PetVO> pageAdminPets(String keyword, String species, long page, long size);
}
