package com.interview.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 7.10 归档响应。异步：立即返回批次 id 与 PROCESSING。
 * 后续状态由会话列表的 archiveStatus 体现。
 */
@Data
@AllArgsConstructor
public class ArchiveResultVo {

    private Long archiveId;

    /** 固定 PROCESSING */
    private String status;
}
