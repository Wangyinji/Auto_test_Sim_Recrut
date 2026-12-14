package fr.isep.simrecrut.workspace;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import fr.isep.simrecrut.service.resume.ResumeException;

public class ResumeService {
  final Path data;
  final ObjectMapper json = Facts.JSON;
  final Set<String> processing = ConcurrentHashMap.newKeySet();
  final Map<String, Future<?>> tasks = new ConcurrentHashMap<>();
  final ExecutorService executor = Executors.newFixedThreadPool(2);
  static final String VERSION = "local-rules-v3";

  Clock clock = Clock.systemUTC();

  /**
   * Extract reviewable facts from a PDF on this machine. UserResumeServices supplies the extractor
   * and the catalogue codes used by the matching rule.
   */
  ObjectNode extractFacts(byte[] pdf) throws Exception {
    throw new ResumeException(ResumeException.Reason.UNAVAILABLE, "CV extraction is not configured.");
  }

  String now() {
    return clock.instant().toString();
  }

  ResumeService(Path directory) throws Exception {
    data = directory.toAbsolutePath().normalize();
    Files.createDirectories(data.resolve("originals"));
    try (Connection c = db();
        Statement s = c.createStatement()) {
      s.execute(
          "CREATE TABLE IF NOT EXISTS resumes(id TEXT PRIMARY KEY,filename TEXT NOT NULL,sha256"
              + " TEXT UNIQUE NOT NULL,extension TEXT NOT NULL,bytes INTEGER NOT NULL,pages"
              + " INTEGER,original_text TEXT NOT NULL,redacted_text TEXT NOT NULL,status TEXT NOT"
              + " NULL,draft TEXT,confirmed INTEGER NOT NULL DEFAULT 0,revision INTEGER NOT NULL"
              + " DEFAULT 1,cloud_revision INTEGER,created_at TEXT NOT NULL,updated_at TEXT NOT"
              + " NULL,error TEXT,model_name TEXT NOT NULL DEFAULT 'manual',reference_month TEXT)");
      boolean hasPolicy = false;
      try (ResultSet columns = s.executeQuery("PRAGMA table_info(resumes)")) {
        while (columns.next()) if (columns.getString("name").equals("temporary_original")) hasPolicy = true;
      }
      if (!hasPolicy) s.execute("ALTER TABLE resumes ADD COLUMN temporary_original INTEGER NOT NULL DEFAULT 0");
      Set<String> names = new HashSet<>();
      try (ResultSet columns = s.executeQuery("PRAGMA table_info(resumes)")) {
        while (columns.next()) names.add(columns.getString("name"));
      }
      for (String column : List.of("expires_at", "confirmed_at", "deletion_reason", "display_name"))
        if (!names.contains(column)) s.execute("ALTER TABLE resumes ADD COLUMN " + column + " TEXT");
      if (!names.contains("publication_attempted")) s.execute("ALTER TABLE resumes ADD COLUMN publication_attempted INTEGER NOT NULL DEFAULT 0");
      s.execute("CREATE TABLE IF NOT EXISTS deletion_receipts(id TEXT PRIMARY KEY,reason TEXT NOT NULL,deleted_at TEXT NOT NULL)");
      s.execute("CREATE TABLE IF NOT EXISTS repeat_operations(operation_key TEXT PRIMARY KEY,action TEXT NOT NULL,target TEXT NOT NULL,request_hash TEXT NOT NULL,expires_at TEXT NOT NULL,response TEXT)");
      s.execute("CREATE INDEX IF NOT EXISTS repeat_operations_expiry ON repeat_operations(expires_at)");
      s.execute("CREATE INDEX IF NOT EXISTS repeat_operations_target ON repeat_operations(target)");
      // Preserve research originals and migrate temporary records from their original timestamps.
      s.executeUpdate("UPDATE resumes SET expires_at=strftime('%Y-%m-%dT%H:%M:%fZ',CASE WHEN confirmed=1 THEN updated_at ELSE created_at END,CASE WHEN confirmed=1 THEN '+30 days' ELSE '+1 day' END) WHERE temporary_original=1 AND expires_at IS NULL");
      s.executeUpdate("UPDATE resumes SET status='UPLOADED' WHERE status='IMPORTED'");
      s.executeUpdate("UPDATE resumes SET status='EXTRACTING' WHERE status='PROCESSING'");
      s.executeUpdate(
          "UPDATE resumes SET status='FAILED',error='The previous process was interrupted. Try"
              + " cleaning again.' WHERE status='EXTRACTING'");
    }
  }

