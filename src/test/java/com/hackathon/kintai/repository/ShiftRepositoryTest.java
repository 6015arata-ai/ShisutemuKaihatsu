package com.hackathon.kintai.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackathon.kintai.model.Shift;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import jakarta.persistence.EntityManager;

@DataJpaTest
class ShiftRepositoryTest {

    @Autowired
    private ShiftRepository shiftRepository;
    @Autowired
    private EntityManager entityManager;

    private Shift saveShift(
            String userId,
            String targetMonth,
            String periodType,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String leaveType) {
        Shift shift = new Shift();
        shift.setUserId(userId);
        shift.setTargetMonth(targetMonth);
        shift.setPeriodType(periodType);
        shift.setStartTime(startTime);
        shift.setEndTime(endTime);
        shift.setLeaveType(leaveType);
        shift.setSubmittedAt(LocalDateTime.of(2026, 11, 1, 9, 0));
        return shiftRepository.saveAndFlush(shift);
    }

    @Test
    @DisplayName("R03: findByUserIdAndTargetMonth - 対象ユーザー・対象月の抽出とstartTime昇順・shiftId昇順ソート")
    void r03_findByUserIdAndTargetMonth() {
        Shift shift1 = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 5, 9, 0),
                LocalDateTime.of(2026, 11, 5, 18, 0),
                null);
        Shift shift2 = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 5, 9, 0),
                LocalDateTime.of(2026, 11, 5, 17, 0),
                null);
        Shift earlierStartShift = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 2, 10, 0),
                LocalDateTime.of(2026, 11, 2, 19, 0),
                null);

        // 除外対象（他ユーザー・別月）
        saveShift(
                "1002",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 1, 9, 0),
                LocalDateTime.of(2026, 11, 1, 18, 0),
                null);
        saveShift(
                "1001",
                "2026-12",
                "FIRST",
                LocalDateTime.of(2026, 12, 1, 9, 0),
                LocalDateTime.of(2026, 12, 1, 18, 0),
                null);

        List<Shift> result = shiftRepository.findByUserIdAndTargetMonth("1001", "2026-11");

        assertThat(result)
                .extracting(Shift::getShiftId)
                .containsExactly(
                        earlierStartShift.getShiftId(),
                        shift1.getShiftId(),
                        shift2.getShiftId());
    }

    @Test
    @DisplayName("R04: findByTargetMonth - 対象月の全ユーザー抽出とuserId昇順・startTime昇順・shiftId昇順ソート")
    void r04_findByTargetMonth() {
        Shift user2Shift = saveShift(
                "1002",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 1, 9, 0),
                LocalDateTime.of(2026, 11, 1, 18, 0),
                null);
        Shift user1LaterShift = saveShift(
                "1001",
                "2026-11",
                "SECOND",
                LocalDateTime.of(2026, 11, 20, 9, 0),
                LocalDateTime.of(2026, 11, 20, 18, 0),
                null);
        Shift user1EarlierShift = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 10, 9, 0),
                LocalDateTime.of(2026, 11, 10, 18, 0),
                null);

        // 除外対象（別月）
        saveShift(
                "1001",
                "2026-10",
                "FIRST",
                LocalDateTime.of(2026, 10, 10, 9, 0),
                LocalDateTime.of(2026, 10, 10, 18, 0),
                null);

        List<Shift> result = shiftRepository.findByTargetMonth("2026-11");

        assertThat(result)
                .extracting(Shift::getShiftId)
                .containsExactly(
                        user1EarlierShift.getShiftId(),
                        user1LaterShift.getShiftId(),
                        user2Shift.getShiftId());
    }

    @Test
    @DisplayName("R05: deleteByUserId - 指定ユーザーの希望シフト全削除と他ユーザー保護")
    void r05_deleteByUserId() {
        Shift targetNormalShift = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 4, 9, 0),
                LocalDateTime.of(2026, 11, 4, 18, 0),
                null);
        Shift targetLeaveShift = saveShift(
                "1001",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 5, 0, 0),
                null,
                "有給(申請)");
        Shift otherUserShift = saveShift(
                "1002",
                "2026-11",
                "FIRST",
                LocalDateTime.of(2026, 11, 4, 9, 0),
                LocalDateTime.of(2026, 11, 4, 18, 0),
                null);

        shiftRepository.deleteByUserId("1001");
        entityManager.flush();
        entityManager.clear();

        assertThat(shiftRepository.findById(targetNormalShift.getShiftId())).isEmpty();
        assertThat(shiftRepository.findById(targetLeaveShift.getShiftId())).isEmpty();
        assertThat(shiftRepository.findById(otherUserShift.getShiftId())).isPresent();
    }
}