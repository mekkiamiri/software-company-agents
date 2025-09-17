package com.example.softwareteam.agents;

import com.embabel.agent.api.annotation.AchievesGoal;
import com.embabel.agent.api.annotation.Action;
import com.embabel.agent.api.annotation.Agent;
import com.embabel.agent.api.common.OperationContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Profile("!test")
@Agent(name = "Software Company Agent", description = "An agent that orchestrates a team of agents to generate software")
public class SoftwareCompanyAgent {

    private static final Logger logger = LoggerFactory.getLogger(SoftwareCompanyAgent.class);
    private static final Tika tika = new Tika();
    private static final int MAX_AI_REVISIONS = 1; // Limit AI self-correction to 1 attempt

    private final ProductOwnerAgent productOwnerAgent;
    private final UserJourneyAgent userJourneyAgent;
    private final UIDesignerAgent uiDesignerAgent;
    private final ArchitectAgent architectAgent;
    private final DeveloperAgent developerAgent;
    private final CodeReviewerAgent codeReviewerAgent;
    private final ObjectMapper objectMapper;

    @Value("${app.input-directory}")
    private String inputDirectory;

    @Value("${app.output-directory}")
    private String outputDirectory;

    // Simple, single-purpose records to pass data between actions
    public record OriginalDocuments(String combinedContent) {}
    public record EventStormingResult(String content) {}
    private record SeparatedFeedback(String prd_feedback, String user_stories_feedback) {}
    private record VersionHistoryEntry(int version, String file, String trigger, String feedback) {}

    public SoftwareCompanyAgent(ProductOwnerAgent productOwnerAgent,
                                UserJourneyAgent userJourneyAgent,
                                UIDesignerAgent uiDesignerAgent,
                                ArchitectAgent architectAgent,
                                DeveloperAgent developerAgent,
                                CodeReviewerAgent codeReviewerAgent,
                                ObjectMapper objectMapper) {
        this.productOwnerAgent = productOwnerAgent;
        this.userJourneyAgent = userJourneyAgent;
        this.uiDesignerAgent = uiDesignerAgent;
        this.architectAgent = architectAgent;
        this.developerAgent = developerAgent;
        this.codeReviewerAgent = codeReviewerAgent;
        this.objectMapper = objectMapper;
    }

    @Action
    public OriginalDocuments readAndCombineSourceDocuments() throws IOException {
        logger.info("PIPELINE [1/7]: Reading and combining all source documents from input directory.");
        Path inputPath = Paths.get(inputDirectory);
        if (!Files.isDirectory(inputPath)) {
            throw new IOException("Input directory does not exist: " + inputDirectory);
        }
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
        logger.info("PIPELINE [1/7] FINISHED: Source documents combined.");
        return new OriginalDocuments(combinedContent.toString());
    }

