package pt.traillink.app.data.repository

sealed interface LoadResult<out T> {
    data class Success<out T>(
        val data: T,
        val fromCache: Boolean = false,
    ) : LoadResult<T>

    data class Error(val message: String) : LoadResult<Nothing>
}

sealed interface ActionResult<out T> {
    data class Ok<out T>(val data: T) : ActionResult<T>
    data class Error(val message: String) : ActionResult<Nothing>
}

fun <T> LoadResult<T>.dataOrNull(): T? = (this as? LoadResult.Success)?.data

fun ActionResult<*>.messageOrNull(): String? = (this as? ActionResult.Error)?.message
