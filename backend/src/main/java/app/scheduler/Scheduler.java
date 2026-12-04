package app.scheduler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

public final class Scheduler {
    private static final int BUFFER_MINUTES = 5;
    private static final int OPEN_MINUTE = 8 * 60;
    private static final int CLOSE_MINUTE = 20 * 60;
    private final Map<String, Provider> providers = new HashMap<String, Provider>();
    private final Map<String, IntervalTree> calendars = new HashMap<String, IntervalTree>();
    private final Map<String, Appointment> appointments = new HashMap<String, Appointment>();
    private final Map<String, Appointment> blocks = new HashMap<String, Appointment>();
    private final Map<String, Appointment> cancelled = new HashMap<String, Appointment>();
    private final Map<String, WaitlistEntry> promotedEntries = new HashMap<String, WaitlistEntry>();
    private final Map<String, Account> accounts = new HashMap<String, Account>();
    private final Map<String, DemoSession> sessions = new HashMap<String, DemoSession>();
    private final Map<String, PriorityQueue<WaitlistEntry>> waitlists = new HashMap<String, PriorityQueue<WaitlistEntry>>();
    private final List<Prescription> prescriptions = new ArrayList<Prescription>();
    private final List<Notification> notifications = new ArrayList<Notification>();
    private final Deque<AuditEvent> audit = new ArrayDeque<AuditEvent>();
    private final Path storePath;
    private boolean persistenceEnabled = true;
    private long lastWaitlistTimestamp;

    public Scheduler() {
        String configuredPath = System.getenv("CARESLOT_STORE");
        storePath = Paths.get(configuredPath == null || configuredPath.trim().isEmpty()
                ? "data/careslot-store.json" : configuredPath.trim());
        addProvider(new Provider("p1", "Dr. Anaya Rao", "General Physician"));
        addProvider(new Provider("p2", "Dr. Kabir Mehta", "Dentist"));
        addProvider(new Provider("p3", "Dr. Mira Shah", "Dermatologist"));
        if (Files.exists(storePath)) {
            try { loadStore(); }
            catch (IOException ex) { useSeedData(ex); }
            catch (RuntimeException ex) { useSeedData(ex); }
        } else {
            seedDefaults();
            persist();
        }
    }

    private void useSeedData(Exception cause) {
        accounts.clear();
        calendars.clear();
        appointments.clear();
        blocks.clear();
        cancelled.clear();
        promotedEntries.clear();
        sessions.clear();
        waitlists.clear();
        prescriptions.clear();
        notifications.clear();
        audit.clear();
        lastWaitlistTimestamp = 0L;
        seedDefaults();
        persistenceEnabled = false;
        System.err.println("Could not load CareSlot data from " + storePath
                + "; using in-memory seed data for this run. " + cause.getMessage());
    }

    private void seedDefaults() {
        accounts.put("admin", new Account("admin123", "Schedule Administrator", "ADMIN", null));
        accounts.put("anaya", new Account("doctor123", "Dr. Anaya Rao", "DOCTOR", "p1"));
        accounts.put("kabir", new Account("doctor123", "Dr. Kabir Mehta", "DOCTOR", "p2"));
        accounts.put("mira", new Account("doctor123", "Dr. Mira Shah", "DOCTOR", "p3"));
        accounts.put("aarav", new Account("demo123", "Aarav Sharma", "PATIENT", null));
        accounts.put("diya", new Account("demo123", "Diya Patel", "PATIENT", null));
        accounts.put("ishaan", new Account("demo123", "Ishaan Verma", "PATIENT", null));
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        seedBooking("p1", "aarav", "Aarav Sharma", tomorrow.toString(), 9 * 60, 9 * 60 + 30);
        seedBooking("p1", "diya", "Diya Patel", tomorrow.toString(), 11 * 60, 11 * 60 + 30);
        seedBooking("p2", "ishaan", "Ishaan Verma", tomorrow.toString(), 10 * 60, 10 * 60 + 45);
        Account aarav = accounts.get("aarav");
        aarav.age = "24";
        aarav.bloodGroup = "O+";
        aarav.allergies = "None known";
        aarav.emergencyContact = "Not provided";
    }

    public synchronized List<Provider> getProviders() {
        List<Provider> result = new ArrayList<Provider>(providers.values());
        Collections.sort(result, new Comparator<Provider>() {
            public int compare(Provider a, Provider b) { return a.id.compareTo(b.id); }
        });
        return result;
    }

    public synchronized DemoSession login(String username, String password) {
        String normalized = username == null ? "" : username.trim().toLowerCase();
        Account account = accounts.get(normalized);
        if (account == null || password == null || !account.password.equals(password))
            throw new IllegalArgumentException("Username or password is incorrect.");
        return createSession(normalized, account);
    }

    public synchronized DemoSession registerPatient(String username, String password, String displayName) {
        String normalized = username == null ? "" : username.trim().toLowerCase();
        if (!normalized.matches("[a-z0-9_]{3,32}"))
            throw new IllegalArgumentException("Username must be 3 to 32 letters, numbers, or underscores.");
        if (password == null || password.length() < 6 || password.length() > 80)
            throw new IllegalArgumentException("Password must be 6 to 80 characters.");
        String name = displayName == null ? "" : displayName.trim();
        if (name.isEmpty() || name.length() > 80)
            throw new IllegalArgumentException("Full name must be 1 to 80 characters.");
        if (accounts.containsKey(normalized)) throw new IllegalArgumentException("That username is already registered.");
        Account account = new Account(password, name, "PATIENT", null);
        accounts.put(normalized, account);
        persist();
        return createSession(normalized, account);
    }

    public synchronized DemoSession authenticate(String token) {
        DemoSession session = sessions.get(token);
        if (session == null) throw new IllegalArgumentException("Please log in again.");
        return session;
    }

    public synchronized void logout(String token) { if (token != null) sessions.remove(token); }

