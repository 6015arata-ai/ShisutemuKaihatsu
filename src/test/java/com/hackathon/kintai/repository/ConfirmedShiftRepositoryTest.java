package com.hackathon.kintai.repository;

import com.hackathon.kintai.model.ConfirmedShift;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class ConfirmedShiftRepositoryTest {

    @Autowired
    private ConfirmedShiftRepository confirmedShiftRepository;

    private void recordResult(TestReporter reporter, String msg) {
        reporter.publishEntry("result", msg);
    }

    private ConfirmedShift createConfirmedShift(
            String userId,
            String targetMonth,
            String periodType,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String leaveType
    ) {
        ConfirmedShift cs = new ConfirmedShift();
        cs.setUserId(userId);
        cs.setTargetMonth(targetMonth);
        cs.setPeriodType(periodType); // nullable = false のため必須
        cs.setStartTime(startTime);
        cs.setEndTime(endTime);
        cs.setLeaveType(leaveType);
        cs.setConfirmedAt(LocalDateTime.now());
        return cs;
    }

    @Test
    void utR06_確定シフト月別検索_対象ユーザーと対象月のみ取得(TestReporter reporter) {
        ConfirmedShift s1 = confirmedShiftRepository.save(
                createConfirmedShift("1001", "2026-11", "前半",
                        LocalDateTime.of(2026, 11, 1, 9, 0),
                        LocalDateTime.of(2026, 11, 1, 17, 0),
                        null)
        );
        ConfirmedShift s2 = confirmedShiftRepository.save(
                createConfirmedShift("1001", "2026-11", "後半",
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        LocalDateTime.of(2026, 11, 16, 18, 0),
                        null)
        );

        // 別月・別ユーザーのデータ（取得されないことの確認用）
        confirmedShiftRepository.save(
                createConfirmedShift("1001", "2026-12", "前半",
                        LocalDateTime.of(2026, 12, 1, 9, 0),
                        LocalDateTime.of(2026, 12, 1, 17, 0),
                        null)
        );
        confirmedShiftRepository.save(
                createConfirmedShift("1002", "2026-11", "前半",
                        LocalDateTime.of(2026, 11, 1, 9, 0),
                        LocalDateTime.of(2026, 11, 1, 17, 0),
                        null)
        );

        List<ConfirmedShift> result = confirmedShiftRepository.findByUserIdAndTargetMonth("1001", "2026-11");

        assertEquals(2, result.size());
        assertEquals(s1.getConfirmedShiftId(), result.get(0).getConfirmedShiftId());
        assertEquals(s2.getConfirmedShiftId(), result.get(1).getConfirmedShiftId());

        recordResult(reporter, "[UT-R06] OK");
    }

    @Test
    void utR07_ユーザー別確定シフト削除_対象ユーザーのみ削除(TestReporter reporter) {
        confirmedShiftRepository.save(
                createConfirmedShift("1001", "2026-11", "前半",
                        LocalDateTime.of(2026, 11, 1, 9, 0),
                        LocalDateTime.of(2026, 11, 1, 17, 0),
                        null)
        );
        confirmedShiftRepository.save(
                createConfirmedShift("1001", "2026-11", "後半",
                        LocalDateTime.of(2026, 11, 16, 10, 0),
                        LocalDateTime.of(2026, 11, 16, 18, 0),
                        null)
        );
        confirmedShiftRepository.save(
                createConfirmedShift("1002", "2026-11", "前半",
                        LocalDateTime.of(2026, 11, 1, 9, 0),
                        LocalDateTime.of(2026, 11, 1, 17, 0),
                        null)
        );

        // 現行の ConfirmedShiftRepository には deleteByUserId が無いため、
        // AdminController と同様にユーザー一致分を抽出して deleteAll する検証
        List<ConfirmedShift> user1001Shifts = confirmedShiftRepository.findAll().stream()
                .filter(cs -> "1001".equals(cs.getUserId()))
                .toList();
        confirmedShiftRepository.deleteAll(user1001Shifts);
        confirmedShiftRepository.flush();

        assertTrue(confirmedShiftRepository.findByUserIdAndTargetMonth("1001", "2026-11").isEmpty());
        assertEquals(1, confirmedShiftRepository.findByUserIdAndTargetMonth("1002", "2026-11").size());

        recordResult(reporter, "[UT-R07] OK");
    }
}