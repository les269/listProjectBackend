package com.lsb.listProjectBackend.config.log;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** 在 logback-spring.xml 與 CONSOLE 並列掛在 root，把每一行 log 放進 {@link ConsoleLogBuffer} 供前端主控台顯示。 */
public class ConsoleLogAppender extends AppenderBase<ILoggingEvent> {
    @Override
    protected void append(ILoggingEvent event) {
        IThrowableProxy throwableProxy = event.getThrowableProxy();
        ConsoleLogBuffer.add(
                LocalDateTime.ofInstant(event.getInstant(), ZoneId.systemDefault()),
                event.getLevel().toString(),
                event.getLoggerName(),
                event.getThreadName(),
                event.getFormattedMessage(),
                throwableProxy == null ? null : ThrowableProxyUtil.asString(throwableProxy));
    }
}
