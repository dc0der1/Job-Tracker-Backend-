package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ContactType;
import com.example.jobTracker.entities.WorkMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * The editable details of a job, shared by create and update. Only company
 * and position are required; blank optional text is stored as null.
 */
@Getter
@Setter
@NoArgsConstructor
public class JobDetailsRequest {

    @NotBlank(message = "Company cannot be blank")
    @Size(max = 100, message = "Please make sure the company is at most 100 characters.")
    private String company;

    @NotBlank(message = "Position cannot be blank")
    @Size(max = 100, message = "Please make sure the position is at most 100 characters.")
    private String position;

    /** ISO date, e.g. "2026-12-03". */
    private LocalDate appliedDate;

    @Size(max = 2000, message = "Please make sure the description is at most 2000 characters.")
    private String description;

    @Size(max = 100, message = "Please make sure the contact's name is at most 100 characters.")
    private String contactName;

    @Size(max = 100, message = "Please make sure the contact's position is at most 100 characters.")
    private String contactRole;

    /** One of EMAIL, PHONE, IN_PERSON, LINKEDIN, OTHER. */
    private ContactType contactType;

    @Size(max = 100, message = "Please make sure the location is at most 100 characters.")
    private String location;

    /** One of ON_SITE, REMOTE, HYBRID. */
    private WorkMode workMode;

    @Size(max = 500, message = "Please make sure the source is at most 500 characters.")
    private String source;

    /** ISO date to follow up on; null for none. */
    private LocalDate followUpDate;

    /** ISO date the application closes; null for none. */
    private LocalDate deadline;
}
