package fr.isep.simrecrut.workspace;

import jakarta.annotation.PreDestroy;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.isep.simrecrut.integration.deepseek.DeepSeekCvFactExtractionClient;
import fr.isep.simrecrut.service.job.JobService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import fr.isep.simrecrut.service.resume.ResumeException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Keep temporary originals and indexes isolated by authenticated application account ID. */
@Service
@org.springframework.context.annotation.Profile("!resume-workspace")
public class UserResumeServices {
    private final Path root;
    private final DataSource dataSource;
    private final ObjectProvider<DeepSeekCvFactExtractionClient> extraction;
    private final ObjectProvider<JobService> jobs;
    private final Map<Long, ResumeService> sessions = new ConcurrentHashMap<>();
    @Autowired
    public UserResumeServices(@Value("${simrecrut.resumes.directory:runtime/resumes}") String directory,
            DataSource dataSource, ObjectProvider<DeepSeekCvFactExtractionClient> extraction,
            ObjectProvider<JobService> jobs) {
        root = Path.of(directory).toAbsolutePath().normalize();
        this.dataSource = dataSource;
        this.extraction = extraction;
        this.jobs = jobs;
    }
    UserResumeServices(String directory) {
        this(directory, null, null, null);
    }
    UserResumeServices(String directory, DataSource dataSource) {
        this(directory, dataSource, null, null);
    }
    synchronized ResumeService forUser(long userId) throws Exception {
        if (userId < 1) throw new IllegalArgumentException("An authenticated user is required.");
        if (sessions.containsKey(userId)) return sessions.get(userId);
        if (sessions.size() >= 32) throw new ResumeException(ResumeException.Reason.UNAVAILABLE,
                "Resume processing capacity is reached. Retry later.");
        ResumeService service = open(userId);
        sessions.put(userId, service);
        return service;
    }
    private ResumeService open(long userId) throws Exception {
        return new ResumeService(root.resolve(Long.toString(userId))) {
            @Override java.sql.Connection cloud() throws Exception {
                if (dataSource == null) {
                    throw new java.sql.SQLException("The application data source is unavailable.");
                }
                return dataSource.getConnection();
            }
            @Override ObjectNode extractFacts(byte[] pdf) throws Exception {
                DeepSeekCvFactExtractionClient client = extraction == null ? null : extraction.getIfAvailable();
                JobService rules = jobs == null ? null : jobs.getIfAvailable();
                if (client == null || rules == null) return super.extractFacts(pdf);
                // Library CVs use the configured rule's catalogue codes, as simulation uploads do.
                return client.extract(pdf, rules::activeCatalogue);
            }
        };
    }
    /** Read the reviewed facts of an owned, confirmed library CV so a simulation can reuse them. */
    public com.fasterxml.jackson.databind.JsonNode confirmedProfessional(long userId, String resumeId) throws Exception {
        ResumeService store = forUser(userId);
        synchronized (store) {
            var row = store.row(resumeId);
            if (row.path("confirmed").asInt() != 1) {
                throw new ResumeException(ResumeException.Reason.CONFLICT, "Choose a confirmed CV from your library.");
            }
            return Facts.validate(Facts.JSON.readTree(row.path("draft").asText())).get("professional");
        }
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000, initialDelay = 10000)
    public synchronized void cleanupExpired() throws Exception {
        if (!Files.isDirectory(root)) return;
        try (var directories = Files.list(root)) {
            for (Path directory : directories.toList()) {
                if (!Files.isDirectory(directory, java.nio.file.LinkOption.NOFOLLOW_LINKS) || !directory.getFileName().toString().matches("[1-9][0-9]{0,17}")) continue;
                long id = Long.parseLong(directory.getFileName().toString());
                ResumeService service = sessions.get(id);
                boolean temporary = service == null;
                if (temporary) service = open(id);
                try { service.sweep(); } finally { if (temporary) service.shutdown(); }
            }
        }
    }
    @PreDestroy public void shutdown() { sessions.values().forEach(ResumeService::shutdown); }
}
