package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.Data;

import java.util.List;

/** 商户用电检查提交。 */
@Data
public class PowerCheckRequest {
    private Long planId;
    private String remark;
    private List<PowerCheckItemRequest> items;
}
