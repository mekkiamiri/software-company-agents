package com.example.softwareteam.agents.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class CommandUtil {

    private static final Logger logger = LoggerFactory.getLogger(CommandUtil.class);

    public static boolean runCommand(File workingDir, String... command) {
        try {
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            if (workingDir != null) {
                processBuilder.directory(workingDir);
            }
            processBuilder.redirectErrorStream(true);

            Process process = processBuilder.start();
            String output = new String(process.getInputStream().readAllBytes());

            boolean finished = process.waitFor(60, TimeUnit.SECONDS); // Increased timeout for builds
            if (!finished) {
                process.destroy();
                logger.error("Command timed out: {}", String.join(" ", command));
                return false;
            }

            if (process.exitValue() == 0) {
                logger.info("Successfully executed: '{}'. Output:\n{}", String.join(" ", command), output);
                return true;
            } else {
                logger.error("Error executing command: '{}'. Exit code: {}. Output:\n{}",
                        String.join(" ", command), process.exitValue(), output);
                return false;
            }
        } catch (IOException | InterruptedException e) {
            logger.error("Exception running command: '{}'", String.join(" ", command), e);
            Thread.currentThread().interrupt();
            return false;
        }
    }
}