package com.twobingo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "useraccount")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Unique in the database: constraint uk_useraccount_username (TBBUG-026). */
    @Column(nullable = false, length = 255)
    private String username;

    @Column(length = 1000)
    private String avatarImagePath;

    // hashed password
    @Column(nullable = false, length = 255)
    private String password;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /** The token sent to the client. It is only known when it is created (login, register), never saved (TB-24). */
    @Transient
    private String connectionToken;

    @Column(name = "connection_token_hash")
    private String connectionTokenHash;

    /**
     * Date of the last use of the connection token: it expires after 30 days without use (TB-24).
     * It is kept after a logout, to know the last activity of the account (TB-16).
     */
    @Column(name = "connection_token_used_at")
    private LocalDateTime connectionTokenUsedAt;

    // date of the last successful login (TB-15), null if the user never logged in
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    /** The admin account of TWOBINGO_ADMIN_USERNAME (TB-16). Only AdminAccountService sets it. */
    @Column(name = "is_admin", nullable = false)
    private boolean admin;

    @OneToMany(mappedBy = "useraccount", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Participation> participations;

    public User() {
    }

    public User(String username, String avatarImagePath, String password) {
        this.username = username;
        this.avatarImagePath = avatarImagePath;
        this.password = password;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getAvatarImagePath() {
        return avatarImagePath;
    }

    public void setAvatarImagePath(String avatarImagePath) {
        this.avatarImagePath = avatarImagePath;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<Participation> getParticipations() {
        return participations;
    }

    public void setParticipations(List<Participation> participations) {
        this.participations = participations;
    }

    public String getConnectionToken() {
        return connectionToken;
    }

    /** Set a new token and its hash; null closes the session. Both are an activity of the user (TB-16). */
    public void setConnectionToken(String connectionToken) {
        this.connectionToken = connectionToken;
        this.connectionTokenHash = TokenHasher.hash(connectionToken);
        this.connectionTokenUsedAt = LocalDateTime.now();
    }

    public String getConnectionTokenHash() {
        return connectionTokenHash;
    }

    public LocalDateTime getConnectionTokenUsedAt() {
        return connectionTokenUsedAt;
    }

    public void setConnectionTokenUsedAt(LocalDateTime connectionTokenUsedAt) {
        this.connectionTokenUsedAt = connectionTokenUsedAt;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public boolean isAdmin() {
        return admin;
    }

    public void setAdmin(boolean admin) {
        this.admin = admin;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

}
