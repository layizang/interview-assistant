package com.interview.controller;

import com.interview.common.PageResult;
import com.interview.common.Result;
import com.interview.dto.QuestionQueryRequest;
import com.interview.dto.QuestionSaveRequest;
import com.interview.service.QuestionService;
import com.interview.vo.QuestionDetailVo;
import com.interview.vo.QuestionItemVo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/questions")
@RequiredArgsConstructor
public class QuestionController {

    private final QuestionService questionService;

    @GetMapping
    public Result<PageResult<QuestionItemVo>> page(QuestionQueryRequest req) {
        return Result.ok(questionService.page(req));
    }
    @GetMapping("/{id}")
    public Result<QuestionDetailVo> getDetail(@PathVariable Long id) {
        return Result.ok(questionService.getDetail(id));
    }
    @PostMapping
    public Result<Long> add(@RequestBody QuestionSaveRequest req){
        Long id=questionService.add(req);
        return Result.ok(id);

    }
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody QuestionSaveRequest req){
        questionService.update(id,req);
        return Result.ok();
    }
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id){
        questionService.delete(id);
        return Result.ok();
    }

}
