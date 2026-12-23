package com.krikbuzz.config;

import com.krikbuzz.websocket.BallWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final BallWebSocketHandler ballWebSocketHandler;

    public WebSocketConfig(BallWebSocketHandler ballWebSocketHandler) {
        this.ballWebSocketHandler = ballWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(ballWebSocketHandler, "/ws")
                .setAllowedOrigins("*");
    }
}