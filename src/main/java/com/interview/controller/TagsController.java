package com.interview.controller;

import com.interview.common.Result;

import com.interview.service.TagService;
import com.interview.vo.TagVo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/tags")
@RequiredArgsConstructor
public class TagsController {
    private final TagService tagService;
    @GetMapping
    public Result<List<TagVo>> getList (){
        return Result.ok(tagService.getList());
    }
}
