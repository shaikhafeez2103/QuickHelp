package com.quickhelp.controller;

import com.quickhelp.entity.Notification;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listNotifications(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        List<Notification> notifications = notificationService.getUserNotifications(currentUser.getId());
        long unreadCount = notificationService.getUnreadCount(currentUser.getId());
        Map<String, Object> body = new HashMap<>();
        body.put("notifications", notifications);
        body.put("unreadCount", unreadCount);
        return ResponseEntity.ok(body);
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<Notification> markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(notificationService.markAsRead(id, currentUser.getId()));
    }

    @PutMapping("/read-all")
    public ResponseEntity<Map<String, Object>> markAllAsRead(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        notificationService.markAllAsRead(currentUser.getId());
        return ResponseEntity.ok(Map.of("success", true, "message", "All notifications marked as read."));
    }
}
