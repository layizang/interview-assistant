package com.interview.llm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实调用冒烟测试：验证 key、endpoint、请求体、响应解析整条链路。
 *
 * 没有 LLM_API_KEY 时整个类跳过（条件在加载 Spring 上下文之前判断），
 * 所以日常 mvn test 不会因为没配 key 而失败。
 *
 * 运行方式：设置 LLM_API_KEY 后执行
 *   mvn -Dtest=LlmClientSmokeTest test
 * 会产生一次真实调用，花费几分钱。
 */
@EnabledIfEnvironmentVariable(named = "LLM_API_KEY", matches = ".+")
@SpringBootTest
class LlmClientSmokeTest {

    @Autowired
    private LlmClient llmClient;

    @Test
    void complete_shouldReturnJsonContent() {
        String systemPrompt = "你是一个测试助手。只输出 JSON 对象，不要输出其它文字。";
        String userPrompt = "你是谁，返回 JSON：{\"ok\":true,\"msg\":\"pong\"}。只输出 JSON。";

        // 用户配置改为前端填写后，冒烟测试直接用环境变量拼一份临时配置
        LlmConfig config = new LlmConfig(
                System.getenv().getOrDefault("LLM_BASE_URL", "https://api.deepseek.com"),
                System.getenv("LLM_API_KEY"),
                System.getenv().getOrDefault("LLM_MODEL", "deepseek-flash"));

        LlmResponse resp = llmClient.complete(config, systemPrompt, userPrompt);

        System.out.println("==== LLM smoke ====");
        System.out.println("content = " + resp.getContent());
        System.out.println("promptTokens = " + resp.getPromptTokens());
        System.out.println("completionTokens = " + resp.getCompletionTokens());
        System.out.println("latencyMs = " + resp.getLatencyMs());
        System.out.println("requestJson = " + resp.getRequestJson());

        assertNotNull(resp.getContent(), "content 不应为空");
        assertTrue(resp.getContent().contains("ok"), "返回内容应包含 JSON 字段 ok");
        assertTrue(resp.getLatencyMs() > 0, "耗时应有值");
        // request_json 不能包含 key
        assertTrue(!resp.getRequestJson().contains("Bearer"), "requestJson 不应包含鉴权头");
    }
}
