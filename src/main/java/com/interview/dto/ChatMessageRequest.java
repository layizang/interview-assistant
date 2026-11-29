package com.interview.dto;

import lombok.Data;

/** 7.5 发送消息请求体。校验在 Service 里做（trim 后 1~2000 字）。 */
@Data
public class ChatMessageRequest {

    private String content;
}
