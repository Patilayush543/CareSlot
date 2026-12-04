package app.scheduler;

import java.time.Instant;
import java.util.UUID;

public final class WaitlistEntry implements Comparable<WaitlistEntry> {
    public final String id;
    public final String providerId;
    public final String date;
    public final String username;
    public final String patientName;
    public final String urgency;
    public final int duration;
    public final String serviceType;
    public final long registeredAt;

    public WaitlistEntry(String providerId, String date, String username, String patientName,
                         String urgency, int duration, String serviceType) {
        this(UUID.randomUUID().toString(), providerId, date, username, patientName, urgency,
                duration, serviceType, Instant.now().toEpochMilli());
    }

    public WaitlistEntry(String id, String providerId, String date, String username, String patientName,
                         String urgency, int duration, String serviceType, long registeredAt) {
        this.id = id; this.providerId = providerId; this.date = date; this.username = username;
        this.patientName = patientName; this.urgency = urgency; this.duration = duration;
        this.serviceType = serviceType; this.registeredAt = registeredAt;
    }

    public int compareTo(WaitlistEntry other) {
        int rank = Integer.compare(priority(other.urgency), priority(urgency));
        if (rank != 0) return rank;
        int time = Long.compare(registeredAt, other.registeredAt);
        return time != 0 ? time : id.compareTo(other.id);
    }

    public static int priority(String urgency) {
        if ("EMERGENCY".equalsIgnoreCase(urgency)) return 3;
        if ("URGENT".equalsIgnoreCase(urgency)) return 2;
        return 1;
    }
}
