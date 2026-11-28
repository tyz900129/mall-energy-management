package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.Data;

import java.util.List;

/** 单台设备的用电检查结果。 */
@Data
public class PowerCheckItemRequest {
    private Long deviceId;
    /** IN_USE / IDLE / ABNORMAL */
    private String result;
    private String note;
    private List<String> photoUrls;
}
