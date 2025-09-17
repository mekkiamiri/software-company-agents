package com.example.softwareteam.agents.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class GitUtil {

    private static final Logger logger = LoggerFactory.getLogger(GitUtil.class);

    public static void runCommand(File workingDir, String... command) {
        try {
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.directory(workingDir);
            processBuilder.redirectErrorStream(true);

            Process process = processBuilder.start();
            String output = new String(process.getInputStream().readAllBytes());

            boolean finished = process.waitFor(30, TimeUnit.SECONDS);
            if (!finished) {
                process.destroy();
                logger.error("Git command timed out: {}", String.join(" ", command));
                return;
            }

            if (process.exitValue() == 0) {
                logger.info("Successfully executed: '{}'. Output:\n{}", String.join(" ", command), output);
            } else {
                logger.error("Error executing command: '{}'. Exit code: {}. Output:\n{}",
                        String.join(" ", command), process.exitValue(), output);
            }
        } catch (IOException | InterruptedException e) {
            logger.error("Exception running command: {}", String.join(" ", command), e);
            Thread.currentThread().interrupt();
        }
    }
}