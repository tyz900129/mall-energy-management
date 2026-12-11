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

    /** 按部门统计：解析部门/商户名称，并附带报修数据来源分布。 */
    public List<Map<String, Object>> byDept(String period, String date) {
        LocalDateTime[] r = range(period, date);
        List<RepairTicket> tickets = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>().between("created_at", r[0], r[1]));
        Map<Long, String> deptNames = nameMap("select id, name from sys_dept");
        Map<Long, String> merchantNames = nameMap("select id, merchant_name from merchant");
        Map<String, List<RepairTicket>> grouped = tickets.stream().collect(Collectors.groupingBy(t -> {
            if (t.getDeptId() != null) return deptNames.getOrDefault(t.getDeptId(), "部门" + t.getDeptId());
            if (t.getMerchantId() != null) return merchantNames.getOrDefault(t.getMerchantId(), "商户" + t.getMerchantId());
            return "未指定部门";
        }));
        return grouped.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, List<RepairTicket>> e) -> e.getValue().size()).reversed())
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("name", e.getKey());
                    m.put("count", e.getValue().size());
                    Map<String, Long> sources = new LinkedHashMap<>();
                    e.getValue().stream()
                            .collect(Collectors.groupingBy(t -> sourceLabel(t.getSubmitSource()), Collectors.counting()))
                            .entrySet().stream()
                            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                            .forEach(x -> sources.put(x.getKey(), x.getValue()));
                    m.put("sources", sources);
                    return m;
                }).toList();
    }

    /** 报修数据来源文案。 */
    private static final Map<String, String> SOURCE_LABELS = Map.of(
            "STALL_QR", "铺位扫码",
            "MERCHANT_QR", "商户扫码",
            "PUBLIC", "公共区域");

    private String sourceLabel(String source) {
        if (source == null || source.isBlank()) return "未知来源";
        return SOURCE_LABELS.getOrDefault(source, source);
    }

    private Map<Long, String> nameMap(String sql) {
        Map<Long, String> map = new HashMap<>();
        try {
            jdbcTemplate.query(sql, rs -> {
                long id = rs.getLong(1);
                String name = rs.getString(2);
                if (!rs.wasNull() && name != null && !name.isBlank()) map.put(id, name);
            });
        } catch (Exception ignored) {
            // 名称解析失败时回退为「部门{id}」
        }
        return map;
    }

    /** 教学视频自助解决统计：观看/解决次数、解决率，以及各视频明细。 */
    public Map<String, Object> videoSelfHelp(String period, String date) {
        LocalDateTime[] r = range(period, date);
        Long watched = jdbcTemplate.queryForObject(
                "select count(*) from repair_video_feedback where created_at between ? and ?",
                Long.class, r[0], r[1]);
        Long solved = jdbcTemplate.queryForObject(
                "select count(*) from repair_video_feedback where solved = 1 and created_at between ? and ?",
                Long.class, r[0], r[1]);
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "select r.id as videoRuleId, r.title, r.keyword, count(f.id) as watched, "
                        + "coalesce(sum(case when f.solved = 1 then 1 else 0 end), 0) as solved "
                        + "from repair_video_rule r left join repair_video_feedback f "
                        + "on f.video_rule_id = r.id and f.created_at between ? and ? "
                        + "group by r.id, r.title, r.keyword having watched > 0 "
                        + "order by solved desc, watched desc",
                r[0], r[1]);
        for (Map<String, Object> m : rules) {
            long w = ((Number) m.get("watched")).longValue();
            long s = ((Number) m.get("solved")).longValue();
            m.put("solvedRate", w == 0 ? 0 : Math.round(s * 1000.0 / w) / 10.0);
        }
        long totalWatched = watched == null ? 0 : watched;
        long totalSolved = solved == null ? 0 : solved;
        Map<String, Object> result = new HashMap<>();
        result.put("watched", totalWatched);
        result.put("solved", totalSolved);
        result.put("solvedRate", totalWatched == 0 ? 0
                : Math.round(totalSolved * 1000.0 / totalWatched) / 10.0);
        result.put("rules", rules);
        return result;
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
