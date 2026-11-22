package com.interview.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.auth.UserContext;
import com.interview.common.AnswerStatus;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.common.PageResult;
import com.interview.dto.AnswerQueryRequest;
import com.interview.dto.AnswerSaveRequest;
import com.interview.entity.Answer;
import com.interview.entity.AnswerEvaluation;
import com.interview.entity.Question;
import com.interview.mapper.AnswerEvaluationMapper;
import com.interview.mapper.AnswerMapper;
import com.interview.mapper.QuestionMapper;
import com.interview.service.AnswerService;
import com.interview.service.EvaluationService;
import com.interview.vo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnswerServiceImpl extends ServiceImpl<AnswerMapper,Answer> implements AnswerService {

    /** 每人每天重新评估次数上限（docs/api.md 4.8） */
    private static final int DAILY_EVAL_LIMIT = 20;
    private static final String EVAL_RATE_KEY = "eval:rate:";

    private final QuestionMapper questionMapper;
    private final AnswerEvaluationMapper evaluationMapper;
    private final EvaluationService service;
    private final StringRedisTemplate redis;
    @Override
    public AnswerDraftVo create(AnswerSaveRequest req) {
        if(req.getQuestionId()==null|| StrUtil.isBlank(req.getContent())){
            throw new BizException(ErrorCode.PARAM_ERROR,"参数缺失");
        }
        Question question = questionMapper.selectById(req.getQuestionId());
        if(question==null||question.getStatus()==null||question.getStatus()!=1){
            throw  new BizException(ErrorCode.NOT_FOUND,"题目不存在");
        }
        Answer answer = baseMapper.selectOne(new LambdaQueryWrapper<Answer>().eq(Answer::getQuestionId, question.getId())
                .eq(Answer::getUserId,UserContext.require())
                .eq(Answer::getStatus,AnswerStatus.DRAFT));
        AnswerDraftVo  answerDraftVo = new AnswerDraftVo();
        if(answer!=null){
            BeanUtil.copyProperties(answer,answerDraftVo);
           answerDraftVo.setStatus(AnswerStatus.toName(answer.getStatus()));
            return  answerDraftVo;
        }
        answer=new Answer();
        answer.setUserId(UserContext.require());
        answer.setQuestionId(req.getQuestionId());
        answer.setContent(req.getContent());
        answer.setStatus(AnswerStatus.DRAFT);
        save(answer);
        log.info("{}用户创建了问题{}的草稿",UserContext.require(),req.getQuestionId());
        BeanUtil.copyProperties(answer,answerDraftVo);
        answerDraftVo.setStatus(AnswerStatus.toName(answer.getStatus()));
        return  answerDraftVo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnswerStatusVo submit(Long id) {
        Answer answer = getById(id);
        if (answer == null) {
            throw new BizException(ErrorCode.NOT_FOUND,"回答不存在");
        }
        if(!answer.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }
        if(answer.getContent()==null||answer.getContent().length()<20){
            throw new BizException(ErrorCode.PARAM_ERROR,"字数不可小于20字");
        }
        if(answer.getStatus()!=AnswerStatus.DRAFT){
            return toStatusVo(answer);
        }

        LocalDateTime submitTime = LocalDateTime.now();
        int wordCount = answer.getContent().length();
        // 乐观更新：只有仍是 DRAFT 才能写入，并发下只有一个请求能影响 1 行
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<Answer>()
                .set(Answer::getStatus, AnswerStatus.SUBMITTED)
                .set(Answer::getSubmitTime, submitTime)
                .set(Answer::getWordCount, wordCount)
                .eq(Answer::getId, id)
                .eq(Answer::getStatus, AnswerStatus.DRAFT));
        if(rows==0){
            // 被并发请求抢先提交，返回当前状态（幂等）
            Answer latest = getById(id);
            if(latest==null){
                throw new BizException(ErrorCode.NOT_FOUND,"回答不存在");
            }
            return toStatusVo(latest);
        }

        answer.setStatus(AnswerStatus.SUBMITTED);
        answer.setSubmitTime(submitTime);
        answer.setWordCount(wordCount);
       questionMapper.update(new LambdaUpdateWrapper<Question>()
                       .eq(Question::getId,answer.getQuestionId())
                       .setSql("answer_count=answer_count+1"));
        // 事务提交成功后再投递，否则异步线程读到的还是 DRAFT
        dispatchAfterCommit(id);

        log.info("用户{}提交了任务给AI助手",UserContext.require());
        return toStatusVo(answer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnswerStatusVo reEvaluate(Long id) {
        Answer answer = getById(id);
        if (answer == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "回答不存在");
        }
        if (!answer.getUserId().equals(UserContext.require())) {
            throw new BizException(ErrorCode.FORBIDDEN, "错误的用户");
        }
        Integer status = answer.getStatus();
        if (status == null || (status != AnswerStatus.EVALUATED && status != AnswerStatus.FAILED)) {
            // DRAFT 还没提交过，SUBMITTED 正在评估中，都不能重来
            throw new BizException(ErrorCode.CONFLICT, "当前状态不可重新评估");
        }

        // 限流放在状态校验之后：非法请求不消耗额度
        checkRateLimit(UserContext.require());

        // 乐观更新：只有 EVALUATED / FAILED 才能重置，并发下只有一个请求能改成功
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<Answer>()
                .set(Answer::getStatus, AnswerStatus.SUBMITTED)
                .set(Answer::getEvaluateTime, null)
                .eq(Answer::getId, id)
                .in(Answer::getStatus, AnswerStatus.EVALUATED, AnswerStatus.FAILED));
        if (rows == 0) {
            throw new BizException(ErrorCode.CONFLICT, "当前状态不可重新评估");
        }

        dispatchAfterCommit(id);
        answer.setStatus(AnswerStatus.SUBMITTED);
        answer.setEvaluateTime(null);
        log.info("用户{}重新评估作答{}", UserContext.require(), id);
        return toStatusVo(answer);
    }

    /**
     * 事务提交成功后再投递评估任务。
     * 在方法里注册回调，commit 时由 Spring 调 afterCommit。
     */
    private void dispatchAfterCommit(Long answerId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                service.evaluateAsync(answerId);
            }
        });
    }

    /**
     * 每人每天 20 次。key 按天分桶，首次计数时设 24h 过期。
     * 注意：额度在乐观更新之前消耗，极端并发下被抢失败的那次也会扣 1 次，可接受。
     */
    private void checkRateLimit(Long userId) {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String key = EVAL_RATE_KEY + userId + ":" + day;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofDays(1));
        }
        if (count != null && count > DAILY_EVAL_LIMIT) {
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS,
                    "今天的重新评估次数已用完（每天 " + DAILY_EVAL_LIMIT + " 次）");
        }
    }

    @Override
    public PageResult<AnswerItemVo> page(AnswerQueryRequest req) {
        long pageNo = req.getPage() == null || req.getPage() < 1 ? 1 : req.getPage();
        long pageSize = req.getSize() == null || req.getSize() < 1 ? 10 : Math.min(req.getSize(), 50);
        IPage<AnswerItemVo> page=baseMapper.selectMyPage(new Page<>(pageNo,pageSize),UserContext.require(),req.getQuestionId());
        return PageResult.of(page.getRecords(),page.getTotal(),pageNo,pageSize);
    }

    @Override
    public AnswerDetailVo getOneAnswer(Long id) {
        Answer answer = getById(id);
        if(answer==null){
            throw new BizException(ErrorCode.NOT_FOUND,"回答不存在");
        }
        if(!answer.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }

        AnswerDetailVo vo = new AnswerDetailVo();
        vo.setId(answer.getId());
        vo.setQuestionId(answer.getQuestionId());
        Question question = questionMapper.selectById(answer.getQuestionId());
        vo.setQuestionTitle(question == null ? null : question.getTitle());
        vo.setContent(answer.getContent());
        vo.setStatus(AnswerStatus.toName(answer.getStatus()));
        vo.setSubmitTime(answer.getSubmitTime());

        // 只有出评成功才有 evaluation，其余状态返回 null
        if(answer.getStatus()==AnswerStatus.EVALUATED){
            AnswerEvaluation evaluation = evaluationMapper.selectOne(
                    new LambdaQueryWrapper<AnswerEvaluation>()
                            .eq(AnswerEvaluation::getAnswerId, id));
            if(evaluation!=null){
                vo.setEvaluation(toEvaluationVo(answer, evaluation));
            }
        }
        return vo;
    }

    @Override
    public AnswerEvaluationStatusVo getEva(Long id) {
        Answer answer = getById(id);
        if(answer==null){
            throw new BizException(ErrorCode.NOT_FOUND,"回答不存在");
        }
        if(!answer.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }
        AnswerEvaluationStatusVo vo = new AnswerEvaluationStatusVo();
        vo.setStatus(AnswerStatus.toName(answer.getStatus()));
        if(answer.getStatus()!=AnswerStatus.EVALUATED){
            return vo;
        }
        AnswerEvaluation evaluation = evaluationMapper.selectOne(
                new LambdaQueryWrapper<AnswerEvaluation>()
                        .eq(AnswerEvaluation::getAnswerId, id));
        if(evaluation!=null){
            vo.setEvaluation(toEvaluationVo(answer, evaluation));
        }

        return vo;
    }

    @Override
    public AnswerDraftVo updateDraft(Long id, AnswerSaveRequest content) {
        Answer answer = getById(id);
        if (answer == null) {
            throw new BizException(ErrorCode.NOT_FOUND,"草稿还未创建");
        }
        if(!answer.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }
        if(content==null||StrUtil.isBlank(content.getContent())){
            throw new BizException(ErrorCode.PARAM_ERROR,"参数缺失");
        }

        if(answer.getStatus()!=AnswerStatus.DRAFT){
            throw new BizException(ErrorCode.CONFLICT,"已提交，不可修改");
        }

        // 乐观更新：只 SET content，且仅当仍是 DRAFT，避免并发时把已提交的记录打回草稿
        boolean updated = update(null, new LambdaUpdateWrapper<Answer>()
                .set(Answer::getContent, content.getContent())
                .eq(Answer::getId, id)
                .eq(Answer::getStatus, AnswerStatus.DRAFT));
        if(!updated){
            throw new BizException(ErrorCode.CONFLICT,"已提交，不可修改");
        }
        answer.setContent(content.getContent());
        log.info("用户{}修改了{}的草稿",UserContext.require(),id);
        AnswerDraftVo vo = new AnswerDraftVo();
        BeanUtil.copyProperties(answer,vo);
        vo.setStatus(AnswerStatus.toName(answer.getStatus()));
        return vo;
    }

    private AnswerEvaluationVo toEvaluationVo(Answer answer, AnswerEvaluation ev) {
        AnswerEvaluationVo vo = new AnswerEvaluationVo();
        vo.setAiAnswer(answer.getAiAnswer());
        // 实体把四维拆成四列，这里拼回固定顺序的 List
        vo.setDimensions(List.of(
                new EvaluationDimensionVo("tech", "技术点覆盖", ev.getTechLevel(), comment(ev, "tech")),
                new EvaluationDimensionVo("logic", "逻辑顺序", ev.getLogicLevel(), comment(ev, "logic")),
                new EvaluationDimensionVo("depth", "深度", ev.getDepthLevel(), comment(ev, "depth")),
                new EvaluationDimensionVo("expression", "表达", ev.getExpressionLevel(), comment(ev, "expression"))));
        vo.setGaps(StrUtil.isBlank(ev.getGaps()) ? List.of() : JSONUtil.toList(ev.getGaps(), String.class));
        vo.setNextAction(ev.getNextAction());
        vo.setPromptVersion(ev.getPromptVersion());
        vo.setCreateTime(ev.getCreateTime());
        return vo;
    }

    /** 维度评语不单独建列，存在 raw_result 的 dimensions.<key>.comment 里 */
    private String comment(AnswerEvaluation ev, String key) {
        if (StrUtil.isBlank(ev.getRawResult())) {
            return "";
        }
        try {
            Object v = JSONUtil.getByPath(JSONUtil.parseObj(ev.getRawResult()),
                    "dimensions." + key + ".comment");
            return v == null ? "" : v.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private AnswerStatusVo toStatusVo(Answer answer) {
        AnswerStatusVo vo = new AnswerStatusVo();
        vo.setId(answer.getId());
        vo.setStatus(AnswerStatus.toName(answer.getStatus()));
        vo.setSubmitTime(answer.getSubmitTime());
        return vo;
    }
}
