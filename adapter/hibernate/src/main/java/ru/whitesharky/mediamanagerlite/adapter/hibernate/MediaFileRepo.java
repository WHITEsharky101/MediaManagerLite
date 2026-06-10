package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import ru.whitesharky.mediamanagerlite.domain.media.MediaFile;

import java.util.List;

public interface MediaFileRepo extends JpaRepository<MediaFile, Long> {
    @EntityGraph(attributePaths = {
            "audioStreams"
    })
    List<MediaFile> findMediaFilesByMediaSeasonId(Long mediaSeasonId);
}
