package com.wanyuecity.energy.repair.controller;

import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.repair.service.RepairBoardService;
import com.wanyuecity.energy.repair.service.RepairConfigService;
import com.wanyuecity.energy.repair.service.RepairTicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 报修公开信息入口（看板/进度/入口选项/预检）；提交需登录，见 RepairTicketController。 */
@RestController
@RequestMapping("/api/v1/repair/public")
@RequiredArgsConstructor
public class RepairPublicController {

    private final RepairTicketService service;
    private final RepairConfigService configService;
    private final RepairBoardService boardService;

    /** 排队看板：全部待维修单号 + 在岗维修工正在处理的单号（仅单号级信息）。 */
    @GetMapping("/board")
    public ApiResponse<Map<String, Object>> board() {
        return ApiResponse.ok(boardService.board());
    }

    /** 报修人查自己的进度：工单号 + 手机号后 4 位。 */
    @GetMapping("/track")
    public ApiResponse<Map<String, Object>> track(@RequestParam String ticketNo,
                                                  @RequestParam String phoneLast4) {
        return ApiResponse.ok(boardService.track(ticketNo, phoneLast4));
    }

    /** 通用入口选项：楼层 + 自定义位置（无铺位码人员使用）。 */
    @GetMapping("/entry-options")
    public ApiResponse<Map<String, Object>> entryOptions() {
        return ApiResponse.ok(configService.entryOptions());
    }

    /** 教学视频反馈：是否通过视频解决（true=已解决，不再报修）。 */
    @PostMapping("/video-feedback")
    public ApiResponse<Void> videoFeedback(@RequestBody Map<String, Object> body) {
        Object id = body.get("videoRuleId");
        configService.recordVideoFeedback(id == null ? null : Long.valueOf(String.valueOf(id)),
                Boolean.TRUE.equals(body.get("solved")) || "true".equals(String.valueOf(body.get("solved"))));
        return ApiResponse.ok(null);
    }

    /** 提交前预检：返回匹配视频 + 危险关键词。 */
    @PostMapping("/pre-check")
    public ApiResponse<Map<String, Object>> preCheck(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.preCheck(body.get("title"), body.get("description")));
    }

}
