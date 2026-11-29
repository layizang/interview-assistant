package com.interview.controller;

import com.interview.common.PageResult;
import com.interview.common.Result;
import com.interview.dto.ChatMessageRequest;
import com.interview.dto.GenerateQuestionRequest;
import com.interview.dto.UserAiProfileSaveRequest;
import com.interview.service.ChatService;
import com.interview.service.ConversationService;
import com.interview.service.ImpressionService;
import com.interview.service.ProfileService;
import com.interview.service.QuestionGenerateService;
import com.interview.vo.ConversationItemVo;
import com.interview.vo.FavoriteVo;
import com.interview.vo.ImpressionClearVo;
import com.interview.vo.ImpressionListVo;
import com.interview.vo.MessageItemVo;
import com.interview.vo.QuestionPreviewVo;
import com.interview.vo.UserAiProfileVo;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/assistant")
@RequiredArgsConstructor
public class AssistantController {
    private final ConversationService service;
    private final ProfileService profileService;
    private final ChatService chatService;
    private final QuestionGenerateService questionGenerateService;
    private final ImpressionService impressionService;
    @GetMapping("/conversations")
    public Result<PageResult<ConversationItemVo>> page(
             @RequestParam(required = false) Integer page,
             @RequestParam(required = false) Integer size){
        return Result.ok(service.page(page,size));
    }
    @PostMapping("/conversations")
    public Result<ConversationItemVo> create(){

        return Result.ok(service.create());
    }
    @DeleteMapping("/conversations/{id}")
    public Result<Void> delete(@PathVariable Long id){
        service.delete(id);
        return Result.ok();
    }
    @GetMapping("/conversations/{id}/messages")
    public Result<PageResult<MessageItemVo>> pageByMessage(
            @PathVariable Long id,
            @RequestParam(required = false) Integer page,
             @RequestParam(required = false) Integer size){
        return Result.ok(service.messageList(id,page,size));
    }
    /** 7.5 不套统一返回体，直接推 SSE；建流前的错误仍走统一返回体 */
    @PostMapping(value = "/conversations/{id}/messages/stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sendMessage(@PathVariable Long id, @RequestBody ChatMessageRequest req) {
        return chatService.sendMessage(id, req.getContent());
    }

    /** 7.8 基于会话出题：只返回预览，不落库 */
    @PostMapping("/questions/generate")
    public Result<QuestionPreviewVo> generateQuestion(@RequestBody GenerateQuestionRequest req) {
        return Result.ok(questionGenerateService.generate(req.getConversationId()));
    }

    /* ---------------- 7.11~7.15 画像 ---------------- */

    @GetMapping("/impressions")
    public Result<ImpressionListVo> listImpressions() {
        return Result.ok(new ImpressionListVo(impressionService.listAll()));
    }

    @DeleteMapping("/impressions/{id}")
    public Result<Void> deleteImpression(@PathVariable Long id) {
        impressionService.delete(id);
        return Result.ok();
    }

    @DeleteMapping("/impressions")
    public Result<ImpressionClearVo> clearImpressions() {
        return Result.ok(new ImpressionClearVo(impressionService.clear()));
    }

    @PutMapping("/impressions/{id}/favorite")
    public Result<FavoriteVo> favoriteImpression(@PathVariable Long id) {
        return Result.ok(new FavoriteVo(impressionService.favorite(id)));
    }

    @DeleteMapping("/impressions/{id}/favorite")
    public Result<FavoriteVo> unfavoriteImpression(@PathVariable Long id) {
        return Result.ok(new FavoriteVo(impressionService.unfavorite(id)));
    }

    @GetMapping("/profile")
    public Result<UserAiProfileVo> getAiFile(){
        return Result.ok(profileService.getAiFile());
    }
    @PutMapping("/profile")
    public  Result<UserAiProfileVo> updateOrInsertFile(@RequestBody UserAiProfileSaveRequest req){
        return Result.ok(profileService.setFile(req));
    }

}
