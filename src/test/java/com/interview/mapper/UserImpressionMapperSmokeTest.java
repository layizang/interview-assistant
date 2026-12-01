package com.interview.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.interview.entity.UserImpression;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 开发库冒烟：确认 v3 新列能被 MyBatis 映射、收藏查询只返回已印证行。
 * 需要已执行 db/migrate-2026-12-01-impression-v3.sql 和 MYSQL_PASSWORD。
 */
@EnabledIfEnvironmentVariable(named = "MYSQL_PASSWORD", matches = ".+")
@SpringBootTest
class UserImpressionMapperSmokeTest {

    @Autowired
    private UserImpressionMapper mapper;

    @Test
    void readsV3Columns() {
        List<UserImpression> rows = mapper.selectList(new LambdaQueryWrapper<UserImpression>()
                .eq(UserImpression::getUserId, 1L));
        assertFalse(rows.isEmpty(), "开发库 user_id=1 应已有迁移后的画像");
        for (UserImpression row : rows) {
            assertNotNull(row.getTrait());
            assertNotNull(row.getHitCount());
            assertNotNull(row.getConfirmed());
            assertNotNull(row.getLastSeenTime());
        }
        List<UserImpression> favorites = mapper.selectFavorites(1L, 20);
        assertTrue(favorites.stream().allMatch(r -> r.getConfirmed() == 1));
    }
}
