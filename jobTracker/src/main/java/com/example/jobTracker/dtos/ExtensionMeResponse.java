package com.example.jobTracker.dtos;

import java.util.List;
import java.util.UUID;

/** What the extension needs to know: who is connected and where jobs can go. */
public record ExtensionMeResponse(String username, String email, List<Board> boards) {

    /** A board jobs can be added to (locked boards are left out), with the column new jobs go to. */
    public record Board(UUID kanbanId, String title, UUID appliedColumnId, List<Column> columns) {}

    public record Column(UUID columnId, String name, String stage) {}
}
