package com.petcare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.petcare.common.typehandler.StringListTypeHandler;
import com.petcare.entity.AppointmentReview;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AppointmentReviewMapper extends BaseMapper<AppointmentReview> {

    @Select("""
            SELECT r.id, r.appointment_id, r.owner_id, r.groomer_id, r.service_rating, r.groomer_rating,
                   r.tags, r.content, r.image_urls, r.merchant_reply, r.replied_at, r.visible,
                   r.created_at, r.updated_at, r.deleted
            FROM appointment_review r
            INNER JOIN appointment_item ai ON ai.appointment_id = r.appointment_id
            WHERE r.visible = 1
              AND r.deleted = 0
              AND ai.service_id = #{serviceId}
            GROUP BY r.id
            ORDER BY r.created_at DESC, r.id DESC
            LIMIT #{limit}
            """)
    @Results(id = "appointmentReviewResultMap", value = {
            @Result(column = "id", property = "id", id = true),
            @Result(column = "appointment_id", property = "appointmentId"),
            @Result(column = "owner_id", property = "ownerId"),
            @Result(column = "groomer_id", property = "groomerId"),
            @Result(column = "service_rating", property = "serviceRating"),
            @Result(column = "groomer_rating", property = "groomerRating"),
            @Result(column = "tags", property = "tags", typeHandler = StringListTypeHandler.class),
            @Result(column = "content", property = "content"),
            @Result(column = "image_urls", property = "imageUrls", typeHandler = StringListTypeHandler.class),
            @Result(column = "merchant_reply", property = "merchantReply"),
            @Result(column = "replied_at", property = "repliedAt"),
            @Result(column = "visible", property = "visible"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
            @Result(column = "deleted", property = "deleted")
    })
    List<AppointmentReview> selectRecentVisibleByServiceId(@Param("serviceId") Long serviceId,
                                                           @Param("limit") int limit);
}
