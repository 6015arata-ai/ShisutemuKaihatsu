package com.hackathon.kintai.controller;

import com.hackathon.kintai.model.*;
import com.hackathon.kintai.repository.*;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/partner")
public class PartnerController {

    private static final int DEFAULT_PAID_LEAVE_DAYS = 20;

    @Autowired private AttendanceRepository attendanceRepo;
    @Autowired private UserRepository userRepo;
    @Autowired private ShiftRepository shiftRepo;
    @Autowired private ConfirmedShiftRepository confirmedShiftRepo;

   // セッションチェック共通ロジック（新しいUserのuserId / isActiveで判定）
    private boolean isInvalidSession(HttpSession session) {
        if (session == null) return true;
        User sessionUser = (User) session.getAttribute("user");
        if (sessionUser == null || sessionUser.getUserId() == null) return true;
        User dbUser = userRepo.findById(sessionUser.getUserId()).orElse(null);
        if (dbUser == null || Boolean.FALSE.equals(dbUser.getIsActive())) {
            session.invalidate();
            return true;
        }
        return false;
    }

    private String normalizeTargetMonth(String rawMonth) {
        if (rawMonth == null || rawMonth.trim().isEmpty()) {
            return LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        }
        String trimmed = rawMonth.trim();
        return trimmed.length() > 7 ? trimmed.substring(0, 7) : trimmed;
    }

    private String trimOrNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    // 1〜15日 = "前半"、16日以降 = "後半"
    private String resolvePeriodType(String explicitPeriodType, int dayOfMonth) {
        String trimmed = trimOrNull(explicitPeriodType);
        if ("前半".equals(trimmed) || "後半".equals(trimmed)) {
            return trimmed;
        }
        return (dayOfMonth <= 15) ? "前半" : "後半";
    }