    public synchronized Appointment bookForPatient(String token, String providerId, String date, int start, int end,
                                                     String serviceType) {
        DemoSession session = authenticate(token);
        if (!"PATIENT".equals(session.role)) throw new IllegalArgumentException("Only patient accounts can book appointments.");
        Appointment appointment = book(providerId, session.username, session.displayName, date, start, end, serviceType);
        record("BOOK", session.username, appointment.id, appointment.date + " " + appointment.getStartTime());
        persist();
        return appointment;
    }

    public synchronized Appointment bookForPatient(String token, String providerId, String date, int start, int end) {
        return bookForPatient(token, providerId, date, start, end, null);
    }

    private Appointment book(String providerId, String username, String patientName, String date, int start, int end,
                             String serviceType) {
        Provider provider = requireProvider(providerId);
        validateDate(date);
        if (patientName == null || patientName.trim().isEmpty()) throw new IllegalArgumentException("Enter the patient's name.");
        if (start < OPEN_MINUTE || end > CLOSE_MINUTE || start >= end)
            throw new IllegalArgumentException("Appointments must fit within clinic hours (08:00–20:00).");
        String resolvedType = serviceType == null || serviceType.trim().isEmpty() ? provider.service : serviceType.trim();
        int requiredDuration = canonicalDuration(resolvedType);
        if (requiredDuration > 0 && end - start != requiredDuration)
            throw new IllegalArgumentException(resolvedType + " appointments must be " + requiredDuration + " minutes.");
        int buffer = "BLOCKED".equals(resolvedType) || "EMERGENCY".equals(resolvedType) ? 0 : BUFFER_MINUTES;
        IntervalTree calendar = calendar(providerId, date);
        if (calendar.findOverlap(start, Math.min(24 * 60, end + buffer)) != null)
            throw new IllegalArgumentException("That time overlaps an existing appointment or block. Choose another slot.");
        Appointment appointment = new Appointment(UUID.randomUUID().toString(), provider.id, provider.name,
                provider.service, patientName.trim(), date, start, end, username, resolvedType, "BOOKED",
                "BOOKED", false, buffer);
        calendar.insert(appointment);
        appointments.put(appointment.id, appointment);
        return appointment;
    }

    private void seedBooking(String providerId, String username, String patientName, String date, int start, int end) {
        Provider provider = requireProvider(providerId);
        Appointment appointment = new Appointment(UUID.randomUUID().toString(), provider.id, provider.name,
                provider.service, patientName, date, start, end, username, provider.service, "BOOKED", "BOOKED",
                false, BUFFER_MINUTES);
        calendar(providerId, date).insert(appointment);
        appointments.put(appointment.id, appointment);
    }

    private int canonicalDuration(String serviceType) {
        if ("General Consultation".equalsIgnoreCase(serviceType)) return 15;
        if ("Specialist Review".equalsIgnoreCase(serviceType)) return 30;
        if ("Dental/Minor Procedure".equalsIgnoreCase(serviceType)) return 45;
        if ("Full Diagnostics".equalsIgnoreCase(serviceType)) return 60;
        return 0;
    }

    public synchronized List<Appointment> findSlots(String providerId, String date, int duration,
                                                      int preferredStart, int preferredEnd) {
        Provider provider = requireProvider(providerId);
        validateDate(date);
        if (duration < 15 || duration > 180) throw new IllegalArgumentException("Duration must be 15 to 180 minutes.");
        if (preferredStart < 0 || preferredEnd > 24 * 60 || preferredStart >= preferredEnd)
            throw new IllegalArgumentException("Choose a valid preferred time range.");
        IntervalTree tree = calendar(providerId, date);
        PriorityQueue<Appointment> ranked = new PriorityQueue<Appointment>(11, new Comparator<Appointment>() {
            public int compare(Appointment a, Appointment b) { return Integer.compare(a.startMinute, b.startMinute); }
        });
        for (int start = Math.max(OPEN_MINUTE, preferredStart);
             start + duration + BUFFER_MINUTES <= Math.min(CLOSE_MINUTE, preferredEnd); start += 15) {
            if (tree.findOverlap(start, start + duration + BUFFER_MINUTES) == null)
                ranked.add(new Appointment("", provider.id, provider.name, provider.service, "", date, start,
                        start + duration, null, provider.service, "AVAILABLE", "AVAILABLE", false, 0));
        }
        List<Appointment> result = new ArrayList<Appointment>();
        while (!ranked.isEmpty()) result.add(ranked.poll());
        return result;
    }

    public synchronized List<Appointment> suggestSlots(String providerId, String date, int duration, int near) {
        List<Appointment> slots = findSlots(providerId, date, duration, OPEN_MINUTE, CLOSE_MINUTE);
        Collections.sort(slots, new Comparator<Appointment>() {
            public int compare(Appointment a, Appointment b) {
                int distance = Integer.compare(Math.abs(a.startMinute - near), Math.abs(b.startMinute - near));
                return distance != 0 ? distance : Integer.compare(a.startMinute, b.startMinute);
            }
        });
        return new ArrayList<Appointment>(slots.subList(0, Math.min(5, slots.size())));
    }

    public synchronized List<Appointment> getAppointments(String token) {
        DemoSession session = authenticate(token);
        List<Appointment> result = new ArrayList<Appointment>();
        for (Appointment appointment : appointments.values()) {
            if (visibleTo(session, appointment)) result.add(appointment);
        }
        Collections.sort(result, appointmentOrder());
        return result;
    }

    private boolean visibleTo(DemoSession session, Appointment appointment) {
        return "ADMIN".equals(session.role)
                || ("DOCTOR".equals(session.role) && appointment.providerId.equals(session.providerId))
                || ("PATIENT".equals(session.role) && (session.username.equals(appointment.username)
                || (appointment.username == null && appointment.patientName.equals(session.displayName))));
    }

