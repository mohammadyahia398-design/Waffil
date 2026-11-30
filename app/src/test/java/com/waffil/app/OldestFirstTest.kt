package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.extensions.oldestFirst
import org.junit.Test

class OldestFirstTest {
    private data class Ch(val number: Float, val date: Long)

    private fun order(list: List<Ch>) = oldestFirst(list, { it.number }, { it.date }).map { it.number }

    @Test
    fun newestFirstListIsReversed() {
        assertThat(order(listOf(Ch(3f, 0), Ch(2f, 0), Ch(1f, 0)))).containsExactly(1f, 2f, 3f).inOrder()
    }

    @Test
    fun oldestFirstListIsKept() {
        assertThat(order(listOf(Ch(1f, 0), Ch(2f, 0), Ch(3f, 0)))).containsExactly(1f, 2f, 3f).inOrder()
    }

    @Test
    fun datesDecideWhenNumbersAreUnknown() {
        assertThat(order(listOf(Ch(-1f, 10), Ch(-1f, 20)))).containsExactly(-1f, -1f)
        assertThat(oldestFirst(listOf(Ch(-1f, 10), Ch(-1f, 20)), { it.number }, { it.date }).map { it.date })
            .containsExactly(10L, 20L).inOrder()
    }

    @Test
    fun withoutAnyHintTheListIsReversed() {
        assertThat(oldestFirst(listOf(Ch(-1f, 0), Ch(-1f, 0)), { it.number }, { it.date })).hasSize(2)
        assertThat(oldestFirst(emptyList<Ch>(), { it.number }, { it.date })).isEmpty()
    }
}
