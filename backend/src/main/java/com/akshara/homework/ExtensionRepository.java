package com.akshara.homework;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ExtensionRepository extends JpaRepository<Extension, UUID> {

    List<Extension> findByHomeworkId(UUID homeworkId);

    Optional<Extension> findByHomeworkIdAndStudentId(UUID homeworkId, UUID studentId);

    List<Extension> findByStudentIdAndHomeworkIdIn(UUID studentId, Collection<UUID> homeworkIds);
}
