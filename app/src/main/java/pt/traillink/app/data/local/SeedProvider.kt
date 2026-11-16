package pt.traillink.app.data.local

import android.content.Context
import kotlinx.serialization.json.Json
import pt.traillink.app.domain.model.SeedBundle

class SeedProvider(
    private val context: Context,
    private val json: Json,
) {
    @Volatile
    private var cached: SeedBundle? = null

    fun load(): SeedBundle {
        cached?.let { return it }
        val raw = context.assets.open("seed.json").bufferedReader().use { it.readText() }
        return json.decodeFromString<SeedBundle>(raw).also { cached = it }
    }
}
