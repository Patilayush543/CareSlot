package app.scheduler;

import java.time.Instant;
import java.util.UUID;

public final class AuditEvent {
    public final String id;
    public final String action;
    public final String actor;
    public final String targetId;
    public final String detail;
    public final long timestamp;

    public AuditEvent(String action, String actor, String targetId, String detail) {
        this(UUID.randomUUID().toString(), action, actor, targetId, detail, Instant.now().toEpochMilli());
    }

    public AuditEvent(String id, String action, String actor, String targetId, String detail, long timestamp) {
        this.id = id; this.action = action; this.actor = actor; this.targetId = targetId;
        this.detail = detail; this.timestamp = timestamp;
    }
}
