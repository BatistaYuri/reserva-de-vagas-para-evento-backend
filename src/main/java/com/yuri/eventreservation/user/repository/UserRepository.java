package com.yuri.eventreservation.user.repository;

import java.util.Optional;
import java.util.UUID;

import com.yuri.eventreservation.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByEmail(String email);
}
