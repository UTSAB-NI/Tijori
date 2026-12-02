package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.model.Person

object PersonRules {
    fun deletion(person: Person, ownedEntryCount: Int): DeletePersonResult = when {
        person.isMe -> DeletePersonResult.Protected
        ownedEntryCount > 0 -> DeletePersonResult.HasEntries(ownedEntryCount)
        else -> DeletePersonResult.Deleted
    }

    fun canDelete(person: Person, ownedEntryCount: Int): Boolean =
        deletion(person, ownedEntryCount) == DeletePersonResult.Deleted
}
