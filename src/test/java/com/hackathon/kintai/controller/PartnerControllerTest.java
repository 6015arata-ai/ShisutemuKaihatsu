package com.hackathon.kintai.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@ExtendWith(MockitoExtension.class)
class PartnerControllerTest {

    private static final List<String> TEST_RESULTS = new ArrayList<>();

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ShiftRepository shiftRepository;

    @Mock
    private ConfirmedShiftRepository confirmedShiftRepository;

    @InjectMocks
    private PartnerController controller;

    private HttpSession session;

    @BeforeEach
    void setUp() {
        session = mock(HttpSession.class);
    }

    @AfterAll
    static void printSummary() {
        System.out.println("\n========== PartnerController テスト結果 ==========");
        for (String line : TEST_RESULTS) {
            System.out.println(line);
        }
        System.out.println("==================================================\n");
    }

    private void recordResult(TestReporter reporter, String message) {
        TEST_RESULTS.add(message);
        reporter.publishEntry("result", message);
        System.out.println(message);
    }

    private boolean invokeIsInvalidSession(HttpSession targetSession) {
        Boolean result = ReflectionTestUtils.invokeMethod(
                controller,
                "isInvalidSession",
                targetSession
        );
        return Boolean.TRUE.equals(result);
    }

    @Test
    void utP01_1_sessionがnullの場合はtrue(TestReporter reporter) {
        boolean actual = invokeIsInvalidSession(null);
        assertEquals(true, actual);
        recordResult(reporter, "[UT-P01-1] session=null -> isInvalidSession=" + actual + " (OK)");
    }

    @Test
    void utP01_2_userがnullの場合はtrue(TestReporter reporter) {
        when(session.getAttribute("user")).thenReturn(null);

        boolean actual = invokeIsInvalidSession(session);

        assertEquals(true, actual);
        verify(session, never()).invalidate();
        recordResult(reporter, "[UT-P01-2] user=null -> isInvalidSession=" + actual + " (OK)");
    }

    @Test
    void utP01_3_DB上でisActiveがfalseの場合はtrue(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setIsActive(false);

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        boolean actual = invokeIsInvalidSession(session);

        assertEquals(true, actual);
        verify(session).invalidate();
        recordResult(reporter, "[UT-P01-3] isActive=false -> isInvalidSession=" + actual + " (OK)");
    }

    @Test
    void utP01_4_有効なuserの場合はfalse(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setIsActive(true);

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        boolean actual = invokeIsInvalidSession(session);

        assertEquals(false, actual);
        verify(session, never()).invalidate();
        recordResult(reporter, "[UT-P01-4] 有効user -> isInvalidSession=" + actual + " (OK)");
    }

