package com.givemeameal.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class PantrySession(endpoint: String, internal val accessToken: String, allowEmulatorHttp: Boolean = false) {
    internal val baseUrl: String
    internal val recipeUrl: String

    init {
        val url = Url(endpoint.trim())
        require(url.host.isNotBlank() && url.user == null && url.password == null)
        require(url.parameters.isEmpty() && url.fragment.isEmpty())
        require(url.protocol == URLProtocol.HTTPS ||
            (allowEmulatorHttp && url.protocol == URLProtocol.HTTP && url.host == "10.0.2.2"))
        require(accessToken.isNotBlank() && accessToken.none(Char::isWhitespace))
        baseUrl = url.toString().trimEnd('/') + "/v1/pantry"
        recipeUrl = url.toString().trimEnd('/') + "/v1/recipes"
    }
}

class PantryApiClient(private val http: HttpClient, private val session: PantrySession) {
    suspend fun recipes(): List<RecipeSummary> = recipeRead<RecipePage>("").items

    suspend fun recipe(id: String): RecipeDetail = recipeRead("/$id")

    suspend fun recipeAvailability(id: String): List<RecipeAvailabilityItem> =
        recipeComparison(id).items

    suspend fun recipeComparison(id: String): RecipeAvailability = recipeRead("/$id/availability")

    internal suspend fun pantryScope(): String? = http.get("${session.baseUrl}/scope") {
        bearerAuth(session.accessToken)
    }.read<PantryScope>().pantryScope

    internal suspend fun recordCooking(id: String, key: String, request: CookingRequest): CookingResult =
        http.post("${session.recipeUrl}/$id/cooking-actions") {
            bearerAuth(session.accessToken)
            contentType(ContentType.Application.Json)
            header("Idempotency-Key", key)
            setBody(request)
        }.read()

    private suspend inline fun <reified T> recipeRead(suffix: String): T =
        http.get("${session.recipeUrl}$suffix") {
            bearerAuth(session.accessToken)
            accept(ContentType.Application.Json)
        }.read()

    suspend fun stock(cursor: String? = null, ingredientId: String? = null): StockPage = http.get("${session.baseUrl}/stock") {
        bearerAuth(session.accessToken)
        accept(ContentType.Application.Json)
        cursor?.let { parameter("cursor", it) }
        ingredientId?.let { parameter("ingredientId", it) }
    }.read()

    suspend fun resolve(name: String): IngredientResolution = http.get("${session.baseUrl}/ingredients/resolve") {
        bearerAuth(session.accessToken)
        accept(ContentType.Application.Json)
        parameter("name", name)
    }.read()

    suspend fun createIngredient(name: String, key: String): Ingredient = http.post("${session.baseUrl}/ingredients") {
        bearerAuth(session.accessToken)
        accept(ContentType.Application.Json)
        contentType(ContentType.Application.Json)
        header("Idempotency-Key", key)
        setBody(CreateIngredient(name))
    }.read()

    suspend fun addStock(change: AddStock, key: String): StockAddition =
        http.post("${session.baseUrl}/stock/additions") {
            bearerAuth(session.accessToken)
            accept(ContentType.Application.Json)
            contentType(ContentType.Application.Json)
            header("Idempotency-Key", key)
            setBody(change)
        }.read()

    suspend fun stockEntry(id: String): StockItem = http.get("${session.baseUrl}/stock/$id") {
        bearerAuth(session.accessToken)
    }.read()

    suspend fun adjust(id: String, change: StockChange, key: String): StockAdjustment =
        http.request("${session.baseUrl}/stock/$id${change.suffix}") {
            method = change.method
            bearerAuth(session.accessToken)
            contentType(ContentType.Application.Json)
            header("Idempotency-Key", key)
            setBody(change.payload)
        }.read()

    suspend fun history(id: String?, cursor: String? = null): HistoryPage {
        val path = if (id == null) "/history" else "/stock/$id/history"
        return http.get("${session.baseUrl}$path") {
            bearerAuth(session.accessToken)
            cursor?.let { parameter("cursor", it) }
        }.read()
    }


    suspend fun interpret(instruction: String, key: String): ProposalDraft =
        proposalCommand("", HttpMethod.Post, ProposalInstruction(instruction), key)

    suspend fun editProposal(id: String, revision: Long, items: List<ProposalItemEdit>, key: String): ProposalDraft =
        proposalCommand("/$id/items", HttpMethod.Put, ProposalEdits(revision, items), key)

    suspend fun cancelProposal(id: String, revision: Long, key: String): ProposalDraft =
        proposalCommand("/$id/cancellation", HttpMethod.Post, ProposalRevision(revision), key)