    public synchronized Appointment cancel(String token, String appointmentId) {
        DemoSession session = authenticate(token);
        Appointment appointment = appointments.get(appointmentId == null ? "" : appointmentId.trim());
        if (appointment == null) throw new IllegalArgumentException("Appointment was not found.");
        authorizeAppointment(session, appointment);
        if (!"BOOKED".equals(appointment.status) && !"CHECKED_IN".equals(appointment.status))
            throw new IllegalArgumentException("Only booked or checked-in appointments can be cancelled.");
        if (!calendar(appointment.providerId, appointment.date).remove(appointment))
            throw new IllegalStateException("Could not remove the appointment from its calendar.");
        appointments.remove(appointment.id);
        cancelled.put(appointment.id, appointment);
        promotedEntries.remove(appointment.id);
        record("CANCEL", session.username, appointment.id, appointment.date + " " + appointment.getStartTime());
        promoteFromWaitlist(appointment.providerId, appointment.date, appointment.startMinute, appointment.getIntervalEnd());
        persist();
        return appointment;
    }

    public synchronized Appointment reschedule(String token, String id, String date, int start, int end) {
        DemoSession session = authenticate(token);
        Appointment old = appointments.get(id);
        if (old == null) throw new IllegalArgumentException("Appointment was not found.");
        authorizeAppointment(session, old);
        if (old.locked || !"BOOKED".equals(old.type)) throw new IllegalArgumentException("This schedule block cannot be rescheduled.");
        if (!"BOOKED".equals(old.status)) throw new IllegalArgumentException("Only booked appointments can be rescheduled.");
        validateDate(date);
        if (start < OPEN_MINUTE || end > CLOSE_MINUTE || start >= end) throw new IllegalArgumentException("Choose a valid future clinic time.");
        IntervalTree target = calendar(old.providerId, date);
        int busyEnd = Math.min(24 * 60, end + old.sanitizationBuffer);
        if (target.findOverlapExcept(start, busyEnd, old.id) != null)
            throw new IllegalArgumentException("The new time conflicts with another booking or block.");
        IntervalTree previous = calendar(old.providerId, old.date);
        if (!previous.remove(old)) throw new IllegalStateException("Could not remove the original interval.");
        Appointment moved = new Appointment(old.id, old.providerId, old.providerName, old.service, old.patientName,
                date, start, end, old.username, old.serviceType, old.status, old.type, old.locked, old.sanitizationBuffer);
        try {
            target.insert(moved);
            appointments.put(moved.id, moved);
        } catch (RuntimeException ex) {
            previous.insert(old);
            throw ex;
        }
        record("RESCHEDULE", session.username, moved.id, old.date + " " + old.getStartTime() + " -> " + date + " " + moved.getStartTime());
        notifyUser(moved.username, "Your appointment was rescheduled to " + date + " at " + moved.getStartTime() + ".", "RESCHEDULE");
        persist();
        return moved;
    }

    public synchronized List<WaitlistEntry> joinWaitlist(String token, String providerId, String date, String urgency,
                                                          int duration, String serviceType) {
        DemoSession session = authenticate(token);
        if (!"PATIENT".equals(session.role)) throw new IllegalArgumentException("Only patients can join the waitlist.");
        requireProvider(providerId);
        validateDate(date);
        if (duration < 15 || duration > 180) throw new IllegalArgumentException("Duration must be 15 to 180 minutes.");
        String level = urgency == null ? "ROUTINE" : urgency.trim().toUpperCase();
        if (!"ROUTINE".equals(level) && !"URGENT".equals(level) && !"EMERGENCY".equals(level))
            throw new IllegalArgumentException("Urgency must be ROUTINE, URGENT, or EMERGENCY.");
        String resolvedService = serviceType == null ? "" : serviceType.trim();
        int requiredDuration = canonicalDuration(resolvedService);
        if (requiredDuration > 0 && duration != requiredDuration)
            throw new IllegalArgumentException(resolvedService + " waitlist entries must be " + requiredDuration + " minutes.");
        WaitlistEntry entry = newWaitlistEntry(providerId, date, session.username, session.displayName, level, duration,
                resolvedService);
        waitlist(providerId, date).add(entry);
        record("WAITLIST", session.username, entry.id, level + " " + date);
        persist();
        return waitlistFor(session);
    }

    public synchronized List<WaitlistEntry> waitlistForToken(String token) {
        return waitlistFor(authenticate(token));
    }

    private List<WaitlistEntry> waitlistFor(DemoSession session) {
        List<WaitlistEntry> result = new ArrayList<WaitlistEntry>();
        for (PriorityQueue<WaitlistEntry> queue : waitlists.values()) for (WaitlistEntry entry : queue) {
            if ("ADMIN".equals(session.role) || ("DOCTOR".equals(session.role) && session.providerId.equals(entry.providerId))
                    || ("PATIENT".equals(session.role) && session.username.equals(entry.username))) result.add(entry);
        }
        Collections.sort(result);
        return result;
    }

    private void promoteFromWaitlist(String providerId, String date, int start, int freedEnd) {
        PriorityQueue<WaitlistEntry> queue = waitlists.get(key(providerId, date));
        if (queue == null || queue.isEmpty()) return;
        List<WaitlistEntry> deferred = new ArrayList<WaitlistEntry>();
        WaitlistEntry promoted = null;
        while (!queue.isEmpty()) {
            WaitlistEntry entry = queue.poll();
            int end = start + entry.duration;
            if (promoted == null && end + BUFFER_MINUTES <= freedEnd
                    && calendar(providerId, date).findOverlap(start, end + BUFFER_MINUTES) == null) {
                promoted = entry;
                Appointment appointment = book(providerId, entry.username, entry.patientName, date, start, end, entry.serviceType);
                appointments.get(appointment.id).status = "BOOKED";
                promotedEntries.put(appointment.id, entry);
                record("PROMOTION", "system", appointment.id, entry.username);
                notifyUser(entry.username, "A " + date + " " + appointment.getStartTime() + " appointment was auto-promoted from the waitlist.", "WAITLIST_PROMOTION");
            } else deferred.add(entry);
        }
        queue.addAll(deferred);
    }

