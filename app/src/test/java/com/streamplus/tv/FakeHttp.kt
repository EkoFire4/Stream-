package com.streamplus.tv

import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * An OkHttpClient that never touches the network. Every request is recorded and
 * answered by [handler], which returns an HTTP status code and a body.
 */
class FakeHttp(private val handler: (Request) -> Pair<Int, String>) {
    val requests = CopyOnWriteArrayList<Request>()

    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                val request = chain.request()
                requests.add(request)
                val reply = handler(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(reply.first)
                    .message("test")
                    .body(reply.second.toResponseBody("application/json".toMediaType()))
                    .build()
            },
        )
        .build()

    companion object {
        fun ok(body: String) = FakeHttp { 200 to body }
        fun status(code: Int) = FakeHttp { code to "" }
    }
}
