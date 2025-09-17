package com.example.softwareteam.agents.util;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.SimpleFileServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.nio.file.Path;

public class MarkdownPreviewServer {
    private static final Logger logger = LoggerFactory.getLogger(MarkdownPreviewServer.class);
    private HttpServer server;
    private final int port;
    private final Path rootDirectory;

    public MarkdownPreviewServer(Path rootDirectory, int port) {
        this.rootDirectory = rootDirectory;
        this.port = port;
    }

    public void start() {
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0, "/", SimpleFileServer.createFileHandler(rootDirectory));
            server.start();
            logger.info("Markdown preview server started on http://localhost:{}", port);
        } catch (Exception e) {
            logger.error("Failed to start markdown preview server", e);
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            logger.info("Markdown preview server stopped.");
        }
    }
}