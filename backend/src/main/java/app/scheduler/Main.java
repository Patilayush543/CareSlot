package app.scheduler;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Main {
    private static final Scheduler scheduler = new Scheduler();

    public static void main(String[] args) throws Exception {
        int port = serverPort();
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/", Main::root);
        server.createContext("/api", Main::route);
        server.start();
        System.out.println("Appointment Slot Finder API running on port " + port);
    }

    private static void root(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equals(exchange.getRequestMethod())) { send(exchange, 204, ""); return; }
        if (!"/".equals(exchange.getRequestURI().getPath())) {
            send(exchange, 404, map("error", "Not found."));
            return;
        }
        if (!"GET".equals(exchange.getRequestMethod())) {
            send(exchange, 405, map("error", "Use GET."));
            return;
        }
        send(exchange, 200, map("service", "CareSlot API", "status", "ok",
                "health", "/api/health", "providers", "/api/providers"));
    }

    private static int serverPort() {
        String configured = System.getenv("PORT");
        if (configured == null || configured.trim().isEmpty()) return 8080;
        try {
            int port = Integer.parseInt(configured.trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("PORT must be a number between 1 and 65535.");
        }
    }

    private static void route(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equals(exchange.getRequestMethod())) { send(exchange, 204, ""); return; }
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        try {
            if ("/api/health".equals(path) && "GET".equals(method)) { send(exchange, 200, map("status", "ok")); return; }
            if ("/api/login".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                send(exchange, 200, sessionJson(scheduler.login(required(body, "username"), required(body, "password")))); return;
            }
            if ("/api/register".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                send(exchange, 201, sessionJson(scheduler.registerPatient(required(body, "username"), required(body, "password"), required(body, "displayName")))); return;
            }
            if ("/api/logout".equals(path) && "POST".equals(method)) {
                scheduler.logout(bearerToken(exchange)); send(exchange, 200, map("status", "logged out")); return;
            }
            if ("/api/providers".equals(path) && "GET".equals(method)) {
                List<Object> providers = new ArrayList<Object>();
                for (Provider p : scheduler.getProviders()) providers.add(map("id", p.id, "name", p.name, "service", p.service));
                send(exchange, 200, providers); return;
            }
            if ("/api/slots".equals(path) && "GET".equals(method)) {
                Map<String, String> q = query(exchange);
                scheduler.authenticate(bearerToken(exchange));
                send(exchange, 200, appointmentList(scheduler.findSlots(required(q, "providerId"), required(q, "date"),
                        integer(q, "duration"), integer(q, "from"), integer(q, "to")))); return;
            }
            if ("/api/slots/suggest".equals(path) && "GET".equals(method)) {
                Map<String, String> q = query(exchange);
                scheduler.authenticate(bearerToken(exchange));
                int near = q.containsKey("near") ? integer(q, "near") : q.containsKey("from") ? integer(q, "from") : 9 * 60;
                send(exchange, 200, appointmentList(scheduler.suggestSlots(required(q, "providerId"), required(q, "date"),
                        integer(q, "duration"), near))); return;
            }
            if ("/api/appointments".equals(path) && "GET".equals(method)) {
                send(exchange, 200, appointmentList(scheduler.getAppointments(bearerToken(exchange)))); return;
            }
            if ("/api/appointments".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Appointment appointment = scheduler.bookForPatient(bearerToken(exchange), required(body, "providerId"),
                        required(body, "date"), parseTime(required(body, "startTime")), parseTime(required(body, "endTime")),
                        optional(body, "serviceType"));
                send(exchange, 201, appointmentJson(appointment)); return;
            }
            if ("/api/appointments/reschedule".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Appointment appointment = scheduler.reschedule(bearerToken(exchange), required(body, "appointmentId"),
                        required(body, "date"), parseTime(required(body, "startTime")), parseTime(required(body, "endTime")));
                send(exchange, 200, appointmentJson(appointment)); return;
            }
            if ("/api/appointments/status".equals(path) && "PATCH".equals(method)) {
                Map<String, Object> body = body(exchange);
                scheduler.updateStatus(bearerToken(exchange), required(body, "appointmentId"), required(body, "status"),
                        optional(body, "diagnosis"), optional(body, "medicines"), optionalInteger(body, "followUpDays", 0));
                send(exchange, 200, map("status", "updated")); return;
            }
            if ("/api/appointments".equals(path) && "DELETE".equals(method)) {
                Appointment appointment = scheduler.cancel(bearerToken(exchange), required(query(exchange), "id"));
                send(exchange, 200, appointmentJson(appointment)); return;
            }
            if (path.startsWith("/api/appointments/") && "DELETE".equals(method)) {
                String id = decode(path.substring("/api/appointments/".length()));
                send(exchange, 200, appointmentJson(scheduler.cancel(bearerToken(exchange), id))); return;
            }
            if ("/api/waitlist".equals(path) && "GET".equals(method)) {
                send(exchange, 200, waitlistList(scheduler.waitlistForToken(bearerToken(exchange)))); return;
            }
            if ("/api/waitlist".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                send(exchange, 201, waitlistList(scheduler.joinWaitlist(bearerToken(exchange), required(body, "providerId"),
                        required(body, "date"), optional(body, "urgency"), optionalInteger(body, "duration", 30),
                        optional(body, "serviceType")))); return;
            }
            if ("/api/admin/emergency-override".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                send(exchange, 201, appointmentJson(scheduler.emergencyOverride(bearerToken(exchange), required(body, "providerId"),
                        required(body, "date"), parseTime(required(body, "startTime")), parseTime(required(body, "endTime"))))); return;
            }
            if ("/api/provider/breaks".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Object weekdayValues = body.get("weekdays");
                String weekdays = weekdayValues instanceof List ? join((List<?>) weekdayValues) : optional(body, "weekdays");
                send(exchange, 201, appointmentList(scheduler.addBreak(bearerToken(exchange), required(body, "providerId"),
                        required(body, "date"), parseTime(required(body, "startTime")), parseTime(required(body, "endTime")),
                        weekdays, optional(body, "endDate"), optional(body, "label")))); return;
            }
            if ("/api/prescriptions".equals(path) && "GET".equals(method)) {
                List<Object> result = new ArrayList<Object>();
                for (Prescription p : scheduler.getPrescriptions(bearerToken(exchange))) result.add(prescriptionJson(p));
                send(exchange, 200, result); return;
            }
            if ("/api/prescriptions".equals(path) && "POST".equals(method)) {
                Map<String, Object> body = body(exchange);
                Prescription p = scheduler.addPrescription(bearerToken(exchange), required(body, "appointmentId"),
                        required(body, "diagnosis"), optional(body, "medicines"), optionalInteger(body, "followUpDays", 0));
                send(exchange, 201, prescriptionJson(p)); return;
            }
            if ("/api/patients/profile".equals(path) && "GET".equals(method)) {
                String token = bearerToken(exchange);
                Map<String, String> q = query(exchange);
                send(exchange, 200, q.containsKey("appointmentId")
                        ? scheduler.getPatientProfile(token, required(q, "appointmentId")) : scheduler.getProfile(token)); return;
            }
            if ("/api/patients/profile".equals(path) && "PUT".equals(method)) {
                Map<String, Object> body = body(exchange);
                send(exchange, 200, scheduler.updateProfile(bearerToken(exchange), optional(body, "age"),
                        optional(body, "bloodGroup"), optional(body, "allergies"), optional(body, "emergencyContact"))); return;
            }
            if ("/api/notifications".equals(path) && "GET".equals(method)) {
                List<Object> result = new ArrayList<Object>();
                for (Notification n : scheduler.notifications(bearerToken(exchange))) result.add(notificationJson(n));
                send(exchange, 200, result); return;
            }
            if ("/api/notifications/read".equals(path) && "PATCH".equals(method)) {
                Map<String, Object> body = body(exchange);
                scheduler.markNotificationRead(bearerToken(exchange), required(body, "id"));
                send(exchange, 200, map("status", "read")); return;
            }
            if ("/api/admin/analytics".equals(path) && "GET".equals(method)) {
                send(exchange, 200, scheduler.analytics(bearerToken(exchange))); return;
            }
            if ("/api/admin/audit".equals(path) && "GET".equals(method)) {
                List<Object> result = new ArrayList<Object>();
                for (AuditEvent event : scheduler.auditTrail(bearerToken(exchange))) result.add(auditJson(event));
                send(exchange, 200, result); return;
            }
            if ("/api/admin/undo-last".equals(path) && "POST".equals(method)) {
                send(exchange, 200, auditJson(scheduler.undoLast(bearerToken(exchange)))); return;
            }
            if ("/api/debug/interval-tree".equals(path) && "GET".equals(method)) {
                Map<String, String> q = query(exchange);
                send(exchange, 200, treeJson(scheduler.debugTree(bearerToken(exchange), required(q, "providerId"), required(q, "date")))); return;
            }
            if ("/api/schedule".equals(path) && "GET".equals(method)) {
                Map<String, String> q = query(exchange);
                DemoSession session = scheduler.authenticate(bearerToken(exchange));
                List<Object> intervals = new ArrayList<Object>();
                for (Appointment a : scheduler.blockIntervals(session.token, required(q, "providerId"), required(q, "date"))) {
                    boolean own = session.username.equals(a.username);
                    String person = ("ADMIN".equals(session.role) || "DOCTOR".equals(session.role) || own)
                            ? a.patientName : "Occupied";
                    intervals.add(map("id", a.id, "providerId", a.providerId, "providerName", a.providerName,
                            "patientName", person, "date", a.date, "startTime", a.getStartTime(), "endTime", a.getEndTime(),
                            "intervalEndTime", Appointment.formatTime(a.getIntervalEnd()), "type", a.type, "status", a.status,
                            "locked", a.locked));
                }
                send(exchange, 200, map("providerId", required(q, "providerId"), "date", required(q, "date"), "intervals", intervals)); return;
            }
            send(exchange, 405, map("error", "Unsupported API endpoint or method."));
        } catch (IllegalArgumentException ex) {
            send(exchange, 400, map("error", ex.getMessage() == null ? "Invalid request." : ex.getMessage()));
        } catch (IllegalStateException ex) {
            send(exchange, 500, map("error", ex.getMessage() == null ? "The operation could not be completed." : ex.getMessage()));
        }
    }

    private static Object treeJson(IntervalTree.NodeView node) {
        if (node == null) return null;
        return map("low", node.low, "high", node.high, "maxEnd", node.maxEnd, "type", node.type,
                "patientName", node.patientName, "left", treeJson(node.left), "right", treeJson(node.right));
    }

    private static List<Object> appointmentList(List<Appointment> appointments) {
        List<Object> result = new ArrayList<Object>();
        for (Appointment appointment : appointments) result.add(appointmentJson(appointment));
        return result;
    }

    private static Map<String, Object> appointmentJson(Appointment a) {
        return map("id", a.id, "providerId", a.providerId, "providerName", a.providerName, "service", a.service,
                "patientName", a.patientName, "date", a.date, "startTime", a.getStartTime(), "endTime", a.getEndTime(),
                "intervalEndTime", Appointment.formatTime(a.getIntervalEnd()), "duration", a.endMinute - a.startMinute,
                "serviceType", a.serviceType, "status", a.status,
                "type", a.type, "locked", a.locked, "sanitizationBuffer", a.sanitizationBuffer);
    }

    private static Map<String, Object> sessionJson(DemoSession session) {
        return map("token", session.token, "username", session.username, "displayName", session.displayName,
                "role", session.role, "providerId", session.providerId);
    }

    private static Map<String, Object> waitlistJson(WaitlistEntry a) {
        return map("id", a.id, "providerId", a.providerId, "date", a.date, "username", a.username,
                "patientName", a.patientName, "urgency", a.urgency, "duration", a.duration, "serviceType", a.serviceType,
                "registeredAt", a.registeredAt);
    }

    private static List<Object> waitlistList(List<WaitlistEntry> entries) {
        List<Object> result = new ArrayList<Object>();
        for (WaitlistEntry entry : entries) result.add(waitlistJson(entry));
        return result;
    }

    private static Map<String, Object> prescriptionJson(Prescription p) {
        return map("id", p.id, "appointmentId", p.appointmentId, "patientName", p.patientName,
                "providerId", p.providerId, "providerName", p.providerName, "diagnosis", p.diagnosis, "medicines", p.medicines,
                "followUpDays", p.followUpDays, "createdAt", p.createdAt);
    }

    private static Map<String, Object> notificationJson(Notification n) {
        return map("id", n.id, "message", n.message, "type", n.type, "createdAt", n.createdAt, "read", n.read);
    }

    private static Map<String, Object> auditJson(AuditEvent a) {
        return map("id", a.id, "action", a.action, "actor", a.actor, "targetId", a.targetId,
                "detail", a.detail, "timestamp", a.timestamp);
    }

    private static Map<String, Object> body(HttpExchange exchange) throws IOException {
        return Json.object(Json.parse(readBody(exchange)));
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        InputStream input = exchange.getRequestBody();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[2048];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> query(HttpExchange exchange) {
        Map<String, String> result = new HashMap<String, String>();
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null) return result;
        for (String pair : raw.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) result.put(decode(parts[0]), decode(parts[1]));
        }
        return result;
    }

    private static String required(Map<String, ?> fields, String key) {
        Object value = fields.get(key);
        if (value == null || String.valueOf(value).trim().isEmpty()) throw new IllegalArgumentException("Missing field: " + key);
        return String.valueOf(value).trim();
    }

    private static String optional(Map<String, ?> fields, String key) {
        Object value = fields.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static int integer(Map<String, String> fields, String key) {
        try { return Integer.parseInt(required(fields, key)); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("Field " + key + " must be a number."); }
    }

    private static int optionalInteger(Map<String, Object> fields, String key, int fallback) {
        Object value = fields.get(key);
        if (value == null) return fallback;
        try { return Integer.parseInt(String.valueOf(value)); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("Field " + key + " must be a number."); }
    }

    private static int parseTime(String text) {
        try {
            String[] pieces = text.split(":");
            if (pieces.length != 2) throw new NumberFormatException();
            int hours = Integer.parseInt(pieces[0]); int minutes = Integer.parseInt(pieces[1]);
            if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) throw new NumberFormatException();
            return hours * 60 + minutes;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Time must use HH:mm format."); }
    }

    private static String join(List<?> values) {
        StringBuilder result = new StringBuilder();
        for (Object value : values) {
            if (result.length() > 0) result.append(',');
            result.append(value);
        }
        return result.toString();
    }

    private static String bearerToken(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) throw new IllegalArgumentException("Please log in.");
        return header.substring(7).trim();
    }

    private static String decode(String value) {
        try { return URLDecoder.decode(value, "UTF-8"); }
        catch (Exception ex) { throw new IllegalArgumentException("Invalid URL encoding."); }
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> result = new HashMap<String, Object>();
        for (int i = 0; i + 1 < pairs.length; i += 2) result.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return result;
    }

    private static void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = body instanceof String ? ((String) body).getBytes(StandardCharsets.UTF_8)
                : Json.stringify(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        if (status == 204) exchange.sendResponseHeaders(status, -1);
        else {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
