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

    @NotBlank
    @Size(min = 4, max = 50, message = "Please make sure your kanban title is between 4-50 characters")
    private String title;
    private String description;
}
