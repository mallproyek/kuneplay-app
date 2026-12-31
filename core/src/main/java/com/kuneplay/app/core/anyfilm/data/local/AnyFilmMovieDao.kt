package com.kuneplay.app.core.anyfilm.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * DAO contract migrated from AnyFilm 4.11 `MovieDao`.
 * Implementations may bridge to Kuneplay's own Room database without copying AnyFilm's schema.
 */
interface MovieDao {
    fun getAllFavorites(): Flow<List<FavoriteEntity>>
    suspend fun insertFavorite(favorite: FavoriteEntity)
    suspend fun deleteFavoriteById(id: String)
    suspend fun deleteAllFavorites()
    suspend fun insertFavorites(favorites: List<FavoriteEntity>)
    suspend fun syncFavorites(favorites: List<FavoriteEntity>)
    fun isFavorite(id: String): Flow<Boolean>
    suspend fun isFavoriteDirect(id: String): Boolean
    fun getAllHistory(): Flow<List<HistoryEntity>>
    suspend fun getAllHistoryDirect(): List<HistoryEntity>
    suspend fun insertHistory(history: HistoryEntity)
    suspend fun deleteHistoryById(id: String)
    suspend fun deleteHistoryBySubject(subjectId: String, altSubjectId: String, cleanSubjectId: String)
    suspend fun getHistoryById(id: String): HistoryEntity?
}

/**
 * In-memory fallback DAO so the migrated AnyFilm repository can run before being bridged
 * to Kuneplay's existing Room database.
 */
class InMemoryMovieDao : MovieDao {
    private val favorites = kotlinx.coroutines.flow.MutableStateFlow<List<FavoriteEntity>>(emptyList())
    private val history = kotlinx.coroutines.flow.MutableStateFlow<List<HistoryEntity>>(emptyList())

    override fun getAllFavorites(): Flow<List<FavoriteEntity>> = favorites
    override suspend fun insertFavorite(favorite: FavoriteEntity) {
        favorites.value = favorites.value.filterNot { it.id == favorite.id } + favorite
    }
    override suspend fun deleteFavoriteById(id: String) {
        favorites.value = favorites.value.filterNot { it.id == id }
    }
    override suspend fun deleteAllFavorites() { favorites.value = emptyList() }
    override suspend fun insertFavorites(favorites: List<FavoriteEntity>) {
        val map = LinkedHashMap<String, FavoriteEntity>()
        this.favorites.value.forEach { map[it.id] = it }
        favorites.forEach { map[it.id] = it }
        this.favorites.value = map.values.toList()
    }
    override suspend fun syncFavorites(favorites: List<FavoriteEntity>) {
        this.favorites.value = favorites.toList()
    }
    override fun isFavorite(id: String): Flow<Boolean> = favorites.map { list ->
        list.any { it.id == id }
    }
    override suspend fun isFavoriteDirect(id: String): Boolean = favorites.value.any { it.id == id }
    override fun getAllHistory(): Flow<List<HistoryEntity>> = history
    override suspend fun getAllHistoryDirect(): List<HistoryEntity> =
        history.value.sortedByDescending { it.timestamp }
    override suspend fun insertHistory(history: HistoryEntity) {
        this.history.value = this.history.value.filterNot { it.id == history.id } + history
    }
    override suspend fun deleteHistoryById(id: String) {
        history.value = history.value.filterNot { it.id == id }
    }
    override suspend fun deleteHistoryBySubject(subjectId: String, altSubjectId: String, cleanSubjectId: String) {
        history.value = history.value.filterNot {
            it.subjectId == subjectId || it.subjectId == altSubjectId || it.subjectId == cleanSubjectId
        }
    }
    override suspend fun getHistoryById(id: String): HistoryEntity? = history.value.firstOrNull { it.id == id }
}
