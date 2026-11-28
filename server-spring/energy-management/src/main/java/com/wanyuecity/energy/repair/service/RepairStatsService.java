package com.wanyuecity.energy.repair.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wanyuecity.energy.repair.entity.RepairTicket;
import com.wanyuecity.energy.repair.entity.RepairTicketKeyword;
import com.wanyuecity.energy.repair.mapper.RepairTicketKeywordMapper;
import com.wanyuecity.energy.repair.mapper.RepairTicketMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 报修统计聚合。
 * 周口径：本周五 00:00 ~ 下周四 23:59（按业务定义）。
 */
@Service
@RequiredArgsConstructor
public class RepairStatsService {

    private final RepairTicketMapper ticketMapper;
    private final RepairTicketKeywordMapper keywordMapper;
    private final JdbcTemplate jdbcTemplate;

    /** 计算 period=day/week/month 的时间范围。 */
    private LocalDateTime[] range(String period, String dateStr) {
        LocalDate date = dateStr == null || dateStr.isEmpty()
                ? LocalDate.now() : LocalDate.parse(dateStr);
        return switch (period == null ? "day" : period) {
            case "week" -> weekOf(date);
            case "month" -> new LocalDateTime[]{
                    date.withDayOfMonth(1).atStartOfDay(),
                    date.withDayOfMonth(date.lengthOfMonth()).atTime(LocalTime.MAX)
            };
            default -> new LocalDateTime[]{ date.atStartOfDay(), date.atTime(LocalTime.MAX) };
        };
    }

    /** 本周五 ~ 下周四。 */
    private LocalDateTime[] weekOf(LocalDate date) {
        int dow = date.getDayOfWeek().getValue(); // 1=Mon..7=Sun
        LocalDate friday = dow >= 5 ? date.minusDays(dow - 5) : date.minusDays(dow + 2);
        LocalDate nextThursday = friday.plusDays(6);
        return new LocalDateTime[]{ friday.atStartOfDay(), nextThursday.atTime(LocalTime.MAX) };
    }

    public Map<String, Object> summary(String period, String date) {
        LocalDateTime[] r = range(period, date);
        List<RepairTicket> tickets = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>().between("created_at", r[0], r[1]));

        long total = tickets.size();
        long closed = tickets.stream().filter(t -> "closed".equals(t.getStatus())).count();
        long active = tickets.stream().filter(t ->
                "accepted".equals(t.getStatus()) || "processing".equals(t.getStatus())).count();

        // 平均响应时长 = accepted_at - created_at（分钟）
        double avgMin = tickets.stream()
                .filter(t -> t.getAcceptedAt() != null && t.getCreatedAt() != null)
                .mapToLong(t -> java.time.Duration.between(t.getCreatedAt(), t.getAcceptedAt()).toMinutes())
                .average().orElse(0);

