package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "contact_inquiry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContactInquiry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser owner;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private ContactCategory category;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private ContactStatus status = ContactStatus.RECEIVED;
    @Column(nullable = false, length = 320)
    private String replyEmail;
    @Column(nullable = false, length = 120)
    private String subject;
    @Column(nullable = false, length = 5000)
    private String message;
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public ContactInquiry(AppUser owner, ContactCategory category, String replyEmail, String subject, String message) {
        this.owner = owner;
        this.category = category;
        this.replyEmail = replyEmail;
        this.subject = subject;
        this.message = message;
        this.status = ContactStatus.RECEIVED;
        this.createdAt = LocalDateTime.now();
    }

    public void changeStatus(ContactStatus status) { this.status = status; }
}
