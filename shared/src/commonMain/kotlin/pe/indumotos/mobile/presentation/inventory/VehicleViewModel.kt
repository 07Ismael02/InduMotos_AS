package pe.indumotos.mobile.presentation.inventory


import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import pe.indumotos.mobile.domain.*

/** Sección de la ficha a la que pertenece un aviso, para mostrarlo donde ocurrió. */
enum class VehicleArea { STATUS, SPECS, PHOTOS, JOURNEY }

data class VehicleUi(
    val journey: kotlinx.serialization.json.JsonObject? = null,
    val card: VehicleCard? = null,
    val history: List<VehicleChange>? = null,
    val availability: VehicleAvailability? = null,
    val image: ByteArray? = null,
    val index: Int = 0,
    val busy: Boolean = false,
    val errors: Map<VehicleArea, String> = emptyMap(),
    val messages: Map<VehicleArea, String> = emptyMap(),
    val expired: Boolean = false
)

class VehicleViewModel(private val repo: VehicleRepository) : ViewModel() {
    private val mutable = MutableStateFlow(VehicleUi());

    val state = mutable.asStateFlow();

    private var id = 0L;

    private var job: Job? = null
    fun reset() {
        job?.cancel();
        mutable.value = VehicleUi()
    }

    private fun fail(area: VehicleArea, e: Exception) {
        val text = (e as? AppException)?.message ?: e.message ?: "No se pudo completar la operación"
        mutable.update {
            it.copy(
                errors = it.errors + (area to text),
                expired = it.expired || (e as? AppException)?.error == AppError.Unauthorized
            )
        }
    }

    /** Ejecuta una acción a la vez; su error o mensaje se muestra en la sección [area]. */
    private fun work(area: VehicleArea, action: suspend () -> Unit) {
        if (mutable.value.busy) return;
        mutable.update { it.copy(busy = true, errors = emptyMap(), messages = emptyMap()) };
        job = viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(area, e)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Carga cada parte por separado: si una falla, las demás se siguen mostrando. */
    fun load(value: Long, readState: Boolean) {
        id = value
        work(VehicleArea.SPECS) {
            part(VehicleArea.SPECS) {
                val card = repo.card(id);
                mutable.update { it.copy(card = card) }
                if (card.fotos.isNotEmpty()) part(VehicleArea.PHOTOS) {
                    val bytes = repo.photo(id, card.fotos.first().id);
                    mutable.update { it.copy(image = bytes, index = 0) }
                }
            }
            if (readState) part(VehicleArea.STATUS) {
                val availability = repo.availability(id);
                mutable.update { it.copy(availability = availability) }
            }
        }
    }

    private suspend fun part(area: VehicleArea, action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(area, e)
        }
    }

    fun photo(index: Int) = work(VehicleArea.PHOTOS) {
        val photos = mutable.value.card?.fotos.orEmpty();
        require(index in photos.indices);

        val bytes = repo.photo(id, photos[index].id);
        mutable.update {
            it.copy(
                image = bytes,
                index = index
            )
        }
    }

    fun save(specs: VehicleSpecs) = work(VehicleArea.SPECS) {
        val saved = try {
            repo.save(id, specs)
        } catch (e: AppException) {
            // Otra persona guardó antes: se traen sus datos (y su versión) antes de mostrar el aviso.
            if (e.error is AppError.Conflict) {
                val current = repo.card(id);
                mutable.update { it.copy(card = current, history = null) }
            }
            throw e
        };
        mutable.update {
            it.copy(
                card = saved,
                history = null,
                messages = mapOf(VehicleArea.SPECS to "Características guardadas.")
            )
        }
    }

    fun history() = work(VehicleArea.SPECS) {
        val changes = repo.history(id);
        mutable.update { it.copy(history = changes) }
    }

    fun upload(photo: GuidePhoto) = work(VehicleArea.PHOTOS) {
        GuideRules.photo(photo);
        if ((mutable.value.card?.fotos?.size ?: 0) >= VehiclePhotoRules.MAX_PHOTOS)
            throw AppException(AppError.Conflict("La moto ya tiene ${VehiclePhotoRules.MAX_PHOTOS} fotos. Quita una para adjuntar otra."))

        val saved = repo.addPhoto(id, photo);

        val index = saved.fotos.lastIndex;

        val bytes = repo.photo(id, saved.fotos[index].id);
        mutable.update {
            it.copy(
                card = saved,
                image = bytes,
                index = index,
                messages = mapOf(VehicleArea.PHOTOS to "Fotografía adjunta.")
            )
        }
    }

    /** Quita la foto que se está viendo y muestra la que quede en su lugar (o ninguna). */
    fun removePhoto(photoId: Long) = work(VehicleArea.PHOTOS) {
        val saved = repo.removePhoto(id, photoId);
        val index = mutable.value.index.coerceAtMost(saved.fotos.lastIndex).coerceAtLeast(0);
        val bytes = saved.fotos.getOrNull(index)?.let { repo.photo(id, it.id) };
        mutable.update {
            it.copy(
                card = saved,
                image = bytes,
                index = index,
                messages = mapOf(VehicleArea.PHOTOS to "Foto quitada.")
            )
        }
    }

    fun change(state: String, reason: String) = work(VehicleArea.STATUS) {
        require(reason.isNotBlank());

        val value = repo.changeAvailability(id, state, reason.trim());
        mutable.update {
            it.copy(
                availability = value,
                messages = mapOf(VehicleArea.STATUS to "Estado actualizado con historial.")
            )
        }
    }

    fun journey() =
        work(VehicleArea.JOURNEY) {
            val value = repo.journey(id);
            mutable.update { it.copy(journey = value) }
        }
}