        Map<String, Object> result = new HashMap<>();
        result.put("total", total);
        result.put("closed", closed);
        result.put("active", active);
        result.put("avgMin", Math.round(avgMin * 10) / 10.0);
        return result;
    }

    /** 按部门统计（用 dept_id 分组，名字后续 join sys_dept；这里先返回 id）。 */
    public List<Map<String, Object>> byDept(String period, String date) {
        LocalDateTime[] r = range(period, date);
        List<RepairTicket> tickets = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>().between("created_at", r[0], r[1]));
        Map<String, Long> counts = tickets.stream()
                .collect(Collectors.groupingBy(t ->
                        t.getDeptId() != null ? "部门" + t.getDeptId() :
                        (t.getMerchantId() != null ? "商户" + t.getMerchantId() : "其他"),
                        Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("name", e.getKey());
                    m.put("count", e.getValue());
                    return m;
                }).toList();
    }

    /** 按楼层统计。 */
    public List<Map<String, Object>> byFloor(String period, String date) {
        LocalDateTime[] r = range(period, date);
        List<RepairTicket> tickets = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>().between("created_at", r[0], r[1]));
        Map<String, Long> counts = tickets.stream()
                .collect(Collectors.groupingBy(t ->
                        t.getFloorName() != null ? t.getFloorName() : "未指定楼层",
                        Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("floor", e.getKey());
                    m.put("count", e.getValue());
                    return m;
                }).toList();
    }

    /** 词云：聚合 repair_ticket_keyword。 */
    public List<Map<String, Object>> keywordCloud(String period, String date) {
        LocalDateTime[] r = range(period, date);
        List<RepairTicketKeyword> kws = keywordMapper.selectList(
                new QueryWrapper<RepairTicketKeyword>().between("created_at", r[0], r[1]));
        Map<String, Long> counts = kws.stream()
                .collect(Collectors.groupingBy(RepairTicketKeyword::getKeyword, Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(30)
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("keyword", e.getKey());
                    m.put("count", e.getValue());
                    return m;
                }).toList();
    }

    /** 作战室看板。 */
    public Map<String, Object> dashboard() {
        LocalDateTime now = LocalDateTime.now();

        // 待抢单：pending 且无指派人
        List<RepairTicket> pending = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>()
                        .eq("status", "pending")
                        .isNull("assignee_user_id")
                        .orderByDesc("created_at"));

        List<Map<String, Object>> pendingTickets = pending.stream().map(t -> {
            Map<String, Object> m = ticketToMap(t);
            m.put("waitingMin", java.time.Duration.between(t.getCreatedAt(), now).toMinutes());
            return m;
        }).toList();

        // 处理中：accepted / processing，按 assignee 分组
        List<RepairTicket> active = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>()
                        .in("status", "accepted", "processing")
                        .orderByDesc("accepted_at"));

        Map<Long, List<RepairTicket>> grouped = active.stream()
                .filter(t -> t.getAssigneeUserId() != null)
                .collect(Collectors.groupingBy(RepairTicket::getAssigneeUserId));

        List<Map<String, Object>> byAssignee = grouped.entrySet().stream().map(e -> {
            Map<String, Object> m = new HashMap<>();
            m.put("userId", e.getKey());
            m.put("userName", queryUserName(e.getKey()));
            m.put("activeCount", e.getValue().size());
            List<Map<String, Object>> tickets = e.getValue().stream().map(t -> {
                Map<String, Object> tm = ticketToMap(t);
                tm.put("elapsedMin", t.getAcceptedAt() != null
                        ? java.time.Duration.between(t.getAcceptedAt(), now).toMinutes() : 0);
                return tm;
            }).toList();
            m.put("tickets", tickets);
            return m;
        }).toList();

        // 今日已完成数
        LocalDateTime todayStart = now.toLocalDate().atStartOfDay();
        long todayClosed = ticketMapper.selectCount(
                new QueryWrapper<RepairTicket>()
                        .eq("status", "closed")
                        .ge("closed_at", todayStart));

        Map<String, Object> stats = new HashMap<>();
        stats.put("pendingCount", pending.size());
        stats.put("activeCount", active.size());
        stats.put("todayClosedCount", todayClosed);
        stats.put("avgDurationMin", 0);

        Map<String, Object> result = new HashMap<>();
        result.put("stats", stats);
        result.put("pendingTickets", pendingTickets);
        result.put("byAssignee", byAssignee);
        return result;
    }

    private Map<String, Object> ticketToMap(RepairTicket t) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", t.getId());
        m.put("ticketNo", t.getTicketNo());
        m.put("status", t.getStatus());
        m.put("title", t.getTitle());
        m.put("floorName", t.getFloorName());
        m.put("locationText", t.getLocationText());
        m.put("dangerFlag", t.getDangerFlag());
        m.put("createdAt", t.getCreatedAt());
        return m;
    }

    private String queryUserName(Long userId) {
        if (userId == null) return "未知";
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT display_name FROM sys_user WHERE id = ?", String.class, userId);
        } catch (Exception e) {
            return "员工" + userId;
        }
    }
}
