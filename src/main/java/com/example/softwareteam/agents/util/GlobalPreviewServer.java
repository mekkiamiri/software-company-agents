package com.example.softwareteam.agents.util;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Manages a single, persistent MarkdownPreviewServer that runs for the entire
 * lifecycle of the Spring Boot application.
 */
@Component
public class GlobalPreviewServer {

    private static final Logger logger = LoggerFactory.getLogger(GlobalPreviewServer.class);

    private final String outputDirectory;
    private MarkdownPreviewServer server;

    public GlobalPreviewServer(@Value("${app.output-directory}") String outputDirectory) {
        this.outputDirectory = outputDirectory;
    }

    @PostConstruct
    public void startServer() {
        Path rootPath = Paths.get(outputDirectory);
        this.server = new MarkdownPreviewServer(rootPath, 8000);
        this.server.start();
        logger.info("Global Markdown Preview Server started at http://localhost:8000");
        logger.info("Serving files from: {}", rootPath.toAbsolutePath());
    }

    @PreDestroy
    public void stopServer() {
        if (this.server != null) {
            this.server.stop();
            logger.info("Global Markdown Preview Server stopped.");
        }
    }
}
