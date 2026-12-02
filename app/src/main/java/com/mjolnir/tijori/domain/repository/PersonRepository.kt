package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.model.Person
import kotlinx.coroutines.flow.Flow

interface PersonRepository {
    fun observeAll(): Flow<List<Person>>
    suspend fun create(name: String): Person?
    /** Backup restore: inserts the person only if its id is absent (local wins). Returns whether inserted. */
    suspend fun restore(person: Person): Boolean
    suspend fun update(id: String, name: String)
    suspend fun delete(id: String): DeletePersonResult
    suspend fun reassignAllAndDelete(id: String, toPersonId: String)
}
