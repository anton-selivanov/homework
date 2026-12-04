package com.homework.repository;

import com.homework.entity.Media;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for ownerless {@link Media} rows (the file itself — the
 * pluggable port, D6/D20).
 *
 * <p>
 * The owning edge points the product→media way: a product lists its files in
 * {@code product."references"->media} (see {@code ProductMedia}), so no post-keyed
 * queries live here — just plain lookups by the media id.
 */
public interface MediaRepository extends JpaRepository<Media, Long> {

}
