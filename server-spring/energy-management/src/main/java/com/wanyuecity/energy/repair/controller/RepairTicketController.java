package com.wanyuecity.energy.repair.controller;

import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.repair.service.RepairTicketService;
import com.wanyuecity.energy.repair.service.dto.RepairCloseRequest;
import com.wanyuecity.energy.repair.service.dto.RepairRejectRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 报修工单内部操作（需登录）。 */
@RestController
@RequestMapping("/api/v1/repair/tickets")
@RequiredArgsConstructor
public class RepairTicketController {

    private final RepairTicketService service;
    private final JdbcTemplate jdbcTemplate;

    // ============ 当前登录用户 ============

    /** 从 SecurityContext 取当前用户 ID（与 MerchantPowerCheckService 同模式）。 */
    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        Object principal = auth.getPrincipal();
        if (principal instanceof Map<?, ?> map) {
            Object id = map.get("userId");
            if (id instanceof Number n) return n.longValue();
            if (id != null) {
                try { return Long.valueOf(String.valueOf(id)); } catch (NumberFormatException ignored) {}
            }
        }
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT id FROM sys_user WHERE username = ?", Long.class, auth.getName());
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    private String currentUserName() {
        Long uid = currentUserId();
        if (uid == null) return "未知用户";
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT display_name FROM sys_user WHERE id = ?", String.class, uid);
        } catch (EmptyResultDataAccessException e) {
            return "员工" + uid;
        }
    }

    // ============ 工单操作 ============

    /** 工单列表（分页）。 */
    @GetMapping
    public ApiResponse<Map<String, Object>> list(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(status, keyword, page, size));
    }

    /** 抢单：设备班员工。 */
    @PostMapping("/{id}/claim")
    @PreAuthorize("hasAuthority('repair.claim')")
    public ApiResponse<Boolean> claim(@PathVariable Long id) {
        Long uid = currentUserId();
        String name = currentUserName();
        boolean ok = service.claim(id, uid, name);
        return ApiResponse.ok(ok);
    }

    /** 干部派单。 */
    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('repair.assign')")
    public ApiResponse<Void> assign(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long assigneeId = Long.valueOf(body.get("assigneeId").toString());
        String assigneeName = (String) body.get("assigneeName");
        service.assign(id, assigneeId, assigneeName, currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }

    /** 被指派人接单。 */
    @PostMapping("/{id}/accept")
    @PreAuthorize("hasAuthority('repair.accept')")
    public ApiResponse<Void> accept(@PathVariable Long id) {
        service.accept(id, currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }

    /** 开始处理。 */
    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('repair.accept')")
    public ApiResponse<Void> start(@PathVariable Long id) {
        service.start(id, currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }

    /** 到场签到。 */
    @PostMapping("/{id}/arrive")
    @PreAuthorize("hasAuthority('repair.accept')")
    public ApiResponse<Void> arrive(@PathVariable Long id) {
        service.arrive(id, currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }

    /** 驳回：退回待抢单池。 */
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('repair.reject')")
    public ApiResponse<Void> reject(@PathVariable Long id, @RequestBody(required = false) RepairRejectRequest req) {
        service.reject(id, req == null ? null : req.getReason(), currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }

    /** 完结。 */
    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('repair.close')")
    public ApiResponse<Void> close(@PathVariable Long id, @RequestBody RepairCloseRequest req) {
        service.close(id, req, currentUserId(), currentUserName());
        return ApiResponse.ok(null);
    }
}
