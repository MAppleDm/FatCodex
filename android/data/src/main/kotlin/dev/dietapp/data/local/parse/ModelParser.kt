package dev.dietapp.data.local.parse

import dev.dietapp.data.domain.AgentStatus
import dev.dietapp.data.domain.AgentStep
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * The system prompt and the function schema, the same files the ai-parser service uses (see assets/parse), plus
 * the local-mode addendum that tells the model about the food base tools.
 */
class PromptAssets(val systemPrompt: String, val toolSpec: JsonObject, val localAgent: String = "") {
    val toolName: String get() = toolSpec["function"]!!.jsonObject["name"]!!.let { (it as JsonPrimitive).content }

    /** The system message the agent gets: the shared prompt plus what the local mode adds. */
    val agentPrompt: String get() = systemPrompt + "\n\n" + localAgent

    /**
     * record_food with two more optional fields per item: the id of the food picked from the food base, and whether
     * the user should confirm it (the standard record mode records the rest at once).
     */
    val toolSpecWithFoodId: JsonObject by lazy {
        val fn = toolSpec["function"]!!.jsonObject
        val params = fn["parameters"]!!.jsonObject
        val itemsProp = params["properties"]!!.jsonObject["items"]!!.jsonObject
        val item = itemsProp["items"]!!.jsonObject
        val props = item["properties"]!!.jsonObject
        val withId = JsonObject(
            props + ("food_id" to buildJsonObject {
                putJsonArray("type") { add("string"); add("null") }
                put("description", "Id from search_foods or save_food ('my:…')")
            }) + ("needs_confirmation" to buildJsonObject {
                putJsonArray("type") { add("boolean"); add("null") }
                put(
                    "description",
                    "true when this food's values vary a lot between brands, recipes or sizes and you could not pin " +
                        "down which one (sausages, a home-made dish, a restaurant meal, a product you only guessed): " +
                        "the user confirms it. false for plain foods whose values hardly vary (boiled pasta, buckwheat, " +
                        "a banana, an egg, milk 2.5%) or a product matched exactly.",
                )
            }),
        )
        JsonObject(
            toolSpec + ("function" to JsonObject(
                fn + ("parameters" to JsonObject(
                    params + ("properties" to JsonObject(
                        params["properties"]!!.jsonObject + ("items" to JsonObject(
                            itemsProp + ("items" to JsonObject(item + ("properties" to withId))),
                        )),
                    )),
                )),
            )),
        )
    }

