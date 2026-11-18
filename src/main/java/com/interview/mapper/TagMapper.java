package com.interview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.entity.Tag;
import com.interview.vo.QuestionTagRow;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

public interface TagMapper extends BaseMapper<Tag> {

    /**
     * 一次查出多道题的标签，避免每道题查一次（N+1）。
     * 注意：集合为空时不能调用（会拼出 IN () 直接报 SQL 错），Service 里先判空。
     */
    List<QuestionTagRow> selectTagsByQuestionIds(@Param("questionIds") Collection<Long> questionIds);

    /**
     * 原子增减引用计数：use_count = use_count + delta。
     * 不要在 Java 里"查出来 +1 再写回"，并发下会丢更新。
     *
     * @param delta +1 挂标签，-1 摘标签
     * @return 实际更新的行数
     */
    int updateUseCount(@Param("ids") Collection<Long> ids, @Param("delta") int delta);
}