    public synchronized Appointment emergencyOverride(String token, String providerId, String date, int start, int end) {
        DemoSession session = authenticate(token);
        requireStaffForProvider(session, providerId);
        validateDate(date);
        if (start < OPEN_MINUTE || end > CLOSE_MINUTE || start >= end) throw new IllegalArgumentException("Choose a valid emergency interval.");
        IntervalTree tree = calendar(providerId, date);
        List<Appointment> overlaps = tree.findOverlaps(start, end + BUFFER_MINUTES);
        for (Appointment item : overlaps) {
            if (item.locked || !"BOOKED".equals(item.type))
                throw new IllegalArgumentException("Emergency overrides cannot overlap locked break blocks.");
            if (!"BOOKED".equals(item.status))
                throw new IllegalArgumentException("Emergency overrides can only shift appointments that are still booked.");
        }
        for (Appointment item : overlaps) tree.remove(item);
        Provider provider = requireProvider(providerId);
        Appointment emergency = new Appointment(UUID.randomUUID().toString(), provider.id, provider.name, provider.service,
                "Emergency", date, start, end, null, "EMERGENCY", "BOOKED", "EMERGENCY", true, BUFFER_MINUTES);
        tree.insert(emergency);
        blocks.put(emergency.id, emergency);
        for (Appointment item : overlaps) {
            int duration = item.endMinute - item.startMinute;
            int shiftedStart = nextFree(tree, date, Math.max(end + BUFFER_MINUTES, item.startMinute), duration + item.sanitizationBuffer);
            if (shiftedStart >= 0) {
                Appointment shifted = new Appointment(item.id, item.providerId, item.providerName, item.service,
                        item.patientName, date, shiftedStart, shiftedStart + duration, item.username, item.serviceType,
                        item.status, item.type, false, item.sanitizationBuffer);
                tree.insert(shifted);
                appointments.put(shifted.id, shifted);
                notifyUser(shifted.username, "Your routine appointment was shifted to " + shifted.getStartTime() + " due to an emergency.", "EMERGENCY_RESCHEDULE");
            } else {
                appointments.remove(item.id);
                WaitlistEntry entry = newWaitlistEntry(item.providerId, date, item.username, item.patientName,
                        "URGENT", duration, item.serviceType);
                waitlist(item.providerId, date).add(entry);
                notifyUser(item.username, "Your appointment could not fit after an emergency override and was added to the urgent waitlist.", "EMERGENCY_RESCHEDULE");
            }
        }
        record("OVERRIDE", session.username, emergency.id, date + " " + emergency.getStartTime());
        persist();
        return emergency;
    }

    private int nextFree(IntervalTree tree, String date, int from, int durationWithBuffer) {
        for (int start = Math.max(OPEN_MINUTE, from); start + durationWithBuffer <= CLOSE_MINUTE; start += 15)
            if (tree.findOverlap(start, start + durationWithBuffer) == null) return start;
        return -1;
    }

    public synchronized List<Appointment> addBreak(String token, String providerId, String date, int start, int end,
                                                     String weekdays, String endDate, String label) {
        DemoSession session = authenticate(token);
        requireStaffForProvider(session, providerId);
        requireProvider(providerId);
        validateDate(date);
        if (start < OPEN_MINUTE || end > CLOSE_MINUTE || start >= end) throw new IllegalArgumentException("Choose a valid break interval.");
        LocalDate first = LocalDate.parse(date);
        LocalDate last;
        try { last = endDate == null || endDate.trim().isEmpty() ? first : LocalDate.parse(endDate); }
        catch (RuntimeException ex) { throw new IllegalArgumentException("End date must use YYYY-MM-DD format."); }
        if (last.isBefore(LocalDate.now())) throw new IllegalArgumentException("Choose today or a future end date.");
        if (last.isBefore(first) || last.isAfter(first.plusDays(365))) throw new IllegalArgumentException("Recurring blocks must end within one year.");
        List<DayOfWeek> days = parseWeekdays(weekdays);
        List<Appointment> created = new ArrayList<Appointment>();
        for (LocalDate current = first; !current.isAfter(last); current = current.plusDays(1)) {
            if (!days.isEmpty() && !days.contains(current.getDayOfWeek())) continue;
            String day = current.toString();
            Appointment block = new Appointment(UUID.randomUUID().toString(), providerId, requireProvider(providerId).name,
                    label == null || label.trim().isEmpty() ? "Provider Break" : label.trim(), "Blocked", day, start, end,
                    session.username, "BLOCKED", "BLOCKED", "BLOCKED", true, 0);
            calendar(providerId, day).insert(block);
            blocks.put(block.id, block);
            created.add(block);
            record("BLOCK", session.username, block.id, day + " " + block.getStartTime());
        }
        persist();
        return created;
    }

    public synchronized void updateStatus(String token, String id, String nextStatus, String diagnosis, String medicines,
                                          int followUpDays) {
        DemoSession session = authenticate(token);
        Appointment appointment = appointments.get(id);
        if (appointment == null) throw new IllegalArgumentException("Appointment was not found.");
        authorizeAppointment(session, appointment);
        if (!"ADMIN".equals(session.role) && !"DOCTOR".equals(session.role))
            throw new IllegalArgumentException("Only clinical staff can update appointment status.");
        String current = appointment.status;
        boolean valid = ("BOOKED".equals(current) && ("CHECKED_IN".equals(nextStatus) || "CANCELLED".equals(nextStatus) || "NO_SHOW".equals(nextStatus)))
                || ("CHECKED_IN".equals(current) && ("IN_CONSULTATION".equals(nextStatus) || "CANCELLED".equals(nextStatus) || "NO_SHOW".equals(nextStatus)))
                || ("IN_CONSULTATION".equals(current) && "COMPLETED".equals(nextStatus));
        if (!valid) throw new IllegalArgumentException("Invalid appointment status transition: " + current + " -> " + nextStatus + ".");
        if ("CANCELLED".equals(nextStatus) || "NO_SHOW".equals(nextStatus)) {
            cancelAppointmentForStaff(session, appointment);
            appointment.status = nextStatus;
        } else appointment.status = nextStatus;
        if ("COMPLETED".equals(nextStatus) && diagnosis != null && !diagnosis.trim().isEmpty()) {
            if (followUpDays != 0 && followUpDays != 7 && followUpDays != 14 && followUpDays != 30)
                throw new IllegalArgumentException("Follow-up period must be 7, 14, or 30 days.");
            prescriptions.add(new Prescription(appointment.id, appointment.username, appointment.patientName,
                    appointment.providerId, appointment.providerName, diagnosis.trim(), medicines == null ? "" : medicines.trim(), followUpDays));
            notifyUser(appointment.username, "A new prescription and visit summary are available.", "PRESCRIPTION");
        }
        record("STATUS", session.username, appointment.id, current + " -> " + nextStatus);
        persist();
    }

