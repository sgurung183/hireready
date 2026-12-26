package com.hireready.hireready.repository;

import com.hireready.hireready.entity.Resume;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ResumeRepository extends JpaRepository<Resume, Long> {
    List<Resume> findAllByUserId(Long userID);

    //find the main résumé for a specific user id
    Optional<Resume> findByUserIdAndIsMainTrue(Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Resume r set r.isMain = false where r.user.id = :userId and r.isMain = true")
    void clearMain(Long userId);
    Optional<Resume> findByIdAndUserId(Long id, Long userId);
    Optional<Resume> findByFileNameIgnoreCase(String name);
}
