package com.wanyuecity.energy.repair.service;

import com.wanyuecity.energy.core.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 报修排队看板与进度查询（公开，仅返回单号级信息）。 */
@Service
@RequiredArgsConstructor
public class RepairBoardService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String WAITING_STATUS = "('pending','assigned','accepted')";

    private final JdbcTemplate jdbc;

    /** 全局排队看板：所有待维修工单号 + 在岗维修工正在处理的单号。 */
    public Map<String, Object> board() {
        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ticket_no, created_at FROM repair_ticket WHERE status IN " + WAITING_STATUS
                        + " ORDER BY created_at, id LIMIT 500");
        List<Map<String, Object>> waiting = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ticketNo", r.get("ticket_no"));
            item.put("waitingMin", minutesBetween(toTime(r.get("created_at")), now));
            waiting.add(item);
        }

        List<Map<String, Object>> procRows = jdbc.queryForList(
                "SELECT t.ticket_no, u.display_name FROM repair_ticket t"
                        + " LEFT JOIN sys_user u ON u.id = t.assignee_user_id"
                        + " WHERE t.status='processing' ORDER BY t.updated_at DESC LIMIT 200");
        List<Map<String, Object>> processing = new ArrayList<>();
        for (Map<String, Object> r : procRows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ticketNo", r.get("ticket_no"));
            item.put("assigneeMasked", maskName(String.valueOf(r.get("display_name"))));
            processing.add(item);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("waitingCount", waiting.size());
        res.put("processingCount", processing.size());
        res.put("waiting", waiting);
        res.put("processing", processing);
        res.put("serverTime", now.format(FMT));
        return res;
    }

    /** 报修人查自己的进度：工单号 + 手机号后 4 位。 */
    public Map<String, Object> track(String ticketNo, String phoneLast4) {
        if (ticketNo == null || ticketNo.isBlank()) throw BizException.badRequest("请输入工单号");
        if (phoneLast4 == null || phoneLast4.trim().length() != 4) throw BizException.badRequest("请输入手机号后 4 位");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, ticket_no, status, submitter_phone, assignee_user_id, created_at FROM repair_ticket WHERE ticket_no=?",
                ticketNo.trim());
        if (rows.isEmpty()) throw BizException.badRequest("工单不存在，请核对工单号");
        Map<String, Object> t = rows.get(0);
        String phone = t.get("submitter_phone") == null ? "" : String.valueOf(t.get("submitter_phone"));
        if (!phone.endsWith(phoneLast4.trim())) throw BizException.badRequest("手机号后 4 位不匹配");

        String status = String.valueOf(t.get("status"));
        Long ticketId = ((Number) t.get("id")).longValue();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("ticketNo", t.get("ticket_no"));
        res.put("status", status);

        Integer position = null;
        if (List.of("pending", "assigned", "accepted").contains(status)) {
            LocalDateTime created = toTime(t.get("created_at"));
            Integer ahead = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM repair_ticket WHERE status IN " + WAITING_STATUS
                            + " AND (created_at < ? OR (created_at = ? AND id < ?))",
                    Integer.class, created, created, ticketId);
            position = (ahead == null ? 0 : ahead) + 1;
        }
        res.put("queuePosition", position);

        Object assigneeId = t.get("assignee_user_id");
        if (assigneeId != null) {
            List<String> names = jdbc.queryForList("SELECT display_name FROM sys_user WHERE id=?", String.class, assigneeId);
            res.put("assigneeMasked", names.isEmpty() ? "" : maskName(names.get(0)));
        }

        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT action, to_status, operator_name, created_at FROM repair_ticket_log WHERE ticket_id=? ORDER BY id",
                ticketId);
        List<Map<String, Object>> timeline = new ArrayList<>();
        for (Map<String, Object> log : logs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("action", log.get("action"));
            item.put("status", log.get("to_status"));
            item.put("operatorMasked", maskName(String.valueOf(log.get("operator_name"))));
            LocalDateTime at = toTime(log.get("created_at"));
            item.put("time", at == null ? "" : at.format(FMT));
            timeline.add(item);
        }
        res.put("timeline", timeline);
        res.put("serverTime", LocalDateTime.now().format(FMT));
        return res;
    }

    private LocalDateTime toTime(Object v) {
        if (v instanceof LocalDateTime ldt) return ldt;
        if (v instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        return null;
    }

    private long minutesBetween(LocalDateTime from, LocalDateTime to) {
        if (from == null) return 0;
        long m = Duration.between(from, to).toMinutes();
        return Math.max(m, 0);
    }

    /** 姓名脱敏：保留首字，其余每字替换为 *。 */
    private String maskName(String name) {
        if (name == null || name.isBlank() || "null".equals(name)) return "";
        String n = name.trim();
        if (n.length() == 1) return n;
        return n.charAt(0) + "*".repeat(n.length() - 1);
    }
}
