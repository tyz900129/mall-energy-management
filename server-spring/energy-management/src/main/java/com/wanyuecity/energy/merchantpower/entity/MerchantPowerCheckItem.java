package com.wanyuecity.energy.merchantpower.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 单次用电检查中逐台设备的检查结果。 */
@Data
@TableName("merchant_power_check_item")
public class MerchantPowerCheckItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long checkId;
    private Long deviceId;
    private String deviceName;
    private String result;
    private String note;
    private String photoUrlsJson;
    private LocalDateTime createdAt;
}
