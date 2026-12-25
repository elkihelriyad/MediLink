package ma.ensasafi.medilink.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.Appointment;
import ma.ensasafi.medilink.domain.entity.TeleconsultationSession;
import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.domain.enums.TeleconsultationStatus;
import ma.ensasafi.medilink.domain.repository.AppointmentRepository;
import ma.ensasafi.medilink.domain.repository.TeleconsultationSessionRepository;
import ma.ensasafi.medilink.security.JwtService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class TeleconsultationWebSocketHandler extends TextWebSocketHandler {

    private final JwtService jwtService;
    private final AppointmentRepository appointmentRepository;
    private final TeleconsultationSessionRepository teleSessionRepository;
    private final ObjectMapper objectMapper;

    private final Map<UUID, List<WebSocketSession>> roomSessions = new ConcurrentHashMap<>();
    private final Map<UUID, List<WebSocketSession>> doctorQueueListeners = new ConcurrentHashMap<>();
    private final Map<UUID, List<WebSocketSession>> patientWaitListeners = new ConcurrentHashMap<>();

    public TeleconsultationWebSocketHandler(
            JwtService jwtService,
            AppointmentRepository appointmentRepository,
            TeleconsultationSessionRepository teleSessionRepository,
            ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.appointmentRepository = appointmentRepository;
        this.teleSessionRepository = teleSessionRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Map<String, String> params = parseQuery(session.getUri());
        String scope = params.getOrDefault("scope", "room");
        String token = params.get("token");

        // Dedicated real-time waiting queue listener for doctors (avoids stale queue)
        if ("doctor-queue".equals(scope)) {
            if (token == null || token.isBlank()) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            try {
                Claims claims = jwtService.parseClaims(token);
                if (!"ACCESS".equals(claims.get("typ", String.class))
                        || !"DOCTOR".equals(claims.get("role", String.class))) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                UUID doctorUserId = UUID.fromString(claims.getSubject());
                session.getAttributes().put("scope", "doctor-queue");
                session.getAttributes().put("doctorUserId", doctorUserId);
                doctorQueueListeners.computeIfAbsent(doctorUserId, k -> new CopyOnWriteArrayList<>()).add(session);
                sendJson(session, Map.of("type", "QUEUE_READY"));
                return;
            } catch (Exception e) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
        }

        String appointmentIdStr = params.get("appointmentId");
        if (appointmentIdStr == null) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        UUID appointmentId = UUID.fromString(appointmentIdStr);
        Appointment appt = appointmentRepository.findById(appointmentId).orElse(null);
        if (appt == null || appt.getMode() != AppointmentMode.VIDEO) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        // Enforce server-side clinic timezone window and active appointment status
        LocalDateTime nowInClinic = LocalDateTime.now(ZoneId.of(appt.getTimezoneId()));
        boolean inactive = appt.getStatus() == AppointmentStatus.CANCELLED
                || appt.getStatus() == AppointmentStatus.EXPIRED
                || appt.getStatus() == AppointmentStatus.COMPLETED;
        if (inactive || nowInClinic.isAfter(appt.getEndTime())) {
            sendJson(session, Map.of("type", "SESSION_CLOSED", "reason", "La fenêtre horaire de cette consultation est terminée."));
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        TeleconsultationSession ts = teleSessionRepository.findByAppointmentId(appointmentId).orElse(null);
        if (ts != null && ts.getStatus() == TeleconsultationStatus.ENDED) {
            sendJson(session, Map.of("type", "SESSION_CLOSED", "reason", "Cette consultation est clôturée."));
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String participantName;
        String participantRole;
        String guestToken = params.get("guestToken");

        if (token != null && !token.isBlank()) {
            try {
                Claims claims = jwtService.parseClaims(token);
                if (!"ACCESS".equals(claims.get("typ", String.class))) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                UUID userId = UUID.fromString(claims.getSubject());
                boolean isPatient = appt.getPatient().getId().equals(userId);
                boolean isDoctor = appt.getDoctor().getUser().getId().equals(userId);
                if (!isPatient && !isDoctor) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                participantName = claims.get("name", String.class);
                participantRole = isDoctor ? "DOCTOR" : "PATIENT";
                session.getAttributes().put("userId", userId.toString());
            } catch (Exception e) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
        } else if (guestToken != null && !guestToken.isBlank()) {
            String hash = CryptoService.sha256Hex(guestToken);
            if (ts == null || !ts.isGuestConsentedByPatient() || ts.isGuestTokenUsed()
                    || ts.getStatus() != TeleconsultationStatus.LIVE
                    || !hash.equals(ts.getGuestTokenHash())) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            ts.setGuestTokenUsed(true);
            teleSessionRepository.save(ts);
            participantName = ts.getGuestLabel() != null ? ts.getGuestLabel() : "Invité autorisé";
            participantRole = "GUEST";
        } else {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        session.getAttributes().put("appointmentId", appointmentId);
        session.getAttributes().put("participantName", participantName);
        session.getAttributes().put("participantRole", participantRole);

        // Waiting-room listener scope: patient stays notified of admission without transmitting media
        if ("waiting".equals(scope)) {
            session.getAttributes().put("scope", "waiting");
            patientWaitListeners.computeIfAbsent(appointmentId, k -> new CopyOnWriteArrayList<>()).add(session);
            sendJson(session, Map.of(
                    "type", "WAITING_READY",
                    "sessionStatus", ts != null ? ts.getStatus().name() : "READY"
            ));
            return;
        }

        // Strict admission gate for media signaling room
        if (!"DOCTOR".equals(participantRole)) {
            if (ts == null || ts.getStatus() != TeleconsultationStatus.LIVE) {
                sendJson(session, Map.of(
                        "type", "ADMISSION_REQUIRED",
                        "reason", "En attente de l'admission explicite du médecin."
                ));
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
        } else if (ts == null || ts.getStatus() != TeleconsultationStatus.LIVE) {
            sendJson(session, Map.of(
                    "type", "ADMISSION_REQUIRED",
                    "reason", "Démarrez la séance avant d'ouvrir la signalisation vidéo."
            ));
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        session.getAttributes().put("scope", "room");
        List<WebSocketSession> peers = roomSessions.computeIfAbsent(appointmentId, k -> new CopyOnWriteArrayList<>());
        peers.add(session);

        broadcastToRoom(appointmentId, session.getId(), Map.of(
                "type", "PEER_JOINED",
                "peerId", session.getId(),
                "participantName", participantName,
                "participantRole", participantRole,
                "peersCount", peers.size()
        ));

        sendJson(session, Map.of(
                "type", "ROOM_READY",
                "selfId", session.getId(),
                "peersCount", peers.size()
        ));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String scope = String.valueOf(session.getAttributes().get("scope"));
        if (!"room".equals(scope)) {
            return;
        }
        UUID appointmentId = (UUID) session.getAttributes().get("appointmentId");
        if (appointmentId == null) return;

        // Re-verify active session & window before relaying media signaling or chat
        Appointment appt = appointmentRepository.findById(appointmentId).orElse(null);
        TeleconsultationSession ts = teleSessionRepository.findByAppointmentId(appointmentId).orElse(null);
        if (appt == null || ts == null || ts.getStatus() != TeleconsultationStatus.LIVE
                || LocalDateTime.now(ZoneId.of(appt.getTimezoneId())).isAfter(appt.getEndTime())) {
            closeConsultationRoom(appointmentId, "La séance de téléconsultation est terminée.");
            return;
        }

        JsonNode node = objectMapper.readTree(message.getPayload());
        String type = node.path("type").asText("");
        if (type.isBlank()) return;

        Map<String, Object> relay = new LinkedHashMap<>();
        relay.put("type", type);
        relay.put("senderSessionId", session.getId());
        relay.put("senderName", session.getAttributes().get("participantName"));
        relay.put("senderRole", session.getAttributes().get("participantRole"));
        if (node.has("sdp")) relay.put("sdp", node.get("sdp"));
        if (node.has("candidate")) relay.put("candidate", node.get("candidate"));
        if (node.has("payload")) relay.put("payload", node.get("payload"));
        if (node.has("audioOnly")) relay.put("audioOnly", node.get("audioOnly").asBoolean());

        broadcastToRoom(appointmentId, session.getId(), relay);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String scope = String.valueOf(session.getAttributes().get("scope"));
        if ("doctor-queue".equals(scope)) {
            UUID doctorUserId = (UUID) session.getAttributes().get("doctorUserId");
            if (doctorUserId != null) {
                List<WebSocketSession> list = doctorQueueListeners.get(doctorUserId);
                if (list != null) {
                    list.remove(session);
                    if (list.isEmpty()) doctorQueueListeners.remove(doctorUserId);
                }
            }
            return;
        }

        UUID appointmentId = (UUID) session.getAttributes().get("appointmentId");
        if (appointmentId == null) return;

        if ("waiting".equals(scope)) {
            List<WebSocketSession> listeners = patientWaitListeners.get(appointmentId);
            if (listeners != null) {
                listeners.remove(session);
                if (listeners.isEmpty()) patientWaitListeners.remove(appointmentId);
            }
            return;
        }

        List<WebSocketSession> peers = roomSessions.get(appointmentId);
        if (peers != null) {
            peers.remove(session);
            broadcastToRoom(appointmentId, session.getId(), Map.of(
                    "type", "PEER_LEFT",
                    "peerId", session.getId(),
                    "participantName", String.valueOf(session.getAttributes().get("participantName")),
                    "peersCount", peers.size()
            ));
            if (peers.isEmpty()) {
                roomSessions.remove(appointmentId);
            }
        }
    }

    public void notifyDoctorQueueUpdated(UUID doctorUserId, String eventType, UUID appointmentId) {
        List<WebSocketSession> listeners = doctorQueueListeners.get(doctorUserId);
        if (listeners == null) return;
        Map<String, Object> msg = Map.of(
                "type", eventType,
                "appointmentId", appointmentId.toString()
        );
        for (WebSocketSession s : listeners) {
            sendJson(s, msg);
        }
    }

    public void notifyPatientAdmitted(UUID appointmentId) {
        List<WebSocketSession> listeners = patientWaitListeners.get(appointmentId);
        if (listeners == null) return;
        Map<String, Object> msg = Map.of(
                "type", "PATIENT_ADMITTED",
                "appointmentId", appointmentId.toString()
        );
        for (WebSocketSession s : listeners) {
            sendJson(s, msg);
        }
    }

    public void closeConsultationRoom(UUID appointmentId, String reason) {
        Map<String, Object> endMsg = Map.of(
                "type", "SESSION_CLOSED",
                "appointmentId", appointmentId.toString(),
                "reason", reason
        );
        List<WebSocketSession> peers = roomSessions.remove(appointmentId);
        if (peers != null) {
            for (WebSocketSession peer : peers) {
                sendJson(peer, endMsg);
                try {
                    if (peer.isOpen()) peer.close(CloseStatus.NORMAL);
                } catch (Exception ignored) {
                }
            }
        }
        List<WebSocketSession> waiters = patientWaitListeners.remove(appointmentId);
        if (waiters != null) {
            for (WebSocketSession w : waiters) {
                sendJson(w, endMsg);
                try {
                    if (w.isOpen()) w.close(CloseStatus.NORMAL);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void broadcastToRoom(UUID appointmentId, String excludeSessionId, Map<String, Object> payload) {
        List<WebSocketSession> peers = roomSessions.get(appointmentId);
        if (peers == null) return;
        for (WebSocketSession peer : peers) {
            if (peer.isOpen() && !peer.getId().equals(excludeSessionId)) {
                sendJson(peer, payload);
            }
        }
    }

    private void sendJson(WebSocketSession session, Map<String, Object> payload) {
        try {
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private Map<String, String> parseQuery(URI uri) {
        if (uri == null || uri.getRawQuery() == null) return Map.of();
        Map<String, String> map = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }
}
