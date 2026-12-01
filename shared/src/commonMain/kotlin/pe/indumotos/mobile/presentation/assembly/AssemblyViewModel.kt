package pe.indumotos.mobile.presentation.assembly

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pe.indumotos.mobile.domain.*

data class AssemblyState(
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val expired: Boolean = false,
    val orders: List<AssemblyOrder> = emptyList(),
    val selected: AssemblyOrder? = null,
    val events: List<AssemblyEvent> = emptyList()
)

/** Pedidos de ensamblaje del mecánico: ver los suyos y guardar el avance del armado. */
class AssemblyViewModel(private val repo: AssemblyRepository) : ViewModel() {
    private val mutable = MutableStateFlow(AssemblyState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun reset() {
        job?.cancel()
        mutable.value = AssemblyState()
    }

    private fun work(writing: Boolean = false, action: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, error = null, message = null) }
        job = viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException) {
                mutable.update {
                    it.copy(
                        expired = e.error == AppError.Unauthorized,
                        error = if (writing && e.error == AppError.Network)
                            "No se confirmó la respuesta. Actualiza el pedido y comprueba su estado antes de repetir el cambio."
                        else e.message
                    )
                }
            } catch (e: Exception) {
                mutable.update { it.copy(error = e.message ?: "No se pudo completar la operación.") }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Pedidos activos primero (en espera y armando) y luego los terminados. */
    private fun ordered(orders: List<AssemblyOrder>) = orders.sortedWith(
        compareBy<AssemblyOrder> { if (it.estado == AssemblyFlow.DONE || it.estado == "CANCELADO") 1 else 0 }
            .thenByDescending { it.fecha.orEmpty() }
    )

    fun list() = work {
        val orders = ordered(repo.orders())
        mutable.update { it.copy(orders = orders, selected = null, events = emptyList()) }
    }

    /**
     * Actualización automática de la lista (como la página Ensamblaje de la web): trae los pedidos nuevos o
     * cambiados por otra persona sin borrar avisos ni interrumpir. No actúa con un pedido abierto o una operación
     * en curso; si falla la red, conserva la lista y lo intenta en la siguiente vuelta.
     */
    fun refresh() {
        val current = mutable.value
        if (current.busy || current.selected != null || current.expired) return
        viewModelScope.launch {
            try {
                val orders = ordered(repo.orders())
                mutable.update { if (it.busy || it.selected != null) it else it.copy(orders = orders) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException) {
                if (e.error == AppError.Unauthorized) mutable.update { it.copy(expired = true) }
            } catch (_: Exception) {
            }
        }
    }

    fun select(id: Long) = work {
        val order = repo.open(id)
        val events = repo.history(id)
        mutable.update { it.copy(selected = order, events = events) }
    }

    fun close() {
        if (!mutable.value.busy) list()
    }

    /**
     * Guarda el estado elegido. Se envía lo que el mecánico vio (estado y fecha de actualización) para que el
     * servidor rechace el cambio si otra persona modificó el pedido entretanto.
     */
    fun advance(chosen: String, reason: String, confirmed: Boolean) {
        val order = mutable.value.selected ?: return
        if (mutable.value.busy) return
        AssemblyFlow.problem(order.estado, chosen, reason, confirmed)?.let { problem ->
            mutable.update { it.copy(error = problem, message = null) }
            return
        }
        work(writing = true) {
            try {
                repo.advance(
                    order.id,
                    AssemblyChange(chosen, order.estado, order.actualizadoEn, chosen == AssemblyFlow.DONE && confirmed, reason.trim())
                )
            } finally {
                // Con éxito o con conflicto, se muestra el estado vigente del servidor.
                runCatching {
                    val fresh = repo.open(order.id)
                    val events = repo.history(order.id)
                    mutable.update { it.copy(selected = fresh, events = events) }
                }
            }
            mutable.update { it.copy(message = "Pedido #${order.id}: ${AssemblyFlow.label(chosen)} guardado.") }
        }
    }
}
