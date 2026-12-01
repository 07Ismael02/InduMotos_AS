package pe.indumotos.mobile.presentation.commercial

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.indumotos.mobile.domain.*

data class SearchState(
    val busy: Boolean = false,
    val error: String? = null,
    val expired: Boolean = false,
    val filter: CommercialFilter = CommercialFilter(),
    val options: List<CommercialOption> = emptyList(),
    val places: List<CommercialPlace> = emptyList(),
    val result: CommercialPage? = null,
    val selected: CommercialBike? = null
)

/** «Buscar motos» de Comercial: misma consulta y mismos filtros que la web. Solo consulta. */
class SearchViewModel(private val repo: CommercialRepository) : ViewModel() {
    private val mutable = MutableStateFlow(SearchState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun reset() {
        job?.cancel()
        mutable.value = SearchState()
    }

    private fun work(action: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        job = viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException) {
                mutable.update { it.copy(expired = e.error == AppError.Unauthorized, error = e.message) }
            } catch (e: Exception) {
                mutable.update { it.copy(error = e.message ?: "No se pudo completar la búsqueda.") }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Al abrir: opciones de marca/modelo/color, ubicaciones y el inventario completo (como la web). */
    fun start() = work {
        val options = repo.options()
        val places = repo.places()
        val result = repo.search(CommercialFilter(), 0)
        mutable.update { it.copy(options = options, places = places, result = result, filter = CommercialFilter()) }
    }

    fun search(filter: CommercialFilter, page: Int = 0) = work {
        require(page >= 0)
        val result = repo.search(filter, page)
        mutable.update { it.copy(filter = filter, result = result, selected = null) }
    }

    fun clear() = search(CommercialFilter())

    fun open(bike: CommercialBike) = mutable.update { it.copy(selected = bike) }

    fun close() = mutable.update { it.copy(selected = null) }

    fun pages(): Int {
        val total = mutable.value.result?.totalElementos ?: 0
        return ((total + CommercialText.PAGE_SIZE - 1) / CommercialText.PAGE_SIZE).toInt().coerceAtLeast(1)
    }
}
