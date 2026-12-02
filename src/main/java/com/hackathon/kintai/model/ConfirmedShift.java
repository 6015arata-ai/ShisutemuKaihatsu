package com.hackathon.kintai.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "t_confirmed_shift")
public class ConfirmedShift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "confirmed_shift_id", nullable = false)
    private Long confirmedShiftId;

    @Column(name = "user_id", length = 10, nullable = false)
    private String userId;

    @Column(name = "target_month", columnDefinition = "char(7)", nullable = false)
    private String targetMonth;

    @Column(name = "period_type", length = 10, nullable = false)
    private String periodType;

    @Column(name = "start_time")
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    @Column(name = "leave_type", length = 10)
    private String leaveType;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    public ConfirmedShift() {
    }

    public ConfirmedShift(
            Long confirmedShiftId,
            String userId,
            String targetMonth,
            String periodType,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String leaveType,
            LocalDateTime confirmedAt) {
        this.confirmedShiftId = confirmedShiftId;
        this.userId = userId;
        this.targetMonth = targetMonth;
        this.periodType = periodType;
        this.startTime = startTime;
        this.endTime = endTime;
        this.leaveType = leaveType;
        this.confirmedAt = confirmedAt;
    }

    public Long getConfirmedShiftId() {
        return confirmedShiftId;
    }

    public void setConfirmedShiftId(Long confirmedShiftId) {
        this.confirmedShiftId = confirmedShiftId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getTargetMonth() {
        return targetMonth;
    }

    public void setTargetMonth(String targetMonth) {
        this.targetMonth = targetMonth;
    }

    public String getPeriodType() {
        return periodType;
    }

    public void setPeriodType(String periodType) {
        this.periodType = periodType;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public String getLeaveType() {
        return leaveType;
    }

    public void setLeaveType(String leaveType) {
        this.leaveType = leaveType;
    }

    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(LocalDateTime confirmedAt) {
        this.confirmedAt = confirmedAt;
    }
}