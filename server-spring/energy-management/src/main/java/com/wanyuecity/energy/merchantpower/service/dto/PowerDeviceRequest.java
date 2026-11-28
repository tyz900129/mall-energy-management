package com.wanyuecity.energy.merchantpower.service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PowerDeviceRequest {

    @NotNull(message = "请选择商户")
    private Long merchantId;

    @NotNull(message = "请选择铺位")
    private Long stallId;

    @NotBlank(message = "请填写设备名称")
    @Size(max = 128, message = "设备名称不能超过128个字符")
    private String deviceName;

    private String deviceType;

    @Size(max = 64, message = "品牌不能超过64个字符")
    private String brand;

    @Size(max = 64, message = "型号不能超过64个字符")
    private String model;

    @DecimalMin(value = "0", message = "额定功率不能为负数")
    private BigDecimal ratedPowerKw;

    @Min(value = 1, message = "数量至少为1")
    private Integer quantity;

    /** MONTHLY / QUARTERLY / HALF_YEARLY / YEARLY / CUSTOM */
    private String checkCycle;

    /** CUSTOM 时必填，其余周期可忽略 */
    private Integer cycleDays;

    /** yyyy-MM-dd HH:mm:ss 或 yyyy-MM-dd */
    private String lastCheckAt;

    /** 可选；不填则按周期自动推算 */
    private String nextCheckAt;

    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
