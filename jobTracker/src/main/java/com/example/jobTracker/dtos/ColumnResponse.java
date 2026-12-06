package com.example.jobTracker.dtos;

import com.example.jobTracker.entities.ColumnColor;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.Stage;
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
    /** What being in this column means for an application (see Insights). */
    private Stage stage;
    /** The background of the column's name chip. */
    private ColumnColor color;
    /** The column's jobs, top to bottom. */
    private List<JobResponse> jobs;

    /** The column with its job count but not the jobs, for a locked board. */
    public static ColumnResponse withoutJobs(ColumnEntity column) {
        return new ColumnResponse(column.getId(), column.getColumnName(), column.getCount(), column.getPosition(), column.effectiveStage(), column.effectiveColor(), List.of());
    }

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
                column.effectiveStage(),
                column.effectiveColor(),
                jobs
        );
    }
}