  public void shutdown() {
    executor.shutdownNow();
  }

  Connection db() throws SQLException {
    Connection connection = DriverManager.getConnection("jdbc:sqlite:" + data.resolve("index.sqlite"));
    try (Statement statement = connection.createStatement()) { statement.execute("PRAGMA secure_delete=ON"); }
    return connection;
  }

  List<ObjectNode> query(String sql, Object... params) throws SQLException {
    try (Connection c = db();
        PreparedStatement s = c.prepareStatement(sql)) {
      for (int i = 0; i < params.length; i++) s.setObject(i + 1, params[i]);
      try (ResultSet r = s.executeQuery()) {
        List<ObjectNode> rows = new ArrayList<>();
        while (r.next()) {
          ObjectNode n = json.createObjectNode();
          for (int i = 1; i <= r.getMetaData().getColumnCount(); i++)
            n.set(r.getMetaData().getColumnName(i), json.valueToTree(r.getObject(i)));
          rows.add(n);
        }
        return rows;
      }
    }
  }

  void execute(String sql, Object... params) throws SQLException {
    try (Connection c = db();
        PreparedStatement s = c.prepareStatement(sql)) {
      for (int i = 0; i < params.length; i++) s.setObject(i + 1, params[i]);
      s.executeUpdate();
    }
  }

  List<ObjectNode> list() throws SQLException {
    List<ObjectNode> rows = query(
        "SELECT"
            + " id,filename,display_name,extension,bytes,pages,status,confirmed,revision,created_at,updated_at,error,temporary_original,expires_at,confirmed_at"
            + " FROM resumes WHERE status<>'PURGING' AND (expires_at IS NULL OR expires_at>?) ORDER BY created_at DESC", now());
    for (ObjectNode item : rows) item.put("originalAvailable", originalAvailable(item));
    return rows;
  }

  ObjectNode storedRow(String id) throws SQLException {
    Facts.require(id.matches("[a-f0-9]{32}"), "Invalid resume ID.");
    List<ObjectNode> rows = query("SELECT * FROM resumes WHERE id=?", id);
    if (rows.isEmpty()) throw new ResumeException(ResumeException.Reason.NOT_FOUND, "Resume not found.");
    return rows.get(0);
  }

  ObjectNode row(String id) throws SQLException {
    ObjectNode record = storedRow(id);
    if (record.path("status").asText().equals("PURGING") || expired(record))
      throw new ResumeException(ResumeException.Reason.NOT_FOUND, "Resume not found.");
    return record;
  }

  boolean expired(ObjectNode record) {
    String deadline = record.path("expires_at").asText("");
    return !deadline.isBlank() && !clock.instant().isBefore(Instant.parse(deadline));
  }

  ObjectNode detail(String id) throws Exception {
    ObjectNode r = row(id);
    r.put("originalAvailable", originalAvailable(r));
    r.remove("original_text");
    r.set("draft", json.readTree(r.path("draft").asText()));
    return r;
  }

  synchronized void patch(String id, Map<String, Object> fields) throws SQLException {
    Map<String, Object> p = new LinkedHashMap<>(fields);
    p.put("updated_at", now());
    String clauses = String.join(",", p.keySet().stream().map(k -> k + "=?").toList());
    List<Object> args = new ArrayList<>(p.values());
    args.add(id);
    execute("UPDATE resumes SET " + clauses + " WHERE id=?", args.toArray());
  }

