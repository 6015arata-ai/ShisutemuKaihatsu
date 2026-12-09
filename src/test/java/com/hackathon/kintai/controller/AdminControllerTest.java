package com.hackathon.kintai.controller;

import com.hackathon.kintai.model.Attendance;
import com.hackathon.kintai.model.ConfirmedShift;
import com.hackathon.kintai.model.Shift;
import com.hackathon.kintai.model.User;
import com.hackathon.kintai.repository.AttendanceRepository;
import com.hackathon.kintai.repository.ConfirmedShiftRepository;
import com.hackathon.kintai.repository.ShiftRepository;
import com.hackathon.kintai.repository.UserRepository;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock
    private UserRepository userRepo;

    @Mock
    private AttendanceRepository attendanceRepo;

    @Mock
    private ShiftRepository shiftRepo;

    @Mock
    private ConfirmedShiftRepository confirmedShiftRepo;

    @Mock
    private HttpSession session;

    @InjectMocks
    private AdminController adminController;

    private void recordResult(TestReporter reporter, String msg) {
        reporter.publishEntry("result", msg);
    }

    @Test
    void utA01_管理者ダッシュボード表示_正常系でModel設定して画面表示(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findAll()).thenReturn(List.of(adminUser));
        when(attendanceRepo.findAllByOrderByStartTimeDesc()).thenReturn(List.of());
        when(shiftRepo.findAll()).thenReturn(List.of());
        when(confirmedShiftRepo.findAll()).thenReturn(List.of());

        String viewName = adminController.dashboard(session, response, model, null, null, null, null);

        assertEquals("admin_dash", viewName);
        assertNotNull(model.getAttribute("userList"));
        assertNotNull(model.getAttribute("histories"));

        recordResult(reporter, "[UT-A01] view=" + viewName + " (OK)");
    }
    @Test
    void utA02_管理者ダッシュボード表示_非管理者セッションはログイン画面へリダイレクト(TestReporter reporter) {
        User partnerUser = new User();
        partnerUser.setUserId("1001");
        partnerUser.setName("山田太郎");
        partnerUser.setRole("PARTNER");
        partnerUser.setDepartment("開発部");
        partnerUser.setIsActive(true);

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(partnerUser);

        String viewName = adminController.dashboard(session, response, model, null, null, null, null);

        assertEquals("redirect:/?error=already_logged_in", viewName);
        verify(attendanceRepo, never()).findAllByOrderByStartTimeDesc();

        recordResult(reporter, "[UT-A02] view=" + viewName + " (OK)");
    }@Test
    void utA03_勤務時間集計_正常系で休憩差し引き後の合計時間が算出される(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        User targetUser = new User();
        targetUser.setUserId("1001");
        targetUser.setName("山田太郎");
        targetUser.setRole("PARTNER");
        targetUser.setDepartment("開発部");
        targetUser.setIsActive(true);

        Attendance att = new Attendance();
        att.setId(1L);
        att.setUserId("1001");
        att.setStartTime(java.time.LocalDateTime.of(2026, 12, 1, 9, 0));
        att.setEndTime(java.time.LocalDateTime.of(2026, 12, 1, 18, 0)); // 9時間 = 540分
        att.setBreakMinutes(60); // 休憩60分 → 実働480分（8時間）

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findAll()).thenReturn(List.of(adminUser, targetUser));
        when(userRepo.findById("1001")).thenReturn(Optional.of(targetUser));
        when(attendanceRepo.findAllByUserIdAndStartTimeBetweenOrderByStartTimeDesc(
                eq("1001"), any(java.time.LocalDateTime.class), any(java.time.LocalDateTime.class)))
                .thenReturn(List.of(att));

        String viewName = adminController.workHours(session, response, model, "1001", "2026-12");

        assertEquals("work_hours", viewName);
        assertEquals(480L, model.getAttribute("totalWorkMinutes"));
        assertEquals("山田太郎", model.getAttribute("selectedUserName"));

        recordResult(reporter, "[UT-A03] view=" + viewName + " (OK)");
    }@Test
    void utA04_新規ユーザー登録_正常系で保存して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findAll()).thenReturn(List.of(adminUser));
        when(userRepo.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.register(
                session,
                response,
                "佐藤花子",
                "pass1234",
                "PARTNER",
                "開発部",
                "本社",
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        verify(userRepo, times(1)).save(any(User.class));

        recordResult(reporter, "[UT-A04] view=" + viewName + " (OK)");
    }
  @Test
    void utA05_勤怠編集_正常系で打刻情報を更新して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        Attendance existing = new Attendance();
        existing.setId(10L);
        existing.setUserId("1001");
        existing.setStartTime(java.time.LocalDateTime.of(2026, 12, 1, 9, 0));
        existing.setEndTime(java.time.LocalDateTime.of(2026, 12, 1, 18, 0));
        existing.setBreakMinutes(60);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(attendanceRepo.findById(10L)).thenReturn(Optional.of(existing));
        when(attendanceRepo.save(any(Attendance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.edit(
                session,
                response,
                10L,
                "2026-12-01T09:30",
                "2026-12-01T18:30",
                45,
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        assertEquals(java.time.LocalDateTime.of(2026, 12, 1, 9, 30), existing.getStartTime());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 1, 18, 30), existing.getEndTime());
        assertEquals(45, existing.getBreakMinutes());
        verify(attendanceRepo, times(1)).save(existing);

        recordResult(reporter, "[UT-A05] view=" + viewName + " (OK)");
    }@Test
    void utA06_新規打刻登録_正常系で勤怠を保存して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        User targetUser = new User();
        targetUser.setUserId("1001");
        targetUser.setName("山田太郎");
        targetUser.setRole("PARTNER");
        targetUser.setDepartment("開発部");
        targetUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findById("1001")).thenReturn(Optional.of(targetUser));
        when(attendanceRepo.save(any(Attendance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.createAttendance(
                session,
                response,
                "1001",
                "2026-12-01T09:00",
                "2026-12-01T18:00",
                60,
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        verify(attendanceRepo, times(1)).save(any(Attendance.class));
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A06] view=" + viewName + " (OK)");
    }
    @Test
    void utA07_有給申請承認_正常系でステータスを更新して有給タブへリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        Shift pendingShift = new Shift();
        pendingShift.setShiftId(100L);
        pendingShift.setUserId("1001");
        pendingShift.setTargetMonth("2026-12");
        pendingShift.setPeriodType("前半");
        pendingShift.setLeaveType("有給(申請)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(shiftRepo.findById(100L)).thenReturn(Optional.of(pendingShift));
        when(shiftRepo.save(any(Shift.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.approveLeave(
                100L,
                null,
                null,
                null,
                null,
                session,
                response,
                redirectAttributes
        );

        assertEquals("redirect:/admin#leave-pane", viewName);
        assertEquals("有給(承認)", pendingShift.getLeaveType());
        verify(shiftRepo, times(1)).save(pendingShift);

        recordResult(reporter, "[UT-A07] view=" + viewName + " (OK)");
    }
    @Test
    void utA08_有給申請却下_正常系でステータスを更新して有給タブへリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        Shift pendingShift = new Shift();
        pendingShift.setShiftId(101L);
        pendingShift.setUserId("1001");
        pendingShift.setTargetMonth("2026-12");
        pendingShift.setPeriodType("前半");
        pendingShift.setLeaveType("有給(申請)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(shiftRepo.findById(101L)).thenReturn(Optional.of(pendingShift));
        when(shiftRepo.save(any(Shift.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.rejectLeave(
                101L,
                null,
                null,
                null,
                null,
                session,
                response,
                redirectAttributes
        );

        assertEquals("redirect:/admin#leave-pane", viewName);
        assertEquals("有給(却下)", pendingShift.getLeaveType());
        verify(shiftRepo, times(1)).save(pendingShift);

        recordResult(reporter, "[UT-A08] view=" + viewName + " (OK)");
    }@Test
    void utA09_有給申請差し戻し_正常系で申請中へ戻して有給タブへリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        Shift approvedShift = new Shift();
        approvedShift.setShiftId(102L);
        approvedShift.setUserId("1001");
        approvedShift.setTargetMonth("2026-12");
        approvedShift.setPeriodType("前半");
        approvedShift.setLeaveType("有給(承認)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(shiftRepo.findById(102L)).thenReturn(Optional.of(approvedShift));
        when(shiftRepo.save(any(Shift.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.reopenLeave(
                102L,
                null,
                null,
                null,
                null,
                session,
                response,
                redirectAttributes
        );

        assertEquals("redirect:/admin#leave-pane", viewName);
        assertEquals("有給(申請)", approvedShift.getLeaveType());
        verify(shiftRepo, times(1)).save(approvedShift);

        recordResult(reporter, "[UT-A09] view=" + viewName + " (OK)");
    }@Test
    void utA10_氏名変更_正常系でユーザー名を更新して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        User targetUser = new User();
        targetUser.setUserId("1001");
        targetUser.setName("山田太郎");
        targetUser.setRole("PARTNER");
        targetUser.setDepartment("開発部");
        targetUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findById("1001")).thenReturn(Optional.of(targetUser));
        when(userRepo.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.updateName(
                session,
                response,
                "1001",
                "  山田次郎  ",
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        assertEquals("山田次郎", targetUser.getName());
        verify(userRepo, times(1)).save(targetUser);
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A10] view=" + viewName + " (OK)");
    }@Test
    void utA11_所属情報更新_正常系で部署と拠点を更新して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        User targetUser = new User();
        targetUser.setUserId("1001");
        targetUser.setName("山田太郎");
        targetUser.setRole("PARTNER");
        targetUser.setDepartment("開発部");
        targetUser.setWorkPlace("本社");
        targetUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findById("1001")).thenReturn(Optional.of(targetUser));
        when(userRepo.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.updateDepartment(
                session,
                response,
                "1001",
                "営業部",
                "福岡支店",
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        assertEquals("営業部", targetUser.getDepartment());
        assertEquals("福岡支店", targetUser.getWorkPlace());
        verify(userRepo, times(1)).save(targetUser);
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A11] view=" + viewName + " (OK)");
    }
 @Test
    void utA12_ユーザー削除_正常系で対象ユーザーを削除して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setPasswordHash("adminPass");
        adminUser.setIsActive(true);

        User targetUser = new User();
        targetUser.setUserId("1001");
        targetUser.setName("山田太郎");
        targetUser.setRole("PARTNER");
        targetUser.setDepartment("開発部");
        targetUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(userRepo.findById("1001")).thenReturn(Optional.of(targetUser));

        String viewName = adminController.deleteUser(
                session,
                response,
                "1001",
                "adminPass",
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        verify(userRepo, times(1)).delete(targetUser);
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A12] view=" + viewName + " (OK)");
    }
  @Test
    void utA13_確定シフト保存_正常系でシフトを保存して管理者画面へリダイレクト(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        java.util.Map<String, String> allParams = new java.util.LinkedHashMap<>();
        allParams.put("periodType", "前半");
        allParams.put("shift_in_1001_2026-12_1", "09:00");
        allParams.put("shift_out_1001_2026-12_1", "18:00");

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));
        when(shiftRepo.findAll()).thenReturn(java.util.List.of());
        when(confirmedShiftRepo.findByUserIdAndTargetMonth("1001", "2026-12"))
                .thenReturn(java.util.List.of());
        when(confirmedShiftRepo.save(any(ConfirmedShift.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = adminController.saveShifts(
                session,
                response,
                allParams,
                "2026-12",
                "1001",
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        verify(confirmedShiftRepo, times(1)).save(any(ConfirmedShift.class));
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A13] view=" + viewName + " (OK)");
    }
    @Test
    void utA14_未ログインまたは非管理者セッション_管理者エンドポイントへのアクセスを拒否してリダイレクト(TestReporter reporter) {
        User partnerUser = new User();
        partnerUser.setUserId("1001");
        partnerUser.setName("山田太郎");
        partnerUser.setRole("PARTNER");
        partnerUser.setDepartment("開発部");
        partnerUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        // ケース1: セッションにuserがない
        when(session.getAttribute("user")).thenReturn(null);
        String viewWhenLoggedOut = adminController.updateName(
                session,
                response,
                "1001",
                "新しい名前",
                null,
                null,
                null,
                null,
                redirectAttributes
        );
        assertEquals("redirect:/?error=already_logged_in", viewWhenLoggedOut);

        // ケース2: PARTNER権限のユーザー
        when(session.getAttribute("user")).thenReturn(partnerUser);
        String viewWhenPartner = adminController.updateName(
                session,
                response,
                "1001",
                "新しい名前",
                null,
                null,
                null,
                null,
                redirectAttributes
        );
        assertEquals("redirect:/?error=already_logged_in", viewWhenPartner);

        verify(userRepo, never()).save(any(User.class));

        recordResult(reporter, "[UT-A14] view=" + viewWhenPartner + " (OK)");
    }
    @Test
    void utA15_打刻編集_退勤が出勤より前の場合はエラーを設定して保存しない(TestReporter reporter) {
        User adminUser = new User();
        adminUser.setUserId("admin");
        adminUser.setName("管理者");
        adminUser.setRole("ADMIN");
        adminUser.setDepartment("管理部");
        adminUser.setIsActive(true);

        HttpServletResponse response = mock(HttpServletResponse.class);
        org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(adminUser);
        when(userRepo.findById("admin")).thenReturn(Optional.of(adminUser));

        String viewName = adminController.edit(
                session,
                response,
                1L,
                "2026-12-01T18:00",
                "2026-12-01T09:00",
                0,
                null,
                null,
                null,
                null,
                redirectAttributes
        );

        assertEquals("redirect:/admin", viewName);
        assertNotNull(redirectAttributes.getFlashAttributes().get("error"));
        verify(attendanceRepo, never()).save(any(Attendance.class));

        recordResult(reporter, "[UT-A15] view=" + viewName + " (OK)");
    }
}