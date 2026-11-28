package com.wanyuecity.energy.repair.controller;

import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.repair.service.RepairTicketService;
import com.wanyuecity.energy.repair.service.dto.RepairCloseRequest;
import com.wanyuecity.energy.repair.service.dto.RepairSubmitRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 报修公开入口（扫码提交，免登录）。 */
@RestController
@RequestMapping("/api/v1/repair/public")
@RequiredArgsConstructor
public class RepairPublicController {

    private final RepairTicketService service;

    /** 提交前预检：返回匹配视频 + 危险关键词。 */
    @PostMapping("/pre-check")
    public ApiResponse<Map<String, Object>> preCheck(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.preCheck(body.get("title"), body.get("description")));
    }

    /** 提交工单。 */
    @PostMapping("/submit")
    public ApiResponse<Map<String, Object>> submit(@RequestBody RepairSubmitRequest req) {
        return ApiResponse.ok(service.submit(req, null, null));
    }
}