    private void cancelAppointmentForStaff(DemoSession session, Appointment appointment) {
        if (!calendar(appointment.providerId, appointment.date).remove(appointment))
            throw new IllegalStateException("Could not remove the appointment from its calendar.");
        appointments.remove(appointment.id);
        cancelled.put(appointment.id, appointment);
        promotedEntries.remove(appointment.id);
        record("CANCEL", session.username, appointment.id, appointment.date);
        promoteFromWaitlist(appointment.providerId, appointment.date, appointment.startMinute, appointment.getIntervalEnd());
    }

    public synchronized Prescription addPrescription(String token, String appointmentId, String diagnosis, String medicines, int followUpDays) {
        DemoSession session = authenticate(token);
        Appointment appointment = appointments.get(appointmentId);
        if (appointment == null) throw new IllegalArgumentException("Appointment was not found.");
        authorizeAppointment(session, appointment);
        if (!"DOCTOR".equals(session.role) && !"ADMIN".equals(session.role))
            throw new IllegalArgumentException("Only doctors and administrators can write prescriptions.");
        if (diagnosis == null || diagnosis.trim().isEmpty()) throw new IllegalArgumentException("Diagnosis notes are required.");
        if (followUpDays != 0 && followUpDays != 7 && followUpDays != 14 && followUpDays != 30)
            throw new IllegalArgumentException("Follow-up period must be 7, 14, or 30 days.");
        Prescription result = new Prescription(appointment.id, appointment.username, appointment.patientName,
                appointment.providerId, appointment.providerName, diagnosis.trim(), medicines == null ? "" : medicines.trim(), followUpDays);
        prescriptions.add(result);
        notifyUser(appointment.username, "A new prescription and visit summary are available.", "PRESCRIPTION");
        persist();
        return result;
    }

    public synchronized List<Prescription> getPrescriptions(String token) {
        DemoSession session = authenticate(token);
        List<Prescription> result = new ArrayList<Prescription>();
        for (Prescription item : prescriptions) {
            Appointment appointment = appointments.get(item.appointmentId);
            if ("ADMIN".equals(session.role) || ("DOCTOR".equals(session.role) && appointment != null && appointment.providerId.equals(session.providerId))
                    || ("PATIENT".equals(session.role) && session.username.equals(item.patientUsername))) result.add(item);
        }
        return result;
    }

    public synchronized Map<String, String> getProfile(String token) {
        DemoSession session = authenticate(token);
        if (!"PATIENT".equals(session.role)) throw new IllegalArgumentException("Only patient accounts have a medical profile.");
        return profile(accounts.get(session.username));
    }

    public synchronized Map<String, String> getPatientProfile(String token, String appointmentId) {
        DemoSession session = authenticate(token);
        Appointment appointment = appointments.get(appointmentId);
        if (appointment == null) throw new IllegalArgumentException("Appointment was not found.");
        if (!"ADMIN".equals(session.role) && !("DOCTOR".equals(session.role) && session.providerId.equals(appointment.providerId)))
            throw new IllegalArgumentException("Only the assigned doctor or an administrator can view this medical profile.");
        Account account = accounts.get(appointment.username);
        Map<String, String> result = account == null ? new HashMap<String, String>() : profile(account);
        result.put("patientName", appointment.patientName);
        return result;
    }

    public synchronized Map<String, String> updateProfile(String token, String age, String bloodGroup, String allergies, String emergencyContact) {
        DemoSession session = authenticate(token);
        if (!"PATIENT".equals(session.role)) throw new IllegalArgumentException("Only patient accounts can update a medical profile.");
        Account account = accounts.get(session.username);
        account.age = bounded(age, 20, "Age");
        account.bloodGroup = bounded(bloodGroup, 12, "Blood group");
        account.allergies = bounded(allergies, 500, "Allergies");
        account.emergencyContact = bounded(emergencyContact, 100, "Emergency contact");
        persist();
        return profile(account);
    }

    private Map<String, String> profile(Account account) {
        Map<String, String> result = new HashMap<String, String>();
        result.put("age", account.age); result.put("bloodGroup", account.bloodGroup);
        result.put("allergies", account.allergies); result.put("emergencyContact", account.emergencyContact);
        return result;
    }

    public synchronized List<Notification> notifications(String token) {
        DemoSession session = authenticate(token);
        List<Notification> result = new ArrayList<Notification>();
        for (Notification item : notifications) if (session.username.equals(item.username)) result.add(item);
        return result;
    }

    public synchronized void markNotificationRead(String token, String id) {
        DemoSession session = authenticate(token);
        for (Notification item : notifications) {
            if (item.id.equals(id) && session.username.equals(item.username)) {
                item.read = true;
                persist();
                return;
            }
        }
        throw new IllegalArgumentException("Notification was not found.");
    }

