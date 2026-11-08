package com.tharshi.authservice.repo;

import com.tharshi.authservice.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Repo layer: the only code that reads and writes the users table. */
public interface UserRepo extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    long countByEmailNot(String email);
}
