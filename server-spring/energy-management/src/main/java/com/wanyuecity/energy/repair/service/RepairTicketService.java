package com.wanyuecity.energy.repair.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wanyuecity.energy.notification.service.NotificationService;
import com.wanyuecity.energy.repair.entity.*;
import com.wanyuecity.energy.repair.mapper.*;
import com.wanyuecity.energy.repair.service.dto.RepairCloseRequest;
import com.wanyuecity.energy.repair.service.dto.RepairSubmitRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 报修工单核心服务。
 *
 * 状态机：pending → (claim|assign) → accepted → processing → closed
 * 危险工单二次校验（后端兜底，防绕过前端弹窗）。
 * 抢单使用乐观锁（UPDATE ... WHERE status='pending' AND assignee IS NULL），
 * 影响行数=0 时说明已被别人抢，前端提示。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepairTicketService {

    private final RepairTicketMapper ticketMapper;
    private final RepairTicketLogMapper logMapper;
    private final RepairKeywordDictMapper keywordDictMapper;
    private final RepairVideoRuleMapper videoRuleMapper;
    private final RepairTicketKeywordMapper ticketKeywordMapper;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Value("${energy.public-base-url:}")
    private String publicBaseUrl;

    // ============ 公开提交 ============

    /** 提交前预检：返回匹配的视频规则 + 危险关键词（前端弹窗用）。 */
    public Map<String, Object> preCheck(String title, String description) {
        String text = (title == null ? "" : title) + " " + (description == null ? "" : description);
        List<RepairVideoRule> videos = matchVideos(text);
        List<String> dangerWords = matchDangerWords(text);
        Map<String, Object> result = new HashMap<>();
        result.put("videos", videos);
        result.put("dangerWords", dangerWords);
        result.put("isDanger", !dangerWords.isEmpty());
        return result;
    }

    @Transactional
    public Map<String, Object> submit(RepairSubmitRequest req, Long submitterUserId, String submitterName) {
        String text = req.getTitle() + " " + req.getDescription();

        // 1. 后端危险关键词二次校验（缺陷2）
        List<String> dangerWords = matchDangerWords(text);
        boolean isDanger = !dangerWords.isEmpty();
        if (isDanger && Boolean.FALSE.equals(req.getDangerAcknowledged())) {
            throw new IllegalStateException("危险场景未确认，禁止提交");
        }

        // 2. 关键词抽取
        List<RepairKeywordDict> allKeywords = keywordDictMapper.selectList(
                new QueryWrapper<RepairKeywordDict>().eq("status", "ACTIVE"));
        List<RepairKeywordDict> hitKeywords = allKeywords.stream()
                .filter(k -> text.contains(k.getKeyword()))
                .toList();

        // 3. 分类（缺陷1后：编号按分类）
        String category = classify(hitKeywords);

        // 4. 重复报修检测（建议4）
        Long duplicateOf = detectDuplicate(req.getStallId(), text);

        // 5. 视频规则
        List<RepairVideoRule> videos = matchVideos(text);

        // 6. 建工单
        RepairTicket t = new RepairTicket();
        t.setTicketNo(generateTicketNo(category));
        t.setCategory(category);
        t.setStallId(req.getStallId());
        t.setMerchantId(req.getMerchantId());
        t.setDeptId(req.getDeptId());
        t.setFloorName(req.getFloorName());
        t.setLocationText(req.getLocationText());
        t.setCustomLocationId(req.getCustomLocationId());
        t.setSubmitSource(req.getSubmitSource() == null ? "PUBLIC" : req.getSubmitSource());
        t.setSubmitterUserId(submitterUserId);
        t.setSubmitterName(req.getSubmitterName() != null ? req.getSubmitterName() : submitterName);
        t.setSubmitterPhone(req.getSubmitterPhone());
        t.setTitle(req.getTitle());
        t.setDescription(req.getDescription());
        t.setPhotoUrlsJson(toJson(req.getPhotoUrls()));
        t.setDangerFlag(isDanger ? 1 : 0);
        t.setMatchedVideoRuleIds(toJson(videos.stream().map(RepairVideoRule::getId).collect(Collectors.toList())));
        t.setStatus("pending");
        t.setDuplicateOfTicketId(duplicateOf);
        ticketMapper.insert(t);

        // 7. 关键词关联
        for (RepairKeywordDict k : hitKeywords) {
            RepairTicketKeyword tk = new RepairTicketKeyword();
            tk.setTicketId(t.getId());
            tk.setKeyword(k.getKeyword());
            tk.setCategory(k.getCategory());
            ticketKeywordMapper.insert(tk);
            // 词典命中数 +1
            k.setHitCount(k.getHitCount() == null ? 1 : k.getHitCount() + 1);
            keywordDictMapper.updateById(k);
        }

        // 8. 写日志
        writeLog(t, "submit", null, "pending", submitterUserId, submitterName,
                isDanger ? "危险工单：" + String.join("/", dangerWords) : null, null);

        // 9. 推送（建议7：群里所有维修工都能看到，链接可直接在企业微信内打开处理）
        String location = joinNonBlank(t.getFloorName(), t.getLocationText());
        String content = String.format(
                "🔧 新报修 #%s\n📍 位置：%s\n🏷 分类：%s｜%s\n🧾 问题：%s\n📝 描述：%s\n👤 报修人：%s %s\n👉 打开接单处理：%s",
                t.getTicketNo(),
                location.isBlank() ? "未填写" : location,
                categoryLabel(t.getCategory()),
                isDanger ? "⚠️危险：" + String.join("/", dangerWords) : "普通",
                t.getTitle(),
                trimText(t.getDescription(), 100),
                t.getSubmitterName(),
                t.getSubmitterPhone() == null ? "" : t.getSubmitterPhone(),
                ticketLink(t.getId()));
        notificationService.notifyConfiguredEvent(
                isDanger ? "REPAIR_DANGER" : "REPAIR_CREATED", content);

        Map<String, Object> result = new HashMap<>();
        result.put("ticketId", t.getId());
        result.put("ticketNo", t.getTicketNo());
        result.put("isDanger", isDanger);
        result.put("duplicateOfTicketId", duplicateOf);
        result.put("recommendedVideos", videos);
        return result;
    }

    // ============ 状态机操作 ============

    /** 抢单（设备班员工）：乐观锁防止并发冲突。 */
    @Transactional
    public boolean claim(Long ticketId, Long userId, String userName) {
        RepairTicket ticket = ticketMapper.selectById(ticketId);
        UpdateWrapper<RepairTicket> uw = new UpdateWrapper<RepairTicket>()
                .eq("id", ticketId)
                .eq("status", "pending")
                .isNull("assignee_user_id")
                .set("assignee_user_id", userId)
                .set("accepted_at", LocalDateTime.now())
                .set("status", "accepted");
        int rows = ticketMapper.update(null, uw);
        if (rows == 0) {
            return false; // 已被抢
        }
        writeLog(ticketId, "claim", "pending", "accepted", userId, userName, "抢单", null);
        notificationService.notifyConfiguredEvent("REPAIR_ACCEPTED",
                String.format("✅ #%s 已由 %s 接单\n👉 打开处理：%s",
                        ticket == null ? ticketId : ticket.getTicketNo(), userName, ticketLink(ticketId)));
        return true;
    }

    /** 干部派单：指定给某员工。 */
    @Transactional
    public void assign(Long ticketId, Long assigneeId, String assigneeName, Long leaderId, String leaderName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null) throw new IllegalArgumentException("工单不存在");
        if (!"pending".equals(t.getStatus())) throw new IllegalStateException("工单状态不允许派单");

        t.setAssigneeUserId(assigneeId);
        t.setAssignedBy(leaderId);
        t.setAssignedAt(LocalDateTime.now());
        t.setStatus("assigned");
        ticketMapper.updateById(t);

        writeLog(ticketId, "assign", "pending", "assigned", leaderId, leaderName,
                "派单给 " + assigneeName, null);
        notificationService.notifyConfiguredEvent("REPAIR_ASSIGNED",
                String.format("📌 #%s 已派给 %s\n👉 打开接单处理：%s", t.getTicketNo(), assigneeName, ticketLink(ticketId)));
    }

    /** 被指派人接单确认。 */
    @Transactional
    public void accept(Long ticketId, Long userId, String userName) {
        UpdateWrapper<RepairTicket> uw = new UpdateWrapper<RepairTicket>()
                .eq("id", ticketId)
                .eq("status", "assigned")
                .eq("assignee_user_id", userId)
                .set("accepted_at", LocalDateTime.now())
                .set("status", "accepted");
        int rows = ticketMapper.update(null, uw);
        if (rows == 0) throw new IllegalStateException("工单状态或指派人不匹配");
        writeLog(ticketId, "accept", "assigned", "accepted", userId, userName, "接单", null);
    }

    /** 到场签到：仅当前指派人，accepted/processing 状态可签到一次。 */
    @Transactional
    public void arrive(Long ticketId, Long userId, String userName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null) throw new IllegalArgumentException("工单不存在");
        if (userId == null || !userId.equals(t.getAssigneeUserId())) {
            throw new IllegalStateException("非当前指派人，无法签到");
        }
        if (!List.of("accepted", "processing").contains(t.getStatus())) {
            throw new IllegalStateException("工单状态不允许签到");
        }
        if (t.getArrivedAt() != null) throw new IllegalStateException("已签到，无需重复操作");
        t.setArrivedAt(LocalDateTime.now());
        ticketMapper.updateById(t);
        writeLog(ticketId, "arrive", t.getStatus(), t.getStatus(), userId, userName, "到场签到", null);
    }

    /** 驳回：干部把工单退回待抢单池，清空指派与过程时间。 */
    @Transactional
    public void reject(Long ticketId, String reason, Long userId, String userName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null) throw new IllegalArgumentException("工单不存在");
        if ("closed".equals(t.getStatus())) throw new IllegalStateException("已完成工单不能驳回");
        String from = t.getStatus();
        UpdateWrapper<RepairTicket> uw = new UpdateWrapper<RepairTicket>()
                .eq("id", ticketId)
                .eq("status", from)
                .set("status", "pending")
                .set("assignee_user_id", null)
                .set("assigned_by", null)
                .set("assigned_at", null)
                .set("accepted_at", null)
                .set("started_at", null)
                .set("arrived_at", null);
        if (ticketMapper.update(null, uw) == 0) {
            throw new IllegalStateException("工单状态已变化，请刷新后重试");
        }
        String note = reason == null || reason.isBlank() ? "驳回回到待抢单" : reason.trim();
        writeLog(ticketId, "reject", from, "pending", userId, userName, note, null);
        notificationService.notifyConfiguredEvent("REPAIR_REJECTED",
                String.format("↩️ #%s 被 %s 驳回回到待抢单：%s\n👉 打开处理：%s",
                        t.getTicketNo(), userName, note, ticketLink(ticketId)));
    }

    /** 开始处理。 */
    @Transactional
    public void start(Long ticketId, Long userId, String userName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null || !userId.equals(t.getAssigneeUserId()))
            throw new IllegalStateException("非当前指派人");
        LocalDateTime now = LocalDateTime.now();
        t.setStatus("processing");
        t.setStartedAt(now);
        // 签到场与开始处理合并为一个动作：开始处理即视为到场
        if (t.getArrivedAt() == null) t.setArrivedAt(now);
        ticketMapper.updateById(t);
        writeLog(ticketId, "start", "accepted", "processing", userId, userName, "开始处理（视为到场）", null);
    }

    /** 完结：三种处置结果；移交工程的单进入 engineering 状态，由工程专员处理。 */
    @Transactional
    public void close(Long ticketId, RepairCloseRequest req, Long userId, String userName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null || !userId.equals(t.getAssigneeUserId()))
            throw new IllegalStateException("非当前指派人，无权完结");
        String type = req.getResolutionType();
        if (!List.of("DONE", "OUT_OF_SCOPE", "TRANSFER_ENGINEERING").contains(type))
            throw new IllegalArgumentException("请选择处置结果");
        String from = t.getStatus();
        t.setResolutionType(type);
        t.setResolution(req.getResolution());
        t.setClosePhotoUrlsJson(toJson(req.getClosePhotoUrls()));
        boolean transfer = "TRANSFER_ENGINEERING".equals(type);
        t.setStatus(transfer ? "engineering" : "closed");
        t.setClosedAt(transfer ? null : LocalDateTime.now());
        ticketMapper.updateById(t);

        writeLog(ticketId, transfer ? "transfer_engineering" : "close", from,
                transfer ? "engineering" : "closed", userId, userName,
                resolutionLabel(type) + (req.getResolution() == null ? "" : "：" + req.getResolution()),
                req.getClosePhotoUrls());
        String content = transfer
                ? String.format("🏗️ #%s 已移交工程维修跟进\n👉 查看工单：%s", t.getTicketNo(), ticketLink(ticketId))
                : String.format("🎉 #%s %s，请提交人评价\n👉 查看工单：%s",
                        t.getTicketNo(), resolutionLabel(type), ticketLink(ticketId));
        notificationService.notifyConfiguredEvent("REPAIR_COMPLETED", content);
    }

    /** 工程专员处置移交给工程的工单。 */
    @Transactional
    public void engineeringClose(Long ticketId, RepairCloseRequest req, Long userId, String userName) {
        RepairTicket t = ticketMapper.selectById(ticketId);
        if (t == null) throw new IllegalArgumentException("工单不存在");
        if (!"engineering".equals(t.getStatus())) throw new IllegalStateException("该工单不在工程跟进中");
        String type = req.getResolutionType();
        if (!List.of("DONE", "OUT_OF_SCOPE").contains(type))
            throw new IllegalArgumentException("请选择处置结果");
        LocalDateTime now = LocalDateTime.now();
        t.setResolutionType(type);
        t.setResolution(req.getResolution());
        t.setClosePhotoUrlsJson(toJson(req.getClosePhotoUrls()));
        t.setStatus("closed");
        t.setClosedAt(now);
        ticketMapper.updateById(t);
        writeLog(ticketId, "engineering_close", "engineering", "closed", userId, userName,
                resolutionLabel(type) + (req.getResolution() == null ? "" : "：" + req.getResolution()),
                req.getClosePhotoUrls());
        notificationService.notifyConfiguredEvent("REPAIR_COMPLETED",
                String.format("✅ #%s 工程跟进完成（%s）\n👉 查看工单：%s",
                        t.getTicketNo(), resolutionLabel(type), ticketLink(ticketId)));
    }

    /** 工程跟进中的工单列表。 */
    public List<RepairTicket> engineeringTickets() {
        return ticketMapper.selectList(new QueryWrapper<RepairTicket>()
                .eq("status", "engineering")
                .orderByAsc("updated_at"));
    }

    private String resolutionLabel(String type) {
        return switch (type) {
            case "DONE" -> "已完成维修";
            case "OUT_OF_SCOPE" -> "不在服务范围，已沟通商户自行处理";
            case "TRANSFER_ENGINEERING" -> "已移交工程维修跟进";
            default -> "已处置";
        };
    }

    // ============ 私有工具 ============

    /** 维修工的「我的任务」：进行中（已接单/处理中）+ 今日已完成。 */
    public Map<String, Object> myTasks(Long userId) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (userId == null) {
            result.put("active", List.of());
            result.put("closedToday", List.of());
            return result;
        }
        List<RepairTicket> active = ticketMapper.selectList(new QueryWrapper<RepairTicket>()
                .eq("assignee_user_id", userId)
                .in("status", List.of("accepted", "processing"))
                .orderByAsc("accepted_at"));
        List<RepairTicket> closedToday = ticketMapper.selectList(new QueryWrapper<RepairTicket>()
                .eq("assignee_user_id", userId)
                .eq("status", "closed")
                .ge("closed_at", LocalDate.now().atStartOfDay())
                .orderByDesc("closed_at")
                .last("LIMIT 20"));
        result.put("active", active);
        result.put("closedToday", closedToday);
        return result;
    }

    /** 当前登录人提交的报修记录（倒序，最多 50 条）。 */
    public List<RepairTicket> myTickets(Long userId) {
        if (userId == null) return List.of();
        return ticketMapper.selectList(new QueryWrapper<RepairTicket>()
                .eq("submitter_user_id", userId)
                .orderByDesc("created_at")
                .last("LIMIT 50"));
    }

    /** 工单详情（企业微信推送链接进入后按 id 打开）。 */
    public RepairTicket detail(Long id) {
        RepairTicket t = ticketMapper.selectById(id);
        if (t == null) throw new IllegalArgumentException("工单不存在");
        return t;
    }

    private String ticketLink(Long ticketId) {
        String base = publicBaseUrl == null ? "" : publicBaseUrl.replaceAll("/+$", "");
        return base + "/repair/tickets?ticketId=" + ticketId;
    }

    private String categoryLabel(String category) {
        if (category == null) return "其他";
        return switch (category) {
            case "ELE" -> "电气";
            case "WAT" -> "给排水";
            case "AIR" -> "空调";
            default -> "其他";
        };
    }

    private String joinNonBlank(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private String trimText(String value, int max) {
        if (value == null) return "";
        String clean = value.replace('\n', ' ').replace('\r', ' ').trim();
        return clean.length() <= max ? clean : clean.substring(0, max) + "…";
    }

    private String classify(List<RepairKeywordDict> hitKeywords) {
        // 按 category 统计，取最多的；危险词优先
        Map<String, Long> cats = hitKeywords.stream()
                .collect(Collectors.groupingBy(k -> k.getCategory() == null ? "OTH" : k.getCategory(), Collectors.counting()));
        return cats.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("OTH");
    }

    private String generateTicketNo(String category) {
        String date = LocalDateTime.now().format(NO_FMT);
        Long count = ticketMapper.selectCount(
                new QueryWrapper<RepairTicket>().likeRight("ticket_no", "RP-" + category + "-" + date));
        return String.format("RP-%s-%s-%03d", category, date, count + 1);
    }

    private List<String> matchDangerWords(String text) {
        List<RepairKeywordDict> danger = keywordDictMapper.selectList(
                new QueryWrapper<RepairKeywordDict>().eq("danger_flag", 1).eq("status", "ACTIVE"));
        return danger.stream().filter(k -> text.contains(k.getKeyword())).map(RepairKeywordDict::getKeyword).toList();
    }

    private List<RepairVideoRule> matchVideos(String text) {
        List<RepairVideoRule> rules = videoRuleMapper.selectList(
                new QueryWrapper<RepairVideoRule>().eq("enabled", 1).orderByAsc("sort"));
        return rules.stream().filter(r -> text.contains(r.getKeyword())).toList();
    }

    private Long detectDuplicate(Long stallId, String text) {
        if (stallId == null) return null;
        // 同铺位近 7 天未完结的工单
        List<RepairTicket> recent = ticketMapper.selectList(
                new QueryWrapper<RepairTicket>()
                        .eq("stall_id", stallId)
                        .ne("status", "closed")
                        .gt("created_at", LocalDateTime.now().minusDays(7)));
        return recent.stream().findFirst().map(RepairTicket::getId).orElse(null);
    }

    private void writeLog(RepairTicket t, String action, String from, String to,
                          Long userId, String userName, String note, List<String> photos) {
        RepairTicketLog l = new RepairTicketLog();
        l.setTicketId(t.getId());
        l.setAction(action);
        l.setFromStatus(from);
        l.setToStatus(to);
        l.setOperatorId(userId);
        l.setOperatorName(userName);
        l.setNote(note);
        l.setPhotoUrlsJson(toJson(photos));
        logMapper.insert(l);
    }

    private void writeLog(Long ticketId, String action, String from, String to,
                          Long userId, String userName, String note, List<String> photos) {
        writeLog(ticketMapper.selectById(ticketId), action, from, to, userId, userName, note, photos);
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return null;
        }
    }

    /** 分页查询工单列表。 */
    public Map<String, Object> list(String status, String keyword, int page, int size) {
        QueryWrapper<RepairTicket> qw = new QueryWrapper<>();
        if (status != null && !status.isEmpty()) qw.eq("status", status);
        if (keyword != null && !keyword.isEmpty()) {
            qw.and(w -> w.like("ticket_no", keyword)
                    .or().like("title", keyword)
                    .or().like("location_text", keyword));
        }
        qw.orderByDesc("created_at");
        Page<RepairTicket> p = ticketMapper.selectPage(new Page<>(page, size), qw);
        Map<String, Object> result = new HashMap<>();
        result.put("records", p.getRecords());
        result.put("total", p.getTotal());
        return result;
    }
}
