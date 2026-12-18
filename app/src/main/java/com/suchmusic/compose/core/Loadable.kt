package com.suchmusic.compose.core

/** 通用的三态模型：给页面区块做「加载中 / 数据 / 失败」渲染。 */
sealed interface Loadable<out T> {
    data object Idle : Loadable<Nothing>
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

fun <T> Result<T>.toLoadable(): Loadable<T> = fold(
    onSuccess = { Loadable.Ready(it) },
    onFailure = { Loadable.Failed(it.message ?: "加载失败") },
)

/** 把阻塞代码放到 IO 线程执行，并把异常收成 Result（不吞 CancellationException）。 */
suspend fun <T> runCatchingIo(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
