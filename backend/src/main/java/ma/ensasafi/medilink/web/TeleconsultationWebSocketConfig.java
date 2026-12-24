package ma.ensasafi.medilink.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.util.Arrays;

@Configuration
@EnableWebSocket
public class TeleconsultationWebSocketConfig implements WebSocketConfigurer {

    private final TeleconsultationWebSocketHandler handler;
    private final String[] allowedOrigins;

    public TeleconsultationWebSocketConfig(
            TeleconsultationWebSocketHandler handler,
            @Value("${medilink.security.allowed-origins}") String originsCsv) {
        this.handler = handler;
        this.allowedOrigins = Arrays.stream(originsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/teleconsultation")
                .setAllowedOrigins(allowedOrigins);
    }
}