    companion object {
        fun load(open: (String) -> InputStream): PromptAssets {
            val prompt = open("parse/system_prompt.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val spec = open("parse/tool_spec.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val local = open("parse/local_agent.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            return PromptAssets(prompt, Json.parseToJsonElement(spec).jsonObject, local)
        }
    }
}

/**
 * A tool's answer: what goes back to the model, a line for the user (a change to their food base), a proposal
 * for the user to confirm, and a change to the food base that waits for the user's yes.
 */
class ToolOutcome(
    val result: JsonElement,
    val note: String? = null,
    val proposal: Proposal? = null,
    val change: BaseChange? = null,
)

/** What the model may do with the food base while it reads a message (local mode). */
interface AgentTools {
    /** The tools' function specs, besides record_food. */
    val specs: List<JsonObject>

    /** A new message is about to be read: forget what the previous one taught the tools (for example, a page that was read). */
    fun startRun() = Unit

    /** Runs one tool. Problems come back as a result the model can read (and fix), not as exceptions. */
    suspend fun call(name: String, args: JsonObject): ToolOutcome
}

/** The step a tool call is, for the line under the message. Only the kind, plus the site of a page being read: never a query. */
internal fun stepOf(tool: String, args: JsonObject): AgentStatus? = when (tool) {
    "search_foods" -> AgentStatus(AgentStep.SearchBase)
    "web_search" -> AgentStatus(AgentStep.SearchWeb)
    "open_page" -> AgentStatus(AgentStep.ReadPage, hostOf((args["url"] as? JsonPrimitive)?.content))
    "propose_food" -> AgentStatus(AgentStep.Proposing)
    "save_food" -> AgentStatus(AgentStep.Adding)
    "delete_food" -> AgentStatus(AgentStep.Removing)
    "reply" -> AgentStatus(AgentStep.Replying)
    else -> null
}

private fun hostOf(url: String?): String? {
    val host = try {
        java.net.URI(url?.trim().orEmpty()).host
    } catch (e: java.net.URISyntaxException) {
        null
    }
    return host?.removePrefix("www.")?.take(40)?.takeIf { it.isNotBlank() }
}

/** Where the model client reports what it does: the diagnostics journal in the app, nowhere in most tests. */
interface ModelTrace {
    fun log(tag: String, message: String)
    fun error(tag: String, message: String, error: Throwable? = null)

    companion object {
        val None = object : ModelTrace {
            override fun log(tag: String, message: String) = Unit
            override fun error(tag: String, message: String, error: Throwable?) = Unit
        }
    }
}

/**
 * Why the model could not help. The message stays in the chat for another try. [detail] is short and concrete
 * ("HTTP 400: Model Not Exist", "SocketTimeoutException: timeout") and is shown to the user.
 */
sealed class ModelFailure(val detail: String, val retryable: Boolean, summary: String) : Exception("$summary: $detail") {
    /** A name that survives R8 (class names in a release build do not), for the journal. */
    val kind: String get() = when (this) {
        is Unavailable -> "unavailable"
        is Auth -> "auth"
        is Rejected -> "rejected"
        is BadOutput -> "bad output"
    }

    /** Offline, timed out, busy or down. */
    class Unavailable(detail: String) : ModelFailure(detail, retryable = true, "The model is unavailable")

    /** The key was refused, or there is no balance left. */
    class Auth(detail: String) : ModelFailure(detail, retryable = false, "The model refused the key")

    /** The request was refused as invalid. */
    class Rejected(detail: String) : ModelFailure(detail, retryable = false, "The model rejected the request")

    /** Answered, but with nothing usable. */
    class BadOutput(detail: String) : ModelFailure(detail, retryable = true, "The model's answer was unusable")
}

/**
 * DeepSeek called straight from the phone with the user's own key (local mode).
 *
 * Without [tools]: the same request as the ai-parser service (forced `record_food` call, thinking off, temperature 0,
 * same retries). With [tools] it is a small agent: it may search the food base, add or change the user's own foods
 * and reply, for at most [maxSteps] rounds, and must finish with `record_food`.
 * The agent thinks before it acts ([effort]): without it the model answered "с макаронами также" or "у курицы больше
 * калорий" in 40 tokens and got them wrong. DeepSeek refuses a forced tool choice in thinking mode, so the last round
 * leaves it only record_food and reply and says so. Its reasoning goes back with every later round, as the API requires
 * when tools are present.
 * Either way record_food only names foods and grams; the numbers come from the food base.
 */
class ModelParser(
    private val http: OkHttpClient,
    private val prompts: PromptAssets,
    private val keyProvider: () -> String?,
    private val baseUrl: String = "https://api.deepseek.com",
    private val model: String = "deepseek-flash",
    private val retries: Int = 2,
    private val backoffMs: Long = 500,
    private val threshold: Double = 0.6,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val tools: AgentTools? = null,
    private val maxSteps: Int = 12,
    private val trace: ModelTrace = ModelTrace.None,
    /** DeepSeek's reasoning_effort for the agent: "low", "high" or "max"; "none" turns thinking off. */
    private val effort: String = "high",
) : MessageParser {

    override suspend fun parse(request: ParseRequest): ParseResult {
        val key = keyProvider()?.takeIf { it.isNotBlank() } ?: throw ModelFailure.Auth("no key set")
        if (tools != null) return agent(request, key, tools)
        return callWithRetries(request, key, requestBody(request), round = 0, newFrom = 1) { answer, _ ->
            Normalizer.fromRaw(extractItems(answer), request.context.entries, threshold)
        }
    }

    // ---------- the agent ----------

    private suspend fun agent(request: ParseRequest, key: String, tools: AgentTools): ParseResult {
        tools.startRun()
        val messages = mutableListOf(
            buildJsonObject { put("role", "system"); put("content", prompts.agentPrompt) },
            userMessage(request),
        )
        val notes = ArrayList<String>()
        var changedBase = false
        val proposals = LinkedHashMap<String, Proposal>() // one per item: a later proposal for the same item replaces it
        val changes = ArrayList<BaseChange>()
        var newFrom = 1 // the messages this round adds to the conversation: only those are written to the journal
        for (step in 0 until maxSteps) {
            request.onStep(AgentStatus(if (step > 0) AgentStep.Thinking else if (request.imageBase64 != null) AgentStep.Looking else AgentStep.Reading))
            val last = step == maxSteps - 1
            if (last) messages += buildJsonObject {
                put("role", "system")
                put("content", "This is the last round: call record_food now with what you have (reply first if the user must know something).")
            }
            val body = agentBody(messages, tools, forceRecord = last)
            val hasReply = notes.isNotEmpty() || changes.isNotEmpty() || proposals.isNotEmpty()
            val turn = callWithRetries(request, key, body, step, newFrom) { answer, finalAttempt ->
                decodeTurn(answer, request, last, hasReply, finalAttempt)
            }
            newFrom = messages.size
            val message = turn.message
            if (turn.calls.isEmpty()) {
                val reply = requireNotNull(turn.recorded)
                return reply.copy(notes = notes + reply.notes, changes = changes, proposals = proposals.values.toList(), changedBase = changedBase)
            }

            messages += buildJsonObject {
                put("role", "assistant")
                put("content", message["content"] ?: JsonNull)
                // with tools in the request, DeepSeek wants every earlier round's reasoning back (400 otherwise)
                message["reasoning_content"]?.takeIf { it !is JsonNull }?.let { put("reasoning_content", it) }
                put("tool_calls", message.getValue("tool_calls"))
            }
            for ((id, name, args) in turn.calls) {
                val result: JsonElement = if (name == prompts.toolName) {
                    request.onStep(AgentStatus(AgentStep.Recording))
                    buildJsonObject { put("ok", true) }
                } else {
                    stepOf(name, args)?.let(request.onStep)
                    val outcome = tools.call(name, args)
                    outcome.note?.let { note ->
                        if (name == "save_food" || name == "delete_food") changedBase = true
                        notes += note
                        trace.log("model", "$name: $note") // what the agent changed, with the numbers, for the journal too
                    }
                    outcome.proposal?.let { proposals[it.forItem.lowercase()] = it }
                    outcome.change?.let(changes::add)
                    outcome.result
                }
                messages += buildJsonObject {
                    put("role", "tool")
                    put("tool_call_id", id)
                    put("content", COMPACT.encodeToString(JsonElement.serializer(), result))
                }
            }
            turn.recorded?.let { parsed ->
                return parsed.copy(notes = notes, proposals = proposals.values.toList(), changes = changes, changedBase = changedBase).also { r ->
                    trace.log("model", "done in ${step + 1} round(s): " + r.items.joinToString("; ") {
                        "${it.action.name.lowercase()} ${it.name} ${it.grams} g" + (it.foodId?.let { id -> " [$id]" } ?: "")
                    }.ifEmpty { "no items" } + (r.clarifyQuestion?.let { "; question: $it" } ?: "") +
                        r.proposals.joinToString("") { p -> "; proposal for ${p.forItem}: ${p.choices.size} option(s)" } +
                        r.changes.joinToString("") { c -> "; waits for the user: ${c.question.lineSequence().first()}" })
                }
            }
        }
        throw ModelFailure.BadOutput("no record_food after $maxSteps rounds")
    }

    private data class ToolCall(val id: String, val name: String, val args: JsonObject)
    private data class Turn(val message: JsonObject, val calls: List<ToolCall>, val recorded: ParseResult?)

    /** Validate the entire turn before running any tool. Retrying must never replay a save or deletion. */
    private fun decodeTurn(
        answer: JsonObject, request: ParseRequest, last: Boolean, hasReply: Boolean, finalAttempt: Boolean,
    ): Turn {
        val choice = (answer["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        val message = choice?.get("message") as? JsonObject ?: throw BadModelOutput("no message")
        if ((choice["finish_reason"] as? JsonPrimitive)?.content == "length") throw BadModelOutput("truncated answer")
        val calls = (message["tool_calls"] as? JsonArray).orEmpty().map { raw ->
            val call = raw as? JsonObject ?: throw BadModelOutput("invalid tool call")
            val fn = call["function"] as? JsonObject
            val name = (fn?.get("name") as? JsonPrimitive)?.content ?: throw BadModelOutput("missing tool name")
            val args = (fn["arguments"] as? JsonPrimitive)?.content?.let { loose(it) as? JsonObject }
                ?: throw BadModelOutput("invalid $name arguments")
            if (name != prompts.toolName && stepOf(name, args) == null) throw BadModelOutput("unknown tool $name")
            ToolCall((call["id"] as? JsonPrimitive)?.content.orEmpty(), name, args)
        }
        val record = calls.lastOrNull { it.name == prompts.toolName }
        val result = when {
            calls.isEmpty() -> proseAnswer(answer, message, request)
            record != null -> {
                val items = record.args["items"] as? JsonArray ?: throw BadModelOutput("missing items")
                Normalizer.fromRaw(items, request.context.entries, threshold)
            }
            last -> throw BadModelOutput("missing final record_food")
            else -> null
        }
        // A reply, a proposal or a base edit can legitimately finish with no food.
        // For a bare empty result, give recognition another chance before reporting "no food".
        if (!finalAttempt && !hasReply && result != null && result.items.isEmpty() && result.clarifyQuestion == null &&
            result.notes.isEmpty() && calls.none { it.name != prompts.toolName }
        ) throw BadModelOutput("nothing recognized")
        return Turn(message, calls, result)
    }

    private fun proseAnswer(answer: JsonObject, message: JsonObject, request: ParseRequest): ParseResult {
        val text = (message["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        if (text.isEmpty()) throw BadModelOutput("empty response")
        val items = try {
            extractItems(answer)
        } catch (e: BadModelOutput) {
            if (text.startsWith("{") || text.startsWith("[") || text.startsWith("```")) throw e
            return ParseResult(emptyList(), null, notes = listOf(text.take(500)))
        }
        return Normalizer.fromRaw(items, request.context.entries, threshold)
    }

    /** [forceRecord]: the last round, where only record_food (and reply) are left to call. */
    internal fun agentBody(messages: List<JsonObject>, tools: AgentTools, forceRecord: Boolean): JsonObject = buildJsonObject {
        put("model", model)
        put("messages", JsonArray(messages))
        put("tools", buildJsonArray {
            add(prompts.toolSpecWithFoodId)
            tools.specs.filter { !forceRecord || toolName(it) == "reply" }.forEach { add(it) }
        })
        put("tool_choice", "auto")
        val thinking = effort != "none"
        if (thinking) {
            putJsonObject("thinking") { put("type", "enabled") }
            put("reasoning_effort", effort)
            // the reasoning counts against max_tokens: room for it and for a receipt of a dozen tool calls
            put("max_tokens", 32768)
        } else {
            putJsonObject("thinking") { put("type", "disabled") }
            put("temperature", 0)
            put("max_tokens", 4096)
        }
    }

    private fun toolName(spec: JsonObject): String? = ((spec["function"] as? JsonObject)?.get("name") as? JsonPrimitive)?.content

    private suspend fun <T> callWithRetries(
        request: ParseRequest, key: String, body: JsonObject, round: Int, newFrom: Int,
        decode: (JsonObject, finalAttempt: Boolean) -> T,
    ): T {
        for (attempt in 0..retries) {
            if (attempt > 0) {
                request.onStep(AgentStatus(AgentStep.Retrying, "${attempt + 1}/${retries + 1}"))
                pause(backoffMs shl (attempt - 1))
            }
            try {
                return decode(call(key, body, round, attempt, newFrom), attempt == retries)
            } catch (e: BadModelOutput) {
                trace.error("model", "unusable answer: ${e.message}")
                if (attempt == retries) throw ModelFailure.BadOutput(e.message.orEmpty())
            } catch (e: ModelFailure) {
                if (!e.retryable || attempt == retries) throw e
            }
        }
        error("negative retry count")
    }

    // ---------- request ----------

    private fun userMessage(req: ParseRequest): JsonObject = buildJsonObject {
        put("role", "user")
        put("content", buildJsonArray {
            add(buildJsonObject {
                put("type", "text")
                put("text", "context: ${contextJson(req.context)}\nmessage: ${req.text ?: "(photo only)"}")
            })
            if (req.imageBase64 != null) {
                add(buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", "data:${req.imageMime};base64,${req.imageBase64}") }
                })
            }
        })
    }

    internal fun requestBody(req: ParseRequest): JsonObject = buildJsonObject {
        put("model", model)
        put("messages", buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", prompts.systemPrompt) })
            add(userMessage(req))
        })
        put("tools", buildJsonArray { add(prompts.toolSpec) })
        putJsonObject("tool_choice") {
            put("type", "function")
            putJsonObject("function") { put("name", prompts.toolName) }
        }
        put("temperature", 0)
        put("max_tokens", 1024)
        putJsonObject("thinking") { put("type", "disabled") }
    }

    /** The same compact JSON the service builds, so the model sees identical input in both modes. */
    internal fun contextJson(ctx: ParseContext): String {
        val obj = buildJsonObject {
            ctx.localTime?.let { put("local_time", it) }
            ctx.language?.let { put("language", it) }
            if (ctx.entries.isNotEmpty()) {
                putJsonArray("entries") {
                    ctx.entries.forEach { e ->
                        add(buildJsonObject {
                            put("id", e.id); put("name", e.name); put("grams", e.grams)
                            e.time?.let { put("time", it) }
                            e.food?.let { put("food", it) }
                            e.kcal100?.let { put("kcal_per_100g", round1(it)) }
                            e.kcal?.let { put("kcal", round1(it)) }
                            if (e.pending) put("waits_for_user", true)
                        })
                    }
                }
            }
            if (ctx.frequent.isNotEmpty()) {
                putJsonArray("frequent") {
                    ctx.frequent.forEach { m ->
                        add(buildJsonObject {
                            put("label", m.label)
                            putJsonArray("items") {
                                m.items.forEach { i ->
                                    add(buildJsonObject {
                                        put("name", i.name)
                                        i.queryEn?.let { put("query_en", it) }
                                        put("grams", i.grams)
                                    })
                                }
                            }
                        })
                    }
                }
            }
            if (ctx.recent.isNotEmpty()) {
                putJsonArray("earlier_messages") {
                    ctx.recent.forEach { r ->
                        add(buildJsonObject {
                            put("time", r.time)
                            put("text", r.text)
                            putJsonArray("result") { r.outcome.forEach { add(it) } }
                        })
                    }
                }
            }
            ctx.pending?.let { p ->
                putJsonObject("pending_question") {
                    put("question", p.question)
                    put("target_id", p.targetId)
                }
            }
        }
        return COMPACT.encodeToString(JsonObject.serializer(), obj)
    }

    // ---------- transport ----------

    private suspend fun call(key: String, body: JsonObject, round: Int, attempt: Int, newFrom: Int): JsonObject {
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val payload = body.toString()
        trace.log("model", "→ POST $url · round ${round + 1}, attempt ${attempt + 1} · ${payload.length} chars\n" + describeRequest(body, newFrom))
        val request = Request.Builder().url(url)
            .header("Authorization", "Bearer $key").post(payload.toRequestBody(JSON)).build()
        val started = System.nanoTime()
        fun ms() = (System.nanoTime() - started) / 1_000_000
        val response = try {
            http.newCall(request).await()
        } catch (e: IOException) {
            val why = "${e.javaClass.simpleName}: ${e.message}"
            trace.error("model", "✕ no answer after ${ms()} ms: $why")
            throw ModelFailure.Unavailable(why)
        }
        response.use {
            val text = try {
                it.body?.string().orEmpty()
            } catch (e: IOException) {
                // the connection broke while the answer was coming: the same as no answer, the round is tried again
                val why = "${e.javaClass.simpleName}: ${e.message}"
                trace.error("model", "✕ the answer was cut off after ${ms()} ms: $why")
                throw ModelFailure.Unavailable(why)
            }
            val code = it.code
            if (code in 200..299) {
                val json = try {
                    COMPACT.parseToJsonElement(text).jsonObject
                } catch (e: Exception) {
                    trace.error("model", "← HTTP $code in ${ms()} ms, but not JSON: ${short(text, 1500)}")
                    throw ModelFailure.BadOutput("HTTP $code, not JSON")
                }
                trace.log("model", "← HTTP $code in ${ms()} ms\n" + describeAnswer(json))
                return json
            }
            trace.error("model", "← HTTP $code in ${ms()} ms: ${short(text, 2000)}")
            val why = "HTTP $code: ${serverReason(text).replace(key, "sk-…")}"
            when (code) {
                401, 402, 403 -> throw ModelFailure.Auth(why)
                408, 429 -> throw ModelFailure.Unavailable(why)
                in 500..599 -> throw ModelFailure.Unavailable(why)
                else -> throw ModelFailure.Rejected(why)
            }
        }
    }

    // ---------- the journal ----------

    /** The request without what is long and useless to read: the system prompt, the tool schemas, image bytes. */
    private fun describeRequest(body: JsonObject, newFrom: Int): String = buildString {
        append("model=").append((body["model"] as? JsonPrimitive)?.content)
        append(" tool_choice=").append(body["tool_choice"]?.let { if (it is JsonPrimitive) it.content else "record_food (forced)" } ?: "none")
        val tools = (body["tools"] as? JsonArray).orEmpty().mapNotNull {
            ((it as? JsonObject)?.get("function") as? JsonObject)?.get("name")?.let { n -> (n as JsonPrimitive).content }
        }
        append(" tools=").append(tools)
        val messages = (body["messages"] as? JsonArray).orEmpty()
        append(" messages=").append(messages.size)
        messages.drop(newFrom.coerceAtMost(messages.size)).forEach { m -> append("\n  ").append(describeMessage(m as JsonObject)) }
    }

    private fun describeMessage(m: JsonObject): String {
        val role = (m["role"] as? JsonPrimitive)?.content
        val content = when (val c = m["content"]) {
            is JsonPrimitive -> if (c is JsonNull) "" else c.content
            is JsonArray -> c.joinToString(" ") { part ->
                val p = part as? JsonObject
                when ((p?.get("type") as? JsonPrimitive)?.content) {
                    "text" -> (p["text"] as? JsonPrimitive)?.content.orEmpty()
                    "image_url" -> "<image, ${((p["image_url"] as? JsonObject)?.get("url") as? JsonPrimitive)?.content?.length ?: 0} chars of base64>"
                    else -> part.toString()
                }
            }
            else -> ""
        }
        return when (role) {
            "assistant" -> "assistant: " + toolCalls(m).ifEmpty { short(content, 400) }
            "tool" -> "tool[${(m["tool_call_id"] as? JsonPrimitive)?.content}]: ${short(content, 600)}"
            else -> "$role: ${short(content, 1200)}"
        }
    }

    private fun describeAnswer(json: JsonObject): String {
        val choice = (json["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: return "no choices: ${short(json.toString(), 1000)}"
        val message = choice["message"] as? JsonObject
        val finish = (choice["finish_reason"] as? JsonPrimitive)?.content
        val usage = (json["usage"] as? JsonObject)?.let { u ->
            " tokens=${(u["prompt_tokens"] as? JsonPrimitive)?.content}+${(u["completion_tokens"] as? JsonPrimitive)?.content}"
        }.orEmpty()
        val content = (message?.get("content") as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        val reasoning = (message?.get("reasoning_content") as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        return "  finish=$finish$usage" +
            (reasoning?.takeIf { it.isNotBlank() }?.let { "\n  thought: ${short(it.replace(Regex("\\s+"), " "), 1500)}" } ?: "") +
            (message?.let { toolCalls(it) }?.takeIf { it.isNotEmpty() }?.let { "\n  calls: $it" } ?: "") +
            (content?.takeIf { it.isNotBlank() }?.let { "\n  content: ${short(it, 600)}" } ?: "")
    }

    private fun toolCalls(m: JsonObject): String = (m["tool_calls"] as? JsonArray).orEmpty().joinToString("; ") { c ->
        val fn = (c as? JsonObject)?.get("function") as? JsonObject
        "${(fn?.get("name") as? JsonPrimitive)?.content}(${short((fn?.get("arguments") as? JsonPrimitive)?.content.orEmpty(), 500)})"
    }

    private fun round1(v: Double) = Math.round(v * 10) / 10.0

    private fun short(text: String, max: Int) = if (text.length <= max) text else text.take(max) + "… (${text.length} chars)"

    /** DeepSeek's own explanation: `{"error": {"message": …}}`, or the body itself when it is plain text. */
    private fun serverReason(text: String): String {
        val fromJson = runCatching {
            val error = COMPACT.parseToJsonElement(text).jsonObject["error"]
            when (error) {
                is JsonObject -> (error["message"] as? JsonPrimitive)?.content
                is JsonPrimitive -> error.content
                else -> null
            }
        }.getOrNull()
        return (fromJson ?: text).trim().replace(Regex("\\s+"), " ").take(160).ifEmpty { "no details" }
    }

    // ---------- answer ----------

    /** The forced tool call's arguments, or JSON found in plain content (the model sometimes answers in prose). */
    internal fun extractItems(answer: JsonObject): JsonArray {
        val message = (answer["choices"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("message") as? JsonObject
            ?: throw BadModelOutput("no choices")
        val candidates = ArrayList<String>()
        val calls = message["tool_calls"] as? JsonArray
        calls?.firstOrNull()?.jsonObject?.get("function")?.jsonObject?.get("arguments")?.let { (it as? JsonPrimitive)?.content }?.let(candidates::add)
        (message["content"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.let { c ->
            candidates += FENCE.find(c)?.groupValues?.get(1) ?: c
        }
        for (raw in candidates) {
            when (val data = loose(raw)) {
                is JsonArray -> return data
                is JsonObject -> (data["items"] as? JsonArray)?.let { return it }
                else -> Unit
            }
        }
        throw BadModelOutput("no items payload")
    }

    private fun loose(raw: String): JsonElement? {
        runCatching { return COMPACT.parseToJsonElement(raw) }
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start in 0 until end) runCatching { return COMPACT.parseToJsonElement(raw.substring(start, end + 1)) }
        return null
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        val COMPACT = Json { explicitNulls = true }
        val FENCE = Regex("```(?:json)?\\s*(.*?)```", RegexOption.DOT_MATCHES_ALL)
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont: CancellableContinuation<Response> ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (!cont.isCancelled) cont.resumeWith(Result.failure(e)) }
        override fun onResponse(call: Call, response: Response) { cont.resumeWith(Result.success(response)) }
    })
}
