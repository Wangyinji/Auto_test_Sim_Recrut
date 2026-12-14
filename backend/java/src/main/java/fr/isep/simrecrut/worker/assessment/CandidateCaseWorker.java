package fr.isep.simrecrut.worker.assessment;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import fr.isep.simrecrut.common.id.PublicIdGenerator;
import fr.isep.simrecrut.domain.assessment.CaseMatchingEngine;
import fr.isep.simrecrut.dto.assessment.CandidateCaseDtos.DeleteResult;
import fr.isep.simrecrut.entity.assessment.AssessmentCase;
import fr.isep.simrecrut.entity.job.JobVersion;
import fr.isep.simrecrut.integration.pdf.CaseFileStore;
import fr.isep.simrecrut.integration.pdf.LocalCvFactExtractor;
import fr.isep.simrecrut.mapper.assessment.CandidateCaseMapper;
import fr.isep.simrecrut.mapper.assessment.CandidateCaseMapper.*;
import fr.isep.simrecrut.service.assessment.*;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@EnableScheduling
public class CandidateCaseWorker {
    private static final Logger LOG = LoggerFactory.getLogger(CandidateCaseWorker.class);
    private final CandidateCaseMapper db;
    private final ObjectMapper json;
    private final CaseFileStore files;
    private final LocalCvFactExtractor extraction;
    private final CaseMatchingEngine matching;
    private final CaseConfiguration configuration;
    private final PublicIdGenerator ids;
    private final TransactionTemplate tx;
    private final String workerId = UUID.randomUUID().toString();
    private final ExecutorService workers = Executors.newFixedThreadPool(2);
    private final ScheduledExecutorService heartbeats = Executors.newScheduledThreadPool(2);
    private final Semaphore capacity = new Semaphore(2);

    public CandidateCaseWorker(CandidateCaseMapper db, ObjectMapper json, CaseFileStore files,
            LocalCvFactExtractor extraction, CaseMatchingEngine matching, CaseConfiguration configuration,
            PublicIdGenerator ids, PlatformTransactionManager transactions) {
        this.db = db; this.json = json; this.files = files; this.extraction = extraction; this.matching = matching;
        this.configuration = configuration; this.ids = ids;
        tx = new TransactionTemplate(transactions);
        LOG.info("Candidate case worker started: {}", workerId);
    }

    @Scheduled(fixedDelay = 1000, initialDelay = 2000)
    public void dispatch() {
        try {
            for (Task task : db.pendingTasks()) {
                if (!capacity.tryAcquire()) return;
                try { workers.execute(() -> { try { execute(task); } finally { capacity.release(); } }); }
                catch (RejectedExecutionException exception) { capacity.release(); return; }
            }
        } catch (Exception exception) { LOG.warn("Candidate task dispatch is temporarily unavailable."); }
    }

    /** Claim and every write recheck both the lease and the parent's privacy/retention state. */
    public void execute(Task pending) {
        Lease lease = tx.execute(ignored -> {
            AssessmentCase row = db.lock(pending.resourcePublicId());
            if (row == null) return null;
            Task task = db.lockTask(pending.id());
            if (task == null || !(task.status().equals("QUEUED") || task.status().equals("RUNNING"))) return null;
            if (!permitted(row, task.taskType())) return null;
            if (task.attemptCount() >= task.maxAttempts()) {
                // Expired final attempts are finalized, rather than left permanently RUNNING.
                if (task.leaseToken() == null || db.expireTask(task.id()) != 1) return null;
                row.safeErrorCode = "ATTEMPTS_EXHAUSTED";
                if (task.taskType().equals("CASE_EXTRACT") || task.taskType().equals("CASE_ASSESS")) {
                    row.processingStatus = "FAILED_FINAL"; save(row);
                }
                return null;
            }
            String token = UUID.randomUUID().toString();
            if (db.claim(task.id(), token, workerId) != 1) return null;
            return new Lease(task.id(), token, row.publicId, task.taskType(), task.attemptCount() + 1, task.maxAttempts());
        });
        if (lease == null) return;
        ScheduledFuture<?> heartbeat = heartbeats.scheduleAtFixedRate(() -> {
            try { db.heartbeat(lease.id(), lease.token()); }
            catch (Exception exception) { LOG.warn("Candidate task heartbeat failed; stale writes remain blocked."); }
        }, 30, 30, TimeUnit.SECONDS);
        try {
            switch (lease.type()) {
                case "CASE_EXTRACT" -> extract(lease);
                case "CASE_ASSESS" -> assess(lease);
                case "CASE_CLEANUP" -> cleanup(lease);
                case "CASE_PURGE" -> purge(lease);
                default -> throw new IllegalStateException("Unsupported case task.");
            }
        } catch (Exception exception) { fail(lease, exception); }
        finally { heartbeat.cancel(false); }
    }