  static Map<String, Object> fields(Object... pairs) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
    return out;
  }

  synchronized Object importFile(JsonNode body) throws Exception {
    String name = body.path("filename").asText("resume.pdf").replace('\\', '/');
    name = name.substring(name.lastIndexOf('/') + 1);
    if (name.length() > 255) name = name.substring(0, 255);
    int dot = name.lastIndexOf('.');
    String ext = dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    byte[] bytes = Base64.getDecoder().decode(body.path("content").asText());
    Facts.require(
        bytes.length > 0 && bytes.length <= 10 * 1024 * 1024,
        "File size must be between 1 byte and 10 MB.");
    Facts.require(ext.equals(".pdf"), "Only PDF CVs are supported.");
    int pages;
    try (PDDocument pdf = Loader.loadPDF(bytes)) {
      Facts.require(!pdf.isEncrypted(), "Encrypted PDFs are not supported.");
      pages = pdf.getNumberOfPages();
      Facts.require(pages >= 1 && pages <= 20, "PDFs must contain 1–20 pages.");
    } catch (java.io.IOException error) {
      // Invalid input is a file error, not a temporary service failure.
      throw new IllegalArgumentException("The PDF is invalid or password-protected. Choose a readable, unencrypted PDF.");
    }
    // Text is read during extraction, so an imported PDF stores no plain text.
    String displayName = displayName(body.path("displayName").asText(""), name);
    String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    List<ObjectNode> exists = query("SELECT id FROM resumes WHERE sha256=?", hash);
    if (!exists.isEmpty()) {
      row(exists.get(0).path("id").asText());
      return Map.of("id", exists.get(0).get("id").asText(), "duplicate", true);
    }
    String id = UUID.randomUUID().toString().replace("-", "");
    Path file = data.resolve("originals").resolve(id + ext);
    Files.write(file, bytes);
    try {
      execute(
          "INSERT INTO"
              + " resumes(id,filename,sha256,extension,bytes,pages,original_text,redacted_text,status,draft,created_at,updated_at)"
              + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
          id,
          name,
          hash,
          ext,
          bytes.length,
          pages,
          "",
          "",
          "UPLOADED",
          Facts.empty().toString(),
          now(),
          now());
      patch(id, fields("temporary_original", 1, "display_name", displayName,
          "expires_at", clock.instant().plus(Duration.ofHours(24)).toString()));
    } catch (Exception e) {
      Files.deleteIfExists(file);
      throw e;
    }
    return Map.of("id", id, "duplicate", false);
  }

  /** A candidate-chosen library label; the stored file name is never changed. */
  static String displayName(String requested, String filename) {
    String value = requested == null ? "" : requested.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
    if (value.isEmpty()) value = filename.replaceFirst("(?i)\\.pdf$", "").strip();
    if (value.isEmpty()) value = filename;
    return value.length() > 120 ? value.substring(0, 120).strip() : value;
  }

  synchronized Object rename(String id, JsonNode body) throws Exception {
    Facts.keys(body, Set.of("displayName"));
    ObjectNode r = row(id);
    String value = displayName(body.path("displayName").asText(""), r.path("filename").asText());
    // Renaming changes only the library label, not the reviewed facts or their revision.
    execute("UPDATE resumes SET display_name=? WHERE id=?", value, id);
    return Map.of("id", id, "displayName", value);
  }

  synchronized Object save(String id, JsonNode body) throws Exception {
    ObjectNode r = row(id);
    requireState(
        !processing.contains(id), "The resume is being processed. Wait until it finishes.");
    ObjectNode draft = Facts.validate(body.get("draft"));
    FactProvenance.markCorrections(draft, json.readTree(r.path("draft").asText()));
    if (body.has("expectedRevision")) requireState(body.path("expectedRevision").asInt(-1) == r.path("revision").asInt(), "The resume changed. Reload before saving.");
    boolean confirm = body.path("confirmed").asBoolean();
    requireState(!confirm || Set.of("REVIEW_REQUIRED", "CONFIRMED").contains(r.path("status").asText()), "Save a review draft before confirmation.");
    if (r.path("confirmed").asInt() == 1) {
      requireState(confirm && draft.equals(json.readTree(r.path("draft").asText())), "Confirmed facts are immutable. Import a new resume to make changes.");
      return Map.of("saved", true);
    }
    Facts.require(
        !confirm || Facts.hasFacts(draft),
        "An empty resume cannot be confirmed. Add a professional fact.");
    patch(
        id,
        fields(
            "draft",
            draft.toString(),
            "confirmed",
            confirm ? 1 : 0,
            "revision",
            r.path("revision").asInt() + 1,
            "status",
            confirm ? "CONFIRMED" : "REVIEW_REQUIRED",
            "error",
            null,
            "confirmed_at", confirm ? now() : null,
            "expires_at", confirm ? clock.instant().plus(Duration.ofDays(30)).toString() : r.path("expires_at").asText(null),
            "reference_month",
            confirm ? YearMonth.now(ZoneOffset.UTC).toString() : null));
    if (confirm) return Map.of("saved", true, "originalRemoved", removeConfirmedOriginal(id));
    return Map.of("saved", true);
  }

  synchronized Object clean(String id, JsonNode body) throws Exception {
    ObjectNode row=row(id);
    requireState(Set.of("UPLOADED", "REVIEW_REQUIRED", "FAILED").contains(row.path("status").asText()), "Extraction cannot start in the current state.");
    requireState(row.path("confirmed").asInt() == 0, "Confirmed facts are immutable.");
    requireState(originalAvailable(row), "The temporary original was removed after confirmation.");
    requireState(!processing.contains(id),"The resume is being processed.");
    patch(id,fields("status","EXTRACTING","confirmed",0,"revision",row.path("revision").asInt()+1,"error",null,"model_name",VERSION));
    processing.add(id);
    FutureTask<Void> task = new FutureTask<>(()->{
      try {
        ObjectNode draft = extractFacts(Files.readAllBytes(originalPath(row)));
        String version = draft.path("extractionVersion").asText(VERSION);
        draft = Facts.validate(draft.without("extractionVersion"));
        synchronized (this) {
          row(id); // Recheck retention before an asynchronous task writes its result.
          patch(id,fields("draft",draft.toString(),"status","REVIEW_REQUIRED","confirmed",0,"error",null,"model_name",version));
        }
      } catch(Exception e) {
        try { synchronized (this) { row(id); patch(id,fields("status","FAILED","error",e instanceof IllegalArgumentException || e instanceof ResumeException || e instanceof fr.isep.simrecrut.service.assessment.CaseException || e instanceof fr.isep.simrecrut.service.job.JobException?e.getMessage():"CV extraction failed. Retry later or upload another PDF.")); } } catch(Exception ignored){}
      } finally{processing.remove(id); tasks.remove(id);}
    }, null);
    tasks.put(id, task);
    executor.execute(task);
    return Map.of("processing",true);
  }

  Path originalPath(ObjectNode row) {
    return data.resolve("originals").resolve(row.path("id").asText() + row.path("extension").asText());
  }

  boolean originalAvailable(ObjectNode row) {
    return Files.isRegularFile(originalPath(row));
  }

  /** The reviewed facts replace the PDF: delete the temporary original as soon as they are confirmed. */
  synchronized boolean removeConfirmedOriginal(String id) throws Exception {
    ObjectNode row = row(id);
    if (row.path("temporary_original").asInt() != 1 || row.path("confirmed").asInt() != 1) return false;
    try {
      Files.deleteIfExists(originalPath(row));
      patch(id, fields("original_text", "", "redacted_text", ""));
      return true;
    } catch (IOException ex) {
      return false; // The scheduled sweep retries the deletion.
    }
  }

  /** Block access before deleting original files. */
  synchronized Object delete(String id) throws Exception {
    storedRow(id);
    patch(id, fields("status", "PURGING", "deletion_reason", "USER_REQUEST"));
    cancel(id);
    return purge(id);
  }

  synchronized Object purge(String id) throws Exception {
    ObjectNode record = storedRow(id);
    if (processing.contains(id)) return Map.of("deleted", false, "pending", true);
    try {
      Files.deleteIfExists(originalPath(record));
      try (Connection connection = db()) {
        connection.setAutoCommit(false);
        try (PreparedStatement receipt = connection.prepareStatement("INSERT OR IGNORE INTO deletion_receipts(id,reason,deleted_at) VALUES(?,?,?)");
             PreparedStatement deletion = connection.prepareStatement("DELETE FROM resumes WHERE id=?");
             PreparedStatement operations = connection.prepareStatement("DELETE FROM repeat_operations WHERE target=? AND action<>'delete'")) {
          receipt.setString(1, id); receipt.setString(2, record.path("deletion_reason").asText("EXPIRED")); receipt.setString(3, now()); receipt.executeUpdate();
          operations.setString(1, id); operations.executeUpdate();
          deletion.setString(1, id); deletion.executeUpdate(); connection.commit();
        }
      }
      return Map.of("deleted", true, "pending", false);
    } catch (Exception error) {
      patch(id, fields("error", "Deletion pending. Access is blocked; cleanup will retry."));
      return Map.of("deleted", false, "pending", true);
    }
  }

  synchronized void sweep() throws Exception {
    execute("DELETE FROM repeat_operations WHERE expires_at<=?", now());
    for (ObjectNode record : query("SELECT * FROM resumes WHERE temporary_original=1 OR status='PURGING'")) {
      String id = record.path("id").asText();
      if (expired(record) || record.path("status").asText().equals("PURGING")) {
        if (!record.path("status").asText().equals("PURGING")) patch(id, fields("status", "PURGING", "deletion_reason", "EXPIRED"));
        cancel(id);
        purge(id);
      } else if (record.path("confirmed").asInt() == 1 && originalAvailable(record)) removeConfirmedOriginal(id);
    }
  }

  private void cancel(String id) {
    Future<?> task = tasks.remove(id);
    if (task != null) task.cancel(true);
    processing.remove(id);
  }

  private static void requireState(boolean valid, String message) {
    if (!valid) throw new ResumeException(ResumeException.Reason.CONFLICT, message);
  }
}
