package com.interview.dto;

import lombok.Data;

/** 7.8 基于会话出题请求体。 */
@Data
public class GenerateQuestionRequest {

    private Long conversationId;
}
