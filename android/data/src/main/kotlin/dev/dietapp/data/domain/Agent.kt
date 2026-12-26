package dev.dietapp.data.domain

/** What the agent is doing with a message. Only the kind of step is kept: never what was asked or read. */
enum class AgentStep { Reading, Looking, Thinking, Retrying, SearchBase, SearchWeb, ReadPage, Proposing, Adding, Removing, Replying, Recording }

/** [detail] is the site being read or the current retry number, never the message. */
data class AgentStatus(val step: AgentStep, val detail: String? = null)
