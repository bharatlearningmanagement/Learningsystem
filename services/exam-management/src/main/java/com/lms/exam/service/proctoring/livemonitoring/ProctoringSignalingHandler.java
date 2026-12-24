package com.lms.exam.service.proctoring.livemonitoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight room-based WebRTC signaling relay for live proctoring streams.
 * Clients connect to {@code /ws/proctoring/signaling?attemptId=<uuid>} and
 * exchange SDP offers/answers, ICE candidates, and screen-share status messages
 * with peers in the same examination attempt room.
 */
@Component
public class ProctoringSignalingHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(ProctoringSignalingHandler.class);
    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String roomId = extractAttemptId(session.getUri());
        if (roomId == null || roomId.isBlank()) {
            session.close(CloseStatus.BAD_DATA.withReason("attemptId query parameter is required"));
            return;
        }
        session.getAttributes().put("roomId", roomId);
        rooms.computeIfAbsent(roomId, k -> ConcurrentHashMap.newKeySet()).add(session);
        log.debug("WebRTC signaling peer joined room={} session={}", roomId, session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String roomId = (String) session.getAttributes().get("roomId");
        if (roomId == null) {
            return;
        }
        Set<WebSocketSession> peers = rooms.get(roomId);
        if (peers == null) {
            return;
        }
        for (WebSocketSession peer : peers) {
            if (!peer.getId().equals(session.getId()) && peer.isOpen()) {
                try {
                    peer.sendMessage(message);
                } catch (IOException ex) {
                    log.debug("Failed to relay signaling message to peer {}: {}", peer.getId(), ex.getMessage());
                }
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String roomId = (String) session.getAttributes().get("roomId");
        if (roomId == null) {
            return;
        }
        Set<WebSocketSession> peers = rooms.get(roomId);
        if (peers != null) {
            peers.remove(session);
            if (peers.isEmpty()) {
                rooms.remove(roomId);
            }
        }
        log.debug("WebRTC signaling peer left room={} session={}", roomId, session.getId());
    }

    public int activePeerCount(String attemptId) {
        Set<WebSocketSession> peers = rooms.get(attemptId);
        return peers == null ? 0 : peers.size();
    }

    private String extractAttemptId(URI uri) {
        if (uri == null || uri.getQuery() == null) {
            return null;
        }
        for (String part : uri.getQuery().split("&")) {
            if (part.startsWith("attemptId=")) {
                return part.substring("attemptId=".length()).trim();
            }
        }
        return null;
    }
}
