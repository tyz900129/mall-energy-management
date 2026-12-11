package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 自定义位置字典（非铺位场景，如室外停车场、屋顶）。 */
@Data
@TableName("repair_custom_location")
public class RepairCustomLocation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String floorName;
    private String name;
    private Integer sort;
    private Integer enabled;
    private LocalDateTime createdAt;
}
