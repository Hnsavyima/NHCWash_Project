package com.nhcwash.backend.repositories;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.nhcwash.backend.models.entities.ContactMessage;

@Repository
public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long> {

    List<ContactMessage> findAllByOrderByCreatedAtDesc();

    boolean existsByCreatedAtAndEmailAndSubject(LocalDateTime createdAt, String email, String subject);

    long countByIsReadFalse();
}
