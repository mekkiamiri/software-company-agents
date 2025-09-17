package com.example.softwareteam.agents;

import com.embabel.agent.api.common.Ai;
import com.embabel.common.ai.model.LlmOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;

/**
 * A "tool" that encapsulates the responsibilities of a Code Reviewer, now working on a per-story basis.
 */
@Component
public class CodeReviewerAgent {

    private static final Logger logger = LoggerFactory.getLogger(CodeReviewerAgent.class);

    private final String outputDirectory;
    private final Ai ai;

    public record CodeReviewResult(String feedback, Path reviewFile) {}

    public CodeReviewerAgent(
            @Value("${app.output-directory}") String outputDirectory,
            Ai ai) {
        this.outputDirectory = outputDirectory;
        this.ai = ai;
    }

    /**
     * Performs a code review for a specific set of files related to a user story.
     * @param fullProjectContext The overall project context.
     * @param userStory The user story that was just implemented.
     * @param filesToReview The list of file paths that were generated for this story.
     * @return A result object containing the feedback and the path to the review file.
     * @throws IOException If there's an error reading the files.
     */
    public CodeReviewResult reviewStoryCode(String fullProjectContext, String userStory, List<Path> filesToReview) throws IOException {
        logger.info("Code Reviewer Tool: Reviewing {} files for story: '{}'", filesToReview.size(), userStory);
        if (filesToReview.isEmpty()) {
            logger.warn("No files were generated for this story. Skipping review.");
            return new CodeReviewResult("OK", null);
        }

        StringBuilder filesContent = new StringBuilder();
        for (Path filePath : filesToReview) {
            if (Files.exists(filePath)) {
                String content = Files.readString(filePath);
                filesContent.append("--- File: ").append(filePath.getFileName().toString()).append(" ---\n");
                filesContent.append(content).append("\n\n");
            } else {
                logger.warn("File specified for review does not exist: {}", filePath);
            }
        }

        if (filesContent.length() == 0) {
            logger.warn("None of the specified files for review could be read. Skipping review.");
            return new CodeReviewResult("OK", null);
        }

        String prompt = String.format("""
                As a senior software engineer, you are performing a code review for a set of files implementing the following user story: "%s".
                Your task is to analyze the provided source code for these specific files within the full project context.
                Your review should be thorough. Check for bugs, adherence to design, code style, security, and maintainability.
                If the code is good and meets the requirements, respond with ONLY the word "OK".
                Otherwise, provide your feedback in a structured Markdown format, referencing file paths and line numbers where applicable. Be concise and actionable.

                FULL PROJECT CONTEXT:
                ---
                %s
                ---

                CODE TO REVIEW FOR THIS STORY:
                ---
                %s
                """, userStory, fullProjectContext, filesContent.toString());

        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));
        String feedback = this.ai.withLlm(options).generateText(prompt);

        // Save the review to a file
        Path reviewOutputPath = Paths.get(outputDirectory, "7-code-review");
        Files.createDirectories(reviewOutputPath);
        String safeStoryName = userStory.replaceAll("[^a-zA-Z0-9]", "_").substring(0, Math.min(userStory.length(), 40));
        Path reviewPath = reviewOutputPath.resolve(String.format("review_for_%s.md", safeStoryName));
        Files.writeString(reviewPath, feedback);
        logger.info("Successfully wrote code review for story to {}", reviewPath);

        return new CodeReviewResult(feedback, reviewPath);
    }
}
