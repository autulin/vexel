package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ExploreRoute

@Serializable
data object NodesRoute

@Serializable
data object SearchRoute

@Serializable
data object ProfileRoute

@Serializable
data class TopicDetailRoute(
    val topicId: Int,
    val initialTitle: String = "",
    val initialNodeTitle: String = ""
)

@Serializable
data class NodeTopicsRoute(
    val nodeName: String,
    val nodeTitle: String
)

@Serializable
data object LoginRoute

@Serializable
data object WebLoginRoute

@Serializable
data class CreateTopicRoute(
    val initialNodeName: String = "",
    val initialNodeTitle: String = ""
)

@Serializable
data object BrowseHistoryRoute

@Serializable
data class MemberProfileRoute(
    val username: String,
    val initialAvatarUrl: String = ""
)
