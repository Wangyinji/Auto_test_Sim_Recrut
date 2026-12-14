package fr.isep.simrecrut.service.assessment;

import static fr.isep.simrecrut.dto.assessment.CandidateCaseDtos.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import fr.isep.simrecrut.common.id.PublicIdGenerator;
import fr.isep.simrecrut.domain.assessment.CaseMatchingEngine;
import fr.isep.simrecrut.entity.assessment.AssessmentCase;
import fr.isep.simrecrut.entity.identity.AccountRole;
import fr.isep.simrecrut.entity.job.JobVersion;
import fr.isep.simrecrut.integration.pdf.CaseFileStore;
import fr.isep.simrecrut.integration.pdf.LocalCvFactExtractor;
import fr.isep.simrecrut.mapper.assessment.CandidateCaseMapper;
import fr.isep.simrecrut.mapper.assessment.CandidateCaseMapper.*;
import fr.isep.simrecrut.mapper.identity.RoleMapper;
import fr.isep.simrecrut.security.currentuser.AccountPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CandidateCaseService {
    private static final String SNAPSHOT_VERSION = "professional-facts-v1";
    private final CandidateCaseMapper db;
    private final RoleMapper roles;
    private final ObjectMapper json;
    private final CaseJson caseJson;
    private final PublicIdGenerator ids;
    private final CaseFileStore files;
    private final CaseConfiguration configuration;
    private final CaseMatchingEngine matching;
    private final TransactionTemplate tx;
    private final String protocolCode;
    private fr.isep.simrecrut.workspace.UserResumeServices resumes;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setResumes(fr.isep.simrecrut.workspace.UserResumeServices value) { this.resumes = value; }

    public CandidateCaseService(CandidateCaseMapper db, RoleMapper roles, ObjectMapper json, PublicIdGenerator ids,
            CaseFileStore files, CaseConfiguration configuration, CaseMatchingEngine matching,
            PlatformTransactionManager transactions,
            @Value("${simrecrut.cases.protocol-version:}") String protocolCode) {
        this.db = db; this.roles = roles; this.json = json; this.ids = ids; this.files = files;
        this.caseJson = new CaseJson(json);
        this.configuration = configuration; this.matching = matching;
        this.tx = new TransactionTemplate(transactions); this.protocolCode = protocolCode;
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:create')")
    public OperationResult<JsonNode> create(AccountPrincipal actor, String key, CreateCaseRequest body) {
        return mutation(actor, key, "", "CREATE", body, ignored -> {
            JobVersion job = db.published(body.jobVersionId());
            if (job == null) throw new CaseException(409, "JOB_UNAVAILABLE", "Select a current published job version.");
            List<Protocol> choices = db.protocols(job.matchingRuleVersionId, protocolCode);
            if (choices.size() != 1) throw CaseException.dependency();
            configuration.load(job, choices.get(0));
            AssessmentCase row = new AssessmentCase();
            row.publicId = ids.nextId(); row.candidateUserId = actor.userId(); row.jobVersionId = job.id;
            row.protocolVersionId = choices.get(0).id(); row.processingStatus = "AWAITING_UPLOAD";
            row.privacyStatus = "ACTIVE"; row.cleanupStatus = "NONE";
            row.stage = "UPLOAD"; row.revisionNo = 1L; row.purgeAfter = now().plusHours(24);
            changed(db.insert(row));
            return new Applied(row, 201, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:list')")
    public CasePage list(AccountPrincipal actor, int page, int size) {
        if (page < 1 || page > 100000 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination.");
        return tx.execute(ignored -> {
            boolean resultsAllowed = roles.findPermissionCodesByUserId(actor.userId()).contains("simrecrut:case:results");
            Map<Long, JobVersion> jobs = new HashMap<>();
            return new CasePage(db.list(actor.userId(), (page - 1) * size, size).stream().map(row -> {
                JobVersion job = jobs.computeIfAbsent(row.jobVersionId, ignoredId -> job(row));
                return new CaseSummary(row.publicId, job.title, row.processingStatus,
                        row.createdAt, row.purgeAfter, job.versionNo, row.uploadedAt,
                        resultsAllowed && "AUTOMATED_COMPLETE".equals(row.processingStatus) ? historySummary(row) : null);
            }).toList(), db.count(actor.userId()), page, size);
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:list')")
    public CaseStatus status(AccountPrincipal actor, String id) {
        AssessmentCase row = owned(actor, db.find(validId(id)), false);
        String diagnostic = row.safeErrorCode == null ? null : switch (row.safeErrorCode) {
            case LocalCvFactExtractor.UNAVAILABLE -> "CV extraction is temporarily unavailable. Retry the extraction if available.";
            case LocalCvFactExtractor.NO_SOURCE -> "The professional sections could not be read. Start a new case with a clear, concise PDF.";
            case LocalCvFactExtractor.INVALID_DRAFT -> "The extracted facts could not be verified. Start a new case with a clearer PDF.";
            default -> "Processing failed. Use the permitted retry action.";
        };
        return new CaseStatus(id, row.processingStatus, row.stage, "FAILED_RETRYABLE".equals(row.processingStatus),
                row.safeErrorCode, diagnostic,
                row.cleanupStatus, row.updatedAt, row.confirmedAt, row.purgeAfter);
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:upload')")
    public OperationResult<JsonNode> upload(AccountPrincipal actor, String id, String key, String filename, byte[] data)
            throws java.io.IOException {
        owned(actor, db.find(validId(id)), false);
        files.validate(filename, data);
        String staged = files.stage(id, data);
        boolean[] retained = {false};
        try {
            return mutation(actor, key, id, "UPLOAD", Map.of("filename", filename, "sha256", hash(data)), row -> {
                state(row, "AWAITING_UPLOAD");
                changed(db.insertArtifact(row.id, staged, data.length, hash(data), row.purgeAfter));
                row.processingStatus = "EXTRACTING"; row.stage = "EXTRACTION"; row.uploadedAt = now(); save(row);
                enqueue(row, "CASE_EXTRACT");
                retained[0] = true;
                return new Applied(row, 202, action(row));
            });
        } finally {
            if (!retained[0]) files.discard(staged);
        }
    }

    /** Reuse the confirmed facts of a library CV instead of uploading the PDF again; no file is stored. */
    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:upload')")
    public OperationResult<JsonNode> fromResume(AccountPrincipal actor, String id, String key, ResumeSourceRequest body) {
        if (resumes == null) throw CaseException.dependency();
        validId(id);
        JsonNode professional;
        try { professional = resumes.confirmedProfessional(actor.userId(), body.resumeId()); }
        catch (fr.isep.simrecrut.service.resume.ResumeException error) {
            throw new CaseException(409, "RESUME_UNAVAILABLE", "Choose a confirmed CV from your library.");
        } catch (RuntimeException error) { throw error; }
        catch (Exception error) { throw CaseException.dependency(); }
        return mutation(actor, key, id, "FROM_RESUME", body, row -> {
            state(row, "AWAITING_UPLOAD");
            ObjectNode draft = json.createObjectNode();
            draft.set("professional", professional.deepCopy());
            draft.putArray("warnings").add("These facts come from your CV library. Check them against this job before confirming.");
            draft = fr.isep.simrecrut.workspace.Facts.validate(draft);
            draft.put("extractionVersion", "library-cv");
            draft.putArray("confirmedAbsent");
            row.draftJson = draft.toString(); row.processingStatus = "REVIEW_REQUIRED"; row.stage = "REVIEW";
            row.uploadedAt = now(); save(row);
            return new Applied(row, 200, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:edit')")
    public ReviewDraft draft(AccountPrincipal actor, String id) {
        return tx.execute(ignored -> {
            AssessmentCase row = owned(actor, db.find(validId(id)), false); state(row, "REVIEW_REQUIRED");
            JsonNode draft = caseJson.read(row.draftJson);
            List<String> unresolved = matching.unresolved(draft, job(row), requirements(row), bundle(row), currentMonth());
            return new ReviewDraft(id, row.revisionNo, draft.path("professional"), strings(draft.path("confirmedAbsent")),
                    unresolved, strings(draft.path("warnings")));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:edit')")
    public OperationResult<JsonNode> saveDraft(AccountPrincipal actor, String id, String key, UpdateDraftRequest body) {
        return mutation(actor, key, id, "EDIT", body, row -> {
            state(row, "REVIEW_REQUIRED"); revision(row, body.revision());
            row.draftJson = matching.draft(body.professional(), body.confirmedAbsent(), caseJson.read(row.draftJson)).toString();
            save(row); return new Applied(row, 200, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:confirm')")
    public OperationResult<JsonNode> confirm(AccountPrincipal actor, String id, String key, ConfirmRequest body) {
        return mutation(actor, key, id, "CONFIRM", body, row -> {
            state(row, "REVIEW_REQUIRED"); revision(row, body.revision());
            if (!Boolean.TRUE.equals(body.confirmed())) throw new IllegalArgumentException("Explicit confirmation is required.");
            JsonNode draft = caseJson.read(row.draftJson); CaseConfiguration.Bundle bundle = bundle(row);
            String referenceMonth = currentMonth();
            matching.calculate(draft, job(row), requirements(row), bundle, referenceMonth);
            changed(db.insertSnapshot(row.id, SNAPSHOT_VERSION, draft.path("professional").toString()));
            row.confirmedAbsentJson = draft.path("confirmedAbsent").toString(); row.draftJson = null;
            row.assessmentReferenceMonth = referenceMonth; row.confirmedAt = now(); row.purgeAfter = row.confirmedAt.plusDays(30);
            row.processingStatus = "CONFIRMED"; row.stage = "READY"; row.cleanupStatus = "PENDING";
            save(row); enqueue(row, "CASE_CLEANUP"); return new Applied(row, 200, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:run')")
    public OperationResult<JsonNode> run(AccountPrincipal actor, String id, String key) {
        return mutation(actor, key, id, "RUN", Map.of(), row -> {
            state(row, "CONFIRMED");
            CaseConfiguration.Bundle bundle = bundle(row);
            matching.calculate(snapshot(row), job(row), requirements(row), bundle, row.assessmentReferenceMonth);
            row.processingStatus = "AUTOMATED_RUNNING"; row.stage = "MATCHING"; row.automatedStartedAt = now();
            save(row); enqueue(row, "CASE_ASSESS"); return new Applied(row, 202, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:run')")
    public OperationResult<JsonNode> retry(AccountPrincipal actor, String id, String key) {
        return mutation(actor, key, id, "RETRY", Map.of(), row -> {
            state(row, "FAILED_RETRYABLE");
            String type = row.confirmedAt == null ? "CASE_EXTRACT" : "CASE_ASSESS";
            if (db.requeue(id, type) != 1) throw CaseException.conflict();
            row.processingStatus = row.confirmedAt == null ? "EXTRACTING" : "AUTOMATED_RUNNING";
            row.safeErrorCode = null; save(row); return new Applied(row, 202, action(row));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:results')")
    public CaseResult results(AccountPrincipal actor, String id) {
        return tx.execute(ignored -> {
            AssessmentCase row = owned(actor, db.find(validId(id)), false);
            if (row.confirmedAt == null) throw CaseException.conflict();
            JobVersion job = job(row);
            return new CaseResult(id, row.processingStatus,
                    new PublicJob(job.jobPublicId, job.publicId, job.versionNo, job.title),
                    publicObjective(saved(row, "PROFESSIONAL")), new Privacy(row.purgeAfter, true));
        });
    }

    @PreAuthorize("hasRole('CANDIDATE') and hasAuthority('simrecrut:case:delete')")
    public OperationResult<JsonNode> delete(AccountPrincipal actor, String id, String key) {
        return mutation(actor, key, id, "DELETE", Map.of(), row -> {
            if (!"PURGING".equals(row.privacyStatus)) startPurge(row, "USER_REQUEST");
            return new Applied(row, 202, new DeleteResult(id, "PURGING"));
        });
    }

    private OperationResult<JsonNode> mutation(AccountPrincipal actor, String key, String id, String action,
            Object payload, Function<AssessmentCase, Applied> work) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{16,128}")) throw new IllegalArgumentException("Invalid Idempotency-Key.");
        String hash = hash((action + ":" + id + ":" + caseJson.write(payload)).getBytes(StandardCharsets.UTF_8));
        return tx.execute(ignored -> {
            authorize(actor, action);
            Receipt previous = db.receipt(actor.userId(), key);
            AssessmentCase row = id.isEmpty() ? null : db.lock(validId(id));
            if (previous != null) {
                if (previous.httpStatus() == 410) throw CaseException.missing();
                if (!previous.requestHash().equals(hash) || !previous.action().equals(action)
                        || !id.isEmpty() && !previous.casePublicId().equals(id)) throw CaseException.conflict();
                if (!action.equals("DELETE")) owned(actor, id.isEmpty() ? db.lock(previous.casePublicId()) : row, false);
                else if (row != null) owned(actor, row, true);
                return new OperationResult<>(previous.httpStatus(), caseJson.read(previous.responseJson()));
            }
            if (!id.isEmpty()) owned(actor, row, action.equals("DELETE"));
            Applied applied = work.apply(row);
            JsonNode response = json.valueToTree(applied.data());
            changed(db.insertReceipt(actor.userId(), key, hash, applied.row().publicId, action, applied.status(), response.toString()));
            changed(db.audit(actor.userId(), "CASE_" + action, hash(applied.row().publicId.getBytes(StandardCharsets.UTF_8))));
            return new OperationResult<>(applied.status(), response);
        });
    }

    private void authorize(AccountPrincipal actor, String action) {
        String permission = switch (action) { case "RETRY" -> "run";
            case "FROM_RESUME" -> "upload";
            default -> action.toLowerCase(Locale.ROOT); };
        if (actor == null || db.lockActor(actor.userId(), actor.securityVersion()) == null
                || roles.findByUserId(actor.userId()).stream().noneMatch(r -> r.getRoleCode() == AccountRole.CANDIDATE)
                || !roles.findPermissionCodesByUserId(actor.userId()).contains("simrecrut:case:" + permission)) {
            throw new AccessDeniedException("Access denied.");
        }
    }
    private AssessmentCase owned(AccountPrincipal actor, AssessmentCase row, boolean deleting) {
        if (row == null || actor == null || row.candidateUserId != actor.userId()
                || !deleting && (!"ACTIVE".equals(row.privacyStatus) || !db.retained(row.id))) {
            throw CaseException.missing();
        }
        return row;
    }
    private void startPurge(AssessmentCase row, String reason) {
        row.privacyStatus = "PURGING"; row.draftJson = null; row.cleanupStatus = "PENDING"; row.deletionReason = reason;
        db.cancelTasks(row.publicId); save(row); enqueue(row, "CASE_PURGE");
    }
    private CaseConfiguration.Bundle bundle(AssessmentCase row) { return configuration.load(job(row), db.protocol(row.protocolVersionId)); }
    private JobVersion job(AssessmentCase row) {
        JobVersion job = db.job(row.jobVersionId); if (job == null) throw CaseException.dependency(); return job;
    }
    private JsonNode requirements(AssessmentCase row) {
        ArrayNode values = json.createArrayNode(); db.requirements(row.jobVersionId).forEach(s -> values.add(caseJson.read(s))); return values;
    }
    private JsonNode snapshot(AssessmentCase row) {
        ObjectNode result = json.createObjectNode(); result.set("professional", caseJson.read(db.snapshot(row.id)));
        result.set("confirmedAbsent", caseJson.read(row.confirmedAbsentJson)); return result;
    }
    private JsonNode historySummary(AssessmentCase row) {
        ObjectNode summary = json.createObjectNode();
        JsonNode result = saved(row, "PROFESSIONAL");
        JsonNode score = result == null ? null : result.get("displayScore");
        if (score != null && score.isNumber() && Double.isFinite(score.asDouble())
                && score.asDouble() >= 0 && score.asDouble() <= 100) summary.set("objective", score);
        return summary;
    }
    private JsonNode saved(AssessmentCase row, String method) {
        String data = db.savedResult(row.id, method); return data == null ? null : caseJson.read(data);
    }
    private JsonNode publicObjective(JsonNode result) {
        if (result == null) return null;
        ObjectNode data = json.createObjectNode();
        for (String field : List.of("score", "displayScore", "decision", "strengths", "gaps")) data.set(field, result.path(field));
        return data;
    }
    private void save(AssessmentCase row) { changed(db.update(row)); row.revisionNo++; }
    private void enqueue(AssessmentCase row, String type) { changed(db.enqueue(ids.nextId(), row.publicId, type)); }
    private CaseAction action(AssessmentCase row) { return new CaseAction(row.publicId, row.processingStatus, row.revisionNo, row.purgeAfter); }
    private void state(AssessmentCase row, String required) { if (!required.equals(row.processingStatus)) throw CaseException.conflict(); }
    private void revision(AssessmentCase row, long value) { if (row.revisionNo != value) throw CaseException.conflict(); }
    private void changed(int count) { if (count != 1) throw CaseException.conflict(); }
    private String validId(String id) {
        if (id == null || !id.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new IllegalArgumentException("Invalid case ID."); return id;
    }
    private List<String> strings(JsonNode values) {
        List<String> out = new ArrayList<>(); values.forEach(v -> out.add(v.asText())); return out;
    }
    public static String hash(byte[] data) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }
    private LocalDateTime now() { return LocalDateTime.now(ZoneOffset.UTC); }
    private String currentMonth() { return YearMonth.now(ZoneOffset.UTC).toString(); }
    private record Applied(AssessmentCase row, int status, Object data) { }
}