    public synchronized Map<String, Object> analytics(String token) {
        DemoSession session = authenticate(token);
        if (!"ADMIN".equals(session.role)) throw new IllegalArgumentException("Administrator access is required.");
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("totalAppointments", appointments.size());
        Map<String, Object> utilization = new HashMap<String, Object>();
        for (Provider provider : providers.values()) {
            int booked = 0;
            java.util.Set<String> activeDates = new java.util.HashSet<String>();
            for (Appointment item : appointments.values()) {
                if (provider.id.equals(item.providerId) && "BOOKED".equals(item.type)) {
                    booked += item.endMinute - item.startMinute;
                    activeDates.add(item.date);
                }
            }
            int capacity = Math.max(1, activeDates.size()) * (CLOSE_MINUTE - OPEN_MINUTE);
            utilization.put(provider.id, Math.round(booked * 10000.0 / capacity) / 100.0);
        }
        result.put("utilizationPercentByProvider", utilization);
        Map<String, Integer> peakHours = new HashMap<String, Integer>();
        for (Appointment item : appointments.values()) {
            String hour = String.format("%02d:00", item.startMinute / 60);
            peakHours.put(hour, peakHours.containsKey(hour) ? peakHours.get(hour) + 1 : 1);
        }
        result.put("peakBookingHours", peakHours);
        int queueSize = 0;
        for (PriorityQueue<WaitlistEntry> queue : waitlists.values()) queueSize += queue.size();
        result.put("waitlistSize", queueSize);
        int cancelledCount = 0;
        int noShowCount = 0;
        for (AuditEvent event : audit) {
            if ("CANCEL".equals(event.action)) cancelledCount++;
            if ("STATUS".equals(event.action) && event.detail.endsWith("-> NO_SHOW")) noShowCount++;
        }
        result.put("cancellations", cancelledCount);
        result.put("noShows", noShowCount);
        return result;
    }

    public synchronized IntervalTree.NodeView debugTree(String token, String providerId, String date) {
        DemoSession session = authenticate(token);
        requireProvider(providerId);
        if (!"ADMIN".equals(session.role) && !("DOCTOR".equals(session.role) && session.providerId.equals(providerId)))
            throw new IllegalArgumentException("Only the assigned provider or an administrator can inspect this tree.");
        validateDate(date);
        return calendar(providerId, date).snapshot();
    }

    public synchronized List<AuditEvent> auditTrail(String token) {
        DemoSession session = authenticate(token);
        if (!"ADMIN".equals(session.role)) throw new IllegalArgumentException("Administrator access is required.");
        return new ArrayList<AuditEvent>(audit);
    }

    public synchronized AuditEvent undoLast(String token) {
        DemoSession session = authenticate(token);
        if (!"ADMIN".equals(session.role)) throw new IllegalArgumentException("Administrator access is required.");
        AuditEvent event = null;
        for (AuditEvent candidate : audit) {
            if ("CANCEL".equals(candidate.action) || "BLOCK".equals(candidate.action)) { event = candidate; break; }
        }
        if (event == null)
            throw new IllegalArgumentException("The latest action is not an undoable cancellation or block.");
        if ("CANCEL".equals(event.action)) {
            Appointment original = cancelled.get(event.targetId);
            if (original == null) throw new IllegalStateException("The cancelled appointment record is unavailable.");
            IntervalTree tree = calendar(original.providerId, original.date);
            List<Appointment> conflicts = tree.findOverlaps(original.startMinute, original.getIntervalEnd());
            for (Appointment conflict : conflicts) {
                WaitlistEntry promoted = promotedEntries.get(conflict.id);
                if (promoted == null)
                    throw new IllegalArgumentException("The original time is no longer available, so this cancellation cannot be undone.");
            }
            for (Appointment conflict : conflicts) {
                tree.remove(conflict);
                appointments.remove(conflict.id);
                WaitlistEntry promoted = promotedEntries.remove(conflict.id);
                waitlist(promoted.providerId, promoted.date).add(promoted);
                notifyUser(promoted.username, "Your auto-promoted appointment was returned to the waitlist while the cancellation was undone.", "WAITLIST_REQUEUED");
            }
            tree.insert(original);
            appointments.put(original.id, original);
            cancelled.remove(original.id);
        } else {
            Appointment block = blocks.get(event.targetId);
            if (block == null || !calendar(block.providerId, block.date).remove(block))
                throw new IllegalStateException("The schedule block is unavailable.");
            blocks.remove(block.id);
        }
        audit.remove(event);
        record("UNDO", session.username, event.targetId, event.action);
        persist();
        return event;
    }

    public synchronized List<Appointment> blockIntervals(String token, String providerId, String date) {
        DemoSession session = authenticate(token);
        requireProvider(providerId);
        validateDate(date);
        return calendar(providerId, date).all();
    }

    private void authorizeAppointment(DemoSession session, Appointment appointment) {
        if ("PATIENT".equals(session.role) && !(session.username.equals(appointment.username)
                || (appointment.username == null && session.displayName.equals(appointment.patientName))))
            throw new IllegalArgumentException("You can only manage your own appointments.");
        if ("DOCTOR".equals(session.role) && !appointment.providerId.equals(session.providerId))
            throw new IllegalArgumentException("You can only manage appointments assigned to your provider.");
    }

    private void requireStaffForProvider(DemoSession session, String providerId) {
        if (!"ADMIN".equals(session.role) && !("DOCTOR".equals(session.role) && providerId.equals(session.providerId)))
            throw new IllegalArgumentException("Only the assigned doctor or an administrator can change this schedule.");
    }

    private void notifyUser(String username, String message, String type) {
        if (username != null && !username.isEmpty()) notifications.add(new Notification(username, message, type));
    }

    private void record(String action, String actor, String targetId, String detail) {
        audit.addFirst(new AuditEvent(action, actor, targetId, detail));
        while (audit.size() > 2000) audit.removeLast();
    }

    private PriorityQueue<WaitlistEntry> waitlist(String providerId, String date) {
        String key = key(providerId, date);
        PriorityQueue<WaitlistEntry> queue = waitlists.get(key);
        if (queue == null) { queue = new PriorityQueue<WaitlistEntry>(); waitlists.put(key, queue); }
        return queue;
    }

    private WaitlistEntry newWaitlistEntry(String providerId, String date, String username, String patientName,
                                           String urgency, int duration, String serviceType) {
        lastWaitlistTimestamp = Math.max(System.currentTimeMillis(), lastWaitlistTimestamp + 1);
        return new WaitlistEntry(UUID.randomUUID().toString(), providerId, date, username, patientName, urgency,
                duration, serviceType, lastWaitlistTimestamp);
    }

    private String key(String providerId, String date) { return providerId + "|" + date; }

