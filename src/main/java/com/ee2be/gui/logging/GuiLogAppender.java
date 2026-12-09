package com.ee2be.gui.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Logback appender that forwards structured log entries to the Swing GUI console.
 */
public final class GuiLogAppender extends AppenderBase<ILoggingEvent> {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    public record LogEntry(String time, String level, String logger, String message) {}

    private static final List<Consumer<LogEntry>> listeners = new CopyOnWriteArrayList<>();
    private static final List<LogEntry> ringBuffer = new CopyOnWriteArrayList<>();
    private static final int MAX_BUFFER = 500;

    public static void addListener(Consumer<LogEntry> listener) {
        listeners.add(listener);
        for (LogEntry entry : ringBuffer) {
            listener.accept(entry);
        }
    }

    public static void removeListener(Consumer<LogEntry> listener) {
        listeners.remove(listener);
    }

    public static void clearBuffer() {
        ringBuffer.clear();
    }

    @Override
    protected void append(ILoggingEvent event) {
        String time = TIME_FMT.format(Instant.ofEpochMilli(event.getTimeStamp()));
        String level = event.getLevel() != null ? event.getLevel().toString() : Level.INFO.toString();
        String loggerName = event.getLoggerName();
        if (loggerName != null && loggerName.contains(".")) {
            loggerName = loggerName.substring(loggerName.lastIndexOf('.') + 1);
        }
        String msg = event.getFormattedMessage();
        LogEntry entry = new LogEntry(time, level, loggerName != null ? loggerName : "", msg != null ? msg : "");

        ringBuffer.add(entry);
        while (ringBuffer.size() > MAX_BUFFER) {
            ringBuffer.remove(0);
        }
        for (Consumer<LogEntry> listener : listeners) {
            try {
                listener.accept(entry);
            } catch (Exception ignored) {
            }
        }
    }
}
