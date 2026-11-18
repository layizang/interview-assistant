package com.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 题目-标签关联。uk(question_id, tag_id) 保证同一题不会重复挂同一标签。
 */
@Data
@TableName("question_tag")
@NoArgsConstructor
@AllArgsConstructor
public class QuestionTag {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long questionId;

    private Long tagId;

    private LocalDateTime createTime;
}
