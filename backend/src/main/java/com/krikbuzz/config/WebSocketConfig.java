package com.krikbuzz.config;

import com.krikbuzz.websocket.BallWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final BallWebSocketHandler ballWebSocketHandler;
    private final String allowedOrigin;

    public WebSocketConfig(
            BallWebSocketHandler ballWebSocketHandler,
            @Value("${app.cors.allowed-origin:http://localhost:5173}") String allowedOrigin
    ) {
        this.ballWebSocketHandler = ballWebSocketHandler;
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(ballWebSocketHandler, "/ws")
                .setAllowedOrigins(allowedOrigin);
    }
}