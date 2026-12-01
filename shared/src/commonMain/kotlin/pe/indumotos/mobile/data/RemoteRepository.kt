package pe.indumotos.mobile.data

import pe.indumotos.mobile.domain.*
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.*
import io.ktor.http.*
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.CancellationException

class RemoteRepository(
    private val http: HttpClient,
    private val offline: OfflineSession? = null,
    private val store: OfflineStore? = null
) : LogisticsRepository {
    private val json = Json {
        ignoreUnknownKeys = true;
        encodeDefaults = true
    }
    private var base = "";

    private var token = ""

    /** La cuenta entró con una contraseña temporal: el servidor solo permite reemplazarla o salir. */
    private var pendingPasswordChange = false
    private suspend fun request(
        path: String,
        body: String? = null,
        method: String = "GET",
        params: Map<String, String> = emptyMap(),
        onlineOnly: Boolean = false,
        version: String? = null
    ): String {
        val sentToken = token
        suspend fun network(): String {
            if (offline?.readOnly() == true) throw AppException(AppError.Unauthorized)
            val response = try {
                http.request(base + path) {
                    this.method =
                        HttpMethod.parse(method);
                    if (path.endsWith("sugerencias-ocr")) timeout {
                        requestTimeoutMillis = 120000
                    } else if (method == "GET") timeout {
                        // Servidor en internet (Render + Neon): al despertar, las primeras consultas tardan más.
                        connectTimeoutMillis = 10_000;
                        requestTimeoutMillis = 20_000
                    };
                    contentType(ContentType.Application.Json);
                    if (sentToken.isNotEmpty()) bearerAuth(
                        sentToken
                    );
                    if (version != null) header(
                        HttpHeaders.IfMatch,
                        "\"$version\""
                    );
                    params.forEach { (k, v) -> parameter(k, v) };
                    if (body != null) setBody(body)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw AppException(AppError.Network)
            }
            return checkedText(response, sentToken)
        }
        return if (!onlineOnly && method == "GET" && OfflineReads.eligible(path) && offline != null && store != null) OfflineReads(
            offline,
            store
        ).read(OfflineReads.key(path, params)) { network() } else network()
    }

    private suspend fun checkedText(response: HttpResponse, sentToken: String = token): String {
        val text = response.bodyAsText()
        if (response.status.value !in 200..299) {
            if (response.status.value == 401 && token == sentToken) {
                token = "";
                offline?.current?.let { store?.removeProfile(it.owner) }
            }
            val message = runCatching {
                val o = json.parseToJsonElement(text).jsonObject;
                o["error"]?.jsonPrimitive?.content
                    ?: o["detail"]?.jsonPrimitive?.content
            }.getOrNull()
            val fields =
                runCatching { json.parseToJsonElement(text).jsonObject["errores"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content } }.getOrNull()
                    .orEmpty()
            throw AppException(apiError(response.status.value, message, fields))
        };
        return text
    }

    internal suspend fun send(
        path: String,
        body: String? = null,
        method: String = "GET",
        params: Map<String, String> = emptyMap(),
        onlineOnly: Boolean = false,
        version: String? = null
    ): String = request(path, body, method, params, onlineOnly, version)

    internal fun restoreOrigin(origin: String) {
        base = origin.trimEnd('/') + "/api/v1/";
        token = ""
    }

    internal suspend fun profile(): Access =
        json.decodeFromString(request("auth/me", onlineOnly = true))

    internal suspend fun guideBytes(path: String): ByteArray {
        val parts = path.split('/');

        val owner = offline?.current?.owner
        val guide = parts.getOrNull(1)?.toLongOrNull()
            ?.let { if (parts.firstOrNull() == "motocicletas") -it else it };

        val image = parts.getOrNull(3)?.toLongOrNull()
        if (offline?.status?.value?.offline == true && owner != null && guide != null && image != null) {
            offline.owner();
            return store?.image(owner, guide, image)
                ?: throw AppException(AppError.Network)
        }
        try {
            val response = try {
                http.get(base + path) { bearerAuth(token) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw AppException(AppError.Network)
            }
            if (response.status.value !in 200..299) checkedText(response)
            val bytes: ByteArray =
                response.body();
            if (owner != null && guide != null && image != null) store?.image(
                owner,
                guide,
                image,
                bytes
            )
            return if (owner != null && guide != null && image != null) store?.image(
                owner,
                guide,
                image
            ) ?: bytes else bytes
        } catch (e: AppException) {
            if (e.error == AppError.Network && owner != null && guide != null && image != null) {
                offline?.offline();
                return store?.image(owner, guide, image) ?: throw e
            };
            throw e
        }
    }

    internal suspend fun uploadImage(
        path: String,
        fields: Map<String, String>,
        photo: GuidePhoto
    ): String {
        if (offline?.status?.value?.offline == true || offline?.readOnly() == true) throw AppException(
            AppError.Network
        )
        val response = try {
            http.submitFormWithBinaryData(url = base + path, formData = formData {
                fields.forEach { (k, v) -> append(k, v) }
                append(
                    "imagen",
                    photo.bytes,
                    Headers.build {
                        append(
                            HttpHeaders.ContentType,
                            photo.mime
                        );
                        append(
                            HttpHeaders.ContentDisposition,
                            "filename=imagen." + if (photo.mime == "image/png") "png" else "jpg"
                        )
                    })
            }) { bearerAuth(token) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AppException(AppError.Network)
        }
        return checkedText(response)
    }

    internal suspend fun uploadGuide(
        guide: String,
        declared: Int,
        received: Int,
        note: String,
        photos: List<GuidePhoto>
    ): String {
        if (offline?.readOnly() == true) throw AppException(AppError.Unauthorized)
        val response = try {
            http.submitFormWithBinaryData(url = base + "llegadas/con-guia", formData = formData {
                append("numeroGuia", guide);
                append(
                    "cantidadDeclarada",
                    declared.toString()
                );
                append("cantidadRecibida", received.toString());
                append("observacion", note)
                photos.forEachIndexed { i, photo ->
                    append(
                        "imagenes",
                        photo.bytes,
                        Headers.build {
                            append(
                                HttpHeaders.ContentType,
                                photo.mime
                            );
                            append(
                                HttpHeaders.ContentDisposition,
                                "filename=guia-${i + 1}." + if (photo.mime == "image/png") "png" else "jpg"
                            )
                        })
                }
            }) { bearerAuth(token) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AppException(AppError.Network)
        }
        return checkedText(response)
    }

    /**
     * Render (plan gratuito) duerme la API tras 15 minutos sin uso y tarda hasta un minuto en despertarla:
     * antes de ingresar se espera a que responda, en lugar de fallar por tiempo.
     */
    private suspend fun wakeServer(origin: String) {
        try {
            http.request(origin.trim().trimEnd('/') + "/api/health") {
                method = HttpMethod.Get
                timeout {
                    connectTimeoutMillis = 90_000
                    requestTimeoutMillis = 90_000
                    socketTimeoutMillis = 90_000
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AppException(AppError.Network)
        }
    }

    override suspend fun keepAlive() {
        if (base.isBlank()) return
        try {
            http.request(base.removeSuffix("api/v1/") + "api/health") {
                method = HttpMethod.Get
                timeout { requestTimeoutMillis = 10_000 }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin red o servidor despertando: la sincronización ya informa el estado de la conexión.
        }
    }

    override suspend fun login(baseUrl: String, user: String, password: String): Access {
        require(Rules.server(baseUrl)) { "Ingresa una dirección HTTP o HTTPS" };
        wakeServer(baseUrl)
        base =
            baseUrl.trim().trimEnd('/') + "/api/v1/";
        token = ""
        pendingPasswordChange = false
        val auth = json.decodeFromString<LoginResponse>(
            request(
                "auth/login",
                json.encodeToString(LoginRequest(user.trim(), password)),
                "POST"
            )
        );
        token = auth.accessToken
        try {
            val me = request("auth/me")
            val access = json.decodeFromString<Access>(me);
            pendingPasswordChange = temporaryPassword(me)
            // Con una contraseña temporal no se prepara la consulta sin conexión: primero debe reemplazarla.
            if (!pendingPasswordChange) offline?.online(
                baseUrl,
                access
            );
            return access
        } catch (e: CancellationException) {
            token = "";
            throw e
        } catch (e: Exception) {
            token = "";
            throw e
        }
    }

    override suspend fun arrivals(guide: String): List<JsonObject> =
        json.decodeFromString(request("llegadas", params = mapOf("numeroGuia" to guide.trim())))

    override suspend fun inventory(filter: InventoryFilter, page: Int): InventoryPage {
        try {
            if (offline?.status?.value?.offline == true) throw AppException(AppError.Network)
            val result = json.decodeFromString<InventoryPage>(
                request(
                    "motocicletas",
                    params = mapOf(
                        "chasis" to filter.chasis,
                        "marca" to filter.marca,
                        "modelo" to filter.modelo,
                        "color" to filter.color,
                        "pagina" to page.toString(),
                        "tamano" to "20"
                    ).filterValues { it.isNotBlank() })
            )
            val owner = offline?.current?.owner
            if (owner != null && offline?.status?.value?.offline == false) result.items.forEach { row ->
                val id = row["id"]!!.jsonPrimitive.content
                val old = store?.get(owner, "inventory-row", id)?.payload?.let {
                    json.parseToJsonElement(it).jsonObject
                }.orEmpty()
                store?.put(
                    owner,
                    "inventory-row",
                    id,
                    JsonObject(old + row).toString(),
                    epochMillis()
                )
            }
            return result
        } catch (e: AppException) {
            if (e.error != AppError.Network || store == null || offline == null) throw e
            val owner = offline.owner();

            val rows = store.all(owner, "inventory-row")
            if (rows.isEmpty()) {
                val key = OfflineReads.key("motocicletas", mapOf("pagina" to "0", "tamano" to "20"))
                if (store.get(owner, "http", key) == null) throw e
            }
            val matching =
                rows.map { json.parseToJsonElement(it.payload).jsonObject }.filter { row ->
                    fun text(key: String) = row[key]?.jsonPrimitive?.content.orEmpty()
                    listOf(
                        filter.marca to "marca",
                        filter.modelo to "modelo",
                        filter.color to "color"
                    ).all { (value, key) -> text(key).contains(value, true) } &&
                            (filter.chasis.isBlank() || text("chasisCompleto").contains(
                                filter.chasis,
                                true
                            ) || text("chasisVista").contains(filter.chasis, true))
                }.sortedByDescending { it["id"]!!.jsonPrimitive.long } // Mismo orden que la API: lo más reciente primero.
            return InventoryPage(
                matching.drop(page * 20).take(20),
                page,
                (matching.size + 19) / 20,
                matching.size.toLong()
            )
        }
    }

    override suspend fun detail(module: Module, id: Long): JsonObject {
        val path = when (module) {
            Module.ARRIVALS -> "llegadas/$id/detalle";
            else -> "motocicletas/$id"
        }
        val result = json.parseToJsonElement(request(path)).jsonObject
        if (module == Module.FICHAS && store != null && offline?.current != null && !offline.status.value.offline) store.put(
            offline.owner(),
            "inventory-row",
            id.toString(),
            JsonObject(result + ("chasisVista" to JsonPrimitive(result["chasisCompleto"]?.jsonPrimitive?.content.orEmpty()))).toString(),
            epochMillis()
        )
        return result
    }

    override suspend fun submit(path: String, body: JsonObject, method: String): JsonObject? {
        val text = request(path, body.toString(), method);

        val result = if (text.isBlank()) null else json.parseToJsonElement(text).jsonObject
        if (result != null && method == "PUT" && Regex("motocicletas/\\d+").matches(path) && store != null && offline?.current != null) {
            store.put(
                offline.owner(),
                "http",
                OfflineReads.key(path, emptyMap()),
                text,
                epochMillis()
            )
            store.put(
                offline.owner(),
                "inventory-row",
                result["id"]!!.jsonPrimitive.content,
                JsonObject(result + ("chasisVista" to JsonPrimitive(result["chasisCompleto"]?.jsonPrimitive?.content.orEmpty()))).toString(),
                epochMillis()
            )
        }
        return result
    }

    override suspend fun logout() {
        if (offline?.status?.value?.offline != true) request(
            "auth/logout",
            "{}",
            "POST"
        );
        clearSession()
    }

    override fun clearSession() {
        token = "";
        pendingPasswordChange = false;
        offline?.close()
    }

    override fun passwordChangePending(): Boolean = pendingPasswordChange

    /** Ruta pública: no lleva token ni cambia la sesión ni el servidor elegido. */
    override suspend fun requestAccessRecovery(baseUrl: String, user: String, document: String): String {
        require(Rules.server(baseUrl)) { "Ingresa una dirección HTTP o HTTPS" }
        try {
            wakeServer(baseUrl)
        } catch (e: AppException) {
            throw AccessRecoveryRejected("No hay conexión con el servidor. Revisa tu internet o avisa a soporte técnico.")
        }
        val response = try {
            http.request(baseUrl.trim().trimEnd('/') + "/api/v1/auth/recuperacion/solicitar") {
                method = HttpMethod.Post
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(AccessRecoveryRequest(user.trim(), document.trim())))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AccessRecoveryRejected("No hay conexión con el servidor. Revisa tu internet o avisa a soporte técnico.")
        }
        val body = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject }.getOrNull()
        if (response.status.value in 200..299)
            return body?.get("mensaje")?.jsonPrimitive?.content
                ?: "Tu solicitud llegó a Administración. Cuando la aprueben, te entregarán una contraseña temporal en persona."
        throw AccessRecoveryRejected(
            body?.get("error")?.jsonPrimitive?.content ?: "No se pudo completar. Inténtalo de nuevo."
        )
    }

    /**
     * Igual que la web: la cuenta compartida de pantalla (modo PANTALLA) nunca debe cambiarla, y si el perfil
     * no responde no se bloquea el ingreso (el servidor seguirá protegiendo cada operación).
     */
    private suspend fun temporaryPassword(me: String): Boolean {
        val mode = runCatching { json.parseToJsonElement(me).jsonObject["modo"]?.jsonPrimitive?.content }.getOrNull()
        if (mode == "PANTALLA") return false
        return runCatching {
            json.parseToJsonElement(request("auth/perfil", onlineOnly = true))
                .jsonObject["debeCambiarClave"]?.jsonPrimitive?.booleanOrNull == true
        }.getOrDefault(false)
    }

    override suspend fun changePassword(current: String, new: String) {
        val sentToken = token
        val response = try {
            http.request(base + "auth/perfil/clave") {
                method = HttpMethod.Put
                contentType(ContentType.Application.Json)
                if (sentToken.isNotEmpty()) bearerAuth(sentToken)
                setBody(json.encodeToString(PasswordChange(current, new)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AppException(AppError.Network)
        }
        val status = response.status.value
        if (status in 200..299) {
            // El servidor cierra esta sesión al cambiar la contraseña: se vuelve a ingresar con la nueva.
            pendingPasswordChange = false
            token = ""
            return
        }
        if (status == 401) {
            token = ""
            throw AppException(AppError.Unauthorized)
        }
        // 400 (política o contraseña actual), 403 (temporal vencida) y 429 (demasiados intentos) traen su propio
        // mensaje; se muestra tal cual en lugar del texto genérico de permisos.
        val detail = runCatching {
            val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
            (body["error"] ?: body["detail"] ?: body["message"])?.jsonPrimitive?.content
        }.getOrNull()
        throw PasswordChangeRejected(
            detail ?: if (status == 429) "Demasiados intentos. Espera unos minutos y vuelve a intentarlo."
            else "No se pudo cambiar la contraseña ($status)."
        )
    }
}
