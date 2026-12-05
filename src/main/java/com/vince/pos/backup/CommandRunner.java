package com.vince.pos.backup;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

// Runs an outside program. A separate piece so tests can swap in a fake instead of a real pg_dump
public interface CommandRunner {

    record CommandResult(int exitCode, String output) {}

    CommandResult run(List<String> command, Map<String, String> environment, Duration timeout)
            throws IOException, InterruptedException;
}
