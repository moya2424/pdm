package pt.traillink.app.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.HealthResponse
import pt.traillink.app.domain.model.OkResponse

class ApiResponseTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `follow acknowledgement decodes a boolean ok field`() {
        val response = json.decodeFromString<OkResponse>("""{"ok":true}""")

        assertTrue(response.ok)
    }

    @Test
    fun `share acknowledgement ignores the extra payload fields`() {
        val body = """
            {"ok":true,"from":"u_ana","to":"u_joao","targetType":"post","targetId":"p_1"}
        """.trimIndent()

        val response = json.decodeFromString<OkResponse>(body)

        assertTrue(response.ok)
    }

    @Test
    fun `gateway health decodes the service list`() {
        val body = """{"status":"ok","services":["/api/users","/api/trails"]}"""

        val response = json.decodeFromString<HealthResponse>(body)

        assertEquals("ok", response.status)
        assertEquals(listOf("/api/users", "/api/trails"), response.services)
    }
}
