package org.arcania.data.db.dao

/*
 * Every browse query takes the same filter arguments:
 *   :allFolders / :folders  -> library (music folder) filter
 *   :offline                -> only content that is fully downloaded
 */
internal const val DOWNLOADED = "(SELECT songId FROM downloads WHERE state = 2)"
internal const val SONG_FILTER =
    "(:allFolders OR s.folderId IN (:folders)) AND (:offline = 0 OR s.id IN $DOWNLOADED)"
internal const val ALBUM_FILTER =
    "(:allFolders OR a.folderId IN (:folders)) AND " +
        "(:offline = 0 OR a.id IN (SELECT albumId FROM songs WHERE id IN $DOWNLOADED))"
internal const val ARTIST_FILTER =
    "(:allFolders OR ar.id IN (SELECT artistId FROM artist_folders WHERE folderId IN (:folders))) AND " +
        "(:offline = 0 OR ar.id IN (SELECT artistId FROM songs WHERE id IN $DOWNLOADED) " +
        "OR ar.id IN (SELECT artistId FROM albums WHERE id IN (SELECT albumId FROM songs WHERE id IN $DOWNLOADED)))"

/** Songs the user excluded from mixes and from the automatic queue continuation. */
internal const val MIXABLE = "s.id NOT IN (SELECT songId FROM mix_exclusions)"
