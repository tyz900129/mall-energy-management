package com.wanyuecity.energy.repair.service.dto;

import lombok.Data;

/** 驳回/挂起请求。 */
@Data
public class RepairRejectRequest {
    /** 驳回原因，可空。 */
    private String reason;
}