    private void extract(Lease lease) throws Exception {
        AssessmentCase row = db.find(lease.caseId());
        if (row == null) return;
        String path = db.artifact(row.id);
        if (path == null) throw new IllegalArgumentException("The original PDF is unavailable.");
        byte[] pdf = files.read(path);
        Protocol protocol = db.protocol(row.protocolVersionId);
        ObjectNode draft = extraction.extract(pdf,
                () -> configuration.load(db.job(row.jobVersionId), protocol).rule().path("catalogs"));
        draft.putArray("confirmedAbsent");
        guarded(lease, current -> {
            current.draftJson = draft.toString(); current.processingStatus = "REVIEW_REQUIRED";
            current.stage = "REVIEW"; current.safeErrorCode = null; save(current);
            finish(lease, "SUCCEEDED");
        });
    }

    private void assess(Lease lease) {
        AssessmentCase row = db.find(lease.caseId());
        if (row == null) return;
        JobVersion job = db.job(row.jobVersionId);
        CaseConfiguration.Bundle config = configuration.load(job, db.protocol(row.protocolVersionId));
        // A retry keeps the score that was already saved.
        if (db.savedResult(row.id, "PROFESSIONAL") == null) {
            ObjectNode draft = json.createObjectNode(); draft.set("professional", read(db.snapshot(row.id)));
            draft.set("confirmedAbsent", read(row.confirmedAbsentJson));
            ArrayNode requirements = json.createArrayNode(); db.requirements(row.jobVersionId).forEach(s -> requirements.add(read(s)));
            JsonNode result = matching.calculate(draft, job, requirements, config, row.assessmentReferenceMonth);
            guarded(lease, current -> {
                changed(db.saveResult(current.id, "PROFESSIONAL", result.toString()));
                changed(db.writeMatching(current.id, job.matchingRuleVersionId));
                changed(db.writeObjective(current.id, current.protocolVersionId, config.protocol().tRule()));
                current.stage = "FINALIZING"; save(current);
            });
        }
        guarded(lease, current -> {
            if (db.savedResult(current.id, "PROFESSIONAL") == null) throw CaseException.conflict();
            current.processingStatus = "AUTOMATED_COMPLETE"; current.stage = "COMPLETE";
            current.automatedCompletedAt = now(); current.purgeAfter = current.automatedCompletedAt.plusDays(30); current.safeErrorCode = null;
            save(current); finish(lease, "SUCCEEDED");
        });
    }

    private void cleanup(Lease lease) throws Exception {
        files.removeCase(lease.caseId());
        guarded(lease, row -> {
            db.artifactsDeleted(row.id); row.cleanupStatus = "COMPLETE"; save(row); finish(lease, "SUCCEEDED");
        });
    }

    private void purge(Lease lease) throws Exception {
        files.removeCase(lease.caseId());
        guarded(lease, row -> {
            db.deleteArtifacts(row.id); db.deleteSnapshots(row.id);
            db.deleteMatching(row.id); db.deleteObjective(row.id);
            db.deleteResults(row.id); db.redactOperations(row.publicId);
            db.completeDeletionReceipts(row.publicId, json.valueToTree(new DeleteResult(row.publicId, "DELETED")).toString());
            db.deletionReceipt(CandidateCaseService.hash(row.publicId.getBytes(StandardCharsets.UTF_8)), row.deletionReason);
            db.deleteTasks(row.publicId); changed(db.deleteCase(row.id));
        });
    }

