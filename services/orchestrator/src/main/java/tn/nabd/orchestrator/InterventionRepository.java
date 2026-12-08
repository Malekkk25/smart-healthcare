package tn.nabd.orchestrator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tn.nabd.orchestrator.Model.Step;
import tn.nabd.orchestrator.Model.Intervention;

/** Accès à workflow_db : interventions, étapes, journal d'exécution et tâches à rejouer. */
@Repository
public class InterventionRepository {

    public record Pending(long id, String interventionId, String kind, int attempts) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public InterventionRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // ------------------------------------------------------------------ interventions

    /** Idempotence : vide si une intervention existe déjà pour cet alertId (clé unique en base). */
    public Optional<Intervention> createIfAbsent(String alertId, String patientId, String correlationId, String severity,
                                             int news2, String reason) {
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    INSERT INTO workflow (id, alert_id, patient_id, correlation_id, status, started_at, severity, news2_score, reason)
                    VALUES (?, ?, ?, ?, 'RUNNING', ?, ?, ?, ?)""",
                    id, alertId, patientId, correlationId, Timestamp.from(Instant.now()), severity, news2, reason);
        } catch (DuplicateKeyException e) {
            return Optional.empty();
        }
        int ordre = 0;
        for (String name : Model.STEP_NAMES) {
            jdbc.update("INSERT INTO workflow_step (workflow_id, name, ordre, status, attempts) VALUES (?, ?, ?, 'PENDING', 0)",
                    id, name, ordre++);
        }
        return get(id);
    }

    public Optional<Intervention> get(String id) {
        return jdbc.query("SELECT * FROM workflow WHERE id = ?", (rs, i) -> map(rs), id).stream().findFirst();
    }

    public Optional<Intervention> findByAlertId(String alertId) {
        return jdbc.query("SELECT * FROM workflow WHERE alert_id = ?", (rs, i) -> map(rs), alertId).stream().findFirst();
    }

    public List<Intervention> list(String status, String patientId, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM workflow WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { sql.append(" AND status = ?"); args.add(status); }
        if (patientId != null && !patientId.isBlank()) { sql.append(" AND patient_id = ?"); args.add(patientId); }
        sql.append(" ORDER BY started_at DESC LIMIT ?");
        args.add(limit);
        return jdbc.query(sql.toString(), (rs, i) -> map(rs), args.toArray());
    }

    private Intervention map(java.sql.ResultSet rs) throws java.sql.SQLException {
        String id = rs.getString("id");
        List<Step> steps = jdbc.query(
                "SELECT name, status, attempts, detail FROM workflow_step WHERE workflow_id = ? ORDER BY ordre",
                (r, i) -> new Step(r.getString("name"), r.getString("status"), r.getInt("attempts"), r.getString("detail")), id);
        Timestamp ended = rs.getTimestamp("ended_at");
        return new Intervention(id, rs.getString("alert_id"), rs.getString("patient_id"), rs.getString("correlation_id"),
                rs.getString("status"), rs.getTimestamp("started_at").toInstant(), ended == null ? null : ended.toInstant(),
                rs.getString("admin_alert"), steps, rs.getString("severity"), (Integer) rs.getObject("news2_score"),
                rs.getString("reason"), rs.getString("dispatch_id"), rs.getString("ambulance_id"),
                (Integer) rs.getObject("eta_minutes"), rs.getString("appointment_id"), readDossier(rs.getString("dossier")),
                HomeLocation.of(rs.getString("patient_id"))[0], HomeLocation.of(rs.getString("patient_id"))[1]);
    }

    private Map<String, Object> readDossier(String text) {
        if (text == null) return null;
        try {
            return json.readValue(text, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ mises à jour

    public void updateStep(String interventionId, String name, String status, int attempts, String detail) {
        jdbc.update("UPDATE workflow_step SET status = ?, attempts = ?, detail = ? WHERE workflow_id = ? AND name = ?",
                status, attempts, detail, interventionId, name);
        jdbc.update("INSERT INTO step_log (workflow_id, step, status, attempt, detail) VALUES (?, ?, ?, ?, ?)",
                interventionId, name, status, attempts, detail);
    }

    public void setStatus(String interventionId, String status, Instant endedAt) {
        jdbc.update("UPDATE workflow SET status = ?, ended_at = ? WHERE id = ?", status,
                endedAt == null ? null : Timestamp.from(endedAt), interventionId);
    }

    public void appendAdminAlert(String interventionId, String message) {
        String actuel = jdbc.queryForObject("SELECT admin_alert FROM workflow WHERE id = ?", String.class, interventionId);
        jdbc.update("UPDATE workflow SET admin_alert = ? WHERE id = ?",
                actuel == null || actuel.isBlank() ? message : actuel + " | " + message, interventionId);
    }

    public void setDispatch(String interventionId, String dispatchId, String ambulanceId, Integer eta, String appointmentId) {
        jdbc.update("UPDATE workflow SET dispatch_id = ?, ambulance_id = ?, eta_minutes = ?, appointment_id = ? WHERE id = ?",
                dispatchId, ambulanceId, eta, appointmentId, interventionId);
    }

    public void setDossier(String interventionId, Map<String, Object> dossier) {
        try {
            jdbc.update("UPDATE workflow SET dossier = ? WHERE id = ?", json.writeValueAsString(dossier), interventionId);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public List<Map<String, Object>> journal(String interventionId) {
        return jdbc.queryForList("SELECT step, status, attempt, detail, at FROM step_log WHERE workflow_id = ? ORDER BY id", interventionId);
    }

    // ------------------------------------------------------------------ tâches à rejouer

    public void addPending(String interventionId, String kind, long delaySeconds) {
        jdbc.update("INSERT INTO pending_task (workflow_id, kind, attempts, next_run, status) VALUES (?, ?, 0, ?, 'PENDING')",
                interventionId, kind, Timestamp.from(Instant.now().plusSeconds(delaySeconds)));
    }

    public List<Pending> duePending(Instant now, int limit) {
        return jdbc.query("SELECT id, workflow_id, kind, attempts FROM pending_task WHERE status = 'PENDING' AND next_run <= ? ORDER BY next_run LIMIT ?",
                (rs, i) -> new Pending(rs.getLong("id"), rs.getString("workflow_id"), rs.getString("kind"), rs.getInt("attempts")),
                Timestamp.from(now), limit);
    }

    public int pendingCount(String interventionId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM pending_task WHERE workflow_id = ? AND status = 'PENDING'", Integer.class, interventionId);
        return n == null ? 0 : n;
    }

    public void finishPending(long id, String status) {
        jdbc.update("UPDATE pending_task SET status = ? WHERE id = ?", status, id);
    }

    public void reschedule(long id, int attempts, long delaySeconds) {
        jdbc.update("UPDATE pending_task SET attempts = ?, next_run = ? WHERE id = ?", attempts,
                Timestamp.from(Instant.now().plusSeconds(delaySeconds)), id);
    }

    public void cancelPending(String interventionId) {
        jdbc.update("UPDATE pending_task SET status = 'CANCELLED' WHERE workflow_id = ? AND status = 'PENDING'", interventionId);
    }
}
