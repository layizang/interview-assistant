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
import com.interview.entity.Conversation;
import com.interview.entity.ConversationArchive;
import com.interview.entity.Message;
import com.interview.mapper.ConversationArchiveMapper;
import com.interview.mapper.ConversationMapper;
import com.interview.mapper.MessageMapper;
import com.interview.service.ConversationService;
import com.interview.vo.ConversationItemVo;
import com.interview.vo.MessageItemVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationServiceImpl extends ServiceImpl<ConversationMapper,Conversation> implements ConversationService {
private final ConversationArchiveMapper  conversationArchiveMapper;
private final MessageMapper messageMapper;
    @Override
    public PageResult<ConversationItemVo> page(Integer page, Integer size) {
        page=page==null||page<1?1:page;
        size=size==null||size<1?20:size;
        if(size>50)size=50;
        IPage<ConversationItemVo> pageList = baseMapper.selectConversationPage(
                new Page<>(page,size),
                UserContext.require()
        );
        return PageResult.of(pageList.getRecords(),pageList.getTotal(),page,size);
    }

    @Override
    public ConversationItemVo create() {
        Conversation conversation = new Conversation();
        conversation.setUserId(UserContext.require());
        conversation.setTitle("新对话");
         baseMapper.insert(conversation);
        log.info("用户{}创建了会话{}", conversation.getUserId(), conversation.getId());
        ConversationItemVo conversationItemVo = new ConversationItemVo();
        BeanUtil.copyProperties(conversation,conversationItemVo);
        conversationItemVo.setArchiveStatus("NONE");
        return conversationItemVo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Conversation conversation = baseMapper.selectById(id);
        if(conversation==null){
            throw new BizException(ErrorCode.NOT_FOUND,"会话不存在");
        }
        if(!conversation.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }
        removeById(id);
        conversationArchiveMapper.delete(new LambdaQueryWrapper<ConversationArchive>()
                .eq(ConversationArchive::getConversationId,id));
        messageMapper.delete(new LambdaQueryWrapper<Message>()
                .eq(Message::getConversationId,id));
        log.info("用户{}删除了会话{}", UserContext.require(), id);
    }

    @Override
    public PageResult<MessageItemVo> messageList(Long id,Integer page, Integer size) {
        Conversation conversation = baseMapper.selectById(id);
        if(conversation==null){
            throw new BizException(ErrorCode.NOT_FOUND,"会话不存在");
        }
        if(!conversation.getUserId().equals(UserContext.require())){
            throw new BizException(ErrorCode.FORBIDDEN,"错误的用户");
        }
        page=page==null||page<1?1:page;
        size=size==null||size<1?30:size;
        if(size>50)size=50;
        IPage<MessageItemVo> result=messageMapper.selectMessagePage(
                new Page<>(page,size),
                id
        );

        return PageResult.of(result.getRecords(),result.getTotal(),page,size);
    }
}
