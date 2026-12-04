package app.scheduler;

import java.time.Instant;
import java.util.UUID;

public final class Prescription {
    public final String id;
    public final String appointmentId;
    public final String patientUsername;
    public final String patientName;
    public final String providerId;
    public final String providerName;
    public final String diagnosis;
    public final String medicines;
    public final int followUpDays;
    public final long createdAt;

    public Prescription(String appointmentId, String patientUsername, String patientName, String providerName,
                        String providerId, String diagnosis, String medicines, int followUpDays) {
        this(UUID.randomUUID().toString(), appointmentId, patientUsername, patientName, providerId, providerName,
                diagnosis, medicines, followUpDays, Instant.now().toEpochMilli());
    }

    public Prescription(String id, String appointmentId, String patientUsername, String patientName, String providerId, String providerName,
                        String diagnosis, String medicines, int followUpDays, long createdAt) {
        this.id = id; this.appointmentId = appointmentId; this.patientUsername = patientUsername;
        this.patientName = patientName; this.providerId = providerId; this.providerName = providerName; this.diagnosis = diagnosis;
        this.medicines = medicines; this.followUpDays = followUpDays; this.createdAt = createdAt;
    }
}
