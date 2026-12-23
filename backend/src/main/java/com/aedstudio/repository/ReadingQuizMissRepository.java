package com.aedstudio.repository;

import com.aedstudio.model.ReadingQuizMiss;
import com.aedstudio.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReadingQuizMissRepository extends JpaRepository<ReadingQuizMiss, Long> {

    boolean existsByUserAndEventKey(User user, String eventKey);
}
