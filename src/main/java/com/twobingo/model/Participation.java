package com.twobingo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Entity
@Table(name = "participation")
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grid_id")
    private Grid grid;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = true)
    private User useraccount;

    @Column(length = 100)
    private String pseudo;

    /**
     * The pseudo in lower case, without spaces at the start and the end. The database has a unique constraint on
     * (grid_id, pseudo_key): two players cannot use the same pseudo in a grid, even at the same moment (TBBUG-013).
     * It is set from {@link #pseudo} before each insert and update.
     */
    @Column(name = "pseudo_key", length = 130)
    private String pseudoKey;

    @Column(length = 50)
    private String color;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private ParticipationStatus status = ParticipationStatus.PENDING;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /**
     * Secret of the browser of an anonymous player (TB-10). It is only known when it is created, never saved (TB-24).
     */
    @Transient
    private String guestToken;

    /**
     * Hash of the guest token. Null for registered users, and after the participation is linked to an account.
     */
    @Column(name = "guest_token_hash", length = 64)
    private String guestTokenHash;

    public Participation() {
    }

    public Participation(Grid grid, User user, String pseudo, ParticipationStatus status) {
        this.grid = grid;
        this.useraccount = user;
        this.pseudo = pseudo;
        this.status = status;
    }

    public Participation(Grid grid, String pseudo, ParticipationStatus status) {
        this.grid = grid;
        this.pseudo = pseudo;
        this.status = status;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Grid getGrid() {
        return grid;
    }

    public void setGrid(Grid grid) {
        this.grid = grid;
    }

    public User getUser() {
        return useraccount;
    }

    public void setUser(User user) {
        this.useraccount = user;
    }

    public String getPseudo() {
        return pseudo;
    }

    public void setPseudo(String pseudo) {
        this.pseudo = pseudo;
    }

    public String getPseudoKey() {
        return pseudoKey;
    }

    /** The value saved in the pseudo_key column for this pseudo; null for a null pseudo. */
    public static String toPseudoKey(String pseudo) {
        return pseudo == null ? null : pseudo.trim().toLowerCase(Locale.ROOT);
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public ParticipationStatus getStatus() {
        return status;
    }

    public void setStatus(ParticipationStatus status) {
        this.status = status;
    }

    public String getGuestToken() {
        return guestToken;
    }

    /** Set a new token and its hash; null removes both. */
    public void setGuestToken(String guestToken) {
        this.guestToken = guestToken;
        this.guestTokenHash = TokenHasher.hash(guestToken);
    }

    public String getGuestTokenHash() {
        return guestTokenHash;
    }

    /** For a guest who already has a token: only its hash is known. */
    public void setGuestTokenHash(String guestTokenHash) {
        this.guestTokenHash = guestTokenHash;
    }

    public boolean isAnonymous() {
        return useraccount == null;
    }

    public boolean isApproved() {
        return status == ParticipationStatus.APPROVED;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) {
            status = ParticipationStatus.PENDING;
        }
        pseudoKey = toPseudoKey(pseudo);
    }

    @PreUpdate
    protected void onUpdate() {
        pseudoKey = toPseudoKey(pseudo);
    }

    public Map<String, Object> toResponseMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("pseudo", pseudo);
        map.put("color", color);
        map.put("status", status != null ? status.name() : null);
        map.put("anonymous", isAnonymous());
        return map;
    }

}