    @Test
    void utP02_ホーム画面表示_出勤中_本日有給_来月シフト未提出のmodel設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(2));
        activeAttendance.setEndTime(null);

        Shift approvedPaidLeaveToday = new Shift();
        approvedPaidLeaveToday.setUserId("1001");
        approvedPaidLeaveToday.setTargetMonth(LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")));
        approvedPaidLeaveToday.setStartTime(LocalDate.now().atStartOfDay());
        approvedPaidLeaveToday.setLeaveType("有給(承認)");

        HttpServletResponse response = mock(HttpServletResponse.class);
        Model model = new ConcurrentModel();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(attendanceRepository.findAllByUserIdOrderByStartTimeDesc("1001"))
                .thenReturn(List.of(activeAttendance));
        when(shiftRepository.findByUserIdAndTargetMonth(eq("1001"), anyString()))
                .thenReturn(List.of(approvedPaidLeaveToday));
        when(shiftRepository.findAll()).thenReturn(List.of(approvedPaidLeaveToday));
        when(userRepository.findAll()).thenReturn(List.of(dbUser));
        when(confirmedShiftRepository.findByUserIdAndTargetMonth(eq("1001"), anyString()))
                .thenReturn(List.of());

        String viewName = controller.dashboard(session, response, model, null, null);

        assertEquals("partner_dash", viewName);
        assertEquals("WORK", model.getAttribute("status"));
        assertEquals(Boolean.TRUE, model.getAttribute("todayPaidLeave"));
        assertEquals(Boolean.TRUE, model.getAttribute("showShiftAlert"));

        recordResult(reporter, "[UT-P02] view=" + viewName
                + ", status=" + model.getAttribute("status")
                + ", todayPaidLeave=" + model.getAttribute("todayPaidLeave")
                + ", showShiftAlert=" + model.getAttribute("showShiftAlert")
                + " (OK)");
    }

    @Test
    void utP03_出勤打刻_勤務場所空白はエラーメッセージ設定してリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.clockAttendance("0", "  ", null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("出勤時は勤務場所の入力が必須です。", redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(attendanceRepository, never()).save(any());

        recordResult(reporter, "[UT-P03] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }
     @Test
    void utP04_1_出勤打刻_勤務場所100文字は正常保存(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        String place100 = "あ".repeat(100);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(null);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.clockAttendance("0", place100, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(attendanceRepository, times(1)).save(any(Attendance.class));

        recordResult(reporter, "[UT-P04-1] len=" + place100.length()
                + ", view=" + viewName + " (OK)");
    }

    @Test
    void utP04_2_出勤打刻_勤務場所101文字はエラーメッセージ設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        String place101 = "あ".repeat(101);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.clockAttendance("0", place101, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("勤務場所は100文字以内で入力してください。",
                redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(attendanceRepository, never()).save(any());

        recordResult(reporter, "[UT-P04-2] len=" + place101.length()
                + ", view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }
                @Test
    void utP05_出勤打刻_未退勤レコードありは二重出勤防止でエラー(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(1));
        activeAttendance.setEndTime(null);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);

        String viewName = controller.clockAttendance("0", "本社", null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("すでに出勤しています。", redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(attendanceRepository, never()).save(any());

        recordResult(reporter, "[UT-P05] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }

    @Test
    void utP06_出勤打刻_正常出勤は保存して休憩キー削除とsuccess設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(null);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.clockAttendance("0", "本社", null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(attendanceRepository, times(1)).save(any(Attendance.class));
        verify(session, org.mockito.Mockito.atLeastOnce()).removeAttribute(anyString());
        org.junit.jupiter.api.Assertions.assertNotNull(
                redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-P06] view=" + viewName
                + ", flash.success=" + redirectAttributes.getFlashAttributes().get("success")
                + " (OK)");
    }
    @Test
    void utP07_退勤打刻_出勤記録なしはエラーメッセージ設定してリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(null);

        String viewName = controller.clockAttendance("1", null, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("出勤打刻がされていません。", redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(attendanceRepository, never()).save(any());

        recordResult(reporter, "[UT-P07] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }

   @Test
    void utP08_退勤打刻_休憩中なら40分精算して退勤保存とセッションキー削除(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(4));
        activeAttendance.setEndTime(null);
        activeAttendance.setBreakMinutes(0);

        LocalDateTime breakStart = LocalDateTime.now().minusMinutes(40);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(breakStart);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.clockAttendance("1", null, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(attendanceRepository, times(1)).save(any(Attendance.class));
        verify(session, org.mockito.Mockito.atLeastOnce()).removeAttribute(anyString());
        org.junit.jupiter.api.Assertions.assertTrue(
                activeAttendance.getBreakMinutes() >= 39 && activeAttendance.getBreakMinutes() <= 41);
        org.junit.jupiter.api.Assertions.assertNotNull(activeAttendance.getBreakEndTime());
        org.junit.jupiter.api.Assertions.assertNotNull(activeAttendance.getEndTime());

        recordResult(reporter, "[UT-P08] view=" + viewName
                + ", breakMinutes=" + activeAttendance.getBreakMinutes() + " (OK)");
    }
    @Test
    void utP09_退勤打刻_確定シフト終了超過で残業モーダル用flash属性を設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime shiftEnd = now.minusMinutes(25);
        LocalDateTime shiftStart = shiftEnd.minusHours(8);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(shiftStart);
        activeAttendance.setEndTime(null);
        activeAttendance.setBreakMinutes(60);

        ConfirmedShift shift = new ConfirmedShift();
        shift.setUserId("1001");
        shift.setStartTime(shiftStart);
        shift.setEndTime(shiftEnd);
        shift.setLeaveType("出勤");

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(null);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String targetMonth = now.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        when(confirmedShiftRepository.findByUserIdAndTargetMonth("1001", targetMonth))
                .thenReturn(List.of(shift));

        String viewName = controller.clockAttendance("1", null, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals(Boolean.TRUE, redirectAttributes.getFlashAttributes().get("openOvertimeModal"));
        assertEquals(25L, redirectAttributes.getFlashAttributes().get("overtimeMinutes"));
     assertEquals(shiftEnd.format(DateTimeFormatter.ofPattern("HH:mm")),
                redirectAttributes.getFlashAttributes().get("scheduledEnd"));

        recordResult(reporter, "[UT-P09] view=" + viewName
                + ", openOvertimeModal=" + redirectAttributes.getFlashAttributes().get("openOvertimeModal")
                + ", overtimeMinutes=" + redirectAttributes.getFlashAttributes().get("overtimeMinutes")
                + ", scheduledEnd=" + redirectAttributes.getFlashAttributes().get("scheduledEnd")
                + " (OK)");
    }
    @Test
    void utP10_退勤打刻_確定シフトなしまたは定時内は残業モーダルを設定しない(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(3));
        activeAttendance.setEndTime(null);
        activeAttendance.setBreakMinutes(0);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(null);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String targetMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        when(confirmedShiftRepository.findByUserIdAndTargetMonth("1001", targetMonth))
                .thenReturn(List.of());

        String viewName = controller.clockAttendance("1", null, null, session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        org.junit.jupiter.api.Assertions.assertNull(
                redirectAttributes.getFlashAttributes().get("openOvertimeModal"));

        recordResult(reporter, "[UT-P10] view=" + viewName
                + ", openOvertimeModal=" + redirectAttributes.getFlashAttributes().get("openOvertimeModal")
                + " (OK)");
    }
    @Test
    void utP11_1_休憩開始_出勤中データなしはerrorMsgでリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(null);

        String viewName = controller.breakStart(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("出勤中のデータが見つかりません。", redirectAttributes.getFlashAttributes().get("errorMsg"));

        recordResult(reporter, "[UT-P11-1] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }

    @Test
    void utP11_2_休憩開始_既に休憩中ならセッション上書きせずリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(2));
        activeAttendance.setEndTime(null);

        LocalDateTime existingBreakStart = LocalDateTime.now().minusMinutes(10);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(existingBreakStart);

        String viewName = controller.breakStart(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(session, never()).setAttribute(org.mockito.ArgumentMatchers.eq("activeBreakStart_1001"), any());

        recordResult(reporter, "[UT-P11-2] view=" + viewName + " (OK)");
    }

    @Test
    void utP11_3_休憩開始_出勤中かつ未休憩はセッション保存とsuccess設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(2));
        activeAttendance.setEndTime(null);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(null);

        String viewName = controller.breakStart(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(session).setAttribute(org.mockito.ArgumentMatchers.eq("activeBreakStart_1001"), any(LocalDateTime.class));
        assertEquals("休憩を開始しました。", redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-P11-3] view=" + viewName
                + ", flash.success=" + redirectAttributes.getFlashAttributes().get("success")
                + " (OK)");
    }
    @Test
    void utP12_1_休憩終了_出勤中データなしはerrorMsgでリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(null);

        String viewName = controller.breakEnd(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("出勤中のデータが見つかりません。", redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(attendanceRepository, never()).save(any(Attendance.class));

        recordResult(reporter, "[UT-P12-1] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }

    @Test
    void utP12_2_休憩終了_休憩開始なしなら保存せずリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(2));
        activeAttendance.setEndTime(null);
        activeAttendance.setBreakMinutes(0);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(null);

        String viewName = controller.breakEnd(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(attendanceRepository, never()).save(any(Attendance.class));
        verify(session, never()).removeAttribute("activeBreakStart_1001");

        recordResult(reporter, "[UT-P12-2] view=" + viewName + " (OK)");
    }

    @Test
    void utP12_3_休憩終了_休憩中なら分数を加算して保存とセッション削除(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(1L);
        activeAttendance.setUserId("1001");
        activeAttendance.setStartTime(LocalDateTime.now().minusHours(3));
        activeAttendance.setEndTime(null);
        activeAttendance.setBreakMinutes(15);

        LocalDateTime breakStart = LocalDateTime.now().minusMinutes(30);
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(attendanceRepository.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc("1001"))
                .thenReturn(activeAttendance);
        when(session.getAttribute("activeBreakStart_1001")).thenReturn(breakStart);
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.breakEnd(session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(attendanceRepository, times(1)).save(any(Attendance.class));
        verify(session).removeAttribute("activeBreakStart_1001");
        org.junit.jupiter.api.Assertions.assertTrue(
                activeAttendance.getBreakMinutes() >= 44 && activeAttendance.getBreakMinutes() <= 46);
        org.junit.jupiter.api.Assertions.assertNotNull(activeAttendance.getBreakEndTime());
        org.junit.jupiter.api.Assertions.assertNotNull(redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-P12-3] view=" + viewName
                + ", breakMinutes=" + activeAttendance.getBreakMinutes()
                + ", flash.success=" + redirectAttributes.getFlashAttributes().get("success")
                + " (OK)");
    }
    @Test
    void utP13_1_連絡先更新_正常値で保存とセッション更新とsuccess設定(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.updateProfile("090-1234-5678", "taro@example.com", session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("090-1234-5678", dbUser.getTelephoneNum());
        assertEquals("taro@example.com", dbUser.getMailAddress());
        verify(userRepository, times(1)).save(dbUser);
        verify(session).setAttribute("user", dbUser);
        assertEquals("連絡先（電話番号・メールアドレス）を更新しました。", redirectAttributes.getFlashAttributes().get("success"));

        recordResult(reporter, "[UT-P13-1] view=" + viewName
                + ", flash.success=" + redirectAttributes.getFlashAttributes().get("success")
                + " (OK)");
    }

    @Test
    void utP13_2_連絡先更新_電話番号16文字以上で保存せずerrorMsg(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.updateProfile("090-1234-5678-99", "taro@example.com", session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        assertEquals("電話番号は15文字以内で入力してください。", redirectAttributes.getFlashAttributes().get("errorMsg"));
        verify(userRepository, never()).save(any(User.class));

        recordResult(reporter, "[UT-P13-2] view=" + viewName
                + ", flash.errorMsg=" + redirectAttributes.getFlashAttributes().get("errorMsg")
                + " (OK)");
    }
   @Test
    void utP14_1_パスワード変更_正常入力で保存とリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.resetPassword("NewPass123!", "NewPass123!", session, redirectAttributes);

        assertEquals("redirect:/partner", viewName);
        verify(userRepository, times(1)).save(any(User.class));

        recordResult(reporter, "[UT-P14-1] view=" + viewName + " (OK)");
    }

    @Test
    void utP14_2_パスワード変更_確認用不一致はpassword_mismatchへリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.resetPassword("NewPass123!", "Different123!", session, redirectAttributes);

        assertEquals("redirect:/partner?error=password_mismatch", viewName);
        verify(userRepository, never()).save(any(User.class));

        recordResult(reporter, "[UT-P14-2] view=" + viewName + " (OK)");
    }

    @Test
    void utP14_3_パスワード変更_使用不可文字はinvalid_charactersへリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.resetPassword("パスワード123", "パスワード123", session, redirectAttributes);

        assertEquals("redirect:/partner?error=invalid_characters", viewName);
        verify(userRepository, never()).save(any(User.class));

        recordResult(reporter, "[UT-P14-3] view=" + viewName + " (OK)");
    }
    @Test
    void utP15_確定シフト照会_対象月のシフトをModelに設定して画面表示(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        org.springframework.ui.Model model = new org.springframework.ui.ConcurrentModel();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.showConfirmedShift(null, session, model);

        assertNotNull(viewName);
        assertFalse(viewName.startsWith("redirect:"));
        assertEquals(sessionUser, model.getAttribute("user"));

        recordResult(reporter, "[UT-P15] view=" + viewName + " (OK)");
    }
    @Test
    void utP16_シフト申請画面表示_正常にビューを返す(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        org.springframework.ui.Model model = new org.springframework.ui.ConcurrentModel();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        // ※ メソッド名や引数が異なる場合は @GetMapping("/shift/request") の直下の行に合わせて調整してください
        String viewName = controller.showShiftRequest(null, session, model);

        assertNotNull(viewName);
        assertFalse(viewName.startsWith("redirect:"));

        recordResult(reporter, "[UT-P16] view=" + viewName + " (OK)");
    }
   @Test
    void utP17_シフト申請送信_正常系でリダイレクトまたは画面表示(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        java.util.Map<String, String> allParams = new java.util.HashMap<>();
        String targetMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String monthParam = targetMonth;
        String periodType = "FULL";
        String startTimeParam = "09:00";
        String endTimeParam = "18:00";
        String leaveTypeParam = "出勤";

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.submitShiftRequest(
                allParams,
                targetMonth,
                monthParam,
                periodType,
                startTimeParam,
                endTimeParam,
                leaveTypeParam,
                session,
                redirectAttributes
        );

        assertNotNull(viewName);

        recordResult(reporter, "[UT-P17] view=" + viewName + " (OK)");
    }
    @Test
    void utP18_残業申請送信_正常系でリダイレクトまたは画面表示(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        User dbUser = new User();
        dbUser.setUserId("1001");
        dbUser.setName("山田太郎");
        dbUser.setDepartment("開発部");
        dbUser.setIsActive(true);

        Long attendanceId = 1L;
        String reason = "確定シフト終了後の業務対応のため";
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(dbUser));

        String viewName = controller.submitOvertimeRequest(attendanceId, reason, session, redirectAttributes);

        assertNotNull(viewName);

        recordResult(reporter, "[UT-P18] view=" + viewName + " (OK)");
    }
    @Test
    void utP19_1_有給申請_未来日かつ残日数ありで保存してリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        LocalDate futureDate = LocalDate.now().plusDays(7);
        String expectedMonth = futureDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(sessionUser));
        when(shiftRepository.findAll()).thenReturn(List.of());
        when(shiftRepository.save(any(Shift.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String viewName = controller.applyPaidLeave(futureDate.toString(), session, redirectAttributes);

        assertEquals("redirect:/partner/shift/request?month=" + expectedMonth, viewName);
        verify(shiftRepository, times(1)).save(any(Shift.class));

        recordResult(reporter, "[UT-P19-1] view=" + viewName + " (OK)");
    }

    @Test
    void utP19_2_有給申請_過去日は保存せずリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        LocalDate pastDate = LocalDate.now().minusDays(1);
        String expectedMonth = pastDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(sessionUser));

        String viewName = controller.applyPaidLeave(pastDate.toString(), session, redirectAttributes);

        assertEquals("redirect:/partner/shift/request?month=" + expectedMonth, viewName);
        verify(shiftRepository, never()).save(any(Shift.class));

        recordResult(reporter, "[UT-P19-2] view=" + viewName + " (OK)");
    }
    @Test
    void utP20_有給申請_同日に申請済みの場合は保存せずリダイレクト(TestReporter reporter) {
        User sessionUser = new User();
        sessionUser.setUserId("1001");
        sessionUser.setName("山田太郎");
        sessionUser.setDepartment("開発部");
        sessionUser.setIsActive(true);

        LocalDate targetDate = LocalDate.now().plusDays(5);
        String expectedMonth = targetDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));

        Shift existingLeave = new Shift();
        existingLeave.setUserId("1001");
        existingLeave.setTargetMonth(expectedMonth);
        existingLeave.setStartTime(targetDate.atStartOfDay());
        existingLeave.setLeaveType("有給(申請中)");

        RedirectAttributes redirectAttributes = new RedirectAttributesModelMap();

        when(session.getAttribute("user")).thenReturn(sessionUser);
        when(userRepository.findById("1001")).thenReturn(Optional.of(sessionUser));
        when(shiftRepository.findAll()).thenReturn(List.of(existingLeave));

        String viewName = controller.applyPaidLeave(targetDate.toString(), session, redirectAttributes);

        assertEquals("redirect:/partner/shift/request?month=" + expectedMonth, viewName);
        verify(shiftRepository, never()).save(any(Shift.class));
        assertNotNull(redirectAttributes.getFlashAttributes().get("errorMsg"));

        recordResult(reporter, "[UT-P20] view=" + viewName + " (OK)");
    }
    }
