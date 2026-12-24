package com.lms.exam.config;

import com.lms.exam.service.proctoring.livemonitoring.ProctoringSignalingHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class ProctoringWebSocketConfig implements WebSocketConfigurer {
    private final ProctoringSignalingHandler signalingHandler;
    private final String allowedOrigin;

    public ProctoringWebSocketConfig(
            ProctoringSignalingHandler signalingHandler,
            @Value("${app.cors.allowed-origin:http://localhost:5173}") String allowedOrigin) {
        this.signalingHandler = signalingHandler;
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(signalingHandler, "/ws/proctoring/signaling")
                .setAllowedOriginPatterns(allowedOrigin, "http://localhost:*");
    }
}
