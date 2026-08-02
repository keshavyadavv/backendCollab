package com.codesync.notification.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long notificationId;

    private Integer actorId;
    private Integer recipientId;
    private String relatedId;
    private String relatedType;
    private String title;
    private String type;

    @Column(length = 1000, nullable = false)
    private String message;

    private String deepLinkUrl;
    private Boolean isRead;
    private Boolean broadcast;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
