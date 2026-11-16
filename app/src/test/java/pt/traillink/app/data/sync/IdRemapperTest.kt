package pt.traillink.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class IdRemapperTest {

    @Test
    fun `replaces whole json string values only`() {
        val payload = """{"postId":"local_post_1","other":"local_post_10","body":"local_post_1 in text"}"""
        val result = IdRemapper.rewrite(payload, mapOf("local_post_1" to "p_42"))
        assertEquals(
            """{"postId":"p_42","other":"local_post_10","body":"local_post_1 in text"}""",
            result,
        )
    }

    @Test
    fun `applies several mappings and leaves unknown ids`() {
        val payload = """{"trailId":"local_trail_a","listId":"local_list_b","x":"local_trail_c"}"""
        val result = IdRemapper.rewrite(
            payload,
            mapOf("local_trail_a" to "t_1", "local_list_b" to "l_2"),
        )
        assertEquals("""{"trailId":"t_1","listId":"l_2","x":"local_trail_c"}""", result)
    }

    @Test
    fun `finds local ids still referenced`() {
        val payload = """{"trailId":"local_trail_ab12","postId":"p_1"}"""
        assertEquals(setOf("local_trail_ab12"), IdRemapper.localIdsIn(payload))
    }
}
