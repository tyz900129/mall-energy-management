package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 关键词词典。 */
@Data
@TableName("repair_keyword_dict")
public class RepairKeywordDict {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String keyword;
    private String category;
    private Integer dangerFlag;
    /** ACTIVE / PENDING / REJECTED */
    private String status;
    private Integer hitCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
