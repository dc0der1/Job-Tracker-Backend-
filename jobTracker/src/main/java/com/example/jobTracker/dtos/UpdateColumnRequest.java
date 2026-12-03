package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body for PATCH /api/column/{id}. Only the column name is editable for now;
 * the job count is managed by the server as jobs are added and moved.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateColumnRequest {

    @NotBlank(message = "Column name cannot be blank")
    @Size(max = 30, message = "Please make sure your column name is at most 30 characters.")
    private String name;
}
