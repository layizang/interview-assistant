package com.interview.service;

import com.interview.common.PageResult;
import com.interview.dto.AnswerQueryRequest;
import com.interview.dto.AnswerSaveRequest;
import com.interview.vo.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface AnswerService {
    AnswerDraftVo create(AnswerSaveRequest req);

    AnswerDraftVo updateDraft(Long id, AnswerSaveRequest content);

    AnswerStatusVo submit(Long id);

    PageResult<AnswerItemVo> page(AnswerQueryRequest req);

    AnswerDetailVo getOneAnswer(Long id);

    AnswerEvaluationStatusVo getEva(Long id);

    /** 重新评估：仅 FAILED / EVALUATED 可调用，状态重置为 SUBMITTED 并重新投递 */
    AnswerStatusVo reEvaluate(Long id);

    /** 4.7 评估流：EVALUATED 直接 done，FAILED 发 error，SUBMITTED 订阅生成的流 */
    SseEmitter streamEvaluation(Long id);
}
