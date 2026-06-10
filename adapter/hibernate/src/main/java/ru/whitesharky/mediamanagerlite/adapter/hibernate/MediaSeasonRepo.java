package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.whitesharky.mediamanagerlite.domain.media.MediaSeason;

import java.util.List;

public interface MediaSeasonRepo extends JpaRepository<MediaSeason, Long> {
}
