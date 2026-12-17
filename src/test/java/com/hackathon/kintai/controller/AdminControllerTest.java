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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    private User createAdminUser() {
        User admin = new User();
        admin.setUserId("admin");
        admin.setName("管理者");
        admin.setRole("ADMIN");
        admin.setDepartment("管理部");
        admin.setWorkPlace("本社");
        admin.setPasswordHash("adminPass");
        admin.setIsActive(true);
        return admin;
    }

    private User createPartnerUser(String userId, String name) {
        User u = new User();
        u.setUserId(userId);
        u.setName(name);
        u.setRole("PARTNER");
        u.setDepartment("開発部");
        u.setWorkPlace("本社");
        u.setPasswordHash("pass123");
        u.setIsActive(true);
        return u;
    }

    @Test
    void utA01_管理者権限チェック(TestReporter reporter) {
        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        // ① 未ログイン
        when(session.getAttribute("user")).thenReturn(null);
        assertEquals("redirect:/?error=already_logged_in",
                adminController.dashboard(session, response, model, null, null, null, null));

        // ② role="PARTNER"
        when(session.getAttribute("user")).thenReturn(createPartnerUser("1001", "山田太郎"));
        assertEquals("redirect:/?error=already_logged_in",
                adminController.dashboard(session, response, model, null, null, null, null));

        // ③ DB上で isActive=false
        User sessionAdmin = createAdminUser();
        User inactiveAdmin = createAdminUser();
        inactiveAdmin.setIsActive(false);
        when(session.getAttribute("user")).thenReturn(sessionAdmin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(inactiveAdmin));
        assertEquals("redirect:/?error=already_logged_in",
                adminController.dashboard(session, response, model, null, null, null, null));
        verify(session, times(1)).invalidate();

        // ④ role="ADMIN" かつ有効
        User activeAdmin = createAdminUser();
        when(userRepo.findById("admin")).thenReturn(Optional.of(activeAdmin));
        when(userRepo.findAll()).thenReturn(List.of(activeAdmin));
        when(attendanceRepo.findAllByOrderByStartTimeDesc()).thenReturn(List.of());
        when(shiftRepo.findAll()).thenReturn(List.of());
        when(confirmedShiftRepo.findAll()).thenReturn(List.of());

        assertEquals("admin_dash",
                adminController.dashboard(session, response, model, null, null, null, null));

        recordResult(reporter, "[UT-A01] OK");
    }

    @Test
    void utA02_ダッシュボード絞り込み検索条件(TestReporter reporter) {
        User admin = createAdminUser();
        User u1001 = createPartnerUser("1001", "山田太郎");
        User u1002 = createPartnerUser("1002", "佐藤花子");

        Attendance att = new Attendance();
        att.setId(1L);
        att.setUserId("1001");
        att.setStartTime(LocalDateTime.of(2026, 10, 10, 9, 0));

        Shift shift = new Shift();
        shift.setShiftId(10L);
        shift.setUserId("1001");
        shift.setTargetMonth("2026-11");
        shift.setStartTime(LocalDateTime.of(2026, 11, 2, 9, 0));
        shift.setEndTime(LocalDateTime.of(2026, 11, 2, 18, 0));

        Shift approvedLeave = new Shift();
        approvedLeave.setShiftId(11L);
        approvedLeave.setUserId("1001");
        approvedLeave.setTargetMonth("2026-11");
        approvedLeave.setLeaveType("有給(承認)");
        approvedLeave.setStartTime(LocalDateTime.of(2026, 11, 5, 0, 0));

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findAll()).thenReturn(List.of(admin, u1001, u1002));
        when(attendanceRepo.findAllByUserIdAndStartTimeBetweenOrderByStartTimeDesc(
                eq("1001"), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(att));
        when(shiftRepo.findAll()).thenReturn(List.of(shift, approvedLeave));
        when(confirmedShiftRepo.findAll()).thenReturn(List.of());

        String view = adminController.dashboard(session, response, model, "1001", "2026-10", null, null);

        assertEquals("admin_dash", view);
        assertEquals(List.of(att), model.getAttribute("histories"));
        assertNotNull(model.getAttribute("savedShifts"));
        assertNotNull(model.getAttribute("savedConfirmedShifts"));
        assertNotNull(model.getAttribute("approvedPaidLeaveMap"));
        assertNotNull(model.getAttribute("remainingLeaveMap"));

        recordResult(reporter, "[UT-A02] OK");
    }

    @Test
    void utA03_有給申請一覧フィルタ確認(TestReporter reporter) {
        User admin = createAdminUser();
        User u1001 = createPartnerUser("1001", "山田太郎");

        Shift leave1001 = new Shift();
        leave1001.setShiftId(20L);
        leave1001.setUserId("1001");
        leave1001.setTargetMonth("2026-11");
        leave1001.setLeaveType("有給(申請)");

        Shift normalShift = new Shift();
        normalShift.setShiftId(21L);
        normalShift.setUserId("1001");
        normalShift.setTargetMonth("2026-11");
        normalShift.setLeaveType("休み");

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findAll()).thenReturn(List.of(admin, u1001));
        when(attendanceRepo.findAllByOrderByStartTimeDesc()).thenReturn(List.of());
        when(shiftRepo.findAll()).thenReturn(List.of(leave1001, normalShift));
        when(confirmedShiftRepo.findAll()).thenReturn(List.of());

        String view = adminController.dashboard(session, response, model, null, null, null, null);

        assertEquals("admin_dash", view);
        @SuppressWarnings("unchecked")
        List<Shift> paidLeaves = (List<Shift>) model.getAttribute("paidLeaveRequests");
        assertNotNull(paidLeaves);
        assertEquals(1, paidLeaves.size());
        assertEquals(20L, paidLeaves.get(0).getShiftId());

        recordResult(reporter, "[UT-A03] OK");
    }

    @Test
    void utA04_新規ユーザー登録と連番ID採番(TestReporter reporter) {
        User admin = createAdminUser();
        User existing1009 = createPartnerUser("1009", "既存社員");

        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findAll()).thenReturn(List.of(admin, existing1009));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        String view = adminController.register(
                session, response, "佐藤花子", "pass1", "PARTNER", "開発部", "本社",
                null, null, null, null, redirectAttributes
        );

        assertEquals("redirect:/admin", view);
        verify(userRepo).save(argThat(u ->
                "1010".equals(u.getUserId())
                        && "佐藤花子".equals(u.getName())
                        && "pass1".equals(u.getPasswordHash())
                        && "PARTNER".equals(u.getRole())
                        && Boolean.TRUE.equals(u.getIsActive())
        ));

        recordResult(reporter, "[UT-A04] OK");
    }

    @Test
    void utA05_新規ユーザー登録_必須未入力時の挙動確認(TestReporter reporter) {
        User admin = createAdminUser();
        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findAll()).thenReturn(List.of(admin));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // 現在の実装では必須空チェック分岐がないためリダイレクトされることを確認
        String view = adminController.register(
                session, response, "", "pass1", "PARTNER", "開発部", "本社",
                null, null, null, null, redirectAttributes
        );

        assertEquals("redirect:/admin", view);

        recordResult(reporter, "[UT-A05] OK");
    }

    @Test
    void utA06_従業員氏名と所属部署拠点の更新(TestReporter reporter) {
        User admin = createAdminUser();
        User target = createPartnerUser("1001", "旧氏名");
        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findById("1001")).thenReturn(Optional.of(target));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals("redirect:/admin", adminController.updateName(
                session, response, "1001", "新氏名", null, null, null, null, redirectAttributes));
        assertEquals("新氏名", target.getName());

        assertEquals("redirect:/admin", adminController.updateDepartment(
                session, response, "1001", "", "東京", null, null, null, null, redirectAttributes));
        assertEquals("未設定", target.getDepartment());
        assertEquals("東京", target.getWorkPlace());

        recordResult(reporter, "[UT-A06] OK");
    }

    @Test
    void utA07_管理者パスワード再設定(TestReporter reporter) {
        User admin = createAdminUser();
        User target = createPartnerUser("1001", "山田太郎");
        target.setPasswordHash("oldPass1");

        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findById("1001")).thenReturn(Optional.of(target));
        when(userRepo.findById("9999")).thenReturn(Optional.empty());
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // ① ID不在
        assertEquals("redirect:/admin/reset-password?error=user_not_found",
                adminController.resetPassword("9999", "山田太郎", "newPass1", "newPass1",
                        session, response, redirectAttributes));
        // ② 氏名不一致
        assertEquals("redirect:/admin/reset-password?error=name_mismatch",
                adminController.resetPassword("1001", "別名", "newPass1", "newPass1",
                        session, response, redirectAttributes));
        // ③ 記号含む
        assertEquals("redirect:/admin/reset-password?error=invalid_characters",
                adminController.resetPassword("1001", "山田太郎", "Abc@1", "Abc@1",
                        session, response, redirectAttributes));
        // ④ 確認不一致
        assertEquals("redirect:/admin/reset-password?error=password_mismatch",
                adminController.resetPassword("1001", "山田太郎", "newPass1", "diffPass1",
                        session, response, redirectAttributes));
        // ⑤ 旧PWと同一
        assertEquals("redirect:/admin/reset-password?error=same_as_old",
                adminController.resetPassword("1001", "山田太郎", "oldPass1", "oldPass1",
                        session, response, redirectAttributes));
        // ⑥ 正常更新
        assertEquals("redirect:/admin/reset-password",
                adminController.resetPassword("1001", "山田太郎", "newPass1", "newPass1",
                        session, response, redirectAttributes));
        assertEquals("newPass1", target.getPasswordHash());
        assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-A07] OK");
    }

   

    @Test
    void utA09_新規打刻代理登録(TestReporter reporter) {
        User admin = createAdminUser();
        User target = createPartnerUser("1001", "山田太郎");
        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findById("1001")).thenReturn(Optional.of(target));
        when(attendanceRepo.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));

        // 未来日時エラー
        assertEquals("redirect:/admin", adminController.createAttendance(
                session, response, "1001", "2099-12-01T09:00", "2099-12-01T18:00", 60,
                null, null, null, null, redirectAttributes));
        verify(attendanceRepo, never()).save(any(Attendance.class));

        // 正常登録
        assertEquals("redirect:/admin", adminController.createAttendance(
                session, response, "1001", "2026-12-01T09:00", "2026-12-01T18:00", 60,
                null, null, null, null, redirectAttributes));
        verify(attendanceRepo, times(1)).save(any(Attendance.class));

        recordResult(reporter, "[UT-A09] OK");
    }

    @Test
    void utA10_打刻一括削除(TestReporter reporter) {
        User admin = createAdminUser();
        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));

        // 未選択（null）
        assertEquals("redirect:/admin", adminController.deleteAttendances(
                session, response, null, null, null, null, null, redirectAttributes));
        assertNotNull(redirectAttributes.getFlashAttributes().get("error"));
        verify(attendanceRepo, never()).deleteAllById(any());

        // 複数ID指定
        List<Long> ids = List.of(1L, 2L, 3L);
        assertEquals("redirect:/admin", adminController.deleteAttendances(
                session, response, ids, null, null, null, null, redirectAttributes));
        verify(attendanceRepo, times(1)).deleteAllById(ids);

        recordResult(reporter, "[UT-A10] OK");
    }

    @Test
    void utA11_従業員削除_PW照合と関連データ削除(TestReporter reporter) {
        User admin = createAdminUser();
        User target = createPartnerUser("1001", "山田太郎");
        Attendance att = new Attendance();
        att.setUserId("1001");

        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));

        // ① 管理者PW誤り
        assertEquals("redirect:/admin", adminController.deleteUser(
                session, response, "1001", "wrongPass", null, null, null, null, redirectAttributes));
        verify(userRepo, never()).delete(any());

        // ② 管理者PW一致
        when(userRepo.findById("1001")).thenReturn(Optional.of(target));
        when(attendanceRepo.findAllByUserIdOrderByStartTimeDesc("1001")).thenReturn(List.of(att));
        when(confirmedShiftRepo.findAll()).thenReturn(List.of());

        assertEquals("redirect:/admin", adminController.deleteUser(
                session, response, "1001", "adminPass", null, null, null, null, redirectAttributes));
        verify(attendanceRepo, times(1)).deleteAll(List.of(att));
        verify(shiftRepo, times(1)).deleteByUserId("1001");
        verify(userRepo, times(1)).delete(target);

        recordResult(reporter, "[UT-A11] OK");
    }

    @Test
    void utA12_確定シフト保存(TestReporter reporter) {
        User admin = createAdminUser();
        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        Map<String, String> params = new LinkedHashMap<>();
        params.put("periodType", "前半");
        params.put("shift_in_1001_2026-12_1", "09:00");
        params.put("shift_out_1001_2026-12_1", "18:00");
        params.put("shift_in_1001_2026-12_2", "休み");
        params.put("shift_out_1001_2026-12_2", "休み");

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(shiftRepo.findAll()).thenReturn(List.of());
        when(confirmedShiftRepo.findByUserIdAndTargetMonth("1001", "2026-12")).thenReturn(List.of());
        when(confirmedShiftRepo.save(any(ConfirmedShift.class))).thenAnswer(inv -> inv.getArgument(0));

        String view = adminController.saveShifts(
                session, response, params, "2026-12", "1001", null, null, redirectAttributes);

        assertEquals("redirect:/admin", view);
        verify(confirmedShiftRepo, times(2)).save(any(ConfirmedShift.class));

        recordResult(reporter, "[UT-A12] OK");
    }

    @Test
    void utA13_有給承認(TestReporter reporter) {
        User admin = createAdminUser();
        Shift pending = new Shift();
        pending.setShiftId(100L);
        pending.setUserId("1001");
        pending.setTargetMonth("2026-12");
        pending.setLeaveType("有給(申請)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(shiftRepo.findById(100L)).thenReturn(Optional.of(pending));
        when(shiftRepo.save(any(Shift.class))).thenAnswer(inv -> inv.getArgument(0));

        String view = adminController.approveLeave(
                100L, null, null, null, null, session, response, redirectAttributes);

        assertEquals("redirect:/admin#leave-pane", view);
        assertEquals("有給(承認)", pending.getLeaveType());
        verify(shiftRepo, times(1)).save(pending);

        recordResult(reporter, "[UT-A13] OK");
    }

    @Test
    void utA14_有給却下と差戻し状態遷移(TestReporter reporter) {
        User admin = createAdminUser();
        Shift s1 = new Shift();
        s1.setShiftId(201L);
        s1.setLeaveType("有給(申請)");

        Shift s2 = new Shift();
        s2.setShiftId(202L);
        s2.setLeaveType("有給(承認)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(shiftRepo.findById(201L)).thenReturn(Optional.of(s1));
        when(shiftRepo.findById(202L)).thenReturn(Optional.of(s2));
        when(shiftRepo.save(any(Shift.class))).thenAnswer(inv -> inv.getArgument(0));

        // 申請中 → 却下
        assertEquals("redirect:/admin#leave-pane", adminController.rejectLeave(
                201L, null, null, null, null, session, response, redirectAttributes));
        assertEquals("有給(却下)", s1.getLeaveType());

        // 承認済 → 差戻し（申請中へ）
        assertEquals("redirect:/admin#leave-pane", adminController.reopenLeave(
                202L, null, null, null, null, session, response, redirectAttributes));
        assertEquals("有給(申請)", s2.getLeaveType());

        recordResult(reporter, "[UT-A14] OK");
    }

    @Test
    void utA15_管理者用_月間勤務時間集計(TestReporter reporter) {
        User admin = createAdminUser();
        User target = createPartnerUser("1001", "山田太郎");

        Attendance done1 = new Attendance();
        done1.setUserId("1001");
        done1.setStartTime(LocalDateTime.of(2026, 12, 1, 9, 0));
        done1.setEndTime(LocalDateTime.of(2026, 12, 1, 18, 0));
        done1.setBreakMinutes(60); // 480分

        Attendance notClockedOut = new Attendance();
        notClockedOut.setUserId("1001");
        notClockedOut.setStartTime(LocalDateTime.of(2026, 12, 2, 9, 0));
        notClockedOut.setEndTime(null); // 集計除外

        Model model = new ConcurrentModel();
        HttpServletResponse response = mock(HttpServletResponse.class);

        when(session.getAttribute("user")).thenReturn(admin);
        when(userRepo.findById("admin")).thenReturn(Optional.of(admin));
        when(userRepo.findAll()).thenReturn(List.of(admin, target));
        when(userRepo.findById("1001")).thenReturn(Optional.of(target));
        when(attendanceRepo.findAllByUserIdAndStartTimeBetweenOrderByStartTimeDesc(
                eq("1001"), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(done1, notClockedOut));

        String view = adminController.workHours(session, response, model, "1001", "2026-12");

        assertEquals("work_hours", view);
        assertEquals(480L, model.getAttribute("totalWorkMinutes"));

        recordResult(reporter, "[UT-A15] OK");
    }
}