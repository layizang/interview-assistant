package com.interview.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.entity.Tag;
import com.interview.mapper.TagMapper;
import com.interview.service.TagService;
import com.interview.vo.TagVo;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class TagServiceImpl extends ServiceImpl<TagMapper,Tag> implements TagService {
    @Override
    public List<TagVo> getList() {
        List<Tag> tags = baseMapper.selectList(new LambdaQueryWrapper<Tag>().orderByDesc(Tag::getUseCount)
                        .orderByAsc(Tag::getId)
                .last("limit 50"));
        return tags.stream().map(tag -> {
            TagVo vo = new TagVo();
            BeanUtil.copyProperties(tag, vo);
            return vo;

        }).toList();
    }
}
