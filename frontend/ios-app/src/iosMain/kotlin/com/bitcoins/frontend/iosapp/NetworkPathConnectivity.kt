package com.bitcoins.frontend.iosapp

import com.bitcoins.frontend.state.platform.Connectivity
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_get_global_queue

/**
 * [Connectivity] com a API C do Network.framework (`nw_path_monitor`; specs/002-ios-app/research.md
 * R-09; data-model.md §3.2 `Connectivity.online`): `online` é `true` enquanto o sistema informa um
 * caminho de rede satisfeito. O monitor vive enquanto o aplicativo vive. Antes da primeira resposta
 * do sistema, que chega logo após o início, o valor é `true`, para não recusar nada por engano.
 */
@OptIn(ExperimentalForeignApi::class)
class NetworkPathConnectivity : Connectivity {
    private val state = MutableStateFlow(true)

    override val online: StateFlow<Boolean> = state.asStateFlow()

    private val monitor = nw_path_monitor_create()

    init {
        nw_path_monitor_set_queue(monitor, dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u))
        nw_path_monitor_set_update_handler(monitor) { path ->
            state.value = nw_path_get_status(path) == nw_path_status_satisfied
        }
        nw_path_monitor_start(monitor)
    }
}
