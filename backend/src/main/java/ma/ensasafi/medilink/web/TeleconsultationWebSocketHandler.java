package ma.ensasafi.medilink.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import ma.ensasafi.medilink.common.CryptoService;
import ma.ensasafi.medilink.domain.entity.Appointment;
import ma.ensasafi.medilink.domain.entity.TeleconsultationSession;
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
        String appointmentIdStr = params.get("appointmentId");
        if (appointmentIdStr == null) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        UUID appointmentId = UUID.fromString(appointmentIdStr);
        Appointment appt = appointmentRepository.findById(appointmentId).orElse(null);
        if (appt == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String participantName;
        String participantRole;

        String token = params.get("token");
        String guestToken = params.get("guestToken");

        if (token != null && !token.isBlank()) {
            try {
                Claims claims = jwtService.parseClaims(token);
                UUID userId = UUID.fromString(claims.getSubject());
                boolean allowed = appt.getPatient().getId().equals(userId)
                        || appt.getDoctor().getUser().getId().equals(userId);
                if (!allowed) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                participantName = claims.get("name", String.class);
                participantRole = claims.get("role", String.class);
                session.getAttributes().put("userId", userId.toString());
            } catch (Exception e) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
        } else if (guestToken != null && !guestToken.isBlank()) {
            TeleconsultationSession ts = teleSessionRepository.findByAppointmentId(appointmentId).orElse(null);
            String hash = CryptoService.sha256Hex(guestToken);
            if (ts == null || !ts.isGuestConsentedByPatient() || ts.isGuestTokenUsed()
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

        List<WebSocketSession> peers = roomSessions.computeIfAbsent(appointmentId, k -> new CopyOnWriteArrayList<>());
        peers.add(session);

        // Inform existing peers so WebRTC negotiation triggers immediately
        broadcastToRoom(appointmentId, session.getId(), Map.of(
                "type", "PEER_JOINED",
                "peerId", session.getId(),
                "participantName", participantName,
                "participantRole", participantRole,
                "peersCount", peers.size()
        ));

        // Inform the newly joined peer about room state
        sendJson(session, Map.of(
                "type", "ROOM_READY",
                "selfId", session.getId(),
                "peersCount", peers.size()
        ));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        UUID appointmentId = (UUID) session.getAttributes().get("appointmentId");
        if (appointmentId == null) return;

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

        // Relay signaling or room control event to all other peers in the consultation room
        broadcastToRoom(appointmentId, session.getId(), relay);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        UUID appointmentId = (UUID) session.getAttributes().get("appointmentId");
        if (appointmentId == null) return;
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
