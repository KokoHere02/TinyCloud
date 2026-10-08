package org.springframework.batis.logging;

import org.apache.commons.logging.LogFactory;

/**
 * @author hch
 * @date 2026/10/8
 */
public class LoggerFactory {
	private LoggerFactory() {
	}

	public static Logger getLogger(Class<?> aClass) {
		return new Logger(LogFactory.getLog(aClass));
	}

	public static Logger getLogger(String logger) {
		return new Logger(LogFactory.getLog(logger));
	}
}