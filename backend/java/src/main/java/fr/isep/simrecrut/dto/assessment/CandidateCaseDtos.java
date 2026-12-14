package fr.isep.simrecrut.dto.assessment;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

public final class CandidateCaseDtos {
    private CandidateCaseDtos() { }
    public interface StrictRequest {
        @JsonAnySetter default void rejectUnknown(String name, JsonNode value) {
            throw new IllegalArgumentException("Unsupported case request field.");
        }
    }
    public record CreateCaseRequest(@NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}")
            String jobVersionId) implements StrictRequest { }
    public record UpdateDraftRequest(@NotNull JsonNode professional, @NotNull @Positive Long revision,
            @Size(max = 5) List<@NotBlank String> confirmedAbsent) implements StrictRequest { }
    public record ConfirmRequest(@NotNull @Positive Long revision, @NotNull @AssertTrue Boolean confirmed)
            implements StrictRequest { }
    public record ResumeSourceRequest(@NotBlank @Pattern(regexp = "[a-f0-9]{32}") String resumeId)
            implements StrictRequest { }
    public record EmptyRequest() implements StrictRequest { }
    public record CaseAction(String caseId, String processingStatus, long revision, LocalDateTime expiresAt) { }
    public record CaseStatus(String caseId, String processingStatus, String stage, boolean retryable,
            String errorCode, String message, String cleanupStatus, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDateTime updatedAt,
            @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDateTime confirmedAt,
            @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDateTime expiresAt) { }
    public record CaseSummary(String caseId, String jobTitle, String processingStatus,
            LocalDateTime createdAt, LocalDateTime purgeAt, int version, LocalDateTime uploadedAt,
            JsonNode resultSummary) { }
    public record CasePage(List<CaseSummary> items, long total, int page, int pageSize) { }
    public record ReviewDraft(String caseId, long revision, JsonNode professional, List<String> confirmedAbsent,
            List<String> unresolvedRequiredFields, List<String> extractionWarnings) { }
    public record PublicJob(String jobId, String jobVersionId, int version, String title) { }
    public record Privacy(LocalDateTime purgeAt, boolean canDeleteNow) { }
    public record CaseResult(String caseId, String automatedStatus, PublicJob job, JsonNode objective,
            Privacy privacy) { }
    public record DeleteResult(String caseId, String status) { }
    public record ObjectiveView(BigDecimal score, BigDecimal displayScore, String decision,
            List<String> strengths, List<String> gaps) { }
    public record OperationResult<T>(int status, T data) { }
}
