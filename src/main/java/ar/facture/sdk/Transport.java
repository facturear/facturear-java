package ar.facture.sdk;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import okhttp3.Call;
import okhttp3.ConnectionPool;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;

/**
 * Lo único que conoce OkHttp. El JDK no alcanza: java.net.http no existe en Java 8, y HttpURLConnection no manda
 * PATCH y repite por su cuenta un POST cortado.
 */
final class Transport {
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
        // Sin redirecciones: la clave no puede terminar en otro servidor
        .followRedirects(false)
        .followSslRedirects(false)
        // Qué se reintenta lo decide Facturear.request
        .retryOnConnectionFailure(false)
        // El único límite de tiempo es el de send, que cubre todo
        .connectTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        // Con HTTP/1.1, cortar un pedido cierra su conexión y el siguiente abre otra
        .protocols(Collections.singletonList(Protocol.HTTP_1_1))
        // Alcanza para consultar un lote sin reconectar, y suelta las conexiones quietas antes que el servidor
        .connectionPool(new ConnectionPool(5, 3, TimeUnit.SECONDS))
        .build();

    private static final ExecutorService THREADS = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "facturear");
        thread.setDaemon(true);
        return thread;
    });

    private Transport() {}

    /** El tiempo máximo vale para el pedido entero: DNS, conexión, headers y cuerpo. */
    static ApiResponse send(Request request, Duration timeout) throws IOException, InterruptedException {
        Call call = HTTP.newCall(request);
        Future<ApiResponse> response = THREADS.submit(() -> read(call));
        try {
            return response.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw e.getCause() instanceof IOException ? (IOException) e.getCause() : new IOException(e.getCause());
        } catch (TimeoutException e) {
            call.cancel();
            throw new IOException("Se acabó el tiempo", e);
        } catch (InterruptedException e) {
            call.cancel();
            throw e;
        }
    }

    private static ApiResponse read(Call call) throws IOException {
        try (Response response = call.execute()) {
            return new ApiResponse(response.code(), response.headers().toMultimap(), response.body().bytes());
        }
    }

    static final class Body extends RequestBody {
        private final byte[] data;

        Body(byte[] data) {
            this.data = data;
        }

        /** null: el content-type ya va en los headers del pedido. */
        @Override
        public MediaType contentType() {
            return null;
        }

        @Override
        public long contentLength() {
            return data.length;
        }

        @Override
        public void writeTo(BufferedSink sink) throws IOException {
            sink.write(data);
        }

        /** Sin esto, OkHttp repite solo el pedido ante un 503 con Retry-After: 0. */
        @Override
        public boolean isOneShot() {
            return true;
        }
    }
}
