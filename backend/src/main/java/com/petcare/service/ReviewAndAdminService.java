package com.petcare.service;

import com.petcare.common.api.PageResult;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminReviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.AdminUserVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.BannerNoticeRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.CreateReviewRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.DashboardOverviewVO;
import com.petcare.dto.ops.ReviewAndAdminDtos.ResetPasswordRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewReplyRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.ReviewVisibilityRequest;
import com.petcare.dto.ops.ReviewAndAdminDtos.UserStatusRequest;
import com.petcare.entity.SysBannerNotice;
import com.petcare.entity.SysOperationLog;

import java.time.LocalDate;
import java.util.List;

public interface ReviewAndAdminService {

    AdminReviewVO submitReview(Long appointmentId, CreateReviewRequest request);

    PageResult<AdminReviewVO> pageAdminReviews(Long groomerId, Integer visible, Integer minRating,
                                               Boolean replied, String keyword, long page, long size);

    AdminReviewVO replyReview(Long id, ReviewReplyRequest request);

    AdminReviewVO toggleReviewVisibility(Long id, ReviewVisibilityRequest request);

    DashboardOverviewVO getDashboardOverview();

    List<SysBannerNotice> listBannersNotices(String contentType, Integer status);

    SysBannerNotice createBannerNotice(BannerNoticeRequest request);

    SysBannerNotice updateBannerNotice(Long id, BannerNoticeRequest request);

    void deleteBannerNotice(Long id);

    PageResult<AdminUserVO> pageUsers(String role, Integer status, String keyword, long page, long size);

    AdminUserVO updateUserStatus(Long id, UserStatusRequest request);

    void resetUserPassword(Long id, ResetPasswordRequest request);

    PageResult<SysOperationLog> pageOperationLogs(String module, String operatorName,
                                                  LocalDate startDate, LocalDate endDate,
                                                  long page, long size);
}
