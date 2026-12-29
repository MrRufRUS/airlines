package ru.tsyplakov.airlines.controller;

import java.time.Instant;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.tsyplakov.airlines.dto.PageResponse;
import ru.tsyplakov.airlines.repository.NotificationRepository;

@RestController
@RequestMapping("/api/v1/me/notifications")
public class MeNotificationController {
    private final NotificationRepository notifications;

    public MeNotificationController(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public record NotificationResponse(Long id, UUID eventId, String text, Instant createdAt) {}

    @GetMapping
    public PageResponse<NotificationResponse> getAll(
            @AuthenticationPrincipal Jwt jwt,
            @ParameterObject
                    @PageableDefault(
                            size = 20,
                            sort = {"createdAt", "id"},
                            direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return PageResponse.from(
                notifications
                        .findAllByRecipient(jwt.getSubject(), pageable)
                        .map(
                                n ->
                                        new NotificationResponse(
                                                n.getId(),
                                                n.getEventId(),
                                                n.getText(),
                                                n.getCreatedAt())));
    }
}
