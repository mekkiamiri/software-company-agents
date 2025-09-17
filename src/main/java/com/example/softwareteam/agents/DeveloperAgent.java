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
import java.util.ArrayList;
import java.util.List;

/**
 * A "tool" that encapsulates the responsibilities of a Developer, now working on a per-story basis.
 */
@Component
public class DeveloperAgent {

    private static final Logger logger = LoggerFactory.getLogger(DeveloperAgent.class);

    private final String outputDirectory;
    private final Ai ai;

    public record DevelopmentResult(List<Path> generatedFiles, Path testReadmeFile) {}

    public DeveloperAgent(@Value("${app.output-directory}") String outputDirectory, Ai ai) {
        this.outputDirectory = outputDirectory;
        this.ai = ai;
    }

    /**
     * Develops the code for a single user story.
     * @param fullProjectContext The combined content from all upstream documents.
     * @param userStory The specific user story to implement.
     * @param filesForStory The list of files to generate for this story.
     * @return A result object containing the paths of the generated files and the test README.
     * @throws IOException if there is a file access error.
     */
    public DevelopmentResult developStory(String fullProjectContext, String userStory, List<String> filesForStory) throws IOException {
        logger.info("Developer Tool: Starting development for story: '{}'", userStory);
        Path generatedCodePath = Paths.get(outputDirectory, "6-generated-code");
        Files.createDirectories(generatedCodePath);

        List<Path> generatedFiles = new ArrayList<>();
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(10));

        for (String fileName : filesForStory) {
            if (fileName.isBlank()) continue;

            try {
                logger.info("Generating code for file: {}", fileName);
                String prompt = String.format("""
                        As a senior full-stack developer, your task is to write the complete source code for the file `%s`.
                        This file is part of the implementation for the following user story: "%s".
                        Use the full project context to ensure your code is correct and consistent.

                        FULL PROJECT CONTEXT (PRD, User Stories, System Design, etc.):
                        ---
                        %s
                        ---
                        
                        INSTRUCTIONS:
                        - Your output must be only the raw source code for the requested file.
                        - Do not include any explanations, comments, or markdown code blocks.
                        """, fileName, userStory, fullProjectContext);

                String generatedCode = this.ai.withLlm(options).generateText(prompt);
                Path filePath = generatedCodePath.resolve(fileName);
                if (filePath.getParent() != null) Files.createDirectories(filePath.getParent());
                Files.writeString(filePath, generatedCode);
                logger.info("Successfully wrote file: {}", filePath);
                generatedFiles.add(filePath);
            } catch (Exception e) {
                logger.error("Failed to generate or write file {}: {}", fileName, e.getMessage());
            }
        }

        Path testReadmePath = generateTestReadmeForStory(generatedCodePath, userStory);
        
        logger.info("Developer Tool finished for story. Generated {} files and a test README.", generatedFiles.size());
        return new DevelopmentResult(generatedFiles, testReadmePath);
    }

    private Path generateTestReadmeForStory(Path storyCodePath, String userStory) throws IOException {
        String readmeContent = String.format("""
        # Test Instructions for User Story

        ## User Story
        > %s

        ## How to Test

        This section should contain the `podman` or `curl` commands to test the functionality implemented in this user story.

        1.  **Build and Run the Application**
            If the application is not already running, navigate to the `generated-code` root directory and run:
            ```sh
            podman-compose up --build
            ```

        2.  **Execute Test Commands**
            *(The LLM should generate the specific curl commands to test the API endpoints related to this story, or instructions on how to verify the UI changes.)*

            ```sh
            # Example curl command:
            # curl -X GET http://localhost:8080/api/v1/items
            ```

        """, userStory);

        String safeStoryName = userStory.replaceAll("[^a-zA-Z0-9]", "_").substring(0, Math.min(userStory.length(), 40));
        Path readmePath = storyCodePath.resolve(String.format("README_test_%s.md", safeStoryName));
        Files.writeString(readmePath, readmeContent);
        logger.info("Successfully wrote test README to {}", readmePath);
        return readmePath;
    }
}
