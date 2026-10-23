package com.cloudbrain.config;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.notification.websocket.NotificationPrincipal;
import io.jsonwebtoken.Claims;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class NotificationStompAuthInterceptor implements ChannelInterceptor {

    private final JwtTokenService jwtTokenService;

    public NotificationStompAuthInterceptor(JwtTokenService jwtTokenService) {
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // Use Spring's original accessor so setUser also updates the WebSocket session
        // through its user-change callback for subsequent SUBSCRIBE and SEND frames.
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            throw new AccessDeniedException("WebSocket 消息格式无效");
        }
        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticate(accessor);
        }
        if ((StompCommand.SEND.equals(command) || StompCommand.SUBSCRIBE.equals(command)) && accessor.getUser() == null) {
            throw new AccessDeniedException("WebSocket 未认证");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        String token = extractBearerToken(authorization);
        if (token == null) {
            throw new AccessDeniedException("WebSocket Token 缺失");
        }
        Claims claims = jwtTokenService.parseAnyToken(token);
        String role = String.valueOf(claims.get("role"));
        String receiverType = switch (role) {
            case "PATIENT" -> "PATIENT";
            case "DOCTOR_USER" -> "DOCTOR";
            case "ADMIN_USER" -> "ADMIN";
            default -> throw new AccessDeniedException("不支持的通知角色");
        };
        Long receiverId = Long.valueOf(claims.getSubject());
        NotificationPrincipal principal = new NotificationPrincipal(
                receiverType,
                receiverId,
                role,
                claims.get("roleId", String.class),
                claims.get("username", String.class)
        );
        accessor.setUser(principal);
        accessor.getSessionAttributes().put("receiverType", receiverType);
        accessor.getSessionAttributes().put("receiverId", receiverId);
    }

    private String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String token = authorization.substring(7).trim();
        return token.isEmpty() ? null : token;
    }
}
