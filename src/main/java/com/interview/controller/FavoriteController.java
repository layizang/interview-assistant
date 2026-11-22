package com.interview.controller;

import com.interview.common.Result;
import com.interview.service.FavoriteService;
import com.interview.vo.FavoriteVo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 收藏接口挂在 /questions 下（文档 5.1），与 QuestionController 同前缀不冲突。
 */
@RestController
@RequestMapping("/questions")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @PostMapping("/{id}/favorite")
    public Result<FavoriteVo> favorite(@PathVariable Long id) {
        return Result.ok(new FavoriteVo(favoriteService.favorite(id)));
    }

    @DeleteMapping("/{id}/favorite")
    public Result<FavoriteVo> unfavorite(@PathVariable Long id) {
        return Result.ok(new FavoriteVo(favoriteService.unfavorite(id)));
    }
}