    suspend fun confirmProposal(id: String, revision: Long, key: String): JsonObject =
        proposalCommand("/$id/confirmation", HttpMethod.Post, ProposalRevision(revision), key)

    suspend fun proposal(id: String): ProposalDraft = http.get("${session.baseUrl}/proposals/$id") {
        bearerAuth(session.accessToken)
    }.read()

    private suspend inline fun <reified B, reified R> proposalCommand(
        suffix: String, verb: HttpMethod, body: B, key: String
    ): R = http.request("${session.baseUrl}/proposals$suffix") {
        method = verb
        bearerAuth(session.accessToken)
        contentType(ContentType.Application.Json)
        header("Idempotency-Key", key)
        setBody(body)
    }.read()

    private suspend inline fun <reified T> HttpResponse.read(): T {
        if (status.value in 200..299) return body()
        val problem = try {
            body<PantryProblem>()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        throw PantryApiException(status.value, problem)
    }

    companion object {
        fun httpClient() = HttpClient {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 5_000
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
    }
}

class PantryApiException(val status: Int, val problem: PantryProblem?) : Exception()

@Serializable
data class PantryProblem(
    val code: String? = null,
    val detail: String? = null,
    val candidates: List<Ingredient> = emptyList(),
    val resolvedStockId: String? = null
)

@Serializable
data class Ingredient(val id: String, val name: String)

@Serializable
data class IngredientResolution(val status: String, val candidates: List<Ingredient>)

@Serializable
private data class CreateIngredient(val name: String)

@Serializable
data class AddStock(
    val ingredientId: String,
    val quantity: String,
    val unit: String,
    val location: String? = null,
    val expiryDate: String? = null
)

@Serializable
data class StockAddition(val stock: StockItem, val eventIds: List<String>)

@Serializable
data class StockPage(val items: List<StockItem>, val nextCursor: String? = null)

@Serializable
data class StockItem(
    val id: String,
    val ingredientId: String,
    val ingredientName: String,
    val quantity: String,
    val unit: String,
    val location: String? = null,
    val expiryDate: String? = null,
    val expired: Boolean = false,
    val revision: Long
)

data class StockChange(val method: HttpMethod, val suffix: String, val payload: JsonObject)

@Serializable
data class StockAdjustment(val stock: StockItem, val eventIds: List<String>, val mergedFromStockId: String? = null)

@Serializable
data class HistoryPage(val items: List<InventoryEvent>, val resolvedStockId: String? = null, val nextCursor: String? = null)

@Serializable
data class InventoryEvent(
    val eventId: String,
    val originalStockId: String,
    val action: String,
    val actorId: String,
    val source: String,
    val occurredAt: String,
    val before: StockSnapshot? = null,
    val after: StockSnapshot,
    val quantityDelta: String? = null,
    val deltaUnit: String? = null,
    val merge: MergeParticipants? = null,
    val operationGroupId: String? = null,
    val recipeId: String? = null,
    val recipeTitle: String? = null
)

@Serializable
data class StockSnapshot(
    val ingredientName: String,
    val quantity: String,
    val unit: String,
    val location: String? = null,
    val expiryDate: String? = null
)

@Serializable
data class MergeParticipants(val sourceId: String, val targetId: String, val resultId: String)

@Serializable
private data class ProposalInstruction(val instruction: String)

@Serializable
private data class ProposalRevision(val expectedRevision: Long)

@Serializable
private data class ProposalEdits(val expectedRevision: Long, val items: List<ProposalItemEdit>)

@Serializable
data class ProposalDraft(val id: String, val state: String, val revision: Long, val items: List<ProposalItem>)

@Serializable
data class ProposalItem(
    val id: String,
    val operation: String? = null,
    val ingredientId: String? = null,
    val ingredientName: String? = null,
    val quantity: String? = null,
    val unit: String? = null,
    val location: String? = null,
    val expiryDate: String? = null,
    val stockId: String? = null,
    val selection: String? = null,
    val issues: List<String> = emptyList(),
    val candidates: ProposalCandidates = ProposalCandidates()
)

@Serializable
data class ProposalCandidates(val ingredients: List<Ingredient> = emptyList(), val stock: List<StockItem> = emptyList())

@Serializable
data class ProposalItemEdit(
    val id: String,
    val operation: String? = null,
    val ingredientId: String? = null,
    val ingredientName: String? = null,
    val quantity: String? = null,
    val unit: String? = null,
    val location: String? = null,
    val expiryDate: String? = null,
    val stockId: String? = null
)
