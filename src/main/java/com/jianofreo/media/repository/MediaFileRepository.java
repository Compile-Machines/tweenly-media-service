package com.jianofreo.media.repository;

import com.jianofreo.media.entity.MediaFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface MediaFileRepository extends JpaRepository<MediaFile, Integer> {

    /** On the disk, and nothing needs them there any more. Oldest first, a few at a time. */
    @Query("""
            select f from MediaFile f where f.objectKey is null and f.deletedAt is null and f.finished is not false
            and (f.finished = true or f.createdAt < :unusedSince) order by f.id limit 20""")
    List<MediaFile> findReadyToMove(@Param("unusedSince") Instant unusedSince);

    List<MediaFile> findTop20ByDeletedAtNotNullOrderByIdAsc();

    @Modifying
    @Transactional
    @Query("update MediaFile f set f.finished = true where f.id in (:source, :output)")
    void finish(@Param("source") Integer source, @Param("output") Integer output);

    /** 0 when the file was deleted in the meantime. */
    @Modifying
    @Transactional
    @Query("update MediaFile f set f.objectKey = :key where f.id = :id")
    int moved(@Param("id") Integer id, @Param("key") String key);

    @Modifying
    @Transactional
    @Query("update MediaFile f set f.finished = false where f.id = :id")
    void giveUpMoving(@Param("id") Integer id);
}