    private Provider requireProvider(String id) {
        Provider provider = providers.get(id);
        if (provider == null) throw new IllegalArgumentException("Choose a valid provider.");
        return provider;
    }

    private void addProvider(Provider provider) { providers.put(provider.id, provider); }

    private DemoSession createSession(String username, Account account) {
        DemoSession session = new DemoSession(UUID.randomUUID().toString(), username, account.displayName, account.role, account.providerId);
        sessions.put(session.token, session);
        return session;
    }

    private IntervalTree calendar(String providerId, String date) {
        String key = key(providerId, date);
        IntervalTree tree = calendars.get(key);
        if (tree == null) { tree = new IntervalTree(); calendars.put(key, tree); }
        return tree;
    }

    private void validateDate(String date) {
        try {
            LocalDate parsed = LocalDate.parse(date);
            if (parsed.isBefore(LocalDate.now())) throw new IllegalArgumentException("Choose today or a future date.");
        } catch (RuntimeException ex) {
            if (ex instanceof IllegalArgumentException && ex.getMessage() != null && ex.getMessage().startsWith("Choose")) throw ex;
            throw new IllegalArgumentException("Date must use YYYY-MM-DD format.");
        }
    }

    private Comparator<Appointment> appointmentOrder() {
        return new Comparator<Appointment>() {
            public int compare(Appointment a, Appointment b) {
                int date = a.date.compareTo(b.date);
                return date != 0 ? date : Integer.compare(a.startMinute, b.startMinute);
            }
        };
    }

    private List<DayOfWeek> parseWeekdays(String text) {
        List<DayOfWeek> result = new ArrayList<DayOfWeek>();
        if (text == null || text.trim().isEmpty()) return result;
        for (String value : text.split(",")) {
            String day = value.trim().toUpperCase();
            try { result.add(DayOfWeek.valueOf(day.length() == 3 ? expandDay(day) : day)); }
            catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Weekdays must use MON,TUE,WED,THU,FRI,SAT,SUN."); }
        }
        return result;
    }

    private String expandDay(String day) {
        if ("MON".equals(day)) return "MONDAY";
        if ("TUE".equals(day)) return "TUESDAY";
        if ("WED".equals(day)) return "WEDNESDAY";
        if ("THU".equals(day)) return "THURSDAY";
        if ("FRI".equals(day)) return "FRIDAY";
        if ("SAT".equals(day)) return "SATURDAY";
        if ("SUN".equals(day)) return "SUNDAY";
        return day;
    }

    private String bounded(String value, int max, String field) {
        String safe = value == null ? "" : value.trim();
        if (safe.length() > max) throw new IllegalArgumentException(field + " must be " + max + " characters or fewer.");
        return safe;
    }

    private void persist() {
        if (!persistenceEnabled) return;
        try {
            Path parent = storePath.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            Path temp = storePath.resolveSibling(storePath.getFileName().toString() + ".tmp");
            Files.write(temp, Json.stringify(snapshot()).getBytes(StandardCharsets.UTF_8));
            try { Files.move(temp, storePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException ex) { Files.move(temp, storePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException ex) {
            persistenceEnabled = false;
            System.err.println("Could not persist CareSlot data to " + storePath
                    + "; continuing with in-memory data for this run. " + ex.getMessage());
        }
    }

    private Map<String, Object> snapshot() {
        Map<String, Object> root = new HashMap<String, Object>();
        List<Object> users = new ArrayList<Object>();
        for (Map.Entry<String, Account> entry : accounts.entrySet()) {
            Account a = entry.getValue(); Map<String, Object> item = new HashMap<String, Object>();
            item.put("username", entry.getKey()); item.put("password", a.password); item.put("displayName", a.displayName);
            item.put("role", a.role); item.put("providerId", a.providerId); item.put("age", a.age);
            item.put("bloodGroup", a.bloodGroup); item.put("allergies", a.allergies); item.put("emergencyContact", a.emergencyContact);
            users.add(item);
        }
        root.put("users", users);
        root.put("appointments", serializeAppointments(appointments.values()));
        root.put("blocks", serializeAppointments(blocks.values()));
        List<Object> queued = new ArrayList<Object>();
        for (PriorityQueue<WaitlistEntry> queue : waitlists.values()) for (WaitlistEntry entry : queue) queued.add(waitlistMap(entry));
        root.put("waitlists", queued);
        List<Object> scripts = new ArrayList<Object>();
        for (Prescription item : prescriptions) scripts.add(prescriptionMap(item));
        root.put("prescriptions", scripts);
        List<Object> notices = new ArrayList<Object>();
        for (Notification item : notifications) notices.add(notificationMap(item));
        root.put("notifications", notices);
        List<Object> events = new ArrayList<Object>();
        for (AuditEvent item : audit) events.add(auditMap(item));
        root.put("audit", events);
        root.put("cancelled", serializeAppointments(cancelled.values()));
        List<Object> promoted = new ArrayList<Object>();
        for (Map.Entry<String, WaitlistEntry> entry : promotedEntries.entrySet()) {
            Map<String, Object> record = new HashMap<String, Object>();
            record.put("appointmentId", entry.getKey());
            record.put("entry", waitlistMap(entry.getValue()));
            promoted.add(record);
        }
        root.put("promotedEntries", promoted);
        return root;
    }

    private List<Object> serializeAppointments(Iterable<Appointment> source) {
        List<Object> result = new ArrayList<Object>();
        for (Appointment a : source) result.add(appointmentMap(a));
        return result;
    }

    private Map<String, Object> appointmentMap(Appointment a) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", a.id); m.put("providerId", a.providerId); m.put("providerName", a.providerName);
        m.put("service", a.service); m.put("patientName", a.patientName); m.put("date", a.date);
        m.put("startMinute", a.startMinute); m.put("endMinute", a.endMinute); m.put("username", a.username);
        m.put("serviceType", a.serviceType); m.put("status", a.status); m.put("type", a.type);
        m.put("locked", a.locked); m.put("sanitizationBuffer", a.sanitizationBuffer);
        return m;
    }

    private Map<String, Object> waitlistMap(WaitlistEntry a) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", a.id); m.put("providerId", a.providerId); m.put("date", a.date); m.put("username", a.username);
        m.put("patientName", a.patientName); m.put("urgency", a.urgency); m.put("duration", a.duration);
        m.put("serviceType", a.serviceType); m.put("registeredAt", a.registeredAt); return m;
    }

    private Map<String, Object> prescriptionMap(Prescription a) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", a.id); m.put("appointmentId", a.appointmentId); m.put("patientUsername", a.patientUsername);
        m.put("patientName", a.patientName); m.put("providerId", a.providerId); m.put("providerName", a.providerName); m.put("diagnosis", a.diagnosis);
        m.put("medicines", a.medicines); m.put("followUpDays", a.followUpDays); m.put("createdAt", a.createdAt); return m;
    }

