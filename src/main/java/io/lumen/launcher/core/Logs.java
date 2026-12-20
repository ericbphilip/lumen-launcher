package io.lumen.launcher.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Thin logging facade so every class logs the same way. */
public final class Logs {
    private static final Logger LOG = LoggerFactory.getLogger("Lumen");

    private Logs() {
    }

    public static Logger get() {
        return LOG;
    }
}
