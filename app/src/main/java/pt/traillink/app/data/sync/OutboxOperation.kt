package pt.traillink.app.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import pt.traillink.app.data.local.LocalKind
import pt.traillink.app.domain.model.CreateListRequest
import pt.traillink.app.domain.model.CreatePostRequest
import pt.traillink.app.domain.model.CreateTrailRequest
import pt.traillink.app.domain.model.RateRequest

/**
 * A write that could not reach the server and waits in the outbox. Operations that
 * create something carry the temporary [localId] shown in the UI meanwhile; later
 * operations may reference that id (a comment on a post created offline, a post on a
 * trail created offline), and [IdRemapper] rewrites them once the server id is known.
 */
@Serializable
sealed class OutboxOperation {
    open val localId: String? get() = null
    open val localKind: LocalKind? get() = null

    /** Short label used in the `type` column and in logs. */
    abstract val type: String

    @Serializable
    @SerialName("create_trail")
    data class CreateTrail(override val localId: String, val request: CreateTrailRequest) : OutboxOperation() {
        override val localKind get() = LocalKind.TRAIL
        override val type get() = "create_trail"
    }

    @Serializable
    @SerialName("join_trail")
    data class JoinTrail(val trailId: String, val tag: String) : OutboxOperation() {
        override val type get() = "join_trail"
    }

    @Serializable
    @SerialName("create_post")
    data class CreatePost(override val localId: String, val request: CreatePostRequest) : OutboxOperation() {
        override val localKind get() = LocalKind.POST
        override val type get() = "create_post"
    }

    @Serializable
    @SerialName("add_comment")
    data class AddComment(override val localId: String, val postId: String, val body: String) : OutboxOperation() {
        override val localKind get() = LocalKind.COMMENT
        override val type get() = "add_comment"
    }

    @Serializable
    @SerialName("send_message")
    data class SendMessage(
        override val localId: String,
        val conversationId: String,
        val body: String,
    ) : OutboxOperation() {
        override val localKind get() = LocalKind.MESSAGE
        override val type get() = "send_message"
    }

    @Serializable
    @SerialName("rate")
    data class Rate(val request: RateRequest) : OutboxOperation() {
        override val type get() = "rate"
    }

    @Serializable
    @SerialName("follow")
    data class Follow(val targetId: String, val unfollow: Boolean) : OutboxOperation() {
        override val type get() = "follow"
    }

    @Serializable
    @SerialName("mark_notification_read")
    data class MarkNotificationRead(val notificationId: String) : OutboxOperation() {
        override val type get() = "mark_notification_read"
    }

    @Serializable
    @SerialName("create_list")
    data class CreateList(override val localId: String, val request: CreateListRequest) : OutboxOperation() {
        override val localKind get() = LocalKind.LIST
        override val type get() = "create_list"
    }

    @Serializable
    @SerialName("add_to_list")
    data class AddToList(val listId: String, val trailId: String) : OutboxOperation() {
        override val type get() = "add_to_list"
    }
}