    private void fail(Lease lease, Exception error) {
        // Never log exception messages: CV text may be present.
        Throwable cause = error;
        for (int depth = 0; depth < 16 && cause.getCause() != null && cause.getCause() != cause; depth++) {
            cause = cause.getCause();
        }
        StackTraceElement[] frames = cause.getStackTrace();
        LOG.warn("Candidate task {} failed: {}, root={}, at={}", lease.type(),
                error.getClass().getName(), cause.getClass().getName(), frames.length == 0 ? "unknown" : frames[0]);
        try {
            guarded(lease, row -> {
                boolean cleanup = lease.type().equals("CASE_CLEANUP") || lease.type().equals("CASE_PURGE");
                boolean invalidExtraction = lease.type().equals("CASE_EXTRACT")
                        && error instanceof CaseException failure && failure.status() == 422;
                boolean terminal = !cleanup && (lease.attempt() >= lease.maxAttempts()
                        || error instanceof IllegalArgumentException || invalidExtraction);
                if (cleanup) row.cleanupStatus = "PENDING";
                else {
                    row.safeErrorCode = error instanceof CaseException c ? c.code() : "CASE_PROCESSING_FAILED";
                    row.processingStatus = terminal ? "FAILED_FINAL" : "FAILED_RETRYABLE";
                }
                save(row); finish(lease, terminal ? "FAILED_FINAL" : "RETRYABLE");
            });
        } catch (Exception ignored) { LOG.warn("Candidate task failure state could not be saved; recovery will recheck its lease."); }
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 10000)
    public void maintenance() {
        try {
            for (AssessmentCase candidate : db.maintenanceCases()) tx.executeWithoutResult(ignored -> {
                AssessmentCase row = db.lock(candidate.publicId);
                if (row == null) return;
                boolean expired = !row.purgeAfter.isAfter(now());
                if (expired && !row.privacyStatus.equals("PURGING")) {
                    row.privacyStatus = "PURGING"; row.deletionReason = "RETENTION_EXPIRY";
                    row.draftJson = null; row.cleanupStatus = "PENDING";
                    db.cancelTasks(row.publicId); save(row);
                }
                String type = row.privacyStatus.equals("PURGING") ? "CASE_PURGE" : "CASE_CLEANUP";
                if (row.cleanupStatus.equals("PENDING")) {
                    // Cleanup is retried indefinitely; technical failures never reopen content access.
                    db.resetCleanupAttempts(row.publicId, type);
                    if (!db.hasOpenTask(row.publicId, type)) db.enqueue(ids.nextId(), row.publicId, type);
                }
            });
        } catch (Exception error) { LOG.warn("Candidate retention maintenance is temporarily unavailable."); }
    }

    private void guarded(Lease lease, Consumer<AssessmentCase> action) {
        tx.executeWithoutResult(ignored -> {
            AssessmentCase row = db.lock(lease.caseId());
            Task task = db.lockTask(lease.id());
            if (row == null || task == null || !lease.token().equals(task.leaseToken()) || !task.status().equals("RUNNING")
                    || !permitted(row, lease.type()) || db.heartbeat(lease.id(), lease.token()) != 1) {
                throw CaseException.conflict();
            }
            action.accept(row);
        });
    }
    private boolean permitted(AssessmentCase row, String type) {
        if (type.equals("CASE_PURGE")) return row.privacyStatus.equals("PURGING");
        if (!row.privacyStatus.equals("ACTIVE") || !db.retained(row.id)) return false;
        return switch (type) {
            case "CASE_EXTRACT" -> row.processingStatus.equals("EXTRACTING");
            case "CASE_ASSESS" -> row.processingStatus.equals("AUTOMATED_RUNNING");
            case "CASE_CLEANUP" -> row.confirmedAt != null;
            default -> false;
        };
    }
    private void finish(Lease lease, String status) { changed(db.finishTask(lease.id(), lease.token(), status)); }
    private void save(AssessmentCase row) { changed(db.update(row)); row.revisionNo++; }
    private void changed(int count) { if (count != 1) throw CaseException.conflict(); }
    private JsonNode read(String data) {
        try { if (data == null) throw CaseException.dependency(); return json.readTree(data); }
        catch (Exception error) { throw CaseException.dependency(); }
    }
    private LocalDateTime now() { return LocalDateTime.now(ZoneOffset.UTC); }
    @PreDestroy public void stop() { workers.shutdownNow(); heartbeats.shutdownNow(); }
    private record Lease(long id, String token, String caseId, String type, int attempt, int maxAttempts) { }
}