    private LocalDateTime parseTimeToDateTime(String rawTime, LocalDate baseDate) {
        String val = trimOrNull(rawTime);
        if (val == null) return null;

        try {
            if (val.contains("T")) {
                return LocalDateTime.parse(val);
            }
            LocalTime lt = LocalTime.parse(val);
            return LocalDateTime.of(baseDate, lt);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private boolean isPaidLeave(Shift s) {
        if (s == null || s.getLeaveType() == null) return false;
        return s.getLeaveType().trim().startsWith("有給");
    }

    private boolean isApprovedPaidLeave(Shift s) {
        if (s == null || s.getLeaveType() == null) return false;
        return "有給(承認)".equals(s.getLeaveType().trim());
    }

    private Set<String> getApprovedPaidLeaveDateKeys(String userId) {
        Set<String> keys = new HashSet<>();
        for (Shift s : shiftRepo.findAll()) {
            if (userId != null && userId.equals(s.getUserId())
                    && isApprovedPaidLeave(s)
                    && s.getStartTime() != null) {
                LocalDate d = s.getStartTime().toLocalDate();
                String ym = (s.getTargetMonth() != null && !s.getTargetMonth().trim().isEmpty())
                        ? s.getTargetMonth().trim()
                        : d.format(DateTimeFormatter.ofPattern("yyyy-MM"));
                keys.add(ym + "_" + d.getDayOfMonth());
            }
        }
        return keys;
    }

    private int calcRemainingPaidLeave(String userId) {
        long approvedCount = shiftRepo.findAll().stream()
                .filter(s -> userId.equals(s.getUserId()) && isApprovedPaidLeave(s))
                .count();
        return Math.max(0, DEFAULT_PAID_LEAVE_DAYS - (int) approvedCount);
    }

    private List buildDepartmentMemberStatuses(User currentUser, String currentUserStatus) {
        LocalDate today = LocalDate.now();
        String currentMonth = today.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        DateTimeFormatter hmFormatter = DateTimeFormatter.ofPattern("HH:mm");

        String rawDept = currentUser.getDepartment();
        String normalizedDept = (rawDept != null && !rawDept.trim().isEmpty()) ? rawDept.trim() : "未設定";
        boolean isUnsetDept = "未設定".equals(normalizedDept);

        List<User> allUsers = userRepo.findAll();
        List<User> deptUsers = allUsers.stream()
                .filter(u -> !Boolean.FALSE.equals(u.getIsActive()))
                .filter(u -> {
                    if (isUnsetDept) {
                        return currentUser.getUserId().equals(u.getUserId());
                    }
                    String d = (u.getDepartment() != null && !u.getDepartment().trim().isEmpty())
                            ? u.getDepartment().trim()
                            : "未設定";
                    return normalizedDept.equals(d);
                })
                .sorted(Comparator
                        .comparing((User u) -> !currentUser.getUserId().equals(u.getUserId()))
                        .thenComparing(User::getUserId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

       var result = new ArrayList();
        for (User member : deptUsers) {
            List<ConfirmedShift> memberConfirmedShifts = confirmedShiftRepo
                    .findByUserIdAndTargetMonth(member.getUserId(), currentMonth);

            ConfirmedShift todayShift = memberConfirmedShifts.stream()
                    .filter(cs -> cs.getStartTime() != null && today.equals(cs.getStartTime().toLocalDate()))
                    .filter(cs -> {
                        String lt = cs.getLeaveType() != null ? cs.getLeaveType().trim() : "";
                        return !"休み".equals(lt) && !lt.startsWith("有給");
                    })
                    .findFirst()
                    .orElse(null);

            boolean isSelf = currentUser.getUserId().equals(member.getUserId());
            List<Attendance> memberHistories = attendanceRepo.findAllByUserIdOrderByStartTimeDesc(member.getUserId());

            Attendance todayLatest = memberHistories.stream()
                    .filter(a -> a.getStartTime() != null && today.equals(a.getStartTime().toLocalDate()))
                    .findFirst()
                    .orElse(null);

            // 確定シフト上で本日出勤予定がなく、かつ本日の打刻もないメンバーはスキップ
            if (todayShift == null && todayLatest == null) {
                continue;
            }

            String shiftTime = "-";
            if (todayShift != null && todayShift.getStartTime() != null) {
                String startStr = todayShift.getStartTime().format(hmFormatter);
                String endStr = (todayShift.getEndTime() != null)
                        ? todayShift.getEndTime().format(hmFormatter)
                        : "";
                shiftTime = endStr.isEmpty() ? startStr : (startStr + " - " + endStr);
            } else if (todayLatest != null) {
                shiftTime = "シフト外";
            }

            String statusCode;
            String statusLabel;
            if (isSelf && "REST".equals(currentUserStatus)) {
                statusCode = "REST";
                statusLabel = "休憩中";
            } else if (todayLatest != null && todayLatest.getEndTime() == null) {
                statusCode = "WORK";
                statusLabel = "出勤中";
            } else if (todayLatest != null && todayLatest.getEndTime() != null) {
                statusCode = "DONE";
                statusLabel = "退勤済";
            } else {
                statusCode = "OFF";
                statusLabel = "未出勤";
            }

            String todayWorkPlace = "-";
            if (todayLatest != null && todayLatest.getWorkPlace() != null && !todayLatest.getWorkPlace().trim().isEmpty()) {
                todayWorkPlace = todayLatest.getWorkPlace().trim();
            }

            var row = new HashMap();
            row.put("userId", member.getUserId());
            row.put("name", member.getName());
            row.put("isSelf", isSelf);
            row.put("shiftTime", shiftTime);
            row.put("statusCode", statusCode);
            row.put("statusLabel", statusLabel);
            row.put("todayWorkPlace", todayWorkPlace);
            row.put("telephoneNum", (member.getTelephoneNum() != null && !member.getTelephoneNum().trim().isEmpty())
                    ? member.getTelephoneNum().trim() : "-");
            row.put("mailAddress", (member.getMailAddress() != null && !member.getMailAddress().trim().isEmpty())
                    ? member.getMailAddress().trim() : "-");
            result.add(row);
        }
        return result;
    }
    
    private List buildAllMembersDirectory(User currentUser) {
        List<User> allActiveUsers = userRepo.findAll().stream()
                .filter(u -> !Boolean.FALSE.equals(u.getIsActive()))
                .sorted(Comparator
                        .comparing((User u) -> !currentUser.getUserId().equals(u.getUserId()))
                        .thenComparing(User::getUserId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

        var directory = new ArrayList();
        for (User member : allActiveUsers) {
            boolean isSelf = currentUser.getUserId().equals(member.getUserId());
            String dept = (member.getDepartment() != null && !member.getDepartment().trim().isEmpty())
                    ? member.getDepartment().trim()
                    : "未設定";
            String baseWorkPlace = (member.getWorkPlace() != null && !member.getWorkPlace().trim().isEmpty())
                    ? member.getWorkPlace().trim()
                    : "-";

            var row = new HashMap();
            row.put("userId", member.getUserId());
            row.put("name", member.getName());
            row.put("isSelf", isSelf);
            row.put("department", dept);
            row.put("baseWorkPlace", baseWorkPlace);
            row.put("telephoneNum", (member.getTelephoneNum() != null && !member.getTelephoneNum().trim().isEmpty())
                    ? member.getTelephoneNum().trim() : "-");
            row.put("mailAddress", (member.getMailAddress() != null && !member.getMailAddress().trim().isEmpty())
                    ? member.getMailAddress().trim() : "-");
            directory.add(row);
        }

        return directory;
    }

    @GetMapping
    public String dashboard(HttpSession session,
                            HttpServletResponse response,
                            Model model,
                            @RequestParam(name = "startDate", required = false) String startDate,
                            @RequestParam(name = "endDate", required = false) String endDate) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User sessionUser = (User) session.getAttribute("user");
        User user = userRepo.findById(sessionUser.getUserId()).orElse(sessionUser);
        session.setAttribute("user", user);

        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        Attendance active = attendanceRepo.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc(user.getUserId());
        String breakKey = "activeBreakStart_" + user.getUserId();
        String lastBreakStartKey = "lastBreakStart_" + user.getUserId();
        String lastBreakEndKey = "lastBreakEnd_" + user.getUserId();

        LocalDateTime breakStart = (LocalDateTime) session.getAttribute(breakKey);

        String currentStatus = "OFF";
        if (active != null) {
            currentStatus = (breakStart != null) ? "REST" : "WORK";
        } else {
            session.removeAttribute(breakKey);
        }

        List<Attendance> allHistories = attendanceRepo.findAllByUserIdOrderByStartTimeDesc(user.getUserId());

// ========================================
        // 打刻忘れ防止アラート（確定シフト / 有給チェック）
        // ========================================
        LocalDate todayForAlert = LocalDate.now();
        LocalDateTime nowForAlert = LocalDateTime.now();

        boolean clockAlert = false;
        String clockAlertMessage = "";

        String currentMonth = todayForAlert.format(
                DateTimeFormatter.ofPattern("yyyy-MM")
        );

        List<Shift> todayShifts =
                shiftRepo.findByUserIdAndTargetMonth(user.getUserId(), currentMonth);

        List<ConfirmedShift> todayConfirmedShifts =
                confirmedShiftRepo.findByUserIdAndTargetMonth(user.getUserId(), currentMonth);

        boolean isPaidLeaveToday = todayShifts.stream()
                .anyMatch(s -> s.getLeaveType() != null
                        && s.getLeaveType().trim().contains("有給")
                        && ((s.getStartTime() != null && s.getStartTime().toLocalDate().equals(todayForAlert))
                        || (s.getEndTime() != null && s.getEndTime().toLocalDate().equals(todayForAlert))
                        || (s.getSubmittedAt() != null && s.getSubmittedAt().toLocalDate().equals(todayForAlert))));

        if (!isPaidLeaveToday) {
            isPaidLeaveToday = todayConfirmedShifts.stream()
                    .anyMatch(cs -> cs.getLeaveType() != null
                            && cs.getLeaveType().trim().contains("有給")
                            && ((cs.getStartTime() != null && cs.getStartTime().toLocalDate().equals(todayForAlert))
                            || (cs.getEndTime() != null && cs.getEndTime().toLocalDate().equals(todayForAlert))));
        }

        LocalDateTime shiftStart = null;
        LocalDateTime shiftEnd = null;

        if (!isPaidLeaveToday) {
            for (ConfirmedShift cs : todayConfirmedShifts) {
                String leaveType = (cs.getLeaveType() != null) ? cs.getLeaveType().trim() : "";
                if ("休み".equals(leaveType) || leaveType.contains("有給")) {
                    continue;
                }

                if (cs.getStartTime() != null
                        && cs.getStartTime().toLocalDate().equals(todayForAlert)) {
                    if (shiftStart == null || cs.getStartTime().isBefore(shiftStart)) {
                        shiftStart = cs.getStartTime();
                    }
                }

                if (cs.getEndTime() != null
                        && cs.getEndTime().toLocalDate().equals(todayForAlert)) {
                    if (shiftEnd == null || cs.getEndTime().isAfter(shiftEnd)) {
                        shiftEnd = cs.getEndTime();
                    }
                }
            }
        }

        boolean clockedInToday = allHistories.stream()
                .anyMatch(h -> h.getStartTime() != null
                        && h.getStartTime().toLocalDate().equals(todayForAlert));

        if (shiftStart != null
                && nowForAlert.isAfter(shiftStart.plusMinutes(15))
                && !clockedInToday) {
            clockAlert = true;
            clockAlertMessage = "シフト開始時刻を過ぎています。出勤打刻を忘れていませんか？";
        } else if (shiftEnd != null
                && nowForAlert.isAfter(shiftEnd.plusMinutes(15))
                && active != null) {
            clockAlert = true;
            clockAlertMessage = "シフト終了時刻を過ぎています。退勤打刻を忘れていませんか？";
        }

        model.addAttribute("clockAlert", clockAlert);
        model.addAttribute("clockAlertMessage", clockAlertMessage);

        // 本日の有給登録チェック（打刻時の注意表示用）
      // 本日の有給登録チェック（承認済・確定分のみ打刻時の注意表示用）
        boolean todayPaidLeave = false;
        String todayPaidLeaveLabel = "";

        for (Shift shift : todayShifts) {
            if (shift.getStartTime() != null
                    && shift.getStartTime().toLocalDate().equals(todayForAlert)
                    && shift.getLeaveType() != null
                    && "有給(承認)".equals(shift.getLeaveType().trim())) {
                todayPaidLeave = true;
                todayPaidLeaveLabel = shift.getLeaveType().trim();
                break;
            }
        }

        if (!todayPaidLeave) {
            for (ConfirmedShift cs : todayConfirmedShifts) {
                if (cs.getStartTime() != null
                        && cs.getStartTime().toLocalDate().equals(todayForAlert)
                        && cs.getLeaveType() != null
                        && "有給(承認)".equals(cs.getLeaveType().trim())) {
                    todayPaidLeave = true;
                    todayPaidLeaveLabel = cs.getLeaveType().trim();
                    break;
                }
            }
        }

        model.addAttribute("todayPaidLeave", Boolean.valueOf(todayPaidLeave));
        model.addAttribute("todayPaidLeaveLabel", todayPaidLeaveLabel);
        // 勤務履歴の「休憩開始」「休憩終了」に表示する時刻をセット
  LocalDateTime displayBreakStart = (breakStart != null)
                ? breakStart
                : (LocalDateTime) session.getAttribute(lastBreakStartKey);
        LocalDateTime displayBreakEnd = (breakStart != null)
                ? null
                : (LocalDateTime) session.getAttribute(lastBreakEndKey);

        LocalDate parsedStart = null;
        LocalDate parsedEnd = null;
        try {
            if (startDate != null && !startDate.trim().isEmpty()) {
                parsedStart = LocalDate.parse(startDate.trim());
            }
        } catch (DateTimeParseException ignored) {
        }
        try {
            if (endDate != null && !endDate.trim().isEmpty()) {
                parsedEnd = LocalDate.parse(endDate.trim());
            }
        } catch (DateTimeParseException ignored) {
        }

        // 開始日 > 終了日の場合は入れ替える（入力ミス対策）
        if (parsedStart != null && parsedEnd != null && parsedStart.isAfter(parsedEnd)) {
            LocalDate tmp = parsedStart;
            parsedStart = parsedEnd;
            parsedEnd = tmp;
        }

        final LocalDate filterStart = parsedStart;
        final LocalDate filterEnd = parsedEnd;

        List<Attendance> filteredHistories = allHistories.stream()
                .filter(h -> {
                    if (h.getStartTime() == null) {
                        return filterStart == null && filterEnd == null;
                    }
                    LocalDate workDate = h.getStartTime().toLocalDate();
                    if (filterStart != null && workDate.isBefore(filterStart)) {
                        return false;
                    }
                    if (filterEnd != null && workDate.isAfter(filterEnd)) {
                        return false;
                    }
                    return true;
                })
                .collect(Collectors.toList());

        boolean applied = false;
        for (Attendance h : filteredHistories) {
            if (h.getEndTime() == null) {
                if (displayBreakStart != null) {
                    h.setBreakStartTime(displayBreakStart);
                }
                if (displayBreakEnd != null) {
                    h.setBreakEndTime(displayBreakEnd);
                }
                applied = true;
            }
        }
        // 退勤済みの場合は最新レコード（先頭）に直近の休憩開始・終了を表示
        if (!applied && !filteredHistories.isEmpty()) {
            Attendance latest = filteredHistories.get(0);
            if (displayBreakStart != null) {
                latest.setBreakStartTime(displayBreakStart);
            }
            if (displayBreakEnd != null) {
                latest.setBreakEndTime(displayBreakEnd);
            }
        }

        String myDepartment = (user.getDepartment() != null && !user.getDepartment().trim().isEmpty())
                ? user.getDepartment().trim()
                : "未設定";
        var departmentMembers = buildDepartmentMemberStatuses(user, currentStatus);
        var allMembersDirectory = buildAllMembersDirectory(user);

        String titleLabel;
        if (filterStart != null && filterEnd != null) {
            titleLabel = filterStart + " 〜 " + filterEnd + " の";
        } else if (filterStart != null) {
            titleLabel = filterStart + " 以降の";
        } else if (filterEnd != null) {
            titleLabel = filterEnd + " 以前の";
        } else {
            titleLabel = "全期間の";
        }
        model.addAttribute("user", user);
        model.addAttribute("myDepartment", myDepartment);
        model.addAttribute("departmentMembers", departmentMembers);
        model.addAttribute("allMembersDirectory", allMembersDirectory);
        model.addAttribute("myHistories", filteredHistories);
        model.addAttribute("status", currentStatus);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("titleLabel", titleLabel);
        model.addAttribute("remainingPaidLeaveDays", calcRemainingPaidLeave(user.getUserId()));

        // 来月分のシフト提出状況チェック（t_shift 準拠・期限は毎月15日）
        LocalDate today = LocalDate.now();
        LocalDate deadline = LocalDate.of(today.getYear(), today.getMonth(), 15);
        long daysUntilDeadline = ChronoUnit.DAYS.between(today, deadline);

        LocalDate nextMonthDate = today.plusMonths(1);
        String nextMonthStr = nextMonthDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        int totalDaysInNextMonth = YearMonth.from(nextMonthDate).lengthOfMonth();

        long submittedCount = shiftRepo.findAll().stream()
                .filter(s -> user.getUserId().equals(s.getUserId())
                        && s.getTargetMonth() != null
                        && nextMonthStr.equals(s.getTargetMonth().trim())
                        && (s.getStartTime() != null || (s.getLeaveType() != null && !s.getLeaveType().trim().isEmpty())))
                .count();

        boolean isUnsubmitted = submittedCount < totalDaysInNextMonth;
        boolean showDeadlineWarning = false;
        boolean showDeadlineOverdue = false;
        String shiftAlertTitle = "";

        if (isUnsubmitted) {
            if (today.isAfter(deadline)) {
                showDeadlineOverdue = true;
                shiftAlertTitle = "期限が過ぎています";
            } else if (daysUntilDeadline <= 7) {
                showDeadlineWarning = true;
                shiftAlertTitle = "シフト提出の締め切り１週間前";
            }
        }

        model.addAttribute("showShiftAlert", Boolean.valueOf(showDeadlineWarning || showDeadlineOverdue));
        model.addAttribute("showDeadlineWarning", Boolean.valueOf(showDeadlineWarning));
        model.addAttribute("showDeadlineOverdue", Boolean.valueOf(showDeadlineOverdue));
        model.addAttribute("shiftAlertTitle", shiftAlertTitle);
        model.addAttribute("alertMonth", nextMonthStr);

        return "partner_dash";
    }
@PostMapping("/overtime-request")
public String submitOvertimeRequest(
        @RequestParam(value = "attendanceId", required = false) Long attendanceId,
        @RequestParam("reason") String reason,
        HttpSession session,
        RedirectAttributes ra) {
    if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
    User user = (User) session.getAttribute("user");

    String trimmedReason = (reason != null) ? reason.trim() : "";
    if (trimmedReason.isEmpty()) {
        ra.addFlashAttribute("errorMsg", "残業理由を入力してください。");
        return "redirect:/partner";
    }
    if (trimmedReason.length() > 500) {
        ra.addFlashAttribute("errorMsg", "残業理由は500文字以内で入力してください。");
        return "redirect:/partner";
    }

    Attendance target = null;
    if (attendanceId != null) {
        target = attendanceRepo.findById(attendanceId)
                .filter(a -> user.getUserId().equals(a.getUserId()))
                .orElse(null);
    }
    if (target == null) {
        List<Attendance> histories = attendanceRepo.findAllByUserIdOrderByStartTimeDesc(user.getUserId());
        target = histories.stream()
                .filter(a -> a.getEndTime() != null)
                .findFirst()
                .orElse(null);
    }

    if (target != null) {
        target.setOvertimeReason(trimmedReason);
        attendanceRepo.save(target);
        ra.addFlashAttribute("success", "残業理由を登録しました。");
    } else {
        ra.addFlashAttribute("errorMsg", "対象の退勤データが見つかりませんでした。");
    }

    return "redirect:/partner";
}
    @PostMapping("/attendance/clock")
    public String clockAttendance(
            @RequestParam("type") String type,
            @RequestParam(value = "work_place", required = false) String workPlace,
            @RequestParam(value = "overtime_reason", required = false) String overtimeReason,
            HttpSession session,
            RedirectAttributes ra) {

        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");

        Attendance active = attendanceRepo.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc(user.getUserId());

        if ("0".equals(type)) {
            if (active != null) {
                ra.addFlashAttribute("errorMsg", "すでに出勤しています。");
                return "redirect:/partner";
            }
            if (workPlace == null || workPlace.trim().isEmpty()) {
                ra.addFlashAttribute("errorMsg", "出勤時は勤務場所の入力が必須です。");
                return "redirect:/partner";
            }
            if (workPlace.length() > 100) {
                ra.addFlashAttribute("errorMsg", "勤務場所は100文字以内で入力してください。");
                return "redirect:/partner";
            }

            Attendance a = new Attendance();
            a.setUserId(user.getUserId());
            a.setUserName(user.getName());
            a.setStartTime(LocalDateTime.now());
            a.setWorkPlace(workPlace.trim());
            a.setBreakMinutes(0);
            attendanceRepo.save(a);

            session.removeAttribute("activeBreakStart_" + user.getUserId());
            session.removeAttribute("lastBreakStart_" + user.getUserId());
            session.removeAttribute("lastBreakEnd_" + user.getUserId());
            ra.addFlashAttribute("success", "出勤打刻しました。");

        } else if ("1".equals(type)) {
            if (active == null) {
                ra.addFlashAttribute("errorMsg", "出勤打刻がされていません。");
                return "redirect:/partner";
            }
            if (overtimeReason != null && overtimeReason.length() > 500) {
                ra.addFlashAttribute("errorMsg", "残業理由は500文字以内で入力してください。");
                return "redirect:/partner";
            }

            LocalDateTime now = LocalDateTime.now();
            String breakKey = "activeBreakStart_" + user.getUserId();
            LocalDateTime breakStart = (LocalDateTime) session.getAttribute(breakKey);
            if (breakStart != null) {
                long minutes = Duration.between(breakStart, now).toMinutes();
                if (minutes < 0) minutes = 0;
                int currentBreak = (active.getBreakMinutes() != null) ? active.getBreakMinutes() : 0;
                active.setBreakMinutes(currentBreak + (int) minutes);
                active.setBreakEndTime(now);
                session.setAttribute("lastBreakEnd_" + user.getUserId(), now);
                session.removeAttribute(breakKey);
            }

            active.setEndTime(now);
            if (overtimeReason != null && !overtimeReason.trim().isEmpty()) {
                active.setOvertimeReason(overtimeReason);
            }
            attendanceRepo.save(active);

            // ここから追加（同じ else if ("1".equals(type)) の中）
            String workYm = now.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            LocalDate workDate = now.toLocalDate();
            List<ConfirmedShift> todayConfirmed = confirmedShiftRepo.findByUserIdAndTargetMonth(user.getUserId(), workYm);

            ConfirmedShift targetShift = todayConfirmed.stream()
                    .filter(cs -> cs.getStartTime() != null && workDate.equals(cs.getStartTime().toLocalDate()))
                    .filter(cs -> {
                        String lt = cs.getLeaveType() != null ? cs.getLeaveType().trim() : "";
                        return !"休み".equals(lt) && !lt.startsWith("有給");
                    })
                    .findFirst()
                    .orElse(null);

            if (targetShift != null && targetShift.getEndTime() != null && now.isAfter(targetShift.getEndTime())) {
                DateTimeFormatter hmFmt = DateTimeFormatter.ofPattern("HH:mm");
                long overtimeMinutes = Duration.between(targetShift.getEndTime(), now).toMinutes();

                ra.addFlashAttribute("openOvertimeModal", Boolean.TRUE);
                ra.addFlashAttribute("overtimeDate", workDate.toString());
                ra.addFlashAttribute("scheduledEnd", targetShift.getEndTime().format(hmFmt));
                ra.addFlashAttribute("actualEnd", now.format(hmFmt));
                ra.addFlashAttribute("overtimeMinutes", overtimeMinutes);
                ra.addFlashAttribute("overtimeAttendanceId", active.getId());
            }
            // ここまで追加

          
            session.removeAttribute(breakKey);
            ra.addFlashAttribute("success", "退勤打刻しました。");
        }

        return "redirect:/partner";

    }

    @PostMapping("/break-start")
    public String breakStart(HttpSession session, RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");
        Attendance a = attendanceRepo.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc(user.getUserId());

        if (a == null) {
            ra.addFlashAttribute("errorMsg", "出勤中のデータが見つかりません。");
            return "redirect:/partner";
        }

        String key = "activeBreakStart_" + user.getUserId();
        if (session.getAttribute(key) == null) {
            LocalDateTime now = LocalDateTime.now();
            session.setAttribute(key, now);
            session.setAttribute("lastBreakStart_" + user.getUserId(), now);
            session.removeAttribute("lastBreakEnd_" + user.getUserId());
            a.setBreakStartTime(now);
            a.setBreakEndTime(null);
            ra.addFlashAttribute("success", "休憩を開始しました。");
        }
        return "redirect:/partner";
    }

    @PostMapping("/break-end")
    public String breakEnd(HttpSession session, RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");
        Attendance a = attendanceRepo.findTopByUserIdAndEndTimeIsNullOrderByStartTimeDesc(user.getUserId());

        if (a == null) {
            ra.addFlashAttribute("errorMsg", "出勤中のデータが見つかりません。");
            return "redirect:/partner";
        }

        String key = "activeBreakStart_" + user.getUserId();
        LocalDateTime breakStart = (LocalDateTime) session.getAttribute(key);
        if (breakStart != null) {
            LocalDateTime now = LocalDateTime.now();
            long minutes = Duration.between(breakStart, now).toMinutes();
            if (minutes < 0) minutes = 0;

            int currentBreak = (a.getBreakMinutes() != null) ? a.getBreakMinutes() : 0;
            a.setBreakMinutes(currentBreak + (int) minutes);
            a.setBreakEndTime(now);
            attendanceRepo.save(a);

            session.setAttribute("lastBreakStart_" + user.getUserId(), breakStart);
            session.setAttribute("lastBreakEnd_" + user.getUserId(), now);
            session.removeAttribute(key);
            ra.addFlashAttribute("success", "休憩を終了しました（+" + minutes + "分）。");
        }
        return "redirect:/partner";
    }

    @PostMapping("/profile/update")
    public String updateProfile(@RequestParam(value = "telephoneNum", required = false) String telephoneNum,
                                @RequestParam(value = "mailAddress", required = false) String mailAddress,
                                HttpSession session,
                                RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";

        User sessionUser = (User) session.getAttribute("user");
        User dbUser = userRepo.findById(sessionUser.getUserId()).orElse(null);
        if (dbUser == null) {
            session.invalidate();
            return "redirect:/?error=already_logged_in";
        }

        String tel = (telephoneNum != null && !telephoneNum.trim().isEmpty()) ? telephoneNum.trim() : null;
        String mail = (mailAddress != null && !mailAddress.trim().isEmpty()) ? mailAddress.trim() : null;

        if (tel != null && tel.length() > 15) {
            ra.addFlashAttribute("errorMsg", "電話番号は15文字以内で入力してください。");
            return "redirect:/partner";
        }
        if (mail != null && mail.length() > 100) {
            ra.addFlashAttribute("errorMsg", "メールアドレスは100文字以内で入力してください。");
            return "redirect:/partner";
        }

        dbUser.setTelephoneNum(tel);
        dbUser.setMailAddress(mail);
        userRepo.save(dbUser);

        session.setAttribute("user", dbUser);
        ra.addFlashAttribute("success", "連絡先（電話番号・メールアドレス）を更新しました。");
        return "redirect:/partner";
    }

    @PostMapping("/password-reset")
    public String resetPassword(@RequestParam String newPassword,
                                @RequestParam String confirmPassword,
                                HttpSession session,
                               RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";

        if (newPassword.matches(".*[^\\x21-\\x7e].*")) {
            return "redirect:/partner?error=invalid_characters";
        }

        if (!newPassword.equals(confirmPassword)) {
            return "redirect:/partner?error=password_mismatch";
        }

        User sessionUser = (User) session.getAttribute("user");
        User user = userRepo.findById(sessionUser.getUserId()).orElseThrow();

        if (newPassword.equals(user.getPasswordHash())) {
            return "redirect:/partner?error=same_as_old";
        }

        user.setPasswordHash(newPassword);
        userRepo.save(user);
        session.setAttribute("user", user);
        ra.addFlashAttribute("success", "パスワードを更新しました。");
        return "redirect:/partner";
    }

    @GetMapping("/shift/confirmed")
    public String showConfirmedShift(@RequestParam(name = "month", required = false) String month,
                                     HttpSession session,
                                     Model model) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");
        model.addAttribute("user", user);

        String targetMonth = normalizeTargetMonth(month);
        model.addAttribute("currentMonth", targetMonth);

        List<ConfirmedShift> userConfirmedShifts = confirmedShiftRepo
                .findByUserIdAndTargetMonth(user.getUserId(), targetMonth)
                .stream()
                .sorted(Comparator.comparing(
                        ConfirmedShift::getStartTime,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .collect(Collectors.toList());

        Map<String, String> confirmedMap = new HashMap<>();
        Map<String, String> approvedPaidLeaveMap = new HashMap<>();
        DateTimeFormatter hmFormatter = DateTimeFormatter.ofPattern("HH:mm");

        for (ConfirmedShift cs : userConfirmedShifts) {
            if ("休み".equals(cs.getLeaveType()) && cs.getStartTime() != null) {
                int day = cs.getStartTime().getDayOfMonth();
                confirmedMap.put("shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day, "休み");
                confirmedMap.put("shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day, "休み");
                continue;
            }

            if (cs.getStartTime() != null) {
                int day = cs.getStartTime().getDayOfMonth();
                confirmedMap.put("shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day, cs.getStartTime().format(hmFormatter));
            }
            if (cs.getEndTime() != null) {
                int day = cs.getEndTime().getDayOfMonth();
                confirmedMap.put("shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day, cs.getEndTime().format(hmFormatter));
            }
        }

        List<Shift> userShifts = shiftRepo.findByUserIdAndTargetMonth(user.getUserId(), targetMonth);
        for (Shift s : userShifts) {
            if (isApprovedPaidLeave(s) && s.getStartTime() != null) {
                int day = s.getStartTime().getDayOfMonth();
                confirmedMap.put("shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day, "有給");
                confirmedMap.put("shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day, "有給");
                approvedPaidLeaveMap.put(targetMonth + "_" + day, "有給");
            }
        }

        model.addAttribute("confirmedShifts", userConfirmedShifts);
        model.addAttribute("confirmedMap", confirmedMap);
        model.addAttribute("approvedPaidLeaveMap", approvedPaidLeaveMap);
        model.addAttribute("remainingPaidLeaveDays", calcRemainingPaidLeave(user.getUserId()));

        return "partner_shift_confirmed";
    }

    @GetMapping("/shift/request")
    public String showShiftRequest(@RequestParam(name = "month", required = false) String month,
                                   HttpSession session,
                                   Model model) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");
        model.addAttribute("user", user);

        String targetMonth = normalizeTargetMonth(month);
        model.addAttribute("currentMonth", targetMonth);

        List<Shift> userMonthShifts = new ArrayList<>();
        List<Shift> myPaidLeaves = new ArrayList<>();
        Map<String, String> htmlShifts = new HashMap<>();
        Map<String, String> approvedPaidLeaveMap = new HashMap<>();
        DateTimeFormatter hmFormatter = DateTimeFormatter.ofPattern("HH:mm");

        for (Shift s : shiftRepo.findAll()) {
            if (!user.getUserId().equals(s.getUserId())) continue;

            if (isPaidLeave(s)) {
                myPaidLeaves.add(s);
            }

            if (isApprovedPaidLeave(s) && s.getStartTime() != null) {
                LocalDate leaveDay = s.getStartTime().toLocalDate();
                String leaveYm = (s.getTargetMonth() != null && !s.getTargetMonth().trim().isEmpty())
                        ? s.getTargetMonth().trim()
                        : leaveDay.format(DateTimeFormatter.ofPattern("yyyy-MM"));
                int day = leaveDay.getDayOfMonth();
                approvedPaidLeaveMap.put(leaveYm + "_" + day, "有給");

                if (targetMonth.equals(leaveYm)) {
                    htmlShifts.put("shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day, "有給");
                    htmlShifts.put("shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day, "有給");
                }
            }

            if (s.getTargetMonth() != null && targetMonth.equals(s.getTargetMonth().trim())) {
                userMonthShifts.add(s);

                boolean isDayOff = s.getLeaveType() != null && "休み".equals(s.getLeaveType().trim());
                if (isDayOff) {
                    LocalDate dayOffDate = (s.getStartTime() != null)
                            ? s.getStartTime().toLocalDate()
                            : (s.getEndTime() != null ? s.getEndTime().toLocalDate()
                            : (s.getSubmittedAt() != null ? s.getSubmittedAt().toLocalDate() : null));
                    if (dayOffDate != null && targetMonth.equals(dayOffDate.format(DateTimeFormatter.ofPattern("yyyy-MM")))) {
                        int day = dayOffDate.getDayOfMonth();
                        String inKey = "shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day;
                        String outKey = "shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day;
                        if (!"有給".equals(htmlShifts.get(inKey))) htmlShifts.put(inKey, "休み");
                        if (!"有給".equals(htmlShifts.get(outKey))) htmlShifts.put(outKey, "休み");
                    }
                    continue;
                }

                if (s.getStartTime() != null) {
                    int day = s.getStartTime().getDayOfMonth();
                    String key = "shift_in_" + user.getUserId() + "_" + targetMonth + "_" + day;
                    if (!"有給".equals(htmlShifts.get(key))) {
                        htmlShifts.put(key, s.getStartTime().format(hmFormatter));
                    }
                }
                if (s.getEndTime() != null) {
                    int day = s.getEndTime().getDayOfMonth();
                    String key = "shift_out_" + user.getUserId() + "_" + targetMonth + "_" + day;
                    if (!"有給".equals(htmlShifts.get(key))) {
                        htmlShifts.put(key, s.getEndTime().format(hmFormatter));
                    }
                }
            }
        }

        model.addAttribute("shifts", userMonthShifts);
        model.addAttribute("dbShifts", htmlShifts);
        model.addAttribute("approvedPaidLeaveMap", approvedPaidLeaveMap);
        model.addAttribute("myPaidLeaves", myPaidLeaves);
        model.addAttribute("remainingPaidLeaveDays", calcRemainingPaidLeave(user.getUserId()));

        return "partner_shift_request";
    }

    @PostMapping("/shift/submit")
    public String submitShiftRequest(@RequestParam Map<String, String> allParams,
                                     @RequestParam(name = "targetMonth", required = false) String targetMonth,
                                     @RequestParam(name = "month", required = false) String monthParam,
                                     @RequestParam(name = "periodType", required = false) String periodType,
                                     @RequestParam(name = "startTime", required = false) String startTimeParam,
                                     @RequestParam(name = "endTime", required = false) String endTimeParam,
                                     @RequestParam(name = "leaveType", required = false) String leaveTypeParam,
                                     HttpSession session,
                                     RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");

        String resolvedMonth = normalizeTargetMonth(
                (targetMonth != null && !targetMonth.trim().isEmpty()) ? targetMonth : monthParam
        );
        String resolvedLeave = trimOrNull(leaveTypeParam);
        Set<String> approvedLeaveKeys = getApprovedPaidLeaveDateKeys(user.getUserId());

        LocalDate today = LocalDate.now();
        boolean savedAny = false;
        boolean skippedPastDate = false;
        LocalDateTime now = LocalDateTime.now();

        for (Map.Entry<String, String> entry : allParams.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue() != null ? entry.getValue().trim() : "";

            if (key.startsWith("shift_in_")) {
                int lastUnderscore = key.lastIndexOf('_');
                if (lastUnderscore < 0) continue;

                int day;
                try {
                    day = Integer.parseInt(key.substring(lastUnderscore + 1));
                } catch (NumberFormatException e) {
                    continue;
                }

                String withoutDay = key.substring(0, lastUnderscore);
                int secondLastUnderscore = withoutDay.lastIndexOf('_');
                if (secondLastUnderscore < 0) continue;

                String ymStr = normalizeTargetMonth(withoutDay.substring(secondLastUnderscore + 1));
                String prefixAndUser = withoutDay.substring(0, secondLastUnderscore);
                String userIdFromKey = prefixAndUser.substring("shift_in_".length());
                String targetUserId = (userIdFromKey != null && !userIdFromKey.isEmpty())
                        ? userIdFromKey
                        : user.getUserId();

                YearMonth ym = YearMonth.parse(ymStr);
                int safeDay = Math.max(1, Math.min(day, ym.lengthOfMonth()));

                // 有給承認済みの日は変更不可（希望シフト送信でも上書きしない）
                if (approvedLeaveKeys.contains(ymStr + "_" + safeDay)) {
                    continue;
                }

                String outKey = "shift_out_" + targetUserId + "_" + ymStr + "_" + day;
                String endVal = allParams.getOrDefault(outKey, "").trim();

                if ((val.isEmpty() || "有給".equals(val)) && (endVal.isEmpty() || "有給".equals(endVal))) {
                    continue;
                }

                LocalDate baseDate = ym.atDay(safeDay);

                if (baseDate.isBefore(today)) {
                    skippedPastDate = true;
                    continue;
                }

                boolean isDayOff = "休み".equals(val) || "休み".equals(endVal);
                LocalDateTime startDt = isDayOff ? baseDate.atStartOfDay() : parseTimeToDateTime(val, baseDate);
                LocalDateTime endDt = null;
                if (!isDayOff) {
                    endDt = parseTimeToDateTime(endVal, baseDate);
                }
                String rowLeaveType = isDayOff ? "休み" : resolvedLeave;

                Shift shift = new Shift();
                shift.setUserId(targetUserId);
                shift.setTargetMonth(ymStr);
                shift.setPeriodType(resolvePeriodType(periodType, safeDay));
                shift.setStartTime(startDt);
                shift.setEndTime(endDt);
                shift.setLeaveType(rowLeaveType);
                shift.setSubmittedAt(now);

                shiftRepo.save(shift);
                savedAny = true;
            }
        }

        if (!savedAny) {
            YearMonth ym = YearMonth.parse(resolvedMonth);
            int fallbackDay = Math.min(today.getDayOfMonth(), ym.lengthOfMonth());
            if (!approvedLeaveKeys.contains(resolvedMonth + "_" + fallbackDay)) {
                LocalDate baseDate = ym.atDay(fallbackDay);
                boolean isDayOff = "休み".equals(startTimeParam) || "休み".equals(endTimeParam) || "休み".equals(resolvedLeave);
                LocalDateTime startDt = isDayOff ? baseDate.atStartOfDay() : parseTimeToDateTime(startTimeParam, baseDate);
                LocalDateTime endDt = null;
                if (!isDayOff) {
                    endDt = parseTimeToDateTime(endTimeParam, baseDate);
                }
                String rowLeaveType = isDayOff ? "休み" : resolvedLeave;

                if (startDt != null || endDt != null || rowLeaveType != null) {
                    if (baseDate.isBefore(today)) {
                        ra.addFlashAttribute("errorMsg", "過去の日付のシフトは申請できません。");
                        return "redirect:/partner/shift/request?month=" + resolvedMonth;
                    }

                    Shift shift = new Shift();
                    shift.setUserId(user.getUserId());
                    shift.setTargetMonth(resolvedMonth);
                    shift.setPeriodType(resolvePeriodType(periodType, fallbackDay));
                    shift.setStartTime(startDt);
                    shift.setEndTime(endDt);
                    shift.setLeaveType(rowLeaveType);
                    shift.setSubmittedAt(now);

                    shiftRepo.save(shift);
                    savedAny = true;
                }
            }
        }

        if (skippedPastDate && !savedAny) {
            ra.addFlashAttribute("errorMsg", "過去の日付のシフトは申請できません。");
            return "redirect:/partner/shift/request?month=" + resolvedMonth;
        }
        if (skippedPastDate) {
            ra.addFlashAttribute("errorMsg", "過去の日付は除外し、本日以降のデータのみ保存しました。");
        }
        if (!savedAny) {
            ra.addFlashAttribute("errorMsg", "入力内容が空のため保存されませんでした。");
        }

        String redirectUrl = "/partner/shift/request?success=true&month=" + resolvedMonth;
        return "redirect:" + redirectUrl;
    }

    @PostMapping("/leave/apply")
    public String applyPaidLeave(@RequestParam("leaveDate") String leaveDateStr,
                                 HttpSession session,
                                 RedirectAttributes ra) {
        if (isInvalidSession(session)) return "redirect:/?error=already_logged_in";
        User user = (User) session.getAttribute("user");

        LocalDate leaveDate;
        try {
            leaveDate = LocalDate.parse(leaveDateStr.trim());
        } catch (Exception e) {
            ra.addFlashAttribute("errorMsg", "有給の対象日を正しく入力してください。");
            return "redirect:/partner/shift/request";
        }

        if (leaveDate.isBefore(LocalDate.now())) {
            String targetMonth = leaveDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            ra.addFlashAttribute("errorMsg", "過去の日付の有給は申請できません。");
            return "redirect:/partner/shift/request?month=" + targetMonth;
        }

        String targetMonth = leaveDate.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String periodType = resolvePeriodType(null, leaveDate.getDayOfMonth());

        boolean alreadyApplied = shiftRepo.findAll().stream()
                .anyMatch(s -> user.getUserId().equals(s.getUserId())
                        && s.getStartTime() != null
                        && leaveDate.equals(s.getStartTime().toLocalDate())
                        && isPaidLeave(s)
                        && !"有給(却下)".equals(s.getLeaveType().trim()));

        if (alreadyApplied) {
            ra.addFlashAttribute("errorMsg", leaveDate + " はすでに有給申請が登録されています。");
            return "redirect:/partner/shift/request?month=" + targetMonth;
        }

        if (calcRemainingPaidLeave(user.getUserId()) <= 0) {
            ra.addFlashAttribute("errorMsg", "有給の残日数がありません。");
            return "redirect:/partner/shift/request?month=" + targetMonth;
        }
if (calcRemainingPaidLeave(user.getUserId()) <= 0) {
            ra.addFlashAttribute("errorMsg", "有給の残日数がありません。");
            return "redirect:/partner/shift/request?month=" + targetMonth;
        }

        // 「申請中」の有給申請がすでに20件ある場合は追加申請をブロック
        long pendingPaidLeaveCount = shiftRepo.findAll().stream()
                .filter(s -> user.getUserId().equals(s.getUserId()))
                .filter(s -> s.getLeaveType() != null && "有給(申請)".equals(s.getLeaveType().trim()))
                .count();

        if (pendingPaidLeaveCount >= 20) {
            ra.addFlashAttribute("errorMsg", "「申請中」の有給申請は最大20件までです。");
            return "redirect:/partner/shift/request?month=" + targetMonth;
        }
        Shift leaveShift = new Shift();
        leaveShift.setUserId(user.getUserId());
        leaveShift.setTargetMonth(targetMonth);
        leaveShift.setPeriodType(periodType);
        leaveShift.setStartTime(leaveDate.atStartOfDay());
        leaveShift.setEndTime(leaveDate.atTime(23, 59, 59));
        leaveShift.setLeaveType("有給(申請)");
        leaveShift.setSubmittedAt(LocalDateTime.now());

        shiftRepo.save(leaveShift);
        ra.addFlashAttribute("success", leaveDate + " の有給を申請しました。");
        return "redirect:/partner/shift/request?month=" + targetMonth;
    }
}
