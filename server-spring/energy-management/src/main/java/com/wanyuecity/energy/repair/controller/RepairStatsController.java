package com.wanyuecity.energy.repair.controller;

import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.repair.service.RepairStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 报修统计与作战室看板。 */
@RestController
@RequestMapping("/api/v1/repair")
@RequiredArgsConstructor
public class RepairStatsController {

    private final RepairStatsService statsService;

    /** 作战室看板：待抢单池 + 按员工分组的处理中列表。 */
    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard() {
        return ApiResponse.ok(statsService.dashboard());
    }

    @GetMapping("/stats/summary")
    public ApiResponse<Map<String, Object>> summary(@RequestParam(defaultValue = "day") String period,
                                                    @RequestParam(required = false) String date) {
        return ApiResponse.ok(statsService.summary(period, date));
    }

    @GetMapping("/stats/by-dept")
    public ApiResponse<List<Map<String, Object>>> byDept(@RequestParam(defaultValue = "day") String period,
                                                         @RequestParam(required = false) String date) {
        return ApiResponse.ok(statsService.byDept(period, date));
    }

    @GetMapping("/stats/by-floor")
    public ApiResponse<List<Map<String, Object>>> byFloor(@RequestParam(defaultValue = "day") String period,
                                                          @RequestParam(required = false) String date) {
        return ApiResponse.ok(statsService.byFloor(period, date));
    }

    @GetMapping("/stats/keyword-cloud")
    public ApiResponse<List<Map<String, Object>>> keywordCloud(@RequestParam(defaultValue = "day") String period,
                                                               @RequestParam(required = false) String date) {
        return ApiResponse.ok(statsService.keywordCloud(period, date));
    }

    @GetMapping("/stats/video-self-help")
    public ApiResponse<Map<String, Object>> videoSelfHelp(@RequestParam(defaultValue = "day") String period,
                                                          @RequestParam(required = false) String date) {
        return ApiResponse.ok(statsService.videoSelfHelp(period, date));
    }
}
