package com.recipehub.auth.token;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenFamilyRepository extends JpaRepository<RefreshTokenFamily, UUID> {

    List<RefreshTokenFamily> findByUser_Id(UUID userId);
}
