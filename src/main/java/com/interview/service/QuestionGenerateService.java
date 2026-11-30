package com.interview.service;

import com.interview.vo.QuestionPreviewVo;

public interface QuestionGenerateService {

    /** 7.8 基于会话出题：只返回预览，不落库。 */
    QuestionPreviewVo generate(Long conversationId);

    QuestionPreviewVo followUp(Long id);
}
