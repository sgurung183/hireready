package com.hireready.hireready.repository;

import com.hireready.hireready.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
//JPARepository<User,Long> - User tells JPA which entity the repo is managing
//Long is the type of the primary key
public interface UserRepository extends JpaRepository<User, Long> {
    
    Optional<User> findByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    // Locks the user's row until the transaction ends, so changes to which resume is main happen one at a time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(Long id);
}
