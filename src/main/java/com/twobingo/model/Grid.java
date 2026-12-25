package com.twobingo.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "grid")
public class Grid {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private Integer size;

    @Column(length = 100)
    private String theme;

    @Column(length = 50)
    private String color;

    @Column(name = "is_archived")
    private Boolean isArchived = false;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /**
     * Last checked cell, new player or archiving (TB-16). Not updatable here: only
     * GridRepository.updateLastActivityAt changes it, so saving an older copy of the grid cannot restore an old date.
     */
    @Column(name = "last_activity_at", updatable = false)
    private LocalDateTime lastActivityAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "join_mode", length = 20)
    private JoinMode joinMode = JoinMode.OPEN;

    // no default value here: null in an update means "not sent" (see GridService.updateGrid)
    @Enumerated(EnumType.STRING)
    @Column(name = "cell_order", nullable = false, length = 20)
    private CellOrder cellOrder;

    @Column(name = "share_url", length = 36, unique = true, updatable = false)
    private String shareURL;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = true)
    private User creator;

    @OneToMany(mappedBy = "grid", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Cell> cells;

    @OneToMany(mappedBy = "grid", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Participation> participations;

    public Grid() {
    }

    public Grid(String name, String description, Integer size, String color, String theme) {
        this.name = name;
        this.description = description;
        this.size = size;
        this.theme = theme;
        this.color = color;
    }

    public Grid(String name, String description, Integer size, String theme, String color, List<Cell> cells) {
        this.name = name;
        this.description = description;
        this.size = size;
        this.theme = theme;
        this.color = color;
        this.cells = cells;
    }

    public Grid(String name, String description, Integer size, String color, String theme, User creator) {
        this.name = name;
        this.description = description;
        this.size = size;
        this.theme = theme;
        this.color = color;
        this.creator = creator;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSize() {
        return size;
    }

    public void setSize(Integer size) {
        this.size = size;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public Boolean getIsArchived() {
        return isArchived;
    }

    public void setIsArchived(Boolean isArchived) {
        this.isArchived = isArchived;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getLastActivityAt() {
        return lastActivityAt;
    }

    public void setLastActivityAt(LocalDateTime lastActivityAt) {
        this.lastActivityAt = lastActivityAt;
    }

    public JoinMode getJoinMode() {
        return joinMode;
    }

    public void setJoinMode(JoinMode joinMode) {
        this.joinMode = joinMode;
    }

    public CellOrder getCellOrder() {
        return cellOrder;
    }

    public void setCellOrder(CellOrder cellOrder) {
        this.cellOrder = cellOrder;
    }

    public String getShareURL() {
        return shareURL;
    }

    public void setShareURL(String shareURL) {
        this.shareURL = shareURL;
    }

    public boolean isCreatedBy(User user) {
        return user != null && creator != null && creator.getId() != null
                && creator.getId().equals(user.getId());
    }

    public User getCreator() {
        return creator;
    }

    public void setCreator(User creator) {
        this.creator = creator;
    }

    public List<Cell> getCells() {
        return cells;
    }

    public void setCells(List<Cell> cells) {
        this.cells = cells;
    }

    public List<Participation> getParticipations() {
        return participations;
    }

    public void setParticipations(List<Participation> participations) {
        this.participations = participations;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        lastActivityAt = createdAt;
        if (shareURL == null) {
            shareURL = UUID.randomUUID().toString();
        }
        if (joinMode == null) {
            joinMode = JoinMode.OPEN;
        }
        if (cellOrder == null) {
            cellOrder = CellOrder.FIXED;
        }
    }

    // overwrite toString for better logging
    @Override
    public String toString() {
        return "Grid{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", description=" + description +
                ", createdAt=" + createdAt +
                ", size=" + size +
                ", theme=" + theme +
                ", color=" + color +
                ", creator=" + (creator != null ? creator.getUsername() : "Creator not found") +
                '}';
    }

    public Map<String, Object> toResponseMap() {

        List<Map<String, Object>> cellsMap = List.of();
        if (cells != null) {
            cellsMap = cells.stream().map(Cell::toResponseMap).toList();
        }
        // LinkedHashMap: more than 10 entries and some values (e.g. description) may be null
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("description", description);
        map.put("size", size);
        map.put("theme", theme);
        map.put("color", color);
        map.put("isArchived", Boolean.TRUE.equals(isArchived));
        map.put("joinMode", joinMode != null ? joinMode.name() : JoinMode.OPEN.name());
        map.put("cellOrder", cellOrder != null ? cellOrder.name() : CellOrder.FIXED.name());
        map.put("shareURL", shareURL);
        map.put("creatorUsername", creator != null ? creator.getUsername() : "Creator not found");
        map.put("cells", cellsMap);
        return map;

    }
}
