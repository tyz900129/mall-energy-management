package com.wanyuecity.energy.merchantpower.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.merchant.entity.Merchant;
import com.wanyuecity.energy.merchant.mapper.MerchantMapper;
import com.wanyuecity.energy.merchantpower.entity.MerchantPowerDevice;
import com.wanyuecity.energy.merchantpower.mapper.MerchantPowerDeviceMapper;
import com.wanyuecity.energy.merchantpower.service.dto.MerchantContactRequest;
import com.wanyuecity.energy.merchantpower.service.dto.MerchantOption;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceRequest;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceView;
import com.wanyuecity.energy.merchantpower.service.dto.StallOption;
import com.wanyuecity.energy.stall.entity.Stall;
import com.wanyuecity.energy.stall.mapper.StallMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商户用电设备台账。
 * 台账维度 = 商户 + 铺位；同一商户多铺位分别建账，两铺位合并经营时可分别录入。
 */
@Service
@RequiredArgsConstructor
public class MerchantPowerDeviceService {

    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ARCHIVED = "ARCHIVED";

    private final MerchantPowerDeviceMapper deviceMapper;
    private final MerchantMapper merchantMapper;
    private final StallMapper stallMapper;
    private final JdbcTemplate jdbcTemplate;

    public Page<PowerDeviceView> page(String keyword, Long merchantId, Long stallId, String deviceType,
                                      String status, Boolean dueSoon, int pageNum, int pageSize) {
        Page<MerchantPowerDevice> page = deviceMapper.selectPage(
                new Page<>(Math.max(pageNum, 1), Math.min(Math.max(pageSize, 1), 200)),
                buildQuery(keyword, merchantId, stallId, deviceType, status, dueSoon));
        Page<PowerDeviceView> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toViews(page.getRecords()));
        return result;
    }

    public List<PowerDeviceView> listForExport(String keyword, Long merchantId, Long stallId, String deviceType,
                                               String status, Boolean dueSoon) {
        List<MerchantPowerDevice> rows = deviceMapper.selectList(
                buildQuery(keyword, merchantId, stallId, deviceType, status, dueSoon).last("LIMIT 10000"));
        return toViews(rows);
    }

    public PowerDeviceView detail(Long id) {
        MerchantPowerDevice device = deviceMapper.selectById(id);
        if (device == null) {
            throw new BizException("设备不存在");
        }
        return toViews(List.of(device)).get(0);
    }

    @Transactional
    public Long create(PowerDeviceRequest request) {
        MerchantPowerDevice device = new MerchantPowerDevice();
        applyRequest(device, request, true);
        device.setStatus(STATUS_ACTIVE);
        device.setCreatedBy(currentDisplayName());
        device.setUpdatedBy(device.getCreatedBy());
        deviceMapper.insert(device);
        return device.getId();
    }

    @Transactional
    public void update(Long id, PowerDeviceRequest request) {
        MerchantPowerDevice device = deviceMapper.selectById(id);
        if (device == null) {
            throw new BizException("设备不存在");
        }
        applyRequest(device, request, false);
        device.setUpdatedBy(currentDisplayName());
        deviceMapper.updateById(device);
    }

    @Transactional
    public void archive(Long id, String reason) {
        MerchantPowerDevice device = deviceMapper.selectById(id);
        if (device == null) {
            throw new BizException("设备不存在");
        }
        if (STATUS_ARCHIVED.equals(device.getStatus())) {
            return;
        }
        device.setStatus(STATUS_ARCHIVED);
        device.setArchivedAt(LocalDateTime.now());
        device.setArchiveReason(StringUtils.hasText(reason) ? reason.trim() : "手动归档");
        device.setUpdatedBy(currentDisplayName());
        deviceMapper.updateById(device);
    }

    /** Excel 导入专用：按商户 + 铺位 + 名称 + ACTIVE 业务键 upsert，返回 true 表示新增。 */
    @Transactional
    public boolean upsertByImport(PowerDeviceRequest request) {
        MerchantPowerDevice existing = deviceMapper.selectOne(new LambdaQueryWrapper<MerchantPowerDevice>()
                .eq(MerchantPowerDevice::getMerchantId, request.getMerchantId())
                .eq(MerchantPowerDevice::getStallId, request.getStallId())
                .eq(MerchantPowerDevice::getDeviceName, request.getDeviceName().trim())
                .eq(MerchantPowerDevice::getStatus, STATUS_ACTIVE)
                .last("LIMIT 1"));
        if (existing == null) {
            create(request);
            return true;
        }
        request.setMerchantId(existing.getMerchantId());
        request.setStallId(existing.getStallId());
        update(existing.getId(), request);
        return false;
    }

    public List<MerchantOption> merchantOptions(String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.merchant_code, m.merchant_name, m.contact_name, m.contact_phone,
                       (SELECT COUNT(*) FROM stall s WHERE s.current_merchant_id = m.id AND s.status <> 'DECOMMISSIONED') AS stall_count
                FROM merchant m
                WHERE m.status = 'ACTIVE'
                """);
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (m.merchant_code LIKE ? OR m.merchant_name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        sql.append(" ORDER BY m.merchant_code LIMIT 200");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> {
            MerchantOption option = new MerchantOption();
            option.setId(rs.getLong("id"));
            option.setMerchantCode(rs.getString("merchant_code"));
            option.setMerchantName(rs.getString("merchant_name"));
            option.setContactName(rs.getString("contact_name"));
            option.setContactPhone(rs.getString("contact_phone"));
            option.setStallCount(rs.getInt("stall_count"));
            return option;
        }, args.toArray());
    }

    public List<StallOption> stallOptions(Long merchantId) {
        return jdbcTemplate.query("""
                SELECT id, stall_code, stall_name, floor_name, current_merchant_id
                FROM stall
                WHERE current_merchant_id = ? AND status <> 'DECOMMISSIONED'
                ORDER BY floor_code, stall_code
                """, (rs, i) -> {
            StallOption option = new StallOption();
            option.setId(rs.getLong("id"));
            option.setStallCode(rs.getString("stall_code"));
            option.setStallName(rs.getString("stall_name"));
            option.setFloorName(rs.getString("floor_name"));
            option.setMerchantBound(rs.getObject("current_merchant_id") != null);
            return option;
        }, merchantId);
    }

    @Transactional
    public void updateContact(Long merchantId, MerchantContactRequest request) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new BizException("商户不存在");
        }
        ensureContactPermission(merchantId);
        merchant.setContactName(StringUtils.hasText(request.getContactName()) ? request.getContactName().trim() : null);
        merchant.setContactPhone(StringUtils.hasText(request.getContactPhone()) ? request.getContactPhone().trim() : null);
        merchantMapper.updateById(merchant);
    }

    /** 铺位换商户时归档旧商户在该铺位的在用设备。 */
    @Transactional
    public int archiveByMerchantAndStall(Long merchantId, Long stallId, String reason) {
        if (merchantId == null || stallId == null) {
            return 0;
        }
        return jdbcTemplate.update("""
                UPDATE merchant_power_device
                SET status = 'ARCHIVED', archived_at = NOW(3), archive_reason = ?, updated_by = '系统', updated_at = NOW(3)
                WHERE merchant_id = ? AND stall_id = ? AND status = 'ACTIVE'
                """, reason, merchantId, stallId);
    }

    /** 商户停用或撤柜时归档其全部在用设备。 */
    @Transactional
    public int archiveByMerchant(Long merchantId, String reason) {
        if (merchantId == null) {
            return 0;
        }
        return jdbcTemplate.update("""
                UPDATE merchant_power_device
                SET status = 'ARCHIVED', archived_at = NOW(3), archive_reason = ?, updated_by = '系统', updated_at = NOW(3)
                WHERE merchant_id = ? AND status = 'ACTIVE'
                """, reason, merchantId);
    }

    private LambdaQueryWrapper<MerchantPowerDevice> buildQuery(String keyword, Long merchantId, Long stallId,
                                                               String deviceType, String status, Boolean dueSoon) {
        LambdaQueryWrapper<MerchantPowerDevice> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status)) {
            query.eq(MerchantPowerDevice::getStatus, status.trim().toUpperCase(Locale.ROOT));
        } else if (!StringUtils.hasText(status)) {
            query.eq(MerchantPowerDevice::getStatus, STATUS_ACTIVE);
        }
        if (merchantId != null) {
            query.eq(MerchantPowerDevice::getMerchantId, merchantId);
        }
        if (stallId != null) {
            query.eq(MerchantPowerDevice::getStallId, stallId);
        }
        if (StringUtils.hasText(deviceType)) {
            query.eq(MerchantPowerDevice::getDeviceType, deviceType.trim().toUpperCase(Locale.ROOT));
        }
        if (Boolean.TRUE.equals(dueSoon)) {
            query.isNotNull(MerchantPowerDevice::getNextCheckAt)
                    .le(MerchantPowerDevice::getNextCheckAt, LocalDateTime.now().plusDays(30));
        }
        if (StringUtils.hasText(keyword)) {
            String like = "%" + keyword.trim() + "%";
            List<Long> merchantIds = jdbcTemplate.queryForList(
                    "SELECT id FROM merchant WHERE merchant_code LIKE ? OR merchant_name LIKE ? LIMIT 500",
                    Long.class, like, like);
            List<Long> stallIds = jdbcTemplate.queryForList(
                    "SELECT id FROM stall WHERE stall_code LIKE ? OR stall_name LIKE ? LIMIT 500",
                    Long.class, like, like);
            query.and(w -> {
                w.like(MerchantPowerDevice::getDeviceName, keyword.trim());
                if (!merchantIds.isEmpty()) {
                    w.or().in(MerchantPowerDevice::getMerchantId, merchantIds);
                }
                if (!stallIds.isEmpty()) {
                    w.or().in(MerchantPowerDevice::getStallId, stallIds);
                }
            });
        }
        query.orderByAsc(MerchantPowerDevice::getStatus)
                .orderByAsc(MerchantPowerDevice::getNextCheckAt)
                .orderByDesc(MerchantPowerDevice::getId);
        return query;
    }

    private void applyRequest(MerchantPowerDevice device, PowerDeviceRequest request, boolean creating) {
        Merchant merchant = merchantMapper.selectById(request.getMerchantId());
        if (merchant == null) {
            throw new BizException("商户不存在");
        }
        if (!"ACTIVE".equals(merchant.getStatus())) {
            throw new BizException("商户当前不是经营状态，不能新增设备");
        }
        Stall stall = stallMapper.selectById(request.getStallId());
        if (stall == null) {
            throw new BizException("铺位不存在");
        }
        if (stall.getCurrentMerchantId() != null && !stall.getCurrentMerchantId().equals(request.getMerchantId())) {
            throw new BizException("铺位当前商户与所选商户不一致：" + stall.getStallCode());
        }
        if (!creating && (!Objects.equals(device.getMerchantId(), request.getMerchantId())
                || !Objects.equals(device.getStallId(), request.getStallId()))) {
            throw new BizException("不支持直接更换商户或铺位，请归档后重新录入");
        }

        String name = request.getDeviceName() == null ? "" : request.getDeviceName().trim();
        if (name.isEmpty()) {
            throw new BizException("请填写设备名称");
        }
        Long duplicate = deviceMapper.selectCount(new LambdaQueryWrapper<MerchantPowerDevice>()
                .eq(MerchantPowerDevice::getMerchantId, request.getMerchantId())
                .eq(MerchantPowerDevice::getStallId, request.getStallId())
                .eq(MerchantPowerDevice::getDeviceName, name)
                .eq(MerchantPowerDevice::getStatus, STATUS_ACTIVE)
                .ne(!creating && device.getId() != null, MerchantPowerDevice::getId, device.getId()));
        if (duplicate != null && duplicate > 0) {
            throw new BizException("该铺位已存在同名在用设备：" + name);
        }

        String cycle = normalizeCycle(request.getCheckCycle());
        int cycleDays = resolveCycleDays(cycle, request.getCycleDays());
        LocalDateTime lastCheckAt = parseDateTime(request.getLastCheckAt());
        LocalDateTime nextCheckAt = parseDateTime(request.getNextCheckAt());
        if (nextCheckAt == null) {
            LocalDateTime base = lastCheckAt != null ? lastCheckAt : LocalDateTime.now();
            nextCheckAt = base.plusDays(cycleDays);
        }

        device.setMerchantId(request.getMerchantId());
        device.setStallId(request.getStallId());
        device.setDeviceName(name);
        device.setDeviceType(normalizeDeviceType(request.getDeviceType()));
        device.setBrand(trimToNull(request.getBrand()));
        device.setModel(trimToNull(request.getModel()));
        device.setRatedPowerKw(request.getRatedPowerKw());
        device.setQuantity(request.getQuantity() == null ? 1 : request.getQuantity());
        device.setCheckCycle(cycle);
        device.setCycleDays(cycleDays);
        device.setLastCheckAt(lastCheckAt);
        device.setNextCheckAt(nextCheckAt);
        device.setRemark(trimToNull(request.getRemark()));
    }

    public static String normalizeCycle(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "MONTHLY";
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "MONTHLY", "月检", "每月", "每月检查" -> "MONTHLY";
            case "QUARTERLY", "季检", "每季", "季度检查" -> "QUARTERLY";
            case "HALF_YEARLY", "HALFYEARLY", "半年检", "半年" -> "HALF_YEARLY";
            case "YEARLY", "年检", "每年" -> "YEARLY";
            case "CUSTOM", "自定义" -> "CUSTOM";
            default -> throw new BizException("检查周期不合法：" + raw);
        };
    }

    public static int resolveCycleDays(String cycle, Integer customDays) {
        return switch (cycle) {
            case "MONTHLY" -> 30;
            case "QUARTERLY" -> 90;
            case "HALF_YEARLY" -> 180;
            case "YEARLY" -> 365;
            case "CUSTOM" -> {
                if (customDays == null || customDays < 1 || customDays > 3650) {
                    throw new BizException("自定义检查周期需填写 1-3650 天");
                }
                yield customDays;
            }
            default -> 30;
        };
    }

    public static String normalizeDeviceType(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "OTHER";
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "LIGHTING", "照明", "照明设备" -> "LIGHTING";
            case "AC", "空调", "空调设备" -> "AC";
            case "REFRIGERATION", "冷藏", "冷冻", "冷藏冷冻" -> "REFRIGERATION";
            case "COOKING", "加工", "烹饪", "加工设备" -> "COOKING";
            case "DISPLAY", "展示", "展示设备" -> "DISPLAY";
            case "OTHER", "其他" -> "OTHER";
            default -> "OTHER";
        };
    }

    public static LocalDateTime parseDateTime(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String value = raw.trim();
        try {
            if (value.length() <= 10) {
                return java.time.LocalDate.parse(value, DATE).atStartOfDay();
            }
            return LocalDateTime.parse(value.replace('T', ' '), DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new BizException("时间格式应为 yyyy-MM-dd HH:mm:ss 或 yyyy-MM-dd：" + raw);
        }
    }

    public static String formatDateTime(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }

    private List<PowerDeviceView> toViews(List<MerchantPowerDevice> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Set<Long> merchantIds = rows.stream().map(MerchantPowerDevice::getMerchantId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> stallIds = rows.stream().map(MerchantPowerDevice::getStallId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Merchant> merchants = merchantIds.isEmpty() ? Map.of()
                : merchantMapper.selectBatchIds(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, m -> m));
        Map<Long, Stall> stalls = stallIds.isEmpty() ? Map.of()
                : stallMapper.selectBatchIds(stallIds).stream()
                .collect(Collectors.toMap(Stall::getId, s -> s));
        Map<Long, Object[]> managers = loadManagers(stallIds);

        List<PowerDeviceView> views = new ArrayList<>(rows.size());
        for (MerchantPowerDevice row : rows) {
            PowerDeviceView view = new PowerDeviceView();
            view.setId(row.getId());
            view.setMerchantId(row.getMerchantId());
            view.setStallId(row.getStallId());
            Merchant merchant = merchants.get(row.getMerchantId());
            if (merchant != null) {
                view.setMerchantCode(merchant.getMerchantCode());
                view.setMerchantName(merchant.getMerchantName());
                view.setContactName(merchant.getContactName());
                view.setContactPhone(merchant.getContactPhone());
            }
            Stall stall = stalls.get(row.getStallId());
            if (stall != null) {
                view.setStallCode(stall.getStallCode());
                view.setStallName(stall.getStallName());
                view.setFloorName(stall.getFloorName());
            }
            Object[] manager = managers.get(row.getStallId());
            if (manager != null) {
                view.setManagerUserId(((Number) manager[0]).longValue());
                view.setManagerName((String) manager[1]);
                view.setManagerPhone((String) manager[2]);
            }
            view.setDeviceName(row.getDeviceName());
            view.setDeviceType(row.getDeviceType());
            view.setDeviceTypeLabel(deviceTypeLabel(row.getDeviceType()));
            view.setBrand(row.getBrand());
            view.setModel(row.getModel());
            view.setRatedPowerKw(row.getRatedPowerKw());
            view.setQuantity(row.getQuantity());
            if (row.getRatedPowerKw() != null && row.getQuantity() != null) {
                view.setTotalPowerKw(row.getRatedPowerKw()
                        .multiply(BigDecimal.valueOf(row.getQuantity())).setScale(3, RoundingMode.HALF_UP));
            }
            view.setCheckCycle(row.getCheckCycle());
            view.setCheckCycleLabel(cycleLabel(row.getCheckCycle()));
            view.setCycleDays(row.getCycleDays());
            view.setLastCheckAt(formatDateTime(row.getLastCheckAt()));
            view.setNextCheckAt(formatDateTime(row.getNextCheckAt()));
            view.setStatus(row.getStatus());
            view.setArchivedAt(formatDateTime(row.getArchivedAt()));
            view.setArchiveReason(row.getArchiveReason());
            view.setRemark(row.getRemark());
            view.setCreatedBy(row.getCreatedBy());
            view.setUpdatedBy(row.getUpdatedBy());
            view.setCreatedAt(formatDateTime(row.getCreatedAt()));
            view.setUpdatedAt(formatDateTime(row.getUpdatedAt()));
            views.add(view);
        }
        return views;
    }

    private Map<Long, Object[]> loadManagers(Collection<Long> stallIds) {
        if (stallIds == null || stallIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = stallIds.stream().map(id -> "?").collect(Collectors.joining(","));
        String sql = """
                SELECT r.stall_id, r.responsible_user_id, u.display_name, r.contact_phone
                FROM operation_merchant_responsibility r
                LEFT JOIN sys_user u ON u.id = r.responsible_user_id
                WHERE r.status = 'ACTIVE' AND r.stall_id IN (%s)
                """.formatted(placeholders);
        Map<Long, Object[]> result = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            result.put(rs.getLong("stall_id"), new Object[]{
                    rs.getLong("responsible_user_id"),
                    rs.getString("display_name"),
                    rs.getString("contact_phone")
            });
        }, stallIds.toArray());
        return result;
    }

    public static String deviceTypeLabel(String type) {
        if (type == null) {
            return "其他";
        }
        return switch (type) {
            case "LIGHTING" -> "照明";
            case "AC" -> "空调";
            case "REFRIGERATION" -> "冷藏冷冻";
            case "COOKING" -> "加工设备";
            case "DISPLAY" -> "展示设备";
            default -> "其他";
        };
    }

    public static String cycleLabel(String cycle) {
        if (cycle == null) {
            return "月检";
        }
        return switch (cycle) {
            case "QUARTERLY" -> "季检";
            case "HALF_YEARLY" -> "半年检";
            case "YEARLY" -> "年检";
            case "CUSTOM" -> "自定义";
            default -> "月检";
        };
    }

    private void ensureContactPermission(Long merchantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw BizException.unauthorized("未登录");
        }
        Long userId = currentUserId();
        if (userId == null) {
            throw BizException.forbidden("无法识别当前用户");
        }
        boolean direct = authentication.getAuthorities().stream()
                .anyMatch(a -> "merchant.power.manage".equals(a.getAuthority())
                        || "merchant.power.contact.manage".equals(a.getAuthority()));
        if (direct) {
            return;
        }
        // 数据范围判断用角色：管理员或持有台账维护权限的角色可维护任意商户联系人
        Integer adminOrManager = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_role ur
                JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ? AND r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ')
                """, Integer.class, userId);
        if (adminOrManager != null && adminOrManager > 0) {
            return;
        }
        Integer responsible = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM operation_merchant_responsibility r
                JOIN stall s ON s.id = r.stall_id
                WHERE r.responsible_user_id = ? AND r.status = 'ACTIVE' AND s.current_merchant_id = ?
                """, Integer.class, userId, merchantId);
        if (responsible == null || responsible == 0) {
            throw BizException.forbidden("仅该商户的责任商管可维护负责人信息");
        }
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
        } catch (RuntimeException e) {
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
                // 回退到系统占位
            }
        }
        return "系统";
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
