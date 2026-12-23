package com.traveltogether.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import lombok.extern.slf4j.Slf4j;

/** 요청과 따로 실행할 작업(@Async)의 스레드 풀 */
@Slf4j
@Configuration
@EnableAsync
public class AsyncConfig {

	/** 푸시 발송용. 웹소켓도 Executor 빈을 여럿 만들므로 @Async에 이 이름을 꼭 적는다 */
	public static final String PUSH_EXECUTOR = "pushExecutor";

	private static final int THREAD_COUNT = 2;
	private static final int QUEUE_CAPACITY = 1000;
	private static final int SHUTDOWN_WAIT_SECONDS = 10;

	/** 푸시 서버가 느려 대기열이 차면 새 푸시를 버린다. 원래 요청을 막거나 실패시키지 않기 위해서다 */
	@Bean(PUSH_EXECUTOR)
	public ThreadPoolTaskExecutor pushExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("push-");
		executor.setCorePoolSize(THREAD_COUNT);
		executor.setMaxPoolSize(THREAD_COUNT);
		executor.setQueueCapacity(QUEUE_CAPACITY);
		executor.setRejectedExecutionHandler((task, pool) -> log.warn("[PUSH] DROPPED reason=QUEUE_FULL"));
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
		return executor;
	}
}
