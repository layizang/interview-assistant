package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 标签。name 全局唯一，新增题目时按名字"存在即复用、不存在则创建"。
 */
@Data
@TableName("tag")
@NoArgsConstructor
@AllArgsConstructor
public class Tag {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 被引用次数，冗余计数，题目增删改标签时同步维护 */
    private Integer useCount;

    private LocalDateTime createTime;
}