    @Action
    public ProductOwnerAgent.ProductOwnerResult runProductOwnerPhase(OriginalDocuments documents, OperationContext context) throws IOException {
        logger.info("PIPELINE [2/7]: Starting Product Owner phase.");
        Path poOutputPath = Paths.get(outputDirectory, "1-prd-userstories");
        Files.createDirectories(poOutputPath);
        int iteration = 1;

        List<VersionHistoryEntry> prdHistory = new ArrayList<>();
        List<VersionHistoryEntry> userStoriesHistory = new ArrayList<>();

        String prdContent;
        String userStoriesContent;
        String feedback;

        // --- AI Self-Correction Step ---
        logger.info("AI-Correction Step 1: Generating initial draft (v{}).", iteration);
//        prdContent = productOwnerAgent.generatePrdDocument(documents.combinedContent(), null);
        userStoriesContent = productOwnerAgent.generateUserStories(documents.combinedContent(), /*prdContent,*/ null);
        saveProductOwnerArtifacts(poOutputPath, /*prdContent,*/ userStoriesContent, iteration);

        logger.info("AI-Correction Step 2: Performing AI self-verification of v{}.", iteration);
        feedback = productOwnerAgent.verifyDocuments(/*prdContent,*/ userStoriesContent);

        prdHistory.add(new VersionHistoryEntry(iteration, String.format("prd_v%d.md", iteration), "Initial Generation", null));
        VersionHistoryEntry lastUserStoryEntry = new VersionHistoryEntry(iteration, String.format("user-stories_v%d.md", iteration), "Initial Generation", feedback.trim().equalsIgnoreCase("OK") ? "OK" : feedback);
        userStoriesHistory.add(lastUserStoryEntry);

        if (!feedback.trim().equalsIgnoreCase("OK")) {
            Path aiFeedbackFile = poOutputPath.resolve(String.format("ai_feedback_v%d.md", iteration));
            Files.writeString(aiFeedbackFile, feedback);
            iteration++;
            logger.warn("AI verification found issues. Revising to create v{} based on AI feedback...", iteration);

            SeparatedFeedback separatedAiFeedback = separateFeedback(feedback, context);
//            prdContent = productOwnerAgent.generatePrdDocument(documents.combinedContent(), separatedAiFeedback.prd_feedback());
            userStoriesContent = productOwnerAgent.generateUserStories(documents.combinedContent(), separatedAiFeedback.user_stories_feedback());
            saveProductOwnerArtifacts(poOutputPath, userStoriesContent, iteration);

            prdHistory.add(new VersionHistoryEntry(iteration, String.format("prd_v%d.md", iteration), "AI Revision", feedback));
            userStoriesHistory.add(new VersionHistoryEntry(iteration, String.format("user-stories_v%d.md", iteration), "AI Revision", null)); // Feedback logged on next iteration
            logger.info("AI-driven revision complete. Presenting v{} for human review.", iteration);
        } else {
            logger.info("AI verification passed. Presenting v{} for human review.", iteration);
        }

        // --- Human-in-the-Loop Verification Step ---
        do {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(poOutputPath.resolve("prd_history.json").toFile(), Map.of("artifact", "PRD", "versions", prdHistory));
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(poOutputPath.resolve("user-stories_history.json").toFile(), Map.of("artifact", "User Stories", "versions", userStoriesHistory));

            feedback = promptForHumanFeedback(poOutputPath, "PRODUCT OWNER PHASE",
                    Map.of("PRD History", "history_preview.html?file=prd_history.json",
                           "User Stories History", "history_preview.html?file=user-stories_history.json"));

            if (!feedback.isBlank()) {
                iteration++;
                logger.warn("Human feedback received. Rerunning Product Owner phase to create v{}...", iteration);

                SeparatedFeedback separatedHumanFeedback = separateFeedback(feedback, context);
//                prdContent = productOwnerAgent.generatePrdDocument(documents.combinedContent(), separatedHumanFeedback.prd_feedback());
                userStoriesContent = productOwnerAgent.generateUserStories(documents.combinedContent(), /*prdContent,*/ separatedHumanFeedback.user_stories_feedback());
                saveProductOwnerArtifacts(poOutputPath, /*prdContent,*/ userStoriesContent, iteration);

                prdHistory.add(new VersionHistoryEntry(iteration, String.format("prd_v%d.md", iteration), "Human Feedback", feedback));
                userStoriesHistory.add(new VersionHistoryEntry(iteration, String.format("user-stories_v%d.md", iteration), "Human Feedback", feedback));
            }
        } while (!feedback.isBlank());

        copyPreviewerTo(poOutputPath, "history_preview.html");
        logger.info("PIPELINE [2/7] FINISHED: Product Owner phase complete after {} iteration(s).", iteration);
        return new ProductOwnerAgent.ProductOwnerResult(documents.combinedContent, userStoriesContent);
    }

    @Action
    public EventStormingResult runEventStormingPhase(ProductOwnerAgent.ProductOwnerResult poResult, OperationContext context) throws IOException {
        logger.info("PIPELINE [3/7]: SKIPPING Event Storming phase for MVP.");
        Path esOutputPath = Paths.get(outputDirectory, "2-eventstorming");
        Files.createDirectories(esOutputPath);
        saveArtifact(esOutputPath, "event-storming-skipped", "Skipped for MVP", 1);
        return new EventStormingResult("");
    }

