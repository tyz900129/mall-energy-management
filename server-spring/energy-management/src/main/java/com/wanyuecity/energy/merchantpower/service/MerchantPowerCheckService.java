package com.wanyuecity.energy.merchantpower.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.merchant.entity.Merchant;
import com.wanyuecity.energy.merchant.mapper.MerchantMapper;
import com.wanyuecity.energy.merchantpower.entity.MerchantPowerCheck;
import com.wanyuecity.energy.merchantpower.entity.MerchantPowerCheckItem;
import com.wanyuecity.energy.merchantpower.entity.MerchantPowerDevice;
import com.wanyuecity.energy.merchantpower.mapper.MerchantPowerCheckItemMapper;
import com.wanyuecity.energy.merchantpower.mapper.MerchantPowerCheckMapper;
import com.wanyuecity.energy.merchantpower.mapper.MerchantPowerDeviceMapper;
import com.wanyuecity.energy.merchantpower.service.dto.PowerCheckItemRequest;
import com.wanyuecity.energy.merchantpower.service.dto.PowerCheckRequest;
import com.wanyuecity.energy.operation.OperationFormImageService;
import com.wanyuecity.energy.qrinspection.entity.QrInspectionIssue;
import com.wanyuecity.energy.qrinspection.entity.QrInspectionPlanRound;
import com.wanyuecity.energy.qrinspection.mapper.QrInspectionIssueMapper;
import com.wanyuecity.energy.qrinspection.mapper.QrInspectionPlanRoundMapper;
import com.wanyuecity.energy.qrinspection.mapper.SysDepartmentWebhookMapper;
import com.wanyuecity.energy.notification.service.NotificationService;
import com.wanyuecity.energy.stall.entity.Stall;
import com.wanyuecity.energy.stall.mapper.StallMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 商户用电扫码检查：按铺位二维码定位当前商户，逐台记录设备状态；
 * 异常聚合为商管整改任务（复用 qr_inspection_issue 闭环）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantPowerCheckService {

    public static final String SCENE = "MERCHANT_POWER";
    private static final Set<String> RESULTS = Set.of("IN_USE", "IDLE", "ABNORMAL");
    private static final Pattern PHOTO_URL = Pattern.compile("^/api/v1/operations/form-images/[a-fA-F0-9]{32}$");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");

    private final MerchantPowerDeviceMapper deviceMapper;
    private final MerchantPowerCheckMapper checkMapper;
    private final MerchantPowerCheckItemMapper itemMapper;
    private final MerchantMapper merchantMapper;
    private final StallMapper stallMapper;
    private final QrInspectionIssueMapper issueMapper;
    private final QrInspectionPlanRoundMapper roundMapper;
    private final SysDepartmentWebhookMapper deptWebhookMapper;
    private final NotificationService notificationService;
    private final OperationFormImageService formImageService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper json;

    @Value("${energy.public-base-url:https://auto.apperload.com}")
    private String publicBaseUrl;

    // ======================== 读取 ========================

    public Map<String, Object> checkForm(String token) {
        Stall stall = stallByToken(token);
        if (stall.getCurrentMerchantId() == null) {
            throw BizException.badRequest("铺位未绑定商户，无法检查");
        }
        Merchant merchant = merchantMapper.selectById(stall.getCurrentMerchantId());
        if (merchant == null) {
            throw BizException.badRequest("铺位商户不存在");
        }
        if (!"ACTIVE".equals(merchant.getStatus())) {
            throw BizException.badRequest("商户已停用，无法检查");
        }
        List<MerchantPowerDevice> devices = activeDevices(merchant.getId(), stall.getId());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stallId", stall.getId());
        out.put("stallCode", stall.getStallCode());
        out.put("stallName", stall.getStallName());
        out.put("floorCode", stall.getFloorCode());
        out.put("floorName", stall.getFloorName());
        out.put("areaName", stall.getAreaName());
        out.put("merchantId", merchant.getId());
        out.put("merchantCode", merchant.getMerchantCode());
        out.put("merchantName", merchant.getMerchantName());
        out.put("contactName", merchant.getContactName());
        out.put("contactPhone", merchant.getContactPhone());
        Map<String, Object> manager = loadManager(stall.getId());
        out.put("managerName", manager.get("displayName"));
        out.put("managerPhone", manager.get("phone"));
        out.put("checkerId", currentUserId());
        out.put("checkerName", currentDisplayName());
        out.put("checkTime", LocalDateTime.now().format(MerchantPowerDeviceService.DATE_TIME));
        out.put("deviceCount", devices.size());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MerchantPowerDevice device : devices) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", device.getId());
            row.put("deviceName", device.getDeviceName());
            row.put("deviceType", device.getDeviceType());
            row.put("deviceTypeLabel", MerchantPowerDeviceService.deviceTypeLabel(device.getDeviceType()));
            row.put("brand", device.getBrand());
            row.put("model", device.getModel());
            row.put("ratedPowerKw", device.getRatedPowerKw());
            row.put("quantity", device.getQuantity());
            row.put("checkCycle", device.getCheckCycle());
            row.put("cycleLabel", MerchantPowerDeviceService.cycleLabel(device.getCheckCycle()));
            row.put("cycleDays", device.getCycleDays());
            row.put("lastCheckAt", device.getLastCheckAt() == null ? null
                    : device.getLastCheckAt().format(MerchantPowerDeviceService.DATE_TIME));
            row.put("nextCheckAt", device.getNextCheckAt() == null ? null
                    : device.getNextCheckAt().format(MerchantPowerDeviceService.DATE_TIME));
            rows.add(row);
        }
        out.put("devices", rows);
        return out;
    }

    public List<Map<String, Object>> dueStalls(Long planId) {
        if (planId != null) {
            Integer exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM qr_inspection_plan WHERE id = ? AND scene = ?",
                    Integer.class, planId, SCENE);
            if (exists == null || exists == 0) {
                throw BizException.badRequest("月检计划不存在");
            }
        }
        String sql = """
                SELECT s.id AS stall_id, s.stall_code, s.stall_name, s.floor_code, s.floor_name,
                       s.operation_qr_token,
                       m.id AS merchant_id, m.merchant_code, m.merchant_name,
                       COUNT(d.id) AS device_count,
                       SUM(CASE WHEN d.next_check_at IS NULL OR d.next_check_at <= NOW() THEN 1 ELSE 0 END) AS due_count,
                       MAX(d.last_check_at) AS last_check_at
                FROM merchant_power_device d
                JOIN stall s ON s.id = d.stall_id AND s.status <> 'DECOMMISSIONED'
                JOIN merchant m ON m.id = d.merchant_id AND m.status = 'ACTIVE'
                WHERE d.status = 'ACTIVE'
                GROUP BY s.id, s.stall_code, s.stall_name, s.floor_code, s.floor_name,
                         s.operation_qr_token, m.id, m.merchant_code, m.merchant_name
                HAVING SUM(CASE WHEN d.next_check_at IS NULL OR d.next_check_at <= NOW() THEN 1 ELSE 0 END) > 0
                ORDER BY s.floor_code, s.stall_code
                LIMIT 500
                """;
        return jdbcTemplate.query(sql, (rs, i) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("stallId", rs.getLong("stall_id"));
            row.put("stallCode", rs.getString("stall_code"));
            row.put("stallName", rs.getString("stall_name"));
            row.put("floorCode", rs.getString("floor_code"));
            row.put("floorName", rs.getString("floor_name"));
            row.put("token", rs.getString("operation_qr_token"));
            row.put("merchantId", rs.getLong("merchant_id"));
            row.put("merchantCode", rs.getString("merchant_code"));
            row.put("merchantName", rs.getString("merchant_name"));
            row.put("deviceCount", rs.getInt("device_count"));
            row.put("dueCount", rs.getInt("due_count"));
            java.sql.Timestamp last = rs.getTimestamp("last_check_at");
            row.put("lastCheckAt", last == null ? null
                    : last.toLocalDateTime().format(MerchantPowerDeviceService.DATE_TIME));
            row.put("planId", planId);
            return row;
        });
    }

    public Map<String, Object> uploadPhoto(String token, String fieldCode, MultipartFile file) {
        Stall stall = stallByToken(token);
        String code = StringUtils.hasText(fieldCode) ? fieldCode.trim() : "powerCheck";
        return formImageService.upload(stall.getOperationQrToken(), "POWER", code, file);
    }

    // ======================== 提交 ========================

    @Transactional
    public Map<String, Object> submit(String token, PowerCheckRequest request) {
        Stall stall = stallByToken(token);
        if (stall.getCurrentMerchantId() == null) {
            throw BizException.badRequest("铺位未绑定商户，无法检查");
        }
        Merchant merchant = merchantMapper.selectById(stall.getCurrentMerchantId());
        if (merchant == null) {
            throw BizException.badRequest("铺位商户不存在");
        }
        if (!"ACTIVE".equals(merchant.getStatus())) {
            throw BizException.badRequest("商户已停用，无法检查");
        }
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw BizException.badRequest("请逐台填写设备检查结果");
        }
        List<MerchantPowerDevice> devices = activeDevices(merchant.getId(), stall.getId());
        if (devices.isEmpty()) {
            throw BizException.badRequest("当前商户铺位没有在用设备，无需检查");
        }
        Map<Long, PowerCheckItemRequest> submitted = new HashMap<>();
        for (PowerCheckItemRequest item : request.getItems()) {
            if (item == null || item.getDeviceId() == null) {
                throw BizException.badRequest("检查设备不能为空");
            }
            String result = normalizeResult(item.getResult());
            if (result == null) {
                throw BizException.badRequest("设备检查结果不合法");
            }
            item.setResult(result);
            if (submitted.putIfAbsent(item.getDeviceId(), item) != null) {
                throw BizException.badRequest("同一设备重复提交");
            }
        }
        List<MerchantPowerDevice> missing = devices.stream()
                .filter(d -> !submitted.containsKey(d.getId()))
                .collect(Collectors.toList());
        if (!missing.isEmpty()) {
            String names = missing.stream().map(MerchantPowerDevice::getDeviceName)
                    .limit(3).collect(Collectors.joining("、"));
            throw BizException.badRequest("请完成全部设备检查，未填写：" + names
                    + (missing.size() > 3 ? " 等 " + missing.size() + " 台" : ""));
        }
        if (submitted.size() != devices.size()) {
            throw BizException.badRequest("检查设备与当前台账不一致，请刷新后重试");
        }

        List<String> allPhotos = new ArrayList<>();
        for (MerchantPowerDevice device : devices) {
            PowerCheckItemRequest item = submitted.get(device.getId());
            if ("ABNORMAL".equals(item.getResult()) && !StringUtils.hasText(item.getNote())) {
                throw BizException.badRequest("设备「" + device.getDeviceName() + "」标记异常，请填写说明");
            }
            if (item.getPhotoUrls() != null) {
                for (String url : item.getPhotoUrls()) {
                    if (!StringUtils.hasText(url) || !PHOTO_URL.matcher(url.trim()).matches()) {
                        throw BizException.badRequest("设备「" + device.getDeviceName() + "」照片地址不合法");
                    }
                    allPhotos.add(url.trim());
                }
            }
        }
        long abnormalCount = devices.stream()
                .filter(d -> "ABNORMAL".equals(submitted.get(d.getId()).getResult()))
                .count();
        if (abnormalCount > 0 && allPhotos.isEmpty()) {
            throw BizException.badRequest("存在异常设备，请至少上传一张现场照片");
        }

        LocalDateTime now = LocalDateTime.now();
        MerchantPowerCheck check = new MerchantPowerCheck();
        check.setCheckNo(nextCheckNo(now));
        check.setMerchantId(merchant.getId());
        check.setStallId(stall.getId());
        check.setPlanId(request.getPlanId());
        check.setPeriodKey(now.format(MONTH));
        check.setCheckType("MONTHLY");
        check.setCheckerId(currentUserId());
        check.setCheckerName(currentDisplayName());
        check.setCheckedAt(now);
        check.setResult(abnormalCount > 0 ? "ISSUE" : "PASS");
        check.setIssueCount((int) abnormalCount);
        check.setPhotoUrlsJson(writeJson(allPhotos));
        check.setRemark(trimToNull(request.getRemark(), 500));
        checkMapper.insert(check);

        Map<Long, String> photoJson = new HashMap<>();
        for (MerchantPowerDevice device : devices) {
            PowerCheckItemRequest item = submitted.get(device.getId());
            MerchantPowerCheckItem row = new MerchantPowerCheckItem();
            row.setCheckId(check.getId());
            row.setDeviceId(device.getId());
            row.setDeviceName(device.getDeviceName());
            row.setResult(item.getResult());
            row.setNote(trimToNull(item.getNote(), 500));
            row.setPhotoUrlsJson(writeJson(item.getPhotoUrls() == null ? List.of() : item.getPhotoUrls()));
            itemMapper.insert(row);
            photoJson.put(device.getId(), firstPhoto(item.getPhotoUrls()));

            device.setLastCheckAt(now);
            int days = device.getCycleDays() == null || device.getCycleDays() <= 0 ? 30 : device.getCycleDays();
            device.setNextCheckAt(now.plusDays(days));
            device.setUpdatedBy(check.getCheckerName());
            deviceMapper.updateById(device);
        }

        Long issueId = null;
        if (abnormalCount > 0) {
            List<MerchantPowerDevice> abnormalDevices = devices.stream()
                    .filter(d -> "ABNORMAL".equals(submitted.get(d.getId()).getResult()))
                    .collect(Collectors.toList());
            issueId = createIssueAndNotify(stall, merchant, check, abnormalDevices, submitted, photoJson);
        }
        updatePlanRound(request.getPlanId(), now);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("checkId", check.getId());
        out.put("checkNo", check.getCheckNo());
        out.put("result", check.getResult());
        out.put("issueCount", check.getIssueCount());
        out.put("issueId", issueId);
        out.put("checkedAt", now.format(MerchantPowerDeviceService.DATE_TIME));
        return out;
    }

    // ======================== 内部 ========================

    private Stall stallByToken(String token) {
        if (!StringUtils.hasText(token)) {
            throw BizException.badRequest("铺位二维码无效");
        }
        Stall stall = stallMapper.selectOne(new LambdaQueryWrapper<Stall>()
                .eq(Stall::getOperationQrToken, token.trim())
                .last("LIMIT 1"));
        if (stall == null || "DECOMMISSIONED".equals(stall.getStatus())) {
            throw BizException.badRequest("铺位二维码无效");
        }
        return stall;
    }

    private List<MerchantPowerDevice> activeDevices(Long merchantId, Long stallId) {
        return deviceMapper.selectList(new LambdaQueryWrapper<MerchantPowerDevice>()
                .eq(MerchantPowerDevice::getMerchantId, merchantId)
                .eq(MerchantPowerDevice::getStallId, stallId)
                .eq(MerchantPowerDevice::getStatus, "ACTIVE")
                .orderByAsc(MerchantPowerDevice::getDeviceType)
                .orderByAsc(MerchantPowerDevice::getId));
    }

    private Map<String, Object> loadManager(Long stallId) {
        Map<String, Object> out = new HashMap<>();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT r.responsible_user_id, u.display_name, COALESCE(r.contact_phone, u.phone) AS phone,
                           u.department_id
                    FROM operation_merchant_responsibility r
                    LEFT JOIN sys_user u ON u.id = r.responsible_user_id
                    WHERE r.stall_id = ? AND r.status = 'ACTIVE'
                    ORDER BY r.id DESC LIMIT 1
                    """, stallId);
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.get(0);
                out.put("responsibleUserId", row.get("responsible_user_id"));
                out.put("displayName", row.get("display_name"));
                out.put("phone", row.get("phone"));
                out.put("departmentId", row.get("department_id"));
            }
        } catch (RuntimeException ex) {
            log.warn("load merchant manager failed stallId={}", stallId);
        }
        return out;
    }

    private String normalizeResult(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String result = value.trim().toUpperCase(Locale.ROOT);
        return RESULTS.contains(result) ? result : null;
    }

    private String nextCheckNo(LocalDateTime now) {
        return "MPC" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 1000);
    }

    /** 异常按铺位聚合生成一条商管整改任务，并推送责任处室群。 */
    private Long createIssueAndNotify(Stall stall, Merchant merchant, MerchantPowerCheck check,
                                      List<MerchantPowerDevice> abnormalDevices,
                                      Map<Long, PowerCheckItemRequest> submitted,
                                      Map<Long, String> photoJson) {
        Map<String, Object> dept = resolveResponsibleDept(stall);
        if (dept == null) {
            log.warn("merchant power issue skipped: no responsible operation dept stallId={}", stall.getId());
            return null;
        }
        Long deptId = ((Number) dept.get("id")).longValue();
        String deptCode = String.valueOf(dept.get("code"));
        String deptName = String.valueOf(dept.get("name"));

        List<Map<String, Object>> items = new ArrayList<>();
        for (MerchantPowerDevice device : abnormalDevices) {
            PowerCheckItemRequest item = submitted.get(device.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fieldCode", "device_" + device.getId());
            row.put("fieldLabel", device.getDeviceName());
            row.put("category", "用电安全");
            row.put("answer", item.getNote());
            row.put("abnormalValue", "异常");
            row.put("photoUrl", photoJson.get(device.getId()));
            items.add(row);
        }
        QrInspectionIssue issue = new QrInspectionIssue();
        issue.setRecordId(null);
        issue.setTaskId(null);
        issue.setDepartmentId(deptId);
        issue.setDeptCode(deptCode);
        issue.setDeptName(deptName);
        issue.setStallId(stall.getId());
        issue.setMerchantId(merchant.getId());
        issue.setSourceType(SCENE);
        issue.setSourceId(check.getId());
        issue.setSummaryText("商户用电检查异常 " + abnormalDevices.size() + " 台（用电安全）");
        issue.setItemsJson(writeJson(items));
        issue.setAccessToken(randomToken());
        issue.setDeadlineAt(LocalDateTime.now().plusHours(24));
        issue.setStatus("PENDING");
        issueMapper.insert(issue);

        try {
            List<Long> configIds = filterByEvent(deptWebhookMapper.primaryConfigIdsOfDept(deptId), "QR_INSPECTION_ISSUE");
            if (!configIds.isEmpty()) {
                notificationService.sendToConfigs(configIds, "QR_INSPECTION_ISSUE",
                        buildIssueMessage(issue, stall, merchant, check, abnormalDevices, submitted));
            }
        } catch (RuntimeException ex) {
            log.error("merchant power issue notify failed checkId={}", check.getId(), ex);
        }
        return issue.getId();
    }

    private Map<String, Object> resolveResponsibleDept(Stall stall) {
        try {
            if (StringUtils.hasText(stall.getFloorCode())) {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                        SELECT d.id, d.code, d.name
                        FROM sys_department d
                        JOIN ops_patrol_dept_floor f ON f.dept_id = d.ops_dept_id
                        WHERE f.floor_code = ? AND d.dept_group = 'OPERATION' AND d.enabled = 1
                        ORDER BY d.id LIMIT 1
                        """, stall.getFloorCode());
                if (!rows.isEmpty()) {
                    return rows.get(0);
                }
            }
            // 回退：铺位责任商管所属部门
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT d.id, d.code, d.name
                    FROM operation_merchant_responsibility r
                    JOIN sys_user u ON u.id = r.responsible_user_id
                    JOIN sys_department d ON d.id = u.department_id
                    WHERE r.stall_id = ? AND r.status = 'ACTIVE' AND d.enabled = 1
                    ORDER BY r.id DESC LIMIT 1
                    """, stall.getId());
            if (!rows.isEmpty()) {
                return rows.get(0);
            }
            rows = jdbcTemplate.queryForList("""
                    SELECT d.id, d.code, d.name FROM sys_department d
                    WHERE d.dept_group = 'OPERATION' AND d.enabled = 1
                    ORDER BY d.id LIMIT 1
                    """);
            return rows.isEmpty() ? null : rows.get(0);
        } catch (RuntimeException ex) {
            log.warn("resolve responsible dept failed stallId={}", stall.getId());
            return null;
        }
    }

    private List<Long> filterByEvent(List<Long> configIds, String event) {
        if (configIds == null || configIds.isEmpty()) {
            return List.of();
        }
        String placeholders = configIds.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>();
        args.add("%" + event + "%");
        args.addAll(configIds);
        return jdbcTemplate.query("SELECT id FROM webhook_config WHERE enabled = 1 AND event_types LIKE ? AND id IN ("
                        + placeholders + ")", (rs, i) -> rs.getLong("id"), args.toArray());
    }

    private String buildIssueMessage(QrInspectionIssue issue, Stall stall, Merchant merchant,
                                     MerchantPowerCheck check, List<MerchantPowerDevice> abnormalDevices,
                                     Map<Long, PowerCheckItemRequest> submitted) {
        StringBuilder b = new StringBuilder("### ⚡ 商户用电检查异常整改\n\n");
        b.append("**铺位**：").append(stall.getStallCode());
        if (StringUtils.hasText(stall.getStallName())) {
            b.append(" ").append(stall.getStallName());
        }
        b.append("\n**商户**：").append(merchant.getMerchantCode()).append(" ")
                .append(merchant.getMerchantName()).append("\n");
        b.append("**检查人**：").append(check.getCheckerName()).append("\n");
        b.append("**检查时间**：").append(check.getCheckedAt().format(MerchantPowerDeviceService.DATE_TIME)).append("\n");
        b.append("**异常设备**：").append(abnormalDevices.size()).append(" 台\n\n");
        int max = Math.min(abnormalDevices.size(), 10);
        for (int i = 0; i < max; i++) {
            MerchantPowerDevice device = abnormalDevices.get(i);
            PowerCheckItemRequest item = submitted.get(device.getId());
            b.append(i + 1).append(". **").append(device.getDeviceName()).append("**：")
                    .append(item.getNote()).append("\n");
        }
        if (abnormalDevices.size() > max) {
            b.append("> 另有 ").append(abnormalDevices.size() - max).append(" 台，请进入整改页查看。\n");
        }
        b.append("\n**截止**：").append(issue.getDeadlineAt().format(MerchantPowerDeviceService.DATE_TIME));
        b.append("\n\n[👉 点击提交整改](").append(baseUrl()).append("/warehouse/rectify/")
                .append(issue.getAccessToken()).append(")");
        return b.toString();
    }

    private void updatePlanRound(Long planId, LocalDateTime now) {
        if (planId == null) {
            return;
        }
        try {
            QrInspectionPlanRound round = roundMapper.firstPending(planId);
            if (round == null) {
                round = roundMapper.latest(planId);
            }
            if (round == null) {
                return;
            }
            round.setRecordCount((round.getRecordCount() == null ? 0 : round.getRecordCount()) + 1);
            if ("PENDING".equals(round.getStatus())) {
                round.setStatus("COMPLETED");
                round.setCompletedAt(now);
            }
            roundMapper.updateById(round);
        } catch (RuntimeException ex) {
            log.warn("update merchant power plan round failed planId={}", planId);
        }
    }

    private String baseUrl() {
        return publicBaseUrl == null ? "" : publicBaseUrl.replaceAll("/+$", "");
    }

    private String randomToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String firstPhoto(List<String> urls) {
        if (urls == null) {
            return null;
        }
        for (String url : urls) {
            if (StringUtils.hasText(url)) {
                return url.trim();
            }
        }
        return null;
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private String trimToNull(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String text = value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Map<?, ?> map) {
            Object id = map.get("userId");
            if (id instanceof Number number) {
                return number.longValue();
            }
            if (id != null) {
                try {
                    return Long.valueOf(String.valueOf(id));
                } catch (NumberFormatException ignored) {
                    // 继续按用户名查找
                }
            }
        }
        try {
            return jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = ?",
                    Long.class, authentication.getName());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String currentDisplayName() {
        Long userId = currentUserId();
        if (userId != null) {
            try {
                String name = jdbcTemplate.queryForObject("SELECT display_name FROM sys_user WHERE id = ?",
                        String.class, userId);
                if (StringUtils.hasText(name)) {
                    return name;
                }
            } catch (RuntimeException ignored) {
                // 回退
            }
        }
        return "系统";
    }
}
