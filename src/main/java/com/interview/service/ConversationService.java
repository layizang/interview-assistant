package com.interview.service;

import com.interview.common.PageResult;
import com.interview.vo.ArchiveResultVo;
import com.interview.vo.ConversationItemVo;
import com.interview.vo.MessageItemVo;

public interface ConversationService {
    PageResult<ConversationItemVo> page(Integer page, Integer size);

    ConversationItemVo create();

    void delete(Long id);

    PageResult<MessageItemVo> messageList(Long id,Integer page, Integer size);

}
