package app.scheduler;

import java.time.Instant;
import java.util.UUID;

public final class Notification {
    public final String id;
    public final String username;
    public final String message;
    public final String type;
    public final long createdAt;
    public boolean read;

    public Notification(String username, String message, String type) {
        this(UUID.randomUUID().toString(), username, message, type, Instant.now().toEpochMilli(), false);
    }

    public Notification(String id, String username, String message, String type, long createdAt, boolean read) {
        this.id = id; this.username = username; this.message = message; this.type = type;
        this.createdAt = createdAt; this.read = read;
    }
}
