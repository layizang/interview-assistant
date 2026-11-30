package com.interview.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 评估专用线程池。参数按个人部署的并发量给：
 * 2 个常驻线程足够（评估是慢任务，不是高并发入口），队列 200 兜突发。
 * 拒绝策略用 AbortPolicy：队列满时立刻失败，由投递方捕获后把作答记为 FAILED，
 * 不能用 CallerRunsPolicy——那会卡住提交接口的 Tomcat 线程。
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean("evaluationExecutor")
    public ThreadPoolTaskExecutor evaluationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("eval-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        // 关服务时等手上的评估跑完，避免 answer 永远停在 SUBMITTED
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    /**
     * 归档专用线程池。归档是手动触发的后台慢任务，和评估隔离：
     * 用同一个池时，两次归档能把 2 个常驻线程占满，提交的作答只能排队等评估。
     * 1 个常驻线程足够（同一用户的归档本来就是串行的），队列 50 兜手动连点。
     * 拒绝策略 AbortPolicy：投递方捕获 RejectedExecutionException 后把批次标 FAILED。
     */
    @Bean("archiveExecutor")
    public ThreadPoolTaskExecutor archiveExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("archive-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
