package com.interview.controller;

import com.interview.common.PageResult;
import com.interview.common.Result;
import com.interview.dto.AnswerQueryRequest;
import com.interview.dto.AnswerSaveRequest;
import com.interview.service.AnswerService;
import com.interview.service.QuestionGenerateService;
import com.interview.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/answers")
@RequiredArgsConstructor
public class AnswerController {
    private final AnswerService service;
    private final QuestionGenerateService  questionGenerateService;
    @PostMapping
    public Result<AnswerDraftVo> createDraft(@RequestBody AnswerSaveRequest req){
        return Result.ok(service.create(req));
    }
    @PutMapping("/{id}")
    public Result<AnswerDraftVo> updateDraft(@PathVariable Long id, @RequestBody AnswerSaveRequest req){
        return Result.ok(service.updateDraft(id,req));

    }
    @PostMapping("/{id}/submit")
    public Result<AnswerStatusVo> statusVoResult(@PathVariable Long id){
        return Result.ok(service.submit(id));
    }
    @GetMapping("/mine")
    public Result<PageResult<AnswerItemVo>> page(AnswerQueryRequest req){
        return Result.ok(service.page(req));

    }
    @GetMapping("/{id}")
    public Result<AnswerDetailVo> getOneAnswer(@PathVariable Long id){
        return Result.ok(service.getOneAnswer(id));
    }
    @GetMapping("/{id}/evaluation")
    public Result<AnswerEvaluationStatusVo> getEva(@PathVariable Long id)
    {
        return Result.ok(service.getEva(id));
    }

    @PostMapping("/{id}/evaluate")
    public Result<AnswerStatusVo> reEvaluate(@PathVariable Long id) {
        return Result.ok(service.reEvaluate(id));
    }

    /** 4.7 不套统一返回体，直接推 SSE */
    @GetMapping(value = "/{id}/evaluation/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable Long id) {
        return service.streamEvaluation(id);
    }
    @PostMapping("/{id}/follow-up")
    public Result<QuestionPreviewVo> followUp(@PathVariable Long id) {
        return Result.ok(questionGenerateService.followUp(id));
    }
}