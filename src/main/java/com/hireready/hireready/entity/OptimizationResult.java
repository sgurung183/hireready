package com.hireready.hireready.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "optimization_results")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptimizationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String jobDescriptionText;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String optimizedText;

    private double matchScore;

    // facts in optimizedText that we could not find in the original resume; the user must confirm them
    @Convert(converter = LinesConverter.class)
    @Column(columnDefinition = "TEXT", nullable = false)
    @Builder.Default
    private List<String> unverifiedClaims = List.of();

    // things the job asks for that the resume does not show
    @Convert(converter = LinesConverter.class)
    @Column(columnDefinition = "TEXT", nullable = false)
    @Builder.Default
    private List<String> missingRequirements = List.of();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id", nullable = false)
    private Resume resume;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
