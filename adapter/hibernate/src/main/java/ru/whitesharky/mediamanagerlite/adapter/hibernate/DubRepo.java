package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;

import java.util.Optional;

public interface DubRepo extends JpaRepository<Dub, Long> {
    Optional<Dub> findByNameIgnoreCase(String name);
}
