package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.whitesharky.mediamanagerlite.domain.media.*;

import java.util.List;
import java.util.Optional;

public interface MediaRepo extends JpaRepository<Media, Long> {
    Optional<Media> findByCleanName(String cleanName);

//    @EntityGraph(attributePaths = {
//            "seasons",
//            "seasons.dubs",
//    })
    Optional<Media> findByCleanNameAndCategory(String cleanName, Category category);

    @Query("SELECT MAX(ms.seasonNum) FROM MediaSeason ms WHERE ms.media.id = :id")
    Optional<Integer> findLastSeasonById(@Param("id") Long id);

    @Query("SELECT ms FROM MediaSeason ms " +
            "JOIN FETCH ms.dubs " +
            "WHERE ms.media.id = :id AND ms.seasonNum = :season")
    List<MediaSeason> findMediaSeasonWithDubs(@Param("id") Long id,
                                              @Param("season") int season);

    @Query("""
        SELECT ms
          FROM MediaSeason ms
          JOIN ms.dubs d
         WHERE ms.media     = :media
           AND ms.seasonNum = :seasonNum
           AND d IN :dubs
         GROUP BY ms
        HAVING COUNT(d) = :dubCount
        """)
    Optional<MediaSeason> findByMediaAndSeasonNumAndAllDubs(
            @Param("media") Media media,
            @Param("seasonNum") Integer season,
            @Param("dubs") List<Dub> dubs,
            @Param("dubCount") long dubCount
    );

    @Query("SELECT m FROM Media m JOIN FETCH m.seasons s " +
            "WHERE s.seasonNum = (SELECT MAX(s2.seasonNum) FROM MediaSeason s2 WHERE s2.media = m)")
    List<Media> findAllMediaWithLatestSeason();
}