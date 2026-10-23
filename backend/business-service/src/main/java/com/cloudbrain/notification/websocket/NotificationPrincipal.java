package com.cloudbrain.notification.websocket;

import java.security.Principal;

public final class NotificationPrincipal implements Principal {

    private final String name;
    private final String receiverType;
    private final Long receiverId;
    private final String role;
    private final String roleId;
    private final String username;

    public NotificationPrincipal(String receiverType, Long receiverId, String role, String roleId, String username) {
        this.receiverType = receiverType;
        this.receiverId = receiverId;
        this.role = role;
        this.roleId = roleId;
        this.username = username;
        this.name = receiverType + ":" + receiverId;
    }

    @Override
    public String getName() {
        return name;
    }

    public String receiverType() {
        return receiverType;
    }

    public Long receiverId() {
        return receiverId;
    }

    public String role() {
        return role;
    }

    public String roleId() {
        return roleId;
    }

    public String username() {
        return username;
    }
}
