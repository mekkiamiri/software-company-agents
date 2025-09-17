package com.example.softwareteam.agents;

import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

/**
 * A "tool" that reads all documents from a directory and combines their content.
 */
@Component
public class DocumentReaderAgent {

    private static final Logger logger = LoggerFactory.getLogger(DocumentReaderAgent.class);
    private static final Tika tika = new Tika();

    private final String inputDirectory;

    // Result object containing the combined content
    public record OriginalDocuments(String combinedContent) {}

    public DocumentReaderAgent(@Value("${app.input-directory}") String inputDirectory) {
        this.inputDirectory = inputDirectory;
    }

    /**
     * The single public method that executes the document reading workflow.
     * @return An object containing the combined content of all source documents.
     * @throws IOException if there is a file access error.
     */
    public OriginalDocuments readAndCombineSourceDocuments() throws IOException {
        logger.info("Document Reader Tool: Reading and combining all source documents.");
        Path inputPath = Paths.get(inputDirectory);
        if (!Files.isDirectory(inputPath)) throw new IOException("Input directory does not exist: " + inputDirectory);

        StringBuilder combinedContent = new StringBuilder();
        try (Stream<Path> paths = Files.walk(inputPath)) {
            paths.filter(Files::isRegularFile).forEach(file -> {
                try {
                    combinedContent.append("\n\n--- Source: ").append(file.getFileName().toString()).append(" ---\n\n").append(tika.parseToString(file));
                } catch (Exception e) {
                    logger.error("Error parsing file {}: {}", file.getFileName(), e.getMessage());
                }
            });
        }
        logger.info("Document Reader Tool FINISHED: Source documents combined.");
        return new OriginalDocuments(combinedContent.toString());
    }
}
