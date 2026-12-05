package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ContactType;
import com.example.jobTracker.entities.WorkMode;
import com.example.jobTracker.entities.JobEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class JobResponse {

    private UUID jobId;
    private UUID columnId;
    private String company;
    private String position;
    private LocalDate appliedDate;
    private String description;
    private String contactName;
    private String contactRole;
    private ContactType contactType;
    private String location;
    private WorkMode workMode;
    private String source;
    private LocalDate followUpDate;
    private LocalDate deadline;
    private int sortOrder;

    public static JobResponse fromModel(JobEntity job) {
        return new JobResponse(
                job.getId(),
                job.getColumn().getId(),
                job.getCompany(),
                job.getPosition(),
                job.getAppliedDate(),
                job.getDescription(),
                job.getContactName(),
                job.getContactRole(),
                job.getContactType(),
                job.getLocation(),
                job.getWorkMode(),
                job.getSource(),
                job.getFollowUpDate(),
                job.getDeadline(),
                job.getSortOrder()
        );
    }
}
