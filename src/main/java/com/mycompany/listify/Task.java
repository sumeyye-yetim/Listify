package com.mycompany.listify;

import com.mycompany.listify.Enums.Priority;
import com.mycompany.listify.Enums.Status;
import java.time.LocalDateTime;

/** Bir görev; alanlar tasks tablosundaki sütunlarla birebir eşleşir. */
public final class Task {

    private Long id;
    private String title;
    private String description;
    private Priority priority = Priority.LOW;
    private Status status = Status.TODO;
    private LocalDateTime dueDate;
    private Integer estimatedMinutes;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    /**
     * Durumu değiştirir ve completedAt'i günceller: göreve ilk kez DONE
     * verildiğinde şimdiki zaman yazılır, DONE'dan çıkınca temizlenir.
     * Zaten DONE olan bir görevin tamamlanma zamanı değişmez.
     */
    public void applyStatus(Status newStatus) {
        if (newStatus == Status.DONE) {
            if (this.status != Status.DONE) {
                this.completedAt = LocalDateTime.now();
            }
        } else {
            this.completedAt = null;
        }
        this.status = newStatus;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public Integer getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public void setEstimatedMinutes(Integer estimatedMinutes) {
        this.estimatedMinutes = estimatedMinutes;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
