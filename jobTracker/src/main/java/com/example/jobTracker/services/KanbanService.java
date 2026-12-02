package com.example.jobTracker.services;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class KanbanService {

    private final IKanbanRepository kanbanRepository;
    private final IUserRepository userRepository;

    public KanbanEntity createKanban(CreateKanbanRequest request, UserEntity user) {

        Optional<UserEntity> optionalUser = Optional.of(userRepository.findByEmail(user.getEmail())
                .orElseThrow(() -> new UsernameNotFoundException("User was not found!")));

        return kanbanRepository.save(KanbanEntity.builder()
                .kanbanTitle(request.getTitle())
                .kanbanDescription(request.getDescription())
                .user(optionalUser.get())
                .build());
    }
}