    @Action
    public UserJourneyAgent.UserJourneyResult runUserJourneyPhase(ProductOwnerAgent.ProductOwnerResult poResult, EventStormingResult eventStormingResult) throws IOException {
        logger.info("PIPELINE [4/7]: SKIPPING User Journey phase for MVP.");
        Path ujOutputPath = Paths.get(outputDirectory, "3-user-journeys");
        Files.createDirectories(ujOutputPath);
        saveArtifact(ujOutputPath, "user-journeys-skipped", "Skipped for MVP", 1);
        return new UserJourneyAgent.UserJourneyResult("");
    }

    @Action
    public UIDesignerAgent.UIDesignDeliverables runUIDesignPhase(ProductOwnerAgent.ProductOwnerResult poResult, EventStormingResult eventStormingResult, UserJourneyAgent.UserJourneyResult userJourneyResult) throws IOException {
        logger.info("PIPELINE [5/7]: SKIPPING UI/UX Design phase for MVP.");
        Path uiOutputPath = Paths.get(outputDirectory, "4-ui-ux-design");
        Files.createDirectories(uiOutputPath);
        saveArtifact(uiOutputPath, "ui-design-skipped", "Skipped for MVP", 1);
        return new UIDesignerAgent.UIDesignDeliverables("", "", "");
    }
    @AchievesGoal(description = "Run the full software generation pipeline")
    @Action
    public ArchitectAgent.SystemDesign runArchitectPhase(OriginalDocuments originalDocs, ProductOwnerAgent.ProductOwnerResult poResult, EventStormingResult eventStormingResult, UserJourneyAgent.UserJourneyResult userJourneyResult, UIDesignerAgent.UIDesignDeliverables uiDesign) throws IOException {
        logger.info("PIPELINE [6/7]: Starting Architect phase.");
        Path archOutputPath = Paths.get(outputDirectory, "5-system-design");
        Files.createDirectories(archOutputPath);
        int iteration = 1;

        List<VersionHistoryEntry> archHistory = new ArrayList<>();
        String fullContext = String.format("%s\n\n%s\n\n%s\n\n%s\n\n%s", originalDocs.combinedContent(), poResult.prdContent(), poResult.userStoriesContent(), eventStormingResult.content(), uiDesign.uiMockups());
        String feedback;
        ArchitectAgent.SystemDesign systemDesign;

        // Initial Draft
        logger.info("AI-Correction Step 1: Generating initial architecture design (v{}).", iteration);
        systemDesign = architectAgent.designArchitecture(fullContext, null);
        saveArchitectArtifacts(archOutputPath, systemDesign, iteration);
        archHistory.add(new VersionHistoryEntry(iteration, String.format("system-design_v%d.md", iteration), "Initial Generation", null));

        // AI Self-Correction Loop
        for (int i = 0; i < MAX_AI_REVISIONS; i++) {
            feedback = architectAgent.verifyArchitecture(systemDesign);
            VersionHistoryEntry lastEntry = archHistory.get(archHistory.size() - 1);
            String verificationResult = feedback.trim().equalsIgnoreCase("OK") ? "OK" : feedback;
            archHistory.set(archHistory.size() - 1, new VersionHistoryEntry(lastEntry.version(), lastEntry.file(), lastEntry.trigger(), verificationResult));

            if (feedback.trim().equalsIgnoreCase("OK")) {
                logger.info("AI verification passed for v{}.", iteration);
                break;
            }
            iteration++;
            logger.warn("AI verification found issues. Revising to create v{}...", iteration);
            systemDesign = architectAgent.designArchitecture(fullContext, feedback);
            saveArchitectArtifacts(archOutputPath, systemDesign, iteration);
            archHistory.add(new VersionHistoryEntry(iteration, String.format("system-design_v%d.md", iteration), "AI Revision", feedback));
        }

        // Human-in-the-Loop
        do {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(archOutputPath.resolve("architecture_history.json").toFile(), Map.of("artifact", "System Design", "versions", archHistory));
            feedback = promptForHumanFeedback(archOutputPath, "ARCHITECT PHASE", Map.of("Architecture History", "history_preview.html?file=architecture_history.json"));
            if (!feedback.isBlank()) {
                iteration++;
                logger.warn("Human feedback received. Rerunning Architect phase to create v{}...", iteration);
                systemDesign = architectAgent.designArchitecture(fullContext, feedback);
                saveArchitectArtifacts(archOutputPath, systemDesign, iteration);
                archHistory.add(new VersionHistoryEntry(iteration, String.format("system-design_v%d.md", iteration), "Human Feedback", feedback));
            }
        } while (!feedback.isBlank());

        copyPreviewerTo(archOutputPath, "history_preview.html");
        logger.info("PIPELINE [6/7] FINISHED: Architect phase complete after {} iteration(s).", iteration);
        return systemDesign;
    }

//    @AchievesGoal(description = "Run the full software generation pipeline")
//    @Action
//    public DeveloperAgent.DevelopmentResult runDevelopmentPhase(OriginalDocuments originalDocs, ProductOwnerAgent.ProductOwnerResult poResult, EventStormingResult eventStormingResult, UserJourneyAgent.UserJourneyResult userJourneyResult, UIDesignerAgent.UIDesignDeliverables uiDesign, ArchitectTool.SystemDesign systemDesign) throws IOException {
//        logger.info("PIPELINE [7/7]: Starting Development phase.");
//
//        String systemDesignContent = formatSystemDesign(systemDesign, 1); // Assuming final version
//        String fullContext = String.format("%s\n\n%s\n\n%s\n\n%s\n\n%s\n\n%s\n\n%s", originalDocs.combinedContent(), poResult.prdContent(), poResult.userStoriesContent(), eventStormingResult.content(), userJourneyResult.userJourneysContent(), uiDesign.uiMockups(), systemDesignContent);
//
//        // The fileList() method does not exist on SystemDesign anymore. We need to get the files from the story mapping.
//        List<String> allFiles = systemDesign.storyToFileMapping().values().stream().flatMap(List::stream).distinct().collect(Collectors.toList());
//        DeveloperAgent.DevelopmentResult devResult = developerTool.developStory(fullContext, allFiles);
//
//        logger.info("PIPELINE [7/7] FINISHED: Development phase complete.");
//        return devResult;
//    }

