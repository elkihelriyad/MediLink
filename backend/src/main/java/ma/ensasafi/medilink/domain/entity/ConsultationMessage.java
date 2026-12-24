package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.common.EncryptedStringConverter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "consultation_messages")
public class ConsultationMessage {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private TeleconsultationSession session;

    @Column(name = "sender_user_id")
    private UUID senderUserId;

    @Column(name = "sender_label", nullable = false, length = 120)
    private String senderLabel;

    @Column(name = "sender_role", nullable = false, length = 40)
    private String senderRole;

    @Column(name = "message_type", nullable = false, length = 20)
    private String messageType = "TEXT";

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "content_enc", nullable = false)
    private String content;

    @Column(name = "attached_document_id")
    private UUID attachedDocumentId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public TeleconsultationSession getSession() { return session; }
    public void setSession(TeleconsultationSession session) { this.session = session; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSenderLabel() { return senderLabel; }
    public void setSenderLabel(String senderLabel) { this.senderLabel = senderLabel; }
    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }
    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public UUID getAttachedDocumentId() { return attachedDocumentId; }
    public void setAttachedDocumentId(UUID attachedDocumentId) { this.attachedDocumentId = attachedDocumentId; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
}
