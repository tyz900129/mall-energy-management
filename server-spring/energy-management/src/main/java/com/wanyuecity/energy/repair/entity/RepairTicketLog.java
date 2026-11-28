package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 报修工单流转日志。 */
@Data
@TableName("repair_ticket_log")
public class RepairTicketLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ticketId;
    /** submit/assign/claim/accept/start/arrive/close/reject/hangup/reassign/escalate */
    private String action;
    private String fromStatus;
    private String toStatus;
    private Long operatorId;
    private String operatorName;
    private String note;
    private String photoUrlsJson;
    private LocalDateTime createdAt;
}
