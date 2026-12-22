package dev.opencode.mobile.domain.model

import dev.opencode.mobile.data.remote.ModelsApi
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.network.ActiveConnectionManager
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.InterruptedIOException
import javax.inject.Inject

class DefaultModelRepository
    @Inject
    constructor(
        private val api: ModelsApi,
        private val adapter: ModelDomainAdapter,
        private val activeConnectionManager: ActiveConnectionManager? = null,
    ) : ModelRepository {
        override suspend fun listModelOptions(directory: String?): ModelSelectionCatalog =
            try {
                retryingOnceOnTimeout { fetchCatalog(directory) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                throw adapter.mapError(throwable)
            }

        private suspend fun fetchCatalog(directory: String?): ModelSelectionCatalog =
            if (activeConnectionManager?.currentProtocolOrProbe() == ServerProtocol.V2) {
                // Three independent reads; one round trip instead of three over slow links.
                coroutineScope {
                    val providers = async { api.listProvidersV2(directory) }
                    val models = async { api.listModelsV2(directory) }
                    val defaultModel =
                        async {
                            try {
                                api.getDefaultModelV2(directory)
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                // The default is optional; the catalog falls back to the first usable model.
                                null
                            }
                        }
                    adapter.toCatalog(providers.await(), models.await(), defaultModel.await())
                }
            } else {
                coroutineScope {
                    val providers = async { api.listProviders(directory) }
                    val configModel =
                        async {
                            try {
                                api.getConfigModel(directory)
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                // The config's model is optional; the provider defaults stand in.
                                null
                            }
                        }
                    adapter.toCatalog(providers.await(), configModel.await())
                }
            }

        /** A stalled request (dropped mobile link, busy server) gets one fresh attempt. */
        private suspend fun <T> retryingOnceOnTimeout(block: suspend () -> T): T =
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (timeout: Exception) {
                if (!timeout.isRequestTimeout()) throw timeout
                block()
            }

        private fun Throwable.isRequestTimeout(): Boolean =
            this is HttpRequestTimeoutException ||
                // Ktor's socket timeout is java.net.SocketTimeoutException on the JVM.
                (this is InterruptedIOException && this !is CancellationException)
    }
