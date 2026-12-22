package com.traveltogether.ingest.common;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

/**
 * One lock per source, so two collects of the same source (e.g. the start-up auto collect and a manual call)
 * never run at once and overwrite each other's collect_progress. Works within one server instance.
 */
@Component
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class CollectLock {

	private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

	/**
	 * Runs the work while holding the lock of the source.
	 *
	 * @throws CustomException COLLECT_ALREADY_RUNNING when a collect of the source is already running
	 */
	public <T> T run(String source, Supplier<T> work) {
		ReentrantLock lock = locks.computeIfAbsent(source, key -> new ReentrantLock());
		if (!lock.tryLock()) {
			throw new CustomException(ErrorCode.COLLECT_ALREADY_RUNNING);
		}
		try {
			return work.get();
		} finally {
			lock.unlock();
		}
	}
}
