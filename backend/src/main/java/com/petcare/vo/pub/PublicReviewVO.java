package com.petcare.vo.pub;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PublicReviewVO {

    private Long id;
    private Long appointmentId;
    private String ownerNickname;
    private String ownerAvatarUrl;
    private String petName;
    private String petBreed;
    private Long groomerId;
    private String groomerNickname;
    private Integer serviceRating;
    private Integer groomerRating;
    private List<String> tags;
    private String content;
    private List<String> imageUrls;
    private String merchantReply;
    private LocalDateTime repliedAt;
    private LocalDateTime createdAt;
}
