package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/** A job application, shown as a card in one of the board's columns. */
@Entity(name = "jobs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobEntity {

    @Id
    private final UUID id = UUID.randomUUID();

    /** The employer, e.g. "Spotify". */
    @Column(nullable = false, length = 100)
    private String company;

    /** The role applied for, e.g. "Backend Engineer Intern". */
    @Column(nullable = false, length = 100)
    private String position;

    /** When the user applied. */
    private LocalDate appliedDate;

    @Column(length = 2000)
    private String description;

    /** Who the user was in touch with, and their position at the company. */
    @Column(length = 100)
    private String contactName;

    @Column(length = 100)
    private String contactRole;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ContactType contactType;

    /** Where the job is, e.g. "Stockholm". */
    @Column(length = 100)
    private String location;

    /** On site, remote or hybrid; null if not given. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private WorkMode workMode;

    /** When the user wants to follow up on the application (a reminder email is sent that day on Premium). */
    private LocalDate followUpDate;

    /** When the application closes (a reminder email is sent shortly before on Premium). */
    private LocalDate deadline;

    /**
     * The follow-up date and deadline a reminder was last emailed for. A reminder
     * goes out once per date: changing the date makes a new one due.
     */
    private LocalDate followUpRemindedFor;

    private LocalDate deadlineRemindedFor;

    /**
     * The furthest stage (SAVED, APPLIED, INTERVIEW or OFFER) of the columns the
     * job has been moved out of, so moving it on to a "Rejected" column doesn't
     * hide that it got an interview. Null until it first moves. The column it is
     * in now always counts too; see {@link #reachedStage()}.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Stage furthestStage;

    /** Where the job was found: usually a URL, but free text such as "Career fair" is allowed. */
    @Column(length = 500)
    private String source;

    /** Top-to-bottom order of the card in its column (0 = first). */
    @Builder.Default
    private int sortOrder = 0;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "column_id", nullable = false)
    private ColumnEntity column;

    /** The furthest stage reached, counting the column the job is in now. */
    public Stage reachedStage() {
        return Stage.furthest(furthestStage, column == null ? null : column.effectiveStage().progress());
    }
}
