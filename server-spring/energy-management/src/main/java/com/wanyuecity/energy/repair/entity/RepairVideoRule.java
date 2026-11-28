package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 教学视频规则。 */
@Data
@TableName("repair_video_rule")
public class RepairVideoRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String keyword;
    private String category;
    private String title;
    private String description;
    private String videoUrl;
    private String thumbnailUrl;
    private Integer durationSec;
    /** NORMAL / DANGER */
    private String dangerLevel;
    private Integer selfHelpCount;
    private Integer ticketCreatedCount;
    private Integer sort;
    private Integer enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
