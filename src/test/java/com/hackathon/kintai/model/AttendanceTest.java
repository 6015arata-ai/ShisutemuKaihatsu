package com.hackathon.kintai.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class AttendanceTest {

    @Test
    void utM01_正常_1時間以上かつ端数あり() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(LocalDateTime.of(2026, 12, 8, 9, 0));
        attendance.setEndTime(LocalDateTime.of(2026, 12, 8, 18, 30));
        attendance.setBreakMinutes(60);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("8時間30分", result);
    }

    @Test
    void utM02_正常_1時間未満() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(LocalDateTime.of(2026, 12, 8, 9, 0));
        attendance.setEndTime(LocalDateTime.of(2026, 12, 8, 9, 45));
        attendance.setBreakMinutes(0);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("45分", result);
    }

    @Test
    void utM03_境界値_実働ちょうど0分() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(LocalDateTime.of(2026, 12, 8, 9, 0));
        attendance.setEndTime(LocalDateTime.of(2026, 12, 8, 10, 0));
        attendance.setBreakMinutes(60);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("0分", result);
    }

    @Test
    void utM04_境界値_startTimeがnull() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(null);
        attendance.setEndTime(LocalDateTime.of(2026, 12, 8, 18, 0));
        attendance.setBreakMinutes(0);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("-", result);
    }

    @Test
    void utM05_境界値_endTimeがnull() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(LocalDateTime.of(2026, 12, 8, 9, 0));
        attendance.setEndTime(null);
        attendance.setBreakMinutes(0);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("-", result);
    }

    @Test
    void utM06_異常_時間不整合() {
        Attendance attendance = new Attendance();
        attendance.setStartTime(LocalDateTime.of(2026, 12, 8, 9, 0));
        attendance.setEndTime(LocalDateTime.of(2026, 12, 8, 10, 0));
        attendance.setBreakMinutes(90);

        String result = attendance.getWorkTime();
        System.out.println(result);
        assertEquals("エラー(時間不整合)", result);
    }
    @Test
    void utM07_休憩時間算出_優先度1_breakMinutes優先() {
        Attendance attendance = new Attendance();
        attendance.setBreakMinutes(45);
        attendance.setBreakStartTime(LocalDateTime.of(2026, 12, 8, 12, 0));
        attendance.setBreakEndTime(LocalDateTime.of(2026, 12, 8, 13, 0));

        int result = attendance.getCalculatedBreakMinutes();
        System.out.println("UT-M07: " + result);
        assertEquals(45, result);
    }

    @Test
    void utM08_休憩時間算出_優先度2_開始終了時刻から算出() {
        Attendance attendance = new Attendance();
        attendance.setBreakMinutes(null);
        attendance.setBreakStartTime(LocalDateTime.of(2026, 12, 8, 12, 0));
        attendance.setBreakEndTime(LocalDateTime.of(2026, 12, 8, 12, 45));

        int result = attendance.getCalculatedBreakMinutes();
        System.out.println("UT-M08: " + result);
        assertEquals(45, result);
    }

    @Test
    void utM09_休憩時間算出_優先度3_いずれも未設定() {
        Attendance attendance = new Attendance();
        attendance.setBreakMinutes(null);
        attendance.setBreakStartTime(null);
        attendance.setBreakEndTime(null);

        int result = attendance.getCalculatedBreakMinutes();
        System.out.println("UT-M09: " + result);
        assertEquals(0, result);
    }

    @Test
    void utM10_ライフサイクル補完_prePersistOrUpdate() {
        Attendance attendance = new Attendance();
        attendance.setWorkDate(null);
        attendance.setBreakMinutes(null);
        attendance.setStartTime(LocalDateTime.of(2026, 10, 26, 9, 0));

        attendance.prePersistOrUpdate();

        System.out.println("UT-M10 workDate: " + attendance.getWorkDate()
                + ", breakMinutes: " + attendance.getBreakMinutes()
                + ", updatedAt: " + attendance.getUpdatedAt());
        assertEquals(LocalDate.of(2026, 10, 26), attendance.getWorkDate());
        assertEquals(0, attendance.getBreakMinutes());
        assertNotNull(attendance.getUpdatedAt());
    }
}