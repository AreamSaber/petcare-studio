package com.petcare.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface DashboardMapper {

    long countTodayAppointments(@Param("today") LocalDate today);

    long countTodayCompleted(@Param("today") LocalDate today);

    BigDecimal sumTodayRevenue(@Param("today") LocalDate today);

    long countPendingAbnormalCheckups();

    long countOverdueHealthPets(@Param("today") LocalDate today);

    List<DailyTrendRow> selectDailyTrends(@Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate);

    List<TopServiceRow> selectTopServices(@Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate,
                                          @Param("limit") int limit);

    List<GroomerWorkloadRow> selectGroomerWorkloads(@Param("startDate") LocalDate startDate,
                                                    @Param("endDate") LocalDate endDate);

    List<StatusCountRow> selectStatusDistribution();

    List<AbnormalCheckupRow> selectRecentAbnormalCheckups(@Param("limit") int limit);

    @Data
    class DailyTrendRow {
        private LocalDate statDate;
        private Long appointmentCount;
        private BigDecimal revenue;
    }

    @Data
    class TopServiceRow {
        private Long serviceId;
        private String serviceName;
        private String itemType;
        private Long bookingCount;
        private BigDecimal totalRevenue;
    }

    @Data
    class GroomerWorkloadRow {
        private Long groomerId;
        private String groomerNickname;
        private String employeeNo;
        private Long scheduledMinutes;
        private Long bookedMinutes;
        private Long orderCount;
    }

    @Data
    class StatusCountRow {
        private String status;
        private Long count;
    }

    @Data
    class AbnormalCheckupRow {
        private Long checkupId;
        private Long appointmentId;
        private String orderNo;
        private Long petId;
        private String petName;
        private String petSpecies;
        private String ownerNickname;
        private String ownerPhone;
        private String groomerNickname;
        private String skinStatus;
        private String earStatus;
        private String coatStatus;
        private String moodStatus;
        private Integer suitableForGrooming;
        private String findings;
        private String followUpStatus;
        private LocalDateTime createdAt;
    }
}
