package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.JobEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ColumnResponse {

    private UUID columnId;
    private String name;
    private int count;
    private int position;
    /** The column's jobs, top to bottom. */
    private List<JobResponse> jobs;

    public static ColumnResponse fromModel(ColumnEntity column) {
        List<JobResponse> jobs = column.getJobs() == null
                ? List.of()
                : column.getJobs().stream()
                        .sorted(Comparator.comparingInt(JobEntity::getSortOrder))
                        .map(JobResponse::fromModel)
                        .toList();

        return new ColumnResponse(
                column.getId(),
                column.getColumnName(),
                column.getCount(),
                column.getPosition(),
                jobs
        );
    }
}
