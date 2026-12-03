package com.example.jobTracker.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Body for creating or renaming a folder. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class FolderNameRequest {

    @NotBlank(message = "Folder name cannot be blank")
    @Size(max = 50, message = "Please make sure your folder name is at most 50 characters.")
    private String name;
}
