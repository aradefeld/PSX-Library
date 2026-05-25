package com.xbox.xbox.repository;

import com.xbox.xbox.model.CachedXboxData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CachedXboxDataRepository extends JpaRepository<CachedXboxData, String> {
}