    private Map<String, Object> notificationMap(Notification a) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", a.id); m.put("username", a.username); m.put("message", a.message); m.put("type", a.type);
        m.put("createdAt", a.createdAt); m.put("read", a.read); return m;
    }

    private Map<String, Object> auditMap(AuditEvent a) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", a.id); m.put("action", a.action); m.put("actor", a.actor); m.put("targetId", a.targetId);
        m.put("detail", a.detail); m.put("timestamp", a.timestamp); return m;
    }

    private void loadStore() throws IOException {
        Map<String, Object> root = Json.object(Json.parse(new String(Files.readAllBytes(storePath), StandardCharsets.UTF_8)));
        for (Object value : list(root.get("users"))) {
            Map<String, Object> m = Json.object(value);
            Account a = new Account(str(m, "password"), str(m, "displayName"), str(m, "role"), nullable(m.get("providerId")));
            a.age = str(m, "age"); a.bloodGroup = str(m, "bloodGroup"); a.allergies = str(m, "allergies"); a.emergencyContact = str(m, "emergencyContact");
            accounts.put(str(m, "username"), a);
        }
        for (Object value : list(root.get("appointments"))) {
            Appointment a = readAppointment(value); appointments.put(a.id, a); calendar(a.providerId, a.date).insert(a);
        }
        for (Object value : list(root.get("blocks"))) {
            Appointment a = readAppointment(value); blocks.put(a.id, a); calendar(a.providerId, a.date).insert(a);
        }
        for (Object value : list(root.get("cancelled"))) {
            Appointment a = readAppointment(value); cancelled.put(a.id, a);
        }
        for (Object value : list(root.get("promotedEntries"))) {
            Map<String, Object> record = Json.object(value);
            Map<String, Object> m = Json.object(record.get("entry"));
            WaitlistEntry entry = new WaitlistEntry(str(m, "id"), str(m, "providerId"), str(m, "date"), str(m, "username"),
                    str(m, "patientName"), str(m, "urgency"), integer(m, "duration"), str(m, "serviceType"), number(m, "registeredAt"));
            promotedEntries.put(str(record, "appointmentId"), entry);
            lastWaitlistTimestamp = Math.max(lastWaitlistTimestamp, entry.registeredAt);
        }
        for (Object value : list(root.get("waitlists"))) {
            Map<String, Object> m = Json.object(value);
            WaitlistEntry entry = new WaitlistEntry(str(m, "id"), str(m, "providerId"), str(m, "date"), str(m, "username"),
                    str(m, "patientName"), str(m, "urgency"), integer(m, "duration"), str(m, "serviceType"), number(m, "registeredAt"));
            lastWaitlistTimestamp = Math.max(lastWaitlistTimestamp, entry.registeredAt);
            waitlist(entry.providerId, entry.date).add(entry);
        }
        for (Object value : list(root.get("prescriptions"))) {
            Map<String, Object> m = Json.object(value);
            prescriptions.add(new Prescription(str(m, "id"), str(m, "appointmentId"), str(m, "patientUsername"),
                    str(m, "patientName"), str(m, "providerId"), str(m, "providerName"), str(m, "diagnosis"), str(m, "medicines"),
                    integer(m, "followUpDays"), number(m, "createdAt")));
        }
        for (Object value : list(root.get("notifications"))) {
            Map<String, Object> m = Json.object(value);
            notifications.add(new Notification(str(m, "id"), str(m, "username"), str(m, "message"), str(m, "type"),
                    number(m, "createdAt"), bool(m.get("read"))));
        }
        for (Object value : list(root.get("audit"))) {
            Map<String, Object> m = Json.object(value);
            audit.addLast(new AuditEvent(str(m, "id"), str(m, "action"), str(m, "actor"), str(m, "targetId"),
                    str(m, "detail"), number(m, "timestamp")));
        }
    }

    private Appointment readAppointment(Object value) {
        Map<String, Object> m = Json.object(value);
        return new Appointment(str(m, "id"), str(m, "providerId"), str(m, "providerName"), str(m, "service"),
                str(m, "patientName"), str(m, "date"), integer(m, "startMinute"), integer(m, "endMinute"),
                nullable(m.get("username")), str(m, "serviceType"), defaultValue(str(m, "status"), "BOOKED"),
                defaultValue(str(m, "type"), "BOOKED"), bool(m.get("locked")), integerDefault(m, "sanitizationBuffer", 5));
    }

    private List<?> list(Object value) { return value instanceof List ? (List<?>) value : Collections.emptyList(); }
    private String str(Map<String, Object> m, String key) { Object v = m.get(key); return v == null ? "" : String.valueOf(v); }
    private String nullable(Object value) { return value == null ? null : String.valueOf(value); }
    private int integer(Map<String, Object> m, String key) { return integerDefault(m, key, 0); }
    private int integerDefault(Map<String, Object> m, String key, int fallback) {
        Object v = m.get(key); return v instanceof Number ? ((Number) v).intValue() : fallback;
    }
    private long number(Map<String, Object> m, String key) { Object v = m.get(key); return v instanceof Number ? ((Number) v).longValue() : 0L; }
    private boolean bool(Object value) { return Boolean.TRUE.equals(value); }
    private String defaultValue(String value, String fallback) { return value.isEmpty() ? fallback : value; }
}
