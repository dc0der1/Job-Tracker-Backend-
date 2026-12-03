package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateKanbanRequest {

    @NotBlank(message = "Kanban title cannot be blank")
    @Size(min = 4, max = 50, message = "Please make sure your kanban title is between 4-50 characters")
    private String title;

    /** Optional. The database column holds 255 characters. */
    @Size(max = 255, message = "Please make sure your kanban description is at most 255 characters.")
    private String description;
}
