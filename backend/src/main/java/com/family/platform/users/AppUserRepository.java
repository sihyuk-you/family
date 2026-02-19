package com.family.platform.users;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByNameAndPhone(String name, String phone);
    Optional<AppUser> findByNameAndPhoneAndIdNot(String name, String phone, UUID id);

    List<AppUser> findByStatus(UserStatus status);
}
