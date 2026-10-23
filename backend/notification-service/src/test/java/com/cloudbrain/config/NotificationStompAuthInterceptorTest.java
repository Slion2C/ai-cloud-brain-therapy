package com.cloudbrain.config;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.notification.websocket.NotificationPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.ImmutableMessageChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.messaging.StompSubProtocolHandler;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NotificationStompAuthInterceptorTest {

    private JwtTokenService tokens;
    private StompSubProtocolHandler handler;
    private ExecutorSubscribableChannel channel;
    private WebSocketSession session;
    private final List<Message<?>> accepted = new ArrayList<>();
    private final List<TextMessage> responses = new ArrayList<>();
    private final List<Throwable> failures = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        AuthProperties properties = new AuthProperties();
        properties.setJwtSecret("notification-test-signing-secret-at-least-32-bytes");
        tokens = new JwtTokenService(properties);
        handler = new StompSubProtocolHandler();
        handler.setErrorHandler(new StompSubProtocolErrorHandler() {
            @Override
            public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> message, Throwable exception) {
                failures.add(exception);
                return super.handleClientMessageProcessingError(message, exception);
            }
        });
        channel = new ExecutorSubscribableChannel();
        channel.addInterceptor(new NotificationStompAuthInterceptor(tokens));
        // Spring's broker configuration adds this last, after application interceptors.
        channel.addInterceptor(new ImmutableMessageChannelInterceptor());
        channel.subscribe(accepted::add);
        session = newSession("test-session");
    }

    @ParameterizedTest
    @CsvSource({"PATIENT,PATIENT", "DOCTOR_USER,DOCTOR", "ADMIN_USER,ADMIN"})
    void connectIdentitySurvivesSubscribeAndSendThroughSpringProtocolHandler(String role, String receiverType) {
        String token = switch (role) {
            case "PATIENT" -> tokens.createPatientToken(42L, "synthetic-user");
            case "DOCTOR_USER" -> tokens.createDoctorToken(42L, "synthetic-user", "doctor");
            default -> tokens.createAdminToken(42L, "synthetic-user", "admin");
        };
        send("CONNECT\naccept-version:1.2\nAuthorization:Bearer " + token + "\n\n\0");
        send("SUBSCRIBE\nid:notifications\ndestination:/user/queue/notifications\n\n\0");
        send("SEND\ndestination:/app/notifications/ping\n\n{}\0");

        assertThat(failures).isEmpty();
        assertThat(responses).isEmpty();
        assertThat(accepted).hasSize(3);
        assertThat(accepted).extracting(message -> accessor(message).getCommand())
                .containsExactly(StompCommand.CONNECT, StompCommand.SUBSCRIBE, StompCommand.SEND);
        NotificationPrincipal principal = (NotificationPrincipal) accessor(accepted.get(0)).getUser();
        assertThat(principal).isNotNull();
        assertThat(principal.getName()).isEqualTo(receiverType + ":42");
        assertThat(principal.role()).isEqualTo(role);
        assertThat(session.getAttributes()).containsEntry("receiverType", receiverType).containsEntry("receiverId", 42L);
        // These frames have no Authorization header. Spring must retain the CONNECT principal
        // through its original accessor's userChangeCallback, not a wrapped copy.
        assertThat(accessor(accepted.get(1)).getUser()).isSameAs(principal);
        assertThat(accessor(accepted.get(2)).getUser()).isSameAs(principal);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Authorization:Bearer \n", "Authorization:Basic invalid\n", "Authorization:Bearer invalid\n"})
    void connectRejectsMissingOrInvalidCredentials(String authorization) {
        send("CONNECT\naccept-version:1.2\n" + authorization + "\n\0");

        assertThat(accepted).isEmpty();
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getPayload()).startsWith("ERROR\n");
        assertThat(session.getAttributes()).doesNotContainKeys("receiverType", "receiverId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUBSCRIBE\nid:notifications\ndestination:/user/queue/notifications", "SEND\ndestination:/app/notifications/ping"})
    void rejectsFramesBeforeAuthentication(String command) {
        send(command + "\n\n\0");

        assertThat(accepted).isEmpty();
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getPayload()).startsWith("ERROR\n");
    }

    @Test
    void authenticatedSessionDoesNotAuthenticateAnotherConnection() throws Exception {
        send("CONNECT\naccept-version:1.2\nAuthorization:Bearer "
                + tokens.createPatientToken(42L, "synthetic-user") + "\n\n\0");
        WebSocketSession otherSession = newSession("other-session");
        handler.handleMessageFromClient(otherSession,
                new TextMessage("SUBSCRIBE\nid:notifications\ndestination:/user/queue/notifications\n\n\0"), channel);

        assertThat(accepted).hasSize(1);
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getPayload()).startsWith("ERROR\n");
        assertThat(otherSession.getAttributes()).doesNotContainKeys("receiverType", "receiverId");
    }

    private WebSocketSession newSession(String id) throws Exception {
        WebSocketSession result = mock(WebSocketSession.class);
        when(result.getId()).thenReturn(id);
        when(result.getAttributes()).thenReturn(new HashMap<>());
        when(result.getTextMessageSizeLimit()).thenReturn(64 * 1024);
        doAnswer(invocation -> {
            responses.add(invocation.getArgument(0));
            return null;
        }).when(result).sendMessage(any());
        handler.afterSessionStarted(result, channel);
        return result;
    }

    private void send(String frame) {
        handler.handleMessageFromClient(session, new TextMessage(frame), channel);
    }

    private StompHeaderAccessor accessor(Message<?> message) {
        return MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    }
}
