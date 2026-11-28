package com.wanyuecity.energy.repair.service.dto;

import lombok.Data;

import java.util.List;

/** 报修提交请求（公开扫码）。 */
@Data
public class RepairSubmitRequest {
    private Long stallId;
    private Long merchantId;
    private Long deptId;
    private String floorName;
    private String locationText;
    private Long customLocationId;
    private String submitSource;
    private String submitterName;
    private String submitterPhone;
    private String title;
    private String description;
    private List<String> photoUrls;
    /** 用户是否已确认危险警告 */
    private Boolean dangerAcknowledged;
}
