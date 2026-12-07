package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.rules.PersonRules
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonRulesTest {
    @Test fun meCannotBeDeleted() =
        assertEquals(DeletePersonResult.Protected, PersonRules.deletion(person(isMe = true), 0))
    @Test fun ownerOfEntriesBlockedWithReassign() =
        assertEquals(DeletePersonResult.HasEntries(2), PersonRules.deletion(person(), 2))
    @Test fun emptyPersonDeletable() =
        assertEquals(DeletePersonResult.Deleted, PersonRules.deletion(person(), 0))
}
