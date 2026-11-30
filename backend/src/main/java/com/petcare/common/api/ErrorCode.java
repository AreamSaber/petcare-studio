package com.petcare.common.api;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    SUCCESS(0, HttpStatus.OK, "OK"),

    // 1xxxx 通用与参数校验
    VALIDATION_ERROR(10001, HttpStatus.BAD_REQUEST, "请求参数校验失败"),
    RESOURCE_NOT_FOUND(10002, HttpStatus.NOT_FOUND, "目标资源不存在或已删除"),

    // 2xxxx 认证与权限
    UNAUTHORIZED(20001, HttpStatus.UNAUTHORIZED, "未登录或访问令牌无效/已过期"),
    REFRESH_TOKEN_INVALID(20002, HttpStatus.UNAUTHORIZED, "刷新令牌无效或已过期"),
    FORBIDDEN(20003, HttpStatus.FORBIDDEN, "权限不足或无权访问该资源"),
    INVALID_CREDENTIALS(20004, HttpStatus.BAD_REQUEST, "用户名/手机号或密码错误"),
    ACCOUNT_LOCKED(20005, HttpStatus.LOCKED, "连续密码错误 5 次，账号已临时锁定 10 分钟"),
    ACCOUNT_DISABLED(20006, HttpStatus.FORBIDDEN, "账号已被管理员禁用"),
    USER_ALREADY_EXISTS(20007, HttpStatus.CONFLICT, "用户名或手机号已被注册"),

    // 3xxxx 宠物与档案
    PET_LIMIT_EXCEEDED(30001, HttpStatus.BAD_REQUEST, "单个宠物主最多维护 20 只宠物"),
    PET_HAS_ACTIVE_APPOINTMENT(30002, HttpStatus.CONFLICT, "该宠物存在未完成洗护预约，无法删除"),

    // 4xxxx 服务、预约与排班并发
    SERVICE_UNAVAILABLE(40001, HttpStatus.BAD_REQUEST, "服务已下架或不支持该宠物体型/毛长定价"),
    INVALID_APPOINTMENT_DATE(40002, HttpStatus.BAD_REQUEST, "仅可预约今日（提前≥30分钟）至未来 14 天内时段"),
    APPT_SLOT_CONFLICT(40901, HttpStatus.CONFLICT, "所选洗护师时间槽已被抢占或排班已满"),
    PET_TIME_CONFLICT(40902, HttpStatus.CONFLICT, "该宠物在所选时间段内已有其他有效预约"),
    APPT_INVALID_TRANSITION(40903, HttpStatus.CONFLICT, "当前订单状态/阶段不允许执行该流转操作"),
    APPT_SELF_MODIFY_FORBIDDEN(40904, HttpStatus.BAD_REQUEST, "距预约开始不足 2 小时或已超最大改期次数（2次）"),
    VERIFY_CODE_MISMATCH(40905, HttpStatus.BAD_REQUEST, "到店核销码错误"),
    SCHEDULE_HAS_ACTIVE_ORDERS(40906, HttpStatus.CONFLICT, "该排班存在有效预约，请先改派后再修改/停班"),

    // 5xxxx 初检、健康档案与评价
    CHECKUP_ALERT_UNCONFIRMED(50001, HttpStatus.BAD_REQUEST, "必须勾选确认宠物健康禁忌后方可提交初检或开始洗护"),
    CHECKUP_UNSUITABLE_FOR_WASH(50002, HttpStatus.CONFLICT, "初检判定不适宜洗护，禁止推进至洗护阶段"),
    HEALTH_RECORD_READONLY(50003, HttpStatus.FORBIDDEN, "洗护初检自动同步的健康记录不允许宠物主删除或修改"),
    REVIEW_ALREADY_SUBMITTED(50004, HttpStatus.CONFLICT, "该订单已完成评价，不可重复提交"),

    // 6xxxx 文件上传
    FILE_TYPE_NOT_ALLOWED(60001, HttpStatus.BAD_REQUEST, "仅支持 JPG/JPEG/PNG/WEBP 格式图片"),
    FILE_SIZE_EXCEEDED(60002, HttpStatus.BAD_REQUEST, "单张图片大小不能超过 5MB"),

    // 9xxxx 系统异常
    INTERNAL_ERROR(99999, HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部异常");

    private final int code;
    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }
}
