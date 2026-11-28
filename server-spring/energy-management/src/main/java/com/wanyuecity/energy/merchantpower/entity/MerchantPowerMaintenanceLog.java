package com.wanyuecity.energy.merchantpower.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 设备维护记录，随设备台账保留。 */
@Data
@TableName("merchant_power_maintenance_log")
public class MerchantPowerMaintenanceLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private Long merchantId;
    private Long stallId;
    private String logType;
    private LocalDateTime maintainedAt;
    private String maintainer;
    private String content;
    private String photoUrlsJson;
    private LocalDateTime createdAt;
}
