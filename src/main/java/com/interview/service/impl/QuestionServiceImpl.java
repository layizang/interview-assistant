package com.interview.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.common.PageResult;
import com.interview.dto.QuestionQueryRequest;
import com.interview.dto.QuestionSaveRequest;
import com.interview.entity.Question;
import com.interview.entity.QuestionTag;
import com.interview.entity.Tag;
import com.interview.mapper.QuestionMapper;
import com.interview.mapper.QuestionTagMapper;
import com.interview.mapper.TagMapper;
import com.interview.service.QuestionService;
import com.interview.vo.QuestionDetailVo;
import com.interview.vo.QuestionItemVo;
import com.interview.vo.QuestionTagRow;
import com.interview.vo.TagSimpleVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionServiceImpl extends ServiceImpl<QuestionMapper, Question> implements QuestionService {

    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 50;
    private final QuestionTagMapper qtMapper;
    private final TagMapper tagMapper;

    @Override
    public QuestionDetailVo getDetail(Long id) {
        QuestionDetailVo question = baseMapper.selectQuestionDetail(id, UserContext.require());
        if (question == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        List<QuestionTagRow> rows = tagMapper.selectTagsByQuestionIds(Collections.singleton(id));
        List<TagSimpleVo> list = rows.stream().map(tag -> {
            TagSimpleVo vo = new TagSimpleVo();
            vo.setId(tag.getTagId());
            vo.setName(tag.getName());
            return vo;
        }).toList();

        question.setTags(list);
        return question;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(QuestionSaveRequest req) {
        if(blankToNull(req.getContent())==null||blankToNull(req.getTitle())==null){
            throw  new BizException(ErrorCode.PARAM_ERROR,"内容不可为空");
        }
        Question  question = new Question();
        BeanUtils.copyProperties(req, question);
        save(question);
        Long id = question.getId();
        List<String> tagNames = req.getTagNames() == null
                ? List.of()
                : req.getTagNames().stream()
                        .map(this::blankToNull)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        questionsTagOfsave(tagNames, id);
        log.info("题目新增成功 id={} title={} tagCount={}", id, question.getTitle(), tagNames.size());
        return id;
    }

    private void questionsTagOfsave(List<String> tagNames, Long id) {
        List<Long> ids=new ArrayList<>();
        if (!tagNames.isEmpty()) {
            for (String tag : tagNames) {
                Tag tag1 = tagMapper.selectOne(new LambdaQueryWrapper<Tag>().eq(Tag::getName, tag));
                Long tagId;
                if (tag1 == null) {
                    tag1 = new Tag();
                    tag1.setName(tag);
                    try {
                        tagMapper.insert(tag1);
                        log.info("自动创建标签 id={} name={}", tag1.getId(), tag);
                    } catch (DuplicateKeyException e) {
                        // 并发下别人刚插了同名标签，重查一次直接复用
                        tag1 = tagMapper.selectOne(new LambdaQueryWrapper<Tag>().eq(Tag::getName, tag));
                        log.info("标签并发创建，复用已有标签 id={} name={}", tag1.getId(), tag);
                    }
                }
                tagId = tag1.getId();
                QuestionTag questionTag = new QuestionTag();
                questionTag.setQuestionId(id);
                questionTag.setTagId(tagId);
                qtMapper.insert(questionTag);
               ids.add(tagId);
            }
            tagMapper.updateUseCount(ids,1);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, QuestionSaveRequest req) {
        if(blankToNull(req.getContent())==null||blankToNull(req.getTitle())==null){
            throw  new BizException(ErrorCode.PARAM_ERROR,"内容不可为空");
        }
        Question question=getById(id);
        if(question==null){
            throw new BizException(ErrorCode.NOT_FOUND,"题目不存在");
        }
        question = new Question();
        BeanUtil.copyProperties(req, question);
        question.setId(id);
        updateById(question);
        log.info("题目更新成功 id={}", id);
        List<String> tags = req.getTagNames();
        if(tags==null)
            return;

        deleteQuestionsTag(id);
        if (!tags.isEmpty()) {
            List<String> tagNames = tags.stream()
                    .map(this::blankToNull)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            questionsTagOfsave(tagNames, id);
        }


    }

    private void deleteQuestionsTag(Long id) {
        List<Long> deleteId = qtMapper.selectList
                        (new LambdaQueryWrapper<QuestionTag>().eq(QuestionTag::getQuestionId, id))
                .stream()
                .map(arg->{return arg.getTagId();}).toList();
        qtMapper.delete(new LambdaQueryWrapper<QuestionTag>().eq(QuestionTag::getQuestionId, id));
        if (!deleteId.isEmpty()) {
            tagMapper.updateUseCount(deleteId, -1);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (!removeById(id)) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在");
        }
        deleteQuestionsTag(id);
        log.info("题目删除成功 id={}", id);
    }

    @Override
    public PageResult<QuestionItemVo> page(QuestionQueryRequest req) {
        long pageNo = req.getPage() == null || req.getPage() < 1 ? 1 : req.getPage();
        long pageSize = req.getSize() == null || req.getSize() < 1
                ? DEFAULT_SIZE : Math.min(req.getSize(), MAX_SIZE);

        // Page 既当入参（page/size）又当出参（records/total），由分页插件填充
        IPage<QuestionItemVo> result = baseMapper.selectQuestionPage(
                new Page<>(pageNo, pageSize),
                UserContext.require(),
                blankToNull(req.getCategory()),
                req.getDifficulty(),
                req.getTagId(),
                blankToNull(req.getKeyword()),
                req.getFavorited());

        List<QuestionItemVo> items = result.getRecords();
        fillTags(items);
        return PageResult.of(items, result.getTotal(), pageNo, pageSize);
    }

    /** 一次批量取回本页所有题目的标签，避免 N+1 */
    private void fillTags(List<QuestionItemVo> items) {
        if (items.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(items.size());
        for (QuestionItemVo item : items) {
            ids.add(item.getId());
        }

        Map<Long, List<TagSimpleVo>> tagMap = new HashMap<>();
        for (QuestionTagRow t : tagMapper.selectTagsByQuestionIds(ids)) {
            tagMap.computeIfAbsent(t.getQuestionId(), k -> new ArrayList<>())
                    .add(new TagSimpleVo(t.getTagId(), t.getName()));
        }
        for (QuestionItemVo item : items) {
            item.setTags(tagMap.getOrDefault(item.getId(), List.of()));
        }
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
