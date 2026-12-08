package com.frankstiwrx.gitradar.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Registra exceções não tratadas em qualquer thread. */
public final class GlobalExceptionHandler implements Thread.UncaughtExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private GlobalExceptionHandler() {
    }

    public static void install() {
        Thread.setDefaultUncaughtExceptionHandler(new GlobalExceptionHandler());
    }

    @Override
    public void uncaughtException(Thread thread, Throwable error) {
        LOG.error("Exceção não tratada na thread {}", thread.getName(), error);
    }
}
