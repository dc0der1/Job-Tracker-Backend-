package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateColumnRequest {

    @NotNull(message = "Kanban id cannot be empty")
    private UUID kanbanId;

    @NotBlank(message = "Column name cannot be blank")
    @Size(max = 30, message = "Please make sure your column name is at most 30 characters.")
    private String name;
}
