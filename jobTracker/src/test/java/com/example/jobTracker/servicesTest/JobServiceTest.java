package com.example.jobTracker.servicesTest;

import com.example.jobTracker.dtos.CreateJobRequest;
import com.example.jobTracker.dtos.JobDetailsRequest;
import com.example.jobTracker.dtos.MoveJobRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.ContactType;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.ColumnNotFoundException;
import com.example.jobTracker.exceptions.JobNotFoundException;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.services.JobService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class JobServiceTest {

    @InjectMocks
    private JobService jobService;

    @Mock
    private IJobRepository jobRepository;

    @Mock
    private IColumnRepository columnRepository;

    private UserEntity user;
    private KanbanEntity kanban;
    private ColumnEntity applied;
    private ColumnEntity interviewed;

    @BeforeEach
    void setUp() {
        user = new UserEntity("Test", "test@gmail.com", "Password123@", new ArrayList<>());
        kanban = KanbanEntity.builder().kanbanTitle("Job hunt 2026").user(user).build();
        applied = ColumnEntity.builder().columnName("Applied").position(0).build();
        interviewed = ColumnEntity.builder().columnName("Interviewed").position(1).build();
        kanban.addColumn(applied);
        kanban.addColumn(interviewed);
    }

    private JobEntity addJob(ColumnEntity column, String company) {
        JobEntity job = JobEntity.builder()
                .company(company)
                .position("Intern")
                .column(column)
                .sortOrder(column.getJobs().size())
                .build();
        column.getJobs().add(job);
        column.setCount(column.getJobs().size());
        return job;
    }

    private static <T extends JobDetailsRequest> T details(T request, String company, String position) {
        request.setCompany(company);
        request.setPosition(position);
        return request;
    }

    // ---------- Create ----------

    @Test
    void createJob_shouldAddTheJobAtTheBottomOfTheColumnAndUpdateTheCount() {

        // Arrange
        addJob(applied, "Spotify");
        CreateJobRequest request = details(new CreateJobRequest(), "  Klarna ", " Data Analyst Trainee ");
        request.setColumnId(applied.getId());
        request.setAppliedDate(LocalDate.of(2026, 11, 18));
        request.setContactType(ContactType.LINKEDIN);
        request.setContactName("   ");
        request.setSource(" https://klarna.com/careers ");

        when(columnRepository.findByIdAndKanbanUserId(applied.getId(), user.getId())).thenReturn(Optional.of(applied));
        when(jobRepository.save(any(JobEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        JobEntity job = jobService.createJob(request, user);

        // Verify
        assertEquals("Klarna", job.getCompany());
        assertEquals("Data Analyst Trainee", job.getPosition());
        assertEquals(LocalDate.of(2026, 11, 18), job.getAppliedDate());
        assertEquals(ContactType.LINKEDIN, job.getContactType());
        assertNull(job.getContactName(), "blank optional text is stored as null");
        assertEquals("https://klarna.com/careers", job.getSource());
        assertEquals(1, job.getSortOrder());
        assertSame(applied, job.getColumn());
        assertEquals(2, applied.getCount());
        assertTrue(applied.getJobs().contains(job));
    }

    @Test
    void createJob_shouldThrowColumnNotFoundException_whenColumnIsMissingOrNotOwned() {

        // Arrange
        CreateJobRequest request = details(new CreateJobRequest(), "Klarna", "Intern");
        request.setColumnId(UUID.randomUUID());
        when(columnRepository.findByIdAndKanbanUserId(request.getColumnId(), user.getId())).thenReturn(Optional.empty());

        // Act + Verify
        assertThrowsExactly(ColumnNotFoundException.class, () -> jobService.createJob(request, user));
        verify(jobRepository, never()).save(any(JobEntity.class));
    }

    // ---------- Update ----------

    @Test
    void updateJob_shouldReplaceTheDetailsButKeepColumnAndOrder() {

        // Arrange
        addJob(applied, "Spotify");
        JobEntity job = addJob(applied, "Klarna");
        when(jobRepository.findByIdAndColumnKanbanUserId(job.getId(), user.getId())).thenReturn(Optional.of(job));
        when(jobRepository.save(job)).thenReturn(job);

        JobDetailsRequest request = details(new JobDetailsRequest(), "Klarna", "Senior Analyst");
        request.setDescription(" Second round on Friday ");

        // Act
        JobEntity result = jobService.updateJob(job.getId(), request, user);

        // Verify
        assertEquals("Senior Analyst", result.getPosition());
        assertEquals("Second round on Friday", result.getDescription());
        assertSame(applied, result.getColumn());
        assertEquals(1, result.getSortOrder());
    }

    @Test
    void updateJob_shouldThrowJobNotFoundException_whenJobIsMissingOrNotOwned() {

        UUID jobId = UUID.randomUUID();
        when(jobRepository.findByIdAndColumnKanbanUserId(jobId, user.getId())).thenReturn(Optional.empty());

        JobNotFoundException exception = assertThrowsExactly(JobNotFoundException.class,
                () -> jobService.updateJob(jobId, details(new JobDetailsRequest(), "A", "B"), user));
        assertEquals(JobService.JOB_NOT_FOUND, exception.getMessage());
    }

    // ---------- Move ----------

    @Test
    void moveJob_toAnotherColumn_shouldInsertAtTheIndexAndRenumberBothColumns() {

        // Arrange
        JobEntity spotify = addJob(applied, "Spotify");
        JobEntity klarna = addJob(applied, "Klarna");
        JobEntity volvo = addJob(interviewed, "Volvo");
        JobEntity king = addJob(interviewed, "King");
        when(jobRepository.findByIdAndColumnKanbanUserId(spotify.getId(), user.getId())).thenReturn(Optional.of(spotify));
        when(columnRepository.findByIdAndKanbanUserId(interviewed.getId(), user.getId())).thenReturn(Optional.of(interviewed));

        // Act
        List<ColumnEntity> affected = jobService.moveJob(spotify.getId(), new MoveJobRequest(interviewed.getId(), 1), user);

        // Verify
        assertEquals(List.of(applied, interviewed), affected);
        assertEquals(List.of(klarna), applied.getJobs());
        assertEquals(0, klarna.getSortOrder());
        assertEquals(1, applied.getCount());

        assertEquals(List.of(volvo, spotify, king), interviewed.getJobs());
        assertEquals(List.of(0, 1, 2), interviewed.getJobs().stream().map(JobEntity::getSortOrder).toList());
        assertSame(interviewed, spotify.getColumn());
        assertEquals(3, interviewed.getCount());
    }

    @Test
    void moveJob_withinTheSameColumn_shouldReorderAndClampThePosition() {

        // Arrange
        JobEntity spotify = addJob(applied, "Spotify");
        JobEntity klarna = addJob(applied, "Klarna");
        JobEntity ikea = addJob(applied, "IKEA");
        when(jobRepository.findByIdAndColumnKanbanUserId(spotify.getId(), user.getId())).thenReturn(Optional.of(spotify));

        // Act
        List<ColumnEntity> affected = jobService.moveJob(spotify.getId(), new MoveJobRequest(applied.getId(), 99), user);

        // Verify
        assertEquals(List.of(applied), affected);
        assertEquals(List.of(klarna, ikea, spotify), applied.getJobs());
        assertEquals(List.of(0, 1, 2), applied.getJobs().stream().map(JobEntity::getSortOrder).toList());
        assertEquals(3, applied.getCount());
        verify(columnRepository, never()).findByIdAndKanbanUserId(any(), any());
    }

    @Test
    void moveJob_toAColumnOnAnotherBoard_shouldThrowAndChangeNothing() {

        // Arrange
        JobEntity spotify = addJob(applied, "Spotify");
        KanbanEntity otherBoard = KanbanEntity.builder().kanbanTitle("Other").user(user).build();
        ColumnEntity elsewhere = ColumnEntity.builder().columnName("Elsewhere").build();
        otherBoard.addColumn(elsewhere);

        when(jobRepository.findByIdAndColumnKanbanUserId(spotify.getId(), user.getId())).thenReturn(Optional.of(spotify));
        when(columnRepository.findByIdAndKanbanUserId(elsewhere.getId(), user.getId())).thenReturn(Optional.of(elsewhere));

        // Act + Verify
        assertThrowsExactly(ColumnNotFoundException.class,
                () -> jobService.moveJob(spotify.getId(), new MoveJobRequest(elsewhere.getId(), 0), user));
        assertEquals(List.of(spotify), applied.getJobs());
        assertSame(applied, spotify.getColumn());
    }

    // ---------- Delete ----------

    @Test
    void deleteJob_shouldDeleteItAndCloseTheGap() {

        // Arrange
        JobEntity spotify = addJob(applied, "Spotify");
        JobEntity klarna = addJob(applied, "Klarna");
        when(jobRepository.findByIdAndColumnKanbanUserId(spotify.getId(), user.getId())).thenReturn(Optional.of(spotify));

        // Act
        jobService.deleteJob(spotify.getId(), user);

        // Verify
        verify(jobRepository, times(1)).delete(spotify);
        assertEquals(List.of(klarna), applied.getJobs());
        assertEquals(0, klarna.getSortOrder());
        assertEquals(1, applied.getCount());
    }

    @Test
    void deleteJob_shouldThrowJobNotFoundException_whenJobIsMissingOrNotOwned() {

        UUID jobId = UUID.randomUUID();
        when(jobRepository.findByIdAndColumnKanbanUserId(jobId, user.getId())).thenReturn(Optional.empty());

        assertThrowsExactly(JobNotFoundException.class, () -> jobService.deleteJob(jobId, user));
        verify(jobRepository, never()).delete(any(JobEntity.class));
    }
}
