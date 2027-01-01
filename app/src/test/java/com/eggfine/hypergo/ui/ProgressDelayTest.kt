package com.eggfine.hypergo.ui

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressDelayTest {
    private fun shown(workMillis: Long): List<Boolean> = runBlocking {
        flow {
            emit(false)
            emit(true)
            delay(workMillis)
            emit(false)
        }.afterAMoment().toList()
    }

    @Test
    fun `what is over at once shows no progress`() = assertEquals(listOf(false), shown(workMillis = 20))

    @Test
    fun `what takes longer shows it until it ends`() = assertEquals(listOf(false, true, false), shown(workMillis = 900))
}
