package app.scheduler;

public final class Appointment {
    public final String id;
    public final String providerId;
    public final String providerName;
    public final String service;
    public final String patientName;
    public final String date;
    public int startMinute;
    public int endMinute;
    public String username;
    public String serviceType;
    public String status;
    public String type;
    public boolean locked;
    public int sanitizationBuffer;

    public Appointment(String id, String providerId, String providerName, String service,
                       String patientName, String date, int startMinute, int endMinute) {
        this(id, providerId, providerName, service, patientName, date, startMinute, endMinute,
                null, service, "BOOKED", "BOOKED", false, 5);
    }

    public Appointment(String id, String providerId, String providerName, String service,
                       String patientName, String date, int startMinute, int endMinute,
                       String username, String serviceType, String status, String type,
                       boolean locked, int sanitizationBuffer) {
        this.id = id;
        this.providerId = providerId;
        this.providerName = providerName;
        this.service = service;
        this.patientName = patientName;
        this.date = date;
        this.startMinute = startMinute;
        this.endMinute = endMinute;
        this.username = username;
        this.serviceType = serviceType;
        this.status = status;
        this.type = type;
        this.locked = locked;
        this.sanitizationBuffer = sanitizationBuffer;
    }

    public String getStartTime() { return formatTime(startMinute); }
    public String getEndTime() { return formatTime(endMinute); }
    public int getIntervalEnd() { return Math.min(24 * 60, endMinute + sanitizationBuffer); }

    public static String formatTime(int minute) {
        return String.format("%02d:%02d", minute / 60, minute % 60);
    }
}
