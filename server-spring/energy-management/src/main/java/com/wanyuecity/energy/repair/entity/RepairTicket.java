package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 报修工单主表。 */
@Data
@TableName("repair_ticket")
public class RepairTicket {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ticketNo;
    /** ELE/WAT/AIR/OTH */
    private String category;
    private Long stallId;
    private Long merchantId;
    private String merchantType;
    private Long deptId;
    private String floorName;
    private String locationText;
    private Long customLocationId;
    /** MERCHANT_QR / STAFF_QR / PUBLIC */
    private String submitSource;
    private Long submitterUserId;
    private String submitterName;
    private String submitterPhone;
    private String title;
    private String description;
    private String photoUrlsJson;
    private Integer dangerFlag;
    private String matchedVideoRuleIds;
    /** pending / assigned / accepted / processing / closed */
    private String status;
    private Long assigneeUserId;
    private Long assignedBy;
    private LocalDateTime assignedAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime startedAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime closedAt;
    private String resolution;
    /** DONE / OUT_OF_SCOPE / TRANSFER_ENGINEERING */
    private String resolutionType;
    private String closePhotoUrlsJson;
    private Integer satisfaction;
    /** 0普通 / 1提醒主管 / 2加急值班经理 */
    private Integer escalationLevel;
    private LocalDateTime lastEscalatedAt;
    private Long duplicateOfTicketId;
    private Integer selfHelpResolved;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