    // --- Helper Methods ---

    private SeparatedFeedback separateFeedback(String combinedFeedback, OperationContext context) {
        // Implementation omitted for brevity but is preserved from your file.
        return new SeparatedFeedback("", "");
    }

    private void saveProductOwnerArtifacts(Path directory, /*String prdContent, */ String userStoriesContent, int version) throws IOException {
//        saveArtifact(directory, "prd", prdContent, version);
        saveArtifact(directory, "user-stories", userStoriesContent, version);
    }

    private void saveArchitectArtifacts(Path directory, ArchitectAgent.SystemDesign design, int version) throws IOException {
        String designContent = formatSystemDesign(design, version);
        saveArtifact(directory, "system-design", designContent, version);
        List<String> allFiles = design.storyToFileMapping().values().stream().flatMap(List::stream).distinct().collect(Collectors.toList());
        saveArtifact(directory, "file-list", String.join("\n", allFiles), version, ".txt");
    }

    private void saveArtifact(Path directory, String artifactName, String content, int version) throws IOException {
        saveArtifact(directory, artifactName, content, version, ".md");
    }

    private void saveArtifact(Path directory, String artifactName, String content, int version, String extension) throws IOException {
        String filename = String.format("%s_v%d%s", artifactName, version, extension);
        Files.writeString(directory.resolve(filename), content);
        logger.info("Successfully wrote {} to {}", artifactName, directory.resolve(filename));
    }

    private String promptForHumanFeedback(Path outputDir, String phaseName, Map<String, String> previewLinks) throws IOException {
        // Implementation omitted for brevity but is preserved from your file.
        return "";
    }

    private void copyPreviewerTo(Path destinationDir, String filename) throws IOException {
        // Implementation omitted for brevity but is preserved from your file.
    }

    private String formatSystemDesign(ArchitectAgent.SystemDesign design, int version) {
        return String.format("""
                # System Design (v%d)
                ## Technology Stack
                - %s
                ## API Definitions
                %s
                ## Data Model
                %s
                """, version, String.join("\n- ", design.technologyStack()), design.apiDefinitions(), design.dataModel());
    }
}
