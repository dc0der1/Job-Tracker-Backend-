package com.example.jobTracker.services;

import com.example.jobTracker.dtos.ExtensionJobRequest;
import com.example.jobTracker.dtos.ExtensionJobResponse;
import com.example.jobTracker.dtos.JobResponse;
import com.example.jobTracker.dtos.ExtensionMeResponse;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.ExtensionTokenEntity;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.ColumnNotFoundException;
import com.example.jobTracker.exceptions.DuplicateJobException;
import com.example.jobTracker.repositories.IExtensionTokenRepository;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * The browser extension: connecting a browser to the account, and adding the
 * jobs it detects. An extension token only works on /api/extension/ (see
 * CustomAuthenticationFilter), so it can add jobs but not read or change anything else.
 */
@Service
@RequiredArgsConstructor
public class ExtensionService {

    /** Every extension token starts with this, so it's never mistaken for a login token. */
    public static final String TOKEN_PREFIX = "trk_";

    /** A user rarely has more browsers than this; connecting another removes the oldest. */
    static final int MAX_CONNECTIONS = 10;

    private static final Duration LAST_USED_PRECISION = Duration.ofHours(1);

    private final IExtensionTokenRepository tokenRepository;
    private final IUserRepository userRepository;
    private final KanbanService kanbanService;
    private final JobService jobService;

    /** A connected browser: the account, and which token it used. */
    public record Connection(UserEntity user, UUID tokenId) {}

    /** Makes a token for one more browser and returns it; only its hash is stored. */
    @Transactional
    public String connect(UserEntity principal) {
        UserEntity user = userRepository.findById(principal.getId()).orElseThrow();
        List<ExtensionTokenEntity> existing = tokenRepository.findAllByUserIdOrderByCreatedAtAsc(user.getId());
        for (int i = 0; i <= existing.size() - MAX_CONNECTIONS; i++) {
            tokenRepository.delete(existing.get(i));
        }
        String token = TOKEN_PREFIX + SecureTokens.newToken();
        tokenRepository.save(new ExtensionTokenEntity(user, SecureTokens.sha256(token)));
        return token;
    }

    /**
     * The account a token belongs to, if it's still valid: tokens made before the
     * password last changed stop working, like logins do.
     */
    @Transactional
    public Optional<Connection> authenticate(String token) {
        if (token == null || !token.startsWith(TOKEN_PREFIX)) return Optional.empty();
        return tokenRepository.findByTokenHashWithUser(SecureTokens.sha256(token))
                .filter(found -> found.getUser().acceptsTokenIssuedAt(found.getCreatedAt()))
                .map(found -> {
                    Instant now = Instant.now();
                    if (found.getLastUsedAt() == null || found.getLastUsedAt().isBefore(now.minus(LAST_USED_PRECISION))) {
                        found.setLastUsedAt(now);
                    }
                    return new Connection(found.getUser(), found.getId());
                });
    }

    @Transactional(readOnly = true)
    public long connections(UserEntity user) {
        return tokenRepository.countByUserId(user.getId());
    }

    /** Disconnects the browser that holds this token. */
    @Transactional
    public void disconnect(UUID tokenId) {
        tokenRepository.deleteById(tokenId);
    }

    /** Disconnects every browser. */
    @Transactional
    public void disconnectAll(UserEntity user) {
        tokenRepository.deleteAllForUser(user.getId());
    }

    /** The account and the boards jobs can be added to, oldest first. */
    @Transactional(readOnly = true)
    public ExtensionMeResponse me(UserEntity user) {
        List<ExtensionMeResponse.Board> boards = kanbanService.getKanbans(user).stream()
                .filter(kanban -> !kanban.isLocked())
                .sorted(Comparator.comparing(KanbanEntity::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(kanban -> new ExtensionMeResponse.Board(
                        kanban.getId(),
                        kanban.getKanbanTitle(),
                        appliedColumn(kanban).map(ColumnEntity::getId).orElse(null),
                        sortedColumns(kanban).stream()
                                .map(c -> new ExtensionMeResponse.Column(c.getId(), c.getColumnName(), c.effectiveStage().name()))
                                .toList()))
                .toList();
        return new ExtensionMeResponse(user.getUsername(), user.getEmail(), boards);
    }

    public static final String NO_COLUMNS = "This board has no columns yet. Add one on Trackr first.";

    /**
     * Adds the job to the board: to the column asked for, or else the first
     * "Applied" one. Unless {@code force} is set, a job already on the board
     * (same link, or same company and position) isn't added twice.
     */
    @Transactional
    public ExtensionJobResponse addJob(ExtensionJobRequest request, UserEntity user) {
        KanbanEntity kanban = kanbanService.findUsableKanban(request.getKanbanId(), user);

        ColumnEntity column;
        if (request.getColumnId() != null) {
            column = kanban.getColumns().stream()
                    .filter(c -> c.getId().equals(request.getColumnId()))
                    .findFirst()
                    .orElseThrow(() -> new ColumnNotFoundException(ColumnService.COLUMN_NOT_FOUND));
        } else {
            column = appliedColumn(kanban).orElseThrow(() -> new ColumnNotFoundException(NO_COLUMNS));
        }

        if (!request.isForce()) {
            String link = normalizeLink(request.getSource());
            String company = normalizeText(request.getCompany());
            String position = normalizeText(request.getPosition());
            for (ColumnEntity c : kanban.getColumns()) {
                for (JobEntity job : c.getJobs()) {
                    boolean sameLink = link != null && link.equals(normalizeLink(job.getSource()));
                    boolean sameJob = company.equals(normalizeText(job.getCompany())) && position.equals(normalizeText(job.getPosition()));
                    if (sameLink || sameJob) {
                        throw new DuplicateJobException(
                                "“" + job.getPosition() + "” at " + job.getCompany() + " is already on this board, in "
                                        + c.getColumnName() + ".",
                                job.getId());
                    }
                }
            }
        }

        JobEntity job = jobService.createJob(request, column.getId(), user);
        return new ExtensionJobResponse(JobResponse.fromModel(job), kanban.getKanbanTitle(), column.getColumnName());
    }

    private static List<ColumnEntity> sortedColumns(KanbanEntity kanban) {
        return kanban.getColumns().stream().sorted(Comparator.comparingInt(ColumnEntity::getPosition)).toList();
    }

    /** Where a new application goes: the first column with the Applied stage, else the first column. */
    private static Optional<ColumnEntity> appliedColumn(KanbanEntity kanban) {
        List<ColumnEntity> columns = sortedColumns(kanban);
        return columns.stream()
                .filter(c -> c.effectiveStage() == Stage.APPLIED)
                .findFirst()
                .or(() -> columns.stream().findFirst());
    }

    /** A link without the scheme, "www.", fragment or trailing slash, in lower case. Null if it isn't a link. */
    static String normalizeLink(String source) {
        if (source == null) return null;
        String link = source.trim().toLowerCase(Locale.ROOT);
        if (!link.startsWith("http://") && !link.startsWith("https://")) return null;
        link = link.replaceFirst("^https?://(www\\.)?", "");
        int hash = link.indexOf('#');
        if (hash >= 0) link = link.substring(0, hash);
        return link.replaceAll("/+$", "");
    }

    private static String normalizeText(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
